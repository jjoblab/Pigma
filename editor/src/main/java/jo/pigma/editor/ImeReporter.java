package jo.pigma.editor;

import jo.pigma.editor.folding.FoldBounds;
import jo.pigma.editor.folding.FoldModel;
import jo.pigma.editor.internal.layout.LayoutModel;
import jo.pigma.editor.folding.StructureGuides;
import jo.pigma.editor.folding.StructureGuides.Guide;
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
import jo.pigma.editor.popups.KeyboardCard;
import jo.pigma.editor.popups.GotoBar;
import jo.pigma.editor.popups.HistoryCard;
import jo.pigma.editor.popups.RevertCard;
import jo.pigma.editor.popups.UsageCard;
import jo.pigma.editor.popups.ColorPickerCard;
import jo.pigma.editor.popups.InfoPopup;
import jo.pigma.editor.popups.LocalHistory;
import jo.pigma.editor.popups.DiagnosticCard;
import jo.pigma.editor.popups.ActionRegistry;
import jo.pigma.editor.popups.BulbIcon;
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
import jo.pigma.editor.render.LinePlan;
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
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.analysis.JavaDeclarations;
import jo.pigma.analysis.SemanticAnnotation;
import jo.pigma.analysis.SemanticDocument;
import jo.pigma.analysis.SymbolIndex;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.CursorAnchorInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.core.TextTransaction;
import jo.pigma.core.UndoStack;
import jo.pigma.syntax.LanguageKeywords;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/**
 * LE RAPPORTEUR D'IME : le satellite public du paquet de la vue — la
 * facture du clavier y vit côté vue. Les rapports y partent au
 * gestionnaire (la sélection et la région candidates se disent au
 * clavier — un rapport par tournée de boucle), l'ancre flottante du
 * curseur s'y calcule (la matrice écran, la plage, le texte en
 * composition, le repère d'insertion — le clavier flottant situe le
 * caret), l'hygiène de la connexion s'y tient (le redémarrage au
 * document neuf, l'effacement de la composition, l'état de la région
 * vivante qui se décale aux éditions externes) et le clavier s'y
 * ouvre. Le satellite lit l'état de la vue par le champ (la
 * visibilité de paquet y paie l'accès), la vue garde l'accesseur
 * public.
 */
public final class ImeReporter {

    /** La vue porte l'état que le satellite lit. */
    final EditorView view;

    /** Le satellite naît au sein de la vue qu'il dessert. */
    ImeReporter(EditorView view) {
        this.view = view;
    }

    /**
     * La région de composition se DÉCALE aux éditions (la
     * la facture IME de la référence) : l'arithmétique du suivi
     * découplé — un indice DANS la plage remplacée se calle à sa
     * tête, un indice APRÈS suit le delta, un indice AVANT demeure.
     * L'IME qui remplace SA propre composition repose sa région
     * juste après (setComposingText) : l'état transitoire y est
     * sans conséquence. Une région vidée par l'édition meurt.
     */
    void shiftComposing(int start, int removedLength,
            int insertedLength) {
        if (view.composingStart < 0) {
            return;
        }
        int from = shiftComposingIndex(view.composingStart, start,
                removedLength, insertedLength);
        int to = shiftComposingIndex(view.composingEnd, start,
                removedLength, insertedLength);
        if (from >= to) {
            // la région a été vidée par l'édition : la composition
            // meurt (l'IME la reposera s'il en veut une neuve)
            clearComposing();
            return;
        }
        view.composingStart = from;
        view.composingEnd = to;
        // la région décalée se dit au clavier : la
        // composition a suivi l'édition, ses bornes ont bougé
        scheduleImeReport();
    }

