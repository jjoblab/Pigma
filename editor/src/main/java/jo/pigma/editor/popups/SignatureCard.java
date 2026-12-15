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
 * l'appel en porte beaucoup (l'élision
 * « … » vit à l'encre atténuée) ; le SÉLECTEUR « ‹ i/N › » vit
 * AU-DESSUS (les flèches à l'accent, le compte à l'encre secondaire)
 * — les surcharges s'y parcourent : le tap à gauche de la carte
 * recule, le tap à droite avance (la carte ne prend jamais le focus,
 * le clavier reste à l'éditeur).</p>
 *
 * <p>L'APERÇU : le LONG-APPUI n'importe où sur la carte la GONFLE —
 * la signature ENTIÈRE repliée à la largeur (l'encre du texte, sans
 * fenêtre), un filet, puis la documentation du paramètre actif sans
 * abréviation ; le tap la replie. L'INDICE TAPPABLE (
 * la facture de la référence : « Tap to peek full definition ») vit
 * en bas de la carte repliée quand l'aperçu vaut la peine (la
 * documentation existe OU la fenêtre éliderait des paramètres) — le
 * tap y GONFLE, le tap sur la carte GONFLÉE y REPLIE ; la carte
 * gonflée porte « Toucher pour replier ».</p>
 *
 * <p>LA COHABITATION  : la carte vit AU-DESSUS de la
 * ligne frappée — la complétion vit EN DESSOUS, elles cohabitent ;
 * quand la complétion vit et que la signature ne tient pas
 * au-dessus, elle se RANGE (elle ne tomberait pas sur la liste).</p>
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

    /** L'écart entre le sélecteur et la ligne de signature (dp). */
    private static final int STEPPER_GAP_DP = 3;

    /** Le filet de l'aperçu gonflé (dp d'épaisseur). */
    private static final float PEEK_SEPARATOR_DP = 1.0f;

    /**
     * Une surcharge : sa ligne de signature (le nom appelé, ses
     * paramètres entre parenthèses), les documentations de ses
     * paramètres (celle du paramètre ACTIF se montre — le serveur la
     * porte par paramètre) et les PLAGES de chacun DANS la ligne (la
     * forme {@code [start, end]} du protocole — le surlignage de
     * l'actif y vit SANS re-découper la ligne, la virgule des
     * génériques {@code Function1<A, B>} ne trompe plus la découpe ;
     * vide : la découpe locale par virgules reprend).
     *
     * @param label          la ligne de la signature
     * @param parameterDocs  la documentation de chaque paramètre (vide
     *                       pour aucune — la rangée se tait)
     * @param parameterRanges les plages [début, fin) de chaque paramètre
     *                       dans le libellé (vide pour aucune)
     */
    public record Overload(String label, List<String> parameterDocs,
            List<int[]> parameterRanges) {

        /** La surcharge normalisée : les listes jamais nulles. */
        public Overload {
            parameterDocs = parameterDocs == null ? List.of() : List.copyOf(parameterDocs);
            parameterRanges = parameterRanges == null ? List.of() : List.copyOf(parameterRanges);
        }

        /** La surcharge SANS plages (la compatibilité d'avant). */
        public Overload(String label, List<String> parameterDocs) {
            this(label, parameterDocs, List.of());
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

    /**
     * LE SÉLECTEUR MANUEL TIENT ( la discipline de la
     * référence : son index montré SUIT le serveur tant que celui-ci
     * ne change pas SA signature active — le pas manuel y colle
     * sinon, la trame suivante ne le ramène plus au serveur).
     */
    private int lastServedActive;

    /**
     * LA COHABITATION  : la complétion vit en dessous de
     * la ligne — la carte qui ne tient pas AU-DESSUS se range au lieu
     * d'y tomber (le drapeau se pose à chaque trame par le moteur).
     */
    private boolean completionAlive;

    /** L'indice tappable de la carte repliée (« Toucher pour voir la définition complète »). */
    private String peekHint = "Toucher pour voir la définition complète";

    /** L'indice de la carte gonflée (« Toucher pour replier »). */
    private String collapseHint = "Toucher pour replier";

    /** Le haut de la bande de l'indice (px, coordonnées de la vue ; -1 : l'indice ne vit pas). */
    private float hintBandTop = -1.0f;

    /** LE POP D'ENTRÉE (la recette de la référence : fondu + échelle 0,8 + montée, 180 ms — la même que les autres cartes). */
    private final PopupAnimation entryPop = new PopupAnimation();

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
     * l'index de la signature ACTIVE (le sélecteur y naît — le tap y
     * déplace, la carte suivante y revient) et le paramètre actif.
     * Une liste vide ou nulle range la carte.
     *
     * <p>LA RE-FUSION DU MÊME APPEL ( le moteur repose
     * l'aide à CHAQUE TRAME) ne range plus l'aperçu ni le pas manuel :
     * le GONFLEMENT survit tant que le MÊME appel vit (ses libellés
     * demeurent — l'actif avance, l'aperçu reste), le SÉLECTEUR MANUEL
     * tient tant que le serveur ne change pas SA signature active (le
     * miroir de la référence : « a manual chevron step sticks until
     * the backend changes the active overload again »).</p>
     *
     * @param served          les surcharges, jamais null
     * @param activeSignature l'index de la signature active (0 sans
     *                        désignation — hors bornes : la première)
     * @param active          l'index du paramètre actif, 0 pour le premier
     */
    public void set(List<Overload> served, int activeSignature, int active) {
        boolean wasShown = !overloads.isEmpty();
        List<Overload> previous = overloads;
        overloads = served == null ? List.of() : List.copyOf(served);
        activeParameter = Math.max(0, active);
        if (overloads.isEmpty()) {
            shownSignature = 0;
            lastServedActive = 0;
            peek = false;
            peekedByHold = false;
            return;
        }
        // LE MÊME APPEL vit (ses libellés demeurent) : l'aperçu et le
        // pas manuel survivent à la re-fusion ; l'appel QUI CHANGE
        // range l'aperçu (la signature fraîche se lit repliée).
        boolean sameCall = wasShown && sameOverloads(previous, overloads);
        if (!sameCall) {
            peek = false;
            peekedByHold = false;
        }
        // l'index du serveur peut dériver (hors bornes) : la PREMIÈRE
        // y vit — jamais l'effondrement ; le pas MANUEL tient tant
        // que le serveur ne change pas d'active (le miroir de la
        // référence), la liste qui RACCOURCIT y ramène
        boolean servedChanged = activeSignature != lastServedActive;
        if (!wasShown || servedChanged || shownSignature >= overloads.size()) {
            shownSignature = activeSignature >= 0 && activeSignature < overloads.size()
                    ? activeSignature : 0;
        }
        lastServedActive = activeSignature;
        // LA NAISSANCE joue le pop d'entrée (la carte qui se RE-FUSIONNE
        // — l'actif avance, la surcharge change — ne le rejoue pas :
        // la carte vivante reste stable à la frappe)
        if (!wasShown) {
            entryPop.open();
        }
    }

    /**
     * Les deux listes portent-elles le MÊME appel (mêmes libellés,
     * même ordre — les documentations et plages peuvent y fraîchir) ?
     */
    private static boolean sameOverloads(List<Overload> first, List<Overload> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int at = 0; at < first.size(); at++) {
            if (!first.get(at).label().equals(second.get(at).label())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Pose les libellés de l'indice d'aperçu (la source unique
     * localisée — l'hôte les rend, les défauts portent le français
     * courant).
     *
     * @param peek     l'indice de la carte repliée
     * @param collapse l'indice de la carte gonflée
     */
    public void setPeekLabels(String peek, String collapse) {
        this.peekHint = peek == null || peek.isEmpty()
                ? "Toucher pour voir la définition complète" : peek;
        this.collapseHint = collapse == null || collapse.isEmpty()
                ? "Toucher pour replier" : collapse;
    }

    /**
     * Pose la présence de la complétion (la cohabitation : la
     * carte qui ne tient pas AU-DESSUS de la ligne se range
     * au lieu d'y tomber sur la liste qui vit en dessous).
     *
     * @param alive la complétion vit-elle à cette trame ?
     */
    public void setCompletionAlive(boolean alive) {
        completionAlive = alive;
    }

    /** La carte vit-elle ? (au moins une surcharge) */
    public boolean isShown() {
        return !overloads.isEmpty();
    }

    /** Le pop d'entrée vit-il (la vue y réclame la trame suivante). */
    public boolean isPopAnimating() {
        return entryPop.isRunning();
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

    /** L'INDICE armé au DOWN ( l'UP y gonfle l'aperçu). */
    private boolean armedPeek;

    /**
     * Le doigt tombé sur la carte lui appartient : la RANGÉE DU
     * SÉLECTEUR (le compte « ‹ i/N › » y vit — la moitié gauche
     * recule, la droite avance, 36 dp de zone, le doigt vise large)
     * d'abord, l'INDICE D'APERÇU ensuite (le tap y gonfle — la
     * facture de la référence), le reste de la carte arme le côté du
     * sélecteur pareil (le geste poursuit sa vie vers l'éditeur hors
     * de la carte — elle ne prend jamais le focus).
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
        // LA RANGÉE DU SÉLECTEUR (elle vit AUSSI gonflée — les flèches y
        // parcourent les surcharges pendant l'aperçu, la discipline de
        // la référence : ses chevrons y consomment le tap avant la carte)
        float stepperBandBottom = poseY + dp(PAD_Y_DP) + stepperH()
                + (stepperH() > 0.0f ? dp(STEPPER_GAP_DP) : 0.0f);
        if (stepperH() > 0.0f && y < stepperBandBottom) {
            armedPeek = false;
            armedSide = x < poseX + cardW / 2.0f ? -1 : 1;
            return true;
        }
        // L'INDICE D'APERÇU (la bande du bas — le tap y GONFLE)
        if (!peek && hintBandTop >= 0.0f && y >= hintBandTop) {
            armedPeek = true;
            armedSide = 0;
            return true;
        }
        armedPeek = false;
        // LE SÉLECTEUR AU CORPS DE LA CARTE : la moitié gauche recule,
        // la droite avance ; SANS surcharges le tap ne fait rien
        armedSide = overloads.size() > 1
                ? (x < poseX + cardW / 2.0f ? -1 : 1) : 0;
        return true;
    }

    /**
     * Le relâchement joue le côté armé : la carte GONFLÉE d'abord —
     * le geste qui tient le gonflement le GARDE, le tap qui suit le
     * REPLIE (la discipline de la référence) ; l'INDICE armé gonfle
     * ensuite ; sans aperçu, la surcharge y bascule.
     *
     * @return vrai quand le côté armé s'est joué
     */
    public boolean onRelease() {
        if (peekedByHold) {
            peekedByHold = false;
            return true;
        }
        // LE SÉLECTEUR D'ABORD (il vit AUSSI gonflée — les flèches y
        // parcourent les surcharges pendant l'aperçu)
        if (armedSide != 0) {
            int side = armedSide;
            armedSide = 0;
            armedPeek = false;
            cycle(side);
            return true;
        }
        // la carte GONFLÉE se REPLIE au tap AVANT l'indice (le tap
        // replie d'abord — la discipline de la référence)
        if (peek) {
            peek = false;
            return true;
        }
        // L'INDICE armé GONFLE ( le tap sur « Toucher
        // pour voir la définition complète » y répond)
        if (armedPeek) {
            armedPeek = false;
            peek = true;
            return true;
        }
        return false;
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
        // LA COHABITATION  : la carte rangée par le
        // calcul (la complétion vit en dessous, l'au-dessus manque) ne
        // peint RIEN — la carte LOGIQUE vit (le moteur la re-pose à la
        // trame suivante), l'écran n'y voit qu'un absence discrète
        if (cardH <= 0.0f) {
            hintBandTop = -1.0f;
            return;
        }
        float popShift = entryPop.shiftPx(density);
        float popScale = entryPop.scaleFactor();
        int popAlpha = Math.max(0, Math.min(255,
                (int) (entryPop.alphaFactor() * 255.0f)));
        int popSave = canvas.save();
        canvas.translate(0.0f, popShift);
        if (popScale != 1.0f) {
            float pivotX = poseX + cardW / 2.0f;
            float pivotY = poseY + cardH / 2.0f;
            canvas.translate(pivotX, pivotY);
            canvas.scale(popScale, popScale);
            canvas.translate(-pivotX, -pivotY);
        }
        if (popAlpha < 255) {
            canvas.saveLayerAlpha(poseX - dp(2), poseY - dp(2),
                    poseX + cardW + dp(2), poseY + cardH + dp(2), popAlpha);
        }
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
        hintBandTop = -1.0f;
        if (peek) {
            // BORNES DU GONFLEMENT : la carte est plafonnée aux murs — la
            // signature entière et la documentation ne peignent JAMAIS
            // au-delà du bord (les rangées qui ne tiennent pas se taisent)
            float peekBottom = poseY + cardH - padY - hintH();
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
            cursorY = drawParameterDocumentation(canvas, poseX + padX, cursorY,
                    cardW - 2 * padX, poseY + cardH - (hintH() > 0.0f
                            ? hintH() + dp(2) : 0.0f));
        }
        // L'INDICE TAPPABLE ( la facture de la référence :
        // « Tap to peek full definition » sous la ligne repliée quand
        // l'aperçu vaut la peine, « Toucher pour replier » sur la carte
        // gonflée) — la bande se pose à la trame, le tap s'y arme
        if (hintH() > 0.0f) {
            hintBandTop = Math.max(cursorY, poseY + cardH - padY - hintH());
            mutedPaint.setFakeBoldText(false);
            canvas.drawText(peek ? collapseHint : peekHint,
                    poseX + padX, hintBandTop + secondaryPx() * 0.8f, mutedPaint);
        }
        canvas.restoreToCount(popSave);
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
     * la documentation du paramètre actif, l'indice d'aperçu), bornée
     * aux murs de la vue.
     *
     * <p>LA COHABITATION  : quand la complétion vit en
     * dessous, la carte qui ne tient pas AU-DESSUS se RANGE (hauteur
     * nulle — elle ne tombera pas sur la liste) ; elle revient dès
     * que la place revient.</p>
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
        float hint = hintH();
        float maxH = peek
                ? Math.max(dp(160), Math.min(dp(420), metrics.viewHeight() * 0.6f))
                : Math.max(dp(120), Math.min(dp(240), metrics.viewHeight() * 0.38f));
        cardH = Math.min(2 * padY + stepperH + (stepperH > 0.0f
                ? dp(STEPPER_GAP_DP) : 0.0f) + bodyH + hint, maxH);
        float aboveBottom = metrics.caretY() - gap;
        float aboveTop = aboveBottom - cardH;
        if (aboveTop >= margin) {
            poseY = aboveTop;
        } else if (completionAlive) {
            // LA COHABITATION : le dessous vit à la complétion — la
            // carte se RANGE (elle ne tombera pas sur la liste)
            cardH = 0.0f;
            return;
        } else {
            poseY = Math.min(metrics.caretY() + metrics.lineHeight() + gap,
                    Math.max(margin, metrics.viewHeight() - cardH - margin));
        }
        poseX = Math.max(margin,
                Math.min(metrics.caretX(), metrics.viewWidth() - cardW - margin));
    }

    /**
     * L'INDICE D'APERÇU vaut-il la peine ? (la facture de la référence
     * : l'indice ne vit que si l'aperçu APPORTE — la documentation du
     * paramètre actif existe OU la fenêtre éliderait des paramètres).
     */
    private boolean peekWorthwhile() {
        if (overloads.isEmpty()) {
            return false;
        }
        if (!parameterDocumentation().isEmpty()) {
            return true;
        }
        return SignatureLine.parameterCount(overloads.get(shownSignature).label(),
                rangesOf(shownSignature)) > SignatureLine.WINDOW_THRESHOLD;
    }

    /**
     * La hauteur de la rangée de l'INDICE D'APERÇU (0 : l'indice ne
     * vit pas — la carte gonflée le porte TOUJOURS, la repliée ne le
     * porte que quand l'aperçu vaut la peine).
     */
    private float hintH() {
        if (overloads.isEmpty() || (peek ? false : !peekWorthwhile())) {
            return 0.0f;
        }
        return secondaryPx() + dp(4);
    }

    /**
     * Les PLAGES du serveur de la surcharge montrée (null : le serveur
     * n'en porte pas, ou elles dérivent — la découpe locale reprend).
     */
    private int[][] rangesOf(int index) {
        List<int[]> ranges = overloads.get(index).parameterRanges();
        if (ranges.isEmpty()) {
            return null;
        }
        String label = overloads.get(index).label();
        int open = label.indexOf('(');
        int close = label.lastIndexOf(')');
        if (open < 0 || close <= open) {
            return null;
        }
        int[][] plain = ranges.toArray(new int[0][]);
        // LES BORNES DE CONFIANCE (le miroir de la référence : des
        // plages hors bornes ou désordonnées retombent sur la découpe
        // locale — jamais un surlignage faux)
        int previousEnd = open;
        for (int[] range : plain) {
            if (range.length != 2 || range[0] < previousEnd
                    || range[1] <= range[0] || range[1] > close) {
                return null;
            }
            previousEnd = range[1];
        }
        return plain;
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
     *
     * @return l'ordonnée APRÈS la dernière rangée peinte (la bande de
     * l'indice s'y pose)
     */
    private float drawParameterDocumentation(Canvas canvas, float x, float top,
            float width, float bottom) {
        String documentation = parameterDocumentation();
        if (documentation.isEmpty()) {
            return top;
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
        return Math.min(baseline - rowH * 0.2f, bottom);
    }

    /**
     * La signature FENÊTRÉE : la découpe et la fenêtre vivent en
     * SignatureLine (pures, à l'éprouve) — le paramètre ACTIF à
     * l'accent ET AU GRAS, les autres à l'encre du texte, l'élision
     * « … » à l'encre atténuée ; LE NOM NE S'ABRÈGE JAMAIS (le
     * défaut du terrain : « Scaffold(...… » — l'ajustement
     * mangeait le nom avec les paramètres ; la place qui manque
     * ferme la fenêtre d'abord, puis abrège les paramètres SEULS).
     */
    private void drawSignature(Canvas canvas, float x, float baseline,
            float room) {
        String label = overloads.get(shownSignature).label();
        List<SignatureLine.Segment> segments = SignatureLine.of(label,
                activeParameter, rangesOf(shownSignature),
                text -> textPaint.measureText(text), room);
        float cursor = x;
        for (SignatureLine.Segment segment : segments) {
            cursor = cut(canvas, segment.text(), cursor, baseline,
                    segment.active() ? accentPaint
                            : segment.muted() ? mutedPaint : textPaint,
                    segment.active());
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
