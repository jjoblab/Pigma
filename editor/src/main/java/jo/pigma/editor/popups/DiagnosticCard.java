package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte de diagnostic, DESSINÉE DANS LA VUE : les erreurs et les
 * avertissements d'une LIGNE — l'icône de sévérité (le rond rouge
 * barré de l'erreur, le triangle ambre de l'avertissement, le rond
 * bleu de l'information) à gauche, le message replié à la largeur à
 * droite, coiffés d'un titre (« Diagnostics · ligne N ») et comptés
 * au pied de carte. La carte se pose SOUS la ligne touchée (au-dessus
 * sans la place), bornée aux murs de la vue ; le fond translucide et
 * la taille viennent du style posé par l'hôte.
 *
 * <p>La carte vit de {@link ListCard} (R-F du rapport des popups —
 * la migration une carte à la fois) : la pose et les murs de
 * {@link CardBase}, la fenêtre de rangées et la barre de défilement
 * de la base de liste ; son étage des correctifs y paie sa hauteur
 * et sa largeur.</p>
 *
 * <p>La carte ne prend jamais le focus ; le doigt qui tombe sur
 * une rangée ou l'étage des correctifs S'ARME, le relâchement sans
 * traîne la referme (le message se lit) ou joue le correctif armé
 * (le retour du terrain : la carte se fermait au DOWN — sa liste
 * défilante ne se défilait jamais) ; la traîne au-delà du seuil
 * DÉFILE la fenêtre de rangées à la place. Hors d'elle le geste
 * poursuit sa vie vers l'éditeur, qui y range la carte (un nouvel
 * appui la ferme).</p>
 *
 * <p>La naissance y vit en POP (la leçon de la référence, étudiée
 * dans {@code docs/etude-codeassist.md} : sa popup d'erreur y
 * apparaît par un ressort — l'échelle part de 0,96, la carte monte
 * de 5 dp, l'opacité suit) — l'entrée d'une carte fermée y joue,
 * la carte qui se REMPLIT (les correctifs du serveur arrivent)
 * reste posée.</p>
 */
public final class DiagnosticCard extends ListCard {

    /** La sévérité d'une erreur (le rond rouge barré). */
    public static final int SEVERITY_ERROR = 1;

    /** La sévérité d'un avertissement (le triangle ambre). */
    public static final int SEVERITY_WARNING = 2;

    /** La sévérité d'une information (le rond bleu). */
    public static final int SEVERITY_INFO = 3;

    /** Le plafond de rangées visibles (la fenêtre défile au-delà). */
    private static final int MAX_VISIBLE_ROWS = 8;

    /** La respiration intérieure de la carte (dp). */
    private static final int PAD_DP = 6;

    /** La hauteur du pied de carte (dp). */
    private static final int FOOTER_DP = 30;

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart entre la ligne et la carte (dp). */
    private static final int GAP_DP = 4;

    /** La largeur d'une icône de sévérité (dp). */
    private static final int ICON_DP = 22;

    /** Le titre de l'étage des correctifs. */
    private static final String FIXES_TITLE = "Correctifs";

    /** Le plafond de lignes d'un message replié (au-delà : « … »). */
    private static final int MAX_MESSAGE_LINES = 8;

    /** La respiration verticale d'une rangée de diagnostic (dp). */
    private static final int ROW_PAD_DP = 8;

    /** La hauteur de l'en-tête de l'étage des correctifs (dp). */
    private static final int FIX_HEADER_DP = 22;

    /**
     * Un diagnostic d'une ligne : sa sévérité, son message — et les
     * CORRECTIFS proposés (la leçon de la référence : sa popup
     * d'erreur porte le message ET ses correctifs DANS la même
     * carte, l'ampoule n'y est qu'un autre chemin). Le correctif
     * porte son action (l'exécuter referme la carte).
     */
    public record Entry(int severity, String message,
            List<Fix> fixes) {

        /**
         * Un diagnostic sans correctif (la forme courte).
         *
         * @param severity la sévérité, une des constantes SEVERITY_
         * @param message  le message, jamais vide
         */
        public Entry(int severity, String message) {
            this(severity, message, List.of());
        }
    }

    /**
     * Un correctif du diagnostic : son titre, son exécution et son
     * glyphe éventuel (l'ampoule par défaut — le COLIS du correctif
     * de dépendance s'y distingue : la flèche basse qui dit le
     * téléchargement).
     *
     * @param title  le libellé du correctif
     * @param action l'exécution au toucher
     * @param glyph  le glyphe du correctif ({@code null} : l'ampoule)
     */
    public record Fix(String title, Runnable action,
            QuickActionCard.Glyph glyph) {

        /** Un correctif à l'ampoule (la forme courte). */
        public Fix(String title, Runnable action) {
            this(title, action, null);
        }
    }

    /** Les diagnostics vivants de la ligne ancrée (vide : la carte se range). */
    private List<Entry> entries = List.of();

    /** Le bas de l'étage des correctifs (le toucher y vise). */
    private float fixesBottom;

    /** Le correctif ARMÉ au doigt (son indice dans les correctifs
     * vivants, -1 : rien d'armé — le relâchement sans traîne le
     * joue). */
    private int armedFix = -1;

    /** La carte a-t-elle pris le DOWN (le relâchement n'agit que
     * sur le geste qui lui appartient — les cartes sœurs jouent au
     * relâchement pareillement). */
    private boolean armedTouch;

    /** La ligne ancrée (les touches s'y adressent). */
    private int line;

    /** Le bas des rangées de messages (l'étage des correctifs y naît). */
    private float rowsBottomCached;

    /** La hauteur UNIFORME d'une rangée à la dernière pose (px — 0 : pas encore posée). */
    private float laidRowHeight;

    /** Les lignes repliées de chaque diagnostic à la dernière pose. */
    private List<List<String>> laidLines = List.of();

    /** Le libellé de sévérité (gras, teinté). */
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'en-tête de l'étage des correctifs. */
    private final Paint fixHeaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrollbarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'icône de sévérité au trait (la référence) — rouge, ambre,
     * accent — la gouttière et la pastille la portent pareillement. */
    private final SeverityIcon severityIcon = new SeverityIcon();

    /** Le pop d'entrée de la carte (la référence : échelle 0,96,
     * montée de 5 dp, fondu — le ressort y joue à l'ouverture). */
    private final PopupAnimation animation = new PopupAnimation();

    /** L'ampoule d'un correctif (l'étage des correctifs la porte) — au
     * trait à l'accent, comme la référence. */
    private final Paint fixPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le titre d'un correctif (l'encre d'action de la référence). */
    private final Paint fixTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Une carte neuve, ses pinceaux au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public DiagnosticCard(float density) {
        super(density);
        applyStyle();
    }

    /** Reconfigure les pinceaux au style courant. */
    @Override
    protected void applyStyle() {
        cardPaint.setColor(style.backgroundArgb());
        borderPaint.setColor(style.borderArgb());
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.0f);
        headerPaint.setColor(style.accentArgb());
        headerPaint.setTextSize(style.secondarySizeSp() * density * style.fontScale());
        headerPaint.setFakeBoldText(true);
        textPaint.setColor(style.textArgb());
        textPaint.setTextSize((style.textSizeSp() - 1.0f) * density * style.fontScale());
        footerPaint.setColor(style.secondaryArgb());
        footerPaint.setTextSize((style.secondarySizeSp() - 2.0f) * density * style.fontScale());
        rulePaint.setColor(style.borderArgb());
        severityIcon.setStyle(style);
        fixPaint.setColor(style.accentArgb());
        fixPaint.setStyle(Paint.Style.STROKE);
        fixPaint.setStrokeCap(Paint.Cap.ROUND);
        fixPaint.setStrokeWidth(1.4f * density);
        fixTextPaint.setColor(style.accentArgb());
        fixTextPaint.setTextSize((style.textSizeSp() - 2.0f) * density * style.fontScale());
        labelPaint.setTextSize((style.secondarySizeSp() - 1.0f) * density * style.fontScale());
        labelPaint.setFakeBoldText(true);
        fixHeaderPaint.setColor(style.secondaryArgb());
        fixHeaderPaint.setTextSize((style.secondarySizeSp() - 2.0f) * density * style.fontScale());
        fixHeaderPaint.setFakeBoldText(true);
        scrollbarPaint.setColor(0x66B5B5B5);
    }

    /**
     * Ouvre la carte sur les diagnostics d'une ligne — la liste vide
     * range la carte. La NAISSANCE se joue en pop (l'échelle et la
     * montée de la référence) : une carte DÉJÀ VIVANTE qui se
     * re-remplit — les correctifs du serveur qui arrivent — reste
     * POSE, sans rejouer le ressort.
     *
     * @param shownLine la ligne ancrée
     * @param items     les diagnostics de la ligne, jamais null
     */
    public void open(int shownLine, List<Entry> items) {
        List<Entry> alive = new ArrayList<>();
        for (Entry item : items) {
            if (item != null && item.message() != null
                    && !item.message().isEmpty()) {
                alive.add(item);
            }
        }
        boolean wasShown = isShown();
        entries = List.copyOf(alive);
        line = shownLine;
        topRow = 0;
        if (isShown() && !wasShown) {
            animation.open();
        }
    }

    /** Ramasse les restes de la fermeture. */
    @Override
    protected void onClosed() {
        entries = List.of();
        line = -1;
        topRow = 0;
        visibleRows = 0;
        armedFix = -1;
        armedTouch = false;
        laidRowHeight = 0.0f;
        laidLines = List.of();
    }

    /**
     * L'animation d'entrée vit-elle (la vue y réclame la trame
     * suivante tant que le ressort joue).
     */
    public boolean isAnimating() {
        return animation.isRunning();
    }

    /** La carte vit de ses entrées (vide : elle se range). */
    @Override
    public boolean isShown() {
        return !entries.isEmpty();
    }

    /** Les diagnostics vivants (le harnais les lit). */
    public List<Entry> entries() {
        return entries;
    }

    /** La ligne ancrée, -1 quand la carte se range. */
    public int line() {
        return isShown() ? line : -1;
    }

    /**
     * Le doigt tombé sur la carte lui appartient : la rangée ou
     * l'étage des correctifs S'ARME (le relâchement sans traîne y
     * jouera — la rangée referme la carte, le correctif s'exécute
     * et la referme) ; le reste de la carte s'arme pareillement (le
     * relâchement referme, le message se lit) ; LA TRAÎNE au-delà
     * du seuil défile la fenêtre à la place (le retour du terrain :
     * la carte se fermait au DOWN, sa liste ne se défilait jamais).
     * Hors de la carte : faux — le geste poursuit sa vie vers
     * l'éditeur.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la carte a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!isShown() || !contains(x, y)) {
            return false;
        }
        armedTouch = true;
        // L'ÉTAGE DES CORRECTIFS s'arme au doigt (la leçon de la
        // référence : le correctif de sa popup s'applique au clic —
        // « Import class » y insère l'import) : le relâchement sans
        // traîne l'exécutera et rangera la carte
        armedFix = -1;
        if (!fixes().isEmpty() && y >= rowsBottomCached
                && y < fixesBottom) {
            float at = rowsBottomCached + dp(3) + dp(FIX_HEADER_DP);
            int index = 0;
            for (Fix fix : fixes()) {
                if (y >= at && y < at + fixRowHeight()) {
                    armedFix = index;
                    break;
                }
                at += fixRowHeight();
                index++;
            }
        }
        return true;
    }

    /**
     * Le relâchement du geste ARMÉ : le correctif armé s'EXÉCUTE et
     * la carte se range, le geste armé sans correctif la referme
     * (le message se lit) ; un relâchement qui ne lui appartient
     * pas n'y touche pas.
     *
     * @return vrai quand la carte a pris son relâchement
     */
    public boolean onRelease() {
        if (!armedTouch) {
            return false;
        }
        armedTouch = false;
        List<Fix> fixes = fixes();
        Fix chosen = armedFix >= 0 && armedFix < fixes.size()
                ? fixes.get(armedFix) : null;
        armedFix = -1;
        close();
        if (chosen != null) {
            chosen.action().run();
        }
        return true;
    }

    /** Les correctifs de la carte (les diagnostics les portent). */
    public List<Fix> fixes() {
        List<Fix> found = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.fixes() != null) {
                found.addAll(entry.fixes());
            }
        }
        return found;
    }

    /** La hauteur d'une rangée de correctif (le doigt y vise large). */
    private float fixRowHeight() {
        return dp(style.rowHeightDp() - 10) * style.fontScale();
    }

    /**
     * Une rangée de correctif : la petite ampoule AU TRAIT à la
     * COLONNE FIXE des icônes (le retour du terrain : elle vivait à
     * l'ABSCISSE DU CENTRE VERTICAL de sa rangée — elle dérivait à
     * chaque rangée, hors du cadre), le titre à l'accent.
     */
    private void drawFix(Canvas canvas, Fix fix, float top) {
        float rowH = fixRowHeight();
        float cy = top + rowH / 2.0f;
        float baseline = top + rowH * 0.68f;
        // la COLONNE DES ICÔNES — LA MÊME pour les messages et les
        // correctifs (le correctif se lit du même œil que le message
        // qu'il corrige), FIXE dans le cadre
        float ix = poseX + dp(14) + dp(ICON_DP) / 2.0f;
        float side = dp(ICON_DP) * 0.72f;
        // l'ampoule au trait (le glyphe partagé — la pastille du tap
        // porte LA MÊME au-dessus du mot, le retour du terrain) : le
        // corps en cercle, le culot en deux barres ; le COLIS du
        // correctif de dépendance la remplace (la flèche basse dit
        // le téléchargement de l'artefact manquant)
        if (fix.glyph() == null) {
            BulbIcon.draw(canvas, fixPaint, ix, cy, side);
        } else {
            ActionGlyphs.draw(canvas, fix.glyph(), fixPaint, ix, cy, side);
        }
        // le titre du correctif RESTE DANS LE CADRE (le retour du
        // terrain : il y débordait) : la largeur disponible se mesure
        // au pinceau du correctif, l'ellipsize coupe à l'excédent,
        // jamais au-delà du mur. L'étiquette vit ENTIÈRE au correctif
        // — le correctif du serveur dit « Corriger : … », la rangée de
        // l'assistant dit ce qu'elle fait
        float available = Math.max(0.0f, poseX + cardW - dp(14)
                - (poseX + dp(14) + dp(ICON_DP) + dp(8)));
        String title = ellipsizeHead(fix.title(), fixTextPaint,
                available);
        canvas.drawText(title, poseX + dp(14) + dp(ICON_DP) + dp(8),
                baseline, fixTextPaint);
    }

    /**
     * Dessine la carte : la pose se recalcule d'abord — sous la ligne
     * ancrée (au-dessus sans la place) —, puis le titre coiffant les
     * rangées (l'icône de sévérité, le message replié), la barre de
     * défilement si la fenêtre cache des rangées, le pied qui compte.
     * La NAISSANCE s'y joue : l'échelle part de 0,96 au CENTRE de la
     * carte, la montée de 5 dp, le fondu — le pop d'entrée de la
     * référence.
     *
     * @param canvas      le canevas de la vue
     * @param anchorTop   le bord haut de la ligne ancrée (px, vue)
     * @param anchorBottom le bord bas de la ligne ancrée (px, vue)
     * @param metrics     la géométrie courante de la vue
     */
    public void draw(Canvas canvas, float anchorTop, float anchorBottom,
            PopupMetrics metrics) {
        if (entries.isEmpty()) {
            cardH = 0.0f;
            return;
        }
        place(anchorTop, anchorBottom, metrics);
        // le pop d'entrée (la référence) : montée, échelle au centre,
        // fondu — la carte pose, ferme
        float alpha = animation.alphaFactor();
        float scale = animation.scaleFactor();
        int save = canvas.save();
        canvas.translate(0.0f, animation.shiftPx(density));
        if (scale != 1.0f) {
            float pivotX = poseX + cardW / 2.0f;
            float pivotY = poseY + cardH / 2.0f;
            canvas.translate(pivotX, pivotY);
            canvas.scale(scale, scale);
            canvas.translate(-pivotX, -pivotY);
        }
        canvas.saveLayerAlpha(poseX - dp(2), poseY - dp(2),
                poseX + cardW + dp(2), poseY + cardH + dp(2),
                Math.max(0, Math.min(255,
                        (int) (alpha * 255.0f))));
        float radius = dp(style.cornerRadiusDp());
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        float rowH = rowHeight();
        float headerH = dp(style.headerHeightDp()) * style.fontScale();
        float rowsTop = poseY + padY();
        float headerBaseline = rowsTop + headerH * 0.72f;
        canvas.drawText(strings.diagnosticsAt(line),
                poseX + dp(14), headerBaseline, headerPaint);
        canvas.drawLine(poseX + dp(12), rowsTop + headerH - dp(2),
                poseX + cardW - dp(12), rowsTop + headerH - dp(2), rulePaint);
        // LES ÉTAGES (la leçon de la référence : sa popup d'erreur
        // montre le message, PUIS ses correctifs — un filet les
        // sépare, les correctifs s'exécutent au doigt) : les
        // messages d'abord, le filet, les correctifs ensuite
        float rowsBottom = rowsTop + headerH + visibleRows * rowH;
        rowsBottomCached = rowsBottom;
        for (int at = topRow; at < topRow + visibleRows
                && at < entries.size(); at++) {
            float top = rowsTop + headerH + (at - topRow) * rowH;
            drawEntry(canvas, entries.get(at), at, top);
        }
        float fixesTop = rowsBottom;
        if (!fixes().isEmpty()) {
            canvas.drawLine(poseX + dp(12), fixesTop,
                    poseX + cardW - dp(12), fixesTop, rulePaint);
            canvas.drawText(FIXES_TITLE, poseX + dp(14),
                    fixesTop + dp(3) + dp(FIX_HEADER_DP) * 0.72f,
                    fixHeaderPaint);
            float at = fixesTop + dp(3) + dp(FIX_HEADER_DP);
            for (Fix fix : fixes()) {
                drawFix(canvas, fix, at);
                at += fixRowHeight();
            }
            fixesBottom = at;
        } else {
            fixesBottom = fixesTop;
        }
        drawScrollbar(canvas, scrollbarPaint, rowsTop + headerH, rowsBottom,
                poseX + cardW - dp(5));
        drawFooter(canvas, Math.max(rowsBottom, fixesBottom));
        canvas.restore();
        canvas.restore();
    }

    /**
     * L'ordonnée du centre d'une rangée (le harnais y vise le doigt).
     *
     * @param index l'index du diagnostic
     * @return l'ordonnée du centre, -1 hors carte ou hors fenêtre
     */
    public float rowCenterY(int index) {
        if (!isShown() || index < topRow || index >= topRow + visibleRows) {
            return -1.0f;
        }
        return poseY + padY() + dp(style.headerHeightDp()) * style.fontScale()
                + (index - topRow + 0.5f) * rowHeight();
    }

    /**
     * Pose la carte sous la ligne ancrée (au-dessus sans la place,
     * jamais sur elle), le bord gauche de la ligne borné aux murs ;
     * la fenêtre se resserre à ce que la vue tient, au plus
     * {@value #MAX_VISIBLE_ROWS} rangées.
     */
    private void place(float anchorTop, float anchorBottom, PopupMetrics metrics) {
        float margin = dp(MARGIN_DP);
        // LA CARTE PLUS LARGE (le retour du terrain : les détails des
        // erreurs s'y lisaient à l'étroit) : le plancher et le plafond
        // du style, sans l'amortissement d'avant
        cardW = clampWidth(measuredWidth(), style.minCardWidthDp() - 40,
                style.maxCardWidthDp(), margin, metrics);
        // l'étage des correctifs PAIE sa hauteur (la carte qui le
        // porte se pose plus haute — le pied compte les deux étages)
        int fixCount = fixes().size();
        float fixesHeight = fixCount == 0 ? 0.0f
                : dp(3) + dp(FIX_HEADER_DP) + fixCount * fixRowHeight() + dp(3);
        float fixedHeight = 2 * padY() + dp(style.headerHeightDp()) * style.fontScale()
                + dp(FOOTER_DP) + fixesHeight;
        layoutRows(metrics.viewHeight() - 2 * margin - fixedHeight);
        visibleRows = fitRows(MAX_VISIBLE_ROWS, entries.size(),
                fixedHeight, rowHeight(), metrics.viewHeight(), margin);
        cardH = fixedHeight + visibleRows * rowHeight();
        placeY(anchorTop, anchorBottom, margin, dp(GAP_DP), cardH,
                metrics.viewHeight());
        placeX(margin, metrics);
    }

    /**
     * Replie le message de chaque diagnostic à la largeur de la carte
     * (au plus {@value #MAX_MESSAGE_LINES} lignes, la dernière se
     * termine par « … ») et fixe la hauteur UNIFORME des rangées : la
     * plus haute des rangées — la fenêtre de rangées, le défilement
     * et le toucher y gardent leur pas fixe.
     *
     * @param room la hauteur que la vue laisse aux rangées (px)
     */
    private void layoutRows(float room) {
        float textWidth = Math.max(dp(60),
                cardW - dp(ICON_DP) - 3 * dp(14) - dp(4));
        float lineH = messageLineHeight();
        float labelH = labelLineHeight();
        // le plafond de lignes que la vue tient pour UNE rangée au moins
        int cap = MAX_MESSAGE_LINES;
        float overhead = 2 * dp(ROW_PAD_DP) + labelH;
        while (cap > 2 && overhead + cap * lineH > room) {
            cap--;
        }
        List<List<String>> all = new ArrayList<>();
        int tallest = 1;
        for (Entry entry : entries) {
            List<String> lines = wrap(entry.message(), textWidth, cap);
            all.add(lines);
            tallest = Math.max(tallest, lines.size());
        }
        laidLines = all;
        laidRowHeight = Math.max(dp(style.rowHeightDp() - 8) * style.fontScale(),
                overhead + tallest * lineH);
    }

    /** La hauteur d'une ligne de message (px). */
    private float messageLineHeight() {
        return textPaint.getTextSize() * 1.25f + dp(2);
    }

    /** La hauteur de la ligne du libellé de sévérité (px). */
    private float labelLineHeight() {
        return labelPaint.getTextSize() * 1.3f + dp(2);
    }

    /**
     * Replie un texte à la largeur : aux sauts de ligne du message,
     * puis aux espaces (au caractère quand un mot dépasse la ligne) ;
     * le plafond coupe la queue, « … » la termine.
     */
    private List<String> wrap(String text, float width, int maxLines) {
        List<String> lines = new ArrayList<>();
        boolean cut = false;
        for (String paragraph : text.split("\\r?\\n")) {
            String rest = paragraph.strip();
            while (!rest.isEmpty()) {
                if (lines.size() >= maxLines) {
                    cut = true;
                    break;
                }
                if (textPaint.measureText(rest) <= width) {
                    lines.add(rest);
                    break;
                }
                int fit = textPaint.breakText(rest, true, width, null);
                if (fit <= 0) {
                    fit = 1;
                }
                int at = rest.lastIndexOf(' ', Math.min(fit, rest.length() - 1));
                if (at <= 0 || fit >= rest.length()) {
                    at = fit;
                }
                lines.add(rest.substring(0, at).stripTrailing());
                rest = rest.substring(at).stripLeading();
            }
            if (cut) {
                break;
            }
        }
        if (lines.isEmpty()) {
            lines.add("");
        }
        if (cut) {
            int last = lines.size() - 1;
            lines.set(last, ellipsizeTail(lines.get(last) + " \u2026",
                    textPaint, width));
        }
        return lines;
    }

    /** La hauteur d'une rangée : le style la porte, l'icône y respire. */
    @Override
    protected float rowHeight() {
        return laidRowHeight > 0.0f ? laidRowHeight
                : dp(style.rowHeightDp() - 8) * style.fontScale();
    }

    /** Le compte des rangées vivantes. */
    @Override
    protected int rowCount() {
        return entries.size();
    }

    /** La respiration intérieure (px). */
    private float padY() {
        return dp(PAD_DP);
    }

    /** La largeur qu'il faut pour le plus large message, respiré. */
    private float measuredWidth() {
        float widest = 0.0f;
        for (Entry entry : entries) {
            widest = Math.max(widest, textPaint.measureText(entry.message()));
        }
        // l'étage des correctifs PAIE sa largeur aussi (le titre y
        // respire, la carte l'englobe — le débordement y naissait :
        // la carte trop étroite pour son propre correctif)
        for (Fix fix : fixes()) {
            widest = Math.max(widest,
                    fixTextPaint.measureText(fix.title()));
        }
        return widest + dp(ICON_DP) + dp(16) + 2 * dp(14);
    }

    /**
     * Une rangée : l'icône de sévérité au trait, le libellé de
     * sévérité teinté (Erreur, Avertissement, Information) puis le
     * message replié sur ses lignes — un filet sépare deux rangées.
     */
    private void drawEntry(Canvas canvas, Entry entry, int index, float top) {
        float rowH = rowHeight();
        float padTop = dp(ROW_PAD_DP);
        float labelH = labelLineHeight();
        float iconCy = top + padTop + labelH / 2.0f;
        severityIcon.draw(canvas, entry.severity(),
                poseX + dp(14) + dp(ICON_DP) / 2.0f, iconCy, dp(ICON_DP) * 0.9f);
        float textX = poseX + dp(14) + dp(ICON_DP) + dp(8);
        labelPaint.setColor(severityIcon.inkOf(entry.severity()));
        canvas.drawText(severityLabel(entry.severity()), textX,
                top + padTop + labelH * 0.76f, labelPaint);
        List<String> lines = index < laidLines.size()
                ? laidLines.get(index) : List.of(entry.message());
        float lineH = messageLineHeight();
        float y = top + padTop + labelH;
        for (String text : lines) {
            canvas.drawText(text, textX, y + lineH * 0.78f, textPaint);
            y += lineH;
        }
        if (index < entries.size() - 1) {
            canvas.drawLine(poseX + dp(12), top + rowH - dp(0.5f),
                    poseX + cardW - dp(12), top + rowH - dp(0.5f), rulePaint);
        }
    }

    /** Le libellé de sévérité d'un diagnostic. */
    private static String severityLabel(int severity) {
        return switch (severity) {
            case SEVERITY_ERROR -> "Erreur";
            case SEVERITY_WARNING -> "Avertissement";
            default -> "Information";
        };
    }

    /** Le pied de carte : le compte des diagnostics de la ligne, par sévérité. */
    private void drawFooter(Canvas canvas, float footerTop) {
        float baseline = footerTop + dp(FOOTER_DP) * 0.66f;
        int errors = 0;
        int warnings = 0;
        int infos = 0;
        for (Entry entry : entries) {
            if (entry.severity() == SEVERITY_ERROR) {
                errors++;
            } else if (entry.severity() == SEVERITY_WARNING) {
                warnings++;
            } else {
                infos++;
            }
        }
        StringBuilder count = new StringBuilder();
        appendCount(count, errors, "erreur", "erreurs");
        appendCount(count, warnings, "avertissement", "avertissements");
        appendCount(count, infos, "information", "informations");
        canvas.drawText(count.toString(), poseX + dp(14), baseline, footerPaint);
        String hint = "toucher pour fermer";
        float hintW = footerPaint.measureText(hint);
        canvas.drawText(hint, poseX + cardW - dp(14) - hintW, baseline,
                footerPaint);
    }

    /** Ajoute « n mot » au compte du pied (rien quand n est nul). */
    private static void appendCount(StringBuilder out, int n, String one,
            String many) {
        if (n <= 0) {
            return;
        }
        if (out.length() > 0) {
            out.append(" \u00B7 ");
        }
        out.append(n).append(' ').append(n == 1 ? one : many);
    }
}
