package jo.pigma.editor.gutter;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import jo.pigma.editor.folding.FoldBounds;
import jo.pigma.editor.popups.PopupStyle;

/**
 * La RÉGLETTE DE STRUCTURE au bord droit (l'approche de l'éditeur de
 * référence : sa bande de défilement rapide y montre la structure du
 * document, pas sa photo) : le RAIL fin au bord, les GRADUATIONS des
 * déclarations le long (les types en long, les membres en court — la
 * structure se lit d'un coup d'œil), le POUCE qui cadre la fenêtre
 * courante. La bande N'APPARAÎT qu'au défilement (elle s'efface
 * d'elle-même un instant après — le document court ne la porte
 * jamais), le POUCE SEUL prend le doigt (le glissé y déplace la
 * fenêtre — le texte au bord du rail garde ses taps), et pendant le
 * glissé la BULLE nomme la déclaration atteinte (« Classe › méthode ·
 * 120 »).
 *
 * <p>La BARRE DES PASTILLES d'annulation/rétablissement demeure (la
 * demande d'origine : les deux boutons EN HAUT de la région, l'un à
 * côté de l'autre) — elle coiffe la bande, la réglette vit dessous.
 * La géométrie du pouce (le mapping rail-fenêtre et son inverse) et
 * les graduations (la lecture des bornes de plis) vivent en méthodes
 * PURES — la preuve s'y écrit sans le canevas.</p>
 */
public final class Minimap {

    /** La largeur de la bande (dp) — la zone tactile du pouce et des pastilles. */
    private static final int WIDTH_DP = 28;

    /** Le côté dessiné d'une pastille annuler/rétablir (dp) — deux
     * pastilles DE FRONT dans la bande. */
    private static final int BUTTON_DP = 28;

    /** L'écart entre les pastilles (dp). */
    private static final int BUTTON_GAP_DP = 4;

    /** La hauteur de la barre des pastilles (dp) — la barre COIFFE la
     * réglette, la réglette vit dessous. */
    private static final int BAR_DP = 56;

    /** La respiration de la barre (dp) — la zone tactile y déborde
     * du bouton dessiné (le doigt vise large). */
    private static final int BAR_PAD_DP = 4;

    /** L'écart du rail au bord droit (dp). */
    private static final int RAIL_INSET_DP = 4;

    /** La largeur du rail (dp). */
    private static final int RAIL_DP = 3;

    /** La longueur d'une graduation de TYPE (dp) — la classe, l'interface. */
    private static final int TICK_TYPE_DP = 12;

    /** La longueur d'une graduation de MEMBRE (dp) — la méthode, le champ. */
    private static final int TICK_MEMBER_DP = 7;

    /** L'épaisseur d'une graduation (dp). */
    private static final int TICK_THICK_DP = 2;

    /** La hauteur du pouce (dp) — une poignée de préhension (le cadre
     * proportionnel de la fenêtre s'y lit au mapping, pas à la taille). */
    private static final int THUMB_H_DP = 44;

    /** La largeur du pouce au repos (dp). */
    private static final int THUMB_W_DP = 4;

    /** La largeur du pouce tenu (dp) — la poignée s'épaissit au doigt. */
    private static final int THUMB_W_DRAG_DP = 7;

    /** La respiration du rail en tête de bande (dp) — sous la barre des pastilles. */
    private static final int INSET_TOP_DP = 6;

    /** La respiration du rail en pied de bande (dp). */
    private static final int INSET_BOTTOM_DP = 18;

    /** L'instant que la réglette demeure après le dernier défilement (ms). */
    private static final long LINGER_MILLIS = 1_200L;

    /** La durée du fondu de sortie (ms). */
    private static final long FADE_MILLIS = 260L;

    /** La hauteur de la bulle (dp). */
    private static final int BUBBLE_H_DP = 44;

    /**
     * L'interface des pastilles — la vue y branchera sa pile d'annulation.
     */
    public interface UndoRedoActions {

        /** La pile d'annulation vit-elle ? */
        boolean canUndo();

