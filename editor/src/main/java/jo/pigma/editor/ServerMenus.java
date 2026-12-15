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
 * LE SERVEUR DES MENUS : le satellite public du paquet de la vue — les
 * popups y naissent et s'y orchestrent. La carte de débordement y pose
 * ses étages (navigation, édition, presse-papiers, historique, hôte),
 * la barre de recherche et l'aller-à s'y armant, le renommage et son
 * aperçu, la barre d'instruction de l'assistant et l'aperçu de
 * différence, les usages, les cibles, les problèmes, le presse-papiers
 * et son historique, la structure, la bulle d'import, l'aperçu de
 * définition, les fichiers récents, l'entourer-de, les extraits,
 * l'historique local et sa restauration, le sélecteur de couleur (au
 * caret et au doigt), la carte d'information et sa documentation, les
 * actions rapides et leurs correctifs, les diagnostics à la ligne, la
 * documentation de la sélection, l'étiquette annoncée et le style des
 * popups. La chirurgie des lignes y vit (dupliquer, supprimer, la
 * casse, le commentaire, le presse-papiers de la sélection). Le
 * satellite lit l'état de la vue par le champ (la visibilité de paquet
 * y paie l'accès), la vue garde l'accesseur public et les façades du
 * contrat externe.
 */
public final class ServerMenus {

    /** La vue porte l'état que le satellite lit. */
    final EditorView view;

