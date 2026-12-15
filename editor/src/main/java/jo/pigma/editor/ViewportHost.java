package jo.pigma.editor;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.internal.view.CaretAndViewport;

/** L'hôte du curseur et de la fenêtre (la vue y dit son état). */
final class ViewportHost implements CaretAndViewport.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    ViewportHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public void setCaret(int offset) {
        view.selection.setCaret(offset);
    }

    @Override
    public void clearSelectionAnchor() {
        view.selection.setAnchor(-1);
    }

    @Override
    public void revealCaret() {
        view.revealCaret();
    }

    @Override
    public void moveCaretVertically(int lines) {
        view.caretViewport.moveCaretVertically(lines);
    }

    @Override
    public void ensureCaretVisible() {
        view.caretViewport.ensureCaretVisible();
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }

    @Override
    public void syncLayoutMetrics() {
        view.syncLayoutMetrics();
    }

    @Override
    public float revealLine(int line, float topInset, float bottomInset) {
        float inset = view.stickyLinesShown ? topInset : 0.0f;
        return view.layout.revealLine(line, view.scrollY, inset, bottomInset);
    }

    @Override
    public void setScrollY(float value) {
        view.scrollY = value;
    }

    @Override
    public void setScrollX(float value) {
        view.scrollX = value;
    }

    @Override
    public float maxScrollX() {
        return view.maxScrollX();
    }

    @Override
    public float viewWidth() {
        return view.getWidth();
    }

    @Override
    public float paddingRight() {
        return view.getPaddingRight();
    }

    @Override
    public float stickyBandBottom() {
        return view.stickyBandBottom();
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
    public float lineHeight() {
        return view.lineHeight;
    }

    @Override
    public float charWidth() {
        return view.charWidth;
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
    public int lineOfVisibleIndex(int index) {
        return view.lineOfVisibleIndex(index);
    }
}
