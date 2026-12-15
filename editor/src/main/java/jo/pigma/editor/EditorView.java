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
import jo.pigma.editor.input.LiteralTweak;
import jo.pigma.editor.input.SmartTyper;
import jo.pigma.editor.selection.SelectionState;

import jo.pigma.editor.ai.GhostTextState;
import jo.pigma.editor.popups.GotoBar;
import jo.pigma.editor.popups.HistoryCard;
import jo.pigma.editor.popups.NumberTweakCard;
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
import jo.pigma.editor.internal.popups.NumberTweakGate;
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
 * Vue d'édition minimale : le texte affiché est le tampon du cœur,
 * coloré par le moteur de syntaxe, chaque retour de l'IME est une
 * transaction (une unité d'annulation), le curseur se place au toucher
 * et le doigt fait défiler verticalement.
 *
 * <p>Le rendu reste volontairement rudimentaire : police à chasse
 * fixe, une ligne visuelle par ligne du tampon, curseur rectangulaire,
 * soulignement de la zone de composition. Il ne dessine que les
 * lignes visibles — c'est la fenêtre paresseuse du moteur qui s'y
 * paie, le remplissage du reste court sur le fil de fond annulable :
 * les tranches s'y prennent en clichés et ne s'appliquent que si la
 * révision observée du moteur n'a pas bougé — une frappe entre deux
 * tranches annule la tranche, jamais le document. Changer de thème ne
 * retokenise rien : la résolution des couleurs se fait à la cuisson
 * du plan. Le dessin d'une ligne s'arrête au plafond de colonnes
 * colonnes, une ligne monstre (hors plafond moteur) s'affiche en
 * texte brut. Les plans de rendu passent par un cache (validité par
 * identité d'entrée, partage par contenu pour les lignes identiques)
 * et la durée de la dernière trame s'y lit — le budget par image du
 * panneau. La sélection et la gouttière viendront avec la vue
 * complète de la bibliothèque.</p>
 */
public final class EditorView extends View {

    private static final String INITIAL_TEXT = "";

    static final int CARET_COLOR = 0xFF2962FF;

    static final float LOUPE_SCALE = 2.0f;

    private static final int DEFAULT_TAB_COLUMNS = 4;

    private static final int MIN_TAB_COLUMNS = 2;

    private static final int MAX_TAB_COLUMNS = 8;

    /** L'ombre de structure des guides (l'alpha porte la discrétion — */
    /** L'encre des guides ACTIFS : l'encre du curseur à 80 pour cent */
    private static final int SHARED_PLANS = 256;

    static final long BADGE_LIFETIME_NANOS = 3_000_000_000L;

    static final long BADGE_LIFETIME_MS = 3_000L;

    private static final int SEARCH_MATCH_LIMIT = SearchController.MATCH_LIMIT;

    final TextBuffer buffer;
    final UndoStack undoStack;
    Painter painter;

    Paint textPaint;
    final Paint caretPaint = new Paint();
    Paint.FontMetrics fontMetrics;
    float charWidth;
    float lineHeight;
    float caretWidth;

    // --------------------------------------------------- le clignotement du curseur

    static final long CARET_BLINK_MS = 530L;

    private long caretActivityAtMs;

    private int lastSeenCaretOffset = -1;

    final android.graphics.Rect caretDirtyRect =
            new android.graphics.Rect();

    boolean caretLit() {
        if (!isFocused() || hasSelection()) { return false; }
        long rest = android.os.SystemClock.uptimeMillis() - caretActivityAtMs;
        return rest < CARET_BLINK_MS || rest / CARET_BLINK_MS % 2 == 0;
    }

    float textPx;

    float minTextSp = 8.0f;

    float maxTextSp = 40.0f;

    PinchController pinch;

    SyntaxTheme theme = EditorThemes.LIGHT;
    int themeBackground = EditorThemes.LIGHT_BACKGROUND;

    final StickyLines sticky = new StickyLines();

    boolean stickyLinesShown = true;

    int composingStart = -1;
    int composingEnd = -1;

    boolean imeAnchorMonitored;

    final Matrix imeMatrix = new Matrix();

    final int[] imeLocation = new int[2];

    boolean imeReportScheduled;

    final SelectionState selection = new SelectionState();

    /** Le chercheur (le composant du découpage — R1 : la requête, les */
    SearchController search;

    InfoPopup infoPopup;

    SearchBar searchBar;

    GotoBar gotoBar;

    RenameCard renameBar;

    List<LspRange> serverHighlights = List.of();

    /** Les lignes en point d'arrêt (la gouttière les pose et les */
    final TreeSet<Integer> breakpoints = new TreeSet<>();

    List<LspFoldingRange> serverFolds = List.of();

    List<LspInlayHint> inlayHints = List.of();

    List<LspSemanticToken> serverSemantics = List.of();

    /** Les bornes des plis composées : le lexer d'abord, le serveur par-dessus. */
    final OverlayPainter overlayPainter =
            new OverlayPainter(new OverlayHost(this), caretPaint);

    final GutterPainter gutterPainter =
            new GutterPainter(new GutterHost(this));

    final LayersPainter layers =
            new LayersPainter(new LayersHost(this), overlayPainter,
                    CARET_COLOR, dp(1));

    TextBodyPainter body;

    final CardsDrawer cardsDrawer = new CardsDrawer(this);

    final ChromeDrawer chromeDrawer = new ChromeDrawer(this);

    final CaretAndViewport caretViewport =
            new CaretAndViewport(new ViewportHost(this));

    final FoldingController foldBounds =
            new FoldingController(new FoldsHost(this));

    boolean downOnCard;

    boolean cardDragged;

    float cardLastY;

    float cardDownX;

    float cardDownY;

    boolean downOnInfo;

    private String pendingDocName;

    boolean softWrap;

    final WrapModel wrapModel = new WrapModel();

    /** Pose le RETOUR À LA LIGNE DOUX (la leçon de la référence : ses */
    public void setSoftWrap(boolean on) {
        if (softWrap == on) { return; }
        softWrap = on;
        wrapSurgery.rebuildWrapModel();
        scrollX = 0.0f;
        caretViewport.clampCaret();
        caretViewport.ensureCaretVisible();
        invalidate();
    }

    /** Le soft wrap vit-il ? (le harnais le lit) */
    public boolean isSoftWrap() { return softWrap; }

    /** LE CHANGEMENT DE TAILLE PRÉPARE LA GÉOMÉTRIE (le terrain du */
    @Override
    protected void onSizeChanged(int width, int height, int oldWidth,
            int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width == oldWidth && height == oldHeight) { return; }
        wrapSurgery.rebuildWrapModel();
        scrollY = clampToRange(scrollY, 0.0f, maxScroll());
        scrollX = clampToRange(scrollX, 0.0f, maxScrollX());
        caretViewport.ensureCaretVisible();
        invalidate();
    }



    int[] editWindowLengths = new int[16];

    int[] editWindowIndents = new int[16];

    final TouchController touch = new TouchController();

    final TouchRouter touchRouter = new TouchRouter(this);

    final ServerMenus serverMenus = new ServerMenus(this);

    final AnalysisBridge analysisBridge = new AnalysisBridge(this);

    final CompletionEngine completionEngine = new CompletionEngine(this);

    final ImeReporter imeReporter = new ImeReporter(this);

    final TouchActions touchActions = new TouchActions(this);

    /** La jauge du texte (le corps, ses bornes, le zoom de gouttière). */
    public TextGauge gauge() { return textGauge; }

    /** Les bornes du pincement (la façade du contrat externe). */
    public void setZoomBoundsSp(float minSp, float maxSp) { textGauge.setZoomBoundsSp(minSp, maxSp); }

    /** L'hôte du corps (la trame des lignes visibles y vit). */
    final BodyHost bodyHost = new BodyHost(this);

    final TextGauge textGauge = new TextGauge(this);

    final ControllerWiring wiring = new ControllerWiring(this);

    /** Les flux de recherche (concordances, remplacement, éditions). */
    public SearchFlows searchFlows() { return searchFlows; }

    final SearchFlows searchFlows = new SearchFlows(this);
    final ChangeBars changeBars = new ChangeBars(this);
    final WrapSurgery wrapSurgery = new WrapSurgery(this);
    final DocumentReturn documentReturn = new DocumentReturn(this);

    /** Le remplacement total (la façade du contrat externe). */
    /** Le compte des tranches de changement (les ITs le lisent). */
    public int changeStretchCount() { return changeBars.changeStretchCount(); }

    public int replaceAll(String replacement) { return searchFlows.replaceAll(replacement); }

    /** Les éditions appliquées (la façade du contrat externe). */
    public boolean applyTextEdits(List<LspTextEdit> edits) { return searchFlows.applyTextEdits(edits); }


    /** Les rangées virtuelles actives (la vitrine d'accessibilité). */
    public VirtualRows activeVirtualRows() { return bodyHost.activeVirtualRows(); }

    public FrameOdometer odometer() { return odometer; }

    /** Les nanos du remplissage du fond (le fil de fond du document). */
    public long backgroundFillNanos() { return documents.fillNanos(); }

    /** Les tranches servies par le remplissage du fond. */
    public int backgroundFillSlices() { return (int) documents.fillSlices(); }

    /** Attend la fin du remplissage du fond (le garde du harnais). */
    public boolean awaitBackgroundFill(long timeoutMillis) { return documents.awaitFill(timeoutMillis); }

    public TouchActions touchActions() { return touchActions; }

    final Runnable imeReport = () -> {
        imeReportScheduled = false;
        imeReporter.reportImeState();
    };

    public ImeReporter imeReporter() { return imeReporter; }

    public CompletionEngine completionEngine() { return completionEngine; }

    /** Le délai du fantôme (la façade du contrat externe). */
    public void setGhostTimeoutMs(long timeoutMs) { completionEngine.setGhostTimeoutMs(timeoutMs); }

    public AnalysisBridge analysisBridge() { return analysisBridge; }

    public ServerMenus serverMenus() { return serverMenus; }

    /** La barre de recherche (la façade du contrat externe). */
    public void toggleSearchPopup() { serverMenus.toggleSearchPopup(); }

    /** La barre d'aller-à (la façade du contrat externe). */
    public void toggleGotoPopup() { serverMenus.toggleGotoPopup(); }

    /** Le style des popups (la façade du contrat externe). */
    public void setPopupStyle(PopupStyle fresh) { serverMenus.setPopupStyle(fresh); }

    float scrollY;

    /** Le décalage horizontal du texte (le pincement l'agrandit, la */
    float scrollX;

    /** L'identité du document courant côté hôte (A3) : un objet OPAQUE */
    Object hostDocument;

    private Runnable documentChangeListener;

    ScrollController edgeScroller;

    android.graphics.Bitmap loupeLine;

    int loupeLineIndex = -1;

    int loupeLineRevision = -1;

    DocumentSwitcher documents;

    SymbolIndex symbolIndex;

    DiagnosticsDocument diagnostics;

    int analysisRevision = -1;

    long lastAnalysisNanos;

    Runnable analysisListener;

    // LE TEXTE FANTÔME (B4 — la complétion en ligne)

    final GhostTextState ghost = new GhostTextState();

    String ghostText = "";

    boolean ghostEnabled;

    GhostListener ghostListener;

    int ghostRevision = -1;

    int ghostOffset = -1;

    boolean ghostApplying;

    boolean ghostGesturePlayed;

    final Paint ghostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final Runnable ghostTimeout = completionEngine::ghostTimeoutFired;

    SymbolIndex.Builder indexBuilder;

    DiagnosticsDocument.Builder diagnosticsBuilder;

    int analysisPendingLine;

    int analysisBuildRevision;

    long lastAnalysisStartNanos = -Long.MAX_VALUE / 2;

    boolean analysisSuspended;

    static final int ANALYSIS_SLICE_LINES = 256;

    CompletionCard completionCard;

    SignatureCard signatureCard;

    final Runnable signaturePeek = () -> {
        if (signatureCard != null && signatureCard.isShown()) {
            signatureCard.setPeek(true, true);
            invalidate();
        }
    };

    SelectionBar selectionBar;

    OverflowCard overflowCard;

    LocalHistory localHistory;

    HistoryCard historyCard;

    RevertCard revertCard;

    UsageCard usageCard;

    ColorPickerCard colorPickerCard;

    DiagnosticCard diagnosticCard;

    long diagnosticBadgeUntilNanos;
    int diagnosticBadgeLine = -1;
    int diagnosticBadgeColumn;

    /** L'ÉTENDUE du mot diagnostiqué (colonnes — l'ampoule s'y CENTRE,
     * la leçon de la référence : son repère vit AU-DESSUS DU MOT). */
    int diagnosticBadgeSpan;

    /** La SÉVITÉ de la pastille (1 : erreur — l'ampoule ROUGE ; 2 :
     * avertissement — l'ampoule JAUNE ; autre : l'accent). */
    int diagnosticBadgeSeverity;

    final Paint badgeBulbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final BadgePop badgePop = new BadgePop();

    QuickActionCard quickActionCard;

    TargetCard targetCard;

    ProblemsCard problemsCard;

    ClipboardCard clipboardCard;

    final ClipboardHistory clipboardHistory = new ClipboardHistory();

    StructureCard structureCard;

    ImportBubbleCard importBubbleCard;

    NumberTweakCard numberTweakCard;

    /** La pastille du nombre vit-elle de l'hôte (le réglage de l'application) ? */
    boolean numberTweakEnabled = true;

    /** Le meneur des éditions de la pastille : SA pose ne se prend pas pour une frappe. */
    boolean numberTweakGuard;

    /** La naissance différée de la pastille du nombre (l'anti-clignotement). */
    final Runnable numberTweakReveal = this::revealNumberTweak;

    /** La répétition de l'appui tenu sur un cran de la pastille. */
    final Runnable numberTweakRepeat = this::repeatNumberTweak;

    PreviewCard previewCard;

    GotoCard gotoCard;

    RecentCard recentCard;

    final RecentFiles recentFiles = new RecentFiles();

    RenamePreviewCard renamePreviewCard;

    AiEditBar aiEditBar;

    AiDiffCard aiDiffCard;

    SurroundCard surroundCard;

    SnippetCard snippetCard;

    final SnippetRegistry snippetRegistry = new SnippetRegistry();

    java.util.function.Supplier<List<GotoCard.GotoRow>> gotoProvider;

    final PopupHost popups = new PopupHost();

    PopupStyle popupStyle = PopupStyle.defaults();

    PopupStrings popupStrings = PopupStrings.defaults();

    /** LE REGISTRE DES ACTIONS D'ÉDITION (R-A du rapport des popups) : */
    private final DocumentSession documentSession =
            new DocumentSession(new SessionHost(this));

    final EditCommands editCommands =
            new EditCommands(new EditHost(this));

    final ActionRegistry editActions = new ActionRegistry()
            .add("Commenter / décommenter", QuickActionCard.Glyph.COMMENT,
                    serverMenus::toggleLineComment,
                    () -> !editCommands.lineCommentPrefix().isEmpty())
            .add("En majuscules", QuickActionCard.Glyph.UPPERCASE,
                    serverMenus::uppercaseSelection, this::hasSelection)
            .add("En minuscules", QuickActionCard.Glyph.LOWERCASE,
                    serverMenus::lowercaseSelection, this::hasSelection)
            .add("Dupliquer la ligne", QuickActionCard.Glyph.DUPLICATE,
                    serverMenus::duplicateLine, () -> true)
            .add("Supprimer la ligne", QuickActionCard.Glyph.TRASH,
                    serverMenus::deleteLines, () -> true);

    DiagnosticProvider diagnosticProvider;

    QuickActionProvider quickActionProvider;

    QuickActionProvider serverQuickActionProvider;

    AssistantProvider assistantProvider;

    Runnable infoCancelAction;

    List<QuickActionCard.Entry> quickActions = List.of();

    int quickActionsLine = -1;

    int quickActionsRevision = -1;

    int quickActionsCaret = -1;

    final List<SelectionBar.HostAction> hostSelectionActions =
            new ArrayList<>();

    String pendingEditLabel;

    /**
     * LA PORTE D'ÉDITION GROUPÉE : un geste multi-éditions (le tout
     * remplacer, le commentaire par lignes, les correctifs du serveur)
     * l'ouvre autour de sa transaction — l'écouteur du modèle y
     * sépare les décalages PAR ÉDITION (la sélection, la composition,
     * les plis, le wrap — le texte bouge à chaque édition) du train
     * qui ne regarde que l'état FINAL du geste (la géométrie morte,
     * le curseur révélé, le re-filtrage posté, le redessin) : ce
     * train y demeure différé jusqu'à la fermeture — la géométrie ne
     * se rebâtit plus 10 000 fois (le relevé : le tout remplacer
     * tenait 756 ms, l'ANR naissait).
     */
    boolean batchedEdit;

    /** Le meneur d'un geste multi-éditions ouvre la porte : le train final se diffère jusqu'à {@link #endBatchedEdit()}. */
    void beginBatchedEdit() {
        batchedEdit = true;
    }

    /**
     * Ferme la porte : le train final différé se joue UNE fois — la
     * géométrie y meurt (une lecture la rebâtit au geste suivant),
     * le curseur se révèle, le re-filtrage se poste, le redessin se
     * demande.
     */
    void endBatchedEdit() {
        if (!batchedEdit) {
            return;
        }
        batchedEdit = false;
        layout.invalidateGeometry();
        caretViewport.clampCaret();
        caretViewport.ensureCaretVisible();
        if (search != null) { search.forget(); }
        serverMenus.dismissInfoPopup();
        dismissDiagnosticBadge();
        changeBars.scheduleChangeRecompute();
        if (revertCard.isShown()) { revertCard.close(); }
        post(() -> completionEngine.updateSuggestions(false));
        invalidate();
    }

    long clipboardProbeFrame = -1;

    boolean clipboardHasText;

    static final int MAX_CLIPBOARD_CHARS = 200_000;

    static final long CHANGE_DEBOUNCE_MILLIS = 250L;

    static final int CHANGE_MAX_EDITS = LineDiffer.DEFAULT_MAX_EDITS;

    static final int CHANGE_MAX_CHARS = 2_500_000;

    static final int CHANGE_MAX_LINES = 50_000;

    Gutter gutter;

    GutterColumns columns;

    final PopupCoordinator popupRegistry =
            new PopupCoordinator();

    final DiagnosticController diagnosticController =
            new DiagnosticController(new DiagnosticsHost(this));

    final SuggestionController suggestionController =
            new SuggestionController(new SuggestionsHost(this));

    String changeBase;

    volatile List<LineChange> changeStretches = List.of();

    /** Le porteur du récit des lignes (le blame en ligne). */
    public interface BlameProvider {

        /**
         * Le texte du blame d'une ligne de la référence.
         *
         * @param line l'indice de la ligne dans le texte de référence
         * @return le texte (null : aucun blame à cette ligne)
         */
        String blameOf(int line);
    }

    BlameProvider blameProvider;

    int blameTrackedLine = -1;

    int blameShownLine = -1;

    final Runnable blameRest = () -> {
        if (blameProvider != null && changeBase != null
                && blameTrackedLine == caretLine() && !hasSelection()) {
            blameShownLine = blameTrackedLine;
            invalidate();
        }
    };

    final Paint blamePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final Paint stickyPaint = new Paint();

    final Paint stickyBorderPaint = new Paint();

    final Runnable changeRecompute = changeBars::recomputeChangeStretches;

    final java.util.concurrent.ExecutorService changeDiffExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor(
                    runnable -> {
                        Thread thread = new Thread(runnable, "change-diff");
                        thread.setDaemon(true);
                        return thread;
                    });

    Minimap minimap;

    boolean minimapEnabled = false;

    List<Minimap.Tick> scrubberTicks = List.of();

    int scrubberTicksRevision = -1;

    boolean scrubDragging;

    float scrubThumbTop;

    float scrubLastY;

    float scrubLastScroll = Float.MIN_VALUE;

    int tabColumns = DEFAULT_TAB_COLUMNS;

    boolean lineNumbersEnabled = true;

    private final jo.pigma.editor.accessibility.EditorAccessibility accessibility =
            jo.pigma.editor.accessibility.EditorAccessibility.of(this);

    private final jo.pigma.editor.accessibility.PopupAccessibility popupNodes =
            jo.pigma.editor.accessibility.PopupAccessibility.of(this);

    int suggestionWordStart = -1;

    boolean suggestionsArmed;

    int completionOrigin = COMPLETION_ORIGIN_TYPED;

    static final int COMPLETION_ORIGIN_TYPED = 0;

    static final int COMPLETION_ORIGIN_TAP = 1;

    static final int COMPLETION_ORIGIN_MANUAL = 2;

    long completionLastActivity;

    final Runnable completionIdleClose = completionEngine::closeCompletionIfIdle;

    boolean tapCompletionEnabled = true;

    StructureDocument.BracketPair bracketPair;

    StructureDocument.BlockRange scopeRange;

    int pairCaret = -1;

    int pairRevision = -1;

    final FoldModel folds = new FoldModel();
    final LayoutModel layout;

    EditorContract inputContract;

    /** LA FRAPPE PROGRAMMATIQUE de l'hôte (la barre de symboles) : la même recette que le clavier. */
    SmartTyper smartTyper;

    int trackedLineCount;

    final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final Paint handleCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    final Paint loupeBorder = new Paint(Paint.ANTI_ALIAS_FLAG);

    final Paint squigglePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Les diagnostics du SERVEUR de langage (§3. */
    volatile List<jo.pigma.lsp.LspDiagnostic> serverDiagnostics
            = List.of();

    final FrameOdometer odometer = new FrameOdometer(SHARED_PLANS);

    // ── LA GLISSADE DU DOIGT (la recette de la
    // référence : OverScroller + computeScroll rebouclé au vsync) ──

    android.view.VelocityTracker velocity;

    final android.widget.OverScroller glide =
            new android.widget.OverScroller(getContext());

    boolean gliding;

    final java.util.BitSet servedLines = new java.util.BitSet();

    final SelectionState.Listener selectionSuggestListener =
            (caret, anchor) -> post(() -> completionEngine.updateSuggestions(false));

    final SelectionState.Listener imeReportListener =
            (caret, anchor) -> imeReporter.scheduleImeReport();

    /** LE MOUVEMENT DU CURSEUR PARLE À LA PASTILLE DU NOMBRE (et à
     * L'INTERRUPTTEUR booléen) : la sélection vivante et le littéral
     * mort la rangent ; le même littéral la garde (pas de clignotement)
     * ; le littéral neuf s'y diffère (l'anti-clignotement de cent
     * millièmes). */
    final SelectionState.Listener numberTweakListener = (caret, anchor) -> {
        if (numberTweakCard == null) {
            return;
        }
        if (numberTweakGuard) {
            return;
        }
        if (anchor >= 0 && anchor != caret) {
            closeNumberTweak();
            return;
        }
        LiteralTweak.Number live = numberAtCaret();
        LiteralTweak.Bool liveBool = live == null ? boolAtCaret() : null;
        if (live == null && liveBool == null) {
            closeNumberTweak();
            return;
        }
        if (numberTweakCard.isShown()
                && live != null && numberTweakCard.literal() != null
                && live.start() == numberTweakCard.literal().start()
                && live.end() == numberTweakCard.literal().end()) {
            return;
        }
        if (numberTweakCard.isShown()
                && liveBool != null && numberTweakCard.boolLiteral() != null
                && liveBool.start() == numberTweakCard.boolLiteral().start()
                && liveBool.end() == numberTweakCard.boolLiteral().end()) {
            return;
        }
        closeNumberTweak();
        if (numberTweakEnabled) {
            removeCallbacks(numberTweakReveal);
            postDelayed(numberTweakReveal, 100L);
        }
    };

    /** LE LITTÉRAL AJUSTABLE SOUS LE CURSEUR (le regard de la pastille du nombre). */
    LiteralTweak.Number numberAtCaret() {
        LanguageSyntax served = documents.language();
        if (served == null) {
            return null;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        return LiteralTweak.numberAt(buffer, caret,
                NumberTweakGate.modeOf(served.name()));
    }

    /** LE LITTÉRAL BOOLÉEN SOUS LE CURSEUR (le regard de
     * L'INTERRUPTTEUR — le « true/false → switch » du plan H). */
    LiteralTweak.Bool boolAtCaret() {
        LanguageSyntax served = documents.language();
        if (served == null) {
            return null;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        return LiteralTweak.boolAt(buffer, caret,
                NumberTweakGate.modeOf(served.name()));
    }

    /** La pastille du nombre se range (sa naissance différée et sa répétition aussi). */
    void closeNumberTweak() {
        removeCallbacks(numberTweakReveal);
        removeCallbacks(numberTweakRepeat);
        if (numberTweakCard != null && numberTweakCard.isShown()) {
            numberTweakCard.onCancel();
            popups.dismiss(numberTweakCard);
        }
    }

    /**
     * La pastille d'ajustement des nombres vit-elle (le réglage de
     * l'hôte) ? La fermeture l'y range aussitôt.
     *
     * @param enabled la pastille vit-elle
     */
    public void setNumberTweakEnabled(boolean enabled) {
        numberTweakEnabled = enabled;
        if (!enabled) {
            closeNumberTweak();
        }
    }

    /** La pastille d'ajustement des nombres vit-elle ? */
    public boolean isNumberTweakEnabled() {
        return numberTweakEnabled;
    }

    /** LA NAISSANCE DIFFÉRÉE de la pastille du nombre (les règles y
     * se relisent au moment venu) — L'INTERRUPTTEUR BOOLÉEN y naît
     * pareillement (le « true/false → switch » du plan H). */
    void revealNumberTweak() {
        if (numberTweakCard == null || !numberTweakEnabled) {
            return;
        }
        LiteralTweak.Number literal = numberAtCaret();
        LiteralTweak.Bool bool = literal == null ? boolAtCaret() : null;
        if (!NumberTweakGate.reveals(hasSelection(), composingStart >= 0,
                completionCard != null && completionCard.isShown(),
                signatureCard != null && signatureCard.isShown(),
                literal != null || bool != null)) {
            return;
        }
        if (bool != null) {
            numberTweakCard.openBool(bool);
        } else {
            numberTweakCard.open(literal);
        }
        popups.shown(numberTweakCard);
        invalidate();
    }

    /** LA RÉPÉTITION DE L'APPUI TENU sur un cran de la pastille : le cran se pose, le délai suivant s'y resserre (l'accélération progressive). */
    void repeatNumberTweak() {
        if (numberTweakCard == null || !numberTweakCard.repeatTick()) {
            return;
        }
        invalidate();
        if (numberTweakCard.onStepButton()) {
            postDelayed(numberTweakRepeat, numberTweakCard.nextRepeatDelay());
        }
    }

    /** LES ÉDITIONS DE LA PASTILLE : la plage se remplace par l'écriture ORDINAIRE, le curseur se RECALE à sa position relative, le littéral neuf y re-naît (la pastille le suit) — SA pose ne réveille ni la complétion, ni la surbrillance d'une frappe. */
    final NumberTweakCard.Edits numberTweakEdits = new NumberTweakCard.Edits() {
        @Override
        public void gestureBegins() {
            undoStack.beginBatchEdit();
            beginBatchedEdit();
        }

        @Override
        public void gestureEnds() {
            undoStack.endBatchEdit();
            endBatchedEdit();
        }

        @Override
        public void replace(int start, int end, String text) {
            int length = buffer.length();
            int from = Math.max(0, Math.min(start, length));
            int to = Math.max(from, Math.min(end, length));
            String current = buffer.getText(from, to).toString();
            if (current.equals(text)) {
                return;
            }
            int aimed = NumberTweakCard.aimedCaret(
                    Math.min(selection.caret(), buffer.length()),
                    from, to, text.length());
            numberTweakGuard = true;
            try {
                pendingEditLabel = "nombre";
                editCommands.applyEdit(from, to, text);
                selection.setCaret(aimed);
            } finally {
                numberTweakGuard = false;
            }
            LiteralTweak.Number fresh = numberAtCaret();
            LiteralTweak.Bool freshBool = fresh == null ? boolAtCaret() : null;
            if (fresh != null) {
                numberTweakCard.retarget(fresh);
            } else if (freshBool != null) {
                numberTweakCard.retargetBool(freshBool);
            } else {
                closeNumberTweak();
            }
        }
    };


    final TextListener modelListener = new TextListener() {
        @Override
        public void textChanged(TextBuffer changed, int start, int removedLength,
                                int insertedLength, int revision) {
            // LA GÉOMÉTRIE MEURT À L'ÉDITION : les
            // bornes mémoïsées et le préfixe des rangées repartent
            // nus — le défilement suivant ne lira plus des bornes
            // d'un texte qui n'existe plus. SOUS PORTE D'ÉDITION
            // GROUPÉE : la mort se diffère à la fermeture (le geste
            // multi-éditions rebâtit le préfixe UNE fois — dix mille
            // morts y mouraient chacune d'un balayage du document)
            if (!batchedEdit) {
                layout.invalidateGeometry();
            }
            editCommands.shiftSelection(start, removedLength, insertedLength);
            // LA COMPOSITION SUIT L'ÉDITION (la
            // facture IME de la référence — le miroir de son
            // ComposingText.shiftOnInsert/shiftOnDelete) : la région
            // du clavier se DÉCALE aux éditions externes (le correctif
            // LSP, le fantôme, le remplacement) — l'IME ne remplace
            // plus une plage périmée
            imeReporter.shiftComposing(start, removedLength, insertedLength);
            caretViewport.clampCaret();
            shiftFolds(start);
            if (!batchedEdit) {
                caretViewport.ensureCaretVisible();
            }
            // une édition déplace tout ce qui suit : les positions des
            // correspondances seraient des mensonges — la recherche se
            // range (la feuille la relance), la popup d'info aussi
            if (search != null) { search.forget(); }
            // LE WRAP SUIT L'ÉDITION INCRÉMENTALEMENT (la coupe
            // mesurée au fil de la référence) : la fenêtre de lignes
            // de l'édition se re-mesure, la queue des longueurs se
            // décale du delta de lignes — la frappe ne paie plus le
            // document (le second balayage du rebuild et ses tableaux
            // neufs y mouraient : six tableaux et deux passages
            // complets PAR FRAPPE sous coupe)
            if (softWrap) { wrapSurgery.wrapEdited(start, insertedLength); }
            serverMenus.dismissInfoPopup();
            // LA PASTILLE DU DIAGNOSTIC (A1) : l'édition déplace les
            // lignes et les colonnes — son ancre ne désigne plus son
            // mot, la pastille d'un texte qui bouge meurt (le
            // diagnostic repartira de l'analyse neuve)
            dismissDiagnosticBadge();
            // LA PASTILLE DU NOMBRE meurt à la frappe d'un autre texte
            // (SA propre pose se recadre — le meneur la re-naît) ; sa
            // naissance différée s'y retire aussi
            if (!numberTweakGuard) {
                closeNumberTweak();
            }
            // LE TEXTE FANTÔME (B4) : la frappe reprécède tout — sa
            // propre pose (un mot accepté) ne re-déclenche pas
            // l'attente
            if (!ghostApplying) { completionEngine.ghostTyped(); }
            // le remplissage n'est PAS relancé ici : la salve du fond ne
            // doit pas chevaucher le dessin qui suit l'édition —
            // l'odomètre l'a vu (moteur 9,2 ms à l'ouverture du gros
            // fichier) — ensureFill, en fin de trame, s'en chargera
            // LES BARRES DE CHANGEMENT suivent l'édition à distance
            // (la pause de frappe l'arme — jamais à chaque caractère) ;
            // LA CARTE DE RETOUR meurt à l'édité à l'édition (une ligne bougée
            // n'est plus celle d'alors)
            if (!batchedEdit) {
                changeBars.scheduleChangeRecompute();
            }
            if (revertCard.isShown()) { revertCard.close(); }
            // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : le texte muté est UN ÉVÉNEMENT — mais
            // l'édition vit PLUSIEURS mutations (la transaction, PUIS la
            // pose du curseur) : le re-filtrage part APRÈS LE GESTE (un
            // post — l'état final seul y parle, comme la trame d'avant
            // ne lisait que lui)
            if (!batchedEdit) {
                post(() -> completionEngine.updateSuggestions(false));
                invalidate();
            }
        }
    };

    public EditorView(Context context) {
        super(context);
        // LES QUATRE FINAUX : leur affectation ne vit qu'ici (la
        // règle du langage) — le reste de la naissance descend dans
        // les méthodes nommées, dans le même ordre
        buffer = TextBuffer.create(INITIAL_TEXT);
        undoStack = new UndoStack(buffer);
        layout = new LayoutModel(buffer, folds);
        initDocuments();
        wiring.wire();
    }

    public EditorView(Context context, android.util.AttributeSet attrs) {
        super(context, attrs);
        buffer = TextBuffer.create(INITIAL_TEXT);
        undoStack = new UndoStack(buffer);
        layout = new LayoutModel(buffer, folds);
        initDocuments();
        wiring.wire();
    }

    private void initDocuments() {
        documents = new DocumentSwitcher(new SwitchHost(this));
        documents.open(Languages.JAVA);
    }

    private void initControllers() { wiring.wire(); }





    /** Tampon édité par cette vue : un hôte peut y brancher ses propres */
    public TextBuffer getBuffer() { return buffer; }

    /** Le corps du texte en unités sp (le pincement le fait vivre — */
    public float getTextSizeSp() { return textPx / getResources().getDisplayMetrics().scaledDensity; }


    /** Pose le corps du texte en unités sp : la métrique se recalcule */
    public void setTextSizeSp(float sizeSp) {
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        float centerLine = (getHeight() / 2.0f - getPaddingTop() + scrollY) / lineHeight;
        textGauge.applyTextSize(sizeSp * scaledDensity);
        scrollY = clampToRange(centerLine * lineHeight - (getHeight() / 2.0f - getPaddingTop()),
                0.0f, maxScroll());
        // la largeur se reborne aussi (le corps qui revient resserre
        // le débordement : le scrollX d'avant ne vaut plus)
        scrollX = clampToRange(scrollX, 0.0f, maxScrollX());
        invalidate();
    }





    void engagePinch(MotionEvent event) {
        pinch.engage(pinchSpan(event),
                (event.getX(0) + event.getX(1)) / 2.0f,
                (event.getY(0) + event.getY(1)) / 2.0f);
    }

    void pinchMove(MotionEvent event) {
        pinch.move(pinchSpan(event),
                (event.getX(0) + event.getX(1)) / 2.0f,
                (event.getY(0) + event.getY(1)) / 2.0f);
    }

    void endPinch(MotionEvent event) {
        int staying = 1 - event.getActionIndex();
        if (staying >= 0 && staying < event.getPointerCount()) {
            pinch.end(event.getX(staying), event.getY(staying));
        } else {
            pinch.end(Float.NaN, Float.NaN);
        }
    }

    private static float pinchSpan(MotionEvent event) {
        if (event.getPointerCount() < 2) { return 0.0f; }
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /** Document de coloration de la vue : le panneau de diagnostic y */
    public SyntaxDocument getSyntaxDocument() { return documents.syntax(); }

    /** Structure d'appariement de la vue (L2) : le panneau y lit la */
    public StructureDocument getStructureDocument() { return documents.structure(); }

    /** Ligne du curseur (le panneau structure y lit sa profondeur). */
    public int caretLine() { return buffer.lineOfOffset(Math.min(selection.caret(), buffer.length())); }

    /** Le défilement vertical courant (px) — l'hôte y lit la fenêtre */
    public float scrollY() { return scrollY; }

    /** Le défilement horizontal courant (px) — l'hôte y lit la fenêtre */
    public float scrollX() { return scrollX; }

    /** Branche UN écouteur des mouvements du curseur SANS ranger les */
    public void addSelectionListener(SelectionState.Listener listener) { selection.addListener(listener); }

    /** Range un écouteur des mouvements du curseur. */
    public void removeSelectionListener(SelectionState.Listener listener) {
        selection.removeListener(listener);
    }

    public DiagnosticCard diagnosticCard() { return diagnosticCard; }

    public RevertCard revertCard() { return revertCard; }

    public QuickActionCard quickActionCard() { return quickActionCard; }

    /** Le fournisseur de diagnostics de l'hôte : l'application */
    public void setDiagnosticProvider(DiagnosticProvider provider) {
        diagnosticProvider = provider;
        invalidate();
    }

    /** Le fournisseur d'actions rapides de l'hôte : l'application */
    public void setQuickActionProvider(QuickActionProvider provider) {
        quickActionProvider = provider;
        quickActionsRevision = -1;
        invalidate();
    }

    public void setServerQuickActionProvider(QuickActionProvider provider) {
        serverQuickActionProvider = provider;
        quickActionsRevision = -1;
        invalidate();
    }

    /** Le fournisseur de l'assistant (l'attente, la réponse). */
    public interface AssistantProvider {

        /**
         * Les entrées de l'ampoule à cette ligne (les tâches qui se
         * proposent au doigt).
         *
         * @param line   l'indice de la ligne
         * @param column la colonne du curseur sur la ligne
         * @return les entrées, jamais null (vide : aucune ne se
         *         propose)
         */
        List<QuickActionCard.Entry> quickActionsAt(int line, int column);

        /**
         * Les rangées de l'assistant à l'étage des correctifs du
         * diagnostic d'une ligne.
         *
         * @param line    l'indice de la ligne
         * @param message le message du premier diagnostic, vide
         *                s'il n'y en a pas
         * @param start   le début de la plage du premier diagnostic
         *                local (-1 : inconnue)
         * @param end     la fin de la plage du premier diagnostic
         *                local (-1 : inconnue)
         * @return les rangées, jamais null (vide : aucune ne se
         *         propose)
         */
        List<DiagnosticCard.Fix> diagnosticFixesAt(int line,
                String message, int start, int end);
    }

    /** L'écouteur du fantôme (sa naissance, sa mort). */
    public interface GhostListener {

        /**
         * La suggestion demandée (la temporisation a échue).
         *
         * @param caret   la position du curseur
         * @param revision la révision du tampon
         * @return vrai quand la demande part (une réponse ou une
         *         annulation viendra) ; faux : le fantôme se range
         */
        boolean ghostSuggest(int caret, int revision);

        /** Le vol du fantôme se COUPE (la frappe a repris, le masque
         * est tombé — la poignée s'annule). */
        void ghostCancel();
    }

    /** Le fournisseur des diagnostics du document. */
    public interface DiagnosticProvider {

        /**
         * Les diagnostics d'une ligne.
         *
         * @param line l'indice de la ligne
         * @return les diagnostics, jamais null (vide : aucun)
         */
        List<DiagnosticCard.Entry> diagnosticsAt(int line);

        /**
         * La plage d'un diagnostic du serveur sur la ligne (le tap
         * précis s'y éprouve : le doigt sur LE SOULIGNÉ ouvre la
         * carte, pas sur la ligne entière — la leçon de la référence,
         * son findHighlightByOffset à l'offset exact).
         *
         * @param line   l'indice de la ligne
         * @param column la colonne du doigt
         * @return vrai quand un diagnostic du serveur couvre la colonne
         */
        default boolean diagnosticCovers(int line, int column) { return false; }
    }

    /** Le fournisseur des actions rapides de la ligne. */
    public interface QuickActionProvider {

        /**
         * Les actions rapides d'une ligne.
         *
         * @param line   l'indice de la ligne
         * @param column la colonne du curseur sur la ligne
         * @return les actions, jamais null (vide : aucune)
         */
        List<QuickActionCard.Entry> quickActionsAt(int line, int column);
    }

    private char safeCharAt(int offset) {
        return offset >= 0 && offset < buffer.length()
                ? buffer.charAt(offset) : 0;
    }

    void releaseAnalysisThrottle() { lastAnalysisStartNanos = -Long.MAX_VALUE / 2; }

    static final int NEXT_DIAGNOSTIC_SCAN = 4000;


    public void dismissDiagnosticBadge() {
        if (diagnosticBadgeLine < 0) { return; }
        diagnosticBadgeLine = -1;
        badgePop.reset();
        invalidate();
    }

    public StructureDocument.BracketPair bracketPair() { return bracketPair; }

    public StructureDocument.BlockRange scopeRange() { return scopeRange; }

    /** OUVRE UN DOCUMENT D'UN SEUL TRAIT (la demande du terrain : */
    public void openDocument(LanguageSyntax language, String text,
            String documentName, Runnable reopen) {
        LanguageSyntax served = documents.switchTo(language, text);
        serverMenus.snippetRegistry().clear();
        for (SnippetRegistry.Snippet snippet
                : SnippetRegistry.standard(served.name())) {
            serverMenus.snippetRegistry().register(snippet);
        }
        if (reopen != null) {
            serverMenus.recentFiles().recordFile(documentName,
                    android.os.SystemClock.uptimeMillis(), reopen);
        }
    }

    /** Change de langage : le texte est remplacé (une transaction, donc */
    public void setLanguage(LanguageSyntax language, String text) { documents.switchTo(language, text); }



    /** T6 DU PROMPT ONGLETS — RÉACTIVER L'ONGLET COURANT SANS LE */
    public void activateDocument() {
        documentReturn.resetTransientUi();
        popups.contextLost();
        invalidate();
    }

    /** L'identité du document courant côté hôte (A3) : ce que */
    public Object hostDocument() { return hostDocument; }

    /** Pose l'identité du document courant côté hôte (A3) : un objet */
    public void setHostDocument(Object identity) { hostDocument = identity; }

    /** Pose l'écouteur du CHANGEMENT de document (A4) : il court à */
    public void setDocumentChangeListener(Runnable listener) { documentChangeListener = listener; }

    void tellDocumentChanged() {
        if (documentChangeListener != null) { documentChangeListener.run(); }
    }

    /** L'état d'un document ouvert (A3) : ce qu'un hôte à onglets */
    public record DocumentState(LanguageSyntax language, String text,
            int caret, int anchor, float scrollX, float scrollY,
            List<Integer> foldedLines, UndoStack.History history,
            Object hostDocument) {

        /** La forme canonique : les nuls se vident, le langage se
         * exige. */
        public DocumentState {
            Objects.requireNonNull(language, "language");
            text = text == null ? "" : text;
            foldedLines = foldedLines == null
                    ? List.of() : List.copyOf(foldedLines);
            history = history == null
                    ? new UndoStack.History() : history;
        }
    }

    /** Change de thème à chaud : aucune retokenisation, les jetons */
    public void applyTheme(SyntaxTheme newTheme, int newBackground) {
        int luminance = ((newBackground >>> 16) & 0xFF) * 30
                + ((newBackground >>> 8) & 0xFF) * 59
                + (newBackground & 0xFF) * 11;
        boolean dark = luminance < 12800;
        gutter.setTextColor(dark ? 0xFF8E8E93 : 0xFF8A8A8E);
        // les barres de changement suivent la luminance : les teintes
        // claires du fond clair, les teintes sombres du fond sombre
        gutter.setChangeColors(
                dark ? 0xFF29A847 : 0xFF34D058,
                dark ? 0xFFC98A00 : 0xFFFFC44D,
                dark ? 0xFFDF4A45 : 0xFFFF6B63);
        // le panneau de la gouttière se teinte au fond du thème (la
        // translucence y vit — le texte se lit dessous)
        gutter.setPanelColor(newBackground);
        // les popups suivent le thème : les encres claires d'un style
        // d'hôte posé sur un fond clair deviendraient illisibles au
        // fond sombre — le style se RECALE (le fond des cartes prend
        // le fond du thème, translucide ; les encres s'inversent) en
        // gardant les tailles et la forme que l'hôte y a posées
        serverMenus.setPopupStyle(serverMenus.restylePopupForTheme(popupStyle, newBackground, dark));
        theme = newTheme;
        themeBackground = newBackground;
        syncStickyPaints();
        // le peintre suit le thème : la couleur du texte (les
        // ligatures et le placeholder s'y teintent)
        painter.applyTheme(newTheme.defaultColor());
        // les plans portent des couleurs résolues : re-rendu, jamais
        // retokenisation (la première coloration du panneau ne bouge pas)
        odometer.invalidatePlans();
        // le rendu de la loupe porte les couleurs du thème aussi
        loupeLine = null;
        loupeLineIndex = -1;
        invalidate();
    }

    /** Pile d'annulation de la vue : les boutons de l'hôte l'appellent. */
    public UndoStack getUndoStack() { return undoStack; }

    /** Annule la dernière unité (le bouton de l'hôte y passe : le geste */
    public void undo() {
        pendingEditLabel = "annulation";
        // LA PORTE D'ÉDITION GROUPÉE : l'annulation d'une unité
        // multi-éditions (le tout remplacer défait) rejoue DES
        // MILLIERS d'inverses — le train final n'y joue qu'à la fin
        // (le relevé : dix mille inverses y rebâtissaient la
        // géométrie chacun, l'annulation tenait 828 ms)
        beginBatchedEdit();
        try {
            undoStack.undo();
        } finally {
            endBatchedEdit();
        }
        // LA COMPOSITION MEURT À L'ANNULATION (la
        // facture IME de la référence) : le clavier ne poursuit
        // JAMAIS le document défait avec des offsets morts — la
        // composition se range, la connexion repart NEUVE (le
        // même relevé que la référence : notifyIMEExternalCursorChange)
        imeReporter.clearComposing();
        imeReporter.restartInputForNewDocument();
    }

    /** Rétablit la dernière unité annulée (le bouton de l'hôte y passe : */
    public void redo() {
        pendingEditLabel = "rétablissement";
        // LA PORTE D'ÉDITION GROUPÉE : le dessin de l'annulation
        // (le rétablissement rejoue autant d'éditions)
        beginBatchedEdit();
        try {
            undoStack.redo();
        } finally {
            endBatchedEdit();
        }
        // LA COMPOSITION MEURT AU RÉTABLISSEMENT : la
        // même hygiène que l'annulation — le clavier repart neuf
        imeReporter.clearComposing();
        imeReporter.restartInputForNewDocument();
    }

    /** Offset du curseur, en unités de code UTF-16. */
    public int getCaretOffset() { return selection.caret(); }

    /** La largeur d'un glyphe de la police à espacement fixe (l'hôte */
    public float charWidth() { return charWidth; }

    /** La minimap vit-elle à l'écran (la carte du document au bord */
    public boolean isMinimapEnabled() { return minimapEnabled; }

    /** La minimap se pose ou se retire (l'hôte décide — un écran */
    public void setMinimapEnabled(boolean enabled) {
        if (minimapEnabled == enabled) { return; }
        minimapEnabled = enabled;
        invalidate();
    }

    /** Le texte de RÉFÉRENCE des barres de changement : ce que le */
    public void setChangeBase(String base) {
        if (java.util.Objects.equals(base, changeBase)) { return; }
        changeBase = base;
        removeCallbacks(changeRecompute);
        if (base == null) {
            changeStretches = List.of();
            invalidate();
            return;
        }
        post(changeRecompute);
    }

    /** LE FOURNISSEUR DE BLAMES de l'hôte : le récit du dépôt se lit */
    public void setBlameProvider(BlameProvider provider) {
        blameProvider = provider;
        removeCallbacks(blameRest);
        blameTrackedLine = -1;
        blameShownLine = -1;
        invalidate();
    }


    TestLineListener testLineListener;

    public void setTestLineListener(TestLineListener listener) { testLineListener = listener; }

    /** L'écouteur de la ligne d'aperçu de test. */
    public interface TestLineListener {

        /**
         * La flèche d'exécution d'un test s'est tapée.
         *
         * @param line l'indice de la ligne de l'annotation
         */
        void onTestLineTapped(int line);
    }





    /** Les numéros de ligne se dessinent-ils dans la gouttière ? */
    public boolean isLineNumbersEnabled() { return lineNumbersEnabled; }

    /** La numérotation de la gouttière se pose ou se retire (le */
    public void setLineNumbersEnabled(boolean enabled) {
        if (lineNumbersEnabled == enabled) { return; }
        lineNumbersEnabled = enabled;
        applyGutterPadding();
        invalidate();
    }

    /** La hauteur d'une ligne de texte (marge comprise) — l'hôte et */
    public float lineHeight() { return lineHeight; }

    /** Les colonnes par niveau d'indentation (les guides de L2 y */
    public int tabSize() { return tabColumns; }

    /** Les colonnes d'un niveau de tabulation se posent (le réglage */
    public void setTabSize(int columns) {
        int clamped = Math.max(MIN_TAB_COLUMNS,
                Math.min(MAX_TAB_COLUMNS, columns));
        if (tabColumns == clamped) { return; }
        tabColumns = clamped;
        invalidate();
    }

    /** Une sélection est-elle en cours (l'ancre et le curseur */
    public boolean hasSelection() { return selection.hasSelection(); }

    /** Le début de la sélection, en unités de code UTF-16. */
    public int selectionStart() { return selection.start(); }

    /** La fin de la sélection, en unités de code UTF-16. */
    public int selectionEnd() { return selection.end(); }

    /** Le texte sélectionné (le copier de l'hôte, le presse-papiers). */
    public CharSequence selectedText() {
        if (!hasSelection()) { return ""; }
        return buffer.getText(selectionStart(), selectionEnd());
    }

    /** Pose la sélection : l'ancre et le curseur (les bornes se */
    public void setSelection(int start, int end) {
        int from = clampToRange(start, 0, buffer.length());
        int to = clampToRange(end, 0, buffer.length());
        // l'ancre se pose APRÈS le curseur : poser le curseur range la
        // sélection, l'ancre la rouvre
        selection.setAnchor(-1);
        caretViewport.caretTo(to);
        selection.setAnchor(from == to ? -1 : from);
        invalidate();
    }

    /** Sélectionne le document entier (le bouton de l'hôte, le menu du */
    public void selectAll() { setSelection(0, buffer.length()); }

    /** Cherche la requête dans tout le document : les correspondances */
    public void search(String query) { search(query, true); }

    /** Cherche la requête dans tout le document, LA CASSE À LA CARTE */
    public void search(String query, boolean caseSensitive) {
        serverMenus.dismissInfoPopup();
        if (query == null || query.isEmpty()) {
            searchFlows.clearSearch();
            return;
        }
        search.search(query, caseSensitive);
    }










    /** Les popups de la vue s'instruisent auprès du gestionnaire — */

    String lastAnnouncedPopupLabel = "";

    /** Le fournisseur de la carte d'information. */
    public interface InfoPopupProvider {

        /**
         * L'info du mot demandé — la réponse se rend à l'écouteur,
         * jamais en retour (la question part, le fil d'interface
         * n'attend pas).
         *
         * @param line   la ligne du doigt
         * @param column la colonne du doigt
         * @param word   le mot sous le doigt
         * @param answer l'écouteur de la réponse (le texte, ou null :
         *               « je ne sais pas, demande à l'index local »)
         */
        void infoFor(int line, int column, String word, InfoAnswer answer);
    }

    /** L'écouteur d'une réponse d'info (tardive ou non) — la vue la */
    @FunctionalInterface
    public interface InfoAnswer {

        /**
         * La réponse arrive.
         *
         * @param text     le texte à montrer, null si le fournisseur
         *                 ne sait pas
         * @param markdown le texte est-il balisé ?
         */
        void answer(String text, boolean markdown);
    }

    InfoPopupProvider infoProvider;

    /** Le fournisseur des candidats de complétion. */
    public interface SuggestionProvider {

        /**
         * Les complétions du préfixe demandé.
         *
         * @param prefix le préfixe tapé (du début du mot au curseur)
         * @param line   la ligne du curseur
         * @param column la colonne du curseur
         * @return les candidats détaillés, jamais null (vide : bandeau vide)
         */
        List<CompletionCard.Entry> completionsFor(String prefix, int line, int column);
    }

    /** Le résolveur de la documentation d'un candidat. */
    public interface CompletionDocResolver {

        /**
         * La documentation du candidat demandé.
         *
         * @param entry  le candidat CHOISI (son nom y dit l'identité)
         * @param answer l'écouteur de la réponse
         */
        void documentationFor(CompletionCard.Entry entry, CompletionDocAnswer answer);
    }

    /** L'écouteur d'une réponse de documentation — la vue la ramène à */
    @FunctionalInterface
    public interface CompletionDocAnswer {

        /**
         * La réponse arrive.
         *
         * @param documentation la documentation du candidat, null ou
         *                      vide : le panneau se range
         * @param markdown      la documentation est-elle balisée ?
         */
        void answer(String documentation, boolean markdown);
    }

    SuggestionProvider suggestionProvider;

    /** Les cibles de navigation du serveur de langage. */
    public enum CodeTarget {
        /** La définition du symbole. */
        DEFINITION,
        /** L'aperçu de la définition (sans quitter la position). */
        DEFINITION_PREVIEW,
        /** La déclaration du symbole. */
        DECLARATION,
        /** Les implémentations du symbole. */
        IMPLEMENTATION,
        /** La définition du type du symbole. */
        TYPE_DEFINITION,
        /** LE SUPER du symbole — la méthode de BASE d'une redéfinition,
         * sinon le supertype DIRECT du type en contexte (le contrat
         * expérimental des serveurs assemblés). */
        SUPER
    }

    /** Le navigateur du code (définition, déclaration, type). */
    public interface CodeNavigator {
        /**
         * @param target la cible
         * @return vrai quand le serveur branché sait la résoudre
         */
        boolean available(CodeTarget target);

        /**
         * Mène la navigation à la cible, au symbole sous le curseur.
         *
         * @param target la cible
         */
        void navigate(CodeTarget target);
    }

    CodeNavigator codeNavigator;

    static final String SUGGESTION_TRIGGERS = ".@";

    volatile String suggestionTriggersAnnonces;

    /** Le handler de l'acceptation d'un candidat. */
    public interface CompletionAcceptHandler {
        /**
         * @param entry le candidat choisi
         * @return vrai quand le gardien l'a posé lui-même (le défaut se tait)
         */
        boolean accept(CompletionCard.Entry entry);
    }

    CompletionAcceptHandler completionAcceptHandler;

    CompletionDocResolver completionDocResolver;

    /** Le fournisseur de l'aide aux paramètres de l'appel. */
    public interface SignatureProvider {

        /**
         * L'aide aux paramètres de l'appel au curseur — les SURCHARGES
         * y vivent (le défaut du rapport des popups : l'active seule
         * revenait, les autres mouraient en chemin).
         *
         * @param caretOffset le décalage du curseur dans le tampon
         * @return l'aide complète, null pour ranger la carte
         */
        CompletionEngine.SignatureHelp signatureAt(int caretOffset);
    }

    SignatureProvider signatureProvider;

    @Override
    public boolean onTouchEvent(MotionEvent event) { return touchRouter.onTouch(event); }

    @Override
    public void computeScroll() { touchRouter.computeGlide(); }

    public boolean onCheckIsTextEditor() { return true; }

    /** LE FOURNISSEUR DES RANGÉES VIRTUELLES (D-P9 — « exposer les */
    @Override
    public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() {
        android.view.accessibility.AccessibilityNodeProvider provider =
                popupNodes.provider();
        return provider != null ? provider
                : super.getAccessibilityNodeProvider();
    }


    /** Le nœud d'accessibilité (D5) : le service qui parle y lit la */
    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo node) {
        super.onInitializeAccessibilityNodeInfo(node);
        accessibility.fillNode(node);
    }

    /** LA DESCENTE DU DOIGT SUR L'ÉDITEUR : le geste naît PROPRE (le */

    /** Les événements d'accessibilité par défaut gardent leurs */
    @Override
    public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) {
        boolean populated = super.dispatchPopulateAccessibilityEvent(event);
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            accessibility.fillTextChanged(event);
            return true;
        }
        if (event.getEventType()
                == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            accessibility.fillSelectionChanged(event);
            return true;
        }
        return populated;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN;
        return new EditorInputConnection(this, inputContract);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long frameBegin = System.nanoTime();
        // LE MOUVEMENT DU CURSEUR SE MARQUE (le clignotement du
        // la refonte du clignotement) : le caret qui bouge à la frappe ou au doigt
        // demeure SOLIDE — le repos seul le clignote (la leçon de la
        // référence : 530 ms de barre posée, puis l'alternance)
        int caretNow = Math.min(selection.caret(), buffer.length());
        if (caretNow != lastSeenCaretOffset) {
            lastSeenCaretOffset = caretNow;
            caretActivityAtMs = android.os.SystemClock.uptimeMillis();
        }
        odometer.beginFrame();
        super.onDraw(canvas);
        canvas.drawColor(themeBackground);
        int count = buffer.getLineCount();
        int first = firstVisibleLine();
        int last = lastVisibleLine();
        analysisBridge.updateStructureCaches();
        // LA TRAME PEINT PAR COUCHES : le fond et ses couches posées
        // (la gouttière, la bande de portée), le corps du texte dans
        // sa translation, les couches du texte, les cartes, la
        // minimap — l'odomètre clôt
        bodyHost.drawBackgroundLayers(canvas, first, last, count);
        // le corps du texte défile horizontalement (la translation
        // n'y porte QUE lui), le curseur et le bandeau épinglé y
        // vivent, le restore y clôt la translation
        bodyHost.drawTextBody(canvas, first, last, count);
        bodyHost.drawAnalysisAndCards(canvas, first, last, count);
        cardsDrawer.drawFloatingCards(canvas);
        chromeDrawer.drawAnimationsAndMinimap(canvas, frameBegin);
    }




    boolean lastRowPushes(int first) {
        int below = lineOfVisibleIndex(
                (int) ((scrollY + sticky.count() * lineHeight) / lineHeight));
        return below < buffer.getLineCount()
                && foldBounds.foldStartsAt(below)
                && !isHidden(below);
    }

    float stickyBaseline(int row) { return getPaddingTop() - fontMetrics.top + row * lineHeight; }

    public float stickyBandBottom() { return getPaddingTop() + sticky.count() * lineHeight; }

    public int stickyLineCount() { return stickyLinesShown ? sticky.count() : 0; }

    public int stickyLine(int row) { return sticky.header(row); }

    /** Les en-têtes épinglés se posent-ils au sommet de la vue. */
    public boolean isStickyLinesShown() { return stickyLinesShown; }

    /** Les en-têtes épinglés au sommet de la vue (le « sticky line ») : */
    public void setStickyLinesShown(boolean shown) {
        if (stickyLinesShown == shown) { return; }
        stickyLinesShown = shown;
        invalidate();
    }

    void syncStickyPaints() {
        stickyPaint.setColor(themeBackground);
        int channel = ((themeBackground >>> 16) & 0xFF) * 3
                + ((themeBackground >>> 8) & 0xFF) * 6
                + (themeBackground & 0xFF);
        stickyBorderPaint.setColor(
                channel >= 1280 ? 0x33000000 : 0x33FFFFFF);
    }

    int offsetOfPositionClamped(int line, int column) {
        if (line < 0 || line >= buffer.getLineCount()) { return -1; }
        int lineEnd = buffer.getLineEnd(line);
        int lineStart = buffer.getLineStart(line);
        if (column < 0) { return lineStart; }
        return Math.min(lineStart + column, lineEnd);
    }

    PopupMetrics popupMetrics() {
        int caretOffset = Math.min(selection.caret(), buffer.length());
        int caretLineIndex = buffer.lineOfOffset(caretOffset);
        float caretX = getPaddingLeft()
                + (caretOffset - buffer.getLineStart(caretLineIndex)) * charWidth;
        float caretY = getPaddingTop()
                + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
        return new PopupMetrics(getPaddingLeft(), getPaddingTop(),
                getPaddingRight(), getPaddingBottom(), getWidth(), getHeight(),
                lineHeight, charWidth, dp(1), caretX, caretY);
    }

    void applyGutterPadding() {
        setPadding((int) columns.width(lineNumbersEnabled),
                dp(16), dp(16), dp(16));
    }

    /** Le cadre d'une borne de la paire du curseur — retourne sa */
    // --------------------------------------------------- plis (régions repliables)

    /** Bascule le pli d'une ligne d'en-tête : replié s'ouvre, ouvert */
    public void toggleFoldAt(int line) { foldBounds.toggleFoldAt(line); }

    /** Lignes cachées par les plis courants (le panneau de diagnostic le */
    public int hiddenLineCount() { return folds.hiddenLineCount(); }

    /** Plis actuellement repliés (le panneau le lit). */
    public int foldedCount() { return folds.count(); }

    private void shiftFolds(int start) { foldBounds.shiftFolds(start); }

    void revealCaret() { foldBounds.revealCaret(); }

    void rebuildFoldLayout() {
        foldBounds.rebuildFoldLayout();
        // LA GÉOMÉTRIE MEURT AU PLI : les lignes
        // cachées changent les rangées visibles — les bornes
        // mémoïsées et le préfixe y meurent, la prochaine lecture
        // les rebâtit UNE fois
        layout.invalidateGeometry();
    }

    /** Les bornes des plis composées : l'ouvrant du LEXER d'abord (le */

    EditorContract createInputContract() { return new InputBridge(new InputHost(this)); }

    /** Sauvegarde l'état du document OUVERT (le texte et son langage, */
    public DocumentState saveState() { return documentSession.saveState(); }

    /** Rouvre le document d'un état sauvegardé (le retour d'onglet) : */
    public void restoreState(DocumentState state) { documentSession.restoreState(state); }

    /** Le curseur va au décalage (la sélection se range, la fenêtre */
    public void caretTo(int offset) { caretViewport.caretTo(offset); }

    /** Pose un texte au curseur (la sélection vivante se remplace). */
    public void insertAtCaret(String text) { editCommands.insertAtCaret(text); }

    /**
     * TAPE UN TEXTE COMME LE CLAVIER (la barre de symboles de
     * l'hôte y passe) : l'édition intelligente y vit — la paire se
     * ferme, le fermant déjà présent se SAUTE, la citation
     * s'apparie, le retour arrière d'une paire vide l'efface
     * ENTIÈRE — une unité d'annulation par geste, la même recette
     * que la connexion du clavier (l'insertion directe d'un hôte
     * contournait tout cela : elle ne passe plus par ici sans le
     * vouloir).
     *
     * @param text le texte tapé (null ou vide : rien)
     */
    public void typeText(String text) { smartTyper.typeText(text); }

    /**
     * TAPE UN CARACTÈRE comme le clavier (la barre de symboles) :
     * la frappe intelligente d'abord, l'insertion ordinaire
     * ensuite — la sélection vivante se remplace.
     *
     * @param ch le caractère tapé
     */
    public void typeChar(char ch) { smartTyper.typeChar(ch); }

    /**
     * LE RETOUR ARRIÈRE comme le clavier (la barre de symboles) :
     * la paire vide s'efface ENTIÈRE, sinon la suppression
     * ordinaire d'un caractère — la carte à champ vivante prend la
     * touche avant le tampon.
     */
    public void pressBackspace() { smartTyper.pressBackspace(); }

    /**
     * L'ENTRÉE comme le clavier (la barre de symboles) : la carte à
     * champ vivante prend la validation avant le tampon, la carte
     * de complétion ensuite ; la sélection vivante se remplace PUIS
     * l'Entrée s'indente (une seule unité d'annulation) ; le
     * curseur nu prend l'Entrée qui s'indente (l'ouvrant ouvre son
     * cran, la paire vide s'étale, le KDoc continue son étoile) —
     * la même recette que les trois voies du clavier.
     */
    public void pressEnter() { smartTyper.pressEnter(); }

    /**
     * LA TABULATION comme le clavier (la barre de symboles) : la
     * proposition fantôme se pose entière d'abord, sinon l'unité
     * d'espaces se pose au curseur.
     *
     * @param columns les colonnes de l'unité d'espaces
     */
    public void pressTab(int columns) { smartTyper.pressTab(columns); }

    /** Inscrit un extrait au caret (le champ s'y pose sélectionné). */
    public void insertSnippet(String body, int fieldAt, int fieldEnd) {
        editCommands.insertSnippet(body, fieldAt, fieldEnd);
    }

    /** Applique l'édition (une unité d'annulation, l'historique local, */
    public void applyEdit(int start, int end, CharSequence text) { editCommands.applyEdit(start, end, text); }

    /** Supprime autour du curseur (la sélection d'abord). */
    public void deleteAround(int leftLength, int rightLength) {
        editCommands.deleteAround(leftLength, rightLength);
    }

    boolean isHidden(int line) { return folds.isHidden(line); }

    int visibleIndexOf(int line) { return layout.visibleIndexOf(line); }

    void syncLayoutMetrics() {
        layout.metrics(new LayoutModel.Metrics(getPaddingTop(),
                lineHeight, charWidth,
                getHeight() - getPaddingTop() - getPaddingBottom()));
    }

    /** Nombre de lignes visibles (le document moins les cachées, plus les rangées du wrap). */
    int visibleLineCount() { return layout.visibleRowCount(); }

    int lineOfVisibleIndex(int index) { return layout.lineOfVisibleIndex(index); }

    float lineBaseline(int line) {
        int visible = folds.visibleIndexOf(line);
        return getPaddingTop() - fontMetrics.top + visible * lineHeight - scrollY;
    }


    // -------------------------------------------- complétion et diagnostics

    /** Les candidats du mot courant : le préfixe se lit au curseur (au */

    public OverflowCard overflowCard() { return overflowCard; }

    static final int INFO_SELECTION_MAX = 80;

    /** Le fournisseur des usages d'un symbole. */
    public interface UsageProvider {

        /**
         * Les usages du symbole demandé.
         *
         * @param symbol le mot au curseur
         * @param line   la ligne du curseur
         * @param column la colonne du curseur
         * @param answer l'écouteur de la réponse (les rangées, ou
         *               null : le fournisseur ne sait pas — la
         *               recherche du document tient la place)
         */
        void usagesFor(String symbol, int line, int column,
                UsageAnswer answer);
    }

    /** L'écouteur d'une réponse d'usages (tardive ou non). */
    @FunctionalInterface
    public interface UsageAnswer {

        /**
         * La réponse arrive.
         *
         * @param usages les rangées à montrer, null si le fournisseur
         *               ne sait pas
         */
        void answer(List<UsageCard.Usage> usages);
    }

    UsageProvider usageProvider;

    public ProblemsCard problemsCard() { return problemsCard; }

    float selectionTopPx() {
        int line = buffer.lineOfOffset(Math.min(selectionStart(), selectionEnd()));
        return getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
    }

    float selectionBottomPx() {
        int end = Math.max(selectionStart(), selectionEnd());
        int line = buffer.lineOfOffset(Math.min(end, buffer.length()));
        return getPaddingTop() + (visibleIndexOf(line) + 1) * lineHeight - scrollY;
    }

    float selectionCenterX() {
        int start = Math.min(selectionStart(), selectionEnd());
        int end = Math.max(selectionStart(), selectionEnd());
        int line = buffer.lineOfOffset(start);
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        int from = Math.max(start, lineStart) - lineStart;
        int to = Math.min(end, lineEnd) - lineStart;
        return getPaddingLeft() + (from + to) / 2.0f * charWidth;
    }

    // LE TEXTE FANTÔME (B4) — la complétion en ligne

    boolean assistantAnnounced;

    /** Les soulignés de diagnostic de la fenêtre visible : un trait rouge */

    String blameUncommittedWord = "non déposé";

    String revertBeforeWord = "Avant";

    String revertAddedWord = "Ajouté";

    String revertRestoreWord = "Restaurer";

    // ------------------------------------------------------------ interne

    /** Le début du mot qui contient l'offset (ou l'offset lui-même). */

    /** La fin du mot qui contient l'offset (ou l'offset lui-même). */

    /** Un caractère de mot : identifiant Java ou lettre large (accentuée). */

    /** Amène le curseur dans la fenêtre visible (frappe en bord bas) ; un pli qui le cache s'ouvre. */

    public int harnessDropOffset() { return touch.dropOffset(); }

    public int caretOffset() { return selection.caret(); }

    public float harnessScrollY() { return scrollY; }

    public float harnessScrollX() { return scrollX; }

    public float harnessStripeCenterX() { return columns.stripeCenter(lineNumbersEnabled); }

    public float harnessStripeTouchLeftX() { return columns.stripeTouchLeft(lineNumbersEnabled); }

    public float harnessStripeTouchRightX() { return columns.stripeTouchRight(lineNumbersEnabled); }

    public String harnessClipboardText() { return serverMenus.clipboardText(); }

    public android.os.Parcelable harnessSaveState() { return onSaveInstanceState(); }

    public void harnessRestoreState(android.os.Parcelable state) { onRestoreInstanceState(state); }

    /** Première ligne visible (indice — les plis cachent des lignes). */
    public int firstVisibleLine() {
        if (lineHeight <= 0.0f) { return 0; }
        return lineOfVisibleIndex((int) (scrollY / lineHeight));
    }

    /** Dernière ligne visible (indice, bornée au document). */
    public int lastVisibleLine() {
        if (lineHeight <= 0.0f) { return 0; }
        int index = (int) Math.ceil((scrollY + getHeight()) / lineHeight);
        return lineOfVisibleIndex(Math.min(index, visibleLineCount() - 1));
    }

    float maxScroll() {
        float content = getPaddingTop() + visibleLineCount() * lineHeight
                + getPaddingBottom();
        return Math.max(0.0f, content - getHeight());
    }

    float maxScrollX() {
        // NUL au soft wrap : les lignes coupent à la largeur, rien ne
        // dépasse (le défilement horizontal s'y éteint)
        if (softWrap) { return 0.0f; }
        return Math.max(0.0f, layout.maxScrollX(getWidth()
                - getPaddingLeft() - getPaddingRight()));
    }

    float touchSlop() { return dp(8); }

    void ensureFill() { documents.kickFill(); }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        documents.reattach();
        documents.kickFill();
    }

    @Override
    protected void onDetachedFromWindow() {
        // annulation douce : la tranche en cours finit, le fil s'arrête
        documents.stopFill();
        // le fil du diff s'arrête : sa publication (post) ne tirera
        // plus hors fenêtre — le handler de la vue est mort avec elle
        changeDiffExecutor.shutdownNow();
        // la minuterie de complétion n'a plus d'écran (§9) : son
        // rappel ne tirera pas hors fenêtre
        removeCallbacks(completionIdleClose);
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        // le clignotement du curseur (la refonte du clignotement) suit la fenêtre :
        // le gain ou la perte se voit à la trame suivante
        invalidate();
        // C2 DU PROMPT : la perte de focus de la fenêtre (une autre
        // application passe devant, le dialogue de l'hôte s'ouvre)
        // range la carte de complétion et retire sa minuterie — la
        // carte ne survit pas à l'écran quitté
        if (!hasWindowFocus) {
            removeCallbacks(completionIdleClose);
            if (completionCard.isShown()) {
                completionCard.set(List.of(), "");
                suggestionWordStart = -1;
                suggestionsArmed = false;
                invalidate();
            }
        }
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction,
            android.graphics.Rect previouslyFocusedRect) {
        super.onFocusChanged(gained, direction, previouslyFocusedRect);
        // LE CURSEUR suit le focus (la refonte du clignotement) : la barre ne se
        // peint que sur la vue focalisée — le changement s'y voit
        // aussitôt (le caret caché ne clignote pas hors focus)
        if (gained) { caretActivityAtMs = android.os.SystemClock.uptimeMillis(); }
        invalidate();
    }

    /** La sauvegarde d'état : la rotation ou la mort du processus ne */
    @Override
    protected android.os.Parcelable onSaveInstanceState() {
        // le porteur du cadre D'ABORD (le contrat de View : le parent
        // doit vivre dans l'état, sinon le cadre lève à la dispatch)
        return new SavedState(super.onSaveInstanceState(),
                selection.caret(), selection.anchor(), scrollY);
    }

    /** La restauration d'état : ce que {@link #onSaveInstanceState()} */
    @Override
    protected void onRestoreInstanceState(android.os.Parcelable state) {
        if (!(state instanceof SavedState)) {
            super.onRestoreInstanceState(state);
            return;
        }
        SavedState saved = (SavedState) state;
        super.onRestoreInstanceState(saved.getSuperState());
        int length = buffer.length();
        int caret = clamp(saved.caret, 0, length);
        // LA RESTAURATION RESPECTE LA PAIRE : un état sauvé peut porter
        // un curseur dans l'intercalaire d'un « \r\n » né entre la
        // sauvegarde et la restauration (le document a bougé) — la paire
        // reste insécable, le curseur glisse après elle
        if (caret > 0 && caret < length
                && buffer.charAt(caret - 1) == '\r'
                && buffer.charAt(caret) == '\n') { caret++; }
        int anchor = saved.anchor;
        if (anchor > length) { anchor = -1; }
        selection.setCaret(caret);
        selection.setAnchor(anchor);
        scrollY = clampToRange(saved.scrollY,
                0.0f, maxScroll());
        invalidate();
    }

    private static int clamp(int value, int low, int high) { return Math.max(low, Math.min(high, value)); }


    private static int clampToRange(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static float clampToRange(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density); }

    /** L'état sauvegardé de la vue : le porteur du cadre (le contrat */
    public static final class SavedState extends android.view.View.BaseSavedState {

        /** Le créateur du pareclable (le cadre y passe). */
        public static final android.os.Parcelable.Creator<SavedState> CREATOR =
                new android.os.Parcelable.Creator<SavedState>() {
                    @Override
                    public SavedState createFromParcel(android.os.Parcel source) {
                        return new SavedState(source);
                    }

                    @Override
                    public SavedState[] newArray(int size) { return new SavedState[size]; }
                };

        /** Le curseur sauvé (unités de code UTF-16). */
        public final int caret;

        /** L'ancre sauvée (-1 : aucune sélection). */
        public final int anchor;

        /** Le défilement vertical sauvé (pixels). */
        public final float scrollY;

        /**
         * Un état neuf.
         *
         * @param superState le porteur du cadre
         * @param caret       le curseur
         * @param anchor      l'ancre
         * @param scrollY     le défilement vertical
         */
        public SavedState(android.os.Parcelable superState,
                int caret, int anchor, float scrollY) {
            super(superState);
            this.caret = caret;
            this.anchor = anchor;
            this.scrollY = scrollY;
        }

        /**
         * La relecture du pareclable.
         *
         * @param source la source
         */
        private SavedState(android.os.Parcel source) {
            super(source);
            this.caret = source.readInt();
            this.anchor = source.readInt();
            this.scrollY = source.readFloat();
        }

        @Override
        public void writeToParcel(android.os.Parcel dest, int flags) {
            super.writeToParcel(dest, flags);
            dest.writeInt(caret);
            dest.writeInt(anchor);
            dest.writeFloat(scrollY);
        }
    }
}