    /**
     * Le décalage d'un indice de composition (le miroir de
     * shiftOnInsert/shiftOnDelete de la référence : tête de plage
     * pour l'indice interne, delta pour l'indice aval, rien pour
     * l'amont).
     */
    static int shiftComposingIndex(int index, int start,
            int removedLength, int insertedLength) {
        int shifted = index;
        if (shifted >= start + removedLength) {
            shifted -= removedLength;
        } else if (shifted > start) {
            shifted = start;
        }
        if (shifted >= start) {
            shifted += insertedLength;
        }
        return shifted;
    }

    /**
     * Le clavier repart NEUF au changement de document (T3 du prompt
     * onglets) : la composition et les suggestions du clavier
     * poursuivaient le nouveau document avec des offsets qui ne lui
     * correspondaient pas — {@code restartInput} lui redemande une
     * connexion fraîche (si la vue est attachée et porte le focus).
     */
    void restartInputForNewDocument() {
        // le monitor du clavier flottant ne survit pas à la connexion
        // neuve : le clavier redemandera s'il veut
        // encore écouter l'ancre
        view.imeAnchorMonitored = false;
        view.imeReportScheduled = false;
        if (view.isAttachedToWindow() && view.hasFocus()) {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            view.getContext().getSystemService(
                                    android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.restartInput(view);
            }
        }
    }

    /**
     * La composition IME vit-elle au caret ? L'hôte la distingue du
     * texte fantôme sans creuser (la demande P3 du filet : « Ghost
     * text à travers la couture IME » — le fantôme se lit par
     * {@link CompletionEngine#ghostText()}).
     *
     * @return vrai pendant la composition du clavier
     */
    public boolean isComposing() {
        return view.composingStart >= 0;
    }

    /** Déplace le curseur d'une ligne, colonne conservée au plus près. */

    void clearComposing() {
        if (view.composingStart < 0) {
            return;
        }
        view.composingStart = -1;
        view.composingEnd = -1;
        // la région candidates morte se dit au clavier :
        // le clavier relit sa région vide (−1, −1)
        scheduleImeReport();
        view.invalidate();
    }

