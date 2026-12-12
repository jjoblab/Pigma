package jo.pigma.editor.internal.render;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/**
 * LE PEINTRE DES SURCOUCHES DU CURSEUR : le curseur (au point de
 * dépôt pendant le traîné-déposé), les poignées de sélection (un
 * cercle sous chaque borne, un cœur blanc — les coordonnées du
 * tactile et du dessin coïncident en tout point) et l'âme ondulée
 * des soulignés de diagnostic.
 *
 * <p>Le curseur clignote à la facture de l'éditeur de référence
 * (CodeAssist) : solide pendant toute frappe ou déplacement (il ne
 * s'efface qu'au repos — 530 ms), alterné ensuite par demi-cycles
 * de 530 ms, caché hors focus et sous une sélection vivante — la
 * phase vit chez l'hôte ({@code caretLit()}), le peintre la lit à
 * la trame.</p>
 *
 * <p>Le peintre détient le chemin de l'âme ondulée (réutilisé —
 * aucune allocation par trame) ; l'état (le curseur, la
 * sélection, le geste) vit chez l'hôte et s'y lit au moment de
 * peindre. La loupe de précision et la pastille du texte traîné
 * demeurent dans la vue : elles lisent le bitmap caché de la
 * loupe et le geste du traîné — leur extraction exigerait un
 * hôte de trente méthodes.</p>
 */
public final class OverlayPainter {

    /** La vue hôte (l'état et les mesures y vivent). */
    private final Host host;

    /** Le pinceau du curseur (la vue le partage). */
    private final Paint caretPaint;

    /** Le chemin de l'âme ondulée (réutilisé — jamais alloué par trame). */
    private final Path wave = new Path();

    /**
     * Un peintre neuf.
     *
     * @param host       la vue hôte
     * @param caretPaint le pinceau du curseur (la vue le détient)
     */
    public OverlayPainter(Host host, Paint caretPaint) {
        this.host = host;
        this.caretPaint = caretPaint;
    }

    /**
     * Peint le curseur : au point de dépôt pendant le
     * traîné-déposé (le doigt y voit où le texte se posera), au
     * caret sinon ; les lignes hors fenêtre ou cachées ne le
     * portent pas.
     *
     * @param canvas le canevas de la trame
     */
    public void drawCaret(Canvas canvas) {
        // hors focus ou sélection vivante : le curseur ne se peint pas
        // (la leçon de la référence — le caret marque la POSITION de
        // frappe, une sélection vivante tient déjà le texte sous les
        // yeux)
        if (!host.caretLit()) {
            return;
        }
        // le temps du traîné-déposé, le curseur se dessine au point de
        // dépôt : le doigt y voit où le texte se posera
        int offset = Math.min(
                host.isTextDragging() ? host.dropOffset() : host.caret(),
                host.length());
        int line = host.lineOfOffset(offset);
        if (line < host.firstVisibleLine() || line > host.lastVisibleLine()
                || host.isHidden(line)) {
            return;
        }
        int column = offset - host.lineStart(line);
        float x = host.paddingLeft() + column * host.charWidth();
        float top = host.paddingTop() + host.visibleIndexOf(line)
                * host.lineHeight() - host.scrollY();
        // LA HAUTEUR DU CADRE DE PAIRE (le terrain du terrain : « il
        // est plus long que le petit rectangle qui entoure les {} ») :
        // la barre vit de la HAUTEUR DE LA POLICE à la baseline — la
        // même géométrie que le cadre d'une paire d'accolades
        // surlignée, plus jamais la hauteur de ligne entière
        float baseline = top - host.fontTop();
        float glyphTop = baseline + host.fontTop() + host.dp(2);
        float glyphBottom = baseline + host.fontBottom() - host.dp(2);
        canvas.drawRect(x, glyphTop, x + host.caretWidth(),
                glyphBottom, caretPaint);
    }

