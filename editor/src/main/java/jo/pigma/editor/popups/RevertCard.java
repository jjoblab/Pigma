package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.List;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.changes.LineChange;

/**
 * LA CARTE DE RETOUR D'UN CHANGEMENT : le tap sur une barre de la
 * gouttière y ouvre ce que les lignes touchées ÉTAIENT au texte de
 * référence — les anciennes lignes, la teinte du chevron rouge en
 * fond — et la pastille « Restaurer » y remet les lignes d'alors :
 * UNE unité d'annulation (le retour s'annule comme il s'est fait).
 * Un étirement d'ajout pur n'a rien à montrer (l'avant est vide) :
 * la carte le dit, sa restauration efface les lignes.
 *
 * <p>La carte se pose au bord de la gouttière, à la première ligne
 * de l'étirement (au-dessus sans la place dessous), bornée aux murs ;
 * la carte ne prend jamais le focus, elle ne survit ni à sa
 * restauration ni à l'édition (une ligne bougée n'est plus celle
 * d'alors). La carte parle sa langue à elle — trois mots (l'avant,
 * l'ajout, la restauration) ; un hôte qui traduit les siens
 * demandera les siens.</p>
 */
public final class RevertCard {

    /** La hauteur de l'en-tête (dp). */
    private static final int HEADER_DP = 40;

    /** La hauteur d'une ligne de l'avant (dp). */
    private static final int ROW_DP = 24;

    /** Le plafond de lignes visibles de l'avant (au-delà : « … »). */
    private static final int MAX_ROWS = 6;

    /** La hauteur de la pastille Restaurer (dp). */
    private static final int RESTORE_DP = 38;

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart à la gouttière (dp). */
    private static final int GAP_DP = 6;

    /** La largeur de la carte (dp). */
    private static final int WIDTH_DP = 340;

    /** « Avant » — l'en-tête d'un étirement qui avait des lignes (la localisation de l'hôte peut le poser). */
    private String titleBefore = "Avant";

    /** « Ajouté » — l'en-tête d'un ajout pur (l'avant est vide). */
    private String titleAdded = "Ajouté";

    /** « Restaurer » — la pastille du retour. */
    private String restore = "Restaurer";

    /**
     * Les mots propres se posent par la vue (la localisation de
     * l'hôte — un mot null garde le sien).
     *
     * @param before  « Avant »
     * @param added   « Ajouté »
     * @param restore « Restaurer »
     */
    public void setStrings(String before, String added, String restore) {
        if (before != null) {
            titleBefore = before;
        }
        if (added != null) {
            titleAdded = added;
        }
        if (restore != null) {
            this.restore = restore;
        }
    }

    /** « … » — la queue de l'avant au-delà du plafond. */
    private static final String MORE = "…";

    private final Paint bgPaint = new Paint();

    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint rowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le fond des anciennes lignes (la teinte du chevron, réglée au style). */
    private final Paint tintPaint = new Paint();

