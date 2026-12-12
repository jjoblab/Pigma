package jo.pigma.sample;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.tabs.TabLayout;


import jo.pigma.editor.EditorView;
import jo.pigma.editor.ai.AiAssistant;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.lsp.LspWorkspace;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.core.TextPosition;
import jo.pigma.core.UndoStack;
import jo.pigma.sample.databinding.ActivityMainBinding;
import jo.pigma.sample.di.DemoGraph;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.drawer.DrawerMenu;
import jo.pigma.sample.lsp.ServerCatalog;
import jo.pigma.sample.ui.editor.EditorHost;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.ui.sheet.MetricsSheet;
import jo.pigma.sample.ui.widgets.EditorStatusBar;
import jo.pigma.syntax.LanguageSyntax;

/**
 * LA COQUE de l'écran principal (phase 1 de la refonte du sample) :
 * la mise en page se gonfle du XML (ViewBinding), les contenus
 * construits prennent la place de leurs panneaux-hôtes — la FEUILLE
 * DES MESURES ([MetricsSheet]), les RANGÉES DU TIROIR
 * ([DrawerMenu]) — et l'hôte de l'éditeur ([EditorHost]) porte le
 * câblage : la façade LSP, le Duo, l'IA de démonstration, les
 * opérations de document. L'état vit au modèle ([MainViewModel],
 * par le [DemoGraph] de l'{@link App}) ; les boîtes de plantage
 * vivent à [CrashDialogs].
 *
 * <p>La coque garde la NAVIGATION (les onglets, le tiroir, le
 * bouton du menu), l'observation de l'état (le rafraîchissement
 * coalescé du statut et de la feuille) et l'annulation — la règle
 * de l'instrument de test demeure : chaque commande reste à l'écran
 * SEULEMENT si la vue de bibliothèque ne la porte pas déjà (la
 * recherche, l'aller-à, la signature, la copie vivent en popups de
 * l'éditeur). Les quinze accesseurs {@code harness*()} demeurent :
 * le filet d'intégration y lit (leur suppression est à la phase 6
 * du plan, quand les essais migreront au graphe — jamais avant).</p>
 */
