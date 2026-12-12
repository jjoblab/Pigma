package android.view;

import android.content.Context;

/**
 * Configuration des gestes de démonstration : la vitesse minimale
 * du fling s'y lit (le doigt assez rapide part en glissade).
 */
public class ViewConfiguration {

    /** La configuration du contexte (une instance suffit). */
    private static final ViewConfiguration CONFIG = new ViewConfiguration();

    private ViewConfiguration() {
    }

    /** La configuration du contexte. */
    public static ViewConfiguration get(Context context) {
        return CONFIG;
    }

    /**
     * La vitesse minimale d'un fling (px/s) — le seuil de la
     * glissade d'inertie.
     */
    public int getScaledMinimumFlingVelocity() {
        return 50;
    }

    /**
     * La vitesse maximale d'un fling (px/s) — le plafond de la
     * glissade (le lancer le plus vif se borne).
     */
    public int getScaledMaximumFlingVelocity() {
        return 8000;
    }
}
