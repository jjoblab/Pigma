# Feuille de route — Pigma

La feuille de route du dépôt : ce qui est fait, ce qui vient, dans quel
ordre et pourquoi. **Elle se met à jour à chaque chantier terminé** —
chaque ligne « fait » pointe son document de chantier et son commit.

Source du plan courant : le rapport d'analyse du propriétaire
(`RAPPORT-ANALYSE-PIGMA`, 2026-11-25, version analysée `5e0de36`)
puis, au-delà du 87, le rapport des popups (`RAPPORT-POPUPS-PIGMA.md`,
2026-11-26, version analysée `8a636c0`). Les numéros `D*` (défauts) et
`B*` (bugs signalés) viennent du rapport ; les `R*` sont les refontes
qu'il propose.

## Règles de conduite

- Un chantier à la fois ; aucun chantier suivant sans validation du
  propriétaire quand il l'a demandée.
- Chantier terminé = tests verts, politique verte, harnais vert,
  `./gradlew check` complet, démonstration dans `docs/chantiers/<n>.md`,
  commit(s) explicatif(s) en français, **push**, puis **mise à jour de
  cette feuille** (tableau ci-dessous) pushée avec le chantier ou dans
  la foulée immédiate.
- La CI reste **désactivée sur push/PR** : c'est le choix du
  propriétaire (lancement manuel `workflow_dispatch` uniquement).
  Ne pas la réactiver sans sa demande.
