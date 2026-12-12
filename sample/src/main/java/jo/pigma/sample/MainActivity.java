package jo.pigma.sample;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.ai.AiAssistant;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.lsp.LspWorkspace;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.core.TextPosition;
import jo.pigma.core.UndoStack;
import jo.pigma.sample.di.DemoGraph;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.drawer.DrawerMenu;
import jo.pigma.sample.ui.editor.EditorHost;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.ui.sheet.MetricsSheet;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/**
 * Écran principal refondu : l'éditeur plein écran, une barre d'onglets
 * au-dessus (un onglet par document de démonstration), un menu coulissant
 * à gauche (le drawer : thème, serveurs de langage, hors normes) et une
 * feuille basse (le journal des mesures, à tirer par sa poignée).
 *
 * <p>La refonte suit la règle de l'instrument de test : chaque commande
 * reste à l'écran SEULEMENT si la vue de bibliothèque ne la porte pas
 * déjà. La recherche et l'aller-à-la-ligne vivent en popups flottantes
 * de l'éditeur (la barre de sélection ouvre la recherche par sa pastille,
 * le menu de débordement porte les deux) ; la carte de signature vit au
 * caret ; copier et sélectionner vivent à la barre de sélection. L'écran
 * ne garde que ce qu'aucune popup ne peut porter : les onglets, le menu,
 * la feuille des mesures, l'annulation.</p>
 *
 * <p>La feuille basse garde le panneau de mesures du moteur (première
 * coloration, coût de demande, coût de frappe, lignes lexées, trame) et
 * le journal du scénario — le bouton de copie y vit, le relevé appareil
 * de {@code docs/perf.md} se colle depuis la feuille ouverte.</p>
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
            // le texte revient comme un contenu posé (pas une
            // édition à défaire : l'histoire repart vide)
            editorView.setLanguage(
                    languages.languageOf(MainViewModel.TAB_LABELS[tab]), text);
            editorView.getUndoStack().clear();
            // l'onglet restauré redevient le courant (l'état des
            // autres onglets repart vide — la rotation ne les portait
            // pas, le passage suivant les rouvrira propres)
            model.setCurrentDocument(MainViewModel.TAB_LABELS[tab],
                    MainViewModel.TAB_LABELS[tab] + " (démo)");
            editorView.setHostDocument(languages.uriOf(MainViewModel.TAB_LABELS[tab]));
            CrashJournal.setSection(model.currentScenario());
            model.setLoggedFirstColoration(false);
            updateStatus();
            sheet.watchDiagnostics();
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
        statusView.setContentDescription("Statut de l'éditeur");
    }

    private EditorView editorView;
    private TextView statusView;
    private TabLayout tabLayout;
    private com.google.android.material.appbar.AppBarLayout appBar;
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
    private Button undoButton;
    private Button redoButton;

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
        updateStatus();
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
        editorView = new EditorView(this);
        statusView = new TextView(this);
        sheet = new MetricsSheet(this, this);
        drawer = new DrawerMenu(this, this);
        // l'hôte de l'éditeur (phase 1 de la refonte — le câblage
        // vivait dans l'écran) : les boutons de serveur y naissent,
        // la façade s'y attache (le cycle de la connexion au doigt,
        // les diagnostics à la feuille, l'ampoule de l'hôte)
        editorHost = new EditorHost(this, editorView, languages, model,
                sheet, this::runStatusSync);
        editorHost.attach();
        undoButton = new Button(this);
        redoButton = new Button(this);
        undoButton.setText("Annuler");
        undoButton.setContentDescription("Annuler la dernière édition");
        redoButton.setText("Rétablir");
        redoButton.setContentDescription("Rétablir l'édition annulée");
        undoButton.setOnClickListener(this::onUndoClicked);
        redoButton.setOnClickListener(this::onRedoClicked);

        setContentView(buildLayout());
        // les conteneurs du Duo se rendent à l'hôte de l'éditeur (la
        // colonne du contenu reçoit le second éditeur, le menu porte
        // l'étiquette du bouton Duo)
        editorHost.bindContainers(contentColumn, drawerMenu);
        // l'accessibilité de base : l'éditeur dessiné au canevas y
        // gagne sa description (le lecteur d'écran le lit)
        setupAccessibility();
        editorView.getBuffer().addListener(statusListener);
        // LE DÉMARRAGE : la vue démarre vide, l'hôte charge la démo
        // Java (le document s'enregistre aux récents, la référence
        // des barres, la flèche des tests, le style des popups —
        // l'hôte de l'éditeur le porte)
        editorHost.startup();
        updateStatus();
        sheet.updateDiagnostics();
        // la première coloration est paresseuse (au premier dessin) et
        // le remplissage avance par tranches : la feuille suit
        editorView.post(sheet::watchDiagnostics);
        // les plantages d'avant (un force close s'est écrit au
        // journal) s'annoncent à la réouverture : l'utilisateur les
        // voit, les copie, les efface — le diagnostic part avec eux
        showPendingCrashes();
    }

    /**
     * Les plantages non consommés s'affichent : une boîte de
     * dialogue par plantage du journal (la pile complète, la
     * section où il est arrivé). L'utilisateur copie le texte au
     * bouton « Copier les logs » (le presse-papiers le porte, le
     * diagnostic part avec lui) ou l'efface ; les plantages
     * affichés sont consommés — la prochaine ouverture ne les
     * remontre pas.
     */
    private void showPendingCrashes() {
        java.util.List<String> crashes =
                CrashJournal.pendingCrashes(getFilesDir());
        if (crashes.isEmpty()) {
            return;
        }
        for (int i = 0; i < crashes.size(); i++) {
            String crash = crashes.get(i);
            String body = crash + "\n(section : "
                    + sectionOfCrash(crash) + ")";
            android.app.AlertDialog.Builder dialog =
                    new android.app.AlertDialog.Builder(this);
            dialog.setTitle("Plantage " + (i + 1) + " sur "
                    + crashes.size() + " — copiez-le, il dit la cause");
            // le message du dialogue : le plantage au complet, la
            // sélection y reste possible (copier au long-pression)
            android.widget.TextView crashView = new android.widget.TextView(this);
            crashView.setTypeface(Typeface.MONOSPACE);
            crashView.setTextSize(11.0f);
            crashView.setText(body);
            crashView.setPadding(dp(12), dp(8), dp(12), dp(8));
            dialog.setView(crashView);
            // COPIER LES LOGS : le plantage au complet part au
            // presse-papiers d'un bouton — l'utilisateur colle la
            // pile à l'analyse sans sélectionner à la main
            dialog.setPositiveButton("Copier les logs", (which, whichButton) -> {
                copyText(body);
                CrashJournal.clear(getFilesDir());
            });
            dialog.setNeutralButton("Garder", (which, whichButton) -> {
            });
            dialog.show();
        }
    }

    /**
     * La copie au presse-papiers : le texte y part (le bouton
     * « Copier les logs » des plantages s'en sert), un toast le
     * confirme à l'écran.
     *
     * @param text le texte à copier, jamais null
     */
    private void copyText(String text) {
        android.content.ClipData clip =
                android.content.ClipData.newPlainText("pigma-crash", text);
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager)
                        getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
        }
        Toast.makeText(this, "logs du plantage copiés (" + text.length()
                + " caractères) — collez-les à l'analyse",
                Toast.LENGTH_LONG).show();
    }

    /**
     * La section d'un plantage écrit : la ligne « section : … » du
     * journal s'y lit (le champ va avec la pile).
     *
     * @param crash l'entrée du journal
     * @return la section citée, « ? » si absente
     */
    private static String sectionOfCrash(String crash) {
        for (String line : crash.split("\n")) {
            if (line.startsWith("section : ")) {
                return line.substring("section : ".length());
            }
        }
        return "?";
    }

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
     * La mise en page des vrais conteneurs du cadre : l'app-bar
     * (Toolbar + TabLayout) au sommet du contenu, l'éditeur plein
     * écran dessous, la feuille basse (BottomSheetBehavior du
     * CoordinatorLayout) par-dessus, le menu coulissant dans le
     * DrawerLayout — la mesure et la disposition y sont celles du
     * cadre, aucune géométrie maison.
     *
     * @return la racine du contenu
     */
    private View buildLayout() {
        // l'app-bar : la barre du menu (l'icône d'ouverture du
        // drawer y vit, la navigation y répond) au-dessus des onglets
        toolbar = new com.google.android.material.appbar.MaterialToolbar(this);
        toolbar.setTitle("Pigma");
        // l'icône d'ouverture du menu : le glyphe standard du
        // cadre (l'hamburger), la barre le porte au premier plan
        toolbar.setNavigationIcon(getResources().getDrawable(
                androidx.appcompat.R.drawable.abc_ic_ab_back_material, getTheme()));
        toolbar.setNavigationContentDescription("Ouvrir le menu");
        toolbar.setNavigationOnClickListener(view ->
                openCloseDrawer());
        tabLayout = new TabLayout(this);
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
        appBar = new com.google.android.material.appbar.AppBarLayout(this);
        appBar.addView(toolbar, new com.google.android.material.appbar.AppBarLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        appBar.addView(tabLayout, new com.google.android.material.appbar.AppBarLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // le contenu : l'app-bar au sommet, l'éditeur plein écran
        // dessous, le statut au bas
        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.addView(appBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams editorParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        contentColumn.addView(editorView, editorParams);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int margin = dp(8);
        statusParams.setMargins(dp(16), 0, margin, margin);
        contentColumn.addView(statusView, statusParams);

        // la feuille basse : les mesures et le journal y vivent (le
        // CONTENU vient de la feuille elle-même — l'écran ne tient
        // que la disposition du cadre)
        LinearLayout sheetColumn = sheet.buildContent();

        // le coordinateur porte le contenu et la feuille : le
        // comportement de feuille se pose DANS les paramètres du
        // panneau avant l'ajout (l'attachement du cadre — c'est lui
        // qui porte la glisse et la translation sur appareil), la
        // feuille vit par-dessus l'éditeur
        androidx.coordinatorlayout.widget.CoordinatorLayout coordinator =
                new androidx.coordinatorlayout.widget.CoordinatorLayout(this);
        coordinator.addView(contentColumn, new androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams sheetParams =
                new androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sheetBehavior = new com.google.android.material.bottomsheet.BottomSheetBehavior<>();
        sheetParams.setBehavior(sheetBehavior);
        coordinator.addView(sheetColumn, sheetParams);
        sheetBehavior.setPeekHeight(dp(120));
        sheetBehavior.setSkipCollapsed(false);
        // la feuille part demi-pliée : les mesures se lisent de
        // plain-pied à l'ouverture (le replié ne montre que la
        // hauteur d'aperçu)
        sheetBehavior.setState(
                com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);

        // le menu coulissant : thème, hors normes, serveurs de langage
        // (le CONTENU vient du tiroir lui-même — l'écran ne tient que
        // la disposition du cadre ; ses propres boutons d'annulation
        // et de serveurs y passent, leurs machines restent ici)
        LinearLayout menuColumn = drawer.buildContent(
                undoButton, redoButton,
                editorHost.lspButton(), editorHost.lspLuaButton());

        // le drawer : le contenu et la feuille dessous, le menu par-
        // dessus depuis la gauche (le cadre porte le voile, le geste
        // et la largeur)
        drawerLayout = new androidx.drawerlayout.widget.DrawerLayout(this);
        drawerMenu = menuColumn;
        androidx.drawerlayout.widget.DrawerLayout.LayoutParams contentParams =
                new androidx.drawerlayout.widget.DrawerLayout.LayoutParams(
                        androidx.drawerlayout.widget.DrawerLayout.LayoutParams.MATCH_PARENT,
                        androidx.drawerlayout.widget.DrawerLayout.LayoutParams.MATCH_PARENT);
        drawerLayout.addView(coordinator, contentParams);
        androidx.drawerlayout.widget.DrawerLayout.LayoutParams menuParams =
                new androidx.drawerlayout.widget.DrawerLayout.LayoutParams(
                        dp(280),
                        androidx.drawerlayout.widget.DrawerLayout.LayoutParams.MATCH_PARENT,
                        Gravity.LEFT);
        drawerLayout.addView(menuColumn, menuParams);
        return drawerLayout;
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
     * Le journal des crashs se consulte (le tiroir y mène —
     * [DrawerMenu.Host]) : les plantages capturés s'y relisent à la
     * demande (la pile au complet, la section où chacun est arrivé)
     * et s'effacent d'un clic — la consultation manuelle complète
     * l'annonce automatique à la réouverture.
     */
    @Override
    public void onOpenCrashJournal() {
        java.util.List<String> crashes =
                CrashJournal.pendingCrashes(getFilesDir());
        CrashJournal.setSection("journal des crashs");
        if (crashes.isEmpty()) {
            Toast.makeText(this, "aucun plantage au journal — "
                    + "la section courante est « "
                    + CrashJournal.currentSection() + " »",
                    Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder body = new StringBuilder();
        for (String crash : crashes) {
            body.append(crash.trim()).append("\n\n");
        }
        android.app.AlertDialog.Builder dialog =
                new android.app.AlertDialog.Builder(this);
        dialog.setTitle(crashes.size() + " plantage(s) capturé(s)");
        android.widget.TextView crashView = new android.widget.TextView(this);
        crashView.setTypeface(Typeface.MONOSPACE);
        crashView.setTextSize(11.0f);
        crashView.setText(body.toString().trim());
        crashView.setPadding(dp(12), dp(8), dp(12), dp(8));
        dialog.setView(crashView);
        dialog.setPositiveButton("Copier les logs", (which, whichButton) ->
                copyText(body.toString().trim()));
        dialog.setNeutralButton("Effacer", (which, whichButton) -> {
            CrashJournal.clear(getFilesDir());
            Toast.makeText(this, "journal effacé", Toast.LENGTH_SHORT)
                    .show();
        });
        dialog.show();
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

    private void onUndoClicked(View button) {
        // le bouton passe par la vue : le geste porte son étiquette à
        // l'historique local (annulation)
        editorView.undo();
        updateStatus();
    }

    private void onRedoClicked(View button) {
        editorView.redo();
        updateStatus();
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

    private void updateStatus() {
        UndoStack stack = editorView.getUndoStack();
        TextBuffer buffer = editorView.getBuffer();
        int offset = Math.min(editorView.getCaretOffset(), buffer.length());
        TextPosition position = buffer.positionOfOffset(offset);
        statusView.setText("rév. " + buffer.getRevision() + " · ligne " + (position.line() + 1)
                + ", col. " + (position.column() + 1) + " · " + buffer.length() + " car.");
        undoButton.setEnabled(stack.canUndo());
        redoButton.setEnabled(stack.canRedo());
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
