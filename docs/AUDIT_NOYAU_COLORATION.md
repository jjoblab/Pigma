# Audit du noyau et de la coloration — mission 2

Branche : `audit-2` (rebasée puis fusionnée sur `main`).
Portée : `core`, `syntax`, `editor` (hors `lsp/` et `editor/.../lsp/`,
touchés par l'agent parallèle ; aucun des correctifs ci-dessous n'y
touche). Code, commentaires et messages de commit en français.

## Les trois bugs

### Bug 1 (grave) : plantage en éditant au milieu d'un `\r\n`

**Reproduction** (`ReproCrlfCrash`, rejouée avant correctif) :
`TextBuffer.create("a\r\nb\r\nc")` + `SyntaxDocument` + `insert(2, "x")`
(entre le `\r` et le `\n`) →
`IllegalStateException: negative removed lines: -1` depuis
`SyntaxDocument.textChanged` (remontait à l'appelant : les écouteurs
suivants jamais notifiés, les structures désynchronisées).

**Cause** : `removedBreaks = insertedBreaks - (count - oldCount)`
suppose que les lignes ne naissent que des sauts du texte inséré.
Or `TextBuffer` tient les terminateurs ATOMIQUES (`\r\n` = UNE fin,
`updateLineStarts` gère les paires coupées/soudées aux deux bords de
l'édition) : insérer entre `\r` et `\n` dédouble le début de ligne
(une ligne de plus sans AUCUN saut inséré) ; retirer le `\n` d'une
paire ou souder le `\r` de queue au `\n` qui suit fond des débuts.
La formule dérive alors de ±1 et lève.

**Correctif** (`SyntaxDocument.textChanged`) :
1. Le déficit (`removedBreaks < 0`) s'absorbe en ÉLARGISSANT la zone
   d'une ligne du bord fautif — amont quand un `\r` précède `start`,
   aval quand un `\n` suit la zone insérée : le lexage repart sur des
   bornes de paire sûres.
2. La taille de la zone neuve suit l'IDENTITÉ EXACTE
   `insertCount = count - oldCount + removeCount` (le tableau final
   porte le compte réel des lignes du tampon, la queue glisse sous la
   zone) : plus aucune heuristique à deviner — les paires CRLF des
   bords y tombent d'elles-mêmes.
3. Garde `first >= lines.length` (édition au-delà du préfixe réel).
4. `StructureDocument.edit` tenait le MÊME compte faussé (même
   plantage constaté par sonde) : même correctif (élargissement +
   identité).
5. Robustesse des écouteurs (`TextBuffer.replace`) : l'exception d'un
   écouteur se consigne (stderr) et les SUIVANTS restent notifiés —
   choix documenté dans le code : le tampon finit son édition cohérent,
   seul l'écouteur fautif vit avec son état périmé jusqu'à la prochaine
   remise à plat.
6. Côté éditeur : le curseur ne se pose JAMAIS entre `\r` et `\n`
   (la paire est insécable à la pose) — `caretTo` (les flèches y
   passent par `moveCaret`) et `offsetNearest` (le tap) glissent d'un
   cran, `SelectionState.outsidePair` porte la règle, et la
   RESTAURATION d'état (`onRestoreInstanceState`) respecte la paire
   (un état sauvé peut porter un curseur intercalaire si le document
   a bougé entre les deux).

**Tests** : `CrlfBoundaryTest` (syntax : le plantage du relevé, la
paire retirée entière, le `\r` seul retiré, l'insertion devant la
paire, la soudure au bord droit, la coupure à grande échelle, la
structure au correctif) ; `CoreFuzzTest.aFaultyListener…` (core : la
chaîne survit à l'écouteur fautif) ; `CaretOutsidePairIT` (sample :
le curseur hors intercalaire sur le vrai cadre).

**Vérification finale** : `ReproCrlfCrash` → `OK, lignes=4` ;
le cas échoue sans le correctif (test JUnit permanent).

### Bug 2 : coloration incrémentale ≠ coloration complète

**Reproduction** (`MinimalIncrementalMismatch`, rejouée avant
correctif) : JAVA base `"\n/*\n*/"`, suppression `[0,3)` → le texte
devient `"\n*/"` : complet = deux jetons opérateurs, incrémental = un
jeton de commentaire (état périmé). KOTLIN : même famille.

**Cause** : la boucle de reprise de `textChanged` comparait l'état de
fin de la PREMIÈRE ligne de la zone (`oldFirst`) pour déclarer la
convergence. Après une suppression multi-lignes, la queue conservée
prolonge l'ancienne DERNIÈRE ligne de la zone (`first + removeCount -
1`) : la convergence se déclarait trop tôt, la queue repartait d'un
état périmé.

**Correctif** : l'état de l'ancienne dernière ligne se capte AVANT
`restructure` (le tableau glisse dessous : lire après levait
`IndexOutOfBounds` — le cas minimal `\na//"` + `replace(0,1,"*/"` l'a
montré) ; la convergence se juge à la DERNIÈRE ligne neuve
(`i == first + insertCount - 1`) contre CET état, et sur l'état
rejoint des lignes suivantes.

