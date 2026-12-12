package android.graphics;

/**
 * Rectangle entier : les bornes mutables d'une région — la région
 * source d'un blit, le rectangle sale d'un redessin borné (les
 * champs y vivent mutables, la vraie API les y veut — le peintre
 * des surcouches y écrit les bornes du clignotement sans allouer).
 */
public final class Rect {

    /** Le bord gauche. */
    public int left;
    /** Le bord haut. */
    public int top;
    /** Le bord droit. */
    public int right;
    /** Le bord bas. */
    public int bottom;

    /**
     * Un rectangle à zéro (les bornes s'y posent ensuite —
     * l'appelant le détient, l'écriture n'y alloue jamais).
     */
    public Rect() {
    }

    /**
     * Un rectangle aux bornes données.
     *
     * @param left   le bord gauche
     * @param top    le bord haut
     * @param right  le bord droit
     * @param bottom le bord bas
     */
    public Rect(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }
}