        /** La pile de rétablissement vit-elle ? */
        boolean canRedo();

        /** La dernière écriture se défait. */
        void undo();

        /** La dernière annulation se rétablit. */
        void redo();
    }

    /**
     * Une GRADUATION de la réglette : une déclaration qui ouvre un
     * pli, à sa ligne — la nature s'en déduit du niveau (zéro : un
     * type ; au-delà : un membre).
     *
     * @param line    la ligne de l'en-tête de la déclaration
     * @param endLine la dernière ligne couverte par son pli
     * @param level   le niveau d'imbrication (zéro au sommet)
     */
    public record Tick(int line, int endLine, int level) {

        /** La graduation est-elle celle d'un TYPE (un sommet de l'arbre) ? */
        public boolean isType() {
            return level == 0;
        }
    }

    private final Paint panelPaint = new Paint();

    private final Paint railPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint bubbleTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint buttonGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint disabledPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le rectangle de la bulle, réutilisé à la trame (aucune allocation). */
    private final RectF bubbleRect = new RectF();

    private float density = 1.0f;

    /** La couleur du texte du thème (les graduations en prennent la teinte). */
    private int textColor = 0xFF333333;

    /** Le fond du panneau (la translucence du thème). */
    private int panelColor = 0x11000000;

    /** L'accent du thème (le pouce, le cadre vif). */
    private int accentColor = 0xFF1A73E8;

    /** Les pastilles d'annulation (l'hôte les pose, null : pas de pastilles). */
    private UndoRedoActions actions;

    /** Le dernier état des pastilles (la trame le lit sans questionner la pile). */
    private boolean lastCanUndo;

    /** Le dernier état du rétablissement (pareillement). */
    private boolean lastCanRedo;

    /** Le dernier défilement vu (ms) — la réglette s'y efface après l'instant. */
    private long lastMoveMillis = Long.MIN_VALUE;

    /**
     * Une réglette neuve, ses pinceaux propres.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public Minimap(float density) {
        this.density = density;
        panelPaint.setStyle(Paint.Style.FILL);
        buttonPaint.setStyle(Paint.Style.FILL);
        buttonGlyphPaint.setStyle(Paint.Style.STROKE);
        buttonGlyphPaint.setStrokeWidth(1.8f * density);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.0f * density);
        bubbleTextPaint.setTextSize(13.0f * density);
        bubblePaint.setStyle(Paint.Style.FILL);
        applyColors();
    }

    /**
     * Les couleurs du thème : les graduations à la teinte du texte,
     * le panneau translucide, le pouce et la bulle à l'accent.
     *
     * @param text     la couleur du texte du thème
     * @param panel    le fond du panneau (translucide)
     * @param accent   l'accent du thème (le pouce, les pastilles vives)
     */
    public void setColors(int text, int panel, int accent) {
        textColor = text;
        panelColor = panel;
        accentColor = accent;
        applyColors();
        buttonPaint.setColor((accent & 0x00FFFFFF) | 0x33000000);
    }

    /** Reconfigure les pinceaux aux couleurs posées. */
    private void applyColors() {
        panelPaint.setColor(panelColor);
        borderPaint.setColor((textColor & 0x00FFFFFF) | 0x22000000);
        buttonGlyphPaint.setColor(textColor);
        // §7 : le glyphe désactivé se peint au TRAIT comme son
        // frère vivant (le défaut : un FILL y peignait l'arc en
        // demi-disque plein)
        disabledPaint.setStyle(Paint.Style.STROKE);
        disabledPaint.setStrokeWidth(dp(2));
        disabledPaint.setStrokeCap(Paint.Cap.ROUND);
        disabledPaint.setColor((textColor & 0x00FFFFFF) | 0x30000000);
        railPaint.setColor((textColor & 0x00FFFFFF) | 0x30000000);
        bubbleTextPaint.setColor(textColor);
    }

