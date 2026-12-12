package jo.pigma.sample.ui.drawer;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import jo.pigma.editor.EditorThemes;
import jo.pigma.editor.EditorView;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.ui.sheet.MetricsSheet;
import jo.pigma.syntax.LanguageSyntax;

/**
 * LE MENU COULISSANT (phase 1b de la refonte — les rangées de boutons
 * vivaient dans l'écran) : le thème (les six palettes), les gros
 * fichiers (le gros, le hors normes, le cycle par langage),
 * l'annulation, les serveurs de langage, le Duo, le journal des
 * plantages, l'IA de démonstration.
 *
 * <p>L'arbre des vues demeure CELUI DE L'ÉCRAN D'AVANT (les mêmes
 * rangées, le même ordre, les mêmes poids — les essais de
 * caractérisation s'y lisent) ; les machines demeurent à l'hôte : le
 * tiroir ne construit que la disposition et renvoie les gestes.</p>
 */
public final class DrawerMenu {

    /**
     * L'HÔTE du tiroir : ce que l'écran seul sait (l'éditeur, la
     * feuille, l'état) et ses machines (les gros documents, le Duo,
     * le journal des plantages, l'IA de démonstration).
     */
    public interface Host {

        /** L'éditeur (le thème s'y pose). */
        EditorView editor();

        /** La feuille des mesures (la bascule de thème s'y journalise). */
        MetricsSheet sheet();

        /** L'état de l'écran. */
        MainViewModel model();

        /** Les dip deviennent des pixels de l'écran. */
        int dp(int value);

        /** Un gros document prend la vue (le bouton « Gros », « 50k l. »). */
        void onOpenBigDocument(String label, LanguageSyntax language, String text);

        /** Le cycle des langages du hors normes avance (le bouton « 50k ⨯ »). */
        void onHugeCycleNext();

        /** Le Duo s'attache ou se détache (le bouton « Duo »). */
        void onToggleDuo();

        /** Le journal des plantages se consulte (le bouton du journal). */
        void onOpenCrashJournal();

        /** L'IA de démonstration s'allume ou s'éteint ; l'état NOUVEAU revient. */
        boolean onToggleDemoAi();

        /**
         * Le mode joué de l'IA de démonstration avance ; le nom du
         * mode revient (null : l'IA est éteinte — le bouton le dit à
         * l'écran).
         */
        String onCycleDemoAiMode();

        /**
         * LE DOCUMENT COURANT S'ENREGISTRE (phase 2 : le fichier
         * réel — le bouton « Enregistrer »).
         */
        void onSaveDocument();

        /**
         * UN DOSSIER S'OUVRE (phase 2 : le Storage Access Framework —
         * le bouton « Ouvrir un dossier… » ; le cadre y choisit).
         */
        void onOpenFolder();

        /**
         * L'ÉCRAN DES SERVEURS s'ouvre (phase 3 : le catalogue, le
         * journal de trafic, le branchement — le bouton
         * « Serveurs… »).
         */
        void onOpenServers();

        /**
         * L'ÉCRAN DES PROBLÈMES s'ouvre (phase 4 : les diagnostics
         * du document branché, le saut à l'erreur — le bouton
         * « Problèmes »).
         */
        void onOpenProblems();

        /**
         * L'ÉCRAN DES RÉGLAGES s'ouvre (phase 5 : le thème, la
         * police, l'enregistrement automatique, la feuille, l'IA —
         * le bouton « Réglages… »).
         */
        void onOpenSettings();
    }

    private final Activity activity;
    private final Host host;

