package jo.pigma.sample.di;

import jo.pigma.sample.domain.LanguageRegistry;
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

    /** Le registre des langages (le nom d'un document y dit tout). */
    public LanguageRegistry languages() {
        return languages;
    }

    /** L'état de l'écran principal (les onglets, le scénario). */
    public MainViewModel main() {
        return main;
    }
}