    /**
     * Branche les pastilles d'annulation/rétablissement (la vue y
     * pose sa pile, null les range).
     *
     * @param wired les actions, null pour rien
     */
    public void setUndoRedoActions(UndoRedoActions wired) {
        actions = wired;
    }

    /** La largeur de la bande (px — la vue y resserre sa zone tactile). */
    public float width() {
        return dp(WIDTH_DP);
    }

    /** La section des pastilles vit-elle ? (l'hôte a branché ses actions). */
    public boolean hasButtons() {
        return actions != null;
    }

    /**
     * La largeur de la BARRE des pastilles (px) : deux pastilles,
     * leur écart, les marges — une VRAIE barre horizontale, PLUS
     * LARGE que la bande de la réglette (le défaut du terrain : la
     * paire de 60 dp se calait dans une bande de 28 — seize
     * dip débordaient à gauche SUR LE TEXTE et la zone tactile ne
     * coupait qu'en moitiés de 14 dp, décalées du dessin).
     */
    public float barWidth() {
        return 2.0f * dp(BUTTON_DP) + dp(BUTTON_GAP_DP)
                + 2.0f * dp(BAR_PAD_DP);
    }

    /** Le bord gauche de la BARRE (px) — le coin supérieur droit de la vue. */
    public float barLeft(float viewWidth) {
        return viewWidth - barWidth();
    }

    /**
     * Le doigt est-il sur une PASTILLE — et laquelle ? LA MÊME
     * géométrie que le dessin (le rectangle de la barre, les
     * moitiés pour zones tactiles — le doigt vise large, chaque
     * zone prend une pastille et sa marge).
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @param viewWidth la largeur de la vue (px)
     * @return -1 rien, 0 annuler, 1 rétablir
     */
    public int buttonAt(float x, float y, float viewWidth) {
        if (actions == null) {
            return -1;
        }
        if (y < 0.0f || y >= barHeight() || x < barLeft(viewWidth)
                || x >= viewWidth) {
            return -1;
        }
        return x < barLeft(viewWidth) + barWidth() / 2.0f ? 0 : 1;
    }

    /**
     * La hauteur de la BARRE au-dessus de la réglette (px) — la
     * réglette vit dessous (zéro quand l'hôte n'a pas branché ses
     * pastilles : la réglette prend alors toute la hauteur).
     */
    public float barHeight() {
        return actions != null ? dp(BAR_DP) : 0.0f;
    }

    /**
     * La pastille touchée s'exécute (le tap de la vue y passe — le
     * retour dit si le geste s'est consommé).
     *
     * @param which 0 annuler, 1 rétablir
     * @return vrai quand l'action s'est jouée
     */
    public boolean pressButton(int which) {
        if (actions == null) {
            return false;
        }
        if (which == 0 && actions.canUndo()) {
            actions.undo();
            return true;
        }
        if (which == 1 && actions.canRedo()) {
            actions.redo();
            return true;
        }
        return false;
    }

    /**
     * Le défilement vu (la vue l'y dit à chaque trame où la fenêtre
     * bouge) : la réglette en vit l'instant, elle s'efface après
     * lui.
     *
     * @param nowMillis l'instant du défilement (ms)
     */
    public void noteScrolled(long nowMillis) {
        lastMoveMillis = nowMillis;
    }

    /**
     * La réglette se montre-t-elle à cet instant ? Le doigt qui la
     * tient la montre, le défilement récent la garde, le repos
     * l'efface.
     *
     * @param nowMillis l'instant (ms)
     * @return vrai quand la réglette vit à l'écran
     */
    public boolean shownAt(long nowMillis) {
        return lastMoveMillis != Long.MIN_VALUE
                && nowMillis - lastMoveMillis < LINGER_MILLIS + FADE_MILLIS;
    }

