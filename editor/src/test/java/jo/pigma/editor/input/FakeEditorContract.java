package jo.pigma.editor.input;

import java.util.ArrayList;
import java.util.List;

/**
 * Le faux contrat des tests du paquet input : un tampon de chaîne,
 * un curseur, un journal des gestes. Les éditions s'y journalisent
 * avec leur profondeur de batch (« E1 » : une édition dans un batch
 * ouvert — la sélection remplacée puis l'Entrée indentée ne forment
 * qu'UNE unité d'annulation).
 */
class FakeEditorContract implements EditorContract {

    /** Le tampon du document. */
    final StringBuilder doc = new StringBuilder();

    /** Le curseur. */
    int caret;

    /** L'ancre (-1 : aucune sélection). */
    int anchor = -1;

    /** La révision (elle bouge à chaque édition). */
    int revision;

    /** La profondeur de batch courante. */
    int batchDepth;

    /** Les gestes posés : « E » = édition, le nombre = la profondeur de batch. */
    final List<String> journal = new ArrayList<>();

    /** La carte à champ prend-elle la validation ? */
    boolean enterTaken;

    /** La carte de complétion prend-elle la validation ? */
    boolean completionTaken;

    /** Les caractères de validation de la complétion (collés — leur frappe pose le candidat retenu). */
    String commitCharacters = "";

    /** La carte à champ prend-elle l'effacement ? */
    boolean backspaceTaken;

    /** La proposition fantôme se pose-t-elle ? */
    boolean ghostTaken;

    FakeEditorContract(String text, int at) {
        doc.append(text);
        caret = at;
    }

    /** Le tampon en chaîne. */
    String text() {
        return doc.toString();
    }

    @Override
    public int caret() {
        return caret;
    }

    @Override
    public int documentRevision() {
        return revision;
    }

    @Override
    public int composingStart() {
        return -1;
    }

    @Override
    public int composingEnd() {
        return -1;
    }

    @Override
    public void setComposing(int start, int end) {
    }

    @Override
    public boolean hasSelection() {
        return anchor >= 0 && anchor != caret;
    }

    @Override
    public int selectionStart() {
        return Math.min(anchor, caret);
    }

    @Override
    public int selectionEnd() {
        return Math.max(anchor, caret);
    }

    @Override
    public CharSequence selectedText() {
        return hasSelection() ? doc.substring(selectionStart(),
                selectionEnd()) : null;
    }

    @Override
    public int length() {
        return doc.length();
    }

    @Override
    public CharSequence document() {
        return doc;
    }

    @Override
    public CharSequence textBetween(int start, int end) {
        return doc.substring(Math.max(0, start), Math.max(0, end));
    }

    @Override
    public void applyEdit(int start, int end, CharSequence text) {
        doc.replace(start, end, text.toString());
        caret = start + text.length();
        anchor = -1;
        revision++;
        journal.add("E" + batchDepth);
    }

    @Override
    public void beginBatch() {
        batchDepth++;
    }

    @Override
    public void endBatch() {
        batchDepth--;
    }

    @Override
    public void clearComposing() {
    }

    @Override
    public void deleteAround(int left, int right) {
        int from = Math.max(0, caret - left);
        int to = Math.min(doc.length(), caret + right);
        doc.delete(from, to);
        caret = from;
        anchor = -1;
        revision++;
        journal.add("E" + batchDepth);
    }

    @Override
    public boolean enterTaken() {
        return enterTaken;
    }

    @Override
    public boolean completionEnterTaken() {
        return completionTaken;
    }

    @Override
    public boolean completionCommitTaken(char ch) {
        if (commitCharacters.indexOf(ch) >= 0) {
            journal.add("C" + ch);
            return true;
        }
        return false;
    }

    @Override
    public boolean backspaceTaken() {
        return backspaceTaken;
    }

    @Override
    public boolean acceptGhostText() {
        return ghostTaken;
    }

    @Override
    public void moveCaret(int delta) {
        caret = Math.max(0, Math.min(doc.length(), caret + delta));
    }

    @Override
    public void moveCaretVertically(int delta) {
    }

    @Override
    public void setSelection(int start, int end) {
        caret = start;
        anchor = start == end ? -1 : end;
    }

    @Override
    public void armTyping() {
    }

    @Override
    public boolean reportCursorAnchor(int mode) {
        return true;
    }
}
