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
import jo.pigma.editor.selection.SelectionRenderer;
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
import jo.pigma.editor.internal.doc.DocumentSession;
import jo.pigma.editor.internal.fold.FoldingController;
import jo.pigma.editor.internal.render.GutterPainter;
import jo.pigma.editor.internal.render.OverlayPainter;
import jo.pigma.editor.internal.view.CaretAndViewport;
import jo.pigma.editor.internal.edit.EditCommands;
import jo.pigma.editor.internal.input.InputBridge;
import jo.pigma.editor.internal.suggest.SuggestionController;
import jo.pigma.editor.internal.popups.PopupCoordinator;
import jo.pigma.editor.popups.PopupStyle;
import jo.pigma.editor.popups.QuickActionCard;
import jo.pigma.editor.popups.RenameCard;
import jo.pigma.editor.render.RenderCache;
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
import jo.pigma.syntax.BackgroundFill;
import jo.pigma.syntax.LanguageKeywords;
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
 * du plan. Le dessin d'une ligne s'arrête à {@value #MAX_DRAWN_COLUMNS}
 * colonnes, une ligne monstre (hors plafond moteur) s'affiche en
 * texte brut. Les plans de rendu passent par un cache (validité par
 * identité d'entrée, partage par contenu pour les lignes identiques)
 * et la durée de la dernière trame s'y lit — le budget par image du
 * panneau. La sélection et la gouttière viendront avec la vue
 * complète de la bibliothèque.</p>
 */
public final class EditorView extends View {

    private static final String INITIAL_TEXT = "";

    private static final int CARET_COLOR = 0xFF2962FF;

    /** Colonnes au-delà desquelles le dessin d'une ligne s'arrête. */
    private static final int MAX_DRAWN_COLUMNS = 10_000;

    /** Le journal du garde de langue null : une ligne
     * en tout, jamais la tempête. */
    private static final java.util.concurrent.atomic.AtomicBoolean
            unarmedLanguageLogged =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /** L'agrandissement de la loupe (la colonne exacte se lit au doigt). */
    private static final float LOUPE_SCALE = 2.0f;

    /** Colonnes par niveau d'indentation (les guides de L2). */
    private static final int DEFAULT_TAB_COLUMNS = 4;

    /** Les bornes du taquet (le retour du terrain : moins de 2 le
     * guide ne distingue plus rien, plus de 8 l'exilerait hors du
     * corps du texte). */
    private static final int MIN_TAB_COLUMNS = 2;

    /** La borne haute du taquet (cf. MIN_TAB_COLUMNS). */
    private static final int MAX_TAB_COLUMNS = 8;

    /**
     * L'ombre de structure des guides (l'alpha porte la discrétion —
     * le guide aligne, il ne lit pas : l'encre du texte reste seule
     * à parler).
     */
    private static final int GUIDE_SHADOW_COLOR = 0x2B808080;

    /**
     * L'encre des guides ACTIFS : l'encre du curseur à 80 pour cent
     * (lisible sur tout fond — jamais pâle : le guide de la portée
     * courante se lit d'un coup d'œil, quel que soit l'endroit des
     * accolades).
     */
    private static final int GUIDE_ACCENT_COLOR = 0xCC2962FF;

    /** Plans partagés par contenu, au-delà le plus ancien s'évince. */
    private static final int SHARED_PLANS = 256;

    /** La durée de vie de la pastille d'erreur du tap (B4). */
    private static final long BADGE_LIFETIME_NANOS = 3_000_000_000L;

    /** La même en millisecondes, pour l'invalidation différée. */
    private static final long BADGE_LIFETIME_MS = 3_000L;

    /**
     * Le plafond de correspondances collectées par une recherche : le
     * document entier reste parcouru (le compte s'arrête seulement) —
     * un document piège ne remplit pas la mémoire. Le plafond vit au
     * chercheur ({@link SearchController#MATCH_LIMIT}).
     */
    private static final int SEARCH_MATCH_LIMIT = SearchController.MATCH_LIMIT;

    private final TextBuffer buffer;
    private final UndoStack undoStack;
    /** Le peintre du corps des lignes (le composant de DESSIN du
     * découpage — R1 : les glyphes du plan cuit, les chips, les
     * ligatures, le placeholder, le soulignement de composition). */
    private Painter painter;

    /** Le pinceau du texte, PARTAGÉ avec le peintre (la loupe et la
     * mesure y lisent le même objet — un seul réglage). */
    private Paint textPaint;
    private final Paint caretPaint = new Paint();
    private Paint.FontMetrics fontMetrics;
    private float charWidth;
    private float lineHeight;
    private float caretWidth;

    // --------------------------------------------------- le clignotement du curseur

    /** LE DEMI-CYCLE DU CURSEUR (la facture de CodeAssist : 530 ms).
     * La trame suivante se réclame au repos — jamais de fil
     * d'horloge (la leçon du paquetage : la trame portante anime). */
    private static final long CARET_BLINK_MS = 530L;

    /** L'instant du dernier MOUVEMENT du curseur (frappe, déplacement,
     * sélection) — le repos s'y mesure ; le curseur demeure SOLIDE
     * pendant tout mouvement (la leçon de la référence : il ne
     * s'efface qu'au repos, jamais sous la frappe). */
    private long caretActivityAtMs;

    /** Le curseur vu à la trame précédente — son changement marque
     * l'activité (le repos repart à zéro à chaque mouvement). */
    private int lastSeenCaretOffset = -1;

    /** Les bornes du CLIGNOTEMENT (réutilisées — jamais allouées à
     * la trame) : le rectangle sale du demi-cycle du curseur,
     * celui que le clignotement invalide — lui seul (la gouttière,
     * la minimap et la sélection n'y passent plus). */
    private final android.graphics.Rect caretDirtyRect =
            new android.graphics.Rect();

    /**
     * LE CURSEUR EST-IL ALLUMÉ ? Solide pendant les 530 premières ms
     * de repos (toute frappe le rend solide), alterné en demi-cycles
     * de 530 ms ensuite, éteint hors focus et sous une sélection
     * vivante (la leçon de la référence : le caret marque la position
     * de frappe — une sélection tient déjà le texte sous les yeux).
     *
     * @return vrai quand la barre se peint à cette trame
     */
    private boolean caretLit() {
        if (!isFocused() || hasSelection()) {
            return false;
        }
        long rest = android.os.SystemClock.uptimeMillis() - caretActivityAtMs;
        return rest < CARET_BLINK_MS || rest / CARET_BLINK_MS % 2 == 0;
    }

    /** Le corps du texte en pixels (le pincement y accède). */
    private float textPx;

    /** La borne basse du pincement en sp. */
    private float minTextSp = 8.0f;

    /** La borne haute du pincement en sp. */
    private float maxTextSp = 40.0f;

    /** Le pincement (la première brique du contrôleur des gestes —
     * R1 : l'écart des doigts porte le facteur, le milieu porte le
     * foyer, la ligne sous le foyer y demeure). */
    private PinchController pinch;

    private SyntaxDocument syntax;
    private LanguageSyntax language;
    private SyntaxTheme theme = EditorThemes.LIGHT;
    private int themeBackground = EditorThemes.LIGHT_BACKGROUND;

    /** Les en-têtes épinglés au sommet (le « sticky line » du défilement). */
    private final StickyLines sticky = new StickyLines();

    /** Les en-têtes épinglés se posent-ils au sommet de la vue. */
    private boolean stickyLinesShown = true;

    private int composingStart = -1;
    private int composingEnd = -1;

    /**
     * LE MONITOR DU CLAVIER FLOTTANT (la facture IME de
     * la référence) : le clavier a demandé l'ancre du curseur à
     * CHAQUE mouvement (le drapeau monitor de requestCursorUpdates) —
     * chaque rapport de sélection y porte aussi l'ancre, tant qu'il
     * écoute. Un document neuf (le restartInput) l'efface : le
     * clavier redemandera s'il veut encore écouter.
     */
    private boolean imeAnchorMonitored;

    /** La matrice de l'ancre du clavier (la vue→l'écran, réutilisée). */
    private final Matrix imeMatrix = new Matrix();

    /** La position écran de la vue (la translation de l'ancre). */
    private final int[] imeLocation = new int[2];

    /**
     * Le rapport de sélection part-il déjà en file ? La pose d'une
     * borne, la région de composition qui bouge — tout s'y déduit en
     * UN message par tournée de boucle (la pose de l'ancre PUIS celle
     * du curseur d'un geste ne paient qu'un rapport).
     */
    private boolean imeReportScheduled;

    /**
     * Le rapport au clavier : la sélection, sa région
     * candidates — et l'ancre si le monitor écoute.
     */
    private final Runnable imeReport = () -> {
        imeReportScheduled = false;
        reportImeState();
    };

    /** L'état de sélection — le curseur et l'ancre au paquet selection/. */
    private final SelectionState selection = new SelectionState();

    /** Le chercheur (le composant du découpage — R1 : la requête, les
     * correspondances, le cycle qui boucle). */
    private SearchController search;

    /** La popup d'info ancrée — état et dessin au paquet des popups. */
    private InfoPopup infoPopup;

    /** La carte de recherche — dessinée dans la vue, jamais de fenêtre flottante. */
    private SearchBar searchBar;

    /** La carte « aller à la ligne » — dessinée dans la vue. */
    private GotoBar gotoBar;

    /**
     * La carte « renommer le symbole », dessinée dans la vue, posée
     * au caret, le clavier délégué — le nom neuf s'y écrit, la
     * validation y part au porteur du renommage (la façade du serveur
     * de langage s'y branche).
     */
    private RenameCard renameBar;

    /**
     * Les plages surlignées par le serveur de langage : les
     * occurrences du symbole au curseur (le surlignage du protocole,
     * la teinte s'y distingue de la recherche).
     */
    private List<LspRange> serverHighlights = List.of();

    /**
     * Les lignes en point d'arrêt (la gouttière les pose et les
     * retire au doigt — l'hôte y lira et y branchera son
     * débogueur). Trié : le dessin et la lecture y vont en ordre.
     */
    private final TreeSet<Integer> breakpoints = new TreeSet<>();

    /**
     * Les régions repliables du serveur de langage (le protocole
     * foldingRange) : les bornes composées s'y lisent par-dessus
     * celles du lexer — la gouttière y porte leurs marqueurs.
     */
    private List<LspFoldingRange> serverFolds = List.of();

    /**
     * Les indices posés dans le texte par le serveur (le protocole
     * inlayHint) : l'étiquette se dessine au bout du contenu de la
     * ligne, l'encre secondaire — le texte n'en bouge pas.
     */
    private List<LspInlayHint> inlayHints = List.of();

    /**
     * Les jetons sémantiques du serveur (le protocole
     * semanticTokens) : la couche du protocole au-dessus de la
     * coloration locale — le jeton couvrant un span y porte sa
     * couleur (le genre à la palette), la déclaration y porte le
     * gras.
     */
    private List<LspSemanticToken> serverSemantics = List.of();

    /** Les bornes des plis composées : le lexer d'abord, le serveur par-dessus. */
    /** Le peintre des surcouches du curseur (le curseur, les poignées, l'âme ondulée). */
    private final OverlayPainter overlayPainter =
            new OverlayPainter(new OverlayHost(), caretPaint);

    /** Le peintre de la gouttière (le panneau, les marqueurs, les barres). */
    private final GutterPainter gutterPainter =
            new GutterPainter(new GutterHost());

    /** Le curseur et la fenêtre (les déplacements et les conversions). */
    private final CaretAndViewport caretViewport =
            new CaretAndViewport(new ViewportHost());

    /** Le contrôleur des plis (les bornes composées et leurs gestes). */
    private final FoldingController foldBounds =
            new FoldingController(new FoldsHost());

    /** Le doigt est-il tombé sur une carte ouverte ? — le geste entier lui revient. */
    private boolean downOnCard;

    /**
     * Le doigt a-t-il TRAÎNÉ au-delà du seuil sur la carte ? — le geste
     * n'est plus un tap : la rangée armée au DOWN ne se JOUE pas au
     * relâchement (le défaut du terrain : « quand j'appuie sur les
     * options, c'est dismiss direct » — le tir qui visait le
     * défilement jouait sa rangée, la carte se rangeait, rien ne
     * défilait), la traîne DÉFILE la liste à la place.
     */
    private boolean cardDragged;

    /** L'ordonnée de la trame d'avant (le delta du défilement à la traîne). */
    private float cardLastY;

    /** L'abscisse de l'appui sur la carte (le seuil de traîne s'y mesure). */
    private float cardDownX;

    /** L'ordonnée de l'appui sur la carte (le seuil de traîne s'y mesure). */
    private float cardDownY;

    /** Le doigt est-il tombé sur la popup d'info ? — le défilement du corps lui revient. */
    private boolean downOnInfo;

    /** Le nom du candidat dont la documentation VOLE (la garde anti-tempête). */
    private String pendingDocName;

    /** Le soft wrap vit-il (les lignes coupent à la largeur — la leçon de la référence). */
    private boolean softWrap;

    /** Le modèle du retour à la ligne doux (les rangées visuelles par ligne). */
    private final WrapModel wrapModel = new WrapModel();

    /**
     * Pose le RETOUR À LA LIGNE DOUX (la leçon de la référence : ses
     * lignes coupent à la largeur de la vue, la suite s'indente) :
     * le recalcul y suit (le plafond de colonnes naît de la largeur
     * et du pas de caractère), le scroll horizontal se range (les
     * lignes ne dépassent plus), l'hôte y trouve sa bascule.
     *
     * @param on vrai pour couper les lignes à la largeur
     */
    public void setSoftWrap(boolean on) {
        if (softWrap == on) {
            return;
        }
        softWrap = on;
        rebuildWrapModel();
        scrollX = 0.0f;
        caretViewport.clampCaret();
        caretViewport.ensureCaretVisible();
        invalidate();
    }

    /** Le soft wrap vit-il ? (le harnais le lit) */
    public boolean isSoftWrap() {
        return softWrap;
    }

    /**
     * LE CHANGEMENT DE TAILLE PRÉPARE LA GÉOMÉTRIE (le terrain du
     * retour au paysage : « quand je mets en mode paysage, l'éditeur bugue ») :
     * la rotation (et tout changement de largeur — le pli, le panneau
     * de l'hôte) y recalcule les colonnes de coupe du retour à la
     * ligne (celles de l'ANCIENNE largeur coupaient les lignes aux
     * mauvais endroits — le test tactile se décalait du texte), re-borne
     * le défilement aux murs neufs et ramène le caret à l'écran. Les
     * cartes se re-posent d'elles-mêmes (la géométrie des popups se
     * recalcule à chaque trame).
     *
     * @param width     la largeur neuve
     * @param height    la hauteur neuve
     * @param oldWidth  la largeur d'avant
     * @param oldHeight la hauteur d'avant
     */
    @Override
    protected void onSizeChanged(int width, int height, int oldWidth,
            int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width == oldWidth && height == oldHeight) {
            return;
        }
        rebuildWrapModel();
        scrollY = clampToRange(scrollY, 0.0f, maxScroll());
        scrollX = clampToRange(scrollX, 0.0f, maxScrollX());
        caretViewport.ensureCaretVisible();
        invalidate();
    }

    /**
     * Le modèle du wrap se recalcule : le plafond de colonnes naît de
     * la largeur du texte (la vue moins ses paddings), les longueurs
     * et indents se lisent au tampon PAR TRANCHES (jamais le document
     * entier d'un coup — les fenêtres du gros fichier restent bornées).
     */
    private void rebuildWrapModel() {
        if (charWidth <= 0.0f) {
            return;
        }
        if (!softWrap) {
            // LA COUPE S'ÉTEINT PROPREMENT : le modèle
            // de géométrie gardait la coupe de l'ancienne largeur —
            // les rangées y comptaient encore, les bornes mentaient
            layout.rebuildWrap(false, 0.0f);
            return;
        }
        int columns = (int) ((getWidth() - getPaddingLeft() - getPaddingRight())
                / charWidth);
        int count = buffer.getLineCount();
        int[] lengths = new int[count];
        int[] indents = new int[count];
        for (int line = 0; line < count; line++) {
            int start = buffer.getLineStart(line);
            int end = buffer.getLineEnd(line);
            lengths[line] = end - start;
            int indent = 0;
            while (start + indent < end
                    && buffer.charAt(start + indent) == ' ') {
                indent++;
            }
            indents[line] = indent;
        }
        wrapModel.rebuild(lengths, indents, columns);
        layout.rebuildWrap(softWrap, getWidth() - getPaddingLeft()
                - getPaddingRight());
    }

    /**
     * LA COUPE SUIT L'ÉDITION INCRÉMENTALEMENT (la coupe mesurée au
     * fil de la référence — la recette de sora délègue la mesure à
     * un exécuteur de fond ; la coupe de Pigma vit en colonnes
     * entières, sa mesure tient la frappe) : la fenêtre de lignes de
     * l'édition se re-mesure au tampon, la queue des longueurs se
     * décale du delta de lignes — la frappe ne paie plus le second
     * balayage du document (le rebuild complet y passait DEUX
     * passages et SIX tableaux neufs par frappe sous coupe). Le
     * document entier ne se re-balaye qu'aux bascules : l'ouverture
     * (le remplacement entier y passe SA fenêtre, qui est alors le
     * document — le prix d'une ouverture, pas d'une frappe), la
     * largeur, le corps.
     *
     * <p>La fenêtre vit APRÈS l'édition (le tampon se lit neuf) ;
     * les lignes d'avant {@code firstLine} ne changent pas, la queue
     * (au-delà de l'ancienne fenêtre) ne change que d'INDICE — les
     * tableaux partagés des deux modèles s'y chirurgient en place,
     * la capacité y pousse à l'amorti.</p>
     *
     * @param start          l'offset de début de l'édition
     * @param insertedLength le compte d'unités insérées
     */
    private void wrapEdited(int start, int insertedLength) {
        if (charWidth <= 0.0f) {
            return;
        }
        int bound = buffer.length();
        int firstLine = buffer.lineOfOffset(Math.min(start, bound));
        int lastLine = buffer.lineOfOffset(
                Math.min(start + insertedLength, bound));
        int windowLines = lastLine - firstLine + 1;
        if (windowLines > editWindowLengths.length) {
            int capacity = Math.max(windowLines, editWindowLengths.length * 2);
            editWindowLengths = new int[capacity];
            editWindowIndents = new int[capacity];
        }
        for (int line = firstLine, at = 0; at < windowLines; line++, at++) {
            int lineStart = buffer.getLineStart(line);
            int lineEnd = buffer.getLineEnd(line);
            editWindowLengths[at] = lineEnd - lineStart;
            int indent = 0;
            while (lineStart + indent < lineEnd
                    && buffer.charAt(lineStart + indent) == ' ') {
                indent++;
            }
            editWindowIndents[at] = indent;
        }
        int oldCount = wrapModel.lineCount();
        int newCount = buffer.getLineCount();
        int destroyed = windowLines - (newCount - oldCount);
        wrapModel.updateForEdit(editWindowLengths, editWindowIndents,
                firstLine, windowLines, destroyed);
        layout.updateForEdit(editWindowLengths, editWindowIndents,
                firstLine, windowLines, destroyed);
    }

    /** La fenêtre de mesure d'une édition (les longueurs — réutilisée,
     * la capacité pousse à l'amorti, jamais allouée par frappe). */
    private int[] editWindowLengths = new int[16];

    /** La fenêtre de mesure d'une édition (les indents). */
    private int[] editWindowIndents = new int[16];

    /**
     * L'ÉTAT DU TOUCHER (le composant du découpage — R1, la suite du
     * pincement) : QUI possède le contact. L'appui naît puis GRANDIT —
     * tap, balayage, appui long, poignée de sélection, traîné-déposé,
     * carte du document tenue. La MÉMOIRE y vit (l'horodatage de
     * l'appui, celui du dernier tap, le point de départ, la borne
     * traînée, le point de dépôt, le doigt vivant — la loupe et
     * l'aperçu flottant le suivent), la GÉOMÉTRIE demeure à la vue
     * (où tombe un doigt : quel offset, quelle ligne, quel marqueur)
     * — le contrôleur y tient les verdicts : l'appui a-t-il durée,
     * le tap en suit-il un autre, le doigt a-t-il franchi le seuil,
     * le lâcher vaut-il un tap plat.
     */
    private final TouchController touch = new TouchController();

    private float scrollY;

    /**
     * Le décalage horizontal du texte (le pincement l'agrandit, la
     * ligne longue s'y révèle — le traîné de sélection y défile
     * aussi). Positif quand le texte défile à gauche.
     */
    private float scrollX;

    /** L'identité du document courant côté hôte (A3) : un objet OPAQUE
     * que l'hôte pose (un URI, une clé de base) — la vue ne
     * l'interprète jamais, l'état de document le transporte et le
     * rend au retour d'onglet. */
    private Object hostDocument;

    /** L'écouteur du CHANGEMENT de document (A4) : la façade du
     * serveur de langage y apprend que le document qu'elle sert a
     * changé SOUS elle (l'hôte a ouvert un autre document sans passer
     * par elle) — ses réponses en vol se périment, personne n'en
     * ouvrira de carte dans le document neuf. */
    private Runnable documentChangeListener;

    /** Le balayeur aux bords (le composant du découpage — R1 : le
     * traîné tenu au bord y fait glisser la vue, échéance après
     * échéance). */
    private ScrollController edgeScroller;

    /** Le rendu de la ligne sous la loupe (1×, hors trame) — blitté par trame. */
    private android.graphics.Bitmap loupeLine;

    /** La ligne du rendu de loupe en cache (-1 : aucun). */
    private int loupeLineIndex = -1;

    /** La révision du rendu de loupe en cache (-1 : aucune). */
    private int loupeLineRevision = -1;

    /** Le fil de fond du remplissage (clichés révision-vérifiés). */
    private BackgroundFill backgroundFill;

    /** L2 : la structure d'appariement par-dessus les jetons du moteur. */
    private StructureDocument structure;

    /** L3 : l'annotateur sémantique, fusionné à la cuisson des plans. */
    private SemanticDocument semantic;

    /** L'index de symboles (complétion de base), rafraîchi au ralenti. */
    private SymbolIndex symbolIndex;

    /** Les diagnostics d'appariement, rafraîchis au ralenti. */
    private DiagnosticsDocument diagnostics;

    /** Révision de l'index et des diagnostics courants. */
    private int analysisRevision = -1;

    /** Horodatage du dernier rafraîchissement d'analyse (le ralenti). */
    private long lastAnalysisNanos;

    /** L'écouteur de la passe d'analyse close (null : aucun). */
    private Runnable analysisListener;

    // LE TEXTE FANTÔME (B4 — la complétion en ligne)

    /** LA MACHINE DU FANTÔME : les phases pures (l'attente, le vol,
     * l'affichage — l'horloge s'y injecte, le harnais JVM l'éprouve). */
    private final GhostTextState ghost = new GhostTextState();

    /** Le texte du fantôme affiché (le harnais le lit). */
    private String ghostText = "";

    /** Le fantôme vit-il à l'œil de l'hôte ? (désactivé par défaut —
     * l'hôte l'arme quand son moteur déclare la tâche). */
    private boolean ghostEnabled;

    /** L'écouteur des suggestions du fantôme (l'assistant y branche
     * son moteur — null : personne n'écoute, le fantôme ne naît
     * pas). */
    private GhostListener ghostListener;

    /** La révision d'ancrage du fantôme (un texte qui bouge le masque). */
    private int ghostRevision = -1;

    /** La position d'ancrage du fantôme (un curseur qui bouge le masque). */
    private int ghostOffset = -1;

    /** La pose d'un mot du fantôme vit (sa propre frappe ne
     * re-déclenche pas l'attente). */
    private boolean ghostApplying;

    /** Le geste du fantôme se joue UNE fois par contact. */
    private boolean ghostGesturePlayed;

    /** L'encre du fantôme (la proposition s'y lit, effacée — l'indication du style). */
    private final Paint ghostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** L'échéance de l'attente du fantôme (la temporisation de la frappe
     * la porte — la trame ne paie rien tant qu'elle ne court pas). */
    private final Runnable ghostTimeout = this::ghostTimeoutFired;

    /** Les bâtisseurs de la passe d'analyse en cours (par tranches postées). */
    private SymbolIndex.Builder indexBuilder;

    private DiagnosticsDocument.Builder diagnosticsBuilder;

    /** La ligne où la passe en cours reprend. */
    private int analysisPendingLine;

    /** Révision qui a lancé la passe en cours (une édition l'abandonne). */
    private int analysisBuildRevision;

    /** Horodatage du dernier DÉMARRAGE de passe (le ralenti tient même à froid). */
    private long lastAnalysisStartNanos = -Long.MAX_VALUE / 2;

    /** La passe est suspendue : les documents ne sont pas ceux du texte courant. */
    private boolean analysisSuspended;

    /** La taille d'une tranche d'analyse (lignes avalées par post). */
    private static final int ANALYSIS_SLICE_LINES = 256;

    /** La carte de complétion au caret — état et dessin au paquet des popups. */
    private CompletionCard completionCard;

    /** La carte de signature au caret — l'aide aux paramètres d'un appel. */
    private SignatureCard signatureCard;

    /**
     * LE GONFLEMENT DE LA CARTE DE SIGNATURE (le long-appui — le peek de
     * la référence) : la signature ENTIÈRE + la documentation se lisent
     * sans abréviation ; le relâchement le garde, le tap suivant le
     * replie, la traîne le retire.
     */
    private final Runnable signaturePeek = () -> {
        if (signatureCard != null && signatureCard.isShown()) {
            signatureCard.setPeek(true, true);
            invalidate();
        }
    };

    /** La barre de sélection — les actions de la sélection en pastilles. */
    private SelectionBar selectionBar;

    /** La carte de débordement de la barre — les étages d'actions repliées. */
    private OverflowCard overflowCard;

    /** L'historique local — chaque écriture y laisse sa trace. */
    private LocalHistory localHistory;

    /** La carte de l'historique local — l'histoire d'une plage de lignes. */
    private HistoryCard historyCard;

    /** La carte de retour d'un changement (les anciennes lignes, la
     * restauration en une unité d'annulation). */
    private RevertCard revertCard;

    /** La carte des usages — les références d'un symbole. */
    private UsageCard usageCard;

    /** La carte du sélecteur de couleur — le littéral #RRGGBB au caret. */
    private ColorPickerCard colorPickerCard;

    /** La carte de diagnostic — les erreurs et avertissements d'une ligne. */
    private DiagnosticCard diagnosticCard;

    /**
     * La pastille d'erreur du tap (B4) : le doigt masque le texte
     * visé — un tap sur un mot diagnostiqué y pose l'AMPOULE
     * AU-DESSUS du mot (le retour du terrain à la leçon de la
     * référence : la gouttière porte déjà LE marqueur du diagnostic,
     * la pastille n'y parle plus de la ligne, elle parle du mot), le
     * tap sur l'ampoule ouvre la carte. Elle vit trois secondes et
     * meurt au geste qui la déplace.
     */
    private long diagnosticBadgeUntilNanos;
    private int diagnosticBadgeLine = -1;
    /** La colonne du MOT diagnostiqué (le diagnostic y survit à la
     * re-construction — la pastille s'y centre). */
    private int diagnosticBadgeColumn;

    /** L'encre de l'ampoule de la pastille (au trait, à l'accent —
     * LA MÊME que l'étage des correctifs de la carte : le tap y
     * cherche la correction, l'ampoule y suit). */
    private final Paint badgeBulbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le pop de naissance de la pastille (le ressort de la référence :
     * l'échelle part de la moitié, ancrée à la ligne — elle monte vers
     * le mot, l'opacité suit). */
    private final BadgePop badgePop = new BadgePop();

    /** La carte d'actions rapides — l'ampoule de la gouttière. */
    private QuickActionCard quickActionCard;

    /**
     * La carte du CHOIX DE CIBLES (le choix de cibles — l'aller-à à plusieurs
     * résultats) : paresseuse — le serveur de langage l'ouvre.
     */
    private TargetCard targetCard;

    /** La carte de la LISTE DES PROBLÈMES (la liste des problèmes) — paresseuse. */
    private ProblemsCard problemsCard;

    /**
     * La carte de l'HISTORIQUE DU PRESSE-PAPIERS (l'historique du presse-papiers) et sa
     * mémoire — paresseuse.
     */
    private ClipboardCard clipboardCard;

    /** La mémoire des copies (l'historique du presse-papiers — plafonnée, dédupliquée). */
    private final ClipboardHistory clipboardHistory = new ClipboardHistory();

    /**
     * La carte de la STRUCTURE DU FICHIER (la structure du fichier — la table des
     * matières, le filtre à la frappe) : paresseuse — le serveur de
     * langage l'ouvre.
     */
    private StructureCard structureCard;

    /**
     * LA BULLE DE LA SUGGESTION D'IMPORT (la suggestion d'import — le
     * mot non résolu que le serveur sait importer) : paresseuse —
     * les correctifs du serveur l'ouvrent.
     */
    private ImportBubbleCard importBubbleCard;

    /**
     * LA CARTE DE LA DÉFINITION EN APERÇU (la définition en aperçu —
     * lire la déclaration sans quitter la position) : paresseuse —
     * la façade du serveur l'ouvre.
     */
    private PreviewCard previewCard;

    /**
     * LA CARTE DE L'ALLER AU SYMBOLE / FICHIER (l'aller au symbole —
     * le filtre à la frappe, les deux sources) : paresseuse — la
     * façade du serveur et l'index de l'hôte la nourrissent.
     */
    private GotoCard gotoCard;

    /**
     * LA CARTE DES FICHIERS RÉCENTS (les fichiers récents — revenir à
     * un document ou un emplacement d'avant) et sa mémoire :
     * paresseuse — l'hôte y pose ses documents, la façade y suit les
     * navigations.
     */
    private RecentCard recentCard;

    /** LA MÉMOIRE DES RÉCENTS (fichiers et emplacements — plafonnée, dédupliquée). */
    private final RecentFiles recentFiles = new RecentFiles();

    /**
     * LA CARTE DE L'APERÇU DU RENOMMAGE (l'aperçu du renommage — les
     * occurrences, les cases, l'application) : paresseuse — la
     * façade du serveur l'ouvre.
     */
    private RenamePreviewCard renamePreviewCard;

    /**
     * LA BARRE D'INSTRUCTION DE L'ASSISTANT (B3 — « Modifier avec
     * l'IA… ») : paresseuse — l'assistant l'ouvre à la pastille de
     * la sélection (l'instruction s'y écrit, le clavier délégué).
     */
    private AiEditBar aiEditBar;

    /**
     * LA CARTE DE L'APERÇU DE LA MODIFICATION DE L'ASSISTANT (B3 — la
     * réponse qui ÉCRIT se PROPOSE, jamais ne se pose d'elle-même) :
     * paresseuse — l'assistant l'ouvre (Accepter / Rejeter /
     * Réessayer).
     */
    private AiDiffCard aiDiffCard;

    /**
     * LA CARTE DE L'ENTOUREMENT (l'entourer de — les patrons sur la
     * sélection) : paresseuse.
     */
    private SurroundCard surroundCard;

    /**
     * LA CARTE DES EXTRAITS (les extraits — les squelettes au caret)
     * et son registre : paresseuse — l'hôte y pose ses squelettes.
     */
    private SnippetCard snippetCard;

    /** LE REGISTRE DES EXTRAITS (les squelettes de l'hôte — part vide). */
    private final SnippetRegistry snippetRegistry = new SnippetRegistry();

    /**
     * LE FOURNISSEUR DE L'ALLER AU SYMBOLE (l'aller au symbole — la
     * façade du serveur y rend ses rangées, l'hôte y rend ses
     * fichiers) : null tant que personne n'y vit (le débordement n'y
     * propose rien).
     */
    private java.util.function.Supplier<List<GotoCard.GotoRow>> gotoProvider;

    /**
     * LE GESTIONNAIRE DES POPUPS (D-P4 du rapport : 23 fermetures
     * manuelles, l'exclusion mutuelle codée à la main, le popup
     * fantôme d'une carte oubliée d'une liste de fermeture). Toute
     * popup de la vue s'y inscrit avec son rôle — l'ouverture
     * EXCLUSIVE (une carte flottante à la fois), le changement de
     * contexte qui range TOUT, l'annonce des ouvertures (la source
     * unique de l'accessibilité).
     */
    private final PopupHost popups = new PopupHost();

    /** Le style des popups posé par l'hôte (fond translucide, tailles, forme). */
    private PopupStyle popupStyle = PopupStyle.defaults();

    /**
     * LES CHAÎNES DES POPUPS posées par l'hôte (les libellés et les
     * compteurs — la source unique localisée ; les défauts portent le
     * français courant, l'hôte n'y change que ce qu'il veut).
     */
    private PopupStrings popupStrings = PopupStrings.defaults();

    /**
     * LE REGISTRE DES ACTIONS D'ÉDITION (R-A du rapport des popups) :
     * la carte d'actions rapides et l'étage « Édition » du
     * débordement servaient les MÊMES cinq actions, chacune SA liste —
     * la dérive y était garantie (une action ajoutée à l'une manquait
     * à l'autre). La définition vit ICI, UNE SEULE FOIS (le libellé,
     * la course, la disponibilité — le commentaire exige un langage
     * qui commente, la casse une sélection vivante) ; les DEUX cartes
     * y mènent leurs rangées.
     */
    /** La vie du document (la sauvegarde et la restauration d'état). */
    private final DocumentSession documentSession =
            new DocumentSession(new SessionHost());

    /** Les commandes d'édition (le commentaire, l'entourage, les insertions). */
    private final EditCommands editCommands =
            new EditCommands(new EditHost());

    private final ActionRegistry editActions = new ActionRegistry()
            .add("Commenter / décommenter", QuickActionCard.Glyph.COMMENT,
                    this::toggleLineComment,
                    () -> !editCommands.lineCommentPrefix().isEmpty())
            .add("En majuscules", QuickActionCard.Glyph.UPPERCASE,
                    this::uppercaseSelection, this::hasSelection)
            .add("En minuscules", QuickActionCard.Glyph.LOWERCASE,
                    this::lowercaseSelection, this::hasSelection)
            .add("Dupliquer la ligne", QuickActionCard.Glyph.DUPLICATE,
                    this::duplicateLine, () -> true)
            .add("Supprimer la ligne", QuickActionCard.Glyph.TRASH,
                    this::deleteLines, () -> true);

    /** Le fournisseur de diagnostics de l'hôte (le LSP y monte ses erreurs). */
    private DiagnosticProvider diagnosticProvider;

    /** Le fournisseur d'actions rapides de l'hôte (l'ampoule les porte). */
    private QuickActionProvider quickActionProvider;

    /** Le fournisseur d'actions rapides du serveur de langage (la façade y pose les fonctions du protocole). */
    private QuickActionProvider serverQuickActionProvider;

    /** Le fournisseur de l'assistant de l'hôte (la façade de l'IA y
     * pose ses entrées — l'ampoule et l'étage des correctifs les
     * portent APRÈS celles du serveur). */
    private AssistantProvider assistantProvider;

    /** L'action d'annulation de la popup d'info armée (le vol de
     * l'assistant s'y coupe au doigt — le tap sur le bouton
     * ANNULER de la carte d'attente l'exécute). */
    private Runnable infoCancelAction;

    /** Les actions rapides vivantes de la ligne du curseur (l'ampoule en vit). */
    private List<QuickActionCard.Entry> quickActions = List.of();

    /** La ligne des actions rapides courantes (-1 : jamais calculées). */
    private int quickActionsLine = -1;

    /** La révision des actions rapides courantes. */
    private int quickActionsRevision = -1;

    /** Le caret des actions rapides courantes. */
    private int quickActionsCaret = -1;

    /** Les actions de l'hôte sur la barre de sélection (posées par l'app). */
    private final List<SelectionBar.HostAction> hostSelectionActions =
            new ArrayList<>();

    /**
     * L'étiquette du geste en cours (l'historique local la porte sur sa
     * trace : collage, complétion, remplacement… null : le geste par
     * défaut se calcule de la transaction).
     */
    private String pendingEditLabel;

    /** La trame de la dernière sonde du presse-papiers (la sonde s'amortit). */
    private long clipboardProbeFrame = -1;

    /** Le presse-papiers portait-il du texte à la dernière sonde ? */
    private boolean clipboardHasText;

    /**
     * Le plafond des copies au presse-papiers, en caractères : la
     * transaction de la plateforme plafonne à un méga-octet — au-delà,
     * le système tue l'appelant. La copie tronque au plafond.
     */
    private static final int MAX_CLIPBOARD_CHARS = 200_000;

    /** La pause de frappe qui arme le recalcul des barres de changement (ms). */
    private static final long CHANGE_DEBOUNCE_MILLIS = 250L;

    /** Le plafond de pas du diff de lignes (au-delà : l'intervalle entier se dit remplacé). */
    private static final int CHANGE_MAX_EDITS = LineDiffer.DEFAULT_MAX_EDITS;

    /** La porte du hors normes : au-delà, les barres de changement se coupent (caractères). */
    private static final int CHANGE_MAX_CHARS = 2_500_000;

    /** La porte du hors normes : au-delà, les barres de changement se coupent (lignes). */
    private static final int CHANGE_MAX_LINES = 50_000;

    /** La gouttière — les numéros de ligne, au paquet du même nom. */
    private Gutter gutter;

    /**
     * La géométrie délimitée des colonnes de la gouttière : la
     * source unique des bornes — le padding de la vue, la colonne de
     * chaque dessin, la zone de chaque geste.
     */
    private GutterColumns columns;

    /** Le registre des styles et des chaînes des popups. */
    private final PopupCoordinator popupRegistry =
            new PopupCoordinator();

    /** Le contrôleur des diagnostics (la fusion des avis et des actions). */
    private final DiagnosticController diagnosticController =
            new DiagnosticController(new DiagnosticsHost());

    /** Le contrôleur des suggestions (la fusion des candidats). */
    private final SuggestionController suggestionController =
            new SuggestionController(new SuggestionsHost());

    /** Le texte de RÉFÉRENCE des barres de changement (null : aucune barre). */
    private String changeBase;

    /** Les étirements changés contre la référence, peints à l'interstice. */
    private volatile List<LineChange> changeStretches = List.of();

    /** LE BLAME D'UNE LIGNE DE LA RÉFÉRENCE : l'hôte le lit à son
     * dépôt (l'auteur, l'âge, le récit du geste) — la vue le pose
     * à la fin de la ligne du caret, au REPOS du curseur. */
    public interface BlameProvider {

        /**
         * Le texte du blame d'une ligne de la référence.
         *
         * @param line l'indice de la ligne dans le texte de référence
         * @return le texte (null : aucun blame à cette ligne)
         */
        String blameOf(int line);
    }

    /** Le fournisseur de blames de l'hôte (null : aucun blame en ligne). */
    private BlameProvider blameProvider;

    /** La ligne du caret suivie par le repos du blame (le repos seul le montre). */
    private int blameTrackedLine = -1;

    /** La ligne où le caret REPOSE — le seul endroit où le blame se lit. */
    private int blameShownLine = -1;

    /** Le repos du caret (450 ms) : le blame y paraît, la marche du code ne le fait pas clignoter. */
    private final Runnable blameRest = () -> {
        if (blameProvider != null && changeBase != null
                && blameTrackedLine == caretLine() && !hasSelection()) {
            blameShownLine = blameTrackedLine;
            invalidate();
        }
    };

    /** L'encre du blame en ligne (discrète, à la fin de la ligne). */
    private final Paint blamePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le fond du bandeau épinglé (opaque : le texte défile dessous). */
    private final Paint stickyPaint = new Paint();

    /** Le filet du bas du bandeau épinglé. */
    private final Paint stickyBorderPaint = new Paint();

    /** Le recalcul différé des étirements (la pause de frappe l'arme). */
    private final Runnable changeRecompute = this::recomputeChangeStretches;

    /** LE FIL DU DIFF des étirements : le diff de la pause de frappe
     * y court (mesuré : 5-25 ms sur 50 000 lignes — un à deux
     * cadres de retard au fil de la trame) ; la publication ne rend
     * que si la révision du tampon n'a pas bougé (la frappe suivante
     * l'invalide, la porte suivante la remplace). */
    private final java.util.concurrent.ExecutorService changeDiffExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor(
                    runnable -> {
                        Thread thread = new Thread(runnable, "change-diff");
                        thread.setDaemon(true);
                        return thread;
                    });

    /** La minimap — la carte du document au bord droit, ses pastilles d'annulation en tête. */
    private Minimap minimap;

    /** La minimap vit-elle à l'écran (l'hôte la pose quand son écran
     * la veut — elle ne vit plus par défaut : le retour du terrain
     * la trouvait envahissante, l'hôte seul la demande). */
    private boolean minimapEnabled = false;

    /** Les graduations de la réglette (la structure lue aux bornes de plis). */
    private List<Minimap.Tick> scrubberTicks = List.of();

    /** La révision du tampon à laquelle les graduations se sont lues. */
    private int scrubberTicksRevision = -1;

    /** Le doigt tient-il le pouce de la réglette ? */
    private boolean scrubDragging;

    /** Le haut du pouce tenu (px, dans le rail). */
    private float scrubThumbTop;

    /** L'ordonnée du doigt au dernier cran du glissé. */
    private float scrubLastY;

    /** Le dernier défilement vu par la réglette (l'apparition s'y lit). */
    private float scrubLastScroll = Float.MIN_VALUE;

    /** Les colonnes d'un niveau de tabulation (le taquet de l'hôte —
     * les guides de L2 s'y alignent, le formatage du serveur y règle
     * ses tabulations). La constante vit au berceau, le réglage
     * n'y touche jamais. */
    private int tabColumns = DEFAULT_TAB_COLUMNS;

    /** Les numéros de ligne se dessinent-ils dans la gouttière (le
     * réglage de l'hôte — les marqueurs et les plis y restent : la
     * gouttière garde ses colonnes vivantes, seule la NUMÉROTATION
     * se retire). */
    private boolean lineNumbersEnabled = true;

    /** Le pont d'accessibilité (le service qui parle y lit la vue — D5). */
    private final jo.pigma.editor.accessibility.EditorAccessibility accessibility =
            jo.pigma.editor.accessibility.EditorAccessibility.of(this);

    /** LE FOURNISSEUR DES RANGÉES VIRTUELLES (D-P9 — la carte vivante y lit). */
    private final jo.pigma.editor.accessibility.PopupAccessibility popupNodes =
            jo.pigma.editor.accessibility.PopupAccessibility.of(this);

    /** La borne de début du mot courant (l'insertion remplace le préfixe). */
    private int suggestionWordStart = -1;

    /**
     * La complétion et la signature ne naissent que d'une VRAIE
     * saisie (T1 du rapport) : le drapeau s'arme au commit du
     * clavier (la composition, la suppression aussi — le préfixe y
     * vit) et se DÉSANIME partout ailleurs (tap, déplacement,
     * changement de document, restauration d'état). Sans lui, la
     * carte renaissait à chaque trame du seul fait que le curseur
     * revenait au bout d'un mot — le changement d'onglet au curseur
     * restauré rouvrait la carte et interrogeait le serveur.
     */
    private boolean suggestionsArmed;

    /**
     * L'ORIGINE de la carte de complétion (§9 du rapport) : la
     * FRAPPE (TYPED — la carte vit tant que le caret demeure dans
     * le mot), le TOUCHER (TAP — la carte vit quelques secondes, le
     * temps de lire), la DEMANDE (MANUAL — la carte vit jusqu'au
     * choix). L'origine porte la durée d'inactivité qui range la
     * carte.
     */
    private int completionOrigin = COMPLETION_ORIGIN_TYPED;

    /** L'origine « la frappe » (la carte vit huit secondes d'inactivité). */
    private static final int COMPLETION_ORIGIN_TYPED = 0;

    /** L'origine « le toucher » (la carte vit trois et demie secondes). */
    private static final int COMPLETION_ORIGIN_TAP = 1;

    /** L'origine « la demande » (la carte vit quinze secondes). */
    private static final int COMPLETION_ORIGIN_MANUAL = 2;

    /**
     * La durée d'inactivité de l'origine courante (ms) : le STYLE
     * la porte (C3 du prompt — l'hôte peut la régler au bâtisseur),
     * le toucher vit court (le temps de lire), la frappe vit moyen,
     * la demande vit long.
     */
    private long completionIdleMs() {
        if (completionOrigin == COMPLETION_ORIGIN_TAP) {
            return popupStyle.completionTapIdleMs();
        }
        if (completionOrigin == COMPLETION_ORIGIN_MANUAL) {
            return popupStyle.completionManualIdleMs();
        }
        return popupStyle.completionIdleMs();
    }

    /** La dernière activité de la carte (ms, horloge de disponibilité). */
    private long completionLastActivity;

    /** La fermeture par inactivité (déposée puis retirée à chaque activité). */
    private final Runnable completionIdleClose = this::closeCompletionIfIdle;

    /** Vrai : le tap dans un mot y ouvre la complétion (§9, activé). */
    private boolean tapCompletionEnabled = true;

    /** La paire d'appariement du curseur (L2), null si rien n'adjace. */
    private StructureDocument.BracketPair bracketPair;

    /** La portée du curseur (L2), null au niveau racine. */
    private StructureDocument.BlockRange scopeRange;

    private int pairCaret = -1;

    private int pairRevision = -1;

    /** Les plis — l'état et ses caches au paquet folding/. */
    private final FoldModel folds = new FoldModel();
    /**
     * La géométrie texte EXTRAITE de la vue (le découpage) : la
     * correspondance offset ↔ pixel, les plis, la coupe et les bornes
     * de défilement y vivent, testés en JVM — la vue ne garde que le
     * câblage et les pinceaux. Né au CONSTRUCTEUR (le tampon et les
     * plis y sont prêts).
     */
    private final LayoutModel layout;

    /** Le rendu de la sélection — pinceau et dessin au paquet selection/. */
    private final SelectionRenderer selectionRenderer = new SelectionRenderer();

    /** Le texte vu du paquet selection (contrat interne, hors API). */
    private final SelectionRenderer.Lines selectionLines =
            new SelectionRenderer.Lines() {
                @Override
                public int lineStart(int line) {
                    return buffer.getLineStart(line);
                }

                @Override
                public int lineEnd(int line) {
                    return buffer.getLineEnd(line);
                }

                @Override
                public boolean isHidden(int line) {
                    return folds.isHidden(line);
                }

                @Override
                public int visibleIndexOf(int line) {
                    return EditorView.this.visibleIndexOf(line);
                }
            };

    /** Le pont du clavier (contrat interne du paquet input, hors API). */
    private EditorContract inputContract;

    /** Nombre de lignes au dernier avis du tampon (décale les plis à l'édition). */
    private int trackedLineCount;

    /** Le surlignage des deux bouts d'une paire (le trait du signe). */
    private final Paint bracketPaint = new Paint();

    /** Le fil de la paire d'accolades (la jambe et son coude). */
    private final Paint pairLinkPaint = new Paint();

    /** Les guides d'indentation de L2 (un par niveau de profondeur). */
    private final Paint guidePaint = new Paint();

    /** La bande de fond de la portée du curseur. */
    private final Paint scopePaint = new Paint();


    /** Le corps d'une poignée de sélection (le cercle sous la borne). */
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le cœur blanc d'une poignée (le point de visibilité). */
    private final Paint handleCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le cadre arrondi de la loupe de précision. */
    private final Paint loupeBorder = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** La teinte des correspondances de recherche. */
    private final Paint searchPaint = new Paint();

    /** La teinte de la correspondance courante (plus dense). */
    private final Paint searchCurrentPaint = new Paint();

    /**
     * La teinte des occurrences du serveur de langage (le surlignage
     * du protocole — bleu, la teinte de la recherche est ambre : les
     * deux se lisent d'un coup d'œil).
     */
    private final Paint serverHighlightPaint = new Paint();

    /**
     * L'encre des indices du serveur (l'étiquette au bout de la ligne
     * — le texte n'en bouge pas, l'encre secondaire la dessine).
     */
    private final Paint inlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Le souligné des diagnostics d'appariement. */
    private final Paint diagnosticPaint = new Paint();

    /**
     * Les âmes ondulées des diagnostics (§3.3 du rapport) : le
     * pinceau du trait sinueux — une demi-période par glyphe, la
     * corde vit sous la ligne de base.
     */
    private final Paint squigglePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Les diagnostics du SERVEUR de langage (§3.3 du rapport) : les
     * plages du protocole converties au tampon — le dessin ondulé s'y
     * nourrit (l'erreur en rouge, l'avertissement en ambre,
     * l'information en discret), la carte au toucher y lit ses
     * lignes. Vide par défaut : rien ne se peint sans serveur.
     */
    private volatile List<jo.pigma.lsp.LspDiagnostic> serverDiagnostics
            = List.of();

    private final RenderCache<LinePlan> renderCache = new RenderCache<>(SHARED_PLANS);

    /** Durée de la dernière trame (budget par image, diagnostic). */
    private long lastFrameNanos;

    /** Part moteur de la dernière trame : le temps passé dans lineTokens. */
    private long lastFrameEngineNanos;

    /** Pire trame depuis le dernier scénario (l'odomètre du budget). */
    private long worstFrameNanos;

    /** Part moteur de la pire trame (l'odomètre nomme le coupable). */
    private long worstFrameEngineNanos;

    /**
     * Mémoire rendue pendant la pire trame (octets, positif si un
     * ramasse-miettes y a couru) : la pause du collecteur se lit dans
     * la trame qu'elle a allongée.
     */
    private long worstFrameMemoryDelta;

    /**
     * L'ancre de mémoire libre : relue à une trame sur
     * {@link #MEMORY_ANCHOR_INTERVAL} (la trame ordinaire ne paie
     * plus la lecture, la pire s'y compare).
     */
    private long memoryAnchor;

    /** L'intervalle d'échantillonnage de l'ancre mémoire (puissance de deux). */
    private static final int MEMORY_ANCHOR_INTERVAL = 32;

    private long frameCount;

    // ── LA GLISSADE DU DOIGT (la recette de la
    // référence : OverScroller + computeScroll rebouclé au vsync) ──

    /** Le pistage de la vitesse du doigt (la vélocité du dernier
     * geste — nul hors contact). */
    private android.view.VelocityTracker velocity;

    /** La glissade d'inertie (le fling) — née au relâcher d'un
     * balayage assez rapide, morte au contact neuf. */
    private final android.widget.OverScroller glide =
            new android.widget.OverScroller(getContext());

    /** La glissade vit-elle ? */
    private boolean gliding;

    // ── LA FENÊTRE DE LIGNE CACHÉE : les passes
    // « chips de couleur » et « ligatures » relisaient la ligne au
    // tampon à CHAQUE trame (buffer.getText COPIE — ~60 String par
    // trame sur un document visible) : la fenêtre vit CACHÉE PAR
    // RÉVISION — une copie par ligne par révision du texte, plus
    // jamais par trame.
    private CharSequence[] windowTexts = new CharSequence[0];
    private int windowTextRevision = -1;

    /**
     * La fenêtre d'une ligne (ses 512 premières colonnes), cachée
     * par révision : chips et ligatures y lisent le MÊME texte —
     * une copie par ligne et par révision (la leçon de la
     * référence : zéro allocation au chemin chaud du dessin).
     */
    private CharSequence lineWindow(int line) {
        int revision = buffer.getRevision();
        int count = buffer.getLineCount();
        if (windowTextRevision != revision || windowTexts.length < count) {
            windowTexts = new CharSequence[count];
            windowTextRevision = revision;
        }
        CharSequence cached = windowTexts[line];
        if (cached == null) {
            int start = buffer.getLineStart(line);
            int length = Math.min(buffer.getLineEnd(line) - start, 512);
            cached = buffer.getText(start, start + length);
            windowTexts[line] = cached;
        }
        return cached;
    }

    /** Les lignes SERVIES par un jeton du serveur :
     * l'étiquette de fusion la lisait en balayant TOUS les jetons
     * pour CHAQUE ligne visible de CHAQUE trame — le drapeau vit
     * posé une fois par réponse du serveur, lu en O(1) par ligne. */
    private final java.util.BitSet servedLines = new java.util.BitSet();

    /**
     * LE MOUVEMENT DU CURSEUR EST UN ÉVÉNEMENT (la migration événementielle — P0-4 :
     * la complétion ne vit plus dans la trame de dessin) — mais un
     * geste vit PLUSIEURS poses : la sélection d'un mot y pose le
     * curseur PUIS l'ancre PUIS le curseur encore (des états
     * INTERMÉDIAIRES que la trame d'avant ne voyait jamais — elle ne
     * lisait que l'état final). Le re-filtrage part donc APRÈS LE
     * GESTE (un post : le fil de la vue le porte quand la main
     * revient) — l'état final seul y parle, les armements EXPPLICITES
     * (la saisie, le tap, la réponse du serveur) restent directs.
     */
    private final SelectionState.Listener selectionSuggestListener =
            (caret, anchor) -> post(() -> updateSuggestions(false));

    /**
     * L'écouteur du rapport au clavier : la borne qui
     * bouge se dit — sélection, région candidates, ancre au monitor.
     */
    private final SelectionState.Listener imeReportListener =
            (caret, anchor) -> scheduleImeReport();

    private final TextListener modelListener = new TextListener() {
        @Override
        public void textChanged(TextBuffer changed, int start, int removedLength,
                                int insertedLength, int revision) {
            // LA GÉOMÉTRIE MEURT À L'ÉDITION : les
            // bornes mémoïsées et le préfixe des rangées repartent
            // nus — le défilement suivant ne lira plus des bornes
            // d'un texte qui n'existe plus
            layout.invalidateGeometry();
            editCommands.shiftSelection(start, removedLength, insertedLength);
            // LA COMPOSITION SUIT L'ÉDITION (la
            // facture IME de la référence — le miroir de son
            // ComposingText.shiftOnInsert/shiftOnDelete) : la région
            // du clavier se DÉCALE aux éditions externes (le correctif
            // LSP, le fantôme, le remplacement) — l'IME ne remplace
            // plus une plage périmée
            shiftComposing(start, removedLength, insertedLength);
            caretViewport.clampCaret();
            shiftFolds(start);
            caretViewport.ensureCaretVisible();
            // une édition déplace tout ce qui suit : les positions des
            // correspondances seraient des mensonges — la recherche se
            // range (la feuille la relance), la popup d'info aussi
            if (search != null) {
                search.forget();
            }
            // LE WRAP SUIT L'ÉDITION INCRÉMENTALEMENT (la coupe
            // mesurée au fil de la référence) : la fenêtre de lignes
            // de l'édition se re-mesure, la queue des longueurs se
            // décale du delta de lignes — la frappe ne paie plus le
            // document (le second balayage du rebuild et ses tableaux
            // neufs y mouraient : six tableaux et deux passages
            // complets PAR FRAPPE sous coupe)
            if (softWrap) {
                wrapEdited(start, insertedLength);
            }
            dismissInfoPopup();
            // LA PASTILLE DU DIAGNOSTIC (A1) : l'édition déplace les
            // lignes et les colonnes — son ancre ne désigne plus son
            // mot, la pastille d'un texte qui bouge meurt (le
            // diagnostic repartira de l'analyse neuve)
            dismissDiagnosticBadge();
            // LE TEXTE FANTÔME (B4) : la frappe reprécède tout — sa
            // propre pose (un mot accepté) ne re-déclenche pas
            // l'attente
            if (!ghostApplying) {
                ghostTyped();
            }
            // le remplissage n'est PAS relancé ici : la salve du fond ne
            // doit pas chevaucher le dessin qui suit l'édition —
            // l'odomètre l'a vu (moteur 9,2 ms à l'ouverture du gros
            // fichier) — ensureFill, en fin de trame, s'en chargera
            // LES BARRES DE CHANGEMENT suivent l'édition à distance
            // (la pause de frappe l'arme — jamais à chaque caractère) ;
            // LA CARTE DE RETOUR meurt à l'édition (une ligne bougée
            // n'est plus celle d'alors)
            scheduleChangeRecompute();
            if (revertCard.isShown()) {
                revertCard.close();
            }
            // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : le texte muté est UN ÉVÉNEMENT — mais
            // l'édition vit PLUSIEURS mutations (la transaction, PUIS la
            // pose du curseur) : le re-filtrage part APRÈS LE GESTE (un
            // post — l'état final seul y parle, comme la trame d'avant
            // ne lisait que lui)
            post(() -> updateSuggestions(false));
            invalidate();
        }
    };

    /**
     * La région de composition se DÉCALE aux éditions (la
     * la facture IME de la référence) : l'arithmétique du suivi
     * découplé — un indice DANS la plage remplacée se calle à sa
     * tête, un indice APRÈS suit le delta, un indice AVANT demeure.
     * L'IME qui remplace SA propre composition repose sa région
     * juste après (setComposingText) : l'état transitoire y est
     * sans conséquence. Une région vidée par l'édition meurt.
     */
    private void shiftComposing(int start, int removedLength,
            int insertedLength) {
        if (composingStart < 0) {
            return;
        }
        int from = shiftComposingIndex(composingStart, start,
                removedLength, insertedLength);
        int to = shiftComposingIndex(composingEnd, start,
                removedLength, insertedLength);
        if (from >= to) {
            // la région a été vidée par l'édition : la composition
            // meurt (l'IME la reposera s'il en veut une neuve)
            clearComposing();
            return;
        }
        composingStart = from;
        composingEnd = to;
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
    private static int shiftComposingIndex(int index, int start,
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

    public EditorView(Context context) {
        super(context);
        // LES QUATRE FINAUX : leur affectation ne vit qu'ici (la
        // règle du langage) — le reste de la naissance descend dans
        // les méthodes nommées, dans le même ordre
        buffer = TextBuffer.create(INITIAL_TEXT);
        undoStack = new UndoStack(buffer);
        layout = new LayoutModel(buffer, folds);
        initDocuments();
        initControllers();
        initPaints();
        initPopups();
        initChrome();
    }

    /**
     * Le constructeur DES MISES EN PAGE XML : le gonfleur l'appelle à
     * deux arguments ({@code <jo.pigma.editor.EditorView/>} dans un
     * fichier de mise en page). La vue ne déclare AUCUN attribut XML
     * propre — sa configuration vit dans ses méthodes (le langage,
     * le thème, le style des popups) —, les attributs posés par le
     * cadre (l'identifiant, les marges, la gravité) sont lus par le
     * constructeur de base : la naissance est celle du constructeur
     * ordinaire, au même ordre près.
     *
     * @param context le contexte de l'écran
     * @param attrs   les attributs du XML (aucun n'est propre à la vue)
     */
    public EditorView(Context context, android.util.AttributeSet attrs) {
        super(context, attrs);
        buffer = TextBuffer.create(INITIAL_TEXT);
        undoStack = new UndoStack(buffer);
        layout = new LayoutModel(buffer, folds);
        initDocuments();
        initControllers();
        initPaints();
        initPopups();
        initChrome();
    }

    /**
     * LES DOCUMENTS : le modèle de mise en page, les analyses
     * (syntaxe, structure, sémantique) et le remplissage en
     * arrière-plan.
     */
    private void initDocuments() {
        syntax = SyntaxDocument.open(buffer, Languages.JAVA);
        structure = StructureDocument.open(buffer, syntax);
        semantic = SemanticDocument.open(buffer, syntax, structure,
                new JavaDeclarations());
        backgroundFill = BackgroundFill.start(syntax);
    }

    /**
     * LES CONTRÔLEURS : le peintre du corps, le chercheur, le
     * balayeur aux bords et le pincement (chacun câblé à son hôte).
     */
    private void initControllers() {
        // LE PEINTRE DU CORPS DES LIGNES (le découpage — R1) : la vue
        // partage son pinceau de texte (la loupe et la mesure y
        // lisent le même objet — un seul réglage)
        painter = new Painter(dp(1));
        textPaint = painter.textPaint();
        painter.applyTheme(theme.defaultColor());
        // LE CHERCHEUR (le composant du découpage — R1) : la vue y
        // branche le texte, le curseur et l'aller-à (la teinte et les
        // remplacements y lisent le chercheur directement)
        search = new SearchController(new SearchController.Host() {
            @Override
            public CharSequence documentText() {
                // le tampon RENDU DIRECTEMENT : le chercheur y lit
                // caractère à caractère (le fil de la vue, celui-là
                // même qui édite — aucune course) ; la copie intégrale
                // de getText (mesurée : 1-8 ms sur 50 000 lignes à
                // chaque recalcul de la recherche) ne se paie plus
                return buffer;
            }

            @Override
            public int caret() {
                return selection.caret();
            }

            @Override
            public void revealMatch(int start, int queryLength) {
                selection.setAnchor(-1);
                selection.setCaret(Math.min(start + queryLength,
                        buffer.length()));
                caretViewport.ensureCaretVisible();
            }

            @Override
            public void repaint() {
                invalidate();
            }
        });
        // LE BALAYEUR AUX BORDS (le composant du découpage — R1) :
        // le traîné tenu au bord y fait glisser la vue
        edgeScroller = new ScrollController(new ScrollController.Host() {
            @Override
            public boolean isTextDragging() {
                return touch.isTextDragging();
            }

            @Override
            public float fingerY() {
                return touch.fingerY();
            }

            @Override
            public float viewportTop() {
                return getPaddingTop();
            }

            @Override
            public float viewportBottom() {
                return getHeight() - getPaddingBottom();
            }

            @Override
            public float lineHeight() {
                return lineHeight;
            }

            @Override
            public float maxScrollY() {
                return maxScroll();
            }

            @Override
            public float scrollY() {
                return scrollY;
            }

            @Override
            public void setScrollY(float value) {
                scrollY = value;
            }

            @Override
            public void recomputeDrop() {
                touch.dropAt(caretViewport.offsetNearest(touch.fingerX(), touch.fingerY()));
            }

            @Override
            public void repaint() {
                invalidate();
            }

            @Override
            public void postDelayed(Runnable tick, long delayMs) {
                EditorView.this.postDelayed(tick, delayMs);
            }

            @Override
            public void removeCallbacks(Runnable tick) {
                EditorView.this.removeCallbacks(tick);
            }
        });
        // LE PINCEMENT (la première brique du contrôleur des gestes —
        // R1) : l'écart des doigts porte le facteur, le milieu le
        // foyer
        pinch = new PinchController(new PinchController.Host() {
            @Override
            public float textPx() {
                return textPx;
            }

            @Override
            public void applyTextSize(float freshPx) {
                EditorView.this.applyTextSize(freshPx);
            }

            @Override
            public float lineHeight() {
                return lineHeight;
            }

            @Override
            public float charWidth() {
                return charWidth;
            }

            @Override
            public float viewportTop() {
                return getPaddingTop();
            }

            @Override
            public float viewportLeft() {
                return getPaddingLeft();
            }

            @Override
            public float scrollY() {
                return scrollY;
            }

            @Override
            public void setScrollY(float value) {
                scrollY = value;
            }

            @Override
            public float maxScrollY() {
                return maxScroll();
            }

            @Override
            public float scrollX() {
                return scrollX;
            }

            @Override
            public void setScrollX(float value) {
                scrollX = value;
            }

            @Override
            public float maxScrollX() {
                return EditorView.this.maxScrollX();
            }

            @Override
            public void takeFocus() {
                requestFocus();
            }

            @Override
            public void settleGestures() {
                touch.settle();
                dismissInfoPopup();
            }

            @Override
            public void touchRestartedAt(float x, float y) {
                touch.restartAt(x, y);
            }

            @Override
            public void forgetLastTap() {
                touch.forgetTap();
            }

            @Override
            public void repaint() {
                invalidate();
            }
        });
    }

    /**
     * LES PEINTURES : la taille du texte appliquée puis l'encre des
     * couches (curseur, paires, guides, poignées, loupe, recherche,
     * surlignage du serveur, inlays).
     */
    private void initPaints() {
        applyTextSize(14.0f * getResources().getDisplayMetrics().scaledDensity);
        caretPaint.setColor(CARET_COLOR);
        syncStickyPaints();
        bracketPaint.setStyle(Paint.Style.STROKE);
        bracketPaint.setStrokeWidth(dp(1) * 1.5f);
        bracketPaint.setColor(CARET_COLOR);
        // le fil de la paire : l'encre du curseur, un peu transparent
        // (il guide l'œil sans crier sur le texte)
        pairLinkPaint.setStyle(Paint.Style.STROKE);
        pairLinkPaint.setColor((CARET_COLOR & 0x00FFFFFF) | 0x66000000);
        guidePaint.setStrokeWidth(dp(1));
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
        scopePaint.setStyle(Paint.Style.FILL);
        scopePaint.setColor(0x0D2962FF);
        handlePaint.setStyle(Paint.Style.FILL);
        handlePaint.setColor(0xE62979FF);
        handleCorePaint.setStyle(Paint.Style.FILL);
        handleCorePaint.setColor(0xFFFFFFFF);
        loupeBorder.setStyle(Paint.Style.STROKE);
        loupeBorder.setStrokeWidth(dp(1));
        loupeBorder.setColor(0xFF1B6FE0);
        searchPaint.setStyle(Paint.Style.FILL);
        searchPaint.setColor(0x38FFC107);
        searchCurrentPaint.setStyle(Paint.Style.FILL);
        searchCurrentPaint.setColor(0x80FFC107);
        serverHighlightPaint.setStyle(Paint.Style.FILL);
        serverHighlightPaint.setColor(0x332979FF);
        inlayPaint.setColor(0xFF8A8A93);
    }

    /**
     * LES CARTES : les popups vivantes, leur inscription au registre
     * des styles et au gestionnaire.
     */
    private void initPopups() {
        infoPopup = new InfoPopup(dp(1));
        diagnosticPaint.setStyle(Paint.Style.STROKE);
        diagnosticPaint.setStrokeWidth(dp(2));
        diagnosticPaint.setColor(0xFFFF3B30);
        squigglePaint.setStyle(Paint.Style.STROKE);
        squigglePaint.setStrokeWidth(dp(2) * 0.75f);
        squigglePaint.setColor(0xFFFF3B30);
        completionCard = new CompletionCard(dp(1));
        completionCard.bind(this);
        signatureCard = new SignatureCard(dp(1));
        selectionBar = new SelectionBar(dp(1));
        selectionBar.bind(this);
        overflowCard = new OverflowCard(dp(1));
        localHistory = new LocalHistory();
        historyCard = new HistoryCard(dp(1));
        historyCard.bind(this);
        revertCard = new RevertCard(dp(1));
        revertCard.bind(this);
        usageCard = new UsageCard(dp(1));
        usageCard.bind(this);
        colorPickerCard = new ColorPickerCard(dp(1));
        diagnosticCard = new DiagnosticCard(dp(1));
        quickActionCard = new QuickActionCard(dp(1));
        registerPopupStyleSinks();
    }

    /**
     * LE PUPITRE : la gouttière, la minimap, le contrat d'entrée, le
     * tampon écouté, le padding de gouttière et le focus.
     */
    private void initChrome() {
        registerPopups();
        gutter = new Gutter(dp(1));
        popupRegistry.register(gutter::setStyle, null);
        columns = new GutterColumns(dp(1));
        // le panneau de la gouttière part à la teinte du fond courant
        gutter.setPanelColor(themeBackground);
        // la minimap au bord droit : la carte du document, sa BARRE
        // d'annulation/rétablissement en tête (la pile y se branche)
        minimap = new Minimap(dp(1));
        minimap.setUndoRedoActions(new Minimap.UndoRedoActions() {
            @Override
            public boolean canUndo() {
                return undoStack.canUndo();
            }

            @Override
            public boolean canRedo() {
                return undoStack.canRedo();
            }

            @Override
            public void undo() {
                EditorView.this.undo();
            }

            @Override
            public void redo() {
                EditorView.this.redo();
            }
        });
        inputContract = createInputContract();
        trackedLineCount = buffer.getLineCount();
        buffer.addListener(modelListener);
        // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : le mouvement du curseur est UN ÉVÉNEMENT
        // — la carte s'y re-filtre à SA survenue, sans attendre une
        // trame de dessin (le tap, les flèches, la fin d'une édition :
        // tout passe par la pose du curseur).
        selection.addListener(selectionSuggestListener);
        // LE RAPPORT AU CLAVIER : chaque mouvement du
        // curseur ou de l'ancre se dit au clavier — la sélection et
        // la région candidates y partent (en fin de message : la
        // frappe y pose le texte PUIS le curseur, le rapport n'en
        // paie qu'un)
        selection.addListener(imeReportListener);
        // la gouttière resserrée (le retour du terrain : 78 dp y
        // volaient trop de l'écran) : la colonne des marqueurs
        // (erreur, avertissement, ampoule — 0 à 22), les numéros
        // (finissent à -26), l'aperçu @Preview à -32, LA COLONNE DES
        // PLIS à -16 (le chevron de 12 dp y respire ENTIÈREMENT
        // DANS le panneau, à deux dp du filet — le retour du
        // terrain : le filet et son ombre d'élévation mangeaient les
        // icônes de pli ; l'ombre est morte, la colonne rentre)
        applyGutterPadding();
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    /**
     * Tampon édité par cette vue : un hôte peut y brancher ses propres
     * écouteurs (ligne d'état, diagnostics).
     *
     * @return le tampon, jamais {@code null}
     */
    public TextBuffer getBuffer() {
        return buffer;
    }

    /**
     * Le corps du texte en unités sp (le pincement le fait vivre —
     * l'hôte le lit pour sa ligne d'état).
     *
     * @return le corps courant en sp
     */
    public float getTextSizeSp() {
        return textPx / getResources().getDisplayMetrics().scaledDensity;
    }

    /**
     * Le facteur de zoom de la gouttière (le harnais le lit) : le
     * corps des numéros suit le pincement — facteur 1 au corps de
     * repos de 14 sp.
     *
     * @return le facteur de zoom courant de la gouttière
     */
    public float gutterTextZoom() {
        return gutter.textZoom();
    }

    /**
     * Pose le corps du texte en unités sp : la métrique se recalcule
     * (la hauteur de ligne, la chasse), les plans de rendu se rangent
     * (les abscisses y sont cuites), le défilement se borne — la ligne
     * au milieu de l'écran y demeure (le zoom ne saute pas la lecture).
     *
     * @param sizeSp le corps voulu en sp (les bornes le serront)
     */
    public void setTextSizeSp(float sizeSp) {
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        float centerLine = (getHeight() / 2.0f - getPaddingTop() + scrollY) / lineHeight;
        applyTextSize(sizeSp * scaledDensity);
        scrollY = clampToRange(centerLine * lineHeight - (getHeight() / 2.0f - getPaddingTop()),
                0.0f, maxScroll());
        // la largeur se reborne aussi (le corps qui revient resserre
        // le débordement : le scrollX d'avant ne vaut plus)
        scrollX = clampToRange(scrollX, 0.0f, maxScrollX());
        invalidate();
    }

    /**
     * Les bornes du pincement en sp (l'hôte resserre ou les lâche —
     * le corps courant s'y recale s'il en sort).
     *
     * @param minSp la borne basse en sp
     * @param maxSp la borne haute en sp
     */
    public void setZoomBoundsSp(float minSp, float maxSp) {
        float lo = Math.min(minSp, maxSp);
        float hi = Math.max(minSp, maxSp);
        minTextSp = Math.max(4.0f, lo);
        maxTextSp = Math.max(minTextSp, hi);
        applyTextSize(textPx);
    }

    /**
     * La borne basse du pincement en sp.
     *
     * @return la borne basse
     */
    public float minZoomSp() {
        return minTextSp;
    }

    /**
     * La borne haute du pincement en sp.
     *
     * @return la borne haute
     */
    public float maxZoomSp() {
        return maxTextSp;
    }

    /**
     * Le corps se recalcule : la peinture le porte, les métriques se
     * relisent (la chasse du monospace, la hauteur de ligne, le filet
     * du curseur), les plans de rendu se rangent (les abscisses y sont
     * cuites à la chasse d'avant), le défilement se borne. Le corps
     * vit borné — le pincement n'en sort jamais, l'hôte non plus.
     *
     * @param freshPx le corps voulu en pixels
     */
    private void applyTextSize(float freshPx) {
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        float clamped = clampToRange(freshPx, minTextSp * scaledDensity, maxTextSp * scaledDensity);
        if (clamped == textPx) {
            return;
        }
        textPx = clamped;
        // le peintre suit le corps (le pinceau partagé y gagne sa
        // taille, le placeholder la sienne, le fantôme la sienne)
        painter.applyTextSize(clamped);
        inlayPaint.setTextSize(clamped * 0.85f);
        ghostPaint.setTextSize(clamped);
        // la gouttière suit le zoom : les numéros s'agrandissent au
        // pincement comme le corps (le facteur porte le corps courant
        // sur le corps de repos de 14 sp)
        if (gutter != null) {
            gutter.setTextZoom(clamped / (14.0f * scaledDensity));
        }
        fontMetrics = textPaint.getFontMetrics();
        charWidth = textPaint.measureText("M");
        lineHeight = (float) Math.ceil(fontMetrics.bottom - fontMetrics.top) + dp(2);
        caretWidth = dp(2);
        // les mesures NEUVES nourrissent la géométrie extraite ET le
        // peintre (après la mesure, pas avant : ils liraient les
        // anciennes)
        painter.applyMeasures(charWidth, fontMetrics.ascent,
                fontMetrics.descent);
        syncLayoutMetrics();
        renderCache.invalidate();
        scrollY = clampToRange(scrollY, 0.0f, maxScroll());
        scrollX = clampToRange(scrollX, 0.0f, maxScrollX());
        invalidate();
    }

    /**
     * Le pincement s'engage : tout geste en cours se range (la
     * poignée se lâche, la sélection reste posée, le traîné se
     * range), les doigts deviennent le zoom — l'écart des deux doigts
     * portera le facteur, leur milieu le foyer.
     *
     * @param event l'événement du doigt qui s'ajoute
     */
    private void engagePinch(MotionEvent event) {
        pinch.engage(pinchSpan(event),
                (event.getX(0) + event.getX(1)) / 2.0f,
                (event.getY(0) + event.getY(1)) / 2.0f);
    }

    /**
     * Le pincement vit : l'écart des doigts porte le facteur (le
     * corps du départ l'attend), la ligne sous le foyer du départ
     * demeure sous le foyer courant — le texte ne fuit pas sous les
     * doigts, il y reste.
     *
     * @param event l'événement des doigts qui bougent
     */
    private void pinchMove(MotionEvent event) {
        pinch.move(pinchSpan(event),
                (event.getX(0) + event.getX(1)) / 2.0f,
                (event.getY(0) + event.getY(1)) / 2.0f);
    }

    /**
     * Le pincement se dénoue : un doigt s'en va, l'autre peut
     * glisser — son appui repart de sa position vivante (le
     * défilement n'y saute pas).
     *
     * @param event l'événement du doigt qui s'en va
     */
    private void endPinch(MotionEvent event) {
        int staying = 1 - event.getActionIndex();
        if (staying >= 0 && staying < event.getPointerCount()) {
            pinch.end(event.getX(staying), event.getY(staying));
        } else {
            pinch.end(Float.NaN, Float.NaN);
        }
    }

    /**
     * L'écart des deux premiers doigts de l'événement.
     *
     * @param event l'événement à deux doigts
     * @return la distance en pixels (0 : un seul doigt)
     */
    private static float pinchSpan(MotionEvent event) {
        if (event.getPointerCount() < 2) {
            return 0.0f;
        }
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * Document de coloration de la vue : le panneau de diagnostic y
     * lit ses mesures.
     *
     * @return le moteur de coloration, jamais {@code null}
     */
    public SyntaxDocument getSyntaxDocument() {
        return syntax;
    }

    /**
     * Structure d'appariement de la vue (L2) : le panneau y lit la
     * profondeur et les rompus.
     *
     * @return l'analyseur tolérant, jamais {@code null}
     */
    public StructureDocument getStructureDocument() {
        return structure;
    }

    /**
     * Ligne du curseur (le panneau structure y lit sa profondeur).
     *
     * @return l'indice de la ligne du curseur
     */
    public int caretLine() {
        return buffer.lineOfOffset(Math.min(selection.caret(), buffer.length()));
    }

    /**
     * Le défilement vertical courant (px) — l'hôte y lit la fenêtre
     * de lecture (une barre d'état, sa propre carte du document) ;
     * l'état de document (A3) le transporte.
     *
     * @return le défilement, positif quand le texte descend
     */
    public float scrollY() {
        return scrollY;
    }

    /**
     * Le défilement horizontal courant (px) — l'hôte y lit la fenêtre
     * latérale de lecture (ses repères de toucher, une barre d'état) ;
     * le harnais y éprouve la géométrie des poignées (la bulle peinte
     * et la zone de saisie coïncident en tout point du défilement).
     *
     * @return le défilement, positif quand le texte fuit à gauche
     */
    public float scrollX() {
        return scrollX;
    }


    /**
     * Branche l'écouteur des mouvements du curseur et de l'ancre : la
     * façade du serveur de langage y suit le curseur (le surlignage
     * des occurrences s'y redemande — la leçon de la référence : les
     * fonctions du protocole vivent sur la vue, l'hôte n'y touche
     * pas). Les écouteurs y vivrent ENSEMBLE
     * ({@link #addSelectionListener} en ajoute un sans ranger les
     * autres).
     *
     * @param listener l'écouteur, null pour le ranger
     */
    public void setSelectionListener(SelectionState.Listener listener) {
        selection.setListener(listener);
    }

    /**
     * Branche UN écouteur des mouvements du curseur SANS ranger les
     * autres (la façade du serveur de langage vit à
     * côté de l'hôte — le chemin de symboles, le fil d'Ariane y
     * suivent le curseur sans se marcher dessus).
     *
     * @param listener l'écouteur, jamais null
     */
    public void addSelectionListener(SelectionState.Listener listener) {
        selection.addListener(listener);
    }

    /**
     * Range un écouteur des mouvements du curseur.
     *
     * @param listener l'écouteur parti
     */
    public void removeSelectionListener(SelectionState.Listener listener) {
        selection.removeListener(listener);
    }

    /**
     * Pose le STYLE DES POPUPS de l'hôte : le fond translucide, les
     * encres, la taille des textes, la hauteur des rangées, la
     * largeur et la forme des cartes — toutes les cartes et la
     * gouttière s'y reconfigurent, la trame suivante les porte.
     *
     * @param fresh le style posé, null pour celui par défaut
     */
    public void setPopupStyle(PopupStyle fresh) {
        popupStyle = fresh == null ? PopupStyle.defaults() : fresh;
        // §4 : le facteur de police du SYSTÈME se pose d'office (les
        // tailles en sp des popups suivent l'échelle de police de
        // l'utilisateur — le défaut la ignorait) ; l'hôte qui pose
        // SON facteur (déjà réglé) garde le sien : la vue ne
        // l'écrase que depuis le style par défaut
        if (fresh != null) {
            android.util.DisplayMetrics metrics =
                    getResources().getDisplayMetrics();
            float system = metrics.scaledDensity / metrics.density;
            if (fresh.fontScale() == 1.0f && system != 1.0f) {
                popupStyle = PopupStyle.builder()
                        .textSizeSp(fresh.textSizeSp())
                        .secondarySizeSp(fresh.secondarySizeSp())
                        .rowHeightDp(fresh.rowHeightDp())
                        .headerHeightDp(fresh.headerHeightDp())
                        .minCardWidthDp(fresh.minCardWidthDp())
                        .maxCardWidthDp(fresh.maxCardWidthDp())
                        .cornerRadiusDp(fresh.cornerRadiusDp())
                        .backgroundArgb(fresh.backgroundArgb())
                        .borderArgb(fresh.borderArgb())
                        .accentArgb(fresh.accentArgb())
                        .textArgb(fresh.textArgb())
                        .hintArgb(fresh.hintArgb())
                        .secondaryArgb(fresh.secondaryArgb())
                        .errorArgb(fresh.errorArgb())
                        .warningArgb(fresh.warningArgb())
                        .lightbulbArgb(fresh.lightbulbArgb())
                        .fontScale(system)
                        .build();
            }
        }
        // l'encre du fantôme suit le thème (la proposition s'y lit
        // effacée — l'indication du style posé)
        ghostPaint.setColor(popupStyle.hintArgb());
        ghostPaint.setTextSkewX(-0.25f);
        // l'encre du blame en ligne : la teinte du fantôme, sans son
        // italique, plus effacée encore (le récit du dépôt se lit
        // sans crier)
        blamePaint.setColor((popupStyle.hintArgb() & 0x00FFFFFF) | 0x73000000);
        blamePaint.setTextSize(textPaint.getTextSize() * 0.86f);
        // la pastille : l'ampoule au trait à l'ACCENT — la même encre
        // que l'étage des correctifs de la carte (le retour du terrain
        // : le petit icône du trait diagnostiqué porte LA MÊME ampoule
        // que la carte), le trait au même rapport
        badgeBulbPaint.setColor(popupStyle.accentArgb());
        badgeBulbPaint.setStyle(Paint.Style.STROKE);
        badgeBulbPaint.setStrokeCap(Paint.Cap.ROUND);
        badgeBulbPaint.setStrokeJoin(Paint.Join.ROUND);
        badgeBulbPaint.setStrokeWidth(dp(18) * (1.4f / (22.0f * 0.72f)));
        popupRegistry.applyStyle(popupStyle);
        invalidate();
    }

    /** Le style des popups courant (le harnais le lit). */
    public PopupStyle popupStyle() {
        return popupStyle;
    }

    /**
     * LES CHAÎNES DES POPUPS (la source unique localisée — les
     * libellés, les compteurs) : l'hôte les pose — les ressources de
     * son application, la locale du système. Les cartes vivantes s'y
     * reconfigurent ; sans consigne de l'hôte, RIEN ne change à
     * l'écran (les défauts portent le français courant).
     *
     * @param fresh les chaînes posées, null pour celles par défaut
     */
    public void setPopupStrings(PopupStrings fresh) {
        popupStrings = fresh == null ? PopupStrings.defaults() : fresh;
        popupRegistry.applyStrings(popupStrings);
        if (selectionBar != null) {
            selectionBar.setSelectAllLabel(popupStrings.selectAllRow());
        }
        invalidate();
    }

    /** Les chaînes des popups courantes (le harnais les lit). */
    public PopupStrings popupStrings() {
        return popupStrings;
    }

    /**
     * La carte de diagnostic (les erreurs et avertissements d'une
     * ligne — le harnais la lit).
     *
     * @return la carte, jamais null
     */
    public DiagnosticCard diagnosticCard() {
        return diagnosticCard;
    }

    /**
     * La carte de retour git (le harnais y lit l'état de la carte
     * de restauration de l'étirement touché à la bande).
     *
     * @return la carte, jamais null
     */
    public RevertCard revertCard() {
        return revertCard;
    }

    /**
     * La carte d'actions rapides (l'ampoule de la gouttière — le
     * harnais la lit).
     *
     * @return la carte, jamais null
     */
    public QuickActionCard quickActionCard() {
        return quickActionCard;
    }

    /**
     * Le fournisseur de diagnostics de l'hôte : l'application
     * porteuse (le serveur de langage) y monte les erreurs et les
     * avertissements d'une ligne — la carte de diagnostic les lit au
     * toucher, le marqueur de la gouttière en vit.
     *
     * @param provider le fournisseur, null pour le ranger
     */
    public void setDiagnosticProvider(DiagnosticProvider provider) {
        diagnosticProvider = provider;
        invalidate();
    }

    /**
     * Le fournisseur d'actions rapides de l'hôte : l'application
     * porteuse y pose ses intentions — l'ampoule de la gouttière
     * les porte avec celles de l'éditeur.
     *
     * @param provider le fournisseur, null pour le ranger
     */
    public void setQuickActionProvider(QuickActionProvider provider) {
        quickActionProvider = provider;
        quickActionsRevision = -1;
        invalidate();
    }

    /**
     * Le fournisseur d'actions rapides du SERVEUR DE LANGAGE : la
     * façade du serveur y pose les fonctions du protocole (l'aller-à
     * la définition, les références, le renommage, le formatage, les
     * corrections rapides) — l'ampoule les porte APRÈS celles de
     * l'hôte : les intentions de l'éditeur et de l'hôte se lisent
     * d'abord, les fonctions du serveur ensuite (la façade y veut,
     * l'hôte n'a RIEN à câbler — le second slot, pas la place de
     * l'hôte).
     *
     * @param provider le fournisseur du serveur, null pour le ranger
     */
    public void setServerQuickActionProvider(QuickActionProvider provider) {
        serverQuickActionProvider = provider;
        quickActionsRevision = -1;
        invalidate();
    }

    /**
     * Le fournisseur de L'ASSISTANT de l'hôte (B2) : la vue ne
     * connaît AUCUNE intelligence artificielle — elle connaît un
     * fournisseur d'entrées comme les autres (l'ampoule y porte
     * les siennes APRÈS celles du serveur, l'étage des correctifs
     * de la carte de diagnostic les y rallonge). La façade de
     * l'assistant ({@code AiAssistant}) y implémente le contrat :
     * elle décide seule ce qui se propose (les tâches que le
     * moteur de l'hôte accepte, la politique de ses documents), la
     * vue n'y teste rien.
     *
     * <p>Les rangées de l'étage des correctifs reçoivent la plage
     * du premier diagnostic LOCAL de la ligne quand elle se connaît
     * (-1 sinon — le correctif de l'assistant exige une plage
     * vraie, l'explication vit du message seul).</p>
     */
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

    /**
     * L'écouteur des suggestions du TEXTE FANTÔME (B4) : la vue y
     * pose sa question quand la temporisation de la frappe échut
     * (le caret et la révision du départ y voyagent) ; l'écouteur
     * qui décline rend faux (le fantôme se range — un moteur qui ne
     * déclare pas INLINE_COMPLETION n'est jamais interrogé deux
     * fois).
     */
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

    /**
     * Branche le fournisseur de l'assistant (null le range : les
     * entrées de l'IA disparaissent de l'ampoule et de l'étage des
     * correctifs).
     *
     * @param provider le fournisseur, ou null
     */
    public void setAssistantProvider(AssistantProvider provider) {
        assistantProvider = provider;
        quickActionsRevision = -1;
        invalidate();
    }

    /**
     * Branche l'action d'annulation de la popup d'info : le TAP sur
     * le bouton ANNULER armé ({@link #armInfoCancel}) l'exécute — la
     * réponse en vol se laisse arrêter au doigt. Le bouton ne vit
     * que le temps du vol : l'assistant l'arme au départ et le
     * range à l'issue.
     *
     * @param action l'action d'annulation, null pour la ranger
     */
    public void setInfoCancelAction(Runnable action) {
        infoCancelAction = action;
    }

    /**
     * ARME le bouton ANNULER de la popup d'info : le petit bouton
     * vit au bas de la carte tant que la réponse vole (le tap s'y
     * lit à l'action posée par {@link #setInfoCancelAction}).
     *
     * @param label l'étiquette du bouton, null pour le ranger
     */
    public void armInfoCancel(String label) {
        infoPopup.armCancel(label);
        // L'ATTENTE PREND LA SCÈNE : les cartes de la frappe (la
        // complétion, la signature) vivent AU CARET — la carte
        // d'attente s'y pose par-dessus, elles lui cèdent la place
        // (elles n'y re-naissent pas : updateSuggestions et
        // updateSignature les tiennent vides tant que le vol vit)
        if (label != null) {
            completionCard.set(List.of(), "");
            signatureCard.set(List.of(), 0, 0);
        }
        invalidate();
    }

    /**
     * Le fournisseur de diagnostics de l'hôte — les erreurs et les
     * avertissements d'une ligne, à la sévérité près.
     */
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
        default boolean diagnosticCovers(int line, int column) {
            return false;
        }
    }

    /**
     * Le fournisseur d'actions rapides de l'hôte — ses intentions à
     * une ligne.
     */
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

    /**
     * Les diagnostics d'une ligne : ceux de l'hôte d'abord (le
     * serveur de langage y dit ses erreurs et ses avertissements),
     * les signes mésappariés de l'appariement ensuite (toujours des
     * erreurs) — le harnais les lit.
     *
     * @param line l'indice de la ligne
     * @return les diagnostics, jamais null
     */
    public List<DiagnosticCard.Entry> diagnosticsOfLine(int line) {
        return diagnosticController.diagnosticsOfLine(line);
    }

    /**
     * La ligne porte-t-elle un diagnostic ? (le marqueur de la
     * gouttière en vit — le harnais le vérifie.)
     *
     * @param line l'indice de la ligne
     * @return vrai quand la ligne porte erreur ou avertissement
     */
    public boolean lineHasDiagnostics(int line) {
        return !diagnosticsOfLine(line).isEmpty();
    }

    /**
     * LES CORRECTIFS LOCAUX d'un diagnostic de l'analyse (la leçon de
     * la référence : son analyseur IntelliJ accompagne CHAQUE erreur
     * de ses quickfixes — la popup d'erreur y porte l'étage des
     * correctifs, l'ampoule n'est qu'un autre chemin). Le fermant
     * orphelin se SUPPRIME ; l'ouvrant non fermé se REFERME (le
     * fermant apparié s'insère à la fin de la ligne — l'éditeur y
     * pose une édition actionnable, SANS serveur de langage).
     *
     * @param local le diagnostic local (sa plage et son message)
     * @param lineStart le début de la ligne du diagnostic
     * @param lineEnd   la fin de la ligne du diagnostic
     * @return les correctifs, jamais null (vide : aucun ne se propose)
     */
    private List<DiagnosticCard.Fix> localFixesOf(
            DiagnosticsDocument.Diagnostic local, int lineStart, int lineEnd) {
        return diagnosticController.localFixesOf(local, lineStart, lineEnd);
    }

    /** Le caractère à un décalage (0 : hors bornes — l'édition d'avant a pu le tuer). */
    private char safeCharAt(int offset) {
        return offset >= 0 && offset < buffer.length()
                ? buffer.charAt(offset) : 0;
    }

    /**
     * Libère le throttle de l'analyse : la passe qui suit la trame
     * prochaine repart aussitôt — un CORRECTIF exécuté doit guérir
     * SOUS LES YEUX (le souligné meurt, le marqueur disparaît), pas
     * 300 ms plus tard.
     */
    private void releaseAnalysisThrottle() {
        lastAnalysisStartNanos = -Long.MAX_VALUE / 2;
    }

    /**
     * Les actions rapides d'une ligne : celles de l'éditeur (le
     * commentaire au préfixe du langage, la casse d'une sélection,
     * dupliquer, supprimer la ligne) et celles de l'hôte — le
     * harnais les lit.
     *
     * @param line l'indice de la ligne
     * @return les actions, jamais null
     */
    public List<QuickActionCard.Entry> quickActionsOfLine(int line) {
        List<QuickActionCard.Entry> actions = new ArrayList<>();
        // LE REGISTRE DES ACTIONS D'ÉDITION (R-A) : la MÊME définition
        // que l'étage « Édition » du débordement — plus jamais deux
        // listes à tenir à la main
        for (ActionRegistry.Action action : editActions.live()) {
            actions.add(new QuickActionCard.Entry(
                    action.label(), action::run, action.glyph()));
        }
        // L'ENTOUREMENT (l'entourer de du rapport) : la sélection vivante
        // seule s'y propose (le rapport : « sélection de lignes »)
        if (hasSelection()) {
            actions.add(new QuickActionCard.Entry(
                    popupStrings.surroundRow(), this::showSurroundPopup,
                    QuickActionCard.Glyph.SURROUND));
        }
        // LES EXTRAITS (les extraits du rapport) : le registre vivant seul
        // s'y propose (l'hôte y pose ses squelettes)
        if (!snippetRegistry.snippets().isEmpty()) {
            actions.add(new QuickActionCard.Entry(
                    popupStrings.snippetsRow(), this::showSnippetsPopup,
                    QuickActionCard.Glyph.SNIPPET));
        }
        if (quickActionProvider != null) {
            int caretOffset = Math.min(selection.caret(), buffer.length());
            int column = caretOffset - buffer.getLineStart(line);
            List<QuickActionCard.Entry> hosted =
                    quickActionProvider.quickActionsAt(line, column);
            if (hosted != null) {
                actions.addAll(hosted);
            }
        }
        // les fonctions du serveur de langage se lisent APRÈS les
        // intentions de l'hôte (la façade y pose l'aller-à la
        // définition, les références, le renommage, le formatage, les
        // corrections rapides du protocole)
        if (serverQuickActionProvider != null) {
            int caretOffset = Math.min(selection.caret(), buffer.length());
            int column = caretOffset - buffer.getLineStart(line);
            List<QuickActionCard.Entry> served =
                    serverQuickActionProvider.quickActionsAt(line, column);
            if (served != null) {
                actions.addAll(served);
            }
        }
        // LES ENTRÉES DE L'ASSISTANT (B2) se lisent EN DERNIER : les
        // intentions de l'éditeur, celles de l'hôte, les fonctions du
        // serveur — l'IA de l'hôte clôt la liste (elle ne se propose
        // que ce qu'elle sait servir : la façade décide, la vue y
        // ajoute ce qui se présente)
        if (assistantProvider != null) {
            int caretOffset = Math.min(selection.caret(), buffer.length());
            int column = caretOffset - buffer.getLineStart(line);
            List<QuickActionCard.Entry> assisted =
                    assistantProvider.quickActionsAt(line, column);
            if (assisted != null) {
                actions.addAll(assisted);
            }
        }
        return actions;
    }

    /**
     * Ouvre la carte de diagnostic d'une ligne — le doigt sur le
     * marqueur de la gouttière ou sur le souligné rouge y va, l'hôte
     * y va aussi ; la ligne sans diagnostic ne l'ouvre pas.
     *
     * @param line l'indice de la ligne
     * @return vrai quand la carte s'est ouverte
     */
    public boolean openDiagnosticsAtLine(int line) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return false;
        }
        List<DiagnosticCard.Entry> found = diagnosticsOfLine(line);
        if (found.isEmpty()) {
            return false;
        }
        diagnosticCard.open(line, withUtilityFixes(line, found));
        // L'EXCLUSION MUTUELLE (D-P4) : la carte qui ouvre devient LA
        // carte flottante active — toute autre carte flottante ou à
        // champ vivante se range (l'ampoule d'avant meurt avec la
        // carte des actions rapides, l'info d'avant avec elle)
        popups.shown(diagnosticCard);
        invalidate();
        return true;
    }

    /** Le plafond de lignes que « problème suivant » parcourt (le geste reste immédiat). */
    private static final int NEXT_DIAGNOSTIC_SCAN = 4000;

    /**
     * LES CORRECTIFS DE LA CARTE elle-même (le retour du terrain : la
     * carte de diagnostic voulait plus complet) : « Copier le
     * message » (le texte entier de la ligne au presse-papiers) et
     * « Problème suivant » (la carte saute au prochain diagnostic du
     * document, quand il y en a un) — posés à l'étage des correctifs
     * de la première entrée, APRÈS ceux de l'analyse, du serveur et de
     * l'assistant.
     *
     * @param line  la ligne de la carte
     * @param found les diagnostics de la ligne, au moins un
     * @return les mêmes, la première entrée portant les correctifs en plus
     */
    private List<DiagnosticCard.Entry> withUtilityFixes(int line,
            List<DiagnosticCard.Entry> found) {
        StringBuilder text = new StringBuilder();
        for (DiagnosticCard.Entry entry : found) {
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(entry.message());
        }
        final String copied = text.toString();
        List<DiagnosticCard.Fix> fixes = new ArrayList<>(found.get(0).fixes());
        fixes.add(new DiagnosticCard.Fix(popupStrings.copyMessageRow(),
                () -> placeClipboard("diagnostic", copied)));
        int next = nextDiagnosticLine(line);
        if (next >= 0) {
            fixes.add(new DiagnosticCard.Fix(
                    popupStrings.nextProblemRow(next + 1), () -> {
                        caretTo(buffer.getLineStart(next));
                        openDiagnosticsAtLine(next);
                    }));
        }
        List<DiagnosticCard.Entry> out = new ArrayList<>(found);
        out.set(0, new DiagnosticCard.Entry(found.get(0).severity(),
                found.get(0).message(), fixes));
        return out;
    }

    /**
     * La ligne du diagnostic qui SUIT une ligne (le parcours est borné).
     *
     * @param line la ligne de départ
     * @return la ligne suivante qui porte un diagnostic, -1 sans
     */
    private int nextDiagnosticLine(int line) {
        int last = Math.min(buffer.getLineCount() - 1,
                line + NEXT_DIAGNOSTIC_SCAN);
        for (int at = line + 1; at <= last; at++) {
            if (!diagnosticsOfLine(at).isEmpty()) {
                return at;
            }
        }
        return -1;
    }

    /**
     * Pose la pastille du diagnostic sur le mot diagnostiqué visé par le
     * tap (B4) : l'ampoule vit trois secondes AU-DESSUS DU MOT (le
     * retour du terrain à la leçon de la référence : la gouttière
     * porte déjà LE marqueur du diagnostic — la pastille n'y parle
     * plus de la ligne, elle parle du mot), elle se centre sur le
     * PREMIER CARACTÈRE de la plage diagnostiquée, et elle NAÎT par
     * le ressort (le pop : l'échelle part de la moitié, ancrée à la
     * ligne). Le tap suivant sur elle ouvre la carte. Un offset sans
     * diagnostic range la pastille vivante (le geste a déplacé
     * l'attention).
     *
     * @param offset l'offset visé par le doigt
     */
    private void offerDiagnosticBadge(int offset) {
        int line = buffer.lineOfOffset(Math.min(offset, buffer.length()));
        int lineStart = buffer.getLineStart(line);
        // la colonne du MOT : le PREMIER caractère de la plage du
        // diagnostic couvrant l'offset (la pastille s'y centre — le
        // doigt touche le souligné N'IMPORTE OÙ, la pastille parle du
        // mot entier) ; le fournisseur de l'hôte ne dit pas sa plage —
        // la colonne tapée y tient lieu de mot
        int column = -1;
        if (diagnostics != null && analysisRevision == buffer.getRevision()) {
            for (DiagnosticsDocument.Diagnostic diagnostic
                    : diagnostics.betweenLines(line, line)) {
                if (diagnostic.start() <= offset && offset < diagnostic.end()) {
                    column = Math.max(diagnostic.start(), lineStart) - lineStart;
                    break;
                }
            }
        }
        if (column < 0 && diagnosticProvider != null
                && diagnosticProvider.diagnosticCovers(line,
                        offset - lineStart)) {
            column = Math.min(offset, buffer.getLineEnd(line)) - lineStart;
        }
        if (column >= 0) {
            diagnosticBadgeLine = line;
            diagnosticBadgeColumn = column;
            diagnosticBadgeUntilNanos = System.nanoTime()
                    + BADGE_LIFETIME_NANOS;
            badgePop.born();
            postDelayed(this::invalidate, BADGE_LIFETIME_MS + 50);
        } else {
            diagnosticBadgeLine = -1;
            badgePop.reset();
        }
    }

    /**
     * Range la pastille du diagnostic (A1) : le changement de
     * document la laisse sinon vivre trois secondes dans le texte
     * NEUF, tapable, ancrée à la ligne d'un autre document — la
     * carte qu'elle y ouvrirait parlerait de ce document-là. Toute
     * édition la range pareillement (l'édition déplace les lignes
     * et les colonnes : l'ancre ne désigne plus son mot).
     */
    public void dismissDiagnosticBadge() {
        if (diagnosticBadgeLine < 0) {
            return;
        }
        diagnosticBadgeLine = -1;
        badgePop.reset();
        invalidate();
    }

    /**
     * Le doigt est-il sur l'ampoule vivante ? Le tap y ouvre la carte
     * de la ligne ancrée.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la pastille a pris le geste
     */
    private boolean tapDiagnosticBadge(float x, float y) {
        if (diagnosticBadgeLine < 0
                || System.nanoTime() > diagnosticBadgeUntilNanos) {
            diagnosticBadgeLine = -1;
            return false;
        }
        float cx = diagnosticBadgeCenterX();
        float cy = diagnosticBadgeCenterY();
        float radius = dp(14);
        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) {
            int line = diagnosticBadgeLine;
            diagnosticBadgeLine = -1;
            openDiagnosticsAtLine(line);
            return true;
        }
        return false;
    }

    /**
     * L'ordonnée du CENTRE de l'ampoule vivante (l'accès du harnais
     * et du nœud d'accessibilité : la géométrie du dessin s'y lit,
     * le doigt s'y pose).
     *
     * @return le centre vertical en pixels, {@link Float#MAX_VALUE}
     *         si aucune pastille ne vit
     */
    public float diagnosticBadgeCenterY() {
        if (diagnosticBadgeLine < 0) {
            return Float.MAX_VALUE;
        }
        // la ligne ANCRÉE : le bord haut de sa rangée visible (le pli
        // décale l'indice)
        float top = getPaddingTop()
                + visibleIndexOf(diagnosticBadgeLine) * lineHeight - scrollY;
        float side = dp(18);
        float gap = dp(6);
        // AU-DESSUS de la ligne (la leçon de la référence : son
        // ampoule flotte au-dessus du curseur — le pied à un pas de
        // la rangée) ; sans la place au-dessus (la première rangée de
        // la fenêtre), la pastille TOMBE SOUS la ligne — jamais dans
        // la gouttière
        if (top - gap - side >= 0.0f) {
            return top - gap - side / 2.0f;
        }
        return Math.min(top + lineHeight + gap + side / 2.0f,
                getHeight() - side / 2.0f);
    }

    /**
     * Ouvre la carte d'actions rapides de la ligne — l'ampoule de la
     * gouttière y va, l'hôte y va aussi.
     *
     * @param line l'indice de la ligne
     * @return vrai quand la carte s'est ouverte
     */
    public boolean openQuickActionsAtLine(int line) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return false;
        }
        List<QuickActionCard.Entry> actions = quickActionsOfLine(line);
        if (actions.isEmpty()) {
            return false;
        }
        quickActionCard.open(line, actions);
        // L'EXCLUSION MUTUELLE : la carte d'ampoule devient LA carte
        // flottante active — la carte de diagnostic d'avant se range
        popups.shown(quickActionCard);
        invalidate();
        return true;
    }

    /**
     * Ouvre la carte d'actions rapides à des entrées posées (l'ampoule
     * des symboles du document y ouvre sa liste — chaque rangée y est
     * une action de navigation) ; la carte s'ancre à la ligne du
     * curseur, les entrées vides n'ouvrent rien.
     *
     * @param entries les entrées à ouvrir, null ou vide : rien
     * @return vrai quand la carte s'est ouverte
     */
    public boolean openQuickActions(List<QuickActionCard.Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            return false;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        quickActionCard.open(line, entries);
        // L'EXCLUSION MUTUELLE : la carte d'ampoule devient LA carte
        // flottante active — la carte de diagnostic d'avant se range
        popups.shown(quickActionCard);
        invalidate();
        return true;
    }

    /**
     * Les actions rapides vivantes de la ligne du curseur (l'ampoule
     * en vit — la trame les recalcule au caret et à la révision).
     */
    private void updateQuickActions() {
        int caretOffset = Math.min(selection.caret(), buffer.length());
        int line = buffer.lineOfOffset(caretOffset);
        if (line == quickActionsLine && buffer.getRevision() == quickActionsRevision
                && caretOffset == quickActionsCaret) {
            return;
        }
        quickActionsLine = line;
        quickActionsRevision = buffer.getRevision();
        quickActionsCaret = caretOffset;
        quickActions = quickActionsOfLine(line);
        if (quickActionCard.isShown() && quickActionCard.line() != line) {
            // la carte suit sa ligne — le gestionnaire la range (sa
            // vie s'y lit)
            popups.dismiss(quickActionCard);
        }
    }
    /**
     * La paire d'appariement du curseur (L2) : la dernière calculée au
     * dessin — le harnais s'en sert pour vérifier la marche.
     *
     * @return la paire, ou {@code null} si aucun signe adjacent
     */
    public StructureDocument.BracketPair bracketPair() {
        return bracketPair;
    }

    /**
     * La portée du curseur (L2) : la dernière calculée au dessin — le
     * harnais la vérifie depuis le tampon.
     *
     * @return la plage du bloc englobant, ou {@code null} au niveau racine
     */
    public StructureDocument.BlockRange scopeRange() {
        return scopeRange;
    }

    /**
     * L'annotateur sémantique de la vue (le harnais vérifie la fusion).
     *
     * @return le document sémantique, jamais {@code null}
     */
    public SemanticDocument getSemanticDocument() {
        return semantic;
    }

    /**
     * Annotations sémantiques (L3) de la fenêtre visible : une passe
     * bornée à la fenêtre (le panneau la lit, jamais le document
     * entier).
     *
     * @return le nombre d'annotations des lignes visibles
     */
    public int semanticVisibleCount() {
        if (semantic == null) {
            return 0;
        }
        int count = buffer.getLineCount();
        int total = 0;
        for (int line = firstVisibleLine(); line <= lastVisibleLine()
                && line < count; line++) {
            if (isHidden(line)) {
                continue;
            }
            total += semantic.annotationsAt(line).size();
        }
        return total;
    }

    /**
     * Durée de la dernière trame dessinée — le budget par image du
     * panneau de diagnostic.
     *
     * @return la durée en nanosecondes, 0 avant le premier dessin
     */
    public long lastFrameNanos() {
        return lastFrameNanos;
    }

    /**
     * Part moteur de la dernière trame : le temps cumulé passé à demander
     * les jetons (verrou compris — un fil de fond goumand s'y verrait).
     * Trame haute avec moteur bas : le coût est au rendu, pas au moteur.
     *
     * @return la durée moteur en nanosecondes, 0 avant le premier dessin
     */
    public long lastFrameEngineNanos() {
        return lastFrameEngineNanos;
    }

    /**
     * Pire trame depuis l'ouverture du scénario courant : les pointes que
     * le tick du panneau peut manquer.
     *
     * @return la durée en nanosecondes, 0 avant le premier dessin
     */
    public long worstFrameNanos() {
        return worstFrameNanos;
    }

    /**
     * Part moteur de la pire trame : un moteur haut nomme le moteur
     * coupable, un moteur bas renvoie vers le rendu ou le collecteur.
     *
     * @return la durée moteur en nanosecondes, 0 si la pire n'a pas couru
     */
    public long worstFrameEngineNanos() {
        return worstFrameEngineNanos;
    }

    /**
     * Mémoire rendue pendant la pire trame (octets) : un bond positif
     * signe le passage du ramasse-miettes dans la trame allongée, un
     * creux négatif n'est que l'allocation du dessin.
     *
     * @return le delta en octets, 0 si la pire n'a pas couru
     */
    public long worstFrameMemoryDelta() {
        return worstFrameMemoryDelta;
    }

    /**
     * Durée de la dernière passe du fil de fond (ouverture à remplissage
     * complet) : la montre du fond.
     *
     * @return la durée en nanosecondes, 0 si aucune passe n'a fini
     */
    public long backgroundFillNanos() {
        return backgroundFill.fillNanos();
    }

    /**
     * Tranches lexées par la dernière passe du fil de fond.
     *
     * @return le nombre de tranches, 0 si aucune passe
     */
    public long backgroundFillSlices() {
        return backgroundFill.sliceCount();
    }

    /**
     * Remet l'odomètre à zéro : la pire trame repart au changement de
     * scénario (la vue le fait d'elle-même à chaque langage) — son
     * attribution (moteur, mémoire) repart avec elle.
     */
    public void resetFrameStats() {
        worstFrameNanos = 0L;
        worstFrameEngineNanos = 0L;
        worstFrameMemoryDelta = 0L;
    }

    /**
     * Nombre de trames dessinées depuis la construction (diagnostic).
     *
     * @return le nombre de dessins
     */
    public long frameCount() {
        return frameCount;
    }

    /**
     * Cuissons de plans de rendu depuis la dernière invalidation :
     * après quelques trames, le cache travaille et ce compte stagne.
     *
     * @return le nombre de cuissons
     */
    public long renderCacheBakes() {
        return renderCache.bakes();
    }

    /**
     * Reprises par contenu depuis la dernière invalidation : les lignes
     * identiques partagent leur rendu.
     *
     * @return le nombre de reprises
     */
    public long renderCacheKeyHits() {
        return renderCache.keyHits();
    }

    /**
     * Passages par le chemin rapide (identité d'entrée, aucune lecture
     * de texte par trame).
     *
     * @return le nombre de passages
     */
    public long renderCacheSlotHits() {
        return renderCache.slotHits();
    }

    /**
     * OUVRE UN DOCUMENT D'UN SEUL TRAIT (la demande du terrain :
     * « trop de méthodes dans le sample qui devraient être dans
     * l'éditeur — l'intégration doit être facile ») : le langage et
     * le texte se posent, les EXTRAITS DU LANGAGE s'inscrivent au
     * registre (le squelette au caret — « l'hôte y vit », dit le
     * rapport des popups, mais le STANDARD y vit aussi : le porteur
     * n'inscrit que ses propres extraits PAR-DESSUS), le document
     * s'enregistre aux FICHIERS RÉCENTS (la carte des récents y le
     * rouvre au doigt — le porteur dit comment).
     *
     * @param language     le langage du document, {@code null} toléré (la
     *                     famille neutre le remplace)
     * @param text         le texte du document, {@code null} toléré (vide)
     * @param documentName le nom du document (l'étiquette du récent)
     * @param reopen       la réouverture du document (le récent y
     *                     part), null pour nul récent
     */
    public void openDocument(LanguageSyntax language, String text,
            String documentName, Runnable reopen) {
        // LA FRONTIÈRE DE LA RÉFÉRENCE (le terrain du
        // jour trois : « l'ouverture d'un type de fichier non supporté
        // crashe l'application ») : la langue null et le texte null
        // deviennent la famille neutre et le texte vide — JAMAIS une
        // NPE (openDocument(null, …) tuait sur language.name() à la
        // ligne suivante, setLanguage(null, …) mourait plus loin au
        // requireNonNull du SyntaxDocument). Le garde vit AU TRAIT
        // D'ENTRÉE, pas dans la javadoc.
        language = language != null ? language : Languages.PLAIN;
        text = text != null ? text : "";
        setLanguage(language, text);
        snippetRegistry().clear();
        for (SnippetRegistry.Snippet snippet
                : SnippetRegistry.standard(language.name())) {
            snippetRegistry().register(snippet);
        }
        if (reopen != null) {
            recentFiles().recordFile(documentName,
                    android.os.SystemClock.uptimeMillis(), reopen);
        }
    }

    /**
     * Change de langage : le texte est remplacé (une transaction, donc
     * annulable) et un nouveau document de coloration s'ouvre — le
     * haut du document s'affiche, le remplissage repart.
     *
     * <p>LA FRONTIÈRE : une langue {@code null} sert la
     * famille neutre ({@link Languages#PLAIN}) et un texte {@code null}
     * devient vide — l'ouverture d'un document inconnu ne crashe
     * JAMAIS l'atelier (la recette de la référence : la langue null
     * devient l'EmptyLanguage à la frontière, jamais la NPE au cœur
     * du moteur).</p>
     *
     * @param language descripteur du langage, {@code null} toléré (la
     *                 famille neutre le remplace)
     * @param text     texte du document, {@code null} toléré (vide)
     */
    public void setLanguage(LanguageSyntax language, String text) {
        // LA FRONTIÈRE DE LA RÉFÉRENCE : un hôte qui
        // résout mal sa langue (extension inconnue, lecteur qui rend
        // null) ne crashe plus l'atelier — la famille neutre sert le
        // document, le journal le dit UNE fois (la leçon de sora : la
        // langue null devient l'EmptyLanguage à la frontière, jamais
        // une NPE au cœur du moteur).
        if (language == null) {
            language = Languages.PLAIN;
            if (unarmedLanguageLogged.compareAndSet(false, true)) {
                android.util.Log.w("PigmaEditor",
                        "setLanguage(null) : la famille neutre sert le "
                                + "document (le garde du chantier 160)");
            }
        }
        if (text == null) {
            text = "";
        }
        // le même texte au même langage : le document ouvert EST déjà
        // exact — le re-ouvrir ne doit ni relancer le fond ni recuire
        // les plans. Le relevé 15 l'impose : sept réouvertures du même
        // texte hors normes y ont relancé le lexage à chaque fois
        // (436-1101 ms de fond, ~50 Mo de jetons à recycler par passe)
        // — la réouverture ne porte plus que l'état de la vue
        if (syntax != null && language == this.language
                && text.length() == buffer.length()
                && text.contentEquals(buffer)) {
            reopenSameDocument();
            return;
        }
        this.language = language;
        // LA RÉFÉRENCE DES BARRES meurt avec son document : une base
        // d'un autre texte y peindrait des mensonges (l'hôte la repose
        // à l'ouverture du nouveau document)
        removeCallbacks(changeRecompute);
        changeBase = null;
        changeStretches = List.of();
        revertCard.close();
        // le fil de fond s'arrête avant le détachement : sa tranche en
        // cours finit sur l'ancien document, le nouveau partira sien
        backgroundFill.stop();
        // l'analyse se suspend : l'écouteur du panneau est notifié
        // APRÈS le remplacement du texte mais AVANT l'ouverture des
        // nouveaux documents — démarrer une passe dans cette fenêtre
        // lexe les ANCIENS jetons dans le NOUVEAU texte (le harnais
        // l'a épinglé au changement du fichier hors normes)
        analysisSuspended = true;
        syntax.detach();
        structure.detach();
        // l'annotateur s'éteint AVANT le remplacement : l'écouteur du
        // panneau peut lire pendant la transaction (l'ancien annotateur
        // découperait ses anciens jetons dans le nouveau texte — le
        // harnais l'a épinglé). L'analyse suit : l'index, les
        // diagnostics ET LA PASSE EN COURS de l'ancien document n'y ont
        // plus de cours (une tranche postée qui revient trouve la
        // passe close et s'arrête seule)
        semantic = null;
        symbolIndex = null;
        diagnostics = null;
        indexBuilder = null;
        diagnosticsBuilder = null;
        analysisRevision = -1;
        lastAnalysisStartNanos = -Long.MAX_VALUE / 2;
        suggestionWordStart = -1;
        // T4 : la remise à zéro transitoire (composition, poignée,
        // fantôme, minuteries, drapeau, mot) — le document change
        resetTransientUi();
        // LE CHANGEMENT DE CONTEXTE (D-P4) : le document change — le
        // gestionnaire range TOUT, la liste inscrite y vit ENTIÈRE
        // (aucune carte ne reste sur le carreau — le popup fantôme
        // naissait d'une liste de fermeture qui oubliait une carte :
        // la complétion d'avant y restait vivante, invisible)
        popups.contextLost();
        // le document change SOUS la façade du serveur (A4) : ses
        // réponses en vol se périment — aucune carte ne s'ouvrira du
        // document d'avant dans le texte neuf. Les vues du serveur
        // (surlignages, indices, plis, jetons) parlaient de l'ancien
        // texte : elles se rangent ici — PAS à la réouverture du même
        // (le texte n'a pas bougé, les plans cuits y restent)
        tellDocumentChanged();
        setServerHighlights(List.of());
        setInlayHints(List.of());
        setServerFoldRegions(null);
        setServerSemantics(List.of());
        quickActionsRevision = -1;
        quickActions = List.of();
        // autre document : l'histoire locale du précédent n'y désigne
        // plus rien (les lignes d'avant parlent d'un autre texte)
        localHistory.clear();
        // autre document : la sélection n'y désigne plus rien, la
        // recherche non plus
        selection.setAnchor(-1);
        search.forget();
        try (TextTransaction transaction = undoStack.newTransaction()) {
            transaction.replace(0, buffer.length(), text);
        }
        // le chargement n'est pas une édition à défaire : l'histoire
        // repart vide (les unités de l'ancien texte y désigneraient
        // des décalages sans sens dans le nouveau)
        undoStack.clear();
        syntax = SyntaxDocument.open(buffer, language);
        structure = StructureDocument.open(buffer, syntax);
        semantic = SemanticDocument.open(buffer, syntax, structure,
                new JavaDeclarations());
        backgroundFill = BackgroundFill.start(syntax);
        // l'ouverture du document relance le fond : le kick ne vivait
        // qu'au premier DESSIN — un hôte qui ouvre un texte sans trame
        // (le harnais qui attend awaitBackgroundFill, l'activité en
        // arrière-plan) gardait un préfixe vide pour toujours
        ensureFill();
        // les nouveaux documents sont ouverts : la fenêtre de
        // suspension se referme, l'analyse repartira sur la demande
        analysisSuspended = false;
        // autre document : les plis de l'ancien n'y ont plus de sens
        folds.clear();
        rebuildFoldLayout();
        resetFrameStats();
        // autre langage : les plans portent des couleurs résolues, tout
        // recuit (sans retokeniser — le nouveau document lexe à la demande)
        renderCache.invalidate();
        scrollY = 0.0f;
        scrollX = 0.0f;
        // T5 : UN FICHIER NEUF PART DU DÉBUT — le caret posé à 0
        // explicitement (le clamp seul laissait le caret de l'ancien
        // document là où il était : l'ouverture de B gardait le
        // milieu de A)
        selection.setAnchor(-1);
        selection.setCaret(0);
        caretViewport.clampCaret();
        caretViewport.ensureCaretVisible();
        // T3 : le clavier repart neuf (la composition de l'ancien
        // texte n'y poursuivra pas le document neuf)
        restartInputForNewDocument();
        // la salve du fond attend la fin de la trame d'ouverture (le
        // ensureFill de onDraw la relance) : le premier dessin du gros
        // fichier ne la paie plus
        invalidate();
    }

    /**
     * LA REMISE À ZÉRO TRANSITOIRE (T4 du prompt onglets) : ce qui
     * ne survit PAS au changement de document — la composition du
     * clavier (ses offsets parlaient de l'ancien texte), la poignée
     * de sélection traînée, le texte fantôme, les minuteries de la
     * pastille de diagnostic et de la complétion (le prompt problème
     * 2 : aucune minuterie ne survit au changement), le drapeau de
     * frappe et son mot, le nom de document en attente. Ce que
     * {@code popups.contextLost()} range déjà (les cartes et la
     * popup d'info) n'y figure pas.
     */
    private void resetTransientUi() {
        clearComposing();
        touch.releaseHandle();
        dismissGhost();
        removeCallbacks(completionIdleClose);
        // la pastille de diagnostic vit sa durée : le changement de
        // document la range d'office (sa ligne parlait de l'ancien
        // texte)
        diagnosticBadgeLine = -1;
        suggestionsArmed = false;
        suggestionWordStart = -1;
        suggestionController.forgetPendingDocumentation();
    }

    /**
     * Le clavier repart NEUF au changement de document (T3 du prompt
     * onglets) : la composition et les suggestions du clavier
     * poursuivaient le nouveau document avec des offsets qui ne lui
     * correspondaient pas — {@code restartInput} lui redemande une
     * connexion fraîche (si la vue est attachée et porte le focus).
     */
    private void restartInputForNewDocument() {
        // le monitor du clavier flottant ne survit pas à la connexion
        // neuve : le clavier redemandera s'il veut
        // encore écouter l'ancre
        imeAnchorMonitored = false;
        imeReportScheduled = false;
        if (isAttachedToWindow() && hasFocus()) {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            getContext().getSystemService(
                                    android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.restartInput(this);
            }
        }
    }

    /**
     * La réouverture du même document : le lexage, l'analyse et les
     * plans cuits restent (le texte n'a pas bougé) — la sélection, la
     * recherche, la popup, les plis, l'historique à défaire et le
     * défilement repartent, comme à toute ouverture. Le fond, s'il
     * court encore, continue : il remplit déjà ce document.
     */
    private void reopenSameDocument() {
        selection.setAnchor(-1);
        touch.releaseHandle();
        search.forget();
        // T4 : la remise à zéro transitoire (composition, fantôme,
        // minuteries, drapeau, mot) — le document se ROUVRE
        resetTransientUi();
        // T3 : le clavier repart neuf
        restartInputForNewDocument();
        // le document se ROUVRE : le contexte se perd — le
        // gestionnaire range TOUT (la popup d'info d'avant, la carte
        // d'usages ancrée au caret d'avant — le fantôme y mourait)
        popups.contextLost();
        tellDocumentChanged();
        undoStack.clear();
        folds.clear();
        rebuildFoldLayout();
        resetFrameStats();
        scrollY = 0.0f;
        scrollX = 0.0f;
        caretViewport.clampCaret();
        caretViewport.ensureCaretVisible();
        invalidate();
    }



    /**
     * T6 DU PROMPT ONGLETS — RÉACTIVER L'ONGLET COURANT SANS LE
     * RÉINITIALISER. L'hôte à onglets rappelle l'onglet VIVANT (le
     * tap sur l'onglet déjà affiché, le retour de l'hôte) : rien ne
     * doit repartir — ni l'annulation, ni le défilement, ni les
     * plis, ni le caret, ni la sélection. Seul l'état TRANSITOIRE se
     * range (resetTransientUi : la composition du clavier, les
     * minuteries, le fantôme, le drapeau de complétion) et le
     * contexte des popups (les cartes d'avant ne parlent plus du
     * texte d'à présent). La différence avec openDocument : ouvrir
     * LE MÊME texte par openDocument repart de zéro (annulation,
     * plis, défilement — « ouvrir à neuf le même texte ») ;
     * activateDocument garde TOUT (« revenir à l'onglet vivant »).
     */
    public void activateDocument() {
        resetTransientUi();
        popups.contextLost();
        invalidate();
    }

    /**
     * L'identité du document courant côté hôte (A3) : ce que
     * {@link #setHostDocument(Object)} a posé ou ce que
     * {@link #restoreState(DocumentState)} a rendu — null si l'hôte
     * n'en pose pas.
     *
     * @return l'identité de l'hôte, possiblement null
     */
    public Object hostDocument() {
        return hostDocument;
    }

    /**
     * Pose l'identité du document courant côté hôte (A3) : un objet
     * opaque (un URI, une clé de base) — la vue ne l'interprète
     * jamais, {@link #saveState()} le transporte et
     * {@link #restoreState(DocumentState)} le rend.
     *
     * @param identity l'identité de l'hôte, null permise
     */
    public void setHostDocument(Object identity) {
        hostDocument = identity;
    }

    /**
     * Pose l'écouteur du CHANGEMENT de document (A4) : il court à
     * toute ouverture — l'autre texte comme la réouverture du même
     * (les deux perdent le contexte). La façade du serveur de
     * langage y branche la péremption de ses réponses en vol.
     *
     * @param listener l'écouteur, null pour le ranger
     */
    public void setDocumentChangeListener(Runnable listener) {
        documentChangeListener = listener;
    }

    /** Le document vient de changer : l'écouteur y court (nul s'il
     * n'en vit pas). */
    private void tellDocumentChanged() {
        if (documentChangeListener != null) {
            documentChangeListener.run();
        }
    }

    /**
     * L'état d'un document ouvert (A3) : ce qu'un hôte à onglets
     * sauvegarde d'un onglet avant d'en ouvrir un autre. Immuable —
     * l'aller-retour {@link #saveState()}/{@link #restoreState(DocumentState)}
     * le porte tel quel.
     *
     * @param language     le langage du document, jamais {@code null}
     * @param text         le texte du document (vide si nul)
     * @param caret        l'offset du curseur
     * @param anchor       l'ancre de la sélection (-1 : aucune)
     * @param scrollX      le défilement horizontal (px)
     * @param scrollY      le défilement vertical (px)
     * @param foldedLines  les en-têtes repliés, triés (vide si nuls)
     * @param history      l'historique d'annulation (vide si nul)
     * @param hostDocument l'identité du document côté hôte, opaque
     *                     pour la vue (null permise)
     */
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

    /**
     * Change de thème à chaud : aucune retokenisation, les jetons
     * portent des portées, la couleur se résout au dessin.
     *
     * @param newTheme     thème résolu, jamais {@code null}
     * @param newBackground couleur ARGB du fond
     */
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
        setPopupStyle(restylePopupForTheme(popupStyle, newBackground, dark));
        theme = newTheme;
        themeBackground = newBackground;
        syncStickyPaints();
        // le peintre suit le thème : la couleur du texte (les
        // ligatures et le placeholder s'y teintent)
        painter.applyTheme(newTheme.defaultColor());
        // les plans portent des couleurs résolues : re-rendu, jamais
        // retokenisation (la première coloration du panneau ne bouge pas)
        renderCache.invalidate();
        // le rendu de la loupe porte les couleurs du thème aussi
        loupeLine = null;
        loupeLineIndex = -1;
        invalidate();
    }

    /**
     * Le style des popups recalé au fond du thème : le fond des
     * cartes en prend la teinte (translucide — la vue se lit dessous),
     * les encres s'inversent au fond sombre, l'accent s'y calme ; les
     * tailles, hauteurs et la forme restent celles de l'hôte (le
     * style ne porte que des couleurs ici).
     *
     * @param base       le style courant (celui de l'hôte ou le recalé)
     * @param background le fond du thème posé
     * @param dark       vrai quand le fond est sombre
     * @return le style recalé, jamais null
     */
    private static PopupStyle restylePopupForTheme(PopupStyle base,
            int background, boolean dark) {
        // le fond des cartes : la teinte du thème, OPAQUE (la facture de
        // la référence — surfaceContainerHigh : le code y transparaît
        // jamais, « opaque, comme la palette de commandes »)
        int cardBackground = (background & 0x00FFFFFF) | 0xFF000000;
        int cardBorder = dark ? 0xFF3A3A40 : 0xFFB5B5B5;
        PopupStyle.Builder builder = PopupStyle.builder()
                .backgroundArgb(cardBackground)
                .borderArgb(cardBorder)
                .textArgb(dark ? 0xFFE8EAED : 0xFF202124)
                .hintArgb(dark ? 0xFF9AA0A6 : 0xFF80868B)
                .secondaryArgb(dark ? 0xFFBDC1C6 : 0xFF5F6368)
                .accentArgb(dark ? 0xFF8AB4F8 : 0xFF1A73E8)
                .errorArgb(dark ? 0xFFF28B82 : 0xFFD93025)
                .warningArgb(dark ? 0xFFFDD663 : 0xFFF9AB00)
                .lightbulbArgb(dark ? 0xFFFDD663 : 0xFFF5C518);
        return builder
                .textSizeSp(base.textSizeSp())
                .secondarySizeSp(base.secondarySizeSp())
                .rowHeightDp(base.rowHeightDp())
                .headerHeightDp(base.headerHeightDp())
                .minCardWidthDp(base.minCardWidthDp())
                .maxCardWidthDp(base.maxCardWidthDp())
                .cornerRadiusDp(base.cornerRadiusDp())
                .fontScale(base.fontScale())
                .build();
    }

    /**
     * Pile d'annulation de la vue : les boutons de l'hôte l'appellent.
     *
     * @return la pile, jamais {@code null}
     */
    public UndoStack getUndoStack() {
        return undoStack;
    }

    /**
     * Annule la dernière unité (le bouton de l'hôte y passe : le geste
     * porte son étiquette à l'historique local).
     */
    public void undo() {
        pendingEditLabel = "annulation";
        undoStack.undo();
        // LA COMPOSITION MEURT À L'ANNULATION (la
        // facture IME de la référence) : le clavier ne poursuit
        // JAMAIS le document défait avec des offsets morts — la
        // composition se range, la connexion repart NEUVE (le
        // même relevé que la référence : notifyIMEExternalCursorChange)
        clearComposing();
        restartInputForNewDocument();
    }

    /**
     * Rétablit la dernière unité annulée (le bouton de l'hôte y passe :
     * le geste porte son étiquette à l'historique local).
     */
    public void redo() {
        pendingEditLabel = "rétablissement";
        undoStack.redo();
        // LA COMPOSITION MEURT AU RÉTABLISSEMENT : la
        // même hygiène que l'annulation — le clavier repart neuf
        clearComposing();
        restartInputForNewDocument();
    }

    /**
     * Offset du curseur, en unités de code UTF-16.
     *
     * @return la position du curseur dans le texte
     */
    public int getCaretOffset() {
        return selection.caret();
    }

    /**
     * La largeur d'un glyphe de la police à espacement fixe (l'hôte
     * calcule ses propres repères de toucher avec).
     *
     * @return la largeur de « M » en pixels
     */
    public float charWidth() {
        return charWidth;
    }

    /**
     * La minimap vit-elle à l'écran (la carte du document au bord
     * droit et sa colonne de pastilles).
     *
     * @return vrai si la minimap se dessine
     */
    public boolean isMinimapEnabled() {
        return minimapEnabled;
    }

    /**
     * La minimap se pose ou se retire (l'hôte décide — un écran
     * étroit s'en passe, la zone rend son espace au texte). Le retrait
     * ne touche ni le tampon ni la coloration.
     *
     * @param enabled vrai pour dessiner la minimap
     */
    public void setMinimapEnabled(boolean enabled) {
        if (minimapEnabled == enabled) {
            return;
        }
        minimapEnabled = enabled;
        invalidate();
    }

    /**
     * Le texte de RÉFÉRENCE des barres de changement : ce que le
     * document disait quand l'hôte l'a pris en charge (le dernier
     * dépôt chez un hôte qui en connaît un — le texte à l'ouverture
     * chez un autre). L'hôte le pose à l'ouverture du fichier et le
     * RE-pose à chaque état qui change la référence (un dépôt posé,
     * une branche changée) ; {@code null} les retire. La référence
     * MEURT avec son document : l'ouverture d'un autre document la
     * range (l'hôte la repose après l'ouverture).
     *
     * <p>Les barres vivent à la frappe : le diff court un moment
     * après la PAUSE (rien ne recourt à chaque caractère — la
     * hauteur suit la mise en page, les plis compactent), au fil de
     * la trame, borné par la porte du hors normes (un document
     * démesuré ne diff jamais) et le plafond de recherche (un
     * intervalle démesuré se dit remplacé d'une traite). Hors
     * référence, rien ne se peint.</p>
     *
     * @param base le texte de référence, {@code null} pour retirer les barres
     */
    public void setChangeBase(String base) {
        if (java.util.Objects.equals(base, changeBase)) {
            return;
        }
        changeBase = base;
        removeCallbacks(changeRecompute);
        if (base == null) {
            changeStretches = List.of();
            invalidate();
            return;
        }
        post(changeRecompute);
    }

    /**
     * LE FOURNISSEUR DE BLAMES de l'hôte : le récit du dépôt se lit
     * à la fin de la ligne du caret, au REPOS du curseur (450 ms —
     * la marche du code ne le fait pas clignoter). Une ligne DANS un
     * étirement de changement n'a pas de ligne sous elle : le « non
     * déposé » s'y lit. La référence des barres porte la
     * correspondance — sans elle (ou sans fournisseur), aucun blame
     * en ligne.
     *
     * @param provider le fournisseur (une ligne de la référence y
     *                 dit son texte), null pour ranger le récit
     */
    public void setBlameProvider(BlameProvider provider) {
        blameProvider = provider;
        removeCallbacks(blameRest);
        blameTrackedLine = -1;
        blameShownLine = -1;
        invalidate();
    }

    /**
     * Le nombre d'étirements changés contre la référence — la lecture
     * de l'hôte (un état peut y dire ses modifications).
     *
     * @return le compte des étirements, zéro sans référence
     */
    public int changeStretchCount() {
        return changeStretches.size();
    }

    /** L'écouteur de la flèche d'exécution d'un test (l'hôte y lance le sien). */
    private TestLineListener testLineListener;

    /**
     * L'écouteur du tap sur la flèche d'exécution d'un test : la
     * gouttière pose la flèche à la ligne de l'annotation de test,
     * le tap y dit la ligne à l'hôte — l'hôte qui n'en veut pas n'y
     * branche rien, la flèche demeure une indication muette.
     *
     * @param listener l'écouteur, {@code null} pour rien
     */
    public void setTestLineListener(TestLineListener listener) {
        testLineListener = listener;
    }

    /**
     * L'écouteur du tap sur la flèche d'exécution d'un test : la
     * ligne de l'annotation touchée y voyage (l'hôte y lance le test
     * qu'il connaît — Pigma n'en exécute aucun, il décore).
     */
    public interface TestLineListener {

        /**
         * La flèche d'exécution d'un test s'est tapée.
         *
         * @param line l'indice de la ligne de l'annotation
         */
        void onTestLineTapped(int line);
    }

    /**
     * Arme le recalcul différé des étirements : la PAUSE de frappe
     * seule le déclenche (le doigt qui court ne paie pas de diff).
     */
    private void scheduleChangeRecompute() {
        removeCallbacks(changeRecompute);
        if (changeBase != null) {
            postDelayed(changeRecompute, CHANGE_DEBOUNCE_MILLIS);
        }
    }

    /**
     * Recalcule les étirements contre la référence : la pause de
     * frappe y prend le texte ET la révision (au fil de la trame),
     * le DIFF court au fil d'arrière-plan (mesuré : 5-25 ms sur
     * 50 000 lignes au fil de la trame — un à deux cadres de retard
     * y vivaient) ; la publication ne rend que si la révision n'a
     * pas bougé (la frappe suivante l'invalide : la publication
     * s'annule, la pause suivante remettra le couvert). Les portes
     * restent (le hors normes ne diff pas, l'intervalle démesuré se
     * dit remplacé).
     */
    private void recomputeChangeStretches() {
        if (changeBase == null || buffer == null
                || buffer.length() > CHANGE_MAX_CHARS
                || buffer.getLineCount() > CHANGE_MAX_LINES) {
            if (!changeStretches.isEmpty()) {
                changeStretches = List.of();
                invalidate();
            }
            return;
        }
        final String text = buffer.getText(0, buffer.length());
        final String base = changeBase;
        final int revision = buffer.getRevision();
        changeDiffExecutor.execute(() -> {
            final List<LineChange> stretches = LineDiffer.lineChanges(
                    base, text, CHANGE_MAX_EDITS);
            post(() -> {
                // la révision a bougé pendant le diff : la frappe
                // suivante a replanifié, cette publication se jette
                if (buffer != null && buffer.getRevision() == revision) {
                    changeStretches = stretches;
                    invalidate();
                }
            });
        });
    }

    /**
     * L'étirement qui vit à une ligne : celui qui la COUVRE (sa plage
     * neuve l'enserre), ou la suppression qui y naît (sa plage neuve
     * y est vide — le chevron vit à la frontière).
     *
     * @param line l'indice de la ligne
     * @return l'étirement, null quand la ligne ne change pas
     */
    private LineChange changeStretchAt(int line) {
        for (LineChange change : changeStretches) {
            if (change.newStart() <= line && line < change.newEnd()) {
                return change;
            }
            if (change.newStart() == line && change.newEnd() == line) {
                return change;
            }
        }
        return null;
    }

    /**
     * L'étirement visé par un tap : celui de la ligne touchée, sinon
     * le chevron de suppression voisin (il vit à la FRONTIÈRE entre
     * deux lignes : le doigt qui le vise tombe sur l'une ou l'autre).
     *
     * @param line la ligne touchée
     * @param y    l'ordonnée du doigt (px, coordonnées de la vue)
     * @return l'étirement, null quand rien ne change là
     */
    private LineChange changeStretchAtTap(int line, float y) {
        LineChange direct = changeStretchAt(line);
        if (direct != null) {
            return direct;
        }
        float fraction = (y - getPaddingTop() + scrollY) / lineHeight
                - (float) Math.floor((y - getPaddingTop() + scrollY) / lineHeight);
        int neighbour = fraction > 0.5f ? line + 1 : line - 1;
        if (neighbour < 0 || neighbour > buffer.getLineCount()) {
            return null;
        }
        for (LineChange change : changeStretches) {
            if (change.kind() == LineChange.Kind.DELETED
                    && change.newStart() == (fraction > 0.5f ? neighbour : line)) {
                return change;
            }
        }
        return null;
    }

    /**
     * Ouvre la carte de retour d'un étirement : ses anciennes lignes
     * (celles de la référence) s'y liront, la pastille les y remettra.
     *
     * @param change l'étirement ouvert
     */
    private void openRevertCard(LineChange change) {
        if (changeBase == null) {
            return;
        }
        String[] baseLines = LineDiffer.linesOf(changeBase);
        java.util.ArrayList<String> oldLines = new java.util.ArrayList<>(
                Math.max(0, change.oldEnd() - change.oldStart()));
        for (int at = Math.max(0, change.oldStart());
                at < Math.min(change.oldEnd(), baseLines.length); at++) {
            oldLines.add(baseLines[at]);
        }
        revertCard.open(change, oldLines);
        invalidate();
    }

    /**
     * RESTAURE un étirement : les lignes de la référence qu'il
     * remplacée y reviennent — UNE unité d'annulation (le retour
     * s'annule comme il s'est fait). Les lignes parties de la fin du
     * document y reviennent APRÈS elle ; l'étirement qui court à la
     * fin s'y remplace jusqu'au bout.
     *
     * @param change l'étirement à restaurer
     */
    public void revertChangeStretch(LineChange change) {
        if (changeBase == null || buffer == null || change == null) {
            return;
        }
        String[] baseLines = LineDiffer.linesOf(changeBase);
        int count = buffer.getLineCount();
        if (change.newStart() >= count) {
            // les lignes parties de la FIN : elles reviennent après elle
            String joined = oldLinesJoined(baseLines, change, true);
            pendingEditLabel = "retour";
            editCommands.applyEdit(buffer.length(), buffer.length(), joined);
        } else if (change.newEnd() < count) {
            String joined = oldLinesJoined(baseLines, change, false);
            pendingEditLabel = "retour";
            editCommands.applyEdit(buffer.getLineStart(change.newStart()),
                    buffer.getLineStart(change.newEnd()), joined);
        } else {
            // l'étirement court à la fin du document : la dernière
            // ligne n'a pas de saut après elle
            String joined = oldLinesJoined(baseLines, change, false);
            pendingEditLabel = "retour";
            editCommands.applyEdit(buffer.getLineStart(change.newStart()),
                    buffer.length(), joined);
        }
        revertCard.close();
        invalidate();
    }

    /**
     * Les anciennes lignes d'un étirement, jointes : chaque ligne y
     * porte son saut (le remplacement tombe entre deux débuts de
     * ligne) — ou chaque saut PRÉCÈDE sa ligne quand les lignes
     * reviennent à la toute fin du document.
     */
    private String oldLinesJoined(String[] baseLines, LineChange change,
            boolean leading) {
        StringBuilder out = new StringBuilder();
        for (int at = Math.max(0, change.oldStart());
                at < Math.min(change.oldEnd(), baseLines.length); at++) {
            if (leading) {
                out.append('\n').append(baseLines[at]);
            } else {
                out.append(baseLines[at]).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Les numéros de ligne se dessinent-ils dans la gouttière ?
     *
     * @return vrai si la numérotation vit au panneau
     */
    public boolean isLineNumbersEnabled() {
        return lineNumbersEnabled;
    }

    /**
     * La numérotation de la gouttière se pose ou se retire (le
     * réglage de l'hôte — l'écran étroit y rend vingt dp au texte).
     * Les MARQUEURS y restent (l'erreur, l'ampoule, le point d'arrêt),
     * les PLIS y restent (le chevron et son filet) : seule la colonne
     * des numéros meurt — le double-tap qui y posait le point d'arrêt
     * part avec elle (le panneau sans numéros n'offre plus rien à
     * toucher là).
     *
     * @param enabled vrai pour dessiner les numéros de ligne
     */
    public void setLineNumbersEnabled(boolean enabled) {
        if (lineNumbersEnabled == enabled) {
            return;
        }
        lineNumbersEnabled = enabled;
        applyGutterPadding();
        invalidate();
    }

    /**
     * La hauteur d'une ligne de texte (marge comprise) — l'hôte et
     * le harnais d'intégration y calculent les ordonnées de contact
     * depuis la géométrie RÉELLE de la police du cadre.
     *
     * @return la hauteur de ligne en pixels
     */
    public float lineHeight() {
        return lineHeight;
    }

    /**
     * Les colonnes par niveau d'indentation (les guides de L2 y
     * vivent, le formatage du serveur y règle ses tabulations).
     *
     * @return les colonnes d'un niveau d'indentation
     */
    public int tabSize() {
        return tabColumns;
    }

    /**
     * Les colonnes d'un niveau de tabulation se posent (le réglage
     * de l'hôte — son écran de préférences y vit) : les guides de
     * L2 s'y réalignent à la trame suivante (la table se rebâtit à
     * chaque dessin, le taquet y entre vivant), le formatage du
     * serveur y règle ses tabulations, le compte y reste LISIBLE
     * (les bornes tiennent le taquet dans le corps du texte). La
     * valeur hors bornes s'y resserre, pas d'exception — un réglage
     * importé ou restauré n'y casse jamais le dessin.
     *
     * @param columns les colonnes d'un niveau de tabulation
     */
    public void setTabSize(int columns) {
        int clamped = Math.max(MIN_TAB_COLUMNS,
                Math.min(MAX_TAB_COLUMNS, columns));
        if (tabColumns == clamped) {
            return;
        }
        tabColumns = clamped;
        invalidate();
    }

    /**
     * Une sélection est-elle en cours (l'ancre et le curseur
     * désignent des positions différentes) ?
     *
     * @return vrai si du texte est sélectionné
     */
    public boolean hasSelection() {
        return selection.hasSelection();
    }

    /**
     * Le début de la sélection, en unités de code UTF-16.
     *
     * @return la plus petite des deux bornes, ou la position du
     *         curseur sans sélection
     */
    public int selectionStart() {
        return selection.start();
    }

    /**
     * La fin de la sélection, en unités de code UTF-16.
     *
     * @return la plus grande des deux bornes, ou la position du
     *         curseur sans sélection
     */
    public int selectionEnd() {
        return selection.end();
    }

    /**
     * Le texte sélectionné (le copier de l'hôte, le presse-papiers).
     *
     * @return le texte entre l'ancre et le curseur, vide sans sélection
     */
    public CharSequence selectedText() {
        if (!hasSelection()) {
            return "";
        }
        return buffer.getText(selectionStart(), selectionEnd());
    }

    /**
     * Pose la sélection : l'ancre et le curseur (les bornes se
     * bornent, l'ordre importe peu — le curseur porte la fin visible).
     * Un début égal à la fin réduit la sélection au curseur.
     *
     * @param start une borne (l'ancre si elle précède)
     * @param end   l'autre borne
     */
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

    /**
     * Sélectionne le document entier (le bouton de l'hôte, le menu du
     * clavier) : l'ancre au début, le curseur à la fin.
     */
    public void selectAll() {
        setSelection(0, buffer.length());
    }

    /**
     * Cherche la requête dans tout le document : les correspondances
     * se collectent (au plafond de {@value #SEARCH_MATCH_LIMIT}, le
     * compte le dit), la première après le curseur devient courante
     * et s'amène dans la fenêtre. Une requête vide range la recherche.
     *
     * @param query le texte cherché, exact (la casse compte)
     */
    public void search(String query) {
        search(query, true);
    }

    /**
     * Cherche la requête dans tout le document, LA CASSE À LA CARTE
     * (la demande P3 du filet de l'hôte : le chercher exact ou à la
     * casse près — « SELECT » y trouve « select »). Une requête vide
     * range la recherche.
     *
     * @param query         le texte cherché
     * @param caseSensitive vrai : la casse compte (l'exact, le
     *                      défaut) ; faux : la casse s'oublie
     */
    public void search(String query, boolean caseSensitive) {
        dismissInfoPopup();
        if (query == null || query.isEmpty()) {
            clearSearch();
            return;
        }
        search.search(query, caseSensitive);
    }

    /**
     * La correspondance suivante (la recherche boucle : après la
     * dernière vient la première).
     */
    public void searchNext() {
        search.next();
    }

    /** La correspondance précédente (la recherche boucle aussi en arrière). */
    public void searchPrevious() {
        search.previous();
    }

    /**
     * Le nombre de correspondances de la recherche courante (le
     * plafond compris : le compte s'arrête à
     * {@value #SEARCH_MATCH_LIMIT}).
     *
     * @return le nombre de correspondances trouvées, 0 sans recherche
     */
    public int searchMatchCount() {
        return search.matchCount();
    }

    /**
     * L'index de la correspondance courante (0-based), -1 sans
     * correspondance — la feuille du bas affiche « courant+1/total ».
     *
     * @return l'index de la correspondance courante
     */
    public int searchCurrentIndex() {
        return search.currentIndex();
    }

    /** Range la recherche (les teintes disparaissent, la requête s'oublie). */
    public void clearSearch() {
        search.clear();
    }

    /**
     * Remplace la correspondance courante : une transaction, une
     * unité d'annulation, la recherche se relance après (les
     * positions suivantes ont bougé).
     *
     * @param replacement le texte de remplacement
     */
    public void replaceCurrent(String replacement) {
        String query = search.query();
        int current = search.currentIndex();
        int start = search.matchAt(current);
        if (query == null || start < 0) {
            return;
        }
        int end = start + query.length();
        if (end > buffer.length()) {
            return;
        }
        pendingEditLabel = "remplacement";
        editCommands.applyEdit(start, end, replacement);
        search(search.query());
    }

    /**
     * Remplace TOUTES les correspondances en une transaction (une
     * seule unité d'annulation) : les remplacements se font de la
     * fin vers le début — les positions antérieures restent valides,
     * rien ne se recalcule en cours de passe. La recherche se relance
     * après.
     *
     * @param replacement le texte de remplacement
     * @return le nombre de remplacements faits
     */
    public int replaceAll(String replacement) {
        String query = search.query();
        int[] matches = search.matches();
        if (query == null || matches.length == 0) {
            return 0;
        }
        pendingEditLabel = "remplacement global";
        // un instantané avant la transaction : l'écouteur du tampon
        // (notifié au PREMIER remplacement) range la recherche — la
        // boucle doit tenir ses positions, pas celles du champ
        int count = matches.length;
        int firstStart = matches[0];
        try (TextTransaction transaction = undoStack.newTransaction()) {
            for (int m = count - 1; m >= 0; m--) {
                int start = matches[m];
                int end = start + query.length();
                if (end > buffer.length()) {
                    continue;
                }
                transaction.replace(start, end, replacement);
            }
        }
        selection.setAnchor(-1);
        selection.setCaret(Math.min(firstStart + replacement.length(), buffer.length()));
        search(search.query());
        return count;
    }

    /**
     * Pose les remplacements du serveur de langage (la correction
     * rapide, le renommage, le formatage) : chaque plage LSP se
     * remplace par son texte neuf, TOUT en une transaction — une
     * seule unité d'annulation (la façon d'Android Studio : un
     * renommage s'annule d'un geste). Les remplacements se posent du
     * DERNIER au PREMIER pour que les plages ne bougent pas (la règle
     * du protocole : les plages vivent dans le document d'avant).
     *
     * @param edits les remplacements du serveur, jamais null
     * @return vrai quand au moins un remplacement s'est posé
     */
    public boolean applyTextEdits(List<jo.pigma.lsp.LspTextEdit> edits) {
        if (edits == null || edits.isEmpty()) {
            return false;
        }
        boolean applied = false;
        try (TextTransaction transaction = undoStack.newTransaction()) {
            for (int edit = edits.size() - 1; edit >= 0; edit--) {
                jo.pigma.lsp.LspTextEdit change = edits.get(edit);
                // les positions du serveur datent du texte qu'il a
                // vu — l'édition depuis peut raccourcir la ligne :
                // la conversion se borne au texte vivant, un edit
                // hors texte s'ignore (jamais une exception de
                // correctif)
                int start = offsetOfPositionClamped(
                        change.range().start().line(), change.range().start().character());
                int end = offsetOfPositionClamped(
                        change.range().end().line(), change.range().end().character());
                if (start >= 0 && end >= start && end <= buffer.length()) {
                    transaction.replace(start, end, change.newText());
                    applied = true;
                }
            }
        }
        if (applied) {
            selection.setAnchor(-1);
            selection.setCaret(Math.min(selection.caret(), buffer.length()));
            invalidate();
        }
        return applied;
    }

    /**
     * Le mot au curseur (les bornes du mot se lisent dans la fenêtre
     * de la ligne) : le renommage du serveur le porte, la façade y
     * lit le symbole. Vide quand le curseur ne porte pas de mot.
     *
     * @return le mot au curseur, vide sinon
     */
    public String wordAtCaret() {
        int caret = Math.min(selection.caret(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        int wordStart = caretViewport.wordBoundsStart(caret, lineStart);
        int wordEnd = caretViewport.wordBoundsEnd(caret, lineEnd);
        return wordEnd > wordStart ? buffer.getText(wordStart, wordEnd) : "";
    }

    /**
     * Le décalage du SYMBOLE au curseur — la position que le protocole
     * veut pour questionner un symbole. Le long-clic sélectionne le mot
     * et place le curseur à sa FIN : une position hors du jeton
     * ([début, fin)) fait répondre « aucune définition » au serveur
     * (le terrain du goto mort : chaque requête partait d'un décalage
     * qui ne portait plus le symbole). Le DÉBUT du mot y part donc —
     * le milieu du mot au curseur, le début quand le curseur ferme le
     * mot, le curseur tel quel quand il ne porte pas de mot.
     *
     * @return le décalage du symbole au curseur
     */
    public int symbolOffsetAtCaret() {
        int caret = Math.min(selection.caret(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        int lineStart = buffer.getLineStart(line);
        return caretViewport.wordBoundsStart(caret, lineStart);
    }

    /**
     * La carte de recherche, DESSINÉE DANS LA VUE — jamais de
     * fenêtre flottante, pas de jeton de fenêtre, pas de conflit de
     * focus avec l'IME. La carte ne prend
     * jamais le focus ; le clavier reste à l'éditeur, qui lui rend
     * les verdicts des touches (le contrat d'entrée route la frappe
     * vers la carte ouverte). Elle se pose AU CARET (dessous si elle
     * tient, dessus sinon, bornée aux murs) et le suit à chaque
     * dessin. Un nouvel appel la range aussi — le bouton
     * « Rechercher » de l'hôte fait bascule.
     */
    public void toggleSearchPopup() {
        if (searchBar != null && searchBar.isShown()) {
            dismissSearchPopup();
            return;
        }
        if (searchBar == null) {
            searchBar = new SearchBar(dp(1));
            popupRegistry.registerLazy(searchBar::setStyle, null);
            searchBar.bind(this);
            // la barre s'instruit au gestionnaire — sa fermeture et sa
            // vie y demeurent (l'inscription unique de toutes les
            // popups, D-P4)
            popups.register(searchBar, PopupHost.Role.KEYBOARD,
                    searchBar::hide, searchBar::isShown);
        }
        searchBar.show();
        // L'EXCLUSION MUTUELLE (D-P4) : la barre qui ouvre devient LA
        // carte active — toute carte flottante ou à champ vivante se
        // range (l'ouverture exclusive d'une carte à la fois)
        popups.shown(searchBar);
        // la carte naît clavier levé : le champ de requête attend une
        // frappe — le clavier logiciel se montre dès l'ouverture, sinon
        // le doigt qui vise le champ ne lève jamais rien (la carte ne
        // prend jamais le focus elle-même : le clavier reste à l'éditeur)
        openKeyboard();
        invalidate();
    }

    /**
     * Range la carte de recherche (la croix, la bascule) : la
     * requête se vide, la recherche se range avec.
     */
    public void dismissSearchPopup() {
        if (searchBar != null && searchBar.isShown()) {
            popups.dismiss(searchBar);
            clearSearch();
            invalidate();
        }
    }

    /**
     * La carte « aller à la ligne », dessinée dans la vue,
     * posée au caret, le clavier délégué — les chiffres s'y posent, la
     * validation y va, la croix la range. La
     * même bascule, le même rangement que la recherche.
     */
    public void toggleGotoPopup() {
        if (gotoBar != null && gotoBar.isShown()) {
            dismissGotoPopup();
            return;
        }
        if (gotoBar == null) {
            gotoBar = new GotoBar(dp(1));
            popupRegistry.registerLazy(gotoBar::setStyle, gotoBar::setStrings);
            gotoBar.bind(this);
            // la barre s'instruit au gestionnaire (l'inscription unique)
            popups.register(gotoBar, PopupHost.Role.KEYBOARD,
                    gotoBar::hide, gotoBar::isShown);
        }
        gotoBar.show();
        // L'EXCLUSION MUTUELLE : la barre qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        popups.shown(gotoBar);
        // la carte naît clavier levé : les chiffres attendent une
        // frappe — même règle que la recherche
        openKeyboard();
        invalidate();
    }

    /** Range la carte « aller à la ligne ». */
    public void dismissGotoPopup() {
        if (gotoBar != null && gotoBar.isShown()) {
            popups.dismiss(gotoBar);
            invalidate();
        }
    }

    /**
     * Ouvre la carte « renommer le symbole » au caret : le nom neuf
     * démarre du symbole (la façon d'Android Studio — il se corrige,
     * il ne se retape pas), la validation part au porteur du
     * renommage (la façade du serveur de langage y branche le
     * protocole), la croix la range. Le clavier se lève : les lettres
     * attendent une frappe — même règle que la recherche.
     *
     * @param symbol le symbole à renommer
     * @param target le porteur du renommage
     */
    public void showRenamePopup(String symbol, RenameCard.RenameTarget target) {
        if (renameBar == null) {
            renameBar = new RenameCard(dp(1));
            popupRegistry.registerLazy(renameBar::setStyle, null);
            renameBar.bind(this);
            // la carte s'instruit au gestionnaire (l'inscription unique)
            popups.register(renameBar, PopupHost.Role.KEYBOARD,
                    renameBar::hide, renameBar::isShown);
        }
        renameBar.setStyle(popupStyle);
        renameBar.show(symbol, target);
        // L'EXCLUSION MUTUELLE : la carte qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        popups.shown(renameBar);
        openKeyboard();
        invalidate();
    }

    /** Range la carte « renommer le symbole ». */
    public void dismissRenamePopup() {
        if (renameBar != null && renameBar.isShown()) {
            popups.dismiss(renameBar);
            invalidate();
        }
    }

    /**
     * LA BARRE D'INSTRUCTION DE L'ASSISTANT (B3) : la SÉLECTION se
     * modifie PAR INSTRUCTION — la barre s'ouvre au caret, le
     * clavier délégué y écrit l'instruction, la validation la porte
     * au porteur (l'assistant y démarre son vol), la croix la range.
     *
     * @param target le porteur de l'instruction
     */
    public void showAiEditPopup(AiEditBar.EditTarget target) {
        if (aiEditBar == null) {
            aiEditBar = new AiEditBar(dp(1));
            popupRegistry.registerLazy(aiEditBar::setStyle, aiEditBar::setStrings);
            aiEditBar.bind(this);
            // la barre s'instruit au gestionnaire (l'inscription unique)
            popups.register(aiEditBar, PopupHost.Role.KEYBOARD,
                    aiEditBar::hide, aiEditBar::isShown);
        }
        aiEditBar.setStyle(popupStyle);
        aiEditBar.setStrings(popupStrings);
        aiEditBar.show(target);
        // L'EXCLUSION MUTUELLE : la barre qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        popups.shown(aiEditBar);
        // la barre naît clavier levé : l'instruction attend une
        // frappe — même règle que la recherche
        openKeyboard();
        invalidate();
    }

    /** Range la barre d'instruction de l'assistant. */
    public void dismissAiEditPopup() {
        if (aiEditBar != null && aiEditBar.isShown()) {
            popups.dismiss(aiEditBar);
            invalidate();
        }
    }

    /** La barre d'instruction de l'assistant, null si jamais ouverte. */
    public AiEditBar aiEditBar() {
        return aiEditBar;
    }

    /**
     * L'APERÇU DE LA MODIFICATION DE L'ASSISTANT (B3) : la réponse
     * qui ÉCRIT se PROPOSE — le texte AVANT, le texte APRÈS, les
     * trois verdicts au pied (Accepter pose en UNE unité
     * d'annulation après vérification, Rejeter jette, Réessayer
     * repose la question).
     *
     * @param instruction l'instruction suscitante, vide permise
     * @param beforeText  le texte que le remplacement vise
     * @param afterText   le texte neuf proposé
     * @param verdicts    les verdicts de l'assistant
     */
    public void showAiDiffPreview(String instruction, String beforeText,
            String afterText, AiDiffCard.Verdicts verdicts) {
        if (aiDiffCard == null) {
            aiDiffCard = new AiDiffCard(dp(1));
            popupRegistry.registerLazy(aiDiffCard::setStyle, aiDiffCard::setStrings);
            aiDiffCard.bind(this, verdicts);
            popups.register(aiDiffCard, PopupHost.Role.FLOATING,
                    aiDiffCard::close, aiDiffCard::isShown);
        } else {
            aiDiffCard.bind(this, verdicts);
        }
        aiDiffCard.setStyle(popupStyle);
        aiDiffCard.setStrings(popupStrings);
        aiDiffCard.open(instruction, beforeText, afterText);
        popups.shown(aiDiffCard);
        invalidate();
    }

    /** Range l'aperçu de la modification de l'assistant. */
    public void dismissAiDiffPopup() {
        if (aiDiffCard != null && aiDiffCard.isShown()) {
            popups.dismiss(aiDiffCard);
            invalidate();
        }
    }

    /** La carte de l'aperçu de l'assistant, null si jamais ouverte. */
    public AiDiffCard aiDiffCard() {
        return aiDiffCard;
    }

    /** La carte « renommer le symbole », null si jamais ouverte (le harnais la lit). */
    public RenameCard renameBar() {
        return renameBar;
    }

    /** La carte de recherche, null si jamais ouverte (le harnais la lit). */
    public SearchBar searchBar() {
        return searchBar;
    }

    /** La carte « aller à la ligne », null si jamais ouverte (le harnais la lit). */
    public GotoBar gotoBar() {
        return gotoBar;
    }

    /**
     * Les popups de la vue s'instruisent auprès du gestionnaire —
     * UNE SEULE FOIS à la naissance, leur fermeture et leur vie y
     * demeurent. La famille FLOTTANTE (l'info, les usages, le
     * sélecteur, le diagnostic, les actions rapides) y vit
     * l'exclusion mutuelle ; les barres à CHAMP (la recherche,
     * l'aller-à, le renommage) s'y inscrivent à LEUR naissance —
     * elles se créent à leur première ouverture ; les cartes de la
     * FRAPPE (la complétion, l'aide aux paramètres) COHABITENT avec
     * la frappe ; la famille de la SÉLECTION (la barre, le
     * débordement, l'historique) vit de son ancre. L'annonce des
     * ouvertures s'y branche — la SOURCE UNIQUE de l'accessibilité.
     */
    /**
     * LES CARTES VIVANTES du registre des popups (l'ordre du
     * registre est l'ordre d'application du style — les cartes
     * paresseuses s'y joignent à leur naissance).
     */
    private void registerPopupStyleSinks() {
        popupRegistry.register(infoPopup::setStyle, null);
        popupRegistry.register(completionCard::setStyle, null);
        popupRegistry.register(signatureCard::setStyle, null);
        popupRegistry.register(selectionBar::setStyle, null);
        popupRegistry.register(overflowCard::setStyle, null);
        popupRegistry.register(historyCard::setStyle, null);
        popupRegistry.register(revertCard::setStyle, null);
        popupRegistry.register(usageCard::setStyle, null);
        popupRegistry.register(colorPickerCard::setStyle, null);
        popupRegistry.register(diagnosticCard::setStyle, null);
        popupRegistry.register(quickActionCard::setStyle, null);
    }

    private void registerPopups() {
        popups.register(infoPopup, PopupHost.Role.FLOATING,
                infoPopup::dismiss, () -> infoPopup.text() != null);
        popups.register(usageCard, PopupHost.Role.FLOATING,
                usageCard::close, usageCard::isShown);
        popups.register(colorPickerCard, PopupHost.Role.FLOATING,
                colorPickerCard::close, colorPickerCard::isShown);
        popups.register(diagnosticCard, PopupHost.Role.FLOATING,
                diagnosticCard::close, diagnosticCard::isShown);
        popups.register(quickActionCard, PopupHost.Role.FLOATING,
                quickActionCard::close, quickActionCard::isShown);
        popups.register(completionCard, PopupHost.Role.TYPING,
                () -> completionCard.set(List.of(), ""),
                completionCard::isShown);
        popups.register(signatureCard, PopupHost.Role.TYPING,
                () -> signatureCard.set(List.of(), 0, 0),
                signatureCard::isShown);
        popups.register(selectionBar, PopupHost.Role.SELECTION,
                selectionBar::hide, selectionBar::isShown);
        popups.register(overflowCard, PopupHost.Role.SELECTION,
                overflowCard::close, overflowCard::isShown);
        popups.register(historyCard, PopupHost.Role.SELECTION,
                historyCard::close, historyCard::isShown);
        // LA PASTILLE DU DIAGNOSTIC (A1) : son état vivait HORS du
        // gestionnaire — le changement de document la laissait vivre
        // trois secondes dans le texte neuf, tapable. Elle s'inscrit
        // au rôle ANCRE : la perte de contexte seule la range (ni
        // l'exclusion mutuelle — le doigt doit la TAPER, ni le tap au
        // texte — le tap suivant la DÉPLACE), sa fermeture vit dans
        // LA liste du gestionnaire, nulle seconde liste de fermeture
        // ne naît
        popups.register(badgePop, PopupHost.Role.ANCHOR,
                this::dismissDiagnosticBadge,
                () -> diagnosticBadgeLine >= 0
                        && System.nanoTime() <= diagnosticBadgeUntilNanos);
        popups.setAnnouncer(card -> {
            String label = announcedPopupLabel(card);
            lastAnnouncedPopupLabel = label;
            announceForAccessibility(label);
        });
    }

    /**
     * La dernière annonce d'ouverture (le harnais la lit — vide :
     * aucune depuis la naissance).
     *
     * @return le libellé annoncé, vide quand rien ne s'ouvrit
     */
    public String lastAnnouncedPopupLabel() {
        return lastAnnouncedPopupLabel;
    }

    /** La dernière annonce d'ouverture (le harnais la lit). */
    private String lastAnnouncedPopupLabel = "";

    /**
     * Le libellé annoncé à l'ouverture d'une carte (l'annonce de la
     * source unique — les rangées en nœuds virtuels viendront avec
     * l'accessibilité des cartes, D-P8).
     */
    private String announcedPopupLabel(Object card) {
        if (card == infoPopup) {
            return assistantAnnounced ? popupStrings.aiAnnounced()
                    : "Documentation ouverte";
        }
        if (card == usageCard) {
            return "Liste des usages ouverte";
        }
        if (card == colorPickerCard) {
            return "Sélecteur de couleur ouvert";
        }
        if (card == diagnosticCard) {
            return "Diagnostics ouverts";
        }
        if (card == quickActionCard) {
            return "Actions rapides ouvertes";
        }
        if (card == searchBar) {
            return "Recherche ouverte";
        }
        if (card == gotoBar) {
            return "Aller à la ligne ouvert";
        }
        if (card == renameBar) {
            return "Renommer le symbole ouvert";
        }
        if (card == aiEditBar) {
            return "Modification par instruction ouverte";
        }
        if (card == aiDiffCard) {
            return "Aperçu de la modification ouverte";
        }
        if (card == targetCard) {
            return "Choix de cibles ouvert";
        }
        if (card == problemsCard) {
            return "Liste des problèmes ouverte";
        }
        if (card == clipboardCard) {
            return "Historique du presse-papiers ouvert";
        }
        if (card == structureCard) {
            return "Structure du fichier ouverte";
        }
        if (card == importBubbleCard) {
            return "Suggestion d'import ouverte";
        }
        if (card == previewCard) {
            return "Définition en aperçu ouverte";
        }
        if (card == gotoCard) {
            return "Aller au symbole ouvert";
        }
        if (card == recentCard) {
            return "Fichiers récents ouverts";
        }
        if (card == renamePreviewCard) {
            return "Aperçu du renommage ouvert";
        }
        if (card == surroundCard) {
            return "Entourer de ouvert";
        }
        if (card == snippetCard) {
            return "Extraits ouverts";
        }
        return "Carte ouverte";
    }

    /**
     * La carte ouverte qui reçoit le clavier (la règle des popups
     * dessinées dans la vue) : la recherche, l'aller-à ou le
     * renommage montrés, aucune sinon.
     */
    private KeyboardCard openCard() {
        if (searchBar != null && searchBar.isShown()) {
            return searchBar;
        }
        if (gotoBar != null && gotoBar.isShown()) {
            return gotoBar;
        }
        if (renameBar != null && renameBar.isShown()) {
            return renameBar;
        }
        // LA BARRE D'INSTRUCTION DE L'ASSISTANT reçoit le clavier
        // pareillement : l'instruction s'y écrit à la frappe (le
        // tampon ne bouge pas)
        if (aiEditBar != null && aiEditBar.isShown()) {
            return aiEditBar;
        }
        // la STRUCTURE (la structure du fichier) reçoit le clavier pareillement : le
        // FILTRE s'y vit à la frappe (les lettres tapées y
        // resserrent la liste, le tampon ne bouge pas)
        if (structureCard != null && structureCard.isShown()) {
            return structureCard;
        }
        // L'ALLER AU SYMBOLE reçoit le clavier pareillement : son
        // FILTRE s'y vit à la frappe (la carte de l'aller — les
        // lettres tapées y resserrent la liste, le tampon ne bouge
        // pas)
        if (gotoCard != null && gotoCard.isShown()) {
            return gotoCard;
        }
        return null;
    }

    /**
     * La popup d'info ancrée : le texte se montre au-dessus de la
     * ligne donnée (sous elle sans la place), bornée aux bords de la
     * vue. L'appui suivant la masque ; une édition la masque aussi.
     *
     * @param text   le texte à montrer, vide ou null pour masquer
     * @param line   la ligne d'ancrage
     * @param column la colonne d'ancrage
     */
    public void showInfoPopup(String text, int line, int column) {
        assistantAnnounced = false;
        infoPopup.show(null, text, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        popups.shown(infoPopup);
        invalidate();
    }

    /**
     * La popup d'info ancrée en documentation rapide : le TITRE (le
     * mot questionné, encre pleine et gras) au-dessus du CORPS (le
     * texte replié à la largeur, multi-lignes) — la réponse d'un
     * survol y passe, la description de l'index local aussi.
     *
     * @param title  le mot questionné, ou null pour aucun titre
     * @param body   le texte du corps, vide ou null pour masquer
     * @param line   la ligne d'ancrage
     * @param column la colonne d'ancrage
     */
    public void showInfoPopup(String title, String body, int line, int column) {
        assistantAnnounced = false;
        infoPopup.show(title, body, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active
        popups.shown(infoPopup);
        invalidate();
    }

    /**
     * La popup d'info ancrée en documentation BALISÉE : le corps y
     * vit au sous-ensemble des serveurs (titres, listes, code,
     * liens) — le corps qui dépasse se DÉFILE au doigt.
     *
     * @param title     le mot questionné, ou null pour aucun titre
     * @param body      le texte du corps, vide ou null pour masquer
     * @param markdown  le corps est-il balisé ?
     * @param line      la ligne d'ancrage
     * @param column    la colonne d'ancrage
     */
    public void showInfoPopup(String title, String body, boolean markdown,
            int line, int column) {
        assistantAnnounced = false;
        infoPopup.show(title, body, markdown, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active
        popups.shown(infoPopup);
        invalidate();
    }

    /**
     * LA POPUP DE L'ASSISTANT (B7 — sa propre voix) : la carte
     * d'attente et ses phrases s'ouvrent au TITRE de l'assistant —
     * l'annonce qui part au service qui parle dit L'ASSISTANT (pas
     * la documentation : le lecteur d'écran sait QUI parle).
     *
     * @param body     le corps (l'attente, une phrase de panne)
     * @param markdown le corps est-il balisé ?
     * @param line     la ligne d'ancrage
     * @param column   la colonne d'ancrage
     */
    public void showAssistantPopup(String body, boolean markdown,
            int line, int column) {
        assistantAnnounced = true;
        infoPopup.show(popupStrings.assistant(), body, markdown,
                line, column);
        popups.shown(infoPopup);
        invalidate();
    }

    /**
     * Remplace la popup d'info par une réponse TARDIVE — le survol
     * asynchrone d'un serveur lent : la question a montré la popup
     * locale (ou rien), la réponse du serveur y revient à son arrivée.
     * Le remplacement ne vaut qu'à la MÊME position : une popup
     * bougée ou rangée n'est pas évincée par une réponse périmée.
     *
     * @param text   la réponse tardive
     * @param line   la ligne d'ancrage de la question
     * @param column la colonne d'ancrage de la question
     * @return vrai si la popup vivait encore à cette position
     */
    public boolean replaceInfoPopup(String text, int line, int column) {
        return replaceInfoPopup(text, false, line, column);
    }

    /**
     * Remplace la popup d'info par une réponse TARDIVE, NUE ou
     * BALISÉE — le survol asynchrone d'un serveur lent : la question
     * a montré la popup locale (ou rien), la réponse du serveur y
     * revient à son arrivée. Le remplacement ne vaut qu'à la MÊME
     * position : une popup bougée ou rangée n'est pas évincée par
     * une réponse périmée.
     *
     * @param text     la réponse tardive
     * @param markdown la réponse est-elle balisée ?
     * @param line     la ligne d'ancrage de la question
     * @param column   la colonne d'ancrage de la question
     * @return vrai si la popup vivait encore à cette position
     */
    public boolean replaceInfoPopup(String text, boolean markdown,
            int line, int column) {
        if (!infoPopup.replace(text, markdown, line, column)) {
            return false;
        }
        invalidate();
        return true;
    }

    /** La ligne d'ancrage de la popup (-1 : aucune). */
    public int infoPopupLine() {
        return infoPopup.line();
    }

    /** La colonne d'ancrage de la popup (-1 : aucune). */
    public int infoPopupColumn() {
        return infoPopup.column();
    }

    /**
     * Le fournisseur d'info de la popup ancrée : l'hôte y branche une
     * source extérieure (un serveur de langage par exemple) — la vue
     * reste au-dessus du protocole, elle ne connaît que la question
     * (où, quel mot) et la réponse (un texte, ou null pour dire
     * « je ne sais pas, demande à l'index local »).
     *
     * <p>Le contrat est ASYNCHRONE (D-P1 du rapport des popups) : la
     * question NE BLOQUE JAMIS le fil d'interface — la popup vit
     * immédiate (son corps dit « … »), la réponse la REMPLACE à son
     * arrivée ; le retour null rend la place à l'index local. La
     * réponse peut venir de N'IMPORTE QUEL fil : la vue y repasse le
     * sien.</p>
     */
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

    /**
     * L'écouteur d'une réponse d'info (tardive ou non) — la vue la
     * ramène à son fil avant d'agir, le fournisseur l'appelle du
     * sien. La réponse porte SON BALISAGE : le corps balisé (le
     * Markdown des serveurs) se rend au sous-ensemble du domaine,
     * le corps nu court tel quel.
     */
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

    /**
     * Branche un fournisseur d'info (null débranche : l'index local
     * reprend la popup).
     *
     * @param provider le fournisseur, ou null
     */
    public void setInfoProvider(InfoPopupProvider provider) {
        infoProvider = provider;
    }

    private InfoPopupProvider infoProvider;

    /**
     * Le fournisseur de complétion : le bandeau peut s'y nourrir
     * d'une source extérieure (un serveur de langage) plutôt que de
     * l'index local. La vue tire à chaque trame — le fournisseur
     * d'aplomb y cache sa réponse (la sienne revient asynchrone :
     * qu'il serve la dernière reçue et invalide la vue quand la
     * neuve arrive, la trame suivante la porte). Les candidats y
     * sont DÉTAILLÉS (le défaut du rapport des popups : le libellé
     * seul y vivait — la nature, le détail, l'obsolescence, la
     * documentation et le remplacement propre du serveur mouraient
     * en chemin).
     */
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

    /**
     * Le résolveur de documentation de complétion : la documentation
     * qui manque au candidat CHOISI s'y demande — le
     * {@code completionItem/resolve} du protocole y répond (le
     * serveur retient la documentation à la sélection seule). La
     * réponse se rend à l'écouteur, jamais en retour (la question
     * part, le fil d'interface n'attend pas — la réponse peut venir
     * de N'IMPORTE QUEL fil, la vue y repasse le sien).
     */
    public interface CompletionDocResolver {

        /**
         * La documentation du candidat demandé.
         *
         * @param entry  le candidat CHOISI (son nom y dit l'identité)
         * @param answer l'écouteur de la réponse
         */
        void documentationFor(CompletionCard.Entry entry, CompletionDocAnswer answer);
    }

    /**
     * L'écouteur d'une réponse de documentation — la vue la ramène à
     * son fil avant d'agir, le résolveur l'appelle du sien.
     */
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

    /**
     * Branche un fournisseur de complétion (null débranche : l'index
     * local reprend le bandeau).
     *
     * @param provider le fournisseur, ou null
     */
    public void setSuggestionProvider(SuggestionProvider provider) {
        suggestionProvider = provider;
    }

    /**
     * Pose les déclencheurs de complétion ANNONCÉS PAR LE SERVEUR (le plan
     * de parité XML/Java de l'atelier : le constat
     * « le consommateur ne lit pas les triggerCharacters » y vivait
     * depuis le plan Kotlin §3.3). La liste remplace le repli natif
     * pour la naissance sans mot (le préfixe vide après le caractère) ;
     * null ou vide détache : le repli {@code .@} reprend.
     *
     * @param triggers les déclencheurs annoncés, ou null
     */
    public void setSuggestionTriggers(String triggers) {
        this.suggestionTriggersAnnonces =
                triggers == null || triggers.isEmpty() ? null : triggers;
    }

    private SuggestionProvider suggestionProvider;

    /** Les cibles de navigation du code que le serveur de langage sait résoudre. */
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
        TYPE_DEFINITION
    }

    /**
     * LE NAVIGATEUR DU CODE : la façade du serveur y dit ce qu'elle
     * sait résoudre (le menu de débordement n'offre que cela) et y
     * mène la navigation.
     */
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

    private CodeNavigator codeNavigator;

    /**
     * Branche le navigateur du code (null : le menu n'offre rien de plus).
     *
     * @param navigator le navigateur, ou null
     */
    public void setCodeNavigator(CodeNavigator navigator) {
        codeNavigator = navigator;
    }

    /**
     * Les caractères qui font naître la complétion sans mot tapé (membre,
     * paquet, portée, annotation — le « @ » y ouvre l'ensemble des
     * annotations, le déclencheur @ du plan de l'atelier).
     */
    private static final String SUGGESTION_TRIGGERS = ".@";

    /**
     * Les déclencheurs ANNONCÉS PAR LE SERVEUR (la façade y pose les
     * {@code triggerCharacters} de sa déclaration de complétion — le
     * protocole parle, l'éditeur écoute : la carte s'ouvre sur CE que
     * le serveur sait compléter ; le XML y frappe {@code <}, {@code /},
     * {@code :}, {@code =} que la liste en dur ignorait). Null tant
     * qu'aucun serveur n'a parlé : le repli SUGGESTION_TRIGGERS vaut —
     * une vue sans serveur garde ses déclencheurs natifs, la carte ne
     * meurt pas au premier détachement.
     */
    private volatile String suggestionTriggersAnnonces;

    /**
     * Le GARDIEN DE L'ACCEPTATION d'un candidat : la façade du serveur
     * y pose les remplacements du protocole (le texte propre, les
     * imports automatiques) en UNE unité d'annulation.
     */
    public interface CompletionAcceptHandler {
        /**
         * @param entry le candidat choisi
         * @return vrai quand le gardien l'a posé lui-même (le défaut se tait)
         */
        boolean accept(CompletionCard.Entry entry);
    }

    private CompletionAcceptHandler completionAcceptHandler;

    /**
     * Branche le gardien de l'acceptation (null : l'insertion par défaut).
     *
     * @param handler le gardien, ou null
     */
    public void setCompletionAcceptHandler(CompletionAcceptHandler handler) {
        completionAcceptHandler = handler;
    }

    /**
     * Le candidat choisi passe d'abord au gardien.
     *
     * @param entry le candidat
     * @return vrai quand le gardien l'a posé
     */
    public boolean acceptCompletion(CompletionCard.Entry entry) {
        return completionAcceptHandler != null
                && completionAcceptHandler.accept(entry);
    }

    /**
     * Branche le résolveur de documentation (null débranche : le
     * panneau vit de la documentation PORTÉE seule).
     *
     * @param resolver le résolveur, ou null
     */
    public void setCompletionDocResolver(CompletionDocResolver resolver) {
        completionDocResolver = resolver;
    }

    private CompletionDocResolver completionDocResolver;

    /**
     * Le fournisseur d'aide aux paramètres : l'hôte y branche une
     * source extérieure (un serveur de langage par exemple) — sans
     * fournisseur, l'index local des symboles porte la carte (le nom
     * de l'appel se cherche dans les déclarations, la ligne de la
     * déclaration devient la signature).
     */
    public interface SignatureProvider {

        /**
         * L'aide aux paramètres de l'appel au curseur — les SURCHARGES
         * y vivent (le défaut du rapport des popups : l'active seule
         * revenait, les autres mouraient en chemin).
         *
         * @param caretOffset le décalage du curseur dans le tampon
         * @return l'aide complète, null pour ranger la carte
         */
        SignatureHelp signatureAt(int caretOffset);
    }

    /**
     * L'aide aux paramètres montrée : les surcharges du serveur (une
     * LIGNE de signature chacune, la documentation de CHAQUE
     * paramètre — celle du paramètre actif se montre), l'index de la
     * signature active et du paramètre actif.
     */
    public record SignatureHelp(List<Overload> signatures,
            int activeSignature, int activeParameter) {

        /**
         * Une surcharge : sa ligne de signature et les documentations
         * de ses paramètres.
         *
         * @param label          la ligne de la signature
         * @param parameterDocs  la documentation de chaque paramètre
         */
        public record Overload(String label, List<String> parameterDocs) {
        }
    }

    /**
     * Branche un fournisseur d'aide aux paramètres (null débranche :
     * l'index local reprend la carte).
     *
     * @param provider le fournisseur, ou null
     */
    public void setSignatureProvider(SignatureProvider provider) {
        signatureProvider = provider;
    }

    private SignatureProvider signatureProvider;

    /** La carte de signature (le harnais la lit). */
    public SignatureCard signatureCard() {
        return signatureCard;
    }

    /**
     * Masque la popup d'info. La carte d'attente ARMÉE (une réponse
     * en vol) emporte son vol : fermer la question, c'est l'abandonner
     * — l'action d'annulation posée par {@link #setInfoCancelAction}
     * s'y exécute (le bouton ANNULER et la croix y valent le même
     * geste).
     */
    public void dismissInfoPopup() {
        if (infoPopup.cancelArmed() && infoCancelAction != null) {
            infoCancelAction.run();
        }
        if (infoPopup.text() != null) {
            popups.dismiss(infoPopup);
            invalidate();
        }
    }

    /** La popup d'info est-elle visible ? */
    public boolean isInfoPopupVisible() {
        return infoPopup.text() != null;
    }

    /**
     * Le texte de la popup d'info (le harnais le vérifie, l'hôte peut
     * le journaliser).
     *
     * @return le texte affiché, null si masquée
     */
    public String infoPopupText() {
        return infoPopup.text();
    }

    /**
     * Le défilement du corps de la popup d'info (le harnais y éprouve
     * le doigt qui traîne — le corps balisé qui dépasse se défile au
     * lieu de se couper).
     *
     * @return le défilement courant (px), 0 si rien ne se défile
     */
    public float infoPopupScrollY() {
        return infoPopup.scrollY();
    }

    /**
     * La pose de la popup d'info (le harnais y vise le doigt du
     * défilement du corps) ; une pose vide dit « jamais posée ».
     *
     * @return la pose de la dernière trame, jamais null
     */
    public android.graphics.RectF infoPopupBox() {
        return infoPopup.box();
    }

    /**
     * La pose du bouton ANNULER de la popup d'info (la dernière trame
     * l'a posée — le harnais y vise le doigt ; vide quand le bouton
     * ne vit pas).
     *
     * @return la pose du bouton, une copie
     */
    public android.graphics.RectF infoPopupCancelRect() {
        return infoPopup.cancelRect();
    }

    /**
     * Le bouton ANNULER est-il armé ? (Une réponse en vol — le
     * harnais le vérifie.)
     *
     * @return vrai quand le bouton vit
     */
    public boolean isInfoCancelArmed() {
        return infoPopup.cancelArmed();
    }

    /**
     * Le titre de la popup d'info (le mot questionné de la
     * documentation rapide — le harnais le vérifie).
     *
     * @return le titre affiché, null si aucun ou masquée
     */
    public String infoPopupTitle() {
        return infoPopup.title();
    }

    @Override
    public boolean onCheckIsTextEditor() {
        return true;
    }

    /**
     * LE FOURNISSEUR DES RANGÉES VIRTUELLES (D-P9 — « exposer les
     * rangées comme nœuds virtuels ») : la carte VIVANTE à rangées
     * s'y trouve, le service qui parle y navigue (le libellé s'y
     * lit, l'action s'y joue — la MÊME action que le doigt).
     */
    @Override
    public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() {
        android.view.accessibility.AccessibilityNodeProvider provider =
                popupNodes.provider();
        return provider != null ? provider
                : super.getAccessibilityNodeProvider();
    }

    /**
     * LA CARTE VIVANTE à rangées (le service qui parle y lit ses
     * rangées) : la carte flottante active d'abord, les cartes à
     * clavier ensuite, la carte de la frappe et celle de la
     * sélection demeurent (leur rangée n'est pas un choix).
     *
     * @return la carte à rangées vivante, null quand aucune ne vit
     */
    public VirtualRows activeVirtualRows() {
        if (gotoCard != null && gotoCard.isShown()) {
            return gotoCard;
        }
        if (structureCard != null && structureCard.isShown()) {
            return structureCard;
        }
        if (targetCard != null && targetCard.isShown()) {
            return targetCard;
        }
        if (problemsCard != null && problemsCard.isShown()) {
            return problemsCard;
        }
        if (clipboardCard != null && clipboardCard.isShown()) {
            return clipboardCard;
        }
        if (recentCard != null && recentCard.isShown()) {
            return recentCard;
        }
        if (renamePreviewCard != null && renamePreviewCard.isShown()) {
            return renamePreviewCard;
        }
        if (surroundCard != null && surroundCard.isShown()) {
            return surroundCard;
        }
        if (snippetCard != null && snippetCard.isShown()) {
            return snippetCard;
        }
        if (importBubbleCard != null && importBubbleCard.isShown()) {
            return importBubbleCard;
        }
        return null;
    }

    /**
     * Le nœud d'accessibilité (D5) : le service qui parle y lit la
     * vue — un éditeur de texte éditable, sa fenêtre de contenu, sa
     * sélection, ses actions.
     */
    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo node) {
        super.onInitializeAccessibilityNodeInfo(node);
        accessibility.fillNode(node);
    }


    /**
     * LE TRI DES CARTES À LA DESCENTE DU DOIGT : les cartes vivantes,
     * dessinées dans la vue — le doigt qui tombe SUR une carte lui
     * appartient (elle agit et le geste entier se consomme) ; le
     * doigt hors des cartes poursuit sa vie vers l'éditeur (le caret
     * bouge, la sélection suit). Les cartes ancrées au caret se
     * rangent d'abord (usages, sélecteur, cibles, problèmes,
     * presse-papiers, structure, les sept du plan des popups,
     * l'aperçu de l'assistant) : une carte posée au caret d'avant ne
     * doit jamais manger le tap qui vise le texte — le tap qui la
     * VISE la rouvre.
     *
     * @param event l'événement de la descente du doigt
     * @return vrai si le geste appartient à une carte (le geste se
     *         consomme), faux s'il poursuit vers l'éditeur
     */
    private boolean cardTouchAtDown(MotionEvent event) {
        // LES CARTES ANCRAU CARET SE RANGENT D'ABORD (usages,
        // sélecteur) : une carte posée au caret d'avant ne doit
        // jamais manger le tap qui vise le texte ou une autre
        // carte — le tap qui la VISE la rouvre (le picker au
        // littéral, les usages au débordement)
        boolean caretOnUsage = usageCard != null && usageCard.isShown()
                && usageCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnPicker = colorPickerCard != null
                && colorPickerCard.isShown()
                && colorPickerCard.onTouchArea(event.getX(),
                        event.getY(), event.getActionMasked());
        boolean caretOnTarget = targetCard != null && targetCard.isShown()
                && targetCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnProblems = problemsCard != null
                && problemsCard.isShown()
                && problemsCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnClipboard = clipboardCard != null
                && clipboardCard.isShown()
                && clipboardCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnStructure = structureCard != null
                && structureCard.isShown()
                && structureCard.onTouchArea(event.getX(), event.getY());
        // LES SEPT NOUVELLES du plan des popups (l'import, la
        // définition en aperçu, l'aller au symbole, les fichiers
        // récents, l'aperçu du renommage, l'entourer de, les
        // extraits) : posées au caret pareillement — le tap qui
        // les VISE les prend, le tap ailleurs les range
        boolean caretOnImport = importBubbleCard != null
                && importBubbleCard.isShown()
                && importBubbleCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnPreview = previewCard != null
                && previewCard.isShown()
                && previewCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnGoto = gotoCard != null && gotoCard.isShown()
                && gotoCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnRecent = recentCard != null
                && recentCard.isShown()
                && recentCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnRenamePreview = renamePreviewCard != null
                && renamePreviewCard.isShown()
                && renamePreviewCard.onTouchArea(event.getX(), event.getY());
        // L'APERÇU DE L'ASSISTANT (B3) : posé au caret pareillement
        // — le tap qui le VISE le prend, le tap ailleurs le range
        // (la proposition rejetée se jette)
        boolean caretOnAiDiff = aiDiffCard != null
                && aiDiffCard.isShown()
                && aiDiffCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnSurround = surroundCard != null
                && surroundCard.isShown()
                && surroundCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnSnippet = snippetCard != null
                && snippetCard.isShown()
                && snippetCard.onTouchArea(event.getX(), event.getY());
        if (!caretOnUsage) {
            popups.dismiss(usageCard);
        }
        if (!caretOnPicker) {
            popups.dismiss(colorPickerCard);
        }
        if (!caretOnTarget) {
            popups.dismiss(targetCard);
        }
        if (!caretOnProblems) {
            popups.dismiss(problemsCard);
        }
        if (!caretOnClipboard) {
            popups.dismiss(clipboardCard);
        }
        if (!caretOnStructure) {
            popups.dismiss(structureCard);
        }
        if (!caretOnImport) {
            popups.dismiss(importBubbleCard);
        }
        if (!caretOnPreview) {
            popups.dismiss(previewCard);
        }
        if (!caretOnGoto) {
            popups.dismiss(gotoCard);
        }
        if (!caretOnRecent) {
            popups.dismiss(recentCard);
        }
        if (!caretOnRenamePreview) {
            popups.dismiss(renamePreviewCard);
        }
        if (!caretOnAiDiff) {
            popups.dismiss(aiDiffCard);
        }
        if (!caretOnSurround) {
            popups.dismiss(surroundCard);
        }
        if (!caretOnSnippet) {
            popups.dismiss(snippetCard);
        }
        boolean touchedSearch = searchBar != null && searchBar.isShown()
                && searchBar.onTouchArea(event.getX(), event.getY());
        boolean touchedGoto = !touchedSearch && gotoBar != null && gotoBar.isShown()
                && gotoBar.onTouchArea(event.getX(), event.getY());
        boolean touchedRename = !touchedSearch && !touchedGoto
                && renameBar != null && renameBar.isShown()
                && renameBar.onTouchArea(event.getX(), event.getY());
        boolean touchedAiEdit = !touchedSearch && !touchedGoto && !touchedRename
                && aiEditBar != null && aiEditBar.isShown()
                && aiEditBar.onTouchArea(event.getX(), event.getY());
        // la barre et ses cartes ne prennent le doigt que d'une
        // sélection VIVANTE : une sélection morte sans trame
        // intermédiaire y laisserait une barre périmée — le doigt
        // passerait à travers le texte (la sélection se range à
        // la trame suivante, la barre l'ignore entre-temps)
        boolean selectionAlive = hasSelection() && !touch.isHandleDragging();
        boolean touchedCompletion = completionCard != null && completionCard.isShown()
                && completionCard.onTouchArea(event.getX(), event.getY());
        boolean touchedSignature = signatureCard != null && signatureCard.isShown()
                && signatureCard.onTouchArea(event.getX(), event.getY());
        downOnCard = touchedSearch || touchedGoto || touchedRename || touchedAiEdit
                || touchedCompletion || touchedSignature
                || (historyCard != null && historyCard.isShown() && selectionAlive
                        && historyCard.onTouchArea(event.getX(), event.getY()))
                || (revertCard != null && revertCard.isShown()
                        && revertCard.onTouchArea(event.getX(), event.getY()))
                || (usageCard != null && usageCard.isShown()
                        && usageCard.onTouchArea(event.getX(), event.getY()))
                || (colorPickerCard != null && colorPickerCard.isShown()
                        && colorPickerCard.onTouchArea(event.getX(),
                                event.getY(), event.getActionMasked()))
                || (targetCard != null && targetCard.isShown()
                        && targetCard.onTouchArea(event.getX(), event.getY()))
                || (problemsCard != null && problemsCard.isShown()
                        && problemsCard.onTouchArea(event.getX(), event.getY()))
                || (clipboardCard != null && clipboardCard.isShown()
                        && clipboardCard.onTouchArea(event.getX(), event.getY()))
                || (structureCard != null && structureCard.isShown()
                        && structureCard.onTouchArea(event.getX(), event.getY()))
                || (importBubbleCard != null && importBubbleCard.isShown()
                        && importBubbleCard.onTouchArea(event.getX(), event.getY()))
                || (previewCard != null && previewCard.isShown()
                        && previewCard.onTouchArea(event.getX(), event.getY()))
                || (gotoCard != null && gotoCard.isShown()
                        && gotoCard.onTouchArea(event.getX(), event.getY()))
                || (recentCard != null && recentCard.isShown()
                        && recentCard.onTouchArea(event.getX(), event.getY()))
                || (renamePreviewCard != null && renamePreviewCard.isShown()
                        && renamePreviewCard.onTouchArea(event.getX(), event.getY()))
                || (aiDiffCard != null && aiDiffCard.isShown()
                        && aiDiffCard.onTouchArea(event.getX(), event.getY()))
                || (surroundCard != null && surroundCard.isShown()
                        && surroundCard.onTouchArea(event.getX(), event.getY()))
                || (snippetCard != null && snippetCard.isShown()
                        && snippetCard.onTouchArea(event.getX(), event.getY()))
                || (diagnosticCard != null && diagnosticCard.isShown()
                        && diagnosticCard.onTouchArea(event.getX(), event.getY()))
                || (quickActionCard != null && quickActionCard.isShown()
                        && quickActionCard.onTouchArea(event.getX(), event.getY()))
                || (selectionBar != null && selectionBar.isShown() && selectionAlive
                        && selectionBar.onTouchArea(event.getX(), event.getY()))
                || (overflowCard != null && overflowCard.isShown() && selectionAlive
                        && overflowCard.onTouchArea(event.getX(), event.getY()));
        if (downOnCard) {
            // le doigt vise un CHAMP de la carte : le clavier se
            // lève — la carte ne prend jamais le focus, le clavier
            // reste à l'éditeur qui route les frappes à la carte
            if ((touchedSearch && searchBar.keyboardWanted())
                    || (touchedGoto && gotoBar.keyboardWanted())
                    || (touchedRename && renameBar.keyboardWanted())
                    || (touchedAiEdit && aiEditBar.keyboardWanted())) {
                openKeyboard();
            }
            // le geste naît PROPRE : le tap n'a pas encore traîné
            // (la traîne y naîtra au MOVE au-delà du seuil — l'appui
            // s'y retient, le touch du texte n'y vit pas)
            cardDragged = false;
            cardLastY = event.getY();
            cardDownX = event.getX();
            cardDownY = event.getY();
            // LE LONG-APPUI SUR LA CARTE DE SIGNATURE la GONFLE (la référence :
            // le peek révèle la signature ENTIÈRE + la documentation) — le
            // timeout du long-appui du système (500 ms) ; le relâchement le
            // GARDE, le tap suivant le replie, la traîne le retire
            removeCallbacks(signaturePeek);
            if (touchedSignature) {
                postDelayed(signaturePeek, 500L);
            }
            return true;
        }
        return false;
    }


    /**
     * LE GESTE APPARTIENT À SA CARTE : les MOVE y suivent le doigt
     * (le champ et la bande du sélecteur de couleur y vivent — la
     * teinte change à CHAQUE cran), l'UP y clôt (la rangée armée
     * des usages s'y joue, la cellule de palette s'applique) — SAUF
     * la traîne au-delà du seuil : le geste dévienu TIR ne joue
     * plus sa rangée au relâchement (le défaut du terrain : le tir
     * qui visait le défilement jouait sa rangée — « c'est dismiss
     * direct »), il DÉFILE la liste à la place (px par px, borné
     * aux murs). La copie choisie de l'historique du presse-papiers
     * se colle au caret au relâchement.
     *
     * @param event l'événement du geste en cours
     */
    private void routeCardGesture(MotionEvent event) {
        // LE GESTE APPARTIENT À SA CARTE : les MOVE y suivent le
        // doigt (le champ et la bande du sélecteur de couleur y
        // vivent — la teinte change à CHAQUE cran), l'UP y clôt
        // (la rangée armée des usages s'y joue, la cellule de
        // palette s'applique) — SAUF la traîne au-delà du seuil : le
        // geste dévienu TIR ne joue plus sa rangée au relâchement
        // (le défaut du terrain : le tir qui visait le défilement
        // jouait sa rangée — « c'est dismiss direct »), il DÉFILE
        // la liste à la place (px par px, borné aux murs)
        if (colorPickerCard != null && colorPickerCard.isShown()) {
            colorPickerCard.onTouchArea(event.getX(), event.getY(),
                    event.getActionMasked());
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            if (!cardDragged
                    && (Math.abs(event.getX() - cardDownX) > touchSlop()
                    || Math.abs(event.getY() - cardDownY) > touchSlop())) {
                cardDragged = true;
                // la traîne retire le gonflement en attente (un doigt qui
                // défile ne gonfle pas l'aperçu)
                removeCallbacks(signaturePeek);
            }
            if (cardDragged) {
                float dy = event.getY() - cardLastY;
                if (cardListScrolled(dy)) {
                    invalidate();
                }
            }
            cardLastY = event.getY();
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // le relâchement (ou l'annulation du parent) retire le gonflement
            // en attente — le tien du doigt reste, le tap suivant le replie
            removeCallbacks(signaturePeek);
            // LE DÉFILEMENT FLUIDE SE POSE (la refonte du clignotement) : les fenêtres des
            // cartes vivantes se rangent à la rangée la plus proche — le
            // résidu du traîné ne reste jamais suspendu
            if (cardDragged) {
                if (completionCard != null && completionCard.isShown()) {
                    completionCard.settleScroll();
                }
                if (importBubbleCard != null && importBubbleCard.isShown()) {
                    importBubbleCard.settleScroll();
                }
                if (overflowCard != null && overflowCard.isShown()) {
                    overflowCard.settleScroll();
                }
                invalidate();
            }
            if (!cardDragged) {
                if (usageCard != null) {
                    usageCard.onRelease();
                }
                if (targetCard != null) {
                    targetCard.onRelease();
                }
                if (problemsCard != null) {
                    problemsCard.onRelease();
                }
                if (structureCard != null) {
                    structureCard.onRelease();
                }
                if (importBubbleCard != null) {
                    importBubbleCard.onRelease();
                }
                if (previewCard != null) {
                    previewCard.onRelease();
                }
                if (gotoCard != null) {
                    gotoCard.onRelease();
                }
                if (recentCard != null) {
                    recentCard.onRelease();
                }
                if (renamePreviewCard != null) {
                    renamePreviewCard.onRelease();
                }
                if (aiDiffCard != null) {
                    aiDiffCard.onRelease();
                }
                if (surroundCard != null) {
                    surroundCard.onRelease();
                }
                if (snippetCard != null) {
                    snippetCard.onRelease();
                }
                // LA CARTE DE DIAGNOSTIC joue son relâchement
                // pareillement (le retour du terrain : elle se
                // fermait au DOWN, sa liste ne se défilait jamais)
                if (diagnosticCard != null) {
                    diagnosticCard.onRelease();
                }
                // LE DÉBORDEMENT joue sa rangée au relâchement (le terrain
                // du terrain : l'action partait à la DESCENTE du doigt)
                if (overflowCard != null) {
                    overflowCard.onRelease();
                }
                // LES QUATRE DU TERRAIN (le retour du doigt : « la sélection
                // est faite sans même que j'ai eu le temps de choisir ») :
                // la complétion, la signature, les actions rapides et la
                // barre de sélection ARMENT au DOWN et JOUENT au
                // relâchement — la discipline de TOUTE la famille des
                // listes (la traîne au-delà du seuil ne joue jamais, elle
                // défile)
                if (completionCard != null) {
                    completionCard.onRelease();
                }
                if (signatureCard != null) {
                    signatureCard.onRelease();
                }
                if (quickActionCard != null) {
                    quickActionCard.onRelease();
                }
                if (selectionBar != null) {
                    selectionBar.onRelease();
                }
                if (clipboardCard != null && clipboardCard.onRelease()) {
                    // la copie choisie se COLLE au caret (l'historique du presse-papiers — le
                    // collage d'avant renaît au doigt)
                    String paste = clipboardCard.pendingPaste();
                    clipboardCard.takePendingPaste();
                    pendingEditLabel = "collage (historique)";
                    int caret = Math.min(selection.caret(), buffer.length());
                    editCommands.applyEdit(caret, caret, paste == null ? "" : paste);
                }
            }
            downOnCard = false;
            cardDragged = false;
        }
    }


    /**
     * LE RELÂCHEMENT DU DOIGT : chaque geste vivant y clôt — le
     * pouce de la réglette rend son geste, la popup d'info rend le
     * sien (le tap sans traînée vit sa vie d'avant, le bouton
     * ANNULER y joue), le pincement se dénoue, la poignée lâchée
     * clôt sa sélection, le texte traîné se dépose, le fantôme
     * joueé s'achève, le défilement flingue, la pastille du
     * diagnostic se tape, la barre de la minimap, le bandeau
     * épinglé, la gouttière (le point d'arrêt au double-tap, la
     * barre de changement), le tap du corps posant le curseur et
     * sa complétion d'origine toucher — l'ordre des verdicts est
     * celui d'avant, du plus précis au plus général.
     *
     * @param event l'événement du relâchement
     */
    private void onFingerUp(MotionEvent event) {
            // le doigt rend le POUCE de la réglette (où qu'il
            // finisse — la bulle s'éteint, la réglette s'effacera à
            // son instant)
            scrubDragging = false;
            if (downOnInfo) {
                // le doigt rend : le geste de DÉFILEMENT se
                // consomme (le corps défilé garde sa popup) ; le
                // TAP sans traînée vit SA vie d'avant — la popup
                // se range ET le curseur se pose au doigt (le tap
                // de fermeture n'a jamais été un geste mort : le
                // comportement d'origine demeure au pixel près)
                if (infoPopup.onUp()) {
                    invalidate();
                    return;
                }
                // LE BOUTON ANNULER (B2) : le tap sur la pastille
                // armée coupe le VOL (la réponse en vol se laisse
                // arrêter au doigt) — le geste se consomme là :
                // la popup vit, le curseur ne bouge pas, l'issue
                // dira sa phrase à la place du corps d'attente
                if (infoPopup.cancelHit(event.getX(), event.getY())
                        && infoCancelAction != null) {
                    infoCancelAction.run();
                    downOnInfo = false;
                    invalidate();
                    return;
                }
                dismissInfoPopup();
                requestFocus();
                // T1 : le tap pose le curseur — la saisie d'avant
                // n'y arme plus la complétion (le tap au milieu
                // d'un mot n'interroge pas le serveur). LA MIGRATION ÉVÉNEMENTIELLE
                // (P0-4) : le désarmement PRÉCÈDE la pose — le mouvement
                // du curseur est un événement qui re-filtre la carte,
                // armée, il l'y re-ferait naître.
                suggestionsArmed = false;
                caretViewport.caretTo(caretViewport.offsetNearest(event.getX(), event.getY()));
                clearComposing();
                touch.rememberTap(event.getX(), event.getY());
                downOnInfo = false;
                invalidate();
                return;
            }
            if (pinch.isPinching() || pinch.hasPinchedThisGesture()) {
                // le pincement se referme : l'appui final ne vaut
                // pas un tap (le curseur ne saute pas au doigt qui
                // reste le dernier levé)
                pinch.reset();
                touch.forgetTap();
                invalidate();
                return;
            }
            if (touch.isHandleDragging()) {
                // la poignée se lâche : la sélection reste posée,
                // l'appui ne compte pas pour un tap (le suivant ne
                // serait pas un double-tap) ; la trame se redemande —
                // la loupe s'y range, la barre de sélection y naît
                // (sans elle, la dernière trame — loupe comprise —
                // resterait gelée à l'écran)
                touch.releaseHandle();
                touch.forgetTap();
                invalidate();
                return;
            }
            if (touch.isTextDragging()) {
                // le dépôt : le texte sélectionné se déplace au
                // curseur de dépôt — l'appui ne compte pas pour un
                // tap non plus ; le défilement au bord se range
                edgeScroller.cancel();
                dropTextAtSelection(touch.dropOffset());
                touch.releaseTextDrag();
                touch.forgetTap();
                return;
            }
            if (touch.isMapDragging()) {
                touch.releaseMap();
                touch.forgetTap();
                return;
            }
            if (ghostGesturePlayed) {
                // le geste du fantôme se clôt : le relâchement ne vaut
                // ni un tap ni un geste — la proposition posée demeure
                ghostGesturePlayed = false;
                return;
            }
            if (touch.isDragging()) {
                // le balayage se rend (son lâcher ne vaut pas un
                // tap — le geste a grandi) ; LA GLISSADE D'INERTIE
                // y naît (le doigt qui lâche, le
                // texte continue : la recette de la référence)
                touch.settle();
                launchGlide();
            } else if (tapDiagnosticBadge(event.getX(), event.getY())) {
                // LA PASTILLE FLOTTE AU-DESSUS DU MOT (B4, le
                // retour du terrain à la leçon de la référence) :
                // son tap s'y éprouve AVANT toute autre branche —
                // elle vit sur le texte, le curseur s'y poserait
                // à sa place
                requestFocus();
                touch.forgetTap();
            } else if (event.getX() > getWidth() - minimap.width()) {
                // LA BARRE DES PASTILLES en tête de bande (le tap y
                // joue la pile) ; la réglette dessous ne prend plus le
                // tap — le POUCE seul la tient, le texte au bord du
                // rail garde ses taps (l'approche de la référence)
                requestFocus();
                int button = minimap.buttonAt(event.getX(), event.getY(),
                        getWidth());
                if (button >= 0) {
                    minimap.pressButton(button);
                    clearComposing();
                    touch.forgetTap();
                    return;
                }
                if (event.getY() < minimap.barHeight()) {
                    // le tap sur la barre (hors pastille) se consomme
                    // sans jouer
                    touch.forgetTap();
                    return;
                }
            } else if (stickyLinesShown
                    && sticky.count() > 0
                    && event.getY() < stickyBandBottom()) {
                // LE TAP SUR LE BANDEAU ÉPINGLÉ (le « sticky line ») :
                // l'en-tête touché remonte à SA place — la vue y
                // défile, le bloc s'y rouvre à l'écran (le lecteur
                // suit son bloc). La chaîne VIDE n'a pas de bandeau :
                // le doigt levé dans le haut de la vue retombe au
                // corps (le retour d'appareil : sans la
                // garde, `Math.min(count - 1, …)` fabriquait l'indice
                // -1, le `header(-1)` jetait IndexOutOfBounds).
                int row = Math.min(sticky.count() - 1,
                        Math.max(0, (int) ((event.getY() - getPaddingTop())
                                / lineHeight)));
                scrollY = clampToRange(
                        visibleIndexOf(sticky.header(row)) * lineHeight,
                        0.0f, maxScroll());
                clearComposing();
                touch.forgetTap();
                invalidate();
            } else if (event.getX() < getPaddingLeft()) {
                // la gouttière : la colonne des marqueurs d'abord —
                // l'erreur ouvre sa carte de diagnostic, l'ampoule
                // ouvre ses actions rapides — le pli de la ligne
                // touchée se retourne sinon (le clavier ne s'y ouvre
                // pas)
                requestFocus();
                int line = lineOfVisibleIndex(
                        (int) ((event.getY() - getPaddingTop() + scrollY) / lineHeight));
                if (event.getX() < columns.markersZoneRight()
                        && handleGutterMarkerTap(line)) {
                    clearComposing();
                    touch.forgetTap();
                    return;
                }
                // LE DOUBLE-TAP SUR LE NUMÉRO pose le point d'arrêt
                // (la leçon de la référence : son gutter y toggle au
                // double-clic) — la COLONNE DES NUMÉROS SEULE (entre
                // les marqueurs et le bord du panneau : la colonne
                // des plis garde son pli au double-tap)
                if (touch.tappedTwice(event.getX(), event.getY(), touchSlop())
                        && lineNumbersEnabled
                        && event.getX() > columns.markersZoneRight()
                        && event.getX() < columns.numbersRight()) {
                    toggleBreakpoint(line);
                    clearComposing();
                    touch.forgetTap();
                    return;
                }
                // LA BARRE DE CHANGEMENT touchée : l'étirement qui
                // la porte ouvre sa carte — les anciennes lignes, la
                // restauration en une unité d'annulation
                // (la zone TACTILE déborde l'interstice de 4 dp : un
                // doigt ne vise pas une barre de 2,5 dp — elle va du
                // bord des numéros au chevron de pli)
                if (event.getX() >= columns.stripeTouchLeft(lineNumbersEnabled)
                        && event.getX() < columns.stripeTouchRight(lineNumbersEnabled)) {
                    LineChange touched = changeStretchAtTap(line,
                            event.getY());
                    if (touched != null) {
                        openRevertCard(touched);
                        clearComposing();
                        touch.forgetTap();
                        return;
                    }
                }
                toggleFoldAt(line);
                clearComposing();
            } else if (touch.heldLongEnough()
                    || touch.tappedTwice(event.getX(), event.getY(), touchSlop())) {
                // l'appui long ou le double-tap : le mot sous le
                // doigt se sélectionne (la frappe suivante le
                // remplacera) — SAUF le littéral de couleur (la
                // leçon de la référence : son sélecteur s'ouvre au
                // DOUBLE-TAP sur le littéral, le chip y vit) et
                // SAUF le souligné d'un diagnostic (B4 : le
                // double-tap précis du stylet y ouvre la carte —
                // la pastille sert le doigt, ce chemin sert la
                // précision)
                requestFocus();
                int offset = caretViewport.offsetNearest(event.getX(), event.getY());
                if (!openColorPickerAtTap(offset)
                        && !openDiagnosticAtTap(offset)) {
                    selectWordAt(event.getX(), event.getY());
                }
                clearComposing();
            } else {
                requestFocus();
                // LA PASTILLE D'ABORD (B4) : le
                // doigt masque le texte — le tap sur un mot diagnostiqué
                // pose une pastille au-dessus du mot, le tap sur la
                // pastille ouvre la carte. L'OUVERTURE DIRECTE vit au
                // DOUBLE-TAP sur le souligné (le stylet y garde son
                // chemin précis), la pastille sert le doigt — elle
                // COMPLÈTE le tap direct, elle ne le remplace pas
                int offset = caretViewport.offsetNearest(event.getX(), event.getY());
                if (tapDiagnosticBadge(event.getX(), event.getY())) {
                    // la pastille a pris le geste : la carte s'ouvre
                } else {
                    // LE PLACEHOLDER DU PLI REPLIÉ (B5) : le tap
                    // au-delà de la fin visible de l'en-tête d'un
                    // pli replié ROUVRE le bloc (la leçon
                    // de la référence — son « ... » s'y clique) ; le
                    // curseur ne se pose pas dans la région cachée
                    int tapLine = buffer.lineOfOffset(
                            Math.min(offset, buffer.length()));
                    if (folds.isFolded(tapLine)
                            && foldBounds.foldStartsAt(tapLine)
                            && event.getX() > foldPlaceholderLeft(tapLine)) {
                        toggleFoldAt(tapLine);
                    } else {
                        placeCaretAt(event.getX(), event.getY());
                        // le tap sur un mot diagnostiqué y pose la
                        // pastille (elle meurt au geste qui déplace
                        // le curseur ailleurs)
                        offerDiagnosticBadge(offset);
                        clearComposing();
                        showSoftInput();
                    }
                }
            }
            touch.rememberTap(event.getX(), event.getY());
    }


    /**
     * LE MOUVEMENT DU DOIGT : le geste vivant y suit — le corps
     * défilé de la popup d'info, le pincement à deux doigts, le
     * pouce de la réglette, la poignée traînée (la loupe vit),
     * l'engagement du traîné-déposé au-delà du seuil, le dépôt qui
     * suit le doigt (le défilement au bord s'y programme), le
     * marqueur de gouttière au bord gauche, l'appui long qui
     * sélectionne le mot (puis l'étend), l'engagement du
     * défilement au-delà du seuil, le geste du fantôme (le balayage
     * horizontal décide), et le défilement lui-même (le texte suit,
     * la carte née du toucher s'y range) — l'ordre des verdicts est
     * celui d'avant.
     *
     * @param event l'événement du mouvement
     */
    private void onFingerMove(MotionEvent event) {
            if (downOnInfo) {
                // le corps défilé suit le doigt — la trame suivante
                // le porte
                infoPopup.onDrag(event.getY());
                invalidate();
                return;
            }
            if (pinch.isPinching()) {
                if (event.getPointerCount() >= 2) {
                    pinchMove(event);
                }
                return;
            }
            if (touch.isMapDragging()) {
                // le doigt tient le POUCE de la réglette : la fenêtre
                // suit le VOYAGE du doigt (la poignée ne saute jamais
                // au doigt — elle garde sa prise), cran à cran
                float trackH = minimap.trackHeight(getHeight());
                float thumbH = minimap.thumbHeight();
                scrubThumbTop = Math.max(0.0f,
                        Math.min(trackH - thumbH,
                                scrubThumbTop + (event.getY() - scrubLastY)));
                scrubLastY = event.getY();
                scrollY = clampToRange(
                        Minimap.scrollForThumb(scrubThumbTop, trackH,
                                thumbH, maxScroll()),
                        0.0f, maxScroll());
                invalidate();
                return;
            }
            if (touch.isHandleDragging()) {
                dragSelectionBound(event.getX(), event.getY());
                return;
            }
            if (touch.isTextArmed() && !touch.isTextDragging()
                    && !touch.heldLongEnough()
                    && touch.beyondSlop(event.getX(), event.getY(), touchSlop())) {
                // le traîné s'engage : le texte de la sélection
                // suivra le doigt jusqu'au dépôt (l'appui long qui
                // glisse garde sa voie : l'étendue de sélection)
                requestFocus();
                clearComposing();
                dismissInfoPopup();
                touch.engageTextDrag();
            }
            if (touch.isTextDragging()) {
                // le curseur de dépôt suit le doigt : le caractère
                // le plus proche (il se dessine à la place du
                // curseur le temps du geste) ; le doigt près du
                // bord programme le défilement — le point de dépôt
                // reste lisible pendant que la vue glisse
                touch.finger(event.getX(), event.getY());
                scheduleEdgeScroll();
                touch.dropAt(caretViewport.offsetNearest(event.getX(), event.getY()));
                invalidate();
                return;
            }
            if (!touch.isDragging() && touch.heldLongEnough()
                    && touch.startX() < dp(24)
                    && Math.abs(event.getX() - touch.startX()) <= touchSlop()
                    && Math.abs(event.getY() - touch.startY()) <= touchSlop()) {
                // l'appui long IMMOBILE de la colonne des marqueurs :
                // le point d'arrêt se pose (la ligne en pose le
                // retire) — le geste du débogueur, le tap simple
                // reste au pli
                int line = lineOfVisibleIndex(
                        (int) ((event.getY() - getPaddingTop() + scrollY) / lineHeight));
                toggleBreakpoint(line);
                clearComposing();
                touch.forgetTap();
                return;
            }
            if (!touch.isDragging() && touch.heldLongEnough()
                    && touch.beyondSlop(event.getX(), event.getY(), touchSlop())) {
                // l'appui long qui glisse : la sélection s'étend au
                // doigt — le mot sous l'appui sème la sélection
                // s'il n'y en a pas, la borne la plus proche du
                // doigt suit ensuite (le défilement n'y a pas
                // droit non plus)
                requestFocus();
                clearComposing();
                if (!hasSelection()) {
                    selectWordAt(touch.startX(), touch.startY());
                }
                dismissInfoPopup();
                engageSelectionDrag(event.getX(), event.getY());
                dragSelectionBound(event.getX(), event.getY());
                return;
            }
            if (!touch.isDragging()
                    && touch.beyondSlop(event.getX(), event.getY(), touchSlop())) {
                touch.engageScroll();
            }
            // LE GESTE DU FANTÔME (B4) : le balayage HORIZONTAL décide
            // de la proposition — ample à droite : TOUT se pose ; court
            // à droite : LE MOT suivant se pose (le reste demeure) ; à
            // gauche : la proposition se REJETE. Le geste se consomme
            // (le défilement n'y a pas droit) et ne se joue qu'UNE fois
            // par contact.
            if (ghost.isShown() && !ghostGesturePlayed
                    && !touch.isHandleDragging() && !touch.isTextDragging()
                    && Math.abs(event.getX() - touch.startX())
                            > 2 * touchSlop()
                    && Math.abs(event.getX() - touch.startX())
                            > 2 * Math.abs(event.getY() - touch.startY())) {
                float dx = event.getX() - touch.startX();
                if (dx > dp(96)) {
                    acceptGhostText();
                } else if (dx > 0) {
                    acceptGhostWord();
                } else {
                    rejectGhostText();
                }
                ghostGesturePlayed = true;
                touch.settle();
                touch.forgetTap();
                return;
            }
            if (touch.isDragging()) {
                // le défilement à DEUX axes : le texte suit le
                // doigt en hauteur et en largeur (la ligne longue
                // s'y révèle — le pincement l'a agrandie, le
                // geste plat la parcourt)
                scrollY = clampToRange(scrollY - (event.getY() - touch.startY()),
                        0.0f, maxScroll());
                scrollX = clampToRange(scrollX - (event.getX() - touch.startX()),
                        0.0f, maxScrollX());
                // LE DÉFILEMENT RANGE LA CARTE NÉE DU TOUCHER
                // (§9) : le corps qui glisse emporte la carte du
                // tap — la carte née de la FRAPPE y survit (elle
                // se re-filtrera au repos), la carte du tap y
                // meurt (son ancre a bougé sous le doigt)
                if (completionOrigin == COMPLETION_ORIGIN_TAP
                        && completionCard.isShown()) {
                    completionCard.set(List.of(), "");
                    suggestionWordStart = -1;
                }
                touch.slideTo(event.getX(), event.getY());
                // LA TRAME S'ALIGNÉ AU VSYNC : le
                // déplacement se coalesce à la prochaine trame
                // d'animation — plusieurs ACTION_MOVE ne paient
                // plus chacune leur trame (la leçon de la
                // référence : postInvalidateOnAnimation au drag)
                postInvalidateOnAnimation();
            }
    }




    /**
     * LA DESCENTE DU DOIGT SUR L'ÉDITEUR : le geste naît PROPRE (le
     * fantôme reçoit son verdict neuf), la réglette de structure et
     * la barre de la minimap prennent leur geste (le pouce tient la
     * réglette, la barre coiffe la région), la popup de
     * documentation vit sous le doigt (son défilement s'arme), la
     * famille flottante se range (le doigt qui reprend le texte ne
     * doit jamais tomber sur une carte flottante d'avant), la
     * sélection vivante se saisit par ses poignées et le
     * traîné-déposé s'arme dans le texte de la sélection.
     *
     * @param event l'événement de la descente
     */
    /**
     * LA GLISSADE D'INERTIE NAÎT : le balayage assez
     * rapide part en fling — {@link OverScroller} porte la physique,
     * la boucle {@link #computeScroll()} reboucle chaque trame au
     * vsync ({@code postInvalidateOnAnimation} — la leçon de la
     * référence : la glissade y vit « comme un doigt de plus »). La
     * glissade ne part QUE vers une borne ouverte (un fling contre
     * un mur meurt né).
     */
    private void launchGlide() {
        if (velocity == null) {
            return;
        }
        velocity.computeCurrentVelocity(1000);
        float vx = velocity.getXVelocity();
        float vy = velocity.getYVelocity();
        int minFling = android.view.ViewConfiguration
                .get(getContext()).getScaledMinimumFlingVelocity();
        if (Math.abs(vx) < minFling && Math.abs(vy) < minFling) {
            return;
        }
        float maxY = maxScroll();
        float maxX = maxScrollX();
        boolean goesY = vy < 0.0f && scrollY < maxY
                || vy > 0.0f && scrollY > 0.0f;
        boolean goesX = vx < 0.0f && scrollX < maxX
                || vx > 0.0f && scrollX > 0.0f;
        if (!goesY && !goesX) {
            return;
        }
        glide.fling((int) scrollX, (int) scrollY,
                (int) -vx, (int) -vy,
                0, (int) Math.ceil(maxX),
                0, (int) Math.ceil(maxY));
        gliding = true;
        postInvalidateOnAnimation();
    }

    /**
     * LA BOUCLE DE LA GLISSADE : chaque trame y lit
     * la position de la physique, la borne y calle, la trame
     * suivante s'y réclame — la glissade finie (ou collée à sa
     * borne), le drapeau se rend. La carte née du TAP suit le sort
     * du drag : son ancre glisse, elle meurt pareil.
     */
    @Override
    public void computeScroll() {
        if (!gliding) {
            return;
        }
        if (!glide.computeScrollOffset()) {
            gliding = false;
            return;
        }
        float y = clampToRange(glide.getCurrY(), 0.0f, maxScroll());
        float x = clampToRange(glide.getCurrX(), 0.0f, maxScrollX());
        if (y == scrollY && x == scrollX) {
            // collé à sa borne : la course ne sert plus rien
            glide.abortAnimation();
            gliding = false;
            return;
        }
        scrollY = y;
        scrollX = x;
        if (completionOrigin == COMPLETION_ORIGIN_TAP
                && completionCard.isShown()) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
        }
        postInvalidateOnAnimation();
    }

    private void onFingerDown(MotionEvent event) {
            touch.begin(event.getX(), event.getY());
            pinch.reset();
            // le geste du fantôme renaît : chaque contact porte SON
            // verdict (le balayage horizontal ne se joue qu'une fois)
            ghostGesturePlayed = false;
            // LA MINIMAP ET SA BARRE D'ANNULER/RÉTABLIR prennent
            // leur geste au DOWN : la barre COIFFE la région (les
            // pastilles y jouent au tap), la carte du document
            // LA RÉGLETTE DE STRUCTURE : SEUL LE POUCE prend le doigt
            // (l'approche de l'éditeur de référence : le texte au bord
            // du rail garde ses taps — la bande ne dévore plus le bord
            // droit du texte, le défaut du terrain). La BARRE des
            // pastilles tient SA zone (la barre d'outils ne devient pas
            // une sélection), le doigt sur la POIGNÉE tient la
            // réglette : le glissé suivra, la fenêtre avec lui
            if (minimapEnabled
                    && event.getX() > getWidth() - minimap.width()
                    && event.getY() < minimap.barHeight()) {
                return;
            }
            if (minimapEnabled
                    && minimap.inThumbZone(event.getX(), event.getY(),
                            getWidth(), getHeight(), scrollY, maxScroll())) {
                touch.holdsMap();
                scrubDragging = true;
                scrubLastY = event.getY();
                scrubThumbTop = Minimap.thumbTopFor(
                        minimap.trackHeight(getHeight()),
                        minimap.thumbHeight(), scrollY, maxScroll());
                return;
            }
            // un nouvel appui masque la popup d'info (l'appui long
            // pourra en rouvrir une sur le mot touché) et range les
            // cartes de diagnostic et d'ampoule — les cartes ancrées
            // au caret (usages, sélecteur de couleur) se rangent
            // pareillement : le doigt qui reprend le texte ne doit
            // jamais tomber sur une carte flottante d'avant.
            // LE CORPS DÉFILÉ prend son doigt D'ABORD : la popup
            // de documentation vit sous le doigt (le défaut du
            // rapport : le corps qui dépassait se coupait, le
            // défilement y remplace la coupe) — l'appui SUR la
            // popup arme son défilement, le relâchement sans
            // traînée la range (la façon d'avant demeure)
            if (infoPopup.onDown(event.getX(), event.getY())) {
                downOnInfo = true;
                return;
            }
            // LA FAMILLE FLOTTANTE SE RANGE (D-P4) : le doigt qui
            // reprend le texte ne doit jamais tomber sur une carte
            // flottante d'avant — l'info, le diagnostic, les
            // actions rapides, les usages, le sélecteur ; le
            // gestionnaire les range d'un trait (les barres à
            // champ demeurent : leur rangement leur appartient)
            boolean floatingWasShown = popups.anyFloatingShown();
            popups.dismissFloating();
            if (floatingWasShown) {
                invalidate();
            }
            // une sélection vivante se saisit d'abord par ses
            // poignées (le défilement n'y a pas droit)
            grabSelectionHandle(event.getX(), event.getY());
            // le traîné-déposé : un appui dans le TEXTE de la
            // sélection (pas sur une poignée) l'arme — le glissé
            // qui suit, avant le seuil de l'appui long, déplacera
            // le texte au doigt
            touch.armTextDrag(!touch.isHandleDragging()
                    && event.getX() >= getPaddingLeft()
                    && hasSelection()
                    && selectionStart() <= caretViewport.offsetNearest(event.getX(), event.getY())
                    && caretViewport.offsetNearest(event.getX(), event.getY()) <= selectionEnd());
    }

    /**
     * Les événements d'accessibilité par défaut gardent leurs
     * remplissages de texte (la frappe s'y entend).
     */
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
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            // LA GLISSADE D'INERTIE MEURT AU CONTACT NEUF : le doigt qui se pose reprend le défilement à sa
            // main — le pistage de vitesse naît propre
            glide.abortAnimation();
            gliding = false;
            if (velocity != null) {
                velocity.recycle();
            }
            velocity = android.view.VelocityTracker.obtain();
            velocity.addMovement(event);
            if (cardTouchAtDown(event)) {
                return true;
            }
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE
                && velocity != null) {
            velocity.addMovement(event);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                && velocity != null) {
            velocity.addMovement(event);
        }
        if (downOnCard) {
            routeCardGesture(event);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onFingerDown(event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                // le second doigt se pose : le pincement s'engage (les
                // gestes en cours se rangent — la poignée se lâche, la
                // sélection reste posée)
                if (event.getPointerCount() >= 2) {
                    engagePinch(event);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // un doigt du pincement s'en va : le zoom se dénoue, le
                // doigt qui demeure peut glisser sans sauter
                if (pinch.isPinching()) {
                    endPinch(event);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                onFingerMove(event);
                break;
            case MotionEvent.ACTION_UP:
                onFingerUp(event);
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                // le système reprend le geste (la navigation par geste,
                // une vue parente) : les traînements se rangent comme
                // au lâcher — sinon la loupe resterait posée à jamais
                // et la barre de sélection ne naîtrait jamais (l'état
                // de poignée tenue tuerait les deux) ; le pincement
                // s'y range pareillement ; la glissade d'inertie
                // aussi
                glide.abortAnimation();
                gliding = false;
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                pinch.reset();
                downOnInfo = false;
                if (touch.isHandleDragging() || touch.isTextDragging()
                        || touch.isDragging()) {
                    edgeScroller.cancel();
                    touch.settle();
                    touch.forgetTap();
                    invalidate();
                }
                break;
            default:
                break;
        }
        return true;
    }

    /**
     * LES POPUPS ANIMENT-ELLES ? — le flot d'une carte vers sa pose
     * neuve (le retour du terrain : « une animation plus fluide »), ou
     * le clignotement d'un champ délégué (une barre à champ vit : son
     * curseur clignote). La vue y réclame la trame suivante (le
     * clignote et le flot se portent par les trames, jamais de fil
     * d'horloge — la leçon du paquetage).
     */
    private boolean popupsAnimating() {
        return (usageCard != null && usageCard.isShown() && usageCard.floating())
                || (targetCard != null && targetCard.isShown() && targetCard.floating())
                || (problemsCard != null && problemsCard.isShown() && problemsCard.floating())
                || (clipboardCard != null && clipboardCard.isShown() && clipboardCard.floating())
                || (structureCard != null && structureCard.isShown() && structureCard.floating())
                || (importBubbleCard != null && importBubbleCard.isShown() && importBubbleCard.floating())
                || (previewCard != null && previewCard.isShown() && previewCard.floating())
                || (gotoCard != null && gotoCard.isShown() && gotoCard.floating())
                || (recentCard != null && recentCard.isShown() && recentCard.floating())
                || (renamePreviewCard != null && renamePreviewCard.isShown() && renamePreviewCard.floating())
                || (aiDiffCard != null && aiDiffCard.isShown() && aiDiffCard.floating())
                || (surroundCard != null && surroundCard.isShown() && surroundCard.floating())
                || (snippetCard != null && snippetCard.isShown() && snippetCard.floating())
                || (completionCard != null && completionCard.isShown() && completionCard.floating())
                || (searchBar != null && searchBar.isShown())
                || (gotoBar != null && gotoBar.isShown())
                || (renameBar != null && renameBar.isShown())
                || (aiEditBar != null && aiEditBar.isShown());
    }

    /**
     * La traîne du doigt sur la carte DÉFILE la première liste vivante
     * (le retour du terrain : « même celui avec Scroll je ne peux
     * scroller ») : une seule carte flottante vit à la fois (l'exclusion
     * mutuelle du gestionnaire), la complétion y vit seule aussi — la
     * carte vivante prend la traîne, les autres y dorment.
     *
     * @param dy le delta du doigt depuis la trame d'avant (px, positif
     *           vers le bas)
     * @return vrai quand une fenêtre de rangées a bougé
     */
    private boolean cardListScrolled(float dy) {
        boolean moved = false;
        if (usageCard != null && usageCard.isShown()) {
            moved |= usageCard.dragRows(dy);
        }
        if (targetCard != null && targetCard.isShown()) {
            moved |= targetCard.dragRows(dy);
        }
        if (problemsCard != null && problemsCard.isShown()) {
            moved |= problemsCard.dragRows(dy);
        }
        if (structureCard != null && structureCard.isShown()) {
            moved |= structureCard.dragRows(dy);
        }
        if (importBubbleCard != null && importBubbleCard.isShown()) {
            moved |= importBubbleCard.dragRows(dy);
        }
        if (previewCard != null && previewCard.isShown()) {
            moved |= previewCard.dragRows(dy);
        }
        if (gotoCard != null && gotoCard.isShown()) {
            moved |= gotoCard.dragRows(dy);
        }
        if (recentCard != null && recentCard.isShown()) {
            moved |= recentCard.dragRows(dy);
        }
        if (renamePreviewCard != null && renamePreviewCard.isShown()) {
            moved |= renamePreviewCard.dragRows(dy);
        }
        if (surroundCard != null && surroundCard.isShown()) {
            moved |= surroundCard.dragRows(dy);
        }
        if (snippetCard != null && snippetCard.isShown()) {
            moved |= snippetCard.dragRows(dy);
        }
        if (clipboardCard != null && clipboardCard.isShown()) {
            moved |= clipboardCard.dragRows(dy);
        }
        if (completionCard != null && completionCard.isShown()) {
            moved |= completionCard.dragRows(dy);
        }
        if (diagnosticCard != null && diagnosticCard.isShown()) {
            moved |= diagnosticCard.dragRows(dy);
        }
        // LE DÉBORDEMENT défile pareillement (le terrain du terrain :
        // « corrigé aussi le poppup débordement Scroll… ») — la traîne y
        // suit le doigt pixel par pixel
        if (overflowCard != null && overflowCard.isShown()) {
            moved |= overflowCard.dragRows(dy);
        }
        return moved;
    }


    /**
     * Le centre d'une poignée de sélection : sous la borne (le cercle
     * du bas de ligne), au-dessus si la ligne touche le bas de la vue
     * — le dessin et la saisie partagent la géométrie.
     */
    private float[] handleCenter(int offset) {
        int line = buffer.lineOfOffset(offset);
        int column = offset - buffer.getLineStart(line);
        float x = getPaddingLeft() + column * charWidth - scrollX;
        float top = getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
        float y = top + lineHeight + dp(5);
        if (y + dp(7) > getHeight() - getPaddingBottom()) {
            y = top - dp(5);
        }
        return new float[] {x, y};
    }

    /**
     * La poignée sous le doigt se saisit : la borne la plus proche
     * devient la borne traînée, l'autre se fixe. Une cible de
     * 24 dp de rayon (48 dp de diamètre — la consigne d'ergonomie).
     */
    private void grabSelectionHandle(float x, float y) {
        if (!hasSelection()) {
            return;
        }
        float[] start = handleCenter(selectionStart());
        float[] end = handleCenter(selectionEnd());
        float toStart = distanceTo(x, y, start[0], start[1]);
        float toEnd = distanceTo(x, y, end[0], end[1]);
        float radius = dp(24);
        if (Math.min(toStart, toEnd) > radius) {
            return;
        }
        requestFocus();
        clearComposing();
        touch.holdsHandle(toStart <= toEnd ? 1 : 2,
                toStart <= toEnd ? selectionEnd() : selectionStart(), y);
    }

    /**
     * L'engagement du traînement sans poignée saisie (l'appui long
     * qui glisse) : la borne la plus proche du doigt devient la borne
     * traînée.
     */
    private void engageSelectionDrag(float x, float y) {
        float[] start = handleCenter(selectionStart());
        float[] end = handleCenter(selectionEnd());
        int bound = distanceTo(x, y, start[0], start[1])
                <= distanceTo(x, y, end[0], end[1]) ? 1 : 2;
        touch.holdsHandle(bound, bound == 1 ? selectionEnd() : selectionStart(), y);
    }

    /**
     * La borne traînée suit le doigt : l'offset sous le doigt borne
     * la sélection côté traîné, la borne fixe la garde de l'autre
     * côté — la sélection ne s'inverse pas en cours de traînement.
     * Le doigt près des bords fait défiler (une ligne par événement).
     */
    private void dragSelectionBound(float x, float y) {
        autoScrollNearEdges(x, y);
        touch.finger(x, y);
        int offset = caretViewport.offsetNearest(x, y);
        if (touch.draggedBound() == 1) {
            selection.setCaret(Math.min(offset, touch.fixedBound()));
            selection.setAnchor(touch.fixedBound());
        } else {
            selection.setCaret(Math.max(offset, touch.fixedBound()));
            selection.setAnchor(touch.fixedBound());
        }
        invalidate();
    }

    /**
     * Le défilement de suivi : le doigt dans la bande du haut ou du
     * bas fait défiler d'une ligne (la saisie suit alors le texte
     * révélé).
     */
    private void autoScrollNearEdges(float x, float y) {
        float band = dp(24);
        float top = getPaddingTop();
        float bottom = getHeight() - getPaddingBottom();
        float left = getPaddingLeft();
        float right = getWidth() - getPaddingRight();
        if (y < top + band) {
            scrollY = clampToRange(scrollY - lineHeight, 0.0f, maxScroll());
        } else if (y > bottom - band) {
            scrollY = clampToRange(scrollY + lineHeight, 0.0f, maxScroll());
        }
        // le traîné de la borne vers le bord latéral fait défiler
        // horizontalement (la colonne atteinte s'y révèle) — la
        // sélection suit le texte révélé
        if (x < left + band) {
            scrollX = clampToRange(scrollX - charWidth * 2.0f, 0.0f, maxScrollX());
        } else if (x > right - band) {
            scrollX = clampToRange(scrollX + charWidth * 2.0f, 0.0f, maxScrollX());
        }
    }

    private static float distanceTo(float x, float y, float toX, float toY) {
        float dx = x - toX;
        float dy = y - toY;
        return (float) Math.sqrt(dx * dx + dy * dy);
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
        lastFrameEngineNanos = 0L;
        // l'ancre de mémoire libre se relit à une trame sur
        // l'intervalle MEMORY_ANCHOR_INTERVAL (le rapport a montré deux lectures
        // de l'environnement à CHAQUE image pour la pire trame —
        // l'échantillon suffit au relevé, la trame ordinaire n'en
        // paie plus aucune)
        if ((frameCount & (MEMORY_ANCHOR_INTERVAL - 1)) == 0) {
            memoryAnchor = Runtime.getRuntime().freeMemory();
        }
        super.onDraw(canvas);
        canvas.drawColor(themeBackground);
        int count = buffer.getLineCount();
        int first = firstVisibleLine();
        int last = lastVisibleLine();
        updateStructureCaches();
        // LA TRAME PEINT PAR COUCHES : le fond et ses couches posées
        // (la gouttière, la bande de portée), le corps du texte dans
        // sa translation, les couches du texte, les cartes, la
        // minimap — l'odomètre clôt
        drawBackgroundLayers(canvas, first, last, count);
        // le corps du texte défile horizontalement (la translation
        // n'y porte QUE lui), le curseur et le bandeau épinglé y
        // vivent, le restore y clôt la translation
        drawTextBody(canvas, first, last, count);
        drawAnalysisAndCards(canvas, first, last, count);
        drawFloatingCards(canvas);
        drawAnimationsAndMinimap(canvas, frameBegin);
    }

    /**
     * LES COUCHES DU FOND : la gouttière puis la bande de portée —
     * la bande de portée se peint avant le texte (le texte se
     * dessine dessus), la sélection par-dessus elle, la recherche
     * par-dessus tout ça (la correspondance courante domine), les
     * guides et la paire après.
     */
    private void drawBackgroundLayers(Canvas canvas, int first, int last,
            int count) {
        gutterPainter.drawGutter(canvas, first, last, count);
        drawScopeBand(canvas, first, last, count);
    }

    /**
     * LE CORPS DU TEXTE : la translation horizontale n'y porte QUE
     * lui (la gouttière, les cartes et le bandeau demeurent posés à
     * la vue — le scrollX y est soustrait à la main aux rares
     * endroits qui convertissent un point). La sélection, la
     * recherche, les surlignages du serveur, puis chaque ligne
     * visible (les jetons, le soft wrap, le pli replié coupé à son
     * ouvrant, le placeholder, l'inlay, la composition), la
     * structure, le blame en ligne, le curseur, le fantôme, les
     * poignées, l'aperçu de dépôt et le bandeau épinglé — le restore
     * y clôt la translation.
     */
    private void drawTextBody(Canvas canvas, int first, int last, int count) {
        // le corps du texte défile horizontalement : la translation
        // n'y porte QUE lui (la gouttière, les cartes et le bandeau
        // demeurent posés à la vue — le scrollX y est soustrait à la
        // main aux rares endroits qui convertissent un point)
        int textSave = canvas.save();
        canvas.translate(-scrollX, 0.0f);
        drawSelection(canvas, first, last, count);
        drawSearchHighlights(canvas, first, last, count);
        drawServerHighlights(canvas, first, last, count);
        for (int line = first; line <= last && line < count; line++) {
            if (isHidden(line)) {
                continue;
            }
            int start = buffer.getLineStart(line);
            int end = buffer.getLineEnd(line);
            float baseline = lineBaseline(line);
            // LE SOFT WRAP (la leçon de la référence : la ligne qui
            // dépasse coupe à la largeur, chaque RANGÉE rend sa
            // tranche à sa ligne visuelle — la suite s'indente au
            // premier caractère non blanc)
            int rows = softWrap ? wrapModel.rowsOf(line) : 1;
            // L'EN-TÊTE REPLIÉ COUPE À SON OUVRANT (B6) : l'accolade
            // ouvrante est comprise dans ce
            // qui disparaît — « method { » replié n'affiche plus son
            // ouvrant, le placeholder « {...} » le remplace, l'écran
            // ne le montre pas deux fois
            boolean foldedHere = folds.isFolded(line);
            int drawEnd = end;
            if (foldedHere) {
                int cut = lastOpenerColumn(
                        buffer.getText(start, end).toString());
                if (cut >= 0) {
                    drawEnd = Math.max(start, start + cut);
                }
            }
            if (end > start) {
                if (rows <= 1) {
                    // LE CHIP DE COULEUR se peint SOUS le texte (le
                    // fond translucide y teinte le littéral, le
                    // liseré le borde — la leçon de la référence :
                    // le littéral reste LISIBLE, jamais caché) — la
                    // coupe du pli s'y respire aussi (les chips
                    // au-delà de l'ouvrant ne vivent plus, le
                    // placeholder les remplace)
                    drawColorChips(canvas, line, drawEnd, baseline);
                    drawTokens(canvas, line, start, drawEnd, baseline);
                } else {
                    drawWrappedLine(canvas, line, start, drawEnd, baseline,
                            drawEnd == end ? rows : 1);
                }
            }
            // LE PLACEHOLDER DU PLI REPLIÉ (la leçon de la référence :
            // la ligne d'en-tête d'un pli replié y montre « {... } » —
            // « /**...*/ » pour un bloc de documentation, « //... »
            // pour un commentaire, « ... » pour les imports) : la
            // nature du pli se lit au premier caractère de l'en-tête
            if (folds.isFolded(line)) {
                drawFoldPlaceholder(canvas, line, baseline);
            }
            drawInlayHint(canvas, line, drawEnd, baseline);
            if (composingStart >= 0 && rows <= 1) {
                drawComposeUnderline(canvas, line, start, drawEnd, baseline);
            }
        }
        drawStructure(canvas, first, last, count);
        // LE BLAME EN LIGNE : le récit du dépôt à la fin de la ligne
        // où le caret repose (la marche du code ne le fait pas
        // clignoter — le repos seul le montre)
        drawInlineBlame(canvas);
        overlayPainter.drawCaret(canvas);
        drawGhostText(canvas);
        overlayPainter.drawSelectionHandles(canvas);
        drawDragPreview(canvas);
        // LE BANDEAU ÉPINGLÉ par-dessus le corps (le texte défile
        // dessous), AVANT les cartes et le bandeau (ils vivent
        // au-dessus de lui)
        drawStickyLines(canvas, first);
        canvas.restore();
    }

    /**
     * L'ANALYSE ET LES CARTES POSÉES : la loupe d'abord, puis les
     * mises à jour (l'analyse, les candidats, la signature, la barre
     * de sélection, les actions rapides — un déplacement de curseur
     * rend ses candidats dans la même trame ; P0-4 du rapport : ces
     * mises à jour devraient partir des événements, pas de la trame),
     * les soulignés de diagnostic par-dessus le texte, le bandeau
     * par-dessus tout, la popup d'info par-dessus le bandeau, et les
     * cartes posées (complétion, signature, diagnostic, actions
     * rapides, barre de sélection).
     */
    private void drawAnalysisAndCards(Canvas canvas, int first, int last,
            int count) {
        drawLoupe(canvas);
        // les soulignés de diagnostic par-dessus le texte, le bandeau
        // par-dessus tout, la popup d'info par-dessus le bandeau — P0-4
        // du rapport : les mises à jour partent des ÉVÉNEMENTS, pas de
        // la trame. La complétion y a migré la première (la migration événementielle :
        // le texte muté [modelListener], le curseur déplacé
        // [selectionSuggestListener], la réponse du serveur arrivée
        // [refreshSuggestions] — les autres dérivés suivront, un à la
        // fois, éprouve à l'appui)
        refreshAnalysis();
        updateSignature();
        updateSelectionBar();
        updateQuickActions();
        drawDiagnostics(canvas, first, last, count);
        drawDiagnosticBadge(canvas);
        drawCompletionCard(canvas);
        drawInfoPopup(canvas);
        drawSignatureCard(canvas);
        drawDiagnosticCard(canvas);
        drawQuickActionCard(canvas);
        drawSelectionBar(canvas);
    }

    /**
     * LES CARTES FLOTTANTES : les barres et cartes posées au caret
     * (la recherche, l'aller-à, le renommage, la barre d'instruction
     * de l'assistant, les usages, les cibles, les problèmes, le
     * presse-papiers, la structure, la bulle de l'import, la
     * définition en aperçu, l'aller au symbole, les fichiers
     * récents, l'aperçu du renommage, l'entourer de, les extraits)
     * glissent à leur pose nouvelle (au flot), par-dessus tout —
     * le clavier délégué, la pose se recalcule ici : le caret les
     * suit, le harnais la lit.
     */
    private void drawFloatingCards(Canvas canvas) {
        // les cartes de recherche et d'aller-à, par-dessus tout :
        // dessinées dans la vue, posées au
        // caret, le clavier délégué (la pose se recalcule ici : le
        // caret les suit, le harnais la lit)
        if (searchBar != null && searchBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(searchBar.floatOffsetX(), searchBar.floatOffsetY());
            searchBar.draw(canvas, popupMetrics());
            canvas.restore();
        }
        if (gotoBar != null && gotoBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(gotoBar.floatOffsetX(), gotoBar.floatOffsetY());
            gotoBar.draw(canvas, popupMetrics());
            canvas.restore();
        }
        // la carte de renommage, par-dessus tout elle aussi : posée au
        // caret, le clavier délégué — la pose se recalcule ici, le
        // caret la suit (le harnais la lit)
        if (renameBar != null && renameBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(renameBar.floatOffsetX(), renameBar.floatOffsetY());
            renameBar.draw(canvas, popupMetrics());
            canvas.restore();
        }
        // LA BARRE D'INSTRUCTION DE L'ASSISTANT, par-dessus tout elle
        // aussi : posée au caret, le clavier délégué — la pose se
        // recalcule ici, le caret la suit (le harnais la lit)
        if (aiEditBar != null && aiEditBar.isShown()) {
            int flotSave = canvas.save();
            canvas.translate(aiEditBar.floatOffsetX(), aiEditBar.floatOffsetY());
            aiEditBar.draw(canvas, popupMetrics());
            canvas.restore();
        }
        // la carte des usages, par-dessus tout : posée au caret, la
        // rangée choisie y navigue (le harnais la lit)
        if (usageCard != null && usageCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(usageCard.floatOffsetX(), usageCard.floatOffsetY());
            usageCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        // les QUATRE nouvelles (le choix de cibles/la liste des problèmes/l'historique du presse-papiers/la structure du fichier du rapport) : posées au
        // caret pareillement — le choix de cibles, la liste des
        // problèmes, l'historique du presse-papiers, la structure (sa
        // ligne courante se lit au caret)
        if (targetCard != null && targetCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(targetCard.floatOffsetX(), targetCard.floatOffsetY());
            targetCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (problemsCard != null && problemsCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(problemsCard.floatOffsetX(), problemsCard.floatOffsetY());
            problemsCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (clipboardCard != null && clipboardCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(clipboardCard.floatOffsetX(), clipboardCard.floatOffsetY());
            clipboardCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (structureCard != null && structureCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(structureCard.floatOffsetX(),
                    structureCard.floatOffsetY());
            structureCard.draw(canvas, caretTop, caretTop + lineHeight,
                    caretLineIndex, popupMetrics());
            canvas.restore();
        }
        // LES SEPT NOUVELLES du plan des popups,
        // posées au caret pareillement : la bulle de l'import (AU-DESSUS
        // DU MOT — la leçon de la pastille du diagnostic), la
        // définition en aperçu, l'aller au symbole, les fichiers
        // récents, l'aperçu du renommage, l'entourer de, les extraits
        if (importBubbleCard != null && importBubbleCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(importBubbleCard.floatOffsetX(), importBubbleCard.floatOffsetY());
            importBubbleCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (previewCard != null && previewCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(previewCard.floatOffsetX(), previewCard.floatOffsetY());
            previewCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (gotoCard != null && gotoCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(gotoCard.floatOffsetX(), gotoCard.floatOffsetY());
            gotoCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (recentCard != null && recentCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(recentCard.floatOffsetX(), recentCard.floatOffsetY());
            recentCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (renamePreviewCard != null && renamePreviewCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(renamePreviewCard.floatOffsetX(), renamePreviewCard.floatOffsetY());
            renamePreviewCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        // L'APERÇU DE LA MODIFICATION DE L'ASSISTANT (B3), posé au
        // caret pareillement : la proposition s'y lit (Avant / Après),
        // les verdicts y vivent
        if (aiDiffCard != null && aiDiffCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(aiDiffCard.floatOffsetX(), aiDiffCard.floatOffsetY());
            aiDiffCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (surroundCard != null && surroundCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(surroundCard.floatOffsetX(), surroundCard.floatOffsetY());
            surroundCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
        if (snippetCard != null && snippetCard.isShown()) {
            int caretLineIndex = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float caretTop = getPaddingTop()
                    + visibleIndexOf(caretLineIndex) * lineHeight - scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(snippetCard.floatOffsetX(), snippetCard.floatOffsetY());
            snippetCard.draw(canvas, caretTop, caretTop + lineHeight,
                    popupMetrics());
            canvas.restore();
        }
    }

    /**
     * LES ANIMATIONS ET LA MINIMAP : le flot des cartes et le
     * clignotement des champs réclament la trame suivante, le
     * sélecteur de couleur se pose au littéral du caret, les
     * animations de popup se jouent trame après trame, la minimap
     * (sa réglette de structure au défilement, sa barre
     * d'annulation/rétablissement) se dessine au bord droit, la
     * fenêtre visible est payée (le reste remplit au fil de fond)
     * et l'odomètre de trame clôt (la pire trame retient son temps
     * moteur et sa signature de mémoire — la première lecture de
     * l'horloge vit dans la trame qui la consomme).
     */
    private void drawAnimationsAndMinimap(Canvas canvas, long frameBegin) {
        // LE CLIGNOTEMENT DU CURSEUR à INVALIDATION BORNÉE (la
        // facture de la référence) : la trame du demi-cycle ne
        // redessine QUE le rectangle du curseur — la gouttière, la
        // minimap, la sélection et les cartes ne se repeignent plus
        // au rythme du caret (le rectangle sale dit à la vue ce
        // qu'elle repeint — le demi-cycle repeint l'allumé par
        // l'éteint). Le curseur hors fenêtre (caret défilé, dépôt
        // d'un traîné hors cadre) retombe à la trame pleine : la
        // géométrie suit le dessin, jamais l'inverse — et la
        // trame suivante se réclame au repos, jamais de fil
        // d'horloge (la leçon du paquetage : la trame portante anime)
        if (isFocused() && !hasSelection()) {
            if (overlayPainter.caretDirtyBounds(caretDirtyRect)) {
                postInvalidateDelayed(CARET_BLINK_MS, caretDirtyRect.left,
                        caretDirtyRect.top, caretDirtyRect.right,
                        caretDirtyRect.bottom);
            } else {
                postInvalidateDelayed(CARET_BLINK_MS);
            }
        }
        // LE FLOT DES CARTES ET LE CLIGNOTEMENT DES CHAMPS : la trame
        // suivante se réclame tant qu'une carte glisse à sa pose neuve
        // ou qu'une barre à champ vit (son curseur clignote — la trame
        // porte le clignote, à la leçon des animations du paquetage)
        if (popupsAnimating()) {
            invalidate();
        }
        // le sélecteur de couleur, par-dessus tout : posé au littéral
        // #RRGGBB du caret, la teinte y vit sous le doigt
        if (colorPickerCard != null && colorPickerCard.isShown()) {
            int pickerLine = buffer.lineOfOffset(
                    Math.min(selection.caret(), buffer.length()));
            float pickerTop = getPaddingTop()
                    + visibleIndexOf(pickerLine) * lineHeight - scrollY;
            colorPickerCard.draw(canvas, pickerTop, pickerTop + lineHeight,
                    popupMetrics());
        }
        // une animation de popup vit (ouverture ou sortie) : la trame
        // suivante se réclame — le fondu se joue trame après trame,
        // sans fil d'horloge (la trame portante anime)
        if (completionCard.isAnimating() || infoPopup.isAnimating()
                || diagnosticCard.isAnimating()) {
            invalidate();
        }
        // LA MINIMAP par-dessus tout (la carte du document au bord
        // droit — la fenêtre courante s'y cadre, SA BARRE
        // d'annulation/rétablissement en tête) : les lignes du
        // document entier y passent, une rangée fine chacune
        int firstVisible = firstVisibleLine();
        int lastVisible = lineOfVisibleIndex(
                (int) ((getHeight() - getPaddingTop() + scrollY) / lineHeight));
        if (minimapEnabled) {
            // LA RÉGLETTE DE STRUCTURE : le défilement la montre, l'instant
            // passé il l'efface ; les graduations se relisent aux bornes de
            // plis au changement du document (jamais à la trame)
            long nowMillis = android.os.SystemClock.uptimeMillis();
            boolean justScrolled = scrollY != scrubLastScroll;
            if (justScrolled) {
                scrubLastScroll = scrollY;
                minimap.noteScrolled(nowMillis);
                // l'effacement à venir s'arme : la trame du fondu partira
                // seule (l'instant passé, la réglette s'efface)
                postInvalidateDelayed(minimap.fadeBeginsIn(nowMillis));
            }
            if (scrubberTicksRevision != buffer.getRevision()) {
                scrubberTicks = Minimap.ticksOf(foldBounds,
                        buffer.getLineCount());
                scrubberTicksRevision = buffer.getRevision();
            }
            float scrubAlpha = minimap.appearAlpha(nowMillis);
            if (scrubAlpha > 0.0f && scrubAlpha < 1.0f) {
                invalidate();
            }
            minimap.setColors(theme.defaultColor(),
                    (themeBackground & 0x00FFFFFF) | 0x14000000, CARET_COLOR);
            minimap.draw(canvas, getWidth(), getHeight(), scrollY,
                    maxScroll(), buffer.getLineCount(), scrubberTicks,
                    scrubDragging, scrubberBubbleText(firstVisible),
                    nowMillis);
        }
        // la fenêtre visible est payée : le reste remplit au fil de fond
        ensureFill();
        lastFrameNanos = System.nanoTime() - frameBegin;
        if (lastFrameNanos > worstFrameNanos) {
            worstFrameNanos = lastFrameNanos;
            worstFrameEngineNanos = lastFrameEngineNanos;
            // la mémoire rendue pendant la trame : un ramasse-miettes
            // qui y court laisse sa signature (un bond de mémoire
            // libre) — comparée à l'ancre échantillonnée, pas à
            // une lecture par image
            worstFrameMemoryDelta =
                    Runtime.getRuntime().freeMemory() - memoryAnchor;
        }
        frameCount++;
    }

    /**
     * Recalcule la paire et la portée quand le curseur ou le texte
     * bouge (les deux lectures partagent le même cache — un
     * déplacement ne paie les marches qu'une fois).
     */
    private void updateStructureCaches() {
        if (selection.caret() == pairCaret && buffer.getRevision() == pairRevision) {
            return;
        }
        pairCaret = selection.caret();
        pairRevision = buffer.getRevision();
        int caret = Math.min(selection.caret(), buffer.length());
        bracketPair = structure.pairAt(caret);
        scopeRange = structure.scopeAt(caret);
    }

    /**
     * LES EN-TÊTES ÉPINGLÉS (le « sticky line » des éditeurs
     * modernes) : pendant le défilement, les blocs
     * englobants de la première ligne visible — la méthode, sa classe
     * — se posent au sommet de la vue : l'en-tête sorti de l'écran par
     * le haut y reste lisible, le lecteur ne perd jamais son bloc. Le
     * bandeau se peint PAR-DESSUS le corps (le texte défile dessous),
     * le texte de l'en-tête au stylo du corps (la coloration du jeton
     * s'y lit pareil), le fond au fond du thème, un filet discret au
     * bas le borne.
     */
    private void drawStickyLines(Canvas canvas, int first) {
        if (!stickyLinesShown) {
            return;
        }
        // LA LIGNE DE RÉFÉRENCE VIT SOUS LA BANDE (S3 du rapport) :
        // la bande masque count rangées — le calcul des en-têtes se
        // fait sur la première ligne ENCORE VISIBLE, et l'ajout d'un
        // en-tête abaisse la référence : la boucle se joue jusqu'à
        // la stabilité (un en-tête de plus ne change plus la ligne
        // sous la bande)
        int reference = first;
        for (int round = 0; round <= StickyLines.MAX_PINNED + 1; round++) {
            sticky.update(reference, foldBounds, buffer.getLineCount(),
                    this::isHidden);
            int below = lineOfVisibleIndex(
                    (int) ((scrollY + sticky.count() * lineHeight) / lineHeight));
            if (below <= reference) {
                break;
            }
            reference = below;
        }
        if (sticky.count() == 0) {
            return;
        }
        // LE FOND SE PEINT DANS L'ESPACE VUE, EN RESPECTANT LA
        // GOUTTIÈRE (S1 du rapport) : le panneau de la gouttière
        // demeure visible sous la bande — les numéros de ligne et
        // les chevrons de pli des rangées épinglées s'y redessinent
        // par-dessus ; le fond ne couvre que la zone de texte
        float bottom = stickyBandBottom();
        float gutterRight = getPaddingLeft() - dp(8);
        canvas.drawRect(gutterRight, 0.0f, getWidth(), bottom, stickyPaint);
        canvas.drawRect(gutterRight, bottom - dp(1), getWidth(), bottom,
                stickyBorderPaint);
        // LA POUSSÉE PROGRESSIVE (§6, la suite du rapport) : le
        // dernier rang (le plus interne) glisse du PIXEL PARTIEL du
        // défilement (scrollY modulo la hauteur de ligne) —
        // l'en-tête qui arrive SE POUSSE doucement sous les siens
        // au lieu d'y sauter ; les rangées établies demeurent posées
        float partial = scrollY % lineHeight;
        float push = (sticky.count() >= StickyLines.MAX_PINNED
                || lastRowPushes(first)) ? partial : 0.0f;
        // LA GOUTTIÈRE DES RANGÉES ÉPINGLÉES : le numéro de ligne et
        // le CHEVRON DE PLI de chaque en-tête y vivent (S1 et sa
        // suite) — posés au panneau, hors défilement, comme ceux du
        // corps
        if (lineNumbersEnabled) {
            for (int row = 0; row < sticky.count(); row++) {
                float rowPush = row == sticky.count() - 1 ? push : 0.0f;
                gutter.drawNumber(canvas, sticky.header(row),
                        stickyBaseline(row) + rowPush, columns.numbersRight());
                // le chevron du pli épinglé : la rangée porte SON
                // pli (l'en-tête EST une ouverture de pli — le
                // chevron y vit comme au corps)
                if (foldBounds.foldStartsAt(sticky.header(row))) {
                    drawStickyFoldMarker(canvas, sticky.header(row),
                            stickyBaseline(row) + rowPush,
                            folds.isFolded(sticky.header(row)));
                }
            }
        }
        // LE TEXTE ÉPINGLÉ SE PEINT DANS LA TRANSLATION DU CORPS,
        // DÉCOUPÉ À LA ZONE DE TEXTE (S2 du rapport) : le défilement
        // horizontal y glisse le texte sous la bande opaque, la
        // découpe le borne à sa zone — jamais sur la gouttière
        int textSave = canvas.save();
        canvas.translate(-scrollX, 0.0f);
        canvas.clipRect(scrollX + gutterRight, 0.0f,
                scrollX + getWidth(), bottom);
        for (int row = 0; row < sticky.count(); row++) {
            int line = sticky.header(row);
            int start = buffer.getLineStart(line);
            int end = buffer.getLineEnd(line);
            if (end > start) {
                float rowPush = row == sticky.count() - 1 ? push : 0.0f;
                drawTokens(canvas, line, start, end,
                        stickyBaseline(row) + rowPush);
            }
        }
        canvas.restore();
    }

    /**
     * Le dernier rang épingle se POUSSERA-t-il au pixel partiel : la
     * rangée sous la bande vit à son tour une ouverture de pli (la
     * ligne encore visible ouvre un bloc) — l'en-tête qui arrive
     * s'y presse déjà, la poussée progressive l'y glisse.
     */
    private boolean lastRowPushes(int first) {
        int below = lineOfVisibleIndex(
                (int) ((scrollY + sticky.count() * lineHeight) / lineHeight));
        return below < buffer.getLineCount()
                && foldBounds.foldStartsAt(below)
                && !isHidden(below);
    }

    /**
     * Le chevron du pli d'une rangée épinglée : la rangée vit au
     * sommet, hors défilement — son chevron y suit (le même dessin
     * que la gouttière du corps : l'en-tête épinglé EST une
     * ouverture de pli, son chevron ouvert y vit, SANS le filet —
     * l'étendue du bloc se lit au corps).
     */
    private void drawStickyFoldMarker(Canvas canvas, int line, float baseline,
            boolean isFolded) {
        float mid = baseline + (fontMetrics.top + fontMetrics.bottom) / 2.0f;
        float cx = columns.foldCenter(lineNumbersEnabled);
        if (isFolded) {
            gutter.drawFoldAnchor(canvas, Gutter.FOLD_COLLAPSED, cx, mid);
        } else {
            gutter.drawFoldAnchor(canvas, Gutter.FOLD_EXPANDED_TOP, cx, mid);
        }
    }

    /** La ligne de base d'une rangée épinglée (posée au sommet, sans
     * le défilement — l'épinglage y vit). */
    private float stickyBaseline(int row) {
        return getPaddingTop() - fontMetrics.top + row * lineHeight;
    }

    /**
     * Le bas du bandeau épinglé (le sommet de la vue plus une rangée
     * par en-tête). Publique : le harnais y borne ses preuves, la
     * branche tactile y borne son tap.
     *
     * @return le bas du bandeau, 0 sans en-tête épinglé
     */
    public float stickyBandBottom() {
        return getPaddingTop() + sticky.count() * lineHeight;
    }

    /**
     * Le nombre d'en-têtes épinglés au sommet (le harnais le lit).
     *
     * @return de 0 à {@link StickyLines#MAX_PINNED}
     */
    public int stickyLineCount() {
        return stickyLinesShown ? sticky.count() : 0;
    }

    /**
     * La ligne d'en-tête épinglée d'indice donné.
     *
     * @param row l'indice, 0 le plus externe
     * @return l'indice de la ligne d'en-tête
     */
    public int stickyLine(int row) {
        return sticky.header(row);
    }

    /**
     * Les en-têtes épinglés se posent-ils au sommet de la vue.
     *
     * @return vrai posés (le défaut)
     */
    public boolean isStickyLinesShown() {
        return stickyLinesShown;
    }

    /**
     * Les en-têtes épinglés au sommet de la vue (le « sticky line ») :
     * vrai les pose (le défaut), faux les retire — l'hôte d'un
     * document court s'en passe, le bandeau n'y mange jamais l'écran.
     *
     * @param shown vrai pose les en-têtes épinglés
     */
    public void setStickyLinesShown(boolean shown) {
        if (stickyLinesShown == shown) {
            return;
        }
        stickyLinesShown = shown;
        invalidate();
    }

    /** Le bandeau suit le fond du thème : opaque comme lui, filet
     * discret au bas — le fond clair porte un trait sombre, le fond
     * sombre un trait clair (la luminance y décide). */
    private void syncStickyPaints() {
        stickyPaint.setColor(themeBackground);
        int channel = ((themeBackground >>> 16) & 0xFF) * 3
                + ((themeBackground >>> 8) & 0xFF) * 6
                + (themeBackground & 0xFF);
        stickyBorderPaint.setColor(
                channel >= 1280 ? 0x33000000 : 0x33FFFFFF);
    }

    /**
     * La bande de portée : le bloc englobant du curseur se teinte en
     * fond — la plage se borne à la fenêtre visible, les lignes
     * cachées par un pli ne l'élargissent pas.
     */
    private void drawScopeBand(Canvas canvas, int first, int last, int count) {
        if (scopeRange == null) {
            return;
        }
        int from = Math.max(scopeRange.fromLine(), first);
        int to = Math.min(Math.min(scopeRange.toLine(), last), count - 1);
        while (from <= to && isHidden(from)) {
            from++;
        }
        while (to >= from && isHidden(to)) {
            to--;
        }
        if (from > to) {
            return;
        }
        float top = getPaddingTop() + visibleIndexOf(from) * lineHeight - scrollY;
        float bottom = getPaddingTop() + (visibleIndexOf(to) + 1) * lineHeight - scrollY;
        canvas.drawRect(getPaddingLeft(), top, getWidth() - getPaddingRight(),
                bottom, scopePaint);
    }

    /**
     * La teinte de sélection, ligne visible par ligne visible : de la
     * borne d'entrée à la fin du texte de la ligne (les lignes
     * entièrement dedans se teintent entières, celles cachées par un
     * pli ne se dessinent pas — le plis les remplace visuellement).
     */
    private void drawSelection(Canvas canvas, int first, int last, int count) {
        if (!hasSelection()) {
            return;
        }
        selectionRenderer.draw(canvas, selectionLines, selectionStart(),
                selectionEnd(), first, last, count,
                new SelectionRenderer.Geometry(getPaddingLeft(), getPaddingTop(),
                        lineHeight, charWidth, scrollY));
    }

    /**
     * Les teintes de recherche : chaque correspondance DANS la fenêtre
     * visible se teinte, la courante plus dense — le parcours des
     * correspondances reste linéaire (le plafond le borne), le test
     * d'appartenance écarte l'essentiel.
     */
    private void drawSearchHighlights(Canvas canvas, int first, int last, int count) {
        String query = search.query();
        int[] matches = search.matches();
        if (query == null || matches.length == 0) {
            return;
        }
        int queryLength = query.length();
        int windowStart = buffer.getLineStart(first);
        int windowEnd = last + 1 < count
                ? buffer.getLineStart(last + 1) : buffer.length();
        for (int m = 0; m < matches.length; m++) {
            int start = matches[m];
            if (start >= windowEnd) {
                break;
            }
            int end = start + queryLength;
            if (end <= windowStart) {
                continue;
            }
            int line = buffer.lineOfOffset(start);
            if (isHidden(line)) {
                continue;
            }
            int lineStart = buffer.getLineStart(line);
            int columnStart = Math.max(start, windowStart) - lineStart;
            int columnEnd = Math.min(end, windowEnd) - lineStart;
            float left = getPaddingLeft() + columnStart * charWidth;
            float right = getPaddingLeft() + columnEnd * charWidth;
            float top = getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
            canvas.drawRect(left, top, right, top + lineHeight,
                    m == search.currentIndex() ? searchCurrentPaint : searchPaint);
        }
    }

    /**
     * Les teintes du serveur de langage : les occurrences du symbole
     * au curseur (le surlignage du protocole) se teintent en bleu —
     * la recherche reste ambre, les deux familles se lisent d'un
     * coup d'œil. Chaque plage vit en lignes/colonnes : la fenêtre
     * la découpe ligne par ligne (une plage peut franchir une borne
     * de ligne).
     */
    /**
     * La position (ligne, colonne) d'un protocole, bornée au texte
     * vivant : la ligne hors tampon rend -1 (la plage s'ignore), la
     * colonne hors ligne se borne à la fin de la ligne — les
     * coordonnées du serveur datent du texte qu'il a vu, jamais une
     * exception de dessin ne doit partir de là.
     *
     * @param line   la ligne
     * @param column la colonne (unités UTF-16)
     * @return l'offset borné, -1 si la ligne n'existe pas
     */
    private int offsetOfPositionClamped(int line, int column) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return -1;
        }
        int lineEnd = buffer.getLineEnd(line);
        int lineStart = buffer.getLineStart(line);
        if (column < 0) {
            return lineStart;
        }
        return Math.min(lineStart + column, lineEnd);
    }

    private void drawServerHighlights(Canvas canvas, int first, int last, int count) {
        if (serverHighlights.isEmpty()) {
            return;
        }
        int windowStart = buffer.getLineStart(first);
        int windowEnd = last + 1 < count
                ? buffer.getLineStart(last + 1) : buffer.length();
        for (LspRange range : serverHighlights) {
            // les bornes du serveur datent du texte qu'il a vu — les
            // éditions depuis peuvent raccourcir la ligne : la colonne
            // y dépasse alors la ligne (l'appareil l'a vu en plantage
            // du dessin). La position se BORNE au texte vivant,
            // jamais ne lève : une plage hors texte s'ignore
            int start = offsetOfPositionClamped(
                    range.start().line(), range.start().character());
            int end = offsetOfPositionClamped(
                    range.end().line(), range.end().character());
            if (start < 0 || end < 0 || start >= end
                    || start >= windowEnd || end <= windowStart) {
                continue;
            }
            // chaque tranche de ligne de la plage se teinte : la
            // colonne borne la première et la dernière, les
            // intermédiaires prennent la ligne entière
            int line = buffer.lineOfOffset(Math.max(start, windowStart));
            int lastLine = buffer.lineOfOffset(Math.min(end, windowEnd));
            for (; line <= lastLine; line++) {
                if (isHidden(line)) {
                    continue;
                }
                int lineStart = buffer.getLineStart(line);
                int columnStart = line == buffer.lineOfOffset(start)
                        ? start - lineStart : 0;
                int lineEnd = buffer.getLineEnd(line);
                int columnEnd = line == buffer.lineOfOffset(end)
                        ? end - lineStart : lineEnd - lineStart;
                float left = getPaddingLeft() + columnStart * charWidth;
                float right = getPaddingLeft() + columnEnd * charWidth;
                float top = getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
                canvas.drawRect(left, top, right, top + lineHeight,
                        serverHighlightPaint);
            }
        }
    }

    /**
     * Pose les plages surlignées par le serveur de langage : les
     * occurrences du symbole au curseur (le surlignage du protocole
     * — la façade du serveur les y pose, le doigt les voit). La liste
     * entière remplace la précédente ; null ou vide les range.
     *
     * @param ranges les plages surlignées (coordonnées LSP), null
     *               pour ranger
     */
    public void setServerHighlights(List<LspRange> ranges) {
        serverHighlights = ranges == null ? List.of() : List.copyOf(ranges);
        invalidate();
    }

    /**
     * Les régions repliables du serveur de langage (le protocole
     * foldingRange) : les bornes composées s'y posent — la gouttière
     * y porte leurs marqueurs, le toucher y replie (par-dessus les
     * plis du lexer). Null ou vide les range.
     *
     * @param ranges les régions repliables du serveur, null pour les
     *               ranger
     */
    public void setServerFoldRegions(List<LspFoldingRange> ranges) {
        serverFolds = ranges == null ? List.of() : List.copyOf(ranges);
        rebuildFoldLayout();
        invalidate();
    }

    /**
     * Les régions repliables déclarées par le serveur.
     *
     * @return les régions, jamais null (vide : aucune)
     */
    public List<LspFoldingRange> serverFoldRegions() {
        return serverFolds;
    }

    /**
     * Les indices à poser dans le texte (le protocole inlayHint) :
     * l'étiquette se dessine au bout du contenu de la ligne, l'encre
     * secondaire — le texte n'en bouge pas. Null ou vide les range.
     *
     * @param hints les indices du serveur, null pour les ranger
     */
    public void setInlayHints(List<LspInlayHint> hints) {
        inlayHints = hints == null ? List.of() : List.copyOf(hints);
        invalidate();
    }

    /**
     * Les indices posés dans le texte.
     *
     * @return les indices, jamais null (vide : aucun)
     */
    public List<LspInlayHint> inlayHints() {
        return inlayHints;
    }

    /**
     * Les jetons sémantiques du serveur (le protocole
     * semanticTokens) : la couche du protocole au-dessus de la
     * coloration locale — les plans de rendu se recuisent (c'est un
     * re-rendu, jamais une retokenisation : les jetons du moteur ne
     * bougent pas). Null ou vide les range.
     *
     * @param tokens les jetons du serveur, null pour les ranger
     */
    public void setServerSemantics(List<LspSemanticToken> tokens) {
        serverSemantics = tokens == null ? List.of() : List.copyOf(tokens);
        // LES LIGNES SERVIES SE POSENT UNE FOIS : le
        // drapeau de la fusion — l'étiquette ne balaye plus la liste
        // des jetons à chaque trame
        servedLines.clear();
        for (LspSemanticToken token : serverSemantics) {
            int line = token.range().start().line();
            if (line >= 0) {
                servedLines.set(line);
            }
        }
        renderCache.invalidate();
        invalidate();
    }

    /**
     * Les jetons sémantiques posés par le serveur.
     *
     * @return les jetons, jamais null (vide : aucun)
     */
    public List<LspSemanticToken> serverSemantics() {
        return serverSemantics;
    }

    /**
     * L'indice du serveur sur une ligne (le protocole inlayHint) :
     * l'étiquette se dessine au bout du contenu de la ligne, l'encre
     * secondaire — le texte n'en bouge pas ; sans place à l'écran,
     * l'indice se tait.
     *
     * @param canvas   le canevas de la vue
     * @param line     la ligne visible courante
     * @param drawEnd  la coupe du pli (offset de fin révélée)
     * @param baseline la ligne de base de la ligne
     */
    private void drawInlayHint(Canvas canvas, int line, int drawEnd,
            float baseline) {
        if (inlayHints.isEmpty()) {
            return;
        }
        // la coupe du pli borne l'indice : l'indication au-delà de
        // l'ouvrant ne vit plus (le placeholder y naît)
        int revealCols = Math.min(drawEnd, buffer.getLineEnd(line))
                - buffer.getLineStart(line);
        for (LspInlayHint hint : inlayHints) {
            if (hint.position().line() != line) {
                continue;
            }
            int start = buffer.getLineStart(line);
            int end = buffer.getLineEnd(line);
            int column = Math.max(0, Math.min(hint.position().character(), end - start));
            if (column >= revealCols) {
                return;
            }
            float x = getPaddingLeft() + column * charWidth + dp(6);
            if (x + inlayPaint.measureText(hint.label()) < getWidth() - getPaddingRight()) {
                canvas.drawText(hint.label(), x, baseline, inlayPaint);
            }
            return;
        }
    }

    /**
     * Les plages surlignées par le serveur (le harnais les lit).
     *
     * @return les plages en coordonnées LSP, jamais null
     */
    public List<LspRange> serverHighlights() {
        return serverHighlights;
    }

    /**
     * La popup d'info ancrée : un rectangle arrondi au-dessus de la
     * ligne d'ancrage (sous elle sans la place), borné aux bords de la
     * vue, le texte coupé à la largeur disponible — elle se dessine en
     * dernier, par-dessus le bandeau.
     */
    private void drawInfoPopup(Canvas canvas) {
        if (infoPopup.text() == null && !infoPopup.isAnimating()) {
            return;
        }
        if (infoPopup.text() != null) {
            float anchorTop = getPaddingTop()
                    + visibleIndexOf(infoPopup.line()) * lineHeight - scrollY;
            // la barre de sélection vit : la documentation s'y empile —
            // la popup s'ancre au-dessus de la barre (le « i » l'a ouverte
            // sur la sélection)
            if (selectionBar.isShown()) {
                anchorTop = Math.min(anchorTop, selectionBar.poseY());
            }
            infoPopup.draw(canvas, anchorTop, popupMetrics());
        } else {
            // la sortie se joue sur la dernière pose (les ancrages ne
            // servent plus)
            infoPopup.draw(canvas, 0.0f, popupMetrics());
        }
    }

    /**
     * La géométrie de la vue au dessin des popups : le paquet des
     * popups n'en connaît que ces nombres.
     */
    private PopupMetrics popupMetrics() {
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

    /**
     * La marge gauche du corps selon la numérotation : la largeur
     * délimitée des colonnes ({@link GutterColumns}) — avec numéros
     * le champ y vit le sien, sans numéros il rend sa place au
     * texte. Les colonnes VIVANTES ne bougent pas d'un pixel (les
     * icônes gardent leur centre), les plis suivent le filet.
     */
    private void applyGutterPadding() {
        setPadding((int) columns.width(lineNumbersEnabled),
                dp(16), dp(16), dp(16));
    }



    /**
     * Le texte de la BULLE de la réglette : la chaîne des
     * déclarations qui entourent la ligne du haut de la fenêtre («
     * Classe › méthode »), la ligne avec — la structure lue aux
     * graduations (les bornes de plis).
     *
     * @param topLine la ligne du haut de la fenêtre
     * @return le texte de la bulle, la ligne seule hors déclaration
     */
    private String scrubberBubbleText(int topLine) {
        StringBuilder chain = new StringBuilder();
        for (int want = 0; want <= 2; want++) {
            Minimap.Tick found = null;
            for (Minimap.Tick tick : scrubberTicks) {
                if (tick.level() == want && tick.line() <= topLine
                        && topLine <= tick.endLine()) {
                    found = tick;
                    break;
                }
            }
            if (found == null) {
                break;
            }
            if (chain.length() > 0) {
                chain.append(" › ");
            }
            String head = buffer.getText(buffer.getLineStart(found.line()),
                    buffer.getLineEnd(found.line())).toString().strip();
            chain.append(head, 0, Math.min(head.length(), 22));
        }
        if (chain.length() == 0) {
            return Integer.toString(topLine + 1);
        }
        return chain + " · " + (topLine + 1);
    }

    /**
     * LE GLYPHE de la colonne des icônes d'une ligne — UN SEUL y vit
     * (la discipline de l'éditeur de référence : sa gouttière n'y
     * tient qu'un glyphe, la marque de l'ordre le plus haut y
     * gagne). La priorité y parle : le point d'arrêt (l'état que le
     * doigt y a posé ne se cache pas), l'ampoule de la ligne du
     * curseur (l'appel à l'action), la sévérité (la pire y vit :
     * l'erreur domine l'avertissement), l'aperçu Compose, le
     * renseignement.
     *
     * @param line      l'indice de la ligne
     * @param caretLine l'indice de la ligne du curseur
     * @return le code du marqueur, zéro quand la colonne reste vide
     */
    private int gutterGlyph(int line, int caretLine) {
        if (breakpoints.contains(line)) {
            return Gutter.MARKER_BREAKPOINT;
        }
        if (line == caretLine && !quickActions.isEmpty()) {
            return Gutter.MARKER_LIGHTBULB;
        }
        // LA SÉVÉRITÉ SANS LA CARTE (le terrain du terrain : « plusieurs
        // diagnostics publiés, l'application bugue ») : le marqueur ne paie
        // plus la pile complète à chaque trame — les correctifs du serveur
        // ne se demandent JAMAIS ici (la tempête des requêtes y tenait
        // l'atelier : chaque trame redemandait codeActions, la réponse
        // invalidait, la trame suivante redemandait) ; les sévérités se
        // lisent là où elles vivent déjà (l'hôte, le serveur, l'analyse)
        int severity = diagnosticController.markerSeverityAt(line);
        if (severity == 1) {
            return Gutter.MARKER_ERROR;
        }
        if (severity == 2) {
            return Gutter.MARKER_WARNING;
        }
        if (lineCarriesPreview(line)) {
            return Gutter.MARKER_PREVIEW;
        }
        if (lineCarriesTest(line)) {
            return Gutter.MARKER_RUN;
        }
        if (severity == 3) {
            return Gutter.MARKER_INFO;
        }
        return 0;
    }

    /**
     * Dessine la structure de L2 par-dessus les plans : les guides
     * VERTICAUX DES BLOCS (un trait par accolade appariée — à la
     * colonne de l'ouvrante, de la ligne après l'ouvrante à la ligne
     * avant la fermante : le fil relie les accolades) et le surlignage
     * de la paire du curseur (le marqueur de pli vivait ici : il
     * demeure désormais à la gouttière, hors translation du corps —
     * l'icône ne défile pas avec le texte). La PORTÉE ACTIVE s'y met
     * en évidence : le guide du bloc qui contient le caret (et celui
     * de l'accolade appariée qu'il touche) se trace à l'encre du
     * curseur, un peu plus épais — les autres restent une ombre de
     * structure.
     */
    private void drawStructure(Canvas canvas, int first, int last, int count) {
        drawBlockGuides(canvas, first, last, count);
        if (bracketPair == null) {
            return;
        }
        boolean fromVisible = highlightPairEnd(canvas, first, last,
                bracketPair.fromLine(), bracketPair.fromColumn());
        boolean toVisible = highlightPairEnd(canvas, first, last,
                bracketPair.toLine(), bracketPair.toColumn());
        // le FIL DE LA PAIRE (l'autre fil) : quand les deux bornes se
        // voient, une jambe verticale joint l'ouvrante à la fermante —
        // au bord GAUCHE de l'ouvrante, du bas de son cadre au haut de
        // celui de la fermante — puis un COUDE HORIZONTAL la rejoint
        // quand leurs colonnes diffèrent (le zigzag qui guide l'œil
        // de l'une à l'autre)
        if (fromVisible && toVisible) {
            drawPairLink(canvas);
        }
    }

    /**
     * Le fil de la paire d'accolades : la jambe verticale au bord
     * gauche de l'OUVRANTE, le coude horizontal vers la FERMANTE
     * quand leur colonne diffère — l'encre du curseur, un trait
     * assumé (il GUIDE l'œil de l'ouvrante à la fermante, il ne
     * chuchote pas). Les bornes à la même ligne ne se joignent pas
     * (les deux cadres se lisent seuls).
     */
    private void drawPairLink(Canvas canvas) {
        if (bracketPair.toLine() <= bracketPair.fromLine()) {
            return;
        }
        float left = getPaddingLeft();
        float fromX = left + bracketPair.fromColumn() * charWidth - dp(2);
        float toX = left + bracketPair.toColumn() * charWidth;
        float fromTop = getPaddingTop()
                + visibleIndexOf(bracketPair.fromLine()) * lineHeight - scrollY;
        float toTop = getPaddingTop()
                + visibleIndexOf(bracketPair.toLine()) * lineHeight - scrollY;
        float yFrom = fromTop + lineHeight - dp(2);
        float yTo = toTop + dp(2);
        if (yTo <= yFrom) {
            return;
        }
        pairLinkPaint.setStrokeWidth(Math.max(1.25f, charWidth * 0.09f));
        // la jambe verticale : du bas de l'ouvrante au haut de la fermante
        canvas.drawLine(fromX, yFrom, fromX, yTo, pairLinkPaint);
        // le coude : quand la fermante vit à une autre colonne, le
        // trait la rejoint horizontalement — la jonction touche les DEUX
        if (Math.abs(fromX - toX) > charWidth * 0.5f) {
            canvas.drawLine(fromX, yTo, toX, yTo, pairLinkPaint);
        }
    }

    /**
     * Les guides verticaux des blocs : la table des guides se bâtit
     * sur la fenêtre visible élargie (collée à la révision courante —
     * une table périmée ne s'y trace jamais), chaque guide se tire
     * de la ligne SOUS l'ouvrante à la ligne SUR la fermante, les
     * lignes cachées par un pli ne l'élargissent pas. Le guide de la
     * portée active (le bloc du caret) s'illumine à l'encre du
     * curseur.
     */
    private void drawBlockGuides(Canvas canvas, int first, int last,
            int count) {
        if (structure == null) {
            return;
        }
        StructureGuides table = StructureGuides.of(buffer, syntax, structure,
                first, Math.min(last, count - 1), tabColumns);
        if (table.size() == 0) {
            return;
        }
        int caretLine = caretLine();
        int caretColumn = selection.caret() - buffer.getLineStart(caretLine);
        int[] active = table.activeGuides(caretLine, caretColumn);
        float left = getPaddingLeft();
        float windowTop = getPaddingTop() - scrollY;
        float windowBottom = windowTop + visibleLineCount() * lineHeight;
        float accentWidth = Math.max(2.0f, charWidth * 0.11f);
        float shadowWidth = Math.max(1.0f, charWidth * 0.06f);
        guidePaint.setStrokeWidth(shadowWidth);
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
        for (int at = 0; at < table.size(); at++) {
            Guide guide = table.guide(at);
            // les lignes cachées par un pli ne guident pas : la
            // hauteur visible de l'ouvrant décide du départ
            int fromVisible = visibleIndexOf(guide.openingLine());
            int toVisible = visibleIndexOf(guide.closingLine());
            float top = getPaddingTop() + (fromVisible + 1) * lineHeight
                    - scrollY;
            float bottom = getPaddingTop() + toVisible * lineHeight - scrollY;
            top = Math.max(top, windowTop);
            bottom = Math.min(bottom, windowBottom);
            if (bottom <= top) {
                continue;
            }
            float x = left + guide.column() * charWidth;
            if (contains(active, at)) {
                guidePaint.setStrokeWidth(accentWidth);
                guidePaint.setColor(GUIDE_ACCENT_COLOR);
            } else {
                guidePaint.setStrokeWidth(shadowWidth);
                guidePaint.setColor(GUIDE_SHADOW_COLOR);
            }
            canvas.drawLine(x, top, x, bottom, guidePaint);
        }
        // les réglages d'ombre reviennent (le pinceau se partage)
        guidePaint.setStrokeWidth(shadowWidth);
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
    }

    /** Le tableau contient-il la valeur. */
    private static boolean contains(int[] table, int value) {
        for (int item : table) {
            if (item == value) {
                return true;
            }
        }
        return false;
    }


    /**
     * Surligne un bout de paire s'il est visible : un cadre fin autour
     * du signe (la bande verticale de la ligne).
     */
    /**
     * Le cadre d'une borne de la paire du curseur — retourne sa
     * VISIBILITÉ (dans la fenêtre, pas cachée par un pli) : le fil de
     * la paire ne se tire qu'entre deux bornes qui se voient.
     */
    private boolean highlightPairEnd(Canvas canvas, int first, int last,
            int line, int column) {
        if (line < first || line > last || isHidden(line)) {
            return false;
        }
        float baseline = lineBaseline(line);
        float x = getPaddingLeft() + column * charWidth;
        canvas.drawRect(x - dp(1), baseline + fontMetrics.top + dp(2),
                x + charWidth + dp(1), baseline + fontMetrics.bottom - dp(2),
                bracketPaint);
        return true;
    }

    // --------------------------------------------------- plis (régions repliables)

    /**
     * Le doigt sur la colonne des marqueurs de la gouttière : LE
     * MARQUEUR SEUL ouvre sa carte (la leçon de la référence : son
     * icône d'erreur gouttière s'y clique — la LIGNE sans marqueur
     * ne prend rien, le caret ne bouge pas au tap dans la gouttière
     * vide) — le rond d'erreur ouvre la carte de diagnostic,
     * l'ampoule de la ligne du curseur ouvre ses actions rapides.
     *
     * @param line la ligne touchée
     * @return vrai quand un marqueur a pris le geste
     */
    private boolean handleGutterMarkerTap(int line) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return false;
        }
        if (lineHasDiagnostics(line)) {
            return openDiagnosticsAtLine(line);
        }
        if (line == caretLine() && !quickActions.isEmpty()) {
            return openQuickActionsAtLine(line);
        }
        if (lineCarriesTest(line) && testLineListener != null) {
            // LA FLÈCHE D'EXÉCUTION du test : l'hôte y lance le sien
            // (la ligne touchée lui voyage — Pigma n'exécute rien)
            testLineListener.onTestLineTapped(line);
            return true;
        }
        return false;
    }

    /**
     * La ligne porte-t-elle une annotation @Preview (la fonction
     * d'aperçu Compose — la référence y pose l'icône de son
     * gestionnaire) : l'annotation se lit dans la fenêtre de la
     * ligne, les lignes au-dessus à un blanc près (l'annotation
     * surplombe sa fonction).
     *
     * @param line l'indice de la ligne
     * @return vrai quand une annotation @Preview y vit
     */
    private boolean lineCarriesPreview(int line) {
        int look = Math.max(0, Math.min(line, buffer.getLineCount() - 1));
        for (int up = 0; up <= 2 && look - up >= 0; up++) {
            int at = look - up;
            String text = buffer.getText(buffer.getLineStart(at),
                    buffer.getLineEnd(at)).toString().strip();
            if (text.isEmpty()) {
                continue;
            }
            if (text.contains("@Preview")) {
                return true;
            }
            // une autre annotation ou la signature se lit : la
            // fenêtre de recherche s'arrête à la première ligne de
            // code non vide
            if (!text.startsWith("@") && !text.startsWith("fun")) {
                break;
            }
        }
        return false;
    }

    /**
     * La ligne porte-t-elle une annotation de TEST (la flèche
     * d'exécution s'y pose, à la ligne de l'annotation même — la
     * référence y pose la sienne au test) : les annotations de test
     * connues s'y lisent (le test, le test paramétré, le test répété,
     * la fabrique de tests).
     *
     * @param line l'indice de la ligne
     * @return vrai quand une annotation de test y vit
     */
    private boolean lineCarriesTest(int line) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return false;
        }
        String text = buffer.getText(buffer.getLineStart(line),
                buffer.getLineEnd(line)).toString().strip();
        if (!text.startsWith("@")) {
            return false;
        }
        return text.contains("@Test") || text.contains("@ParameterizedTest")
                || text.contains("@RepeatedTest")
                || text.contains("@TestFactory");
    }

    /**
     * Pose ou retire le point d'arrêt d'une ligne (le tap de la
     * gouttière l'appelle — un point posé s'y retire, une ligne
     * libre en pose un). Le geste premier de la gouttière demeure
     * les marqueurs d'erreur ; le point d'arrêt se pose au tap
     * simple d'une ligne sans marqueur.
     *
     * @param line la ligne
     * @return vrai quand la gouttière a pris le geste
     */
    public boolean toggleBreakpoint(int line) {
        if (line < 0 || line >= buffer.getLineCount()) {
            return false;
        }
        if (breakpoints.contains(line)) {
            breakpoints.remove(line);
        } else {
            breakpoints.add(line);
        }
        invalidate();
        return true;
    }

    /**
     * Les lignes en point d'arrêt (l'hôte y branche son débogueur,
     * le harnais y vérifie la pose).
     *
     * @return les lignes triées, jamais null
     */
    public java.util.SortedSet<Integer> breakpoints() {
        return java.util.Collections.unmodifiableSortedSet(breakpoints);
    }

    /**
     * Le doigt sur le SOULIGNÉ ROUGE d'un diagnostic (le signe
     * mésapparié, à une colonne près) : la carte de diagnostic de la
     * ligne s'y ouvre — le curseur ne bouge pas.
     *
     * @param offset le tap le plus proche du doigt
     * @return vrai quand un souligné a pris le geste
     */
    private boolean openDiagnosticAtTap(int offset) {
        int line = buffer.lineOfOffset(Math.min(offset, buffer.length()));
        int column = Math.min(offset, buffer.length()) - buffer.getLineStart(line);
        // LES DIAGNOSTICS DU SERVEUR D'ABORD (leur plage exacte — la
        // leçon de la référence : findHighlightByOffset à l'OFFSET du
        // doigt, jamais la ligne entière) : le serveur dit sa plage
        if (diagnosticProvider != null
                && diagnosticProvider.diagnosticCovers(line, column)
                && openDiagnosticsAtLine(line)) {
            return true;
        }
        if (diagnostics == null || analysisRevision != buffer.getRevision()) {
            return false;
        }
        for (DiagnosticsDocument.Diagnostic local
                : diagnostics.betweenLines(line, line)) {
            int startCol = local.start() - buffer.getLineStart(line);
            int endCol = local.end() - buffer.getLineStart(line);
            if (column >= startCol - 1 && column <= endCol + 1) {
                return openDiagnosticsAtLine(line);
            }
        }
        return false;
    }

    /**
     * Bascule le pli d'une ligne d'en-tête : replié s'ouvre, ouvert
     * se replie (le curseur dans la région repliée remonte à la fin
     * de l'en-tête).
     */
    public void toggleFoldAt(int line) {
        foldBounds.toggleFoldAt(line);
    }

    /**
     * Lignes cachées par les plis courants (le panneau de diagnostic le
     * lit, le harnais le vérifie).
     *
     * @return le nombre de lignes invisibles
     */
    public int hiddenLineCount() {
        return folds.hiddenLineCount();
    }

    /**
     * Plis actuellement repliés (le panneau le lit).
     *
     * @return le nombre d'en-têtes repliés
     */
    public int foldedCount() {
        return folds.count();
    }

    /**
     * Décale les en-têtes de plis suivant l'édition, puis reconstruit
     * le plan des cachées — un pli dont l'en-tête n'ouvre plus rien se
     * dissout à la reconstruction.
     */
    private void shiftFolds(int start) {
        foldBounds.shiftFolds(start);
    }

    /**
     * Le curseur ne vit jamais dans une ligne cachée : le pli le plus
     * interne qui le cache s'ouvre (l'édition y arrive).
     */
    private void revealCaret() {
        foldBounds.revealCaret();
    }

    /**
     * Reconstruit les lignes cachées et le mapping visible des plis
     * courants (une passe en O(lignes), aux changements de plis et aux
     * éditions — jamais par trame).
     */
    private void rebuildFoldLayout() {
        foldBounds.rebuildFoldLayout();
        // LA GÉOMÉTRIE MEURT AU PLI : les lignes
        // cachées changent les rangées visibles — les bornes
        // mémoïsées et le préfixe y meurent, la prochaine lecture
        // les rebâtit UNE fois
        layout.invalidateGeometry();
    }

    /**
     * Les bornes des plis composées : l'ouvrant du LEXER d'abord (le
     * pli local prime), la région du SERVEUR complète (le protocole
     * foldingRange par-dessus).
     */

    /**
     * Le pont du clavier vers l'éditeur : le contrat du paquet input
     * vit dans le pont (internal.input.InputBridge) — la vue y
     * demeure la seule à parler à l'hôte des touches.
     */
    private EditorContract createInputContract() {
        return new InputBridge(new InputHost());
    }


    /**
     * Sauvegarde l'état du document OUVERT (le texte et son langage,
     * le curseur, le défilement, les plis, l'annulation, l'hôte) —
     * l'hôte à onglets le garde par onglet et le rend au retour.
     */
    public DocumentState saveState() {
        return documentSession.saveState();
    }

    /**
     * Rouvre le document d'un état sauvegardé (le retour d'onglet) :
     * le curseur, la sélection, le défilement, les plis et
     * l'annulation reviennent ; l'identité de l'hôte revient avec.
     */
    public void restoreState(DocumentState state) {
        documentSession.restoreState(state);
    }


    /**
     * Le curseur va au décalage (la sélection se range, la fenêtre
     * le suit).
     */
    public void caretTo(int offset) {
        caretViewport.caretTo(offset);
    }

    /** Le commentaire de ligne se pose ou se retire sur l'étendue. */
    public void toggleLineComment() {
        editCommands.toggleLineComment();
    }

    /** Copie la sélection au presse-papiers du système. */
    public void copySelection() {
        editCommands.copySelection();
    }

    /** Colle le presse-papiers sur la sélection (au curseur sinon). */
    public void pasteFromClipboard() {
        editCommands.pasteFromClipboard();
    }

    /** Copie tout le document au presse-papiers du système. */
    public void copyAllText() {
        editCommands.copyAllText();
    }

    /** Insère le candidat de complétion (le préfixe tapé se remplace). */
    public void insertCompletion(String candidate) {
        editCommands.insertCompletion(candidate);
        consumeCompletionCard();
    }

    /** Insère le candidat sur sa plage (le remplacement du protocole prime). */
    public void insertCompletion(String candidate, int start, int end) {
        editCommands.insertCompletion(candidate, start, end);
        consumeCompletionCard();
    }

    /**
     * L'ACCEPTATION CONSOMME LA CARTE (la migration événementielle — P0-4) : la trame
     * d'avant la re-fusionnait au préfixe d'après (vide — elle y
     * mourait) ; sans trame, l'acceptation la ferme ELLE-MÊME (une
     * carte morte qui flotte mange les gestes — le retour du harnais
     * : le tap de la gouttière ne passait plus). L'ARMEMENT reste —
     * la carte de SIGNATURE le partage (T1 : une vraie saisie y ouvre
     * aussi, la frappe d'avant vaut encore).
     */
    public void consumeCompletionCard() {
        completionCard.set(List.of(), "");
        suggestionWordStart = -1;
    }

    /**
     * LA NAVIGATION DE LA CARTE EST UN ÉVÉNEMENT (la migration événementielle) : le
     * candidat CHOISI y bouge — sa documentation se demande à SA
     * survenue (le résolveur du protocole), sans attendre la fusion
     * d'une trame.
     */
    public void cardChosenDocumentation() {
        askChosenDocumentation();
    }

    /** Pose un texte au curseur (la sélection vivante se remplace). */
    public void insertAtCaret(String text) {
        editCommands.insertAtCaret(text);
    }

    /** Inscrit un extrait au caret (le champ s'y pose sélectionné). */
    public void insertSnippet(String body, int fieldAt, int fieldEnd) {
        editCommands.insertSnippet(body, fieldAt, fieldEnd);
    }

    /**
     * Applique l'édition (une unité d'annulation, l'historique local,
     * le curseur à la fin du texte posé).
     */
    public void applyEdit(int start, int end, CharSequence text) {
        editCommands.applyEdit(start, end, text);
    }

    /** Supprime autour du curseur (la sélection d'abord). */
    public void deleteAround(int leftLength, int rightLength) {
        editCommands.deleteAround(leftLength, rightLength);
    }

    /** L'hôte des commandes d'édition (la vue y dit son état). */
    private final class EditHost implements EditCommands.Host {

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public UndoStack undoStack() {
            return undoStack;
        }

        @Override
        public LocalHistory localHistory() {
            return localHistory;
        }

        @Override
        public int selectionStart() {
            return EditorView.this.selectionStart();
        }

        @Override
        public int selectionEnd() {
            return EditorView.this.selectionEnd();
        }

        @Override
        public CharSequence selectedText() {
            return EditorView.this.selectedText();
        }

        @Override
        public boolean hasSelection() {
            return EditorView.this.hasSelection();
        }

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public int suggestionWordStart() {
            return suggestionWordStart;
        }

        @Override
        public LanguageSyntax language() {
            return language;
        }

        @Override
        public String pendingEditLabel() {
            return pendingEditLabel;
        }

        @Override
        public void setPendingEditLabel(String label) {
            pendingEditLabel = label;
        }

        @Override
        public CharSequence clipboardText() {
            return EditorView.this.clipboardText();
        }

        @Override
        public void placeClipboard(String label, CharSequence text) {
            EditorView.this.placeClipboard(label, text);
        }

        @Override
        public void forgetClipboardProbeFrame() {
            clipboardProbeFrame = -1;
        }

        @Override
        public boolean applyTextEdits(List<jo.pigma.lsp.LspTextEdit> edits) {
            return EditorView.this.applyTextEdits(edits);
        }

        @Override
        public void setSelection(int start, int end) {
            EditorView.this.setSelection(start, end);
        }

        @Override
        public void setCaret(int offset) {
            selection.setCaret(offset);
        }

        @Override
        public void setAnchor(int offset) {
            selection.setAnchor(offset);
        }

        @Override
        public int anchor() {
            return selection.anchor();
        }

        @Override
        public void clearComposing() {
            EditorView.this.clearComposing();
        }

        @Override
        public void invalidate() {
            EditorView.this.invalidate();
        }
    }

    /** L'hôte du contrôleur des suggestions (la vue y dit son état). */
    private final class SuggestionsHost
            implements SuggestionController.Host {

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public CompletionCard completionCard() {
            return completionCard;
        }

        @Override
        public LanguageSyntax language() {
            return language;
        }

        @Override
        public SymbolIndex symbolIndex() {
            return symbolIndex;
        }

        @Override
        public SuggestionProvider suggestionProvider() {
            return suggestionProvider;
        }

        @Override
        public CompletionDocResolver completionDocResolver() {
            return completionDocResolver;
        }

        @Override
        public void post(Runnable action) {
            EditorView.this.post(action);
        }

        @Override
        public void invalidate() {
            EditorView.this.invalidate();
        }
    }

    /** L'hôte du pont du clavier (la vue y dit son état). */
    private final class InputHost implements InputBridge.Host {

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public int composingStart() {
            return composingStart;
        }

        @Override
        public int composingEnd() {
            return composingEnd;
        }

        @Override
        public void setComposingStart(int start) {
            composingStart = start;
            // la région candidates se dit au clavier —
            // la pose de l'ancre et celle de la fin ne paient qu'un
            // rapport (le message se déduit)
            scheduleImeReport();
        }

        @Override
        public void setComposingEnd(int end) {
            composingEnd = end;
            scheduleImeReport();
        }

        @Override
        public boolean reportCursorAnchor(int mode) {
            return EditorView.this.reportCursorAnchor(mode);
        }

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public KeyboardCard openCard() {
            return EditorView.this.openCard();
        }

        @Override
        public CompletionCard completionCard() {
            return completionCard;
        }

        @Override
        public void askChosenDocumentation() {
            EditorView.this.askChosenDocumentation();
        }

        @Override
        public boolean acceptGhostText() {
            return EditorView.this.acceptGhostText();
        }

        @Override
        public boolean hasSelection() {
            return EditorView.this.hasSelection();
        }

        @Override
        public int selectionStart() {
            return EditorView.this.selectionStart();
        }

        @Override
        public int selectionEnd() {
            return EditorView.this.selectionEnd();
        }

        @Override
        public CharSequence selectedText() {
            return EditorView.this.selectedText();
        }

        @Override
        public void applyEdit(int start, int end, CharSequence text) {
            editCommands.applyEdit(start, end, text);
        }

        @Override
        public void beginBatch() {
            // LE BATCH D'ANNULATION : la composition
            // d'un clavier logiciel y vaut UNE unité — begin/
            // endBatchEdit du protocole IME y passent
            undoStack.beginBatchEdit();
        }

        @Override
        public void endBatch() {
            undoStack.endBatchEdit();
        }

        @Override
        public void clearComposing() {
            EditorView.this.clearComposing();
        }

        @Override
        public void deleteAround(int left, int right) {
            editCommands.deleteAround(left, right);
        }

        @Override
        public void moveCaret(int delta) {
            caretViewport.moveCaret(delta);
        }

        @Override
        public void moveCaretVertically(int delta) {
            caretViewport.moveCaretVertically(delta);
        }

        @Override
        public void setSelection(int start, int end) {
            EditorView.this.setSelection(start, end);
        }

        @Override
        public void armTypingOrigin() {
            completionOrigin = COMPLETION_ORIGIN_TYPED;
        }

        @Override
        public void armSuggestions() {
            suggestionsArmed = true;
            // LA MIGRATION ÉVÉNEMENTIELLE (P0-4) : l'armement de la saisie est UN
            // ÉVÉNEMENT — la carte s'y re-filtre à SA survenue (la
            // mutation a PRÉCÉDÉ l'armement : ses événements ont
            // re-filtré DÉSARMÉS, la re-naissance armée se fait ici)
            updateSuggestions();
        }
    }

    /** L'hôte de la vie du document (la vue y dit son état). */
    private final class SessionHost implements DocumentSession.Host {

        @Override
        public LanguageSyntax language() {
            return language;
        }

        @Override
        public String text() {
            return buffer.toString();
        }

        @Override
        public int length() {
            return buffer.length();
        }

        @Override
        public int lineCount() {
            return buffer.getLineCount();
        }

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public int anchor() {
            return selection.anchor();
        }

        @Override
        public float scrollX() {
            return scrollX;
        }

        @Override
        public float scrollY() {
            return scrollY;
        }

        @Override
        public Object hostDocument() {
            return hostDocument;
        }

        @Override
        public java.util.SortedSet<Integer> foldedHeaders() {
            return folds.foldedHeaders();
        }

        @Override
        public UndoStack.History exportHistory() {
            return undoStack.exportHistory();
        }

        @Override
        public void loadDocument(LanguageSyntax lang, String text) {
            setLanguage(lang, text);
        }

        @Override
        public void setHostDocument(Object identity) {
            EditorView.this.setHostDocument(identity);
        }

        @Override
        public void importHistory(UndoStack.History history) {
            undoStack.importHistory(history);
        }

        @Override
        public void foldLine(int header) {
            folds.fold(header);
        }

        @Override
        public void rebuildFoldLayout() {
            EditorView.this.rebuildFoldLayout();
        }

        @Override
        public void setSelection(int start, int end) {
            EditorView.this.setSelection(start, end);
        }

        @Override
        public void clearSelectionAnchor() {
            selection.setAnchor(-1);
        }

        @Override
        public void setCaret(int offset) {
            selection.setCaret(offset);
        }

        @Override
        public void setScroll(float x, float y) {
            scrollX = x;
            scrollY = y;
        }

        @Override
        public void clampCaret() {
            caretViewport.clampCaret();
        }

        @Override
        public void closeCompletionCard() {
            completionCard.set(List.of(), "");
        }

        @Override
        public void forgetSuggestionWord() {
            suggestionWordStart = -1;
        }

        @Override
        public void invalidate() {
            EditorView.this.invalidate();
        }

        @Override
        public void forgetPendingDocumentation() {
            suggestionController.forgetPendingDocumentation();
        }
    }

    /** L'hôte du contrôleur des plis (la vue y dit son état). */
    private final class FoldsHost implements FoldingController.Host {

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public FoldModel folds() {
            return folds;
        }

        @Override
        public StructureDocument structure() {
            return structure;
        }

        @Override
        public List<LspFoldingRange> serverFolds() {
            return serverFolds;
        }

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public int trackedLineCount() {
            return trackedLineCount;
        }

        @Override
        public void setTrackedLineCount(int count) {
            trackedLineCount = count;
        }

        @Override
        public void setCaret(int offset) {
            selection.setCaret(offset);
        }

        @Override
        public void ensureCaretVisible() {
            caretViewport.ensureCaretVisible();
        }

        @Override
        public void rebuildFoldLayout() {
            EditorView.this.rebuildFoldLayout();
        }

        @Override
        public void invalidate() {
            EditorView.this.invalidate();
        }
    }

    /** L'hôte du curseur et de la fenêtre (la vue y dit son état). */
    private final class ViewportHost implements CaretAndViewport.Host {

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public void setCaret(int offset) {
            selection.setCaret(offset);
        }

        @Override
        public void clearSelectionAnchor() {
            selection.setAnchor(-1);
        }

        @Override
        public void revealCaret() {
            EditorView.this.revealCaret();
        }

        @Override
        public void moveCaretVertically(int lines) {
            caretViewport.moveCaretVertically(lines);
        }

        @Override
        public void ensureCaretVisible() {
            caretViewport.ensureCaretVisible();
        }

        @Override
        public void invalidate() {
            EditorView.this.invalidate();
        }

        @Override
        public void syncLayoutMetrics() {
            EditorView.this.syncLayoutMetrics();
        }

        @Override
        public float revealLine(int line, float topInset) {
            float inset = stickyLinesShown ? topInset : 0.0f;
            return layout.revealLine(line, scrollY, inset);
        }

        @Override
        public void setScrollY(float value) {
            scrollY = value;
        }

        @Override
        public float stickyBandBottom() {
            return EditorView.this.stickyBandBottom();
        }

        @Override
        public float scrollX() {
            return scrollX;
        }

        @Override
        public float scrollY() {
            return scrollY;
        }

        @Override
        public float lineHeight() {
            return lineHeight;
        }

        @Override
        public float charWidth() {
            return charWidth;
        }

        @Override
        public float paddingTop() {
            return getPaddingTop();
        }

        @Override
        public float paddingLeft() {
            return getPaddingLeft();
        }

        @Override
        public int lineOfVisibleIndex(int index) {
            return EditorView.this.lineOfVisibleIndex(index);
        }
    }

    /** L'hôte du peintre de la gouttière (la vue y dit son état). */
    private final class GutterHost implements GutterPainter.Host {

        @Override
        public Gutter gutter() {
            return gutter;
        }

        @Override
        public GutterColumns columns() {
            return columns;
        }

        @Override
        public FoldBounds foldBounds() {
            return foldBounds;
        }

        @Override
        public FoldModel folds() {
            return folds;
        }

        @Override
        public List<LineChange> changeStretches() {
            return changeStretches;
        }

        @Override
        public int gutterGlyph(int line, int caretLine) {
            return EditorView.this.gutterGlyph(line, caretLine);
        }

        @Override
        public int caretLine() {
            return EditorView.this.caretLine();
        }

        @Override
        public int lineCount() {
            return buffer.getLineCount();
        }

        @Override
        public boolean isHidden(int line) {
            return EditorView.this.isHidden(line);
        }

        @Override
        public int visibleIndexOf(int line) {
            return EditorView.this.visibleIndexOf(line);
        }

        @Override
        public boolean lineNumbersEnabled() {
            return lineNumbersEnabled;
        }

        @Override
        public float lineBaseline(int line) {
            return EditorView.this.lineBaseline(line);
        }

        @Override
        public float lineHeight() {
            return lineHeight;
        }

        @Override
        public float fontTop() {
            return fontMetrics.top;
        }

        @Override
        public float fontBottom() {
            return fontMetrics.bottom;
        }

        @Override
        public float viewHeight() {
            return getHeight();
        }

        @Override
        public float scrollY() {
            return scrollY;
        }

        @Override
        public float paddingTop() {
            return getPaddingTop();
        }

        @Override
        public float paddingLeft() {
            return getPaddingLeft();
        }

        @Override
        public float dp(int value) {
            return EditorView.this.dp(value);
        }
    }

    /** L'hôte du peintre des surcouches (la vue y dit son état). */
    private final class OverlayHost implements OverlayPainter.Host {

        @Override
        public int caret() {
            return selection.caret();
        }

        @Override
        public int length() {
            return buffer.length();
        }

        @Override
        public int selectionStart() {
            return EditorView.this.selectionStart();
        }

        @Override
        public int selectionEnd() {
            return EditorView.this.selectionEnd();
        }

        @Override
        public boolean hasSelection() {
            return EditorView.this.hasSelection();
        }

        @Override
        public boolean isTextDragging() {
            return touch.isTextDragging();
        }

        @Override
        public int dropOffset() {
            return touch.dropOffset();
        }

        @Override
        public int lineOfOffset(int offset) {
            return buffer.lineOfOffset(offset);
        }

        @Override
        public int lineStart(int line) {
            return buffer.getLineStart(line);
        }

        @Override
        public boolean isHidden(int line) {
            return EditorView.this.isHidden(line);
        }

        @Override
        public int firstVisibleLine() {
            return EditorView.this.firstVisibleLine();
        }

        @Override
        public int lastVisibleLine() {
            return EditorView.this.lastVisibleLine();
        }

        @Override
        public int visibleIndexOf(int line) {
            return EditorView.this.visibleIndexOf(line);
        }

        @Override
        public float[] handleCenter(int offset) {
            return EditorView.this.handleCenter(offset);
        }

        @Override
        public Paint squigglePaint() {
            return squigglePaint;
        }

        @Override
        public float squiggleBottom(float baseline) {
            // la facture de la référence : l'onde vit à dp(2) SOUS le
            // BAS DE LA LIGNE — baseline + fontMetrics.bottom est le bas
            // de la police, lineHeight - 2 est le bas de la ligne
            float lineBottom = baseline + fontMetrics.bottom;
            float rowBottom = baseline - fontMetrics.top + lineHeight;
            return Math.min(lineBottom + hostDp(2), rowBottom - hostDp(2));
        }

        /** Le dp local à la vue (le hôte interne n'a pas dp()). */
        private float hostDp(int value) {
            return EditorView.this.dp(value);
        }

        @Override
        public Paint handlePaint() {
            return handlePaint;
        }

        @Override
        public Paint handleCorePaint() {
            return handleCorePaint;
        }

        @Override
        public float caretWidth() {
            return caretWidth;
        }

        @Override
        public boolean caretLit() {
            return EditorView.this.caretLit();
        }

        @Override
        public float fontBottom() {
            return fontMetrics.bottom;
        }

        @Override
        public float charWidth() {
            return charWidth;
        }

        @Override
        public float lineHeight() {
            return lineHeight;
        }

        @Override
        public float fontTop() {
            return fontMetrics.top;
        }

        @Override
        public float scrollX() {
            return scrollX;
        }

        @Override
        public float scrollY() {
            return scrollY;
        }

        @Override
        public float paddingTop() {
            return getPaddingTop();
        }

        @Override
        public float paddingLeft() {
            return getPaddingLeft();
        }

        @Override
        public float dp(int value) {
            return EditorView.this.dp(value);
        }

        @Override
        public float viewportWidth() {
            return getWidth();
        }
    }

    /** L'hôte du contrôleur des diagnostics (la vue y dit son état). */
    private final class DiagnosticsHost
            implements DiagnosticController.Host {

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public DiagnosticsDocument diagnostics() {
            return EditorView.this.diagnostics;
        }

        @Override
        public int analysisRevision() {
            return analysisRevision;
        }

        @Override
        public DiagnosticProvider diagnosticProvider() {
            return diagnosticProvider;
        }

        @Override
        public QuickActionProvider serverQuickActionProvider() {
            return serverQuickActionProvider;
        }

        @Override
        public AssistantProvider assistantProvider() {
            return assistantProvider;
        }

        @Override
        public List<jo.pigma.lsp.LspDiagnostic> serverDiagnostics() {
            return serverDiagnostics;
        }

        @Override
        public PopupStrings popupStrings() {
            return popupStrings;
        }

        @Override
        public void applyEdit(int start, int end, String text) {
            EditorView.this.applyEdit(start, end, text);
        }

        @Override
        public void releaseAnalysisThrottle() {
            EditorView.this.releaseAnalysisThrottle();
        }

        @Override
        public void caretTo(int offset) {
            EditorView.this.caretTo(offset);
        }
    }

    /** La ligne est-elle cachée par un pli. */
    private boolean isHidden(int line) {
        return folds.isHidden(line);
    }

    /** L'indice visible d'une ligne (les plis compactent la hauteur). */
    private int visibleIndexOf(int line) {
        return layout.visibleIndexOf(line);
    }

    /**
     * Les mesures courantes de la vue nourrissent le modèle de
     * géométrie (le bord haut, l'interligne, la colonne, la hauteur
     * visible) — au zoom comme à la taille.
     */
    private void syncLayoutMetrics() {
        layout.metrics(new LayoutModel.Metrics(getPaddingTop(),
                lineHeight, charWidth,
                getHeight() - getPaddingTop() - getPaddingBottom()));
    }

    /** Nombre de lignes visibles (le document moins les cachées, plus les rangées du wrap). */
    private int visibleLineCount() {
        return layout.visibleRowCount();
    }

    /**
     * La ligne visible d'indice donné : la dernière ligne dont
     * l'indice visible la précède ou l'égale (les cachées partagent
     * l'indice de la visible qui les suit).
     */
    private int lineOfVisibleIndex(int index) {
        return layout.lineOfVisibleIndex(index);
    }

    /** Ligne de base d'une ligne VISIBLE (le mapping des plis s'applique). */
    private float lineBaseline(int line) {
        int visible = folds.visibleIndexOf(line);
        return getPaddingTop() - fontMetrics.top + visible * lineHeight - scrollY;
    }

    /**
     * Dessine la pastille du diagnostic : l'AMPOULE au trait — LA MÊME
     * que l'étage des correctifs de la carte (le retour du terrain :
     * le petit icône du trait diagnostiqué doit ouvrir la même lecture
     * que la carte — le corps en cercle, le culot en barres, l'encre à
     * l'accent) — vivant AU-DESSUS DU MOT diagnostiqué (la leçon de la
     * référence : son ampoule flotte au-dessus du curseur ; la
     * gouttière porte déjà LE marqueur du diagnostic — la pastille
     * n'y parle plus de la ligne, elle parle du mot). Elle NAÎT par
     * le POP de la référence : l'échelle part de la MOITIÉ, ancrée
     * au pied de la pastille (elle monte depuis la ligne vers le
     * mot), l'opacité suit — le ressort amorti y joue sa signature.
     * Elle meurt à son échéance, le dessin ne la rend plus.
     */
    private void drawDiagnosticBadge(Canvas canvas) {
        if (diagnosticBadgeLine < 0
                || System.nanoTime() > diagnosticBadgeUntilNanos
                || isHidden(diagnosticBadgeLine)) {
            return;
        }
        float cx = diagnosticBadgeCenterX();
        float cy = diagnosticBadgeCenterY();
        float side = dp(18);
        // le pop de naissance (la référence : l'échelle part de la
        // moitié, ancrée AU PIED de la pastille — l'ampoule monte
        // depuis la ligne vers le mot), le fondu au-dessus
        float scale = badgePop.scale();
        float alpha = badgePop.alpha();
        int save = canvas.save();
        if (scale != 1.0f) {
            float pivotY = cy + side / 2.0f;
            canvas.translate(cx, pivotY);
            canvas.scale(scale, scale);
            canvas.translate(-cx, -pivotY);
        }
        canvas.saveLayerAlpha(cx - side, cy - side, cx + side, cy + side,
                Math.max(0, Math.min(255, (int) (alpha * 255.0f))));
        BulbIcon.draw(canvas, badgeBulbPaint, cx, cy, side);
        canvas.restore();
        canvas.restore();
        if (badgePop.isRunning()) {
            invalidate();
        }
    }

    /**
     * L'abscisse du CENTRE de l'ampoule vivante : le MOT la porte —
     * le premier caractère de la plage diagnostiquée (la leçon de la
     * référence : son ampoule se pose au-dessus du curseur) — BORNÉE
     * au texte (le mur gauche de la gouttière, le mur droit de la
     * vue : la pastille ne retourne jamais dans la gouttière, les
     * marqueurs y vivent leur vie).
     *
     * @return l'abscisse en pixels, {@link Float#MAX_VALUE} si aucune
     *         pastille ne vit
     */
    public float diagnosticBadgeCenterX() {
        if (diagnosticBadgeLine < 0) {
            return Float.MAX_VALUE;
        }
        float side = dp(18);
        float x = getPaddingLeft()
                + diagnosticBadgeColumn * charWidth
                + charWidth / 2.0f;
        return clampToRange(x, getPaddingLeft() + side / 2.0f,
                Math.max(getPaddingLeft() + side / 2.0f,
                        getWidth() - side / 2.0f));
    }

    /**
     * La TRANCHE du plan d'une ligne entre deux colonnes (le rendu du
     * soft wrap : la rangée y dessine SES colonnes du plan cuit, le
     * décalage d'indent y pose la suite au premier caractère non
     * blanc de la ligne) — le peintre y rend la tranche, la vue
     * tranche les bornes.
     */
    private void drawTokenRange(Canvas canvas, int line, int start,
            int fromCol, int toCol, float baseline, int indentCols) {
        long engineBegin = System.nanoTime();
        SyntaxDocument.LineTokens entry = syntax.lineTokens(line);
        lastFrameEngineNanos += System.nanoTime() - engineBegin;
        int lineEnd = buffer.getLineEnd(line);
        LinePlan plan = renderCache.frame(line, entry, fusionLabel(line),
                () -> buffer.getText(start, lineEnd), this::bakeLine);
        painter.drawTokenRange(canvas, plan, fromCol, toCol,
                getPaddingLeft() + indentCols * charWidth, baseline);
    }

    /**
     * La ligne coupée du soft wrap : chaque RANGÉE rend sa tranche à
     * SA ligne visuelle (la baseline avance d'un interligne par
     * rangée), la suite s'indente au premier caractère non blanc de la
     * ligne (la leçon de la référence — la continuité visuelle du
     * bloc s'y lit). Le plan cuit de la ligne entière sert de source :
     * chaque rangée y dessine SES colonnes.
     */
    private void drawWrappedLine(Canvas canvas, int line, int start, int end,
            float baseline, int rows) {
        int wrapCols = wrapModel.rowStartColumn(line, 1) > 0
                ? wrapModel.rowStartColumn(line, 1) : 40;
        // l'indent de suite : le premier non-blanc de la ligne
        int indent = 0;
        while (start + indent < end && buffer.charAt(start + indent) == ' ') {
            indent++;
        }
        int columns = (int) ((getWidth() - getPaddingLeft() - getPaddingRight())
                / charWidth);
        int step = Math.max(8, columns - indent);
        for (int row = 0; row < rows; row++) {
            int fromCol = row == 0 ? 0 : wrapCols + (row - 1) * step;
            // la première rangée se borne à la coupe du pli aussi (un
            // en-tête replié coupé avant sa largeur de rangée n'en
            // montre pas plus : le placeholder y remplace la suite)
            int toCol = row == 0 ? Math.min(wrapCols, end - start)
                    : Math.min(end - start, wrapCols + row * step);
            if (fromCol >= end - start) {
                break;
            }
            float rowBaseline = baseline + row * lineHeight;
            // la suite s'indente : ses colonnes se décalent de
            // l'indent (la première rangée demeure au bord)
            drawTokenRange(canvas, line, start, fromCol, toCol, rowBaseline,
                    row == 0 ? 0 : indent);
        }
    }

    /**
     * La borne gauche du placeholder d'une ligne d'en-tête repliée —
     * le tap au-delà rouvre le bloc : à l'OUVRANT de l'en-tête quand
     * il en porte un (le placeholder y naît), à la FIN du texte
     * visible sinon (l'en-tête sans ouvrant s'affiche entier).
     *
     * @param line l'indice de la ligne d'en-tête
     * @return l'abscisse où le placeholder commence
     */
    private float foldPlaceholderLeft(int line) {
        String head = buffer.getText(buffer.getLineStart(line),
                buffer.getLineEnd(line));
        // LA BORNE TACTILE SUIT LE PLACEHOLDER (coordonnées de la vue —
        // le doigt n'y vit pas dans le canevas translaté) : sur
        // l'OUVRANT quand l'en-tête en porte un, à la FIN du texte
        // visible sinon (l'en-tête sans ouvrant s'affiche entier — le
        // tap au-delà de SA fin rouvre, jamais la colonne −1 de
        // l'ouvrant manquant qui mangeait toute la ligne)
        int column = lastOpenerColumn(head);
        if (column < 0) {
            column = head.length();
        }
        return getPaddingLeft() + column * charWidth - scrollX;
    }

    /**
     * Le placeholder du pli replié : la nature du pli se lit à son
     * ouvrant — « {…} » pour un bloc, « (…) » pour un groupe, « […] »
     * pour un tableau, « … » seul quand l'en-tête n'ouvre rien (les
     * imports). L'ouvrant déjà présent dans l'en-tête ne se répète
     * pas : le placeholder naît SUR lui (le bug d'usage B5 : le
     * dessin d'avant posait « {...} » après un en-tête finissant par
     * « { » — l'écran montrait « method {{...} ») ; l'en-tête sans
     * ouvrant s'affiche entier et le placeholder suit SA FIN (jamais
     * la colonne −1 — il vivait dans la gouttière avant le retour de
     * terrain).
     *
     * @param canvas   le canevas de la vue
     * @param line     l'indice de la ligne d'en-tête
     * @param baseline la ligne de base du texte
     */
    private void drawFoldPlaceholder(Canvas canvas, int line, float baseline) {
        String head = buffer.getText(buffer.getLineStart(line),
                buffer.getLineEnd(line));
        String placeholder = foldPlaceholderText(line, head);
        // LA COLONNE DU PLACEHOLDER : l'OUVRANT quand l'en-tête en
        // porte un (il naît SUR lui — B5), la FIN du texte visible
        // sinon (l'en-tête sans ouvrant s'affiche entier : « import x; … »)
        // — jamais la colonne −1 qui le posait dans LA GOUTTIÈRE
        int column = lastOpenerColumn(head);
        if (column < 0) {
            column = head.length();
        }
        // AUCUN scrollX ici : le dessin vit dans le canevas translaté
        // du corps (la translation y porte déjà le défilement — la
        // soustraction d'avant le comptait DEUX fois, le placeholder
        // dérivait à gauche dès que la vue défilait)
        float x = getPaddingLeft() + column * charWidth;
        painter.drawFoldPlaceholder(canvas, placeholder, x, baseline);
    }

    /**
     * Le texte du placeholder : « ouvrant…fermant » quand l'en-tête
     * ouvre et que la ligne de fin ferme (le fermant d'origine y
     * survit avec son éventuel suffixe), « … » sinon. Le commentaire
     * de bloc replié garde sa forme « /&#42;…&#42;/ ».
     */
    private String foldPlaceholderText(int line, String head) {
        String trimmed = head.stripLeading();
        if (trimmed.startsWith("/*")) {
            return "/*...*/";
        }
        if (trimmed.startsWith("//")) {
            return "//...";
        }
        int openerColumn = lastOpenerColumn(head);
        if (openerColumn < 0) {
            return "...";
        }
        char opener = head.charAt(openerColumn);
        char closer = closerOf(opener);
        if (closer == 0) {
            return "...";
        }
        int end = foldBounds.foldEndLine(line);
        String endText = end < buffer.getLineCount()
                ? buffer.getText(buffer.getLineStart(end),
                        buffer.getLineEnd(end)).strip() : "";
        // le fermant d'origine survit : le premier fermant de la
        // nature convient, son suffixe (« ; », « ) ») reste au texte
        int closerAt = endText.indexOf(closer);
        if (closerAt >= 0) {
            return opener + "..." + endText.substring(closerAt,
                    Math.min(endText.length(), closerAt + 3));
        }
        return opener + "..." + closer;
    }

    /**
     * La colonne du DERNIER ouvrant de l'en-tête ({@code -1} s'il
     * n'en porte pas) : le dessin du placeholder y naît, l'ouvrant
     * visible reste le sien (aucun doublon).
     */
    private static int lastOpenerColumn(String head) {
        for (int at = head.length() - 1; at >= 0; at--) {
            char sign = head.charAt(at);
            if (sign == '{' || sign == '(' || sign == '[') {
                return at;
            }
        }
        return -1;
    }

    /** Le fermant de la nature de l'ouvrant, 0 s'il n'en a pas. */
    private static char closerOf(char opener) {
        switch (opener) {
            case '{':
                return '}';
            case '(':
                return ')';
            case '[':
                return ']';
            default:
                return 0;
        }
    }

    private void drawTokens(Canvas canvas, int line, int start, int drawEnd,
            float baseline) {
        long engineBegin = System.nanoTime();
        SyntaxDocument.LineTokens entry = syntax.lineTokens(line);
        lastFrameEngineNanos += System.nanoTime() - engineBegin;
        int lineEnd = buffer.getLineEnd(line);
        LinePlan plan = renderCache.frame(line, entry, fusionLabel(line),
                () -> buffer.getText(start, lineEnd), this::bakeLine);
        // LA COUPE DU PLI S'APPLIQUE VRAIMENT (le retour de terrain
        // sur les plis : les segments au-delà de l'ouvrant ne se
        // dessinent pas, celui qui l'englobe se tranche) — le peintre
        // y peint la coupe, la vue tranche la fenêtre
        int reveal = Math.min(drawEnd, lineEnd);
        painter.drawTokens(canvas, plan, reveal - start,
                getPaddingLeft(), baseline);
        // LES LIGATURES (la leçon de la référence : FiraCode y fond
        // les paires d'opérateurs en UN glyphe) par-dessus le plan
        drawLigatures(canvas, line, reveal, baseline);
    }

    /**
     * Les CHIPS DE COULEUR (la leçon de la référence : son éditeur y
     * encadre chaque littéral hexadécimal DE SA PROPRE COULEUR —
     * #efe vit dans un encadré #efe) : la passe relit la ligne au
     * tampon, chaque littéral #RGB/#RGBA/#RRGGBB/#RRGGBBAA porte un
     * rectangle arrondi rempli de sa couleur, liseré discret — le
     * double-tap sur le littéral ouvre le sélecteur.
     */
    private void drawColorChips(Canvas canvas, int line, int drawEnd,
            float baseline) {
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        // la coupe du pli borne la fenêtre : les chips au-delà de
        // l'ouvrant ne vivent plus (le placeholder y naît)
        int window = Math.min(Math.min(lineEnd, drawEnd) - lineStart, 512);
        CharSequence text = lineWindow(line);
        painter.drawColorChips(canvas, text, window, getPaddingLeft(),
                baseline);
    }

    /**
     * Les LIGATURES d'opérateurs dessinées (la leçon de la
     * référence : FiraCode y fond les paires d'opérateurs en UN
     * glyphe) — la vue tranche la fenêtre de la ligne (la coupe du
     * pli borne), le peintre y peint les glyphes unifiés.
     */
    private void drawLigatures(Canvas canvas, int line, int reveal,
            float baseline) {
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        // la coupe du pli borne la fenêtre : les ligatures au-delà de
        // l'ouvrant ne vivent plus (le placeholder y naît)
        int window = Math.min(Math.min(lineEnd, reveal) - lineStart, 512);
        CharSequence text = lineWindow(line);
        painter.drawLigatures(canvas, text, window, getPaddingLeft(),
                baseline);
    }

    /**
     * L'étiquette de fusion d'une ligne : ce que les couches au-dessus
     * du lexer (L3 les annotations, L4 les jetons du serveur) y disent
     * — la clé de partage du cache s'en scelle. Deux lignes de même
     * texte ne partagent un plan QUE si leurs couches y disent la
     * même chose (la ligne sans jeton serveur garde la couleur du
     * lexer, sa jumelle couverte prend la sienne). L'étiquette se
     * bâtit sans allocation courante : un entier mixte (le compte des
     * annotations, l'empreinte des jetons du serveur de la ligne).
     *
     * @param line l'indice de la ligne
     * @return l'étiquette, la chaîne vide sans aucune couche
     */
    private String fusionLabel(int line) {
        boolean served = !serverSemantics.isEmpty()
                && servedLines.get(line);
        int notes = semantic == null ? 0 : semantic.annotationsAt(line).size();
        if (!served && notes == 0) {
            return "";
        }
        return (served ? "s" : "-") + notes;
    }

    /**
     * Cuit le plan d'une ligne : textes tranchés jusqu'au plafond de
     * dessin, couleurs résolues depuis les portées, colonnes de début
     * et abscisses en pixels (la marge s'ajoute au dessin ; la coupe du
     * pli et la tranche de rangée lisent les colonnes). Une ligne sans
     * jeton (ligne monstre, hors plafond moteur) se cuit en texte brut.
     */
    private LinePlan bakeLine(int line, Object stamp, CharSequence content) {
        SyntaxDocument.LineTokens entry = (SyntaxDocument.LineTokens) stamp;
        if (entry.tokenCount() == 0) {
            int drawn = Math.min(content.length(), MAX_DRAWN_COLUMNS);
            return new LinePlan(
                    new String[] {content.subSequence(0, drawn).toString()},
                    new int[] {theme.defaultColor()},
                    new int[] {0},
                    new float[] {0.0f},
                    null);
        }
        // la fusion L3 se paie par cuisson (pas par trame) : les
        // annotations de la ligne, une passe
        List<SemanticAnnotation> notes = semantic == null
                ? List.of() : semantic.annotationsAt(line);
        int lineStart = buffer.getLineStart(line);
        int kept = 0;
        for (int at = 0; at < entry.tokenCount(); at++) {
            int start = entry.startAt(at);
            int end = entry.endAt(at);
            if (end <= start) {
                continue;
            }
            if (start >= MAX_DRAWN_COLUMNS) {
                break;
            }
            kept++;
        }
        String[] texts = new String[kept];
        int[] colors = new int[kept];
        int[] cols = new int[kept];
        float[] xs = new float[kept];
        boolean[] bolds = new boolean[kept];
        int at = 0;
        for (int token = 0; token < entry.tokenCount(); token++) {
            int start = entry.startAt(token);
            int end = entry.endAt(token);
            if (end <= start) {
                continue;
            }
            if (start >= MAX_DRAWN_COLUMNS) {
                break;
            }
            int endColumn = Math.min(end, MAX_DRAWN_COLUMNS);
            jo.pigma.syntax.Scope scope = entry.scopeAt(token);
            texts[at] = content.subSequence(start, endColumn).toString();
            colors[at] = scope == null
                    ? theme.defaultColor() : theme.colorOf(scope);
            xs[at] = start * charWidth;
            // la colonne de début vit au plan (la coupe du pli et la
            // tranche de rangée y lisent des colonnes — l'abscisse
            // seule y mensongeait à chasse réelle)
            cols[at] = start;
            if (scope == null && !notes.isEmpty()) {
                // fusion L3 > L2 > L1 : seul un neutre peut se colorer —
                // une couleur L1 affichée ne change jamais
                for (SemanticAnnotation note : notes) {
                    if (note.covers(lineStart + start, lineStart + endColumn)) {
                        colors[at] = EditorThemes.semanticColor(theme, note.nature());
                        bolds[at] = (note.modifiers() & SemanticAnnotation.BOLD) != 0;
                        break;
                    }
                }
            }
            // fusion L4 : le serveur prime sur l'atelier — le jeton qui
            // couvre le span y porte sa couleur (le genre à la palette),
            // la déclaration y porte le gras ; un genre sans nature
            // dans la palette laisse la couleur d'avant (la chaîne
            // ouverte ne casse jamais le rendu). La règle de L3 y vit
            // aussi : SEUL un neutre se recolore — le serveur de démo
            // dit un jeton par mot du texte brut, les mots des
            // commentaires et des chaînes n'y changent pas la couleur
            // locale (la fusion ne casse pas la coloration)
            if (scope == null && !serverSemantics.isEmpty()) {
                for (LspSemanticToken served : serverSemantics) {
                    if (served.range().start().line() == line
                            && served.range().start().character() < endColumn
                            && served.range().end().character() > start) {
                        String nature = EditorThemes.serverTokenNature(served.type());
                        if (nature != null) {
                            colors[at] = EditorThemes.semanticColor(theme, nature);
                            bolds[at] = served.modifiers().contains("declaration");
                        }
                        break;
                    }
                }
            }
            at++;
        }
        return new LinePlan(texts, colors, cols, xs, bolds);
    }

    // -------------------------------------------- complétion et diagnostics

    /**
     * Les candidats du mot courant : le préfixe se lit au curseur (au
     * moins deux caractères, sinon le bandeau se vide), la requête
     * interroge le dernier index — un index périmé reste une bonne
     * indication (les noms, pas les positions). Le bandeau ne vit PAS
     * pendant un geste (le doigt traîne une borne, le texte glisse :
     * le tap qui suit doit atteindre le texte, pas la carte — la
     * leçon du double-tap) ni sur une sélection vivante (le mot n'y
     * se tape pas).
     */
    /**
     * La carte de complétion se range si son inactivité a expiré
     * (§9 du rapport) : la durée porte l'origine de la carte — le
     * TOUCHER vit trois et demie secondes, la FRAPPE huit, la
     * DEMANDE quinze. Toute interaction avec la carte (le choix, la
     * navigation de la liste) réveille la minuterie ; la frappe la
     * réarme d'office.
     */
    private void closeCompletionIfIdle() {
        if (!completionCard.isShown()) {
            return;
        }
        long idle = completionIdleMs();
        if (android.os.SystemClock.uptimeMillis() - completionLastActivity >= idle) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            // l'inactivité DÉSARME : la trame suivante ne ferait que
            // re-naître la carte au même endroit (le caret n'a pas
            // bougé) — la fermeture doit tenir
            suggestionsArmed = false;
            invalidate();
        }
    }

    /**
     * La minuterie d'inactivité se réveille : l'interaction courante
     * (le choix, la navigation, la frappe) repousse l'échéance — la
     * carte ne se range jamais sous le doigt qui la lit.
     */
    private void wakeCompletionIdle() {
        completionLastActivity = android.os.SystemClock.uptimeMillis();
        removeCallbacks(completionIdleClose);
        if (completionCard.isShown()) {
            postDelayed(completionIdleClose, completionIdleMs());
        }
    }

    /**
     * Le tap ouvre-t-il la carte de complétion dans un mot (§9) :
     * l'hôte peut l'éteindre — la carte ne naîtrait plus que de la
     * frappe et de la demande.
     *
     * @param enabled vrai : le tap dans un mot ouvre la carte
     */
    public void setTapCompletionEnabled(boolean enabled) {
        tapCompletionEnabled = enabled;
    }

    /**
     * Le tap ouvre-t-il la carte de complétion.
     *
     * @return vrai : le tap ouvre (le défaut)
     */
    public boolean isTapCompletionEnabled() {
        return tapCompletionEnabled;
    }

    /**
     * La complétion se demande à la main (Ctrl+Espace, le geste de
     * l'hôte) : la carte y naît à l'origine MANUAL — elle vivra
     * jusqu'au choix ou à la demande contraire, l'inactivité y est
     * longue.
     */
    public void requestCompletion() {
        completionOrigin = COMPLETION_ORIGIN_MANUAL;
        suggestionsArmed = true;
        updateSuggestions();
        if (completionCard.isShown()) {
            wakeCompletionIdle();
        }
    }

    /**
     * L'ARRIVÉE D'UNE RÉPONSE DU SERVEUR EST UN ÉVÉNEMENT (la migration événementielle
     * — P0-4 : la complétion ne vit plus dans la trame de dessin) : la
     * façade du serveur de langage l'appelle quand sa réponse atterrit
     * — les candidats neufs remplissent la carte SANS attendre une
     * trame de dessin.
     */
    public void refreshSuggestions() {
        updateSuggestions();
    }

    private void updateSuggestions() {
        updateSuggestions(true);
    }

    /**
     * La VARIANTE SILENCIEUSE des événements différés : le
     * re-filtrage d'un geste terminé (un post — la sélection d'un
     * mot vit PLUSIEURS poses) ne RÉVEILLE PAS l'inactivité — ce
     * n'est pas une interaction de l'utilisateur, c'est le rattrapage
     * de son geste (le réveiller repousserait la fermeture à chaque
     * pompage du looper, la carte ne mourrait jamais).
     *
     * @param wakeIdle vrai : le re-filtrage réveille l'inactivité
     * (les événements DIRECTS — la saisie, le tap, la réponse du
     * serveur) ; faux : silencieux (les posts de rattrapage)
     */
    private void updateSuggestions(boolean wakeIdle) {
        if (touch.isHandleDragging() || touch.isTextDragging()) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        // UNE RÉPONSE EN VOL : la carte d'attente de l'assistant tient
        // la place au caret — la complétion n'y re-naît pas dessus
        // (le retour du terrain : la bande ouverte vivait SOUS la
        // carte d'attente et mangeait son doigt)
        if (infoPopup.cancelArmed()) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        // UNE BARRE À CHAMP VIT ? — la complétion se range et n'y
        // RE-NAÎT PAS (le retour du terrain : « pendant que je tape dans
        // le popup recherche, le popup complétion intercepte aussi ce
        // j'écris ») : la frappe va au CHAMP délégué, le tampon ne
        // bouge pas, mais la carte qui re-naîtrait couvrirait la barre
        // et prendrait le doigt — le clavier délégué lui interdit la
        // re-naissance tant que la barre vit
        if (openCard() != null) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        // LA COMPOSITION N'EST PAS UNE SÉLECTION (la leçon de la
        // référence : la lookup vit PENDANT la frappe — le clavier
        // logiciel compose le mot, la zone de composition n'est pas
        // une ancre de sélection) : la carte survit à la composition,
        // elle se re-filtre au préfixe qui croît. Une sélection VIVANTE
        // (le doigt a borné une étendue) range la carte seule.
        if (hasSelection()) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        // LA NAISSANCE DEMANDE UNE VRAIE SAISIE (T1 du rapport) : la
        // carte VIVANTE se re-filtre à la trame (le préfixe croît ou
        // raccourcit), mais une carte MORTE ne s'ouvre que si le
        // clavier a frappé — un curseur restauré au bout d'un mot
        // (changement d'onglet, restauration d'état) n'ouvre plus
        // rien et n'interroge plus le serveur
        if (!completionCard.isShown() && !suggestionsArmed) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        int wordStart = caretViewport.wordStartAt(caret);
        // LE DÉCLENCHEUR « . » (le défaut du terrain : après un point,
        // aucun mot n'est tapé — la complétion des membres et des
        // paquets d'un import ne naissait jamais) : le serveur est
        // questionné au curseur, le préfixe vide
        String triggers = suggestionTriggersAnnonces != null
                ? suggestionTriggersAnnonces : SUGGESTION_TRIGGERS;
        if (wordStart < 0 && caret > 0 && suggestionProvider != null
                && triggers.indexOf(buffer.charAt(caret - 1)) >= 0) {
            wordStart = caret;
        }
        if (wordStart < 0) {
            completionCard.set(List.of(), "");
            suggestionWordStart = -1;
            return;
        }
        suggestionWordStart = wordStart;
        // LA CARTE NE MEURT JAMAIS À LA FRAPPE (la leçon de l'éditeur de référence :
        // onContentChange INSERT y demande la complétion TANT QUE la
        // frappe reste sur SA LIGNE — la carte ouverte reste ouverte,
        // le préfixe croît, elle se re-filtre) : la fusion des
        // candidats (les locaux, ceux du serveur, la documentation)
        // vit dans le contrôleur des suggestions
        suggestionController.mergeSuggestions(caret, wordStart);
        // LA NAISSANCE RÉVEILLE LA MINUTERIE (§9) : le tap arme,
        // la carte naît à la trame — la minuterie ne pouvait pas se
        // poser avant (la carte n'existait pas encore) ; elle se
        // pose ici, à chaque naissance, l'origine porte la durée —
        // SAUF pour le rattrapage silencieux (un geste différé
        // n'est pas une interaction)
        if (completionCard.isShown() && wakeIdle) {
            wakeCompletionIdle();
        }
    }

    /**
     * La documentation du candidat CHOISI se demande : la
     * documentation PORTÉE par l'entrée s'y montre d'elle-même (le
     * panneau la porte) ; celle qui manque part au RÉSOLVEUR (le
     * {@code completionItem/resolve} du protocole — le serveur y
     * répond, le fil d'interface n'attend JAMAIS : la réponse rend
     * sur le fil de la vue et remplit l'entrée, la trame suivante la
     * porte). Sans résolveur, la documentation manquante reste vide
     * (le panneau se range — la carte ne meurt pas d'un panneau
     * absent).
     */
    private void askChosenDocumentation() {
        suggestionController.askChosenDocumentation();
    }



    /**
     * L'aide aux paramètres du curseur : le fournisseur de l'hôte
     * répond le premier (un serveur de langage par exemple), l'index
     * local des symboles porte sinon la carte — une position hors
     * appel, ou un nom sans déclaration, la range.
     */
    private void updateSignature() {
        // la barre de sélection tient l'espace au-dessus de la ligne :
        // tant qu'une sélection vit, la carte de signature y cède (la
        // frappe la ramène — elle remplace la sélection)
        if (selectionBarAlive()) {
            signatureCard.set(List.of(), 0, 0);
            return;
        }
        // LA COMPLÉTION TIENT LA LIGNE (le terrain du terrain : « quand
        // on tape le poppups ne se marche dessus surtout aide signature
        // et complétion ») : la carte de complétion vivante EST au caret —
        // la signature s'y retire (la leçon de la référence : sa lookup
        // occupe le caret seule, la signature revient à l'acceptation — le
        // caret y retombe entre les parenthèses, l'appel y vit)
        if (completionCard.isShown()) {
            signatureCard.set(List.of(), 0, 0);
            return;
        }
        // une réponse en vol tient la place pareillement (la carte
        // d'attente de l'assistant vit au caret)
        if (infoPopup.cancelArmed()) {
            signatureCard.set(List.of(), 0, 0);
            return;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        // LA NAISSANCE DEMANDE UNE VRAIE SAISIE (T1 du rapport)… OU UN
        // APPEL VIVANT : le terrain du terrain — « le curseur
        // placé après un « ( » ne montrait rien » — la PORTE LOCALE
        // de l'éditeur de référence (le gate scanne, la question part
        // armée) remplace l'exigence de saisie : la carte naît dès que
        // le curseur vit dans un appel ouvert (l'ouvrante non fermée
        // à profondeur nulle), la frappe d'un argument la suit de
        // trame en trame ; la carte VIVANTE se suit toujours (le
        // paramètre croît ou change)
        if (!signatureCard.isShown() && !suggestionsArmed
                && !suggestionController.caretInsideCall(caret)) {
            signatureCard.set(List.of(), 0, 0);
            return;
        }
        SignatureHelp help = signatureProvider != null
                ? signatureProvider.signatureAt(caret)
                : suggestionController.localSignatureAt(caret);
        signatureCard.set(help == null ? List.of() : overloadsOf(help),
                help == null ? 0 : help.activeSignature(),
                help == null ? 0 : help.activeParameter());
    }

    /** Les surcharges de l'aide montrée — la carte y pose sa liste. */
    private List<SignatureCard.Overload> overloadsOf(SignatureHelp help) {
        List<SignatureCard.Overload> overloads = new ArrayList<>();
        for (SignatureHelp.Overload signature : help.signatures()) {
            overloads.add(new SignatureCard.Overload(signature.label(),
                    signature.parameterDocs()));
        }
        return overloads;
    }


    /**
     * La barre de sélection (le harnais la lit) : les actions de la
     * sélection en pastilles.
     *
     * @return la barre de sélection
     */
    public SelectionBar selectionBar() {
        return selectionBar;
    }

    /**
     * LA LIGNE DE LA DÉCLARATION qui enserre une ligne (B5 — le
     * commentaire de documentation se pose AU-DESSUS d'elle) : la
     * dernière déclaration déclarée à cette ligne ou avant (la plus
     * interne gagne — la méthode devant sa classe) ; la ligne seule
     * sans déclaration connue (l'index doit avoir rattrapé la
     * révision).
     *
     * @param line l'indice de la ligne (celle du curseur d'ordinaire)
     * @return l'indice de la ligne de la déclaration englobante
     */
    public int declarationLineAt(int line) {
        if (symbolIndex == null) {
            return line;
        }
        int best = -1;
        for (SymbolIndex.Symbol symbol : symbolIndex.symbols()) {
            if (symbol.line() <= line && symbol.line() > best) {
                best = symbol.line();
            }
        }
        return best >= 0 ? best : line;
    }

    /**
     * La carte de débordement de la barre de sélection (le harnais la
     * lit) : les actions repliées.
     *
     * @return la carte de débordement
     */
    public OverflowCard overflowCard() {
        return overflowCard;
    }




    /**
     * La documentation rapide du mot sélectionné : la popup d'info
     * y répond (le fournisseur de l'hôte d'abord, l'index local
     * sinon) — le « i » de la barre de sélection.
     */
    public void showSelectionDocs() {
        if (!hasSelection()) {
            return;
        }
        int start = selectionStart();
        int end = selectionEnd();
        // LE SYMBOLE DE LA SÉLECTION (le défaut du terrain : une
        // sélection large — plusieurs lignes, ou le document entier
        // après « Tout sélectionner » — partait TELLE QUELLE comme mot
        // questionné : le titre devenait tout le texte, la question
        // au serveur aussi). Une sélection courte d'une ligne reste le
        // mot demandé ; sinon le premier identifiant de la sélection
        // porte la question.
        boolean oneLine = buffer.lineOfOffset(start)
                == buffer.lineOfOffset(Math.max(start, end - 1));
        if (!oneLine || end - start > INFO_SELECTION_MAX) {
            int from = start;
            while (from < end
                    && !CaretAndViewport.isWordChar(buffer.charAt(from))) {
                from++;
            }
            int to = from;
            while (to < end && to - from < INFO_SELECTION_MAX
                    && CaretAndViewport.isWordChar(buffer.charAt(to))) {
                to++;
            }
            if (to == from) {
                return;
            }
            start = from;
            end = to;
        }
        int line = buffer.lineOfOffset(start);
        showSymbolInfo(start, end, line, start - buffer.getLineStart(line));
    }

    /** La longueur au-delà de laquelle une sélection n'est plus « un mot » pour la documentation. */
    private static final int INFO_SELECTION_MAX = 80;

    /** Une rangée de navigation du code, si le serveur sait résoudre la cible. */
    private void addCodeTarget(List<OverflowCard.Row> rows, CodeTarget target,
            String label, QuickActionCard.Glyph glyph) {
        if (codeNavigator.available(target)) {
            final CodeNavigator navigator = codeNavigator;
            rows.add(new OverflowCard.Row(label,
                    () -> navigator.navigate(target), glyph));
        }
    }

    /**
     * Ouvre la carte de débordement de la barre : les actions
     * repliées en ÉTAGES — la navigation (aller à la ligne, rechercher),
     * l'édition (commenter, casse, dupliquer, supprimer la ligne), le
     * presse-papiers (couper, tout sélectionner, quitter la sélection),
     * l'historique local de la sélection (une sélection vit), l'hôte
     * (ses actions que la pilule ne portait pas). Les étages naissent
     * du contexte : le langage sans commentaire de ligne n'y offre pas
     * le sien, l'étage hôte ne vit que de ses actions. La puce la
     * referme (le menu se rabat) ; le choix d'une rangée la referme
     * AVANT d'exécuter ; elle ne survit jamais à sa barre (la
     * sélection morte la ferme).
     */
    public void showOverflowMenu() {
        if (overflowCard.isShown()) {
            popups.dismiss(overflowCard);
            invalidate();
            return;
        }
        List<OverflowCard.Section> families = new ArrayList<>();
        List<OverflowCard.Row> navigation = new ArrayList<>();
        navigation.add(new OverflowCard.Row(popupStrings.gotoLineRow(),
                this::toggleGotoPopup, QuickActionCard.Glyph.GOTO));
        navigation.add(new OverflowCard.Row(popupStrings.searchRow(),
                this::toggleSearchPopup, QuickActionCard.Glyph.SEARCH));
        // LES USAGES du symbole au curseur (la leçon de la référence :
        // son menu y porte Find Usages — la carte liste chaque
        // occurrence, le choix y navigue)
        if (!wordAtCaret().isEmpty()) {
            navigation.add(new OverflowCard.Row(
                    popupStrings.usagesRow(wordAtCaret()),
                    this::showUsagesPopup, QuickActionCard.Glyph.QUOTES));
        }
        // LA NAVIGATION DU SERVEUR (définition, aperçu, déclaration,
        // implémentation, type) : seules les cibles que le serveur
        // branché sait résoudre se proposent, au symbole sous le curseur
        if (codeNavigator != null && !wordAtCaret().isEmpty()) {
            addCodeTarget(navigation, CodeTarget.DEFINITION,
                    popupStrings.definitionRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, CodeTarget.DEFINITION_PREVIEW,
                    popupStrings.definitionPreviewRow(), QuickActionCard.Glyph.EYE);
            addCodeTarget(navigation, CodeTarget.DECLARATION,
                    popupStrings.declarationRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, CodeTarget.IMPLEMENTATION,
                    popupStrings.implementationRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, CodeTarget.TYPE_DEFINITION,
                    popupStrings.typeDefinitionRow(), QuickActionCard.Glyph.GOTO);
        }
        // LA LISTE DES PROBLÈMES (la liste des problèmes) : les diagnostics du document
        // y parcourent (le choix y navigue)
        if (!problemsOfDocument().isEmpty()) {
            navigation.add(new OverflowCard.Row(popupStrings.problemsRow(),
                    this::showProblemsPopup, QuickActionCard.Glyph.PROBLEM));
        }
        // L'ALLER AU SYMBOLE / FICHIER (l'aller au symbole du rapport) : le
        // fournisseur vivant seul y propose (la façade du serveur y
        // rend les symboles de l'espace de travail, l'hôte ses
        // fichiers)
        if (gotoProvider != null) {
            navigation.add(new OverflowCard.Row(popupStrings.gotoSymbolRow(),
                    () -> showGotoPopup(gotoProvider.get()),
                    QuickActionCard.Glyph.TREE));
        }
        // LES FICHIERS RÉCENTS (les fichiers récents du rapport) : la
        // mémoire vivante seule y propose (les fichiers et les
        // emplacements d'avant)
        if (!recentFiles.isEmpty()) {
            navigation.add(new OverflowCard.Row(popupStrings.recentFilesRow(),
                    this::showRecentFilesPopup, QuickActionCard.Glyph.SNIPPET));
        }
        families.add(new OverflowCard.Section(popupStrings.navigation(),
                navigation));
        // LE REGISTRE DES ACTIONS D'ÉDITION (R-A) : la MÊME
        // définition que la carte d'actions rapides — l'étage se
        // construit tel quel (la disponibilité y vit au registre)
        List<OverflowCard.Row> edition = new ArrayList<>();
        for (ActionRegistry.Action action : editActions.live()) {
            edition.add(new OverflowCard.Row(action.label(), action::run,
                    action.glyph()));
        }
        families.add(new OverflowCard.Section(popupStrings.edition(), edition));
        // LE PRESSE-PAPIERS et SON HISTORIQUE (l'historique du presse-papiers — les dernières
        // copies s'y reprennent, le collage d'avant renaît au
        // doigt : la copie posée l'y propose)
        List<OverflowCard.Row> papiers = new ArrayList<>();
        papiers.add(new OverflowCard.Row(popupStrings.cutRow(),
                this::cutSelection, QuickActionCard.Glyph.CUT));
        papiers.add(new OverflowCard.Row(popupStrings.selectAllRow(),
                this::selectAll, QuickActionCard.Glyph.SELECT_ALL));
        papiers.add(new OverflowCard.Row(popupStrings.quitSelectionRow(),
                this::clearSelection, QuickActionCard.Glyph.CLOSE));
        if (!clipboardHistory.isEmpty()) {
            papiers.add(new OverflowCard.Row(popupStrings.clipboardHistoryRow(),
                    this::showClipboardHistoryPopup,
                    QuickActionCard.Glyph.CLIPBOARD));
        }
        families.add(new OverflowCard.Section(popupStrings.clipboardFamily(),
                papiers));
        if (hasSelection()) {
            families.add(new OverflowCard.Section(popupStrings.historyFamily(),
                    List.of(new OverflowCard.Row(popupStrings.selectionHistoryRow(),
                            this::showHistoryPopup,
                            QuickActionCard.Glyph.HISTORY))));
        }
        List<OverflowCard.Row> hosts = new ArrayList<>();
        for (SelectionBar.HostAction action : selectionBar.hostOverflowActions()) {
            hosts.add(new OverflowCard.Row(action.label(), action.action()));
        }
        if (!hosts.isEmpty()) {
            families.add(new OverflowCard.Section(popupStrings.hostFamily(), hosts));
        }
        overflowCard.openSections(families);
        invalidate();
    }

    /**
     * La barre de sélection vit-elle à cette trame ? Une sélection
     * vivante, tenue par aucun geste (la poignée traînée, le traîné
     * ou le défilement la tiennent) — la barre se pose au-dessus
     * d'elle, les pastilles vives (la pastille Coller naît du
     * presse-papiers).
     */
    private boolean selectionBarAlive() {
        return hasSelection() && !touch.isHandleDragging()
                && !touch.isTextDragging() && !touch.isDragging();
    }

    /**
     * Les problèmes du document (la liste des problèmes) : le débordement y lit sa
     * disponibilité (la liste ne s'y propose qu'à un document qui
     * porte des problèmes).
     */
    private List<DiagnosticCard.Entry> problemsOfDocument() {
        List<DiagnosticCard.Entry> found = new ArrayList<>();
        int lastLine = buffer.getLineCount() - 1;
        for (int line = 0; line <= lastLine; line++) {
            found.addAll(diagnosticsOfLine(line));
        }
        return found;
    }

    private void updateSelectionBar() {
        if (!selectionBarAlive()) {
            // la sélection est morte : SA famille se range au
            // gestionnaire (la barre, le débordement, l'historique)
            popups.dismissSelection();
            clipboardProbeFrame = -1;
            return;
        }
        // LE DÉBORDEMENT TIENT LA PLACE (le terrain du terrain : « le
        // popups toolbar de sélection gone quand débordement est
        // affiché ») : la carte ouverte EST l'extension de la barre — la
        // barre se retire tant qu'elle vit (le tap sur la carte referme
        // et la barre revient, la leçon de la référence : son menu ouvert
        // remplace la barre, jamais les deux sur la même sélection)
        if (overflowCard.isShown()) {
            selectionBar.hide();
            return;
        }
        selectionBar.show(clipboardHasText(), hostSelectionActions);
    }

    /**
     * L'hôte pose SA pastille sur la barre de sélection : l'action vit
     * en pastille tant que la pilule tient au budget, le trop se
     * replie à la carte de débordement (l'étage « Hôte »).
     *
     * @param label  le libellé de la pastille, jamais vide
     * @param action ce qu'elle fait, jamais null
     */
    public void addSelectionAction(String label, Runnable action) {
        if (label == null || label.isEmpty() || action == null) {
            return;
        }
        hostSelectionActions.add(new SelectionBar.HostAction(label, action));
        invalidate();
    }

    /**
     * ÔTE UNE pastille de l'hôte (l'assistant y retire sa proposition
     * quand son moteur ne déclare plus la tâche — la pastille morte
     * ne se montre pas).
     *
     * @param label le libellé de la pastille ôtée
     */
    public void removeSelectionAction(String label) {
        if (label == null) {
            return;
        }
        for (int at = 0; at < hostSelectionActions.size(); at++) {
            if (label.equals(hostSelectionActions.get(at).label())) {
                hostSelectionActions.remove(at);
                invalidate();
                return;
            }
        }
    }

    /** Range les pastilles de l'hôte (l'application les retire). */
    public void clearSelectionActions() {
        hostSelectionActions.clear();
        invalidate();
    }



    /**
     * La sélection passe en MAJUSCULES — une unité d'annulation, un
     * geste pour l'historique. Sans sélection vivante, rien ne se
     * paye.
     */
    public void uppercaseSelection() {
        if (!hasSelection()) {
            return;
        }
        pendingEditLabel = "casse";
        editCommands.applyEdit(selectionStart(), selectionEnd(),
                selectedText().toString().toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * La sélection passe en minuscules — une unité d'annulation, un
     * geste pour l'historique.
     */
    public void lowercaseSelection() {
        if (!hasSelection()) {
            return;
        }
        pendingEditLabel = "casse";
        editCommands.applyEdit(selectionStart(), selectionEnd(),
                selectedText().toString().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Duplique la ligne (celle de la sélection, celle du curseur
     * sinon) : sa copie se pose dessous, le curseur y descend — une
     * unité d'annulation, un geste pour l'historique.
     */
    public void duplicateLine() {
        if (buffer.getLineCount() == 0) {
            return;
        }
        int line = buffer.lineOfOffset(Math.min(selectionStart(), buffer.length()));
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        String carried = buffer.getText(lineStart, lineEnd).toString();
        pendingEditLabel = "duplication";
        try (TextTransaction transaction = undoStack.newTransaction()) {
            transaction.replace(lineEnd, lineEnd, "\n" + carried);
        }
        caretViewport.caretTo(lineEnd + 1 + carried.length());
        invalidate();
    }

    /**
     * Supprime les lignes de la sélection (celle du curseur sinon) —
     * le saut de fin compris, une unité d'annulation, un geste pour
     * l'historique. La dernière ligne du document garde son saut
     * d'avant : le tampon demeure cohérent.
     */
    public void deleteLines() {
        int lineCount = buffer.getLineCount();
        if (lineCount == 0) {
            return;
        }
        int from = buffer.lineOfOffset(Math.min(selectionStart(), buffer.length()));
        int to = Math.min(buffer.lineOfOffset(
                Math.max(selectionEnd(), selection.caret())), lineCount - 1);
        int start = buffer.getLineStart(from);
        int end = to + 1 < lineCount
                ? buffer.getLineStart(to + 1) : buffer.length();
        if (end <= start) {
            return;
        }
        pendingEditLabel = "suppression de ligne";
        try (TextTransaction transaction = undoStack.newTransaction()) {
            transaction.replace(start, end, "");
        }
        caretViewport.clampCaret();
        invalidate();
    }

    /**
     * L'historique local du document (le harnais le lit, l'hôte peut
     * le vider à l'ouverture d'un autre fichier).
     *
     * @return l'historique local, jamais null
     */
    public LocalHistory localHistory() {
        return localHistory;
    }

    /**
     * La carte de l'historique local (le harnais la lit).
     *
     * @return la carte, jamais null
     */
    public HistoryCard historyCard() {
        return historyCard;
    }

    /**
     * Ouvre la carte de l'historique local de la sélection (la ligne
     * du curseur sans sélection) : les traces qui touchent la plage, du
     * dernier au premier — l'histoire d'une partie du code.
     */
    public void showHistoryPopup() {
        int from = buffer.lineOfOffset(Math.min(selectionStart(), buffer.length()));
        int to = buffer.lineOfOffset(Math.max(selectionEnd(), selection.caret()));
        to = Math.min(to, buffer.getLineCount() - 1);
        historyCard.open(localHistory.between(from, to), from + 1, to + 1);
        invalidate();
    }

    /**
     * LE FOURNISSEUR D'USAGES de l'hôte (R-C du rapport des popups) :
     * un serveur de langage y voit l'espace de travail entier — les
     * références SÉMANTIQUES (la déclaration, les lectures, les
     * écritures) là où la recherche du document ne voit que son
     * texte. La réponse peut être TARDIVE (le serveur répond à son
     * rythme, de son fil) : la vue y repasse le sien.
     */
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

    /**
     * L'écouteur d'une réponse d'usages (tardive ou non).
     */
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

    /**
     * Branche le fournisseur d'usages (null débranche : la recherche
     * du document reprend la carte entière).
     *
     * @param provider le fournisseur, ou null
     */
    public void setUsageProvider(UsageProvider provider) {
        usageProvider = provider;
    }

    private UsageProvider usageProvider;

    /**
     * Ouvre la carte des USAGES du symbole au curseur — LA COMMANDE
     * UNIQUE (R-C du rapport des popups : deux moteurs y vivaient,
     * deux résultats pour la MÊME intention — la recherche du document
     * ouvrait la carte, le serveur sautait à la première occurrence).
     * La carte vit immédiate aux occurrences du document (le REPLI —
     * synchrone et local) ; le fournisseur de l'hôte (les références
     * sémantiques du serveur) remplace la liste à son arrivée. Chaque
     * rangée y fait sauter le curseur. Sans symbole au curseur, la
     * carte ne s'ouvre pas.
     */
    public void showUsagesPopup() {
        String symbol = wordAtCaret();
        if (symbol.isEmpty()) {
            return;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        // LA POSITION DU SYMBOLE, À SON DÉBUT (le long-clic place le
        // curseur à la FIN du mot sélectionné : une colonne hors du
        // jeton faisait répondre « aucune occurrence » au serveur —
        // la même leçon que l'aller-à la définition)
        int symbolOffset = symbolOffsetAtCaret();
        int line = buffer.lineOfOffset(symbolOffset);
        // LE REPLI D'ABORD (la carte vit immédiate — la recherche du
        // document est locale et synchrone) ; le fournisseur répondra
        // s'il sait : sa réponse REMPLACE la liste (la présentation ne
        // change JAMAIS : la carte des usages, toujours)
        usageCard.open(symbol, localUsages(symbol, caret));
        // L'EXCLUSION MUTUELLE : la carte des usages devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        popups.shown(usageCard);
        invalidate();
        if (usageProvider != null) {
            usageProvider.usagesFor(symbol, line,
                    symbolOffset - buffer.getLineStart(line),
                    usages -> post(() -> {
                        if (usages != null && !usages.isEmpty()) {
                            usageCard.open(symbol, usages);
                            invalidate();
                        }
                    }));
        }
    }

    /**
     * Les usages LOCAUX d'un symbole : le document dit ses occurrences
     * du mot (une fenêtre du tampon, jamais tout le document), chaque
     * rangée porte son extrait (B7) et sa navigation.
     */
    private List<UsageCard.Usage> localUsages(String symbol, int caret) {
        return diagnosticController.localUsages(symbol, caret);
    }

    /** La carte des usages (le harnais la lit). */
    public UsageCard usageCard() {
        return usageCard;
    }

    /**
     * La carte du CHOIX DE CIBLES (le choix de cibles du rapport des popups —
     * l'aller-à à plusieurs résultats) : le serveur y renvoie
     * PLUSIEURS places (des surcharges, des implémentations, des
     * interfaces) — une rangée par cible, l'extrait s'y lit, le choix
     * y navigue. Le défaut d'avant (D-P3) : l'aller-à SAUTAIT à la
     * première cible, aveugle aux autres.
     *
     * @param what  la chose cherchée (« Définitions de « x » »)
     * @param found les cibles, jamais null
     */
    public void showTargetPopup(String what, List<TargetCard.Target> found) {
        if (found == null || found.isEmpty()) {
            return;
        }
        if (targetCard == null) {
            targetCard = new TargetCard(dp(1));
            popupRegistry.registerLazy(targetCard::setStyle, targetCard::setStrings);
            targetCard.bind(this);
            popups.register(targetCard, PopupHost.Role.FLOATING,
                    targetCard::close, targetCard::isShown);
        }
        targetCard.setStyle(popupStyle);
        targetCard.open(what, found);
        popups.shown(targetCard);
        invalidate();
    }

    /** La carte du choix de cibles, null si jamais ouverte (le harnais la lit). */
    public TargetCard targetCard() {
        return targetCard;
    }

    /**
     * La LISTE DES PROBLÈMES du document (la liste des problèmes du rapport des
     * popups — la fenêtre Problems de l'atelier) : chaque diagnostic
     * du document y vit en rangée — les familles se groupent (les
     * erreurs d'abord), le choix d'une rangée y fait sauter le
     * curseur. La liste vide ne l'ouvre pas (le document propre se
     * dit à l'invite de commande).
     */
    public void showProblemsPopup() {
        List<ProblemsCard.Problem> found = new ArrayList<>();
        int lastLine = buffer.getLineCount() - 1;
        for (int line = 0; line <= lastLine; line++) {
            for (DiagnosticCard.Entry entry : diagnosticsOfLine(line)) {
                final int problemLine = line;
                found.add(new ProblemsCard.Problem(entry.severity(),
                        entry.message(), line,
                        () -> caretViewport.caretTo(buffer.getLineStart(
                                Math.min(problemLine, buffer.getLineCount() - 1)))));
            }
        }
        if (found.isEmpty()) {
            return;
        }
        if (problemsCard == null) {
            problemsCard = new ProblemsCard(dp(1));
            popupRegistry.registerLazy(problemsCard::setStyle, problemsCard::setStrings);
            problemsCard.bind(this);
            popups.register(problemsCard, PopupHost.Role.FLOATING,
                    problemsCard::close, problemsCard::isShown);
        }
        problemsCard.setStyle(popupStyle);
        problemsCard.open(found);
        popups.shown(problemsCard);
        invalidate();
    }

    /** La carte de la liste des problèmes, null si jamais ouverte (le harnais la lit). */
    public ProblemsCard problemsCard() {
        return problemsCard;
    }

    /**
     * L'HISTORIQUE DU PRESSE-PAPIERS (l'historique du presse-papiers du rapport des popups —
     * « Coller depuis l'historique ») : les dernières copies de
     * l'éditeur y vivent en rangée (l'aperçu tronqué, l'ancienneté à
     * droite), le choix d'une rangée y COLLE le texte au caret. La
     * mémoire vide n'ouvre rien.
     */
    public void showClipboardHistoryPopup() {
        if (clipboardHistory.isEmpty()) {
            return;
        }
        if (clipboardCard == null) {
            clipboardCard = new ClipboardCard(dp(1));
            popupRegistry.registerLazy(clipboardCard::setStyle, clipboardCard::setStrings);
            popups.register(clipboardCard, PopupHost.Role.FLOATING,
                    clipboardCard::close, clipboardCard::isShown);
        }
        clipboardCard.setStyle(popupStyle);
        clipboardCard.open(clipboardHistory.entries(),
                android.os.SystemClock.uptimeMillis());
        popups.shown(clipboardCard);
        invalidate();
    }

    /** La carte de l'historique du presse-papiers, null si jamais ouverte. */
    public ClipboardCard clipboardCard() {
        return clipboardCard;
    }

    /** La mémoire des copies (le harnais la lit). */
    public ClipboardHistory clipboardHistory() {
        return clipboardHistory;
    }

    /**
     * La STRUCTURE DU FICHIER (la structure du fichier du rapport des popups — la table
     * des matières) : chaque symbole du document y vit en rangée —
     * l'icône de sa nature (les glyphes partagés de la complétion),
     * son nom, sa ligne — le symbole courant s'y détache (le gras :
     * la structure se lit depuis le curseur). LE FILTRE s'y vit à
     * la frappe : la carte reçoit le clavier (elle ne prend jamais
     * le focus), les lettres tapées y resserrent la liste — le
     * tampon ne bouge pas.
     *
     * <p>Elle REMPLACE le détournement d'avant (R-D du rapport : la
     * table vivait dans la carte d'actions rapides — « nom · ligne
     * N » sans icône ni filtre, mêlée aux actions).</p>
     *
     * @param symbols les symboles (les natures à l'échelle de la
     *                complétion), jamais null
     */
    public void showStructurePopup(List<StructureCard.Symbol> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            return;
        }
        if (structureCard == null) {
            structureCard = new StructureCard(dp(1));
            popupRegistry.registerLazy(structureCard::setStyle, structureCard::setStrings);
            structureCard.bind(this);
            popups.register(structureCard, PopupHost.Role.KEYBOARD,
                    structureCard::close, structureCard::isShown);
        }
        structureCard.setStyle(popupStyle);
        structureCard.open(symbols);
        popups.shown(structureCard);
        invalidate();
    }

    /** La carte de structure, null si jamais ouverte (le harnais la lit). */
    public StructureCard structureCard() {
        return structureCard;
    }

    /**
     * LA BULLE DE LA SUGGESTION D'IMPORT (la suggestion d'import du
     * rapport des popups — la bulle « Importer x.y.Z ? ») : les correctifs
     * du serveur d'import s'y surfacent (le genre du protocole y
     * distingue : {@code quickfix.import}) — la bulle vit AU-DESSUS
     * DU MOT, compacte (un candidat : le choix le pose ; plusieurs :
     * elle s'ouvre en liste). La liste vide n'ouvre rien.
     *
     * @param word        le mot non résolu, jamais null
     * @param candidates  les candidats d'import, jamais null
     */
    public void showImportPopup(String word,
            List<ImportBubbleCard.Import> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        if (importBubbleCard == null) {
            importBubbleCard = new ImportBubbleCard(dp(1));
            popupRegistry.registerLazy(importBubbleCard::setStyle, importBubbleCard::setStrings);
            importBubbleCard.bind(this);
            popups.register(importBubbleCard, PopupHost.Role.FLOATING,
                    importBubbleCard::close, importBubbleCard::isShown);
        }
        importBubbleCard.setStyle(popupStyle);
        importBubbleCard.open(word, candidates);
        popups.shown(importBubbleCard);
        invalidate();
    }

    /** La bulle de l'import, null si jamais ouverte (le harnais la lit). */
    public ImportBubbleCard importBubbleCard() {
        return importBubbleCard;
    }

    /**
     * LA DÉFINITION EN APERÇU (la définition en aperçu du rapport des popups —
     * lire la déclaration sans quitter la position) : l'en-tête
     * dit le fichier et la ligne, le corps porte les lignes de la
     * déclaration, le pied porte le bouton « Ouvrir » (le saut y
     * part). Null n'ouvre rien.
     *
     * @param definition la définition à montrer, null pour rien
     */
    public void showDefinitionPreview(PreviewCard.Preview definition) {
        if (definition == null) {
            return;
        }
        if (previewCard == null) {
            previewCard = new PreviewCard(dp(1));
            popupRegistry.registerLazy(previewCard::setStyle, previewCard::setStrings);
            previewCard.bind(this);
            popups.register(previewCard, PopupHost.Role.FLOATING,
                    previewCard::close, previewCard::isShown);
        }
        previewCard.setStyle(popupStyle);
        previewCard.open(definition);
        popups.shown(previewCard);
        invalidate();
    }

    /** La carte de l'aperçu de définition, null si jamais ouverte. */
    public PreviewCard previewCard() {
        return previewCard;
    }

    /**
     * LE FOURNISSEUR DE L'ALLER AU SYMBOLE (l'aller au symbole du
     * rapport des popups) : la façade du serveur y rend ses rangées ({@code
     * workspace/symbol}), l'hôte y rend ses fichiers — le
     * débordement n'y propose l'aller qu'à un fournisseur vivant.
     *
     * @param provider le fournisseur des rangées, null pour le ranger
     */
    public void setGotoProvider(
            java.util.function.Supplier<List<GotoCard.GotoRow>> provider) {
        gotoProvider = provider;
    }

    /**
     * L'ALLER AU SYMBOLE / FICHIER (l'aller au symbole du rapport des
     * popups) : la carte vit du FILTRE À LA FRAPPE (elle reçoit le
     * clavier — elle ne prend jamais le focus, le tampon ne bouge
     * pas), les rangées viennent des DEUX sources (les symboles de
     * l'espace de travail, les fichiers de l'hôte), le choix y
     * navigue. La liste vide n'ouvre rien.
     *
     * @param rows les rangées, jamais null
     */
    public void showGotoPopup(List<GotoCard.GotoRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        if (gotoCard == null) {
            gotoCard = new GotoCard(dp(1));
            popupRegistry.registerLazy(gotoCard::setStyle, gotoCard::setStrings);
            gotoCard.bind(this);
            popups.register(gotoCard, PopupHost.Role.KEYBOARD,
                    gotoCard::close, gotoCard::isShown);
        }
        gotoCard.setStyle(popupStyle);
        gotoCard.open(rows);
        popups.shown(gotoCard);
        invalidate();
    }

    /** La carte de l'aller au symbole, null si jamais ouverte. */
    public GotoCard gotoCard() {
        return gotoCard;
    }

    /**
     * LES FICHIERS RÉCENTS (les fichiers récents du rapport des popups) :
     * la mémoire vit chez la vue (l'hôte y pose ses documents, la
     * façade y suit les navigations), la carte y liste — les
     * fichiers d'abord, les emplacements ensuite (leur extrait s'y
     * lit), le choix y revient. La mémoire vide n'ouvre rien.
     */
    public void showRecentFilesPopup() {
        if (recentFiles.isEmpty()) {
            return;
        }
        if (recentCard == null) {
            recentCard = new RecentCard(dp(1));
            popupRegistry.registerLazy(recentCard::setStyle, recentCard::setStrings);
            recentCard.bind(this);
            popups.register(recentCard, PopupHost.Role.FLOATING,
                    recentCard::close, recentCard::isShown);
        }
        recentCard.setStyle(popupStyle);
        recentCard.open(recentFiles, android.os.SystemClock.uptimeMillis());
        popups.shown(recentCard);
        invalidate();
    }

    /** La carte des fichiers récents, null si jamais ouverte. */
    public RecentCard recentCard() {
        return recentCard;
    }

    /** LA MÉMOIRE DES RÉCENTS (le harnais la lit — l'hôte y pose). */
    public RecentFiles recentFiles() {
        return recentFiles;
    }

    /**
     * L'APERÇU DU RENOMMAGE (l'aperçu du renommage du rapport des
     * popups) : chaque occurrence vit en rangée (sa place, son
     * extrait), la case à cocher la retient ou l'ôte, le bouton «
     * Appliquer » POSE les remplacements retenus (UNE unité
     * d'annulation). La liste vide n'ouvre rien.
     *
     * @param title       le titre (« Renommer « x » en « y » »)
     * @param occurrences les occurrences du renommage, jamais null
     */
    public void showRenamePreview(String title,
            List<RenamePreviewCard.Occurrence> occurrences) {
        if (occurrences == null || occurrences.isEmpty()) {
            return;
        }
        if (renamePreviewCard == null) {
            renamePreviewCard = new RenamePreviewCard(dp(1));
            popupRegistry.registerLazy(renamePreviewCard::setStyle, renamePreviewCard::setStrings);
            renamePreviewCard.bind(this, retained -> {
                // les remplacements retenus se posent EN UNE unité
                // d'annulation (la leçon du protocole : le renommage
                // entier se défait d'un geste)
                List<jo.pigma.lsp.LspTextEdit> edits = new ArrayList<>();
                for (RenamePreviewCard.Occurrence occurrence : retained) {
                    if (occurrence != null && occurrence.edits() != null) {
                        edits.addAll(occurrence.edits());
                    }
                }
                applyTextEdits(edits);
            });
            popups.register(renamePreviewCard, PopupHost.Role.FLOATING,
                    renamePreviewCard::close, renamePreviewCard::isShown);
        }
        renamePreviewCard.setStyle(popupStyle);
        renamePreviewCard.open(title, occurrences);
        popups.shown(renamePreviewCard);
        invalidate();
    }

    /** La carte de l'aperçu du renommage, null si jamais ouverte. */
    public RenamePreviewCard renamePreviewCard() {
        return renamePreviewCard;
    }

    /**
     * L'ENTOUREMENT (l'entourer de du rapport des popups) : la SÉLECTION
     * s'entoure d'un patron — les PAIRES de signes (parenthèses,
     * accolades, crochets, guillemets) et les BLOCS du langage
     * courant (la vue sait son langage). Sans sélection : rien (le
     * rapport : « sélection de lignes »).
     */
    public void showSurroundPopup() {
        if (!hasSelection()) {
            return;
        }
        if (surroundCard == null) {
            surroundCard = new SurroundCard(dp(1));
            popupRegistry.registerLazy(surroundCard::setStyle, surroundCard::setStrings);
            surroundCard.bind(this);
            popups.register(surroundCard, PopupHost.Role.FLOATING,
                    surroundCard::close, surroundCard::isShown);
        }
        surroundCard.setStyle(popupStyle);
        surroundCard.open(editCommands.surroundChoices());
        popups.shown(surroundCard);
        invalidate();
    }

    /** La carte de l'entourage, null si jamais ouverte. */
    public SurroundCard surroundCard() {
        return surroundCard;
    }





    /**
     * LES EXTRAITS (les extraits du rapport des popups — les « live
     * templates ») : la carte liste le registre (l'abréviation, l'
     * aperçu), le choix INSCRIT le squelette au caret et POSE LE CHAMP
     * sélectionné. Le registre vide n'ouvre rien.
     */
    public void showSnippetsPopup() {
        if (snippetRegistry.snippets().isEmpty()) {
            return;
        }
        if (snippetCard == null) {
            snippetCard = new SnippetCard(dp(1));
            popupRegistry.registerLazy(snippetCard::setStyle, snippetCard::setStrings);
            snippetCard.bind(this, this::insertSnippet);
            popups.register(snippetCard, PopupHost.Role.FLOATING,
                    snippetCard::close, snippetCard::isShown);
        }
        snippetCard.setStyle(popupStyle);
        snippetCard.open(snippetRegistry.snippets());
        popups.shown(snippetCard);
        invalidate();
    }

    /** La carte des extraits, null si jamais ouverte. */
    public SnippetCard snippetCard() {
        return snippetCard;
    }

    /** LE REGISTRE DES EXTRAITS (l'hôte y pose ses squelettes). */
    public SnippetRegistry snippetRegistry() {
        return snippetRegistry;
    }


    /**
     * Ouvre le SÉLECTEUR DE COULEUR au littéral du caret (la leçon
     * de la référence : son picker s'ouvre sur le littéral, la teinte y
     * vit sous le doigt, l'application remplace le littéral EN
     * PLACE — sa largeur en chiffres tient) : #RGB, #RGBA, #RRGGBB
     * ou #RRGGBBAA se lit au caret, le pick repose la couleur au
     * même format. Sans littéral au caret : la carte ne s'ouvre pas.
     */
    public void openColorPickerAtCaret() {
        int caret = Math.min(selection.caret(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        // les bornes du littéral : le dièse étendu, les chiffres
        // hexadécimaux qui le suivent
        int start = caret;
        while (start > lineStart && isHexDigit(buffer.charAt(start - 1))) {
            start--;
        }
        if (start > lineStart && buffer.charAt(start - 1) == '#') {
            start--;
        }
        int end = caret;
        while (end < lineEnd && isHexDigit(buffer.charAt(end))) {
            end++;
        }
        int digits = end - start - 1;
        if (start >= lineEnd || buffer.charAt(start) != '#'
                || (digits != 3 && digits != 4 && digits != 6 && digits != 8)) {
            return;
        }
        String literal = buffer.getText(start, end).toString();
        int color;
        try {
            color = (int) Long.parseLong(
                    literal.substring(1), 16);
        } catch (NumberFormatException error) {
            return;
        }
        final int literalStart = start;
        final int literalEnd = end;
        final int literalDigits = digits;
        final long literalRevision = buffer.getRevision();
        colorPickerCard.open(color, literalDigits, picked -> {
            // le littéral se remplace EN PLACE (sa largeur tient : la
            // forme courte quantifie au nibble — la leçon de la
            // référence) — SA révision se relit : le document a pu
            // bouger depuis l'ouverture (une annulation, une autre
            // frappe) ; l'ancienne plage ne vaut plus rien (le
            // harnais l'a épinglé : checkRange levait) — le littéral
            // se RETROUVE au caret au moment d'appliquer
            int freshStart = literalStart;
            int freshEnd = literalEnd;
            if (buffer.getRevision() != literalRevision) {
                int caretNow = Math.min(selection.caret(), buffer.length());
                int found = buffer.getText(
                        Math.max(0, caretNow - 32), caretNow).toString().lastIndexOf('#');
                if (found < 0) {
                    return;
                }
                freshStart = Math.max(0, caretNow - 32) + found;
                freshEnd = Math.min(buffer.length(), freshStart + 1 + literalDigits);
                if (freshEnd - freshStart != 1 + literalDigits) {
                    return;
                }
            }
            String fresh = ColorPickerCard.format(picked, literalDigits);
            pendingEditLabel = "couleur";
            editCommands.applyEdit(freshStart, freshEnd, fresh);
        });
        // L'EXCLUSION MUTUELLE : le sélecteur devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        popups.shown(colorPickerCard);
        invalidate();
    }

    /**
     * Le doigt sur un LITTÉRAL DE COULEUR (le tap du texte y passe
     * après le souligné du diagnostic) : le curseur s'y pose et le
     * sélecteur s'ouvre — la leçon de la référence : son picker s'ouvre au
     * littéral touché.
     *
     * @param offset le tap le plus proche du doigt
     * @return vrai quand un littéral a pris le geste
     */
    private boolean openColorPickerAtTap(int offset) {
        int caret = Math.min(offset, buffer.length());
        int line = buffer.lineOfOffset(caret);
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        // le littéral sous le doigt : le dièse et ses chiffres
        int start = caret;
        while (start > lineStart && isHexDigit(buffer.charAt(start - 1))) {
            start--;
        }
        boolean onHash = start > lineStart && buffer.charAt(start - 1) == '#';
        if (onHash) {
            start--;
        }
        int end = caret;
        while (end < lineEnd && isHexDigit(buffer.charAt(end))) {
            end++;
        }
        int digits = end - start - 1;
        if (!onHash || (digits != 3 && digits != 4 && digits != 6 && digits != 8)) {
            return false;
        }
        // le curseur se pose DANS le littéral (le picker s'y ancre),
        // le clavier ne s'y ouvre pas
        caretViewport.caretTo(start + 1);
        openColorPickerAtCaret();
        return colorPickerCard.isShown();
    }

    /** Le caractère est-il un chiffre hexadécimal. */
    private static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    /** La carte du sélecteur de couleur (le harnais la lit). */
    public ColorPickerCard colorPickerCard() {
        return colorPickerCard;
    }

    /**
     * Restaure une version passée : la PLAGE EXACTE d'avant le geste
     * reprend son texte d'alors (B7 — plus d'écrasement d'une autre
     * ligne par un numéro décalé : la plage vit en décalages du
     * document, bornée à sa longueur présente). La restauration
     * s'enregistre à son tour (elle se défait comme elle s'est
     * faite — une unité d'annulation).
     *
     * @param version la version à restaurer, jamais null
     */
    public void restoreHistoryVersion(LocalHistory.Version version) {
        if (version == null) {
            return;
        }
        int start = Math.min(version.start(), buffer.length());
        int end = Math.min(version.end(), buffer.length());
        if (end < start) {
            end = start;
        }
        pendingEditLabel = "restauration";
        editCommands.applyEdit(start, end, version.before());
    }

    /**
     * Coupe la sélection : copie puis remplace par le vide (la barre
     * de sélection y porte sa pastille).
     */
    public void cutSelection() {
        if (!hasSelection()) {
            return;
        }
        editCommands.copySelection();
        editCommands.applyEdit(selectionStart(), selectionEnd(), "");
    }

    /** Range la sélection (le curseur seul demeure). */
    private void clearSelection() {
        selection.setAnchor(-1);
        // les cartes ancrées au CARET se rangent avec la sélection
        // qu'elles regardaient (usages, sélecteur de couleur) — le
        // doigt qui reprend le texte ne doit pas tomber dessus ; le
        // gestionnaire les range (l'exclusion des FLOTTANTES y vit)
        popups.dismiss(usageCard);
        popups.dismiss(colorPickerCard);
        invalidate();
    }

    /** Pose le texte au presse-papiers du système, tronqué au plafond. */
    private void placeClipboard(String label, CharSequence text) {
        Object service = getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (!(service instanceof ClipboardManager manager)) {
            return;
        }
        String bounded = text.length() > MAX_CLIPBOARD_CHARS
                ? text.toString().substring(0, MAX_CLIPBOARD_CHARS)
                : text.toString();
        manager.setPrimaryClip(ClipData.newPlainText(label, bounded));
        // la copie se pose à L'HISTORIQUE (l'historique du presse-papiers — « Coller depuis
        // l'historique ») : la plus récente au sommet, la même chaîne
        // consécutive ne se duplique pas, le plafond tient
        clipboardHistory.record(bounded,
                android.os.SystemClock.uptimeMillis());
    }

    /**
     * Le texte du presse-papiers du système, ou null (vide, ou pas du
     * texte).
     */
    private String clipboardText() {
        Object service = getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (!(service instanceof ClipboardManager manager)) {
            return null;
        }
        ClipData clip = manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0
                ? null : clip.getItemAt(0).getText();
        return text == null || text.length() == 0 ? null : text.toString();
    }

    /**
     * Le presse-papiers porte-t-il du texte ? La sonde s'amortit —
     * la lecture traverse la frontière du système, la barre ne la
     * paie pas à chaque trame (à la pose, aux actions de copie, et
     * par intervalle court pendant qu'elle vit).
     */
    private boolean clipboardHasText() {
        if (clipboardProbeFrame < 0
                || frameCount - clipboardProbeFrame > 15) {
            clipboardProbeFrame = frameCount;
            clipboardHasText = clipboardText() != null;
        }
        return clipboardHasText;
    }

    /**
     * Le bord haut de la sélection en pixels de vue (sa première
     * ligne visible — les plis ne la déplacent pas).
     */
    private float selectionTopPx() {
        int line = buffer.lineOfOffset(Math.min(selectionStart(), selectionEnd()));
        return getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
    }

    /**
     * Le bord bas de la sélection en pixels de vue (sa dernière
     * ligne, la hauteur comprise).
     */
    private float selectionBottomPx() {
        int end = Math.max(selectionStart(), selectionEnd());
        int line = buffer.lineOfOffset(Math.min(end, buffer.length()));
        return getPaddingTop() + (visibleIndexOf(line) + 1) * lineHeight - scrollY;
    }

    /**
     * Le centre horizontal de la sélection en pixels de vue : le
     * milieu de son étendue sur sa première ligne (le mot centré,
     * la sélection large ramène au milieu de la ligne).
     */
    private float selectionCenterX() {
        int start = Math.min(selectionStart(), selectionEnd());
        int end = Math.max(selectionStart(), selectionEnd());
        int line = buffer.lineOfOffset(start);
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        int from = Math.max(start, lineStart) - lineStart;
        int to = Math.min(end, lineEnd) - lineStart;
        return getPaddingLeft() + (from + to) / 2.0f * charWidth;
    }

    /**
     * LA CARTE DE RETOUR d'un changement : au bord de la gouttière, à
     * la première ligne VISIBLE de son étirement. Elle se peint HORS de
     * la barre de sélection (elle y vivait derrière le retour anticipé
     * « aucune barre » : sans sélection la carte ne s'affichait jamais)
     * et suit le défilement tant qu'elle vit.
     */
    private void drawRevertCard(Canvas canvas) {
        if (!revertCard.isShown() || revertCard.change() == null
                || buffer.getLineCount() <= 0) {
            return;
        }
        int lastLine = buffer.getLineCount() - 1;
        int from = Math.max(0, Math.min(revertCard.change().newStart(), lastLine));
        int to = Math.max(from, Math.min(revertCard.change().newEnd() - 1, lastLine));
        float revertTop = getPaddingTop()
                + visibleIndexOf(from) * lineHeight - scrollY;
        float revertBottom = getPaddingTop()
                + (visibleIndexOf(to) + 1) * lineHeight - scrollY;
        revertCard.draw(canvas, revertTop, revertBottom, getPaddingLeft(),
                popupMetrics());
    }

    /**
     * La barre de sélection, sa carte de débordement et sa carte
     * d'historique, par-dessus tout : posées sur la sélection,
     * re-posées à chaque trame — la sélection bouge, les cartes la
     * suivent.
     */
    private void drawSelectionBar(Canvas canvas) {
        drawRevertCard(canvas);
        if (!selectionBar.isShown() && !overflowCard.isShown()
                && !historyCard.isShown()) {
            return;
        }
        float top = selectionTopPx();
        float bottom = selectionBottomPx();
        float centerX = selectionCenterX();
        if (historyCard.isShown()) {
            historyCard.draw(canvas, selectionBar.poseY(), bottom, centerX,
                    popupMetrics());
        }
        if (overflowCard.isShown()) {
            overflowCard.draw(canvas, selectionBar.poseY(), bottom, centerX,
                    popupMetrics());
        }
        selectionBar.draw(canvas, top, bottom, centerX, popupMetrics());
    }


    /**
     * Ralentit l'analyse (l'index de symboles et les diagnostics) : au
     * plus une passe par tranche de 300 ms — la frappe ne paie jamais
     * l'index, les trames tiennent leur budget. La première
     * construction non plus : le relevé 8 a mesuré 108 ms de trame —
     * la passe forçait le lexage du gros fichier entier dans le dessin
     * d'ouverture (le garde-fou des 300 ms ne couvrait que les
     * reconstructions). Désormais l'analyse attend que le fond ait
     * rempli le document, et se construit par tranches POSTÉES —
     * jamais dans une trame.
     */
    private void refreshAnalysis() {
        if (analysisSuspended) {
            // les documents ne sont pas ceux du texte courant (changement
            // de document en cours) : aucune passe ne part sur ce mélange
            return;
        }
        if (indexBuilder == null && symbolIndex != null
                && buffer.getRevision() == analysisRevision) {
            return;
        }
        if (syntax.lexedLineCount() < syntax.lineCount()) {
            // le fond n'a pas fini : forcer le lexage restant ici
            // reviendrait à le payer dans la trame
            return;
        }
        long now = System.nanoTime();
        if (now - lastAnalysisStartNanos < 300_000_000L) {
            return;
        }
        if (indexBuilder != null) {
            // une passe court déjà (ses tranches s'enchaînent seules)
            return;
        }
        indexBuilder = new SymbolIndex.Builder(buffer, syntax, structure,
                new JavaDeclarations());
        diagnosticsBuilder = new DiagnosticsDocument.Builder(buffer, syntax, structure);
        analysisPendingLine = 0;
        analysisBuildRevision = buffer.getRevision();
        lastAnalysisStartNanos = now;
        postAnalysisSlice();
    }

    /** Une tranche de l'analyse, postée : la trame qui la déclenche ne la paie pas. */
    private void postAnalysisSlice() {
        post(() -> {
            if (indexBuilder == null) {
                // abandonnée (changement de langage) : rien à avancer
                return;
            }
            int from = analysisPendingLine;
            int to = Math.min(from + ANALYSIS_SLICE_LINES, syntax.lineCount());
            indexBuilder.addLines(from, to);
            diagnosticsBuilder.addLines(from, to);
            analysisPendingLine = to;
            if (to < syntax.lineCount()) {
                postAnalysisSlice();
            } else if (buffer.getRevision() == analysisBuildRevision) {
                // la passe est close à la révision qui l'a lancée ; une
                // édition passée au milieu l'abandonne — le ralenti
                // reprendra, l'ancien index reste une indication
                symbolIndex = indexBuilder.build();
                diagnostics = diagnosticsBuilder.build();
                analysisRevision = analysisBuildRevision;
                lastAnalysisNanos = System.nanoTime();
                indexBuilder = null;
                diagnosticsBuilder = null;
                invalidate();
                if (analysisListener != null) {
                    analysisListener.run();
                }
            } else {
                indexBuilder = null;
                diagnosticsBuilder = null;
            }
        });
    }

    /**
     * Point d'entrée de l'hôte : la même passe ralentie que la trame,
     * jamais bloquante — le panneau cadence l'arrivée des symboles et
     * des diagnostics quand l'éditeur ne se redessine pas.
     */
    public void ensureAnalysis() {
        refreshAnalysis();
    }

    /** La passe d'analyse a-t-elle rattrapé la révision courante ?
     * (l'hôte qui vérifie les diagnostics d'après une pose y attend
     * le rattrapage — une passe périmée ne dirait rien de la zone
     * posée).
     *
     * @return vrai quand les diagnostics lus sont à jour
     */
    public boolean analysisSettled() {
        return diagnostics != null
                && analysisRevision == buffer.getRevision();
    }

    /**
     * L'écouteur de la PASSE D'ANALYSE CLOSE : la passe qui vient de
     * rattraper la révision y dit son mot (l'hôte qui vérifie les
     * diagnostics d'après une pose — le contrôle des erreurs nées
     * de l'assistant y attend la passe, la cadence ralentie la
     * retient : le sondage y serait faux). Un seul écouteur vit —
     * le dernier posé.
     *
     * @param listener l'écouteur, null pour le ranger
     */
    public void setAnalysisListener(Runnable listener) {
        analysisListener = listener;
    }

    // LE TEXTE FANTÔME (B4) — la complétion en ligne

    /**
     * LE FANTÔME S'ARME (B4) : désactivé par défaut — l'hôte l'arme
     * quand son moteur déclare INLINE_COMPLETION (la façade de
     * l'assistant y veille). Sans lui, aucune proposition ne naît :
     * la frappe ne déclenche rien.
     *
     * @param enabled le fantôme vit-il à l'œil de l'hôte ?
     */
    public void setGhostTextEnabled(boolean enabled) {
        ghostEnabled = enabled;
        if (!enabled) {
            dismissGhost();
        }
    }

    /** Le fantôme vit-il à l'œil de l'hôte ? (désactivé par défaut). */
    public boolean isGhostTextEnabled() {
        return ghostEnabled;
    }

    /** Le drapeau de l'annonce de l'assistant (sa popup porte SA
     * voix — la documentation garde la sienne). */
    private boolean assistantAnnounced;

    /**
     * La temporisation du fantôme (le plan B4 la veut entre 300 et
     * 500 ms — l'hôte la règle à sa main : la frappe déclenche la
     * question après elle).
     *
     * @param millis la temporisation, en millisecondes
     */
    public void setGhostTimeoutMs(long millis) {
        ghost.setTimeoutMs(millis);
    }

    /**
     * Branche l'écouteur des suggestions (l'assistant y branche son
     * moteur — null : personne n'écoute, le fantôme ne naît pas).
     *
     * @param listener l'écouteur, ou null
     */
    public void setGhostListener(GhostListener listener) {
        ghostListener = listener;
    }

    /**
     * LA RÉPONSE DU FANTÔME : la proposition arrive — elle ne vit
     * QUE si le texte n'a pas bougé (la machine l'éprouve à la
     * révision et à la position du départ) ; la proposition qui
     * vit s'ANNONCE (le service qui parle dit « suggestion
     * disponible ») et la trame suivante la peint au caret.
     *
     * @param proposed la proposition (le texte à deviner au caret)
     * @param revision la révision du tampon au départ
     * @param offset   la position du curseur au départ
     * @return vrai quand le fantôme vit
     */
    public boolean showGhostText(String proposed, int revision, int offset) {
        if (!ghost.answered(proposed, revision, offset)) {
            return false;
        }
        ghostText = proposed;
        ghostRevision = revision;
        ghostOffset = offset;
        announceForAccessibility(popupStrings.aiGhostReady());
        invalidate();
        return true;
    }

    /** Le fantôme se range (la réponse muette, la panne, le
     * débranchement — le vol vivant se coupe). */
    public void dismissGhost() {
        if (ghost.masked() && ghostListener != null) {
            ghostListener.ghostCancel();
        }
        ghostText = "";
        invalidate();
    }

    /** Le texte du fantôme affiché (vide : aucun — le harnais le lit). */
    public String ghostText() {
        return ghost.isShown() ? ghostText : "";
    }

    /** La phase du fantôme (le harnais la lit). */
    public GhostTextState.Phase ghostPhase() {
        return ghost.phase();
    }

    /**
     * TOUT ACCEPTER (la touche TAB) : la proposition entière se pose
     * au caret par UNE unité d'annulation — jamais écrite au tampon
     * avant l'acceptation.
     *
     * @return vrai quand une proposition vivait
     */
    public boolean acceptGhostText() {
        String all = ghost.takeAll();
        if (all.isEmpty()) {
            return false;
        }
        poseGhost(all);
        return true;
    }

    /**
     * LE MOT SUIVANT (le balayage court à droite) : le premier mot
     * de la proposition se pose (son espace suit), le RESTE demeure
     * au caret — chaque mot SA transaction.
     *
     * @return vrai quand un mot se posa
     */
    public boolean acceptGhostWord() {
        String word = ghost.takeWord();
        if (word.isEmpty()) {
            return false;
        }
        poseGhost(word);
        return true;
    }

    /** Le fantôme se rejette (le balayage à gauche — la proposition
     * meurt, le tampon n'a jamais bougé). */
    public void rejectGhostText() {
        ghost.masked();
        ghostText = "";
        invalidate();
    }

    /**
     * La pose d'une part du fantôme : UNE unité d'annulation, le
     * reste (s'il vit) se ré-ancre à la position neuve — sa propre
     * frappe ne re-déclenche pas l'attente (le fantôme garde son
     * mot posé).
     *
     * @param part la part posée (un mot ou tout)
     */
    private void poseGhost(String part) {
        int at = Math.min(ghostOffset < 0 ? selection.caret() : ghostOffset,
                buffer.length());
        ghostApplying = true;
        try {
            editCommands.applyEdit(at, at, part);
        } finally {
            ghostApplying = false;
        }
        // le reste se ré-ancre : la position avance de la part posée,
        // la révision dit le texte neuf
        ghostOffset = Math.min(at + part.length(), buffer.length());
        ghostRevision = buffer.getRevision();
        ghostText = ghost.text();
        invalidate();
    }

    /**
     * LA FRAPPE ARME L'ATTENTE : le vol vivant se coupe (une seule
     * demande en vol — la frappe suivante l'emporte), la
     * temporisation se (ré)arme, son échéance part à la file.
     */
    private void ghostTyped() {
        if (!ghostEnabled) {
            return;
        }
        if (ghost.typed() && ghostListener != null) {
            ghostListener.ghostCancel();
        }
        removeCallbacks(ghostTimeout);
        postDelayed(ghostTimeout, ghost.timeoutMs());
    }

    /**
     * L'ATTENTE A ÉCHU : la demande part SI le fantôme vit à l'œil
     * de l'hôte et que rien ne le masque — l'écouteur qui décline
     * range le fantôme (un moteur muet n'interroge pas).
     */
    private void ghostTimeoutFired() {
        if (!ghost.timeoutReached()) {
            // l'échéance court encore (la file l'a jouée avant l'horloge) :
            // elle se repose pour son reste
            postDelayed(ghostTimeout, Math.max(1L, ghost.remainingMs()));
            return;
        }
        if (ghostListener == null || !ghostEnabled || ghostMaskedNow()) {
            ghost.masked();
            return;
        }
        int caret = Math.min(selection.caret(), buffer.length());
        ghost.flew(buffer.getRevision(), caret);
        if (!ghostListener.ghostSuggest(caret, buffer.getRevision())) {
            ghost.masked();
        }
    }

    /**
     * Le MASQUAGE OBLIGATOIRE (le plan B4) : la carte de complétion
     * ouverte, la composition IME en cours, une sélection vivante,
     * la ligne repliée, l'éditeur figé — le fantôme ne se montre
     * jamais dans ces états.
     *
     * @return vrai quand le fantôme se masque
     */
    private boolean ghostMaskedNow() {
        if (!isEnabled()) {
            return true;
        }
        if (hasSelection() || composingStart >= 0) {
            return true;
        }
        if (completionCard != null && completionCard.isShown()) {
            return true;
        }
        int line = buffer.lineOfOffset(
                Math.min(selection.caret(), buffer.length()));
        return isHidden(line);
    }

    /**
     * LE FANTÔME SE PEINT (B4) : au caret, APRÈS le texte — la
     * première ligne y suit le curseur, les suivantes vivent aux
     * lignes d'après (la proposition multi-lignes s'y devine
     * entière). Les masques s'y éprouvent à CHAQUE trame (un texte
     * qui bouge, un curseur qui bouge, un état qui masque : le
     * fantôme meurt — sa proposition parlait du texte d'avant).
     *
     * @param canvas le canevas de la vue (la translation du défilement y vit)
     */
    private void drawGhostText(Canvas canvas) {
        if (!ghost.isShown()) {
            return;
        }
        if (buffer.getRevision() != ghostRevision
                || selection.caret() != ghostOffset
                || ghostMaskedNow()) {
            // la proposition parlait du texte d'avant : elle meurt
            ghost.masked();
            ghostText = "";
            return;
        }
        int line = buffer.lineOfOffset(Math.min(ghostOffset, buffer.length()));
        if (line < firstVisibleLine() || line > lastVisibleLine()) {
            return;
        }
        int column = ghostOffset - buffer.getLineStart(line);
        float x = getPaddingLeft() + column * charWidth + caretWidth;
        float baseline = lineBaseline(line);
        String[] lines = ghostText.split("\n", -1);
        for (int at = 0; at < lines.length; at++) {
            float lineTop = getPaddingTop()
                    + visibleIndexOf(line) * lineHeight - scrollY
                    + at * lineHeight;
            if (lineTop > getHeight()) {
                break; // la proposition se coupe à la fenêtre
            }
            float lineX = at == 0 ? x : getPaddingLeft();
            canvas.drawText(lines[at], lineX, baseline + at * lineHeight,
                    ghostPaint);
        }
    }

    /**
     * Les soulignés de diagnostic de la fenêtre visible : un trait rouge
     * sous chaque signe mésapparié — uniquement quand la passe est à la
     * révision courante (un souligné périmé serait mal placé).
     */
    /**
     * Les diagnostics du SERVEUR de langage se posent (§3.3 du
     * rapport : « les diagnostics du serveur ne dessinent aucun
     * squiggle ») : les plages du protocole, converties au tampon
     * courant, se peignent en âmes ondulées sous leurs lignes —
     * l'ERREUR en rouge, l'AVERTISSEMENT en ambre, l'INFORMATION en
     * bleu discret ; les plages MULTI-LIGNES se soulignent de leur
     * première à leur dernière ligne. La façade LspEditor y branche
     * son écouteur automatiquement ; l'hôte direct y pose aussi.
     *
     * @param fresh les diagnostics du protocole, null vide la liste
     */
    public void setServerDiagnostics(
            List<jo.pigma.lsp.LspDiagnostic> fresh) {
        serverDiagnostics = fresh == null ? List.of() : List.copyOf(fresh);
        // postInvalidate : la publication arrive sur LE FIL DU LECTEUR du
        // protocole — View.invalidate() y est interdit (le crash du
        // terrain : « plusieurs diagnostics publiés, l'application
        // bugue », le fil de lecture tuait l'app à chaque publication) ;
        // postInvalidate est LA voie fil-sûre, le champ volatile porte
        // la liste à la trame suivante
        postInvalidate();
    }


    /**
     * La couleur de l'âme ondulée selon la sévérité du protocole :
     * 1 l'erreur (rouge), 2 l'avertissement (ambre), le reste
     * l'information (bleu discret).
     */
    private static int squiggleColorOf(int severity) {
        return switch (severity) {
            case 1 -> 0xFFFF3B30;
            case 2 -> 0xFFFF9500;
            case 3 -> 0xFF007AFF;
            default -> 0xFF8E8E93;
        };
    }

    private void drawDiagnostics(Canvas canvas, int first, int last, int count) {
        // LES ÂMES ONDULÉES DU SERVEUR (§3.3 du rapport) : chaque
        // plage du protocole se souligne de sa première à sa
        // dernière ligne — la couleur y suit la sévérité
        for (jo.pigma.lsp.LspDiagnostic diagnostic : serverDiagnostics) {
            int start = Math.min(diagnostic.range().start().toOffset(buffer),
                    buffer.length());
            int end = Math.min(Math.max(diagnostic.range().end()
                    .toOffset(buffer), start), buffer.length());
            if (end <= start) {
                end = Math.min(start + 1, buffer.length());
            }
            int firstLine = buffer.lineOfOffset(start);
            int lastLine = buffer.lineOfOffset(Math.min(end,
                    Math.max(0, buffer.length() - 1)));
            for (int line = Math.max(firstLine, first);
                    line <= Math.min(lastLine, last); line++) {
                if (isHidden(line)) {
                    continue;
                }
                int lineStart = buffer.getLineStart(line);
                int lineEnd = buffer.getLineEnd(line);
                int from = Math.max(start, lineStart) - lineStart;
                int to = Math.min(Math.max(end - 1, start), lineEnd - 1)
                        - lineStart + 1;
                if (to <= from) {
                    to = from + 1;
                }
                float baseline = lineBaseline(line);
                float x1 = getPaddingLeft() + from * charWidth - scrollX;
                float x2 = getPaddingLeft() + to * charWidth - scrollX;
                overlayPainter.drawSquiggle(canvas, x1, x2, baseline,
                        squiggleColorOf(diagnostic.severity()));
            }
        }
        if (diagnostics == null || analysisRevision != buffer.getRevision()) {
            return;
        }
        for (DiagnosticsDocument.Diagnostic diagnostic
                : diagnostics.betweenLines(first, last)) {
            int line = buffer.lineOfOffset(Math.min(diagnostic.start(),
                    Math.max(0, buffer.length() - 1)));
            if (line < first || line > last || isHidden(line)) {
                continue;
            }
            int column = diagnostic.start() - buffer.getLineStart(line);
            float baseline = lineBaseline(line);
            // le souligné du diagnostic se décale du texte : la
            // colonne vit dans le corps défilant, le scrollX y
            // s'applique (le dessin se fait hors translation)
            float x = getPaddingLeft() + column * charWidth - scrollX;
            canvas.drawLine(x, baseline + dp(3), x + charWidth, baseline + dp(3),
                    diagnosticPaint);
        }
    }

    /**
     * La carte de signature : l'aide aux paramètres au caret — la
     * pose se recalcule au dessin, le caret la suit.
     */
    private void drawSignatureCard(Canvas canvas) {
        signatureCard.draw(canvas, popupMetrics());
    }

    /**
     * La carte de diagnostic : les erreurs et avertissements de la
     * ligne ancrée — posée sous la ligne (au-dessus sans la place),
     * bornée aux murs.
     */
    private void drawDiagnosticCard(Canvas canvas) {
        if (!diagnosticCard.isShown()) {
            return;
        }
        int line = Math.min(diagnosticCard.line(),
                Math.max(0, buffer.getLineCount() - 1));
        float top = getPaddingTop()
                + visibleIndexOf(line) * lineHeight - scrollY;
        diagnosticCard.draw(canvas, top, top + lineHeight, popupMetrics());
    }

    /**
     * La carte d'actions rapides : l'ampoule de la gouttière y ouvre
     * les actions de la ligne ancrée — posée sous la ligne
     * (au-dessus sans la place), bornée aux murs.
     */
    private void drawQuickActionCard(Canvas canvas) {
        if (!quickActionCard.isShown()) {
            return;
        }
        int line = Math.min(quickActionCard.line(),
                Math.max(0, buffer.getLineCount() - 1));
        float top = getPaddingTop()
                + visibleIndexOf(line) * lineHeight - scrollY;
        quickActionCard.draw(canvas, top, top + lineHeight, popupMetrics());
    }

    /**
     * La carte de complétion : les candidats du mot courant en rangées
     * verticales au caret — la pose se recalcule au dessin, le caret la
     * suit (le clavier délégué y navigue, le doigt y insère).
     */
    private void drawCompletionCard(Canvas canvas) {
        completionCard.draw(canvas, popupMetrics());
    }




    /**
     * Les candidats courants de la carte (le harnais les vérifie, l'hôte
     * peut les afficher ailleurs).
     *
     * @return les candidats du mot courant, jamais {@code null}
     */
    public List<String> suggestions() {
        return completionCard.words();
    }

    /**
     * La carte de complétion (null si jamais montrée — la carte naît à
     * la construction, le harnais la lit).
     *
     * @return la carte de complétion au caret
     */
    public CompletionCard completionCard() {
        return completionCard;
    }

    /**
     * L'index courant (le panneau lit ses tailles).
     *
     * @return le nombre de déclarations, ou 0 sans index
     */
    public int symbolCount() {
        return symbolIndex == null ? 0 : symbolIndex.symbols().size();
    }

    /**
     * Les mots distincts de l'index courant (le panneau le lit).
     *
     * @return le nombre de mots connus
     */
    public int wordCount() {
        return symbolIndex == null ? 0 : symbolIndex.wordCount();
    }

    /**
     * Les diagnostics courants (le panneau le lit, le harnais le vérifie).
     *
     * @return le nombre de diagnostics
     */
    public int diagnosticCount() {
        return diagnostics == null ? 0 : diagnostics.diagnostics().size();
    }

    /**
     * L'entrée de diagnostic lisible par l'hôte : la ligne, la
     * plage, le message — le panneau « Problèmes » de l'hôte s'y
     * branche (la demande P3 du filet : l'API complète, au-delà du
     * compteur).
     */
    public record DiagnosticEntry(int line, int start, int end,
            String message) {
    }

    /**
     * Les entrées de diagnostic du document, dans l'ordre du
     * document (la ligne de chacune, sa plage, son message) —
     * l'hôte y bâtit son panneau sans re-analyser à son compte.
     *
     * @return les entrées, vide sans diagnostic
     */
    public List<DiagnosticEntry> diagnosticEntries() {
        if (diagnostics == null) {
            return List.of();
        }
        List<DiagnosticEntry> entries = new java.util.ArrayList<>();
        for (DiagnosticsDocument.Diagnostic diagnostic
                : diagnostics.diagnostics()) {
            entries.add(new DiagnosticEntry(
                    buffer.lineOfOffset(diagnostic.start()),
                    diagnostic.start(), diagnostic.end(),
                    diagnostic.message()));
        }
        return entries;
    }

    /**
     * La composition IME vit-elle au caret ? L'hôte la distingue du
     * texte fantôme sans creuser (la demande P3 du filet : « Ghost
     * text à travers la couture IME » — le fantôme se lit par
     * {@link #ghostText()}).
     *
     * @return vrai pendant la composition du clavier
     */
    public boolean isComposing() {
        return composingStart >= 0;
    }

    /** « non déposé » — le récit d'une ligne sans ligne sous elle (la localisation de l'hôte peut le poser). */
    private String blameUncommittedWord = "non déposé";

    /** « Avant » — l'en-tête d'un étirement qui avait des lignes. */
    private String revertBeforeWord = "Avant";

    /** « Ajouté » — l'en-tête d'un ajout pur (l'avant est vide). */
    private String revertAddedWord = "Ajouté";

    /** « Restaurer » — la pastille du retour. */
    private String revertRestoreWord = "Restaurer";

    /**
     * LES MOTS PROPRES DE LA VUE se posent par l'hôte (sa
     * localisation — la demande du filet : le « non déposé » du
     * blame en ligne et les trois mots de la carte de retour). Un
     * mot null garde le sien (le français actuel).
     *
     * @param blameUncommitted « non déposé » (le blame en ligne)
     * @param revertBefore     « Avant » (l'en-tête de l'avant)
     * @param revertAdded      « Ajouté » (l'en-tête de l'ajout pur)
     * @param revertRestore    « Restaurer » (la pastille du retour)
     */
    public void setOwnWords(String blameUncommitted, String revertBefore,
            String revertAdded, String revertRestore) {
        if (blameUncommitted != null) {
            blameUncommittedWord = blameUncommitted;
        }
        if (revertBefore != null) {
            revertBeforeWord = revertBefore;
        }
        if (revertAdded != null) {
            revertAddedWord = revertAdded;
        }
        if (revertRestore != null) {
            revertRestoreWord = revertRestore;
        }
        revertCard.setStrings(revertBeforeWord, revertAddedWord,
                revertRestoreWord);
        invalidate();
    }

    // ------------------------------------------------------------ interne

    private void drawComposeUnderline(Canvas canvas, int line, int start, int end, float baseline) {
        int from = Math.max(composingStart, start);
        int to = Math.min(composingEnd, end);
        if (to <= from) {
            return;
        }
        painter.drawComposeUnderline(canvas, from - start, to - start,
                getPaddingLeft(), baseline);
    }

    /**
     * LE BLAME EN LIGNE : le récit du dépôt (l'auteur, l'âge, le
     * geste) se lit à la fin de la ligne où le caret REPOSE — 450 ms
     * sans bouger (la marche du code ne le fait pas clignoter), la
     * sélection le range. Une ligne DANS un étirement de changement
     * n'a pas de ligne sous elle : le « non déposé » s'y lit. La
     * ligne coupée par le repli doux ne le porte pas (sa fin
     * visuelle n'est pas la fin de sa ligne).
     */
    private void drawInlineBlame(Canvas canvas) {
        if (blameProvider == null || changeBase == null || hasSelection()) {
            blameShownLine = -1;
            return;
        }
        int line = caretLine();
        if (line != blameTrackedLine) {
            blameTrackedLine = line;
            blameShownLine = -1;
            removeCallbacks(blameRest);
            postDelayed(blameRest, 450);
        }
        if (blameShownLine < 0 || blameShownLine != line
                || line < firstVisibleLine() || line > lastVisibleLine()
                || isHidden(line)) {
            return;
        }
        // la ligne coupée ne porte pas de fin unique — le récit y
        // attendrait sa dernière rangée
        if (softWrap && wrapModel.rowsOf(line) > 1) {
            return;
        }
        int baseLine = LineDiffer.baseLineOf(changeStretches, line);
        String text = baseLine < 0 ? blameUncommittedWord
                : blameProvider.blameOf(baseLine);
        if (text == null || text.isEmpty()) {
            return;
        }
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        LinePlan plan = renderCache.frame(line, syntax.lineTokens(line),
                fusionLabel(line),
                () -> buffer.getText(lineStart, lineEnd), this::bakeLine);
        String[] pieces = plan.texts();
        if (pieces.length == 0) {
            return;
        }
        float[] xs = plan.xs();
        float endX = getPaddingLeft() + xs[xs.length - 1]
                + textPaint.measureText(pieces[pieces.length - 1])
                - scrollX + dp(24);
        canvas.drawText(text, endX, lineBaseline(line), blamePaint);
    }




    /**
     * La loupe de précision : pendant le traînement d'une poignée OU du
     * traîné-déposé, la ligne de la borne traînée (du point de dépôt)
     * se redessine agrandie au-dessus du doigt — la colonne exacte se
     * lit, le doigt ne la cache pas. Le contenu se peint sous
     * homothétie dans une fenêtre découpée (la teinte de sélection, les
     * jetons, le curseur — la borne traînée EST le curseur, le point
     * de dépôt aussi), le cadre arrondi la borne par-dessus ; la loupe
     * ne vit que le temps du traînement.
     */
    private void drawLoupe(Canvas canvas) {
        if (!touch.isHandleDragging() && !touch.isTextDragging()) {
            return;
        }
        if (touch.isTextDragging() && touch.dropOffset() < 0) {
            return;
        }
        int offset = Math.min(
                touch.isTextDragging() ? touch.dropOffset() : selection.caret(),
                buffer.length());
        int line = buffer.lineOfOffset(offset);
        if (isHidden(line)) {
            return;
        }
        int lineStart = buffer.getLineStart(line);
        int column = offset - lineStart;
        // la loupe se centre sur la borne (le contenu suit), fuit le
        // doigt en hauteur (le doigt cache la ligne, jamais la loupe)
        float centerX = getPaddingLeft() + column * charWidth - scrollX;
        float lineTop = getPaddingTop() + visibleIndexOf(line) * lineHeight - scrollY;
        float width = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(),
                dp(160));
        float height = lineHeight * LOUPE_SCALE + dp(8);
        float left = clampToRange(centerX - width / 2.0f, getPaddingLeft(),
                Math.max(getPaddingLeft(), getWidth() - getPaddingRight() - width));
        float top = touch.fingerY() - dp(12) - height;
        if (top < getPaddingTop()) {
            top = Math.min(touch.fingerY() + dp(12),
                    Math.max(getPaddingTop(), getHeight() - getPaddingBottom() - height));
        }
        // le contenu : la ligne rendue UNE FOIS à l'échelle 1 (hors
        // trame), blittée à l'échelle — le relevé 16 : le pire du
        // geste de copie (16,55, ni moteur ni collecteur) venait des
        // glyphes rastérisés à l'échelle 2 à chaque trame ; le blit
        // ne paie plus que la texture, la première trame non plus
        ensureLoupeLine(line, lineStart, lineTop);
        float srcLeft = clampToRange(
                centerX - width / (2.0f * LOUPE_SCALE), getPaddingLeft(),
                Math.max(getPaddingLeft(),
                        getPaddingLeft() + loupeLine.getWidth() - width / LOUPE_SCALE));
        canvas.save();
        canvas.clipRect(left, top, left + width, top + height);
        // l'assiette : la couleur de fond du thème remplit la découpe
        canvas.drawColor(themeBackground);
        android.graphics.Rect source = new android.graphics.Rect(
                (int) srcLeft, 0,
                (int) (srcLeft + width / LOUPE_SCALE), (int) lineHeight);
        android.graphics.RectF target = new android.graphics.RectF(
                left, top + dp(4), left + width, top + height - dp(4));
        canvas.drawBitmap(loupeLine, source, target, null);
        // la teinte de sélection par-dessus (directe : la région
        // source, à l'échelle)
        if (hasSelection()) {
            int selStart = Math.max(selectionStart(), lineStart);
            int selEnd = Math.min(selectionEnd(), buffer.getLineEnd(line));
            if (selEnd > selStart) {
                float tintLeft = left + (getPaddingLeft()
                        + (selStart - lineStart) * charWidth - srcLeft) * LOUPE_SCALE;
                float tintRight = left + (getPaddingLeft()
                        + (selEnd - lineStart) * charWidth - srcLeft) * LOUPE_SCALE;
                canvas.drawRect(tintLeft, top + dp(4), tintRight,
                        top + height - dp(4), selectionRenderer.paint());
            }
        }
        // la borne au centre (la loupe s'y centre par construction) :
        // un trait direct, pas de texte à rastériser
        float caretCenter = left + width / 2.0f;
        canvas.drawRect(caretCenter - caretWidth * LOUPE_SCALE, top + dp(4),
                caretCenter, top + height - dp(4), caretPaint);
        canvas.restore();
        canvas.drawRoundRect(left, top, left + width, top + height,
                dp(6), dp(6), loupeBorder);
    }

    /**
     * L'aperçu flottant du texte traîné : la première ligne de la
     * sélection — raccourcie à une vingtaine de colonnes — flotte
     * dans une pastille teintée SOUS le doigt (la loupe vit au-dessus
     * : elle porte OÙ le texte se pose, la pastille porte QUOI il
     * déplace). Les glyphes sont ceux du texte déjà rendu : le cache
     * du traîné reste chaud, la trame ne paie qu'un drawText court.
     */
    private void drawDragPreview(Canvas canvas) {
        if (!touch.isTextDragging() || !hasSelection()) {
            return;
        }
        int start = selectionStart();
        int firstLineEnd = Math.min(buffer.getLineEnd(buffer.lineOfOffset(start)),
                selectionEnd());
        String carried = buffer.getText(start, firstLineEnd).trim();
        if (carried.isEmpty()) {
            return;
        }
        String shown = carried.length() > 20
                ? carried.substring(0, 19) + "…" : carried;
        float chipWidth = shown.length() * charWidth + dp(16);
        float chipHeight = lineHeight + dp(8);
        float left = clampToRange(touch.fingerX() - chipWidth / 2.0f, getPaddingLeft(),
                Math.max(getPaddingLeft(), getWidth() - getPaddingRight() - chipWidth));
        float top = Math.min(touch.fingerY() + dp(10),
                Math.max(getPaddingTop(), getHeight() - getPaddingBottom() - chipHeight));
        canvas.drawRoundRect(left, top, left + chipWidth, top + chipHeight,
                dp(6), dp(6), selectionRenderer.paint());
        // le texte de la pastille : la couleur par défaut du thème (le
        // pinceau est partagé, ses drapeaux se posent avant l'usage)
        textPaint.setColor(theme.defaultColor());
        textPaint.setFakeBoldText(false);
        canvas.drawText(shown, left + dp(8), top + dp(4) - fontMetrics.top, textPaint);
    }

    /**
     * Le doigt du traîné tient-il une zone du bord (haut ou bas) ? Le
     * défilement s'y programme : le point de dépôt se lit dans la
     * fenêtre visible pendant que la vue glisse (le dépôt hors
     * fenêtre suivrait sinon).
     */
    private void scheduleEdgeScroll() {
        edgeScroller.scheduleNearEdges(dp(48));
    }

    /**
     * Le rendu de la ligne sous la loupe, à l'échelle 1, hors trame :
     * les jetons y dessinent une fois (le rendu logiciel), la trame
     * la blitte. Le rendu se cache par ligne et révision — le
     * traînement ne change ni l'un ni l'autre, le rendu ne se paie
     * qu'aux traversées de ligne.
     */
    private void ensureLoupeLine(int line, int lineStart, float lineTop) {
        if (loupeLine != null && loupeLineIndex == line
                && loupeLineRevision == buffer.getRevision()) {
            return;
        }
        int width = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
        int tall = Math.max(1, (int) lineHeight);
        loupeLine = android.graphics.Bitmap.createBitmap(width, tall,
                android.graphics.Bitmap.Config.ARGB_8888);
        Canvas render = new Canvas(loupeLine);
        // les coordonnées de la vue se ramènent au bitmap : la ligne
        // occupe [0, largeur] × [0, hauteur-de-ligne]
        render.translate(-getPaddingLeft() + scrollX, -lineTop);
        int revealEnd = buffer.getLineEnd(line);
        if (folds.isFolded(line)) {
            int cut = lastOpenerColumn(buffer.getText(lineStart,
                    revealEnd).toString());
            if (cut >= 0) {
                revealEnd = Math.max(lineStart, lineStart + cut);
            }
        }
        if (revealEnd > lineStart) {
            drawTokens(render, line, lineStart, revealEnd,
                    lineBaseline(line));
        }
        loupeLineIndex = line;
        loupeLineRevision = buffer.getRevision();
    }

    private void placeCaretAt(float x, float y) {
        int offset = caretViewport.offsetNearest(x, y);
        // LE VERDICT DU TAP SE PREND AVANT LA POSE (la migration événementielle —
        // P0-4 : le mouvement du curseur est UN ÉVÉNEMENT qui
        // re-filtre la carte à SA survenue — armé d'un tap d'avant,
        // la pose y re-ferait naître une carte que le verdict du
        // §9 devait tenir muette). LE TAP DANS UN MOT Y OUVRE LA
        // COMPLÉTION (§9 du rapport) : la carte y naît à l'origine
        // TOUCHER — elle vivra quelques secondes (le temps de
        // lire), le doigt qui défile ou repose ailleurs la range.
        // La frappe reprend ses droits au caractère suivant
        // (l'origine redevient FRAPPE).
        int wordStart = caretViewport.wordStartAt(offset);
        boolean tapOpensCompletion = tapCompletionEnabled
                && wordStart >= 0
                && offset > wordStart
                && offset < buffer.length()
                && CaretAndViewport.isWordChar(buffer.charAt(offset));
        suggestionsArmed = tapOpensCompletion;
        selection.setCaret(offset);
        // un tap pose le curseur : la sélection se range
        selection.setAnchor(-1);
        if (tapOpensCompletion) {
            completionOrigin = COMPLETION_ORIGIN_TAP;
            wakeCompletionIdle();
            // l'origine du TOUCHER porte sa durée : la minuterie se
            // pose APRÈS la pose du curseur (les événements de la
            // pose ont re-filtré à l'origine d'avant)
            updateSuggestions();
        }
        invalidate();
    }

    /**
     * Le dépôt du traîné-déposé : le texte sélectionné se déplace au
     * point de dépôt, en une seule unité à défaire. Un dépôt dans la
     * sélection (ou sur elle) ne déplace rien : le texte reste où il
     * est, aucune unité ne naît.
     *
     * @param drop le décalage de dépôt, caractère le plus proche du
     *             doigt au lâcher
     */
    private void dropTextAtSelection(int drop) {
        int start = selectionStart();
        int end = selectionEnd();
        String moved = buffer.getText(start, end);
        if (drop < start || drop > end) {
            pendingEditLabel = "déplacement";
            try (TextTransaction transaction = undoStack.newTransaction()) {
                transaction.replace(start, end, "");
                // un dépôt après la sélection : la suppression a
                // décalé la cible d'autant
                if (drop > end) {
                    drop -= moved.length();
                }
                transaction.replace(drop, drop, moved);
            }
            caretViewport.caretTo(Math.min(drop + moved.length(), buffer.length()));
            caretViewport.ensureCaretVisible();
        }
        // la sélection se range : le texte déposé s'achève au curseur
        selection.setAnchor(-1);
        invalidate();
    }

    /**
     * Sélectionne le mot sous le doigt : les bornes du mot se lisent
     * dans la fenêtre de la ligne (jamais le document pour un mot).
     */
    private void selectWordAt(float x, float y) {
        int offset = caretViewport.offsetNearest(x, y);
        int line = buffer.lineOfOffset(Math.min(offset, buffer.length()));
        int lineStart = buffer.getLineStart(line);
        int lineEnd = buffer.getLineEnd(line);
        int wordStart = caretViewport.wordBoundsStart(offset, lineStart);
        int wordEnd = caretViewport.wordBoundsEnd(offset, lineEnd);
        // le curseur d'abord (le poser range la sélection), l'ancre
        // ensuite la rouvre ; la barre de sélection naît de la
        // sélection — la documentation rapide s'y ouvre par le « i »
        selection.setAnchor(-1);
        caretViewport.caretTo(offset);
        if (wordEnd > wordStart) {
            selection.setAnchor(wordStart);
            selection.setCaret(wordEnd);
            invalidate();
        }
    }

    /**
     * La popup d'info du mot sélectionné : le fournisseur de l'hôte
     * répond le premier (un serveur de langage par exemple), l'index
     * de symboles décrit sinon (nom, nature, ligne de déclaration),
     * un mot ordinaire ne dit que lui-même — l'index peut être en
     * cours de construction, la popup dit alors le mot sans la nature.
     *
     * <p>D-P1 (le rapport des popups) : l'ouverture N'ATTEND PLUS le
     * fournisseur — l'attente vivait SUR le fil d'interface (jusqu'à
     * 200 ms par question chez la façade du serveur). La question
     * PART, la popup vit IMMÉDIATEMENT (son corps dit « … »), la
     * réponse la REMPLACE à son arrivée ; le retour null (le serveur
     * ne sait pas) rend la place à la description de l'index — le
     * remplacement ne vaut qu'à la MÊME position (une réponse
     * périmée n'évince personne).</p>
     */
    private void showSymbolInfo(int wordStart, int wordEnd, int line, int column) {
        String word = buffer.getText(wordStart, wordEnd);
        if (infoProvider != null) {
            // la popup vit immédiate : « … » tient la place le temps
            // du vol — le fil d'interface n'attend JAMAIS le serveur
            showInfoPopup(word, InfoPopup.PENDING_BODY, line, column);
            infoProvider.infoFor(line, column, word, (text, markdown) -> post(() -> {
                if (text == null || text.isEmpty()) {
                    // le fournisseur ne sait pas : l'index local tient
                    // la place (à la même position seulement)
                    replaceInfoPopup(localSymbolDescription(word), line, column);
                } else {
                    replaceInfoPopup(text, markdown, line, column);
                }
            }));
            return;
        }
        showInfoPopup(word, localSymbolDescription(word), line, column);
    }

    /**
     * La description de l'index local (le repli du survol) : la nature
     * du symbole et sa ligne de déclaration ; un mot ordinaire ne dit
     * que lui-même.
     */
    private String localSymbolDescription(String word) {
        String description = "mot du texte";
        if (symbolIndex != null) {
            for (SymbolIndex.Symbol symbol : symbolIndex.symbols()) {
                if (symbol.name().equals(word)) {
                    description = symbol.nature() + " — déclaré ligne "
                            + (symbol.line() + 1);
                    break;
                }
            }
        }
        return description;
    }

    /** Le début du mot qui contient l'offset (ou l'offset lui-même). */

    /** La fin du mot qui contient l'offset (ou l'offset lui-même). */

    /** Un caractère de mot : identifiant Java ou lettre large (accentuée). */

    /** Amène le curseur dans la fenêtre visible (frappe en bord bas) ; un pli qui le cache s'ouvre. */

    /**
     * Le décalage de dépôt courant du traîné-déposé (-1 : hors geste).
     * Publique : le harnais y lit le point de dépôt pendant le
     * défilement au bord.
     *
     * @return le décalage de dépôt, -1 hors geste
     */
    public int harnessDropOffset() {
        return touch.dropOffset();
    }

    /**
     * Le curseur (le harnais y lit la position sauvegardée et
     * restaurée du scénario d'état).
     *
     * @return l'offset du curseur, en unités de code UTF-16
     */
    public int caretOffset() {
        return selection.caret();
    }

    /**
     * Le défilement vertical (le harnais y lit la position
     * sauvegardée et restaurée du scénario d'état).
     *
     * @return le défilement, en pixels
     */
    public float harnessScrollY() {
        return scrollY;
    }

    /**
     * LE HARNAIS ATTEND LE DIFF D'ARRIÈRE-PLAN : les étirements de
     * changement se calculent hors du fil de la trame (le relevé de
     * performance) — le scénario y attend que la publication rende.
     *
     * @param expected le compte d'étirements attendu
     * @param timeoutMillis la patience (ms)
     * @return vrai quand le compte attendu est publié
     */
    public boolean harnessAwaitChangeStretches(int expected, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (changeStretches.size() == expected) {
                return true;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return changeStretches.size() == expected;
    }

    /**
     * Le défilement horizontal (le harnais y lit le geste à deux
     * axes et le pincement qui décale la colonne).
     *
     * @return le défilement, en pixels
     */
    public float harnessScrollX() {
        return scrollX;
    }

    /**
     * Le centre de la colonne de la barre de changement (le harnais
     * y lit la géométrie de la bande peinte et de sa zone tactile).
     *
     * @return l'abscisse du centre de la bande (px)
     */
    public float harnessStripeCenterX() {
        return columns.stripeCenter(lineNumbersEnabled);
    }

    /**
     * Le bord gauche de la zone tactile de la barre de changement
     * (le harnais y vise le doigt qui ouvre la carte de retour).
     *
     * @return l'abscisse du bord gauche (px)
     */
    public float harnessStripeTouchLeftX() {
        return columns.stripeTouchLeft(lineNumbersEnabled);
    }

    /**
     * Le bord droit de la zone tactile de la barre de changement.
     *
     * @return l'abscisse du bord droit (px)
     */
    public float harnessStripeTouchRightX() {
        return columns.stripeTouchRight(lineNumbersEnabled);
    }

    /**
     * Le texte du presse-papiers (le harnais y lit la copie posée —
     * « Tout sélectionner » ne doit rien y poser).
     *
     * @return le texte, null pour vide
     */
    public String harnessClipboardText() {
        return clipboardText();
    }

    /**
     * La sauvegarde d'état (le harnais y appelle celle du cadre :
     * les méthodes du cadre sont protégées, la vue y expose la
     * sienne à son harnais).
     *
     * @return l'état sauvé, jamais null
     */
    public android.os.Parcelable harnessSaveState() {
        return onSaveInstanceState();
    }

    /**
     * La restauration d'état (le harnais y appelle celle du
     * cadre).
     *
     * @param state l'état sauvé par {@link #harnessSaveState()}
     */
    public void harnessRestoreState(android.os.Parcelable state) {
        onRestoreInstanceState(state);
    }

    /**
     * Première ligne visible (indice — les plis cachent des lignes).
     * Publique : le harnais y lit le défilement au bord du traîné.
     *
     * @return l'indice de la première ligne visible
     */
    public int firstVisibleLine() {
        if (lineHeight <= 0.0f) {
            return 0;
        }
        return lineOfVisibleIndex((int) (scrollY / lineHeight));
    }

    /**
     * Dernière ligne visible (indice, bornée au document). Publique :
     * le harnais y lit la fenêtre du point de dépôt.
     *
     * @return l'indice de la dernière ligne visible
     */
    public int lastVisibleLine() {
        if (lineHeight <= 0.0f) {
            return 0;
        }
        int index = (int) Math.ceil((scrollY + getHeight()) / lineHeight);
        return lineOfVisibleIndex(Math.min(index, visibleLineCount() - 1));
    }

    /** Borne haute du défilement : la dernière ligne visible en bas. */
    private float maxScroll() {
        float content = getPaddingTop() + visibleLineCount() * lineHeight
                + getPaddingBottom();
        return Math.max(0.0f, content - getHeight());
    }

    /**
     * La borne du défilement horizontal : la plus large ligne du
     * document moins la vue (la colonne visible s'y arrête, la
     * ligne courte n'y défile jamais — le plancher reste zéro).
     */
    private float maxScrollX() {
        // NUL au soft wrap : les lignes coupent à la largeur, rien ne
        // dépasse (le défilement horizontal s'y éteint)
        if (softWrap) {
            return 0.0f;
        }
        return Math.max(0.0f, layout.maxScrollX(getWidth()
                - getPaddingLeft() - getPaddingRight()));
    }

    /** Seuil de déplacement avant qu'un contact devienne un défilement. */
    private float touchSlop() {
        return dp(8);
    }

    /** Relance le fil de fond si du travail reste (dessin, édition, ouverture). */
    private void ensureFill() {
        backgroundFill.kick();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (backgroundFill != null && backgroundFill.stopped()) {
            backgroundFill = BackgroundFill.start(syntax);
        }
        ensureFill();
    }

    @Override
    protected void onDetachedFromWindow() {
        // annulation douce : la tranche en cours finit, le fil s'arrête
        backgroundFill.stop();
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
        if (gained) {
            caretActivityAtMs = android.os.SystemClock.uptimeMillis();
        }
        invalidate();
    }

    /**
     * La sauvegarde d'état : la rotation ou la mort du processus ne
     * perd plus le texte, la sélection, le défilement. La vue y
     * écrit ce qu'elle porte (le curseur, l'ancre, le
     * défilement) — le texte vit dans le tampon, l'hôte le
     * sauvegarde de son côté (l'écran de démonstration y pose le
     * sien).
     *
     * @return l'état sauvé, jamais null
     */
    @Override
    protected android.os.Parcelable onSaveInstanceState() {
        // le porteur du cadre D'ABORD (le contrat de View : le parent
        // doit vivre dans l'état, sinon le cadre lève à la dispatch)
        return new SavedState(super.onSaveInstanceState(),
                selection.caret(), selection.anchor(), scrollY);
    }

    /**
     * La restauration d'état : ce que {@link #onSaveInstanceState()}
     * a écrit se relit — le porteur du cadre remonte à la sienne, le
     * curseur, l'ancre et le défilement reviennent (les bornes s'y
     * parent : un texte changé entre les deux appels ne doit pas
     * lever).
     *
     * @param state l'état sauvé, null à la création pure
     */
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
                && buffer.charAt(caret) == '\n') {
            caret++;
        }
        int anchor = saved.anchor;
        if (anchor > length) {
            anchor = -1;
        }
        selection.setCaret(caret);
        selection.setAnchor(anchor);
        scrollY = clampToRange(saved.scrollY,
                0.0f, maxScroll());
        invalidate();
    }

    /**
     * Bornage d'un entier.
     *
     * @param value    la valeur
     * @param low      la borne basse
     * @param high     la borne haute
     * @return la valeur bornée
     */
    private static int clamp(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    /**
     * Attend le remplissage complet (harnais, tests) : le fil de fond
     * ne laisse jamais le document incohérent, l'attente n'observe.
     *
     * @param timeoutMillis borne d'attente en millisecondes
     * @return vrai si le préfixe est complet au retour
     */
    public boolean awaitBackgroundFill(long timeoutMillis) {
        return backgroundFill.awaitIdle(timeoutMillis);
    }




    /** Déplace le curseur d'un caractère (les flèches du clavier). */

    /** Déplace le curseur d'une ligne, colonne conservée au plus près. */

    private void clearComposing() {
        if (composingStart < 0) {
            return;
        }
        composingStart = -1;
        composingEnd = -1;
        // la région candidates morte se dit au clavier :
        // le clavier relit sa région vide (−1, −1)
        scheduleImeReport();
        invalidate();
    }


    private void showSoftInput() {
        InputMethodManager manager =
                (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.showSoftInput(this, 0);
        }
    }

    /**
     * LE RAPPORT DE SÉLECTION AU CLAVIER (la facture IME
     * de la référence — sora y appelle {@code updateSelection} à
     * chaque mouvement, CodeEditor.java:4594-4612) : l'éditeur ne
     * l'envoyait JAMAIS — le clavier vivait sourd sur la sélection et
     * la région candidates (l'état que Gboard y lit pour surligner son
     * mot). Le rapport part en fin de message (la pose de l'ancre puis
     * celle du curseur d'un seul geste n'en paient qu'un) : le clavier
     * y lit la sélection, la région de composition en candidates, et
     * l'ancre du curseur s'il écoute au monitor.
     */
    private void reportImeState() {
        InputMethodManager manager = imeManager();
        if (manager == null) {
            return;
        }
        int length = buffer.length();
        int from = clampToRange(selection.start(), 0, length);
        int to = clampToRange(selection.end(), 0, length);
        // la région candidates : la composition vivante (−1 : aucune)
        boolean composing = composingStart >= 0
                && composingEnd > composingStart && composingEnd <= length;
        manager.updateSelection(this, from, to,
                composing ? composingStart : -1,
                composing ? composingEnd : -1);
        if (imeAnchorMonitored) {
            reportImeAnchor(manager);
        }
    }

    /**
     * Le rapport se file (un par tournée de boucle — le geste qui pose
     * deux bornes n'en paie qu'un).
     */
    private void scheduleImeReport() {
        if (imeReportScheduled) {
            return;
        }
        imeReportScheduled = true;
        if (!post(imeReport)) {
            // la vue détachée ne parle à personne : le drapeau se rend
            imeReportScheduled = false;
        }
    }

    /**
     * L'ANCRE DU CURSEUR AU CLAVIER FLOTTANT : la
     * matrice écran, la plage de sélection, le texte en composition,
     * le repère d'insertion — le miroir de {@code updateCursorAnchor}
     * de la référence (CodeEditor.java:1912-1949), le panneau flottant
     * du clavier s'y accroche.
     */
    private void reportImeAnchor(InputMethodManager manager) {
        if (!isAttachedToWindow()) {
            return;
        }
        int length = buffer.length();
        int caret = clampToRange(selection.caret(), 0, length);
        int line = buffer.lineOfOffset(caret);
        int column = caret - buffer.getLineStart(line);
        CursorAnchorInfo.Builder builder = new CursorAnchorInfo.Builder();
        imeMatrix.set(getMatrix());
        getLocationOnScreen(imeLocation);
        imeMatrix.postTranslate(imeLocation[0], imeLocation[1]);
        builder.setMatrix(imeMatrix);
        builder.setSelectionRange(clampToRange(selection.start(), 0, length),
                clampToRange(selection.end(), 0, length));
        if (composingStart >= 0 && composingEnd > composingStart
                && composingEnd <= length) {
            try {
                builder.setComposingText(composingStart,
                        buffer.getText(composingStart, composingEnd));
            } catch (IndexOutOfBoundsException stale) {
                // la région périmée d'un entre-deux : le repère part seul
            }
        }
        // le repère d'insertion : la colonne du curseur à la chasse, la
        // ligne du haut de la rangée — la visibilité dit si le repère
        // vit à l'écran (hors fenêtre ou hors colonne : invisible)
        float x = getPaddingLeft() + column * charWidth - scrollX;
        float top = getPaddingTop() + visibleIndexOf(line) * lineHeight
                - scrollY;
        float baseline = top - fontMetrics.top;
        float bottom = baseline + fontMetrics.bottom;
        boolean visible = x >= 0 && x <= getWidth()
                && line >= firstVisibleLine() && line <= lastVisibleLine()
                && !folds.isFolded(line) && !isHidden(line);
        x = clampToRange(x, 0, getWidth());
        builder.setInsertionMarkerLocation(x, top, baseline, bottom,
                visible ? CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION
                        : CursorAnchorInfo.FLAG_HAS_INVISIBLE_REGION);
        manager.updateCursorAnchorInfo(this, builder.build());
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
        imeAnchorMonitored =
                (mode & InputConnection.CURSOR_UPDATE_MONITOR) != 0;
        InputMethodManager manager = imeManager();
        if (manager != null) {
            reportImeAnchor(manager);
        }
        return true;
    }

    /** Le gestionnaire du clavier (null : aucun service). */
    private InputMethodManager imeManager() {
        return (InputMethodManager) getContext().getSystemService(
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
        requestFocus();
        showSoftInput();
    }

    private static int clampToRange(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampToRange(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    /**
     * L'état sauvegardé de la vue : le porteur du cadre (le contrat
     * de View l'exige — la dispatch de sauvegarde lève sans lui), le
     * curseur, l'ancre et le défilement.
     */
    public static final class SavedState extends android.view.View.BaseSavedState {

        /** Le créateur du pareclable (le cadre y passe). */
        public static final android.os.Parcelable.Creator<SavedState> CREATOR =
                new android.os.Parcelable.Creator<SavedState>() {
                    @Override
                    public SavedState createFromParcel(android.os.Parcel source) {
                        return new SavedState(source);
                    }

                    @Override
                    public SavedState[] newArray(int size) {
                        return new SavedState[size];
                    }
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