    /**
     * La transparence de la réglette à cet instant : pleine pendant
     * son instant, fondu à sa sortie (l'alpha voyage à l'encre, la
     * trame suivante anime le fondu).
     *
     * @param nowMillis l'instant (ms)
     * @return l'alpha, zéro quand la réglette s'est effacée
     */
    public float appearAlpha(long nowMillis) {
        if (lastMoveMillis == Long.MIN_VALUE) {
            return 0.0f;
        }
        long since = nowMillis - lastMoveMillis;
        if (since < LINGER_MILLIS) {
            return 1.0f;
        }
        if (since >= LINGER_MILLIS + FADE_MILLIS) {
            return 0.0f;
        }
        return 1.0f - (since - LINGER_MILLIS) / (float) FADE_MILLIS;
    }

    /**
     * L'instant qui reste avant le fondu (ms) : la trame qui l'arme
     * y peut se préparer à porter le fondu seul (zéro quand le fondu
     * court déjà, un temps négatif quand la réglette s'est effacée).
     *
     * @param nowMillis l'instant (ms)
     * @return le temps jusqu'au fondu, négatif hors réglette
     */
    public long fadeBeginsIn(long nowMillis) {
        if (lastMoveMillis == Long.MIN_VALUE) {
            return -1L;
        }
        return LINGER_MILLIS - (nowMillis - lastMoveMillis);
    }

    /**
     * Le document mérite-t-il la réglette ? Un document plus court
     * que quelques écrans s'y perdrait (la réglette y serait une
     * lente façon de faire un petit défilement).
     *
     * @param maxScrollY le défilement maximal (px)
     * @param viewHeight la hauteur de la vue (px)
     * @return vrai quand le document dépasse une fois et demie l'écran
     */
    public static boolean worthShowing(float maxScrollY, float viewHeight) {
        return viewHeight > 0.0f && maxScrollY >= viewHeight * 1.5f;
    }

    /**
     * Le HAUT du pouce : son trajet mappe TOUT le défilement (le
     * pouce au sommet du rail dit la fenêtre au sommet du document).
     *
     * @param trackHeight  la hauteur du rail (px)
     * @param thumbHeight  la hauteur du pouce (px)
     * @param scrollY      le défilement courant (px)
     * @param maxScrollY   le défilement maximal (px)
     * @return l'ordonnée du haut du pouce (px)
     */
    public static float thumbTopFor(float trackHeight, float thumbHeight,
            float scrollY, float maxScrollY) {
        float travel = Math.max(0.0f, trackHeight - thumbHeight);
        if (travel <= 0.0f || maxScrollY <= 0.0f) {
            return 0.0f;
        }
        float ratio = Math.max(0.0f, Math.min(1.0f, scrollY / maxScrollY));
        return travel * ratio;
    }

    /**
     * Le DÉFILEMENT d'un pouce tenu : l'inverse du mapping du haut
     * (le glissé du pouce s'y convertit en fenêtre).
     *
     * @param thumbTop    le haut du pouce (px)
     * @param trackHeight la hauteur du rail (px)
     * @param thumbHeight la hauteur du pouce (px)
     * @param maxScrollY  le défilement maximal (px)
     * @return le défilement de la fenêtre (px)
     */
    public static float scrollForThumb(float thumbTop, float trackHeight,
            float thumbHeight, float maxScrollY) {
        float travel = Math.max(0.0f, trackHeight - thumbHeight);
        if (travel <= 0.0f || maxScrollY <= 0.0f) {
            return 0.0f;
        }
        float ratio = Math.max(0.0f, Math.min(1.0f, thumbTop / travel));
        return ratio * maxScrollY;
    }

    /**
     * Le doigt tient-il le POUCE ? La zone tactile déborde la
     * poignée dessinée (le doigt vise large) et prend la largeur de
     * la bande.
     *
     * @param x           l'abscisse du doigt (px, coordonnées de la vue)
     * @param y           l'ordonnée du doigt (px, coordonnées de la vue)
     * @param viewWidth   la largeur de la vue (px)
     * @param viewHeight  la hauteur de la vue (px)
     * @param scrollY     le défilement courant (px)
     * @param maxScrollY  le défilement maximal (px)
     * @return vrai quand le doigt tient la poignée
     */
    public boolean inThumbZone(float x, float y, float viewWidth,
            float viewHeight, float scrollY, float maxScrollY) {
        if (y < barHeight() || x < viewWidth - width()) {
            return false;
        }
        float trackHeight = trackHeight(viewHeight);
        if (trackHeight <= 0.0f) {
            return false;
        }
        float top = trackTop() + thumbTopFor(trackHeight, thumbHeight(),
                scrollY, maxScrollY);
        float pad = dp(6);
        return y >= top - pad && y <= top + thumbHeight() + pad;
    }

