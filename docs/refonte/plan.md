# Plan : refonte de l'application de démonstration de pigma (`:sample`)

Langage : Java 17, comme le reste du dépôt. Cible : minSdk 26, compileSdk 35, Material 3.
Statut : plan à valider avant tout code. À lancer APRÈS la fin des deux agents en cours (audit LSP, audit noyau/coloration), car les tests d'intégration du sample et le harnais touchent aux mêmes fichiers.

## 1. État des lieux (lu dans le code)

| Constat | Détail | Conséquence |
|---|---|---|
| Activité unique géante | `MainActivity` : 1572 lignes, ~60 méthodes (écran, onglets, tiroir, feuille basse, boutons de langue, thème, LSP, IA, mesures, journal de plantages, accessibilité) | Impossible à faire évoluer ou à tester sans tout toucher |
| Interface construite à la main | `buildLayout()` assemble `LinearLayout`, `AppBarLayout`, `TabLayout`… en Java ; aucun fichier de mise en page XML, un seul fichier de thème | Pas de variantes (paysage, tablette), pas d'aperçu, ressources inexploitées |
| Hooks de test dans le code de production | 16 méthodes `harness*()` (`harnessLsp`, `harnessDuo`, `harnessKillServer`, `harnessSheetBehavior`…) | Le code de production sert de façade aux tests |
| Documents en dur | `DemoTexts` (526 lignes) fournit les textes ; pas de vrai fichier, pas de projet, pas de sauvegarde | La démo ne montre ni ouverture/enregistrement, ni multi-fichiers réels |
| Serveur factice dans l'APK de production | `DemoLanguageServer` (1274 lignes), même processus | Utile pour les tests, mais mélangé à l'écran et peu réaliste |
| Un seul serveur réel | EmmyLua natif arm64 embarqué (`jniLibs`, `useLegacyPackaging`) | Ne démontre ni Java ni Kotlin, aucune configuration |
| Pas d'architecture d'état | Champs de l'activité, `Runnable` répétés (`diagnosticsWatcher`, `statusListener`), sauvegarde manuelle | Fragile à la rotation, au processus tué, aux fuites |
| Thème figé | `Theme.Material3.Light.NoActionBar`, bascule clair/sombre faite par un bouton | Pas de thème système, pas de couleurs dynamiques |
| Tests nombreux, bien nourris | ~25 ITs Robolectric (12 777 lignes de sample au total) dont `RobolectricHarness` de 1886 lignes | À préserver : c'est le filet de sécurité de la refonte |

Principe de la README à garder : le sample est la PREUVE de l'intégration minimale (une dépendance : `:editor`). La refonte doit rendre cette preuve plus lisible, pas plus lourde.

## 2. Objectifs

1. Une app qui ressemble à un vrai petit éditeur de code (ouvrir, éditer, enregistrer, plusieurs fichiers, un projet), pas à un panneau de boutons.
2. Une architecture lisible : séparer écran, état, services, données ; aucune logique de test dans le code de production.
3. Démontrer TOUTE l'API publique de pigma, y compris les nouveautés : menu de débordement (navigation LSP), `workspace/applyEdit` et `onExternalEdits`, renommage multi-fichiers, actions de code, popups stylés, IA.
4. Robustesse : rotation, processus tué, erreurs de serveur, fichiers énormes, annulation, permissions.
5. Rester testable : tests unitaires JVM pour la logique, ITs Robolectric pour l'écran, et un scénario de bout en bout avec un vrai serveur (optionnel).

Hors périmètre : Compose (le dépôt est en Java et en vues), Kotlin, synchronisation cloud.

## 3. Architecture cible

Un module `:sample`, paquets par responsabilité (pas de multi-module pour une démo) :

