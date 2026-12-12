package android.widget;

import android.content.Context;

/**
 * Glissade physique de démonstration : la position s'y flingue et
 * s'y lit par trame — la glissade d'inertie suit les lois du
 * cadre (le doigt qui lâche, le texte continue).
 */
public class OverScroller {

    /** La position horizontale courante. */
    private float currX;

    /** La position verticale courante. */
    private float currY;

    /** La vitesse horizontale restante (px/trame). */
    private float velocityX;

    /** La vitesse verticale restante (px/trame). */
    private float velocityY;

    /** La glissade vit-elle encore ? */
    private boolean finished = true;

    /** Une glissade neuve (la physique du cadre). */
    public OverScroller(Context context) {
    }

    /**
     * La glissade part (le lancer du fling — les bornes y calle la
     * course).
     *
     * @param startX le départ horizontal
     * @param startY le départ vertical
     * @param velocityX la vitesse horizontale (px/s)
     * @param velocityY la vitesse verticale (px/s)
     * @param minX la borne gauche
     * @param maxX la borne droite
     * @param minY la borne haute
     * @param maxY la borne basse
     */
    public void fling(int startX, int startY, int velocityX, int velocityY,
            int minX, int maxX, int minY, int maxY) {
        currX = startX;
        currY = startY;
        // une trame à 60 fps : la vitesse par seconde devient la
        // distance de la première trame, la friction la mange ensuite
        this.velocityX = velocityX / 60.0f;
        this.velocityY = velocityY / 60.0f;
        finished = velocityX == 0 && velocityY == 0;
    }

    /**
     * La trame suivante se joue (la position avance, la friction
     * mange la vitesse — 5 % par trame, la physique de la glissade
     * y meurt en cent trames).
     *
     * @return vrai tant que la glissade vit
     */
    public boolean computeScrollOffset() {
        if (finished) {
            return false;
        }
        currX += velocityX;
        currY += velocityY;
        velocityX *= 0.95f;
        velocityY *= 0.95f;
        if (Math.abs(velocityX) < 0.5f && Math.abs(velocityY) < 0.5f) {
            finished = true;
        }
        return true;
    }

    /** La position horizontale courante. */
    public float getCurrX() {
        return currX;
    }

    /** La position verticale courante. */
    public float getCurrY() {
        return currY;
    }

    /** La glissade vit-elle encore ? */
    public boolean isFinished() {
        return finished;
    }

    /** La glissade meurt sur place (le contact neuf l'y arrête). */
    public void abortAnimation() {
        finished = true;
        velocityX = 0.0f;
        velocityY = 0.0f;
    }
}