    /** La croix de fermeture. */
    private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'ombre portée de la carte (deux couches d'alpha, sans filtre matériel). */
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** La barre de teinte du changement, au bord gauche de la carte. */
    private final Paint kindPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Les numéros des anciennes lignes (l'encre discrète). */
    private final Paint numberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le sous-titre de l'en-tête (« ligne N », l'encre discrète). */
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le texte blanc de la pastille pleine. */
    private final Paint pillTextOnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le filet qui sépare l'en-tête du corps. */
    private final Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float density = 1.0f;

    /** Le style des popups de l'hôte (les encres en viennent). */
    private PopupStyle style;

    /** La vue (la restauration lui revient — l'unité d'annulation). */
    private EditorView editor;

    /** L'étirement ouvert (ses plages portent la restauration). */
    private LineChange change;

    /** Les anciennes lignes de l'étirement (l'avant). */
    private List<String> oldLines = List.of();

    /** La carte vit-elle ? (l'ouverture la pose, la fermeture la range). */
    private boolean shown;

    private float poseX;

    private float poseY;

    private float cardW;

    private float cardH;

    /**
     * La carte de retour, ses pinceaux propres.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public RevertCard(float density) {
        this.density = density;
    }

    /**
     * Branche la vue (la restauration lui revient).
     *
     * @param view la vue hôte
     */
    public void bind(EditorView view) {
        editor = view;
    }

    /**
     * Le style des popups : les encres s'y recalent (le fond des
     * cartes, les bordures, le texte, la pastille à l'accent).
     *
     * @param style le style posé
     */
    public void setStyle(PopupStyle style) {
        this.style = style;
        applyStyle();
    }

    /** Reconfigure les pinceaux au style courant. */
    private void applyStyle() {
        if (style == null) {
            return;
        }
        bgPaint.setColor(style.backgroundArgb());
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1));
        borderPaint.setColor(style.borderArgb());
        titlePaint.setColor(style.textArgb());
        titlePaint.setTextSize(dp(13));
        rowPaint.setColor(style.textArgb());
        rowPaint.setTextSize(dp(12));
        pillPaint.setStyle(Paint.Style.FILL);
        pillPaint.setColor(style.accentArgb());
        pillTextPaint.setColor(0xFFFFFFFF);
        pillTextPaint.setTextSize(dp(13));
        pillTextPaint.setFakeBoldText(true);
        tintPaint.setColor((style.errorArgb() & 0x00FFFFFF) | 0x1A000000);
        crossPaint.setColor(style.hintArgb());
        crossPaint.setStrokeWidth(dp(1.6f));
        crossPaint.setStrokeCap(Paint.Cap.ROUND);
        titlePaint.setFakeBoldText(true);
        rowPaint.setTypeface(Typeface.MONOSPACE);
        numberPaint.setColor(style.hintArgb());
        numberPaint.setTypeface(Typeface.MONOSPACE);
        numberPaint.setTextSize(dp(11));
        numberPaint.setTextAlign(Paint.Align.RIGHT);
        subtitlePaint.setColor(style.hintArgb());
        subtitlePaint.setTextSize(dp(12));
        shadowPaint.setColor(0x14000000);
        rulePaint.setColor((style.borderArgb() & 0x00FFFFFF) | 0x66000000);
        rulePaint.setStrokeWidth(dp(1));
    }

    /**
     * Ouvre la carte d'un étirement : ses anciennes lignes (l'avant)
     * s'y lisent, la pastille les y remet.
     *
     * @param change   l'étirement touché
     * @param oldLines les lignes de la référence qu'il remplace
     */
    public void open(LineChange change, List<String> oldLines) {
        this.change = change;
        this.oldLines = List.copyOf(oldLines);
        shown = true;
    }

    /** Ferme la carte (la croix, la restauration, l'édition, le document). */
    public void close() {
        shown = false;
        change = null;
        oldLines = List.of();
    }

    /** La carte vit-elle ? */
    public boolean isShown() {
        return shown;
    }

    /** L'étirement ouvert (ses plages portent la restauration — null fermée). */
    public LineChange change() {
        return change;
    }

    /**
     * Le doigt sur la carte : la croix la range, la pastille
     * restaure, le reste se consomme (la carte ne laisse rien
     * passer au texte dessous).
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la carte a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!shown || x < poseX || x >= poseX + cardW
                || y < poseY || y >= poseY + cardH) {
            return false;
        }
        // la croix : la carte se range
        float crossLeft = poseX + cardW - dp(32);
        if (y < poseY + dp(HEADER_DP)
                && x >= crossLeft && x <= poseX + cardW - dp(8)) {
            close();
            return true;
        }
        // LA PASTILLE RESTAURER : les lignes d'alors reviennent — UNE
        // unité d'annulation (la vue y tient le geste)
        float pillTop = poseY + cardH - dp(RESTORE_DP);
        if (y >= pillTop && editor != null && change != null) {
            LineChange restoring = change;
            close();
            editor.serverMenus().revertChangeStretch(restoring);
            return true;
        }
        // le corps de la carte : le doigt y lit, rien ne passe
        return true;
    }

    /**
     * Dessine la carte : l'ombre, la barre de teinte du changement
     * (vert de l'ajout, ambre de la modification, rouge de la
     * suppression), l'en-tête (le titre, la plage de lignes, la
     * croix), les anciennes lignes numérotées en police fixe au fond
     * du chevron (le plafond au-delà), la pastille Restaurer pleine.
     *
     * @param canvas      le canevas de la trame
     * @param anchorTop   le bord haut de l'ancre (la première ligne de l'étirement, px)
     * @param anchorBottom le bord bas de l'ancre (la dernière ligne, px)
     * @param anchorX     le bord droit de la gouttière (px)
     * @param metrics     les mesures de la vue
     */
    public void draw(Canvas canvas, float anchorTop, float anchorBottom,
            float anchorX, PopupMetrics metrics) {
        if (!shown) {
            return;
        }
        density = metrics.density();
        applyStyle();
        float margin = dp(MARGIN_DP);
        float gap = dp(GAP_DP);
        cardW = Math.min(dp(WIDTH_DP), metrics.viewWidth() - anchorX
                - gap - 2 * margin);
        if (cardW < dp(180)) {
            cardW = Math.min(dp(180), metrics.viewWidth() - 2 * margin);
        }
        int rows = Math.min(oldLines.size(), MAX_ROWS);
        cardH = dp(HEADER_DP) + rows * dp(ROW_DP) + dp(RESTORE_DP)
                + (rows == 0 ? dp(ROW_DP) : 0.0f);
        // la pose : au bord de la gouttière, SOUS la première ligne de
        // l'étirement (au-dessus sans la place), bornée aux murs — la
        // première ligne hors de la vue se ramène dans la vue (la
        // carte ne sort jamais de l'écran)
        float belowTop = Math.max(margin, anchorTop);
        if (belowTop + cardH <= metrics.viewHeight() - margin) {
            poseY = belowTop;
        } else {
            poseY = Math.max(margin, Math.min(
                    anchorBottom - cardH - dp(4),
                    metrics.viewHeight() - cardH - margin));
        }
        poseX = Math.min(anchorX + gap,
                metrics.viewWidth() - cardW - margin);
        float radius = dp(10);
        // l'ombre portée : deux couches décalées, l'alpha seul la porte
        canvas.drawRoundRect(poseX - dp(1), poseY + dp(1), poseX + cardW + dp(1),
                poseY + cardH + dp(3), radius + dp(1), radius + dp(1), shadowPaint);
        canvas.drawRoundRect(poseX, poseY + dp(2), poseX + cardW,
                poseY + cardH + dp(2), radius, radius, shadowPaint);
        // le fond et la bordure
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, bgPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        // la barre de teinte : la couleur dit la nature du changement
        kindPaint.setColor(kindColor());
        canvas.drawRoundRect(poseX + dp(6), poseY + dp(10), poseX + dp(9),
                poseY + dp(HEADER_DP) - dp(10), dp(1.5f), dp(1.5f), kindPaint);
        // l'en-tête : le titre, la plage, la croix à droite
        float titleX = poseX + dp(16);
        float titleY = poseY + dp(HEADER_DP) / 2.0f
                - (titlePaint.ascent() + titlePaint.descent()) / 2.0f;
        String title = oldLines.isEmpty() ? titleAdded : titleBefore;
        canvas.drawText(title, titleX, titleY, titlePaint);
        canvas.drawText(rangeLabel(),
                titleX + titlePaint.measureText(title) + dp(8), titleY,
                subtitlePaint);
        drawCross(canvas, poseX + cardW - dp(20), poseY + dp(HEADER_DP) / 2.0f);
        canvas.drawLine(poseX + dp(12), poseY + dp(HEADER_DP),
                poseX + cardW - dp(12), poseY + dp(HEADER_DP), rulePaint);
        // LES ANCIENNES LIGNES : le fond du chevron rouge (la teinte
        // de la disparition), le numéro de la référence à gauche, la
        // ligne d'alors coupée à la carte, « … » au plafond
        float boxTop = poseY + dp(HEADER_DP);
        if (!oldLines.isEmpty()) {
            float boxBottom = boxTop + rows * dp(ROW_DP);
            canvas.drawRect(poseX + dp(1), boxTop, poseX + cardW - dp(1),
                    boxBottom, tintPaint);
            float numberRight = poseX + dp(14) + dp(26);
            float textLeft = numberRight + dp(10);
            float textWidth = poseX + cardW - dp(14) - textLeft;
            for (int at = 0; at < rows; at++) {
                boolean tail = at == MAX_ROWS - 1 && oldLines.size() > MAX_ROWS;
                String row = tail ? MORE : oldLines.get(at);
                float rowY = boxTop + at * dp(ROW_DP) + dp(ROW_DP) / 2.0f
                        - (rowPaint.ascent() + rowPaint.descent()) / 2.0f;
                if (!tail) {
                    canvas.drawText(Integer.toString(change.oldStart() + at + 1),
                            numberRight, rowY, numberPaint);
                }
                canvas.drawText(fit(row.replace('\t', ' '), textWidth),
                        textLeft, rowY, rowPaint);
            }
        } else {
            // l'ajout pur : l'avant est vide, la carte le dit en clair
            float noteY = boxTop + dp(ROW_DP) / 2.0f
                    - (subtitlePaint.ascent() + subtitlePaint.descent()) / 2.0f;
            canvas.drawText(EMPTY_BEFORE, poseX + dp(16), noteY, subtitlePaint);
        }
        // LA PASTILLE RESTAURER : pleine à l'accent, le mot blanc au centre
        float pillTop = poseY + cardH - dp(RESTORE_DP);
        float pillH = dp(RESTORE_DP) - dp(12);
        float pillW = Math.min(dp(130), cardW - dp(28));
        float pillX = poseX + cardW - pillW - dp(14);
        canvas.drawRoundRect(pillX, pillTop + dp(6),
                pillX + pillW, pillTop + dp(6) + pillH,
                pillH / 2.0f, pillH / 2.0f, pillPaint);
        float word = pillTextPaint.measureText(restore);
        canvas.drawText(restore, pillX + (pillW - word) / 2.0f,
                pillTop + dp(6) + pillH / 2.0f
                        - (pillTextPaint.ascent() + pillTextPaint.descent()) / 2.0f,
                pillTextPaint);
    }

    /** « avant vide » — la note d'un ajout pur (rien n'existait avant). */
    private static final String EMPTY_BEFORE = "Aucune ligne avant — la restauration efface l'ajout";

    /** La teinte du changement : vert de l'ajout, ambre de la modification, rouge de la suppression. */
    private int kindColor() {
        if (change == null) {
            return style == null ? 0xFFFFC44D : style.warningArgb();
        }
        switch (change.kind()) {
            case ADDED:
                return 0xFF34D058;
            case DELETED:
                return style == null ? 0xFFFF6B63 : style.errorArgb();
            default:
                return style == null ? 0xFFFFC44D : style.warningArgb();
        }
    }

    /** La plage du changement dans le texte courant : « ligne N » ou « lignes a–b ». */
    private String rangeLabel() {
        if (change == null) {
            return "";
        }
        int first = change.newStart() + 1;
        int last = change.newEnd();
        if (change.kind() == LineChange.Kind.DELETED || last <= first) {
            return "\u00B7 ligne " + first;
        }
        return "\u00B7 lignes " + first + "\u2013" + last;
    }

    /** Coupe une ligne à la largeur (la queue part, « … » la termine). */
    private String fit(String text, float width) {
        if (rowPaint.measureText(text) <= width || text.length() < 2) {
            return text;
        }
        int count = rowPaint.breakText(text, true,
                Math.max(0.0f, width - rowPaint.measureText(MORE)), null);
        return text.substring(0, Math.max(0, count)) + MORE;
    }

    /** La croix de fermeture (les deux traits). */
    private void drawCross(Canvas canvas, float cx, float cy) {
        float r = dp(5);
        canvas.drawLine(cx - r, cy - r, cx + r, cy + r, crossPaint);
        canvas.drawLine(cx - r, cy + r, cx + r, cy - r, crossPaint);
    }

    private float dp(float value) {
        return value * density;
    }
}
