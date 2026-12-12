package android.view;

import android.content.Context;

/**
 * Gonfleur de mise en page de démonstration : le contexte s'y
 * porte (le binding du harnais y construit son arbre — le XML du
 * cadre ne vit pas au bac).
 */
public class LayoutInflater {

    /** Le contexte porteur (le binding y construit ses vues). */
    private final Context context;

    /** Le gonfleur d'un contexte. */
    public LayoutInflater(Context context) {
        this.context = context;
    }

    /** Le contexte porteur. */
    public Context getContext() {
        return context;
    }
}
