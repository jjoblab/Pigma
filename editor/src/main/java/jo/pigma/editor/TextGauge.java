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
 * LA JAUGE DU TEXTE : le satellite du paquet de la vue — le corps du
 * texte s'y pose (l'application du corps, la métrique qui suit, les
 * bornes du pincement), le facteur de la gouttière s'y lit. La vue
 * garde les façades du contrat externe.
 */
public final class TextGauge {

    private final EditorView view;

    TextGauge(EditorView view) {
        this.view = view;
    }

    void applyTextSize(float freshPx) {
        float scaledDensity = view.getResources().getDisplayMetrics().scaledDensity;
        float clamped = view.clampToRange(freshPx, view.minTextSp * scaledDensity, view.maxTextSp * scaledDensity);
        if (clamped == view.textPx) {
            return;
        }
        view.textPx = clamped;
        // le peintre suit le corps (le pinceau partagé y gagne sa
        // taille, le placeholder la sienne, le fantôme la sienne)
        view.painter.applyTextSize(clamped);
        view.body.applyInlayTextSize(clamped);
        view.ghostPaint.setTextSize(clamped);
        // la gouttière suit le zoom : les numéros s'agrandissent au
        // pincement comme le corps (le facteur porte le corps courant
        // sur le corps de repos de 14 sp)
        if (view.gutter != null) {
            view.gutter.setTextZoom(clamped / (14.0f * scaledDensity));
        }
        view.fontMetrics = view.textPaint.getFontMetrics();
        view.charWidth = view.textPaint.measureText("M");
        view.lineHeight = (float) Math.ceil(view.fontMetrics.bottom - view.fontMetrics.top) + view.dp(2);
        view.caretWidth = view.dp(2);
        // les mesures NEUVES nourrissent la géométrie extraite ET le
        // peintre (après la mesure, pas avant : ils liraient les
        // anciennes)
        view.painter.applyMeasures(view.charWidth, view.fontMetrics.ascent,
                view.fontMetrics.descent);
        view.syncLayoutMetrics();
        view.odometer.invalidatePlans();
        view.scrollY = view.clampToRange(view.scrollY, 0.0f, view.maxScroll());
        view.scrollX = view.clampToRange(view.scrollX, 0.0f, view.maxScrollX());
        view.invalidate();
    }

    /** Les bornes du pincement en sp (l'hôte resserre ou les lâche — */
    public void setZoomBoundsSp(float minSp, float maxSp) {
        float lo = Math.min(minSp, maxSp);
        float hi = Math.max(minSp, maxSp);
        view.minTextSp = Math.max(4.0f, lo);
        view.maxTextSp = Math.max(view.minTextSp, hi);
        applyTextSize(view.textPx);
    }

    /** La borne basse du pincement en sp. */
    public float minZoomSp() {
        return view.minTextSp;
    }

    /** La borne haute du pincement en sp. */
    public float maxZoomSp() {
        return view.maxTextSp;
    }

    /** Le facteur de zoom de la gouttière (le harnais le lit) : le */
    public float gutterTextZoom() {
        return view.gutter.textZoom();
    }
}
