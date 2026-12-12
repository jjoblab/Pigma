package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte de signature, DESSINÉE DANS LA VUE, à la facture de
 * l'éditeur de référence : l'aide aux paramètres d'un appel en cours.
 *
 * <p>LA LIGNE : la signature fenêtrée — le paramètre ACTIF à l'encre
 * d'accent ET AU GRAS (les autres à l'encre du texte, la structure
 * pareil), la fenêtre ne garde que les voisins de l'actif quand
 * l'appel en porte plus de {@value #WINDOW_THRESHOLD} (l'élision
 * « … » vit à l'encre atténuée) ; le SÉLECTEUR « ‹ i/N › » vit
 * AU-DESSUS (les flèches à l'accent, le compte à l'encre secondaire)
 * — les surcharges s'y parcourent : le tap à gauche de la carte
 * recule, le tap à droite avance (la carte ne prend jamais le focus,
 * le clavier reste à l'éditeur).</p>
 *
 * <p>L'APERÇU : le LONG-APPUI n'importe où sur la carte la GONFLE —
 * la signature ENTIÈRE repliée à la largeur (l'encre du texte, sans
 * fenêtre), un filet, puis la documentation du paramètre actif sans
 * abréviation ; le tap la replie.</p>
 */
public final class SignatureCard {

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart entre la ligne du caret et la carte (dp) — celui de la référence. */
    private static final int GAP_DP = 6;

    /** La respiration horizontale de la carte (dp) — celle de la référence. */
    private static final int PAD_X_DP = 12;

    /** La respiration verticale de la carte (dp) — celle de la référence. */
    private static final int PAD_Y_DP = 7;

    /** Le plafond de rangées de la documentation repliée. */
    private static final int DOC_MAX_ROWS = 3;

    /** Le plafond de rangées de la documentation GONFLÉE. */
    private static final int PEEK_DOC_MAX_ROWS = 8;

    /** Le seuil de paramètres au-delà duquel la fenêtre s'ouvre. */
    private static final int WINDOW_THRESHOLD = 5;

    /** Le rayon de la fenêtre autour du paramètre actif (± 1 voisin). */
    private static final int WINDOW_RADIUS = 1;

    /** L'écart entre le sélecteur et la ligne de signature (dp). */
    private static final int STEPPER_GAP_DP = 3;

    /** Le filet de l'aperçu gonflé (dp d'épaisseur). */
    private static final float PEEK_SEPARATOR_DP = 1.0f;

    /**
     * Une surcharge : sa ligne de signature (le nom appelé, ses
     * paramètres entre parenthèses) et les documentations de ses
     * paramètres (celle du paramètre ACTIF se montre — le serveur la
     * porte par paramètre).
     *
     * @param label          la ligne de la signature
     * @param parameterDocs  la documentation de chaque paramètre (vide
     *                       pour aucune — la rangée se tait)
     */
    public record Overload(String label, List<String> parameterDocs) {

        /** La surcharge normalisée : la liste jamais nulle. */
        public Overload {
            parameterDocs = parameterDocs == null ? List.of() : List.copyOf(parameterDocs);
        }
    }

    /** Les surcharges montrées (vide : la carte est rangée). */
    private List<Overload> overloads = List.of();

    /** L'index de la surcharge MONTRÉE (le sélecteur la déplace). */
    private int shownSignature;

    /** L'index du paramètre actif (celui que la frappe remplit). */
    private int activeParameter;

    /** La carte gonflée par le long-appui (la signature entière + la documentation). */
    private boolean peek;

    /** Le gonflement tenu par LE geste en cours (son relâchement le GARDE — le tap suivant replie). */
    private boolean peekedByHold;

    private float poseX;

    private float poseY;

    private float cardW;

    private float cardH;

    private float density = 1.0f;

    /** Le style posé par l'hôte : fond, encres, tailles, forme. */
    private PopupStyle style = PopupStyle.defaults();

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint separatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Une carte neuve, ses pinceaux propres au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public SignatureCard(float density) {
        this.density = density;
        applyStyle();
    }

    /**
     * Pose le style de l'hôte : le fond, les encres, la
     * taille des textes, la forme — les pinceaux s'y reconfigurent.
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
        // LA LIGNE VIT AU CORPS SECONDAIRE (la référence rend sa signature
        // en codeSmall — plus dense que le corps du texte)
        textPaint.setColor(style.textArgb());
        textPaint.setTextSize(secondaryPx());
        accentPaint.setColor(style.accentArgb());
        accentPaint.setTextSize(secondaryPx());
        mutedPaint.setColor(style.hintArgb());
        mutedPaint.setTextSize(secondaryPx());
        selectorPaint.setColor(style.secondaryArgb());
        selectorPaint.setTextSize(secondaryPx());
        separatorPaint.setColor(style.borderArgb());
        separatorPaint.setStrokeWidth(1.0f);
    }

    /** Le corps secondaire en pixels (le sp, la densité et l'échelle de l'hôte). */
    private float secondaryPx() {
        return style.secondarySizeSp() * density * style.fontScale();
    }

    /**
     * Pose l'aide aux paramètres ENTIÈRE : les surcharges du serveur,
     * l'index de la signature ACTIVE (le sélecteur y naît — le tap
     * y déplace, la carte suivante y revient) et le paramètre actif.
     * Une liste vide ou nulle range la carte — et REPLIE l'aperçu
     * (la signature fraîche se lit repliée).
     *
     * @param served          les surcharges, jamais null
     * @param activeSignature l'index de la signature active (0 sans
     *                        désignation — hors bornes : la première)
     * @param active          l'index du paramètre actif, 0 pour le premier
     */
    public void set(List<Overload> served, int activeSignature, int active) {
        overloads = served == null ? List.of() : List.copyOf(served);
        activeParameter = Math.max(0, active);
        peek = false;
        peekedByHold = false;
        if (overloads.isEmpty()) {
            shownSignature = 0;
            return;
        }
        // l'index du serveur peut dériver (hors bornes) : la PREMIÈRE
        // y vit — jamais l'effondrement
        shownSignature = activeSignature >= 0 && activeSignature < overloads.size()
                ? activeSignature : 0;
    }

    /** La carte vit-elle ? (au moins une surcharge) */
    public boolean isShown() {
        return !overloads.isEmpty();
    }

    /** La signature montrée (null : la carte est rangée). */
    public String label() {
        return overloads.isEmpty() ? null : overloads.get(shownSignature).label();
    }

    /** Le nombre de surcharges portées. */
    public int overloadCount() {
        return overloads.size();
    }

    /** L'index de la surcharge montrée (le sélecteur la déplace). */
    public int shownSignature() {
        return shownSignature;
    }

    /** L'index du paramètre actif. */
    public int activeParameter() {
        return activeParameter;
    }

    /** La carte est-elle gonflée par le long-appui ? (le harnais le lit) */
    public boolean isPeeking() {
        return peek;
    }

    /**
     * Gonfle ou replie l'aperçu (le LONG-APPUI de la vue y gonfle —
     * le tap qui suit y replie) ; le gonflement issu du geste porte
     * son drapeau : son propre relâchement le GARDE.
     *
     * @param on      vrai pour gonfler
     * @param byHold  vrai quand LE geste en cours tient le gonflement
     */
    public void setPeek(boolean on, boolean byHold) {
        peek = on;
        peekedByHold = byHold;
    }

    /**
     * La documentation du paramètre actif de la surcharge MONTRÉE (le
     * harnais la lit ; vide quand le serveur n'en porte pas).
     */
    public String parameterDocumentation() {
        if (overloads.isEmpty()) {
            return "";
        }
        Overload shown = overloads.get(shownSignature);
        if (activeParameter >= shown.parameterDocs().size()) {
            return "";
        }
        return shown.parameterDocs().get(activeParameter);
    }

    /** Le côté armé au DOWN (0 : rien, −1 gauche, +1 droite) — l'UP joue. */
    private int armedSide = 0;

    /**
     * Le doigt tombé sur la carte lui appartient : le CÔTÉ s'ARME au
     * DOWN (l'UP le joue) ; le reste consomme sans agir. Hors de la
     * carte : faux — le geste poursuit sa vie vers l'éditeur.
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
        // LE SÉLECTEUR INTERACTIF (le terrain du terrain : « le i/N
        // impossible d'interagir ») : la flèche ‹ vit dans la MOITIÉ
        // GAUCHE de la carte, › dans la moitié droite — la zone tactile
        // y prend 36 dp au moins (le doigt vise large) ; SANS surcharges
        // le tap ne fait rien (la carte ne prend jamais le focus)
        armedSide = overloads.size() > 1
                ? (x < poseX + cardW / 2.0f ? -1 : 1) : 0;
        return true;
    }

    /**
     * Le relâchement joue le côté armé : la carte GONFLÉE d'abord —
     * le geste qui tient le gonflement le GARDE, le tap qui suit le
     * REPLIE (la discipline de la référence) ; sans aperçu, la
     * surcharge y bascule.
     *
     * @return vrai quand le côté armé s'est joué
     */
    public boolean onRelease() {
        if (peekedByHold) {
            peekedByHold = false;
            return true;
        }
        // la carte GONFLÉE se REPLIE au tap AVANT la surcharge (le tap
        // replie d'abord — la discipline de la référence)
        if (peek) {
            peek = false;
            return true;
        }
        if (armedSide == 0) {
            return false;
        }
        int side = armedSide;
        armedSide = 0;
        cycle(side);
        return true;
    }

    /**
     * Le sélecteur déplace la surcharge montrée : le cycle BOUCLE
     * (la dernière repart à la première — le parcours ne meurt pas
     * aux murs).
     *
     * @param step négatif vers la première, positif vers la dernière
     */
    public void cycle(int step) {
        if (overloads.isEmpty()) {
            return;
        }
        int size = overloads.size();
        shownSignature = ((shownSignature + step) % size + size) % size;
    }

    /**
     * Dessine la carte : la pose se recalcule d'abord — le caret la
     * suit (défilement, navigation) — puis le SÉLECTEUR « ‹ i/N › »
     * au-dessus de la ligne (les flèches à l'accent, le compte à
     * l'encre secondaire), la signature FENÊTRÉE (l'actif à l'accent
     * et au gras, ses voisins seuls quand l'appel est long), la
     * documentation du paramètre actif dessous — ou la signature
     * ENTIÈRE, un filet, et la documentation sans abréviation quand
     * le long-appui a gonflé l'aperçu.
     *
     * @param canvas  le canevas de la vue
     * @param metrics la géométrie courante de la vue
     */
    public void draw(Canvas canvas, PopupMetrics metrics) {
        density = metrics.density();
        if (overloads.isEmpty()) {
            cardH = 0.0f;
            return;
        }
        place(metrics);
        float radius = dp(style.cornerRadiusDp());
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        float padX = dp(PAD_X_DP);
        float padY = dp(PAD_Y_DP);
        float lineH = lineH();
        float stepperH = stepperH();
        float cursorY = poseY + padY;
        if (stepperH > 0.0f) {
            drawStepper(canvas, poseX + padX, cursorY + stepperH * 0.9f);
            cursorY += stepperH + dp(STEPPER_GAP_DP);
        }
        if (peek) {
            // BORNES DU GONFLEMENT : la carte est plafonnée aux murs — la
            // signature entière et la documentation ne peignent JAMAIS
            // au-delà du bord (les rangées qui ne tiennent pas se taisent)
            float peekBottom = poseY + cardH - padY;
            int rowsFit = Math.max(1, (int) ((peekBottom - cursorY - dp(8)) / lineH));
            drawFullSignature(canvas, poseX + padX, cursorY + lineH * 0.9f,
                    cardW - 2 * padX, rowsFit);
            cursorY += Math.min(fullSignatureRows(), rowsFit) * lineH;
            // LE FILET de l'aperçu gonflé (la référence sépare la signature
            // entière de sa documentation d'un trait d'encre de bord)
            canvas.drawRect(poseX + padX, cursorY + dp(3),
                    poseX + cardW - padX, cursorY + dp(3) + dp(1),
                    separatorPaint);
            cursorY += dp(7);
            drawParameterDocumentation(canvas, poseX + padX, cursorY,
                    cardW - 2 * padX, peekBottom);
        } else {
            drawSignature(canvas, poseX + padX, cursorY + lineH * 0.9f,
                    cardW - 2 * padX);
            cursorY += lineH;
            drawParameterDocumentation(canvas, poseX + padX, cursorY,
                    cardW - 2 * padX, poseY + cardH);
        }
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

    /** Le compte du sélecteur (vide pour une surcharge seule). */
    private String countText() {
        if (overloads.size() <= 1) {
            return "";
        }
        return (shownSignature + 1) + "/" + overloads.size();
    }

    /** La hauteur du sélecteur (0 : aucun — la surcharge seule n'en montre pas). */
    private float stepperH() {
        return overloads.size() > 1 ? secondaryPx() + dp(2) : 0.0f;
    }

    /**
     * LE SÉLECTEUR « ‹ i/N › » (celui de la référence) : les FLÈCHES à
     * l'accent (le parcours y vit), le COMPTE à l'encre secondaire,
     * l'écart d'un caractère entre eux.
     */
    private void drawStepper(Canvas canvas, float x, float baseline) {
        accentPaint.setFakeBoldText(false);
        String count = countText();
        if (count.isEmpty()) {
            return;
        }
        float cursor = x;
        cursor = piece(canvas, "\u2039 ", cursor, baseline, accentPaint);
        cursor = piece(canvas, count, cursor, baseline, selectorPaint);
        piece(canvas, " \u203A", cursor, baseline, accentPaint);
    }

    /** Peint une pièce du sélecteur et rend sa largeur. */
    private float piece(Canvas canvas, String text, float x, float baseline,
            Paint paint) {
        canvas.drawText(text, x, baseline, paint);
        return x + paint.measureText(text);
    }

    /** La hauteur d'une ligne de signature (le corps secondaire + la respiration). */
    private float lineH() {
        return secondaryPx() + dp(6);
    }

    /**
     * Pose la carte au-dessus de la ligne du caret (l'aide aux
     * paramètres vit au-dessus de la ligne frappée — sous elle sans la
     * place), l'abscisse du caret bornée aux murs ; la hauteur suit
     * le contenu (le sélecteur, la ligne — fenêtrée ou entière —,
     * la documentation du paramètre actif), bornée aux murs de la
     * vue.
     */
    private void place(PopupMetrics metrics) {
        float margin = dp(MARGIN_DP);
        float gap = dp(GAP_DP);
        float padX = dp(PAD_X_DP);
        float padY = dp(PAD_Y_DP);
        float lineH = lineH();
        float stepperH = stepperH();
        String label = overloads.get(shownSignature).label();
        float labelW = textPaint.measureText(label);
        // LES BORNES DE LA RÉFÉRENCE (le terrain du terrain : « même
        // taille etc. ») : la largeur suit le contenu entre 80 dp et
        // maxW = (vue − 24 dp) borné [120, 560] ; la hauteur plafonne à
        // 38 % de la vue (borné [120, 240]) repliée, 60 % (borné
        // [160, 420]) gonflée — la carte ne peut JAMAIS avaler l'atelier
        float maxW = Math.max(dp(120),
                Math.min(dp(560), metrics.viewWidth() - dp(24)));
        cardW = Math.min(Math.max(labelW + dp(STEPPER_GAP_DP) + 2 * padX,
                dp(80)), maxW);
        float docH = documentationHeight(cardW - 2 * padX);
        float bodyH = peek
                ? fullSignatureRows() * lineH + dp(7) + docH
                : lineH + docH;
        float maxH = peek
                ? Math.max(dp(160), Math.min(dp(420), metrics.viewHeight() * 0.6f))
                : Math.max(dp(120), Math.min(dp(240), metrics.viewHeight() * 0.38f));
        cardH = Math.min(2 * padY + stepperH + (stepperH > 0.0f
                ? dp(STEPPER_GAP_DP) : 0.0f) + bodyH, maxH);
        float aboveBottom = metrics.caretY() - gap;
        float aboveTop = aboveBottom - cardH;
        if (aboveTop >= margin) {
            poseY = aboveTop;
        } else {
            poseY = Math.min(metrics.caretY() + metrics.lineHeight() + gap,
                    Math.max(margin, metrics.viewHeight() - cardH - margin));
        }
        poseX = Math.max(margin,
                Math.min(metrics.caretX(), metrics.viewWidth() - cardW - margin));
    }

    /** Le nombre de rangées de la signature ENTIÈRE repliée à la largeur. */
    private int fullSignatureRows() {
        String label = overloads.get(shownSignature).label();
        return Math.max(1, wrap(label, textPaint,
                cardW - 2 * dp(PAD_X_DP)).size());
    }

    /** La hauteur de la rangée de documentation du paramètre actif. */
    private float documentationHeight(float width) {
        String documentation = parameterDocumentation();
        if (documentation.isEmpty()) {
            return 0.0f;
        }
        int rows = peek
                ? Math.min(wrap(documentation, mutedPaint, width).size(),
                        PEEK_DOC_MAX_ROWS)
                : Math.min(wrap(documentation, mutedPaint, width).size(),
                        DOC_MAX_ROWS);
        return rows * secondaryPx() + dp(4);
    }

    /**
     * La documentation du paramètre actif : repliée à la largeur, le
     * plafond borne la carte (la queue s'abrège en « … ») — SANS
     * plafond d'abréviation quand l'aperçu est gonflé ; les rangées
     * ne peignent JAMAIS au-delà du bord bas (la carte plafonnée aux
     * murs y coupe).
     */
    private void drawParameterDocumentation(Canvas canvas, float x, float top,
            float width, float bottom) {
        String documentation = parameterDocumentation();
        if (documentation.isEmpty()) {
            return;
        }
        float rowH = secondaryPx();
        List<String> rows = wrap(documentation, mutedPaint, width);
        int maxRows = peek ? PEEK_DOC_MAX_ROWS : DOC_MAX_ROWS;
        if (rows.size() > maxRows) {
            rows = new ArrayList<>(rows.subList(0, maxRows));
            String last = rows.get(maxRows - 1);
            while (last.length() > 1
                    && mutedPaint.measureText(last + "\u2026") > width) {
                last = last.substring(0, last.length() - 1);
            }
            rows.set(maxRows - 1, last + "\u2026");
        }
        float baseline = top + rowH * 0.8f;
        for (String row : rows) {
            if (baseline - rowH * 0.5f > bottom) {
                break;
            }
            canvas.drawText(row, x, baseline, mutedPaint);
            baseline += rowH;
        }
    }

    /**
     * La signature FENÊTRÉE : les plages de paramètres se découpent
     * aux virgules de profondeur nulle entre les parenthèses
     * extérieures ; le paramètre ACTIF à l'accent ET AU GRAS, les
     * autres à l'encre du texte (la facture de la référence) ; quand
     * l'appel porte plus de {@value #WINDOW_THRESHOLD} paramètres, la
     * fenêtre ne garde que les voisins de l'actif — l'élision « … »
     * vit à l'encre atténuée. La queue qui ne tient pas la place
     * s'abrège en « … ».
     */
    private void drawSignature(Canvas canvas, float x, float baseline,
            float room) {
        String label = overloads.get(shownSignature).label();
        int open = label.indexOf('(');
        int close = label.lastIndexOf(')');
        if (open < 0 || close <= open) {
            cut(canvas, label, x, baseline, textPaint, false);
            return;
        }
        int[][] ranges = parameterRanges(label, open, close);
        int active = Math.max(0, Math.min(activeParameter, ranges.length - 1));
        List<Object[]> segments = new ArrayList<>();
        segments.add(new Object[] {label.substring(0, open + 1), textPaint, false});
        int at = open + 1;
        boolean windowed = ranges.length > WINDOW_THRESHOLD;
        for (int param = 0; param < ranges.length; param++) {
            boolean show = !windowed
                    || Math.abs(param - active) <= WINDOW_RADIUS;
            if (windowed && show && param > 0
                    && Math.abs(param - 1 - active) > WINDOW_RADIUS) {
                // le voisin d'avant n'est pas montré : l'élision le dit
                segments.add(new Object[] {"\u2026, ", mutedPaint, false});
            }
            if (ranges[param][0] > at) {
                segments.add(new Object[] {label.substring(at, ranges[param][0]),
                        show ? textPaint : mutedPaint, false});
            }
            boolean isActive = param == active;
            segments.add(new Object[] {label.substring(ranges[param][0], ranges[param][1]),
                    isActive ? accentPaint : (show ? textPaint : mutedPaint),
                    isActive});
            at = ranges[param][1];
        }
        if (windowed && ranges.length > 0
                && Math.abs(ranges.length - 1 - active) > WINDOW_RADIUS) {
            segments.add(new Object[] {", \u2026", mutedPaint, false});
        }
        if (at < label.length()) {
            segments.add(new Object[] {label.substring(at), textPaint, false});
        }
        float total = 0.0f;
        for (Object[] segment : segments) {
            total += ((Paint) segment[1]).measureText((String) segment[0]);
        }
        if (total > room) {
            // la fenêtre ne tient pas : la queue s'abrège (l'élision
            // d'avant garde la première coupe)
            Object[] last = segments.get(segments.size() - 1);
            String tail = (String) last[0];
            while (segments.size() > 1 && (total
                    - ((Paint) last[1]).measureText(tail)
                    + ((Paint) last[1]).measureText(tail + "\u2026")) > room) {
                if (tail.length() <= 1) {
                    segments.remove(segments.size() - 1);
                    last = segments.get(segments.size() - 1);
                    tail = (String) last[0];
                    continue;
                }
                tail = tail.substring(0, tail.length() - 1);
            }
            segments.set(segments.size() - 1,
                    new Object[] {tail + "\u2026", last[1], last[2]});
        }
        float cursor = x;
        for (Object[] segment : segments) {
            cursor = cut(canvas, (String) segment[0], cursor, baseline,
                    (Paint) segment[1], (Boolean) segment[2]);
        }
    }

    /**
     * La signature ENTIÈRE de l'aperçu gonflé : repliée à la largeur,
     * l'encre du texte (sans fenêtre ni accent — la définition se lit
     * telle quelle, à la façon de la référence gonflée) ; les rangées
     * au-delà du plafond se taisent (la carte plafonnée aux murs).
     */
    private void drawFullSignature(Canvas canvas, float x, float baseline,
            float width, int maxRows) {
        String label = overloads.get(shownSignature).label();
        List<String> rows = wrap(label, textPaint, width);
        int drawn = 0;
        for (String row : rows) {
            if (drawn >= maxRows) {
                return;
            }
            canvas.drawText(row, x, baseline, textPaint);
            baseline += lineH();
            drawn++;
        }
    }

    /**
     * Les plages des paramètres [début, fin) — séparées par les
     * virgules de profondeur nulle entre les parenthèses
     * extérieures, sans leurs espaces de bord ; les plages vides
     * (l'appel sans argument) s'ignorent.
     */
    private int[][] parameterRanges(String label, int open, int close) {
        java.util.ArrayList<int[]> ranges = new java.util.ArrayList<>();
        int depth = 0;
        int start = open + 1;
        for (int at = open + 1; at < close; at++) {
            char c = label.charAt(at);
            if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            } else if (c == ',' && depth == 0) {
                addTrimmed(ranges, label, start, at);
                start = at + 1;
            }
        }
        addTrimmed(ranges, label, start, close);
        return ranges.toArray(new int[0][]);
    }

    /** Ajoute la plage sans ses espaces de bord — une plage vide s'ignore. */
    private void addTrimmed(java.util.ArrayList<int[]> ranges, String label,
            int start, int end) {
        while (start < end && Character.isWhitespace(label.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(label.charAt(end - 1))) {
            end--;
        }
        if (start < end) {
            ranges.add(new int[] {start, end});
        }
    }

    /**
     * Peint un segment et rend sa largeur (le gras se pose le temps
     * du segment).
     */
    private float cut(Canvas canvas, String segment, float x, float baseline,
            Paint paint, boolean bold) {
        if (segment == null || segment.isEmpty()) {
            return x;
        }
        paint.setFakeBoldText(bold);
        canvas.drawText(segment, x, baseline, paint);
        paint.setFakeBoldText(false);
        return x + paint.measureText(segment);
    }

    /** Replie le texte au mot à la largeur (le harnais y lit la coupe). */
    private List<String> wrap(String text, Paint paint, float maxWidth) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        int at = 0;
        while (at < text.length()) {
            int wordEnd = at;
            while (wordEnd < text.length()
                    && !Character.isWhitespace(text.charAt(wordEnd))) {
                wordEnd++;
            }
            String word = text.substring(at, wordEnd);
            String candidate = row.length() == 0 ? word : row + " " + word;
            if (paint.measureText(candidate) <= maxWidth || row.length() == 0) {
                row.replace(0, row.length(), candidate);
            } else {
                rows.add(row.toString());
                row.setLength(0);
                row.append(word);
            }
            at = wordEnd + 1;
        }
        if (row.length() > 0) {
            rows.add(row.toString());
        }
        return rows;
    }

    private float dp(int value) {
        return value * density;
    }
}
