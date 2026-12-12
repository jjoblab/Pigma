package jo.pigma.editor;

import java.util.List;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextTransaction;
import jo.pigma.editor.internal.doc.DocumentSwitcher;

/** L'hôte du changement de document (la chirurgie d'état y vit). */
final class SwitchHost implements DocumentSwitcher.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    SwitchHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public void reopenSameDocument() {
        view.documentReturn.reopenSameDocument();
    }

    @Override
    public void clearChangeBars() {
        view.removeCallbacks(view.changeRecompute);
        view.changeBase = null;
        view.changeStretches = List.of();
        view.revertCard.close();
    }

    @Override
    public void suspendAnalysis() {
        view.analysisSuspended = true;
    }

    @Override
    public void analysisLost() {
        view.symbolIndex = null;
        view.diagnostics = null;
        view.indexBuilder = null;
        view.diagnosticsBuilder = null;
        view.analysisRevision = -1;
        view.lastAnalysisStartNanos = -Long.MAX_VALUE / 2;
        view.suggestionWordStart = -1;
    }

    @Override
    public void resetTransientUi() {
        view.documentReturn.resetTransientUi();
    }

    @Override
    public void popupsContextLost() {
        view.popups.contextLost();
    }

    @Override
    public void tellDocumentChanged() {
        view.tellDocumentChanged();
    }

    @Override
    public void clearServerViews() {
        view.analysisBridge().setServerHighlights(List.of());
        view.analysisBridge().setInlayHints(List.of());
        view.analysisBridge().setServerFoldRegions(null);
        view.analysisBridge().setServerSemantics(List.of());
        view.quickActionsRevision = -1;
        view.quickActions = List.of();
    }

    @Override
    public void clearLocalHistory() {
        view.localHistory.clear();
    }

    @Override
    public void forgetSelectionAndSearch() {
        view.selection.setAnchor(-1);
        view.search.forget();
    }

    @Override
    public void replaceWholeText(String text) {
        try (TextTransaction transaction = view.undoStack.newTransaction()) {
            transaction.replace(0, view.buffer.length(), text);
        }
        // le chargement n'est pas une édition à défaire : l'histoire
        // repart vide (les unités de l'ancien texte y désigneraient
        // des décalages sans sens dans le nouveau)
        view.undoStack.clear();
    }

    @Override
    public void resumeAnalysis() {
        view.analysisSuspended = false;
    }

    @Override
    public void clearFolds() {
        view.folds.clear();
        view.rebuildFoldLayout();
    }

    @Override
    public void resetFrameStats() {
        view.odometer().resetWorstFrame();
    }

    @Override
    public void invalidatePlans() {
        view.odometer.invalidatePlans();
    }

    @Override
    public void resetScroll() {
        view.scrollY = 0.0f;
        view.scrollX = 0.0f;
    }

    @Override
    public void moveCaretToStart() {
        view.selection.setAnchor(-1);
        view.selection.setCaret(0);
        view.caretViewport.clampCaret();
        view.caretViewport.ensureCaretVisible();
    }

    @Override
    public void restartInput() {
        view.imeReporter().restartInputForNewDocument();
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }
}
