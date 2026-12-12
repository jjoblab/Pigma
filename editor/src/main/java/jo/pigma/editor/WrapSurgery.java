package jo.pigma.editor;

import jo.pigma.editor.folding.FoldModel;
import jo.pigma.editor.internal.layout.LayoutModel;
import jo.pigma.editor.folding.StickyLines;
import jo.pigma.editor.folding.WrapModel;
import jo.pigma.editor.changes.LineChange;
import jo.pigma.editor.changes.LineDiffer;
import jo.pigma.editor.gutter.Gutter;
import jo.pigma.editor.gutter.GutterColumns;
import jo.pigma.editor.gutter.Minimap;
import jo.pigma.editor.input.EditorContract;
import jo.pigma.editor.input.EditorInputConnection;
import jo.pigma.editor.selection.SelectionState;
import jo.pigma.editor.ai.GhostTextState;
import jo.pigma.editor.popups.GotoBar;
import jo.pigma.editor.popups.HistoryCard;
import jo.pigma.editor.popups.RevertCard;
import jo.pigma.editor.popups.UsageCard;
import jo.pigma.editor.popups.ColorPickerCard;
import jo.pigma.editor.popups.InfoPopup;
import jo.pigma.editor.popups.LocalHistory;
import jo.pigma.editor.popups.DiagnosticCard;
import jo.pigma.editor.popups.ActionRegistry;
import jo.pigma.editor.popups.BadgePop;
import jo.pigma.editor.popups.PopupStrings;
import jo.pigma.editor.internal.diag.DiagnosticController;
import jo.pigma.editor.internal.diag.FrameOdometer;
import jo.pigma.editor.internal.doc.DocumentSwitcher;
import jo.pigma.editor.internal.doc.DocumentSession;
import jo.pigma.editor.internal.fold.FoldingController;
import jo.pigma.editor.internal.render.GutterPainter;
import jo.pigma.editor.internal.render.LayersPainter;
import jo.pigma.editor.internal.render.TextBodyPainter;
import jo.pigma.editor.internal.render.OverlayPainter;
import jo.pigma.editor.internal.view.CaretAndViewport;
import jo.pigma.editor.internal.edit.EditCommands;
import jo.pigma.editor.internal.input.InputBridge;
import jo.pigma.editor.internal.suggest.SuggestionController;
import jo.pigma.editor.internal.popups.PopupCoordinator;
import jo.pigma.editor.popups.PopupStyle;
import jo.pigma.editor.popups.QuickActionCard;
import jo.pigma.editor.popups.RenameCard;
import jo.pigma.editor.internal.render.Painter;
import jo.pigma.editor.internal.search.SearchController;
import jo.pigma.editor.internal.scroll.ScrollController;
import jo.pigma.editor.internal.touch.PinchController;
import jo.pigma.editor.internal.touch.TouchController;
import jo.pigma.editor.popups.PopupMetrics;
import jo.pigma.editor.popups.PopupHost;
import jo.pigma.editor.popups.ProblemsCard;
import jo.pigma.editor.popups.ClipboardCard;
import jo.pigma.editor.popups.ClipboardHistory;
import jo.pigma.editor.popups.StructureCard;
import jo.pigma.editor.popups.TargetCard;
import jo.pigma.editor.popups.ImportBubbleCard;
import jo.pigma.editor.popups.PreviewCard;
import jo.pigma.editor.popups.GotoCard;
import jo.pigma.editor.popups.RecentCard;
import jo.pigma.editor.popups.RecentFiles;
import jo.pigma.editor.popups.RenamePreviewCard;
import jo.pigma.editor.popups.AiEditBar;
import jo.pigma.editor.popups.AiDiffCard;
import jo.pigma.editor.popups.SurroundCard;
import jo.pigma.editor.popups.SnippetCard;
import jo.pigma.editor.popups.SnippetRegistry;
import jo.pigma.editor.popups.VirtualRows;
import jo.pigma.editor.popups.SearchBar;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.editor.popups.OverflowCard;
import jo.pigma.editor.popups.SelectionBar;
import jo.pigma.editor.popups.SignatureCard;
import jo.pigma.lsp.LspFoldingRange;
import jo.pigma.lsp.LspInlayHint;
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspSemanticToken;
import jo.pigma.lsp.LspTextEdit;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.analysis.SymbolIndex;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.core.TextTransaction;
import jo.pigma.core.UndoStack;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/**
 * LA CHIRURGIE DE LA COUPE : le satellite du paquet de la vue — la
 * coupe incrémentale s'y coud (la fenêtre de lignes de l'édition se
 * re-mesure au tampon, la queue des longueurs se décale du delta), le
 * modèle s'y rebâtit aux bascules (l'ouverture, la largeur, le corps).
 */
final class WrapSurgery {

    private final EditorView view;

    WrapSurgery(EditorView view) {
        this.view = view;
    }

    void wrapEdited(int start, int insertedLength) {
        if (view.charWidth <= 0.0f) {
            return;
        }
        int bound = view.buffer.length();
        int firstLine = view.buffer.lineOfOffset(Math.min(start, bound));
        int lastLine = view.buffer.lineOfOffset(
                Math.min(start + insertedLength, bound));
        int windowLines = lastLine - firstLine + 1;
        if (windowLines > view.editWindowLengths.length) {
            int capacity = Math.max(windowLines, view.editWindowLengths.length * 2);
            view.editWindowLengths = new int[capacity];
            view.editWindowIndents = new int[capacity];
        }
        for (int line = firstLine, at = 0; at < windowLines; line++, at++) {
            int lineStart = view.buffer.getLineStart(line);
            int lineEnd = view.buffer.getLineEnd(line);
            view.editWindowLengths[at] = lineEnd - lineStart;
            int indent = 0;
            while (lineStart + indent < lineEnd
                    && view.buffer.charAt(lineStart + indent) == ' ') {
                indent++;
            }
            view.editWindowIndents[at] = indent;
        }
        int oldCount = view.wrapModel.lineCount();
        int newCount = view.buffer.getLineCount();
        int destroyed = windowLines - (newCount - oldCount);
        view.wrapModel.updateForEdit(view.editWindowLengths, view.editWindowIndents,
                firstLine, windowLines, destroyed);
        view.layout.updateForEdit(view.editWindowLengths, view.editWindowIndents,
                firstLine, windowLines, destroyed);
    }

    void rebuildWrapModel() {
        if (view.charWidth <= 0.0f) {
            return;
        }
        if (!view.softWrap) {
            // LA COUPE S'ÉTEINT PROPREMENT : le modèle
            // de géométrie gardait la coupe de l'ancienne largeur —
            // les rangées y comptaient encore, les bornes mentaient
            view.layout.rebuildWrap(false, 0.0f);
            return;
        }
        int columns = (int) ((view.getWidth() - view.getPaddingLeft() - view.getPaddingRight())
                / view.charWidth);
        int count = view.buffer.getLineCount();
        int[] lengths = new int[count];
        int[] indents = new int[count];
        for (int line = 0; line < count; line++) {
            int start = view.buffer.getLineStart(line);
            int end = view.buffer.getLineEnd(line);
            lengths[line] = end - start;
            int indent = 0;
            while (start + indent < end
                    && view.buffer.charAt(start + indent) == ' ') {
                indent++;
            }
            indents[line] = indent;
        }
        view.wrapModel.rebuild(lengths, indents, columns);
        view.layout.rebuildWrap(view.softWrap, view.getWidth() - view.getPaddingLeft()
                - view.getPaddingRight());
    }
}
