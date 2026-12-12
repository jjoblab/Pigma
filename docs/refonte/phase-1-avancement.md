# Phase 1 de la refonte du sample — l'avancement

Le squelette demandé par le plan prend forme, SANS JAMAIS casser le
filet : chaque déménagement se fait sur la suite VERTE (98 tests du
sample à chaque pas, la canonique complète avant chaque poussée).
L'ordre suit la règle du plan §10 : le graphe et l'état entrent
AVANT que quoi que ce soit se supprime.

## Ce qui vit hors de l'écran (le squelette de la phase 1)

| Pièce | Rôle | Commit |
| --- | --- | --- |
| `App` | le journal des plantages AVANT tout écran (une seule installation) et le GRAPHE des dépendances | 7c02141 |
| `di/DemoGraph` | la construction MANUELLE des dépendances (aucun cadre d'injection) | 7c02141 |
| `ui/main/MainViewModel` | l'ÉTAT de l'écran : les onglets, leurs états sauvés, le scénario, le langage du serveur — l'algorithme du passage d'onglet | 7c02141 |
| `domain/LanguageRegistry` | les correspondances nom → langage, identifiant de protocole, URI, texte | 7c02141 |
| `ui/sheet/MetricsSheet` | le PANNEAU DE MESURES, le journal du scénario, le veilleur du remplissage, la copie (l'écran ne tient que la disposition du cadre) | 1a6863b |
| `ui/drawer/DrawerMenu` | les RANGÉES DU TIROIR : palettes, gros documents, Duo, journal des crashs, IA (les machines restent à la coque, les gestes y reviennent) | 5a2cb15 |

## Ce qui reste à l'écran (la suite de la phase 1)

`MainActivity` est passée de 1572 à 1275 lignes. Restent à déménager
pour atteindre la coque < 300 lignes :

1. **Les mises en page XML** (le plan §6 : ViewBinding, ressources
   de chaînes) — `buildLayout` part encore à la main ;
2. **le câblage LSP/Duo/IA** (les gestionnaires `onLsp*`,
   `attachDuo`, `detachDuo`, `onToggleDemoAi`) vers des
   contrôleurs — la phase 3 du plan les rejoindra au `ServerCatalog`
   et à `HostNavigation` ;
3. **les dialogues de plantage** (`showPendingCrashes`,
   `onOpenCrashJournal`) vers un écran dédié quand les phases 5-6 y
   viendront.

Les 15 accesseurs `harness*()` demeurent : leur suppression est à
la PHASE 6 du plan, jamais avant — le filet d'abord.
