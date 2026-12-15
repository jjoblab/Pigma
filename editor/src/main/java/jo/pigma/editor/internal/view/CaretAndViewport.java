package jo.pigma.editor.internal.view;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.FoldModel;

/**
 * LE CURSEUR ET LA FENÊTRE : les déplacements du curseur (d'un
 * caractère, d'une ligne — la colonne conservée au plus près), les
 * bornes de mot (le début du mot au curseur, les bornes dans la
 * fenêtre d'une ligne), les conversions offset ↔ position (le
 * décalage le plus proche d'un point du doigt), la borne du curseur
 * au document et la révélation du curseur (le défilement y suit, la
 * bande des en-têtes épinglés couvre le haut).
 *
 * <p>Le contrôleur ne détient AUCUN état : le curseur et l'ancre
 * vivent dans la vue (l'état de sélection), la fenêtre y vit
 * (défilement et mesures) — chaque geste y retourne par son hôte.</p>
 */
public final class CaretAndViewport {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Un contrôleur neuf.
     *
     * @param host la vue hôte
     */
    public CaretAndViewport(Host host) {
        this.host = host;
    }

    /**
     * Le curseur va au décalage (le changement de document et la
     * barre de sélection y passent).
     *
     * @param offset le décalage cible
     */
    public void caretTo(int offset) {
        int bounded = Math.max(0, Math.min(offset, host.buffer().length()));
        host.setCaret(outsidePair(bounded));
        host.clearSelectionAnchor();
        host.ensureCaretVisible();
        host.invalidate();
    }

    /**
     * Le curseur va au décalage SANS RÉVÉLATION : le geste du doigt
     * tient la fenêtre (l'engagement du traîné de sélection y défile
     * LUI-MÊME au bord — la révélation s'y battrait avec le geste :
     * chaque trame elle ramenait la fenêtre au curseur, le traîné
     * ne révélait jamais rien). La paire « \r\n » demeure insécable.
     *
     * @param offset le décalage cible
     */
    public void caretWithoutReveal(int offset) {
        int bounded = Math.max(0, Math.min(offset, host.buffer().length()));
        host.setCaret(outsidePair(bounded));
        host.clearSelectionAnchor();
        host.invalidate();
    }

    /**
     * Le curseur ne se pose jamais ENTRE les moitiés d'une paire
     * « \r\n » : le \n y est la seconde moitié d'une fin de ligne
     * — le curseur glisse d'un cran vers la droite (la paire est
     * insécable à la pose). La garde vaut aussi bien le tap, les
     * flèches, la fin de sélection et la restauration d'état (ils
     * passent tous par ici ou par offsetNearest).
     *
     * @param offset le curseur candidat
     * @return le curseur hors de l'intercalaire de la paire
     */
    private int outsidePair(int offset) {
        if (offset > 0 && offset < host.buffer().length()
                && host.buffer().charAt(offset - 1) == '\r'
                && host.buffer().charAt(offset) == '\n') {
            return offset + 1;
        }
        return offset;
    }

    /**
     * Déplace le curseur d'un caractère (les flèches du clavier).
     *
     * @param delta le déplacement (négatif : vers le début)
     */
    public void moveCaret(int delta) {
        caretTo(clampToRange(host.caret() + delta, 0, host.buffer().length()));
    }

    /**
     * Déplace le curseur d'une ligne, colonne conservée au plus près.
     *
     * @param lines le déplacement (négatif : vers le haut)
     */
    public void moveCaretVertically(int lines) {
        TextBuffer buffer = host.buffer();
        int current = buffer.lineOfOffset(Math.min(host.caret(), buffer.length()));
        int column = host.caret() - buffer.getLineStart(current);
        int line = clampToRange(current + lines, 0, buffer.getLineCount() - 1);
        int lineStart = buffer.getLineStart(line);
        caretTo(lineStart + Math.min(column, buffer.getLineEnd(line) - lineStart));
    }

    /**
     * Le début du mot au curseur : la fenêtre derrière le curseur se
     * lit en remontant les caractères de mot.
     *
     * @param caret le décalage du curseur
     * @return le début du mot, -1 sans mot
     */
    public int wordStartAt(int caret) {
        if (caret <= 0) {
            return -1;
        }
        TextBuffer buffer = host.buffer();
        int window = Math.min(64, caret);
        CharSequence text = buffer.getText(caret - window, caret);
        int at = window;
        while (at > 0 && Character.isJavaIdentifierPart(text.charAt(at - 1))) {
            at--;
        }
        if (at < window && Character.isJavaIdentifierStart(text.charAt(at))
                && window - at >= 2) {
            return caret - window + at;
        }
        return -1;
    }

    /**
     * La borne de début du mot d'un décalage (la fenêtre de la ligne
     * seule — jamais le document pour un mot).
     *
     * @param offset    le décalage visé
     * @param lineStart le début de la ligne
     * @return le début du mot
     */
    public int wordBoundsStart(int offset, int lineStart) {
        TextBuffer buffer = host.buffer();
        int at = offset;
        while (at > lineStart
                && isWordChar(buffer.charAt(at - 1))) {
            at--;
        }
        return at;
    }

    /**
     * La borne de fin du mot d'un décalage (la fenêtre de la ligne
     * seule).
     *
     * @param offset   le décalage visé
     * @param lineEnd  la fin de la ligne
     * @return la fin du mot
     */
    public int wordBoundsEnd(int offset, int lineEnd) {
        TextBuffer buffer = host.buffer();
        int at = offset;
        while (at < lineEnd
                && isWordChar(buffer.charAt(at))) {
            at++;
        }
        return at;
    }

