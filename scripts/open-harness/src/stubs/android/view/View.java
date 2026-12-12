package android.view;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Vue de démonstration : la géométrie se pose à la main (taille,
 * marges intérieures), le clic déclenche l'auditeur, le dessin passe
 * par {@link #draw(Canvas)} qui appelle {@link #onDraw(Canvas)}. Les
 * différés ({@link #post} et {@link #postDelayed}) vivent dans une
 * file à horloge virtuelle que le harnais draine : rien ne tick
 * sans lui, tout est déterministe.
 */
public class View {

    /** Visibilité ordinaire. */
    public static final int VISIBLE = 0;

    /** Invisible, mais la place reste. */
    public static final int INVISIBLE = 4;

    /** Invisible, la place se rend. */
    public static final int GONE = 8;

    /**
     * L'auditeur de clic : le bouton du harnais le déclenche par
     * {@link #performClick()}.
     */
    public interface OnClickListener {

        /** Le clic arrive. */
        void onClick(View view);
    }

    /**
     * L'état de base du cadre : le porteur du parent y vit (le
     * contrat du vrai cadre — la vue y accroche son état propre).
     */
    public static class BaseSavedState implements android.os.Parcelable {

        /** L'état vide du cadre. */
        public static final BaseSavedState EMPTY_STATE =
                new BaseSavedState((android.os.Parcelable) null);

        /** L'état du parent (null à la racine). */
        private final android.os.Parcelable superState;

        /**
         * Un état neuf.
         *
         * @param superState l'état du parent
         */
        public BaseSavedState(android.os.Parcelable superState) {
            this.superState = superState;
        }

        /**
         * La relecture du pareclable (le constructeur du cadre — les
         * sous-classes du vrai cadre y passent leur source).
         *
         * @param source la source
         */
        public BaseSavedState(android.os.Parcel source) {
            this.superState = null;
        }

        /** L'état du parent (l'EMPTY_STATE si aucun). */
        public final android.os.Parcelable getSuperState() {
            return superState;
        }

        @Override
        public void writeToParcel(android.os.Parcel dest, int flags) {
        }
    }

    /** Le contexte porteur. */
    private final Context context;

    private int width;
    private int height;
    private int paddingLeft;
    private int paddingTop;
    private int paddingRight;
    private int paddingBottom;
    private int visibility = VISIBLE;
    private boolean enabled = true;
    private boolean invalidated;
    private boolean invalidateBounded;
    private int dirtyLeft;
    private int dirtyTop;
    private int dirtyRight;
    private int dirtyBottom;
    private OnClickListener clickListener;
    private View parent;

    /** La translation verticale posée (le rendu de la feuille y entre). */
    private float translationY;

    /** L'horloge virtuelle des différés (millisecondes). */
    private static long clockMillis;

    /** Le compteur d'ordre d'arrivée des différés. */
    private static long sequence;

    /** Les différés en attente, par échéance puis ordre d'arrivée. */
    private static final PriorityQueue<Deferred> deferredQueue =
            new PriorityQueue<>(Comparator.comparingLong((Deferred d) -> d.time)
                    .thenComparingLong(d -> d.order));

    /**
     * L'INDEX PAR EXÉCUTABLE (la leçon du stress : une suite posée
     * à chaque frappe et retirée à la suivante ne doit JAMAIS
     * payer le balayage de la file entière — le retrait y vit en
     * O(k), k les instances vivantes de LA suite, la file ne
     * s'y balaye plus).
     */
    private static final Map<Runnable, List<Deferred>> byRunnable =
            new IdentityHashMap<>();

    /**
     * LE VERROU DES DIFFÉRÉS : les fils du serveur de démo y posent
     * des suites (la publication des diagnostics passe à
     * postInvalidate DEPUIS le fil du lecteur — le dessein du
     * moteur) pendant que le fil du harnais y draine — la file,
     * non sûre, s'y corrompait : l'élément mort y tuait le
     * comparateur. Tout passage à la file y vit sous verrou.
     */
    private static final Object deferredLock = new Object();

    /** La vue qui tient le focus. */
    private static View focusedView;

    /**
     * Un différé : son échéance, son rang d'arrivée, sa suite.
     */
    private static final class Deferred {
        private final long time;
        private final long order;
        private final Runnable runnable;

        /** La pierre tombale du retrait (le drainage la ramasse sans l'exécuter). */
        private boolean cancelled;

        private Deferred(long time, long order, Runnable runnable) {
            this.time = time;
            this.order = order;
            this.runnable = runnable;
        }
    }

    /**
     * Une vue neuve du XML (aucun attribut propre — l'éditeur s'y
     * construit pareil).
     *
     * @param context le contexte porteur
     * @param attrs   les attributs XML (sans effet ici)
     */
    public View(Context context, AttributeSet attrs) {
        this(context);
    }

    /**
     * Une vue neuve.
     *
     * @param context le contexte porteur
     */
    public View(Context context) {
        this.context = context;
    }

    /** Le contexte porteur. */
    public final Context getContext() {
        return context;
    }

    /** Les ressources du contexte. */
    public Resources getResources() {
        return context.getResources();
    }

    /**
     * Programme une suite dès que possible (à l'horloge virtuelle
     * courante).
     *
     * @param action la suite
     * @return vrai si acceptée
     */
    public boolean post(Runnable action) {
        return postDelayed(action, 0L);
    }

    /**
     * Programme une suite à échéance (à l'horloge virtuelle).
     *
     * @param action la suite
     * @param delayMillis l'échéance en millisecondes
     * @return vrai si acceptée
     */
    public boolean postDelayed(Runnable action, long delayMillis) {
        synchronized (deferredLock) {
            Deferred deferred = new Deferred(
                    clockMillis + Math.max(0L, delayMillis), sequence++, action);
            deferredQueue.add(deferred);
            byRunnable.computeIfAbsent(action, ignored -> new ArrayList<>())
                    .add(deferred);
            return true;
        }
    }

    /**
     * Programme un invalide à échéance (à l'horloge virtuelle) —
     * l'invalide différé des trames de repos.
     *
     * @param delayMillis l'échéance en millisecondes
     */
    public void postInvalidateDelayed(long delayMillis) {
        postDelayed(this::invalidate, delayMillis);
    }

    /**
     * Programme un invalide BORNÉ à échéance (à l'horloge virtuelle)
     * — le demi-cycle du clignotement du curseur n'y repeint que
     * son rectangle (la gouttière, la minimap et la sélection y
     * demeurent).
     *
     * @param delayMillis l'échéance en millisecondes
     * @param left   la borne gauche du rectangle sale
     * @param top    la borne haute
     * @param right  la borne droite
     * @param bottom la borne basse
     */
    public void postInvalidateDelayed(long delayMillis, int left, int top,
            int right, int bottom) {
        postDelayed(() -> invalidate(left, top, right, bottom), delayMillis);
    }

    /**
     * Retire les programmations d'une suite (en O(k), k ses
     * instances vivantes — l'index y sert, la file ne se balaye
     * plus : les retraits y deviennent des pierres tombales, le
     * drainage les y ramasse).
     *
     * @param action la suite à retirer
     * @return vrai si quelque chose fut retiré
     */
    public boolean removeCallbacks(Runnable action) {
        synchronized (deferredLock) {
            List<Deferred> posted = action == null
                    ? null : byRunnable.remove(action);
            if (posted == null) {
                return false;
            }
            boolean removed = false;
            for (Deferred deferred : posted) {
                if (!deferred.cancelled) {
                    deferred.cancelled = true;
                    removed = true;
                }
            }
            return removed;
        }
    }

    /** Demande un redessin : se compte, le harnais dessine lui-même. */
    public void invalidate() {
        invalidated = true;
        invalidateBounded = false;
    }

    /**
     * Demande le redessin D'UN RECTANGLE SEUL (l'invalidate borné
     * du clignotement : la vue n'y repeint que le rectangle sale —
     * le harnais y lit les bornes pour dire si le clignotement
     * invalide le curseur seul, plus la vue entière).
     *
     * @param left   la borne gauche (coordonnées de la vue)
     * @param top    la borne haute
     * @param right  la borne droite
     * @param bottom la borne basse
     */
    public void invalidate(int left, int top, int right, int bottom) {
        invalidated = true;
        invalidateBounded = true;
        dirtyLeft = left;
        dirtyTop = top;
        dirtyRight = right;
        dirtyBottom = bottom;
    }

    /** Le redessin fut-il demandé depuis la remise à zéro ? */
    public boolean harnessInvalidated() {
        return invalidated;
    }

    /** Remet le compteur de redessin demandé (et le borné avec —
     * la mesure d'un scénario part d'une page vierge). */
    public void harnessClearInvalidated() {
        invalidated = false;
        invalidateBounded = false;
    }

    /** Le dernier redessin demandé fut-il BORNÉ (un rectangle
     * seul — le clignotement du curseur) ? Faux pour un
     * redessin plein. */
    public boolean harnessInvalidateBounded() {
        return invalidateBounded;
    }

    /** Les bornes du dernier redessin borné (null si plein). */
    public int[] harnessDirtyBounds() {
        return invalidateBounded
                ? new int[] {dirtyLeft, dirtyTop, dirtyRight, dirtyBottom}
                : null;
    }

    /**
     * Demande le focus (une seule vue le tient à la fois).
     *
     * @return vrai
     */
    public boolean requestFocus() {
        focusedView = this;
        return true;
    }

    /** La vue tient-elle le focus ? */
    public boolean hasFocus() {
        return focusedView == this;
    }

    /**
     * La vue tient-elle à une fenêtre ? Le stub dit oui (la vue du
     * harnais vit à l'écran de son essai).
     */
    public boolean isAttachedToWindow() {
        return true;
    }

    /**
     * Le focus de la FENÊTRE change (le harnais n'en fait rien — le
     * vrai cycle s'y vit à l'écran ; l'éditeur y range sa carte de
     * complétion à la perte, le harnais n'observe pas la perte).
     *
     * @param hasWindowFocus le focus neuf
     */
    public void onWindowFocusChanged(boolean hasWindowFocus) {
    }

    /**
     * Annonce un changement à l'accessibilité (la source unique des
     * ouvertures de popups s'y branche — le vrai service s'en charge
     * à l'écran, le harnais n'en fait rien).
     *
     * @param text l'annonce
     */
    public void announceForAccessibility(CharSequence text) {
        // le harnais n'a pas de service d'accessibilité : l'annonce se
        // tait (le décompte vivrait à la demande)
    }

    /**
     * Déclenche l'auditeur de clic.
     *
     * @return vrai si un auditeur a couru
     */
    public boolean performClick() {
        if (clickListener != null) {
            clickListener.onClick(this);
            return true;
        }
        return false;
    }

    /**
     * Pose l'auditeur de clic.
     *
     * @param listener l'auditeur (null : aucun)
     */
    public void setOnClickListener(OnClickListener listener) {
        this.clickListener = listener;
    }

    /**
     * Pose la visibilité.
     *
     * @param visibility VISIBLE, INVISIBLE ou GONE
     */
    public void setVisibility(int visibility) {
        this.visibility = visibility;
    }

    /** La visibilité courante. */
    public int getVisibility() {
        return visibility;
    }

    /**
     * Pose l'état d'activation.
     *
     * @param enabled vrai pour activer
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** L'état d'activation. */
    public boolean isEnabled() {
        return enabled;
    }

    /** La largeur posée. */
    public int getWidth() {
        return width;
    }

    /** La hauteur posée. */
    public int getHeight() {
        return height;
    }

    /** La marge intérieure gauche. */
    public int getPaddingLeft() {
        return paddingLeft;
    }

    /** La marge intérieure haute. */
    public int getPaddingTop() {
        return paddingTop;
    }

    /** La marge intérieure droite. */
    public int getPaddingRight() {
        return paddingRight;
    }

    /** La marge intérieure basse. */
    public int getPaddingBottom() {
        return paddingBottom;
    }

    /**
     * Pose les marges intérieures.
     *
     * @param left   gauche
     * @param top    haut
     * @param right  droite
     * @param bottom bas
     */
    public void setPadding(int left, int top, int right, int bottom) {
        paddingLeft = left;
        paddingTop = top;
        paddingRight = right;
        paddingBottom = bottom;
    }

    /** Focusable : accepté, sans effet. */
    public void setFocusable(boolean focusable) {
    }

    /** Focusable au toucher : accepté, sans effet. */
    public void setFocusableInTouchMode(boolean focusableInTouchMode) {
    }

    /**
     * L'événement tactile (les vues filles traduisent).
     *
     * @param event l'événement
     * @return vrai si consommé
     */
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    /**
     * Le dessin public : appelle {@link #onDraw(Canvas)} — le harnais
     * déclenche la trame.
     *
     * @param canvas le canevas d'enregistrement
     */
    public void draw(Canvas canvas) {
        onDraw(canvas);
    }

    /**
     * Le dessin de la vue (les vues filles surchargent).
     *
     * @param canvas le canevas
     */
    protected void onDraw(Canvas canvas) {
    }

    /**
     * La taille change (les vues filles surchargent — leur géométrie
     * s'y recalcule).
     *
     * @param w la largeur neuve (px)
     * @param h la hauteur neuve (px)
     * @param oldw la largeur d'avant (px)
     * @param oldh la hauteur d'avant (px)
     */
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    }

    /**
     * La touche s'enfonce (les vues filles surchargent).
     *
     * @param keyCode le code de la touche
     * @param event   l'événement porteur
     * @return vrai quand la touche s'y consomme
     */
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return false;
    }

    /**
     * Le focus arrive ou part (les vues filles surchargent — le
     * clignotement du caret s'y arme).
     *
     * @param gainFocus   vrai quand le focus arrive
     * @param direction   la direction du déplacement
     * @param previouslyFocusedRect le rectangle de l'ancien détenteur
     */
    protected void onFocusChanged(boolean gainFocus, int direction,
            Rect previouslyFocusedRect) {
    }

    /**
     * L'invalidate s'aligne à la trame suivante (le vsync — la
     * glissade y reboucle sa physique, jamais d'invalidate brut au
     * fling).
     */
    public void postInvalidateOnAnimation() {
        invalidate();
    }

    /** L'invalidate se file (hors trame de dessin). */
    public void postInvalidate() {
        invalidate();
    }

    /** La vue porte-t-elle le focus ? */
    public boolean isFocused() {
        return hasFocus();
    }

    /**
     * L'écouteur de changement de focus (le champ de clé s'y
     * sauvegarde au départ).
     */
    public void setOnFocusChangeListener(OnFocusChangeListener listener) {
        focusListener = listener;
    }

    /** L'écouteur posé (null : aucun). */
    private OnFocusChangeListener focusListener;

    /** Le focus y change — l'écouteur s'y sert (le harnais le joue). */
    void harnessFocusChanged(boolean focused) {
        if (focusListener != null) {
            focusListener.onFocusChange(this, focused);
        }
    }

    /**
     * L'écouteur du focus (l'interface du cadre — le champ de clé
     * s'y coupe).
     */
    public interface OnFocusChangeListener {

        /**
         * Le focus de la vue change.
         *
         * @param v       la vue
         * @param hasFocus vrai quand le focus arrive
         */
        void onFocusChange(View v, boolean hasFocus);
    }

    /**
     * Les paramètres de mise en page de la vue (l'hôte XML les y
     * avait posés — le binding du harnais y pose les comportements
     * de feuille et de tiroir).
     *
     * @return les paramètres, jamais null (une instance neuve sinon)
     */
    public ViewGroup.LayoutParams getLayoutParams() {
        if (layoutParams != null) {
            return layoutParams;
        }
        return new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /**
     * Les paramètres de mise en page se posent (le binding du
     * harnais y met la feuille et le tiroir à leur place).
     *
     * @param params les paramètres posés
     */
    public void setLayoutParams(ViewGroup.LayoutParams params) {
        layoutParams = params;
    }

    /** Les paramètres posés (null : l'instance neuve par défaut). */
    private ViewGroup.LayoutParams layoutParams;

    /**
     * La trame d'animation se joue (la glissade d'inertie y reboucle
     * — la physique s'y lit, la trame suivante s'y réclame).
     */
    public void computeScroll() {
    }

    /**
     * La position écran de la vue (l'ancre du clavier flottant y
     * situe le curseur).
     *
     * @param outLocation le réceptacle [x, y], jamais null
     */
    public void getLocationOnScreen(int[] outLocation) {
        if (outLocation != null && outLocation.length >= 2) {
            outLocation[0] = 0;
            outLocation[1] = 0;
        }
    }

    /**
     * La matrice de la vue (la transformation posée — l'ancre du
     * clavier flottant la lit).
     *
     * @return la matrice (l'identité par défaut)
     */
    public android.graphics.Matrix getMatrix() {
        return new android.graphics.Matrix();
    }

    /** L'attachement à la fenêtre (les vues filles surchargent). */
    protected void onAttachedToWindow() {
    }

    /** Le détachement de la fenêtre (les vues filles surchargent). */
    protected void onDetachedFromWindow() {
    }

    /** La description d'accessibilité posée (null : aucune). */
    private CharSequence contentDescription;

    /**
     * Pose la description d'accessibilité (le lecteur d'écran y
     * lit la vue).
     *
     * @param description la description, null pour l'ôter
     */
    public void setContentDescription(CharSequence description) {
        contentDescription = description;
    }

    /** La description d'accessibilité posée (null : aucune). */
    public CharSequence getContentDescription() {
        return contentDescription;
    }

    /**
     * La sauvegarde d'état (les vues filles surchargent, le
     * harnais y exerce la sauvegarde-restauration).
     *
     * @return l'état sauvé, jamais null
     */
    protected android.os.Parcelable onSaveInstanceState() {
        return null;
    }

    /**
     * La restauration d'état (les vues filles surchargent).
     *
     * @param state l'état sauvé, null à la création pure
     */
    protected void onRestoreInstanceState(android.os.Parcelable state) {
    }

    /**
     * La connexion de saisie (les vues éditables surchargent).
     *
     * @param outAttrs les attributs à remplir
     * @return la connexion, ou null
     */
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        return null;
    }

    /** La vue est-elle un éditeur de texte ? */
    /**
     * Le nœud d'accessibilité (le service qui parle y lit la vue —
     * la forme du vrai cadre, le remplissage vit à la vue).
     */
    public android.view.accessibility.AccessibilityNodeInfo createAccessibilityNodeInfo() {
        android.view.accessibility.AccessibilityNodeInfo node =
                new android.view.accessibility.AccessibilityNodeInfo();
        onInitializeAccessibilityNodeInfo(node);
        return node;
    }

    /** Le remplissage du nœud (la vue y écrit sa description). */
    /** Le fournisseur de nœuds virtuels (les rangées — le vrai cadre y vit, la nullité suffit). */
    public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return null;
    }

    public void onInitializeAccessibilityNodeInfo(
            android.view.accessibility.AccessibilityNodeInfo node) {
    }

    /**
     * La dispatch de remplissage d'événement (la vue y écrit ses
     * textes — le vrai cadre l'appelle avant l'envoi).
     */
    public boolean dispatchPopulateAccessibilityEvent(
            android.view.accessibility.AccessibilityEvent event) {
        return false;
    }

    public boolean onCheckIsTextEditor() {
        return false;
    }

    /**
     * Attache la vue à la fenêtre (le harnais le fait après la pose
     * du contenu).
     */
    public void harnessAttach() {
        onAttachedToWindow();
    }

    /**
     * Pose la géométrie (aucune mesure réelle : le harnais dimensionne
     * la vue qu'il éprouve).
     *
     * @param newWidth  largeur en pixels
     * @param newHeight hauteur en pixels
     */
    public void harnessLayout(int newWidth, int newHeight) {
        width = newWidth;
        height = newHeight;
    }

    /** Le parent direct (null à la racine) — le harnais y remonte. */
    public View harnessParent() {
        return parent;
    }

    /** Pose le parent direct (à l'ajout ou au retrait d'un groupe). */
    public void harnessSetParent(View parent) {
        this.parent = parent;
    }

    /**
     * Demande une nouvelle mesure et disposition de l'arbre (accepté,
     * sans effet : le harnais dimensionne la vue qu'il éprouve).
     */
    public void requestLayout() {
    }

    /**
     * Pose le drapeau « ne dessine pas » des groupes sans arrière-plan
     * (accepté, sans effet : le harnais déclenche le dessin lui-même).
     *
     * @param willNotDraw vrai pour marquer la vue sans dessin propre
     */
    public void setWillNotDraw(boolean willNotDraw) {
    }

    /**
     * Pose la translation verticale de la vue (accepté, rangé sans
     * effet : le harnais ne rend pas la géométrie).
     *
     * @param translationY la translation en pixels
     */
    public void setTranslationY(float translationY) {
        this.translationY = translationY;
    }

    /** La translation verticale posée. */
    public float getTranslationY() {
        return translationY;
    }

    /**
     * La mesure de la vue (accepté, sans effet : les dimensions mesurées
     * restent nulles — le harnais dimensionne la vue qu'il éprouve).
     *
     * @param widthMeasureSpec  la contrainte de largeur
     * @param heightMeasureSpec la contrainte de hauteur
     */
    public void measure(int widthMeasureSpec, int heightMeasureSpec) {
    }

    /**
     * La mesure propre de la vue (accepté, sans effet : les
     * conteneurs de l'écran la surchargent pour le cadre réel — le
     * harnais n'y mesure jamais).
     *
     * @param widthMeasureSpec  la contrainte de largeur
     * @param heightMeasureSpec la contrainte de hauteur
     */
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    }

    /**
     * Pose les dimensions mesurées (accepté, sans effet).
     *
     * @param measuredWidth  la largeur mesurée
     * @param measuredHeight la hauteur mesurée
     */
    protected final void setMeasuredDimension(int measuredWidth, int measuredHeight) {
    }

    /** La largeur mesurée (nulle au harnais : la mesure n'y court pas). */
    public final int getMeasuredWidth() {
        return 0;
    }

    /** La hauteur mesurée (nulle au harnais : la mesure n'y court pas). */
    public final int getMeasuredHeight() {
        return 0;
    }

    /**
     * La disposition de la vue : la géométrie s'y pose (taille comprise),
     * sans parent ni enfants réels.
     *
     * @param left   bord gauche
     * @param top    bord haut
     * @param right  bord droit
     * @param bottom bord bas
     */
    public void layout(int left, int top, int right, int bottom) {
        width = right - left;
        height = bottom - top;
    }

    /**
     * Les contraintes de mesure du cadre : un mode et une taille codés
     * dans un entier (les modes du cadre y vivent pour la compilation
     * des conteneurs ; le harnais n'en fabrique jamais).
     */
    public static final class MeasureSpec {

        /** Le parent impose la taille exacte. */
        public static final int EXACTLY = 1 << 30;

        /** La taille est un plafond. */
        public static final int AT_MOST = 2 << 30;

        /** Aucune contrainte. */
        public static final int UNSPECIFIED = 0;

        private MeasureSpec() {
        }

        /**
         * Fabrique une contrainte.
         *
         * @param size la taille
         * @param mode le mode
         * @return la contrainte codée
         */
        public static int makeMeasureSpec(int size, int mode) {
            return mode | (size & ~(-1 << 30));
        }

        /**
         * La taille de la contrainte.
         *
         * @param measureSpec la contrainte codée
         * @return la taille
         */
        public static int getSize(int measureSpec) {
            return measureSpec & (~(-1 << 30));
        }

        /**
         * Le mode de la contrainte.
         *
         * @param measureSpec la contrainte codée
         * @return le mode
         */
        public static int getMode(int measureSpec) {
            return measureSpec & (-1 << 30);
        }
    }

    /** L'horloge virtuelle courante (millisecondes). */
    public static long harnessClockMillis() {
        return clockMillis;
    }

    /**
     * Draine les différés dus dans l'horizon : l'horloge virtuelle
     * avance à chaque échéance, les suites repostées s'exécutent dans
     * le même drainage si leur échéance tombe dans l'horizon — les
     * pierres tombales des retraits s'y ramassent sans s'exécuter.
     *
     * @param horizonMillis la largeur de l'horizon en millisecondes
     */
    public static void harnessDrain(long horizonMillis) {
        // La file se touche SOUS VERROU (les fils du serveur y posent
        // des suites en plein drainage — la course tuait la file :
        // l'élément mort au comparateur) ; les suites s'exécutent
        // HORS verrou (une suite peut servir le serveur de démo en
        // attente synchrone — son fil y poste, le verrou tenu y
        // mortel ; la suite qui re-poste repasse par le verrou)
        long horizon = clockMillis + Math.max(0L, horizonMillis);
        while (true) {
            Deferred next;
            synchronized (deferredLock) {
                if (deferredQueue.isEmpty()
                        || deferredQueue.peek().time > horizon) {
                    return;
                }
                next = deferredQueue.remove();
                clockMillis = Math.max(clockMillis, next.time);
            }
            if (!next.cancelled) {
                next.runnable.run();
            }
        }
    }
}
