package jo.pigma.editor.gutter;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import jo.pigma.editor.popups.PopupStyle;

/**
 * La gouttière (le paquet du même nom, l'arborescence du prompt) : le
 * numéro de chaque ligne visible, aligné à droite juste avant la zone
 * du marqueur de pli — et la colonne des MARQUEURS à gauche des
 * numéros : le rond rouge de l'erreur, le triangle ambre de
 * l'avertissement, l'ampoule jaune des actions rapides de la ligne du
 * curseur. Les pinceaux y vivent (tailles, couleurs du style posé par
 * l'hôte) ; la vue ne fournit que la géométrie à la trame — la
 * baseline de la ligne, les bords du champ des numéros et de la
 * colonne des marqueurs.
 *
 * <p>La gouttière porte son ÉCRAN à elle : le fond translucide du
 * thème (l'alpha porte la translucence — le texte s'y lit dessous)
 * et le filet de bord qui la sépare du corps — RIEN DE PLUS (le
 * retour du terrain : l'ombre d'élévation au bord droit mangeait la
 * colonne des plis). Le panneau se peint AVANT les numéros, à la
 * trame, sur toute la hauteur de la fenêtre visible.</p>
 *
 * <p>Au-delà de quatre chiffres le numéro se tronque honnêtement (les
 * trois derniers, précédés d'une ellipse) : la gouttière ne s'élargit
 * pas avec le document, la mise en page ne reflow pas au millième
 * numéro.</p>
 *
 * <p>Le corps des numéros SUIT LE ZOOM : le pincement qui agrandit le
 * texte y agrandit la gouttière pareillement (le facteur du corps
 * courant sur le corps de repos — la gouttière reste à l'échelle de
 * la lecture, pas de l'écran).</p>
 */
public final class Gutter {

    private static final int MAX_DIGITS = 4;

    /** Le code du marqueur d'erreur (le cercle barré, rouge au trait). */
    public static final int MARKER_ERROR = 1;

    /** Le code du marqueur d'avertissement (le triangle, ambre au trait). */
    public static final int MARKER_WARNING = 2;

    /** Le code du marqueur d'ampoule (les actions rapides de la ligne). */
    public static final int MARKER_LIGHTBULB = 3;

    /** Le code du marqueur de point d'arrêt (le rond plein de la ligne). */
    public static final int MARKER_BREAKPOINT = 4;

    /**
     * Le code du marqueur d'INFORMATION (le « i » au trait, à
     * l'accent) — la ligne qui ne porte qu'un renseignement, la
     * gouttière ne l'effraie plus d'un triangle.
     */
    public static final int MARKER_INFO = 6;

    /**
     * Le code du marqueur d'EXÉCUTION DU TEST (la leçon de la
     * référence : sa gouttière y pose la flèche de lecture à la
     * ligne du test — le triangle pointé, le vert de l'exécution).
     */
    public static final int MARKER_RUN = 7;

    /**
     * Le code du marqueur d'APERÇU (la leçon de la référence : son
     * ComposePreviewManager y pose une icône au gutter de chaque
     * fonction @Preview — le carré arrondi à la petite fente, la
     * teinte accent de Compose).
     */
    public static final int MARKER_PREVIEW = 5;

    /** Le code de la barre de changement AJOUTÉE (le vert, l'interstice). */
    public static final int CHANGE_ADDED = 20;

    /** Le code de la barre de changement MODIFIÉE (l'ambre, l'interstice). */
    public static final int CHANGE_MODIFIED = 21;

    /** Le code du CHEVRON DE SUPPRESSION (le rouge, à la frontière). */
    public static final int CHANGE_DELETED = 22;

    /** Le pli REPLIÉ : le carré au plus (la référence le dessine ainsi). */
    public static final int FOLD_COLLAPSED = 10;

    /** Le pli OUVERT, borne HAUTE : le chevron pointé vers le bas. */
    public static final int FOLD_EXPANDED_TOP = 11;

    /** Le pli OUVERT, borne BASSE : le chevron pointé vers le haut. */
    public static final int FOLD_EXPANDED_BOTTOM = 12;

