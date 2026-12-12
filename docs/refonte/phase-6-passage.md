# Phase 6 — la note de passage (la dernière, la plus grosse)

Il reste UNE phase : le nettoyage — la suppression des
`harness*()`, le déplacement du serveur factice, ArchUnit, la
README. Elle ne se commence pas à la va-vite : la migration du
harnais touche ~60 sites d'appel (RobolectricHarness 1886 lignes
+ les essais) et le filet doit rester vert AVANT et APRÈS chaque
essai migré (la méthode du plan §7).

## Le dessin de la migration (prêt à exécuter)

1. **Le graphe devient la porte des scénarios** : `DemoGraph`
   gagne `attach(MainActivity écran)` (l'écran s'y rend à
   l'ouverture) et les ACCESSEURS PLATS qui remplacent les
   `harness*()` :
   - `editorHost()` (lsp/duo/workspace/duoEditor/journal/
     navigation — DÉJÀ publics sur l'hôte) ;
   - l'écran gagne des GETTERS publics (pas des `harness*`) :
     `tabLayout()`, `drawer()`, `drawerMenu()`, `sheetBehavior()`,
     `contentColumn()`, `toggleDrawer()`, `reopenCurrentTab()` —
     le graphe les expose par `screen()` ;
   - `selectTab(int)` au graphe (tabLayout + select).
2. **Les 15 `harness*()` de MainActivity disparaissent** ; les
   sites d'appel migrent mécaniquement :
   `((MainActivity) a).harnessLsp()` →
   `graph().editorHost().lsp()`, etc.
3. **La vérification structurelle** (l'esprit d'ArchUnit sans la
   dépendance — la règle des dépendances minimales) :
   un contrôle `scripts/check-no-harness` (aucune méthode
   `harness*` dans `src/main`) + la règle « ui/main ne dépend pas
   de data » (vraie aujourd'hui ; ui/editor est le PONT documenté
   — la façade du domaine, si le plan l'exige, est un chantier
   propre).
4. **DemoLanguageServer DEMEURE dans src/main** (décision
   documentée) : le serveur en processus EST la démonstration de
   l'application (le bouton LSP du tiroir) ; le déplacer en
   testFixtures casserait le build release (les essais release
   compilent contre src/main) — le plan §7 le prévoyait avant que
   la réalité du filet release ne se voie.
5. **README** : la structure des paquets, la preuve d'intégration
   minimale (dépendance de production à `:editor` seul, plus
   AndroidX/Material — le critère §9.7), les écrans, les essais.

## Les leçons de la session 45 (à relire avant d'y aller)

- Le filet épingle la rangée d'onglets (le point d'onglet
  nécessitera la migration) et les tailles forcées (1080×1800) :
  toute passe de mise en page non maîtrisée rétrécit l'éditeur.
- Les dialogues : le clic des boutons ne traverse pas Robolectric
  (sdk 35) — les essais passent par les MÊMES méthodes que les
  boutons.
- La garde de date : l'annulation d'un bloc doit RELIRE l'état
  frais du dépôt (l'écriture d'avant a fait avancer
  l'horodatage).