    /**
     * LES BORNES DU CLIGNOTEMENT : le rectangle du curseur aux
     * coordonnées de la VUE — le demi-cycle du clignotement
     * n'invalide QUE lui (la gouttière, la minimap, la sélection
     * et les cartes ne se repeignent plus au rythme du curseur,
     * la facture de la référence : le rectangle sale dit à la
     * vue ce qu'elle repeint). La géométrie y est celle du
     * dessin ({@link #drawCaret(Canvas)}) : le curseur du point
     * de dépôt pendant le traîné, le caret sinon, la hauteur du
     * glyphe — la translation du défilement s'y retire (les
     * bornes vivent chez la vue, le dessin vit dans sa
     * translation).
     *
     * <p>La phase ne s'y lit pas : le rectangle couvre le curseur
     * ALLUMÉ comme ÉTEINT (le demi-cycle repeint l'un par
     * l'autre) — c'est l'appelant qui sait si le clignotement
     * vit (le focus, l'absence de sélection).</p>
     *
     * @param out le rectangle à remplir (l'appelant le détient,
     *            jamais alloué à la trame)
     * @return vrai quand le curseur vit à l'écran (les bornes y
     *         se peignent) ; faux sinon (il est défilé hors
     *         fenêtre ou caché par un pli)
     */
    public boolean caretDirtyBounds(Rect out) {
        int offset = Math.min(
                host.isTextDragging() ? host.dropOffset() : host.caret(),
                host.length());
        if (offset < 0) {
            return false;
        }
        int line = host.lineOfOffset(offset);
        if (line < host.firstVisibleLine() || line > host.lastVisibleLine()
                || host.isHidden(line)) {
            return false;
        }
        int column = offset - host.lineStart(line);
        // les bornes aux coordonnées de la vue : la translation du
        // défilement horizontal s'y retire (le dessin vit dedans)
        float x = host.paddingLeft() + column * host.charWidth()
                - host.scrollX();
        float top = host.paddingTop() + host.visibleIndexOf(line)
                * host.lineHeight() - host.scrollY();
        float baseline = top - host.fontTop();
        float glyphTop = baseline + host.fontTop() + host.dp(2);
        float glyphBottom = baseline + host.fontBottom() - host.dp(2);
        float right = x + host.caretWidth();
        // le curseur entièrement défilé hors du cadre horizontal ne
        // rapporte rien à repeindre (la borne vide n'y sert pas)
        if (right <= 0.0f || x >= host.viewportWidth()) {
            return false;
        }
        out.left = Math.max(0, (int) Math.floor(x - 1.0f));
        out.top = (int) Math.floor(glyphTop);
        out.right = (int) Math.ceil(right + 1.0f);
        out.bottom = (int) Math.ceil(glyphBottom);
        return true;
    }

    /**
     * Peint les poignées de sélection : un cercle sous chaque borne
     * (au-dessus de la ligne si elle touche le bas de la vue), un
     * cœur blanc pour la visibilité — les bornes hors fenêtre ne
     * portent pas de poignée (on n'y toucherait pas).
     *
     * @param canvas le canevas de la trame
     */
    public void drawSelectionHandles(Canvas canvas) {
        if (!host.hasSelection()) {
            return;
        }
        drawHandle(canvas, host.selectionStart());
        drawHandle(canvas, host.selectionEnd());
    }

    /**
     * Peint une poignée : le centre vit aux coordonnées de la VUE
     * (le tactile y saisit) ; le dessin se peint DANS la
     * translation -scrollX du corps : le scrollX s'y rend AJOUTÉ,
     * une soustraction de plus le ferait glisser au défilement (la
     * bulle et la zone de saisie doivent coïncider en tout point).
     */
    private void drawHandle(Canvas canvas, int offset) {
        int line = host.lineOfOffset(offset);
        if (line < host.firstVisibleLine() || line > host.lastVisibleLine()
                || host.isHidden(line)) {
            return;
        }
        float[] center = host.handleCenter(offset);
        canvas.drawCircle(center[0] + host.scrollX(), center[1],
                host.dp(7), host.handlePaint());
        canvas.drawCircle(center[0] + host.scrollX(), center[1],
                host.dp(3), host.handleCorePaint());
    }

