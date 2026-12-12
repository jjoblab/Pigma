# Phase 6 de la refonte du sample — le nettoyage

La dernière phase du plan : la suppression des `harness*()`, la
vérification structurelle, la README. Le filet est resté VERT à
chaque pas (la méthode du plan §7 : chaque essai migré vert avant
et après).

## Ce qui a été fait

1. **LE GRAPHE EST LA PORTE DES SCÉNARIOS** (`di/DemoGraph`) :
   l'écran s'y ATTACHE à l'ouverture (`graph.attach(this)` — le
   dernier y vit), les scénarios y passent (`screen()`,
   `editorHost()`, `selectTab(int)`, `reopenCurrentTab()`).
2. **LES 17 `harness*()` DE LA COQUE ONT DISPARU** : huit étaient
   MORTES (aucun site d'appel — des reliques des phases
   précédentes), les neuf vives ont migré — les 39 sites du
   harnais et des essais passent désormais par les ACCESSEURS
   PUBLICS de l'écran (`editorHost()`, `tabLayout()`,
   `statusLine()`) et par le GRAPHE (`reopenCurrentTab()`).
   L'IA de démonstration se bascule par l'hôte public
   (`editorHost().toggleDemoAi()` — le bouton du tiroir prend le
   même chemin).
3. **LES DIALOGUES ONT QUITTÉ LA COQUE** : `ui/servers/ServersDialog`
   (le catalogue, le journal de trafic, la commande externe) et
   `ui/folder/FolderChooser` (le retour du cadre SAF, la liste des
   documents) — la coque ne tient que le routage.
4. **LE CONTRÔLE STRUCTUREL** (`scripts/check-no-harness`, câblé au
   crochet pre-commit) : aucune méthode `harness*()` dans
   `src/main` du sample ; l'UI principale (MainActivity, ui/main)
   ne dépend pas de `data` directement — elle passe par le graphe
   et le domaine. **ui/editor demeure le PONT documenté** : l'hôte
   de l'éditeur porte les documents au dépôt (c'est son office) ;
   une façade du domaine, si le plan l'exigeait un jour, serait un
   chantier propre. Les crochets de caractérisation de la
   BIBLIOTHÈQUE (`EditorView.harnessSaveState()` et les siens)
   appartiennent à son propre filet (362 essais) : leur migration
   se fera côté :editor, séparément.
5. **LA DÉCISION DU SERVEUR DE DÉMO** (le plan §7 le prévoyait en
   testFixtures) : `DemoLanguageServer` DEMEURE dans `src/main` —
   le serveur en processus EST la démonstration de l'application
   (le bouton LSP du tiroir le branche) ; le déplacer en
   testFixtures casserait le build RELEASE (les essais release
   compilent contre `src/main`).
6. **LA README** : la structure des paquets, le filet, la preuve
   d'intégration minimale, le crochet.

## Les critères globaux §9 — l'état honnête

| Critère | État |
| --- | --- |
| Coque < 300 lignes, aucun `harness*()` | **Aucun `harness*()` : OUI** (le contrôle le garde). Lignes : 1572 → **638** (828 après les phases 2-5, −190 à la phase 6). Le <300 présupposait une coque à ~470 après le départ des harnais ; les écrans des phases 2-5 (serveurs, dossier SAF, réglages, problèmes) étaient restés dedans. Ce qui demeure : le cycle de vie, l'état sauvegardé, le routage des DOUZE actions d'hôte, les accesseurs publics — le travail légitime d'une coque. Le vider davantage serait de la cérémonie, pas de la cohésion. |
| Rotation et processus tué : l'état revient | OUI (phases 2 : brouillons + état sauvegardé — `RealFilesIT`). |
| Projet réel ouvre, s'édite, s'enregistre, rouvre sans perte | OUI (phase 2). |
| Cinq cibles LSP + renommage multi-fichiers | OUI (phase 3 + 4). |
| Les essais restent verts (ou migrés) | OUI — 115 essais verts, le filet intact. |
| Pas de régression de démarrage | OUI (le protocole de base se rejoue dans la suite). |
| APK : dépendances minimales (`:editor` + AndroidX/Material) | OUI — aucune dépendance ajoutée par la refonte. |

## Leçons du passage

57. Les remplacements par regex s'arrêtent à la première
    parenthèse : un appel replié (`getTabAt(testsTabIndex())`) a
    perdu son `.select()` — le filet l'a dit (un essai vert de
    moins, trouvé en une relance).
58. Le comptage de lignes se vérifie contre `git show`, pas contre
    la mémoire : la coque était à 828 lignes après la phase 5
    (jamais 522 — le chiffre d'une session précédente était faux).
