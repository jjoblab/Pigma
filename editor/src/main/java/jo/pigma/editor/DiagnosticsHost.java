package jo.pigma.editor;

import java.util.List;
import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.EditorView.AssistantProvider;
import jo.pigma.editor.EditorView.DiagnosticProvider;
import jo.pigma.editor.EditorView.QuickActionProvider;
import jo.pigma.editor.internal.diag.DiagnosticController;
import jo.pigma.editor.popups.PopupStrings;

/** L'hôte du contrôleur des view.diagnostics (la vue y dit son état). */
final class DiagnosticsHost
        implements DiagnosticController.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    DiagnosticsHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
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
    public DiagnosticProvider diagnosticProvider() {
        return view.diagnosticProvider;
    }

    @Override
    public QuickActionProvider serverQuickActionProvider() {
        return view.serverQuickActionProvider;
    }

    @Override
    public AssistantProvider assistantProvider() {
        return view.assistantProvider;
    }

    @Override
    public List<jo.pigma.lsp.LspDiagnostic> serverDiagnostics() {
        return view.serverDiagnostics;
    }

    @Override
    public PopupStrings popupStrings() {
        return view.popupStrings;
    }

    @Override
    public void applyEdit(int start, int end, String text) {
        view.applyEdit(start, end, text);
    }

    @Override
    public void releaseAnalysisThrottle() {
        view.releaseAnalysisThrottle();
    }

    @Override
    public void caretTo(int offset) {
        view.caretTo(offset);
    }
}
