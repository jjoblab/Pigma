package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.editor.EditorView;

/**
 * La barre de sélection, DESSINÉE DANS LA VUE, à la facture de
 * l'éditeur de référence : les actions de la sélection en pastilles
 * PLAINES sur la pilule — Copier, Couper, Coller (seulement quand le
 * presse-papiers porte du texte : l'action inutile ne se promène
 * jamais sur la pilule), Tout sélectionner, puis LES ACTIONS DE
 * L'HÔTE (l'application porteuse pose les siennes — le trop se replie
 * à la carte de débordement) — puis un filet, l'icône « i » (la
 * documentation rapide du mot sélectionné) et la puce « ⋯ » de
 * débordement (les étages y vivent). Elle se pose AU-DESSUS de la
 * sélection, centrée sur elle, bornée aux murs ; la pose se
 * recalcule à chaque dessin — la sélection bouge, la barre suit.
 *
 * <p>LA FACTURE DE LA RÉFÉRENCE : la pilule OPAQUE cerclée, une OMBRE
 * douce sous elle, l'ENTRÉE EN POP (échelle 0,96 → 1, fondu) puis la
 * CASCADE par pastille (30 ms d'écart, 160 ms chacune, montée 5 dp),
 * et la PASTILLE ARMÉE se teinte (fond d'accent, libellé à l'accent —
 * le retour du doigt se voit). La barre ne prend jamais le focus :
 * la frappe remplace la sélection (l'éditeur reçoit le clavier, la
 * barre se range quand la sélection meurt) ; la pastille s'ARME au
 * DOWN et se JOUE à l'UP — le reste de la barre consomme sans agir,
 * hors d'elle le geste poursuit sa vie vers l'éditeur.</p>
 */
public final class SelectionBar {

    /** La respiration horizontale d'un libellé (dp). */
    private static final int PAD_X_DP = 11;

    /** L'écart entre deux pastilles (dp) — celui de la référence. */
    private static final int GAP_DP = 1;

    /** Le budget du filet séparateur (dp). */
    private static final int RULE_DP = 6;

    /** La respiration verticale de la carte autour de la pilule (dp). */
    private static final int PAD_Y_DP = 3;

    /** La respiration horizontale de la pilule (dp). */
    private static final int PAD_INNER_DP = 4;

    /** Le budget de largeur au-delà duquel l'hôte débordé se replie (dp). */
    private static final int HOST_BUDGET_DP = 420;

    /** La durée de l'entrée de la pilule (ms) — le pop de la référence. */
    private static final int ENTRANCE_MS = 160;

    /** Le décalage de cascade entre pastilles (ms) — celui de la référence. */
    private static final int ITEM_STAGGER_MS = 30;

    /** La montée de cascade d'une pastille (dp). */
    private static final int ITEM_RISE_DP = 5;

    /** L'identifiant d'action de la pastille Copier. */
    private static final int ACT_COPY = 0;

    /** L'identifiant d'action de la pastille Couper. */
    private static final int ACT_CUT = 4;

    /** L'identifiant d'action de la pastille Coller. */
    private static final int ACT_PASTE = 1;

    /** L'identifiant d'action de la pastille Tout sélectionner. */
    private static final int ACT_SELECT_ALL = 2;

    /** L'identifiant des pastilles de l'hôte (le libellé porte l'action). */
    private static final int ACT_HOST = 3;

    /** La base des identifiants de l'hôte au toucher (l'index s'y additionne). */
    private static final int ACT_HOST_BASE = 10;

    /** L'identifiant de l'icône documentation au toucher. */
    private static final int ICON_DOCS = -2;

    /** L'identifiant de la puce de débordement au toucher. */
    private static final int ICON_OVERFLOW = -3;

    /** Le doigt tombé hors de toute zone. */
    private static final int NO_HIT = -1;

    /**
     * Une action de l'hôte : l'application porteuse pose les siennes
     * sur la barre — son libellé et ce qu'elle fait.
     *
     * @param label  le libellé de la pastille, jamais vide
     * @param action ce qu'elle fait, jamais null
     */
    public record HostAction(String label, Runnable action) {
    }

    /** Les pastilles vivantes : leur libellé et leur action. */
    private final java.util.ArrayList<int[]> entries = new java.util.ArrayList<>();

    /** Les actions de l'hôte posées à la trame courante. */
    private List<HostAction> hostActions = List.of();