**Tests** : `SyntaxIncrementalFuzzTest` (syntax : 10 langages × 300
graines × 15 éditions, portrait incrémental contre complet — 45 000
comparaisons) ; `MinimalIncrementalMismatch` rend OK (5 langages).

**Vérification finale** : `SyntaxIncrementalFuzz` → dix langages OK,
45 000 comparaisons sans écart (avant : écarts sur 6 langages).

### Bug 3 : le diff des barres et la recherche au fil de la trame

**Mesures avant** (JVM du poste, 50 000 lignes / ~1 Mo) :
- `getText` intégral : 1–8 ms ;
- `LineDiffer.lineChanges` : 0,3 ms (0 écart) à ~20 ms (1 ligne
  modifiée), ~5–10 ms (500 lignes) ;
- total à la pause de frappe (250 ms de différé) : **5–25 ms au fil
  d'interface** — un à deux cadres de retard visibles ;
- `getText` 2,5 Mo : ~3 ms.

**Correctifs** :
1. `recomputeChangeStretches` : la pause de frappe prend le texte ET
   la révision au fil de la trame, le DIFF court au fil d'arrière-plan
   (exécuteur mono-fil démon « change-diff »), la publication ne rend
   que si la révision n'a pas bougé (la frappe suivante l'invalide) ;
   le fil s'arrête au détachement ; `changeStretches` volatile.
2. `SearchController.documentText` rend le TAMPPOON directement (le
   chercheur lit caractère à caractère au fil de la vue, celui-là même
   qui édite — aucune course) : la copie intégrale de `getText`
   (1–8 ms par recalcul) ne se paie plus.
3. Bonus découvert en éprouvant : le kick du remplissage de fond ne
   vivait qu'au premier DESSIN — un hôte ouvrant un texte sans trame
   gardait un préfixe vide pour toujours ; `setLanguage` relance le
   fond à l'ouverture.

**Tests** : `ChangeBarsIT` et `GutterChangeBarsIT` suivent la
publication du diff (`harnessAwaitChangeStretches` + pompe du looper
dans les tests) ; `SearchReplaceIT` (voir point 6).

**Mesures après** : le fil de la trame ne paie plus que la copie du
texte + la prise de révision (~1–3 ms mesurés) ; le diff (5–25 ms)
vit au fil d'arrière-plan.

**Les AUTRES copies intégrales** (grep `getText(0,` / `toString()`
dans `editor/` et `internal/`) : une seule subsiste au fil de la
trame — la copie du diff ci-dessus (délibérée : la révision se prend
avec, la publication se garde d'elle). `SearchController` lit le
tampon directement. Rien d'autre sur un chemin chaud.

**La frappe ordinaire ne régressa pas** (`EngineMeasureTest`, le banc
exigé par la mission) : frappe ordinaire **0,03 ms, 1 ligne relue**,
remplissage complet 5,6 ms sur le moteur Java-2000 — la convergence à
la dernière ligne ne paie rien à la frappe d'une ligne (le premier
slot de la zone est aussi le dernier : la sortie immédiate tient).

## Le banc du noyau

`CoreFuzz` (4 000 graines × 40 éditions + annulation/rétablissement
contre modèle) : OK avant l'audit, le banc devient permanent dans
`core/src/test` (`CoreFuzzTest`, 2 000 graines, fronts `\r`, `\n` et
`\r\n` du corpus) — la non-régression du noyau tient désormais au jeu
de tests.

## Tableau « point d'audit | état | test »