    /** Le satellite naît au sein de la vue qu'il dessert. */
    ServerMenus(EditorView view) {
        this.view = view;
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
        view.popupStyle = fresh == null ? PopupStyle.defaults() : fresh;
        // §4 : le facteur de police du SYSTÈME se pose d'office (les
        // tailles en sp des view.popups suivent l'échelle de police de
        // l'utilisateur — le défaut la ignorait) ; l'hôte qui pose
        // SON facteur (déjà réglé) garde le sien : la vue ne
        // l'écrase que depuis le style par défaut
        if (fresh != null) {
            android.util.DisplayMetrics metrics =
                    view.getResources().getDisplayMetrics();
            float system = metrics.scaledDensity / metrics.density;
            if (fresh.fontScale() == 1.0f && system != 1.0f) {
                view.popupStyle = PopupStyle.builder()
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
        view.ghostPaint.setColor(view.popupStyle.hintArgb());
        view.ghostPaint.setTextSkewX(-0.25f);
        // l'encre du blame en ligne : la teinte du fantôme, sans son
        // italique, plus effacée encore (le récit du dépôt se lit
        // sans crier)
        view.blamePaint.setColor((view.popupStyle.hintArgb() & 0x00FFFFFF) | 0x73000000);
        view.blamePaint.setTextSize(view.textPaint.getTextSize() * 0.86f);
        // la pastille : l'ampoule au trait à l'ACCENT — la même encre
        // que l'étage des correctifs de la carte (le retour du terrain
        // : le petit icône du trait diagnostiqué porte LA MÊME ampoule
        // que la carte), le trait au même rapport
        view.badgeBulbPaint.setColor(view.popupStyle.accentArgb());
        view.badgeBulbPaint.setStyle(Paint.Style.STROKE);
        view.badgeBulbPaint.setStrokeCap(Paint.Cap.ROUND);
        view.badgeBulbPaint.setStrokeJoin(Paint.Join.ROUND);
        view.badgeBulbPaint.setStrokeWidth(view.dp(18) * (1.4f / (22.0f * 0.72f)));
        view.popupRegistry.applyStyle(view.popupStyle);
        view.invalidate();
    }

    /** Le style des popups courant (le harnais le lit). */
    public PopupStyle popupStyle() {
        return view.popupStyle;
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
        view.popupStrings = fresh == null ? PopupStrings.defaults() : fresh;
        view.popupRegistry.applyStrings(view.popupStrings);
        if (view.selectionBar != null) {
            view.selectionBar.setSelectAllLabel(view.popupStrings.selectAllRow());
        }
        // les indices de la carte de signature (la source
        // unique localisée : « Toucher pour voir la définition complète »
        // et son repli)
        if (view.signatureCard != null) {
            view.signatureCard.setPeekLabels(
                    view.popupStrings.signaturePeekHint(),
                    view.popupStrings.signatureCollapseHint());
        }
        view.invalidate();
    }

    /** Les chaînes des popups courantes (le harnais les lit). */
    public PopupStrings popupStrings() {
        return view.popupStrings;
    }

    /**
     * Branche le fournisseur de l'assistant (null le range : les
     * entrées de l'IA disparaissent de l'ampoule et de l'étage des
     * correctifs).
     *
     * @param provider le fournisseur, ou null
     */
    public void setAssistantProvider(EditorView.AssistantProvider provider) {
        view.assistantProvider = provider;
        view.quickActionsRevision = -1;
        view.invalidate();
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
        view.infoCancelAction = action;
    }

    /**
     * ARME le bouton ANNULER de la popup d'info : le petit bouton
     * vit au bas de la carte tant que la réponse vole (le tap s'y
     * lit à l'action posée par {@link #setInfoCancelAction}).
     *
     * @param label l'étiquette du bouton, null pour le ranger
     */
    public void armInfoCancel(String label) {
        view.infoPopup.armCancel(label);
        // L'ATTENTE PREND LA SCÈNE : les cartes de la frappe (la
        // complétion, la signature) vivent AU CARET — la carte
        // d'attente s'y pose par-dessus, elles lui cèdent la place
        // (elles n'y re-naissent pas : updateSuggestions et
        // updateSignature les tiennent vides tant que le vol vit)
        if (label != null) {
            view.completionCard.set(List.of(), "");
            view.signatureCard.set(List.of(), 0, 0);
        }
        view.invalidate();
    }

    /**
     * Les view.diagnostics d'une ligne : ceux de l'hôte d'abord (le
     * serveur de langage y dit ses erreurs et ses avertissements),
     * les signes mésappariés de l'appariement ensuite (toujours des
     * erreurs) — le harnais les lit.
     *
     * @param line l'indice de la ligne
     * @return les view.diagnostics, jamais null
     */
    public List<DiagnosticCard.Entry> diagnosticsOfLine(int line) {
        return view.diagnosticController.diagnosticsOfLine(line);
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
    List<DiagnosticCard.Fix> localFixesOf(
            DiagnosticsDocument.Diagnostic local, int lineStart, int lineEnd) {
        return view.diagnosticController.localFixesOf(local, lineStart, lineEnd);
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
        // LES CORRECTIFS DU SERVEUR EN TÊTE (la doctrine de la
        // référence : son menu d'ampoule y met les quickfixes AVANT
        // les intentions — le geste qui guérit se lit d'abord ; le
        // terrain : l'import manqué se corrige d'un clic SANS
        // chercher sous la fenêtre)
        String fixHead = view.popupStrings.fixTitle("");
        if (view.serverQuickActionProvider != null) {
            int caretOffset = Math.min(view.selection.caret(), view.buffer.length());
            int column = caretOffset - view.buffer.getLineStart(line);
            List<QuickActionCard.Entry> served =
                    view.serverQuickActionProvider.quickActionsAt(line, column);
            if (served != null) {
                for (QuickActionCard.Entry entry : served) {
                    if (entry.label() != null && entry.label().startsWith(fixHead)) {
                        actions.add(entry);
                    }
                }
            }
        }
        // LE REGISTRE DES ACTIONS D'ÉDITION (R-A) : la MÊME définition
        // que l'étage « Édition » du débordement — plus jamais deux
        // listes à tenir à la main
        for (ActionRegistry.Action action : view.editActions.live()) {
            actions.add(new QuickActionCard.Entry(
                    action.label(), action::run, action.glyph()));
        }
        // L'ENTOUREMENT (l'entourer de du rapport) : la sélection vivante
        // seule s'y propose (le rapport : « sélection de lignes »)
        if (view.hasSelection()) {
            actions.add(new QuickActionCard.Entry(
                    view.popupStrings.surroundRow(), this::showSurroundPopup,
                    QuickActionCard.Glyph.SURROUND));
        }
        // LES EXTRAITS (les extraits du rapport) : le registre vivant seul
        // s'y propose (l'hôte y pose ses squelettes)
        if (!view.snippetRegistry.snippets().isEmpty()) {
            actions.add(new QuickActionCard.Entry(
                    view.popupStrings.snippetsRow(), this::showSnippetsPopup,
                    QuickActionCard.Glyph.SNIPPET));
        }
        if (view.quickActionProvider != null) {
            int caretOffset = Math.min(view.selection.caret(), view.buffer.length());
            int column = caretOffset - view.buffer.getLineStart(line);
            List<QuickActionCard.Entry> hosted =
                    view.quickActionProvider.quickActionsAt(line, column);
            if (hosted != null) {
                actions.addAll(hosted);
            }
        }
        // les fonctions du serveur de langage se lisent APRÈS les
        // intentions de l'hôte (la façade y pose l'aller-à la
        // définition, les références, le renommage, le formatage —
        // les CORRECTIONS y sont déjà en tête, elles ne s'y répètent
        // pas)
        if (view.serverQuickActionProvider != null) {
            int caretOffset = Math.min(view.selection.caret(), view.buffer.length());
            int column = caretOffset - view.buffer.getLineStart(line);
            List<QuickActionCard.Entry> served =
                    view.serverQuickActionProvider.quickActionsAt(line, column);
            if (served != null) {
                for (QuickActionCard.Entry entry : served) {
                    if (entry.label() == null || !entry.label().startsWith(fixHead)) {
                        actions.add(entry);
                    }
                }
            }
        }
        // LES ENTRÉES DE L'ASSISTANT (B2) se lisent EN DERNIER : les
        // intentions de l'éditeur, celles de l'hôte, les fonctions du
        // serveur — l'IA de l'hôte clôt la liste (elle ne se propose
        // que ce qu'elle sait servir : la façade décide, la vue y
        // ajoute ce qui se présente)
        if (view.assistantProvider != null) {
            int caretOffset = Math.min(view.selection.caret(), view.buffer.length());
            int column = caretOffset - view.buffer.getLineStart(line);
            List<QuickActionCard.Entry> assisted =
                    view.assistantProvider.quickActionsAt(line, column);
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
        if (line < 0 || line >= view.buffer.getLineCount()) {
            return false;
        }
        List<DiagnosticCard.Entry> found = diagnosticsOfLine(line);
        if (found.isEmpty()) {
            return false;
        }
        view.diagnosticCard.open(line, withUtilityFixes(line, found));
        // L'EXCLUSION MUTUELLE (D-P4) : la carte qui ouvre devient LA
        // carte flottante active — toute autre carte flottante ou à
        // champ vivante se range (l'ampoule d'avant meurt avec la
        // carte des actions rapides, l'info d'avant avec elle)
        view.popups.shown(view.diagnosticCard);
        view.invalidate();
        return true;
    }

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
     * @param found les view.diagnostics de la ligne, au moins un
     * @return les mêmes, la première entrée portant les correctifs en plus
     */
    List<DiagnosticCard.Entry> withUtilityFixes(int line,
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
        fixes.add(new DiagnosticCard.Fix(view.popupStrings.copyMessageRow(),
                () -> placeClipboard("diagnostic", copied)));
        int next = nextDiagnosticLine(line);
        if (next >= 0) {
            fixes.add(new DiagnosticCard.Fix(
                    view.popupStrings.nextProblemRow(next + 1), () -> {
                        view.caretTo(view.buffer.getLineStart(next));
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
    int nextDiagnosticLine(int line) {
        int last = Math.min(view.buffer.getLineCount() - 1,
                line + EditorView.NEXT_DIAGNOSTIC_SCAN);
        for (int at = line + 1; at <= last; at++) {
            if (!diagnosticsOfLine(at).isEmpty()) {
                return at;
            }
        }
        return -1;
    }

    /**
     * Ouvre la carte d'actions rapides de la ligne — l'ampoule de la
     * gouttière y va, l'hôte y va aussi.
     *
     * @param line l'indice de la ligne
     * @return vrai quand la carte s'est ouverte
     */
    public boolean openQuickActionsAtLine(int line) {
        if (line < 0 || line >= view.buffer.getLineCount()) {
            return false;
        }
        List<QuickActionCard.Entry> actions = quickActionsOfLine(line);
        if (actions.isEmpty()) {
            return false;
        }
        view.quickActionCard.open(line, actions);
        // L'EXCLUSION MUTUELLE : la carte d'ampoule devient LA carte
        // flottante active — la carte de diagnostic d'avant se range
        view.popups.shown(view.quickActionCard);
        view.invalidate();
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
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        int line = view.buffer.lineOfOffset(caret);
        view.quickActionCard.open(line, entries);
        // L'EXCLUSION MUTUELLE : la carte d'ampoule devient LA carte
        // flottante active — la carte de diagnostic d'avant se range
        view.popups.shown(view.quickActionCard);
        view.invalidate();
        return true;
    }

    /**
     * Les actions rapides vivantes de la ligne du curseur (l'ampoule
     * en vit — la trame les recalcule au caret et à la révision).
     */
    void updateQuickActions() {
        int caretOffset = Math.min(view.selection.caret(), view.buffer.length());
        int line = view.buffer.lineOfOffset(caretOffset);
        if (line == view.quickActionsLine && view.buffer.getRevision() == view.quickActionsRevision
                && caretOffset == view.quickActionsCaret) {
            return;
        }
        view.quickActionsLine = line;
        view.quickActionsRevision = view.buffer.getRevision();
        view.quickActionsCaret = caretOffset;
        view.quickActions = quickActionsOfLine(line);
        if (view.quickActionCard.isShown() && view.quickActionCard.line() != line) {
            // la carte suit sa ligne — le gestionnaire la range (sa
            // vie s'y lit)
            view.popups.dismiss(view.quickActionCard);
        }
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
    static PopupStyle restylePopupForTheme(PopupStyle base,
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
     * Ouvre la carte de retour d'un étirement : ses anciennes lignes
     * (celles de la référence) s'y liront, la pastille les y remettra.
     *
     * @param change l'étirement ouvert
     */
    void openRevertCard(LineChange change) {
        if (view.changeBase == null) {
            return;
        }
        String[] baseLines = LineDiffer.linesOf(view.changeBase);
        java.util.ArrayList<String> oldLines = new java.util.ArrayList<>(
                Math.max(0, change.oldEnd() - change.oldStart()));
        for (int at = Math.max(0, change.oldStart());
                at < Math.min(change.oldEnd(), baseLines.length); at++) {
            oldLines.add(baseLines[at]);
        }
        view.revertCard.open(change, oldLines);
        view.invalidate();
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
        if (view.changeBase == null || view.buffer == null || change == null) {
            return;
        }
        String[] baseLines = LineDiffer.linesOf(view.changeBase);
        int count = view.buffer.getLineCount();
        if (change.newStart() >= count) {
            // les lignes parties de la FIN : elles reviennent après elle
            String joined = view.changeBars.oldLinesJoined(baseLines, change, true);
            view.pendingEditLabel = "retour";
            view.editCommands.applyEdit(view.buffer.length(), view.buffer.length(), joined);
        } else if (change.newEnd() < count) {
            String joined = view.changeBars.oldLinesJoined(baseLines, change, false);
            view.pendingEditLabel = "retour";
            view.editCommands.applyEdit(view.buffer.getLineStart(change.newStart()),
                    view.buffer.getLineStart(change.newEnd()), joined);
        } else {
            // l'étirement court à la fin du document : la dernière
            // ligne n'a pas de saut après elle
            String joined = view.changeBars.oldLinesJoined(baseLines, change, false);
            view.pendingEditLabel = "retour";
            view.editCommands.applyEdit(view.buffer.getLineStart(change.newStart()),
                    view.buffer.length(), joined);
        }
        view.revertCard.close();
        view.invalidate();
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
        if (view.searchBar != null && view.searchBar.isShown()) {
            dismissSearchPopup();
            return;
        }
        if (view.searchBar == null) {
            view.searchBar = new SearchBar(view.dp(1));
            view.popupRegistry.registerLazy(view.searchBar::setStyle, null);
            view.searchBar.bind(view);
            // la barre s'instruit au gestionnaire — sa fermeture et sa
            // vie y demeurent (l'inscription unique de toutes les
            // view.popups, D-P4)
            view.popups.register(view.searchBar, PopupHost.Role.KEYBOARD,
                    view.searchBar::hide, view.searchBar::isShown);
        }
        view.searchBar.show();
        // L'EXCLUSION MUTUELLE (D-P4) : la barre qui ouvre devient LA
        // carte active — toute carte flottante ou à champ vivante se
        // range (l'ouverture exclusive d'une carte à la fois)
        view.popups.shown(view.searchBar);
        // la carte naît clavier levé : le champ de requête attend une
        // frappe — le clavier logiciel se montre dès l'ouverture, sinon
        // le doigt qui vise le champ ne lève jamais rien (la carte ne
        // prend jamais le focus elle-même : le clavier reste à l'éditeur)
        view.imeReporter().openKeyboard();
        view.invalidate();
    }

    /**
     * Range la carte de recherche (la croix, la bascule) : la
     * requête se vide, la recherche se range avec.
     */
    public void dismissSearchPopup() {
        if (view.searchBar != null && view.searchBar.isShown()) {
            view.popups.dismiss(view.searchBar);
            view.searchFlows().clearSearch();
            view.invalidate();
        }
    }

    /**
     * La carte « aller à la ligne », dessinée dans la vue,
     * posée au caret, le clavier délégué — les chiffres s'y posent, la
     * validation y va, la croix la range. La
     * même bascule, le même rangement que la recherche.
     */
    public void toggleGotoPopup() {
        if (view.gotoBar != null && view.gotoBar.isShown()) {
            dismissGotoPopup();
            return;
        }
        if (view.gotoBar == null) {
            view.gotoBar = new GotoBar(view.dp(1));
            view.popupRegistry.registerLazy(view.gotoBar::setStyle, view.gotoBar::setStrings);
            view.gotoBar.bind(view);
            // la barre s'instruit au gestionnaire (l'inscription unique)
            view.popups.register(view.gotoBar, PopupHost.Role.KEYBOARD,
                    view.gotoBar::hide, view.gotoBar::isShown);
        }
        view.gotoBar.show();
        // L'EXCLUSION MUTUELLE : la barre qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        view.popups.shown(view.gotoBar);
        // la carte naît clavier levé : les chiffres attendent une
        // frappe — même règle que la recherche
        view.imeReporter().openKeyboard();
        view.invalidate();
    }

    /** Range la carte « aller à la ligne ». */
    public void dismissGotoPopup() {
        if (view.gotoBar != null && view.gotoBar.isShown()) {
            view.popups.dismiss(view.gotoBar);
            view.invalidate();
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
        if (view.renameBar == null) {
            view.renameBar = new RenameCard(view.dp(1));
            view.popupRegistry.registerLazy(view.renameBar::setStyle, null);
            view.renameBar.bind(view);
            // la carte s'instruit au gestionnaire (l'inscription unique)
            view.popups.register(view.renameBar, PopupHost.Role.KEYBOARD,
                    view.renameBar::hide, view.renameBar::isShown);
        }
        view.renameBar.setStyle(view.popupStyle);
        view.renameBar.show(symbol, target);
        // L'EXCLUSION MUTUELLE : la carte qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        view.popups.shown(view.renameBar);
        view.imeReporter().openKeyboard();
        view.invalidate();
    }

    /** Range la carte « renommer le symbole ». */
    public void dismissRenamePopup() {
        if (view.renameBar != null && view.renameBar.isShown()) {
            view.popups.dismiss(view.renameBar);
            view.invalidate();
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
        if (view.aiEditBar == null) {
            view.aiEditBar = new AiEditBar(view.dp(1));
            view.popupRegistry.registerLazy(view.aiEditBar::setStyle, view.aiEditBar::setStrings);
            view.aiEditBar.bind(view);
            // la barre s'instruit au gestionnaire (l'inscription unique)
            view.popups.register(view.aiEditBar, PopupHost.Role.KEYBOARD,
                    view.aiEditBar::hide, view.aiEditBar::isShown);
        }
        view.aiEditBar.setStyle(view.popupStyle);
        view.aiEditBar.setStrings(view.popupStrings);
        view.aiEditBar.show(target);
        // L'EXCLUSION MUTUELLE : la barre qui ouvre devient LA carte
        // active — toute carte flottante ou à champ vivante se range
        view.popups.shown(view.aiEditBar);
        // la barre naît clavier levé : l'instruction attend une
        // frappe — même règle que la recherche
        view.imeReporter().openKeyboard();
        view.invalidate();
    }

    /** Range la barre d'instruction de l'assistant. */
    public void dismissAiEditPopup() {
        if (view.aiEditBar != null && view.aiEditBar.isShown()) {
            view.popups.dismiss(view.aiEditBar);
            view.invalidate();
        }
    }

    /** La barre d'instruction de l'assistant, null si jamais ouverte. */
    public AiEditBar aiEditBar() {
        return view.aiEditBar;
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
        if (view.aiDiffCard == null) {
            view.aiDiffCard = new AiDiffCard(view.dp(1));
            view.popupRegistry.registerLazy(view.aiDiffCard::setStyle, view.aiDiffCard::setStrings);
            view.aiDiffCard.bind(view, verdicts);
            view.popups.register(view.aiDiffCard, PopupHost.Role.FLOATING,
                    view.aiDiffCard::close, view.aiDiffCard::isShown);
        } else {
            view.aiDiffCard.bind(view, verdicts);
        }
        view.aiDiffCard.setStyle(view.popupStyle);
        view.aiDiffCard.setStrings(view.popupStrings);
        view.aiDiffCard.open(instruction, beforeText, afterText);
        view.popups.shown(view.aiDiffCard);
        view.invalidate();
    }

    /** Range l'aperçu de la modification de l'assistant. */
    public void dismissAiDiffPopup() {
        if (view.aiDiffCard != null && view.aiDiffCard.isShown()) {
            view.popups.dismiss(view.aiDiffCard);
            view.invalidate();
        }
    }

    /** La carte de l'aperçu de l'assistant, null si jamais ouverte. */
    public AiDiffCard aiDiffCard() {
        return view.aiDiffCard;
    }

    /** La carte « renommer le symbole », null si jamais ouverte (le harnais la lit). */
    public RenameCard renameBar() {
        return view.renameBar;
    }

    /** La carte de recherche, null si jamais ouverte (le harnais la lit). */
    public SearchBar searchBar() {
        return view.searchBar;
    }

    /** La carte « aller à la ligne », null si jamais ouverte (le harnais la lit). */
    public GotoBar gotoBar() {
        return view.gotoBar;
    }

    /**
     * LES CARTES VIVANTES du registre des popups (l'ordre du
     * registre est l'ordre d'application du style — les cartes
     * paresseuses s'y joignent à leur naissance).
     */
    void registerPopupStyleSinks() {
        view.popupRegistry.register(view.infoPopup::setStyle, null);
        view.popupRegistry.register(view.completionCard::setStyle, null);
        view.popupRegistry.register(view.signatureCard::setStyle, null);
        view.popupRegistry.register(view.selectionBar::setStyle, null);
        view.popupRegistry.register(view.overflowCard::setStyle, null);
        view.popupRegistry.register(view.historyCard::setStyle, null);
        view.popupRegistry.register(view.revertCard::setStyle, null);
        view.popupRegistry.register(view.usageCard::setStyle, null);
        view.popupRegistry.register(view.colorPickerCard::setStyle, null);
        view.popupRegistry.register(view.diagnosticCard::setStyle, null);
        view.popupRegistry.register(view.quickActionCard::setStyle, null);
    }

    void registerPopups() {
        view.popups.register(view.infoPopup, PopupHost.Role.FLOATING,
                view.infoPopup::dismiss, () -> view.infoPopup.text() != null);
        view.popups.register(view.usageCard, PopupHost.Role.FLOATING,
                view.usageCard::close, view.usageCard::isShown);
        view.popups.register(view.colorPickerCard, PopupHost.Role.FLOATING,
                view.colorPickerCard::close, view.colorPickerCard::isShown);
        view.popups.register(view.diagnosticCard, PopupHost.Role.FLOATING,
                view.diagnosticCard::close, view.diagnosticCard::isShown);
        view.popups.register(view.quickActionCard, PopupHost.Role.FLOATING,
                view.quickActionCard::close, view.quickActionCard::isShown);
        view.popups.register(view.completionCard, PopupHost.Role.TYPING,
                () -> view.completionCard.set(List.of(), ""),
                view.completionCard::isShown);
        view.popups.register(view.signatureCard, PopupHost.Role.TYPING,
                () -> view.signatureCard.set(List.of(), 0, 0),
                view.signatureCard::isShown);
        view.popups.register(view.selectionBar, PopupHost.Role.SELECTION,
                view.selectionBar::hide, view.selectionBar::isShown);
        view.popups.register(view.overflowCard, PopupHost.Role.SELECTION,
                view.overflowCard::close, view.overflowCard::isShown);
        view.popups.register(view.historyCard, PopupHost.Role.SELECTION,
                view.historyCard::close, view.historyCard::isShown);
        // LA PASTILLE DU DIAGNOSTIC (A1) : son état vivait HORS du
        // gestionnaire — le changement de document la laissait vivre
        // trois secondes dans le texte neuf, tapable. Elle s'inscrit
        // au rôle ANCRE : la perte de contexte seule la range (ni
        // l'exclusion mutuelle — le doigt doit la TAPER, ni le tap au
        // texte — le tap suivant la DÉPLACE), sa fermeture vit dans
        // LA liste du gestionnaire, nulle seconde liste de fermeture
        // ne naît
        view.popups.register(view.badgePop, PopupHost.Role.ANCHOR,
                view::dismissDiagnosticBadge,
                () -> view.diagnosticBadgeLine >= 0
                        && System.nanoTime() <= view.diagnosticBadgeUntilNanos);
        view.popups.setAnnouncer(card -> {
            String label = announcedPopupLabel(card);
            view.lastAnnouncedPopupLabel = label;
            view.announceForAccessibility(label);
        });
    }

    /**
     * La dernière annonce d'ouverture (le harnais la lit — vide :
     * aucune depuis la naissance).
     *
     * @return le libellé annoncé, vide quand rien ne s'ouvrit
     */
    public String lastAnnouncedPopupLabel() {
        return view.lastAnnouncedPopupLabel;
    }

    /**
     * Le libellé annoncé à l'ouverture d'une carte (l'annonce de la
     * source unique — les rangées en nœuds virtuels viendront avec
     * l'accessibilité des cartes, D-P8).
     */
    String announcedPopupLabel(Object card) {
        if (card == view.infoPopup) {
            return view.assistantAnnounced ? view.popupStrings.aiAnnounced()
                    : "Documentation ouverte";
        }
        if (card == view.usageCard) {
            return "Liste des usages ouverte";
        }
        if (card == view.colorPickerCard) {
            return "Sélecteur de couleur ouvert";
        }
        if (card == view.diagnosticCard) {
            return "Diagnostics ouverts";
        }
        if (card == view.quickActionCard) {
            return "Actions rapides ouvertes";
        }
        if (card == view.searchBar) {
            return "Recherche ouverte";
        }
        if (card == view.gotoBar) {
            return "Aller à la ligne ouvert";
        }
        if (card == view.renameBar) {
            return "Renommer le symbole ouvert";
        }
        if (card == view.aiEditBar) {
            return "Modification par instruction ouverte";
        }
        if (card == view.aiDiffCard) {
            return "Aperçu de la modification ouverte";
        }
        if (card == view.targetCard) {
            return "Choix de cibles ouvert";
        }
        if (card == view.problemsCard) {
            return "Liste des problèmes ouverte";
        }
        if (card == view.clipboardCard) {
            return "Historique du presse-papiers ouvert";
        }
        if (card == view.structureCard) {
            return "Structure du fichier ouverte";
        }
        if (card == view.importBubbleCard) {
            return "Suggestion d'import ouverte";
        }
        if (card == view.previewCard) {
            return "Définition en aperçu ouverte";
        }
        if (card == view.gotoCard) {
            return "Aller au symbole ouvert";
        }
        if (card == view.recentCard) {
            return "Fichiers récents ouverts";
        }
        if (card == view.renamePreviewCard) {
            return "Aperçu du renommage ouvert";
        }
        if (card == view.surroundCard) {
            return "Entourer de ouvert";
        }
        if (card == view.snippetCard) {
            return "Extraits ouverts";
        }
        return "Carte ouverte";
    }

    /**
     * La carte ouverte qui reçoit le clavier (la règle des popups
     * dessinées dans la vue) : la recherche, l'aller-à ou le
     * renommage montrés, aucune sinon.
     */
    KeyboardCard openCard() {
        if (view.searchBar != null && view.searchBar.isShown()) {
            return view.searchBar;
        }
        if (view.gotoBar != null && view.gotoBar.isShown()) {
            return view.gotoBar;
        }
        if (view.renameBar != null && view.renameBar.isShown()) {
            return view.renameBar;
        }
        // LA BARRE D'INSTRUCTION DE L'ASSISTANT reçoit le clavier
        // pareillement : l'instruction s'y écrit à la frappe (le
        // tampon ne bouge pas)
        if (view.aiEditBar != null && view.aiEditBar.isShown()) {
            return view.aiEditBar;
        }
        // la STRUCTURE (la structure du fichier) reçoit le clavier pareillement : le
        // FILTRE s'y vit à la frappe (les lettres tapées y
        // resserrent la liste, le tampon ne bouge pas)
        if (view.structureCard != null && view.structureCard.isShown()) {
            return view.structureCard;
        }
        // L'ALLER AU SYMBOLE reçoit le clavier pareillement : son
        // FILTRE s'y vit à la frappe (la carte de l'aller — les
        // lettres tapées y resserrent la liste, le tampon ne bouge
        // pas)
        if (view.gotoCard != null && view.gotoCard.isShown()) {
            return view.gotoCard;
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
        view.assistantAnnounced = false;
        view.infoPopup.show(null, text, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        view.popups.shown(view.infoPopup);
        view.invalidate();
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
        view.assistantAnnounced = false;
        view.infoPopup.show(title, body, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active
        view.popups.shown(view.infoPopup);
        view.invalidate();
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
        view.assistantAnnounced = false;
        view.infoPopup.show(title, body, markdown, line, column);
        // L'EXCLUSION MUTUELLE : la popup qui ouvre devient LA carte
        // flottante active
        view.popups.shown(view.infoPopup);
        view.invalidate();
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
        view.assistantAnnounced = true;
        view.infoPopup.show(view.popupStrings.assistant(), body, markdown,
                line, column);
        view.popups.shown(view.infoPopup);
        view.invalidate();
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
        if (!view.infoPopup.replace(text, markdown, line, column)) {
            return false;
        }
        view.invalidate();
        return true;
    }

    /** La ligne d'ancrage de la popup (-1 : aucune). */
    public int infoPopupLine() {
        return view.infoPopup.line();
    }

    /** La colonne d'ancrage de la popup (-1 : aucune). */
    public int infoPopupColumn() {
        return view.infoPopup.column();
    }

    /**
     * Branche un fournisseur d'info (null débranche : l'index local
     * reprend la popup).
     *
     * @param provider le fournisseur, ou null
     */
    public void setInfoProvider(EditorView.InfoPopupProvider provider) {
        view.infoProvider = provider;
    }

    /**
     * Masque la popup d'info. La carte d'attente ARMÉE (une réponse
     * en vol) emporte son vol : fermer la question, c'est l'abandonner
     * — l'action d'annulation posée par {@link #setInfoCancelAction}
     * s'y exécute (le bouton ANNULER et la croix y valent le même
     * geste).
     */
    public void dismissInfoPopup() {
        if (view.infoPopup.cancelArmed() && view.infoCancelAction != null) {
            view.infoCancelAction.run();
        }
        if (view.infoPopup.text() != null) {
            view.popups.dismiss(view.infoPopup);
            view.invalidate();
        }
    }

    /** La popup d'info est-elle visible ? */
    public boolean isInfoPopupVisible() {
        return view.infoPopup.text() != null;
    }

    /**
     * Le texte de la popup d'info (le harnais le vérifie, l'hôte peut
     * le journaliser).
     *
     * @return le texte affiché, null si masquée
     */
    public String infoPopupText() {
        return view.infoPopup.text();
    }

    /**
     * Le défilement du corps de la popup d'info (le harnais y éprouve
     * le doigt qui traîne — le corps balisé qui dépasse se défile au
     * lieu de se couper).
     *
     * @return le défilement courant (px), 0 si rien ne se défile
     */
    public float infoPopupScrollY() {
        return view.infoPopup.scrollY();
    }

    /**
     * La pose de la popup d'info (le harnais y vise le doigt du
     * défilement du corps) ; une pose vide dit « jamais posée ».
     *
     * @return la pose de la dernière trame, jamais null
     */
    public android.graphics.RectF infoPopupBox() {
        return view.infoPopup.box();
    }

    /**
     * La pose du bouton ANNULER de la popup d'info (la dernière trame
     * l'a posée — le harnais y vise le doigt ; vide quand le bouton
     * ne vit pas).
     *
     * @return la pose du bouton, une copie
     */
    public android.graphics.RectF infoPopupCancelRect() {
        return view.infoPopup.cancelRect();
    }

    /**
     * Le bouton ANNULER est-il armé ? (Une réponse en vol — le
     * harnais le vérifie.)
     *
     * @return vrai quand le bouton vit
     */
    public boolean isInfoCancelArmed() {
        return view.infoPopup.cancelArmed();
    }

    /**
     * Le titre de la popup d'info (le mot questionné de la
     * documentation rapide — le harnais le vérifie).
     *
     * @return le titre affiché, null si aucun ou masquée
     */
    public String infoPopupTitle() {
        return view.infoPopup.title();
    }

    /**
     * Le doigt sur le SOULIGNÉ ROUGE d'un diagnostic (le signe
     * mésapparié, à une colonne près) : la carte de diagnostic de la
     * ligne s'y ouvre — le curseur ne bouge pas.
     *
     * @param offset le tap le plus proche du doigt
     * @return vrai quand un souligné a pris le geste
     */
    boolean openDiagnosticAtTap(int offset) {
        int line = view.buffer.lineOfOffset(Math.min(offset, view.buffer.length()));
        int column = Math.min(offset, view.buffer.length()) - view.buffer.getLineStart(line);
        // LES DIAGNOSTICS DU SERVEUR D'ABORD (leur plage exacte — la
        // leçon de la référence : findHighlightByOffset à l'OFFSET du
        // doigt, jamais la ligne entière) : le serveur dit sa plage
        if (view.diagnosticProvider != null
                && view.diagnosticProvider.diagnosticCovers(line, column)
                && openDiagnosticsAtLine(line)) {
            return true;
        }
        if (view.diagnostics == null || view.analysisRevision != view.buffer.getRevision()) {
            return false;
        }
        for (DiagnosticsDocument.Diagnostic local
                : view.diagnostics.betweenLines(line, line)) {
            int startCol = local.start() - view.buffer.getLineStart(line);
            int endCol = local.end() - view.buffer.getLineStart(line);
            if (column >= startCol - 1 && column <= endCol + 1) {
                return openDiagnosticsAtLine(line);
            }
        }
        return false;
    }

    /** Le commentaire de ligne se pose ou se retire sur l'étendue. */
    public void toggleLineComment() {
        view.editCommands.toggleLineComment();
    }

    /** Copie la sélection au presse-papiers du système. */
    public void copySelection() {
        view.editCommands.copySelection();
    }

    /** Colle le presse-papiers sur la sélection (au curseur sinon). */
    public void pasteFromClipboard() {
        view.editCommands.pasteFromClipboard();
    }

    /** Copie tout le document au presse-papiers du système. */
    public void copyAllText() {
        view.editCommands.copyAllText();
    }

    /**
     * La documentation rapide du mot sélectionné : la popup d'info
     * y répond (le fournisseur de l'hôte d'abord, l'index local
     * sinon) — le « i » de la barre de sélection.
     */
    public void showSelectionDocs() {
        if (!view.hasSelection()) {
            return;
        }
        int start = view.selectionStart();
        int end = view.selectionEnd();
        // LE SYMBOLE DE LA SÉLECTION (le défaut du terrain : une
        // sélection large — plusieurs lignes, ou le document entier
        // après « Tout sélectionner » — partait TELLE QUELLE comme mot
        // questionné : le titre devenait tout le texte, la question
        // au serveur aussi). Une sélection courte d'une ligne reste le
        // mot demandé ; sinon le premier identifiant de la sélection
        // porte la question.
        boolean oneLine = view.buffer.lineOfOffset(start)
                == view.buffer.lineOfOffset(Math.max(start, end - 1));
        if (!oneLine || end - start > EditorView.INFO_SELECTION_MAX) {
            int from = start;
            while (from < end
                    && !CaretAndViewport.isWordChar(view.buffer.charAt(from))) {
                from++;
            }
            int to = from;
            while (to < end && to - from < EditorView.INFO_SELECTION_MAX
                    && CaretAndViewport.isWordChar(view.buffer.charAt(to))) {
                to++;
            }
            if (to == from) {
                return;
            }
            start = from;
            end = to;
        }
        int line = view.buffer.lineOfOffset(start);
        showSymbolInfo(start, end, line, start - view.buffer.getLineStart(line));
    }

    /** Une rangée de navigation du code, si le serveur sait résoudre la cible. */
    void addCodeTarget(List<OverflowCard.Row> rows, EditorView.CodeTarget target,
            String label, QuickActionCard.Glyph glyph) {
        if (view.codeNavigator.available(target)) {
            final EditorView.CodeNavigator navigator = view.codeNavigator;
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
        if (view.overflowCard.isShown()) {
            view.popups.dismiss(view.overflowCard);
            view.invalidate();
            return;
        }
        List<OverflowCard.Section> families = new ArrayList<>();
        List<OverflowCard.Row> navigation = new ArrayList<>();
        navigation.add(new OverflowCard.Row(view.popupStrings.gotoLineRow(),
                this::toggleGotoPopup, QuickActionCard.Glyph.GOTO));
        navigation.add(new OverflowCard.Row(view.popupStrings.searchRow(),
                this::toggleSearchPopup, QuickActionCard.Glyph.SEARCH));
        // LES USAGES du symbole au curseur (la leçon de la référence :
        // son menu y porte Find Usages — la carte liste chaque
        // occurrence, le choix y navigue)
        if (!view.searchFlows().wordAtCaret().isEmpty()) {
            navigation.add(new OverflowCard.Row(
                    view.popupStrings.usagesRow(view.searchFlows().wordAtCaret()),
                    this::showUsagesPopup, QuickActionCard.Glyph.QUOTES));
        }
        // LA NAVIGATION DU SERVEUR (définition, aperçu, déclaration,
        // implémentation, type) : seules les cibles que le serveur
        // branché sait résoudre se proposent, au symbole sous le curseur
        if (view.codeNavigator != null && !view.searchFlows().wordAtCaret().isEmpty()) {
            addCodeTarget(navigation, EditorView.CodeTarget.DEFINITION,
                    view.popupStrings.definitionRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, EditorView.CodeTarget.DEFINITION_PREVIEW,
                    view.popupStrings.definitionPreviewRow(), QuickActionCard.Glyph.EYE);
            addCodeTarget(navigation, EditorView.CodeTarget.DECLARATION,
                    view.popupStrings.declarationRow(), QuickActionCard.Glyph.GOTO);
            // LE SUPER (la méthode de base d'une redéfinition, sinon le
            // supertype direct) : le contrat expérimental des serveurs
            // assemblés — l'annonce y conditionne la rangée
            addCodeTarget(navigation, EditorView.CodeTarget.SUPER,
                    view.popupStrings.superRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, EditorView.CodeTarget.IMPLEMENTATION,
                    view.popupStrings.implementationRow(), QuickActionCard.Glyph.GOTO);
            addCodeTarget(navigation, EditorView.CodeTarget.TYPE_DEFINITION,
                    view.popupStrings.typeDefinitionRow(), QuickActionCard.Glyph.GOTO);
        }
        // LA LISTE DES PROBLÈMES (la liste des problèmes) : les view.diagnostics du document
        // y parcourent (le choix y navigue)
        if (!problemsOfDocument().isEmpty()) {
            navigation.add(new OverflowCard.Row(view.popupStrings.problemsRow(),
                    this::showProblemsPopup, QuickActionCard.Glyph.PROBLEM));
        }
        // L'ALLER AU SYMBOLE / FICHIER (l'aller au symbole du rapport) : le
        // fournisseur vivant seul y propose (la façade du serveur y
        // rend les symboles de l'espace de travail, l'hôte ses
        // fichiers)
        if (view.gotoProvider != null) {
            navigation.add(new OverflowCard.Row(view.popupStrings.gotoSymbolRow(),
                    () -> showGotoPopup(view.gotoProvider.get()),
                    QuickActionCard.Glyph.TREE));
        }
        // LES FICHIERS RÉCENTS (les fichiers récents du rapport) : la
        // mémoire vivante seule y propose (les fichiers et les
        // emplacements d'avant)
        if (!view.recentFiles.isEmpty()) {
            navigation.add(new OverflowCard.Row(view.popupStrings.recentFilesRow(),
                    this::showRecentFilesPopup, QuickActionCard.Glyph.SNIPPET));
        }
        families.add(new OverflowCard.Section(view.popupStrings.navigation(),
                navigation));
        // LE REGISTRE DES ACTIONS D'ÉDITION (R-A) : la MÊME
        // définition que la carte d'actions rapides — l'étage se
        // construit tel quel (la disponibilité y vit au registre)
        List<OverflowCard.Row> edition = new ArrayList<>();
        for (ActionRegistry.Action action : view.editActions.live()) {
            edition.add(new OverflowCard.Row(action.label(), action::run,
                    action.glyph()));
        }
        families.add(new OverflowCard.Section(view.popupStrings.edition(), edition));
        // LE PRESSE-PAPIERS et SON HISTORIQUE (l'historique du presse-papiers — les dernières
        // copies s'y reprennent, le collage d'avant renaît au
        // doigt : la copie posée l'y propose)
        List<OverflowCard.Row> papiers = new ArrayList<>();
        papiers.add(new OverflowCard.Row(view.popupStrings.cutRow(),
                this::cutSelection, QuickActionCard.Glyph.CUT));
        papiers.add(new OverflowCard.Row(view.popupStrings.selectAllRow(),
                view::selectAll, QuickActionCard.Glyph.SELECT_ALL));
        papiers.add(new OverflowCard.Row(view.popupStrings.quitSelectionRow(),
                this::clearSelection, QuickActionCard.Glyph.CLOSE));
        if (!view.clipboardHistory.isEmpty()) {
            papiers.add(new OverflowCard.Row(view.popupStrings.clipboardHistoryRow(),
                    this::showClipboardHistoryPopup,
                    QuickActionCard.Glyph.CLIPBOARD));
        }
        families.add(new OverflowCard.Section(view.popupStrings.clipboardFamily(),
                papiers));
        if (view.hasSelection()) {
            families.add(new OverflowCard.Section(view.popupStrings.historyFamily(),
                    List.of(new OverflowCard.Row(view.popupStrings.selectionHistoryRow(),
                            this::showHistoryPopup,
                            QuickActionCard.Glyph.HISTORY))));
        }
        List<OverflowCard.Row> hosts = new ArrayList<>();
        for (SelectionBar.HostAction action : view.selectionBar.hostOverflowActions()) {
            hosts.add(new OverflowCard.Row(action.label(), action.action()));
        }
        if (!hosts.isEmpty()) {
            families.add(new OverflowCard.Section(view.popupStrings.hostFamily(), hosts));
        }
        view.overflowCard.openSections(families);
        view.invalidate();
    }

    /**
     * Les problèmes du document (la liste des problèmes) : le débordement y lit sa
     * disponibilité (la liste ne s'y propose qu'à un document qui
     * porte des problèmes).
     */
    List<DiagnosticCard.Entry> problemsOfDocument() {
        List<DiagnosticCard.Entry> found = new ArrayList<>();
        int lastLine = view.buffer.getLineCount() - 1;
        for (int line = 0; line <= lastLine; line++) {
            found.addAll(diagnosticsOfLine(line));
        }
        return found;
    }

    /**
     * La sélection passe en MAJUSCULES — une unité d'annulation, un
     * geste pour l'historique. Sans sélection vivante, rien ne se
     * paye.
     */
    public void uppercaseSelection() {
        if (!view.hasSelection()) {
            return;
        }
        view.pendingEditLabel = "casse";
        view.editCommands.applyEdit(view.selectionStart(), view.selectionEnd(),
                view.selectedText().toString().toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * La sélection passe en minuscules — une unité d'annulation, un
     * geste pour l'historique.
     */
    public void lowercaseSelection() {
        if (!view.hasSelection()) {
            return;
        }
        view.pendingEditLabel = "casse";
        view.editCommands.applyEdit(view.selectionStart(), view.selectionEnd(),
                view.selectedText().toString().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Duplique la ligne (celle de la sélection, celle du curseur
     * sinon) : sa copie se pose dessous, le curseur y descend — une
     * unité d'annulation, un geste pour l'historique.
     */
    public void duplicateLine() {
        if (view.buffer.getLineCount() == 0) {
            return;
        }
        int line = view.buffer.lineOfOffset(Math.min(view.selectionStart(), view.buffer.length()));
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        String carried = view.buffer.getText(lineStart, lineEnd).toString();
        view.pendingEditLabel = "duplication";
        try (TextTransaction transaction = view.undoStack.newTransaction()) {
            transaction.replace(lineEnd, lineEnd, "\n" + carried);
        }
        view.caretViewport.caretTo(lineEnd + 1 + carried.length());
        view.invalidate();
    }

    /**
     * Supprime les lignes de la sélection (celle du curseur sinon) —
     * le saut de fin compris, une unité d'annulation, un geste pour
     * l'historique. La dernière ligne du document garde son saut
     * d'avant : le tampon demeure cohérent.
     */
    public void deleteLines() {
        int lineCount = view.buffer.getLineCount();
        if (lineCount == 0) {
            return;
        }
        int from = view.buffer.lineOfOffset(Math.min(view.selectionStart(), view.buffer.length()));
        int to = Math.min(view.buffer.lineOfOffset(
                Math.max(view.selectionEnd(), view.selection.caret())), lineCount - 1);
        int start = view.buffer.getLineStart(from);
        int end = to + 1 < lineCount
                ? view.buffer.getLineStart(to + 1) : view.buffer.length();
        if (end <= start) {
            return;
        }
        view.pendingEditLabel = "suppression de ligne";
        try (TextTransaction transaction = view.undoStack.newTransaction()) {
            transaction.replace(start, end, "");
        }
        view.caretViewport.clampCaret();
        view.invalidate();
    }

    /**
     * L'historique local du document (le harnais le lit, l'hôte peut
     * le vider à l'ouverture d'un autre fichier).
     *
     * @return l'historique local, jamais null
     */
    public LocalHistory localHistory() {
        return view.localHistory;
    }

    /**
     * La carte de l'historique local (le harnais la lit).
     *
     * @return la carte, jamais null
     */
    public HistoryCard historyCard() {
        return view.historyCard;
    }

    /**
     * Ouvre la carte de l'historique local de la sélection (la ligne
     * du curseur sans sélection) : les traces qui touchent la plage, du
     * dernier au premier — l'histoire d'une partie du code.
     */
    public void showHistoryPopup() {
        int from = view.buffer.lineOfOffset(Math.min(view.selectionStart(), view.buffer.length()));
        int to = view.buffer.lineOfOffset(Math.max(view.selectionEnd(), view.selection.caret()));
        to = Math.min(to, view.buffer.getLineCount() - 1);
        view.historyCard.open(view.localHistory.between(from, to), from + 1, to + 1);
        view.invalidate();
    }

    /**
     * Branche le fournisseur d'usages (null débranche : la recherche
     * du document reprend la carte entière).
     *
     * @param provider le fournisseur, ou null
     */
    public void setUsageProvider(EditorView.UsageProvider provider) {
        view.usageProvider = provider;
    }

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
        String symbol = view.searchFlows().wordAtCaret();
        if (symbol.isEmpty()) {
            return;
        }
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        // LA POSITION DU SYMBOLE, À SON DÉBUT (le long-clic place le
        // curseur à la FIN du mot sélectionné : une colonne hors du
        // jeton faisait répondre « aucune occurrence » au serveur —
        // la même leçon que l'aller-à la définition)
        int symbolOffset = view.completionEngine().symbolOffsetAtCaret();
        int line = view.buffer.lineOfOffset(symbolOffset);
        // LE REPLI D'ABORD (la carte vit immédiate — la recherche du
        // document est locale et synchrone) ; le fournisseur répondra
        // s'il sait : sa réponse REMPLACE la liste (la présentation ne
        // change JAMAIS : la carte des usages, toujours)
        view.usageCard.open(symbol, localUsages(symbol, caret));
        // L'EXCLUSION MUTUELLE : la carte des usages devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        view.popups.shown(view.usageCard);
        view.invalidate();
        if (view.usageProvider != null) {
            view.usageProvider.usagesFor(symbol, line,
                    symbolOffset - view.buffer.getLineStart(line),
                    usages -> view.post(() -> {
                        if (usages != null && !usages.isEmpty()) {
                            view.usageCard.open(symbol, usages);
                            view.invalidate();
                        }
                    }));
        }
    }

    /**
     * Les usages LOCAUX d'un symbole : le document dit ses occurrences
     * du mot (une fenêtre du tampon, jamais tout le document), chaque
     * rangée porte son extrait (B7) et sa navigation.
     */
    List<UsageCard.Usage> localUsages(String symbol, int caret) {
        return view.diagnosticController.localUsages(symbol, caret);
    }

    /** La carte des usages (le harnais la lit). */
    public UsageCard usageCard() {
        return view.usageCard;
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
        if (view.targetCard == null) {
            view.targetCard = new TargetCard(view.dp(1));
            view.popupRegistry.registerLazy(view.targetCard::setStyle, view.targetCard::setStrings);
            view.targetCard.bind(view);
            view.popups.register(view.targetCard, PopupHost.Role.FLOATING,
                    view.targetCard::close, view.targetCard::isShown);
        }
        view.targetCard.setStyle(view.popupStyle);
        view.targetCard.open(what, found);
        view.popups.shown(view.targetCard);
        view.invalidate();
    }

    /** La carte du choix de cibles, null si jamais ouverte (le harnais la lit). */
    public TargetCard targetCard() {
        return view.targetCard;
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
        int lastLine = view.buffer.getLineCount() - 1;
        for (int line = 0; line <= lastLine; line++) {
            for (DiagnosticCard.Entry entry : diagnosticsOfLine(line)) {
                final int problemLine = line;
                found.add(new ProblemsCard.Problem(entry.severity(),
                        entry.message(), line,
                        () -> view.caretViewport.caretTo(view.buffer.getLineStart(
                                Math.min(problemLine, view.buffer.getLineCount() - 1)))));
            }
        }
        if (found.isEmpty()) {
            return;
        }
        if (view.problemsCard == null) {
            view.problemsCard = new ProblemsCard(view.dp(1));
            view.popupRegistry.registerLazy(view.problemsCard::setStyle, view.problemsCard::setStrings);
            view.problemsCard.bind(view);
            view.popups.register(view.problemsCard, PopupHost.Role.FLOATING,
                    view.problemsCard::close, view.problemsCard::isShown);
        }
        view.problemsCard.setStyle(view.popupStyle);
        view.problemsCard.open(found);
        view.popups.shown(view.problemsCard);
        view.invalidate();
    }

    /**
     * L'HISTORIQUE DU PRESSE-PAPIERS (l'historique du presse-papiers du rapport des popups —
     * « Coller depuis l'historique ») : les dernières copies de
     * l'éditeur y vivent en rangée (l'aperçu tronqué, l'ancienneté à
     * droite), le choix d'une rangée y COLLE le texte au caret. La
     * mémoire vide n'ouvre rien.
     */
    public void showClipboardHistoryPopup() {
        if (view.clipboardHistory.isEmpty()) {
            return;
        }
        if (view.clipboardCard == null) {
            view.clipboardCard = new ClipboardCard(view.dp(1));
            view.popupRegistry.registerLazy(view.clipboardCard::setStyle, view.clipboardCard::setStrings);
            view.popups.register(view.clipboardCard, PopupHost.Role.FLOATING,
                    view.clipboardCard::close, view.clipboardCard::isShown);
        }
        view.clipboardCard.setStyle(view.popupStyle);
        view.clipboardCard.open(view.clipboardHistory.entries(),
                android.os.SystemClock.uptimeMillis());
        view.popups.shown(view.clipboardCard);
        view.invalidate();
    }

    /** La carte de l'historique du presse-papiers, null si jamais ouverte. */
    public ClipboardCard clipboardCard() {
        return view.clipboardCard;
    }

    /** La mémoire des copies (le harnais la lit). */
    public ClipboardHistory clipboardHistory() {
        return view.clipboardHistory;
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
        if (view.structureCard == null) {
            view.structureCard = new StructureCard(view.dp(1));
            view.popupRegistry.registerLazy(view.structureCard::setStyle, view.structureCard::setStrings);
            view.structureCard.bind(view);
            view.popups.register(view.structureCard, PopupHost.Role.KEYBOARD,
                    view.structureCard::close, view.structureCard::isShown);
        }
        view.structureCard.setStyle(view.popupStyle);
        view.structureCard.open(symbols);
        view.popups.shown(view.structureCard);
        view.invalidate();
    }

    /** La carte de structure, null si jamais ouverte (le harnais la lit). */
    public StructureCard structureCard() {
        return view.structureCard;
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
        if (view.importBubbleCard == null) {
            view.importBubbleCard = new ImportBubbleCard(view.dp(1));
            view.popupRegistry.registerLazy(view.importBubbleCard::setStyle, view.importBubbleCard::setStrings);
            view.importBubbleCard.bind(view);
            view.popups.register(view.importBubbleCard, PopupHost.Role.FLOATING,
                    view.importBubbleCard::close, view.importBubbleCard::isShown);
        }
        view.importBubbleCard.setStyle(view.popupStyle);
        view.importBubbleCard.open(word, candidates);
        view.popups.shown(view.importBubbleCard);
        view.invalidate();
    }

    /** La bulle de l'import, null si jamais ouverte (le harnais la lit). */
    public ImportBubbleCard importBubbleCard() {
        return view.importBubbleCard;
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
        if (view.previewCard == null) {
            view.previewCard = new PreviewCard(view.dp(1));
            view.popupRegistry.registerLazy(view.previewCard::setStyle, view.previewCard::setStrings);
            view.previewCard.bind(view);
            view.popups.register(view.previewCard, PopupHost.Role.FLOATING,
                    view.previewCard::close, view.previewCard::isShown);
        }
        view.previewCard.setStyle(view.popupStyle);
        view.previewCard.open(definition);
        view.popups.shown(view.previewCard);
        view.invalidate();
    }

    /** La carte de l'aperçu de définition, null si jamais ouverte. */
    public PreviewCard previewCard() {
        return view.previewCard;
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
        view.gotoProvider = provider;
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
        if (view.gotoCard == null) {
            view.gotoCard = new GotoCard(view.dp(1));
            view.popupRegistry.registerLazy(view.gotoCard::setStyle, view.gotoCard::setStrings);
            view.gotoCard.bind(view);
            view.popups.register(view.gotoCard, PopupHost.Role.KEYBOARD,
                    view.gotoCard::close, view.gotoCard::isShown);
        }
        view.gotoCard.setStyle(view.popupStyle);
        view.gotoCard.open(rows);
        view.popups.shown(view.gotoCard);
        view.invalidate();
    }

    /** La carte de l'aller au symbole, null si jamais ouverte. */
    public GotoCard gotoCard() {
        return view.gotoCard;
    }

    /**
     * LES FICHIERS RÉCENTS (les fichiers récents du rapport des popups) :
     * la mémoire vit chez la vue (l'hôte y pose ses view.documents, la
     * façade y suit les navigations), la carte y liste — les
     * fichiers d'abord, les emplacements ensuite (leur extrait s'y
     * lit), le choix y revient. La mémoire vide n'ouvre rien.
     */
    public void showRecentFilesPopup() {
        if (view.recentFiles.isEmpty()) {
            return;
        }
        if (view.recentCard == null) {
            view.recentCard = new RecentCard(view.dp(1));
            view.popupRegistry.registerLazy(view.recentCard::setStyle, view.recentCard::setStrings);
            view.recentCard.bind(view);
            view.popups.register(view.recentCard, PopupHost.Role.FLOATING,
                    view.recentCard::close, view.recentCard::isShown);
        }
        view.recentCard.setStyle(view.popupStyle);
        view.recentCard.open(view.recentFiles, android.os.SystemClock.uptimeMillis());
        view.popups.shown(view.recentCard);
        view.invalidate();
    }

    /** La carte des fichiers récents, null si jamais ouverte. */
    public RecentCard recentCard() {
        return view.recentCard;
    }

    /** LA MÉMOIRE DES RÉCENTS (le harnais la lit — l'hôte y pose). */
    public RecentFiles recentFiles() {
        return view.recentFiles;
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
        if (view.renamePreviewCard == null) {
            view.renamePreviewCard = new RenamePreviewCard(view.dp(1));
            view.popupRegistry.registerLazy(view.renamePreviewCard::setStyle, view.renamePreviewCard::setStrings);
            view.renamePreviewCard.bind(view, retained -> {
                // les remplacements retenus se posent EN UNE unité
                // d'annulation (la leçon du protocole : le renommage
                // entier se défait d'un geste)
                List<jo.pigma.lsp.LspTextEdit> edits = new ArrayList<>();
                for (RenamePreviewCard.Occurrence occurrence : retained) {
                    if (occurrence != null && occurrence.edits() != null) {
                        edits.addAll(occurrence.edits());
                    }
                }
                view.searchFlows().applyTextEdits(edits);
            });
            view.popups.register(view.renamePreviewCard, PopupHost.Role.FLOATING,
                    view.renamePreviewCard::close, view.renamePreviewCard::isShown);
        }
        view.renamePreviewCard.setStyle(view.popupStyle);
        view.renamePreviewCard.open(title, occurrences);
        view.popups.shown(view.renamePreviewCard);
        view.invalidate();
    }

    /** La carte de l'aperçu du renommage, null si jamais ouverte. */
    public RenamePreviewCard renamePreviewCard() {
        return view.renamePreviewCard;
    }

    /**
     * L'ENTOUREMENT (l'entourer de du rapport des popups) : la SÉLECTION
     * s'entoure d'un patron — les PAIRES de signes (parenthèses,
     * accolades, crochets, guillemets) et les BLOCS du langage
     * courant (la vue sait son langage). Sans sélection : rien (le
     * rapport : « sélection de lignes »).
     */
    public void showSurroundPopup() {
        if (!view.hasSelection()) {
            return;
        }
        if (view.surroundCard == null) {
            view.surroundCard = new SurroundCard(view.dp(1));
            view.popupRegistry.registerLazy(view.surroundCard::setStyle, view.surroundCard::setStrings);
            view.surroundCard.bind(view);
            view.popups.register(view.surroundCard, PopupHost.Role.FLOATING,
                    view.surroundCard::close, view.surroundCard::isShown);
        }
        view.surroundCard.setStyle(view.popupStyle);
        view.surroundCard.open(view.editCommands.surroundChoices());
        view.popups.shown(view.surroundCard);
        view.invalidate();
    }

    /** La carte de l'entourage, null si jamais ouverte. */
    public SurroundCard surroundCard() {
        return view.surroundCard;
    }

    /**
     * LES EXTRAITS (les extraits du rapport des popups — les « live
     * templates ») : la carte liste le registre (l'abréviation, l'
     * aperçu), le choix INSCRIT le squelette au caret et POSE LE CHAMP
     * sélectionné. Le registre vide n'ouvre rien.
     */
    public void showSnippetsPopup() {
        if (view.snippetRegistry.snippets().isEmpty()) {
            return;
        }
        if (view.snippetCard == null) {
            view.snippetCard = new SnippetCard(view.dp(1));
            view.popupRegistry.registerLazy(view.snippetCard::setStyle, view.snippetCard::setStrings);
            view.snippetCard.bind(view, view::insertSnippet);
            view.popups.register(view.snippetCard, PopupHost.Role.FLOATING,
                    view.snippetCard::close, view.snippetCard::isShown);
        }
        view.snippetCard.setStyle(view.popupStyle);
        view.snippetCard.open(view.snippetRegistry.snippets());
        view.popups.shown(view.snippetCard);
        view.invalidate();
    }

    /** La carte des extraits, null si jamais ouverte. */
    public SnippetCard snippetCard() {
        return view.snippetCard;
    }

    /** LE REGISTRE DES EXTRAITS (l'hôte y pose ses squelettes). */
    public SnippetRegistry snippetRegistry() {
        return view.snippetRegistry;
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
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        int line = view.buffer.lineOfOffset(caret);
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        // les bornes du littéral : le dièse étendu, les chiffres
        // hexadécimaux qui le suivent
        int start = caret;
        while (start > lineStart && isHexDigit(view.buffer.charAt(start - 1))) {
            start--;
        }
        if (start > lineStart && view.buffer.charAt(start - 1) == '#') {
            start--;
        }
        int end = caret;
        while (end < lineEnd && isHexDigit(view.buffer.charAt(end))) {
            end++;
        }
        int digits = end - start - 1;
        if (start >= lineEnd || view.buffer.charAt(start) != '#'
                || (digits != 3 && digits != 4 && digits != 6 && digits != 8)) {
            return;
        }
        String literal = view.buffer.getText(start, end).toString();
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
        final long literalRevision = view.buffer.getRevision();
        view.colorPickerCard.open(color, literalDigits, picked -> {
            // le littéral se remplace EN PLACE (sa largeur tient : la
            // forme courte quantifie au nibble — la leçon de la
            // référence) — SA révision se relit : le document a pu
            // bouger depuis l'ouverture (une annulation, une autre
            // frappe) ; l'ancienne plage ne vaut plus rien (le
            // harnais l'a épinglé : checkRange levait) — le littéral
            // se RETROUVE au caret au moment d'appliquer
            int freshStart = literalStart;
            int freshEnd = literalEnd;
            if (view.buffer.getRevision() != literalRevision) {
                int caretNow = Math.min(view.selection.caret(), view.buffer.length());
                int found = view.buffer.getText(
                        Math.max(0, caretNow - 32), caretNow).toString().lastIndexOf('#');
                if (found < 0) {
                    return;
                }
                freshStart = Math.max(0, caretNow - 32) + found;
                freshEnd = Math.min(view.buffer.length(), freshStart + 1 + literalDigits);
                if (freshEnd - freshStart != 1 + literalDigits) {
                    return;
                }
            }
            String fresh = ColorPickerCard.format(picked, literalDigits);
            view.pendingEditLabel = "couleur";
            view.editCommands.applyEdit(freshStart, freshEnd, fresh);
        });
        // L'EXCLUSION MUTUELLE : le sélecteur devient LA carte
        // flottante active — toute autre carte flottante ou à champ
        // vivante se range
        view.popups.shown(view.colorPickerCard);
        view.invalidate();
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
    boolean openColorPickerAtTap(int offset) {
        int caret = Math.min(offset, view.buffer.length());
        int line = view.buffer.lineOfOffset(caret);
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        // le littéral sous le doigt : le dièse et ses chiffres
        int start = caret;
        while (start > lineStart && isHexDigit(view.buffer.charAt(start - 1))) {
            start--;
        }
        boolean onHash = start > lineStart && view.buffer.charAt(start - 1) == '#';
        if (onHash) {
            start--;
        }
        int end = caret;
        while (end < lineEnd && isHexDigit(view.buffer.charAt(end))) {
            end++;
        }
        int digits = end - start - 1;
        if (!onHash || (digits != 3 && digits != 4 && digits != 6 && digits != 8)) {
            return false;
        }
        // le curseur se pose DANS le littéral (le picker s'y ancre),
        // le clavier ne s'y ouvre pas
        view.caretViewport.caretTo(start + 1);
        openColorPickerAtCaret();
        return view.colorPickerCard.isShown();
    }

    /** Le caractère est-il un chiffre hexadécimal. */
    static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    /** La carte du sélecteur de couleur (le harnais la lit). */
    public ColorPickerCard colorPickerCard() {
        return view.colorPickerCard;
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
        int start = Math.min(version.start(), view.buffer.length());
        int end = Math.min(version.end(), view.buffer.length());
        if (end < start) {
            end = start;
        }
        view.pendingEditLabel = "restauration";
        view.editCommands.applyEdit(start, end, version.before());
    }

    /**
     * Coupe la sélection : copie puis remplace par le vide (la barre
     * de sélection y porte sa pastille).
     */
    public void cutSelection() {
        if (!view.hasSelection()) {
            return;
        }
        view.editCommands.copySelection();
        view.editCommands.applyEdit(view.selectionStart(), view.selectionEnd(), "");
    }

    /** Range la sélection (le curseur seul demeure). */
    void clearSelection() {
        view.selection.setAnchor(-1);
        // les cartes ancrées au CARET se rangent avec la sélection
        // qu'elles regardaient (usages, sélecteur de couleur) — le
        // doigt qui reprend le texte ne doit pas tomber dessus ; le
        // gestionnaire les range (l'exclusion des FLOTTANTES y vit)
        view.popups.dismiss(view.usageCard);
        view.popups.dismiss(view.colorPickerCard);
        view.invalidate();
    }

    /** Pose le texte au presse-papiers du système, tronqué au plafond. */
    void placeClipboard(String label, CharSequence text) {
        Object service = view.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (!(service instanceof ClipboardManager manager)) {
            return;
        }
        String bounded = text.length() > EditorView.MAX_CLIPBOARD_CHARS
                ? text.toString().substring(0, EditorView.MAX_CLIPBOARD_CHARS)
                : text.toString();
        manager.setPrimaryClip(ClipData.newPlainText(label, bounded));
        // la copie se pose à L'HISTORIQUE (l'historique du presse-papiers — « Coller depuis
        // l'historique ») : la plus récente au sommet, la même chaîne
        // consécutive ne se duplique pas, le plafond tient
        view.clipboardHistory.record(bounded,
                android.os.SystemClock.uptimeMillis());
    }

    /**
     * Le texte du presse-papiers du système, ou null (vide, ou pas du
     * texte).
     */
    String clipboardText() {
        Object service = view.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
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
    boolean clipboardHasText() {
        if (view.clipboardProbeFrame < 0
                || view.odometer.frameCount() - view.clipboardProbeFrame > 15) {
            view.clipboardProbeFrame = view.odometer.frameCount();
            view.clipboardHasText = clipboardText() != null;
        }
        return view.clipboardHasText;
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
    void showSymbolInfo(int wordStart, int wordEnd, int line, int column) {
        String word = view.buffer.getText(wordStart, wordEnd);
        if (view.infoProvider != null) {
            // la popup vit immédiate : « … » tient la place le temps
            // du vol — le fil d'interface n'attend JAMAIS le serveur
            showInfoPopup(word, InfoPopup.PENDING_BODY, line, column);
            view.infoProvider.infoFor(line, column, word, (text, markdown) -> view.post(() -> {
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
    String localSymbolDescription(String word) {
        String description = "mot du texte";
        if (view.symbolIndex != null) {
            for (SymbolIndex.Symbol symbol : view.symbolIndex.symbols()) {
                if (symbol.name().equals(word)) {
                    description = symbol.nature() + " — déclaré ligne "
                            + (symbol.line() + 1);
                    break;
                }
            }
        }
        return description;
    }
}
