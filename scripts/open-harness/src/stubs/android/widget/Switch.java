package android.widget;

import android.content.Context;

/**
 * Interrupteur à deux états de démonstration (l'écran des réglages
 * l'y pose — l'état s'y lit et s'y pose, l'écoute s'y branche).
 */
public class Switch extends CompoundButton {

    /**
     * Un interrupteur neuf, éteint.
     *
     * @param context le contexte porteur
     */
    public Switch(Context context) {
        super(context);
    }
}
