package jo.pigma.editor.selection;

/**
 * L'état de sélection (le paquet selection, l'arborescence du prompt) :
 * le curseur et l'ancre. La sélection va de l'ancre au curseur —
 * l'ancre se pose la première, le curseur la rouvre ; ancre à -1 : le
 * curseur seul, pas de sélection.
 *
 * <p>Les bornes dérivées (la sélection tient-elle, son début, sa fin)
 * vivent ici : la vue y délègue, ses méthodes publiques ne changent
 * pas. Le texte sélectionné reste à la vue (il lit le tampon).</p>
 */
public final class SelectionState {

    /**
     * L'écouteur des mouvements : le curseur ou l'ancre bouge — la
     * vue y dit aux porteurs (la façade du serveur de langage y suit
     * le curseur : le surlignage des occurrences s'y redemande ;
     * l'HÔTE y suit le symbole courant — le chemin de symboles, le fil
     * d'Ariane). L'avis part sur le fil qui pose la borne (le geste,
     * la frappe, le programme — chaque écouteur y marshalle s'il
     * veut).
     */
    public interface Listener {

        /**
         * Une borne vient de bouger.
         *
         * @param caret  le curseur après le mouvement
         * @param anchor l'ancre après le mouvement (-1 sans sélection)
         */
        void onSelectionMoved(int caret, int anchor);
    }

    /** Le curseur (en unités de code UTF-16). */
    private int caret;

    /** L'ancre de sélection (-1 : pas de sélection, le curseur seul). */
    private int anchor = -1;

    /**
     * Les écouteurs du mouvement (le chantier 145 : la façade et
     * l'hôte y vivrent ENSEMBLE — le slot unique muait l'hôte quand
     * la façade s'attachait, le porteur était privé d'avis).
     */
    private final java.util.List<Listener> listeners =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** La position du curseur (en unités de code UTF-16). */
    public int caret() {
        return caret;
    }

    /**
     * Pose le curseur.
     *
     * @param caret la position (en unités de code UTF-16)
     */
    public void setCaret(int caret) {
        this.caret = caret;
        notifyMoved();
    }

    /**
     * Le curseur ne se pose JAMAIS entre les deux moitiés d'une paire
     * « \r\n » : le \n appartient à la fin de ligne comme sa
     * moitié \r — un curseur intercalaire y peindrait un point de
     * greffe invisible (le relevé du marqueur git : l'édition à cet
     * endroit plantait le moteur de coloration, le curseur n'y a
     * plus rien à faire non plus). Le garde s'applique au moment de
     * la pose : les flèches, le tap, la fin de sélection et la
     * restauration d'état y passent.
     *
     * @param caret le curseur demandé
     * @param before le caractère qui précède (0 en tête)
     * @param after le caractère qui suit (0 en fin)
     * @return le curseur borné, hors de l'intercalaire de la paire
     */
    public static int outsidePair(int caret, char before, char after) {
        if (before == '\r' && after == '\n') {
            return caret + 1;
        }
        return caret;
    }

    /** L'ancre de sélection (-1 : pas de sélection). */
    public int anchor() {
        return anchor;
    }

    /**
     * Pose l'ancre de sélection (-1 la range).
     *
     * @param anchor la position (en unités de code UTF-16)
     */
    public void setAnchor(int anchor) {
        this.anchor = anchor;
        notifyMoved();
    }

    /**
     * Branche un écouteur des mouvements (la façade du serveur et
     * l'hôte y vivrent ensemble — le chantier 145 : la vue ne
     * choisit plus qui parle).
     *
     * @param listener l'écouteur, jamais null
     */
    public void addListener(Listener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /**
     * Range un écouteur branché.
     *
     * @param listener l'écouteur parti
     */
    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /**
     * Branche L'écouteur des mouvements à l'ancienne (compatibilité
     * du chantier 143 et d'avant) : les écouteurs branchés partent,
     * le nouveau seul reste.
     *
     * @param listener l'écouteur, null pour tous les ranger
     */
    public void setListener(Listener listener) {
        listeners.clear();
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /** L'avis du mouvement part aux écouteurs branchés. */
    private void notifyMoved() {
        for (Listener listener : listeners) {
            listener.onSelectionMoved(caret, anchor);
        }
    }

    /** Une sélection tient-elle (l'ancre existe et diffère du curseur) ? */
    public boolean hasSelection() {
        return anchor >= 0 && anchor != caret;
    }

    /**
     * Le début de la sélection, en unités de code UTF-16.
     *
     * @return la plus petite des deux bornes, ou la position du
     *         curseur sans sélection
     */
    public int start() {
        return anchor < 0 ? caret : Math.min(anchor, caret);
    }

    /**
     * La fin de la sélection, en unités de code UTF-16.
     *
     * @return la plus grande des deux bornes, ou la position du
     *         curseur sans sélection
     */
    public int end() {
        return anchor < 0 ? caret : Math.max(anchor, caret);
    }
}
