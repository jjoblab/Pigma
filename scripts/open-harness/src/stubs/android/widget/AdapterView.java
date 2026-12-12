package android.widget;

import android.content.Context;
import android.view.View;

/**
 * Conteneur adapté de démonstration (l'interface du cadre — la
 * liste déroulante s'y annonce, l'écoute du choix s'y branche).
 */
public abstract class AdapterView<T> extends android.view.ViewGroup {

    /** Un conteneur adapté abstrait (le contexte y vit). */
    protected AdapterView(Context context) {
        super(context);
    }


    /** L'écouteur du choix d'un élément (l'interface du cadre). */
    public interface OnItemSelectedListener {

        /**
         * Un élément se choisit.
         *
         * @param parent   le conteneur adapté
         * @param view     la vue de l'élément choisi
         * @param position l'indice de l'élément
         * @param id       l'identifiant de l'élément
         */
        void onItemSelected(AdapterView<?> parent, View view, int position,
                long id);

        /**
         * Le choix meurt (aucun élément ne vit).
         *
         * @param parent le conteneur adapté
         */
        void onNothingSelected(AdapterView<?> parent);
    }
}
