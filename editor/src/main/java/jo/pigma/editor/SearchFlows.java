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
 * LES FLUX DE RECHERCHE : le satellite public du paquet de la vue —
 * les concordances s'y comptent et s'y naviguent (la suivante, la
 * précédente, l'index courant), le remplacement y vit (le courant,
 * tout le document), les éditions du protocole s'y appliquent (le
 * verdict borne les positions au texte vivant) et le mot au caret
 * s'y lit. La vue garde les façades du contrat externe.
 */
public final class SearchFlows {

    private final EditorView view;

    SearchFlows(EditorView view) {
        this.view = view;
    }

    /** Remplace la correspondance courante : une transaction, une */
    public void replaceCurrent(String replacement) {
        String query = view.search.query();
        int current = view.search.currentIndex();
        int start = view.search.matchAt(current);
        if (query == null || start < 0) {
            return;
        }
        int end = start + query.length();
        if (end > view.buffer.length()) {
            return;
        }
        view.pendingEditLabel = "remplacement";
        view.editCommands.applyEdit(start, end, replacement);
        view.search(view.search.query());
    }

    /** Remplace TOUTES les correspondances en une transaction (une */
    public int replaceAll(String replacement) {
        String query = view.search.query();
        int[] matches = view.search.matches();
        if (query == null || matches.length == 0) {
            return 0;
        }
        view.pendingEditLabel = "remplacement global";
        // un instantané avant la transaction : l'écouteur du tampon
        // (notifié au PREMIER remplacement) range la recherche — la
        // boucle doit tenir ses positions, pas celles du champ
        int count = matches.length;
        int firstStart = matches[0];
        // LA PORTE D'ÉDITION GROUPÉE : dix mille remplacements ne
        // rebâTENT la géométrie qu'UNE fois (le relevé : le préfixe
        // des rangées se rebâtissait à CHAQUE remplacement — le tout
        // remplacer tenait 756 ms, l'ANR naissait)
        view.beginBatchedEdit();
        try (TextTransaction transaction = view.undoStack.newTransaction()) {
            for (int m = count - 1; m >= 0; m--) {
                int start = matches[m];
                int end = start + query.length();
                if (end > view.buffer.length()) {
                    continue;
                }
                transaction.replace(start, end, replacement);
            }
        } finally {
            view.endBatchedEdit();
        }
        view.selection.setAnchor(-1);
        view.selection.setCaret(Math.min(firstStart + replacement.length(), view.buffer.length()));
        view.search(view.search.query());
        return count;
    }

    /** Pose les remplacements du serveur de langage (la correction */
    public boolean applyTextEdits(List<jo.pigma.lsp.LspTextEdit> edits) {
        if (edits == null || edits.isEmpty()) {
            return false;
        }
        boolean applied = false;
        view.beginBatchedEdit();
        try (TextTransaction transaction = view.undoStack.newTransaction()) {
            for (int edit = edits.size() - 1; edit >= 0; edit--) {
                jo.pigma.lsp.LspTextEdit change = edits.get(edit);
                // les positions du serveur datent du texte qu'il a
                // vu — l'édition depuis peut raccourcir la ligne :
                // la conversion se borne au texte vivant, un edit
                // hors texte s'ignore (jamais une exception de
                // correctif)
                int start = view.offsetOfPositionClamped(
                        change.range().start().line(), change.range().start().character());
                int end = view.offsetOfPositionClamped(
                        change.range().end().line(), change.range().end().character());
                if (start >= 0 && end >= start && end <= view.buffer.length()) {
                    transaction.replace(start, end, change.newText());
                    applied = true;
                }
            }
        } finally {
            view.endBatchedEdit();
        }
        if (applied) {
            view.selection.setAnchor(-1);
            view.selection.setCaret(Math.min(view.selection.caret(), view.buffer.length()));
            view.invalidate();
        }
        return applied;
    }

    /** Le mot au curseur (les bornes du mot se lisent dans la fenêtre */
    public String wordAtCaret() {
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        int line = view.buffer.lineOfOffset(caret);
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        int wordStart = view.caretViewport.wordBoundsStart(caret, lineStart);
        int wordEnd = view.caretViewport.wordBoundsEnd(caret, lineEnd);
        return wordEnd > wordStart ? view.buffer.getText(wordStart, wordEnd) : "";
    }

    /** La correspondance suivante (la recherche boucle : après la */
    public void searchNext() {
        view.search.next();
    }

    /** La correspondance précédente (la recherche boucle aussi en arrière). */
    public void searchPrevious() {
        view.search.previous();
    }

    /** Le nombre de correspondances de la recherche courante (le */
    public int searchMatchCount() {
        return view.search.matchCount();
    }

    /** L'index de la correspondance courante (0-based), -1 sans */
    public int searchCurrentIndex() {
        return view.search.currentIndex();
    }

    /** Range la recherche (les teintes disparaissent, la requête s'oublie). */
    public void clearSearch() {
        view.search.clear();
    }
}
