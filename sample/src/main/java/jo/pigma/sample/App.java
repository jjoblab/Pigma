package jo.pigma.sample;

import android.app.Application;

import jo.pigma.sample.di.DemoGraph;

/**
 * L'APPLICATION de la démonstration (phase 1 de la refonte) : le
 * journal des plantages s'y installe AVANT tout écran (un plantage
 * pendant la construction de l'écran s'y écrit aussi — la section
 * « ouverture » du journal) et le GRAPHE d'objets y vit (la source
 * unique des dépendances de la démonstration : l'activité y pioche,
 * les tests y remplaceront).
 */
public final class App extends Application {

    /** Le graphe de la démonstration (posé à la création). */
    private DemoGraph graph;

    @Override
    public void onCreate() {
        super.onCreate();
        // le filet des crashs d'ABORD : un plantage pendant la
        // construction d'un écran s'y écrit aussi (la pile, le fil, la
        // section « ouverture » — la section par défaut du journal)
        // avant la fermeture — l'installation ne lève jamais (elle
        // venait de l'activité avant la refonte, la voilà AVANT les
        // écrans)
        CrashJournal.install(getFilesDir());
        graph = new DemoGraph(this);
    }

    /**
     * Le graphe de la démonstration (jamais null — l'{@code onCreate}
     * l'a posé ; la garde ne sert qu'aux chemins hors cycle de vie,
     * jamais vus d'un écran vivant).
     *
     * @return le graphe, jamais null
     */
    public DemoGraph graph() {
        if (graph == null) {
            graph = new DemoGraph(this);
        }
        return graph;
    }
}