    /** Les actions de l'hôte que la pilule ne pouvait pas porter. */
    private List<HostAction> hostOverflow = List.of();

    /** Le presse-papiers porte-t-il du texte ? (la pastille Coller en vit) */
    private boolean canPaste;

    private boolean shown;

    /** Le libellé de la pastille « Tout sélectionner » (l'hôte traduit le sien). */
    private String selectAllLabel = "Tout sélectionner";

    private EditorView editor;

    /** La pose de la pilule (px, coordonnées de la vue). */
    private float poseX;

    private float poseY;

    /** La largeur mesurée du contenu (px). */
    private float contentW;

    private float density = 1.0f;

    /** Le style posé par l'hôte : fond translucide, encres, tailles, forme. */
    private PopupStyle style = PopupStyle.defaults();

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'heure de naissance de l'entrée courante (0 : née). */
    private long entranceStartMs;

    /**
     * Le libellé de la pastille « Tout sélectionner » (la localisation
     * de l'hôte — un libellé vide garde le sien).
     *
     * @param label le libellé posé
     */
    public void setSelectAllLabel(String label) {
        if (label != null && !label.isEmpty()) {
            selectAllLabel = label;
        }
    }

    /**
     * Une barre neuve, ses pinceaux propres au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public SelectionBar(float density) {
        this.density = density;
        applyStyle();
    }

    /**
     * Pose le style de l'hôte : le fond translucide, les encres, la
     * taille des textes, la hauteur de la pilule — les pinceaux
     * s'y reconfigurent entiers.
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
        // L'OMBRE DOUCE de la référence : un voile d'encre noire sous la
        // pilule (le cerne du bord porte la définition)
        shadowPaint.setColor(0x2E000000);
        // LA PASTILLE ARMÉE : le fond d'accent de la référence (le
        // retour du doigt se voit — le libellé y passe à l'accent)
        pressPaint.setColor((style.accentArgb() & 0x00FFFFFF) | 0x33000000);
        textPaint.setColor(style.textArgb());
        textPaint.setTextSize((style.textSizeSp() - 2.0f) * density * style.fontScale());
        rulePaint.setColor(style.borderArgb());
        glyphPaint.setColor(style.secondaryArgb());
        glyphPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStrokeWidth(1.4f);
    }

    /** La hauteur du contenu de la pilule : le style la porte. */
    private float pillHeight() {
        return dp(style.rowHeightDp() - 12) * style.fontScale();
    }

    /** La largeur d'une icône de la barre : le style la porte. */
    private float iconWidth() {
        return dp(style.rowHeightDp() - 20) * style.fontScale();
    }

    /**
     * Branche la barre à son éditeur : les actions y parlent (copier,
     * coller, tout copier, documentation, débordement).
     *
     * @param editor l'éditeur sélectionné
     */
    public void bind(EditorView editor) {
        this.editor = editor;
    }

    /**
     * Montre la barre — les pastilles se posent VIVES : la pastille
     * Coller ne vit que lorsque le presse-papiers porte du texte, les
     * actions de l'hôte tant que la pilule tient (le trop se replie à
     * la carte de débordement).
     *
     * @param pastePossible vrai quand un texte se colle
     * @param hosts        les actions de l'hôte, jamais null (vide : aucune)
     */
    public void show(boolean pastePossible, List<HostAction> hosts) {
        canPaste = pastePossible;
        hostActions = List.copyOf(hosts);
        // L'ENTRÉE ne repart qu'à L'APPARITION (la trame rappelle show()
        // tant que la sélection vit — le pop ne rejouerait jamais) :
        // le pop + la cascade de la référence naissent de la cache
        if (!shown) {
            entranceStartMs = SystemClock.uptimeMillis();
        }
        shown = true;
    }

    /** Range la barre (la sélection est morte, ou un geste la tient). */
    public void hide() {
        shown = false;
        hostActions = List.of();
        hostOverflow = List.of();
        armedHit = NO_HIT;
    }

    /** La barre vit-elle ? */
    public boolean isShown() {
        return shown;
    }

    /**
     * La pastille demandée vit-elle ? (le harnais le vérifie — la
     * pastille Coller naît du presse-papiers).
     *
     * @param label le libellé cherché
     * @return vrai quand la pastille se montre
     */
    public boolean hasChip(String label) {
        for (int[] entry : entries) {
            if (labelOf(entry[0], entry.length > 2 ? entry[2] : -1).equals(label)) {
                return true;
            }
        }
        return false;
    }

