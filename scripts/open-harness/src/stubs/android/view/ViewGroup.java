package android.view;

import android.graphics.Canvas;

import java.util.ArrayList;
import java.util.List;

/**
 * Groupe de vues de démonstration : les enfants se rangent en liste
 * dans l'ordre d'ajout — aucune mesure, aucune disposition, le
 * harnais dimensionne la vue qu'il éprouve.
 */
public class ViewGroup extends View {

    /**
     * Paramètres de disposition : dimensions demandées.
     */
    public static class LayoutParams {

        /** La taille épouse le parent. */
        public static final int MATCH_PARENT = -1;

        /** La taille épouse le contenu. */
        public static final int WRAP_CONTENT = -2;

        /** Largeur demandée. */
        public int width;

        /** Hauteur demandée. */
        public int height;

        /**
         * Des paramètres de disposition.
         *
         * @param width largeur demandée
         * @param height hauteur demandée
         */
        public LayoutParams(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    /**
     * Paramètres avec marges extérieures.
     */
    public static class MarginLayoutParams extends LayoutParams {

        /** Marge extérieure gauche. */
        public int leftMargin;

        /** Marge extérieure haute. */
        public int topMargin;

        /** Marge extérieure droite. */
        public int rightMargin;

        /** Marge extérieure basse. */
        public int bottomMargin;

        /**
         * Des paramètres à marges nulles.
         *
         * @param width largeur demandée
         * @param height hauteur demandée
         */
        public MarginLayoutParams(int width, int height) {
            super(width, height);
        }

        /**
         * Pose les marges extérieures.
         *
         * @param left gauche
         * @param top haut
         * @param right droite
         * @param bottom bas
         */
        public void setMargins(int left, int top, int right, int bottom) {
            leftMargin = left;
            topMargin = top;
            rightMargin = right;
            bottomMargin = bottom;
        }
    }

    private final List<View> children = new ArrayList<>();

    /**
     * Un groupe neuf.
     *
     * @param context le contexte porteur
     */
    public ViewGroup(android.content.Context context) {
        super(context);
    }

    /**
     * Ajoute un enfant sans paramètres.
     *
     * @param child l'enfant
     */
    public void addView(View child) {
        children.add(child);
        child.harnessSetParent(this);
    }

    /**
     * Ajoute un enfant avec ses paramètres de disposition (les
     * paramètres se rangent, aucun effet de mesure).
     *
     * @param child l'enfant
     * @param params paramètres de disposition
     */
    public void addView(View child, LayoutParams params) {
        children.add(child);
        child.harnessSetParent(this);
    }

    /**
     * Ajoute un enfant à l'indice dit, avec ses paramètres (la
     * feuille et le menu s'y remplacent À LEUR PLACE d'hôte — les
     * essais de caractérisation y voient le même arbre).
     *
     * @param child l'enfant
     * @param index l'indice d'insertion
     * @param params paramètres de disposition
     */
    public void addView(View child, int index, LayoutParams params) {
        children.add(Math.max(0, Math.min(children.size(), index)), child);
        child.harnessSetParent(this);
        child.setLayoutParams(params);
    }

    /**
     * Retire tous les enfants (le parent des enfants part aussi).
     */
    public void removeAllViews() {
        for (View child : children) {
            child.harnessSetParent(null);
        }
        children.clear();
    }

    /**
     * Retire l'enfant d'indice donné.
     *
     * @param index l'indice de l'enfant
     */
    public void removeViewAt(int index) {
        if (index >= 0 && index < children.size()) {
            children.remove(index).harnessSetParent(null);
        }
    }

    /**
     * L'indice d'un enfant direct (−1 : absent — la feuille et le
     * tiroir s'y remplacent à leur place d'hôte).
     *
     * @param child l'enfant cherché
     * @return son indice, ou −1
     */
    public int indexOfChild(View child) {
        return children.indexOf(child);
    }

    /** Le nombre d'enfants. */
    public int getChildCount() {
        return children.size();
    }

    /**
     * L'enfant d'indice donné.
     *
     * @param index l'indice
     * @return l'enfant
     */
    public View getChildAt(int index) {
        return children.get(index);
    }

    /**
     * Attache le groupe et ses enfants récursivement.
     */
    @Override
    public void harnessAttach() {
        super.harnessAttach();
        for (View child : children) {
            child.harnessAttach();
        }
    }

    /**
     * La disposition des enfants (aucune disposition réelle ici : le
     * harnais dimensionne la vue qu'il éprouve — les conteneurs de
     * l'écran la surchargent pour satisfaire le contrat du cadre).
     *
     * @param changed la géométrie a-t-elle changé
     * @param left    bord gauche
     * @param top     bord haut
     * @param right   bord droit
     * @param bottom  bord bas
     */
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
    }

    /**
     * Le dessin des enfants (accepté, sans effet au harnais : le
     * dessin du harnais appelle chaque onDraw directement — les
     * conteneurs de l'écran la surchargent pour le cadre réel).
     *
     * @param canvas le canevas
     */
    protected void dispatchDraw(Canvas canvas) {
    }

    /**
     * La distribution du toucher aux enfants (accepté, sans
     * distribution réelle : le harnais touche les vues directement).
     *
     * @param event l'événement
     * @return vrai si consommé
     */
    public boolean dispatchTouchEvent(MotionEvent event) {
        return onTouchEvent(event);
    }

    /**
     * L'interception du toucher avant les enfants (accepté, sans
     * interception : les conteneurs de l'écran la surchargent).
     *
     * @param event l'événement
     * @return vrai pour prendre le geste
     */
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return false;
    }

    /**
     * Mesure un enfant selon ses paramètres (aucune mesure réelle :
     * l'enfant garde ses dimensions nulles).
     *
     * @param child             l'enfant à mesurer
     * @param parentWidthMeasureSpec la contrainte de largeur du parent
     * @param parentHeightMeasureSpec la contrainte de hauteur du parent
     */
    protected void measureChild(View child, int parentWidthMeasureSpec,
                                int parentHeightMeasureSpec) {
        child.measure(parentWidthMeasureSpec, parentHeightMeasureSpec);
    }

    /**
     * La vue est-elle visible à l'écran ? (la visibilité seule y
     * suffit au harnais : aucune géométrie n'y vit).
     *
     * @return vrai si visible
     */
    public boolean harnessChildShown(View child) {
        return child.getVisibility() == View.VISIBLE;
    }
}
