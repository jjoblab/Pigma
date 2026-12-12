package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte de débordement de la barre de sélection, DESSINÉE DANS LA
 * VUE : les actions repliées y vivent en ÉTAGES — une section par
 * famille (navigation, édition, presse-papiers, historique, hôte),
 * chaque étage coiffé de son titre à l'encre d'accent, les rangées
 * dessous. Les étages naissent du CONTEXTE : l'hôte qui pose ses
 * actions y gagne le sien, l'historique ne vit que d'une sélection,
 * le langage sans commentaire de ligne n'y offre pas le sien. La
 * carte se pose SOUS la sélection (jamais sur elle — le caret demeure
 * à découvert), au-dessus de la barre sans la place, bornée aux murs.
 * Le choix d'une rangée la REFERME AVANT d'exécuter — le
 * débordement ne survit jamais au choix ; la carte ne survit jamais à
 * sa barre.
 *
 * <p>Chaque rangée porte SA NATURE AU TRAIT (le retour du terrain
 * des icônes, la leçon de l'ampoule) : le glyphe se peint à la
 * grille 24 par le peintre partagé {@code ActionGlyphs}, à l'encre
 * secondaire du style de l'hôte — la rangée qui ne dit rien garde
 * l'éclair (la boucle fermée au filet, le défaut honnête).</p>
 *
 * <p>La carte ne prend jamais le focus ; le doigt sur une rangée
 * l'exécute, le titre d'un étage consomme sans agir, le reste de la
 * carte consomme sans agir, hors d'elle le geste poursuit sa vie vers
 * l'éditeur.</p>
 */
public final class OverflowCard {

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart à la sélection (dp). */
    private static final int GAP_DP = 4;

    /** La respiration haute et basse de la carte (dp). */
    private static final int PAD_Y_DP = 4;

    /** Le plafond de rangées visibles (la fenêtre défile au-delà). */
    private static final int MAX_VISIBLE_ROWS = 14;

    /** La largeur d'une icône de rangée (dp). */
    private static final int ICON_DP = 22;

    /**
     * Une action repliée : son libellé, ce qu'elle fait — et SA
     * NATURE AU TRAIT (l'icône de la rangée se lit d'un coup d'œil,
     * la façon de la carte d'actions rapides).
     *
     * @param label  le libellé de la rangée, jamais vide
     * @param action ce qu'elle fait, jamais null
     * @param glyph  la nature de l'action (son icône au trait)
     */
    public record Row(String label, Runnable action,
            QuickActionCard.Glyph glyph) {

        /**
         * Une rangée SANS nature dite : l'éclair au trait la porte
         * (le défaut honnête des rangées qui ne disent rien).
         *
         * @param label  le libellé de la rangée, jamais vide
         * @param action ce qu'elle fait, jamais null
         */
        public Row(String label, Runnable action) {
            this(label, action, QuickActionCard.Glyph.ACTION);
        }
    }

    /**
     * Un étage : son titre (l'encre d'accent) et ses rangées — l'étage
     * vide ne se montre pas.
     *
     * @param title le titre de la famille, jamais null (vide : les
     *               rangées sans titre, la compatibilité d'une colonne)
     * @param rows  les actions de la famille, jamais null
     */
    public record Section(String title, List<Row> rows) {
    }

    /** Les étages vivants (vides : la carte se range). */
    private List<Section> sections = List.of();

    /** La première rangée de la fenêtre (le défilement de la carte). */
    private int topRow;

    /** Le nombre de rangées visibles à la pose courante. */
    private int visibleRows;

    /** Le haut de chaque rangée visible (px, coordonnées de la vue). */
    private float[] rowTops = new float[0];

    private float poseX;

    private float poseY;

    private float cardW;

    private float cardH;

    private float density = 1.0f;

    /** Le style posé par l'hôte : fond translucide, encres, tailles, largeur, forme. */
    private PopupStyle style = PopupStyle.defaults();

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le pinceau des glyphes au trait (la nature de chaque rangée). */
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le pinceau du fond de la rangée ARMÉE (la pilule de sélection). */
    private final Paint selectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Une carte neuve, ses pinceaux propres au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public OverflowCard(float density) {
        this.density = density;
        applyStyle();
    }

    /**
     * Pose le style de l'hôte : le fond translucide, les encres, la
     * taille des textes, la largeur des cartes, la forme — les
     * pinceaux s'y reconfigurent entiers.
     *
     * @param fresh le style posé, null pour celui par défaut
     */
    public void setStyle(PopupStyle fresh) {
        style = fresh == null ? PopupStyle.defaults() : fresh;
        applyStyle();
    }

    /** Le style courant (le harnais le lit). */
    public PopupStyle style() {
        return style;
    }

    /** Reconfigure les pinceaux au style courant. */
    private void applyStyle() {
        cardPaint.setColor(style.backgroundArgb());
        borderPaint.setColor(style.borderArgb());
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.0f);
        textPaint.setColor(style.textArgb());
        textPaint.setTextSize((style.textSizeSp() - 2.0f) * density * style.fontScale());
        headerPaint.setColor(style.accentArgb());
        headerPaint.setTextSize(style.secondarySizeSp() * density * style.fontScale());
        headerPaint.setFakeBoldText(true);
        rulePaint.setColor(style.borderArgb());
        // LE TRAIT DES GLYPHES : le filet rond de la référence (la
        // grille 24 y vit, la façon de SeverityIcon)
        glyphPaint.setColor(style.secondaryArgb());
        glyphPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStrokeWidth(1.6f * density);
        glyphPaint.setStrokeCap(Paint.Cap.ROUND);
        glyphPaint.setStrokeJoin(Paint.Join.ROUND);
        // LE FOND DE SÉLECTION : l'accent translucide (le
        // primaryContainer de la référence — la rangée tenue s'y teint)
        selectionPaint.setColor((style.accentArgb() & 0x00FFFFFF) | 0x33000000);
    }

    /**
     * Ouvre la carte sur les étages des actions repliées — la barre
     * porteuse vit déjà ; les étages vides ne se posent pas, la liste
     * vide range la carte.
     *
     * @param families les étages, jamais null
     */
    public void openSections(List<Section> families) {
        List<Section> alive = new ArrayList<>();
        for (Section family : families) {
            if (family != null && !family.rows().isEmpty()) {
                alive.add(family);
            }
        }
        sections = List.copyOf(alive);
        topRow = 0;
    }

    /**
     * Ouvre la carte sur les actions repliées d'un seul étage — la
     * compatibilité d'une colonne (le titre s'omet : les rangées
     * seules se montrent).
     *
     * @param actions les actions repliées, jamais null
     */
    public void open(List<Row> actions) {
        openSections(List.of(new Section("", actions)));
    }

    /** Ferme la carte (le choix, la barre qui se range, la sélection morte). */
    public void close() {
        sections = List.of();
        topRow = 0;
        visibleRows = 0;
        rowTops = new float[0];
    }

    /** La carte vit-elle ? */
    public boolean isShown() {
        return !sections.isEmpty();
    }

    /**
     * Les libellés des rangées vivantes, étages compris dans l'ordre
     * (le harnais les lit) — les titres d'étages ne s'y mêlent pas.
     */
    public List<String> labels() {
        List<String> labels = new ArrayList<>();
        for (Section family : sections) {
            for (Row row : family.rows()) {
                labels.add(row.label());
            }
        }
        return labels;
    }

    /** Les titres des étages vivants (le harnais les lit). */
    public List<String> sectionTitles() {
        List<String> titles = new ArrayList<>();
        for (Section family : sections) {
            if (!family.title().isEmpty()) {
                titles.add(family.title());
            }
        }
        return titles;
    }

    /**
     * Le doigt tombé sur la carte lui appartient : la rangée visée
     * se REFERME avant d'exécuter son action — le débordement ne
     * survit jamais au choix ; le titre d'un étage consomme sans
     * agir, le reste de la carte consomme sans agir. Hors de la
     * carte : faux.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la carte a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!isShown() || x < poseX || x >= poseX + cardW
                || y < poseY || y >= poseY + cardH) {
            return false;
        }
        // LE DOIGT ARME, LE RELÂCHEMENT JOUE (le terrain du terrain :
        // « corrigé aussi le poppup débordement Scroll fond sélection etc. ») :
        // la rangée visée s'arme au DOWN et se TEINT — le fond de
        // sélection la porte (la leçon de la famille des listes), la
        // traîne au-delà du seuil ne JOUE JAMAIS (elle défile)
        armedFlat = rowAt(y);
        touched = true;
        return true;
    }

    /** Le DOWN a-t-il touché LA carte (le relâchement étranger n'y
     * joue rien — le routeur y passe TOUTES les cartes) ? */
    private boolean touched;

    /** La rangée armée au DOWN (-1 : hors rangée — l'étage, la
     * marge — referme quand même). */
    private int armedFlat = -1;

    /** Le reste du défilement sous la rangée (px — le défilement fluide). */
    private float dragRemainder;

    /**
     * LE RELÂCHEMENT JOUE LA RANGÉE ARMÉE : la traîne ne joue jamais —
     * la carte se range d'abord, l'action s'exécute ensuite (le geste
     * ne voit jamais la sélection se figer derrière sa carte).
     *
     * @return vrai quand la rangée armée s'est jouée
     */
    public boolean onRelease() {
        if (!touched) {
            // le relâchement d'un autre geste ne referme pas une
            // carte qu'il n'a pas touchée (le routeur y passe TOUTES
            // les cartes de la sélection)
            return false;
        }
        touched = false;
        int flat = armedFlat;
        armedFlat = -1;
        Row chosen = flat >= 0 ? flatRow(flat) : null;
        if (chosen != null) {
            close();
            chosen.action().run();
            return true;
        }
        // LE TAP SUR LA CARTE HORS RANGÉE LA REFERME (le dessein y
        // vit : « le tap sur la carte referme et la barre revient » —
        // le menu déroulant se rabat au contact sur son étage, sa
        // marge, son titre ; l'action n'y part pas, la sélection
        // SURVIT, la barre reprend sa place à la trame suivante)
        close();
        return true;
    }

    /**
     * LE DÉCALAGE FLUIDE (px) : le résidu sous la rangée — les rangées
     * suivent le doigt pixel par pixel (le scroll du terrain).
     */
    public float rowOffset() {
        return dragRemainder;
    }

    /**
     * LE DÉFILEMENT SE POSE (le relâchement) : la fenêtre se range à
     * la rangée la plus proche (le snap du fluide).
     */
    public void settleScroll() {
        float rowH = rowHeight();
        if (rowH > 0.0f && Math.abs(dragRemainder) >= rowH / 2.0f) {
            dragRows(dragRemainder > 0.0f ? rowH : -rowH);
        }
        dragRemainder = 0.0f;
    }

    /**
     * LA TRAÎNE DÉFILE LA FENÊTRE (px par px — le résidu se VOIT) : la
     * rangée entière se consomme quand il l'atteint, les murs
     * l'arrêtent (le résidu s'y dissipe).
     *
     * @param dy le delta du doigt (px, positif vers le bas)
     * @return vrai quand la fenêtre a bougé
     */
    public boolean dragRows(float dy) {
        if (!isShown() || visibleRows <= 0) {
            return false;
        }
        dragRemainder += dy;
        float rowH = rowHeight();
        if (rowH <= 0.0f) {
            dragRemainder = 0.0f;
            return false;
        }
        int rows = (int) (dragRemainder / rowH);
        if (rows == 0) {
            return true; // le résidu se VOIT
        }
        int floor = Math.max(0, flatCount() - visibleRows);
        int target = Math.max(0, Math.min(floor, topRow - rows));
        if (target == topRow) {
            dragRemainder = 0.0f;
            return false;
        }
        topRow = target;
        dragRemainder -= rows * rowH;
        return true;
    }

    /**
     * Dessine la carte : la pose se recalcule d'abord — sous la
     * sélection (jamais sur elle), au-dessus de la barre sans la
     * place —, puis les étages : leur titre coiffe les rangées, un
     * filet sépare la famille suivante.
     *
     * @param canvas    le canevas de la vue
     * @param anchorTop le bord haut de la barre porteuse (px, vue)
     * @param anchorBottom le bord bas de la sélection (px, vue)
     * @param centerX   le centre horizontal de la sélection (px)
     * @param metrics   la géométrie courante de la vue
     */
    public void draw(Canvas canvas, float anchorTop, float anchorBottom,
            float centerX, PopupMetrics metrics) {
        density = metrics.density();
        if (sections.isEmpty()) {
            cardH = 0.0f;
            return;
        }
        place(anchorTop, anchorBottom, centerX, metrics);
        float radius = dp(style.cornerRadiusDp());
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        // LE CONTENEUR CLIPPE LES RANGÉES (le défilement fluide y peint
        // sous la fenêtre, jamais au-delà — « Scroll fond sélection
        // etc. », le terrain du doigt)
        int clipSave = canvas.save();
        canvas.clipRect(poseX, poseY, poseX + cardW, poseY + cardH);
        for (int flat = topRow; flat < topRow + visibleRows
                && flat < flatCount(); flat++) {
            float rowTop = rowTops[flat - topRow] + rowOffset();
            // LE FOND DE SÉLECTION (le terrain : « fond sélection ») : la
            // rangée ARMÉE se teint (la pilule de la référence — le
            // primaryContainer) tant que le doigt la tient
            if (flat == armedFlat) {
                canvas.drawRoundRect(poseX + 1.0f, rowTop,
                        poseX + cardW - 1.0f, rowTop + rowHeight(),
                        dp(6), dp(6), selectionPaint);
            }
            if (leadsFamily(flat) && !familyOf(flat).title().isEmpty()) {
                drawHeader(canvas, familyOf(flat), rowTop
                        - headerHeight());
            }
            drawRowLabel(canvas, flatRow(flat), rowTop);
        }
        // LE POUCE (la fenêtre cache des rangées) : la piste au bord
        // droit, le pouce au prorata — le défilement fluide y voyage
        if (visibleRows < flatCount()) {
            float trackTop = poseY + dp(PAD_Y_DP);
            float trackBottom = poseY + cardH - dp(PAD_Y_DP);
            float thumb = (trackBottom - trackTop) * visibleRows
                    / flatCount();
            float span = Math.max(0.0f, trackBottom - trackTop - thumb);
            float rowH = rowHeight();
            float drifted = rowH > 0.0f ? rowOffset() / rowH : 0.0f;
            float position = Math.max(0.0f, Math.min(
                    flatCount() - visibleRows, topRow + drifted));
            float thumbTop = trackTop + span * position
                    / Math.max(1, flatCount() - visibleRows);
            canvas.drawRect(poseX + cardW - dp(4), thumbTop,
                    poseX + cardW - dp(2), thumbTop + thumb, rulePaint);
        }
        canvas.restoreToCount(clipSave);
    }

    /** L'abscisse posée (le harnais la lit). */
    public float poseX() {
        return poseX;
    }

    /** L'ordonnée posée (le harnais la lit). */
    public float poseY() {
        return poseY;
    }

    /** La largeur de la carte (le harnais la lit). */
    public float width() {
        return cardW;
    }

    /** La hauteur de la carte (le harnais la lit). */
    public float height() {
        return cardH;
    }

    /**
     * L'ordonnée du centre d'une rangée (le harnais y vise le doigt)
     * — l'index PLAT compte les rangées des étages dans l'ordre, les
     * titres ne comptent pas.
     *
     * @param row l'index plat de la rangée
     * @return l'ordonnée du centre, -1 hors carte ou hors fenêtre
     */
    public float rowCenterY(int row) {
        if (!isShown() || row < topRow || row >= topRow + visibleRows
                || row >= flatCount()) {
            return -1.0f;
        }
        return rowTops[row - topRow] + rowHeight() / 2.0f;
    }

    /** La hauteur d'une rangée : le style la porte, l'étage y respire. */
    private float rowHeight() {
        return dp(style.rowHeightDp() - 8) * style.fontScale();
    }

    /** La hauteur d'un titre d'étage : le style la porte. */
    private float headerHeight() {
        return dp(style.headerHeightDp()) * style.fontScale();
    }

    /**
     * Pose la carte sous la sélection (jamais sur elle — le caret
     * demeure à découvert), au-dessus de la barre sans la place, le
     * centre borné aux murs ; la fenêtre se resserre au plus
     * {@value #MAX_VISIBLE_ROWS} rangées, au plus ce que la vue
     * tient — la géométrie des rangées s'y pose (le haut de chacune,
     * les titres au fil).
     */
    private void place(float anchorTop, float anchorBottom,
            float centerX, PopupMetrics metrics) {
        float margin = dp(MARGIN_DP);
        float gap = dp(GAP_DP);
        cardW = Math.min(Math.max(measuredWidth(),
                dp(style.minCardWidthDp() - 80)),
                Math.min(dp(style.maxCardWidthDp() - 80),
                        metrics.viewWidth() - 2 * margin));
        int total = flatCount();
        int rows = Math.min(MAX_VISIBLE_ROWS, total);
        float available = metrics.viewHeight() - 2 * margin
                - dp(GAP_DP) - 2 * dp(PAD_Y_DP);
        topRow = Math.min(topRow, Math.max(0, total - rows));
        while (rows > 1 && heightOfWindow(topRow, rows) > available) {
            rows--;
            topRow = Math.min(topRow, Math.max(0, total - rows));
        }
        visibleRows = rows;
        cardH = heightOfWindow(topRow, visibleRows);
        float belowTop = anchorBottom + gap;
        float aboveBottom = anchorTop - gap;
        if (belowTop + cardH <= metrics.viewHeight() - margin) {
            poseY = belowTop;
        } else if (aboveBottom - cardH >= margin) {
            poseY = aboveBottom - cardH;
        } else {
            poseY = Math.max(margin,
                    Math.min(belowTop, metrics.viewHeight() - cardH - margin));
        }
        poseX = Math.max(margin,
                Math.min(centerX - cardW / 2.0f,
                        metrics.viewWidth() - cardW - margin));
        layoutRows();
    }

    /**
     * La géométrie des rangées visibles : le haut de chacune, les
     * titres d'étages au fil — la fenêtre part du haut, une rangée
     * cachée ne consomme rien.
     */
    private void layoutRows() {
        rowTops = new float[Math.max(1, visibleRows)];
        float cursor = poseY + dp(PAD_Y_DP);
        int flat = 0;
        for (Section family : sections) {
            for (int inFamily = 0; inFamily < family.rows().size(); inFamily++) {
                boolean visible = flat >= topRow && flat < topRow + visibleRows;
                if (visible) {
                    // l'étage ouvre ici (dans la fenêtre) : son titre
                    // se paie avant sa première rangée visible
                    if (leadsFamily(flat) && !family.title().isEmpty()) {
                        cursor += headerHeight();
                    }
                    rowTops[flat - topRow] = cursor;
                    cursor += rowHeight();
                }
                flat++;
            }
        }
    }

    /**
     * La hauteur de la fenêtre : respirations, titres, rangées — la
     * fenêtre part de {@code fromRow}, les rangées d'avant ne
     * consomnent rien.
     */
    private float heightOfWindow(int fromRow, int rows) {
        float height = 2 * dp(PAD_Y_DP);
        int flat = 0;
        int visible = 0;
        for (Section family : sections) {
            for (int inFamily = 0; inFamily < family.rows().size(); inFamily++) {
                boolean inWindow = flat >= fromRow && visible < rows;
                if (inWindow) {
                    // l'étage ouvre dans la fenêtre : son titre se
                    // paie avant sa première rangée visible
                    if (leadsFamily(flat) && !family.title().isEmpty()) {
                        height += headerHeight();
                    }
                    height += rowHeight();
                    visible++;
                }
                flat++;
            }
        }
        return height;
    }

    /** Le nombre de rangées posées, étages confondus. */
    private int flatCount() {
        int count = 0;
        for (Section family : sections) {
            count += family.rows().size();
        }
        return count;
    }

    /** La rangée d'index plat (null hors bornes). */
    private Row flatRow(int flat) {
        int at = 0;
        for (Section family : sections) {
            for (Row row : family.rows()) {
                if (at == flat) {
                    return row;
                }
                at++;
            }
        }
        return null;
    }

    /** L'étage de la rangée d'index plat (null hors bornes). */
    private Section familyOf(int flat) {
        int at = 0;
        for (Section family : sections) {
            if (at <= flat && flat < at + family.rows().size()) {
                return family;
            }
            at += family.rows().size();
        }
        return null;
    }

    /** La rangée d'index plat ouvre-t-elle son étage ? */
    private boolean leadsFamily(int flat) {
        int at = 0;
        for (Section family : sections) {
            if (at == flat) {
                return true;
            }
            at += family.rows().size();
            if (at > flat) {
                return false;
            }
        }
        return false;
    }

    /** Le haut d'une rangée au doigt (l'index plat, -1 hors carte). */
    private int rowAt(float y) {
        // le hit-test suit le défilement FLUIDE (le résidu s'y déduit —
        // la rangée visée est celle peinte sous le doigt)
        for (int flat = topRow; flat < topRow + visibleRows
                && flat < flatCount(); flat++) {
            float top = rowTops[flat - topRow] + rowOffset();
            if (y >= top && y < top + rowHeight()) {
                return flat;
            }
        }
        return -1;
    }

    /** Le titre d'un étage : l'encre d'accent, un filet dessous. */
    private void drawHeader(Canvas canvas, Section family, float top) {
        if (family == null || family.title().isEmpty()) {
            return;
        }
        canvas.drawText(family.title(), poseX + dp(16),
                top + headerHeight() * 0.72f, headerPaint);
        canvas.drawLine(poseX + dp(14), top + headerHeight() - dp(2),
                poseX + cardW - dp(14), top + headerHeight() - dp(2), rulePaint);
    }

    /**
     * Une rangée : SA NATURE au trait dans la hauteur respirée, puis
     * son libellé — l'icône ouvre la marche (la façon de la carte
     * d'actions rapides : le glyphe, l'écart, le texte).
     */
    private void drawRowLabel(Canvas canvas, Row row, float top) {
        if (row == null) {
            return;
        }
        float rowH = rowHeight();
        float cy = top + rowH / 2.0f;
        // le glyphe au trait : 22 dp au centre de la colonne
        ActionGlyphs.draw(canvas, row.glyph(), glyphPaint,
                poseX + dp(18) + dp(ICON_DP) / 2.0f, cy, dp(ICON_DP));
        canvas.drawText(row.label(), poseX + dp(18) + dp(ICON_DP) + dp(8),
                top + rowH * 0.68f, textPaint);
    }

    /** La largeur qu'il faut pour l'icône, l'écart et le plus large
     * libellé, respirés. */
    private float measuredWidth() {
        float widest = 0.0f;
        for (Section family : sections) {
            for (Row row : family.rows()) {
                widest = Math.max(widest, textPaint.measureText(row.label()));
            }
        }
        return widest + dp(ICON_DP) + dp(8) + 2.0f * dp(18);
    }

    private float dp(int value) {
        return value * density;
    }
}