    /**
     * L'abscisse du CENTRE d'une pastille (le harnais y vise le doigt).
     *
     * @param label le libellé de la pastille
     * @return l'abscisse du centre, -1 si la pastille ne vit pas
     */
    public float chipCenterX(String label) {
        for (int at = 0; at < entries.size(); at++) {
            int[] entry = entries.get(at);
            if (labelOf(entry[0], entry.length > 2 ? entry[2] : -1).equals(label)) {
                return chipCenterX(entries.get(at));
            }
        }
        return -1.0f;
    }

    /** L'ordonnée du centre de la pilule (le harnais y vise le doigt). */
    public float centerY() {
        return poseY + dp(PAD_Y_DP) + pillHeight() / 2.0f;
    }

    /**
     * L'abscisse du centre de l'icône « i » (le harnais y vise le
     * doigt : la documentation rapide du mot sélectionné s'y ouvre).
     *
     * @return l'abscisse du centre (après un dessin de la barre)
     */
    public float docsCenterX() {
        return iconStart() + iconWidth() / 2.0f;
    }

    /**
     * L'abscisse du centre de la puce « ⋯ » (le harnais y vise le
     * doigt : le débordement s'y ouvre).
     *
     * @return l'abscisse du centre (après un dessin de la barre)
     */
    public float overflowCenterX() {
        return iconStart() + iconWidth() + iconWidth() / 2.0f;
    }

    /**
     * Les actions de l'hôte que la pilule ne pouvait pas porter — la
     * carte de débordement les replie (l'éditeur y lit son étage).
     *
     * @return les actions débordées, jamais null
     */
    public List<HostAction> hostOverflowActions() {
        return hostOverflow;
    }

    /**
     * Le début du groupe d'icônes (filet compris) — le même budget
     * que le dessin : l'écart du dernier libellé, puis le filet.
     */
    private float iconStart() {
        float cursor = poseX + dp(PAD_INNER_DP);
        for (int[] entry : entries) {
            cursor += 2.0f * dp(PAD_X_DP)
                    + textPaint.measureText(labelOf(entry[0],
                            entry.length > 2 ? entry[2] : -1)) + dp(GAP_DP);
        }
        return cursor + dp(GAP_DP) + dp(RULE_DP);
    }

    /** L'abscisse posée (le harnais la lit). */
    public float poseX() {
        return poseX;
    }

    /** L'ordonnée posée (le harnais la lit). */
    public float poseY() {
        return poseY;
    }

    /** La largeur de la pilule (le harnais la lit). */
    public float width() {
        return contentW;
    }

    /** La hauteur de la pilule (le harnais la lit). */
    public float height() {
        return 2.0f * dp(PAD_Y_DP) + pillHeight();
    }

    /** La pastille armée au DOWN (NO_HIT : rien) — l'UP la joue. */
    private int armedHit = NO_HIT;

    /**
     * Le doigt tombé sur la barre lui appartient : la pastille
     * s'ARME au DOWN (l'UP la joue — le terrain : « la
     * sélection est faite sans même que j'ai eu le temps de choisir
     * », l'action à la DESCENTE ne laissait AUCUNE place au choix).
     * Hors de la barre : faux — le geste poursuit sa vie vers
     * l'éditeur.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la barre a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!shown || x < poseX || x >= poseX + contentW
                || y < poseY || y >= poseY + height()) {
            return false;
        }
        armedHit = areaAt(x);
        return true;
    }

    /**
     * Le relâchement joue la pastille armée (l'action s'y exécute).
     *
     * @return vrai quand la pastille armée s'est jouée
     */
    public boolean onRelease() {
        if (armedHit == NO_HIT) {
            return false;
        }
        int hit = armedHit;
        armedHit = NO_HIT;
        run(hit);
        return true;
    }

    /** L'action d'une pastille (le relâchement y passe — l'exécution se JOUE à la clôture du geste). */
    private void run(int hit) {
        if (hit == NO_HIT || editor == null) {
            return;
        }
        if (hit >= ACT_HOST_BASE) {
            int hostIndex = hit - ACT_HOST_BASE;
            if (hostIndex < hostActions.size()) {
                hostActions.get(hostIndex).action().run();
            }
            return;
        }
        switch (hit) {
            case ACT_COPY:
                editor.serverMenus().copySelection();
                break;
            case ACT_CUT:
                editor.serverMenus().cutSelection();
                break;
            case ACT_PASTE:
                editor.serverMenus().pasteFromClipboard();
                break;
            case ACT_SELECT_ALL:
                editor.selectAll();
                break;
            case ICON_DOCS:
                editor.serverMenus().showSelectionDocs();
                break;
            case ICON_OVERFLOW:
                editor.serverMenus().showOverflowMenu();
                break;
            default:
                break;
        }
    }

