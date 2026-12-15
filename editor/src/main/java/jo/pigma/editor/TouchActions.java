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
 * LES ACTIONS DU TOUCHER : le satellite public du paquet de la vue —
 * les utilitaires que le doigt arme y vivent. La pose du caret au
 * point s'y calcule (la conversion écran vers tampon sous coupe), le
 * mot s'y choisit au long-appui, le texte traîné s'y dépose à la
 * sélection, la loupe s'y tient à la ligne, le défilement du bord s'y
 * borne. La gouttière y parle (le glyphe de diagnostic, le marqueur
 * au tap, la bulle du curseur de la réglette), la pastille du
 * diagnostic s'y situe (son centre, son tap), les points d'arrêt
 * s'y posent et la barre de changement s'y prend au doigt. Le
 * satellite lit l'état de la vue par le champ (la visibilité de
 * paquet y paie l'accès), la vue garde l'accesseur public.
 */
public final class TouchActions {

    /** La vue porte l'état que le satellite lit. */
    final EditorView view;

    /** Le satellite naît au sein de la vue qu'il dessert. */
    TouchActions(EditorView view) {
        this.view = view;
    }

    /**
     * Le doigt est-il sur l'ampoule vivante ? Le tap y ouvre la carte
     * de la ligne ancrée.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la pastille a pris le geste
     */
    boolean tapDiagnosticBadge(float x, float y) {
        if (view.diagnosticBadgeLine < 0
                || System.nanoTime() > view.diagnosticBadgeUntilNanos) {
            view.diagnosticBadgeLine = -1;
            return false;
        }
        float cx = diagnosticBadgeCenterX();
        float cy = diagnosticBadgeCenterY();
        float radius = view.dp(14);
        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) {
            int line = view.diagnosticBadgeLine;
            view.diagnosticBadgeLine = -1;
            view.serverMenus.openDiagnosticsAtLine(line);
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
        if (view.diagnosticBadgeLine < 0) {
            return Float.MAX_VALUE;
        }
        // la ligne ANCRÉE : le bord haut de sa rangée visible (le pli
        // décale l'indice)
        float top = view.getPaddingTop()
                + view.visibleIndexOf(view.diagnosticBadgeLine) * view.lineHeight - view.scrollY;
        float side = view.dp(18);
        float gap = view.dp(6);
        // AU-DESSUS de la ligne (la leçon de la référence : son
        // ampoule flotte au-dessus du curseur — le pied à un pas de
        // la rangée) ; sans la place au-dessus (la première rangée de
        // la fenêtre), la pastille TOMBE SOUS la ligne — jamais dans
        // la gouttière
        if (top - gap - side >= 0.0f) {
            return top - gap - side / 2.0f;
        }
        return Math.min(top + view.lineHeight + gap + side / 2.0f,
                view.getHeight() - side / 2.0f);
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
    LineChange changeStretchAtTap(int line, float y) {
        LineChange direct = view.changeBars.changeStretchAt(line);
        if (direct != null) {
            return direct;
        }
        float fraction = (y - view.getPaddingTop() + view.scrollY) / view.lineHeight
                - (float) Math.floor((y - view.getPaddingTop() + view.scrollY) / view.lineHeight);
        int neighbour = fraction > 0.5f ? line + 1 : line - 1;
        if (neighbour < 0 || neighbour > view.buffer.getLineCount()) {
            return null;
        }
        for (LineChange change : view.changeStretches) {
            if (change.kind() == LineChange.Kind.DELETED
                    && change.newStart() == (fraction > 0.5f ? neighbour : line)) {
                return change;
            }
        }
        return null;
    }

    /**
     * Le centre d'une poignée de sélection : sous la borne (le cercle
     * du bas de ligne), au-dessus si la ligne touche le bas de la vue
     * — le dessin et la saisie partagent la géométrie.
     */
    float[] handleCenter(int offset) {
        int line = view.buffer.lineOfOffset(offset);
        int column = offset - view.buffer.getLineStart(line);
        float x = view.getPaddingLeft() + column * view.charWidth - view.scrollX;
        float top = view.getPaddingTop() + view.visibleIndexOf(line) * view.lineHeight - view.scrollY;
        float y = top + view.lineHeight + view.dp(5);
        if (y + view.dp(7) > view.getHeight() - view.getPaddingBottom()) {
            y = top - view.dp(5);
        }
        return new float[] {x, y};
    }

    static float distanceTo(float x, float y, float toX, float toY) {
        float dx = x - toX;
        float dy = y - toY;
        return (float) Math.sqrt(dx * dx + dy * dy);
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
    String scrubberBubbleText(int topLine) {
        StringBuilder chain = new StringBuilder();
        for (int want = 0; want <= 2; want++) {
            Minimap.Tick found = null;
            for (Minimap.Tick tick : view.scrubberTicks) {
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
            String head = view.buffer.getText(view.buffer.getLineStart(found.line()),
                    view.buffer.getLineEnd(found.line())).toString().strip();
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
    int gutterGlyph(int line, int caretLine) {
        if (view.breakpoints.contains(line)) {
            return Gutter.MARKER_BREAKPOINT;
        }
        if (line == caretLine && !view.quickActions.isEmpty()) {
            return Gutter.MARKER_LIGHTBULB;
        }
        // LA SÉVÉRITÉ SANS LA CARTE (le terrain du terrain : « plusieurs
        // view.diagnostics publiés, l'application bugue ») : le marqueur ne paie
        // plus la pile complète à chaque trame — les correctifs du serveur
        // ne se demandent JAMAIS ici (la tempête des requêtes y tenait
        // l'atelier : chaque trame redemandait codeActions, la réponse
        // invalidait, la trame suivante redemandait) ; les sévérités se
        // lisent là où elles vivent déjà (l'hôte, le serveur, l'analyse)
        int severity = view.diagnosticController.markerSeverityAt(line);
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
    boolean handleGutterMarkerTap(int line) {
        if (line < 0 || line >= view.buffer.getLineCount()) {
            return false;
        }
        if (view.serverMenus.lineHasDiagnostics(line)) {
            return view.serverMenus.openDiagnosticsAtLine(line);
        }
        if (line == view.caretLine() && !view.quickActions.isEmpty()) {
            return view.serverMenus.openQuickActionsAtLine(line);
        }
        if (lineCarriesTest(line) && view.testLineListener != null) {
            // LA FLÈCHE D'EXÉCUTION du test : l'hôte y lance le sien
            // (la ligne touchée lui voyage — Pigma n'exécute rien)
            view.testLineListener.onTestLineTapped(line);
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
    boolean lineCarriesPreview(int line) {
        int look = Math.max(0, Math.min(line, view.buffer.getLineCount() - 1));
        for (int up = 0; up <= 2 && look - up >= 0; up++) {
            int at = look - up;
            String text = view.buffer.getText(view.buffer.getLineStart(at),
                    view.buffer.getLineEnd(at)).toString().strip();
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
    boolean lineCarriesTest(int line) {
        if (line < 0 || line >= view.buffer.getLineCount()) {
            return false;
        }
        String text = view.buffer.getText(view.buffer.getLineStart(line),
                view.buffer.getLineEnd(line)).toString().strip();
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
        if (line < 0 || line >= view.buffer.getLineCount()) {
            return false;
        }
        if (view.breakpoints.contains(line)) {
            view.breakpoints.remove(line);
        } else {
            view.breakpoints.add(line);
        }
        view.invalidate();
        return true;
    }

    /**
     * Les lignes en point d'arrêt (l'hôte y branche son débogueur,
     * le harnais y vérifie la pose).
     *
     * @return les lignes triées, jamais null
     */
    public java.util.SortedSet<Integer> breakpoints() {
        return java.util.Collections.unmodifiableSortedSet(view.breakpoints);
    }

    /**
     * L'abscisse du CENTRE de l'ampoule vivante : le MOT la porte —
     * le CENTRE de la plage diagnostiquée (la leçon de la
     * référence : son repère vit AU-DESSUS DU MOT) — et LE
     * DÉFILEMENT HORIZONTAL s'y déduit (le retour du terrain :
     * l'ampoule doit rester ANCRÉE au mot au scroll horizontal, pas
     * y rester clouée au pixel de sa naissance) ; BORNÉE au texte
     * (le mur gauche de la gouttière, le mur droit de la vue : la
     * pastille ne retourne jamais dans la gouttière, les marqueurs
     * y vivent leur vie).
     *
     * @return l'abscisse en pixels, {@link Float#MAX_VALUE} si aucune
     *         pastille ne vit
     */
    public float diagnosticBadgeCenterX() {
        if (view.diagnosticBadgeLine < 0) {
            return Float.MAX_VALUE;
        }
        float side = view.dp(18);
        float middle = view.diagnosticBadgeColumn
                + Math.max(1, view.diagnosticBadgeSpan) / 2.0f;
        float x = view.getPaddingLeft() + middle * view.charWidth - view.scrollX;
        return view.clampToRange(x, view.getPaddingLeft() + side / 2.0f,
                Math.max(view.getPaddingLeft() + side / 2.0f,
                        view.getWidth() - side / 2.0f));
    }

    /**
     * Le doigt du traîné tient-il une zone du bord (haut ou bas) ? Le
     * défilement s'y programme : le point de dépôt se lit dans la
     * fenêtre visible pendant que la vue glisse (le dépôt hors
     * fenêtre suivrait sinon).
     */
    void scheduleEdgeScroll() {
        view.edgeScroller.scheduleNearEdges(view.dp(48));
    }

    /**
     * Le rendu de la ligne sous la loupe, à l'échelle 1, hors trame :
     * les jetons y dessinent une fois (le rendu logiciel), la trame
     * la blitte. Le rendu se cache par ligne et révision — le
     * traînement ne change ni l'un ni l'autre, le rendu ne se paie
     * qu'aux traversées de ligne.
     */
    void ensureLoupeLine(int line, int lineStart, float lineTop) {
        if (view.loupeLine != null && view.loupeLineIndex == line
                && view.loupeLineRevision == view.buffer.getRevision()) {
            return;
        }
        int width = Math.max(1, view.getWidth() - view.getPaddingLeft() - view.getPaddingRight());
        int tall = Math.max(1, (int) view.lineHeight);
        view.loupeLine = android.graphics.Bitmap.createBitmap(width, tall,
                android.graphics.Bitmap.Config.ARGB_8888);
        Canvas render = new Canvas(view.loupeLine);
        // les coordonnées de la vue se ramènent au bitmap : la ligne
        // occupe [0, largeur] × [0, hauteur-de-ligne]
        render.translate(-view.getPaddingLeft() + view.scrollX, -lineTop);
        int revealEnd = view.buffer.getLineEnd(line);
        if (view.folds.isFolded(line)) {
            int cut = TextBodyPainter.lastOpenerColumn(view.buffer.getText(lineStart,
                    revealEnd).toString());
            if (cut >= 0) {
                revealEnd = Math.max(lineStart, lineStart + cut);
            }
        }
        if (revealEnd > lineStart) {
            view.body.drawTokens(render, line, lineStart, revealEnd,
                    view.lineBaseline(line));
        }
        view.loupeLineIndex = line;
        view.loupeLineRevision = view.buffer.getRevision();
    }

    void placeCaretAt(float x, float y) {
        int offset = view.caretViewport.offsetNearest(x, y);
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
        int wordStart = view.caretViewport.wordStartAt(offset);
        boolean tapOpensCompletion = view.tapCompletionEnabled
                && wordStart >= 0
                && offset > wordStart
                && offset < view.buffer.length()
                && CaretAndViewport.isWordChar(view.buffer.charAt(offset));
        view.suggestionsArmed = tapOpensCompletion;
        view.selection.setCaret(offset);
        // un tap pose le curseur : la sélection se range
        view.selection.setAnchor(-1);
        if (tapOpensCompletion) {
            view.completionOrigin = EditorView.COMPLETION_ORIGIN_TAP;
            view.completionEngine.wakeCompletionIdle();
            // l'origine du TOUCHER porte sa durée : la minuterie se
            // pose APRÈS la pose du curseur (les événements de la
            // pose ont re-filtré à l'origine d'avant)
            view.completionEngine.updateSuggestions();
        }
        view.invalidate();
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
    void dropTextAtSelection(int drop) {
        int start = view.selectionStart();
        int end = view.selectionEnd();
        String moved = view.buffer.getText(start, end);
        if (drop < start || drop > end) {
            view.pendingEditLabel = "déplacement";
            // LA PORTE D'ÉDITION GROUPÉE (le dessin du tout
            // remplacer) : la géométrie ne meurt qu'une fois
            view.beginBatchedEdit();
            try (TextTransaction transaction = view.undoStack.newTransaction()) {
                transaction.replace(start, end, "");
                // un dépôt après la sélection : la suppression a
                // décalé la cible d'autant
                if (drop > end) {
                    drop -= moved.length();
                }
                transaction.replace(drop, drop, moved);
            } finally {
                view.endBatchedEdit();
            }
            view.caretViewport.caretTo(Math.min(drop + moved.length(), view.buffer.length()));
            view.caretViewport.ensureCaretVisible();
        }
        // la sélection se range : le texte déposé s'achève au curseur
        view.selection.setAnchor(-1);
        view.invalidate();
    }

    /**
     * Sélectionne le mot sous le doigt : les bornes du mot se lisent
     * dans la fenêtre de la ligne (jamais le document pour un mot).
     */
    void selectWordAt(float x, float y) {
        selectWordAt(x, y, true);
    }

    /**
     * Sélectionne le mot sous le doigt, la révélation du curseur s'y
     * dit : l'ENGAGEMENT DU TRAÎNÉ la refuse (le doigt tient la
     * fenêtre — le traîné défile LUI-MÊME au bord, la révélation
     * s'y battrait avec le geste), le double-tap du stylet la garde
     * (le curseur s'y révèle comme au tap).
     *
     * @param x           l'abscisse du doigt (px, coordonnées de la vue)
     * @param y           l'ordonnée du doigt (px, coordonnées de la vue)
     * @param revealCaret vrai : le curseur se révèle après la pose
     */
    void selectWordAt(float x, float y, boolean revealCaret) {
        int offset = view.caretViewport.offsetNearest(x, y);
        int line = view.buffer.lineOfOffset(Math.min(offset, view.buffer.length()));
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        int wordStart = view.caretViewport.wordBoundsStart(offset, lineStart);
        int wordEnd = view.caretViewport.wordBoundsEnd(offset, lineEnd);
        // le curseur d'abord (le poser range la sélection), l'ancre
        // ensuite la rouvre ; la barre de sélection naît de la
        // sélection — la documentation rapide s'y ouvre par le « i »
        view.selection.setAnchor(-1);
        if (revealCaret) {
            view.caretViewport.caretTo(offset);
        } else {
            view.caretViewport.caretWithoutReveal(offset);
        }
        if (wordEnd > wordStart) {
            view.selection.setAnchor(wordStart);
            view.selection.setCaret(wordEnd);
            view.invalidate();
        }
    }

    void offerDiagnosticBadge(int offset) {
        int line = view.buffer.lineOfOffset(Math.min(offset, view.buffer.length()));
        int lineStart = view.buffer.getLineStart(line);
        // la colonne du MOT : le PREMIER caractère de la plage du
        // diagnostic couvrant l'offset (la pastille s'y centre — le
        // doigt touche le souligné N'IMPORTE OÙ, la pastille parle du
        // mot entier) ; le fournisseur de l'hôte ne dit pas sa plage —
        // la colonne tapée y tient lieu de mot
        int column = -1;
        int span = 1;
        int severity = 1;
        if (view.diagnostics != null && view.analysisRevision == view.buffer.getRevision()) {
            for (DiagnosticsDocument.Diagnostic diagnostic
                    : view.diagnostics.betweenLines(line, line)) {
                if (diagnostic.start() <= offset && offset < diagnostic.end()) {
                    column = Math.max(diagnostic.start(), lineStart) - lineStart;
                    span = Math.max(1, Math.min(diagnostic.end(),
                            view.buffer.getLineEnd(line)) - lineStart - column);
                    break;
                }
            }
        }
        if (column < 0 && view.serverDiagnostics != null) {
            // LA PLAGE DU SERVEUR : sa sévérité y vit (l'ampoule ROUGE
            // d'une erreur, JAUNE d'un avertissement — la leçon de la
            // référence : son icône suit la sévérité)
            for (jo.pigma.lsp.LspDiagnostic served : view.serverDiagnostics) {
                if (served.range().start().line() == line
                        && served.range().start().character() <= offset - lineStart
                        && offset - lineStart <= served.range().end().character()) {
                    column = Math.max(0, served.range().start().character());
                    span = Math.max(1, served.range().end().character() - column);
                    severity = served.severity() >= 1 && served.severity() <= 2
                            ? served.severity() : 3;
                    break;
                }
            }
        }
        if (column < 0 && view.diagnosticProvider != null
                && view.diagnosticProvider.diagnosticCovers(line,
                        offset - lineStart)) {
            column = Math.min(offset, view.buffer.getLineEnd(line)) - lineStart;
        }
        if (column >= 0) {
            view.diagnosticBadgeLine = line;
            view.diagnosticBadgeColumn = column;
            view.diagnosticBadgeSpan = span;
            view.diagnosticBadgeSeverity = severity;
            view.diagnosticBadgeUntilNanos = System.nanoTime()
                    + EditorView.BADGE_LIFETIME_NANOS;
            view.badgePop.born();
            view.postDelayed(view::invalidate, EditorView.BADGE_LIFETIME_MS + 50);
        } else {
            view.diagnosticBadgeLine = -1;
            view.badgePop.reset();
        }
    }}
