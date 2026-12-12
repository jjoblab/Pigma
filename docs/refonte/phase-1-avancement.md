# Phase 1 de la refonte du sample — l'avancement

Le squelette demandé par le plan prend forme, SANS JAMAIS casser le
filet : chaque déménagement se fait sur la suite VERTE (98-99 tests
du sample à chaque pas, la canonique complète avant chaque poussée).
L'ordre suit la règle du plan §10 : le graphe et l'état entrent
AVANT que quoi que ce soit se supprime.

## Ce qui vit hors de l'écran (le squelette de la phase 1)

| Pièce | Rôle | Commit |
| --- | --- | --- |
| `App` | le journal des plantages AVANT tout écran (une seule installation) et le GRAPHE des dépendances | 7c02141 |
| `di/DemoGraph` | la construction MANUELLE des dépendances (aucun cadre d'injection) | 7c02141 |
| `ui/main/MainViewModel` | l'ÉTAT de l'écran : les onglets, leurs états sauvés, le scénario, le langage du serveur — l'algorithme du passage d'onglet | 7c02141 |
| `domain/LanguageRegistry` | les correspondances nom → langage, identifiant de protocole, URI, texte | 7c02141 |
| `ui/sheet/MetricsSheet` | le PANNEAU DE MESURES, le journal du scénario, le veilleur du remplissage, la copie | 1a6863b |
| `ui/drawer/DrawerMenu` | les RANGÉES DU TIROIR : palettes, gros documents, Duo, journal des crashs, IA | 5a2cb15 |
| `ui/editor/EditorHost` | le CÂBLAGE : la façade LSP et ses boutons, le Duo, l'IA de démo, les opérations de document, l'ampoule, le démarrage, la restauration | d6d2d30 |
| `diagnostics/CrashDialogs` | les BOÎTES DE PLANTAGE : l'annonce à la réouverture, la consultation, la copie | bea5593 |
| `res/layout/activity_main.xml` + ViewBinding | la MISE EN PAGE se gonfle du XML ; les contenus construits (feuille, menu) prennent la place de leurs panneaux-hôtes — l'arbre des vues demeure celui de l'écran d'avant | 6e90a4b |

`MainActivity` : **1572 → 604 lignes** (la coque : la navigation, le
rafraîchissement coalescé, l'annulation, les quinze accesseurs
`harness*`).

## Le constructeur XML d'EditorView (le plan §10 appliqué)

La mise en page XML exigeait un constructeur
`(Context, AttributeSet)` que la vue n'avait pas — la règle du plan :
« si une API manque, l'ajouter à `:editor` plutôt que de la
contourner dans la démo ». Le constructeur lit les attributs du cadre
par le constructeur de base (l'identifiant inclus — un délégué à
`super(context)` les perdait, le dump de l'arbre gonflé l'a montré),
la naissance est celle du constructeur ordinaire.

## Ce qui reste pour fermer la phase 1

- **La barre d'état et l'annulation** (`updateStatus`, les boutons
  Annuler/Rétablir) → `ui/widgets/` (le plan les y prévoit) ;
- la cible « coque < 300 lignes » se joue AVEC la disparition des
  `harness*` (137 lignes d'accesseurs) — le plan la lie lui-même au
  critère global (« `MainActivity` < 300 lignes ; aucun
  `harness*()` dans `src/main` ») et leur suppression est à la
  PHASE 6, quand les essais migreront au graphe (§7 : chaque IT
  migré doit rester vert avant et après — jamais tout d'un coup).

Les 15 accesseurs `harness*()` demeurent : leur suppression est à
la phase 6, jamais avant — le filet d'abord.