    /**
     * Dessine la barre : la pose se recalcule d'abord — la sélection
     * bouge, la barre la suit — puis les pastilles respirées, le
     * filet, l'icône « i » et la puce « ⋯ ».
     *
     * @param canvas    le canevas de la vue
     * @param anchorTop le bord haut de la sélection (px, coordonnées
     *                  de la vue)
     * @param anchorBottom le bord bas de la sélection (px)
     * @param centerX   le centre horizontal de la sélection (px)
     * @param metrics   la géométrie courante de la vue
     */
    public void draw(Canvas canvas, float anchorTop, float anchorBottom,
            float centerX, PopupMetrics metrics) {
        density = metrics.density();
        if (!shown) {
            return;
        }
        buildEntries(metrics);
        float margin = dp(8);
        float gap = dp(2);
        contentW = measuredWidth();
        float barH = height();
        // au-dessus de la sélection (sous elle sans la place) : la
        // sélection demeure à découvert, le caret avec elle
        if (anchorTop - gap - barH >= margin) {
            poseY = anchorTop - gap - barH;
        } else {
            poseY = Math.min(anchorBottom + gap,
                    Math.max(margin, metrics.viewHeight() - barH - margin));
        }
        poseX = Math.max(margin,
                Math.min(centerX - contentW / 2.0f,
                        metrics.viewWidth() - contentW - margin));
        float radius = barH / 2.0f;
        // L'ENTRÉE EN POP de la référence : l'échelle part de 0,96, le
        // fondu suit ; la CASCADE par pastille vit dessous (30 ms
        // d'écart, 160 ms chacune, montée 5 dp) — la vue se réveil
        // tant que l'entrée vit
        long now = SystemClock.uptimeMillis();
        float enter = entranceAt(now, 0);
        boolean entering = now - entranceStartMs
                < ENTRANCE_MS + entries.size() * ITEM_STAGGER_MS;
        int saveBar = canvas.save();
        float scale = 0.96f + 0.04f * enter;
        canvas.scale(scale, scale, poseX + contentW / 2.0f, poseY + barH / 2.0f);
        // L'OMBRE DOUCE (le voile d'encre sous la pilule — la référence
        // y pose 12 dp d'élévation)
        if (enter > 0.0f) {
            int shadowAlpha = shadowPaint.getAlpha();
            shadowPaint.setAlpha((int) (shadowAlpha * enter));
            canvas.drawRoundRect(poseX, poseY + dp(2), poseX + contentW,
                    poseY + barH + dp(2), radius, radius, shadowPaint);
            shadowPaint.setAlpha(shadowAlpha);
        }
        int alpha = (int) (255.0f * enter);
        canvas.saveLayerAlpha(poseX - dp(2), poseY - dp(2),
                poseX + contentW + dp(2), poseY + barH + dp(2),
                Math.max(0, Math.min(255, alpha)));
        canvas.drawRoundRect(poseX, poseY, poseX + contentW, poseY + barH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + contentW, poseY + barH,
                radius, radius, borderPaint);
        float top = poseY + dp(PAD_Y_DP);
        float cy = top + pillHeight() / 2.0f;
        float baseline = top + pillHeight() * 0.68f;
        float cursor = poseX + dp(PAD_INNER_DP);
        for (int at = 0; at < entries.size(); at++) {
            cursor = drawChip(canvas, entries.get(at), at, cursor, top, baseline, cy);
        }
        if (!entries.isEmpty()) {
            // le filet séparateur du groupe texte et du groupe icônes
            float ruleX = cursor + dp(GAP_DP) + dp(RULE_DP) / 2.0f;
            canvas.drawLine(ruleX, top + dp(4), ruleX,
                    top + pillHeight() - dp(4), rulePaint);
            cursor += dp(GAP_DP) + dp(RULE_DP);
            drawDocsIcon(canvas, cursor, cy);
            cursor += iconWidth();
            drawOverflowPuce(canvas, cursor, cy);
        }
        canvas.restore();
        canvas.restore();
        if (entering && editor != null) {
            editor.postInvalidateOnAnimation();
        }
    }

