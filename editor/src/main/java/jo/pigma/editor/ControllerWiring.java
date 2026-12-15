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
import jo.pigma.editor.input.SmartTyper;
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
import jo.pigma.editor.popups.NumberTweakCard;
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
 * LE CÂBLAGE DES CONTRÔLEURS : le satellite du paquet de la vue — les
 * contrôleurs y naissent avec leurs hôtes (le chercheur et sa
 * révélation, le balayeur aux bords du traîné, le pincement et sa
 * métrique, le tick du clignotement du curseur), les pinceaux s'y
 * posent, les cartes des popups s'y construisent et le chrome (la
 * gouttière, ses colonnes, la minimap et sa barre
 * d'annulation-rétablissement) s'y monte. La vue garde l'état, le
 * satellite lit par le champ (la visibilité de paquet y paie l'accès).
 */
final class ControllerWiring {

    private final EditorView view;

    ControllerWiring(EditorView view) {
        this.view = view;
    }

    void wire() {
        // LE PEINTRE DU CORPS DES LIGNES (le découpage — R1) : la vue
        // partage son pinceau de texte (la loupe et la mesure y
        // lisent le même objet — un seul réglage)
        view.painter = new Painter(view.dp(1));
        view.textPaint = view.painter.textPaint();
        view.painter.applyTheme(view.theme.defaultColor());
        view.body = new TextBodyPainter(new BodyHost(view), view.painter, view.odometer);
        // LE CHERCHEUR (le composant du découpage — R1) : la vue y
        // branche le texte, le curseur et l'aller-à (la teinte et les
        // remplacements y lisent le chercheur directement)
        view.search = new SearchController(new SearchController.Host() {
            @Override
            public CharSequence documentText() {
                // le tampon RENDU DIRECTEMENT : le chercheur y lit
                // caractère à caractère (le fil de la vue, celui-là
                // même qui édite — aucune course) ; la copie intégrale
                // de getText (mesurée : 1-8 ms sur 50 000 lignes à
                // chaque recalcul de la recherche) ne se paie plus
                return view.buffer;
            }

            @Override
            public int caret() {
                return view.selection.caret();
            }

            @Override
            public void revealMatch(int start, int queryLength) {
                view.selection.setAnchor(-1);
                view.selection.setCaret(Math.min(start + queryLength,
                        view.buffer.length()));
                view.caretViewport.ensureCaretVisible();
            }

            @Override
            public void repaint() {
                view.invalidate();
            }
        });
        // LE BALAYEUR AUX BORDS (le composant du découpage — R1) :
        // le traîné tenu au bord y fait glisser la vue
        view.edgeScroller = new ScrollController(new ScrollController.Host() {
            @Override
            public boolean isTextDragging() {
                return view.touch.isTextDragging();
            }

            @Override
            public float fingerY() {
                return view.touch.fingerY();
            }

            @Override
            public float viewportTop() {
                return view.getPaddingTop();
            }

            @Override
            public float viewportBottom() {
                return view.getHeight() - view.getPaddingBottom();
            }

            @Override
            public float lineHeight() {
                return view.lineHeight;
            }

            @Override
            public float maxScrollY() {
                return view.maxScroll();
            }

            @Override
            public float scrollY() {
                return view.scrollY;
            }

            @Override
            public void setScrollY(float value) {
                view.scrollY = value;
            }

            @Override
            public void recomputeDrop() {
                view.touch.dropAt(view.caretViewport.offsetNearest(view.touch.fingerX(), view.touch.fingerY()));
            }

            @Override
            public void repaint() {
                view.invalidate();
            }

            @Override
            public void postDelayed(Runnable tick, long delayMs) {
                view.postDelayed(tick, delayMs);
            }

            @Override
            public void removeCallbacks(Runnable tick) {
                view.removeCallbacks(tick);
            }
        });
        // LE PINCEMENT (la première brique du contrôleur des gestes —
        // R1) : l'écart des doigts porte le facteur, le milieu le
        // foyer
        view.pinch = new PinchController(new PinchController.Host() {
            @Override
            public float textPx() {
                return view.textPx;
            }

            @Override
            public void applyTextSize(float freshPx) {
                view.textGauge.applyTextSize(freshPx);
            }

            @Override
            public float lineHeight() {
                return view.lineHeight;
            }

            @Override
            public float charWidth() {
                return view.charWidth;
            }

            @Override
            public float viewportTop() {
                return view.getPaddingTop();
            }

            @Override
            public float viewportLeft() {
                return view.getPaddingLeft();
            }

            @Override
            public float scrollY() {
                return view.scrollY;
            }

            @Override
            public void setScrollY(float value) {
                view.scrollY = value;
            }

            @Override
            public float maxScrollY() {
                return view.maxScroll();
            }

            @Override
            public float scrollX() {
                return view.scrollX;
            }

            @Override
            public void setScrollX(float value) {
                view.scrollX = value;
            }

            @Override
            public float maxScrollX() {
                return view.maxScrollX();
            }

            @Override
            public void takeFocus() {
                view.requestFocus();
            }

            @Override
            public void settleGestures() {
                view.touch.settle();
                view.serverMenus.dismissInfoPopup();
            }

            @Override
            public void touchRestartedAt(float x, float y) {
                view.touch.restartAt(x, y);
            }

            @Override
            public void forgetLastTap() {
                view.touch.forgetTap();
            }

            @Override
            public void repaint() {
                view.invalidate();
            }
        });
        initPaints();
        initPopups();
        initChrome();
    }

    void initPaints() {
        view.textGauge.applyTextSize(14.0f * view.getResources().getDisplayMetrics().scaledDensity);
        view.caretPaint.setColor(EditorView.CARET_COLOR);
        view.syncStickyPaints();
        view.handlePaint.setStyle(Paint.Style.FILL);
        view.handlePaint.setColor(0xE62979FF);
        view.handleCorePaint.setStyle(Paint.Style.FILL);
        view.handleCorePaint.setColor(0xFFFFFFFF);
        view.loupeBorder.setStyle(Paint.Style.STROKE);
        view.loupeBorder.setStrokeWidth(view.dp(1));
        view.loupeBorder.setColor(0xFF1B6FE0);
    }

    void initPopups() {
        view.infoPopup = new InfoPopup(view.dp(1));
        view.squigglePaint.setStyle(Paint.Style.STROKE);
        view.squigglePaint.setStrokeWidth(view.dp(2) * 0.75f);
        view.squigglePaint.setColor(0xFFFF3B30);
        view.completionCard = new CompletionCard(view.dp(1));
        view.completionCard.bind(view);
        view.signatureCard = new SignatureCard(view.dp(1));
        // les indices de l'aperçu de la signature naissent
        // aux défauts localisés (l'hôte les re-pose par setPopupStrings)
        view.signatureCard.setPeekLabels(
                view.popupStrings.signaturePeekHint(),
                view.popupStrings.signatureCollapseHint());
        view.selectionBar = new SelectionBar(view.dp(1));
        view.selectionBar.bind(view);
        view.overflowCard = new OverflowCard(view.dp(1));
        view.localHistory = new LocalHistory();
        view.historyCard = new HistoryCard(view.dp(1));
        view.historyCard.bind(view);
        view.revertCard = new RevertCard(view.dp(1));
        view.revertCard.bind(view);
        view.usageCard = new UsageCard(view.dp(1));
        view.usageCard.bind(view);
        view.colorPickerCard = new ColorPickerCard(view.dp(1));
        view.diagnosticCard = new DiagnosticCard(view.dp(1));
        view.quickActionCard = new QuickActionCard(view.dp(1));
        view.numberTweakCard = new NumberTweakCard(view.dp(1));
        view.numberTweakCard.bind(view.numberTweakEdits);
        view.popups.register(view.numberTweakCard, PopupHost.Role.FLOATING,
                view.numberTweakCard::close, view.numberTweakCard::isShown);
        view.popupRegistry.registerLazy(view.numberTweakCard::setStyle, null);
        view.serverMenus.registerPopupStyleSinks();
    }

    void initChrome() {
        view.serverMenus.registerPopups();
        view.gutter = new Gutter(view.dp(1));
        view.popupRegistry.register(view.gutter::setStyle, null);
        view.columns = new GutterColumns(view.dp(1));
        // le panneau de la gouttière part à la teinte du fond courant
        view.gutter.setPanelColor(view.themeBackground);
        // la view.minimap au bord droit : la carte du document, sa BARRE
        // d'annulation/rétablissement en tête (la pile y se branche)
        view.minimap = new Minimap(view.dp(1));
        view.minimap.setUndoRedoActions(new Minimap.UndoRedoActions() {
            @Override
            public boolean canUndo() {
                return view.undoStack.canUndo();
            }

            @Override
            public boolean canRedo() {
                return view.undoStack.canRedo();
            }

            @Override
            public void undo() {
                view.undo();
            }

            @Override
            public void redo() {
                view.redo();
            }
        });
        view.inputContract = view.createInputContract();
        // la barre de symboles de l'hôte tape par la MÊME recette que le
        // clavier (le typer partage le contrat de la connexion)
        view.smartTyper = new SmartTyper(view.inputContract);
        view.trackedLineCount = view.buffer.getLineCount();
        view.buffer.addListener(view.modelListener);
        // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : le mouvement du curseur est UN ÉVÉNEMENT
        // — la carte s'y re-filtre à SA survenue, sans attendre une
        // trame de dessin (le tap, les flèches, la fin d'une édition :
        // tout passe par la pose du curseur).
        view.selection.addListener(view.selectionSuggestListener);
        // LE RAPPORT AU CLAVIER : chaque mouvement du
        // curseur ou de l'ancre se dit au clavier — la sélection et
        // la région candidates y partent (en fin de message : la
        // frappe y pose le texte PUIS le curseur, le rapport n'en
        // paie qu'un)
        view.selection.addListener(view.imeReportListener);
        // LA PASTILLE DU NOMBRE : le mouvement du curseur y parle —
        // la sélection vivante la range, le littéral neuf s'y
        // diffère (le cent-millième d'anti-clignotement)
        view.selection.addListener(view.numberTweakListener);
        // la gouttière resserrée (le retour du terrain : 78 dp y
        // volaient trop de l'écran) : la colonne des marqueurs
        // (erreur, avertissement, ampoule — 0 à 22), les numéros
        // (finissent à -26), l'aperçu @Preview à -32, LA COLONNE DES
        // PLIS à -16 (le chevron de 12 dp y respire ENTIÈREMENT
        // DANS le panneau, à deux dp du filet — le retour du
        // terrain : le filet et son ombre d'élévation mangeaient les
        // icônes de pli ; l'ombre est morte, la colonne rentre)
        view.applyGutterPadding();
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
    }
}
