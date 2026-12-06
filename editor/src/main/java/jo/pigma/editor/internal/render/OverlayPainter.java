package jo.pigma.editor.internal.render;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * LE PEINTRE DES SURCOUCHES DU CURSEUR : le curseur (au point de
 * dépôt pendant le traîné-déposé), les poignées de sélection (un
 * cercle sous chaque borne, un cœur blanc — les coordonnées du
 * tactile et du dessin coïncident en tout point) et l'âme ondulée
 * des soulignés de diagnostic.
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
        canvas.drawRect(x, top + host.dp(2), x + host.caretWidth(),
                top + host.lineHeight() - host.dp(2), caretPaint);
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
        host.squigglePaint().setColor(color);
        float y = baseline + host.dp(3);
        float half = host.charWidth() / 2.0f;
        if (half < 1.0f) {
            half = 1.0f;
        }
        wave.reset();
        wave.moveTo(fromX, y);
        boolean up = true;
        for (float x = fromX; x < toX; x += half) {
            float nextX = Math.min(x + half, toX);
            wave.quadTo((x + nextX) / 2.0f,
                    up ? y - host.dp(2) * 1.25f : y + host.dp(2) * 1.25f,
                    nextX, y);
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

        /** La largeur du curseur. */
        float caretWidth();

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
    }
}
