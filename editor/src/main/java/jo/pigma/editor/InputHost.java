package jo.pigma.editor;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.internal.input.InputBridge;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.editor.popups.KeyboardCard;

/** L'hôte du pont du clavier (la vue y dit son état). */
final class InputHost implements InputBridge.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    InputHost(EditorView view) {
        this.view = view;
    }

    @Override
    public int caret() {
        return view.selection.caret();
    }

    @Override
    public int documentRevision() {
        return view.buffer.getRevision();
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
    public void setComposingStart(int start) {
        view.composingStart = start;
        // la région candidates se dit au clavier —
        // la pose de l'ancre et celle de la fin ne paient qu'un
        // rapport (le message se déduit)
        view.imeReporter().scheduleImeReport();
    }

    @Override
    public void setComposingEnd(int end) {
        view.composingEnd = end;
        view.imeReporter().scheduleImeReport();
    }

    @Override
    public boolean reportCursorAnchor(int mode) {
        return view.imeReporter().reportCursorAnchor(mode);
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public KeyboardCard openCard() {
        return view.serverMenus().openCard();
    }

    @Override
    public CompletionCard completionCard() {
        return view.completionCard;
    }

    @Override
    public void askChosenDocumentation() {
        view.completionEngine().askChosenDocumentation();
    }

    @Override
    public boolean acceptGhostText() {
        return view.completionEngine().acceptGhostText();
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
    public CharSequence selectedText() {
        return view.selectedText();
    }

    @Override
    public void applyEdit(int start, int end, CharSequence text) {
        view.editCommands.applyEdit(start, end, text);
    }

    @Override
    public void beginBatch() {
        // LE BATCH D'ANNULATION : la composition
        // d'un clavier logiciel y vaut UNE unité — begin/
        // endBatchEdit du protocole IME y passent
        view.undoStack.beginBatchEdit();
    }

    @Override
    public void endBatch() {
        view.undoStack.endBatchEdit();
    }

    @Override
    public void clearComposing() {
        view.imeReporter().clearComposing();
    }

    @Override
    public void deleteAround(int left, int right) {
        view.editCommands.deleteAround(left, right);
    }

    @Override
    public void moveCaret(int delta) {
        view.caretViewport.moveCaret(delta);
    }

    @Override
    public void moveCaretVertically(int delta) {
        view.caretViewport.moveCaretVertically(delta);
    }

    @Override
    public void setSelection(int start, int end) {
        view.setSelection(start, end);
    }

    @Override
    public void armTypingOrigin() {
        view.completionOrigin = EditorView.COMPLETION_ORIGIN_TYPED;
    }

    @Override
    public void armSuggestions() {
        view.suggestionsArmed = true;
        // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : l'armement de la saisie est UN
        // ÉVÉNEMENT — la carte s'y re-filtre à SA survenue (la
        // mutation a PRÉCÉDÉ l'armement : ses événements ont
        // re-filtré DÉSARMÉS, la re-naissance armée se fait ici)
        view.completionEngine().updateSuggestions();
    }
}
