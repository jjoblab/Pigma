package android.widget;

import android.content.Context;

/**
 * Glissière de démonstration (l'écran des réglages y règle la
 * taille de police — l'avancement s'y lit et s'y pose, l'écoute
 * s'y branche).
 */
public class SeekBar extends android.view.View {

    /** L'avancement de la glissière (0 : au départ). */
    private int progress;

    /** Le plafond de la glissière (100 par défaut). */
    private int max = 100;

    /** Une glissière neuve, à zéro. */
    public SeekBar(Context context) {
        super(context);
    }

    /** Le plafond de la glissière se pose. */
    public void setMax(int max) {
        this.max = Math.max(0, max);
    }

    /** L'avancement se pose (borné au plafond). */
    public void setProgress(int progress) {
        this.progress = Math.max(0, Math.min(max, progress));
    }

    /** L'avancement de la glissière. */
    public int getProgress() {
        return progress;
    }

    /**
     * L'écouteur du glissement se branche (rangé sans effet au
     * harnais — le réglage s'y pose par programme).
     *
     * @param listener l'écouteur (null : aucun)
     */
    public void setOnSeekBarChangeListener(OnSeekBarChangeListener listener) {
    }

    /** L'écouteur du glissement (l'interface du cadre). */
    public interface OnSeekBarChangeListener {

        /**
         * L'avancement change.
         *
         * @param seekBar  la glissière
         * @param progress l'avancement neuf
         * @param fromUser vrai quand le doigt l'y a mené
         */
        void onProgressChanged(SeekBar seekBar, int progress,
                boolean fromUser);

        /**
         * Le contact naît.
         *
         * @param seekBar la glissière
         */
        void onStartTrackingTouch(SeekBar seekBar);

        /**
         * Le contact meurt.
         *
         * @param seekBar la glissière
         */
        void onStopTrackingTouch(SeekBar seekBar);
    }
}