    /**
     * Le tiroir se construit sur son hôte (l'écran qui le porte).
     *
     * @param activity l'écran hôte (les vues y naissent)
     * @param host     ce que l'écran seul sait
     */
    public DrawerMenu(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    /**
     * Le CONTENU du menu (l'écran le pose dans son tiroir) : les
     * boutons de l'hôte y trouvent leurs rangées (annulation et
     * serveurs — leurs machines demeurent à l'écran).
     *
     * @param undo    le bouton d'annulation de l'hôte
     * @param redo    le bouton de rétablissement de l'hôte
     * @param lsp     le bouton du serveur de démonstration de l'hôte
     * @param lspLua  le bouton du serveur Lua de l'hôte
     * @return la colonne du menu, jamais null
     */
    public LinearLayout buildContent(Button undo, Button redo,
            Button lsp, Button lspLua) {
        LinearLayout menuColumn = new LinearLayout(activity);
        menuColumn.setOrientation(LinearLayout.VERTICAL);
        int margin = host.dp(8);
        menuColumn.addView(row(margin,
                themeButton("Clair", EditorThemes.LIGHT, EditorThemes.LIGHT_BACKGROUND),
                themeButton("Sombre", EditorThemes.DARK, EditorThemes.DARK_BACKGROUND)));
        // les quatre palettes de plus (papier chaud, vert profond, bleu
        // nuit, brun chaud) : le tiroir les porte à la rangée suivante
        menuColumn.addView(row(margin,
                themeButton("Solaire", EditorThemes.SOLAR, EditorThemes.SOLAR_BACKGROUND),
                themeButton("Forêt", EditorThemes.FOREST, EditorThemes.FOREST_BACKGROUND)));
        menuColumn.addView(row(margin,
                themeButton("Océan", EditorThemes.OCEAN, EditorThemes.OCEAN_BACKGROUND),
                themeButton("Café", EditorThemes.COFFEE, EditorThemes.COFFEE_BACKGROUND)));
        menuColumn.addView(row(margin,
                bigFileButton("Gros"),
                bigFileButton("50k l."),
                hugeCycleButton()));
        menuColumn.addView(row(margin, undo, redo));
        menuColumn.addView(row(margin, lsp, lspLua));
        // LES FICHIERS RÉELS (phase 2) : l'enregistrement du
        // document courant, l'ouverture d'un dossier (le Storage
        // Access Framework — le cadre y choisit, l'écran y reçoit)
        menuColumn.addView(row(margin, saveButton(), openFolderButton()));
        // L'ÉCRAN DES SERVEURS (phase 3) puis L'ÉCRAN DES PROBLÈMES
        // (phase 4) : le catalogue et le journal, les diagnostics
        // et le saut à l'erreur
        menuColumn.addView(row(margin, serversButton()));
        menuColumn.addView(row(margin, problemsButton()));
        // LES RÉGLAGES (phase 5) : le thème, la police,
        // l'enregistrement automatique, la feuille, l'IA
        menuColumn.addView(row(margin, settingsButton()));
        menuColumn.addView(row(margin, duoButton()));
        menuColumn.addView(row(margin, journalButton()));
        // L'IA DE DÉMONSTRATION (B6) : l'interrupteur (éteinte par
        // défaut — aucune action d'IA ne se propose sans lui) et les
        // états joués (les phrases de panne s'y éprouvent)
        menuColumn.addView(row(margin, demoAiButton(), demoAiModeButton()));
        return menuColumn;
    }

    /**
     * LE BOUTON D'ENREGISTREMENT (phase 2) : le document courant
     * s'écrit au disque (atomique, l'encodage et les fins de ligne
     * d'origine — l'hôte de l'éditeur le porte).
     */
    private Button saveButton() {
        Button button = new Button(activity);
        button.setText("Enregistrer");
        button.setContentDescription("Enregistrer le document courant");
        button.setOnClickListener(view -> host.onSaveDocument());
        return button;
    }

    /**
     * LE BOUTON D'OUVERTURE DE DOSSIER (phase 2) : le cadre y
     * choisit un dossier (le Storage Access Framework) — l'écran y
     * reçoit ses documents.
     */
    private Button openFolderButton() {
        Button button = new Button(activity);
        button.setText("Ouvrir un dossier…");
        button.setContentDescription("Ouvrir un dossier de documents");
        button.setOnClickListener(view -> host.onOpenFolder());
        return button;
    }

    /**
     * LE BOUTON DES RÉGLAGES (phase 5) : le thème, la police,
     * l'enregistrement automatique, la feuille, l'IA.
     */
    private Button settingsButton() {
        Button button = new Button(activity);
        button.setText("Réglages…");
        button.setContentDescription("Les réglages de la démonstration");
        button.setOnClickListener(view -> host.onOpenSettings());
        return button;
    }

    /**
     * LE BOUTON DE L'ÉCRAN DES PROBLÈMES (phase 4) : les
     * diagnostics du document branché s'y listent, le tap y saute.
     */
    private Button problemsButton() {
        Button button = new Button(activity);
        button.setText("Problèmes");
        button.setContentDescription("Les problèmes du document branché");
        button.setOnClickListener(view -> host.onOpenProblems());
        return button;
    }

    /**
     * LE BOUTON DE L'ÉCRAN DES SERVEURS (phase 3) : le catalogue y
     * se lit (démo, EmmyLua, externe — la commande configurable),
     * le journal de trafic s'y replie, le branchement y mène.
     */
    private Button serversButton() {
        Button button = new Button(activity);
        button.setText("Serveurs…");
        button.setContentDescription("Les serveurs de langage");
        button.setOnClickListener(view -> host.onOpenServers());
        return button;
    }

    /** La rangée de boutons à poids égaux (l'arbre de l'écran d'avant). */
    private LinearLayout row(int margin, Button... buttons) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Button button : buttons) {
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            row.addView(button, params);
        }
        return row;
    }

    /** Le bouton d'un thème : la palette se pose à la vue, le journal
     *  l'écrit (aucune retokenisation — la première coloration ne
     *  bouge pas). */
    private Button themeButton(String label, jo.pigma.syntax.SyntaxTheme theme,
            int background) {
        Button button = new Button(activity);
        button.setText(label);
        button.setOnClickListener(view -> {
            host.editor().applyTheme(theme, background);
            host.sheet().logScenario("thème " + label);
        });
        return button;
    }

    /** Le bouton d'un gros document (le gros Java, le hors normes). */
    private Button bigFileButton(String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setOnClickListener(view -> host.onOpenBigDocument(
                label, jo.pigma.syntax.Languages.JAVA,
                "Gros".equals(label) ? jo.pigma.sample.DemoTexts.bigFile()
                        : jo.pigma.sample.DemoTexts.hugeFile()));
        return button;
    }

    /**
     * Le bouton du hors normes par langage : chaque clic ouvre le
     * langage suivant du cycle (XML, JSON, Kotlin, SQL, Java…) — le
     * texte se génère au clic (jamais à l'ouverture de
     * l'application), la consolidation y éprouve le moteur sur
     * chacun.
     */
    private Button hugeCycleButton() {
        Button button = new Button(activity);
        button.setText("50k ⨯");
        button.setOnClickListener(view -> host.onHugeCycleNext());
        return button;
    }

    /** Le bouton Duo : deux éditeurs, UN serveur (le registre partagé
     *  de l'espace de travail) ; le re-tap détache tout. */
    private Button duoButton() {
        Button button = new Button(activity);
        button.setText("Duo");
        button.setOnClickListener(view -> host.onToggleDuo());
        return button;
    }

    /** Le bouton du journal des crashs : les plantages capturés s'y
     *  relisent et s'effacent. */
    private Button journalButton() {
        Button button = new Button(activity);
        button.setText("Journal des crashs");
        button.setOnClickListener(view -> host.onOpenCrashJournal());
        return button;
    }

    /**
     * L'INTERRUPTEUR DE L'IA DE DÉMONSTRATION (B6) : éteinte par
     * défaut — aucune action d'IA ne se propose sans lui (la preuve
     * du « désactivé par défaut ») ; allumée, le moteur de
     * démonstration se branche (déterministe, sans réseau, jamais un
     * fournisseur).
     */
    private Button demoAiButton() {
        Button button = new Button(activity);
        button.setText("IA de démo : éteinte");
        button.setOnClickListener(view -> button.setText(
                host.onToggleDemoAi() ? "IA de démo : allumée" : "IA de démo : éteinte"));
        return button;
    }

    /**
     * LES ÉTATS JOUÉS du moteur de démonstration (B6) : normale,
     * indisponible, délai, refus, muette, démesurée — les phrases de
     * panne de l'assistant s'y éprouvent au doigt (le bouton n'agit
     * que moteur allumé ; l'étiquette dit l'état courant).
     */
    private Button demoAiModeButton() {
        Button button = new Button(activity);
        button.setText("Démo : normale");
        button.setOnClickListener(view -> {
            String mode = host.onCycleDemoAiMode();
            if (mode == null) {
                android.widget.Toast.makeText(activity,
                        "Allumez l'IA de démo d'abord", android.widget.Toast.LENGTH_SHORT)
                        .show();
                return;
            }
            button.setText("Démo : " + mode);
        });
        return button;
    }
}
