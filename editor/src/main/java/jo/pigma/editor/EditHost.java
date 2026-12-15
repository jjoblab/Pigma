package jo.pigma.editor;

import java.util.List;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.UndoStack;
import jo.pigma.editor.internal.edit.EditCommands;
import jo.pigma.editor.popups.LocalHistory;
import jo.pigma.lsp.LspTextEdit;
import jo.pigma.syntax.LanguageSyntax;

/** L'hôte des commandes d'édition (la vue y dit son état). */
final class EditHost implements EditCommands.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    EditHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public UndoStack undoStack() {
        return view.undoStack;
    }

    @Override
    public LocalHistory localHistory() {
        return view.localHistory;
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
    public CharSequence selectedText() {
        return view.selectedText();
    }

    @Override
    public boolean hasSelection() {
        return view.hasSelection();
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public int suggestionWordStart() {
        return view.suggestionWordStart;
    }

    @Override
    public LanguageSyntax language() {
        return view.documents.language();
    }

    @Override
    public String pendingEditLabel() {
        return view.pendingEditLabel;
    }

    @Override
    public void setPendingEditLabel(String label) {
        view.pendingEditLabel = label;
    }

    @Override
    public void beginBatchedEdit() {
        view.beginBatchedEdit();
    }

    @Override
    public boolean batchedEdit() {
        return view.batchedEdit;
    }

    @Override
    public void ensureCaretVisible() {
        view.caretViewport.ensureCaretVisible();
    }

    @Override
    public void endBatchedEdit() {
        view.endBatchedEdit();
    }

    @Override
    public CharSequence clipboardText() {
        return view.serverMenus().clipboardText();
    }

    @Override
    public void placeClipboard(String label, CharSequence text) {
        view.serverMenus().placeClipboard(label, text);
    }

    @Override
    public void forgetClipboardProbeFrame() {
        view.clipboardProbeFrame = -1;
    }

    @Override
    public boolean applyTextEdits(List<jo.pigma.lsp.LspTextEdit> edits) {
        return view.searchFlows().applyTextEdits(edits);
    }

    @Override
    public void setSelection(int start, int end) {
        view.setSelection(start, end);
    }

    @Override
    public void setCaret(int offset) {
        view.selection.setCaret(offset);
    }

    @Override
    public void setAnchor(int offset) {
        view.selection.setAnchor(offset);
    }

    @Override
    public int anchor() {
        return view.selection.anchor();
    }

    @Override
    public void clearComposing() {
        view.imeReporter().clearComposing();
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }
}
