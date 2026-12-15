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
 * LE MOTEUR DE COMPLÉTION : le satellite public du paquet de la vue —
 * la complétion y vit (la carte naît des déclencheurs annoncés, la
 * veille d'inactivité s'y armant, l'acceptation y pose le mot, la
 * documentation choisie s'y demande), la signature de l'appel y
 * respire (la carte, le fournisseur, la porte locale du caret dans
 * l'appel), le fantôme de l'assistant y flotte (la pose au caret, la
 * frappe suivie, le masque des mots de l'hôte, l'acceptation mot à
 * mot, le délai qui l'éteint) et la barre de sélection y veille (sa
 * naissance à la trame, les actions d'hôte s'y inscrivant). Le
 * satellite lit l'état de la vue par le champ (la visibilité de paquet
 * y paie l'accès), la vue garde l'accesseur public et la façade du
 * contrat externe (le délai du fantôme).
 */
public final class CompletionEngine {

    /** La vue porte l'état que le satellite lit. */
    final EditorView view;

    /** Le satellite naît au sein de la vue qu'il dessert. */
    CompletionEngine(EditorView view) {
        this.view = view;
    }

    /**
     * La durée d'inactivité de l'origine courante (ms) : le STYLE
     * la porte (C3 du prompt — l'hôte peut la régler au bâtisseur),
     * le toucher vit court (le temps de lire), la frappe vit moyen,
     * la demande vit long.
     */
    long completionIdleMs() {
        if (view.completionOrigin == EditorView.COMPLETION_ORIGIN_TAP) {
            return view.popupStyle.completionTapIdleMs();
        }
        if (view.completionOrigin == EditorView.COMPLETION_ORIGIN_MANUAL) {
            return view.popupStyle.completionManualIdleMs();
        }
        return view.popupStyle.completionIdleMs();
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
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        int line = view.buffer.lineOfOffset(caret);
        int lineStart = view.buffer.getLineStart(line);
        return view.caretViewport.wordBoundsStart(caret, lineStart);
    }

    /**
     * Branche un fournisseur de complétion (null débranche : l'index
     * local reprend le bandeau).
     *
     * @param provider le fournisseur, ou null
     */
    public void setSuggestionProvider(EditorView.SuggestionProvider provider) {
        view.suggestionProvider = provider;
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
        view.suggestionTriggersAnnonces =
                triggers == null || triggers.isEmpty() ? null : triggers;
    }

    /**
     * Branche le navigateur du code (null : le menu n'offre rien de plus).
     *
     * @param navigator le navigateur, ou null
     */
    public void setCodeNavigator(EditorView.CodeNavigator navigator) {
        view.codeNavigator = navigator;
    }

    /**
     * Branche le gardien de l'acceptation (null : l'insertion par défaut).
     *
     * @param handler le gardien, ou null
     */
    public void setCompletionAcceptHandler(EditorView.CompletionAcceptHandler handler) {
        view.completionAcceptHandler = handler;
    }

    /**
     * Le candidat choisi passe d'abord au gardien.
     *
     * @param entry le candidat
     * @return vrai quand le gardien l'a posé
     */
    public boolean acceptCompletion(CompletionCard.Entry entry) {
        return view.completionAcceptHandler != null
                && view.completionAcceptHandler.accept(entry);
    }

    /**
     * Branche le résolveur de documentation (null débranche : le
     * panneau vit de la documentation PORTÉE seule).
     *
     * @param resolver le résolveur, ou null
     */
    public void setCompletionDocResolver(EditorView.CompletionDocResolver resolver) {
        view.completionDocResolver = resolver;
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
         * Une surcharge : sa ligne de signature, les documentations
         * de ses paramètres et les PLAGES de chacun DANS la ligne (la
         * forme `[start, end]` du protocole — la carte y surligne
         * l'actif sans re-découper la ligne ; vide : la découpe locale
         * reprend).
         *
         * @param label          la ligne de la signature
         * @param parameterDocs  la documentation de chaque paramètre
         * @param parameterRanges les plages [début, fin) de chaque paramètre
         */
        public record Overload(String label, List<String> parameterDocs,
                List<int[]> parameterRanges) {

            /** La surcharge SANS plages (la compatibilité d'avant). */
            public Overload(String label, List<String> parameterDocs) {
                this(label, parameterDocs, List.of());
            }
        }
    }

    /**
     * Branche un fournisseur d'aide aux paramètres (null débranche :
     * l'index local reprend la carte).
     *
     * @param provider le fournisseur, ou null
     */
    public void setSignatureProvider(EditorView.SignatureProvider provider) {
        view.signatureProvider = provider;
    }

    /** La carte de signature (le harnais la lit). */
    public SignatureCard signatureCard() {
        return view.signatureCard;
    }

    /** Insère le candidat de complétion (le préfixe tapé se remplace). */
    public void insertCompletion(String candidate) {
        view.editCommands.insertCompletion(candidate);
        consumeCompletionCard();
    }

    /** Insère le candidat sur sa plage (le remplacement du protocole prime). */
    public void insertCompletion(String candidate, int start, int end) {
        view.editCommands.insertCompletion(candidate, start, end);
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
        view.completionCard.set(List.of(), "");
        view.suggestionWordStart = -1;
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

    /**
     * La carte de complétion se range si son inactivité a expiré
     * (§9 du rapport) : la durée porte l'origine de la carte — le
     * TOUCHER vit trois et demie secondes, la FRAPPE huit, la
     * DEMANDE quinze. Toute interaction avec la carte (le choix, la
     * navigation de la liste) réveille la minuterie ; la frappe la
     * réarme d'office.
     */
    void closeCompletionIfIdle() {
        if (!view.completionCard.isShown()) {
            return;
        }
        long idle = completionIdleMs();
        if (android.os.SystemClock.uptimeMillis() - view.completionLastActivity >= idle) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            // l'inactivité DÉSARME : la trame suivante ne ferait que
            // re-naître la carte au même endroit (le caret n'a pas
            // bougé) — la fermeture doit tenir
            view.suggestionsArmed = false;
            view.invalidate();
        }
    }

    /**
     * La minuterie d'inactivité se réveille : l'interaction courante
     * (le choix, la navigation, la frappe) repousse l'échéance — la
     * carte ne se range jamais sous le doigt qui la lit.
     */
    void wakeCompletionIdle() {
        view.completionLastActivity = android.os.SystemClock.uptimeMillis();
        view.removeCallbacks(view.completionIdleClose);
        if (view.completionCard.isShown()) {
            view.postDelayed(view.completionIdleClose, completionIdleMs());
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
        view.tapCompletionEnabled = enabled;
    }

    /**
     * La complétion se demande à la main (Ctrl+Espace, le geste de
     * l'hôte) : la carte y naît à l'origine MANUAL — elle vivra
     * jusqu'au choix ou à la demande contraire, l'inactivité y est
     * longue.
     */
    public void requestCompletion() {
        view.completionOrigin = EditorView.COMPLETION_ORIGIN_MANUAL;
        view.suggestionsArmed = true;
        updateSuggestions();
        if (view.completionCard.isShown()) {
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

    void updateSuggestions() {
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
    void updateSuggestions(boolean wakeIdle) {
        if (view.touch.isHandleDragging() || view.touch.isTextDragging()) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        // UNE RÉPONSE EN VOL : la carte d'attente de l'assistant tient
        // la place au caret — la complétion n'y re-naît pas dessus
        // (le retour du terrain : la bande ouverte vivait SOUS la
        // carte d'attente et mangeait son doigt)
        if (view.infoPopup.cancelArmed()) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        // UNE BARRE À CHAMP VIT ? — la complétion se range et n'y
        // RE-NAÎT PAS (le retour du terrain : « pendant que je tape dans
        // le popup recherche, le popup complétion intercepte aussi ce
        // j'écris ») : la frappe va au CHAMP délégué, le tampon ne
        // bouge pas, mais la carte qui re-naîtrait couvrirait la barre
        // et prendrait le doigt — le clavier délégué lui interdit la
        // re-naissance tant que la barre vit
        if (view.serverMenus.openCard() != null) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        // LA COMPOSITION N'EST PAS UNE SÉLECTION (la leçon de la
        // référence : la lookup vit PENDANT la frappe — le clavier
        // logiciel compose le mot, la zone de composition n'est pas
        // une ancre de sélection) : la carte survit à la composition,
        // elle se re-filtre au préfixe qui croît. Une sélection VIVANTE
        // (le doigt a borné une étendue) range la carte seule.
        if (view.hasSelection()) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        // LA NAISSANCE DEMANDE UNE VRAIE SAISIE (T1 du rapport) : la
        // carte VIVANTE se re-filtre à la trame (le préfixe croît ou
        // raccourcit), mais une carte MORTE ne s'ouvre que si le
        // clavier a frappé — un curseur restauré au bout d'un mot
        // (changement d'onglet, restauration d'état) n'ouvre plus
        // rien et n'interroge plus le serveur
        if (!view.completionCard.isShown() && !view.suggestionsArmed) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        int wordStart = view.caretViewport.wordStartAt(caret);
        // LE DÉCLENCHEUR « . » (le défaut du terrain : après un point,
        // aucun mot n'est tapé — la complétion des membres et des
        // paquets d'un import ne naissait jamais) : le serveur est
        // questionné au curseur, le préfixe vide
        String triggers = view.suggestionTriggersAnnonces != null
                ? view.suggestionTriggersAnnonces : EditorView.SUGGESTION_TRIGGERS;
        if (wordStart < 0 && caret > 0 && view.suggestionProvider != null
                && triggers.indexOf(view.buffer.charAt(caret - 1)) >= 0) {
            wordStart = caret;
        }
        if (wordStart < 0) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
            return;
        }
        view.suggestionWordStart = wordStart;
        // LA CARTE NE MEURT JAMAIS À LA FRAPPE (la leçon de l'éditeur de référence :
        // onContentChange INSERT y demande la complétion TANT QUE la
        // frappe reste sur SA LIGNE — la carte ouverte reste ouverte,
        // le préfixe croît, elle se re-filtre) : la fusion des
        // candidats (les locaux, ceux du serveur, la documentation)
        // vit dans le contrôleur des suggestions
        view.suggestionController.mergeSuggestions(caret, wordStart);
        // LA NAISSANCE RÉVEILLE LA MINUTERIE (§9) : le tap arme,
        // la carte naît à la trame — la minuterie ne pouvait pas se
        // poser avant (la carte n'existait pas encore) ; elle se
        // pose ici, à chaque naissance, l'origine porte la durée —
        // SAUF pour le rattrapage silencieux (un geste différé
        // n'est pas une interaction)
        if (view.completionCard.isShown() && wakeIdle) {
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
    void askChosenDocumentation() {
        view.suggestionController.askChosenDocumentation();
    }

    /**
     * L'aide aux paramètres du curseur : le fournisseur de l'hôte
     * répond le premier (un serveur de langage par exemple), l'index
     * local des symboles porte sinon la carte — une position hors
     * appel, ou un nom sans déclaration, la range.
     */
    void updateSignature() {
        // la barre de sélection tient l'espace au-dessus de la ligne :
        // tant qu'une sélection vit, la carte de signature y cède (la
        // frappe la ramène — elle remplace la sélection)
        if (selectionBarAlive()) {
            view.signatureCard.set(List.of(), 0, 0);
            return;
        }
        // LA COHABITATION SIGNATURE + COMPLÉTION ( la
        // leçon de la référence REPRISE : ses deux panneaux y vivent
        // ENSEMBLE, la signature ancrée AU-DESSUS de la ligne frappée,
        // la complétion EN-DESSOUS — « les 2 popups ne se marchent pas
        // dessus ») : la règle d'avant (« la complétion tient la ligne
        // ») rangeait la signature à CHAQUE frappe — le terrain veut
        // l'inverse. Les cartes se disent mutuellement leur présence :
        // la signature qui ne tient pas AU-DESSUS se range (elle ne
        // tombera pas sur la complétion qui vit en dessous), la
        // complétion qui devrait basculer AU-DESSUS reste en dessous,
        // RÉTRÉCIE (la signature y vit — le clavier ouvert n'y cache
        // plus la liste).
        view.signatureCard.setCompletionAlive(view.completionCard.isShown());
        view.completionCard.setSignatureAlive(view.signatureCard.isShown());
        // une réponse en vol tient la place pareillement (la carte
        // d'attente de l'assistant vit au caret)
        if (view.infoPopup.cancelArmed()) {
            view.signatureCard.set(List.of(), 0, 0);
            return;
        }
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        // LA NAISSANCE DEMANDE UNE VRAIE SAISIE (T1 du rapport)… OU UN
        // APPEL VIVANT : le terrain du terrain — « le curseur
        // placé après un « ( » ne montrait rien » — la PORTE LOCALE
        // de l'éditeur de référence (le gate scanne, la question part
        // armée) remplace l'exigence de saisie : la carte naît dès que
        // le curseur vit dans un appel ouvert (l'ouvrante non fermée
        // à profondeur nulle), la frappe d'un argument la suit de
        // trame en trame ; la carte VIVANTE se suit toujours (le
        // paramètre croît ou change)
        if (!view.signatureCard.isShown() && !view.suggestionsArmed
                && !view.suggestionController.caretInsideCall(caret)) {
            view.signatureCard.set(List.of(), 0, 0);
            return;
        }
        CompletionEngine.SignatureHelp help = view.signatureProvider != null
                ? view.signatureProvider.signatureAt(caret)
                : view.suggestionController.localSignatureAt(caret);
        view.signatureCard.set(help == null ? List.of() : overloadsOf(help),
                help == null ? 0 : help.activeSignature(),
                help == null ? 0 : help.activeParameter());
    }

    /** Les surcharges de l'aide montrée — la carte y pose sa liste. */
    List<SignatureCard.Overload> overloadsOf(CompletionEngine.SignatureHelp help) {
        List<SignatureCard.Overload> overloads = new ArrayList<>();
        for (CompletionEngine.SignatureHelp.Overload signature : help.signatures()) {
            overloads.add(new SignatureCard.Overload(signature.label(),
                    signature.parameterDocs(), signature.parameterRanges()));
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
        return view.selectionBar;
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
        if (view.symbolIndex == null) {
            return line;
        }
        int best = -1;
        for (SymbolIndex.Symbol symbol : view.symbolIndex.symbols()) {
            if (symbol.line() <= line && symbol.line() > best) {
                best = symbol.line();
            }
        }
        return best >= 0 ? best : line;
    }

    /**
     * La barre de sélection vit-elle à cette trame ? Une sélection
     * vivante, tenue par aucun geste (la poignée traînée, le traîné
     * ou le défilement la tiennent) — la barre se pose au-dessus
     * d'elle, les pastilles vives (la pastille Coller naît du
     * presse-papiers).
     */
    boolean selectionBarAlive() {
        return view.hasSelection() && !view.touch.isHandleDragging()
                && !view.touch.isTextDragging() && !view.touch.isDragging();
    }

    void updateSelectionBar() {
        if (!selectionBarAlive()) {
            // la sélection est morte : SA famille se range au
            // gestionnaire (la barre, le débordement, l'historique)
            view.popups.dismissSelection();
            view.clipboardProbeFrame = -1;
            return;
        }
        // LE DÉBORDEMENT TIENT LA PLACE (le terrain du terrain : « le
        // view.popups toolbar de sélection gone quand débordement est
        // affiché ») : la carte ouverte EST l'extension de la barre — la
        // barre se retire tant qu'elle vit (le tap sur la carte referme
        // et la barre revient, la leçon de la référence : son menu ouvert
        // remplace la barre, jamais les deux sur la même sélection)
        if (view.overflowCard.isShown()) {
            view.selectionBar.hide();
            return;
        }
        view.selectionBar.show(view.serverMenus.clipboardHasText(), view.hostSelectionActions);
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
        view.hostSelectionActions.add(new SelectionBar.HostAction(label, action));
        view.invalidate();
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
        for (int at = 0; at < view.hostSelectionActions.size(); at++) {
            if (label.equals(view.hostSelectionActions.get(at).label())) {
                view.hostSelectionActions.remove(at);
                view.invalidate();
                return;
            }
        }
    }

    /** Range les pastilles de l'hôte (l'application les retire). */
    public void clearSelectionActions() {
        view.hostSelectionActions.clear();
        view.invalidate();
    }

    /**
     * LE FANTÔME S'ARME (B4) : désactivé par défaut — l'hôte l'arme
     * quand son moteur déclare INLINE_COMPLETION (la façade de
     * l'assistant y veille). Sans lui, aucune proposition ne naît :
     * la frappe ne déclenche rien.
     *
     * @param enabled le fantôme vit-il à l'œil de l'hôte ?
     */
    public void setGhostTextEnabled(boolean enabled) {
        view.ghostEnabled = enabled;
        if (!enabled) {
            dismissGhost();
        }
    }

    /**
     * La temporisation du fantôme (le plan B4 la veut entre 300 et
     * 500 ms — l'hôte la règle à sa main : la frappe déclenche la
     * question après elle).
     *
     * @param millis la temporisation, en millisecondes
     */
    public void setGhostTimeoutMs(long millis) {
        view.ghost.setTimeoutMs(millis);
    }

    /**
     * Branche l'écouteur des suggestions (l'assistant y branche son
     * moteur — null : personne n'écoute, le fantôme ne naît pas).
     *
     * @param listener l'écouteur, ou null
     */
    public void setGhostListener(EditorView.GhostListener listener) {
        view.ghostListener = listener;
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
        if (!view.ghost.answered(proposed, revision, offset)) {
            return false;
        }
        view.ghostText = proposed;
        view.ghostRevision = revision;
        view.ghostOffset = offset;
        view.announceForAccessibility(view.popupStrings.aiGhostReady());
        view.invalidate();
        return true;
    }

    /** Le fantôme se range (la réponse muette, la panne, le
     * débranchement — le vol vivant se coupe). */
    public void dismissGhost() {
        if (view.ghost.masked() && view.ghostListener != null) {
            view.ghostListener.ghostCancel();
        }
        view.ghostText = "";
        view.invalidate();
    }

    /** Le texte du fantôme affiché (vide : aucun — le harnais le lit). */
    public String ghostText() {
        return view.ghost.isShown() ? view.ghostText : "";
    }

    /** La phase du fantôme (le harnais la lit). */
    public GhostTextState.Phase ghostPhase() {
        return view.ghost.phase();
    }

    /**
     * TOUT ACCEPTER (la touche TAB) : la proposition entière se pose
     * au caret par UNE unité d'annulation — jamais écrite au tampon
     * avant l'acceptation.
     *
     * @return vrai quand une proposition vivait
     */
    public boolean acceptGhostText() {
        String all = view.ghost.takeAll();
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
        String word = view.ghost.takeWord();
        if (word.isEmpty()) {
            return false;
        }
        poseGhost(word);
        return true;
    }

    /** Le fantôme se rejette (le balayage à gauche — la proposition
     * meurt, le tampon n'a jamais bougé). */
    public void rejectGhostText() {
        view.ghost.masked();
        view.ghostText = "";
        view.invalidate();
    }

    /**
     * La pose d'une part du fantôme : UNE unité d'annulation, le
     * reste (s'il vit) se ré-ancre à la position neuve — sa propre
     * frappe ne re-déclenche pas l'attente (le fantôme garde son
     * mot posé).
     *
     * @param part la part posée (un mot ou tout)
     */
    void poseGhost(String part) {
        int at = Math.min(view.ghostOffset < 0 ? view.selection.caret() : view.ghostOffset,
                view.buffer.length());
        view.ghostApplying = true;
        try {
            view.editCommands.applyEdit(at, at, part);
        } finally {
            view.ghostApplying = false;
        }
        // le reste se ré-ancre : la position avance de la part posée,
        // la révision dit le texte neuf
        view.ghostOffset = Math.min(at + part.length(), view.buffer.length());
        view.ghostRevision = view.buffer.getRevision();
        view.ghostText = view.ghost.text();
        view.invalidate();
    }

    /**
     * LA FRAPPE ARME L'ATTENTE : le vol vivant se coupe (une seule
     * demande en vol — la frappe suivante l'emporte), la
     * temporisation se (ré)arme, son échéance part à la file.
     */
    void ghostTyped() {
        if (!view.ghostEnabled) {
            return;
        }
        if (view.ghost.typed() && view.ghostListener != null) {
            view.ghostListener.ghostCancel();
        }
        view.removeCallbacks(view.ghostTimeout);
        view.postDelayed(view.ghostTimeout, view.ghost.timeoutMs());
    }

    /**
     * L'ATTENTE A ÉCHU : la demande part SI le fantôme vit à l'œil
     * de l'hôte et que rien ne le masque — l'écouteur qui décline
     * range le fantôme (un moteur muet n'interroge pas).
     */
    void ghostTimeoutFired() {
        if (!view.ghost.timeoutReached()) {
            // l'échéance court encore (la file l'a jouée avant l'horloge) :
            // elle se repose pour son reste
            view.postDelayed(view.ghostTimeout, Math.max(1L, view.ghost.remainingMs()));
            return;
        }
        if (view.ghostListener == null || !view.ghostEnabled || ghostMaskedNow()) {
            view.ghost.masked();
            return;
        }
        int caret = Math.min(view.selection.caret(), view.buffer.length());
        view.ghost.flew(view.buffer.getRevision(), caret);
        if (!view.ghostListener.ghostSuggest(caret, view.buffer.getRevision())) {
            view.ghost.masked();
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
    boolean ghostMaskedNow() {
        if (!view.isEnabled()) {
            return true;
        }
        if (view.hasSelection() || view.composingStart >= 0) {
            return true;
        }
        if (view.completionCard != null && view.completionCard.isShown()) {
            return true;
        }
        int line = view.buffer.lineOfOffset(
                Math.min(view.selection.caret(), view.buffer.length()));
        return view.isHidden(line);
    }

    /**
     * Les candidats courants de la carte (le harnais les vérifie, l'hôte
     * peut les afficher ailleurs).
     *
     * @return les candidats du mot courant, jamais {@code null}
     */
    public List<String> suggestions() {
        return view.completionCard.words();
    }

    /**
     * La carte de complétion (null si jamais montrée — la carte naît à
     * la construction, le harnais la lit).
     *
     * @return la carte de complétion au caret
     */
    public CompletionCard completionCard() {
        return view.completionCard;
    }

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
            view.blameUncommittedWord = blameUncommitted;
        }
        if (revertBefore != null) {
            view.revertBeforeWord = revertBefore;
        }
        if (revertAdded != null) {
            view.revertAddedWord = revertAdded;
        }
        if (revertRestore != null) {
            view.revertRestoreWord = revertRestore;
        }
        view.revertCard.setStrings(view.revertBeforeWord, view.revertAddedWord,
                view.revertRestoreWord);
        view.invalidate();
    }
}
