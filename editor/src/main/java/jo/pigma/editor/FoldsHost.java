package jo.pigma.editor;

import java.util.List;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.FoldModel;
import jo.pigma.editor.internal.fold.FoldingController;
import jo.pigma.lsp.LspFoldingRange;
import jo.pigma.syntax.StructureDocument;

/** L'hôte du contrôleur des plis (la vue y dit son état). */
final class FoldsHost implements FoldingController.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    FoldsHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public FoldModel folds() {
        return view.folds;
    }

    @Override
    public StructureDocument structure() {
        return view.documents.structure();
    }

    @Override
    public List<LspFoldingRange> serverFolds() {
        return view.serverFolds;
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public int trackedLineCount() {
        return view.trackedLineCount;
    }

    @Override
    public void setTrackedLineCount(int count) {
        view.trackedLineCount = count;
    }

    @Override
    public void setCaret(int offset) {
        view.selection.setCaret(offset);
    }

    @Override
    public void ensureCaretVisible() {
        view.caretViewport.ensureCaretVisible();
    }

    @Override
    public void rebuildFoldLayout() {
        view.rebuildFoldLayout();
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }
}
