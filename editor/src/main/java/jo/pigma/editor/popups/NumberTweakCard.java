package jo.pigma.editor.popups;

import jo.pigma.editor.input.LiteralTweak;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * LA PASTILLE D'AJUSTEMENT DU NOMBRE AU CARET : la rangée
 * « − » « la valeur et sa poignée » « + » vivant AU-DESSUS de la ligne
 * du littéral (dessous sans la place — jamais sur elle), ancrée au
 * bord GAUCHE du nombre, bornée au bord de la gouttière. Le cran
 * d'un bouton vaut UNE unité du dernier chiffre écrit ({@code 1.50}
 * : 0,01) et UNE édition annulable ; l'appui prolongé RÉPÈTE en
 * accélérant ; la poignée GLISSE à raison d'un cran par tranche de
 * 6 dp — la valeur de base du geste y demeure FIGÉE, tout le
 * glissement ne vaut qu'UNE unité d'annulation (le meneur du geste
 * ouvre et ferme le batch par {@link Edits#gestureBegins()} et
 * {@link Edits#gestureEnds()}).
 *
 * <p>La carte ne prend jamais le focus ; le remplacement se pose
 * par le meneur de l'hôte ({@link Edits#replace(int, int, String)}
 * — une édition ordinaire, donc l'avis du serveur, l'annulation et
 * la coloration y vivent normaux). Le curseur se RECALE à sa
 * position relative : devant le nombre il demeure devant, derrière
 * il demeure derrière ({@link #aimedCaret(int, int, int, int)}).</p>
 */
public final class NumberTweakCard extends CardBase {

    /** La hauteur de la rangée (dp) — la cible tactile y vit entière. */
    private static final int ROW_DP = 48;

    /** Le côté d'un bouton de cran (dp). */
    private static final int BUTTON_DP = 48;

    /** La largeur du milieu (la valeur et sa poignée, dp). */
    private static final int VALUE_DP = 104;

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart à la ligne du littéral (dp). */
    private static final int GAP_DP = 4;

    /** La tranche de glissement d'UN cran (dp). */
    private static final int STEP_DP = 6;

    /** Le délai de la première répétition d'un appui tenu (ms). */
    private static final long FIRST_REPEAT_MS = 350L;

    /** Le plancher de l'accélération de la répétition (ms). */
    private static final long FASTEST_REPEAT_MS = 60L;

    /** Le facteur d'accélération de la répétition (chaque cran le resserre). */
    private static final float REPEAT_ACCEL = 0.85f;

    /**
     * Le meneur des éditions de la pastille : le meneur de l'hôte y
     * vit (la vue porte l'écriture ordinaire et le recadrage du
     * curseur).
     */
    public interface Edits {

        /** Le geste multi-crans s'ouvre : le batch d'annulation s'y ouvre aussi. */
        void gestureBegins();

        /** Le geste se clôt : toutes ses éditions s'engagent en UNE unité. */
        void gestureEnds();

        /**
         * Le littéral se remplace par le texte frais.
         *
         * @param start le début de la plage remplacée
         * @param end   la fin de la plage remplacée
         * @param text  le texte de remplacement, jamais null
         */
        void replace(int start, int end, String text);
    }

    /** La zone armée par la descente du doigt. */
    public enum Zone {

        /** Aucune zone armée. */
        NONE,

        /** Le bouton du cran à la baisse. */
        MINUS,

        /** Le milieu : la valeur et sa poignée de glissement. */
        VALUE,

        /** Le bouton du cran à la hausse. */
        PLUS
    }

    /** Le littéral vivant (null : la carte ne vit pas). */
    private LiteralTweak.Number literal;

    /** La valeur COURANTE du littéral (le cran s'y chaîne, l'hôte la re-naît à sa pose). */
    private double value;

    /** Le texte montré au milieu (la valeur au format du littéral). */
    private String shownText = "";

    /** Le meneur des éditions de l'hôte. */
    private Edits edits;

    /** La zone armée par la descente du doigt. */
    private Zone armed = Zone.NONE;

    /** Le doigt est-il posé sur la carte ? */
    private boolean pressed;

    /** L'abscisse de la descente du doigt (px). */
    private float downX;

    /** Le glissement vit-il (le milieu saisi) ? */
    private boolean dragging;

    /** Le batch du glissement vit-il (ouvert au premier cran, fermé au clôt) ? */
    private boolean gestureOpen;

    /** La valeur FIGÉE au début du glissement. */
    private double dragBase;

    /** Les crans du glissement courants. */
    private int dragSteps;

    /** La répétition a-t-elle déjà posé un cran (l'UP ne rejoue pas) ? */
    private boolean repeatFired;

    /** Le nombre de répétitions posées (l'accélération s'y nourrit). */
    private int repeats;

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint armedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Une pastille neuve, ses pinceaux propres au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public NumberTweakCard(float density) {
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
        textPaint.setColor(style.textArgb());
        textPaint.setTextSize((style.textSizeSp() - 3.0f) * density
                * style.fontScale());
        glyphPaint.setColor(style.accentArgb());
        glyphPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStrokeCap(Paint.Cap.ROUND);
        glyphPaint.setStrokeWidth(1.8f * density);
        armedPaint.setColor(style.accentArgb());
        armedPaint.setAlpha(38);
    }

    /**
     * Branche le meneur des éditions de l'hôte.
     *
     * @param hostEdits le meneur, jamais null
     */
    public void bind(Edits hostEdits) {
        edits = hostEdits;
    }

    /**
     * Ouvre la pastille sur le littéral du curseur.
     *
     * @param atCaret le littéral ajustable, jamais null
     */
    public void open(LiteralTweak.Number atCaret) {
        literal = atCaret;
        value = atCaret.value();
        shownText = atCaret.format(atCaret.value());
        shown = true;
    }

    /**
     * La pastille suit son littéral REPOSÉ (l'édition d'un cran y
     * écrit un nombre neuf) : la valeur se relit, la carte vit.
     *
     * @param fresh le littéral frais sous le curseur
     */
    public void retarget(LiteralTweak.Number fresh) {
        if (fresh == null) {
            return;
        }
        literal = fresh;
        value = fresh.value();
        shownText = fresh.format(fresh.value());
    }

    /**
     * Ramasse les restes de la fermeture : un glissement vivant se
     * CLÔT (le batch ouvert se ferme — jamais de porte restée
     * béante), l'arme se range.
     */
    @Override
    protected void onClosed() {
        closeGesture();
        literal = null;
        shownText = "";
        armed = Zone.NONE;
        pressed = false;
        dragging = false;
    }

    /** Le littéral vivant (le harnais le lit). */
    public LiteralTweak.Number literal() {
        return literal;
    }

    /** Le glissement vit-il (le routage du geste s'y oriente) ? */
    public boolean dragging() {
        return dragging;
    }

    /** La zone armée vit-elle sur un bouton de cran ? */
    public boolean onStepButton() {
        return pressed && (armed == Zone.MINUS || armed == Zone.PLUS);
    }

    /**
     * La descente du doigt arme sa zone : un bouton s'arme (l'UP y
     * posera son cran, la répétition s'y nourrit), le milieu s'arme
     * en POIGNÉE (le glissement y naît, sa valeur de base y gèle).
     * Hors de la carte : faux — le geste poursuit sa vie vers
     * l'éditeur.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la pastille a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!isShown() || !contains(x, y) || literal == null) {
            return false;
        }
        pressed = true;
        downX = x;
        armed = zoneAt(x);
        repeatFired = false;
        repeats = 0;
        if (armed == Zone.VALUE) {
            dragging = true;
            dragBase = value;
            dragSteps = 0;
        }
        return true;
    }

    /**
     * La traîne du doigt sur la POIGNÉE : une tranche de
     * {@value #STEP_DP} dp vaut UN cran, la valeur de base demeure
     * FIGÉE (le cran se compte depuis la descente, jamais depuis la
     * valeur courante) ; le cran nouveau se POSE aussitôt (l'édition
     * ordinaire du meneur — le texte vit sous le doigt).
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @return vrai quand la pastille a bougé (le redessin se demande)
     */
    public boolean onMove(float x) {
        if (!isShown() || !pressed || armed != Zone.VALUE || literal == null) {
            return false;
        }
        float unit = dp(STEP_DP);
        if (unit <= 0.0f) {
            return false;
        }
        int steps = Math.round((x - downX) / unit);
        if (steps == dragSteps) {
            return false;
        }
        dragSteps = steps;
        applyDrag();
        return true;
    }

    /**
     * Le relâchement joue la zone armée : un BOUTON pose son cran
     * (UNE édition annulable — sauf si la répétition l'a déjà posé),
     * la POIGNÉE clôt son geste (le batch s'engage en UNE unité
     * d'annulation).
     *
     * @return vrai quand la pastille a pris le relâchement
     */
    public boolean onRelease() {
        if (!pressed) {
            return false;
        }
        pressed = false;
        Zone played = armed;
        armed = Zone.NONE;
        if (played == Zone.VALUE) {
            closeGesture();
            return true;
        }
        if (played == Zone.MINUS || played == Zone.PLUS) {
            if (!repeatFired) {
                step(played == Zone.PLUS ? 1 : -1);
            }
            repeatFired = false;
            repeats = 0;
            return true;
        }
        return false;
    }

    /**
     * Le geste se range SANS jouer (l'annulation du parent, la carte
     * qui meurt) : le batch vivant se clôt — jamais de porte
     * béante.
     */
    public void onCancel() {
        pressed = false;
        armed = Zone.NONE;
        repeatFired = false;
        repeats = 0;
        closeGesture();
    }

    /**
     * La RÉPÉTITION de l'appui tenu : un cran de plus se pose (le
     * meneur du clavier y appelle à son rythme).
     *
     * @return vrai quand le cran s'est posé (la répétition poursuit)
     */
    public boolean repeatTick() {
        if (!onStepButton() || literal == null) {
            return false;
        }
        step(armed == Zone.PLUS ? 1 : -1);
        repeatFired = true;
        repeats++;
        return true;
    }

    /**
     * Le délai de la première répétition (ms) — l'appui tenu s'y
     * arme.
     */
    public long firstRepeatDelay() {
        return FIRST_REPEAT_MS;
    }

    /**
     * Le délai de la répétition SUIVANTE (ms) : chaque cran posé le
     * resserre (l'accélération progressive), au plancher il demeure.
     */
    public long nextRepeatDelay() {
        long delay = FIRST_REPEAT_MS;
        for (int at = 0; at < repeats; at++) {
            delay = (long) (delay * REPEAT_ACCEL);
            if (delay <= FASTEST_REPEAT_MS) {
                return FASTEST_REPEAT_MS;
            }
        }
        return Math.max(FASTEST_REPEAT_MS, delay);
    }

    /**
     * LE RECALAGE DU CURSEUR : sa position RELATIVE au littéral
     * remplacé demeure — devant le nombre il reste devant, derrière
     * il reste derrière, dedans il se borne au texte neuf.
     *
     * @param caret     le curseur d'avant l'édition
     * @param start     le début du littéral remplacé
     * @param oldEnd    la fin du littéral remplacé
     * @param newLength la longueur du texte posé
     * @return la position recalée
     */
    public static int aimedCaret(int caret, int start, int oldEnd,
            int newLength) {
        int at = caret - start;
        if (at <= 0) {
            return start;
        }
        if (at >= oldEnd - start) {
            return start + newLength;
        }
        return start + Math.min(at, newLength);
    }

    /**
     * Dessine la pastille : la pose se recalcule d'abord —
     * AU-DESSUS de la ligne du littéral (dessous sans la place —
     * jamais sur elle), ancrée au bord gauche du nombre — puis la
     * rangée entière (le cran à la baisse, la valeur et sa poignée,
     * le cran à la hausse).
     *
     * @param canvas       le canevas de la vue
     * @param anchorTop    le bord haut de la ligne du littéral (px, vue)
     * @param anchorBottom le bord bas de la ligne du littéral (px, vue)
     * @param anchorX      le bord gauche du littéral (px, vue)
     * @param metrics      la géométrie courante de la vue
     */
    public void draw(Canvas canvas, float anchorTop, float anchorBottom,
            float anchorX, PopupMetrics metrics) {
        if (!isShown() || literal == null) {
            cardH = 0.0f;
            return;
        }
        place(anchorTop, anchorBottom, anchorX, metrics);
        float radius = dp(style.cornerRadiusDp());
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        float buttonW = buttonW();
        float cy = poseY + cardH / 2.0f;
        // la teinte d'accent pose le bouton ARMÉ (le doigt s'y voit)
        if (pressed && armed == Zone.MINUS) {
            canvas.drawRect(poseX, poseY + 1.0f, poseX + buttonW,
                    poseY + cardH - 1.0f, armedPaint);
        }
        if (pressed && armed == Zone.PLUS) {
            canvas.drawRect(poseX + cardW - buttonW, poseY + 1.0f,
                    poseX + cardW, poseY + cardH - 1.0f, armedPaint);
        }
        // LE CRAN À LA BAISSE : le trait horizontal
        float minusCx = poseX + buttonW / 2.0f;
        canvas.drawLine(minusCx - dp(8), cy, minusCx + dp(8), cy, glyphPaint);
        // LE CRAN À LA HAUSSE : la croix
        float plusCx = poseX + cardW - buttonW / 2.0f;
        canvas.drawLine(plusCx - dp(8), cy, plusCx + dp(8), cy, glyphPaint);
        canvas.drawLine(plusCx, cy - dp(8), plusCx, cy + dp(8), glyphPaint);
        // LA VALEUR et sa poignée : les chevrons la serrent, le
        // glissement s'y lit
        float valueX = poseX + buttonW;
        float valueW = cardW - 2.0f * buttonW;
        drawChevron(canvas, valueX + dp(12), cy, true, glyphPaint);
        drawChevron(canvas, valueX + valueW - dp(12), cy, false, glyphPaint);
        float room = valueW - 2.0f * dp(26);
        String painted = ellipsizeTail(shownText, textPaint, room);
        canvas.drawText(painted, valueX + (valueW
                - textPaint.measureText(painted)) / 2.0f,
                poseY + cardH * 0.62f, textPaint);
    }

    /** La zone armée par l'abscisse du doigt. */
    private Zone zoneAt(float x) {
        float buttonW = buttonW();
        if (x < poseX + buttonW) {
            return Zone.MINUS;
        }
        if (x >= poseX + cardW - buttonW) {
            return Zone.PLUS;
        }
        return Zone.VALUE;
    }

    /** La largeur d'un bouton de cran (px). */
    private float buttonW() {
        return dp(BUTTON_DP) * style.fontScale();
    }

    /** Le cran se pose par le meneur de l'hôte (la valeur s'y chaîne). */
    private void step(int direction) {
        if (literal == null || edits == null) {
            return;
        }
        value = value + direction * literal.step();
        String text = literal.format(value);
        edits.replace(literal.start(), literal.end(), text);
    }

    /** Le cran du glissement se pose (la valeur de base demeurant figée). */
    private void applyDrag() {
        if (literal == null || edits == null) {
            return;
        }
        // le batch du geste s'ouvre au PREMIER cran (un glissement
        // sans cran ne vaut aucune unité)
        if (!gestureOpen) {
            gestureOpen = true;
            edits.gestureBegins();
        }
        String text = literal.format(dragBase + dragSteps * literal.step());
        shownText = text;
        edits.replace(literal.start(), literal.end(), text);
    }

    /** Le geste de glissement se clôt (le batch s'engage). */
    private void closeGesture() {
        if (dragging || gestureOpen) {
            dragging = false;
            gestureOpen = false;
            if (edits != null) {
                edits.gestureEnds();
            }
        }
    }

    /**
     * Pose la pastille AU-DESSUS de la ligne du littéral (dessous
     * sans la place — jamais sur elle), le bord gauche ancré au
     * nombre, borné aux murs de la vue (le bord gauche de la
     * gouttière demeure).
     */
    private void place(float anchorTop, float anchorBottom, float anchorX,
            PopupMetrics metrics) {
        float margin = dp(MARGIN_DP);
        cardH = dp(ROW_DP) * style.fontScale();
        cardW = clampWidth(dp(2 * BUTTON_DP + VALUE_DP),
                2 * BUTTON_DP + VALUE_DP, 2 * BUTTON_DP + VALUE_DP + 80,
                margin, metrics);
        float aboveBottom = anchorTop - dp(GAP_DP);
        if (aboveBottom - cardH >= margin) {
            poseY = aboveBottom - cardH;
        } else {
            poseY = Math.max(margin, Math.min(anchorBottom + dp(GAP_DP),
                    metrics.viewHeight() - cardH - margin));
        }
        poseX = Math.max(metrics.paddingLeft(),
                Math.min(anchorX, metrics.viewWidth() - cardW - margin));
        poseSettled();
    }

    /**
     * Le chevron de la poignée (le sens se pose par le bord visé) :
     * deux traits en biais, la pointe vers le bord.
     */
    private void drawChevron(Canvas canvas, float cx, float cy,
            boolean pointingLeft, Paint paint) {
        float s = dp(5);
        if (pointingLeft) {
            canvas.drawLine(cx + s / 2.0f, cy - s, cx - s / 2.0f, cy, paint);
            canvas.drawLine(cx - s / 2.0f, cy, cx + s / 2.0f, cy + s, paint);
        } else {
            canvas.drawLine(cx - s / 2.0f, cy - s, cx + s / 2.0f, cy, paint);
            canvas.drawLine(cx + s / 2.0f, cy, cx - s / 2.0f, cy + s, paint);
        }
    }
}
