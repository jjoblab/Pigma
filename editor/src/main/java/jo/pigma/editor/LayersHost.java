package jo.pigma.editor;

import java.util.List;
import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.internal.render.LayersPainter;
import jo.pigma.lsp.LspRange;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;

/** L'hôte des couches du texte (l'état y se lit au moment de peindre). */
final class LayersHost implements LayersPainter.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    LayersHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public boolean hasSelection() {
        return view.hasSelection();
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
    public int selectionCaret() {
        return view.selection.caret();
    }

    @Override
    public String searchQuery() {
        return view.search.query();
    }

    @Override
    public int[] searchMatches() {
        return view.search.matches();
    }

    @Override
    public int searchCurrentIndex() {
        return view.search.currentIndex();
    }

    @Override
    public List<LspRange> serverHighlights() {
        return view.serverHighlights;
    }

    @Override
    public List<jo.pigma.lsp.LspDiagnostic> serverDiagnostics() {
        return view.serverDiagnostics;
    }

    @Override
    public DiagnosticsDocument diagnostics() {
        return view.diagnostics;
    }

    @Override
    public int analysisRevision() {
        return view.analysisRevision;
    }

    @Override
    public StructureDocument.BlockRange scopeRange() {
        return view.scopeRange;
    }

    @Override
    public StructureDocument.BracketPair bracketPair() {
        return view.bracketPair;
    }

    @Override
    public int caretLine() {
        return view.caretLine();
    }

    @Override
    public int tabColumns() {
        return view.tabColumns;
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
    public int visibleLineCount() {
        return view.visibleLineCount();
    }

    @Override
    public float lineBaseline(int line) {
        return view.lineBaseline(line);
    }

    @Override
    public float paddingLeft() {
        return view.getPaddingLeft();
    }

    @Override
    public float paddingTop() {
        return view.getPaddingTop();
    }

    @Override
    public float paddingRight() {
        return view.getPaddingRight();
    }

    @Override
    public int viewWidth() {
        return view.getWidth();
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
    public float dp(int units) {
        return view.dp(units);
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
    public SyntaxDocument syntaxDocument() {
        return view.documents.syntax();
    }

    @Override
    public StructureDocument structureDocument() {
        return view.documents.structure();
    }
}