```
jo.pigma.sample
├── App.java                      Application : graphe d'objets, journal de plantages, StrictMode en debug
├── di/DemoGraph.java             Construction manuelle des dépendances (pas de framework d'injection)
├── ui/
│   ├── main/MainActivity.java    Coque mince : binding, navigation, observation de l'état
│   ├── main/MainViewModel.java   État de l'écran (onglets, document courant, statut, thème)
│   ├── editor/EditorHost.java    Branche EditorView + LspEditor + providers à un document
│   ├── drawer/ProjectTreeFragment.java   Arborescence des fichiers
│   ├── sheet/MetricsSheet.java   Mesures (panneau actuel), journal copiable
│   ├── settings/SettingsActivity.java    Préférences (AndroidX Preference)
│   └── widgets/                  Barres d'outils, puces de langue, indicateur de connexion LSP
├── domain/
│   ├── Project.java, DocumentRef.java, Workspace.java   Modèle : projet, fichiers, état de modification
│   ├── OpenDocuments.java        Documents ouverts, ordre des onglets, modifié/enregistré
│   └── LanguageRegistry.java     Extension → langage → serveur par défaut
├── data/
│   ├── ProjectRepository.java    Fichiers réels : espace privé de l'app + Storage Access Framework
│   ├── DocumentStore.java        Lecture/écriture atomique, encodage, fins de ligne, sauvegarde automatique
│   ├── Samples.java              Projets d'exemple copiés au premier lancement (remplace DemoTexts)
│   └── Prefs.java                SharedPreferences typées
├── lsp/
│   ├── ServerCatalog.java        Définitions de serveurs : démo en processus, EmmyLua, serveurs externes
│   ├── ServerLauncher.java       Lancement stdio, arrêt, redémarrage, journal
│   ├── DemoLanguageServer.java   Déplacé en `src/debug` ou `src/test-fixtures` (serveur de démonstration/test)
│   └── HostNavigation.java       Implémente NavigationListener : ouverture d'autres fichiers, onExternalEdits
├── ai/
│   ├── AiBackend.java            Interface ; FakeAiBackend en debug, backend configurable sinon
│   └── AiSettings.java           Clé et point d'accès : stockage chiffré, jamais journalisé
└── diagnostics/CrashJournal.java Conserve le journal existant, séparé de l'écran
```