    /** Le côté d'un chevron de pli (dp) — la référence : min(4, lineHeight/2-2)*2. */
    private static final int FOLD_SIDE_DP = 12;

    /** Le filet vertical du pli ouvert (la ligne pointillée entre les chevrons). */
    private final Paint foldLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'encre des chevrons de pli (le gris discret de la référence). */
    private final Paint foldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le fond des chevrons (le panneau les perfore — la référence remplit son polygone). */
    private final Paint foldFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le côté d'un marqueur (dp). */
    private static final int MARKER_SIDE_DP = 18;

    /** Le corps de repos des numéros (dp) — 15 : la référence les pose plus lisibles. */
    private static final float NUMBER_SIZE_DP = 15.0f;

    /** L'alpha du panneau de la gouttière (45 pour cent — discret). */
    private static final float PANEL_ALPHA = 0.45f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint markerGlyph = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** La barre de changement ajoutée (le vert de l'interstice). */
    private final Paint addedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** La barre de changement modifiée (l'ambre de l'interstice). */
    private final Paint modifiedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le chevron de suppression (le rouge de la frontière). */
    private final Paint deletedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le panneau : le fond translucide de la gouttière. */
    private final Paint panelPaint = new Paint();

    /** Le filet du bord droit du panneau. */
    private final Paint panelBorder = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le rectangle du panneau, réutilisé à la trame (aucune allocation). */
    private final RectF panelRect = new RectF();

    /** Le style des popups porte les teintes des marqueurs. */
    private PopupStyle style = PopupStyle.defaults();

    /** Les glyphes de sévérité au trait (la référence : rouge, ambre,
     * accent — l'erreur et l'avertissement de la gouttière). */
    private final jo.pigma.editor.popups.SeverityIcon severityIcon =
            new jo.pigma.editor.popups.SeverityIcon();

    private float density = 1.0f;

    /** Le facteur de zoom courant (1 : le corps de repos). */
    private float zoom = 1.0f;

    // ── LE CACHE DES NUMÉROS (chantier 161) : le numéro d'une ligne
    // se fabrique et se mesure à CHAQUE trame (Integer.toString +
    // measureText par ligne visible — le défilement y paie un
    // formatage par ligne par trame) : le texte et sa largeur vivent
    // CACHÉS PAR LIGNE — le numéro ne dépend QUE de l'indice, la
    // largeur du pinceau (le zoom le meurt).
    private String[] numberCache = new String[0];
    private float[] numberWidthCache = new float[0];

    /**
     * Une gouttière neuve, son pinceau propre.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public Gutter(float density) {
        this.density = density;
        paint.setTextSize(12.0f * density);
        paint.setColor(0xFF8A8A8E);
        markerGlyph.setStyle(Paint.Style.STROKE);
        markerGlyph.setStrokeWidth(1.6f * density);
        markerGlyph.setColor(0xFFFFFFFF);
        panelPaint.setStyle(Paint.Style.FILL);
        panelBorder.setStyle(Paint.Style.STROKE);
        panelBorder.setStrokeWidth(1.0f * density);
        panelBorder.setColor(0x14000000);
        foldPaint.setStyle(Paint.Style.STROKE);
        foldPaint.setStrokeWidth(1.4f * density);
        foldPaint.setColor(0xFF9E9E9E);
        foldFillPaint.setStyle(Paint.Style.FILL);
        foldLinePaint.setStyle(Paint.Style.STROKE);
        foldLinePaint.setStrokeWidth(1.0f * density);
        foldLinePaint.setColor(0x509E9E9E);
        foldLinePaint.setPathEffect(new DashPathEffect(
                new float[] { 2.5f * density, 3.0f * density }, 0.0f));
        // les barres de changement : les teintes claires par défaut (le
        // thème les reprend à sa luminance)
        setChangeColors(0xFF34D058, 0xFFFFC44D, 0xFFFF6B63);
        applyStyle();
    }

    /**
     * Les couleurs des barres de changement : le vert de l'ajouté,
     * l'ambre du modifié, le rouge du supprimé — la teinte suit la
     * luminance du thème (la vue les y pose).
     *
     * @param added    la barre de l'ajouté
     * @param modified la barre du modifié
     * @param deleted  le chevron de la suppression
     */
    public void setChangeColors(int added, int modified, int deleted) {
        addedPaint.setColor(added);
        modifiedPaint.setColor(modified);
        deletedPaint.setColor(deleted);
    }

    /**
     * Dessine un CHEVRON DE PLI à la référence (EditorGutterComponentImpl
     * y dessine drawSquareWithPlus et drawDirectedBox) : le pli REPLIÉ
     * est un carré barré d'un plus, le pli OUVERT porte DEUX chevrons
     * — haut à la ligne d'ouverture, bas à la ligne de fermeture —
     * joints par un filet vertical pointillé.
     *
     * @param canvas le canevas de la trame
     * @param kind   FOLD_COLLAPSED, FOLD_EXPANDED_TOP ou FOLD_EXPANDED_BOTTOM
     * @param cx     l'abscisse du centre de la colonne des plis (px)
     * @param cy     l'ordonnée du CENTRE de la ligne (px)
     */
    public void drawFoldAnchor(Canvas canvas, int kind, float cx, float cy) {
        float side = dp(FOLD_SIDE_DP);
        float half = side / 2.0f;
        if (kind == FOLD_COLLAPSED) {
            // le carré au PLUS (drawSquareWithPlus de la référence) :
            // un carré au filet, la barre horizontale du moins, la
            // barre verticale du plus
            float top = cy - half;
            foldFillPaint.setColor(0x00000000);
            canvas.drawRect(cx - half, top, cx + half, top + side, foldFillPaint);
            canvas.drawRect(cx - half, top, cx + half, top + side, foldPaint);
            canvas.drawLine(cx - half + dp(2), cy, cx + half - dp(2), cy, foldPaint);
            canvas.drawLine(cx, cy - half + dp(2), cx, cy + half - dp(2), foldPaint);
        } else if (kind == FOLD_EXPANDED_TOP) {
            // le chevron pointé vers le bas (drawDirectedBox) : la
            // flèche coiffée d'un moins — la référence y voit « le
            // haut du pli ouvert »
            float top = cy - half;
            drawDirectedBox(canvas, cx, top, side, side, side - dp(2));
        } else if (kind == FOLD_EXPANDED_BOTTOM) {
            // le chevron pointé vers le haut, à la ligne de fermeture
            float bottom = cy + half;
            drawDirectedBox(canvas, cx, bottom, side, -side, -side + dp(2));
        }
    }

    /**
     * Le polygone du chevron de la référence (drawDirectedBox) : un
     * trapèze pointé, rempli du fond, au filet — le moins y barre la
     * base.
     */
    private void drawDirectedBox(Canvas canvas, float cx, float y,
            float width, float height, float baseHeight) {
        float half = width / 2.0f;
        Path box = new Path();
        box.moveTo(cx - half, y);
        box.lineTo(cx + half, y);
        box.lineTo(cx + half, y + baseHeight);
        box.lineTo(cx, y + height);
        box.lineTo(cx - half, y + baseHeight);
        box.close();
        foldFillPaint.setColor(0x00000000);
        canvas.drawPath(box, foldFillPaint);
        canvas.drawPath(box, foldPaint);
        // le MOINS à mi-base (la référence y barre la base du chevron)
        float minusY = y + baseHeight / 2.0f + (height - baseHeight) / 4.0f;
        canvas.drawLine(cx - half + dp(2), minusY, cx + half - dp(2), minusY,
                foldPaint);
    }

    /**
     * Le FILET VERTICAL du pli ouvert (paintFoldingLines de la
     * référence) : la ligne pointillée qui joint le chevron haut au
     * chevron bas, à la colonne des plis.
     *
     * @param canvas le canevas de la trame
     * @param cx     l'abscisse de la colonne des plis (px)
     * @param fromY  l'ordonnée du bas du chevron haut (px)
     * @param toY    l'ordonnée du haut du chevron bas (px)
     */
    public void drawFoldLine(Canvas canvas, float cx, float fromY, float toY) {
        if (toY > fromY) {
            canvas.drawLine(cx, fromY, cx, toY, foldLinePaint);
        }
    }

    /**
     * La colonne des plis demande sa largeur (le chevron y respire) :
     * la référence y met le chevron plus deux pixels.
     *
     * @return la largeur de la colonne des plis (px)
     */
    public float foldColumnWidth() {
        return dp(FOLD_SIDE_DP) + dp(2);
    }

    /**
     * La couleur des numéros — le thème l'appelle (le fond décide :
     * gris discret sur clair, gris clair sur sombre).
     *
     * @param color la couleur du texte des numéros
     */
    public void setTextColor(int color) {
        paint.setColor(color);
    }

    /**
     * Le zoom du corps de l'éditeur : le corps des numéros le suit
     * (le pincement agrandit le texte, la gouttière y reste à
     * l'échelle de la lecture — facteur 1 au corps de repos).
     *
     * @param factor le facteur de zoom (le corps courant sur le
     *               corps de repos, jamais négatif)
     */
    public void setTextZoom(float factor) {
        zoom = Math.max(0.5f, factor);
        paint.setTextSize(NUMBER_SIZE_DP * density * zoom);
        // LE CACHE DES NUMÉROS MEURT AU ZOOM (chantier 161) : la
        // largeur du pinceau a changé — les mesures se reprennent
        numberWidthCache = new float[numberWidthCache.length];
    }

    /**
     * Le facteur de zoom courant de la gouttière (le harnais le lit).
     *
     * @return le facteur (1 : le corps de repos)
     */
    public float textZoom() {
        return zoom;
    }

    /**
     * La teinte du panneau de la gouttière : le fond du thème y
     * devient translucide (l'alpha porte la translucence — le texte
     * se lit dessous, la gouttière flotte au-dessus du corps).
     *
     * @param background le fond du thème courant (ARGB opaque)
     */
    public void setPanelColor(int background) {
        panelPaint.setColor((background & 0x00FFFFFF)
                | ((int) (PANEL_ALPHA * 255.0f) << 24));
    }

    /**
     * Le style de l'hôte : les teintes des marqueurs y vivent (erreur,
     * avertissement, ampoule) — la gouttière s'y reconfigure.
     *
     * @param fresh le style posé, null pour celui par défaut
     */
    public void setStyle(PopupStyle fresh) {
        style = fresh == null ? PopupStyle.defaults() : fresh;
        applyStyle();
    }

    /** Reconfigure les pinceaux des marqueurs au style courant. */
    private void applyStyle() {
        markerPaint.setStyle(Paint.Style.FILL);
        markerGlyph.setColor(0xFFFFFFFF);
        severityIcon.setStyle(style);
    }

    /**
     * Dessine le panneau de la gouttière : le fond translucide et le
     * filet du bord droit — RIEN DE PLUS (le retour du terrain :
     * l'ombre d'élévation qui naissait au bord recouvrait les icônes
     * de pli, la gouttière n'a plus d'élévation).
     *
     * @param canvas le canevas de la trame
     * @param top    le bord haut de la fenêtre (px écran)
     * @param bottom le bord bas de la fenêtre (px écran)
     * @param right  le bord droit du panneau (px écran)
     */
    public void drawPanel(Canvas canvas, float top, float bottom,
            float right) {
        float left = 0.0f;
        panelRect.set(left, top, right, bottom);
        canvas.drawRect(panelRect, panelPaint);
        // le filet du bord : la ligne qui sépare la gouttière du corps
        canvas.drawLine(right, top, right, bottom, panelBorder);
    }

    /**
     * Dessine le numéro d'une ligne visible.
     *
     * @param canvas    le canevas de la trame
     * @param line      l'indice de la ligne (numérotée from zero)
     * @param baseline  la baseline du texte de la ligne (px écran)
     * @param rightEdge le bord droit du champ des numéros (px)
     */
    public void drawNumber(Canvas canvas, int line, float baseline,
            float rightEdge) {
        // LE CACHE (chantier 161) : le numéro ne dépend QUE de
        // l'indice, sa largeur du pinceau — la fabrication
        // (Integer.toString) et la mesure (measureText) se paient
        // UNE fois par ligne, plus jamais par trame de défilement
        if (line >= numberCache.length) {
            int grown = Math.max(line + 1, numberCache.length * 2);
            numberCache = java.util.Arrays.copyOf(numberCache, grown);
            numberWidthCache = java.util.Arrays.copyOf(
                    numberWidthCache, grown);
        }
        String number = numberCache[line];
        if (number == null) {
            number = Integer.toString(line + 1);
            if (number.length() > MAX_DIGITS) {
                number = "…" + number.substring(number.length() - 3);
            }
            numberCache[line] = number;
        }
        float width = numberWidthCache[line];
        if (width == 0.0f) {
            width = paint.measureText(number);
            numberWidthCache[line] = width;
        }
        canvas.drawText(number, rightEdge - width, baseline, paint);
    }

    /**
     * Dessine le marqueur d'une ligne visible : l'icône de sévérité
     * AU TRAIT de la référence (le cercle barré rouge de l'erreur,
     * le triangle ambre de l'avertissement, le « i » d'accent de
     * l'information), l'ampoule jaune des actions rapides — centré
     * sur la colonne des marqueurs, à la hauteur de la ligne.
     *
     * @param canvas le canevas de la trame
     * @param kind   le code du marqueur (MARKER_)
     * @param cx     l'abscisse du centre de la colonne (px écran)
     * @param cy     l'ordonnée du centre de la ligne (px écran)
     */
    public void drawMarker(Canvas canvas, int kind, float cx, float cy) {
        if (kind == MARKER_ERROR) {
            severityIcon.draw(canvas,
                    jo.pigma.editor.popups.SeverityIcon.SEVERITY_ERROR,
                    cx, cy, dp(MARKER_SIDE_DP));
        } else if (kind == MARKER_WARNING) {
            severityIcon.draw(canvas,
                    jo.pigma.editor.popups.SeverityIcon.SEVERITY_WARNING,
                    cx, cy, dp(MARKER_SIDE_DP));
        } else if (kind == MARKER_INFO) {
            severityIcon.draw(canvas,
                    jo.pigma.editor.popups.SeverityIcon.SEVERITY_INFO,
                    cx, cy, dp(MARKER_SIDE_DP));
        } else if (kind == MARKER_LIGHTBULB) {
            drawLightbulbMarker(canvas, cx, cy);
        } else if (kind == MARKER_BREAKPOINT) {
            // le point d'arrêt : le rond plein à l'accent (le style
            // du débogueur — l'hôte y connectera le sien)
            markerPaint.setColor(style.accentArgb());
            canvas.drawCircle(cx, cy, dp(MARKER_SIDE_DP) / 2.0f, markerPaint);
        } else if (kind == MARKER_RUN) {
            // L'EXÉCUTION DU TEST (la leçon de la référence : sa
            // gouttière y pose la flèche de lecture à la ligne du
            // test) : le triangle pointé, le vert de l'ajouté (un
            // seul vert sémantique à la gouttière — la teinte suit
            // les barres de changement)
            float half = dp(MARKER_SIDE_DP) * 0.42f;
            Path play = new Path();
            play.moveTo(cx - half * 0.7f, cy - half);
            play.lineTo(cx - half * 0.7f, cy + half);
            play.lineTo(cx + half, cy);
            play.close();
            canvas.drawPath(play, addedPaint);
        } else if (kind == MARKER_PREVIEW) {
            // L'APERÇU COMPOSE à la référence : le petit ÉCRAN (le
            // carré arrondi, la fente en bas — l'icône de son
            // gestionnaire d'aperçu), la teinte accent
            float side = dp(MARKER_SIDE_DP);
            float half = side / 2.0f;
            markerPaint.setColor(style.accentArgb());
            markerPaint.setStyle(Paint.Style.STROKE);
            markerPaint.setStrokeWidth(1.6f * density);
            canvas.drawRoundRect(cx - half * 0.9f, cy - half * 0.75f,
                    cx + half * 0.9f, cy + half * 0.6f,
                    dp(2), dp(2), markerPaint);
            // le pied de l'écran (la petite barre en bas — le pied
            // du panneau d'aperçu)
            canvas.drawRect(cx - half * 0.35f, cy + half * 0.85f,
                    cx + half * 0.35f, cy + half * 1.05f, markerPaint);
            markerPaint.setStyle(Paint.Style.FILL);
            // l'éclair discret au centre (l'aperçu qui SE CONSTRUIT —
            // la teinte pleine du Compose)
            markerPaint.setColor(style.accentArgb());
            android.graphics.Path bolt = new android.graphics.Path();
            bolt.moveTo(cx + half * 0.1f, cy - half * 0.55f);
            bolt.lineTo(cx - half * 0.25f, cy + half * 0.05f);
            bolt.lineTo(cx, cy + half * 0.05f);
            bolt.lineTo(cx - half * 0.1f, cy + half * 0.55f);
            bolt.lineTo(cx + half * 0.25f, cy - half * 0.05f);
            bolt.lineTo(cx, cy - half * 0.05f);
            bolt.close();
            canvas.drawPath(bolt, markerPaint);
        }
    }

    /**
     * L'ampoule jaune : le corps de l'ampoule (un cercle coiffé d'un
     * petit entonnoir) à la teinte du style, posée à la hauteur de
     * la ligne — le doigt dessus ouvre les actions rapides.
     */
    private void drawLightbulbMarker(Canvas canvas, float cx, float cy) {
        markerPaint.setColor(style.lightbulbArgb());
        float side = dp(MARKER_SIDE_DP);
        float radius = side * 0.42f;
        // le corps de l'ampoule
        canvas.drawCircle(cx, cy - side * 0.08f, radius, markerPaint);
        // le culot : un petit trapèze dessous
        Path base = new Path();
        base.moveTo(cx - side * 0.18f, cy + side * 0.24f);
        base.lineTo(cx + side * 0.18f, cy + side * 0.24f);
        base.lineTo(cx + side * 0.12f, cy + side * 0.5f);
        base.lineTo(cx - side * 0.12f, cy + side * 0.5f);
        base.close();
        canvas.drawPath(base, markerPaint);
        // deux traits de filament pour dire l'ampoule allumée
        markerGlyph.setColor(0xFFFFFFFF);
        canvas.drawLine(cx - side * 0.1f, cy + side * 0.28f,
                cx + side * 0.1f, cy + side * 0.28f, markerGlyph);
        canvas.drawLine(cx - side * 0.07f, cy + side * 0.38f,
                cx + side * 0.07f, cy + side * 0.38f, markerGlyph);
    }

    /** Le triangle du chevron de suppression, réutilisé à la trame. */
    private final Path wedgePath = new Path();

    /**
     * Dessine LA BARRE D'UN CHANGEMENT dans l'interstice qui lui est
     * réservé : la barre pleine de l'ajouté et du modifié (deux
     * points et demi de large, de la première à la dernière ligne
     * visible de l'étirement — la hauteur suit la mise en page, les
     * plis y compactent), le chevron rouge de la suppression à la
     * FRONTIÈRE (le triangle pointé, là où vivaient les lignes
     * parties — la zone donnée y mesure sa hauteur).
     *
     * @param canvas le canevas de la trame
     * @param kind   CHANGE_ADDED, CHANGE_MODIFIED ou CHANGE_DELETED
     * @param cx     l'abscisse du centre de l'interstice (px écran)
     * @param top    le bord haut (px écran)
     * @param bottom le bord bas (px écran)
     */
    public void drawChangeStripe(Canvas canvas, int kind, float cx,
            float top, float bottom) {
        if (kind == CHANGE_ADDED || kind == CHANGE_MODIFIED) {
            float half = 1.25f * density;
            canvas.drawRect(cx - half, top, cx + half,
                    Math.max(bottom, top + density),
                    kind == CHANGE_ADDED ? addedPaint : modifiedPaint);
            return;
        }
        if (kind == CHANGE_DELETED) {
            float halfWidth = 3.0f * density;
            float mid = (top + bottom) / 2.0f;
            wedgePath.reset();
            wedgePath.moveTo(cx - halfWidth, top);
            wedgePath.lineTo(cx + halfWidth, mid);
            wedgePath.lineTo(cx - halfWidth, bottom);
            wedgePath.close();
            canvas.drawPath(wedgePath, deletedPaint);
        }
    }

    private float dp(int value) {
        return value * density;
    }
}