    /** Le facteur d'entrée d'une pastille (0 → 1, l'easing cubique doux de la référence). */
    private float entranceAt(long now, int index) {
        long elapsed = now - entranceStartMs - index * ITEM_STAGGER_MS;
        if (elapsed <= 0) {
            return 0.0f;
        }
        if (elapsed >= ENTRANCE_MS) {
            return 1.0f;
        }
        float t = elapsed / (float) ENTRANCE_MS;
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }

    /**
     * Les pastilles vivantes : Copier, Coller (au presse-papiers
     * près), Tout copier — puis celles de l'hôte tant que la pilule
     * tient au budget, le trop se replie au débordement.
     */
    private void buildEntries(PopupMetrics metrics) {
        entries.clear();
        entries.add(new int[] {ACT_COPY, 0, -1});
        // COUPER vit près de COPIER (la facture de la référence : la
        // sélection peut partir)
        entries.add(new int[] {ACT_CUT, 0, -1});
        if (canPaste) {
            entries.add(new int[] {ACT_PASTE, 0, -1});
        }
        entries.add(new int[] {ACT_SELECT_ALL, 0, -1});
        // le budget de l'hôte : quatre-vingts pour cent de la vue,
        // plafonnés — la pilule reste dans l'écran
        float budget = Math.min(dp(HOST_BUDGET_DP),
                metrics.viewWidth() * 0.8f);
        float spent = measuredWidth();
        List<HostAction> overflowed = new ArrayList<>();
        for (int at = 0; at < hostActions.size(); at++) {
            HostAction action = hostActions.get(at);
            float chipW = 2.0f * dp(PAD_X_DP)
                    + textPaint.measureText(action.label()) + dp(GAP_DP);
            if (spent + chipW <= budget) {
                entries.add(new int[] {ACT_HOST, 0, at});
                spent += chipW;
            } else {
                overflowed.add(action);
            }
        }
        hostOverflow = List.copyOf(overflowed);
    }

    /** Le libellé d'une action (celle de l'hôte porte son index). */
    private String labelOf(int action, int hostIndex) {
        switch (action) {
            case ACT_COPY:
                return "Copier";
            case ACT_CUT:
                return "Couper";
            case ACT_PASTE:
                return "Coller";
            case ACT_SELECT_ALL:
                return selectAllLabel;
            default:
                return hostIndex >= 0 && hostIndex < hostActions.size()
                        ? hostActions.get(hostIndex).label() : "";
        }
    }

    /** Une pastille PLAINE (celle de la référence) : son libellé au centre de sa
     * respiration — ARMÉE, elle se teinte (fond d'accent, libellé à
     * l'accent) ; la CASCADE d'entrée y monte (fondu + 5 dp). */
    private float drawChip(Canvas canvas, int[] entry, int index, float left,
            float top, float baseline, float cy) {
        int hostIndex = entry.length > 2 ? entry[2] : -1;
        String label = labelOf(entry[0], hostIndex);
        float labelW = textPaint.measureText(label);
        float chipW = 2.0f * dp(PAD_X_DP) + labelW;
        float pillH = pillHeight();
        int hit = entry[0] == ACT_HOST
                ? ACT_HOST_BASE + (entry.length > 2 ? entry[2] : 0) : entry[0];
        float enter = entranceAt(SystemClock.uptimeMillis(), index);
        if (enter <= 0.0f) {
            return left + chipW + dp(GAP_DP);
        }
        int save = canvas.save();
        if (enter < 1.0f) {
            // LA CASCADE : la pastille naît en dessous et remonte (5 dp)
            canvas.translate(0.0f, (1.0f - enter) * dp(ITEM_RISE_DP));
            int alpha = (int) (255.0f * enter);
            canvas.saveLayerAlpha(left, top, left + chipW + dp(GAP_DP),
                    top + pillH, Math.max(0, Math.min(255, alpha)));
        }
        if (hit != NO_HIT && hit == armedHit) {
            // LA PASTILLE ARMÉE (le retour du doigt se voit — la référence
            // y pose son primaryContainer)
            canvas.drawRoundRect(left, top, left + chipW, top + pillH,
                    pillH / 2.0f, pillH / 2.0f, pressPaint);
        }
        int ink = textPaint.getColor();
        if (hit != NO_HIT && hit == armedHit) {
            textPaint.setColor(style.accentArgb());
        }
        canvas.drawText(label, left + (chipW - labelW) / 2.0f, baseline, textPaint);
        textPaint.setColor(ink);
        if (enter < 1.0f) {
            canvas.restore();
        }
        canvas.restore();
        return left + chipW + dp(GAP_DP);
    }

