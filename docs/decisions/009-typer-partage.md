# Décision 009 — la frappe programmatique partage la recette du clavier

## Contexte

La barre de symboles de l'hôte (joide `PigmaEditor.key()`)
contournait l'édition intelligente : une insertion directe au
tampon (`insertAtCaret` privé → transaction brute). « ( » ne
posait jamais « () », « ↵ » posait un saut de ligne nu (le caret
tombait en colonne 0 après `class … () {`), « ⌫ » supprimait un
caractère brut. Dans le même temps, l'Entrée vivait en TROIS voies
distinctes côté clavier : le `commitText("\n")` du clavier
logiciel insérait nu, `sendKeyEvent(ENTER)` et la touche action
indentaient — et la touche `deleteSurroundingText` des claviers ne
passait pas par la paire intelligente.

## Choix

**UNE SEULE RECETTE : `input/SmartTyper`.**

- la vue publie l'API de la barre (`typeText`, `typeChar`,
  `pressEnter`, `pressBackspace`, `pressTab`) ;
- la connexion IME (`EditorInputConnection`) y DÉLÈGUE ses propres
  verdicts : le commit d'un caractère, l'événement DEL,
  `deleteSurroundingText`, l'événement ENTER, la touche action, le
  « \n » committé ;
- `typeChar('\n')` prend la voie de l'Entrée (le défaut du terrain
  — le saut committé s'insérait nu — vient de LÀ : la frappe
  d'un caractère n'était pas une Entrée) ;
- l'ordre des priorités demeure la facture du clavier : la carte à
  champ prend la validation (nouveau membre du contrat
  `completionEnterTaken` — la carte de complétion se voit aussi
  reconnaitre la validation que le commit lui donnait déjà via
  `applyEdit`), puis la carte de complétion, puis le tampon ;
- la sélection vivante se REMPLACE puis s'indente — les deux gestes
  en UNE unité d'annulation (`beginBatch`/`endBatch`) ;
- l'Entrée hors sélection prend le verdict de `SmartEdit.onEnter`
  (l'ouvrant avale ses blancs de queue, le KDoc continue son
  étoile, la flèche Kotlin ouvre son cran).

## Conséquences

- le clavier et la barre ne divergent plus jamais (une seule source
  de vérité du comportement) ;
- le contrat interne `EditorContract` gagne un membre
  (`completionEnterTaken`) — il est HORS API publique, il peut
  changer ;
- l'API publique de la vue gagne cinq méthodes : rien ne se
  casse (`insertAtCaret` demeure pour les hôtes qui veulent
  l'insertion franche) ;
- l'éprouve du `sendKeyEvent` au talon JVM est impossible (les
  accesseurs de `KeyEvent` sont finaux) : sa voie se prouve par la
  touche action qui partage le même typer, et par les tests du
  typer lui-même.