    /**
     * Les GRADUATIONS des bornes de plis : chaque en-tête qui ouvre
     * un pli y vit (sa ligne, sa portée, son niveau d'imbrication —
     * le sommet de l'arbre est un TYPE, la suite un MEMBRE). La
     * lecture parcourt les lignes UNE fois, la pile des plis ouverts
     * y dit les niveaux.
     *
     * @param bounds    les bornes de plis du document
     * @param lineCount le nombre de lignes du document
     * @return les graduations, dans l'ordre du document
     */
    public static List<Tick> ticksOf(FoldBounds bounds, int lineCount) {
        List<Tick> out = new ArrayList<>();
        if (bounds == null || lineCount <= 0) {
            return out;
        }
        Deque<Tick> open = new ArrayDeque<>();
        for (int line = 0; line < lineCount; line++) {
            while (!open.isEmpty()
                    && line > open.peekFirst().endLine()) {
                open.removeFirst();
            }
            if (bounds.foldStartsAt(line)) {
                int end = bounds.foldEndLine(line);
                if (end < line) {
                    continue;
                }
                Tick tick = new Tick(line, end, open.size());
                out.add(tick);
                open.addFirst(tick);
            }
        }
        return out;
    }

    /**
     * Dessine la bande : la BARRE des pastilles en tête (le fond
     * translucide, les pastilles vives quand leurs piles vivent, le
     * filet dessous), puis la RÉGLETTE dessous — le rail, les
     * graduations, le pouce à sa fenêtre, la bulle au doigt qui
     * tient.
     *
     * @param canvas      le canevas de la trame
     * @param viewWidth   la largeur de la vue (px)
     * @param viewHeight  la hauteur de la vue (px)
     * @param scrollY     le défilement courant (px)
     * @param maxScrollY  le défilement maximal (px)
     * @param lineCount   le nombre de lignes du document
     * @param ticks       les graduations de la structure
     * @param dragging    le doigt tient-il le pouce
     * @param bubbleText  le texte de la bulle (null : pas de bulle)
     * @param nowMillis   l'instant (ms — la transparence s'y lit)
     */
    public void draw(Canvas canvas, float viewWidth, float viewHeight,
            float scrollY, float maxScrollY, int lineCount,
            List<Tick> ticks, boolean dragging, String bubbleText,
            long nowMillis) {
        float left = viewWidth - width();
        // LA BARRE des pastilles : une VRAIE barre horizontale PLUS
        // LARGE que la bande (le rectangle de la barre — LA MÊME
        // géométrie que buttonAt, une seule source de vérité), les
        // pastilles CÔTE À CÔTE dedans, la réglette dessous vit sur
        // la bande étroite (l'approche de la référence : pas de
        // panneau sous la réglette, le rail et ses graduations
        // s'y dessinent seuls)
        if (actions != null) {
            float barLeft = barLeft(viewWidth);
            canvas.drawRect(barLeft, 0.0f, viewWidth, barHeight(), panelPaint);
            lastCanUndo = actions.canUndo();
            lastCanRedo = actions.canRedo();
            float side = dp(BUTTON_DP);
            float gap = dp(BUTTON_GAP_DP);
            float rowY = (barHeight() - side) / 2.0f;
            // la première pastille à SA marge, la seconde après
            // l'écart — TOUTES DEUX DANS LA BARRE (aucun débord sur
            // le texte)
            float firstX = barLeft + dp(BAR_PAD_DP);
            drawUndoButton(canvas, firstX + side / 2.0f, rowY, true);
            drawUndoButton(canvas, firstX + side + gap + side / 2.0f,
                    rowY, false);
            canvas.drawLine(barLeft, barHeight(), viewWidth, barHeight(),
                    borderPaint);
        }
        if (lineCount <= 0) {
            return;
        }
        float alpha = dragging ? 1.0f : appearAlpha(nowMillis);
        if (alpha <= 0.0f && !dragging) {
            return;
        }
        if (!worthShowing(maxScrollY, viewHeight) && !dragging) {
            return;
        }
        drawScrubber(canvas, left, viewHeight, scrollY, maxScrollY,
                lineCount, ticks, dragging, bubbleText, alpha);
    }