- L'historique des commits porte TOUJOURS `jjoblab
  <olson12jb@gmail.com>` — vérifier `git log --format='%an %ae'` avant
  chaque push.

## État des chantiers

| # | Chantier | Rapport | État | Document | Commit |
|---|----------|---------|------|----------|--------|
| 64 | Harnais sur les vraies classes Android (Robolectric remplace les stubs maison) — 11 scénarios sur l'activité réelle ; D1 corrigé au passage (SavedState du cadre) | R5, D7, D1, R2 | **fait** | `docs/chantiers/64.md` | à pousser |
| 65 | Guide d'intégration « 5 minutes » à la racine + capture (rendu réel au mode graphique natif) | — | **fait** | `INTEGRATION.md` | à pousser |
| 66 | Entrée et composition : clearComposing avant l'insertion (sendKeyEvent et performEditorAction) | B6 | **fait** | `docs/chantiers/66.md` | à pousser |
| 67 | Minimap : zone tactile bornée à ce qui se dessine (mapBottom), setMinimapEnabled/isMinimapEnabled publics | B2 | **fait** | `docs/chantiers/67.md` | à pousser |
| 68 | Plis : le placeholder `{…}` de l'en-tête replié se tape et rouvre le bloc (foldPlaceholderLeft) | B5 | **fait** | `docs/chantiers/68.md` | à pousser |
| 69 | ~~Sauvegarde d'état : BaseSavedState + super~~ réglé au chantier 64 | D1, R2 | **fait** | `docs/chantiers/64.md` | chantier 64 |
| — | *Numéro 70 appelé « 69 » dans la numérotation d'origine de la feuille, décalé d'un par la fusion du 69 au 64.* | | | | |
| 70 | Version LSP par document (Map URI → compteur, stricte croissance) | D3 | **fait** | `docs/chantiers/70.md` | à pousser |
| 71 | Silence du fond : échecs comptés et lus (sliceFailures, lastFailure), montre refermée, journal une fois | D9 | **fait** | `docs/chantiers/71.md` | à pousser |
| 72 | Écouteurs du tampon : CopyOnWriteArrayList (le partant pendant sa notification ne lève plus) | D10 | **fait** | `docs/chantiers/72.md` | à pousser |
| 73 | Binaires natifs : le .so x86_64 sort du dépôt (7,9 Mo), provenance consignée au arm64 | D12 | **fait** | `docs/chantiers/73.md` | à pousser |
| 74 | Pont IME complet : getTextBefore/AfterCursor, setComposingRegion, getCursorCapsMode | D2, R3 | **fait** | `docs/chantiers/74.md` | à pousser |
| 75 | Appariement par type de signes : BracketMatcher (isOpening/closerOf/closes), les deux marches et les diagnostics typés | B1 | **fait** | `docs/chantiers/75.md` | à pousser |
| 76 | Processus LSP : stderr drainé (fil de vidange), arrêt en deux temps (grâce 500 ms puis tue-loup) | D8 | **fait** | `docs/chantiers/76.md` | à pousser |
| 77 | Accessibilité : package editor.accessibility (nœud éditable, fenêtre de texte bornée, actions, événements de frappe et sélection) | D5 | **fait** | `docs/chantiers/77.md` | à pousser |
| 78 | Historique local repensé : versions par geste (pause 2 s), plage occupée + texte d'avant, budget en caractères, restauration de plage exacte ; usages : extrait de la ligne par rangée | B7 | **fait** | `docs/chantiers/78.md` | à pousser |
| 79 | Chaîne d'approvisionnement : verification-metadata.xml (401 composants, sha256+sha512), mode strict documenté | D11 | **fait** | `docs/chantiers/79.md` | à pousser |
| 80 | Fins de ligne : CRLF au tampon et au protocole — la paire `"\r\n"` est UN terminateur (règle LSP), paires coupées/recollées aux deux bords de l'index incrémental, positionIn et countBreaks alignés | D13 | **fait** | `docs/chantiers/80.md` | à pousser |
| 81 | Bugs d'usage résiduels : B6 (l'Entrée exige un choix explicite), B5 (le placeholder naît sur l'ouvrant), B4 (la pastille d'erreur du tap) | B6, B5, B4 | **fait** | `docs/chantiers/81.md` | à pousser |
| 82 | Découpage, premier composant : LayoutModel (jo.pigma.editor.internal.layout) — la géométrie offset↔pixel, plis et soft wrap, bornes de défilement, extraite et testée en JVM (13 tests) ; la vue délègue — puis le retour de terrain sur les plis : le chevron de l'ouvert renaît (il avait disparu avec celui de la fermante), la coupe de l'en-tête replié s'applique VRAIMENT (le « {…} » ne se peint plus par-dessus), le placeholder sans ouvrant vit à la fin du texte et ne dérive plus au défilement — FoldRenderingIT (rendu natif, aux pixels) éprouve chacun | D6, R1 | **fait** | `docs/chantiers/82.md` | à pousser |
| 83 | Retour de terrain : la barre annuler/rétablir COIFFE la minimap (les deux boutons EN HAUT de la région, la carte dessous — la demande d'origine enfin tenue) ; l'icône du diagnostic AU TRAIT à la référence (SeverityIcon — rouge/ambre/accent, gouttière, carte et pastille ; MARKER_INFO naît, le marqueur d'erreur retrouve SA colonne) ; le pop de la référence (BadgePop pour la pastille, l'échelle 0,96 pour la carte) ; l'ampoule de l'étage des correctifs à sa COLONNE FIXE (elle dérivait à `cy`) — DiagnosticRenderingIT éprouve chacun aux pixels | — | **fait** | `docs/chantiers/83.md` | à pousser |
| 84 | Découpage, le composant de DESSIN : Painter (jo.pigma.editor.internal.render) — les glyphes du plan cuit, les chips, les ligatures, le placeholder, le soulignement de composition, extraits (437 lignes) ; LinePlan quitte son nid pour render/ ; la vue tranche les fenêtres et délègue (7 388 → 7 155), le pinceau de texte PARTAGÉ ; la coquille du #RGBA (sa 4e paire, l'alpha, se lit désormais) — PainterTest (JVM) + le rendu aux pixels inchangé | D6, R1 | **fait** | `docs/chantiers/84.md` | à pousser |
| 85 | Découpage : SearchController (internal.search — la requête, les correspondances au plafond, le cycle qui boucle ; le cœur pur testé en JVM) et ScrollController (internal.scroll — le balayage aux bords du traîné, l'échéance qui se reprogramme, l'annulation nette) ; la vue : 7 163 → 7 122 lignes, RESTE TouchController (les gestes) | D6, R1 | **fait** | `docs/chantiers/85.md` | à pousser |
| 86 | Découpage : le PINCEMENT, première brique du contrôleur des gestes (internal.touch.PinchController — l'écart porte le facteur, le milieu porte le foyer, la ligne sous le foyer y demeure ; le contrat maigre et le cœur testé en JVM) ; la vue : 7 122 → 7 178 lignes (le branchement se paie) | D6, R1 | **fait** | `docs/chantiers/86.md` | à pousser |
| 87 | Découpage, la suite du contrôleur des gestes : L'ÉTAT DU TOUCHER (internal.touch.TouchController — la mémoire du contact : l'appui, le tap, le seuil de glisse, la poignée traînée et sa fixe, le point de dépôt, le doigt vivant ; les verdicts : durée, double-tap, seuil, rangement) — LE DÉCOUPAGE DE LA VUE S'ACHÈVE (82→87) ; le retour de terrain : la pastille du diagnostic NAÎT AU-DESSUS DU MOT (l'ampoule au trait de l'étage des correctifs, BulbIcon partagé, jamais dans la gouttière qui porte déjà le marqueur) | D6, R1 | **fait** | `docs/chantiers/87.md` | `60b1673` |

L'ordre suit le plan d'action du rapport (priorité 1 d'abord : les bugs
d'usage B6/B2/B5, puis les défauts de haut risque D1/D3, puis le reste),
amputé de ce qui est déjà fait.

Le plan des chantiers 88 à 93 suit le rapport des popups du
propriétaire (`RAPPORT-POPUPS-PIGMA.md`, 2026-11-26, version analysée
`8a636c0`) : ses défauts s'y notent `D-P*`, ses doublons `R-*`, ses
popups manquantes `M*` — la table suit son §9.

| 88 | Popups, l'étape 1 du rapport : le survol ASYNCHRONE (la question PART — le contrat InfoPopupProvider/InfoAnswer — la popup vit immédiate avec « … », la réponse la remplace à son arrivée, le null rend la place à l'index local ; `hover.get` meurt avec `setRequestTimeoutMs`) ; LA COMMANDE UNIQUE des usages (R-C — UsageProvider : la carte vit immédiate au repli textuel, les références sémantiques du serveur y REMPLACENT la liste, les surlignages demeurent, plus de saut aveugle) ; l'ActionRegistry (R-A — les cinq actions d'édition définies UNE FOIS, les deux cartes y mènent leurs rangées) | D-P1, R-A, R-C | **fait** | `docs/chantiers/88.md` | `4bea262` |
| 89 | Popups, l'étape 2 : les modèles LSP COMPLETS — LspCompletionItem (kind, detail, documentation, insertText/textEdit, sortText, deprecated ; `completionItem/resolve` à la sélection), LspSignatureHelp (les surcharges, la documentation du paramètre), LspHover (le Markdown) | D-P2, D-P5, D-P6, M8, M9 | **fait** | `docs/chantiers/89.md` | `398b845` |
| 90 | Popups, l'étape 3 : PopupHost (le gestionnaire — un seul état « popup active », l'exclusion mutuelle, la fermeture au changement de contexte, la fin des 23 fermetures manuelles et du popup fantôme) ; CardBase/ListCard (la pose, le style, le défilement, la croix) ; migration d'une carte à la fois (UsageCard et DiagnosticCard d'abord) | D-P4, R-E, R-F | **fait** | `docs/chantiers/90.md` | `f945ac0` |
| 91 | Popups, l'étape 4 — les P1 manquantes : le CHOIX DE CIBLES (plusieurs définitions), la STRUCTURE DU FICHIER (l'arbre des symboles, le filtre à la frappe), la LISTE DES PROBLÈMES (parcourir les erreurs), l'HISTORIQUE DU PRESSE-PAPIERS ; la suggestion d'IMPORT (M14) part à l'étape suivante (le serveur de démo Lua n'en rend aucun correctif — l'éprouver y serait mensonge) | M1, M2, M13, M20, D-P3, R-D | **fait** | `docs/chantiers/91.md` | `d046c97` |
| 92 | Popups, l'étape 5 — les P2 ET LA SUGGESTION D'IMPORT (M14, la bulle « Importer x.y.Z ? » — les correctifs du serveur s'y surfacent) : la définition en APERÇU, l'aller au symbole/fichier, les fichiers récents, l'APERÇU du renommage, l'entourer de, les extraits | M3–M5, M14, M15, M18, M21 | **fait** | `docs/chantiers/92.md` | `cbae5dc` |
| 93 | Popups, l'étape 6 : l'ACCESSIBILITÉ des cartes (annonce à l'ouverture — la source unique du gestionnaire —, rangées en NŒUDS VIRTUEUX, cible ≥ 48 dp) et les chaînes LOCALISÉES (PopupStrings posé par l'hôte — la source unique, les quatorze cartes migrées) | D-P8, D-P9 | **fait** | `docs/chantiers/93.md` | `382a3d5` |
| 94 | LE RETOUR DE TERRAIN des popups : le placeholder du pli en PUCE lisible (sa taille ne se posait JAMAIS — cause racine), le FOND de sélection de la complétion (0x33 + le candidat courant dès la naissance — B6 tenu par le drapeau `chosen`), LE GESTE DES CARTES (le tir au-delà du seuil ne joue plus sa rangée — reproduit au harnais avant correctif — et la traîne DÉFILE les listes), LE CURSEUR QUI CLIGNOTE aux champs (recherche, remplacer, aller-à, renommage), LA COMPLÉTION se range devant une barre à champ (et ne re-naît pas à la trame), LE FLOT de pose (140 ms d'ease-out — barres, douze cartes, complétion) ; LA REVUE ENTIÈRE des popups contre le rapport y vit | — | **fait** | `docs/chantiers/94.md` | `c1aad51` |


## Déjà couvert avant cette feuille (constaté au code, au 2026-11-26)

- **D4 CI** — volontairement off (`workflow_dispatch` seul) : choix du
  propriétaire, inscrit aux règles de conduite.
- **B3 boutons annuler/rétablir** — la rangée horizontale et les icônes
  de la vague 48 (`645cfde`).
- **B4 zone de tap du diagnostic** — le tap précis à étages et les
  correctifs locaux de la vague 49 (`5e0de36`).
- **D16 (partiel)** — `ARCHITECTURE.md` décrit toujours
  `accessibility/` à créer (chantier 77 ci-dessus).
- **D19/D20** — à reprendre au fil des chantiers touchés (le coquille
  `MEMORRY_ANCHOR_INTERVAL` et l'historique dans les commentaires se
  corrigent en passant).

| 95 | L'INTÉGRATION FACILE (le retour du terrain : « trop de méthodes dans le sample qui devraient être dans l'éditeur — l'intégration doit être facile ») : `openDocument` d'UN TRAIT (langage + texte + extraits standard + récents), `connectEmmyLua` d'UN TRAIT (espace de travail + document + processus + liaison — `lastEmmyLuaError` pour le toast) ; MainActivity 1329 → 1250 lignes, le mode d'emploi porte les deux traits | — | **fait** | `docs/chantiers/95.md` | `6213b8c` |

| 96 | LA PAPIERASSE RATTRAPE LE CODE (« va pour D16, D19/D20 » — et « les READMEs doivent refléter réellement le code, le mode d'utilisation md aussi ») : D16 réglé (ARCHITECTURE.md porte l'arbre RÉEL du module éditeur — l'accessibilité, les vingt-neuf cartes, lsp, internal), D19/D20 réglé (la coquille MEMORRY_ANCHOR_INTERVAL meurt, l'historique mort du 95 part avec son code), les README reflètent le code (editor/README : la rangée popups/ complète + openDocument ; INTEGRATION.md : les deux traits du 95) | D16, D19/D20 | **fait** | `docs/chantiers/96.md` | `09171be` |

Le plan des chantiers 97 à 110 suit le prompt du propriétaire
(`PROMPT-PIGMA-BUG-ET-IA`, 2026-11-27 — le bug des onglets puis la
couche d'intégration de l'IA) ; ses causes s'y notent `A*` (le bug
des onglets), ses étapes `B*` (la couche IA — Pigma ne connaît
AUCUNE intelligence artificielle : l'hôte implémente, paie et
décide). Le 97 est le retour de terrain du propriétaire sur la
gouttière et la minimap ; le 110 son retour sur les icônes de
l'ampoule.

| 97 | LE RETOUR DE TERRAIN de la gouttière et de la minimap : la gouttière MAIGRIT et perd son ombre (l'élévation cachait les icônes de pli), la minimap se tait PAR DÉFAUT (l'hôte seul la demande), la carte de diagnostic DÉFILE au doigt (le défaut du terrain : « je n'arrive pas à scroller ») | — | **fait** | `docs/chantiers/97.md` | `627c2b3` |
| 98 | A1 — LA PASTILLE meurt au changement de contexte : elle s'inscrit au gestionnaire (rôle ANCRE — nulle seconde liste de fermeture ne naît), `setLanguage`/`reopenSameDocument`/l'édition qui déplace la ligne la rangent ; le tap dans le nouvel onglet n'ouvre plus la carte d'un diagnostic d'avant | A1 | **fait** | `docs/chantiers/98.md` | `fc8bbd2` |
| 99 | A3 — L'ÉTAT PAR DOCUMENT : `DocumentState` (texte, curseur et sélection, défilement, plis, pile d'annulation, identité) avec `saveState`/`restoreState` qui ÉCHANGENT les documents sans rien perdre ; `setLanguage` garde son comportement (compatibilité), les deux chemins rangent le contexte | A3 | **fait** | `docs/chantiers/99.md` | `f40173e` |
| 100 | A2 — LE SAMPLE : un document PAR ONGLET (son URI, son langage, son état) ; le changement d'onglet sauvegarde/restaure et change le document côté LSP (`switchDocument`) ; le serveur de démonstration ne voit que des documents Java | A2 | **fait** | `docs/chantiers/100.md` | `124624c` |
| 101 | A4 — LES RÉPONSES TARDIVES se jettent : l'inventaire de chaque `view.post` qui ouvre une carte, la génération de document les garde (la réponse d'un ancien document n'ouvre RIEN) | A4 | **fait** | `docs/chantiers/101.md` | `b79ca59` |
| 102 | B0 — LE MODULE `:ai`, PUR : le contrat de l'hôte (`AiBackend`, `AiRequest` immuable, `AiResult` scellé — une DONNÉE jamais une instruction, `AiError` par famille), le test de pureté, aucun nom de fournisseur ni de modèle | B0 | **fait** | `docs/chantiers/102.md` | `69c2c16` |
| 103 | B1 — LA PRÉPARATION DU CONTEXTE : `ContextBuilder` (préfixe/suffixe bornés au budget en caractères, sélection, bloc englobant, diagnostics, `otherDocuments` par callback de l'hôte), les crochets TOUJOURS appliqués (`AiPolicy` exclut avant de proposer, `ContextFilter` modifie ou refuse), le filet `DefaultContextFilter` documenté comme un filet | B1 | **fait** | `docs/chantiers/103.md` | `c25a472` |
| 104 | B2 — L'ASSISTANT ENTRE DANS LA VUE : la façade `AiAssistant` (l'ampoule porte Expliquer/Documenter/Écrire le test aux capacités déclarées, l'étage des correctifs porte Expliquer l'erreur/Corriger), le vol ANNULABLE (l'attente et son bouton, la fermeture et l'édition l'abandonnent, la réponse du vol tué se jette), les réponses VÉRIFIÉES (la révision du tampon s'éprouve avant la pose, UNE unité d'annulation), le bloc englobant se calcule (`StructureDocument.scopeAt`), les quinze chaînes à `PopupStrings` | B2 | **fait** | `docs/chantiers/104.md` | `d4d8237` |
| 105 | B3 — LA MODIFICATION PAR INSTRUCTION : la pastille « Modifier avec l'IA… » à la barre de sélection (aux capacités, à la politique, à la sélection), la barre d'instruction `AiEditBar` (famille KeyboardCard — l'instruction voyage avec la sélection), L'APERÇU des trois verdicts `AiDiffCard` (Accepter pose en UNE unité après vérification, Rejeter jette, Réessayer repose la question, le contenu non fiable se borne), les ERREURS NÉES se signalent (la passe d'analyse close les compare — `setAnalysisListener` naît), la correction du 104 migre à l'aperçu (le critère : toute modification passe par un aperçu) | B3 | **fait** | `docs/chantiers/105.md` | `5fea497` |
| 106 | B4 — LE TEXTE FANTÔME : la machine pure `GhostTextState` (l'attente, le vol, l'affichage — la frappe reprend tout, la réponse périmée se jette, l'acceptation PARTIELLE mot à mot), le calque au caret (jamais écrit au tampon avant l'acceptation, les masques obligatoires éprouvés à chaque trame : complétion, composition IME, sélection, pli, document, éditeur figé), TAB pose tout, les balayages décident (le mot, tout, le rejet), l'annonce « Suggestion disponible », DÉSACTIVÉE par défaut | B4 | **fait** | `docs/chantiers/106.md` | `a300f0e` |
| 107 | B5 — LES TÂCHES OPTIONNELLES : le commentaire de documentation se pose AU-DESSUS DE LA DÉCLARATION (la structure dit le point de pose — `declarationLineAt`, la plus interne gagne), l'insertion vit l'aperçu du 105 ; le test écrit se rend À L'HÔTE (`setTestListener`) et se lit à la popup — Pigma n'en crée jamais le fichier | B5 | **fait** | `docs/chantiers/107.md` | `a3e0d28` |
| 108 | B6 — L'« IA DE DÉMONSTRATION » DU SAMPLE : `FakeAiBackend` déterministe (les réponses parlent de la demande, le flux par morceaux à la file du thread principal, aucun réseau, la poignée retire les morceaux non joués), les états joués (normale, indisponible, délai, refus, muette, démesurée), l'INTERRUPTEUR au drawer (éteinte par défaut — aucune action d'IA ne se propose sans lui), le manifeste demeure sans permission | B6 | **fait** | `docs/chantiers/108.md` | `d2a34fa` |
| 109 | B7 — LA VOIX ET LA CIBLE : l'annonce DÉDIÉE de l'assistant (« Assistant ouvert » — `showAssistantPopup`, la documentation garde sa voix), la cible du bouton ANNULER respire à 48 dp (bornée à la boîte), la croix de la barre d'instruction pareil, les trois verdicts y vivaient déjà ; ce qui vivait se consigne (les réponses sont des données, les vingt-neuf chaînes, aucune journalisation, aucun réseau) | B7 | **fait** | `docs/chantiers/109.md` | `3c22aea` |
| 110 | LE RETOUR DE TERRAIN DES ICÔNES : « les options du popup de l'ampoule ont toutes la même icône » — chaque action porte SA NATURE, dix-neuf glyphes AU TRAIT à la grille 24 (la façon de SeverityIcon) : l'éditeur (le commentaire //, les casses, le double, la poubelle), l'entourage, les extraits, l'hôte (le calendrier, la loupe), le serveur (la flèche à la barre, l'œil, les guillemets, le crayon, l'alignement, l'arbre), l'assistant (la bulle, la feuille, la coche) ; l'éclair d'action demeure le défaut | — | **fait** | `docs/chantiers/110.md` | `c38b934` |
| 111 | LE DÉBORDEMENT AU TRAIT (la demande du propriétaire : « créé aussi des icônes au trait pour les options du popup view overflow card (le … débordement) ») : le peintre partagé `ActionGlyphs` (les dix-neuf glyphes du 110 y déménagent — l'ampoule et le débordement peignent à la MÊME main, l'encre chez le consommateur ; l'éclair plein demeure à l'ampoule, la boucle au filet au débordement) ; SIX natures de plus (vingt-cinq) — les ciseaux du couper, le cadre du tout sélectionner, la croix du quitter, la planche du presse-papiers, l'horloge de l'historique, le triangle des problèmes ; les autres rangées voyagent du même peintre (GOTO, SEARCH, QUOTES, TREE, SNIPPET, la nature du REGISTRE à l'étage d'édition) ; preuve aux pixels : OverflowIconIT au mode graphique natif | — | **fait** | `docs/chantiers/111.md` | à pousser |
| 112 | LES RÉGLAGES DE L'HÔTE (la demande du propriétaire pour JoIDE v1.1.2 — son écran de préférences en couches y veut sa section éditeur) : le TAQUET se pose et se lit (`setTabSize`/`tabSize` — borné deux à huit, les guides de L2 s'y réalignent, le formatage du serveur les réglait déjà, `StructureGuides.of` gagne la variante à six arguments, l'ancienne garde le taquet de quatre) ; la NUMÉROTATION se retire seule (`setLineNumbersEnabled` — la gouttière se resserre de 64 à 44 dp, les marqueurs et les plis y restent au pixel près, l'icône d'aperçu se rabat sur la colonne des marqueurs, le double-tap du point d'arrêt part avec la colonne morte) ; INTEGRATION.md y gagne « les réglages de l'hôte » | — | **fait** | `docs/chantiers/112.md` | `v1.0.1` |

| 113 | LES POSITIONS ABSOLUES DANS LA DEMANDE (P-1 de JoIDE, PIGMA-CHANGEMENTS) : `AiRequest` gagne `caret` et `selectionStart` (entiers ABSOLUS dans le tampon, -1 quand absents, la fin se déduit du texte sélectionné ; l'ANCIENNE signature demeure et délègue aux absents — compatibilité source) ; `ContextBuilder.prepare` les pose (le ghost text y trouve son point d'insertion — la complétion en ligne côté hôte se débloque) ; le FILET PAR DÉFAUT reporte la géométrie (le masque change le texte, jamais la position) ; INTEGRATION.md y gagne le mot noir sur blanc du P-2 : QUAND `capabilities()` se relit (à l'ampoule, à la barre, à l'envol, à `refreshEditAction` — jamais besoin de recréer l'assistant) | P-1, P-2 | **fait** | `docs/chantiers/113.md` | `v1.0.2` |
| 114 | LA GÉOMÉTRIE DÉLIMITÉE DES COLONNES DE LA GOUTTIÈRE (la demande du propriétaire avant les barres de changement) : `GutterColumns` — la source unique des bornes (les icônes [3, 21], le champ des numéros [23, 50] à son budget de quatre glyphes, l'interstice RÉSERVÉ à la barre de changement [52, 56], les plis à 16 dp du filet ; les largeurs 80/52 dp, au moins deux points d'air entre zones voisines) ; UN SEUL GLYPHE par ligne (le point d'arrêt, l'ampoule, la sévérité, l'aperçu — la cascade remplace l'empilement qui se recouvrait) ; le double-tap du point d'arrêt vit explicitement dans le champ des numéros ; le harnais tape la colonne des plis au lieu du pourcent du padding | — | **fait** | `docs/chantiers/114.md` | `b5097c2` |
| 115 | LES BARRES DE CHANGEMENT (la demande du propriétaire : « quand j'ouvre un fichier, la gouttière doit afficher les fameuses barres », comme Android Studio ou VS Code — SANS nouveau module) : `EditorView.setChangeBase(String)` (le texte de référence, `null` les retire ; la référence MEURT avec son document ; `changeStretchCount()` la lit) ; le paquet `editor.changes` — `LineChange` (l'étirement, la nature DÉDUITE) et `LineDiffer` (Myers rogné tête-queue, le plafond compté DEUX fois — pas et mémoire —, le milieu démesuré se dit REMPLACÉ, les pas consécutifs groupés) ; l'anti-rebond de 250 ms à la pause de frappe, les portes du hors normes (2,5 M caractères, 50 000 lignes) ; `Gutter.drawChangeStripe` à l'interstice réservé (la barre pleine de la première à la dernière ligne VISIBLE, le chevron de suppression à la FRONTIÈRE, la teinte suit la luminance) ; la démo pose la référence à chaque ouverture d'onglet | — | **fait** | `docs/chantiers/115.md` | `5a496cb` |
| 116 | LA FLÈCHE D'EXÉCUTION DES TESTS (la demande du propriétaire : « une icône pour quand c'est un fichier test, à la ligne des @test comme Android Studio ») : `lineCarriesTest` (l'annotation de test à la ligne — `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`) ; `Gutter.MARKER_RUN` (le triangle pointé au vert de l'ajouté, dans la cascade de la colonne des icônes — un glyphe par ligne) ; `setTestLineListener` (le tap dit SA ligne à l'hôte — l'hôte seul exécute, Pigma décore) ; l'onglet « Tests » du sample (le `LotTest` JUnit, trois annotations) | — | **fait** | `docs/chantiers/116.md` | `92d76f9` |
| 117 | LA RÉGLETTE DE STRUCTURE (la demande du propriétaire : « mon approche actuelle pour le minimap pose quelques problèmes, je veux que tu utilises la même que celui de CodeAssist ») : la carte de tirets part (des milliers de rangées à la trame, la bande tout le temps, le tap qui y saute le curseur) ; le RAIL fin porte les GRADUATIONS des déclarations (les types en long, les membres en court — `ticksOf` lit les bornes de plis, une passe, jamais à la trame) ; le POUCE (44 dp, une poignée) cadre la fenêtre (`thumbTopFor`/`scrollForThumb`, méthodes pures — le glissé suit le voyage du doigt) ; l'apparition AU DÉFILEMENT seule (effacement à 1 200 ms, fondu de 260 ms, jamais sous une fois et demie l'écran) ; LE POUCE SEUL prend le doigt (le texte au bord du rail garde ses taps) ; la BULLE nomme la déclaration atteinte ; la barre des pastilles d'annulation demeure en tête de bande | — | **fait** | `docs/chantiers/117.md` | `c0b5e25` |
| 118 | LA CARTE DE RETOUR D'UN CHANGEMENT (le « G2 » de l'étude des barres) : le tap dans l'interstice de la barre ouvre `RevertCard` — l'en-tête dit l'avant (ou l'ajout), les anciennes lignes au fond du chevron (six rangées, « … » au-delà), la pastille « Restaurer » y remet les lignes de la référence — UNE unité d'annulation (`revertChangeStretch`, le libellé « retour » ; les lignes parties de la fin reviennent après elle, l'étirement qui court à la fin se remplace jusqu'au bout) ; la carte meurt à l'édition, au document, à la croix ; `LineDiffer.linesOf` devient public (la convention des lignes) | — | **fait** | `docs/chantiers/118.md` | `b5eb9ac` |
| 119 | LA PREUVE PURE DE LA GÉOMÉTRIE DE LA RÉGLETTE : `MinimapGeometryTest` — le trajet du pouce et son inverse (l'aller-retour au point près, les débords bornés), le seuil de mérite (une fois et demie l'écran), les graduations des bornes de plis (les niveaux d'imbrication à la passe — le premier dit le type, la suite le membre) | — | **fait** | `docs/chantiers/119.md` | `307c530` |
| 120 | LE BLAME EN LIGNE (le « cité pour mémoire » de l'étude) : `EditorView.setBlameProvider(BlameProvider)` — l'hôte lit son dépôt (le texte par ligne de RÉFÉRENCE, la même que les barres) ; le texte ne paraît qu'au REPOS du curseur (450 ms, la sélection le range) ; `LineDiffer.baseLineOf` porte la correspondance PURE (une ligne DANS un étirement n'a pas de ligne sous elle : le « non déposé » s'y lit) ; le dessin à la fin de la ligne, l'encre du fantôme sans l'italique ; la ligne coupée ou repliée ne le porte pas ; la démo pose un récit factice | — | **fait** | `docs/chantiers/120.md` | `b53cd9b` |
| 121 | LES LECTURES DE L'HÔTE (le filet P1 de JoIDE) : l'écoute du cycle d'annulation (`UndoStack.Listener.onUndoChanged` — l'abonnement dit l'état courant, la frappe qui ne change rien SE TAIT) ; le marqueur « sale » natif (`TextBuffer.markSaved()`/`isDirtySince(save)`/`isDirty()` — la borne chevauche la révision, O(1), plus de copie du texte par frappe) ; le constat : `diagnosticCount()` vivait déjà (la demande close sans chantier) | — | **fait** | `docs/chantiers/121.md` | `387d119` |
| 122 | LE LANGAGE NEUTRE ET LE PONT DOCUMENTÉ (le filet P2 de JoIDE) : `Languages.PLAIN` (« Texte », txt/text/log, le profil sans commentaire ni chaîne ni mot-clé — la table des portées dit null partout, l'hôte ne bricole plus son profil vide) ; le pont Compose NOIR SUR BLANC (`INTEGRATION.md` §7 : l'usine crée UNE fois, les rappels toujours frais, chaque effet appliqué seulement s'il change — l'échantillon du tutoriel de l'hôte réel) | — | **fait** | `docs/chantiers/122.md` | `8397e41` |
| 123 | LES LEXEURS DÉDIÉS PYTHON ET JAVASCRIPT (le filet P2.6 de JoIDE) : `Languages.PYTHON` (les chaînes TRIPLES traversent les lignes, les F-CHAÎNES ouvrent leurs expressions `{…}` lexées comme du code — imbriquées, format compris, les f-triples aussi) ; `Languages.JAVASCRIPT` (la barre oblique se DISCERNE : regex là où une valeur s'attend, division après une valeur — deux états de code ; les GABARITS `` ` ``/`${…}` s'imbriquent et traversent les lignes, `#privé`, BigInt `0n`, `?.`, `??`) ; la CI passe à JDK 21 (le canon des tables DFA des lexeurs — un 17 y diverge) ; deux onglets de plus à la démo | — | **fait** | `docs/chantiers/123.md` | `b6924f3` |
| 124 | LES LEXEURS DÉDIÉS HTML ET CSS (le filet P2.7 de JoIDE) : `Languages.HTML` (balises/attributs/valeurs, DOCTYPE, entités, commentaires traversants — sur le modèle XML ; le contenu de script/style reste texte neutre, documenté) ; `Languages.CSS` (la grammaire en ÉTATS : sélecteur, préambule des règles-à — l'imbrication `@media { .classe { … } }` rend aux sélecteurs, déclaration `key`, valeur — `#0af` hexadécimal dans une valeur seulement, propriétés sur mesure `--marge`, `calc()` avec ses opérateurs, `!important` en mot-clé, quatre états de commentaire rendant à leur propriétaire) ; deux onglets de plus à la démo, `testsTabIndex()` défragilise le harnais | — | **fait** | `docs/chantiers/124.md` | `2b0de86` |
| 125 | LA PUBLICATION CENTRAL PRÉPARÉE (le filet P2.9 de JoIDE) : le groupe et la version partagés (`gradle.properties` : `pigmaGroup=io.github.jjoblab`, `pigmaVersion` — six artefacts `pigma-core`…`pigma-editor`, JitPack remappe et demeure) ; les têtes de POM exigées par Central (le build racine les pose aux six) ; le dépôt d'ÉTAPE (`publishAllPublicationsToStagingRepository` — 180 fichiers : AAR, jar, sources, javadocs, sommes) ; la signature PGP branchée (elle ne vit que si les clefs sont posées au gradle.properties local) ; les jar de sources/javadoc exigés (la javadoc de l'éditeur branchée au JDK — le Dokka d'AGP ne lit pas les records) ; le guide complet `docs/PUBLICATION.md` ; trois références javadoc cassées réparées — LE COMPTE ET LA CLEF RESTENT AU PROPRIÉTAIRE | — | **fait** | `docs/chantiers/125.md` | à pousser |

| 126 | LES LECTURES P3 DU FILET (JoIDE) : `diagnosticEntries()` (l'API complète au-delà du compteur — `DiagnosticEntry` : ligne, plage, message, l'ordre du document — le panneau « Problèmes » de l'hôte) ; `search(query, caseSensitive)` (la casse à la carte, le choix demeure aux re-cherches) ; `isComposing()` (la composition IME se lit publiquement — l'hôte la distingue du fantôme sans creuser) ; + le chantier 127 : `setOwnWords(…)` (la localisation des mots propres — « non déposé » du blame, « Avant », « Ajouté », « Restaurer » de la carte de retour ; lacune de preuve dédiée DITE au doc) | — | **fait** | `docs/chantiers/126.md` | à pousser |
| 144 | L'HISTOIRE DES CLIENTS (la demande du propriétaire pour JoIDE) : LE CÂBLAGE DU CLIENT (`LspSession.wireClient` — `LanguageClientAware`, la méthode `connect`, le setter `setClient`, LE CLIENT RICHE en proxy dynamique : les notifications propres au serveur se taisent, le protocole voyage — forge-lsp s'y reçoit TEL QUEL, sans le modifier) ; LE REGISTRE DE L'IDÉ À UNE VUE (`setKeepAlive`/`shutdown`/`shutdownAll`, le catalogue `register`/`registered`, la racine du projet `setWorkspaceRoot`) ; LE PASSAGE D'ONGLET SANS MEURTRE (`switchDocument` attache le neuf AVANT de détacher l'ancien, la définition vient du catalogue, `uri()`/`languageId()`) ; l'écouteur du registre entend L'URI COURANTE (l'URI figée muait les diagnostics du document arrivant) ; la bulle d'import reconnaît les genres réels (`quickfix.import.fqn`) | — | **fait** | `docs/chantiers/144.md` | à pousser |
| 146 | LA PROGRESSION EN DIRECT ET LE COLIS MANQUANT (le retour du terrain JoIDE sur forge-lsp 0.1.2) : `$/progress` TRAVERSE (la capacité `window.workDoneProgress` se déclare dès que l'hôte pose son écouteur — `LspSession.Listener.onProgress`/`wantsProgress`, le jeton et les trois phases décodées en `LspProgress`, le registre dispatche avec le NOM du serveur `LspWorkspace.addProgressListener`) ; LE GENRE `quickfix.dependency` ROUTE VERS L'HÔTE (`LspCodeAction.data` voyage, `LspEditor.setDependencyFixListener` — sans écouteur le correctif ne s'affiche pas, avec lui l'ampoule ET la carte de diagnostic le portent au glyphe du COLIS) ; LA FAÇADE NE MUTE PLUS LES ÉCOUTEURS (`addSelectionListener` au lieu de la pose remplaçante) ; LA POLITIQUE REDEVIENT VERTE (31 violations préexistantes corrigées, la course du test de fenêtre rendue déterministe) | — | **fait** | `docs/chantiers/146.md` | à pousser |

| 163 | LE GOTO RICHE (le chantier B du prompt de mission — « Goto : super manquant, cibles de bibliothèque, onglets, usages ») : LE CONTRAT EXPERIMENTAL DES SERVEURS ASSEMBLÉS côté client (forge-lsp le porte : `textDocument/superDefinition` ROUTE au moteur du langage, `textDocument/decompiledSource` passe les moteurs vivants tourn à tour — ADR 0016 ; la CLÉ DU FIL : le typage des RÉPONSES se résout dans le LANCEUR par ses INTERFACES DISTANTES, un proxy d'interface seul laisse la réponse NULLE en silence) ; LA CAPACITÉ `experimental.superDefinitionProvider` SE LIT (la forme du fil : JsonObject Gson) ; LA CIBLE RICHE D'AILLEURS (`NavigationListener.onExternalTarget` — l'URI normalisée, les OFFSETS du nom, le LIBELLÉ picker) ; LE MENU DU SUPER (la rangée du débordement, l'annonce la conditionne ; la cible unique SAUTE, la CARTE DU CHOIX ouvre sinon) ; L'APERÇU DE DÉFINITION EXTERNE (`setExternalTextProvider` — les lignes du document cible se lisent, plus de « vit dans un autre document » mensonger) ; LES USAGES GROUPÉS PAR FICHIER (les places d'ailleurs vivent dans la CARTE — fichier, ligne, EXTRAIT — plus d'onglet ouvert PAR FICHIER ; le surlignage ne peint que le document courant) ; LA DÉCOMPILATION DU REGISTRE (`LspWorkspace.decompile` — l'onglet LECTURE SEULE de l'hôte s'y nourrit) | — | **fait** | `docs/chantiers/163.md` | `6f8ffad` |

| 164 | LA COMPLÉTION À LA FACTURE DE LA RÉFÉRENCE (le chantier F du prompt de mission — « Complétion à la CodeAssist ») : LE RANG PAR PALIERS (`CompletionRank`, filtre pur — l'exacte, le préfixe sensible à la casse, le préfixe plié, les BOSSONS DU CHAMEAU « CS » y attrape « ColumnScope », la sous-séquence dans l'ordre ; la FAUTE BORNÉE « Colunm » y attrape « Column », la transposition y vaut UNE, en DERNIER RECOURS seulement — jamais tant qu'un palier honnête répond) ; LA RANGÉE à la facture de la référence (le TYPE à DROITE de la première ligne, le FQN/paquet SOUS le mot — le labelDetails du protocole y PRIME : `LspCompletionItem` porte `labelShape`/`packageHint`, sans lui la recette d'avant vit) ; LE ⓘ DE LA DOCUMENTATION (l'emplacement RÉSERVÉ à droite de toute rangée tient l'alignement des types, le glyphe vit sur les candidats documentés — le tap SÉLECTIONNE la rangée et demande SA documentation, l'insertion n'y vit pas) ; LA BASCULE LISTE ↔ DOCUMENTATION (petit écran : la place manquant à droite, la documentation REMPLACE la liste plein cadre avec son « ‹ Retour », le tap range le panneau, le panneau à côté demeure sur grand écran, le mode « dessous » meurt) ; LA COUPE AVOUÉE (`isIncomplete` — la requête annulable porte le drapeau, une liste RACCOURCIE se re-questionne à la frappe qui étend le mot, une liste complète se rétrécit au client seul) ; FORGE-LSP ÉMET LE CONTRAT (moteur Kotlin : `labelDetails` — le FQN en description, la forme en detail — et le `sortText` de portée, l'importé et le local devant le classpath) | — | **fait** | `docs/chantiers/164.md` | `v1.14.0` |

## Journal des mises à jour
- 2026-12-15 — chantier 164 fermé : LA COMPLÉTION À LA FACTURE DE
  LA RÉFÉRENCE (le chantier F du prompt de mission — le dernier du
  plan, « après B si le temps manque »). L'état réel d'abord (la
  leçon du rapport : beaucoup vivait déjà — le candidat ENTIER, la
  résolution documentation, l'import automatique à l'acceptation, la
  rangée à deux lignes, la survie du choix au re-filtre, le panneau à
  côté) ; les manques seuls se livrent : LE RANG vivait du préfixe
  plié seul (l'ordre du serveur tel quel) — les paliers de la
  référence naissent (CompletionRank pur : exacte > préfixe casse >
  préfixe plié > bosselures > sous-séquence, la faute bornée en
  dernier recours — la transposition y vaut UNE) ; LE TYPE vivait sur
  la seconde ligne — il vit À DROITE de la première à la facture de
  la référence, le FQN seul sous le mot ; LE labelDetails DU PROTOCOLE
  (LSP 3.17) y PRIME (description = le FQN, detail = la forme — le
  serveur forge l'émet désormais, le champ detail historique demeure
  en miroir pour les clients d'avant) ; LE ⓘ DE LA DOCUMENTATION
  vivait nulle part — l'emplacement réservé tient l'alignement, le
  tap sélectionne la rangée et demande sa documentation sans insérer ;
  LA BASCULE liste ↔ documentation naît sur petit écran (plein cadre
  avec son « ‹ Retour », le panneau « dessous » meurt — la référence
  ne l'a pas) ; LA COUPE AVOUÉE (`isIncomplete`) se lit ENFIN (la
  requête annulable porte le drapeau — la liste raccourcie des
  serveurs forge se re-questionne à la frappe qui étend le mot, la
  liste complète se rétrécit au client seul). Côté serveur, forge-lsp
  émet le labelDetails et le sortText de portée (moteur Kotlin ;
  le moteur Java garde ses poids d'arrivée — ADR de la feuille forge
  à venir). Preuves : :editor:testDebugUnitTest 321 verts (+10 —
  CompletionRankTest [9], CompletionCardTest [+2]), :lsp:test verts
  (le labelDetails et la coupe avouée y survivent à l'adaptation),
  :editor:check / javadocRelease / check-code-policy verts,
  forge-lsp :engine-kotlin tests verts (le contrat ChantierFRangee
  CompletionTest [2]), la compilation du sample et de ses ITs
  vérifiée. RESTE honnête : les commitCharacters du protocole ne se
  consomment pas encore (le geste du clavier qui valide — à venir
  avec l'éprouve appareil), le panneau de documentation ne défile pas
  au doigt (plafonné à ses rangées), et l'éprouve visuelle (360/411
  dp, AMOLED, clavier réel) attend l'appareil.
- 2026-12-15 — chantier 163 fermé : LE GOTO RICHE (le chantier B du
  prompt de mission). La CLÉ DU FIL d'abord (le diagnostic du jour) :
  le fil PORTE la bonne réponse, le client la PERDAIT — le typage des
  RÉPONSES de lsp4j se résout dans le LANCEUR DU CLIENT par ses
  INTERFACES DISTANTES ; le contrat `ExperimentalService` vit
  DÉSORMAIS à côté du standard dans le lanceur de la liaison (le
  miroir exact côté forge-lsp : l'ADR 0016, l'interface
  `ExperimentalRequests` du serveur assemblé, le routage par langage).
  LE SUPER sert ses cibles (membre-puis-type du moteur Kotlin,
  libellés picker, l'unique saute, la carte du choix ouvre sinon),
  LA CIBLE RICHE D'AILLEURS part à l'hôte (offsets + libellé), LA
  DÉCOMPILATION DU REGISTRE nourrit l'onglet lecture seule, L'APERÇU
  EXTERNE lit les lignes du document cible, LES USAGES se groupent
  PAR FICHIER dans la carte (plus d'onglet ouvert par fichier — le
  terrain : « les usages ne fonctionnent pas correctement »). Preuves :
  forge-lsp :lsp-core/:engine-java/:engine-kotlin tests verts,
  checkArchitecture vert ; :lsp:test 53 verts (5 neufs),
  :editor:testDebugUnitTest 311 verts, checkstyle et politique verts,
  javadocRelease vert ; joide compile sur pigma v1.13.0, 36 échecs
  préexistants du bac inchangés. La décompilation KOTLIN reste honnête
  (nulle — l'étage 1 n'a pas de décompilateur, le choix embarquable
  attend son ADR).
- 2026-12-12 (jour trois) — chantier 162 fermé : LA FACTURE IME DE
  LA RÉFÉRENCE (le terrain du jour trois : « l'IME n'est pas aussi
  bien géré que l'éditeur tiers », l'analyse croisée à la référence ↔
  Pigma) : LE BATCH D'ANNULATION (UndoStack.beginBatchEdit/
  endBatchEdit + editTransaction — la composition entière de Gboard
  vaut UNE unité d'annulation, la facture MultiAction de la
  référence ; l'annulation au milieu d'un batch l'engage d'abord,
  jamais la pile ne reste bloquée) ; LA RÉGION DE COMPOSITION SE
  DÉCALE aux éditions externes (shiftComposing, le miroir du
  ComposingText.shiftOnInsert/shiftOnDelete — l'IME ne remplace plus
  une plage périmée) ; L'EMOJI SE SUPPRIME ENTIER (clusterWidthLeft/
  Right : la paire de substitution, les sélecteurs de variation,
  l'articulateur ZWJ et son cluster, les drapeaux — la machine à
  états de la référence en partie servie, bornée à huit marches) ;
  LA POSITION DU CLAVIER se joue (positif : depuis la fin du texte
  posé, négatif : depuis son début) ; LE TEXTE EXTRAIT (le mode
  paysage des claviers, borné à l'IPC) ; L'HYGIÈNE de l'annulation
  (la composition meurt, la connexion repart neuve). Preuves :
  UndoStackTest (4 neufs), ImeBatchIT (6 — le mot composé se défait
  d'UNE annulation, la région se décale, l'emoji et la famille
  composée se suppriment entiers), 48 tests de cœur et 199
  d'éditeur verts.
- 2026-12-12 (jour trois) — chantier 161 fermé : LA GLISSADE DU
  DOIGT (le terrain du jour trois : « Pigma manque fluidité,
  parfois quand je fais scroller je ressens des lags », l'analyse
  croisée de l'éditeur tiers ↔ Pigma) : L'INERTIE de la référence
  (VelocityTracker + OverScroller, la boucle computeScroll
  rebouclée au VSYNC par postInvalidateOnAnimation — le doigt qui
  lâche, le texte CONTINUE ; le contact neuf la tue) ; LE DRAG
  aligné au vsync (les ACTION_MOVE s'y coalescent) ; LES BORNES À
  O(1) (la géométrie mémoïsée par version — texte, plis, coupe,
  mesures : visibleRowCount et maxScroll ne balayent plus le
  document à chaque événement de toucher, le préfixe des rangées
  porte le repérage de ligne en BINAIRE sous soft wrap, la coupe
  s'éteint proprement au basculement) ; ZÉRO ALLOCATION PAR TRAME
  (la fenêtre de ligne CACHÉE PAR RÉVISION — chips et ligatures,
  les lignes servies en BITSET — l'étiquette de fusion ne balaye
  plus les jetons à chaque trame, les numéros de gouttière CACHÉS
  PAR LIGNE) ; l'odomètre comptait deux fois. Preuves :
  LayoutModelTest (4 neufs — la géométrie mémoïsée, le repli
  binaire au verdict exact, la cachée jamais comptée), GlideIT (le
  balayage qui lâche continue, le contact neuf fige), le toucher
  caractérisé vert, 196 tests d'éditeur verts. DEUX IT
  préexistants échouent au bac AVANT comme APRÈS (vérifié au
  stash — seuils de pixel à 0,5 près : le rendu du bac rastérise
  autrement).
- 2026-12-12 (jour trois) — chantier 160 fermé : LA FRONTIÈRE DU
  LANGAGE (le terrain du jour trois : « lorsque j'ouvre d'autres
  types de fichiers que ceux supportés par Pigma ça crash — testé
  avec joide, l'application a crashé — l'éditeur tiers gère cela
  mieux », l'analyse croisée `rapport-tiers-vs-pigma.md`) : la langue
  NULL devient la famille NEUTRE (`setLanguage`/`openDocument`
  gardés, JAMAIS la NPE du `requireNonNull` — `byFileName` ne rend
  plus null : l'inconnu sert PLAIN, la recette EmptyLanguage de la
  référence) ; LA LECTURE BORNÉE du sample (plafond 2 Mo refusé
  AVANT l'octet lu, reniflement binaire — un NUL dans l'en-tête
  refuse le mojibake, l'UTF-16 aux octets nuls légitimes jamais
  refusé, l'inconnu « Texte » — plus jamais Java par défaut) ;
  L'HÔTE suit (joide : le miroir du plafond et du reniflement dans
  `readFile` — la faillure propre, le message lisible, l'état net).
  Preuves : `ByFileNameFallbackTest` (3 — l'inconnu neutre, les
  connus connus, jamais null sur le spectre), `UnsupportedFileIT`
  (5 — le png décodé s'ouvre et se dessine, la ligne géante de
  300 000 colonnes, la langue null, les contrôles, la frappe dans
  le binaire), `DocumentStoreTest` (3 neufs — binaire refusé au
  message lisible, gros refusé avant l'octet, UTF-16 jamais refusé).
- 2026-12-12 (jour deux) — chantier 158 fermé : LA RELÈVE DU CLAVIER ET
  LA FACTURE EXACTE (le terrain de retour de JoIDE : « le curseur ne
  clignote pas… plus long que le petit rectangle des {} », « les
  fermantes ne sont pas ajoutées », « enter… les espaces ne sont pas
  ajoutés », « je ne peux toujours pas faire défiler la liste », « le
  fqn sous le mot en cours comme codeassist », « le poppup
  débordement Scroll fond sélection », « le i/N impossible
  d'interagir », « toolbar de sélection gone quand débordement est
  affiché », « le minimap comme CodeAssist, agrandir la section undo
  redo », « les squiggle de diagnostic comme dans codeassist ») : LE
  CURSEUR CLIGNE (530 ms, solide à la frappe — la hauteur de la
  POLICE, la géométrie du cadre de paire) ; L'ÉDITION INTELLIGENTE
  (SmartEdit, la recette de la référence : paire fermée au caret,
  fermant sauté, citation appariée, paire vide effacée, ENTRÉE
  INDENTÉE — unité détectée du document, paire étalée sur trois
  lignes, fermant aligné à son ouvreur, queue d'opérateur au cran) ;
  LE DÉFILEMENT FLUIDE des listes (résidu visible, pouce au prorata,
  clip au conteneur, snap au relâchement — complétion, bulle
  d'import AVEC fenêtre plafonnée 6, débordement) ; LE DÉBORDEMENT
  arme au DOWN (fond de sélection translucide) et JOUE à l'UP ; LA
  BARRE DE SÉLECTION cède au débordement vivant ; LA COMPLÉTION À
  DEUX LIGNES (le FQN SOUS le mot, le type à droite — la facture
  exacte) ; LES TOKENS DE LA RÉFÉRENCE (13,5/12,5 sp, 240-340 dp,
  rangée 40 dp, radius 14, fond OPAQUE ; signature 38 %/60 % bornée
  [120,240]/[160,420]) ; LE GOTO OUVRE L'ONGLET (la cible du MÊME
  document part à l'hôte — l'onglet s'active) ; LA BULLE D'IMPORT
  PROACTIVE (600 ms au repos sur une ligne diagnostiquée — la
  lightbulb de la référence) ; LE SQUIGGLE de la référence (amplitude
  1,6 px, pas 2,2, trait 1,4, posé au bas de ligne) ; LA MINIMAP à 28
  dp, section annuler/rétablir AGRANDIE (pastilles 28, barre 56).
  Preuves : `SmartEditTest` (16 comportements JVM), la suite
  `:editor:testDebugUnitTest` verte.
- 2026-12-12 — chantier 157 fermé : LA BARRE DE SÉLECTION REFONDUE À LA
  FACTURE DE CODEASSIST (le terrain de JoIDE : « toolbar de sélection
  identique à celui de CodeAssist ») : les pastilles PLAINES sur la
  pilule opaque cerclée (respirations 11/4/1 dp de la référence), la
  pastille ARMÉE se teinte (fond d'accent, libellé à l'accent), l'ENTRÉE
  EN POP (échelle 0,96→1, fondu 160 ms, ombre douce) puis la CASCADE
  par pastille (30 ms d'écart, montée 5 dp), et COUPER rejoint COPIER
  (`cutSelection` devient public).
- 2026-12-12 — chantier 156 fermé : LA CARTE DE SIGNATURE REFONDUE À LA
  FACTURE DE CODEASSIST (le terrain de JoIDE : « refait le design du
  popupview aide signature… identique à celui de CodeAssist ») : le
  sélecteur « ‹ i/N › » vit AU-DESSUS (flèches à l'accent, compte
  secondaire), l'actif à l'accent et AU GRAS (les autres à l'encre du
  texte), LA FENÊTRE ±1 voisin au-delà de 5 paramètres (« … » atténué),
  LE GONFLEMENT au long-appui (500 ms : la signature entière + un filet +
  la documentation sans abréviation — le relâchement garde, le tap
  replie, la traîne retire), les respirations de la référence (12/7 dp,
  écart 6 dp). `SignatureCardTest` demeure verte (l'API vit).
- 2026-12-12 — chantier 155 fermé : LA ROTATION PRÉPARE LA GÉOMÉTRIE
  (le terrain de JoIDE : « quand je mets en mode paysage, l'éditeur
  bugue ») : `onSizeChanged` recalcule les colonnes de coupe du wrap à
  la largeur neuve (celles de l'ancienne largeur coupaient aux mauvais
  endroits), re-borne le défilement aux murs neufs et ramène le caret
  à l'écran — la vue n'ignorait plus aucun changement de taille.
- 2026-12-12 — chantier 154 fermé : LE FOND DE SÉLECTION PORTE LES
  COINS DE LA CARTE (le terrain de JoIDE : « quand son fond de
  sélection est sur le premier de la liste il doit aussi avoir ce
  corner radius ») : la première rangée visible porte les coins HAUTS
  de la carte — le fond de sélection et le filet d'accent suivent le
  rayon du style (`drawRowBackground` : chemin aux huit rayons,
  allocations zéro à la trame ; la rangée du milieu reste droite).
- 2026-12-12 — chantier 153 fermé : LE DOIGT CHOISIT (le terrain de
  JoIDE : « le moins touché, la sélection est faite sans même que
  j'aie eu le temps de choisir ») : la complétion, la signature, la
  barre de sélection et la carte d'actions rapides ARMENT au DOWN et
  JOUENT à l'UP — la discipline prouvée de la famille des listes (la
  traîne au-delà du seuil défile au lieu de jouer) ; la rangée armée
  se voit (elle devient la surlignée).
- 2026-12-12 — chantier 152 fermé : LE DELETE DURCI (le terrain de
  JoIDE : « même quand j'appuie sur delete ») : `EditCommands.applyEdit`
  calle la plage au tampon (une composition IME résiduelle ou une plage
  d'analyse périmée ne lève plus `IndexOutOfBounds`), une exception dans
  la pose appelle `rollback()` avant de remonter (le tampon revient à
  son état d'avant), et `deleteAround` calle le curseur.
- 2026-12-12 — chantier 151 fermé : LES DIAGNOSTICS NE TUENT PLUS
  L'ATELIER (le terrain de JoIDE : « plusieurs diagnostics publiés,
  l'application bugue, même quand j'appuie sur delete ») : LA
  PUBLICATION est fil-sûre (`setServerDiagnostics` → `postInvalidate`
  — le fil du lecteur n'appelle plus jamais `View.invalidate()`), et
  LE MARQUEUR DE GOUTTIÈRE ne paie plus la carte à la trame
  (`DiagnosticController.markerSeverityAt` : la sévérité se lit dans
  les entrées de l'hôte, les âmes ondulées du serveur et l'analyse
  locale, SANS question — la tempête des codeActions par trame — deux
  lignes à diagnostics visibles suffisaient à geler l'atelier — est
  morte ; les marqueurs voient AUSSI les diagnostics du serveur).
- 2026-12-12 — chantier 150 fermé : L'AIDE DE SIGNATURE VIT DANS L'APPEL
  (le terrain de JoIDE : « le curseur placé après un « ( » ne montre
  rien… le popup devrait suivre les paramètres pendant la frappe ») :
  LA PORTE LOCALE `SuggestionController.caretInsideCall` (l'ouvrante
  non fermée à profondeur nulle, fenêtre bornée) arme la naissance de
  la carte, `LspEditor.resetProviders` ne jette plus la réponse en vol
  à chaque didChange (la dernière question gagne, l'anti-clignement
  garde la réponse d'avant pendant le vol), le fournisseur honore la
  capacité `signatureHelp`, et le repli local saute les lignes mortes
  de l'index (le crash du delete dans onDraw).
- 2026-12-12 — chantier 149 fermé : LE GOTO PART DU DÉBUT DU SYMBOLE
  (le terrain de JoIDE : « les go to ne fonctionne pas… ça dit aucune
  définition, de même pour les autres goto ») : la position LSP partait
  de la FIN du mot sélectionné — hors du jeton, le serveur répondait
  vide. `EditorView.symbolOffsetAtCaret()` rend le début du mot porté,
  `LspEditor.caretPosition()` le prend pour TOUTES les navigations
  (définition, déclaration, implémentation, type, aperçu, renommage,
  surlignage) et les usages passent la colonne du début du symbole.
- 2026-12-10 — chantier 146 fermé : LA PROGRESSION EN DIRECT ET LE
  COLIS MANQUANT (le retour du terrain JoIDE sur l'intégration
  forge-lsp 0.1.2) : l'indexation des serveurs se VOIT désormais
  (`$/progress` décodé en `LspProgress`, la capacité
  `window.workDoneProgress` déclarée dès que l'hôte pose son écouteur
  — la discipline du 135 demeure, un écouteur muet ne déclare rien
  —, le registre y met le NOM du serveur) ; le genre
  `quickfix.dependency` ROUTE vers l'hôte (`LspCodeAction.data`
  voyage, `LspEditor.setDependencyFixListener`, le glyphe du COLIS à
  l'ampoule et à la carte de diagnostic — sans écouteur le correctif
  ne s'affiche pas) ; la façade pose son écouteur de sélection PAR
  AJOUT (l'hôte branché avant l'attache n'est plus mueté) ; la
  POLITIQUE DE CODE redevient verte (31 violations préexistantes
  corrigées, le fuzz documenté, la course du test de fenêtre rendue
  déterministe). Version 1.4.0.
- 2026-12-03 (soir, suite) — chantiers 123 à 125 fermés : LES LEXEURS
  DÉDIÉS Python/JavaScript (triples, f-chaînes, regex contre division,
  gabarits imbriqués — la CI passe à JDK 21, le canon des tables DFA),
  HTML/CSS (états plats, règles-à imbriquées) et LA PUBLICATION
  Central préparée (groupe io.github.jjoblab, POM complets, étape de
  180 fichiers, signature branchée, guide pas à pas — compte et clef
  au propriétaire).
- 2026-12-03 — chantiers 120 à 122 fermés : LE BLAME EN LIGNE (le
  récit du dépôt au repos du curseur, la correspondance pure aux
  étirements), LES LECTURES DE L'HÔTE (le cycle d'annulation se dit,
  la borne de sauvegarde chevauche la révision — le compteur de
  diagnostics vivait déjà) et LE LANGAGE NEUTRE plus LE PONT COMPOSE
  documenté (deux demandes P2 du filet de l'hôte).
- 2026-12-03 — chantiers 118 et 119 fermés : LA CARTE DE RETOUR (le G2 —
  les anciennes lignes au tap sur la barre, la restauration en une
  unité d'annulation) et LA PREUVE PURE de la géométrie de la réglette
  (le mapping du pouce, son inverse, le seuil, les graduations —
  sans le canevas).
- 2026-12-03 — chantier 117 fermé : LA RÉGLETTE DE STRUCTURE — la carte de
  tirets laisse la bande à la réglette de l'éditeur de référence : le
  rail, les graduations des déclarations, le pouce draggable, la bulle
  qui nomme la déclaration atteinte ; l'apparition au défilement
  seule, le pouce seul prend le doigt, la barre des pastilles demeure.
- 2026-12-03 — chantier 116 fermé : LA FLÈCHE D'EXÉCUTION DES TESTS — la
  ligne de l'annotation de test porte le triangle pointé au vert (la
  cascade de la colonne des icônes l'accueille), le tap à la gouttière
  dit sa ligne à l'hôte (Pigma n'exécute rien, il décore) ; l'onglet
  « Tests » du sample montre le geste. Au passage, le premier prérequis
  du scénario LSP des onglets s'attend désormais comme ses suites (la
  publication court sur le fil de lecture — la machine chargée la
  retardait de secondes).
- 2026-12-03 — chantier 115 fermé : LES BARRES DE CHANGEMENT — `setChangeBase`
  pose la référence (l'hôte décide : dernier dépôt ou texte à
  l'ouverture), Myers rogné et plafonné la diff à la pause de frappe,
  l'interstice du chantier précédent porte les barres (vert, ambre, le
  chevron rouge à la frontière) ; la démonstration pose la référence à
  chaque ouverture d'onglet — la frappe y fait vivre les barres.
- 2026-12-03 — chantier 114 fermé : LA GÉOMÉTRIE DÉLIMITÉE DES COLONNES —
  `GutterColumns` porte les bornes nommées (le défaut du terrain : un
  numéro à quatre chiffres recouvrait les icônes, l'icône d'aperçu vivait
  dans le champ des numéros, les icônes s'empilaient au même centre) ;
  la gouttière passe à 80/52 dp, l'interstice de la barre de changement
  s'y réserve sa place (le chantier suivant y peindra la barre) ; au
  passage, huit commentaires du module d'IA rendent la politique de
  langue (les mentions de suivi partent, un commit propre).
- 2026-12-02 — chantier 113 fermé, `v1.0.2` posée : P-1 de JoIDE — LES POSITIONS ABSOLUES (`caret`, `selectionStart` à -1 près, l'ancienne
  signature demeure, le filet reporte la géométrie) et P-2 — le mot noir
  sur blanc sur `capabilities()` dans INTEGRATION.md. JoIDE peut
  désormais implémenter FIX/EDIT_SELECTION à offsets vrais et débloquer
  sa complétion en ligne.

- 2026-12-02 — chantier 112 fermé, `v1.0.1` publiée sur JitPack : LES
  RÉGLAGES DE L'HÔTE — le taquet de tabulation se pose
  (`setTabSize`, la table des guides au six arguments s'y aligne,
  l'ancienne signature garde le taquet de quatre) et la numérotation
  se retire seule (`setLineNumbersEnabled`, la gouttière resserrée à
  44 dp garde marqueurs et plis au pixel près) ; l'écran de
  préférences de l'hôte y parle à la vue au fil de l'eau
  (INTEGRATION.md, section « les réglages de l'hôte »).

- 2026-11-27 — LA PREMIÈRE VERSION PUBLIÉE : `v1.0.0` sur JitPack
  (`com.github.jjoblab.Pigma:editor:1.0.0` — le build y est OK, les
  six modules bibliothèques y vivent avec leurs sources ; jitpack.yml
  porte le JDK 17 et la publication seule, la preuve des tests demeure
  au dépôt) ; INTEGRATION.md documente la voie publiée à côté de la
  voie des sources.

- 2026-11-27 — chantier 111 fermé : le DÉBORDEMENT AU TRAIT — chaque
  option du popup « … » de la barre de sélection porte SA NATURE
  (vingt-cinq glyphes au peintre partagé ActionGlyphs, six natures
  de plus : ciseaux, cadre, croix, planche, horloge, triangle) ;
  l'éclair demeure le défaut au trait (la boucle fermée — le plein
  reste à l'ampoule) ; la preuve aux pixels vit à OverflowIconIT.

- 2026-11-27 — LA FEUILLE RATTRAPE LES CHANTIERS 97 à 110 : la table
  porte les quatorze rangées (le bug des onglets A1–A4, la couche IA
  B0–B7, les deux retours de terrain du propriétaire — la gouttière
  et les icônes de l'ampoule) ; l'historique des commits de la
  période fut réattribué à `jjoblab <olson12jb@gmail.com>` et poussé
  (force) — la règle de conduite y retrouve son compte. LA MISSION
  DU PROMPT « BUG D'ONGLETS, PUIS COUCHE D'INTÉGRATION DE L'IA » SE
  REFERME : la partie A (le bug des onglets) et la partie B (la
  couche IA — B0 à B7) sont faites, hors périmètre demeure
  l'explicitement exclu (tout client réseau, chat contextuel, mode
  agent, arbre syntaxique avancé).

- 2026-11-27 — chantier 110 fermé : le retour de terrain des icônes
  — chaque option de l'ampoule porte SA NATURE au trait (dix-neuf
  glyphes à la grille 24, la façon de SeverityIcon) : l'éditeur,
  l'entourage, les extraits, l'hôte, le serveur et l'assistant s'y
  lisent d'un coup d'œil ; l'éclair d'action demeure le défaut des
  entrées qui ne disent rien (preuve aux pixels : natures distinctes
  peignent distinct, QuickIconIT au mode graphique natif).

- 2026-11-27 — chantier 109 fermé : B7 — la voix de l'assistant
  (« Assistant ouvert » — sa popup porte SON annonce, la
  documentation garde la sienne) et la cible à 48 dp (le bouton
  ANNULER de l'attente respire, borné à la boîte ; la croix de la
  barre d'instruction pareil) ; les réponses demeurent des DONNÉES,
  les vingt-neuf chaînes localisées, aucune journalisation, aucun
  réseau.

- 2026-11-27 — chantier 108 fermé : B6 — l'« IA de démonstration »
  du sample (FakeAiBackend déterministe, le flux par morceaux à la
  file du thread principal, aucun réseau) et son INTERRUPTEUR au
  drawer — éteinte par défaut, aucune action d'IA ne se propose sans
  lui ; les états joués (indisponible, délai, refus, muette,
  démesurée) éprouvent les phrases de panne au doigt.

- 2026-11-27 — chantier 107 fermé : B5 — le commentaire de
  documentation se pose AU-DESSUS DE LA DÉCLARATION (la structure
  dit le point de pose, le moteur rend le texte) et vit l'aperçu du
  105 ; le test écrit se rend À L'HÔTE et se lit à la popup — Pigma
  n'en crée jamais le fichier.

- 2026-11-27 — chantier 106 fermé : B4 — le TEXTE FANTÔME : la
  machine pure GhostTextState (JVM, l'horloge injectée), le calque
  au caret (jamais écrit au tampon avant l'acceptation, les masques
  obligatoires à chaque trame), TAB pose tout, les balayages posent
  le mot ou tout ou rejettent, l'annonce « Suggestion disponible » —
  désactivée par défaut, l'hôte seul l'arme.

- 2026-11-27 — chantier 105 fermé : B3 — la modification par
  instruction (la pastille à la barre de sélection, la barre
  d'instruction, la sélection et l'instruction voyagent) et L'APERÇU
  des trois verdicts (Accepter / Rejeter / Réessayer — l'acceptation
  seule pose, UNE unité d'annulation, le contenu non fiable se
  borne) ; les ERREURS NÉES se signalent à la passe d'analyse close
  ; la correction du 104 migre à l'aperçu (le critère du rapport :
  toute modification passe par un aperçu).

- 2026-11-27 — chantiers 98 à 101 fermés : LE BUG DES ONGLETS (partie
  A du prompt) — la pastille du diagnostic meurt au changement de
  contexte (A1, inscrite au gestionnaire), l'état PAR DOCUMENT vit
  (A3 — DocumentState, l'annulation et les plis survivent au
  voyage), le sample porte un document PAR ONGLET (A2 — le serveur
  ne voit jamais le contenu d'un onglet sous l'URI d'un autre), les
  réponses tardives d'un ancien document SE JETTENT (A4 — la
  génération de document les garde).

- 2026-11-27 — chantiers 102 à 104 fermés : LA COUCHE IA (B0 à B2 du
  prompt) — le module :ai PUR (le contrat de l'hôte, une DONNÉE
  jamais une instruction, aucun nom de fournisseur), la préparation
  du contexte et ses crochets TOUJOURS appliqués (la politique
  exclut avant de proposer), la façade AiAssistant (l'ampoule et
  l'étage des correctifs aux capacités déclarées, le vol annulable,
  les réponses vérifiées, le bloc englobant de la profondeur
  d'accolades).

- 2026-11-27 — chantier 97 fermé : le retour de terrain de la
  gouttière — la gouttière MAIGRIT sans ombre (les icônes de pli se
  lisent), la minimap se tait PAR DÉFAUT (l'hôte seul la demande),
  la carte de diagnostic DÉFILE au doigt.

- 2026-11-27 — chantier 96 fermé : la paperasse rattrape le code —
  D16 (l'arbre du module :editor dans ARCHITECTURE.md porte les
  packages réels, accessibility/ compris), D19/D20 (la coquille
  MEMORRY_ANCHOR_INTERVAL corrigée au commentaire), editor/README
  porte la rangée popups/ entière (vingt-neuf cartes, le PopupHost)
  et l'extrait openDocument, INTEGRATION.md porte les deux traits du
  95 ; les README relus ne portaient rien de faux.

- 2026-11-27 — chantier 95 fermé : l'intégration facile —
  `EditorView.openDocument` (le langage, le texte, les extraits
  standard du langage, le document aux récents, d'un seul appel) et
  `LspEditor.connectEmmyLua` (l'espace de travail, le document, le
  processus, la liaison, d'un seul appel — la stderr parlante rendue
  par `lastEmmyLuaError`) ; l'écran de démo ne garde que ce qui
  revient à l'hôte ; INTEGRATION.md reflète les deux traits ; le
  stub du vieux harnais gagne `getCacheDir`/`getApplicationInfo`.

- 2026-11-27 — chantier 94 fermé : le retour de terrain du plan des
  popups — huit défauts signalés, trois causes racines (le
  placeholder sans taille, le tir qui jouait sa rangée — reproduit
  au harnais AVANT correctif (`PopupTouchIT`), la complétion qui
  couvrait les barres), le geste des cartes refondu (désarmement au
  seuil, DÉFILEMENT à la traîne — le doigt sert enfin les barres de
  défilement dessinées), le curseur des champs clignote
  (`FieldCaret`), le flot de pose glisse (`PopupFloat` — JVM pur
  éprouvé), la revue entière des popups contre le rapport y est
  consignée (D-P7 et M7 n'étaient au plan d'aucune étape — à la
  feuille prochaine).

- 2026-11-27 — chantier 93 fermé : la sixième étape du plan des
  popups, la dernière — D-P8 réglé (PopupStrings : la source unique
  des chaînes posée par l'hôte, immuable au bâtisseur — les
  quatorze cartes à libellés fixes y vivent, les entrées de la
  façade du serveur aussi ; sans consigne, rien ne change), D-P9
  réglé (les rangées en NŒUDS VIRTUELS : le contrat VirtualRows sur
  la base des listes, le fournisseur de nœuds à la vue, la carte
  vivante s'y lit et s'y joue ; la cible tactile auditée à
  48 dp — la bulle d'import et le pied de l'aperçu grandissent).
  LE PLAN DES POPUPS DU RAPPORT SE REFERME (88–93).

- 2026-11-27 — chantier 92 fermé : la cinquième étape du plan des
  popups — M14 réglé (la bulle de la suggestion d'import : compacte
  AU-DESSUS DU MOT, ouverte en liste à plusieurs candidats, les
  correctifs d'import du serveur y surfacent — le genre du protocole
  les y distingue, le serveur de démo en rend deux à un mot non
  résolu), M3 née (la définition en aperçu — les lignes de la
  déclaration se lisent, « Ouvrir » y saute), M4 née (l'aller au
  symbole — `workspace/symbol` à la session, le filtre à la
  frappe, les deux sources), M5 née (les fichiers récents — la
  mémoire plafonnée, les emplacements suivis aux sauts), M15 née
  (l'aperçu du renommage — les cases retiennent, « Appliquer » pose
  les retenues), M18 née (l'entourer de — les paires et les blocs du
  langage, une unité d'annulation), M21 née (les extraits — le
  registre de l'hôte, le champ posé sélectionné).

- 2026-11-27 — chantier 91 fermé : la quatrième étape du plan des
  popups — D-P3 réglé (le choix de cibles : l'aller-à à plusieurs
  résultats ouvre LA carte, plus de saut aveugle à la première),
  R-D réglé (la structure du fichier vit SA carte dédiée — les
  glyphes de nature, le symbole courant au gras, le FILTRE à la
  frappe —, le détournement de la carte d'actions meurt), M13 née
  (la liste des problèmes groupée, le choix y navigue), M20 né
  (l'historique du presse-papiers : la copie d'avant se colle au
  doigt). M14 (la suggestion d'import) part à l'étape suivante — le
  serveur de démo Lua n'en rend aucun correctif, l'éprouver y
  serait mensonge.
- 2026-11-27 — chantier 90 fermé : la troisième étape du plan des
  popups — D-P4 réglé (PopupHost : un seul état « popup active »,
  l'exclusion mutuelle des flottantes et des barres à champ, la
  fermeture de contexte qui range la liste inscrite ENTIÈRE — le
  popup fantôme meurt là où il naissait : la liste de fermeture
  qui oubliait une carte), R-F entamé (CardBase/ListCard : la
  pose, les murs, la croix, la fenêtre de rangées et la barre de
  défilement partagées — UsageCard et DiagnosticCard migrées,
  les suivantes à la file).
- 2026-11-27 — chantier 89 fermé : la deuxième étape du plan des
  popups — D-P2/D-P6/D-P5 réglés (les candidats de complétion
  ENTIERS et résolus, les surcharges de signature vivent, le survol
  porte son balisage), M8/M9 nés (le panneau de documentation de
  complétion, le corps Markdown qui défile au doigt).
- 2026-11-27 — chantier 88 fermé : la première étape du plan des
  popups — D-P1 réglé (le survol n'attend plus sur le fil
  d'interface : la popup vit immédiate, la réponse la remplace),
  R-C réglé (la commande unique des usages : la carte vit immédiate
  au repli, le serveur y remplace sa liste, plus de saut aveugle),
  R-A réglé (ActionRegistry : les cinq actions d'édition définies
  une seule fois, lues par les deux cartes).
- 2026-11-27 — chantier 87 fermé : D6/R1 ACHÈVENT le découpage de
  la vue (TouchController — l'état du toucher : la mémoire du
  contact et ses verdicts, horloge injectée, JVM pur) ; le retour
  de terrain : la pastille du diagnostic naît AU-DESSUS DU MOT
  (l'ampoule au trait de l'étage des correctifs — BulbIcon
  partagé, hors gouttière qui porte déjà le marqueur) ; la feuille
  s'ouvre sur le plan des popups du second rapport (chantiers
  88-93, son §9).
- 2026-11-26 — chantier 82 refermé sur un retour de terrain : les
  deux régressions des plis réparées — le chevron du pli ouvert
  renaît (le correctif du chevron bas l'avait emporté avec lui :
  plus AUCUNE icône), la coupe de l'en-tête replié s'applique
  VRAIMENT (reveal se calculait puis personne ne le lisait : le
  « {…} » se peignait par-dessus l'en-tête entier), le placeholder
  sans ouvrant vit à la fin du texte visible (plus dans la
  gouttière, à la colonne −1) et ne dérive plus au défilement
  horizontal (le scrollX s'y comptait deux fois). FoldRenderingIT
  (rendu natif, à la leçon de la capture) éprouve les trois faits
  aux pixels — chacun échoue sur le code d'avant.
- 2026-11-26 — création ; historique des 113 commits réattribué à
  `jjoblab <olson12jb@gmail.com>` et poussé (force) — les 3 commits
  « Z User » de la période des vagues 44-46 rewriting.
- 2026-11-26 — chantier 79 fermé : D11 réglé — les 401 artefacts
  de la construction se pinillonnent par sommes SHA (le mode
  strict passe le check et l'APK), la régénération et le passage
  aux signatures se documentent au gradle/VERIFICATION.md.
- 2026-11-26 — chantier 78 fermé : B7 (historique) réglé — les
  versions par geste remplacent les traces par caractère (pause de
  2 s, plage occupée après le geste, texte d'avant, budget de
  32 768 caractères) ; la restauration remet la plage exacte (plus
  d'écrasement de ligne décalée, plus de troncature à 400). Les
  usages portent leur extrait de ligne.
- 2026-11-26 — chantier 77 fermé : D5 réglé — le package
  accessibility/ vit (le nœud se remplit : classe d'éditeur,
  fenêtre de texte bornée autour du curseur, sélection, huit
  actions ; les événements de frappe et de sélection se remplissent).
- 2026-11-26 — chantier 76 fermé : D8 réglé — le stderr du serveur
  se vide au fil de fond (un serveur bavard ne fige plus le tuyau),
  l'arrêt accorde sa grâce puis son tue-loup ; le test du serveur
  bavard (512 Ko) l'éprouve.
- 2026-11-26 — chantier 75 fermé : B1 réglé — le contrôle de type
  vit dans BracketMatcher (syntax), les marches avant/arrière de
  l'encadrement le vérifient, les diagnostics portent la pile des
  signes et nomment la faute.
- 2026-11-26 — chantier 74 fermé : D2/R3 réglés — le pont IME
  se complète (lectures contextuelles, région de composition par
  le clavier, majuscules contextuelles) ; les stubs du vieux
  harnais suivent.
- 2026-11-26 — chantier 73 fermé : D12 réglé — le binaire x86_64
  (7,9 Mo, émulateur seul) sort du dépôt, sa provenance se consigne
  au arm64 restant.
- 2026-11-26 — chantier 72 fermé : D10 réglé — les deux listes
  d'écouteurs du tampon passent aux listes copiées à l'écriture ;
  le test du partant pendant sa notification l'éprouve.
- 2026-11-26 — chantier 71 fermé : D9 réglé — le fil de fond
  compte ses échecs (AtomicLong + message gardé), la montre se
  referme à l'échec, le journal en dit la cause.
- 2026-11-26 — chantier 70 fermé (le 69 a fusionné au 64) : D3
  réglé — la version de document croît strictement PAR URI
  (ConcurrentHashMap), didOpen repart à 1, didClose range sa
  version ; le test des deux documents alternés l'éprouve.
- 2026-11-26 — chantier 68 fermé : B5 réglé — le tap au-delà de
  la fin visible d'un en-tête replié rouvre le bloc (le placeholder
  se clique à la leçon de la référence) ; les chevrons vivaient déjà
  au panneau de la gouttière depuis la vague 49.
- 2026-11-26 — chantier 67 fermé : B2 réglé — la zone tactile de
  la minimap se borne au bas du document rendu (`mapBottom`), le
  drapeau public `setMinimapEnabled` la retire entière ; le
  scénario du harnais réel éprouve le tap sous la carte.
- 2026-11-26 — chantier 66 fermé : B6 réglé — l'Entrée (par
  événements et par touche d'action) clôt la composition AVANT
  d'insérer le saut de ligne ; le scénario du harnais réel
  l'éprouve (composition posée, Entrée, un seul saut, aucun
  fantôme).
- 2026-11-26 — chantier 65 fermé : `INTEGRATION.md` à la racine
  (dépendance, vue, langage, thème, LSP, la capture) ; la capture
  vient du test `ScreenshotIT` — Robolectric en mode graphique
  NATIF rasterise les vraies polices, le PNG de 61 Ko se régénère
  par `:sample:testDebugUnitTest`.
- 2026-11-26 — chantier 64 fermé : le harnais réel (Robolectric)
  vit aux tests du sample, D1/R2 réglés dedans. Le check complet
  exige `--max-workers=1` dans le bac (4 Go : le démon et le test
  du vrai cadre s'entre-tuent sinon).
- 2026-12-03 — chantiers 128-130 fermés : la longue traîne des
  langages (douze profils génériques : C, C++, C#, Go, Rust, Swift,
  PHP, Ruby, Shell, YAML, TOML, INI ; TypeScript par le lexeur
  JavaScript armé des mots propres ; `GenericLexer.FAMILY_SCOPES`
  public — le « En retour » du filet ; `byFileName` complet, la
  lacune Python/JS/HTML/CSS/PLAIN corrigée), les preuves des
  lectures 126-127 (`ReadingsIT` : la casse de la recherche, les
  entrées de diagnostic, la composition IME, le mot propre du
  blame à l'encre), et les en-têtes épinglés au défilement (le
  « sticky line » : `folding/StickyLines` + le bandeau dans la
  vue, le tap d'un rang y ramène son en-tête,
  `setStickyLinesShown` le règle).

- 2026-12-10 — chantier 144 fermé : L'HISTOIRE DES CLIENTS (la
  demande du propriétaire pour JoIDE — « mettre à jour Pigma pour
  supporter correctement les LSP, surtout cette histoire de
  clients ») : LE CÂBLAGE DU CLIENT reçoit les serveurs TELS QU'ILS
  SONT (`LspSession.wireClient` — `LanguageClientAware`, la
  méthode `connect`, le setter `setClient`, et LE CLIENT RICHE en
  proxy dynamique : ses notifications propres se taisent, le
  protocole voyage, le serveur de forge y vit SANS modification) ;
  LE REGISTRE DE L'IDÉ À UNE VUE (la politique `setKeepAlive`, le
  catalogue `register`/`registered`, la racine
  `setWorkspaceRoot`, les arrêts explicites `shutdown`/
  `shutdownAll`) ; LE PASSAGE D'ONGLET SANS MEURTRE
  (`LspEditor.switchDocument` attache le neuf AVANT de détacher
  l'ancien, la définition vient du catalogue, la surcharge explicite
  la pose, `uri()`/`languageId()` rendent la façade traçable) ;
  l'écouteur du registre entend L'URI COURANTE (l'URI figée de
  l'attache muait les diagnostics du document arrivant) ; la bulle
  d'import reconnaît les genres réels (`quickfix.import.fqn` de
  forge, pas seulement `…import` exact). Preuves :
  `ClientWiringTest`, `WorkspaceKeepAliveTest` (module `:lsp`),
  `WorkspaceTabsIT` (module `:sample` — JAVA→XML→Java sans perdre
  un serveur, l'avis du retour atteint la façade).
