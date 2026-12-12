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
 * LE PONT D'ANALYSE : le satellite public du paquet de la vue — les
 * données du serveur de langage y entrent (la sémantique fondue aux
 * jetons, les surlignages du protocole, les plis serveur, les indices
 * inlay, les diagnostics étendus) et le pipeline d'analyse s'y
 * nourrit : les tranches y partent sur le fil de fond, l'apurement y
 * suit la révision du tampon, la stabilisation s'y veille et
 * l'écouteur d'analyse s'y branche. Les compteurs du texte (symboles,
 * mots, diagnostics) s'y lisent. Le satellite lit l'état de la vue
 * par le champ (la visibilité de paquet y paie l'accès), la vue garde
 * l'accesseur public.
 */
public final class AnalysisBridge {

    /** La vue porte l'état que le satellite lit. */
    final EditorView view;

    /** Le satellite naît au sein de la vue qu'il dessert. */
    AnalysisBridge(EditorView view) {
        this.view = view;
    }

    /**
     * Annotations sémantiques (L3) de la fenêtre visible : une passe
     * bornée à la fenêtre (le panneau la lit, jamais le document
     * entier).
     *
     * @return le nombre d'annotations des lignes visibles
     */
    public int semanticVisibleCount() {
        if (view.documents.semantic() == null) {
            return 0;
        }
        int count = view.buffer.getLineCount();
        int total = 0;
        for (int line = view.firstVisibleLine(); line <= view.lastVisibleLine()
                && line < count; line++) {
            if (view.isHidden(line)) {
                continue;
            }
            total += view.documents.semantic().annotationsAt(line).size();
        }
        return total;
    }

    /**
     * Recalcule la paire et la portée quand le curseur ou le texte
     * bouge (les deux lectures partagent le même cache — un
     * déplacement ne paie les marches qu'une fois).
     */
    void updateStructureCaches() {
        if (view.selection.caret() == view.pairCaret && view.buffer.getRevision() == view.pairRevision) {
            return;
        }
        view.pairCaret = view.selection.caret();
        view.pairRevision = view.buffer.getRevision();
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        view.bracketPair = view.documents.structure().pairAt(caret);
        view.scopeRange = view.documents.structure().scopeAt(caret);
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
        view.serverHighlights = ranges == null ? List.of() : List.copyOf(ranges);
        view.invalidate();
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
        view.serverFolds = ranges == null ? List.of() : List.copyOf(ranges);
        view.rebuildFoldLayout();
        view.invalidate();
    }

    /**
     * Les régions repliables déclarées par le serveur.
     *
     * @return les régions, jamais null (vide : aucune)
     */
    public List<LspFoldingRange> serverFoldRegions() {
        return view.serverFolds;
    }

    /**
     * Les indices à poser dans le texte (le protocole inlayHint) :
     * l'étiquette se dessine au bout du contenu de la ligne, l'encre
     * secondaire — le texte n'en bouge pas. Null ou vide les range.
     *
     * @param hints les indices du serveur, null pour les ranger
     */
    public void setInlayHints(List<LspInlayHint> hints) {
        view.inlayHints = hints == null ? List.of() : List.copyOf(hints);
        view.invalidate();
    }

    /**
     * Les indices posés dans le texte.
     *
     * @return les indices, jamais null (vide : aucun)
     */
    public List<LspInlayHint> inlayHints() {
        return view.inlayHints;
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
        view.serverSemantics = tokens == null ? List.of() : List.copyOf(tokens);
        // LES LIGNES SERVIES SE POSENT UNE FOIS : le
        // drapeau de la fusion — l'étiquette ne balaye plus la liste
        // des jetons à chaque trame
        view.servedLines.clear();
        for (LspSemanticToken token : view.serverSemantics) {
            int line = token.range().start().line();
            if (line >= 0) {
                view.servedLines.set(line);
            }
        }
        view.odometer.invalidatePlans();
        view.invalidate();
    }

    /**
     * Les jetons sémantiques posés par le serveur.
     *
     * @return les jetons, jamais null (vide : aucun)
     */
    public List<LspSemanticToken> serverSemantics() {
        return view.serverSemantics;
    }

    /**
     * Les plages surlignées par le serveur (le harnais les lit).
     *
     * @return les plages en coordonnées LSP, jamais null
     */
    public List<LspRange> serverHighlights() {
        return view.serverHighlights;
    }

    /**
     * Ralentit l'analyse (l'index de symboles et les view.diagnostics) : au
     * plus une passe par tranche de 300 ms — la frappe ne paie jamais
     * l'index, les trames tiennent leur budget. La première
     * construction non plus : le relevé 8 a mesuré 108 ms de trame —
     * la passe forçait le lexage du gros fichier entier dans le dessin
     * d'ouverture (le garde-fou des 300 ms ne couvrait que les
     * reconstructions). Désormais l'analyse attend que le fond ait
     * rempli le document, et se construit par tranches POSTÉES —
     * jamais dans une trame.
     */
    void refreshAnalysis() {
        if (view.analysisSuspended) {
            // les view.documents ne sont pas ceux du texte courant (changement
            // de document en cours) : aucune passe ne part sur ce mélange
            return;
        }
        if (view.indexBuilder == null && view.symbolIndex != null
                && view.buffer.getRevision() == view.analysisRevision) {
            return;
        }
        if (view.documents.syntax().lexedLineCount()
                < view.documents.syntax().lineCount()) {
            // le fond n'a pas fini : forcer le lexage restant ici
            // reviendrait à le payer dans la trame
            return;
        }
        long now = System.nanoTime();
        if (now - view.lastAnalysisStartNanos < 300_000_000L) {
            return;
        }
        if (view.indexBuilder != null) {
            // une passe court déjà (ses tranches s'enchaînent seules)
            return;
        }
        view.indexBuilder = new SymbolIndex.Builder(view.buffer,
                view.documents.syntax(), view.documents.structure(),
                new JavaDeclarations());
        view.diagnosticsBuilder = new DiagnosticsDocument.Builder(view.buffer,
                view.documents.syntax(), view.documents.structure());
        view.analysisPendingLine = 0;
        view.analysisBuildRevision = view.buffer.getRevision();
        view.lastAnalysisStartNanos = now;
        postAnalysisSlice();
    }

    /** Une tranche de l'analyse, postée : la trame qui la déclenche ne la paie pas. */
    void postAnalysisSlice() {
        view.post(() -> {
            if (view.indexBuilder == null) {
                // abandonnée (changement de langage) : rien à avancer
                return;
            }
            int from = view.analysisPendingLine;
            int to = Math.min(from + EditorView.ANALYSIS_SLICE_LINES,
                    view.documents.syntax().lineCount());
            view.indexBuilder.addLines(from, to);
            view.diagnosticsBuilder.addLines(from, to);
            view.analysisPendingLine = to;
            if (to < view.documents.syntax().lineCount()) {
                postAnalysisSlice();
            } else if (view.buffer.getRevision() == view.analysisBuildRevision) {
                // la passe est close à la révision qui l'a lancée ; une
                // édition passée au milieu l'abandonne — le ralenti
                // reprendra, l'ancien index reste une indication
                view.symbolIndex = view.indexBuilder.build();
                view.diagnostics = view.diagnosticsBuilder.build();
                view.analysisRevision = view.analysisBuildRevision;
                view.lastAnalysisNanos = System.nanoTime();
                view.indexBuilder = null;
                view.diagnosticsBuilder = null;
                view.invalidate();
                if (view.analysisListener != null) {
                    view.analysisListener.run();
                }
            } else {
                view.indexBuilder = null;
                view.diagnosticsBuilder = null;
            }
        });
    }

    /**
     * Point d'entrée de l'hôte : la même passe ralentie que la trame,
     * jamais bloquante — le panneau cadence l'arrivée des symboles et
     * des view.diagnostics quand l'éditeur ne se redessine pas.
     */
    public void ensureAnalysis() {
        refreshAnalysis();
    }

    /** La passe d'analyse a-t-elle rattrapé la révision courante ?
     * (l'hôte qui vérifie les view.diagnostics d'après une pose y attend
     * le rattrapage — une passe périmée ne dirait rien de la zone
     * posée).
     *
     * @return vrai quand les view.diagnostics lus sont à jour
     */
    public boolean analysisSettled() {
        return view.diagnostics != null
                && view.analysisRevision == view.buffer.getRevision();
    }

    /**
     * L'écouteur de la PASSE D'ANALYSE CLOSE : la passe qui vient de
     * rattraper la révision y dit son mot (l'hôte qui vérifie les
     * view.diagnostics d'après une pose — le contrôle des erreurs nées
     * de l'assistant y attend la passe, la cadence ralentie la
     * retient : le sondage y serait faux). Un seul écouteur vit —
     * le dernier posé.
     *
     * @param listener l'écouteur, null pour le ranger
     */
    public void setAnalysisListener(Runnable listener) {
        view.analysisListener = listener;
    }

    /**
     * Les view.diagnostics du SERVEUR de langage se posent (§3.3 du
     * rapport : « les view.diagnostics du serveur ne dessinent aucun
     * squiggle ») : les plages du protocole, converties au tampon
     * courant, se peignent en âmes ondulées sous leurs lignes —
     * l'ERREUR en rouge, l'AVERTISSEMENT en ambre, l'INFORMATION en
     * bleu discret ; les plages MULTI-LIGNES se soulignent de leur
     * première à leur dernière ligne. La façade LspEditor y branche
     * son écouteur automatiquement ; l'hôte direct y pose aussi.
     *
     * @param fresh les view.diagnostics du protocole, null vide la liste
     */
    public void setServerDiagnostics(
            List<jo.pigma.lsp.LspDiagnostic> fresh) {
        view.serverDiagnostics = fresh == null ? List.of() : List.copyOf(fresh);
        // postInvalidate : la publication arrive sur LE FIL DU LECTEUR du
        // protocole — View.invalidate() y est interdit (le crash du
        // terrain : « plusieurs view.diagnostics publiés, l'application
        // bugue », le fil de lecture tuait l'app à chaque publication) ;
        // postInvalidate est LA voie fil-sûre, le champ volatile porte
        // la liste à la trame suivante
        view.postInvalidate();
    }

    /**
     * L'index courant (le panneau lit ses tailles).
     *
     * @return le nombre de déclarations, ou 0 sans index
     */
    public int symbolCount() {
        return view.symbolIndex == null ? 0 : view.symbolIndex.symbols().size();
    }

    /**
     * Les mots distincts de l'index courant (le panneau le lit).
     *
     * @return le nombre de mots connus
     */
    public int wordCount() {
        return view.symbolIndex == null ? 0 : view.symbolIndex.wordCount();
    }

    /**
     * Les view.diagnostics courants (le panneau le lit, le harnais le vérifie).
     *
     * @return le nombre de view.diagnostics
     */
    public int diagnosticCount() {
        return view.diagnostics == null ? 0 : view.diagnostics.diagnostics().size();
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
        if (view.diagnostics == null) {
            return List.of();
        }
        List<DiagnosticEntry> entries = new java.util.ArrayList<>();
        for (DiagnosticsDocument.Diagnostic diagnostic
                : view.diagnostics.diagnostics()) {
            entries.add(new DiagnosticEntry(
                    view.buffer.lineOfOffset(diagnostic.start()),
                    diagnostic.start(), diagnostic.end(),
                    diagnostic.message()));
        }
        return entries;
    }
}