    /**
     * Le décalage le plus proche d'un point de la vue (le tap y pose
     * le curseur, la poignée s'y traîne).
     *
     * @param x l'abscisse (px, coordonnées de la vue)
     * @param y l'ordonnée (px, coordonnées de la vue)
     * @return le décalage le plus proche
     */
    public int offsetNearest(float x, float y) {
        TextBuffer buffer = host.buffer();
        int line = buffer.getLineCount() - 1;
        if (host.lineHeight() > 0.0f) {
            line = host.lineOfVisibleIndex((int)
                    ((y - host.paddingTop() + host.scrollY()) / host.lineHeight()));
        }
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        int column = host.charWidth() > 0.0f
                ? clampToRange((int)
                        ((x + host.scrollX() - host.paddingLeft()) / host.charWidth()),
                        0, lineEnd - lineStart)
                : 0;
        return outsidePair(buffer.offsetOfPosition(line, column));
    }

    /**
     * Le curseur se borne au document (un changement de document l'a
     * laissé au-delà de la fin).
     */
    public void clampCaret() {
        if (host.caret() > host.buffer().length()) {
            host.setCaret(host.buffer().length());
        }
    }

    /**
     * Le curseur redevient visible : le pli qui le cache s'ouvre, le
     * défilement suit (la bande des en-têtes épinglés couvre le haut
     * de la vue — le curseur s'y révèle au-dessous, jamais dessous).
     *
     * <p>LE SUIVI HORIZONTAL (la leçon de la référence — son « bring
     * the caret into view » ne vit pas que du vertical) : une marge
     * de TROIS caractères de chaque côté ; le curseur qui déborde à
     * droite (la frappe au bout d'une longue ligne, le saut après le
     * Entrée) y ramène la fenêtre, celui qui vit à GAUCHE du bord
     * (le retour à la ligne sur un texte défilé) la ramène pareillement.
     * Au soft wrap le défilement horizontal demeure nul (la borne
     * l'éteint d'elle-même).</p>
     */
    public void ensureCaretVisible() {
        host.revealCaret();
        host.syncLayoutMetrics();
        TextBuffer buffer = host.buffer();
        int caret = Math.min(host.caret(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        host.setScrollY(host.revealLine(line,
                host.stickyBandBottom() - host.paddingTop(),
                host.lineHeight()));
        if (host.charWidth() > 0.0f && host.maxScrollX() > 0.0f) {
            int column = caret - buffer.getLineStart(line);
            float margin = 3.0f * host.charWidth();
            float caretX = host.paddingLeft() + column * host.charWidth();
            float textWidth = host.viewWidth()
                    - host.paddingLeft() - host.paddingRight();
            if (caretX < host.scrollX() + margin) {
                host.setScrollX(Math.max(0.0f, caretX - margin));
            } else if (caretX > host.scrollX() + textWidth - margin) {
                host.setScrollX(Math.min(host.maxScrollX(),
                        caretX - textWidth + margin));
            }
        }
    }

    /** Le caractère d'un mot (lettre, chiffre, souligné, ou étendu). */
    public static boolean isWordChar(char c) {
        return Character.isJavaIdentifierPart(c) || Character.isLetter(c);
    }

    /** La valeur bornée à l'intervalle. */
    private static int clampToRange(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** La vue hôte du curseur et de la fenêtre. */
    public interface Host {

        /** Le tampon du document. */
        TextBuffer buffer();

        /** Le décalage du curseur. */
        int caret();

        /** Pose le curseur. */
        void setCaret(int offset);

        /** L'ancre de sélection se retire (le curseur seul se pose). */
        void clearSelectionAnchor();

        /** Le curseur caché se révèle (boucle des plis internes). */
        void revealCaret();

        /** La colonne conservée déplace le curseur d'une ligne. */
        void moveCaretVertically(int lines);

        /** Le curseur redevient visible (le défilement y suit). */
        void ensureCaretVisible();

        /** Redessine la vue. */
        void invalidate();

        /** Les mesures nourrissent le modèle de géométrie. */
        void syncLayoutMetrics();

        /** La ligne se révèle, UNE rangée d'air au bord bas (la leçon
         * de la référence — le saut de ligne qui vient de naître y
         * respire, il ne colle pas au bord de l'écran). */
        float revealLine(int line, float topInset, float bottomInset);

        /** Pose le défilement vertical. */
        void setScrollY(float value);

        /** Pose le défilement horizontal. */
        void setScrollX(float value);

        /** La borne basse du défilement horizontal (px — nulle au soft wrap). */
        float maxScrollX();

        /** La largeur de la vue (px). */
        float viewWidth();

        /** Le padding interne droit. */
        float paddingRight();

        /** Le bas de la bande des en-têtes épinglés. */
        float stickyBandBottom();

        /** Le défilement horizontal. */
        float scrollX();

        /** Le défilement vertical. */
        float scrollY();

        /** La hauteur d'une ligne. */
        float lineHeight();

        /** La largeur d'un caractère. */
        float charWidth();

        /** Le padding interne haut. */
        float paddingTop();

        /** Le padding interne gauche. */
        float paddingLeft();

        /** La ligne visible d'indice donné. */
        int lineOfVisibleIndex(int index);
    }
}
