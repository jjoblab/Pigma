package android.widget;

import android.content.Context;

/**
 * Liste déroulante de démonstration (l'écran des réglages y choisit
 * sa palette — le choix se pose, l'écoute s'y branche).
 */
public class Spinner extends android.view.View {

    /** L'adaptateur posé (null : vide). */
    private ArrayAdapter<?> adapter;

    /** Le choix courant (−1 : aucun). */
    private int selection = -1;

    /** Une liste déroulante neuve, vide. */
    public Spinner(Context context) {
        super(context);
    }

    /**
     * L'adaptateur se pose.
     *
     * @param adapter l'adaptateur des éléments
     */
    public void setAdapter(ArrayAdapter<?> adapter) {
        this.adapter = adapter;
    }

    /**
     * Le choix se pose (l'indice de l'élément).
     *
     * @param position l'indice choisi
     */
    public void setSelection(int position) {
        selection = position;
    }

    /** Le choix courant (−1 : aucun). */
    public int getSelectedItemPosition() {
        return selection;
    }

    /**
     * L'écouteur du choix se branche (rangé sans effet au harnais —
     * le réglage s'y pose par programme).
     *
     * @param listener l'écouteur du choix
     */
    public void setOnItemSelectedListener(
            AdapterView.OnItemSelectedListener listener) {
    }
}