Règles :
- Pas de `harness*()` dans le code de production. Les tests passent par le graphe (`DemoGraph` remplaçable) et par des accesseurs de `src/test`.
- Un état unique observable par écran (`ViewModel` + `LiveData`) ; l'activité ne détient plus de champs de domaine.
- Aucune opération disque ou réseau sur le fil d'interface : un `ExecutorService` partagé, résultats postés au fil d'interface.
- Dépendances nouvelles minimales, toutes AndroidX/Material : `appcompat`, `fragment`, `lifecycle-viewmodel`/`livedata`, `preference`, `documentfile`, `activity` (résultats d'activité). Pas de Hilt, pas de Room, pas de bibliothèque de réseau.

## 4. Écrans et parcours

1. **Accueil / projet** : au premier lancement, copie d'un projet d'exemple (Java, Kotlin, Lua, XML, JSON, SQL) dans l'espace privé ; « Ouvrir un dossier » (SAF) ; derniers projets.
2. **Éditeur** : onglets de fichiers (modifié = point), arborescence dans le tiroir, barre d'état (ligne:colonne, langage, encodage, fins de ligne, état LSP), recherche et aller-à intégrés (déjà dessinés par la vue), annuler/rétablir, enregistrer (et enregistrement automatique à l'arrêt).
3. **Serveurs de langage** : indicateur de connexion cliquable ; écran « Serveurs » listant les serveurs connus (démo, EmmyLua, serveur externe : commande, arguments, racine) avec journal de trafic repliable ; redémarrage ; erreurs lisibles.
4. **Navigation et refactorisation** : le menu de débordement de la vue propose définition, aperçu, déclaration, implémentation, type ; l'hôte implémente `NavigationListener` : ouverture du fichier cible dans un onglet, `onExternalEdits` qui écrit les autres fichiers (renommage multi-fichiers, correctifs par commande) avec un écran de confirmation listant les fichiers touchés et un « annuler tout » (instantané des fichiers avant écriture).
5. **Problèmes** : feuille ou onglet listant les diagnostics de tous les fichiers ouverts (navigation vers l'erreur).
6. **Mesures** : le panneau actuel (première coloration, coût de frappe, trame), journal copiable, déplacé dans un écran « Développeur » masquable.
7. **Assistant IA** : activable dans les préférences ; en debug le faux backend, sinon la clé de l'utilisateur ; démonstration de l'application d'une correction en une annulation.
8. **Réglages** : thème (système, clair, sombre, noir pur, couleurs dynamiques sur Android 12+), taille de police, fins de ligne par défaut, enregistrement automatique, style des popups (démonstration de l'API de style), langues des libellés (`PopupStrings`).

## 5. Données et robustesse

- **Fichiers** : écriture atomique (fichier temporaire puis renommage), protection contre l'écrasement si le fichier a changé sur le disque (comparaison de la date de modification), détection et conservation de l'encodage et des fins de ligne d'origine, avertissement pour les fichiers binaires ou plus gros que le seuil du mode « gros fichier ».
- **Cycle de vie** : état des documents non enregistrés restauré après un processus tué (brouillons dans le cache de l'app, nettoyés à l'enregistrement) ; curseur, défilement, plis et zoom restaurés par `EditorView` (voir l'audit de l'état sauvegardé).
- **Serveurs** : lancement hors fil d'interface, délai d'expiration, redémarrage avec reprise des documents ouverts, arrêt propre à la destruction ; aucun serveur lancé sans action explicite ou préférence.
- **Erreurs** : une seule voie d'affichage (barre de message) et de journalisation (`CrashJournal`), jamais de `Toast` isolé ; plantage précédent proposé au démarrage (le comportement actuel, nettoyé).
- **Sécurité** : clé d'IA dans `EncryptedSharedPreferences` (ou Keystore), jamais dans le journal ni dans les sauvegardes ; `allowBackup=false` ; pas de fichier exporté sans le fournisseur de fichiers.
- **Performance** : projets volumineux (arborescence paresseuse), ouverture du gros fichier (52 000 lignes) sans bloquer, mesure de démarrage à froid consignée.

## 6. Interface et accessibilité

- Fichiers de mise en page XML + ViewBinding, ressources de chaînes (français par défaut, anglais), dimensions, icônes vectorielles.
- Material 3 : `MaterialToolbar`, `NavigationView` dans `DrawerLayout`, `BottomSheetBehavior` pour les mesures, `Snackbar`, couleurs dynamiques en option, bord à bord (edge-to-edge) avec gestion des encarts.
- Variantes : portrait, paysage, tablette (arborescence fixe à gauche au-delà de 600 dp), mode multi-fenêtre.
- Accessibilité : descriptions de contenu, ordre de focus, cibles de 48 dp, contrastes vérifiés, prise en charge du clavier matériel (raccourcis : enregistrer, rechercher, aller à la ligne, onglet suivant).

## 7. Stratégie de test

- **Unitaires JVM** : `domain/`, `data/` (écriture atomique, détection d'encodage, fins de ligne), `LanguageRegistry`, `ServerCatalog`.
- **Robolectric** : conserver les ITs existants et les migrer d'un `RobolectricHarness` couplé aux `harness*()` vers le graphe `DemoGraph` ; chaque IT migré doit rester vert avant et après (méthode ci-dessous).
- **Serveur de test** : `DemoLanguageServer` devient un composant de test partagé (`src/testFixtures` ou source set `debug`) ; le serveur factice réaliste du premier agent (complétion avec `filterText`, imports automatiques, correctifs par commande, `applyEdit`) y vit aussi et sert au scénario de bout en bout de l'écran.
- **Bout en bout** : un scénario instrumenté ou Robolectric : ouvrir un projet, taper `import`, accepter une complétion qui ajoute un import, aller à la définition dans un autre fichier, renommer sur plusieurs fichiers, annuler tout.
- **Captures** : `GoldenFramesIT` et `ScreenshotIT` régénérés après relecture visuelle des différences.
- **Qualité** : checkstyle et les scripts `scripts/check-*` restent dans la CI ; ArchUnit : règles « l'UI ne dépend pas de `data` directement », « pas de `harness*` dans `src/main` ».

## 8. Phases

| Phase | Contenu | Livrable vérifiable | Taille |
|---|---|---|---|
| 0 | Préparer : figer la base (tests verts, goldens à jour), relever les mesures de référence (démarrage, ouverture du gros fichier) | Tableau de mesures dans `docs/` | S |
| 1 | Squelette : `App`, `DemoGraph`, `MainViewModel`, mises en page XML, thème ; `MainActivity` réduite à la coque ; comportement actuel conservé | Tous les ITs verts, `MainActivity` < 300 lignes | M |
| 2 | Fichiers réels : `ProjectRepository`, `DocumentStore`, projets d'exemple, onglets modifié/enregistré, restauration des brouillons | Ouvrir, modifier, enregistrer, rouvrir ; tests d'écriture atomique | M |
| 3 | LSP : `ServerCatalog`, `ServerLauncher`, écran Serveurs, `HostNavigation` (ouverture de fichiers, `onExternalEdits`) | Définition vers un autre fichier ; correctif par commande qui écrit un autre fichier | L |
| 4 | Renommage multi-fichiers avec confirmation et « annuler tout » ; écran Problèmes | Scénario de bout en bout vert | M |
| 5 | Réglages, thèmes, IA configurable, panneau Développeur, accessibilité, variantes d'écran | Captures par variante, contrôle d'accessibilité | M |
| 6 | Nettoyage : suppression des `harness*()`, déplacement du serveur factice, README, `docs/` à jour | ArchUnit vert, CI verte | S |

Chaque phase se termine par : tous les tests verts, un commit par sujet, un patch, une courte note dans `docs/`.

## 9. Critères d'acceptation globaux

1. `MainActivity` < 300 lignes ; aucun `harness*()` dans `src/main` ; aucune opération disque ou réseau sur le fil d'interface (vérifiable par StrictMode en debug).
2. Rotation et processus tué : le document modifié, le curseur, le défilement et l'onglet courant reviennent.
3. Un projet réel (dossier choisi par SAF) s'ouvre, s'édite, s'enregistre sans perte ; fins de ligne et encodage préservés.
4. Les cinq cibles de navigation LSP fonctionnent depuis le menu de débordement avec le serveur de test ; un renommage sur plusieurs fichiers s'applique, se confirme et s'annule d'un bloc.
5. Les ITs existants (ou leurs équivalents migrés) passent ; aucun test supprimé sans remplaçant.
6. Démarrage à froid et ouverture du gros fichier : pas de régression par rapport aux mesures de la phase 0.
7. L'APK de démonstration reste une preuve d'intégration minimale : dépendance de production à `:editor` seul (plus AndroidX/Material), documentée dans la README.

## 10. Risques et décisions à prendre

- **Taille de la migration des tests** : `RobolectricHarness` (1886 lignes) et les ITs dépendent des méthodes `harness*()`. Prévoir la phase 1 pour introduire `DemoGraph` AVANT de supprimer quoi que ce soit. Sinon la refonte casse le filet de sécurité.
- **Serveurs réels** : jdtls et kotlin-language-server ne se lancent pas simplement sur Android. Décision : la démo ne les embarque pas ; elle propose un serveur externe configurable (commande + arguments, p. ex. via Termux ou une connexion socket) en plus du serveur de démonstration et d'EmmyLua.
- **Stockage** : SAF est lent et sans chemin réel ; certains serveurs veulent un chemin de système de fichiers. Décision : projets d'exemple dans l'espace privé (chemin réel), dossiers SAF en lecture/écriture sans LSP externe au départ.
- **APK arm64 seul** : conserver, ou ajouter x86_64 pour l'émulateur ? À trancher selon l'usage (la demande actuelle est arm64).
- **Compatibilité des API de pigma** : la démo doit suivre l'API publique ; si une API manque (par exemple appliquer les édits externes en une transaction annulable), l'ajouter à `:editor` plutôt que de la contourner dans la démo.

## 11. Questions à trancher avant de commencer

1. Les projets d'exemple doivent-ils inclure un vrai projet Java/Kotlin multi-fichiers pour démontrer le renommage et la navigation entre fichiers ?
2. Veux-tu garder le panneau de mesures visible par défaut, ou le déplacer dans un écran « Développeur » ?
3. Un serveur externe configurable (socket ou commande) est-il souhaité dès la phase 3 ?
4. Le thème dynamique (Android 12+) et le mode noir pur sont-ils voulus ?
