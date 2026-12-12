package android.widget;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Adaptateur de liste de démonstration (l'écran des réglages y pose
 * ses palettes — les éléments s'y rangent, l'affichage du cadre ne
 * vit pas au bac).
 */
public class ArrayAdapter<T> extends android.view.View {

    /** Les éléments rangés (l'ordre y survit). */
    private final List<T> items = new ArrayList<>();

    /**
     * Un adaptateur neuf, plein d'éléments.
     *
     * @param context     le contexte porteur
     * @param resource    la mise en page des éléments (sans effet ici)
     * @param objects     les éléments
     */
    public ArrayAdapter(Context context, int resource, T[] objects) {
        super(context);
        if (objects != null) {
            for (T object : objects) {
                items.add(object);
            }
        }
    }

    /** Le nombre d'éléments rangés. */
    public int getCount() {
        return items.size();
    }
}
