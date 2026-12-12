package jo.pigma.editor;

import android.graphics.Paint;
import jo.pigma.editor.internal.render.OverlayPainter;

final class OverlayHost implements OverlayPainter.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    OverlayHost(EditorView view) {
        this.view = view;
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public int length() {
        return view.buffer.length();
    }

    @Override
    public int selectionStart() {
        return view.selectionStart();
    }

    @Override
    public int selectionEnd() {
        return view.selectionEnd();
    }

    @Override
    public boolean hasSelection() {
        return view.hasSelection();
    }

    @Override
    public boolean isTextDragging() {
        return view.touch.isTextDragging();
    }

    @Override
    public int dropOffset() {
        return view.touch.dropOffset();
    }

    @Override
    public int lineOfOffset(int offset) {
        return view.buffer.lineOfOffset(offset);
    }

    @Override
    public int lineStart(int line) {
        return view.buffer.getLineStart(line);
    }

    @Override
    public boolean isHidden(int line) {
        return view.isHidden(line);
    }

    @Override
    public int firstVisibleLine() {
        return view.firstVisibleLine();
    }

    @Override
    public int lastVisibleLine() {
        return view.lastVisibleLine();
    }

    @Override
    public int visibleIndexOf(int line) {
        return view.visibleIndexOf(line);
    }

    @Override
    public float[] handleCenter(int offset) {
        return view.touchActions().handleCenter(offset);
    }

    @Override
    public Paint squigglePaint() {
        return view.squigglePaint;
    }

    @Override
    public float squiggleBottom(float baseline) {
        // la facture de la référence : l'onde vit à dp(2) SOUS le
        // BAS DE LA LIGNE — baseline + view.fontMetrics.bottom est le bas
        // de la police, view.lineHeight - 2 est le bas de la ligne
        float lineBottom = baseline + view.fontMetrics.bottom;
        float rowBottom = baseline - view.fontMetrics.top + view.lineHeight;
        return Math.min(lineBottom + hostDp(2), rowBottom - hostDp(2));
    }

    /** Le dp local à la vue (le hôte interne n'a pas dp()). */
    private float hostDp(int value) {
        return view.dp(value);
    }

    @Override
    public Paint handlePaint() {
        return view.handlePaint;
    }

    @Override
    public Paint handleCorePaint() {
        return view.handleCorePaint;
    }

    @Override
    public float caretWidth() {
        return view.caretWidth;
    }

    @Override
    public boolean caretLit() {
        return view.caretLit();
    }

    @Override
    public float fontBottom() {
        return view.fontMetrics.bottom;
    }

    @Override
    public float charWidth() {
        return view.charWidth;
    }

    @Override
    public float lineHeight() {
        return view.lineHeight;
    }

    @Override
    public float fontTop() {
        return view.fontMetrics.top;
    }

    @Override
    public float scrollX() {
        return view.scrollX;
    }

    @Override
    public float scrollY() {
        return view.scrollY;
    }

    @Override
    public float paddingTop() {
        return view.getPaddingTop();
    }

    @Override
    public float paddingLeft() {
        return view.getPaddingLeft();
    }

    @Override
    public float dp(int value) {
        return view.dp(value);
    }

    @Override
    public float viewportWidth() {
        return view.getWidth();
    }
}
