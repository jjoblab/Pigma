package jo.pigma.editor;

import java.util.List;
import jo.pigma.core.UndoStack;
import jo.pigma.editor.internal.doc.DocumentSession;
import jo.pigma.syntax.LanguageSyntax;

/** L'hôte de la vie du document (la vue y dit son état). */
final class SessionHost implements DocumentSession.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    SessionHost(EditorView view) {
        this.view = view;
    }

    @Override
    public LanguageSyntax language() {
        return view.documents.language();
    }

    @Override
    public String text() {
        return view.buffer.toString();
    }

    @Override
    public int length() {
        return view.buffer.length();
    }

    @Override
    public int lineCount() {
        return view.buffer.getLineCount();
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public int anchor() {
        return view.selection.anchor();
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
    public Object hostDocument() {
        return view.hostDocument;
    }

    @Override
    public java.util.SortedSet<Integer> foldedHeaders() {
        return view.folds.foldedHeaders();
    }

    @Override
    public UndoStack.History exportHistory() {
        return view.undoStack.exportHistory();
    }

    @Override
    public void loadDocument(LanguageSyntax lang, String text) {
        view.setLanguage(lang, text);
    }

    @Override
    public void setHostDocument(Object identity) {
        view.setHostDocument(identity);
    }

    @Override
    public void importHistory(UndoStack.History history) {
        view.undoStack.importHistory(history);
    }

    @Override
    public void foldLine(int header) {
        view.folds.fold(header);
    }

    @Override
    public void rebuildFoldLayout() {
        view.rebuildFoldLayout();
    }

    @Override
    public void setSelection(int start, int end) {
        view.setSelection(start, end);
    }

    @Override
    public void clearSelectionAnchor() {
        view.selection.setAnchor(-1);
    }

    @Override
    public void setCaret(int offset) {
        view.selection.setCaret(offset);
    }

    @Override
    public void setScroll(float x, float y) {
        view.scrollX = x;
        view.scrollY = y;
    }

    @Override
    public void clampCaret() {
        view.caretViewport.clampCaret();
    }

    @Override
    public void closeCompletionCard() {
        view.completionCard.set(List.of(), "");
    }

    @Override
    public void forgetSuggestionWord() {
        view.suggestionWordStart = -1;
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }

    @Override
    public void forgetPendingDocumentation() {
        view.suggestionController.forgetPendingDocumentation();
    }
}
