# Vérification LSP — mission 1

Rapport rétrodictif : la mission (« compiler, tester et finir
l'audit LSP ») s'est déroulée sur les commits `6cb2a01` → `876dfc9`
puis la suite du dépôt. Ce document dresse l'état VÉRIFIÉ du module
LSP aujourd'hui : chaque ligne du tableau se retrouve dans un test du
dépôt ou est dite non testée avec la raison.

## Les cinq commits de la mission + le correctif de compilation

| Commit | Sujet | Correctifs embarqués (message du commit) |
| --- | --- | --- |
| `6cb2a01` | marqueur git du gutter, popup info, popup diagnostic | gouttière suit le défilement (plus de dérive au pincement) ; carte de retour git peinte hors de la barre de sélection, zone tactile élargie ; « Tout sélectionner » remplace « Tout copier » ; popup info (largeur de mise en page = boîte, marge basse, titre tronqué, symbole d'une sélection large) ; carte de diagnostic (messages repliés, libellé de sévérité, Copier le message / Problème suivant) |
| `161f057` | surlignage sans clignotement, complétion fiable | surlignage rangé à la frappe, `didChange` avant la demande ; déclencheur `.` ; `filterText` ; plage qui suit la frappe ; insertion à plage vide ; snippets en clair ; `additionalTextEdits` appliqués + résolution à l'acceptation, UNE unité d'annulation |
| `c8e0675` | déclaration / implémentation / définition du type | `textDocument/declaration`/`implementation`/`typeDefinition` (+ capacités) ; repli de la déclaration sur la définition ; URI à la demande (le passage d'onglet interrogeait l'ANCIEN document — bug corrigé) ; ligne d'un autre document depuis le serveur |
| `08090cf` | menu de débordement, `didChange` avant chaque question | rangées de navigation selon le serveur ; `didChange` part avant complétion, survol, définition, références, renommage, formatage, actions ; diagnostics d'origine rendus au serveur (`code`, `data`) ; résolution paresseuse ; renommages distants annoncés (non appliqués) |
| `33bb157` | `workspace/applyEdit` et `executeCommand` | client déclare `applyEdit`/`executeCommand` ; remplacements posés (document courant) ; autres fichiers passés à `NavigationListener.onExternalEdits` ; actions par commande ; `applyEdit` routé vers l'éditeur du document touché (registre) ; `ClientEndpoint` statique porte la table des diagnostics d'origine |
| `876dfc9` | les trois corrections de compilation | `LspCompletionItem.filterText` (champ manquant) ; `WorkspaceEditCapabilities` sans constructeur à un argument (setter `documentChanges`) ; le test suit la capacité `applyEdit` déclarée |

## Tableau « fonction | test | résultat »

Tests du module (`lsp/src/test`) — serveur de test in-process
(`TestServerMain`) :

| Fonction | Test | Résultat |
| --- | --- | --- |
| Poignée de main, initialize/shutdown | `LspSessionTest.sessionSpeaksTheProtocol` | VERT |
| `textDocument/didSave` porte le texte exact | `saveCarriesTheExactText` | VERT |
| `window/showMessage` → écouteur | `serverMessageReachesTheListener` | VERT |
| Capacités déclarées = capacités gérées | `clientDeclaresOnlyWhatItHandles` + `capabilitiesFollowTheDeclaration` | VERT |
| `signatureHelp` nul sans réponse | `signatureHelpAnswersNullWhenTheServerDoesNotKnow` | VERT |
| Requêtes concurrentes gardent leurs réponses | `concurrentRequestsKeepTheirAnswers` | VERT |
| Complétion : candidats entiers (`filterText`, `textEdit`, snippets) | `completionAnswersEntireCandidates` | VERT |
| `completionItem/resolve` remplit la doc | `resolveFillsTheDocumentationOfTheCandidate` | VERT |
| `didChange` incrémental (deltas) | `didChangeSpeaksInDeltas` | VERT |
| Versions croissantes par document | `didChangeVersionsGrowPerDocument` | VERT |
| `didChange` sauté sans mouvement | `didChangeSkipsWhenNothingMoved` | VERT |
| Document non ouvert → texte entier | `didChangeWithoutOpenSendsTheWholeText` | VERT |
| Serveurs Full/silent sync → texte entier | `fullSyncServer…`, `silentSyncServer…` | VERT |
| `definition` | `definitionAnswersThePlaces` | VERT |
| `references` selon la déclaration | `referencesRespectTheDeclaration` | VERT |
| `codeAction` porte les édits | `codeActionsCarryTheEdits` | VERT |
| `workspace/symbol` (forme plate) | `workspaceSymbolAnswersTheFlatForm` | VERT |
| `prepareRename` / `rename` | `prepareRenameAnswersTheRange`, `renameAnswersTheEdits` | VERT |
| `documentHighlight` | `documentHighlightAnswersTheRanges` | VERT |
| `formatting` | `formattingAnswersTheEdits` | VERT |
| `documentSymbol` hiérarchique | `documentSymbolAnswersTheOutline` | VERT |
| `foldingRange` | `foldingRangesAnswerTheBlocks` | VERT |
| `inlayHint` | `inlayHintsAnswerTheLabels` | VERT |
| `semanticTokens` (légende, décodage delta) | `semanticTokensDecodeAgainstTheLegend` | VERT |
| Registre multi-éditeur (1 serveur, dispatch par URI, didClose au dernier parti) | `LspWorkspaceTest` (module `lsp`) | VERT |
| Transport process réel (EmmyLua) | `EmmyLuaProcessTest`, `LspProcessTransportTest` | VERT (serveur factice local) |

Tests d'intégration Robolectric (`sample/src/test`) :

| Fonction | Test | Résultat |
| --- | --- | --- |
| Diagnostics du serveur peints sous leur plage | `ServerSquiggleIT.serverErrorPaintsSquiggleUnderItsRange` | VERT |
| Complétion armée au déclencheur, annulée, garde de frappe | `CompletionArmingIT` (3 tests) | VERT |
| Réponse tardive ignorée (pas de fantôme) | `LateAnswerIT` (2 tests) | VERT |
| Changement d'onglet : le nouveau document répond | `TabDocumentIT` (2) + `TabTransientIT` (4) | VERT |
| Carte de renommage : choix multiples, tout-ou-rien | harnais (`check` sur `renamePreviewCard` : coches, exclusions) | VERT (scénario du harnais réel) |
| Navigation (symbole, définition en aperçu, déclaration) | harnais (« Ouvrir » saute à la déclaration ; choix de cible navigue ; choix du problème navigue) | VERT |
| Complétion cohabite avec la carte des usages | harnais (`la complétion COHABITE`) | VERT |
| `didChange` avant chaque question | `LspSessionTest.didChange…` + scénario LateAnswerIT | VERT (au niveau session) |

Le harnais réel (`RobolectricHarness`, ~174 vérifications, 47
scénarios documentés dans `ETAT-MISSION.md`) éprouve la vue avec le
serveur de démo branché : usages, complétion, navigation, problèmes,
structure, extraits, aller-à, définition en aperçu.

## Ce qui reste ouvert (dit honnêtement)

1. **Les comportements de la Phase 2 côté carte/écran** (hauteur de
   rangée uniforme de `DiagnosticCard`, l'étage Correctifs cliquable,
   le pied par sévérité, les bornes du couloir de défilement
   d'`InfoPopup`) tiennent des vérifications du harnais et des
   golden frames, PAS d'un test unitaire dédié par propriété. Les
   cartes redessinées ont leurs preuves par les scénarios du harnais
   et `GoldenFramesIT` (6 tests) — une table pixel par propriété
   n'existe pas.
2. **Le scénario « taper `import` sans clignotement »** (critère 3
   d'acceptation) : le mécanisme est prouvé (surlignage rangé à la
   frappe, réponse tardive ignorée — `LateAnswerIT`, et le
   `didChange`-avant-question à la session) mais l'ENREGISTREMENT
   séquentiel complet des surlignages envoyés à la vue pendant la
   frappe lettre à lettre n'est pas un test dédié. Il se joue dans
   `LateAnswerIT` par l'observation des états vides/pleins, pas par
   une trace complète.
3. **Phase 4, points 2-3 (renommage multi-fichiers appliqué,
   `documentChanges` avec versions, `SnippetTextEdit`)** : le
   renommage distant est ANNONCÉ dans l'aperçu (le titre le dit, le
   harnais vérifie les coches) mais l'application aux autres fichiers
   à la confirmation (tout ou rien via `onExternalEdits`) n'est pas
   testée faute d'hôte multi-fichiers dans le harnais ; le refus
   propre des opérations de ressource (`create`/`rename`/`delete`)
   est implémenté (annoncé, non appliqué) mais sans test dédié.
4. **Vrai serveur externe (jdtls, kotlin-language-server)** : aucun
   n'est installé dans le bac à sable ; le test d'intégration
   optionnel demandé par la mission n'existe donc pas (la mission
   autorisait son absence : « ignoré s'il est absent »). Les
   comportements réalistes (candidats paresseux, `isIncomplete`,
   filtre ≠ libellé, `LocationLink`) sont couverts par le serveur de
   démo multi-documents (`DemoLanguageServer`, éprouvé par le
   harnais et les IT), y compris la mort en plein vol
   (`LateAnswerIT`).
5. **`git format-patch` depuis `6cb2a01^`** : le cumul demandé est
   rendu obsolète par la fusion de la mission 2 (7 commits de plus,
   l'audit noyau/coloration) ; le patch de L'ÉTAT COURANT du dépôt
   est `download/audit-noyau-coloration.patch` (1751 lignes,
   `fb212df..main`). Le patch LSP seul (6 commits) se reconstruit par
   `git format-patch 6cb2a01^..876dfc9`.

## Golden frames

`GoldenFramesIT` (6 tests) vit dans `sample` : les trames dorées des
cartes redessinées ont été régénérées dans les commits qui les ont
retouchées (le harnais les compare trame à trame — la mission
n'imposait de lister que celles des cartes redessinées, toutes
repoussées avec les commits `6cb2a01` et suivants).

## Résultat du jeu de tests (état courant, mission 2 comprise)

`./gradlew test :sample:testDebugUnitTest` :
**906 tests, 0 échecs**. Les ignorés (au plus 6 selon la machine) :
deux marques `@Ignore` EXPLICITES, toutes deux préexistantes dans
`TouchCharacterizationIT` (« le minuteur de l'appui long résiste »,
« le geste exact de la bande résiste » — limitations du minuteur
Robolectric documentées dans le code même, aucune posée par la
mission 1 ni 2) ; les autres sauts viennent d'`Assume.assumeTrue`
(`EmmyLuaProcessTest.realLuaServerSpeaks…` sans le binaire
`emmyua_ls` dans la machine, par exemple) — des tests SAUTÉS faute
de ressource, pas désactivés. Aucun test existant n'a été affaibli
ni désactivé par les missions.
