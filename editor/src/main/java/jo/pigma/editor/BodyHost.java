package jo.pigma.editor;

import java.util.List;
import jo.pigma.analysis.SemanticDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.internal.render.TextBodyPainter;
import jo.pigma.lsp.LspInlayHint;
import jo.pigma.lsp.LspSemanticToken;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/** L'hôte du corps du texte (l'état y se lit au moment de peindre). */
final class BodyHost implements TextBodyPainter.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    BodyHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public SyntaxDocument syntaxDocument() {
        return view.documents.syntax();
    }

    @Override
    public SemanticDocument semanticDocument() {
        return view.documents.semantic();
    }

    @Override
    public List<LspSemanticToken> serverSemantics() {
        return view.serverSemantics;
    }

    @Override
    public java.util.BitSet servedLines() {
        return view.servedLines;
    }

    @Override
    public List<LspInlayHint> inlayHints() {
        return view.inlayHints;
    }

    @Override
    public SyntaxTheme theme() {
        return view.theme;
    }

    @Override
    public int composingStart() {
        return view.composingStart;
    }

    @Override
    public int composingEnd() {
        return view.composingEnd;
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
    public float paddingLeft() {
        return view.getPaddingLeft();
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
    public float dp(int units) {
        return view.dp(units);
    }

    @Override
    public int wrapRowStartColumn(int line, int row) {
        return view.wrapModel.rowStartColumn(line, row);
    }

    @Override
    public int foldEndLine(int line) {
        return view.foldBounds.foldEndLine(line);
    }
}