| Point | État | Test |
| --- | --- | --- |
| 1. Plantage CRLF au milieu de paire | CORRIGÉ | `CrlfBoundaryTest`, `ReproCrlfCrash` vert, `SyntaxIncrementalFuzzTest` |
| 2. Autres écouteurs comptant les sauts | CORRIGÉ (`StructureDocument` même bug, même correctif) | `CrlfBoundaryTest.structureDocumentSurvivesThePairCut` |
| 3. Curseur jamais entre `\r` et `\n` | CORRIGÉ (garde à la pose) | `CaretOutsidePairIT` |
| 4. Exception d'un écouteur | CORRIGÉ (consignée, chaîne continue, choix documenté) | `CoreFuzzTest.aFaultyListenerDoesNotStopTheChain` |
| 5. Fils : révision lue hors verrou | CORRIGÉ (capture locale sous le verrou) | `CoreFuzzTest.theListenerReceivesItsOwnRevision` |
| 6. Recherche/remplacement | SAIN (texte simple, pas de regex ; vide → range ; global en UNE annulation, fin vers début) | `SearchReplaceIT.replaceAllIsOneUndoUnit`, `theEmptyQueryFindsNothing` |
| 7. Plis, aller à, CRLF | SAIN (plis vécus par bornes de lignes du tampon) | `SearchReplaceIT.foldsLiveOnCrlfDocuments` |
| 8. Module `ai` | SAIN PAR CONCEPTION : la clé vit chez l'hôte (jamais dans le dépôt ni journalisée par Pigma), annulation idempotente (`killFlight`), catégorie `TIMEOUT` distincte, contexte filtré (porteurs Bearer masqués par `DefaultContextFilter`) | `AiAssistantIT` existant (annulation à la carte) |
| 9. Module `analysis` | SAIN PAR CONCEPTION : `SemanticDocument.annotationsAt` relit à la DEMANDE (force le lexage courant) — pas d'état incrémental à périmer | DiagnosticRenderingIT existant |
| 10. Accessibilité | IMPLÉMENTÉE : `EditorAccessibility.fillNode` (classe, éditabilité, sélection, actions du protocole) + `PopupAccessibility` (libellés, bornes, clic des rangées) | Revue de code (pas d'IT d'accessibilité : non automatisable ici — dit comme tel) |

## Ce qui reste ouvert

- L'IT d'accessibilité (point 10) n'est pas automatisée : la revue de
  code seule (les services d'accessibilité de Robolectric n'y donnent
  pas les retours attendus). Le point est noté SAIN PAR IMPLÉMENTATION
  + revue.
- La mesure « fil d'interface sur 50 000 lignes pendant le diff et la
  recherche » tient du POSTE (JVM du bac à sable), pas de l'appareil :
  les rapports de trame du harnais (`frameNanos`) restent la mesure de
  référence sur appareil.
- `lsp/` et `editor/.../lsp/` : hors périmètre de cette mission
  (agent parallèle), non audités ici.

## Jeu de tests final

`./gradlew test :sample:testDebugUnitTest` (tous les modules) :
**906 tests, 0 échec, 6 ignorés** (les 6 marques @Ignore préexistantes
du dépôt : aucun test existant n'a été désactivé ni affaibli ; les
nouveaux bancs comptent dedans — CrlfBoundaryTest,
SyntaxIncrementalFuzzTest, CoreFuzzTest, SearchReplaceIT,
CaretOutsidePairIT, plus les vérifications du harnais réel).

## Commits (branche `audit-2`, puis `main`)

1. `fix(syntax)` — paires CRLF aux bords et convergence à la dernière
   ligne neuve (bugs 1+2, bancs permanents).
2. `fix(core+editor)` — structure au correctif CRLF, écouteurs
   robustes, curseur hors paire (points 2-4).
3. `perf(editor)` — le diff des barres au fil d'arrière-plan, la
   recherche sans copie (bug 3 + mesures).
4. `fix(core)` — la révision de l'écouteur se capture sous le verrou
   (point 5).
5. `fix(editor)` — le fond démarre à l'ouverture du document ;
   recherche/remplacement éprouvés (kick + SearchReplaceIT).
6. `fix(syntax)` — la montre du premier lexage se pose aussi au fil
   de fond (le harnais l'épingle).
