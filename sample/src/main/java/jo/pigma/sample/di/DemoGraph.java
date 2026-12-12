package jo.pigma.sample.di;

import jo.pigma.sample.data.Prefs;
import jo.pigma.sample.data.ProjectRepository;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.domain.OpenDocuments;
import jo.pigma.sample.ui.editor.EditorHost;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.MainActivity;

/**
 * LE GRAPHE DE LA DÉMONSTRATION (phase 1 de la refonte) : la
 * construction MANUELLE des dépendances — aucun cadre d'injection
 * (la règle du plan : « pas de Hilt »). L'{@code App} le tient,
 * l'activité y pioche, les tests pourront le REMPLACER (la phase 6
 * du plan y supprime les {@code harness*} : le graphe devient la
 * seule porte des scénarios).
 *
 * <p>Il grandira avec les phases du plan : les fabriques de serveurs
 * (le catalogue de la phase 3), le dépôt de projets (la phase 2) —
 * chaque pièce y naît, l'écran n'en construit plus jamais une
 * lui-même.</p>
 */
public final class DemoGraph {

    /** Le registre des langages de la démonstration. */
    private final LanguageRegistry languages = new LanguageRegistry();

    /** L'état de l'écran principal. */
    private final MainViewModel main = new MainViewModel();

    /** Le dépôt de projets (phase 2 : le projet d'exemple, les dossiers SAF). */
    private final ProjectRepository repository;

    /** Les documents ouverts (phase 2 : le côté fichier de chaque onglet). */
    private final OpenDocuments openDocuments = new OpenDocuments();

    /** Les préférences typistes (phase 2 : les derniers projets). */
    private final Prefs prefs;

    /**
     * L'ÉCRAN VIVANT (phase 6 : le graphe devient LA PORTE DES
     * SCÉNARIOS — le plan §7 : « les tests passent par le graphe
     * (DemoGraph remplaçable) »). Le dernier écran s'y rend à
     * l'ouverture ; les accesseurs plats qui suivaient les
     * {@code harness*()} y vivent désormais — le code de production
     * ne porte plus une seule d'elles.
     */
    private volatile MainActivity screen;

    /**
     * Le graphe se construit (la phase 2 y entre : le projet
     * d'exemple se copie au premier lancement, son contenu se garde
     * en mémoire — l'écran n'attend jamais un disque).
     *
     * @param context le contexte de l'application
     */
    public DemoGraph(android.content.Context context) {
        repository = new ProjectRepository(context.getFilesDir(), languages);
        prefs = new Prefs(context);
    }

    /** Le registre des langages (le nom d'un document y dit tout). */
    public LanguageRegistry languages() {
        return languages;
    }

    /** L'état de l'écran principal (les onglets, le scénario). */
    public MainViewModel main() {
        return main;
    }

    /** Le dépôt de projets (l'espace privé, les dossiers SAF). */
    public ProjectRepository repository() {
        return repository;
    }

    /** Les documents ouverts (le côté fichier de chaque onglet). */
    public OpenDocuments openDocuments() {
        return openDocuments;
    }

    /** Les préférences typistes (les derniers projets, les réglages). */
    public Prefs prefs() {
        return prefs;
    }

    /**
     * L'écran s'y rend (son ouverture l'y attache — le dernier y
     * vit, la rotation y remplace la référence).
     *
     * @param screen l'écran vivant, jamais null
     */
    public void attach(MainActivity screen) {
        this.screen = screen;
    }

    /**
     * L'écran vivant (la porte des scénarios — null avant la
     * première ouverture).
     */
    public MainActivity screen() {
        return screen;
    }

    /**
     * L'hôte de l'éditeur de l'écran vivant (la façade LSP, la
     * navigation, le Duo, l'IA de démo — les scénarios y passent,
     * l'écran y délègue).
     */
    public EditorHost editorHost() {
        return screen == null ? null : screen.editorHost();
    }

    /**
     * L'ONGLET D'INDICE se choisit (les scénarios y passent — la
     * barre de l'écran vivant y vit).
     *
     * @param index l'indice de l'onglet choisi
     */
    public void selectTab(int index) {
        if (screen == null) {
            return;
        }
        com.google.android.material.tabs.TabLayout.Tab tab =
                screen.tabLayout().getTabAt(index);
        if (tab != null) {
            tab.select();
        }
    }

    /**
     * LE DOCUMENT DE L'ONGLET COURANT SE ROUVRE À NEUF (les
     * scénarios y repassent entre leurs passages : l'état de
     * l'écran d'avant ne doit pas survivre — le tap sur l'onglet
     * courant RÉACTIVE sans réinitialiser, la réouverture à neuf
     * JETTE l'état et repart du texte enregistré).
     */
    public void reopenCurrentTab() {
        if (screen == null) {
            return;
        }
        int selected = screen.tabLayout().getSelectedTabPosition();
        String name = MainViewModel.TAB_LABELS[
                Math.max(0, selected < 0 ? 0 : selected)];
        main().dropStateOf(name);
        screen.editorHost().openDemoDocument(name);
    }
}
