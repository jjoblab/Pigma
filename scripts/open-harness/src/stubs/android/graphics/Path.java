package android.graphics;

/**
 * Chemin de démonstration : les segments s'y posent, rien ne se peint —
 * le triangle d'avertissement et l'ampoule de la gouttière y tracent
 * leurs formes (le harnais ne les lit pas, la compilation suffit).
 */
public final class Path {

    /** Les poses du chemin, pour rien : la mémoire du geste. */
    private int ops;

    /** Un chemin neuf. */
    public Path() {
    }

    /**
     * Pose le départ du chemin.
     *
     * @param x abscisse
     * @param y ordonnée
     */
    public void arcTo(RectF oval, float startAngle, float sweepAngle,
            boolean forceMoveTo) {
    }

    public void moveTo(float x, float y) {
        ops++;
    }

    /**
     * Poursuit le chemin d'un segment.
     *
     * @param x abscisse d'arrivée
     * @param y ordonnée d'arrivée
     */
    public void lineTo(float x, float y) {
        ops++;
    }

    /**
     * Poursuit le chemin d'une courbe quadratique (l'âme ondulée
     * des diagnostics du serveur y trace ses demi-périodes — le
     * harnais ne la lit pas, la compilation suffit).
     *
     * @param cx abscisse du point de contrôle
     * @param cy ordonnée du point de contrôle
     * @param x  abscisse d'arrivée
     * @param y  ordonnée d'arrivée
     */
    public void quadTo(float cx, float cy, float x, float y) {
        ops++;
    }

    /** Ferme le chemin (retour au départ). */
    public void close() {
        ops++;
    }

    /**
     * Le chemin revient au neuf : les segments posés se perdent,
     * le chemin se retracera du prochain départ.
     */
    public void reset() {
        ops = 0;
    }
}
