package jo.pigma.editor.gutter;

/**
 * La géométrie délimitée des colonnes de la gouttière : chaque zone y
 * porte son NOM et ses bornes, chacune chez elle — la colonne des
 * icônes à gauche, le champ des numéros, l'interstice réservé à la
 * barre de changement, la bande des plis au bord du panneau. Les
 * colonnes voisines ne se touchent jamais : au moins deux points de
 * gouttière respirent entre deux zones (le défaut du terrain : un
 * numéro à quatre chiffres recouvrait la moitié des icônes, l'icône
 * d'aperçu vivait DANS le champ des numéros).
 *
 * <p>La source unique de vérité : la vue y lit son padding (la
 * largeur totale de la gouttière), la colonne de chaque dessin et la
 * zone de chaque geste — plus aucun nombre égaré dans le code de la
 * trame. Les valeurs vivent en points de densité (dp) et se rendent
 * en pixels au berceau.</p>
 *
 * <p>Avec numéros (80 dp au total) : les icônes occupent [3, 21],
 * le champ des numéros [23, 50] (son budget de quatre glyphes), la
 * barre de changement son interstice [52, 56], les plis [58, 70] — le
 * centre des plis reste à 16 dp du filet. Sans numéros (52 dp), le
 * champ part et rend sa place : les icônes gardent leur colonne au
 * pixel, l'interstice de la barre vit à [23, 27], les plis
 * suivent le filet à 16 dp de lui.</p>
 */
public final class GutterColumns {

    /** La largeur totale AVEC numéros (dp) — le padding gauche de la vue. */
    public static final int WIDTH_WITH_NUMBERS = 80;

    /** La largeur totale SANS numéros (dp) — le champ parti rend sa place. */
    public static final int WIDTH_WITHOUT_NUMBERS = 52;

    /** Le centre de la colonne des icônes (dp) — la même colonne dans les deux mises en page. */
    public static final int ICONS_CENTER = 12;

    /** Le côté d'une icône de la colonne (dp). */
    public static final int ICONS_SIDE = 18;

    /** Le bord droit du champ des numéros (dp) — les numéros s'y alignent à droite. */
    public static final int NUMBERS_RIGHT = 50;

    /**
     * Le budget du champ des numéros (dp) : quatre glyphes au corps
     * de repos (trois chiffres et l'ellipse au-delà de quatre) — un
     * numéro au-delà se tronque honnêtement, le champ ne s'élargit
     * jamais avec le document.
     */
    public static final int NUMBERS_FIELD = 27;

    /** La largeur de l'interstice de la barre de changement (dp) — la barre y vit seule. */
    public static final int STRIPE_GAP = 4;

    /** Le côté d'un chevron de pli (dp). */
    public static final int FOLD_SIDE = 12;

    /** L'écart du centre des plis au filet (dp) — l'ancre au bord du panneau. */
    public static final int FOLD_INSET = 16;

    /**
     * La gouttière délimitée, au berceau de la densité de l'écran.
     *
     * @param density la densité (le dp en pixels)
     */
    public GutterColumns(float density) {
        this.density = density;
    }

    private final float density;

    /** La largeur totale de la gouttière (px). */
    public float width(boolean lineNumbers) {
        return dp(lineNumbers ? WIDTH_WITH_NUMBERS : WIDTH_WITHOUT_NUMBERS);
    }

    /** Le centre de la colonne des icônes (px) — immuable entre les deux mises en page. */
    public float iconsCenter() {
        return dp(ICONS_CENTER);
    }

    /** Le côté d'une icône (px). */
    public float iconsSide() {
        return dp(ICONS_SIDE);
    }

    /** Le bord droit du champ des numéros (px) — les numéros s'y alignent à droite. */
    public float numbersRight() {
        return dp(NUMBERS_RIGHT);
    }

    /** Le bord gauche du champ des numéros (px) — son budget de quatre glyphes. */
    public float numbersFieldLeft() {
        return dp(NUMBERS_RIGHT - NUMBERS_FIELD);
    }

    /** Le centre de l'interstice de la barre de changement (px). */
    public float stripeCenter(boolean lineNumbers) {
        return lineNumbers
                ? dp(NUMBERS_RIGHT + 2.0f + STRIPE_GAP / 2.0f)
                : dp(ICONS_CENTER + ICONS_SIDE / 2.0f + 2.0f + STRIPE_GAP / 2.0f);
    }

    /** Le bord droit de l'interstice de la barre (px) — la zone des plis commence après lui. */
    public float stripeRight(boolean lineNumbers) {
        return lineNumbers
                ? dp(NUMBERS_RIGHT + 2.0f + STRIPE_GAP)
                : dp(ICONS_CENTER + ICONS_SIDE / 2.0f + 2.0f + STRIPE_GAP);
    }

    /**
     * Le bord gauche de la zone TACTILE de la barre de changement
     * (px) : le doigt vise large — la zone mord de deux dp sur le
     * champ des numéros (le double-tap du point d'arrêt garde le reste).
     */
    public float stripeTouchLeft(boolean lineNumbers) {
        return lineNumbers ? dp(NUMBERS_RIGHT - 2.0f) : markersZoneRight();
    }

    /** Le bord droit de la zone tactile de la barre (px) — le chevron de pli commence après. */
    public float stripeTouchRight(boolean lineNumbers) {
        return foldCenter(lineNumbers) - dp(FOLD_SIDE / 2.0f);
    }

    /** Le centre de la colonne des plis (px) — l'ancre à 16 dp du filet. */
    public float foldCenter(boolean lineNumbers) {
        return width(lineNumbers) - dp(FOLD_INSET);
    }

    /** Le côté d'un chevron de pli (px). */
    public float foldSide() {
        return dp(FOLD_SIDE);
    }

    /**
     * La borne droite de la zone TACTILE de la colonne des icônes
     * (px) : le doigt y vise large, la zone s'étend jusqu'au bord de
     * la colonne suivante (le champ des numéros, l'interstice sans
     * numéros).
     */
    public float markersZoneRight() {
        return numbersFieldLeft();
    }

    private float dp(float value) {
        return value * density;
    }
}
