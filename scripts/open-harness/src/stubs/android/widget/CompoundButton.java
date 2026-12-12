package android.widget;

import android.content.Context;

/**
 * Interrupteur abstrait de démonstration : l'état s'y lit et s'y
 * pose, l'écoute du changement s'y branche (l'écran des réglages
 * y règle ses choix — le texte y vit comme tout libellé).
 */
public class CompoundButton extends TextView {

    /** L'état coché (faux : éteint). */
    private boolean checked;

    /** Un interrupteur neuf, éteint. */
    public CompoundButton(Context context) {
        super(context);
    }

    /** L'état coché. */
    public boolean isChecked() {
        return checked;
    }

    /**
     * L'état se pose (l'écoute s'y joue — le réglage s'y tient).
     *
     * @param checked l'état neuf
     */
    public void setChecked(boolean checked) {
        this.checked = checked;
    }

    /**
     * L'écouteur du changement d'état se branche.
     *
     * @param listener l'écouteur (null : aucun)
     */
    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
    }

    /** L'écouteur du changement d'état (l'interface du cadre). */
    public interface OnCheckedChangeListener {

        /**
         * L'état de l'interrupteur change.
         *
         * @param buttonView l'interrupteur
         * @param isChecked  l'état neuf
         */
        void onCheckedChanged(CompoundButton buttonView, boolean isChecked);
    }
}