    /** L'icône « i » de documentation : le cercle cerclé, la lettre au centre — ARMÉE, à l'accent. */
    private void drawDocsIcon(Canvas canvas, float left, float cy) {
        float cx = left + iconWidth() / 2.0f;
        int stroke = glyphPaint.getAlpha();
        if (armedHit == ICON_DOCS) {
            glyphPaint.setColor(style.accentArgb());
        }
        glyphPaint.setStrokeWidth(1.1f * density);
        canvas.drawCircle(cx, cy, 8.0f * density, glyphPaint);
        float letterSize = textPaint.getTextSize();
        int ink = textPaint.getColor();
        if (armedHit == ICON_DOCS) {
            textPaint.setColor(style.accentArgb());
        }
        textPaint.setTextSize(12.0f * density * style.fontScale());
        canvas.drawText("i", cx - textPaint.measureText("i") / 2.0f,
                cy + textPaint.measureText("i") * 0.35f, textPaint);
        textPaint.setTextSize(letterSize);
        textPaint.setColor(ink);
        glyphPaint.setColor(style.secondaryArgb());
        glyphPaint.setAlpha(stroke);
        glyphPaint.setStrokeWidth(1.4f * density);
    }

    /** La puce « ⋯ » de débordement : trois points à l'encre atténuée — ARMÉS, à l'accent. */
    private void drawOverflowPuce(Canvas canvas, float left, float cy) {
        float cx = left + iconWidth() / 2.0f;
        if (armedHit == ICON_OVERFLOW) {
            glyphPaint.setColor(style.accentArgb());
        }
        for (int dot = 0; dot < 3; dot++) {
            float dotY = cy + (dot - 1) * 4.0f * density;
            canvas.drawCircle(cx, dotY, 1.8f * density, glyphPaint);
        }
        glyphPaint.setColor(style.secondaryArgb());
    }

    /**
     * La largeur du contenu : les pastilles respirées, leur écart, le
     * filet, les deux icônes.
     */
    private float measuredWidth() {
        float width = 2.0f * dp(PAD_INNER_DP);
        for (int[] entry : entries) {
            width += 2.0f * dp(PAD_X_DP)
                    + textPaint.measureText(labelOf(entry[0],
                            entry.length > 2 ? entry[2] : -1)) + dp(GAP_DP);
        }
        return width + dp(RULE_DP) + 2.0f * iconWidth() + dp(GAP_DP);
    }

    /**
     * L'aire touchée à l'abscisse : la pastille qui la porte (celle
     * de l'hôte y rend son index), l'icône documentation ou la puce
     * de débordement, -1 si le doigt tombe hors des zones.
     */
    private int areaAt(float x) {
        float cursor = poseX + dp(PAD_INNER_DP);
        for (int[] entry : entries) {
            int hostIndex = entry.length > 2 ? entry[2] : -1;
            float chipW = 2.0f * dp(PAD_X_DP)
                    + textPaint.measureText(labelOf(entry[0], hostIndex));
            if (x >= cursor && x < cursor + chipW + dp(GAP_DP)) {
                return entry[0] == ACT_HOST
                        ? ACT_HOST_BASE + (entry.length > 2 ? entry[2] : 0)
                        : entry[0];
            }
            cursor += chipW + dp(GAP_DP);
        }
        float iconsStart = cursor + dp(GAP_DP) + dp(RULE_DP);
        if (x >= iconsStart && x < iconsStart + iconWidth()) {
            return ICON_DOCS;
        }
        float puceStart = iconsStart + iconWidth();
        if (x >= puceStart && x < puceStart + iconWidth()) {
            return ICON_OVERFLOW;
        }
        return NO_HIT;
    }

    /** L'abscisse du centre d'une pastille. */
    private float chipCenterX(int[] entry) {
        float cursor = poseX + dp(PAD_INNER_DP);
        for (int[] other : entries) {
            float chipW = 2.0f * dp(PAD_X_DP)
                    + textPaint.measureText(labelOf(other[0],
                            other.length > 2 ? other[2] : -1));
            if (other == entry) {
                return cursor + chipW / 2.0f;
            }
            cursor += chipW + dp(GAP_DP);
        }
        return -1.0f;
    }

    private float dp(int value) {
        return value * density;
    }
}
