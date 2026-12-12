package jo.pigma.editor;

import java.util.List;
import jo.pigma.editor.changes.LineChange;
import jo.pigma.editor.folding.FoldBounds;
import jo.pigma.editor.folding.FoldModel;
import jo.pigma.editor.gutter.Gutter;
import jo.pigma.editor.gutter.GutterColumns;
import jo.pigma.editor.internal.render.GutterPainter;

/** L'hôte du peintre de la gouttière (la vue y dit son état). */
final class GutterHost implements GutterPainter.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    GutterHost(EditorView view) {
        this.view = view;
    }

    @Override
    public Gutter gutter() {
        return view.gutter;
    }

    @Override
    public GutterColumns columns() {
        return view.columns;
    }

    @Override
    public FoldBounds foldBounds() {
        return view.foldBounds;
    }

    @Override
    public FoldModel folds() {
        return view.folds;
    }

    @Override
    public List<LineChange> changeStretches() {
        return view.changeStretches;
    }

    @Override
    public int gutterGlyph(int line, int caretLine) {
        return view.touchActions().gutterGlyph(line, caretLine);
    }

    @Override
    public int caretLine() {
        return view.caretLine();
    }

    @Override
    public int lineCount() {
        return view.buffer.getLineCount();
    }

    @Override
    public boolean isHidden(int line) {
        return view.isHidden(line);
    }

    @Override
    public int visibleIndexOf(int line) {
        return view.visibleIndexOf(line);
    }

    @Override
    public boolean lineNumbersEnabled() {
        return view.lineNumbersEnabled;
    }

    @Override
    public float lineBaseline(int line) {
        return view.lineBaseline(line);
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
    public float fontBottom() {
        return view.fontMetrics.bottom;
    }

    @Override
    public float viewHeight() {
        return view.getHeight();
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
}
