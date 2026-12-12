package android.view.inputmethod;

import android.graphics.Matrix;

/**
 * Ancre du curseur de démonstration : la matrice écran, la plage de
 * sélection, le texte en composition, le repère d'insertion — le
 * panneau flottant du clavier s'y accroche.
 */
public final class CursorAnchorInfo {

    /** Le repère vit à l'écran (la région visible). */
    public static final int FLAG_HAS_VISIBLE_REGION = 0x0002;

    /** Le repère vit hors écran (la région invisible). */
    public static final int FLAG_HAS_INVISIBLE_REGION = 0x0004;

    private CursorAnchorInfo() {
    }

    /** Le constructeur d'ancre (le Builder du cadre). */
    public static final class Builder {

        /** La matrice écran de l'éditeur. */
        private Matrix matrix = new Matrix();

        /** Le début de la sélection. */
        private int selectionStart;

        /** La fin de la sélection. */
        private int selectionEnd;

        /** Le début du texte en composition (−1 : aucun). */
        private int composingTextStart = -1;

        /** Le texte en composition. */
        private CharSequence composingText;

        /** L'abscisse du repère d'insertion. */
        private float insertionMarkerX;

        /** Le haut du repère d'insertion. */
        private float insertionMarkerTop;

        /** La ligne de base du repère d'insertion. */
        private float insertionMarkerBaseline;

        /** Le bas du repère d'insertion. */
        private float insertionMarkerBottom;

        /** La visibilité du repère (les drapeaux du cadre). */
        private int insertionMarkerFlags;

        /**
         * La matrice écran se pose (la vue à l'écran).
         *
         * @param matrix la matrice
         * @return le constructeur (chaîné)
         */
        public Builder setMatrix(Matrix matrix) {
            if (matrix != null) {
                this.matrix = matrix;
            }
            return this;
        }

        /**
         * La plage de sélection se pose.
         *
         * @param start le début de la sélection
         * @param end   la fin de la sélection
         * @return le constructeur (chaîné)
         */
        public Builder setSelectionRange(int start, int end) {
            selectionStart = start;
            selectionEnd = end;
            return this;
        }

        /**
         * Le texte en composition se pose (la région candidates du
         * clavier).
         *
         * @param start le début de la composition
         * @param text  le texte composé
         * @return le constructeur (chaîné)
         */
        public Builder setComposingText(int start, CharSequence text) {
            composingTextStart = start;
            composingText = text;
            return this;
        }

        /**
         * Le repère d'insertion se pose (le curseur à l'écran).
         *
         * @param x        l'abscisse du repère
         * @param top      le haut du repère
         * @param baseline la ligne de base
         * @param bottom   le bas du repère
         * @param flags    la visibilité (les drapeaux du cadre)
         * @return le constructeur (chaîné)
         */
        public Builder setInsertionMarkerLocation(float x, float top,
                float baseline, float bottom, int flags) {
            insertionMarkerX = x;
            insertionMarkerTop = top;
            insertionMarkerBaseline = baseline;
            insertionMarkerBottom = bottom;
            insertionMarkerFlags = flags;
            return this;
        }

        /** L'ancre se monte (le cadre la rend). */
        public CursorAnchorInfo build() {
            return new CursorAnchorInfo();
        }
    }
}