public final class MainActivity extends Activity
        implements MetricsSheet.Host, DrawerMenu.Host {

    /**
     * L'indice de l'onglet Tests (le harnais le demande — le dernier de
     * la rangée) ; l'état vit désormais au modèle, l'écran délègue.
     */
    static int testsTabIndex() {
        return MainViewModel.testsTabIndex();
    }

    /** La requête d'ouverture de dossier (le Storage Access Framework). */
    private static final int REQUEST_OPEN_FOLDER = 4102;

    /** L'onglet choisi et son texte : l'état sauvegardé s'y pose. */
    private static final String STATE_TAB = "pigma.tab";
    private static final String STATE_TEXT = "pigma.text";

    @Override
    protected void onSaveInstanceState(android.os.Bundle outState) {
        super.onSaveInstanceState(outState);
        // l'onglet et le texte : la rotation ne perd plus le
        // document à l'écran (le scénario suit à la réouverture)
        outState.putInt(STATE_TAB, selectedTabIndex());
        outState.putString(STATE_TEXT, editorView.getBuffer().toString());
    }

    /**
     * La restauration : l'onglet et le texte reviennent (l'écran
     * se reconstruit sinon au document de démonstration par défaut,
     * un comportement valide — le retour d'état prime).
     *
     * @param savedInstanceState l'état sauvé, null à la création pure
     */
    @Override
    protected void onRestoreInstanceState(android.os.Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState == null) {
            return;
        }
        int tab = savedInstanceState.getInt(STATE_TAB, 0);
        String text = savedInstanceState.getString(STATE_TEXT);
        if (text != null) {
            // la restauration vit à l'hôte de l'éditeur (le texte
            // posé, l'onglet redevenu courant, la feuille suivie)
            editorHost.restoreDemoDocument(tab, text);
        }
    }

    /**
     * L'accessibilité de base : l'éditeur dessiné au canevas est
     * invisible au lecteur d'écran sans description — la vue y
     * pose la sienne (le rôle, le contenu, le curseur), les
     * boutons portent leur libellé (le cadre les y lit déjà).
     */
    private void setupAccessibility() {
        editorView.setContentDescription("Éditeur de code Pigma");
        toolbar.setNavigationContentDescription("Ouvrir le menu");
        binding.status.setContentDescription("Statut de l'éditeur");
    }

    /** Le binding de la mise en page (les vues s'y gonflent). */
    private ActivityMainBinding binding;

    private EditorView editorView;
    private TabLayout tabLayout;
    private com.google.android.material.appbar.MaterialToolbar toolbar;
    private androidx.drawerlayout.widget.DrawerLayout drawerLayout;
    private LinearLayout drawerMenu;

    /**
     * LE GRAPHE de la démonstration (phase 1 de la refonte —
     * l'activité pioche, elle ne construit plus) : le registre des
     * langages et l'ÉTAT DE L'ÉCRAN y vivent, l'{@link App} les tient.
     */
    private DemoGraph graph;

    /** Le registre des langages (nom → langage, identifiant, URI, texte). */
    private LanguageRegistry languages;

    /** L'état de l'écran principal (les onglets, le scénario). */
    private MainViewModel model;

    /**
     * LA FEUILLE DES MESURES (phase 1b — le panneau et ses machines
     * vivent hors de l'écran, l'écran n'en tient que la disposition).
     */
    private MetricsSheet sheet;

    /**
     * LE MENU COULISSANT (phase 1b — les rangées de boutons vivent
     * hors de l'écran, l'écran ne tient que le tiroir du cadre).
     */
    private DrawerMenu drawer;

    /**
     * L'HÔTE DE L'ÉDITEUR (phase 1 de la refonte — le câblage vivait
     * dans l'écran) : la façade LSP et ses boutons, le Duo, l'IA de
     * démonstration, les opérations de document et l'ampoule.
     */
    private EditorHost editorHost;

    /** La colonne du contenu (le second éditeur du Duo s'y pose). */
    private LinearLayout contentColumn;
    private BottomSheetBehavior<LinearLayout> sheetBehavior;

    /**
     * LA BARRE D'ÉTAT (la ligne du bas, les deux boutons
     * d'annulation) — [EditorStatusBar] la porte depuis la phase 1.
     */
    private EditorStatusBar statusBar;

    private final TextListener statusListener = new TextListener() {
        @Override
        public void textChanged(TextBuffer buffer, int start, int removedLength,
                                int insertedLength, int revision) {
            // un orage d'éditions (« tout remplacer » : dix mille
            // remplacements d'un coup) ne doit pas payer dix mille
            // rafraîchissements de feuille — le rafraîchissement se
            // reprogramme, la file ne le porte qu'une fois après
            // l'orage ; la frappe ordinaire ne voit pas la différence
            // (il suit la trame). Le document vers le serveur vit
            // dans la façade (elle se programme toute seule).
            editorView.removeCallbacks(statusSync);
            editorView.post(statusSync);
        }
    };

    /** Le rafraîchissement coalescé de la feuille (un par salve d'éditions). */
    private final Runnable statusSync = this::runStatusSync;

    /** La feuille se rafraîchit : statut, mesures, veilleur. */
    private void runStatusSync() {
        // la sale-té se marque AVANT de se lire (la ligne du bas
        // porte le point du modifié — jamais une salve en retard)
        editorHost.markCurrentDirty();
        EditorHost.StatusBarInfo info = editorHost.statusInfo();
        statusBar.apply(info.language(), info.encoding(),
                info.lineEnding(), info.lspLabel(), info.dirty());
        statusBar.refresh(editorView);
        sheet.watchDiagnostics();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // le graphe de la démonstration (phase 1 de la refonte —
        // l'App l'a construit, l'écran y pioche) : le filet des
        // crashs y est DÉJÀ posé (un plantage pendant la
        // construction de l'écran s'y écrit — la section
        // « ouverture » suit)
        graph = ((App) getApplication()).graph();
        languages = graph.languages();
        model = graph.main();
        CrashJournal.setSection("ouverture");
        // LA MISE EN PAGE se gonfle (le XML la porte — l'arbre des
        // vues demeure celui de l'écran d'avant) : l'éditeur, le
        // statut, la barre, les onglets, le coordinateur, le tiroir
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        editorView = binding.editor;
        toolbar = binding.toolbar;
        tabLayout = binding.tabLayout;
        contentColumn = binding.contentColumn;
        sheet = new MetricsSheet(this, this);
        drawer = new DrawerMenu(this, this);
        // l'hôte de l'éditeur (phase 1 de la refonte — le câblage
        // vivait dans l'écran) : les boutons de serveur y naissent,
        // la façade s'y attache (le cycle de la connexion au doigt,
        // les diagnostics à la feuille, l'ampoule de l'hôte)
        editorHost = new EditorHost(this, editorView, languages, model,
                sheet, graph.repository(), graph.openDocuments(),
                this::runStatusSync);
        editorHost.attach();
        // la barre d'état (la ligne du bas, les boutons d'annulation)
        // vit au widget — le tiroir en reçoit les boutons
        statusBar = EditorStatusBar.create(this, binding.status, editorView);

        setContentView(binding.getRoot());
        // LES CONTENUS CONSTRUITS prennent la place de leurs
        // panneaux-hôtes XML (la feuille, le menu — l'arbre des vues
        // demeure celui de l'écran d'avant, au trait près)
        installDynamicContents();
        // LES RÉGLAGES s'appliquent (phase 5 — le thème, la police,
        // la feuille au démarrage) : APRÈS la pose des contenus (la
        // feuille vit, sa pose initiale se règle)
        applySettings();
        // les conteneurs du Duo se rendent à l'hôte de l'éditeur (la
        // colonne du contenu reçoit le second éditeur, le menu porte
        // l'étiquette du bouton Duo)
        editorHost.bindContainers(contentColumn, drawerMenu);
        // les onglets de documents : la rangée du cadre, les étiquettes
        // du modèle (le tap y ouvre le document). LE POINT DE
        // MODIFICATION vit à la LIGNE DE STATUT (le harnais de
        // caractérisation épingle toute variation de la rangée
        // d'onglets : un libellé touché déclenche une passe de mise
        // en page qui ré-mesure l'éditeur ; le point d'onglet
        // reviendra avec la migration du harnais, phase 6 du plan)
        for (String label : MainViewModel.TAB_LABELS) {
            tabLayout.addTab(tabLayout.newTab().setText(label));
        }
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                onDocumentTabSelected(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                onDocumentTabSelected(tab.getPosition());
            }
        });
        toolbar.setNavigationOnClickListener(view -> openCloseDrawer());
        // l'accessibilité de base : l'éditeur dessiné au canevas y
        // gagne sa description (le lecteur d'écran le lit)
        setupAccessibility();
        editorView.getBuffer().addListener(statusListener);
        // LE DÉMARRAGE : la vue démarre vide, l'hôte charge la démo
        // Java (le document s'enregistre aux récents, la référence
        // des barres, la flèche des tests, le style des popups —
        // l'hôte de l'éditeur le porte)
        editorHost.startup();
        statusBar.refresh(editorView);
        sheet.updateDiagnostics();
        // la première coloration est paresseuse (au premier dessin) et
        // le remplissage avance par tranches : la feuille suit
        editorView.post(sheet::watchDiagnostics);
        // les plantages d'avant (un force close s'est écrit au
        // journal) s'annoncent à la réouverture : l'utilisateur les
        // voit, les copie, les efface — le diagnostic part avec eux
        jo.pigma.sample.diagnostics.CrashDialogs.announcePending(this, getFilesDir());
    }

    /**
     * Les boîtes de plantage vivent à [CrashDialogs] depuis la
     * phase 1 de la refonte (l'annonce à la réouverture, la
     * consultation manuelle, la copie) — l'écran n'en tient que
     * l'appel.
     */

    /**
     * Le choix d'onglet : le document de démonstration correspondant
     * s'ouvre (le scénario courant et le journal suivent).
     *
     * @param index l'indice de l'onglet choisi
     */
    private void onDocumentTabSelected(int index) {
        editorHost.openDemoDocument(MainViewModel.TAB_LABELS[index]);
    }

    /**
     * Ouvre le document de l'onglet courant À NEUF (le harnais y
     * repasse entre ses scénarios : il remet le document de démo,
     * l'état de l'écran d'avant ne doit pas survivre). T6 du prompt
     * onglets a changé openDocument — le tap sur l'onglet COURANT y
     * réactive sans réinitialiser — le harnais qui veut VRAIMENT
     * recharger passe par ici.
     */
    void harnessReopenCurrent() {
        String name = MainViewModel.TAB_LABELS[
                java.lang.Math.max(0, selectedTabIndex())];
        // la réouverture à neuf force le passage : l'état de l'onglet
        // courant se jette, le document repart du texte de la démo
        model.dropStateOf(name);
        editorHost.openDemoDocument(name);
    }

    /** L'indice de l'onglet choisi (0 à la première ouverture). */
    int selectedTabIndex() {
        int selected = tabLayout.getSelectedTabPosition();
        return selected < 0 ? 0 : selected;
    }

    /** Choisit l'onglet d'indice donné (le harnais y passe). */
    void harnessSelectTab(int index) {
        TabLayout.Tab tab = tabLayout.getTabAt(index);
        if (tab != null) {
            tab.select();
        }
    }

    /** ALLUME OU ÉTEINT l'IA de démonstration (le harnais y passe —
     * le bouton du menu prend le même chemin). */
    void harnessToggleDemoAi() {
        editorHost.toggleDemoAi();
    }

    /** Le moteur de démonstration (null : éteint — le harnais le
     * lit). */
    FakeAiBackend harnessDemoBackend() {
        return editorHost.demoBackend();
    }

    /** La façade de l'IA de démonstration (null : éteinte — le
     * harnais la lit). */
    AiAssistant harnessDemoAssistant() {
        return editorHost.demoAssistant();
    }

    /**
     * LES CONTENUS CONSTRUITS prennent la place de leurs
     * panneaux-hôtes XML : la feuille ([MetricsSheet]) remplace le
     * panneau-hôte du coordinateur — ses paramètres, le comportement
     * de feuille inclus, passent au contenu, la feuille part
     * demi-pliée comme avant ; le menu ([DrawerMenu]) remplace le
     * panneau-hôte du tiroir — les paramètres du tiroir (la largeur,
     * la gravité) passent au contenu. L'arbre des vues demeure CELUI
     * DE L'ÉCRAN D'AVANT : aucun étage de plus, les essais de
     * caractérisation n'y voient rien.
     */
    private void installDynamicContents() {
        // la feuille : le contenu construit prend la place de l'hôte,
        // le comportement se règle comme avant (l'aperçu à demi-hauteur
        // de feuille, le replié, l'état demi-plié des mesures lues de
        // plain-pied)
        androidx.coordinatorlayout.widget.CoordinatorLayout coordinator =
                binding.coordinator;
        android.view.View sheetHost = binding.sheetHost;
        androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams
                sheetParams =
                (androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                        sheetHost.getLayoutParams();
        int sheetAt = coordinator.indexOfChild(sheetHost);
        coordinator.removeViewAt(sheetAt);
        LinearLayout sheetColumn = sheet.buildContent();
        coordinator.addView(sheetColumn, sheetAt, sheetParams);
        sheetBehavior = (BottomSheetBehavior<LinearLayout>) sheetParams.getBehavior();
        sheetBehavior.setPeekHeight(dp(120));
        sheetBehavior.setSkipCollapsed(false);
        sheetBehavior.setState(
                com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);

        // le menu : les rangées construites prennent la place de
        // l'hôte (la largeur du tiroir, la gravité à gauche passent
        // au contenu)
        drawerLayout =
                (androidx.drawerlayout.widget.DrawerLayout) binding.getRoot();
        android.view.View menuHost = binding.menuHost;
        android.view.ViewGroup.LayoutParams menuParams =
                menuHost.getLayoutParams();
        int menuAt = drawerLayout.indexOfChild(menuHost);
        drawerLayout.removeViewAt(menuAt);
        LinearLayout menuColumn = drawer.buildContent(
                statusBar.undoButton(), statusBar.redoButton(),
                editorHost.lspButton(), editorHost.lspLuaButton());
        drawerLayout.addView(menuColumn, menuAt, menuParams);
        drawerMenu = menuColumn;
    }

    /**
     * Le drawer s'ouvre ou se referme (la barre du menu y mène).
     */
    private void openCloseDrawer() {
        if (drawerLayout.isDrawerOpen(drawerMenu)) {
            drawerLayout.closeDrawer(drawerMenu);
        } else {
            drawerLayout.openDrawer(drawerMenu);
        }
    }

    /**
     * LA BASCULE de l'IA de démonstration (le tiroir y mène —
     * [DrawerMenu.Host]) : l'hôte de l'éditeur la porte (le moteur
     * faux, la façade, le budget, le test écrit).
     *
     * @return l'état NOUVEAU de l'IA (allumée ?)
     */
    @Override
    public boolean onToggleDemoAi() {
        // LA PORTE DE L'IA (phase 5 — le plan §4.7 : « activable
        // dans les préférences ») : jamais un fournisseur sans
        // accord — le faux moteur de démonstration demeure
        // éteint sans lui
        if (!graph.prefs().aiEnabled() && editorHost.demoAssistant() == null) {
            android.widget.Toast.makeText(this,
                    "l'assistant vit éteint — l'accord se pose aux "
                            + "réglages",
                    android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
        return editorHost.toggleDemoAi();
    }

    /**
     * LES ÉTATS JOUÉS du moteur de démonstration (le tiroir y mène —
     * [DrawerMenu.Host]) : l'hôte de l'éditeur les porte.
     *
     * @return le nom du mode joué, null si l'IA est éteinte
     */
    @Override
    public String onCycleDemoAiMode() {
        return editorHost.cycleDemoAiMode();
    }

    /**
     * L'ÉCRAN DES SERVEURS (le tiroir y mène — phase 3 : le
     * catalogue des serveurs, le journal de trafic, le branchement,
     * le serveur externe par sa commande).
     */
    @Override
    public void onOpenServers() {
        CrashJournal.setSection("écran des serveurs");
        StringBuilder content = new StringBuilder();
        for (ServerCatalog.Server server : ServerCatalog.known()) {
            content.append(server.name()).append(" (")
                    .append(server.kind()).append(")\n")
                    .append(server.description()).append("\n\n");
        }
        content.append("── le journal de trafic ──\n");
        for (String line : editorHost.journal().snapshot()) {
            content.append(line).append('\n');
        }
        android.widget.TextView body = new android.widget.TextView(this);
        body.setText(content);
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        scroller.addView(body);
        new android.app.AlertDialog.Builder(this)
                .setTitle(editorHost.lspLabel() == null
                        ? "Serveurs de langage — aucun branché"
                        : "Serveurs de langage — " + editorHost.lspLabel())
                .setView(scroller)
                .setPositiveButton("Serveur de démo",
                        (dialog, which) -> editorHost.connectDemoServer())
                .setNeutralButton("Serveur externe…",
                        (dialog, which) -> askExternalServer())
                .setNegativeButton("Fermer", (dialog, which) -> { })
                .show();
    }

    /**
     * LA COMMANDE DU SERVEUR EXTERNE se demande (phase 3 : une
     * commande et ses arguments — p. ex. via Termux).
     */
    private void askExternalServer() {
        android.widget.EditText champ = new android.widget.EditText(this);
        champ.setHint("commande et arguments (p. ex. termux-exec lua-language-server)");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Serveur externe")
                .setView(champ)
                .setPositiveButton("Lancer", (dialog, which) ->
                        editorHost.connectExternalServer(
                                champ.getText().toString()))
                .setNegativeButton("Annuler", (dialog, which) -> { })
                .show();
    }

    /**
     * L'ÉCRAN DES RÉGLAGES (le tiroir y mène — phase 5) : le thème,
     * la police, l'enregistrement automatique, la feuille, l'IA.
     */
    @Override
    public void onOpenSettings() {
        startActivity(new android.content.Intent(this,
                jo.pigma.sample.ui.settings.SettingsActivity.class));
    }

    /**
     * L'ÉCRAN DES PROBLÈMES (le tiroir y mène — phase 4) : les
     * diagnostics du document branché, le saut à l'erreur.
     */
    @Override
    public void onOpenProblems() {
        jo.pigma.sample.ui.problems.ProblemsDialog.show(this, editorHost,
                languages);
    }

    /**
     * Le journal des crashs se consulte (le tiroir y mène —
     * [DrawerMenu.Host]) : les dialogues vivent à [CrashDialogs].
     */
    @Override
    public void onOpenCrashJournal() {
        jo.pigma.sample.diagnostics.CrashDialogs.showJournal(this, getFilesDir());
    }

    /**
     * Un GROS DOCUMENT prend la vue (le tiroir y mène —
     * [DrawerMenu.Host]) : le gros fichier Java, le hors normes.
     */
    /**
     * Un GROS DOCUMENT prend la vue (le tiroir y mène —
     * [DrawerMenu.Host]) : l'hôte de l'éditeur le porte.
     */
    @Override
    public void onOpenBigDocument(String label, LanguageSyntax language, String text) {
        editorHost.openBigDocument(label, language, text);
    }

    /**
     * Le hors normes par langage AVANCE (le tiroir y mène —
     * [DrawerMenu.Host]) : l'hôte de l'éditeur porte le cycle.
     */
    @Override
    public void onHugeCycleNext() {
        editorHost.openHugeCycleNext();
    }

    /**
     * Le DUO s'attache ou se détache (le tiroir y mène —
     * [DrawerMenu.Host]) : l'hôte de l'éditeur porte le registre
     * partagé et le second éditeur.
     */
    @Override
    public void onToggleDuo() {
        editorHost.toggleDuo();
    }

    /**
     * LE DOCUMENT COURANT S'ENREGISTRE (phase 2 — [DrawerMenu.Host]) :
     * l'hôte de l'éditeur écrit le fichier (atomique, l'encodage et
     * les fins de ligne d'origine).
     */
    @Override
    public void onSaveDocument() {
        editorHost.saveCurrentDocument();
    }

    /**
     * UN DOSSIER S'OUVRE (phase 2 — [DrawerMenu.Host]) : le cadre y
     * choisit (le Storage Access Framework), l'écran y reçoit ses
     * documents.
     */
    @Override
    public void onOpenFolder() {
        startActivityForResult(new android.content.Intent(
                android.content.Intent.ACTION_OPEN_DOCUMENT_TREE),
                REQUEST_OPEN_FOLDER);
    }

    /**
     * LE CHOIX DU DOSSIER revient (phase 2) : les documents du
     * dossier se listent (le service d'écriture — jamais le fil
     * d'interface), l'écran y choisit un document.
     */
    @Override
    protected void onActivityResult(int requestCode, int resultCode,
            android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_OPEN_FOLDER
                || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        android.net.Uri folder = data.getData();
        graph.prefs().addRecentFolder(folder);
        CrashJournal.setSection("SAF : " + folder.getLastPathSegment());
        editorHost.openSafFolder(folder, entries -> showFolderEntries(entries));
    }

    /**
     * Les documents du dossier choisi s'affichent (phase 2) : le
     * tap ouvre le document (la lecture part au service d'écriture,
     * le document prend la vue à son retour).
     */
    private void showFolderEntries(
            java.util.List<jo.pigma.sample.data.ProjectRepository.FolderEntry> entries) {
        if (entries.isEmpty()) {
            android.widget.Toast.makeText(this,
                    "le dossier ne porte aucun document",
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[entries.size()];
        for (int at = 0; at < entries.size(); at++) {
            names[at] = entries.get(at).name();
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Documents du dossier")
                .setItems(names, (dialog, which) -> editorHost
                        .openExternalDocument(names[which],
                                entries.get(which).documentUri()))
                .show();
    }

    /**
     * La façade LSP du harnais : le scénario y règle ses fonctions
     * (les coupes une à une — l'éprouve de l'étude de l'éditeur de
     * référence).
     *
     * @return la façade branchée à la vue, jamais null
     */
    LspEditor harnessLsp() {
        return editorHost.lsp();
    }

    /** La façade du second éditeur (le scénario Duo y lit l'état). */
    LspEditor harnessDuo() {
        return editorHost.duo();
    }

    /** Le registre partagé (le scénario y compte les serveurs). */
    LspWorkspace harnessWorkspace() {
        return editorHost.workspace();
    }

    /** Le second éditeur (le scénario y frappe le document XML). */
    EditorView harnessDuoEditor() {
        return editorHost.duoEditor();
    }

    /**
     * Le serveur de la façade meurt : la liaison se coupe sous lui
     * sans débrancher la façade (le harnais y reproduit le crash de
     * l'appareil — la future de correctifs échoue « flux fermé »,
     * la réponse arrive null).
     */
    void harnessKillServer() {
        editorHost.killServer();
    }

    /**
     * La barre d'onglets du harnais : le scénario de la refonte y
     * choisit ses onglets par programme.
     *
     * @return la barre d'onglets, jamais null
     */
    TabLayout harnessTabLayout() {
        return tabLayout;
    }

    /**
     * Le drawer du harnais : le scénario de la refonte y ouvre et y
     * referme le menu.
     *
     * @return le panneau à drawer, jamais null
     */
    androidx.drawerlayout.widget.DrawerLayout harnessDrawer() {
        return drawerLayout;
    }

    /** Le drawer s'ouvre par le harnais (le clic de navigation y mène). */
    void harnessOpenDrawer() {
        openCloseDrawer();
    }

    /**
     * Le menu coulissant du drawer (le scénario y cherche ses
     * boutons).
     *
     * @return le panneau du menu, jamais null
     */
    LinearLayout harnessDrawerMenu() {
        return drawerMenu;
    }

    /**
     * L'HÔTE DE L'ÉDITEUR du harnais (la navigation d'ailleurs y
     * s'éprouve — phase 3 : les places d'ailleurs, les
     * remplacements des autres documents).
     */
    EditorHost harnessEditorHost() {
        return editorHost;
    }

    /**
     * LA LIGNE DE STATUT du harnais (le point de modification du
     * document courant s'y lit — « ● » avant enregistré).
     */
    String harnessStatusLine() {
        return ((android.widget.TextView) binding.status).getText()
                .toString();
    }

    /**
     * La feuille basse du harnais : le scénario de la refonte y lit
     * l'état et le tire.
     *
     * @return le comportement de la feuille, jamais null
     */
    BottomSheetBehavior<LinearLayout> harnessSheetBehavior() {
        return sheetBehavior;
    }

    /**
     * Le journal du scénario, le texte de copie, le veilleur et les
     * mesures vivent à la FEUILLE depuis la phase 1b — l'écran y
     * délègue ([MetricsSheet]).
     */

    /**
     * LES RÉGLAGES S'APPLIQUENT (phase 5) : la palette retenue
     * (l'indice des palettes connues), la taille de police, la
     * feuille des mesures au démarrage (la préférence de
     * l'utilisateur prime — le demi-plié demeure la pose des
     * mesures).
     */
    private void applySettings() {
        jo.pigma.syntax.SyntaxTheme[] themes = {
                jo.pigma.editor.EditorThemes.LIGHT,
                jo.pigma.editor.EditorThemes.DARK,
                jo.pigma.editor.EditorThemes.SOLAR,
                jo.pigma.editor.EditorThemes.FOREST,
                jo.pigma.editor.EditorThemes.OCEAN,
                jo.pigma.editor.EditorThemes.COFFEE};
        int[] backgrounds = {
                jo.pigma.editor.EditorThemes.LIGHT_BACKGROUND,
                jo.pigma.editor.EditorThemes.DARK_BACKGROUND,
                jo.pigma.editor.EditorThemes.SOLAR_BACKGROUND,
                jo.pigma.editor.EditorThemes.FOREST_BACKGROUND,
                jo.pigma.editor.EditorThemes.OCEAN_BACKGROUND,
                jo.pigma.editor.EditorThemes.COFFEE_BACKGROUND};
        int palette = Math.min(graph.prefs().themeIndex(),
                themes.length - 1);
        editorView.applyTheme(themes[palette], backgrounds[palette]);
        editorView.setTextSizeSp(graph.prefs().textSizeSp());
        if (!graph.prefs().sheetAtStartup() && sheetBehavior != null) {
            sheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        }
    }

    /**
     * LE RACCOURCI CLAVIER (phase 5 — le plan §6 : « raccourcis :
     * enregistrer ») : Ctrl+S enregistre le document courant (le
     * clavier matériel y vit, le chemin du menu demeure).
     */
    @Override
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        if (keyCode == android.view.KeyEvent.KEYCODE_S
                && event.isCtrlPressed()) {
            editorHost.saveCurrentDocument();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /**
     * L'ARRÊT (phase 2) : l'écran se ferme POUR DE BON (la rotation
     * n'en est pas un — l'état sauvegardé la porte) : les documents
     * modifiés s'enregistrent, les brouillons se nettoient (le
     * plan : « enregistrement automatique à l'arrêt »).
     */
    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            editorHost.shutdown();
        }
        super.onDestroy();
    }

    // ── L'hôte de la feuille (MetricsSheet.Host) ────────────────────

    @Override
    public EditorView editor() {
        return editorView;
    }

    @Override
    public LspEditor lsp() {
        return editorHost.lsp();
    }

    @Override
    public String lspLabel() {
        return editorHost.lspLabel();
    }

    @Override
    public MainViewModel model() {
        return model;
    }

    @Override
    public MetricsSheet sheet() {
        return sheet;
    }

    @Override
    public int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