    void showSoftInput() {
        InputMethodManager manager =
                (InputMethodManager) view.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.showSoftInput(view, 0);
        }
    }

    /**
     * LE RAPPORT DE SÉLECTION AU CLAVIER (la facture IME
     * de la référence — l'éditeur y appelle {@code updateSelection} à
     * chaque mouvement, CodeEditor.java:4594-4612) : l'éditeur ne
     * l'envoyait JAMAIS — le clavier vivait sourd sur la sélection et
     * la région candidates (l'état que Gboard y lit pour surligner son
     * mot). Le rapport part en fin de message (la pose de l'ancre puis
     * celle du curseur d'un seul geste n'en paient qu'un) : le clavier
     * y lit la sélection, la région de composition en candidates, et
     * l'ancre du curseur s'il écoute au monitor.
     */
    void reportImeState() {
        InputMethodManager manager = imeManager();
        if (manager == null) {
            return;
        }
        int length = view.buffer.length();
        int from = (int) view.clampToRange(view.selection.start(), 0, length);
        int to = (int) view.clampToRange(view.selection.end(), 0, length);
        // la région candidates : la composition vivante (−1 : aucune)
        boolean composing = view.composingStart >= 0
                && view.composingEnd > view.composingStart && view.composingEnd <= length;
        manager.updateSelection(view, from, to,
                composing ? view.composingStart : -1,
                composing ? view.composingEnd : -1);
        if (view.imeAnchorMonitored) {
            reportImeAnchor(manager);
        }
    }

    /**
     * Le rapport se file (un par tournée de boucle — le geste qui pose
     * deux bornes n'en paie qu'un).
     */
    void scheduleImeReport() {
        if (view.imeReportScheduled) {
            return;
        }
        view.imeReportScheduled = true;
        if (!view.post(view.imeReport)) {
            // la vue détachée ne parle à personne : le drapeau se rend
            view.imeReportScheduled = false;
        }
    }

    /**
     * L'ANCRE DU CURSEUR AU CLAVIER FLOTTANT : la
     * matrice écran, la plage de sélection, le texte en composition,
     * le repère d'insertion — le miroir de {@code updateCursorAnchor}
     * de la référence (CodeEditor.java:1912-1949), le panneau flottant
     * du clavier s'y accroche.
     */
    void reportImeAnchor(InputMethodManager manager) {
        if (!view.isAttachedToWindow()) {
            return;
        }
        int length = view.buffer.length();
        int caret = (int) view.clampToRange(view.selection.caret(), 0, length);
        int line = view.buffer.lineOfOffset(caret);
        int column = caret - view.buffer.getLineStart(line);
        CursorAnchorInfo.Builder builder = new CursorAnchorInfo.Builder();
        view.imeMatrix.set(view.getMatrix());
        view.getLocationOnScreen(view.imeLocation);
        view.imeMatrix.postTranslate(view.imeLocation[0], view.imeLocation[1]);
        builder.setMatrix(view.imeMatrix);
        builder.setSelectionRange((int) view.clampToRange(view.selection.start(), 0, length),
                (int) view.clampToRange(view.selection.end(), 0, length));
        if (view.composingStart >= 0 && view.composingEnd > view.composingStart
                && view.composingEnd <= length) {
            try {
                builder.setComposingText(view.composingStart,
                        view.buffer.getText(view.composingStart, view.composingEnd));
            } catch (IndexOutOfBoundsException stale) {
                // la région périmée d'un entre-deux : le repère part seul
            }
        }
        // le repère d'insertion : la colonne du curseur à la chasse, la
        // ligne du haut de la rangée — la visibilité dit si le repère
        // vit à l'écran (hors fenêtre ou hors colonne : invisible)
        float x = view.getPaddingLeft() + column * view.charWidth - view.scrollX;
        float top = view.getPaddingTop() + view.visibleIndexOf(line) * view.lineHeight
                - view.scrollY;
        float baseline = top - view.fontMetrics.top;
        float bottom = baseline + view.fontMetrics.bottom;
        boolean visible = x >= 0 && x <= view.getWidth()
                && line >= view.firstVisibleLine() && line <= view.lastVisibleLine()
                && !view.folds.isFolded(line) && !view.isHidden(line);
        x = view.clampToRange(x, 0, view.getWidth());
        builder.setInsertionMarkerLocation(x, top, baseline, bottom,
                visible ? CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION
                        : CursorAnchorInfo.FLAG_HAS_INVISIBLE_REGION);
        manager.updateCursorAnchorInfo(view, builder.build());
    }

    /**
     * LA DEMANDE DU CLAVIER FLOTTANT : le mode dit si
     * l'ancre vit au mouvement (monitor) ou ne veut qu'un relevé — le
     * relevé part ici, le monitor l'inscrit pour tous les rapports à
     * venir.
     *
     * @param mode le mode demandé (les drapeaux de InputConnection)
     * @return vrai (la demande se sert)
     */
    boolean reportCursorAnchor(int mode) {
        view.imeAnchorMonitored =
                (mode & InputConnection.CURSOR_UPDATE_MONITOR) != 0;
        InputMethodManager manager = imeManager();
        if (manager != null) {
            reportImeAnchor(manager);
        }
        return true;
    }

    /** Le gestionnaire du clavier (null : aucun service). */
    InputMethodManager imeManager() {
        return (InputMethodManager) view.getContext().getSystemService(
                Context.INPUT_METHOD_SERVICE);
    }

    /**
     * Le clavier se lève pour la carte ouverte : la carte ne prend
     * jamais le focus — la vue le prend pour elle, le clavier
     * logiciel se montre, et le contrat d'entrée route les frappes
     * vers la carte (le champ visé s'y voit actif). L'hôte peut y
     * passer aussi : la carte EST le clavier de l'éditeur, le temps
     * qu'elle vit.
     */
    public void openKeyboard() {
        view.requestFocus();
        showSoftInput();
    }
}