    /**
     * Peint l'âme ondulée d'un souligné de diagnostic : la vague se
     * dessine de la borne de début à la borne de fin, sous la
     * ligne de base — le chemin se réutilise (aucune allocation par
     * trame).
     *
     * @param canvas   le canevas de la trame
     * @param fromX    l'abscisse de début
     * @param toX      l'abscisse de fin
     * @param baseline la ligne de base du texte
     * @param color    la couleur de l'âme (la sévérité la porte)
     */
    public void drawSquiggle(Canvas canvas, float fromX, float toX,
            float baseline, int color) {
        if (toX <= fromX) {
            return;
        }
        // LA FACTURE DE LA RÉFÉRENCE (le terrain du terrain : « les
        // squiggle de diagnostic doit se comporter comme dans
        // codeassist ») : l'onde serrée et fine y vit — l'amplitude
        // 1,6 px, le pas 2,2 px, le trait 1,4 px, posée au BAS de la
        // LIGNE (y − 2 de la référence, pas la moitié de police sous la
        // ligne de base) — une Onde nette et discrète sous le mot
        host.squigglePaint().setColor(color);
        host.squigglePaint().setStrokeWidth(1.4f);
        float y = host.squiggleBottom(baseline);
        float amplitude = 1.6f;
        float step = 2.2f;
        wave.reset();
        wave.moveTo(fromX, y);
        boolean up = true;
        for (float x = fromX; x < toX; x += step) {
            float nextX = Math.min(x + step, toX);
            wave.lineTo(nextX, up ? y - amplitude : y + amplitude);
            up = !up;
        }
        canvas.drawPath(wave, host.squigglePaint());
    }

    /** La valeur bornée à l'intervalle. */
    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** La vue hôte du peintre des surcouches. */
    public interface Host {

        /** Le décalage du curseur. */
        int caret();

        /** La longueur du tampon. */
        int length();

        /** Le début de la sélection vivante. */
        int selectionStart();

        /** La fin de la sélection vivante. */
        int selectionEnd();

        /** Une sélection vit-elle ? */
        boolean hasSelection();

        /** Le geste tire-t-il le texte (glisser-déposer) ? */
        boolean isTextDragging();

        /** Le point de dépôt du traîné-déposé (-1 hors geste). */
        int dropOffset();

        /** La ligne d'un décalage. */
        int lineOfOffset(int offset);

        /** Le début d'une ligne. */
        int lineStart(int line);

        /** La ligne est-elle cachée par un pli. */
        boolean isHidden(int line);

        /** La première ligne visible. */
        int firstVisibleLine();

        /** La dernière ligne visible. */
        int lastVisibleLine();

        /** L'indice visible d'une ligne (les plis compactent). */
        int visibleIndexOf(int line);

        /** Le centre d'une poignée (les coordonnées de la vue). */
        float[] handleCenter(int offset);

        /** Le pinceau de l'âme ondulée (la vue le détient). */
        Paint squigglePaint();

        /** Le pinceau de la poignée (le cercle externe). */
        Paint handlePaint();

        /** Le pinceau du cœur de la poignée. */
        Paint handleCorePaint();

        /** Le BAS DE LIGNE où l'âme ondulée se pose (la facture de la
         * référence : deux pixels SOUS le bas de la ligne, pas sous la
         * ligne de base). */
        float squiggleBottom(float baseline);

        /** La largeur du curseur. */
        float caretWidth();

        /** Le curseur est-il ALLUMÉ ? (la phase du clignotement — le
         * repos du caret, le focus, l'absence de sélection).
         */
        boolean caretLit();

        /** Le bas de la police (le descendant sous la ligne de base). */
        float fontBottom();

        /** La largeur d'un caractère. */
        float charWidth();

        /** La hauteur d'une ligne. */
        float lineHeight();

        /** Le haut de la police. */
        float fontTop();

        /** Le défilement horizontal. */
        float scrollX();

        /** Le défilement vertical. */
        float scrollY();

        /** Le padding interne haut. */
        float paddingTop();

        /** Le padding interne gauche. */
        float paddingLeft();

        /** La conversion dp → px. */
        float dp(int value);

        /** La largeur du cadre de la vue (les bornes du
         * clignotement s'y bornent — le curseur défilé hors du
         * cadre horizontal ne rapporte rien à repeindre). */
        float viewportWidth();
    }
}