    /** Le haut du rail (px) — sous la barre des pastilles et sa respiration. */
    public float trackTop() {
        return barHeight() + dp(INSET_TOP_DP);
    }

    /** La hauteur du rail (px) — la bande moins la barre, les respirations. */
    public float trackHeight(float viewHeight) {
        return Math.max(0.0f, viewHeight - barHeight() - dp(INSET_TOP_DP)
                - dp(INSET_BOTTOM_DP));
    }

    /** La hauteur du pouce (px) — une poignée de préhension. */
    public float thumbHeight() {
        return dp(THUMB_H_DP);
    }

    /** Le rail, les graduations, le pouce et la bulle. */
    private void drawScrubber(Canvas canvas, float left, float viewHeight,
            float scrollY, float maxScrollY, int lineCount,
            List<Tick> ticks, boolean dragging, String bubbleText,
            float alpha) {
        float trackTop = barHeight() + dp(INSET_TOP_DP);
        float trackHeight = trackHeight(viewHeight);
        if (trackHeight <= 0.0f) {
            return;
        }
        float railX = left + width() - dp(RAIL_INSET_DP) - dp(RAIL_DP);
        // le rail (la poignée du doigt s'y voit, la structure s'y lit)
        railPaint.setColor((textColor & 0x00FFFFFF)
                | ((int) (alpha * 0.30f * 255.0f) << 24));
        canvas.drawRect(railX, trackTop, railX + dp(RAIL_DP),
                trackTop + trackHeight, railPaint);
        // les graduations : chaque déclaration à sa ligne (la portée
        // du document s'y proportionne), les types en long, les
        // membres en court
        for (Tick tick : ticks) {
            float y = trackTop + tick.line() / (float) lineCount
                    * trackHeight;
            float w = dp(tick.isType() ? TICK_TYPE_DP : TICK_MEMBER_DP);
            tickPaint.setColor((textColor & 0x00FFFFFF)
                    | ((int) (alpha * (tick.isType() ? 0.90f : 0.55f) * 255.0f)
                            << 24));
            canvas.drawRect(railX + dp(RAIL_DP) - w, y,
                    railX + dp(RAIL_DP), y + dp(TICK_THICK_DP), tickPaint);
        }
        // le pouce : la fenêtre courante s'y cadre (une poignée, pas
        // un cadre — le mapping du rail dit la fenêtre, la taille
        // dit la prise)
        float thumbTop = trackTop + thumbTopFor(trackHeight,
                dp(THUMB_H_DP), scrollY, maxScrollY);
        float thumbW = dp(dragging ? THUMB_W_DRAG_DP : THUMB_W_DP);
        thumbPaint.setColor((accentColor & 0x00FFFFFF)
                | ((int) (alpha * 255.0f) << 24));
        float x = left + width() - dp(RAIL_INSET_DP) - thumbW;
        canvas.drawRoundRect(x, thumbTop, x + thumbW,
                thumbTop + dp(THUMB_H_DP), thumbW / 2.0f, thumbW / 2.0f,
                thumbPaint);
        // la bulle du doigt qui tient : la déclaration atteinte s'y
        // nomme, la ligne avec
        if (dragging && bubbleText != null && !bubbleText.isEmpty()) {
            float textW = bubbleTextPaint.measureText(bubbleText);
            float bubbleW = Math.min(textW + dp(24),
                    left - dp(16));
            float bubbleY = Math.max(0.0f,
                    thumbTop + dp(THUMB_H_DP) / 2.0f - dp(BUBBLE_H_DP) / 2.0f);
            bubbleRect.set(left - dp(8) - bubbleW, bubbleY,
                    left - dp(8), bubbleY + dp(BUBBLE_H_DP));
            bubblePaint.setColor((panelColor & 0x00FFFFFF) | 0xF2000000);
            canvas.drawRoundRect(bubbleRect, dp(12), dp(12), bubblePaint);
            float textX = bubbleRect.left
                    + (bubbleW - textW) / 2.0f;
            canvas.drawText(bubbleText, textX,
                    bubbleY + dp(BUBBLE_H_DP) / 2.0f
                            - (bubbleTextPaint.ascent()
                            + bubbleTextPaint.descent()) / 2.0f,
                    bubbleTextPaint);
        }
    }

