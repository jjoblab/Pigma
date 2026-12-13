# L'application de démonstration (`:sample`)

L'hôte de démonstration — et la PREUVE de l'intégration minimale :
l'écran ne câble plus rien du serveur de langage (la façade
`LspEditor` de `:editor` le porte), il ne garde que ses boutons, son
panneau de mesures et sa mise en page. Android pur (l'activité ne
déclare que la bibliothèque d'édition).

## Ce que l'écran montre

- **Les onglets de langage** : la démo Java ouvre l'écran, les
  onglets portent les documents (Java, XML, HTML, CSS, JSON, Kotlin,
  Lua, Python, JavaScript, TypeScript, SQL, Tests) — le gros fichier
  (1 780 lignes) et le hors normes (52 004 lignes) éprouvent la
  fenêtre paresseuse et le mode gros fichier.
- **Le tiroir et la feuille basse** : le menu du tiroir porte le thème
  (six palettes) et les hors normes ; la feuille basse porte les
  mesures (première coloration, coût de demande, coût de frappe,
  lignes lexées, trame) — le journal du scénario se copie au
  presse-papiers en tableau prêt à coller (le relevé appareil de
  `docs/perf.md`).
- **Les serveurs de langage** : la démonstration (le serveur Java au
  même processus — parenthèses non appariées en diagnostics,
  mots-clefs documentés en survols, complétion et signature) et
  EmmyLua réel (le serveur Lua hors processus, embarqué en arm64,
  l'espace de travail dans le cache), l'écran des serveurs, les
  problèmes, la navigation d'ailleurs.
- **L'assistant IA de démonstration** : `FakeAiBackend` déterministe
  — les réponses parlent de la démonstration, jamais d'un fournisseur
  (Pigma ne connaît aucune IA, voir le README de `:ai`).
- **Le style des popups** : l'hôte pose le sien (fond translucide,
  coins plus ronds, largeur accrue) — la démonstration de l'API.
- **Les intentions de l'hôte** : l'ampoule jaune de la gouttière porte
  la date du jour et la recherche — la démonstration de
  `setQuickActionProvider`.
- **Les fichiers réels** : ouvrir, enregistrer, brouillons, l'espace
  privé et SAF (le choix de dossier), les fichiers récents — le sample
  démontre l'hôte complet, plus seulement les boutons.

## La construction

    ./gradlew :sample:assembleDebug     # l'APK de démonstration (9,4 Mo)
    ./gradlew :sample:assembleRelease    # la version de mesure (signée debug)

L'APK n'embarque que arm64-v8a (le serveur natif EmmyLua, 6,2 Mo, y
descend seul — le reste de l'application pèse ~3 Mo).

## Les tests

Deux familles éprouvent le sample :

- **39 essais d'intégration Robolectric** (135 tests exécutés) : le
  rendu aux pixels, le toucher, les popups, la recherche, l'IME, la
  complétion, les onglets, l'assistant, le renommage, la gouttière —
  la feuille de caractérisation de la refonte. Sur un bac de
  développement : 131 verts, 4 échecs connus (les seuils de pixels du
  bac et la barre de l'assistant au simulateur — documentés), 2 sautés.
  `./gradlew :sample:testDebugUnitTest`.
- **Le harnais d'ouverture à stubs** (`scripts/open-harness/`) :
  compile TOUT le dépôt contre les stubs Android et déroule **51
  scénarios** (502 vérifications) sur l'activité réelle — la sortie non
  nulle échoue. `bash scripts/open-harness/run.sh`.
