package jo.pigma.sample.di;

import jo.pigma.sample.data.Prefs;
import jo.pigma.sample.data.ProjectRepository;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.domain.OpenDocuments;
import jo.pigma.sample.ui.main.MainViewModel;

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
}