    /** La pastille d'annulation ou de rétablissement (la flèche recourbée) :
     * le carré arrondi posé au CENTRE donné (le cx transmis est le
     * centre de la pastille, la vue y calcule sa pose). */
    private void drawUndoButton(Canvas canvas, float cx, float top,
            boolean undo) {
        float side = dp(BUTTON_DP);
        float left = cx - side / 2.0f;
        float cy = top + side / 2.0f;
        boolean alive = undo ? lastCanUndo : lastCanRedo;
        Paint fill = alive ? buttonPaint : panelPaint;
        canvas.drawRoundRect(left, top, left + side, top + side,
                dp(6), dp(6), fill);
        Paint glyph = alive ? buttonGlyphPaint : disabledPaint;
        // la flèche recourbée de la référence : l'arc qui revient
        // (annuler) ou repart (rétablir), la pointe au bout
        float r = side * 0.26f;
        // l'arc se dessine au COMPAS (le Path l'arcTo) : la courbe qui
        // revient (annuler) ou repart (rétablir) — le RÉTABLIR vit au
        // MIROIR exact de l'annuler (le défaut §7 : son arc vivait en
        // moitié basse alors que sa pointe vit en haut)
        float arcCx = cx + (undo ? -r * 0.2f : r * 0.2f);
        RectF oval = new RectF(arcCx - r, cy - r, arcCx + r, cy + r);
        Path arc = new Path();
        if (undo) {
            // l'annuler : de 180° à 340° (la moitié haute, la pointe
            // à gauche)
            arc.arcTo(oval, 180.0f, 160.0f, false);
        } else {
            // le rétablir : le MIROIR D'AXE VERTICAL de l'annuler —
            // l'annuler vit de 180° à 340° (en passant par 270°, LE
            // HAUT du cercle) ; son miroir x → 2·cx − x vit de 200° à
            // 360° (passant par 270° AUSSI — le défaut §7 revenu : le
            // 20°→180° d'avant passait par 90°, LE BAS du compas
            // d'Android, l'arc plongeait sous le milieu de la
            // pastille)
            arc.arcTo(oval, 200.0f, 160.0f, false);
        }
        canvas.drawPath(arc, glyph);
        // la pointe de la flèche (le petit triangle au bout de
        // l'arc) — le rétablir vit au MIROIR D'AXE VERTICAL de
        // l'annuler (§7) : mêmes ordonnées (la pointe vit en haut,
        // au bout de l'arc), seuls les abscisses se miroitent
        float tipX = undo ? cx - r * 1.2f : cx + r * 1.2f;
        Path head = new Path();
        head.moveTo(tipX, cy - r * 0.8f);
        head.lineTo(tipX + (undo ? dp(5) : -dp(5)), cy - r * 0.5f);
        head.lineTo(tipX + (undo ? dp(1) : -dp(1)), cy - r * 1.2f);
        head.close();
        canvas.drawPath(head, glyph);
    }

    private float dp(int value) {
        return value * density;
    }
}
