package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;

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
    private static final int ROW_DP = 22;

    /** Le plafond de lignes visibles de l'avant (au-delà : « … »). */
    private static final int MAX_ROWS = 6;

    /** La hauteur de la pastille Restaurer (dp). */
    private static final int RESTORE_DP = 38;

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart à la gouttière (dp). */
    private static final int GAP_DP = 6;

    /** La largeur de la carte (dp). */
    private static final int WIDTH_DP = 300;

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
        pillPaint.setStyle(Paint.Style.STROKE);
        pillPaint.setStrokeWidth(dp(1.4f));
        pillPaint.setColor(style.accentArgb());
        pillTextPaint.setColor(style.accentArgb());
        pillTextPaint.setTextSize(dp(13));
        tintPaint.setColor((style.errorArgb() & 0x00FFFFFF) | 0x1A000000);
        crossPaint.setColor(style.hintArgb());
        crossPaint.setStrokeWidth(dp(1.6f));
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
            editor.revertChangeStretch(restoring);
            return true;
        }
        // le corps de la carte : le doigt y lit, rien ne passe
        return true;
    }

    /**
     * Dessine la carte : l'en-tête (l'avant ou l'ajout, la croix), les
     * anciennes lignes au fond du chevron (le plafond au-delà), la
     * pastille Restaurer.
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
        float margin = dp(MARGIN_DP);
        float gap = dp(GAP_DP);
        cardW = Math.min(dp(WIDTH_DP), metrics.viewWidth() - anchorX
                - gap - 2 * margin);
        if (cardW < dp(160)) {
            cardW = dp(160);
        }
        int rows = Math.min(oldLines.size(), MAX_ROWS);
        if (oldLines.size() > MAX_ROWS) {
            rows = MAX_ROWS;
        }
        cardH = dp(HEADER_DP) + rows * dp(ROW_DP) + dp(RESTORE_DP);
        // la pose : au bord de la gouttière, SOUS la première ligne de
        // l'étirement (au-dessus sans la place), bornée aux murs
        float belowTop = Math.max(margin, anchorTop);
        if (belowTop + cardH <= metrics.viewHeight() - margin) {
            poseY = belowTop;
        } else {
            poseY = Math.max(margin, anchorBottom - cardH - dp(4));
        }
        poseX = Math.min(anchorX + gap,
                metrics.viewWidth() - cardW - margin);
        // le fond et la bordure
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                dp(8), dp(8), bgPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                dp(8), dp(8), borderPaint);
        // l'en-tête : l'avant ou l'ajout, la croix à droite
        float titleY = poseY + dp(HEADER_DP) / 2.0f
                - (titlePaint.ascent() + titlePaint.descent()) / 2.0f;
        canvas.drawText(oldLines.isEmpty() ? titleAdded : titleBefore,
                poseX + dp(14), titleY, titlePaint);
        drawCross(canvas, poseX + cardW - dp(20), poseY + dp(HEADER_DP) / 2.0f);
        // LES ANCIENNES LIGNES : le fond du chevron rouge (la teinte
        // de la disparition), les lignes d'alors, « … » au plafond
        if (!oldLines.isEmpty()) {
            float boxTop = poseY + dp(HEADER_DP);
            float boxBottom = boxTop + rows * dp(ROW_DP);
            canvas.drawRect(poseX, boxTop, poseX + cardW, boxBottom, tintPaint);
            for (int at = 0; at < rows; at++) {
                String row = oldLines.get(at);
                if (at == MAX_ROWS - 1 && oldLines.size() > MAX_ROWS) {
                    row = MORE;
                }
                float rowY = boxTop + at * dp(ROW_DP) + dp(ROW_DP) / 2.0f
                        - (rowPaint.ascent() + rowPaint.descent()) / 2.0f;
                canvas.drawText(row, 0,
                        Math.min(row.length(), 46), poseX + dp(14), rowY, rowPaint);
            }
        }
        // LA PASTILLE RESTAURER : le contour à l'accent, le mot au centre
        float pillTop = poseY + cardH - dp(RESTORE_DP);
        float pillH = dp(RESTORE_DP) - dp(12);
        float pillW = Math.min(dp(120), cardW - dp(28));
        float pillX = poseX + cardW - pillW - dp(14);
        canvas.drawRoundRect(pillX, pillTop + dp(6),
                pillX + pillW, pillTop + dp(6) + pillH,
                dp(19), dp(19), pillPaint);
        float word = pillTextPaint.measureText(restore);
        canvas.drawText(restore, pillX + (pillW - word) / 2.0f,
                pillTop + dp(6) + pillH / 2.0f
                        - (pillTextPaint.ascent() + pillTextPaint.descent()) / 2.0f,
                pillTextPaint);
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
