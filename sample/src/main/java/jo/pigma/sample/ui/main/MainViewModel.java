package jo.pigma.sample.ui.main;

import java.util.HashMap;
import java.util.Map;

import jo.pigma.editor.EditorView;

/**
 * L'ÉTAT DE L'ÉCRAN PRINCIPAL (phase 1 de la refonte — l'activité ne
 * détient plus de champs de domaine, elle OBSERVE et délègue) : les
 * onglets de documents de démonstration — l'état SAUVÉ de chacun
 * (l'annulation, la position, les plis, la sélection survivent au
 * voyage d'un onglet à l'autre), l'onglet COURANT, le scénario que
 * le journal nomme, le langage du serveur branché, la première
 * coloration déjà consignée.
 *
 * <p>Les vues et les façades demeurent à l'activité (la coque) ; ce
 * modèle porte l'ALGORITHME D'ÉTAT du passage d'onglet : ce qui se
 * garde au départ, ce qui se rend à l'arrivée, ce qui s'ouvre à
 * neuf. La phase 2 du plan y posera les vrais documents (projets,
 * brouillons) — la forme ne changera pas.</p>
 */
public final class MainViewModel {

    /** Les étiquettes des onglets de documents. */
    public static final String[] TAB_LABELS =
            {"Java", "XML", "HTML", "CSS", "JSON", "Kotlin", "Lua", "Python", "JavaScript", "TypeScript", "SQL", "Tests"};

    /**
     * L'indice de l'onglet Tests (le harnais le demande — le dernier
     * de la rangée).
     */
    public static int testsTabIndex() {
        return TAB_LABELS.length - 1;
    }

    /**
     * L'état de chaque onglet (le passage d'onglet y sauvegarde celui
     * qui s'en va et y rend celui qui arrive : l'annulation, la
     * position, les plis et la sélection survivent au voyage).
     */
    private final Map<String, EditorView.DocumentState> tabStates =
            new HashMap<>();

    /** L'onglet ouvert (null : aucun — les hors normes y passent). */
    private String currentTab;

    /** Le scénario courant (le journal du relevé le nomme). */
    private String currentScenario = "Java (démo)";

    /** Le langage du serveur branché (null : aucun serveur) — la
     *  liaison ne parle que le langage de son document, l'onglet d'un
     *  autre langage la débranche. */
    private String lspLanguage;

    /** La première coloration du scénario courant est-elle déjà
     *  consignée au journal ? */
    private boolean loggedFirstColoration;

    /** L'onglet courant (null : aucun — un hors normes vit). */
    public String currentTab() {
        return currentTab;
    }

    /** Le scénario courant (l'étiquette du journal du relevé). */
    public String currentScenario() {
        return currentScenario;
    }

    /** Pose le scénario courant (le journal du relevé le nomme). */
    public void setCurrentScenario(String scenario) {
        currentScenario = scenario;
    }

    /** Le langage du serveur branché (null : aucun serveur). */
    public String lspLanguage() {
        return lspLanguage;
    }

    /** Pose le langage du serveur branché (null : débranché). */
    public void setLspLanguage(String language) {
        lspLanguage = language;
    }

    /** La première coloration est-elle déjà consignée ? */
    public boolean loggedFirstColoration() {
        return loggedFirstColoration;
    }

    /** La première coloration du scénario courant est consignée. */
    public void setLoggedFirstColoration(boolean logged) {
        loggedFirstColoration = logged;
    }

    /**
     * Le passage vers un AUTRE onglet : l'onglet qui s'en va se
     * garde (le retour lui rendra son état) — un retour au MÊME
     * onglet n'est pas un passage (le document vivant réactive).
     *
     * @param name l'onglet qui arrive
     * @return vrai si un autre onglet part
     */
    public boolean isPassingTo(String name) {
        return currentTab != null && !currentTab.equals(name);
    }

    /**
     * L'état de l'onglet qui S'EN VA se garde au départ (un passage
     * réel seulement — la réouverture du même onglet ne sauvegarde
     * rien : l'écran vit depuis son départ, l'instantané serait
     * périmé).
     *
     * @param state l'état de la vue à sauvegarder
     */
    public void saveLeavingState(EditorView.DocumentState state) {
        if (currentTab != null) {
            tabStates.put(currentTab, state);
        }
    }

    /**
     * L'état SAUVÉ de l'onglet qui ARRIVE (null : il s'ouvre à
     * neuf — son texte de démonstration et rien d'autre).
     *
     * @param name l'onglet qui arrive
     * @return l'état sauvé, null pour une ouverture à neuf
     */
    public EditorView.DocumentState savedStateOf(String name) {
        return tabStates.get(name);
    }

    /**
     * La RÉOUVERTURE À NEUF de l'onglet courant (le harnais y
     * repasse entre ses scénarios) : l'état sauvegardé se jette,
     * le document repart du texte de la démo.
     *
     * @param name l'onglet à rouvrir à neuf
     */
    public void dropStateOf(String name) {
        tabStates.remove(name);
        currentTab = null;
    }

    /**
     * L'onglet courant CHANGE : le document arrivant devient le
     * courant, son scénario devient celui du journal.
     *
     * @param name     l'onglet qui devient courant
     * @param scenario le scénario qu'il nomme
     */
    public void setCurrentDocument(String name, String scenario) {
        currentTab = name;
        currentScenario = scenario;
    }

    /**
     * Le document COURANT s'efface (un hors normes, un serveur Lua
     * prend la vue) : plus d'onglet courant, le scénario change —
     * le retour d'onglet y sauvegardera l'état de ce qui s'en va.
     *
     * @param scenario le scénario qui prend la vue
     */
    public void leaveCurrentDocument(String scenario) {
        currentTab = null;
        currentScenario = scenario;
    }
}
