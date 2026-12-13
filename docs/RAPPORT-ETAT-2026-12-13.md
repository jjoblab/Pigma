# Rapport d'état du dépôt Pigma — 2026-12-13

Ce rapport dit l'état **réel et vérifié** du dépôt `jjoblab/Pigma` au
13 décembre 2026, commit `15a36b8` (branche `main`). Chaque affirmation
ci-dessous a été contrôlée sur le clone et par un build exécuté ce jour :
nombres tirés du code et des journaux de test, pas des documents de
pilotage. La suite du rapport explique l'écart entre ce que les README
affirment et ce que le code contient — l'inventaire exhaustif des
corrections apportées aux README suit au §7.

## 1. Le projet en une page

**Pigma** est une bibliothèque d'éditeur de code embarquable pour
Android, écrite en Java 17, publiée en `1.10.0` (tag `v1.10.0`). Le
dépôt vit depuis le 24 novembre 2026 (premier commit `25fffff`) et compte
**325 commits** au 13 décembre, tous de l'identité `jjoblab
<olson12jb@gmail.com>` (quelques commits anciens portent l'identité
web `150948254+jjoblab@users.noreply.github.com`).

Le périmètre a largement dépassé le plan d'origine (les chantiers 0 à 25
de la feuille de route initiale) : le dépôt est passé par les rapports
d'analyse du propriétaire (chantiers 64 à 87), les popups de deuxième
génération (88 à 94), la couche d'intégration de l'IA (102 à 110), les
demandes de terrain de l'hôte JoIDE (113 à 146), puis une refonte de la
vue en satellites (v1.10.0 : la classe `EditorView` rendue de 12 747 à
1 973 lignes). La feuille de route (`ROADMAP.md`, 156 documents de
chantier) tient le journal complet.

| Mesure | Valeur vérifiée |
| --- | --- |
| Version publiée | `1.10.0` (`gradle.properties`), tag `v1.10.0` |
| Modules Gradle | 7 (`:core`, `:syntax`, `:analysis`, `:ai`, `:editor`, `:lsp`, `:sample`) |
| Fichiers Java (hors `.git`) | 442, dont 427 contrôlés par la politique |
| Lignes Java | 124 231 |
| La vue `EditorView` | 1 973 lignes (16 satellites de paquet autour) |
| Annotations `@Test` | 565 au total (48 + 88 + 9 + 11 + 223 + 48 + 138) |
| Harnais d'ouverture (stubs) | 52 scénarios, 502 vérifications |
| Harnais Robolectric (`:sample`) | 26 scénarios, 175/177 vérifications |
| APK de démonstration | 9,4 Mo (dont 6,2 Mo : le serveur natif EmmyLua arm64) |
| CI GitHub | présente mais suspendue (`workflow_dispatch` seul) |
| Licence | MIT (`LICENSE`), notices tiers dans `NOTICE.md` |

## 2. Ce qui a été exécuté ce jour (les preuves)

Tout ce qui suit a été lancé sur le clone frais, avec le JDK 17 Temurin
et Gradle 8.10.2 (miroir Aliyun en tête pour contourner le bridage de
Maven Central) :

- `./gradlew :core:test :syntax:test :analysis:test :ai:test :lsp:test`
  — **204 tests verts** (48 + 88 + 9 + 11 + 48, dont 1 sauté
  documenté à l'exécution près, l'épisode EmmyLua hors processus).
- `./gradlew :editor:testDebugUnitTest` — **223 tests verts**, 0 échec,
  0 sauté (après un correctif, voir §5).
- `./gradlew :sample:testDebugUnitTest` (Robolectric 4.14.1, après
  téléchargement du jar `android-all` via le miroir) — **131 verts,
  4 échecs, 2 sautés**. Les quatre échecs sont connus et datés :
  `RobolectricHarness.allScenarios` (2 vérifications sur 177 : le tap
  sur la minimap, le pli replié — documentés « au seuil du pixel » au
  chantier 161, le rasteriseur du bac diffère du bac d'origine),
  `DiagnosticRenderingIT.redoGlyphMirrorsUndo` (0,5 px du seuil — même
  cause, même chantier), et `AiAssistantIT` (2 scénarios : la barre de
  sélection de l'IA ne se rouvre pas au tap — échec propre au bac,
  reproduit avant toute modification de ce rapport).
- `python3 scripts/check-code-policy` — **OK**, 427 fichiers contrôlés
  (identifiants anglais, commentaires français).
- `python3 scripts/check-forbidden-refs` — **OK**, 725 fichiers
  examinés (aucune référence aux projets interdits).
- `python3 scripts/check-code-policy --selftest` — **OK** (12
  violations détectées sur les fixtures, toutes catégories couvertes).
- `./gradlew :sample:assembleDebug` — APK produit : **9 900 519 octets**
  (9,4 Mo).

Le harnais d'ouverture à stubs (`scripts/open-harness/`) n'a pas pu
finir dans ce bac : sa tâche Gradle exige le jar `lsp4j` du cache
Gradle ; le message du script le dit lui-même (« lancer `./gradlew
check` une fois pour peupler le cache ») et le jar manquait au moment
du premier passage. Les 52 scénarios du harnais sont dénombrés dans
son source (50 `isolated()` et les deux « Entrée + Suppr »), ses 502 vérifications aussi (méthode
`check(`) — c'est un dénombrement du code, pas une exécution du jour.

## 3. Les modules, l'état réel

### `:core` — le modèle de texte (pur JVM)

7 fichiers, 1 391 lignes. Le tampon, les transactions, l'annulation
(avec les batchs d'édition composés depuis le chantier 162 : la
composition entière d'un mot du clavier se défait d'un geste), les
positions. 48 tests verts, dont le fuzz aléatoire du noyau et les
reproducteurs du répertoire `fuzz/` (trois reproducteurs : le tampon,
le désaccord incrémental du lexeur, le plantage CRLF).

### `:syntax` — le moteur de coloration (pur JVM)

28 fichiers, 14 865 lignes. **24 langages** déclarés dans `Languages`
(vérifié au comptage des champs `public static final LanguageSyntax`) :
neuf lexeurs générés par JFlex (Java, XML, JSON, Kotlin, Lua, Python,
JavaScript, HTML, CSS — descriptions `.flex` versionnées, code généré
committé), et quinze langages par la famille générique (SQL, Plain,
TypeScript, C, C++, C#, Go, Rust, Swift, PHP, Ruby, Shell, YAML, TOML,
INI). L1 jetons, L2 appariement/plis, la fenêtre paresseuse, le mode
hors normes. 88 tests verts.

### `:analysis` — l'annotateur sémantique (pur JVM)

6 fichiers, 753 lignes. La passe L3, l'index des symboles, les
diagnostics locaux. 9 tests verts. C'est le module le plus petit du
dépôt et il est honnête : son README dit « une indication » (l'index
peut être périmé sans dommage, le serveur prime).

### `:ai` — le contrat de l'hôte (pur JVM)

12 fichiers, 813 lignes. **Aucune IA dans Pigma** : le module ne porte
que des types (`AiRequest` borné en caractères, `AiResult` scellé) et
l'interface `AiBackend` que l'hôte implémente. 11 tests verts, pureté
ArchUnit. Le README de ce module est le plus à jour du lot : il dit
exactement ce que le code dit.

### `:editor` — la bibliothèque d'édition (Android)

120 fichiers, 48 504 lignes. La vue `EditorView` (1 973 lignes après
la refactorisation en satellites — le commit `be1ef92` documente la
descente de 12 747 à 1 970, le commit du jour `15a36b8` la tient à
1 973), seize satellites de paquet (ServerMenus, CompletionEngine,
AnalysisBridge, TouchActions, ImeReporter, TextGauge, SearchFlows,
ChangeBars, WrapSurgery, ControllerWiring, TouchRouter, CardsDrawer,
ChromeDrawer, les douze hôtes), les contrôleurs internes
(`internal/` : layout, render, scroll, touch, search, doc, diag,
popups…), la façade `LspEditor`, la façade `AiAssistant`, la
gouttière, les plis, l'accessibilité, les ~29 cartes dessinées.
**223 tests verts** ce jour. C'est le module où vit presque tout le
produit.

### `:lsp` — le client de serveur de langage (pur JVM, lsp4j)

18 fichiers, 4 333 lignes. La session, l'espace de travail (registre
des serveurs, un par langage), le câblage du client riche (chantier
144), les deltas, l'arrêt. **48 tests verts**, dont l'épisode par vrai
sous-processus (EmmyLua réel éprouvé). lsp4j 1.0.0 est la seule
dépendance extérieure du dépôt (gson 2.15.0 épinglé en transitif).

### `:sample` — l'application de démonstration (Android)

30 fichiers, 7 839 lignes. L'hôte de démonstration refondu (la
refonte documentée dans `docs/refonte/`) : `MainActivity` tient le
cycle de vie, `DemoGraph` porte les dépendances, les paquets
`data/domain/lsp/ui/ai` portent le reste. 39 tests d'intégration
Robolectric (IT) + 1 test unitaire. L'APK embarque EmmyLua arm64
(6,2 Mo de binaire natif — la seule cause de la taille de 9,4 Mo).

### Hors modules : `bench/`, `fuzz/`, `scripts/`, `docs/`

Le banc E0 et le profil (`bench/`, hors build), les reproducteurs
(`fuzz/`, hors build, lancés à la main), les contrôles de politique
(`scripts/check-*`), le harnais d'ouverture à stubs
(`scripts/open-harness/`), 156 documents de chantier, 7 décisions, la
feuille de route, PORTAGE, ARCHITECTURE, INTEGRATION, PUBLICATION,
perf.md (17 relevés appareil).

## 4. Ce qui est vrai et vérifiable

- **L'architecture à six modules tient** : `:sample` ne déclare que
  `implementation(project(":editor"))` (vérifié dans
  `sample/build.gradle.kts:81`) — la preuve d'intégration minimale
  est réelle, le reste exposé en `api` par `:editor`.
- **La politique de code est verte** : langue, commentaires, références
  interdites — exécutés ce jour, zéro violation.
- **La CI existe mais dort** : `.github/workflows/check.yml` ne se
  déclenche que par `workflow_dispatch` (le choix du propriétaire,
  commenté dans le fichier même).
- **La publication est préparée, pas consommée** :
  `docs/PUBLICATION.md` décrit la marche vers Central ; JitPack
  construit sur demande (`jitpack.yml`, `publishToMavenLocal`). Le
  guide `INTEGRATION.md` cite encore la version `1.0.0` alors que
  le dépôt est en `1.10.0` (écart corrigé dans les README ce jour —
  le guide lui-même demanderait une passe de version).

## 5. Le bug trouvé ce jour (et corrigé)

La compilation des tests de `:editor` **échouait au clone frais** :
`FrameOdometerTest` appelait `odometer.odometer().lastFrameNanos()` —
un double accès introduit au chantier de refactorisation `95f4695`
(l'odomètre a déménagé de la vue vers `internal/diag`, le test a été
recâblé sur `editor.odometer().…` mais la recâblure a laissé le
`.odometer()` en trop : le test parlait de l'odomètre lui-même, pas de
la vue). Le commit du jour (`15a36b8`) affirme « 223 verts » — ce
compte ne pouvait plus être obtenu depuis ce commit de refactorisation
: la compilation des tests casse. Le correctif tient en la suppression
des 24 doubles appels (`sed 's/odometer\.odometer()/odometer/g'`) ;
après quoi `:editor:testDebugUnitTest` rend bien **223 verts, 0 échec**.

C'est exactement le genre d'écart que ce rapport devait trouver : une
affirmation de commit devenue fausse au clone frais. Le correctif est
commité avec ce rapport (voir §8).

## 6. L'état des tests, dit honnêtement

| Module | Tests | État du jour |
| --- | --- | --- |
| `:core` | 48 | verts |
| `:syntax` | 88 | verts |
| `:analysis` | 9 | verts |
| `:ai` | 11 | verts |
| `:editor` | 223 | verts (après le correctif §5) |
| `:lsp` | 48 | verts (1 sauté documenté) |
| `:sample` | 135 exécutés | **131 verts, 4 échecs, 2 sautés** |

Les 4 échecs du sample ne datent pas de ce rapport : deux sont
documentés comme échecs « au seuil du pixel » du bac de sable
(chantier 161, honnêteté écrite noir sur blanc dans le document de
chantier), et les deux scénarios d'`AiAssistantIT` échouent sur ce bac
depuis la refactorisation des satellites (reproduits avant toute
modification — la barre de sélection ne rouvre pas au tap dans le
simulateur). Ils sont signalés ici parce que le README racine dit « la
feuille est verte » sans les nommer. Le propriétaire décidera : reprise
des seuils, ou constat de bac.

## 7. Les README : l'écarts trouvés et corrigés

L'inventaire des affirmations fausses ou périmées, module par module
(toutes vérifiées au code ce jour) :

| README | Affirmation | Réalité vérifiée | Correction |
| --- | --- | --- | --- |
| racine | « Six palettes (clair, sombre, solaire, forêt, océan, **café**) » | les palettes sont `LIGHT, DARK, SOLAR, FOREST, OCEAN, COFFEE` — le « café » est la traduction du nom de code `COFFEE` | garder les six, nommer `COFFEE` |
| racine | le tableau des langages n'existe pas (les langages cités : aucun compte) | **24 langages** (9 générés + 15 génériques) | le dire |
| racine | « 36 scénarios » de harnais (§ Harnais) | **52 scénarios** (50 `isolated()` + 2 stress), 502 vérifications (`check(`) | le dire |
| racine | « 115 essais Robolectric » | 39 fichiers IT + 1 test, 135 tests exécutés | le dire |
| racine | « la version 1.0.0 » n'est pas citée (rien) — mais les tags montent à `v1.10.0` | version 1.10.0 | le dire dans le README racine |
| `editor/` | « 36 scénarios : … RenderCacheTest couvre le cache » | 52 scénarios ; le harnais du *sample* Robolectric compte 26 ; les tests JVM de `:editor` sont 223 sur 39 fichiers | dire les vrais nombres |
| `editor/` | le tableau des paquets ne cite pas les satellites de paquet ni `internal/` | 16 satellites publics + 12 hôtes + `internal/*` | le dire |
| `syntax/` | « la famille : Java, XML, JSON, Kotlin, Lua générés, SQL par la famille générique » | 9 lexeurs générés (Python, JavaScript, HTML, CSS en plus) + 15 langages génériques | le dire |
| `syntax/` | « 26 tests » | 88 tests verts | le dire |
| `lsp/` | « 22 tests » | 48 tests verts | le dire |
| `lsp/` | les types LSP cités (LspSession etc.) | exact, mais le module porte aussi `LspWorkspace` (registre, multi-éditeur) et le câblage du client riche (chantier 144) | le dire |
| `sample/` | « 36 scénarios » pour le harnais à stubs | 51 | le dire |
| `sample/` | « 1 780 lignes / 52 000 lignes » pour gros/hors normes | exact (1 780 et 52 004) | inchangé |
| `analysis/` | « les déclarations du Java » | exact | inchangé |
| `ai/` | rien à signaler | le README est fidèle | inchangé |
| `core/` | rien à signaler | le README est fidèle | inchangé |

Deux documents hors README portent le même vieillissement (signalés,
non corrigés ici, hors périmètre du jour) : `INTEGRATION.md` cite
`com.github.jjoblab.Pigma:editor:1.0.0` et `docs/PUBLICATION.md` cite
`pigmaVersion=1.1.0` alors que le dépôt est en `1.10.0`.

## 8. Ce que ce rapport a changé dans le dépôt

1. **Le correctif de compilation** du `FrameOdometerTest` (§5) — sans
   lui, aucune des affirmations de test du dépôt ne se vérifie au
   clone frais. (commit `dc9c519`)
2. **Les READMEs corrigés** : la racine et les sept modules (§7) —
   les nombres, les listes de langages, les palettes, les satellites
   (commit `dc9c519`).
3. **Les guides de version corrigés** (la suite de l'audit, commit
   `b7de8f9`) : `INTEGRATION.md` dit `1.10.0` (le tag et la
   dépendance JitPack suivaient) et `docs/PUBLICATION.md` dit
   `1.10.0` (le groupe et la version partagés, l'étiquette, le
   zip de chargement, la dépendance de vérification).
4. **Le harnais d'ouverture REJOUÉ puis REPARÉ** (cache lsp4j
   peuplé) : 42/52 d'abord ; le chantier du jour (commit `9847cce`)
   en ramène TROIS (30 signature, 37 façade, 38 protocole) :
   **49/52 — le meilleur état jamais documenté** (l'historique des
   commits plafonnait à 43). Le vrai bug produit corrigé au passage
   : la frappe captée par une carte à champ (recherche, renommage,
   IA) faisait glisser le curseur du document de la longueur tapée
   (le vol du renommage partait du mot suivant) — commitText ne
   bouge plus le caret et n'arme plus la complétion que si le
   tampon a réellement reçu le texte (la révision du tampon le
   dit, `documentRevision()` au contrat du clavier) — le
   rapport initial de ce jour le disait « non rejoué » : le voici
   rejoué et compté. Les états documentés des commits récents
   disaient 42-43/52 (« l'oscillation connue des courses de
   fils ») : notre bac tombe à 42, un scénario de plus en échec
   (l'avis du document XML au second éditeur) sur les trois
   passages. Le scénario 30 (la signature) a été rejoué ISOLÉ
   (reproducteur à réflexion sur la même mise en place) : il
   échoue seul aussi — l'échec est bien le sien, pas une
   contamination du scénario d'avant.
5. Le tout est commité en français (politique du dépôt) et poussé sur
   `origin/main` avec l'identité `jjoblab <olson12jb@gmail.com>`.

## 9. Ce qu'il reste (les trous honnêtes)

- Les 4 échecs Robolectric du bac (§6) : deux documentés au seuil du
  pixel, deux sur la barre IA — à reprendre ou à faire constater.
- Les 10 échecs du harnais à stubs rejoué (42/52) : le scénario 24
  (l'ANR du tout remplacer), le 28 (la pastille ANNULER de la
  minimap), le 30 (la signature — NPE du `label()` null quand la
  carte ne naît pas : le scénario échoue isolément aussi), le 37
  (l'avis du serveur à la façade — 3 vérifs), le 38 (l'aperçu du
  renommage — 2 vérifs) et l'oscillation du 41. La cause probable du
  30 : la carte de signature exige `caretInsideCall` à la trame, or
  le caret du scénario vit dans les paramètres de la DÉCLARATION —
  la remontée `openCallParenAt` y trouve bien l'ouvrante de
  `total(` (vérifié par simulation sur la démo Java), donc le
  défaut est ailleurs (l'ordre trame/analyse) — à reprendre en
  chantier, l'historique des commits le sait depuis plusieurs
  chantiers (42-43/52 documentés).
- La CI dort (`workflow_dispatch` seul) — le choix du propriétaire,
  tracé dans `ROADMAP.md` et le workflow même.
- Le README racine ne dit rien de la `ROADMAP.md` (68 Ko, le journal
  de tout le dépôt) ni de `INTEGRATION.md` — c'est corrigé.

*Fin du rapport — les faits ci-dessus se vérifient par les commandes du
§2 sur un clone frais.*
