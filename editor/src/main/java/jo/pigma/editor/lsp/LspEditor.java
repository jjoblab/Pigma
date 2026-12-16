package jo.pigma.editor.lsp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.lsp4j.services.LanguageServer;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.editor.CompletionEngine;
import jo.pigma.editor.EditorView;
import jo.pigma.editor.internal.suggest.CompletionRank;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.editor.popups.DiagnosticCard;
import jo.pigma.editor.popups.GotoCard;
import jo.pigma.editor.popups.PreviewCard;
import jo.pigma.editor.popups.QuickActionCard;
import jo.pigma.editor.popups.RenamePreviewCard;
import jo.pigma.editor.popups.StructureCard;
import jo.pigma.editor.popups.TargetCard;
import jo.pigma.editor.popups.UsageCard;
import jo.pigma.editor.selection.SelectionState;
import jo.pigma.editor.internal.usage.OccurrenceScan;
import jo.pigma.lsp.LspCapabilities;
import jo.pigma.lsp.LspCompletionItem;
import jo.pigma.lsp.LspWorkspace;
import jo.pigma.lsp.LspCodeAction;
import jo.pigma.lsp.LspDiagnostic;
import jo.pigma.lsp.LspDocumentSymbol;
import jo.pigma.lsp.LspFoldingRange;
import jo.pigma.lsp.LspInlayHint;
import jo.pigma.lsp.LspLocation;
import jo.pigma.lsp.LspPosition;
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspSemanticToken;
import jo.pigma.lsp.LspSession;
import jo.pigma.lsp.LspTextEdit;
import jo.pigma.lsp.LspWorkspaceSymbol;

/**
 * La façade du serveur de langage : l'hôte n'a plus RIEN à câbler.
 * L'étude de l'éditeur de référence (son module d'intégration) y a
 * porté sa leçon — là-bas, une façade pareille attache le
 * serveur à la vue, porte la synchronisation du document, les
 * fournisseurs et leurs caches ; l'hôte de la référence pose la vue,
 * branche, écrit. Ici pareillement : {@link #attach(EditorView)}
 * prend la vue, {@link #connectInProcess}/{@link #connectProcess}/
 * {@link #connect} branchent, le reste vit seul — la
 * synchronisation du document (le {@code didChange} amorti aux
 * 300 ms, l'ombre du texte au protocole), le survol (la réponse du
 * serveur prime sur l'index local, l'asynchrone remplace la
 * réponse lente), la complétion (le cache par préfixe, la réponse
 * asynchrone évince l'ancienne), l'aide aux paramètres (le cache
 * par curseur, la génération déclasse la réponse d'avant), les
 * diagnostics (la carte de diagnostic les porte, la gouttière en
 * vit). Les réglages de la référence y suivent : les fonctions se
 * coupent une à une ({@link #setHoverEnabled} et ses sœurs), le
 * temps d'attente du protocole se pose au client
 * ({@code LspEngine.Builder} du module {@code :lsp}), l'hôte lit
 * les diagnostics pour son panneau
 * ({@link #setDiagnosticsListener}).
 *
 * <p>La façade vit attachée à UNE vue ; le débranchement
 * ({@link #disconnect}) coupe tout : les fournisseurs se retirent,
 * les caches se rangent, la liaison s'arrête (le processus meurt).
 * Une liaison neuve se branche à la même vue sans frais.</p>
 *
 * <p>LES FONCTIONS DU PROTOCOLE y vivent aussi (la leçon de la
 * référence — sa façade y porte le renommage,
 * l'aller-à, les références, le formatage) : l'ampoule de la
 * gouttière les porte APRÈS les intentions de l'hôte ({@link #attach}
 * y pose le fournisseur du serveur — l'hôte n'a RIEN à câbler), le
 * surlignage des occurrences suit le curseur (le protocole
 * {@code textDocument/documentHighlight}, la teinte bleue s'y
 * distingue de la recherche ambre), le renommage s'y éprouve par la
 * carte au caret ({@link #requestRename} — la préparation du
 * protocole y vérifie le symbole, la validation y porte les
 * remplacements), l'aller-à la définition ({@link #requestDefinition})
 * et les références ({@link #requestReferences}) y naviguent — les
 * places du MÊME document y sautent, celles d'un autre document se
 * laissent à l'écouteur de l'hôte ({@link #setNavigationListener}),
 * l'éditeur n'en tient qu'un. Le formatage ({@link #formatDocument})
 * y pose les remplacements du serveur.</p>
 */
public final class LspEditor {

    /**
     * L'écouteur des diagnostics du serveur : le panneau de l'hôte s'y
     * rafraîchit (le compte, la liste). L'appel arrive sur le fil de
     * l'interface (la façade y marshalle l'avis du lecteur).
     */
    /**
     * L'état de la connexion du serveur (la machine à états de la
     * référence, portée à notre façade) : la connexion naît
     * {@code CONNECTING} (la poignée de main y court), vit
     * {@code CONNECTED} (le document ouvert, les fonctions posées),
     * meurt {@code DISCONNECTED} (débranchement volontaire ou mort
     * du serveur — le canal s'est fermé). L'hôte y observe le
     * cycle et son écran y dit l'état (le toast de l'app y naît).
     */
    public enum ConnectionStatus {
        /** La poignée de main court (initialize, didOpen). */
        CONNECTING,
        /** Le serveur vit, le document est ouvert. */
        CONNECTED,
        /** Aucun serveur : jamais branché, débranché, ou mort. */
        DISCONNECTED
    }

    /**
     * L'écouteur du cycle de la connexion (l'hôte y pose son toast,
     * son état d'écran, ses compteurs).
     */
    public interface ConnectionListener {

        /**
         * L'état de la connexion vient de changer (le changement
         * y est LU, pas poussé : l'écouteur interroge
         * {@link #connectionStatus} à son rythme).
         *
         * @param status le nouvel état, jamais {@code null}
         * @param reason la cause du changement ({@code null} quand
         *               la connexion naît simplement)
         */
        void onStatusChanged(ConnectionStatus status, String reason);
    }

    /**
     * L'écouteur des diagnostics publiés par le serveur (le panneau
     * de l'hôte y suit les erreurs du document).
     */
    public interface DiagnosticsListener {

        /**
         * Le serveur a publié la liste ENTIÈRE des diagnostics du
         * document (le protocole est à remplacement).
         *
         * @param diagnostics la liste complète, jamais {@code null}
         */
        void onDiagnostics(List<LspDiagnostic> diagnostics);

        /**
         * Le serveur MONTRE un message à l'utilisateur (la fenêtre
         * du protocole) : l'hôte y pose son toast ou sa bannière.
         *
         * @param message  le texte, jamais null
         * @param severity la sévérité du protocole (1 erreur,
         *                 2 avertissement, 3 information, 4 indice)
         */
        default void onShowMessage(String message, int severity) {
        }
    }

    /**
     * L'écouteur des places d'un AUTRE document : l'aller-à la
     * définition ou les références du serveur peuvent viser un autre
     * fichier — l'éditeur n'en tient qu'un, la place ne peut pas y
     * sauter. L'écouteur de l'hôte y reçoit les places d'ailleurs
     * (il tient plusieurs documents, lui) ; sans écouteur, les
     * places d'ailleurs se laissent (la même leçon que les actions
     * du protocole — un document par éditeur).
     */
    public interface NavigationListener {

        /**
         * Une cible de navigation riche (le goto riche) : le
         * document d'ailleurs, les OFFSETS absolus du nom visé et son
         * libellé picker — la cible d'un Go-to-Super, d'un aperçu ou
         * d'une rangée d'usages. L'hôte qui tient les fichiers y
         * convertit (offset → ligne à l'ouverture du document).
         *
         * @param uri   le document d'ailleurs, jamais null
         * @param start l'offset du début du nom visé
         * @param end   la fin (exclusive) du nom visé
         * @param label le libellé picker du serveur, jamais null
         */
        record ExternalTarget(String uri, int start, int end, String label) {
        }

        /**
         * LES CIBLES RICHES d'ailleurs (le Go-to-Super du goto riche) :
         * la cible choisie part avec ses OFFSETS et son libellé — l'hôte
         * y ouvre l'onglet à la position exacte (le repli de la place
         * unique demeure : {@link #onExternalPlaces(String, List)}).
         *
         * @param target la cible visée, jamais null
         */
        default void onExternalTarget(ExternalTarget target) {
        }

        /**
         * Les places visées dans un autre document que le courant.
         *
         * @param uri    le document d'ailleurs
         * @param places les places visées dans CE document, jamais null
         */
        void onExternalPlaces(String uri, List<LspLocation> places);

        /**
         * LES REMPLACEMENTS DES AUTRES DOCUMENTS (le serveur modifie
         * d'autres fichiers que le courant : un renommage, une
         * refactorisation, un correctif par commande — {@code
         * workspace/applyEdit}) : l'hôte, qui tient les fichiers, les
         * pose et répond vrai quand TOUT est posé.
         *
         * @param edits les remplacements par URI (le document courant
         *              n'y figure pas), jamais null
         * @return vrai quand l'hôte a tout posé (faux : rien n'est
         *         promis au serveur)
         */
        default boolean onExternalEdits(java.util.Map<String,
                List<jo.pigma.lsp.LspTextEdit>> edits) {
            return false;
        }
    }

    /**
     * Une action de code se joue : ses remplacements d'abord (une unité
     * d'annulation), puis sa commande chez le serveur (le texte vivant
     * part avant — le serveur répond souvent par workspace/applyEdit).
     */
    private void runCodeAction(LspCodeAction action) {
        if (!action.edits().isEmpty()) {
            view.searchFlows().applyTextEdits(action.edits());
        }
        if (action.hasCommand() && session != null) {
            flushPendingDocument();
            session.executeCommand(action.command(), action.commandArguments());
        }
    }

    /**
     * Un correctif de DÉPENDANCE se joue chez l'HÔTE : le serveur a
     * dit quoi il manque (le nom qualifié dans les données), c'est
     * l'écouteur qui agit — écrire la dépendance dans le build,
     * télécharger, réindexer (le serveur se re-nourrit du modèle
     * rafraîchi, le diagnostic meurt de lui-même). Le champ
     * d'application y reste ouvert : le retour de l'hôte dit ce
     * qu'il a fait, la carte se ferme pareillement.
     */
    private void runDependencyFix(LspCodeAction action) {
        DependencyFixListener listener = dependencyFixListener;
        if (listener != null) {
            listener.onDependencyFix(action);
        }
    }

    /**
     * LE SERVEUR MODIFIE LES DOCUMENTS (workspace/applyEdit) : le
     * document courant se pose ici (une unité d'annulation), les
     * autres partent à l'hôte ; vrai quand TOUT est posé.
     */
    private boolean applyServerEdit(java.util.Map<String,
            List<jo.pigma.lsp.LspTextEdit>> edits) {
        if (edits == null || edits.isEmpty()) {
            return true;
        }
        List<jo.pigma.lsp.LspTextEdit> current = edits.get(uri);
        if (current != null && !current.isEmpty() && !view.searchFlows().applyTextEdits(current)) {
            return false;
        }
        java.util.Map<String, List<jo.pigma.lsp.LspTextEdit>> external =
                new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, List<jo.pigma.lsp.LspTextEdit>> entry
                : edits.entrySet()) {
            if (!entry.getKey().equals(uri) && !entry.getValue().isEmpty()) {
                external.put(entry.getKey(), entry.getValue());
            }
        }
        return external.isEmpty()
                || (navigationListener != null
                        && navigationListener.onExternalEdits(external));
    }

    /** Le délai amorti du document vers le serveur (les frappes rapides n'envoient qu'un envoi). */
    private static final long DOCUMENT_SYNC_MS = 300L;

    /** Le délai amorti du surlignage des occurrences (le curseur qui glisse ne questionne qu'à la pose). */
    private static final long HIGHLIGHT_SYNC_MS = 250L;

    /** Le plafond de rangées que la carte de complétion reçoit d'un serveur. */
    private static final int MAX_COMPLETION_ROWS = 300;

    /** La vue branchée (les fournisseurs y vivent, le tampon y dort). */
    private final EditorView view;

    /** La liaison vivante (null : aucun serveur). */
    private LspSession session;

    /** Le document courant côté serveur (l'URI du protocole). */
    private String uri;

    /** Le survol demande-t-il au serveur (la fonction coupée retombe sur l'index local). */
    private boolean hoverEnabled = true;

    /** La complétion demande-t-elle au serveur (la fonction coupée rend la carte vide). */
    private boolean completionEnabled = true;

    /** L'aide aux paramètres demande-t-elle au serveur (la fonction coupée range la carte). */
    private boolean signatureEnabled = true;

    /** Les diagnostics montent-ils à la carte (la fonction coupée la rend muette). */
    private boolean diagnosticsEnabled = true;

    /** Le surlignage des occurrences suit-il le curseur (la fonction coupée range la teinte bleue). */
    private volatile boolean documentHighlightEnabled = true;

    /** Le temps d'attente du survol en millisecondes (au-delà, la réponse lente arrivera en asynchrone). */

    /** Le préfixe du dernier envoi de complétion (la clef du cache). */
    private volatile String completionPrefix;

    /**
     * Les candidats ENTIERS reçus du serveur pour ce préfixe (le fil
     * du lecteur y écrit — la nature, le détail, l'obsolescence, la
     * documentation, le remplacement propre et l'ordre du serveur y
     * vivent : le libellé seul ne nourrit plus la carte).
     */
    private final List<jo.pigma.lsp.LspCompletionItem> completionCache =
            Collections.synchronizedList(new ArrayList<>());

    /**
     * L'ordre des candidats du serveur : le sortText PRIME (le serveur
     * y dit sa pertinence — l'ordre d'arrivée rompt les égalités),
     * l'ordre d'arrivée sinon (le serveur a déjà trié).
     */
    private static int completionOrder(jo.pigma.lsp.LspCompletionItem first,
            jo.pigma.lsp.LspCompletionItem second) {
        String left = first.sortText();
        String right = second.sortText();
        if (left.isEmpty() && right.isEmpty()) {
            return 0;
        }
        if (left.isEmpty()) {
            return 1;
        }
        if (right.isEmpty()) {
            return -1;
        }
        return left.compareTo(right);
    }

    /**
     * Le candidat du serveur devient la rangée de la carte : la
     * nature du protocole y devient l'icône (Text le mot, Method et
     * Function la méthode, Constructor et Class et Interface et Struct
     * et Enum le type, Field et Variable et Property et EnumMember le
     * champ, Module le module, Keyword le mot-clé, Snippet le gabarit,
     * Color la couleur, File et Folder le fichier), le détail s'y
     * pose tel quel, l'obsolescence porte le barré, la documentation
     * porte le panneau adjacent, le REMPLACEMENT propre porte la
     * plage (la plage du protocole devient décalages du tampon).
     *
     * <p>LE labelDetails DU PROTOCOLE PRIME : sa
     * description porte le FQN/paquet SOUS le nom (l'origine), son
     * détail porte la FORME (paramètres, lambda, type) — sans lui, la
     * recette d'avant vit : un détail de serveur QUALIFIÉ se lit
     * comme l'origine, une signature ou un type demeure à droite.</p>
     *
     * @param candidate le candidat du serveur
     * @return la rangée de la carte
     */
    private CompletionCard.Entry entryOf(jo.pigma.lsp.LspCompletionItem candidate) {
        int insertStart = -1;
        int insertEnd = -1;
        // LE TEXTE POSÉ : le remplacement du serveur PRIME (son texte
        // propre — le libellé « ArrayList - java.util » n'est pas ce
        // qui s'écrit), puis le texte d'insertion, puis le texte de
        // filtrage, le libellé en dernier
        String insert = !candidate.insertText().isEmpty()
                ? candidate.insertText() : candidate.filterKey();
        if (candidate.textEdit() != null) {
            TextBuffer buffer = view.getBuffer();
            int caret = Math.min(view.getCaretOffset(), buffer.length());
            LspRange range = candidate.textEdit().range();
            int start = range.start().toOffset(buffer);
            int end = range.end().toOffset(buffer);
            // LA PLAGE SUIT LA FRAPPE : le serveur a posé la plage au
            // texte d'AVANT — les lettres tapées depuis (avant le
            // curseur, sur la même ligne) en font partie
            if (start >= 0 && end >= start && end < caret
                    && buffer.lineOfOffset(end) == buffer.lineOfOffset(caret)) {
                end = caret;
            }
            if (start >= 0 && end >= start && end <= buffer.length()
                    && start <= caret) {
                insertStart = start;
                insertEnd = end;
                insert = candidate.textEdit().newText();
            }
        }
        // LA SECONDE LIGNE ET LA COLONNE DE DROITE : le labelDetails du
        // protocole (description = le FQN sous le mot, detail = la
        // forme à droite) ; sans lui, le détail du serveur se PARTAGE —
        // un CHEMIN QUALIFIÉ (le fqcn d'un type du classpath,
        // « java.util.ArrayList ») vit sous le nom comme l'ORIGINE ;
        // une signature ou un type (« (E) -> Boolean », « int »)
        // demeure le TYPE à droite — la facture de la référence
        String origin = originOf(candidate);
        String type = candidate.labelShape();
        if (origin.isEmpty() && isQualifiedName(candidate.detail())) {
            origin = candidate.detail();
        }
        if (type.isEmpty() && !isQualifiedName(candidate.detail())) {
            type = candidate.detail();
        }
        return new CompletionCard.Entry(candidate.label(), origin, type,
                kindOf(candidate.kind()), candidate.deprecated(),
                candidate.documentation(), candidate.markdownDoc(),
                insert, insertStart, insertEnd,
                candidate.commitCharacters());
    }

    /**
     * L'ORIGINE DU CANDIDAT — le FQN sous le nom : la description du
     * labelDetails du protocole d'abord (le paquet d'un appelable, la
     * classe déclarante d'un membre), le détail QUALIFIÉ du serveur
     * en repli (les serveurs d'avant), vide sinon. La liaison
     * HOMONYME (le choix d'un candidat parmi les porteurs du MÊME
     * nom) s'y lit : l'ORIGINE seule départage les deux `Modifier`.
     *
     * @param candidate le candidat du serveur
     * @return l'origine sous le nom, vide pour aucun
     */
    static String originOf(jo.pigma.lsp.LspCompletionItem candidate) {
        if (!candidate.packageHint().isEmpty()) {
            return candidate.packageHint();
        }
        return isQualifiedName(candidate.detail()) ? candidate.detail() : "";
    }

    /**
     * LA LIAISON HOMONYME : le candidat du cache que la rangée CHOISIE
     * désigne. Le LIBELLÉ seul ne suffit plus (le terrain du retour : «
     * l'import n'est pas ajouté [à la sélection de Modifier] » — les
     * DEUX `Modifier` vivent ensemble depuis le serveur, chacun avec
     * son paquet) : le PREMIER porteur du nom faisait la
     * liaison à sa place — le resolve rendait l'import de L'AUTRE
     * paquet (ou rien au second geste : déjà importé de la première
     * pose — la boucle du terrain), le candidat tapé ne se posait
     * JAMAIS. L'ORIGINE de la rangée (le FQN sous le nom) départage :
     * le porteur du nom DONT l'origine est celle de la rangée ; sans
     * origine sur la rangée (un local, un mot-clé), le premier
     * porteur du nom demeure.
     *
     * @param cache les candidats du serveur (l'ordre d'arrivée)
     * @param label le libellé de la rangée choisie
     * @param origin l'origine de la rangée choisie (vide pour aucune)
     * @return le candidat lié ; `null` quand le porteur du nom manque
     */
    static jo.pigma.lsp.LspCompletionItem bindByNameAndOrigin(
            List<jo.pigma.lsp.LspCompletionItem> cache, String label, String origin) {
        jo.pigma.lsp.LspCompletionItem firstByName = null;
        for (jo.pigma.lsp.LspCompletionItem candidate : cache) {
            if (!candidate.label().equals(label)) {
                continue;
            }
            if (firstByName == null) {
                firstByName = candidate;
            }
            if (!origin.isEmpty() && origin.equals(originOf(candidate))) {
                return candidate;
            }
        }
        // Sans origine attendue (ou sans porteur de cette origine — un
        // cache d'avant la rangée), le PREMIER porteur du nom demeure
        // (la liaison d'avant, jamais null silencieux).
        return firstByName;
    }

    /**
     * Le détail du serveur est-il un CHEMIN QUALIFIÉ (le fqcn d'un
     * type — « java.util.ArrayList ») ? Un chemin à points, sans
     * espace, sans parenthèse ni flèche — les serveurs forge y posent
     * le fqcn des types du classpath et la SIGNATURE des méthodes.
     *
     * @param detail le détail du candidat (peut être vide)
     * @return vrai quand le détail vit SOUS le nom comme origine
     */
    private static boolean isQualifiedName(String detail) {
        if (detail == null || detail.length() < 3
                || detail.indexOf('.') < 0) {
            return false;
        }
        for (int at = 0; at < detail.length(); at++) {
            char sign = detail.charAt(at);
            if (sign == ' ' || sign == '(' || sign == ')'
                    || sign == '<' || sign == '>' || sign == ','
                    || sign == '=' || sign == '-') {
                return false;
            }
        }
        return true;
    }

    /**
     * LE PALIER du candidat au mot tapé (la recette de la
     * référence) : la correspondance EXACTE d'abord, le préfixe
     * SENSIBLE à la casse, le préfixe PLIÉ, les BOSSONS DU CHAMEAU
     * (« CS » y attrape « ColumnScope »), la SOUS-SÉQUENCE dans
     * l'ordre. Le texte de FILTRAGE du serveur d'abord (le nom nu),
     * le libellé ensuite ; quand la plage du serveur commence AVANT
     * le mot (un import qualifié — {@code java.ut|} — le mot tapé
     * n'est que « ut »), le palier du texte de la plage entière au
     * curseur répond à sa place.
     */
    private static int completionTier(jo.pigma.lsp.LspCompletionItem candidate,
            String prefix, TextBuffer buffer, int caret) {
        if (prefix.isEmpty()) {
            return CompletionRank.TIER_PREFIX_FOLDED;
        }
        int best = CompletionRank.tier(prefix, candidate.filterKey());
        if (best == CompletionRank.TIER_NONE) {
            best = CompletionRank.tier(prefix, candidate.label());
        }
        if (best != CompletionRank.TIER_NONE) {
            return best;
        }
        String typed = qualifiedTypedText(candidate, buffer, caret);
        if (typed != null && !typed.isEmpty()) {
            int viaEdit = CompletionRank.tier(typed, candidate.filterKey());
            if (viaEdit == CompletionRank.TIER_NONE) {
                viaEdit = CompletionRank.tier(typed, candidate.label());
            }
            return viaEdit;
        }
        return CompletionRank.TIER_NONE;
    }

    /**
     * Le candidat répond-il à la FAUTE BORNÉE (le dernier recours de
     * la référence : « Colunm » y attrape « Column », jamais quand un
     * palier d'avant répond) ? Le nom nu, le libellé, puis la plage
     * qualifiée du serveur.
     */
    private static boolean completionTypo(jo.pigma.lsp.LspCompletionItem candidate,
            String prefix, TextBuffer buffer, int caret) {
        if (prefix.isEmpty()) {
            return false;
        }
        if (CompletionRank.typoNear(prefix, candidate.filterKey())
                || CompletionRank.typoNear(prefix, candidate.label())) {
            return true;
        }
        String typed = qualifiedTypedText(candidate, buffer, caret);
        return typed != null && !typed.isEmpty()
                && (CompletionRank.typoNear(typed, candidate.filterKey())
                        || CompletionRank.typoNear(typed, candidate.label()));
    }

    /**
     * Le texte tapé de la PLAGE du serveur quand elle commence avant
     * le mot (l'import qualifié) : le texte entre l'ouverture de la
     * plage et le curseur, null quand la plage ne couvre pas le mot.
     */
    private static String qualifiedTypedText(jo.pigma.lsp.LspCompletionItem candidate,
            TextBuffer buffer, int caret) {
        jo.pigma.lsp.LspTextEdit edit = candidate.textEdit();
        if (edit == null || caret > buffer.length()) {
            return null;
        }
        int start = edit.range().start().toOffset(buffer);
        if (start < 0 || start >= caret
                || buffer.lineOfOffset(start) != buffer.lineOfOffset(caret)) {
            return null;
        }
        return buffer.getText(start, caret).toString();
    }

    /**
     * LE CANDIDAT CHOISI se pose : le remplacement propre ET les
     * remplacements additionnels du serveur (l'import automatique)
     * en UNE unité d'annulation. Quand le serveur ne rend les
     * additionnels qu'à la résolution (le cas des serveurs Java et
     * Kotlin), le candidat se résout d'abord — la pose attend la
     * réponse (une garde de 800 ms la rend sans, le texte qui a
     * bougé entre-temps abandonne la pose).
     *
     * @param entry le candidat choisi dans la carte
     * @return vrai quand la façade le pose elle-même
     */
    private boolean acceptCompletion(CompletionCard.Entry entry) {
        if (!completionEnabled || session == null) {
            return false;
        }
        jo.pigma.lsp.LspCompletionItem found;
        synchronized (completionCache) {
            // LA LIAISON HOMONYME : l'ORIGINE de la rangée (le FQN sous
            // le nom — le paquet d'un appelable, la classe déclarante
            // d'un membre) départage les porteurs du MÊME nom (le
            // terrain : les DEUX `Modifier`, chacun avec son paquet).
            found = bindByNameAndOrigin(completionCache, entry.name(), entry.origin());
        }
        if (found == null) {
            return false;
        }
        final jo.pigma.lsp.LspCompletionItem item = found;
        boolean mayHaveImports = item.additionalTextEdits().isEmpty()
                && capabilities.completionResolve();
        if (!mayHaveImports) {
            if (item.additionalTextEdits().isEmpty()) {
                return false;
            }
            applyCompletion(item, entry);
            return true;
        }
        final long revision = editRevision.get();
        final java.util.concurrent.atomic.AtomicBoolean done =
                new java.util.concurrent.atomic.AtomicBoolean();
        Runnable fallback = () -> {
            if (done.compareAndSet(false, true)
                    && revision == editRevision.get()) {
                applyCompletion(item, entry);
            }
        };
        view.postDelayed(fallback, 800L);
        // LE CHOIX SE JOUE À LA RÉPONSE, PAS AU FIL DE LA VUE : le CAS
        // part au fil QUI RÉPOND — la pose seule se poste au fil de la
        // vue. Le défaut du terrain : le CAS vivait DANS le post de la
        // vue ; la file encombrée (le serveur qui analyse y bloque la
        // trame) laissait passer le garde-fou de 800 ms DEVANT la pose
        // résolue — le texte se posait SANS l'import, la réponse
        // résolue (qui le portait) tombait sur un CAS consommé et se
        // perdait : « l'import n'est toujours pas ajouté ». Le CAS au
        // fil de la réponse gagne TOUJOURS quand la réponse vit (le
        // garde-fou ne sert qu'au serveur muet).
        session.resolveCompletionItem(item).whenComplete((resolved, failure) -> {
            if (done.compareAndSet(false, true)
                    && revision == editRevision.get()) {
                view.removeCallbacks(fallback);
                view.post(() -> applyCompletion(
                        resolved != null ? resolved : item, entry));
            }
        });
        return true;
    }

    /**
     * Pose le candidat : son texte sur sa plage, les remplacements
     * additionnels dans le même lot ; le curseur finit après le texte
     * posé (les ajouts AVANT lui — les imports — le décalent d'autant).
     */
    private void applyCompletion(jo.pigma.lsp.LspCompletionItem item,
            CompletionCard.Entry entry) {
        TextBuffer buffer = view.getBuffer();
        int caret = Math.min(view.getCaretOffset(), buffer.length());
        String text = !entry.insertText().isEmpty() ? entry.insertText()
                : entry.name();
        int start = entry.insertStart();
        int end = entry.insertEnd();
        if (start < 0 || end < start || end > buffer.length()) {
            start = caret;
            while (start > 0 && jo.pigma.editor.internal.view.CaretAndViewport
                    .isWordChar(buffer.charAt(start - 1))) {
                start--;
            }
            end = caret;
        }
        // les plages se prennent au texte AVANT toute pose (le protocole :
        // les additionnels vivent dans le document d'avant)
        List<int[]> spans = new ArrayList<>();
        List<jo.pigma.lsp.LspTextEdit> edits = new ArrayList<>();
        spans.add(new int[] {start, end});
        edits.add(new jo.pigma.lsp.LspTextEdit(new LspRange(
                LspPosition.ofOffset(buffer, start),
                LspPosition.ofOffset(buffer, end)), text));
        int shift = 0;
        for (jo.pigma.lsp.LspTextEdit extra : item.additionalTextEdits()) {
            int from = extra.range().start().toOffset(buffer);
            int to = extra.range().end().toOffset(buffer);
            boolean overlaps = from < end && to > start
                    || (from == to && from >= start && from <= end);
            if (from < 0 || to < from || to > buffer.length() || overlaps) {
                continue;
            }
            spans.add(new int[] {from, to});
            edits.add(extra);
            if (to <= start) {
                shift += extra.newText().length() - (to - from);
            }
        }
        // la liste monte dans le texte (la pose se fait du dernier au
        // premier) ; l'ordre d'arrivée départage deux ajouts au même point
        Integer[] order = new Integer[edits.size()];
        for (int at = 0; at < order.length; at++) {
            order[at] = at;
        }
        java.util.Arrays.sort(order, (left, right) ->
                Integer.compare(spans.get(left)[0], spans.get(right)[0]));
        List<jo.pigma.lsp.LspTextEdit> sorted = new ArrayList<>();
        for (Integer at : order) {
            sorted.add(edits.get(at));
        }
        if (view.searchFlows().applyTextEdits(sorted)) {
            view.caretTo(Math.min(view.getBuffer().length(),
                    start + shift + text.length()));
        }
    }

    /**
     * La nature du protocole devient l'icône de la carte (les natures
     * voisines s'y regroupent — la carte en porte sept, le protocole
     * en dit vingt-cinq).
     */
    private static int kindOf(int protocolKind) {
        switch (protocolKind) {
            case 1: // Text
                return CompletionCard.KIND_WORD;
            case 2: // Method
            case 3: // Function
                return CompletionCard.KIND_FUNCTION;
            case 4: // Constructor
            case 7: // Class
            case 8: // Interface
            case 13: // Enum
            case 22: // Struct
            case 23: // Event
            case 25: // TypeParameter
                return CompletionCard.KIND_CLASS;
            case 5: // Field
            case 6: // Variable
            case 10: // Property
            case 20: // EnumMember
            case 21: // Constant
                return CompletionCard.KIND_FIELD;
            case 9: // Module
            case 17: // File
            case 19: // Folder
                return CompletionCard.KIND_MODULE;
            case 14: // Keyword
                return CompletionCard.KIND_KEYWORD;
            default:
                return CompletionCard.KIND_UNKNOWN;
        }
    }

    /**
     * L'aide du serveur devient l'aide de la carte : les surcharges
     * y passent toutes (la ligne de chacune, la documentation de
     * chacun de ses paramètres, les PLAGES de chacun dans la ligne —
     * la forme {@code [start, end]} du protocole voyage quand le
     * serveur les porte TOUTES, sinon la découpe locale reprend), l'active
     * et le paramètre actif suivent.
     */
    private static CompletionEngine.SignatureHelp helpOf(
            jo.pigma.lsp.LspSignatureHelp help) {
        List<CompletionEngine.SignatureHelp.Overload> overloads = new ArrayList<>();
        for (jo.pigma.lsp.LspSignatureHelp.LspSignature signature
                : help.signatures()) {
            List<String> parameterDocs = new ArrayList<>();
            List<int[]> parameterRanges = new ArrayList<>();
            boolean toutesPlagees = true;
            for (jo.pigma.lsp.LspSignatureHelp.LspParameter parameter
                    : signature.parameters()) {
                parameterDocs.add(parameter.documentation());
                if (parameter.start() >= 0 && parameter.end() > parameter.start()) {
                    parameterRanges.add(new int[] {parameter.start(), parameter.end()});
                } else {
                    toutesPlagees = false;
                }
            }
            overloads.add(new CompletionEngine.SignatureHelp.Overload(
                    signature.label(), parameterDocs,
                    toutesPlagees ? List.copyOf(parameterRanges) : List.of()));
        }
        return new CompletionEngine.SignatureHelp(overloads,
                help.activeSignature(), help.activeParameter());
    }

    /**
     * La génération de la demande de signature vivante (le texte change : la réponse en vol se périme).
     */
    private final AtomicLong signatureGeneration = new AtomicLong();

    /**
     * LA GÉNÉRATION DE CHANGEMENT DE DOCUMENT (A4) : elle avance à
     * chaque fois que le document servi change — le branchement, le
     * débranchement, le passage d'onglet, l'ouverture d'un autre
     * document par l'hôte — et SEULEMENT là (les édition courantes
     * ne la touchent pas : les réponses de la frappe doivent
     * survivre). Les réponses PONCTUELLES en vol (survol, correctifs,
     * renommage, formatage, aller-à, usages, symboles) s'y gardent :
     * une réponse qui arrive après son changement se JETTE — aucune
     * carte ne s'ouvre du document d'avant dans le texte neuf.
     */
    private final AtomicLong documentChangeGeneration = new AtomicLong();

    /** Le curseur de la dernière demande de signature (la clef du cache). */
    private volatile int signatureCaret = -1;

    /** La dernière signature reçue du serveur (null : pas de réponse). */
    private volatile CompletionEngine.SignatureHelp signatureAnswer;

    /** Les diagnostics du dernier avis du serveur. */
    private volatile List<LspDiagnostic> diagnostics = List.of();

    /**
     * La MÉMOIRE des diagnostics par document (T2, la part
     * recommandée du prompt onglets) : la dernière publication de
     * chaque URI y vit — le retour sur un onglet réaffiche SES
     * diagnostics d'avant la bascule, le serveur republiera les
     * fraîches par-dessus.
     */
    private final java.util.Map<String, List<LspDiagnostic>>
            diagnosticsByUri = new java.util.concurrent.ConcurrentHashMap<>();

    /** L'écouteur de l'hôte (null : personne n'écoute). */
    private volatile DiagnosticsListener diagnosticsListener;

    /** L'écouteur des places d'ailleurs (null : elles se laissent). */
    private volatile NavigationListener navigationListener;

    /** L'écouteur des correctifs de DÉPENDANCE (l'hôte ajoute l'artefact manquant). */
    private volatile DependencyFixListener dependencyFixListener;

    /** Ce que le serveur a déclaré savoir (NONE sans initialisation). */
    private volatile LspCapabilities capabilities = LspCapabilities.NONE;

    /** La génération du surlignage vivant (le curseur bouge : la réponse en vol se périme). */
    private final AtomicLong highlightGeneration = new AtomicLong();

    /** Le report du surlignage vers le serveur (le curseur qui glisse ne questionne qu'à la pose). */
    private final Runnable highlightSync = this::pushHighlightToServer;

    /** LE TEMPS DE REPOS du caret avant que la bulle d'import se propose (ms)
     * — le miroir du délai de la référence (CodeAssist : le caret doit
     * se REPOSER, la frappe d'un mot à demi tapé n'y questionne pas). */
    private static final long IMPORT_BUBBLE_MS = 600L;

    /** LA BULLE D'IMPORT AU REPOS DU CURSEUR (la refonte du clignotement) : l'ampoule
     * proactive de la référence — le caret posé sur une ligne
     * diagnostiquée y propose ses correctifs. */
    private final Runnable importSync = this::askImportBubbleAtRest;

    /** La ligne des corrections serveur vivantes (la clef du cache des actions). */
    private volatile int codeActionsLine = -1;

    /** Les corrections du serveur reçues pour la ligne (le fil du lecteur y écrit). */
    private final List<QuickActionCard.Entry> codeActionsCache =
            Collections.synchronizedList(new ArrayList<>());

    /**
     * Le cache des correctifs par diagnostic (la clef : ligne et
     * message — la carte de diagnostic les y lit, la réponse
     * asynchrone y écrit).
     */
    private final java.util.Map<String, List<DiagnosticCard.Fix>> diagnosticFixCache =
            Collections.synchronizedMap(new java.util.HashMap<>());

    /**
     * Les rangées de l'aller au symbole reçues (l'espace de travail
     * — la réponse asynchrone y écrit, le fournisseur y lit : la
     * carte vit aux rangées connues pendant l'attente).
     */
    private volatile List<GotoCard.GotoRow> gotoRows = List.of();

    /** L'aller demandé, la réponse en vol (la carte s'ouvrira à l'arrivée). */
    private volatile boolean gotoAsked;

    /** Le report du changement de document vers le serveur (la synchronisation intégrale s'amortit). */
    private final Runnable documentSync = this::pushDocumentToServer;

    /** Une édition attend son didChange (la demande de surlignage le vide avant de partir). */
    private volatile boolean documentDirty;

    /**
     * La poignée de main a-t-elle ouvert le document ? La pompe de
     * synchronisation s'ignore tant que non (un didChange parti
     * avant le didOpen, le serveur réel l'ignore : le protocole
     * n'y connaît pas de document non ouvert — EmmyLua perdrait le
     * texte de vue et la liaison y paraîtrait morte).
     */
    private volatile boolean documentOpened;

    /**
     * L'état observable de la connexion (l'écouteur y naît à son
     * changement — la machine à états de la référence).
     */
    private volatile ConnectionStatus connectionStatus = ConnectionStatus.DISCONNECTED;

    /** L'identifiant du langage au registre (le didChange y route). */
    private String languageId;

    /** Le registre partagé (null : la voie directe d'un éditeur seul). */
    private LspWorkspace workspace;

    /** La définition du serveur du registre (le changement de document
     * y rattache le document neuf — la voie directe n'en a pas besoin). */
    private LspWorkspace.ServerDefinition definition;

    /** L'écouteur du document au registre (le détachement le retire). */
    private LspWorkspace.DocumentListener workspaceListener;

    /** L'écouteur du CYCLE du serveur au registre (un seul par façade — le
     *  rattache le remplace, le débranchement l'emporte : le rapport
     *  du terrain — chaque attache en posait un SANS le retirer,
     *  et le premier posé rejouait l'état « pas encore branché » d'un serveur
     *  dont la poignée de main venait de PARTIR : la façade disait « coupé »
     *  PUIS « branché », la pilule de l'hôte clignotait à chaque ouverture). */
    private LspWorkspace.ServerListener workspaceCycleListener;

    /** L'écouteur du cycle de la connexion (l'hôte). */
    private volatile ConnectionListener connectionListener;

    /**
     * L'exécuteur de l'arrêt : la poignée de main de la fermeture
     * (l'attente de la réponse du serveur, la fermeture ordonnée
     * des canaux) vit HORS du fil d'interface — l'écran ne gèle
     * plus au débranchement, l'arrêt se règle en fond et meurt
     * avec la dernière liaison (le fil y est démon). Un
     * rebranchement après un débranchement y relance l'exécuteur :
     * le champ n'est jamais lu après sa mise à mort.
     */
    private volatile ExecutorService shutdownExecutor = newExecutor();

    /**
     * L'exécuteur du balayage textuel des occurrences (le fil démon
     * du repli sans serveur — la teinte ne paie jamais le fil UI).
     */
    private volatile ExecutorService occurrenceExecutor = newOccurrenceExecutor();

    /**
     * Un exécuteur d'arrêt neuf (le fil démon de la fermeture).
     *
     * @return l'exécuteur, jamais null
     */
    private static ExecutorService newExecutor() {
        return Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pigma-lsp-stop");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Un exécuteur de balayage neuf (le fil démon du repli textuel).
     *
     * @return l'exécuteur, jamais null
     */
    private static ExecutorService newOccurrenceExecutor() {
        return Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pigma-occurrences");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * La génération de la pompe du document (le document change : les
     * réponses en vol des quatre fonctions du document se périment).
     */
    private final AtomicLong documentViewsGeneration = new AtomicLong();

    /**
     * Les symboles du dernier avis du serveur (la table des matières
     * du document — l'ampoule la porte à sa carte).
     */
    private volatile List<LspDocumentSymbol> symbols = List.of();

    /** L'écouteur du tampon : chaque édition reprogramme l'envoi du document. */
    private final TextListener textListener = new TextListener() {
        @Override
        public void textChanged(TextBuffer changed, int start, int removedLength,
                int insertedLength, int revision) {
            // LE SURLIGNAGE NE SURVIT PAS À L'ÉDITION (le défaut du
            // terrain : ses plages vivaient dans le texte d'AVANT et
            // glissaient sous la frappe, puis la demande partait AVANT
            // le didChange — réponse périmée — et le didChange les
            // rangeait enfin : la teinte clignotait) : elles se
            // rangent à la frappe, la réponse en vol se périme
            if (!view.analysisBridge().serverHighlights().isEmpty()) {
                view.analysisBridge().setServerHighlights(List.of());
            }
            highlightGeneration.incrementAndGet();
            editRevision.incrementAndGet();
            scheduleDocumentSync();
        }
    };

    /** Le compteur d'éditions (l'acceptation d'un candidat résolu s'abandonne si le texte a bougé). */
    private final AtomicLong editRevision = new AtomicLong();

    /** L'ancre du mot de la dernière demande de complétion (ligne:colonne de son début). */
    private volatile String completionAnchor;

    /**
     * LA REQUÊTE DE COMPLÉTION EN VOL (l'anti-rebond du popup — null : aucune) :
     * son annulation part au serveur (lsp4j envoie {@code $/cancelRequest}
     * à l'annulation du futur) — UNE requête en vol, jamais deux.
     */
    private volatile LspSession.CompletionRequest completionInFlight;

    /**
     * La dernière réponse du serveur était-elle COMPLÈTE ? Une liste
     * raccourcie ({@code isIncomplete} du protocole — le plafond
     * d'affichage des serveurs forge) se RE-QUESTIONNE à la frappe
     * qui ÉTEND le mot ; une liste complète se rétrécit seule au
     * client (la liste locale filtrée quand la réponse
     * est complète).
     */
    private volatile boolean completionCacheComplete = true;

    /** L'ancre du mot de la requête en vol (ligne:colonne de son début). */
    private volatile String inFlightAnchor;

    /** Le minuteur d'anti-rebond de la complétion (null : rien d'armé — l'anti-rebond du popup). */
    private Runnable completionTimer;

    /**
     * L'ANTI-REBOND de la complétion automatique (l'anti-rebond du popup — la
     * requête part APRÈS la frappe, pas PENDANT : une rafale ne fait
     * qu'UNE requête).
     */
    private static final long COMPLETION_DEBOUNCE_MS = 110L;

    /**
     * L'URI du document servi (le passage d'onglet l'avance, le
     * débranchement la rend null — l'hôte n'a plus à suivre la
     * façade par-devers elle).
     *
     * @return l'URI courante, null sans liaison
     */
    public String uri() {
        return uri;
    }

    /**
     * Le langage du document servi (le passage d'onglet l'avance).
     *
     * @return l'identifiant du langage au protocole, null sans
     *         liaison
     */
    public String languageId() {
        return languageId;
    }

    /**
     * Attache la façade à une vue : l'écouteur du tampon s'y pose (il
     * ne coûte rien sans liaison), les fournisseurs ne se posent
     * qu'au branchement.
     *
     * @param view la vue de l'éditeur, jamais {@code null}
     * @return la façade prête à recevoir un serveur
     */
    public static LspEditor attach(EditorView view) {
        return new LspEditor(view);
    }

    /**
     * Branche la façade au serveur PARTAGÉ d'un registre (la voie
     * multi-éditeurs : le premier éditeur d'un langage y monte le
     * serveur — la poignée de main y court UNE fois — les suivants
     * s'y raccrochent : le document part par {@code didOpen} au
     * serveur vivant, les avis y reviennent dispatchés par URI —
     * l'avis du document voisin n'atteint QUE l'éditeur du
     * document). Le dernier éditeur détaché ferme le serveur : la
     * durée de vie du processus y suit les documents ouverts. Un
     * registre partagé vit mieux qu'un mono-serveur par écran.
     *
     * @param registry    le registre de l'espace de travail, jamais
     *                    {@code null}
     * @param definition  la définition du serveur du langage, jamais
     *                    {@code null}
     * @param uri         l'URI du document au protocole
     * @param languageId l'identifiant du langage au protocole
     * @throws IOException si la fabrique du serveur échoue (les tubes)
     */
    public void attachToWorkspace(LspWorkspace registry,
            LspWorkspace.ServerDefinition definition, String uri,
            String languageId) throws java.io.IOException {
        if (this.session != null || workspace != null) {
            disconnect();
        }
        this.workspace = registry;
        this.definition = definition;
        this.uri = uri;
        this.languageId = languageId;
        resetProviders();
        // la connexion naît : la poignée de main court au registre
        // (l'état observable le dit — le toast « connexion en cours »)
        moveTo(ConnectionStatus.CONNECTING, null);
        // l'écouteur du document : les avis du registre ne valent
        // pour CE document (le fil du lecteur y appelle — le marshalling
        // à la vue y suit). L'URI filtrée est L'URI COURANTE DE LA
        // FAÇADE (le passage d'onglet l'avance — un écouteur figé à
        // l'URI d'origine n'entendrait JAMAIS le document qui arrive)
        workspaceListener = new LspWorkspace.DocumentListener() {
            @Override
            public void onDiagnostics(String published,
                    List<LspDiagnostic> fresh) {
                String current = LspEditor.this.uri;
                if (current != null && current.equals(published)) {
                    diagnostics = List.copyOf(fresh);
                    diagnosticsByUri.put(published, diagnostics);
                    // §3.3 : les plages du serveur se peignent en âmes
                    // ondulées sous leurs lignes (la sévérité y choisit
                    // sa couleur)
                    view.analysisBridge().setServerDiagnostics(diagnostics);
                    view.post(() -> {
                        if (diagnosticsListener != null) {
                            diagnosticsListener.onDiagnostics(diagnostics);
                        }
                        view.invalidate();
                    });
                }
            }

            @Override
            public java.util.concurrent.CompletableFuture<Boolean> onApplyEdit(
                    String label, java.util.Map<String,
                            List<jo.pigma.lsp.LspTextEdit>> edits) {
                // la voie du registre : le serveur partagé écrit par ce
                // document (le même chemin que la voie directe)
                return sessionListener().onApplyEdit(label, edits);
            }
        };
        LspSession shared = registry.attach(languageId, definition, uri,
                view.getBuffer().toString(), workspaceListener);
        if (shared == null) {
            // la fabrique a échoué : la façade reste débranchée (le
            // toast de l'hôte y dira « la liaison ne monte pas »)
            if (workspaceCycleListener != null) {
                registry.removeServerListener(workspaceCycleListener);
                workspaceCycleListener = null;
            }
            workspace = null;
            workspaceListener = null;
            this.uri = null;
            moveTo(ConnectionStatus.DISCONNECTED, "la liaison ne monte pas");
            throw new java.io.IOException("la fabrique du serveur a échoué");
        }
        this.session = shared;
        // LE CYCLE DU SERVEUR, posé APRÈS l'attache et AVANT tout
        // événement : l'écouteur du registre est posé une fois par
        // attache (l'ancien part — le champ en garde UN seul), il ne
        // parle QUE pour LE serveur de la définition (le registre
        // partagé parle pour TOUS : sans le filtre du nom, l'état d'un
        // serveur voindre éteignait la façade du sien). Le rejeu de
        // l'état courant ne dit plus « coupé » pendant la poignée de
        // main : l'événement de MORT seul abat la liaison.
        if (workspaceCycleListener != null) {
            registry.removeServerListener(workspaceCycleListener);
        }
        workspaceCycleListener = (serverName, connected, reason) -> {
            LspWorkspace.ServerDefinition current = LspEditor.this.definition;
            if (current == null || !current.name().equals(serverName)) {
                return;     // le registre parle pour TOUS — la façade écoute LE SIEN
            }
            if (connected) {
                LspSession alive = LspEditor.this.session;
                if (alive != null) {
                    capabilities = alive.capabilities();
                    poserTriggersAnnonces();
                    documentOpened = true;
                }
                moveTo(ConnectionStatus.CONNECTED, null);
            } else {
                documentOpened = false;
                moveTo(ConnectionStatus.DISCONNECTED, reason);
            }
        };
        registry.addServerListener(workspaceCycleListener);
        // le serveur déjà vivant (keep-alive) : sa naissance est partie
        // bien avant cet écouteur — l'état s'y lit directement, aucun
        // événement ne reviendra la dire
        if (registry.isAlive(languageId)) {
            capabilities = shared.capabilities();
            poserTriggersAnnonces();
            documentOpened = true;
            moveTo(ConnectionStatus.CONNECTED, null);
        }
        attachProviders();
        view.setServerQuickActionProvider(this::serverQuickActionsAt);
        view.post(view::invalidate);
    }

    private LspEditor(EditorView view) {
        this.view = view;
        view.getBuffer().addListener(textListener);
        // le document change sous la façade (A4 — l'hôte ouvre un
        // autre document sans passer par elle) : tout ce qui parlait
        // de l'ancien se périme
        view.setDocumentChangeListener(this::onViewDocumentChanged);
        // le fournisseur du SERVEUR sur l'ampoule : les fonctions du
        // protocole s'y lisent APRÈS les intentions de l'hôte (le
        // second slot — la place de l'hôte demeure)
        view.setServerQuickActionProvider(this::serverQuickActionsAt);
        // le curseur se suit : le surlignage des occurrences s'y
        // redemande (amorti — le curseur qui glisse ne questionne
        // qu'à la pose) ; par AJOUT — l'ancienne pose remplaçante
        // tuait l'écouteur que l'hôte avait posé AVANT l'attache
        // (la façade vit À CÔTÉ de l'hôte, jamais À SA PLACE)
        view.addSelectionListener(this::onSelectionMoved);
    }

    /**
     * Branche un serveur DANS le même processus : lsp4j porte le
     * protocole (JSON-RPC et gson dessous), les tubes ne quittent
     * pas la machine. Le document part au serveur ({@code didOpen}
     * du texte courant), les fournisseurs se posent.
     *
     * @param server     le serveur de langage, jamais {@code null}
     * @param uri        l'URI du document au protocole
     * @param languageId l'identifiant du langage au protocole ("java", "lua"…)
     * @throws IOException si la liaison ne monte pas (les tubes)
     */
    public void connectInProcess(LanguageServer server, String uri, String languageId)
            throws IOException {
        connect(LspSession.beside(server, sessionListener()), uri, languageId);
    }

    /**
     * Branche le serveur EMMYLUA RÉEL, d'UN SEUL TRAIT (la demande du
     * terrain : « trop de méthodes dans le sample qui devraient
     * être dans l'éditeur — l'intégration doit être facile ») : le
     * porteur n'a plus qu'à tenir le texte. L'espace de travail naît
     * au cache de l'application (la bibliothèque standard Lua s'y
     * extrait, le document y devient un vrai fichier — seul
     * répertoire où un exécutable vit depuis l'appareil), le serveur
     * part par processus ({@code libemmylua_ls.so}, tiré du
     * {@code nativeLibraryDir} du porteur), la liaison s'y branche.
     *
     * @param context le contexte du porteur (l'application hôte)
     * @param luaText le texte du document Lua de démonstration
     * @throws IOException si le serveur manque à l'architecture ou si
     *                     l'espace de travail ne s'écrit pas
     */
    public void connectEmmyLua(android.content.Context context, String luaText)
            throws IOException {
        java.io.File executable = new java.io.File(
                context.getApplicationInfo().nativeLibraryDir,
                "libemmylua_ls.so");
        if (!executable.canExecute()) {
            throw new IOException("le serveur EmmyLua manque pour cette architecture ("
                    + android.os.Build.SUPPORTED_ABIS[0] + ")");
        }
        java.io.File workspace = new java.io.File(context.getCacheDir(), "emmylua");
        java.io.File resources = new java.io.File(workspace, "resources");
        java.io.File document = new java.io.File(workspace, "demo.lua");
        // l'espace de travail naît ici (le cache le laisse absent au
        // premier lancement) — sans lui l'écriture du texte échoue et
        // le serveur ne part jamais
        java.nio.file.Files.createDirectories(resources.toPath());
        // writeString n'existe pas dans android.jar (Java 11, jamais
        // porté) — l'écriture classique y va, octet par octet
        java.io.FileOutputStream out = new java.io.FileOutputStream(document);
        try {
            out.write(luaText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
        Process server = new ProcessBuilder(executable.getAbsolutePath(),
                        "--resources-path", resources.getAbsolutePath())
                .directory(workspace)
                .redirectError(new java.io.File(resources, "stderr.log"))
                .start();
        connectProcess(server, document.toURI().toString(), "lua");
    }

    /**
     * La dernière ligne parlante de la stderr du serveur EmmyLua
     * (l'arrière du processus y dit sa mort : l'erreur de démarrage,
     * le port occupé, la ressource manquante) — le porteur s'y sert
     * à son toast de déconnexion.
     *
     * @param context le contexte du porteur
     * @return la ligne, ou null quand elle ne parle pas
     */
    public String lastEmmyLuaError(android.content.Context context) {
        java.io.File log = new java.io.File(
                new java.io.File(context.getCacheDir(), "emmylua"),
                "resources/stderr.log");
        if (!log.isFile()) {
            return null;
        }
        try (java.io.BufferedReader lines = new java.io.BufferedReader(
                new java.io.FileReader(log))) {
            String last = null;
            String line;
            while ((line = lines.readLine()) != null) {
                if (!line.isBlank()) {
                    last = line;
                }
            }
            return last != null && last.length() > 120
                    ? last.substring(0, 120) : last;
        } catch (IOException noRead) {
            return null;
        }
    }

    /**
     * Branche un serveur lancé PAR PROCESSUS (l'exécutable vit hors
     * de la machine virtuelle) : lsp4j cadre les messages sur son
     * entrée et sa sortie standard.
     *
     * @param process    le serveur vivant, jamais {@code null}
     * @param uri       l'URI du document au protocole
     * @param languageId l'identifiant du langage au protocole
     */
    public void connectProcess(Process process, String uri, String languageId) {
        connect(LspSession.overProcess(process, sessionListener()), uri, languageId);
    }

    /**
     * Branche une liaison déjà montée (des flux donnés, un serveur
     * déjà lancé) : la négociation d'initialisation y court, le
     * document part au serveur, les fournisseurs se posent. Une
     * liaison vivante se débranche d'abord ({@link #disconnect()}).
     *
     * @param liaison   la liaison montée, jamais {@code null}
     * @param uri       l'URI du document au protocole
     * @param languageId l'identifiant du langage au protocole
     */
    public void connect(LspSession liaison, String uri, String languageId) {
        if (this.session != null) {
            disconnect();
        }
        // le document servi CHANGE (un branchement neuf) : les
        // réponses d'une liaison d'avant se périment
        documentChangeGeneration.incrementAndGet();
        this.session = liaison;
        this.uri = uri;
        resetProviders();
        // la connexion naît : la poignée de main y court (l'état
        // observable — la machine à états de la référence ; l'hôte
        // y dit « connexion en cours » au doigt)
        moveTo(ConnectionStatus.CONNECTING, null);
        liaison.setRootUri(rootUriOf(uri));
        liaison.initialize("pigma").whenComplete((result, failure) -> {
            // la négociation a échoué (le serveur mort au départ, le
            // canal cassé) : le document n'y ouvre pas — la liaison
            // sans poignée de main ne connaît rien
            if (failure != null || result == null) {
                // la négociation a échoué : la liaison est morte au
                // départ — l'état le dit (le toast de l'app y
                // naîtra : « le serveur ne répond pas »)
                moveTo(ConnectionStatus.DISCONNECTED,
                        failure != null ? failure.getMessage() : "aucune réponse d'initialisation");
                return;
            }
            // les capacités négociées y tombent (le fil du lecteur) :
            // la façade n'y offre que ce que le serveur a DECLARÉ
            // savoir — demander une fonction non déclarée offense le
            // protocole (la leçon de la référence)
            capabilities = LspCapabilities.fromResult(result);
            // les déclencheurs ANNONCÉS atteignent la vue (la carte
            // naît sur CE que le serveur sait compléter)
            poserTriggersAnnonces();
            // l'aller au symbole vit de la capacité déclarée : sans
            // elle le fournisseur se retire (le débordement n'y
            // propose rien — le câblage AVANT la négociation l'avait
            // posé, la réponse le reprend)
            if (!capabilities.workspaceSymbol()) {
                view.serverMenus().setGotoProvider(null);
            }
            // le document n'ouvre qu'APRÈS la poignée de main
            // complète (la leçon du branchement : un didOpen parti
            // pendant l'initialize, le serveur réel le rejette —
            // EmmyLua refuse le premier document, la liaison y
            // paraît morte : « non connecté »)
            liaison.didOpen(uri, view.getBuffer().toString(), languageId);
            documentOpened = true;
            // la connexion vit : le document ouvert, les capacités
            // connues — l'état observable le dit (le toast de
            // l'app : « serveur connecté »)
            moveTo(ConnectionStatus.CONNECTED, null);
            view.post(() -> {
                view.analysisBridge().setServerHighlights(List.of());
                scheduleHighlightSync();
                // la pompe du document y démarre : les symboles, les
                // indices, les plis, les jetons sémantiques décrivent
                // le document — pas le curseur
                refreshDocumentViews();
            });
        });
        attachProviders();
        // le fournisseur du serveur sur l'ampoule se repose : un
        // débranchement antérieur l'avait retiré (la reconnexion y
        // remet les fonctions du protocole — l'hôte n'y touche pas)
        view.setServerQuickActionProvider(this::serverQuickActionsAt);
        // la trame qui suit porte les marqueurs du premier avis
        view.post(view::invalidate);
    }

    /**
     * La liaison vit-elle encore (un serveur branché, pas encore
     * débranché) ?
     *
     * @return vrai si un serveur y vit
     */
    public boolean isConnected() {
        return connectionStatus == ConnectionStatus.CONNECTED;
    }

    /**
     * Débranche la liaison vivante : les fournisseurs se retirent, les
     * caches se rangent, la liaison s'arrête (le processus meurt),
     * les diagnostics s'oublient.
     */
    public void disconnect() {
        if (session == null) {
            return;
        }
        // le document servi CHANGE (la liaison meurt) : les réponses
        // en vol se périment
        documentChangeGeneration.incrementAndGet();
        // la voie du registre : la façade s'y détache (le dernier
        // parti ferme le serveur — les autres éditeurs du registre
        // vivent), la voie directe garde la fermeture directe
        if (workspace != null) {
            LspWorkspace registry = workspace;
            LspWorkspace.DocumentListener listener = workspaceListener;
            LspWorkspace.ServerListener cycleListener = workspaceCycleListener;
            String language = languageId;
            String documentUri = uri;
            view.removeCallbacks(documentSync);
            view.removeCallbacks(highlightSync);
            view.removeCallbacks(importSync);
            // LES DIAGNOSTICS S'OUBLIENT VRAIMENT (la javadoc le
            // promettait, le code ne le faisait pas) : la liaison
            // morte ne publie plus — le compte périmé du dernier avis
            // ne doit plus se lire à la gouttière ni au panneau (le
            // terrain du harnais : le refresh EN RETARD du dernier
            // publish d'une liaison fermée y posait son compte d'avant
            // — l'écran d'après le lisait pour du frais)
            diagnostics = List.of();
            view.analysisBridge().setServerDiagnostics(List.of());
            view.serverMenus().setInfoProvider(null);
            view.completionEngine().setSuggestionProvider(null);
            view.completionEngine().setCompletionAcceptHandler(null);
            view.completionEngine().setCodeNavigator(null);
            view.completionEngine().setSignatureProvider(null);
            view.setDiagnosticProvider(null);
            view.setServerQuickActionProvider(null);
            view.serverMenus().setGotoProvider(null);
            view.analysisBridge().setServerHighlights(List.of());
            documentViewsGeneration.incrementAndGet();
            view.analysisBridge().setInlayHints(List.of());
            view.analysisBridge().setServerFoldRegions(List.of());
            view.analysisBridge().setServerSemantics(List.of());
            resetProviders();
            documentOpened = false;
            capabilities = LspCapabilities.NONE;
            workspace = null;
            workspaceListener = null;
            // le cycle du serveur part AVEC la façade (le rapport
            // du terrain : un écouteur qui survit au
            // débranchement parlait encore à une façade morte)
            workspaceCycleListener = null;
            languageId = null;
            session = null;
            uri = null;
            moveTo(ConnectionStatus.DISCONNECTED, null);
            if (listener != null) {
                registry.detach(language, documentUri, listener);
            }
            if (cycleListener != null) {
                registry.removeServerListener(cycleListener);
            }
            view.post(view::invalidate);
            return;
        }
        view.removeCallbacks(documentSync);
        view.removeCallbacks(highlightSync);
        view.removeCallbacks(importSync);
        // LES DIAGNOSTICS S'OUBLIENT VRAIMENT (la voie directe pareil —
        // la javadoc le promettait, le code ne le faisait pas)
        diagnostics = List.of();
        view.analysisBridge().setServerDiagnostics(List.of());
        view.serverMenus().setInfoProvider(null);
        view.completionEngine().setSuggestionProvider(null);
        view.completionEngine().setCompletionAcceptHandler(null);
            view.completionEngine().setCodeNavigator(null);
        view.completionEngine().setSignatureProvider(null);
        view.setDiagnosticProvider(null);
        view.setServerQuickActionProvider(null);
        view.serverMenus().setGotoProvider(null);
        view.analysisBridge().setServerHighlights(List.of());
        // la couverture du document se range pareillement : les
        // indices, les plis, les jetons sémantiques du serveur mort
        // ne valent plus rien
        documentViewsGeneration.incrementAndGet();
        view.analysisBridge().setInlayHints(List.of());
        view.analysisBridge().setServerFoldRegions(List.of());
        view.analysisBridge().setServerSemantics(List.of());
        resetProviders();
        documentOpened = false;
        capabilities = LspCapabilities.NONE;
        moveTo(ConnectionStatus.DISCONNECTED, null);
        // la poignée de main de l'arrêt part au fil de fond : le fil
        // d'interface ne l'attend plus (l'attente d'une seconde y
        // gelait l'écran) — la liaison change de main ici, la
        // fermeture s'y règle, l'exécuteur meurt après elle (un
        // rebranchement en relance un neuf)
        LspSession stopping = session;
        session = null;
        uri = null;
        ExecutorService stoppingExecutor = shutdownExecutor;
        shutdownExecutor = newExecutor();
        stoppingExecutor.execute(() -> {
            try {
                stopping.shutdown();
            } finally {
                stoppingExecutor.shutdown();
            }
        });
        // le balayage textuel SURVIT à la liaison (il porte la teinte
        // des fichiers SANS serveur — xml, gradle, texte) : son fil
        // reste démon, la liaison ne l'éteint pas
        view.post(view::invalidate);
    }

    /**
     * Change le document ouvert côté serveur (le passage d'onglet) :
     * l'onglet qui s'en va se FERME ({@code didClose} à la voie
     * directe, détachement au registre — le dernier d'un langage y
     * ferme son serveur), celui qui arrive s'OUVRE au TEXTE COURANT
     * de la vue et au langage donné — le serveur ne voit jamais le
     * contenu d'un onglet sous l'URI d'un autre. Les réponses en vol
     * de l'ancien document se périment (la génération du document
     * avance : aucune carte ne s'ouvrira d'une réponse tardive), ses
     * vues se rangent (surlignages, plis, jetons, indices — les
     * positions ne valent plus) et la pompe du document neuf repart.
     *
     * <p>La voie du registre : le document qui ARRIVE s'attache
     * AVANT que l'ancien s'en aille (le compte des éditeurs n'y
     * tombe jamais à zéro — le serveur du langage ne repaie pas la
     * poignée de main à chaque passage d'onglet) ; la définition du
     * langage qui arrive vient du CATALOGUE du registre (posée par
     * l'attache d'origine ou {@code register}) — l'hôte n'a rien à
     * reporter au passage. Un langage sans serveur connu détache
     * honnêtement : l'état le dit (« aucun serveur pour ce
     * langage »).</p>
     *
     * <p>La vue doit déjà porter le texte du document qui arrive :
     * l'hôte RESTAURE l'état du nouvel onglet AVANT d'appeler (le
     * {@code didOpen} y emporte le texte restauré). Sans liaison
     * vivante ou vers le même document : rien ne se passe.</p>
     *
     * @param newUri        l'URI du document qui arrive
     * @param newLanguageId le langage du document qui arrive
     */
    public void switchDocument(String newUri, String newLanguageId) {
        switchDocument(newUri, newLanguageId, null);
    }

    /**
     * Le passage d'onglet EXPLICITE : la définition du langage qui
     * arrive se pose en même temps (elle nourrit le catalogue du
     * registre — les passages suivants n'auront plus à la reporter).
     *
     * @param newUri         l'URI du document qui arrive
     * @param newLanguageId  le langage du document qui arrive
     * @param newDefinition  la définition du serveur du langage qui
     *                       arrive, ou null pour le catalogue du
     *                       registre
     */
    public void switchDocument(String newUri, String newLanguageId,
            LspWorkspace.ServerDefinition newDefinition) {
        if (newUri == null || newLanguageId == null
                || (newUri.equals(uri) && newLanguageId.equals(languageId))) {
            return;
        }
        // sans liaison ET sans registre : rien ne se passe (une
        // façade neuve y attend son attache — l'ancien droit)
        if (session == null && workspace == null) {
            return;
        }
        // la pompe de l'ancien document s'arrête : son envoi différé ne
        // doit pas partir sous l'URI neuve
        view.removeCallbacks(documentSync);
        view.removeCallbacks(highlightSync);
        view.removeCallbacks(importSync);
        // le document servi CHANGE : les réponses ponctuelles en vol
        // de l'ancien se périment
        documentChangeGeneration.incrementAndGet();
        // les réponses en vol de l'ancien se périment, ses vues se
        // rangent (les positions ne valent plus)
        documentViewsGeneration.incrementAndGet();
        signatureGeneration.incrementAndGet();
        highlightGeneration.incrementAndGet();
        view.analysisBridge().setServerHighlights(List.of());
        view.analysisBridge().setInlayHints(List.of());
        view.analysisBridge().setServerFoldRegions(List.of());
        view.analysisBridge().setServerSemantics(List.of());
        // T2 du rapport : les diagnostics de l'ancien fichier ne
        // valent plus pour le nouveau — la gouttière, la carte au
        // toucher et le tap ne liront plus ses plages ; les âmes
        // ondulées se rangent pareil. LA MÉMOIRE par URI rend les
        // siennes au document qui ARRIVE (un onglet déjà vu y
        // retrouve SES squiggles d'avant, le serveur republiera
        // les fraîches par-dessus)
        List<LspDiagnostic> known = diagnosticsByUri.get(newUri);
        diagnostics = known == null ? List.of() : known;
        view.analysisBridge().setServerDiagnostics(diagnostics);
        resetProviders();
        String leavingUri = uri;
        String leavingLanguage = languageId;
        if (workspace != null) {
            // LA VOIE DU REGISTRE : le document qui ARRIVE s'attache
            // D'ABORD (le compte des éditeurs n'y tombe jamais à
            // zéro — le serveur du langage vit), l'ancien s'en va
            // ENSUITE (son document se ferme au serveur)
            LspWorkspace.DocumentListener listener = workspaceListener;
            LspSession shared = workspace.attach(newLanguageId,
                    newDefinition, newUri,
                    view.getBuffer().toString(), listener);
            if (listener != null && leavingUri != null
                    && leavingLanguage != null) {
                workspace.detach(leavingLanguage, leavingUri, listener);
            }
            if (shared != null) {
                uri = newUri;
                languageId = newLanguageId;
                session = shared;
                // la définition courante suit le langage qui arrive (le
                // catalogue la rend quand le passage n'en portait pas) :
                // l'écouteur du cycle filtre par SON nom — une définition
                // périmée y éteignait la façade du langage qui arrive
                LspWorkspace.ServerDefinition used = newDefinition != null
                        ? newDefinition : workspace.registered(newLanguageId);
                if (used != null) {
                    definition = used;
                }
                capabilities = shared.capabilities();
                poserTriggersAnnonces();
                documentOpened = true;
            } else {
                // AUCUN serveur connu pour le langage qui arrive :
                // l'ancien est parti, la façade vit débranchée (le
                // toast de l'hôte y dira « aucun serveur pour ce
                // langage » — un passage vers un langage servi y
                // remontra la liaison par le registre)
                uri = newUri;
                languageId = newLanguageId;
                session = null;
                documentOpened = false;
                moveTo(ConnectionStatus.DISCONNECTED,
                        "aucun serveur pour ce langage");
            }
        } else if (documentOpened
                && connectionStatus == ConnectionStatus.CONNECTED) {
            // LA VOIE DIRECTE : l'onglet qui s'en va se FERME, celui
            // qui arrive s'OUVRE au texte courant de la vue
            if (leavingUri != null) {
                session.didClose(leavingUri);
            }
            uri = newUri;
            languageId = newLanguageId;
            session.didOpen(uri, view.getBuffer().toString(), languageId);
            // le MÊME serveur vivant garde ses déclencheurs annoncés
            // (resetProviders les a détachés en tête de passage)
            poserTriggersAnnonces();
        } else {
            // la liaison ne porte aucun document ouvert : le changement
            // se réduit au rebasage (le didOpen suivra à la connexion)
            uri = newUri;
            languageId = newLanguageId;
        }
        // la pompe du document neuf repart : les symboles, les indices,
        // les plis, les jetons sémantiques décrivent le document d'après
        refreshDocumentViews();
        scheduleHighlightSync();
        view.post(view::invalidate);
    }

    /**
     * LE DOCUMENT A CHANGÉ SOUS LA FAÇADE (A4 — l'hôte a ouvert un
     * autre document par la vue, sans passer par le passage
     * d'onglet) : tout ce qui parlait de l'ancien se périme — les
     * générations avancent (aucune réponse en vol n'ouvrira de
     * carte, les réponses ponctuelles comme celles de la frappe),
     * les caches se rangent, la pompe de synchronisation s'arrête
     * (l'hôte décide de la suite : le passage d'onglet y rouvrira,
     * le débranchement y rangera). Les vues du serveur, la vue les
     * range elle-même au vrai changement d'Autre texte (la
     * réouverture du MÊME n'y touche pas : ses plans cuits restent).
     */
    private void onViewDocumentChanged() {
        documentChangeGeneration.incrementAndGet();
        documentViewsGeneration.incrementAndGet();
        signatureGeneration.incrementAndGet();
        highlightGeneration.incrementAndGet();
        // T2 du rapport : le document changé sous la façade — les
        // diagnostics de l'ancien texte ne valent plus rien ; les
        // âmes ondulées se rangent pareil
        diagnostics = List.of();
        view.analysisBridge().setServerDiagnostics(List.of());
        resetProviders();
        // le serveur VIVANT garde ses déclencheurs annoncés (la
        // remise à zéro les retire avec la requête en vol)
        if (session != null) {
            poserTriggersAnnonces();
        }
        view.removeCallbacks(documentSync);
        view.removeCallbacks(highlightSync);
        view.removeCallbacks(importSync);
    }

    /**
     * La liaison meurt sans débrancher la façade (le harnais y
     * reproduit le crash de l'appareil : la future d'une requête
     * échoue « flux fermé », la réponse arrive null — la façade
     * doit survivre).
     */
    public void harnessKillSession() {
        LspSession alive = session;
        if (alive == null) {
            return;
        }
        alive.harnessCloseStreams();
    }

    /**
     * Le survol demande-t-il au serveur ?
     *
     * @param enabled vrai pour demander (vaut par défaut)
     */
    public void setHoverEnabled(boolean enabled) {
        hoverEnabled = enabled;
    }

    /**
     * La complétion demande-t-elle au serveur ?
     *
     * @param enabled vrai pour demander (vaut par défaut)
     */
    public void setCompletionEnabled(boolean enabled) {
        completionEnabled = enabled;
    }

    /**
     * L'aide aux paramètres demande-t-elle au serveur ?
     *
     * @param enabled vrai pour demander (vaut par défaut)
     */
    public void setSignatureHelpEnabled(boolean enabled) {
        signatureEnabled = enabled;
    }

    /**
     * Les diagnostics montent-ils à la carte (et à la gouttière) ?
     *
     * @param enabled vrai pour monter (vaut par défaut)
     */
    public void setDiagnosticsEnabled(boolean enabled) {
        diagnosticsEnabled = enabled;
        view.post(view::invalidate);
    }


    /**
     * L'écouteur des diagnostics du serveur : le panneau de l'hôte s'y
     * rafraîchit (l'appel arrive sur le fil de l'interface, la
     * liste y est entière).
     *
     * @param listener l'écouteur (null : personne n'écoute)
     */
    /**
     * Pose l'écouteur du cycle de la connexion (l'app y dit la
     * liaison vivante ou morte au doigt — le toast).
     *
     * @param listener l'écouteur, {@code null} pour le retirer
     */
    public void setConnectionListener(ConnectionListener listener) {
        connectionListener = listener;
    }

    /**
     * L'état courant de la connexion (l'écouteur y naît, l'écran
     * y lit).
     *
     * @return l'état, jamais {@code null}
     */
    public ConnectionStatus connectionStatus() {
        return connectionStatus;
    }

    /**
     * Une liaison vit-elle SOUS la façade (branchée ET vivante, ou
     * morte mais pas encore débranchée) ? Le bouton de l'écran y
     * décide : détacher une liaison morte (la nettoyer) plutôt que
     * d'en relancer une par-dessus.
     *
     * @return vrai tant qu'une liaison y est posée
     */
    public boolean hasConnection() {
        return session != null;
    }

    public void setDiagnosticsListener(DiagnosticsListener listener) {
        diagnosticsListener = listener;
    }

    /**
     * L'écouteur des places d'un AUTRE document : l'aller-à la
     * définition ou les références du serveur peuvent viser un autre
     * fichier — l'hôte qui tient plusieurs documents y navigue lui-
     * même (l'éditeur n'en tient qu'un, les places d'ailleurs se
     * laissent sans écouteur).
     *
     * @param listener l'écouteur (null : personne n'écoute)
     */
    public void setNavigationListener(NavigationListener listener) {
        navigationListener = listener;
    }

    /**
     * LE FOURNISSEUR DU TEXTE D'AILLEURS (le goto riche) : l'aperçu
     * d'une définition externe et les EXTRAITS d'usages d'autres
     * fichiers y lisent quelques lignes du document cible — l'hôte
     * qui tient les fichiers les rend (null : l'éditeur reste honnête,
     * l'aperçu dit son message, les extraits d'ailleurs restent
     * vides).
     *
     * <p>La réponse ne court JAMAIS sur le fil d'interface : le futur
     * se résout sur le fil de l'hôte, la carte s'ouvre au retour sur
     * le fil de la vue.</p>
     */
    public interface ExternalTextProvider {

        /**
         * Les lignes demandées d'un document d'ailleurs.
         *
         * @param uri       le document visé
         * @param startLine la première ligne voulue (0-based, la ligne
         *                  de la cible)
         * @param lineCount le nombre de lignes voulu
         * @return le futur des lignes (nul : l'hôte ne tient pas ce
         *         document — l'honnêteté prime)
         */
        java.util.concurrent.CompletableFuture<List<String>> linesOf(
                String uri, int startLine, int lineCount);
    }

    /** Le fournisseur du texte d'ailleurs (null : personne ne sert). */
    private volatile ExternalTextProvider externalTextProvider;

    /**
     * Le fournisseur du texte d'ailleurs se pose — l'hôte qui tient
     * les fichiers y sert les lignes des documents externes.
     *
     * @param provider le fournisseur (null : personne ne sert)
     */
    public void setExternalTextProvider(ExternalTextProvider provider) {
        externalTextProvider = provider;
    }

    /**
     * L'écouteur des correctifs de DÉPENDANCE se pose : le serveur
     * qui propose d'AJOUTER L'ARTEFACT MANQUANT (le genre
     * {@code quickfix.dependency} — l'import résolu par AUCUN candidat
     * du classpath, le nom qualifié dans les données) y passe la main
     * — c'est L'HÔTE qui tient le build (écrire la dépendance,
     * télécharger, réindexer : le serveur ne le peut pas). Sans
     * écouteur, ces correctifs ne s'affichent même pas (honnête —
     * l'hôte qui n'en veut pas ne les voit pas).
     *
     * @param listener l'écouteur, null pour retirer
     */
    public void setDependencyFixListener(DependencyFixListener listener) {
        dependencyFixListener = listener;
    }

    /**
     * L'écouteur d'un correctif de dépendance : l'hôte y ajoute
     * l'artefact au build et relance la résolution (le téléchargement
     * et l'indexation suivent — le serveur se re-nourrit du modèle
     * rafraîchi, le diagnostic meurt de lui-même).
     */
    public interface DependencyFixListener {

        /**
         * Un correctif de dépendance se joue : les données du serveur
         * portent le nom qualifié de la référence manquante (la clef
         * {@code fqcn} — le package racine y devine l'artefact).
         *
         * @param action l'action du serveur (titre, données), jamais null
         */
        void onDependencyFix(jo.pigma.lsp.LspCodeAction action);
    }

    /**
     * Le surlignage des occurrences suit-il le curseur (le protocole
     * {@code textDocument/documentHighlight} — la teinte bleue, la
     * recherche reste ambre) ? La coupure range la teinte et périmé
     * l'avis en vol ; le retour REDEMANDE les occurrences du curseur
     * courant (la teinte revient sans bouger le doigt).
     *
     * @param enabled vrai pour suivre (vaut par défaut)
     */
    public void setDocumentHighlightEnabled(boolean enabled) {
        documentHighlightEnabled = enabled;
        if (!enabled) {
            highlightGeneration.incrementAndGet();
            view.removeCallbacks(highlightSync);
            view.analysisBridge().setServerHighlights(List.of());
        } else if (session != null) {
            scheduleHighlightSync();
        }
    }

    /**
     * L'aller-à la définition du symbole au curseur : le serveur y
     * rend ses places — celle du MÊME document y fait sauter le
     * curseur (la trame suivante y portera la paire d'appariement),
     * les places d'un autre document partent à l'écouteur de
     * l'hôte. Le serveur qui ne sait pas (la capacité non déclarée)
     * ne s'y offense pas ; le serveur qui ne répond rien y dit «
     * aucune définition ».
     */
    public void requestDefinition() {
        if (session == null || !capabilities.definition()) {
            return;
        }
        LspPosition position = caretPosition();
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.definition(uri, position).whenComplete((places, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : le saut
                        // parlerait de l'ancien texte
                        return;
                    }
                    navigateTo(places, view.searchFlows().wordAtCaret(), "définition");
                }));
    }

    /**
     * L'aller-à la DÉCLARATION du symbole au curseur
     * ({@code textDocument/declaration}) ; le serveur qui ne la
     * déclare pas (la plupart des serveurs Java) y répond par sa
     * définition — la même place pour la plupart des langages.
     */
    public void requestDeclaration() {
        if (session == null) {
            return;
        }
        if (!capabilities.declaration()) {
            requestDefinition();
            return;
        }
        navigate("déclaration", session::declaration);
    }

    /**
     * L'aller-à l'IMPLÉMENTATION du symbole au curseur
     * ({@code textDocument/implementation}) : plusieurs places se
     * choisissent dans la carte des cibles.
     */
    public void requestImplementation() {
        if (session == null) {
            return;
        }
        if (!capabilities.implementation()) {
            sayAtCaret("le serveur ne gère pas les implémentations");
            return;
        }
        navigate("implémentation", session::implementation);
    }

    /**
     * L'aller-à la DÉFINITION DU TYPE du symbole au curseur
     * ({@code textDocument/typeDefinition}).
     */
    public void requestTypeDefinition() {
        if (session == null) {
            return;
        }
        if (!capabilities.typeDefinition()) {
            sayAtCaret("le serveur ne gère pas la définition du type");
            return;
        }
        navigate("définition du type", session::typeDefinition);
    }

    /**
     * L'aller-à au SUPER du symbole au curseur (le contrat expérimental
     * {@code textDocument/superDefinition} des serveurs assemblés) : la
     * méthode de BASE d'une redéfinition, sinon le supertype DIRECT du
     * type en contexte. La cible unique saute, la cible multiple ouvre
     * la carte du choix (une rangée par cible, son libellé picker y
     * vit) ; la cible d'un AUTRE document part à l'écouteur riche de
     * l'hôte avec ses OFFSETS (il tient les onglets, lui).
     */
    public void requestSuper() {
        if (session == null) {
            return;
        }
        if (!capabilities.superDefinition()) {
            sayAtCaret("le serveur ne gère pas l'aller au super");
            return;
        }
        String symbol = view.searchFlows().wordAtCaret();
        LspPosition position = caretPosition();
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.superDefinition(uri, position).whenComplete((targets, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // cibles parleraient de l'ancien texte
                        return;
                    }
                    navigateSuperTargets(targets, symbol, failure);
                }));
    }

    /**
     * Les cibles du super reçues y naviguent : la réponse ratée dit son
     * message, la liste vide dit « aucun super trouvé », la cible
     * unique saute, la carte du choix s'ouvre sinon.
     *
     * @param targets  les cibles du serveur, null sans réponse
     * @param symbol   le symbole questionné (le titre le dit)
     * @param failure  la panne du fil, null quand tout va
     */
    private void navigateSuperTargets(List<jo.pigma.lsp.LspSuperTarget> targets,
            String symbol, Throwable failure) {
        if (failure != null) {
            sayAtCaret("le serveur n'a pas répondu");
            return;
        }
        if (targets == null || targets.isEmpty()) {
            sayAtCaret("aucun super trouvé");
            return;
        }
        if (targets.size() == 1) {
            jumpSuper(targets.get(0));
            return;
        }
        showSuperCard(targets, symbol);
    }

    /**
     * LA CARTE DU CHOIX DU SUPER : une rangée par cible — le libellé
     * picker du serveur (« run  ·  Base ») et son fichier à droite, le
     * choix y navigue.
     *
     * @param targets les cibles du serveur, jamais vide
     * @param symbol  le symbole questionné
     */
    private void showSuperCard(List<jo.pigma.lsp.LspSuperTarget> targets,
            String symbol) {
        String name = symbol == null ? "" : symbol;
        List<TargetCard.Target> rows = new ArrayList<>();
        for (jo.pigma.lsp.LspSuperTarget target : targets) {
            if (target == null || target.path() == null) {
                continue;
            }
            final jo.pigma.lsp.LspSuperTarget chosen = target;
            rows.add(new TargetCard.Target(chosen.label().isEmpty()
                    ? name : chosen.label(), fileNameOf(uriOfSuper(chosen)),
                    0, "", () -> jumpSuper(chosen)));
        }
        if (rows.isEmpty()) {
            sayAtCaret("aucun super trouvé");
            return;
        }
        view.serverMenus().showTargetPopup("Supers de « " + name + " »", rows);
    }

    /**
     * Le saut à une cible du super : la cible du MÊME document y reçoit
     * le curseur (les offsets du serveur parlent du tampon vivant), la
     * cible d'un AUTRE document part à l'écouteur riche de l'hôte
     * (l'URI normalisée, les offsets, le libellé).
     *
     * @param target la cible visée
     */
    private void jumpSuper(jo.pigma.lsp.LspSuperTarget target) {
        if (target == null || target.path() == null) {
            return;
        }
        String targetUri = uriOfSuper(target);
        if (uri != null && uri.equals(targetUri)) {
            TextBuffer buffer = view.getBuffer();
            int offset = Math.min(Math.max(0, target.start()), buffer.length());
            view.caretTo(offset);
            return;
        }
        if (navigationListener != null) {
            navigationListener.onExternalTarget(new NavigationListener.ExternalTarget(
                    targetUri, target.start(), target.end(), target.label()));
            return;
        }
        sayAtCaret("la cible vit dans un autre document");
    }

    /**
     * L'URI du document d'une cible du super : le contrat du fil rend un
     * chemin NU ou une URI — la normalisation y pose le préfixe
     * {@code file://} quand aucun schéma ne vit (le miroir des deux
     * moteurs, Java qui rend un chemin, Kotlin qui rend une URI).
     *
     * @param target la cible du serveur
     * @return l'URI du document porteur, jamais null
     */
    private static String uriOfSuper(jo.pigma.lsp.LspSuperTarget target) {
        String path = target.path();
        if (path.contains("://")) {
            return path;
        }
        return path.startsWith("/") ? "file://" + path : "file:///" + path;
    }

    /** La question de navigation part, la réponse saute ou ouvre la carte des cibles. */
    private void navigate(String quoi, java.util.function.BiFunction<String,
            LspPosition, java.util.concurrent.CompletableFuture<List<LspLocation>>> ask) {
        LspPosition position = caretPosition();
        final String symbol = view.searchFlows().wordAtCaret();
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        ask.apply(uri, position).whenComplete((places, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        return;
                    }
                    navigateTo(places, symbol, quoi);
                }));
    }

    /**
     * LA DÉFINITION EN APERÇU (la définition en aperçu du rapport — le « Quick
     * Definition » de l'atelier) : lire la déclaration du symbole au
     * curseur SANS quitter la position — la question part au serveur
     * ({@code textDocument/definition}, la MÊME question que l'aller-à),
     * la carte s'ouvre sur les lignes de la déclaration (une douzaine
     * au plafond, lues du document courant), le bouton « Ouvrir » y
     * saute. La définition d'un AUTRE document se laisse à l'hôte
     * (l'éditeur n'en tient qu'un — l'aller-à y va, l'aperçu n'y
     * ment pas : il ne lit pas ce qu'il n'a pas).
     */
    public void requestDefinitionPreview() {
        if (session == null || !capabilities.definition()) {
            return;
        }
        String symbol = view.searchFlows().wordAtCaret();
        LspPosition position = caretPosition();
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.definition(uri, position).whenComplete((places, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : l'aperçu
                        // parlerait de l'ancien texte
                        return;
                    }
                    showDefinitionPreview(places, symbol);
                }));
    }

    /**
     * La carte de l'aperçu se construit des places reçues : la
     * PREMIÈRE définition du MÊME document y vit (ses lignes se
     * lisent, « Ouvrir » y saute), celle d'un autre document se
     * laisse à l'hôte.
     *
     * @param places les places du serveur
     * @param symbol le symbole questionné
     */
    private void showDefinitionPreview(List<LspLocation> places,
            String symbol) {
        if (places == null || places.isEmpty()) {
            sayAtCaret("aucune définition trouvée");
            return;
        }
        LspLocation place = places.get(0);
        if (place == null || place.range() == null) {
            sayAtCaret("aucune définition trouvée");
            return;
        }
        if (uri == null || !uri.equals(place.uri())) {
            // LA DÉFINITION D'AILLEURS (le goto riche) : le fournisseur
            // du texte de l'hôte y lit les lignes de la cible —
            // l'aperçu ne quitte TOUJOURS pas la position, mais il ne
            // ment plus (« vit dans un autre document ») quand
            // l'hôte tient le document ; le bouton « Ouvrir » y saute
            previewExternal(place, symbol);
            return;
        }
        TextBuffer buffer = view.getBuffer();
        int offset = Math.min(offsetOf(buffer, place.range().start()),
                buffer.length());
        int line = buffer.lineOfOffset(offset);
        List<String> lines = new ArrayList<>();
        for (int at = line; at < Math.min(line + 12, buffer.getLineCount());
                at++) {
            lines.add(buffer.getText(buffer.getLineStart(at),
                    buffer.getLineEnd(at)).toString());
        }
        view.serverMenus().showDefinitionPreview(new PreviewCard.Preview(
                symbol == null ? "" : symbol, "", line, lines,
                () -> view.caretTo(offset)));
    }

    /**
     * L'aperçu d'une définition d'AUTRE document : les lignes se
     * demandent au fournisseur de l'hôte (le fil d'interface n'attend
     * jamais), la carte s'ouvre au retour — ou le message honnête
     * demeure quand personne ne sert le document.
     *
     * @param place  la place externe visée
     * @param symbol le symbole questionné
     */
    private void previewExternal(LspLocation place, String symbol) {
        ExternalTextProvider provider = externalTextProvider;
        if (provider == null) {
            sayAtCaret("la définition vit dans un autre document");
            return;
        }
        int line = place.range().start().line();
        provider.linesOf(place.uri(), line, 12)
                .whenComplete((lines, failure) -> view.post(() -> {
                    if (lines == null || lines.isEmpty()) {
                        sayAtCaret("la définition vit dans un autre document");
                        return;
                    }
                    final LspLocation target = place;
                    view.serverMenus().showDefinitionPreview(new PreviewCard.Preview(
                            symbol == null ? "" : symbol,
                            fileNameOf(target.uri()), line, lines,
                            () -> jumpTo(target)));
                }));
    }

    /**
     * La question des symboles de l'espace de travail part ({@code
     * workspace/symbol} — l'aller au symbole du rapport) : la réponse
     * construit les RANGÉES de la carte (le nom, l'icône de sa
     * nature, le fichier · la ligne à droite, le saut au choix), la
     * carte ouverte se rouvre fraîche à son arrivée (les rangées
     * connues y tiennent l'attente — le fil d'interface n'attend
     * jamais).
     */
    private void askWorkspaceSymbols() {
        if (session == null || !capabilities.workspaceSymbol()) {
            return;
        }
        final long change = documentChangeGeneration.get();
        session.workspaceSymbol("").whenComplete((answer, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // rangées parléraient de l'ancien texte
                        return;
                    }
                    if (failure != null || answer == null || answer.isEmpty()) {
                        return;
                    }
                    List<GotoCard.GotoRow> rows = new ArrayList<>();
                    for (LspWorkspaceSymbol symbol : answer) {
                        if (symbol == null || symbol.location() == null) {
                            continue;
                        }
                        LspLocation place = symbol.location();
                        final LspLocation target = place;
                        int line = place.range() == null || place.range().start() == null
                                ? 0 : Math.max(0, place.range().start().line());
                        String where = fileNameOf(place.uri()) + " · ligne "
                                + (line + 1);
                        rows.add(new GotoCard.GotoRow(symbol.name(),
                                kindOf(symbol.kind()), where,
                                () -> jumpTo(target)));
                    }
                    gotoRows = List.copyOf(rows);
                    // la carte ouverte se ROUVRE fraîche (la réponse
                    // arrive après l'ouverture aux rangées d'avant) ;
                    // l'aller demandé à un cache vide s'y OUVRE (le
                    // premier tap ne reste pas sans effet)
                    if (view.serverMenus().gotoCard() != null && view.serverMenus().gotoCard().isShown()) {
                        view.serverMenus().showGotoPopup(gotoRows);
                    } else if (gotoAsked) {
                        gotoAsked = false;
                        view.serverMenus().showGotoPopup(gotoRows);
                    }
                }));
    }

    /**
     * LES USAGES du symbole au curseur — LA COMMANDE UNIQUE (R-C du
     * rapport des popups : deux moteurs y vivaient, deux résultats
     * pour la MÊME intention — la recherche du document ouvrait la
     * carte, le serveur sautait à la première occurrence). La carte
     * vit immédiate aux occurrences du document (le repli), les
     * références SÉMANTIQUES du serveur y REMPLACENT la liste à leur
     * arrivée ; les places du MÊME document se surlignent aussi (la
     * teinte bleue du protocole — chaque usage se lit d'un coup
     * d'œil dans le texte), les places d'un autre document partent à
     * l'écouteur de l'hôte.
     */
    public void requestReferences() {
        view.serverMenus().showUsagesPopup();
    }

    /**
     * Le fournisseur d'usages de la vue : les références du serveur
     * ({@code textDocument/references}) deviennent les RANGÉES de la
     * carte (chaque rangée porte son extrait, le choix y navigue —
     * plus un saut aveugle à la première occurrence) ; la réponse
     * nulle (pas de liaison, la capacité manque, le serveur se tait)
     * rend la place à la recherche du document.
     *
     * @param symbol le mot au curseur
     * @param line   la ligne du curseur
     * @param column la colonne du curseur
     * @param answer l'écouteur de la réponse (les rangées, ou null)
     */
    private void usagesFor(String symbol, int line, int column,
            EditorView.UsageAnswer answer) {
        if (session == null || uri == null || !capabilities.references()) {
            answer.answer(null);
            return;
        }
        LspPosition position = new LspPosition(line, column);
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.references(uri, position, true).whenComplete((places, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // usages parleraient de l'ancien texte
                        answer.answer(null);
                        return;
                    }
                    if (places == null || places.isEmpty()) {
                        answer.answer(null);
                        return;
                    }
                    // toutes les places du DOCUMENT se surlignent : les
                    // usages se lisent d'un coup d'œil (les places
                    // d'ailleurs ne se peignent JAMAIS ici — leurs
                    // lignes parlent d'un autre texte)
                    List<LspRange> here = new ArrayList<>();
                    for (LspLocation place : places) {
                        if (place != null && place.range() != null
                                && uri.equals(place.uri())) {
                            here.add(place.range());
                        }
                    }
                    view.analysisBridge().setServerHighlights(here);
                    highlightGeneration.incrementAndGet();
                    // LA LISTE GROUPÉE PAR FICHIER (le goto riche) : les
                    // usages d'AUTRES documents ne partennent PLUS à
                    // l'écouteur (il ouvrait un onglet PAR fichier — le
                    // terrain : « les usages ne fonctionnent pas
                    // correctement ») : chaque place vit dans la CARTE
                    // (le fichier et son extrait y se lisent, le choix y
                    // ouvre l'onglet) ; l'extrait d'ailleurs vient du
                    // fournisseur de l'hôte quand il sert la ligne
                    List<UsageCard.Usage> rows = new ArrayList<>();
                    List<UsageCard.Usage> local = usageRowsOf(places);
                    if (local != null) {
                        rows.addAll(local);
                    }
                    List<LspLocation> external = new ArrayList<>();
                    for (LspLocation place : places) {
                        if (place != null && place.range() != null
                                && !uri.equals(place.uri())) {
                            external.add(place);
                        }
                    }
                    if (external.isEmpty()) {
                        answer.answer(rows.isEmpty() ? null : rows);
                        return;
                    }
                    fillExternalUsageRows(external, rows, answer);
                }));
    }

    /**
     * Les rangées d'usages d'AUTRES documents : l'extrait de la ligne
     * de chaque place se demande au fournisseur de l'hôte (le fil
     * d'interface n'attend jamais), la carte s'ouvre UNE fois au
     * retour — sans fournisseur, la rangée vit sans extrait (le
     * fichier et la ligne y suffisent, l'honnêteté prime).
     *
     * @param external les places d'ailleurs, dans l'ordre du serveur
     * @param rows     les rangées du document courant (complétées ici)
     * @param answer   l'écouteur de la carte
     */
    private void fillExternalUsageRows(List<LspLocation> external,
            List<UsageCard.Usage> rows, EditorView.UsageAnswer answer) {
        ExternalTextProvider provider = externalTextProvider;
        if (provider == null) {
            for (LspLocation place : external) {
                rows.add(externalUsageRow(place, ""));
            }
            answer.answer(rows.isEmpty() ? null : rows);
            return;
        }
        List<java.util.concurrent.CompletableFuture<String>> excerpts =
                new ArrayList<>();
        for (LspLocation place : external) {
            excerpts.add(provider
                    .linesOf(place.uri(), place.range().start().line(), 1)
                    .thenApply(lines -> lines == null || lines.isEmpty()
                            ? "" : lines.get(0)));
        }
        java.util.concurrent.CompletableFuture
                .allOf(excerpts.toArray(
                        new java.util.concurrent.CompletableFuture[0]))
                .whenComplete((ignored, failure) -> view.post(() -> {
                    for (int at = 0; at < external.size(); at++) {
                        rows.add(externalUsageRow(external.get(at),
                                excerpts.get(at).getNow("")));
                    }
                    answer.answer(rows.isEmpty() ? null : rows);
                }));
    }

    /**
     * La rangée d'une usage d'ailleurs : le fichier porteur, la ligne
     * et sa colonne, l'extrait quand le fournisseur l'a servi — le
     * choix y ouvre l'onglet de l'hôte à la position (la place part à
     * l'écouteur, le contrat établi de l'aller-à externe).
     *
     * @param place   la place d'ailleurs
     * @param excerpt l'extrait de la ligne (vide : personne ne l'a servie)
     * @return la rangée de la carte
     */
    private UsageCard.Usage externalUsageRow(LspLocation place,
            String excerpt) {
        String line = excerpt == null ? "" : excerpt.trim();
        String trimmed = line.length() > 80 ? line.substring(0, 80) : line;
        final LspLocation target = place;
        return new UsageCard.Usage(target.range().start().line(),
                target.range().start().character(), fileNameOf(target.uri()),
                trimmed, () -> jumpTo(target));
    }

    /**
     * Les rangées de la carte pour les places d'un même document :
     * l'extrait de la ligne (le code se lit dans la carte), la
     * navigation au choix. Null quand aucune place n'y vit : la
     * recherche du document tient la place.
     *
     * @param places les places du serveur
     * @return les rangées, ou null
     */
    private List<UsageCard.Usage> usageRowsOf(List<LspLocation> places) {
        TextBuffer buffer = view.getBuffer();
        List<UsageCard.Usage> rows = new ArrayList<>();
        for (LspLocation place : places) {
            if (place == null || place.range() == null
                    || !uri.equals(place.uri())) {
                continue;
            }
            int offset = Math.min(offsetOf(buffer, place.range().start()),
                    buffer.length());
            int line = buffer.lineOfOffset(offset);
            int column = offset - buffer.getLineStart(line);
            int lineStart = buffer.getLineStart(line);
            String lineText = buffer.getText(lineStart,
                    buffer.getLineEnd(line)).toString();
            String excerpt = lineText.length() > 80
                    ? lineText.substring(0, 80) : lineText;
            final int at = offset;
            rows.add(new UsageCard.Usage(line, column, "", excerpt,
                    () -> caretAt(at)));
        }
        return rows.isEmpty() ? null : rows;
    }

    /**
     * Le curseur se pose à l'offset (borné au texte vivant — la carte
     * peut vivre plus que le document d'avant).
     *
     * @param offset l'offset visé
     */
    private void caretAt(int offset) {
        view.caretTo(Math.min(offset, view.getBuffer().length()));
    }

    /**
     * Le renommage du symbole au curseur : la préparation du protocole
     * ({@code textDocument/prepareRename}) y vérifie d'abord le
     * symbole — le serveur qui n'offre pas la préparation y tente le
     * renommage direct. La carte s'ouvre au caret : le nom neuf
     * démarre du symbole (la façon d'Android Studio), la validation
     * y part au serveur ({@code textDocument/rename}), les
     * remplacements de chaque occurrence se posent en UNE unité
     * d'annulation.
     */
    public void requestRename() {
        if (session == null || !capabilities.rename()) {
            return;
        }
        String symbol = view.searchFlows().wordAtCaret();
        if (symbol.isEmpty()) {
            sayAtCaret("aucun symbole au curseur");
            return;
        }
        LspPosition position = caretPosition();
        if (capabilities.prepareRename()) {
            final long change = documentChangeGeneration.get();
            flushPendingDocument();
            session.prepareRename(uri, position).whenComplete((range, failure) ->
                    view.post(() -> {
                        if (change != documentChangeGeneration.get()) {
                            // le document a changé pendant le vol : la
                            // carte parlerait de l'ancien texte
                            return;
                        }
                        if (range == null) {
                            sayAtCaret("le symbole ne se renomme pas (dit le serveur)");
                            return;
                        }
                        view.serverMenus().showRenamePopup(symbol, this::submitRename);
                    }));
            return;
        }
        view.serverMenus().showRenamePopup(symbol, this::submitRename);
    }

    /**
     * Le formatage du document : le serveur réécrit les lignes
     * ({@code textDocument/formatting}), les remplacements se posent
     * en une unité d'annulation — la façon d'Android Studio (Ctrl+Alt+L).
     */
    public void formatDocument() {
        if (session == null || !capabilities.formatting()) {
            return;
        }
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.formatting(uri, view.tabSize(), true).whenComplete((edits, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // remplacements parleraient de l'ancien texte —
                        // les POSER corromprait le neuf
                        return;
                    }
                    if (!view.searchFlows().applyTextEdits(edits)) {
                        sayAtCaret("rien à formater (dit le serveur)");
                    }
                }));
    }

    /**
     * Pose sur la vue les déclencheurs de complétion ANNONCÉS PAR LE
     * SERVEUR (les {@code triggerCharacters} de sa déclaration — les
     * plans de parité XML/Java de l'atelier : le constat
     * « le consommateur ne lit pas les triggerCharacters » y vivait
     * depuis le plan Kotlin §3.3 ; le XML frappe {@code <}, {@code /},
     * {@code :}, {@code =} que la liste en dur ignorait — la carte y
     * naît désormais sur CE que le serveur dit savoir compléter). La
     * liste vide retombe sur le repli natif {@code .@} de la vue (une
     * vue sans serveur garde ses déclencheurs). Le record a déjà
     * DÉDUPLIQUÉ par égalité en gardant l'ordre : ici ne reste que le
     * filtre null/vide, jamais une seconde dédup.
     */
    private void poserTriggersAnnonces() {
        StringBuilder triggers = new StringBuilder();
        for (String annonce : capabilities.completionTriggers()) {
            if (annonce != null && !annonce.isEmpty()) {
                triggers.append(annonce);
            }
        }
        view.completionEngine().setSuggestionTriggers(triggers.length() == 0 ? null : triggers.toString());
    }

    /**
     * Ce que le serveur a déclaré savoir (la négociation de
     * l'initialisation — l'hôte y lit ce que la façade offre).
     *
     * @return les capacités négociées, NONE sans liaison
     */
    public LspCapabilities capabilities() {
        return capabilities;
    }

    /**
     * Les places reçues y naviguent : la place UNIQUE du MÊME
     * document fait sauter le curseur (borné au texte), celle d'un
     * AUTRE document part à l'écouteur de l'hôte (il tient plusieurs
     * documents, lui) ; aucune place y dit « non trouvé » —
     * l'aller-à d'Android Studio parle pareil. LE CHOIX DE CIBLES
     * (le choix de cibles — D-P3 du rapport des popups) : le serveur qui renvoie
     * PLUSIEURS places ne saute plus à la première, AVEUGLE aux
     * autres — la carte des cibles s'y ouvre (une rangée par cible,
     * l'extrait s'y lit, le choix y navigue).
     *
     * @param places  les places du serveur, null sans réponse
     * @param symbol le symbole questionné (le titre le dit)
     * @param quoi    le nom de la chose cherchée (le message le dit)
     */
    private void navigateTo(List<LspLocation> places, String symbol, String quoi) {
        if (places == null || places.isEmpty()) {
            sayAtCaret("aucune " + quoi + " trouvée");
            return;
        }
        if (places.size() > 1) {
            showTargetsCard(places, symbol, quoi);
            return;
        }
        jumpTo(places.get(0));
    }

    /**
     * LA CARTE DU CHOIX DE CIBLES (le choix de cibles) : une rangée par place — le
     * symbole, le fichier et sa ligne à droite, l'EXTRAIT de la
     * ligne dessous (le code de la cible se lit dans la carte — le
     * choix y navigue).
     */
    private void showTargetsCard(List<LspLocation> places, String symbol,
            String quoi) {
        TextBuffer buffer = view.getBuffer();
        String name = symbol == null ? "" : symbol;
        List<TargetCard.Target> rows = new ArrayList<>();
        for (LspLocation place : places) {
            if (place == null || place.range() == null) {
                continue;
            }
            int offset = offsetOf(buffer, place.range().start());
            int line = buffer.lineOfOffset(
                    Math.min(Math.max(0, offset), buffer.length()));
            String file = "";
            String excerpt = "";
            if (uri == null || !uri.equals(place.uri())) {
                // la place d'un AUTRE document : la ligne est celle du
                // serveur (le tampon courant ne la connaît pas)
                line = place.range().start().line();
            }
            if (uri != null && uri.equals(place.uri())) {
                String lineText = buffer.getText(buffer.getLineStart(line),
                        buffer.getLineEnd(line)).toString();
                excerpt = lineText.length() > 80
                        ? lineText.substring(0, 80) : lineText;
            } else {
                file = fileNameOf(place.uri());
            }
            final LspLocation target = place;
            rows.add(new TargetCard.Target(name, file, line, excerpt,
                    () -> jumpTo(target)));
        }
        if (rows.isEmpty()) {
            sayAtCaret("aucune " + quoi + " trouvée");
            return;
        }
        view.serverMenus().showTargetPopup(capitalized(quoi) + "s de « " + name + " »", rows);
    }

    /** Le saut à une place : le document courant y reçoit le curseur,
     * un autre document part à l'écouteur de l'hôte. */
    private void jumpTo(LspLocation place) {
        if (place == null) {
            return;
        }
        // LE GOTO OUVRE L'ONGLET (le terrain du jour deux : « il
        // devrait être comme codeassist, par exemple pour déclaration,
        // ouvrir un nouvel onglet ») : la cible du MÊME document part AUSSI à
        // l'écouteur de l'hôte quand il vit — l'hôte qui tient les onglets
        // y pose le sien (l'onglet déjà ouvert s'ACTIVE et la ligne s'y
        // révèle, le retour reste au tampon) ; sans écouteur, le saut
        // interne demeure (l'éditeur seul n'a jamais eu d'onglet)
        if (uri != null && uri.equals(place.uri())) {
            TextBuffer buffer = view.getBuffer();
            int offset = Math.min(offsetOf(buffer, place.range().start()),
                    buffer.length());
            // L'EMPLACEMENT RÉCENT (les fichiers récents — les fichiers récents) : chaque
            // saut du document s'y enregistre (le fichier, la ligne,
            // l'extrait — le retour y revient)
            int line = buffer.lineOfOffset(offset);
            String lineText = buffer.getText(buffer.getLineStart(line),
                    buffer.getLineEnd(line)).toString();
            String excerpt = lineText.length() > 60
                    ? lineText.substring(0, 60) : lineText;
            view.serverMenus().recentFiles().recordLocation(fileNameOf(uri), line,
                    excerpt, android.os.SystemClock.uptimeMillis(),
                    () -> view.caretTo(offset));
            if (navigationListener != null) {
                // l'hôte ouvre (ou ACTIVE) l'onglet du document — le saut
                // interne ne part QUE s'il n'y prend pas le geste
                navigationListener.onExternalPlaces(place.uri(), List.of(place));
                view.caretTo(offset);
                return;
            }
            view.caretTo(offset);
            return;
        }
        if (navigationListener != null) {
            navigationListener.onExternalPlaces(place.uri(), List.of(place));
        } else {
            sayAtCaret("la cible vit dans un autre document");
        }
    }

    /** Le nom de fichier d'un URI (le queue après le dernier slash). */
    private static String fileNameOf(String fileUri) {
        if (fileUri == null) {
            return "";
        }
        int slash = fileUri.lastIndexOf('/');
        return slash >= 0 ? fileUri.substring(slash + 1) : fileUri;
    }

    /** La première lettre en majuscule (le titre de la carte le dit). */
    private static String capitalized(String word) {
        if (word == null || word.isEmpty()) {
            return "Cible";
        }
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }

    /**
     * La validation du renommage : la requête part au serveur, la
     * réponse posera les remplacements (chaque occurrence du symbole
     * — une seule unité d'annulation). Parti : la carte se range.
     *
     * @param symbol  le symbole d'origine
     * @param newName le nom neuf soumis
     * @return vrai quand la requête part (la carte se range)
     */
    private boolean submitRename(String symbol, String newName) {
        if (session == null) {
            return false;
        }
        LspPosition position = caretPosition();
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.renameAll(uri, position, newName).whenComplete((all, failure) ->
                view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // remplacements parleraient de l'ancien texte —
                        // l'aperçu mentirait, les POSER corromprait
                        return;
                    }
                    List<jo.pigma.lsp.LspTextEdit> edits =
                            all == null ? null : all.get(uri);
                    // LES AUTRES FICHIERS (le défaut du terrain : le
                    // renommage ne posait que le document courant, sans
                    // le dire — le projet restait à moitié renommé) : le
                    // titre de l'aperçu l'annonce
                    int others = 0;
                    if (all != null) {
                        for (java.util.Map.Entry<String,
                                List<jo.pigma.lsp.LspTextEdit>> entry : all.entrySet()) {
                            if (!entry.getKey().equals(uri)
                                    && !entry.getValue().isEmpty()) {
                                others++;
                            }
                        }
                    }
                    if (edits == null || edits.isEmpty()) {
                        sayAtCaret(others > 0
                                ? "le renommage ne touche que d'autres fichiers (" + others + ") — non appliqué"
                                : "le renommage ne pose rien (dit le serveur)");
                        return;
                    }
                    final String warning = others == 0 ? ""
                            : " — " + others + " autre(s) fichier(s) NON modifié(s)";
                    view.serverMenus().showRenamePreview("Renommer « " + symbol
                            + " » en « " + newName + " »" + warning,
                            renameOccurrencesOf(edits));
                }));
        return true;
    }

    /**
     * LES OCCURRENCES DU RENOMMAGE (l'aperçu du renommage) : chaque
     * remplacement du serveur devient une rangée — sa place à droite
     * (la ligne), l'EXTRAIT de la ligne dessous (le code se lit), son
     * remplacement attaché (la case cochée le pose à l'application).
     *
     * @param edits les remplacements du serveur
     * @return les occurrences, jamais null
     */
    private List<RenamePreviewCard.Occurrence> renameOccurrencesOf(
            List<LspTextEdit> edits) {
        TextBuffer buffer = view.getBuffer();
        List<RenamePreviewCard.Occurrence> occurrences = new ArrayList<>();
        for (LspTextEdit edit : edits) {
            if (edit == null || edit.range() == null) {
                continue;
            }
            int offset = Math.min(offsetOf(buffer, edit.range().start()),
                    buffer.length());
            int line = buffer.lineOfOffset(offset);
            String lineText = buffer.getText(buffer.getLineStart(line),
                    buffer.getLineEnd(line)).toString();
            String excerpt = lineText.length() > 60
                    ? lineText.substring(0, 60) : lineText;
            occurrences.add(new RenamePreviewCard.Occurrence(
                    "ligne " + (line + 1), excerpt, List.of(edit)));
        }
        return occurrences;
    }

    /**
     * Les fonctions du protocole à l'ampoule (APRÈS les intentions de
     * l'hôte — le second slot) : l'aller-à la définition, les
     * références, le renommage, le formatage — chacun ne se montre
     * que sur la capacité DECLAREE (demander une fonction non déclarée
     * offense le protocole) ; les corrections rapides du serveur
     * ({@code textDocument/codeAction}) s'y suivent, leur réponse
     * arrive asynchrone — le cache par ligne y tient, la carte ouverte
     * se rouvre fraîche à l'arrivée.
     *
     * @param line   la ligne du curseur
     * @param column la colonne du curseur
     * @return les fonctions du serveur, jamais null
     */
    private List<QuickActionCard.Entry> serverQuickActionsAt(int line, int column) {
        List<QuickActionCard.Entry> actions = new ArrayList<>();
        if (session == null || uri == null) {
            return actions;
        }
        // les libellés y vivent à la SOURCE UNIQUE des chaînes de la
        // vue (la localisation de l'hôte y passe — les défauts portent
        // le français courant)
        if (capabilities.definition()) {
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().definitionEntry(),
                    this::requestDefinition, QuickActionCard.Glyph.GOTO));
            // L'APERÇU DE LA DÉFINITION (la définition en aperçu) :
            // lire la déclaration SANS quitter la position (le bouton «
            // Ouvrir » y saute)
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().definitionPreviewEntry(),
                    this::requestDefinitionPreview, QuickActionCard.Glyph.EYE));
        }
        if (capabilities.references()) {
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().referencesEntry(),
                    () -> view.serverMenus().showUsagesPopup(), QuickActionCard.Glyph.QUOTES));
        }
        if (capabilities.rename()) {
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().renameEntry(),
                    this::requestRename, QuickActionCard.Glyph.PENCIL));
        }
        if (capabilities.formatting()) {
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().formatEntry(),
                    this::formatDocument, QuickActionCard.Glyph.ALIGN));
        }
        if (capabilities.documentSymbol()) {
            actions.add(new QuickActionCard.Entry(
                    view.serverMenus().popupStrings().symbolsEntry(),
                    this::showSymbolsCard, QuickActionCard.Glyph.TREE));
        }
        if (capabilities.codeAction()) {
            actions.addAll(codeActionsAt(line));
        }
        return actions;
    }

    /**
     * Le genre d'un correctif d'import : LES CONVENTIONS RÉELLES y
     * vivent — le genre standard {@code quickfix.import} (jdtls et
     * les serveurs Eclipse), sa DESCENDANCE ({@code
     * quickfix.import.fqn} des serveurs forge), tout genre qui
     * s'y finit ({@code source.organizeImport.import}…).
     *
     * @param kind le genre du correctif au protocole (peut être null)
     * @return vrai quand le correctif propose un import
     */
    private static boolean isImportKind(String kind) {
        if (kind == null || kind.isEmpty()) {
            return false;
        }
        return kind.endsWith("import")
                || kind.endsWith(".import")
                || kind.startsWith("quickfix.import.")
                || kind.startsWith("source.organizeImport.");
    }

    /**
     * Le genre d'un correctif de DÉPENDANCE : le serveur propose
     * d'AJOUTER L'ARTEFACT MANQUANT ({@code quickfix.dependency} —
     * l'import ne résout dans AUCUN candidat du classpath, c'est la
     * DÉPENDANCE qui manque, pas l'import). La convention forge
     * ({@code quickfix.dependency}) et sa descendance y vivrent —
     * l'action porte le nom qualifié dans ses données, l'HÔTE la
     * joue (écrire la dépendance, télécharger, réindexer).
     *
     * @param kind le genre du correctif au protocole (peut être null)
     * @return vrai quand le correctif propose une dépendance
     */
    private static boolean isDependencyKind(String kind) {
        if (kind == null || kind.isEmpty()) {
            return false;
        }
        return kind.equals("quickfix.dependency")
                || kind.startsWith("quickfix.dependency.");
    }

    /**
     * Les corrections rapides du serveur à une ligne : le cache par
     * ligne (la réponse arrive asynchrone — la première lecture rend
     * vide, l'arrivée rouvre la carte ouverte, la trame suivante y
     * porte les correctifs).
     *
     * @param line la ligne du curseur
     * @return les corrections du serveur, jamais null
     */
    private List<QuickActionCard.Entry> codeActionsAt(int line) {
        if (line != codeActionsLine) {
            codeActionsLine = line;
            codeActionsCache.clear();
            askCodeActions(line);
        }
        return List.copyOf(codeActionsCache);
    }

    /**
     * La demande des corrections part au serveur : la réponse y
     * construit les entrées (chaque correctif porte ses
     * remplacements), la carte ouverte à la ligne se rouvre fraîche.
     *
     * @param line la ligne demandée
     */
    private void askCodeActions(int line) {
        final int asked = line;
        // LA PLAGE DU PREMIER DIAGNOSTIC de la ligne porte la question
        // quand elle vit (le retour du terrain : les correctifs
        // d'import du moteur naissent à la position du nom diagnostiqué
        // — le début de ligne ne le dit jamais) ; sans diagnostic, la
        // ligne du CURSEUR y tient lieu (la carte des actions vit au
        // caret, non au mot d'un diagnostic)
        LspRange range = lineRange(asked);
        List<LspDiagnostic> context = diagnosticsOf(asked);
        if (!context.isEmpty()) {
            range = new LspRange(context.get(0).range().start(),
                    context.get(0).range().end());
        } else {
            TextBuffer text = view.getBuffer();
            int caret = Math.min(view.getCaretOffset(), text.length());
            int caretLine = text.lineOfOffset(caret);
            if (caretLine == asked) {
                int lineStart = text.getLineStart(caretLine);
                range = new LspRange(
                        new LspPosition(asked, 0),
                        new LspPosition(asked,
                                Math.max(0, caret - lineStart)));
            }
        }
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.codeActions(uri, range, context)
                .whenComplete((answer, failure) -> view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        return; // le document a changé : la réponse parle de l'ancien
                    }
                    if (asked != codeActionsLine) {
                        return; // la ligne a bougé : la réponse ne vaut plus
                    }
                    // le serveur mort répond null (la future échoue :
                    // « Stream closed », l'appareil l'a vu en plantage
                    // de l'écran) : aucun correctif n'arrive — la
                    // réponse nulle ne doit pas lever au fil principal
                    if (failure != null || answer == null) {
                        codeActionsCache.clear();
                        return;
                    }
                    codeActionsCache.clear();
                    for (LspCodeAction action : answer) {
                        // L'IMPORT MANQUANT vit DANS L'ÉTAGE des
                        // correctifs (le retour du terrain : « le add
                        // import n'ajoute pas l'import » — la doctrine
                        // de la référence : sa popup d'erreur MÊLE le
                        // message et ses correctifs, l'import s'y
                        // corrige d'un clic). Les correctifs d'import
                        // du serveur (les genres du protocole :
                        // quickfix.import de jdtls, quickfix.import.fqn
                        // des serveurs forge, tout genre qui s'y finit)
                        // entrent dans le CACHE comme les autres : la
                        // CARTE DE DIAGNOSTIC les y lit à son étage
                        // (le contrôleur y prend les entrées au préfixe
                        // du correctif), l'AMPOULE y ouvre sa liste —
                        // le geste qui les pose est LE MÊME que les
                        // correctifs ordinaires (runCodeAction — les
                        // remplacements du protocole). Plus de détour
                        // par la bulle : le détour d'avant tuait la
                        // carte ouverte (la bulle naissait, l'exclusion
                        // mutuelle rangeait la carte, le correctif ne
                        // se lisait nulle part) et l'hôte qui pose ses
                        // propres diagnostics par le fournisseur ne
                        // voyait JAMAIS les correctifs d'import — la
                        // bulle d'import reste une API publique que
                        // l'hôte peut ouvrir lui-même (showImportPopup)
                        if (isImportKind(action.kind())) {
                            codeActionsCache.add(new QuickActionCard.Entry(
                                    view.serverMenus().popupStrings().fixTitle(action.title()),
                                    () -> runCodeAction(action),
                                    QuickActionCard.Glyph.PACKAGE));
                        } else if (isDependencyKind(action.kind())
                                && dependencyFixListener != null) {
                            // LE COLIS MANQUANT (quickfix.dependency) : le
                            // serveur ne SAIT PAS l'ajouter — c'est l'hôte
                            // qui tient le build ; sans écouteur posé le
                            // correctif ne s'affiche même pas (honnête)
                            codeActionsCache.add(new QuickActionCard.Entry(
                                    view.serverMenus().popupStrings().fixTitle(action.title()),
                                    () -> runDependencyFix(action),
                                    QuickActionCard.Glyph.PACKAGE));
                        } else {
                            codeActionsCache.add(new QuickActionCard.Entry(
                                    view.serverMenus().popupStrings().fixTitle(action.title()),
                                    () -> runCodeAction(action)));
                        }
                    }
                    // la carte ouverte à la ligne se rouvre fraîche ;
                    // la carte close y laisse la trame suivante lire —
                    // LA CARTE DE DIAGNOSTIC aussi (l'étage des
                    // correctifs y vit sous les messages)
                    if (view.quickActionCard() != null && view.quickActionCard().isShown()
                            && view.quickActionCard().line() == asked) {
                        view.serverMenus().openQuickActionsAtLine(asked);
                    } else if (view.diagnosticCard() != null
                            && view.diagnosticCard().isShown()
                            && view.diagnosticCard().line() == asked) {
                        view.serverMenus().openDiagnosticsAtLine(asked);
                    } else {
                        view.setServerQuickActionProvider(this::serverQuickActionsAt);
                    }
                }));
    }

    /**
     * Les diagnostics du serveur sur une ligne (le contexte des
     * corrections — les correctifs du protocole s'y nourrissent).
     *
     * @param line la ligne
     * @return les diagnostics de la ligne, jamais null
     */
    private List<LspDiagnostic> diagnosticsOf(int line) {
        List<LspDiagnostic> found = new ArrayList<>();
        for (LspDiagnostic diagnostic : diagnostics) {
            if (diagnostic.range().start().line() == line) {
                found.add(diagnostic);
            }
        }
        return found;
    }

    /**
     * La plage d'une ligne entière (la question des corrections : le
     * protocole y interroge la ligne du curseur).
     *
     * @param line la ligne
     * @return la plage de la ligne
     */
    private LspRange lineRange(int line) {
        TextBuffer buffer = view.getBuffer();
        return new LspRange(
                LspPosition.ofOffset(buffer, buffer.getLineStart(line)),
                LspPosition.ofOffset(buffer, buffer.getLineEnd(line)));
    }

    /**
     * La position LSP du SYMBOLE au curseur : le début du mot porté —
     * le long-clic place le curseur à la FIN du mot sélectionné, et
     * une position hors du jeton ([début, fin)) fait répondre «
     * aucune définition » au serveur (le terrain du goto mort :
     * chaque navigation partait d'un décalage qui ne portait plus le
     * symbole). Sans mot, le curseur se porte tel quel.
     *
     * @return la position du symbole au protocole
     */
    private LspPosition caretPosition() {
        TextBuffer buffer = view.getBuffer();
        return LspPosition.ofOffset(buffer, view.completionEngine().symbolOffsetAtCaret());
    }

    /**
     * L'offset d'une position du protocole, borné au texte.
     *
     * @param buffer   le tampon portant le texte
     * @param position la position du protocole
     * @return l'offset équivalent
     */
    private static int offsetOf(TextBuffer buffer, LspPosition position) {
        return position.toOffset(buffer);
    }

    /**
     * Le curseur a bougé : le surlignage des occurrences se
     * reprogramme (amorti — le doigt qui traîne ne questionne qu'à
     * la pose ; le document qui change le range aussi).
     *
     * @param caret  le curseur après le mouvement
     * @param anchor l'ancre après le mouvement (-1 sans sélection)
     */
    private void onSelectionMoved(int caret, int anchor) {
        // LA BULLE D'IMPORT SE REPROGRAMME (la refonte du clignotement — le terrain :
        // « Pigma a un popups pour import que joide n'utilise pas ») :
        // le caret au repos sur une ligne diagnostiquée propose ses
        // correctifs — l'ampoule PROACTIVE de la référence (CodeAssist ne
        // résout que là, jamais à chaque déplacement)
        view.removeCallbacks(importSync);
        view.postDelayed(importSync, IMPORT_BUBBLE_MS);
        if (!documentHighlightEnabled) {
            return;
        }
        // SANS SERVEUR NON PLUS la teinte vit : le repli textuel du
        // mot entier y s'occupe (xml, gradle, texte simple — un
        // serveur muet sur un mot-clé aussi) — la question partie,
        // la réponse du serveur OU le balayage suivent leur voie
        view.removeCallbacks(highlightSync);
        view.postDelayed(highlightSync, HIGHLIGHT_SYNC_MS);
    }

    /**
     * LES CORRECTIFS SE PRÉ-CHARGENT AU REPOS (la refonte du clignotement) : le caret au repos
     * sur une LIGNE DIAGNOSTIQUÉE — l'ampoule de la référence (CodeAssist :
     * « Resolve actions PROACTIVELY only when the caret is on a
     * diagnostic — the lightbulb case ») ; les correctifs de la ligne se
     * demandent (le cache par ligne y vit — une seule demande par ligne,
     * la réponse y remplit l'étage des correctifs : la carte de
     * diagnostic qui s'ouvre les lit aussitôt, la carte d'actions
     * rapides de l'ampoule y ouvre sa liste — la voie explicite).
     */
    private void askImportBubbleAtRest() {
        if (session == null || !capabilities.codeAction()) {
            return;
        }
        TextBuffer buffer = view.getBuffer();
        int caret = Math.min(view.getCaretOffset(), buffer.length());
        int line = buffer.lineOfOffset(caret);
        // LA LIGNE DOIT PORTER UN DIAGNOSTIC : hors diagnostic, l'ampoule
        // se tait (les intentions hors diagnostic se demandent au menu
        // explicite — jamais la tempête de requêtes à chaque pose)
        if (diagnosticsOf(line).isEmpty()) {
            return;
        }
        // LA DEMANDE PROTÉGÉE PAR LIGNE (le cache y vit — la réponse y
        // remplit l'étage : l'import manquant, le colis, les correctifs
        // ordinaires — la carte qui s'ouvre les lit)
        codeActionsAt(line);
    }

    /**
     * LE SURLIGNAGE EN DEUX TIERS (la recette de la référence) : la
     * réponse RÉSOLUE du serveur d'abord — seule elle distingue les
     * usages du symbole (un « x » local d'une autre fonction reste
     * éteint) — puis, sur son silence, le BALAYAGE TEXTUEL du mot
     * entier (sensible à la casse, frontières d'identifiant) : le
     * mot-clé « import », le segment « android », le fichier sans
     * serveur (xml, gradle, texte) s'illuminent quand même. Sans
     * mot sous le caret (un blanc, une ponctuation), la sélection
     * vivante (sauf le mot exactement choisi) et le hors norme,
     * la teinte se range. La génération périme la réponse qui
     * revient trop tard (le curseur a encore bougé).
     */
    private void pushHighlightToServer() {
        if (!documentHighlightEnabled) {
            return;
        }
        TextBuffer buffer = view.getBuffer();
        int caret = Math.min(view.getCaretOffset(), buffer.length());
        OccurrenceScan.WordRange word = OccurrenceScan.wordAt(buffer, caret);
        if (word == null) {
            // le blanc et la ponctuation ne portent pas de teinte
            view.analysisBridge().setServerHighlights(List.of());
            return;
        }
        // LA SÉLECTION VIVANTE ÉTEINT LA TEINTE — sauf le mot
        // CHOISI EXACTEMENT (la leçon de la référence : la sélection
        // du mot y survit)
        int selectionStart = view.selectionStart();
        int selectionEnd = view.selectionEnd();
        if (selectionStart != selectionEnd
                && (selectionStart != word.start()
                        || selectionEnd != word.end())) {
            view.analysisBridge().setServerHighlights(List.of());
            return;
        }
        final long generation = highlightGeneration.incrementAndGet();
        if (session != null && capabilities.documentHighlight()) {
            // LE TEXTE D'ABORD : le didChange en attente part AVANT la
            // question (le serveur répond sur le texte que l'œil voit — la
            // réponse d'avant l'envoi portait des plages d'un texte périmé)
            flushPendingDocument();
            LspPosition position = caretPosition();
            session.documentHighlight(uri, position).whenComplete((ranges, failure) ->
                    view.post(() -> {
                        if (generation != highlightGeneration.get()) {
                            return;
                        }
                        if (ranges != null && !ranges.isEmpty()
                                && coversWord(buffer, ranges, word)) {
                            // le serveur a RÉSOLU : sa teinte prime
                            view.analysisBridge().setServerHighlights(ranges);
                            return;
                        }
                        // LE SERVEUR MUET (le mot-clé, le segment de
                        // paquet, l'erreur aussi) : le balayage textuel
                        pushTextualOccurrences(generation, buffer, word);
                    }));
            return;
        }
        // SANS SERVEUR (xml, gradle, texte simple) : le balayage
        // textuel porte la teinte à lui seul
        pushTextualOccurrences(generation, buffer, word);
    }

    /**
     * LA RÉPONSE DU SERVEUR PARLE-T-ELLE DU MOT DU CARET ? La
     * réponse qui ne le couvre pas n'est pas la sienne (la question
     * d'avant, le symbole voisin) : elle ne compte pas.
     */
    private static boolean coversWord(TextBuffer buffer,
            List<LspRange> ranges, OccurrenceScan.WordRange word) {
        for (LspRange range : ranges) {
            if (range == null) {
                continue;
            }
            int start = offsetOf(buffer, range.start());
            int end = offsetOf(buffer, range.end());
            if (start <= word.start() && word.end() <= end) {
                return true;
            }
        }
        return false;
    }

    /**
     * LE BALAYAGE TEXTUEL DES OCCURRENCES (le repli de la
     * référence) : l'instantané part au fil de fond (le tampon à
     * trous ne se lit pas d'un autre fil), la réponse revient
     * périmée si le texte ou le curseur a bougé — moins de deux
     * occurrences ne se pointent pas, le hors norme ne balaie pas.
     */
    private void pushTextualOccurrences(long generation, TextBuffer buffer,
            OccurrenceScan.WordRange word) {
        if (buffer.length() > OccurrenceScan.SCAN_CHAR_LIMIT) {
            view.analysisBridge().setServerHighlights(List.of());
            return;
        }
        // l'instantané se prend ICI (le fil UI lit le tampon), le
        // balayage vit au fil de fond
        final String snapshot = buffer.getText(0, buffer.length());
        final int length = snapshot.length();
        ExecutorService worker = occurrenceExecutor;
        if (worker == null) {
            return;
        }
        worker.execute(() -> {
            List<OccurrenceScan.WordRange> found =
                    OccurrenceScan.wholeWord(snapshot, word);
            view.post(() -> {
                if (generation != highlightGeneration.get()
                        || view.getBuffer() != buffer
                        || view.getBuffer().length() != length) {
                    return;
                }
                view.analysisBridge().setServerHighlights(
                        rangesOf(buffer, found));
            });
        });
    }

    /**
     * Les plages du protocole des occurrences textuelles.
     *
     * @param buffer   le tampon portant le texte
     * @param found    les occurrences en offsets
     * @return les plages, jamais null
     */
    private static List<LspRange> rangesOf(TextBuffer buffer,
            List<OccurrenceScan.WordRange> found) {
        List<LspRange> ranges = new ArrayList<>();
        for (OccurrenceScan.WordRange range : found) {
            ranges.add(new LspRange(
                    LspPosition.ofOffset(buffer, range.start()),
                    LspPosition.ofOffset(buffer, range.end())));
        }
        return ranges;
    }

    /**
     * Le report amorti du surlignage (le branchement y range l'ancien,
     * le neuve part quand le serveur sait).
     */
    private void scheduleHighlightSync() {
        view.removeCallbacks(highlightSync);
        view.postDelayed(highlightSync, HIGHLIGHT_SYNC_MS);
    }

    /**
     * Un mot au caret : la popup d'info le dit (les réponses vides y
     * parlent — « aucune définition trouvée », la façon d'Android
     * Studio).
     *
     * @param message le mot à dire
     */
    private void sayAtCaret(String message) {
        TextBuffer buffer = view.getBuffer();
        int caret = view.getCaretOffset();
        int line = buffer.lineOfOffset(Math.min(caret, buffer.length()));
        int column = caret - buffer.getLineStart(line);
        view.serverMenus().showInfoPopup(message, line, column);
    }

    /**
     * Les diagnostics du dernier avis du serveur.
     *
     * @return la liste entière, jamais {@code null} (vide : aucun)
     */
    public List<LspDiagnostic> diagnostics() {
        return diagnostics;
    }

    /**
     * Le compte des diagnostics du dernier avis (le panneau y lit
     * son chiffre).
     *
     * @return le compte
     */
    public int diagnosticCount() {
        return diagnostics.size();
    }

    /**
     * L'écouteur commun des liaisons : les diagnostics du serveur
     * montent au panneau de l'hôte ET à la carte de diagnostic (le
     * compte se rafraîchit sur le fil de l'interface).
     *
     * @return l'écouteur branché à la liaison
     */
    private LspSession.Listener sessionListener() {
        return new LspSession.Listener() {
            @Override
            public java.util.concurrent.CompletableFuture<Boolean> onApplyEdit(
                    String label, java.util.Map<String,
                            List<jo.pigma.lsp.LspTextEdit>> edits) {
                // le fil de lecture du serveur y attend : la pose se fait au
                // fil d'interface, le verdict revient par le futur
                java.util.concurrent.CompletableFuture<Boolean> verdict =
                        new java.util.concurrent.CompletableFuture<>();
                view.post(() -> verdict.complete(applyServerEdit(edits)));
                return verdict;
            }

            @Override
            public void onStopped(boolean byServer) {
                // le canal s'est fermé : le serveur est mort (la
                // lecture finit) — l'état le dit au doigt (le toast
                // de l'app), les envois s'y arrêtent
                documentOpened = false;
                view.post(() -> moveTo(ConnectionStatus.DISCONNECTED,
                        byServer ? "le serveur s'est arrêté" : null));
            }

            @Override
            public void onDiagnostics(String published, List<LspDiagnostic> fresh) {
                diagnostics = List.copyOf(fresh);
                diagnosticsByUri.put(published, diagnostics);
                // §3.3 : les plages du serveur se peignent en âmes
                // ondulées sous leurs lignes
                view.analysisBridge().setServerDiagnostics(diagnostics);
                view.post(() -> {
                    if (diagnosticsListener != null) {
                        diagnosticsListener.onDiagnostics(diagnostics);
                    }
                    view.invalidate();
                });
            }

            @Override
            public void onShowMessage(String message, int severity) {
                // LA FENÊTRE DU SERVEUR PARLE À L'HÔTE (le rapport
                // la voulait muette) : le toast ou la bannière se
                // posent chez l'hôte, la sévérité porte le ton
                view.post(() -> {
                    if (diagnosticsListener != null) {
                        diagnosticsListener.onShowMessage(message, severity);
                    }
                });
            }
        };
    }

    /**
     * Les fournisseurs de la liaison branchée : la popup d'info
     * interroge le survol (la réponse du serveur prime sur l'index
     * local — le fournisseur rend null quand le serveur ne sait pas
     * ou quand la fonction se coupe) ; la complétion du serveur
     * monte à la carte (la vue tire à chaque trame — le fournisseur
     * cache par préfixe, la réponse revient asynchrone sur le fil du
     * lecteur : la neuve évince l'ancienne si le préfixe n'a pas
     * bougé, la trame suivante la porte) ; l'aide aux paramètres du
     * serveur prime sur l'index local (la réponse y arrive
     * pareillement asynchrone) ; les diagnostics de la ligne montent
     * à la carte (le marqueur de la gouttière en vit, le doigt y
     * l'ouvre).
     */
    private void attachProviders() {
        // (l'URI se lit À LA DEMANDE : le passage d'onglet la change — la
        // copie prise au branchement faisait questionner l'ancien document)
        // LE FOURNISSEUR D'USAGES (R-C) : les références sémantiques
        // du serveur remplacent la liste locale à leur arrivée (la
        // présentation ne change JAMAIS : la carte des usages)
        view.serverMenus().setUsageProvider(this::usagesFor);
        // LE FOURNISSEUR DE L'ALLER AU SYMBOLE (l'aller au symbole — workspace/symbol) :
        // la question part asynchrone, les RANGÉES en cache y tiennent
        // l'attente (la carte s'ouvre aux rangées connues, la réponse
        // la rouvre fraîche à son arrivée — la leçon du survol : le
        // fil d'interface n'attend jamais). La capacité s'y lit À LA
        // DEMANDE (le câblage court AVANT l'arrivée de la négociation
        // — les capacités tombent asynchrones)
        view.serverMenus().setGotoProvider(() -> {
            if (!capabilities.workspaceSymbol()) {
                return List.of();
            }
            askWorkspaceSymbols();
            if (gotoRows.isEmpty()) {
                // la réponse vole : la carte s'ouvrira à son
                // arrivée (l'aller a été DEMANDÉ — le premier tap
                // ne reste pas sans effet)
                gotoAsked = true;
            }
            return gotoRows;
        });
        // LE SURVOL ASYNCHRONE (D-P1 du rapport des popups — la
        // coquille au-dessus) : la question part, le fil d'interface
        // N'ATTEND JAMAIS (l'attente vivait SUR le fil, jusqu'à
        // requestTimeoutMs par question) ; la popup vit immédiate
        // (« … »), la réponse la remplace à son arrivée — le retour
        // muet (le serveur ne sait pas, le survol est coupé, la
        // liaison est morte) rend la place à la description de
        // l'index local. LA RÉPONSE PORTE SON BALISAGE (D-P5) : le
        // Markdown des serveurs survit — la popup y rend ses titres,
        // listes, code et liens (le corps qui dépasse s'y défile)
        view.serverMenus().setInfoProvider((line, column, word, answer) -> {
            if (!hoverEnabled || session == null) {
                answer.answer(null, false);
                return;
            }
            flushPendingDocument();
            session.hover(uri, new LspPosition(line, column))
                    .whenComplete((hover, failure) -> {
                        if (failure != null || hover == null || !hover.hasValue()) {
                            answer.answer(null, false);
                        } else {
                            answer.answer(hover.value(), hover.markdown());
                        }
                    });
        });
        // la complétion du serveur À LA LEÇON DE LA RÉFÉRENCE (l'IDE de
        // référence accumule ses candidats et FILTRE CÔTÉ CLIENT à la
        // frappe — la liste ne se vide JAMAIS pendant qu'une requête
        // vole) : le cache du dernier préfixe reçu reste posé, la
        // frappe le FILTRE localement (le préfixe ne fait que croître
        // dans un mot — les candidats du père portent le fils), et la
        // réponse du serveur REMPLACE le cache entier à son arrivée si
        // le préfixe n'a pas bougé. La carte vit pendant l'attente :
        // le filtrage local y donne les candidats vivants, la réponse
        // affine (le serveur voit plus que le préfixe : le contexte).
        // LES CANDIDATS ARRIVENT ENTIERS (D-P2 du rapport) : la nature,
        // le détail, l'obsolescence, la documentation, le remplacement
        // propre et l'ORDRE DU SERVEUR y vivent — la nature du
        // protocole y devient l'icône de la carte, l'ordre y trie (le
        // sortText prime, l'ordre d'arrivée sinon).
        view.completionEngine().setSuggestionProvider((prefix, line, column) -> {
            if (!completionEnabled || session == null) {
                return List.of();
            }
            TextBuffer text = view.getBuffer();
            int startColumn = column - prefix.length();
            // LE PRÉFIXE VIDE ne questionne qu'APRÈS UN DÉCLENCHEUR
            // (membre, paquet d'un import, ANNOTATION — le « @ » y
            // ouvre l'ensemble des annotations, le déclencheur @ du plan de
            // l'atelier) — ailleurs, rien à compléter
            char before = startColumn > 0
                    ? text.charAt(text.getLineStart(line) + startColumn - 1)
                    : ' ';
            boolean afterTrigger = prefix.isEmpty() && (before == '.' || before == '@');
            if (prefix.isEmpty() && !afterTrigger) {
                return List.of();
            }
            // L'ANCRE DU MOT : deux mots au préfixe égal (deux points
            // différents) ne partagent jamais leur cache
            String anchor = line + ":" + startColumn;
            boolean sameWord = anchor.equals(completionAnchor);
            if (!sameWord || !prefix.equals(completionPrefix)) {
                // le préfixe EXTEND le dernier reçu, sur le MÊME mot ? Le
                // cache reste UNE BONNE INDICATION (la leçon de l'index
                // local : un index périmé vaut mieux qu'une carte vide) —
                // le filtrage local ci-dessous l'exploite. Un préfixe qui
                // RACCOURCIT ou saute (retour arrière, autre mot) invalide
                // la clef : une requête neuve part.
                boolean extendsCache = sameWord && completionPrefix != null
                        && prefix.length() > completionPrefix.length()
                        && prefix.startsWith(completionPrefix);
                completionPrefix = prefix;
                completionAnchor = anchor;
                // LA COALESCENCE (l'anti-rebond du popup — la leçon de l'éditeur
                // de référence) : une frappe qui ÉTEND le même mot
                // pendant que SA requête vole ne RE-QUESTIONNE PAS — le
                // client rétrécit, la réponse (l'ensemble complet du
                // mot) le rafraîchira. TOUT AUTRE changement de préfixe
                // RETIRE la requête en vol ($/cancelRequest part au
                // serveur) et en arme une neuve À L'ANTI-REBOND.
                boolean flyingSameWord = completionInFlight != null
                        && anchor.equals(inFlightAnchor);
                if (completionInFlight != null && !flyingSameWord) {
                    LspSession.CompletionRequest flying = completionInFlight;
                    completionInFlight = null;
                    inFlightAnchor = null;
                    flying.cancel();
                }
                if (!extendsCache || !flyingSameWord || !completionCacheComplete) {
                    armCompletionRequest();
                }
            }
            // LE FILTRAGE ET LE RANG CÔTÉ CLIENT (la
            // recette de la référence) : le PALIER de la
            // correspondance d'abord (exacte > préfixe casse >
            // préfixe plié > bosselles du chameau > sous-séquence),
            // l'ordre du serveur ensuite (le sortText prime, l'ordre
            // d'arrivée sinon — le tri STABLE garde l'ordre du serveur
            // DANS chaque palier) ; LA FAUTE BORNÉE en DERNIER RECOURS
            // (elle ne s'ouvre QUE quand aucun candidat ne répond aux
            // paliers d'avant)
            int caret = Math.min(view.getCaretOffset(), text.length());
            List<CompletionCard.Entry> filtered = new ArrayList<>();
            List<jo.pigma.lsp.LspCompletionItem> sorted;
            synchronized (completionCache) {
                sorted = new ArrayList<>(completionCache);
            }
            sorted.sort(LspEditor::completionOrder);
            List<int[]> matched = new ArrayList<>();
            boolean any = false;
            for (int index = 0; index < sorted.size(); index++) {
                int tier = completionTier(sorted.get(index), prefix, text, caret);
                if (tier != CompletionRank.TIER_NONE) {
                    matched.add(new int[] {tier, index});
                    any = true;
                }
            }
            if (!any) {
                // LA FAUTE EN DERNIER RECOURS : « Colunm » y attrape
                // « Column » — jamais tant qu'un palier honnête répond
                matched.clear();
                for (int index = 0; index < sorted.size(); index++) {
                    if (completionTypo(sorted.get(index), prefix, text, caret)) {
                        matched.add(new int[] {
                                CompletionRank.TIER_TYPO,
                                index});
                    }
                }
            }
            // le tri par PALIER : stable — l'ordre du serveur vit
            // au sein de chaque palier (le second nombre départage)
            matched.sort(java.util.Comparator
                    .<int[]>comparingInt(pair -> pair[0])
                    .thenComparingInt(pair -> pair[1]));
            int at = 0;
            for (int[] pair : matched) {
                filtered.add(entryOf(sorted.get(pair[1])));
                at++;
                if (at >= MAX_COMPLETION_ROWS) {
                    break;
                }
            }
            return filtered;
        });
        view.completionEngine().setCompletionAcceptHandler(this::acceptCompletion);
        view.completionEngine().setCodeNavigator(new EditorView.CodeNavigator() {
            @Override
            public boolean available(EditorView.CodeTarget target) {
                if (session == null) {
                    return false;
                }
                switch (target) {
                    case DECLARATION:
                        return capabilities.declaration()
                                || capabilities.definition();
                    case IMPLEMENTATION:
                        return capabilities.implementation();
                    case TYPE_DEFINITION:
                        return capabilities.typeDefinition();
                    case SUPER:
                        return capabilities.superDefinition();
                    default:
                        return capabilities.definition();
                }
            }

            @Override
            public void navigate(EditorView.CodeTarget target) {
                switch (target) {
                    case DEFINITION_PREVIEW:
                        requestDefinitionPreview();
                        break;
                    case DECLARATION:
                        requestDeclaration();
                        break;
                    case IMPLEMENTATION:
                        requestImplementation();
                        break;
                    case TYPE_DEFINITION:
                        requestTypeDefinition();
                        break;
                    case SUPER:
                        requestSuper();
                        break;
                    default:
                        requestDefinition();
                        break;
                }
            }
        });
        // LE RÉSOLVEUR DE DOCUMENTATION (la suite de D-P2) : le
        // candidat CHOISI se documente à la demande — le
        // completionItem/resolve du protocole y répond (la capacité se
        // vérifie : un serveur muet ne reçoit pas la question), le fil
        // d'interface n'attend jamais, la réponse rend sur le fil de la
        // vue. La réponse RENTRE AU CACHE (le candidat résolu y remplace
        // le sien : les trames suivantes portent la documentation — la
        // résolution ne se paie qu'UNE fois par candidat, jamais à
        // chaque re-filtre de la frappe)
        view.completionEngine().setCompletionDocResolver((entry, answer) -> {
            if (!completionEnabled || session == null
                    || !capabilities.completionResolve()) {
                answer.answer(null, false);
                return;
            }
            // LA LIAISON HOMONYME (le miroir du choix) : l'ORIGINE de la
            // rangée départage les porteurs du MÊME nom — la documentation
            // de L'AUTRE paquet ne se lit pas sur la rangée tapée (le
            // terrain : les DEUX `Modifier`, chacun avec son paquet).
            final jo.pigma.lsp.LspCompletionItem found;
            synchronized (completionCache) {
                found = bindByNameAndOrigin(completionCache, entry.name(), entry.origin());
            }
            final int slot;
            synchronized (completionCache) {
                slot = completionCache.indexOf(found);
            }
            if (found == null || slot < 0) {
                answer.answer(null, false);
                return;
            }
            session.resolveCompletionItem(found)
                    .whenComplete((resolved, failure) -> {
                        if (resolved != null && slot < completionCache.size()
                                && completionCache.get(slot) == found) {
                            completionCache.set(slot, resolved);
                        }
                        answer.answer(resolved == null
                                ? null : resolved.documentation(),
                                resolved != null
                                        && resolved.markdownDoc());
                    });
        });
        // l'aide aux paramètres du serveur prime : le cache par
        // curseur, la génération déclasse une réponse du texte
        // d'avant (un changement de document ou de curseur). LES
        // SURCHARGES ENTIÈRES y vivent (D-P6 du rapport) : chaque
        // signature avec ses paramètres documentés, l'active y naît
        // — les autres se parcourent au sélecteur de la carte
        view.completionEngine().setSignatureProvider(caret -> {
            if (!signatureEnabled || session == null
                    || !capabilities.signatureHelp()) {
                return null;
            }
            if (caret != signatureCaret) {
                // LA CARTE CLOSE ATTEND SA RÉPONSE FRAÎCHE (le
                // terrain : « le popup signature ne se déclenche pas
                // tout le temps où se trouve le caret ») : la carte
                // morte ne naît pas d'une réponse d'un AUTRE appel —
                // la réponse fraîche la fera naître à SA position ;
                // la carte VIVANTE garde la sienne pendant le vol
                // (l'anti-clignement de la référence : son panneau
                // d'avant demeure pendant la résolution)
                boolean flying = view.completionEngine().signatureCard() != null
                        && view.completionEngine().signatureCard().isShown();
                signatureCaret = caret;
                final long generation = signatureGeneration.incrementAndGet();
                if (!flying) {
                    // LA NAISSANCE ATTEND LA RÉPONSE NEUVE — le null
                    // se pose AVANT l'envoi (le terrain : « le popup
                    // signature ne s'affiche plus » — une réponse EN
                    // LIGNE, le serveur in-process répond avant le
                    // retour de l'appel, pouvait se faire écraser par
                    // le null d'après : la course tuait la signature
                    // au hasard de l'ordonnanceur)
                    signatureAnswer = null;
                }
                TextBuffer buffer = view.getBuffer();
                int line = buffer.lineOfOffset(caret);
                flushPendingDocument();
                session.signatureHelp(uri,
                                new LspPosition(line, caret - buffer.getLineStart(line)))
                        .whenComplete((help, failure) -> {
                            if (generation != signatureGeneration.get()) {
                                return;
                            }
                            // LA RÉPONSE QUI NE DIT RIEN RANGE LA CARTE
                            // (le terrain : « j'ai appuyé au niveau des
                            // imports cela affiche encore le même truc
                            // pour Text, j'ai même mis le caret à
                            // d'autres endroits, toujours la même chose ») :
                            // la signature d'avant ne survit PAS à une
                            // réponse vide — l'anti-clignement ne vit que
                            // le temps du vol
                            CompletionEngine.SignatureHelp fresh =
                                    help == null ? null : helpOf(help);
                            if (fresh != null && fresh.signatures().isEmpty()) {
                                fresh = null;
                            }
                            signatureAnswer = fresh;
                            view.post(view::invalidate);
                        });
            }
            return signatureAnswer;
        });
        // les diagnostics de la ligne : la sévérité du protocole y
        // garde son rang (erreur, avertissement, information)
        view.setDiagnosticProvider(new EditorView.DiagnosticProvider() {
            @Override
            public List<DiagnosticCard.Entry> diagnosticsAt(int line) {
                return diagnosticsOfLine(line);
            }

            @Override
            public boolean diagnosticCovers(int line, int column) {
                if (!diagnosticsEnabled || !isConnected()) {
                    return false;
                }
                // la PLAGE EXACTE du serveur (le tap précis : le doigt
                // sur le souligné, pas sur la ligne — la leçon de la
                // référence)
                for (LspDiagnostic diagnostic : diagnostics) {
                    if (diagnostic.range().start().line() == line
                            && column >= diagnostic.range().start().character() - 1
                            && column <= diagnostic.range().end().character() + 1) {
                        return true;
                    }
                }
                return false;
            }
        });
    }

    /**
     * Les diagnostics du serveur à une ligne (la carte de diagnostic
     * les lit au toucher du marqueur ou du souligné rouge) — chaque
     * entrée porte son message ET les correctifs du serveur qui s'y
     * rattachent (la leçon de la référence : sa popup d'erreur mêle
     * le message et ses correctifs — l'import manquant s'y corrige
     * d'un clic, l'ampoule n'est qu'un autre chemin vers la même
     * liste). La réponse des correctifs arrive asynchrone : la
     * carte ouverte à la ligne se rouvre fraîche à l'arrivée.
     *
     * @param line l'indice de la ligne
     * @return les diagnostics du serveur sur la ligne, jamais null
     */
    private List<DiagnosticCard.Entry> diagnosticsOfLine(int line) {
        if (!diagnosticsEnabled || !isConnected()) {
            return List.of();
        }
        List<DiagnosticCard.Entry> found = new ArrayList<>();
        for (LspDiagnostic diagnostic : diagnostics) {
            if (diagnostic.range().start().line() == line) {
                found.add(new DiagnosticCard.Entry(
                        diagnostic.severity() == 1 ? DiagnosticCard.SEVERITY_ERROR
                                : diagnostic.severity() == 2 ? DiagnosticCard.SEVERITY_WARNING
                                : DiagnosticCard.SEVERITY_INFO,
                        diagnostic.message(),
                        diagnosticFixesOf(line, diagnostic.message())));
            }
        }
        return found;
    }

    /**
     * Les correctifs du serveur pour un diagnostic (la réponse arrive
     * asynchrone — la première lecture rend vide, l'arrivée rouvre la
     * carte ouverte, la trame suivante y porte les correctifs).
     *
     * @param line    la ligne du diagnostic
     * @param message le message du diagnostic (la clef du cache)
     * @return les correctifs du serveur, jamais null
     */
    private List<DiagnosticCard.Fix> diagnosticFixesOf(int line,
            String message) {
        String cacheKey = line + ":" + message;
        List<DiagnosticCard.Fix> cached = diagnosticFixCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        askDiagnosticFixes(line, message, cacheKey);
        return List.of();
    }

    /**
     * La demande des correctifs d'un diagnostic part au serveur : la
     * réponse y remplit le cache et ROUVRE la carte de diagnostic si
     * elle vit encore sur cette ligne (l'utilisateur lit le message,
     * les correctifs arrivent dessous — la popup de la référence
     * s'habille pareillement en deux temps).
     *
     * <p>LA PLAGE DU DIAGNOSTIC porte la question (le retour du
     * terrain : « dans le Quick fix du popupview diagnostic il
     * devrait y avoir un fix pour add import ») : la demande au
     * DÉBUT DE LIGNE ne disait jamais au moteur le MOT diagnostiqué
     * — ses candidats d'import vivent à la position du nom non
     * résolu, pas à la colonne zéro. LA SUGGESTION D'IMPORT vit
     * DANS L'ÉTAGE des correctifs (la facture de la référence : sa
     * popup d'erreur mêle le message ET ses correctifs — l'import
     * manquant s'y corrige d'un clic).</p>
     *
     * @param line     la ligne du diagnostic
     * @param message  le message du diagnostic (sa plage s'y cherche)
     * @param cacheKey la clef du cache (ligne et message)
     */
    private void askDiagnosticFixes(int line, String message, String cacheKey) {
        diagnosticFixCache.put(cacheKey, List.of());
        // LA PLAGE DU DIAGNOSTIC : le début du MOT diagnostiqué porte
        // la question (le moteur y lit le nom non résolu — ses plans
        // d'import y naissent) ; sans plage trouvée, la ligne entière
        // y tient lieu
        LspRange range = lineRange(line);
        for (LspDiagnostic diagnostic : diagnostics) {
            if (diagnostic.range().start().line() == line
                    && message.equals(diagnostic.message())) {
                range = new LspRange(diagnostic.range().start(),
                        diagnostic.range().end());
                break;
            }
        }
        final long change = documentChangeGeneration.get();
        flushPendingDocument();
        session.codeActions(uri, range, diagnosticsOf(line))
                .whenComplete((answer, failure) -> view.post(() -> {
                    if (change != documentChangeGeneration.get()) {
                        // le document a changé pendant le vol : les
                        // correctifs parleraient de l'ancien texte, la
                        // carte ne se rouvre pas
                        return;
                    }
                    if (failure != null || answer == null) {
                        return;
                    }
                    List<DiagnosticCard.Fix> fixes = new ArrayList<>();
                    for (LspCodeAction action : answer) {
                        if (isDependencyKind(action.kind())
                                && dependencyFixListener != null) {
                            // LE COLIS MANQUANT dans LA CARTE DE DIAGNOSTIC
                            // aussi : l'hôte qui tient le build y ajoute
                            // l'artefact (le serveur ne le peut pas) ; sans
                            // écouteur le correctif ne s'affiche pas
                            fixes.add(new DiagnosticCard.Fix(
                                    view.serverMenus().popupStrings().fixTitle(action.title()),
                                    () -> runDependencyFix(action),
                                    QuickActionCard.Glyph.PACKAGE));
                        } else {
                            // L'IMPORT MANQUANT vit DANS L'ÉTAGE (le retour
                            // du terrain : « il devrait y avoir un fix pour
                            // add import ») : le correctif d'import se lit
                            // ET se joue dans la carte — la facture de la
                            // référence
                            fixes.add(new DiagnosticCard.Fix(
                                    view.serverMenus().popupStrings().fixTitle(
                                            action.title()),
                                    () -> runCodeAction(action)));
                        }
                    }
                    diagnosticFixCache.put(cacheKey, List.copyOf(fixes));
                    // la carte de diagnostic VIVANTE sur cette ligne se
                    // rouvre fraîche : les correctifs y paraissent
                    if (view.diagnosticCard() != null
                            && view.diagnosticCard().isShown()
                            && view.diagnosticCard().line() == line) {
                        view.serverMenus().openDiagnosticsAtLine(line);
                    }
                }));
    }

    /**
     * Le document part au serveur — la liaison n'envoie que la plage
     * qui a bougé (l'ombre de la dernière synchronisation tient le
     * reste) ; chaque édition le reprogramme : les frappes rapides
     * n'envoient qu'un envoi, le dernier. Le document a changé côté
     * serveur : les complétions reçues décrivent l'ancien texte — le
     * cache se range, la trame suivante redemande ; la signature en
     * vol se périme pareillement (la génération avance).
     */
    /**
     * Change l'état de la connexion : l'écouteur y est appelé sur
     * le fil qui change l'état (la notification ne re-rentre pas
     * dans la façade — l'écouteur d'hôte y fait ce qu'il veut).
     *
     * @param fresh  le nouvel état, jamais {@code null}
     * @param reason la cause lue par l'hôte, {@code null} permise
     */
    /**
     * L'URI de l'espace de travail d'un document : le DOSSIER qui
     * le porte (l'URI du document amputée de son dernier segment —
     * une URI de dossier propre, sans fragment « .. » que les
     * serveurs réels normalisent mal ; la référence y pose
     * l'URI du projet tout droit).
     *
     * @param documentUri l'URI du document
     * @return l'URI du dossier, jamais {@code null}
     */
    private static String rootUriOf(String documentUri) {
        int cut = documentUri.lastIndexOf('/');
        return cut > 0 ? documentUri.substring(0, cut) : documentUri;
    }

    private void moveTo(ConnectionStatus fresh, String reason) {
        ConnectionStatus former = connectionStatus;
        connectionStatus = fresh;
        if (former != fresh && connectionListener != null) {
            connectionListener.onStatusChanged(fresh, reason);
        }
    }

    /**
     * LA SAUVEGARDE SE DIT AU SERVEUR (didSave du protocole — le
     * rapport §3.2) : l'hôte appelle quand son document se sauvegarde
     * (le geste d'enregistrement de l'app) ; la notification porte
     * le texte exact, les serveurs qui rejouent l'analyse à la
     * sauvegarde y tiennent le document. Hors connexion, l'appel ne
     * fait rien (la sauvegarde locale n'en dépend pas).
     */
    public void saveDocument() {
        if (session != null && uri != null && documentOpened
                && connectionStatus == ConnectionStatus.CONNECTED) {
            if (workspace != null && languageId != null) {
                workspace.didSave(languageId, uri,
                        view.getBuffer().toString());
            } else {
                session.didSave(uri, view.getBuffer().toString());
            }
        }
    }

    private void pushDocumentToServer() {
        documentDirty = false;
        if (sendDocument()) {
            resetProviders();
            // les DÉCLENCHEURS ANNONCÉS survivent à la frappe : la
            // remise à zéro ci-dessus les a détachés avec la requête
            // en vol, le serveur VIVANT les repose (un didChange par
            // frappe amortie ne les retire jamais — sinon la carte
            // XML perdrait < / : = au premier envoi, le contre-sens
            // exact de l'intention)
            poserTriggersAnnonces();
            // le surlignage se range à la frappe (le tampon), la demande
            // amortie en repose des fraîches : le didChange part avant
            // elle (pushHighlightToServer le vide d'abord)
            // la pompe du document suit la synchronisation : les
            // symboles, les indices, les plis, les jetons sémantiques
            // décrivent le document d'APRÈS
            refreshDocumentViews();
            view.post(view::invalidate);
        } else if (pendingDocumentSyncWanted()) {
            // LA SALVE PERDUE (la course du premier geste : le didChange
            // amorti partait pendant que la poignée de main COURAIT
            // encore — documentOpened faux, l'édition ne partait jamais,
            // l'avis du serveur ne revenait pas : le scénario du registre
            // partagé échouait un passage sur deux) : l'envoi raté se
            // REPROGRAMME — le document demeure sale jusqu'à ce que la
            // liaison ouvre (la salve repart à la connexion)
            scheduleDocumentSync();
        }
    }

    /**
     * Une salve de synchronisation reste-t-elle à envoyer ? La voie
     * directe attend sa liaison, la voie du registre son langage :
     * sans elles, rien ne se reprogramme (l'éditeur débranché n'y
     * pompe plus).
     *
     * @return vrai quand l'envoi raté mérite un réessai
     */
    private boolean pendingDocumentSyncWanted() {
        return session != null && (workspace == null || languageId != null);
    }

    /**
     * Le texte vivant part au serveur (la voie du registre : le
     * document synchronisé au SHARED, le langage y route ; la voie
     * directe garde la sienne).
     *
     * @return vrai quand le texte est parti
     */
    private boolean sendDocument() {
        if (session != null && uri != null && documentOpened
                && connectionStatus == ConnectionStatus.CONNECTED) {
            if (workspace != null && languageId != null) {
                workspace.didChange(languageId, uri,
                        view.getBuffer().toString());
            } else {
                session.didChange(uri, view.getBuffer().toString());
            }
            return true;
        }
        return false;
    }

    /**
     * LE TEXTE D'ABORD (le défaut du terrain : la complétion, le
     * survol, la définition… partaient AVANT le didChange amorti de
     * 300 ms — le serveur répondait sur le texte d'avant la dernière
     * frappe, ses positions hors de la ligne) : l'édition en attente
     * part AVANT toute question (sur le même canal, le serveur la lit
     * d'abord). La complétion et l'aide de signature gardent leurs
     * caches (la réponse remplace le cache — il ne se vide pas à la
     * frappe), les corrections et les rangées de l'aller au symbole
     * d'avant se rangent.
     */
    private void flushPendingDocument() {
        if (!documentDirty) {
            return;
        }
        view.removeCallbacks(documentSync);
        documentDirty = false;
        if (sendDocument()) {
            codeActionsLine = -1;
            codeActionsCache.clear();
            gotoRows = List.of();
            gotoAsked = false;
            refreshDocumentViews();
        } else if (pendingDocumentSyncWanted()) {
            // LA SALVE PERDUE (le dessin de pushDocumentToServer : le
            // flush d'une requête peut lui aussi tomber sur la liaison
            // pas encore ouverte) : l'envoi raté se REPROGRAMME
            scheduleDocumentSync();
        }
    }

    /** Une édition arrive : l'envoi du document se reprogramme (l'hôte n'a rien à faire). */
    private void scheduleDocumentSync() {
        if (session == null) {
            return;
        }
        documentDirty = true;
        view.removeCallbacks(documentSync);
        view.postDelayed(documentSync, DOCUMENT_SYNC_MS);
    }

    /**
     * LA REQUÊTE DE COMPLÉTION S'ARME À L'ANTI-REBOND (l'anti-rebond du popup) :
     * la requête auto part APRÈS la frappe (110 ms), pas PENDANT —
     * une rafale ne fait qu'UNE requête. Au départ : la requête en vol
     * d'avant se RETIRE ($/cancelRequest part au serveur — lsp4j
     * l'envoie à l'annulation du futur), la position du curseur se
     * relit AU MOMENT DU PART (la frappe a pu croître pendant
     * l'anti-rebond — le texte est DÉJÀ synchronisé, la réponse vaut
     * le mot ENTIER). L'ARRIVÉE DE LA RÉPONSE EST UN ÉVÉNEMENT
     * (la migration événementielle — P0-4 : la complétion ne vit plus dans la trame
     * de dessin) : les candidats neufs remplissent la carte SANS
     * attendre une trame.
     */
    private void armCompletionRequest() {
        if (completionTimer != null) {
            view.removeCallbacks(completionTimer);
        }
        completionTimer = () -> {
            completionTimer = null;
            LspSession alive = session;
            if (alive == null || !completionEnabled) {
                return;
            }
            // la requête en vol d'avant se retire : UNE requête en
            // vol, jamais deux (une rafale n'empile rien)
            LspSession.CompletionRequest flying = completionInFlight;
            if (flying != null) {
                completionInFlight = null;
                inFlightAnchor = null;
                flying.cancel();
            }
            flushPendingDocument();
            TextBuffer text = view.getBuffer();
            int caret = Math.min(view.getCaretOffset(), text.length());
            int line = text.lineOfOffset(caret);
            int column = caret - text.getLineStart(line);
            final String askedAnchor = completionAnchor;
            LspSession.CompletionRequest request =
                    alive.completionCancellable(uri, new LspPosition(line, column));
            completionInFlight = request;
            inFlightAnchor = askedAnchor;
            // LA COUPE SE DIT AVANT LE REMPLISSAGE : une
            // liste raccourcie se re-questionne à la frappe qui étend
            // le mot, une liste complète se rétrécit au client seul —
            // l'écouteur du drapeau court le PREMIER (la réponse du
            // protocole y déroule ses dérivés dans l'ordre)
            request.incomplete().whenComplete((shortened, error) ->
                    completionCacheComplete = Boolean.TRUE.equals(shortened));
            request.items().whenComplete((candidates, failure) -> {
                if (completionInFlight == request) {
                    completionInFlight = null;
                    inFlightAnchor = null;
                }
                if (candidates != null && askedAnchor != null
                        && askedAnchor.equals(completionAnchor)) {
                    completionCache.clear();
                    completionCache.addAll(candidates);
                    view.post(() -> view.completionEngine().refreshSuggestions());
                } else if (failure == null) {
                    view.post(view::invalidate);
                }
            });
        };
        view.postDelayed(completionTimer, COMPLETION_DEBOUNCE_MS);
    }

    /** Les caches et les avis en vol se rangent (le document a changé, la réponse d'avant ne vaut plus). */
    private void resetProviders() {
        completionPrefix = null;
        completionAnchor = null;
        // les déclencheurs du serveur se détachent avec lui : la vue
        // reprend son repli natif (.@) — une carte sans serveur ne
        // meurt pas pour autant
        view.completionEngine().setSuggestionTriggers(null);
        // L'ANTI-REBOND DU POPUP : le minuteur se retire, la
        // requête en vol se retire ($/cancelRequest part au serveur)
        if (completionTimer != null) {
            view.removeCallbacks(completionTimer);
            completionTimer = null;
        }
        LspSession.CompletionRequest flying = completionInFlight;
        if (flying != null) {
            completionInFlight = null;
            inFlightAnchor = null;
            flying.cancel();
        }
        completionCache.clear();
        // LA SIGNATURE SURVIT AU didChange (le terrain du terrain :
        // « le popup signature devrait suivre les paramètres pendant
        // la frappe ») : la réponse en vol N'EST PLUS JETÉE — la
        // génération ne monte qu'au départ d'une NOUVELLE question (la
        // dernière question gagne) ; le curseur remis à -1 force la
        // RE-question à la trame suivante (le texte a changé, la
        // réponse posée décrit le texte d'avant), la réponse d'avant
        // tient la carte pendant le vol (l'anti-clignement)
        signatureCaret = -1;
        // les corrections de la ligne d'avant ne valent plus (les
        // plages du protocole vivent dans le document d'avant)
        codeActionsLine = -1;
        codeActionsCache.clear();
        // les rangées de l'aller au symbole d'avant ne valent plus
        // (la réponse fraîche les reposera)
        gotoRows = List.of();
        gotoAsked = false;
        // les symboles d'avant ne valent plus non plus (la pompe du
        // document reposera les frais)
        documentViewsGeneration.incrementAndGet();
        symbols = List.of();
    }

    /**
     * La pompe du document : les quatre fonctions du document — les
     * symboles (la table des matières), les indices (l'étiquette au
     * bout des lignes), les plis (les régions repliables), les jetons
     * sémantiques (la coloration du serveur) — se redemandent à
     * chaque synchronisation (elles décrivent le document, pas le
     * curseur) ; la génération avance, les réponses d'avant se
     * périment à l'arrivée.
     */
    private void refreshDocumentViews() {
        if (session == null || uri == null) {
            return;
        }
        final long generation = documentViewsGeneration.incrementAndGet();
        if (capabilities.documentSymbol()) {
            session.documentSymbol(uri).whenComplete((answer, failure) ->
                    view.post(() -> {
                        if (generation == documentViewsGeneration.get()) {
                            symbols = answer == null ? List.of() : answer;
                            view.post(view::invalidate);
                        }
                    }));
        }
        if (capabilities.inlayHint()) {
            session.inlayHints(uri, wholeDocumentRange()).whenComplete((answer, failure) ->
                    view.post(() -> {
                        if (generation == documentViewsGeneration.get()) {
                            view.analysisBridge().setInlayHints(answer);
                        }
                    }));
        }
        if (capabilities.foldingRange()) {
            session.foldingRanges(uri).whenComplete((answer, failure) ->
                    view.post(() -> {
                        if (generation == documentViewsGeneration.get()) {
                            view.analysisBridge().setServerFoldRegions(answer);
                        }
                    }));
        }
        if (capabilities.semanticTokens()) {
            session.semanticTokens(uri).whenComplete((answer, failure) ->
                    view.post(() -> {
                        if (generation == documentViewsGeneration.get()) {
                            view.analysisBridge().setServerSemantics(answer);
                        }
                    }));
        }
    }

    /**
     * La plage du document entier (la question des indices — le
     * protocole y interroge une plage, la façade y pose tout).
     *
     * @return la plage du document entier
     */
    private LspRange wholeDocumentRange() {
        TextBuffer buffer = view.getBuffer();
        return new LspRange(
                LspPosition.ofOffset(buffer, 0),
                LspPosition.ofOffset(buffer, buffer.length()));
    }

    /**
     * La carte des symboles du document : l'ampoule y ouvre la table
     * des matières — chaque rangée porte le nom et sa ligne, le
     * choix y fait sauter le curseur à la sélection du symbole (la
     * façon du panneau de structure de l'atelier).
     */
    private void showSymbolsCard() {
        if (symbols.isEmpty()) {
            sayAtCaret("aucun symbole (le serveur n'a rien dit)");
            return;
        }
        // LA TABLE DES MATIÈRES DÉDIÉE (la structure du fichier — le détournement d'avant,
        // R-D : la structure vivait DANS la carte d'actions rapides,
        // « nom · ligne N » sans icône ni filtre, mêlée aux actions) :
        // chaque symbole y vit en rangée — l'icône de SA nature (les
        // glyphes partagés de la complétion), le symbole COURANT au
        // gras, le FILTRE à la frappe (la carte reçoit le clavier,
        // le tampon ne bouge pas)
        List<StructureCard.Symbol> rows = new ArrayList<>();
        TextBuffer buffer = view.getBuffer();
        for (LspDocumentSymbol symbol : symbols) {
            if (symbol == null || symbol.name() == null) {
                continue;
            }
            int line = buffer.lineOfOffset(Math.min(Math.max(0,
                    offsetOf(buffer, symbol.selectionRange().start())),
                    buffer.length()));
            rows.add(new StructureCard.Symbol(symbol.name(),
                    kindOf(symbol.kind()), line,
                    () -> view.caretTo(offsetOf(view.getBuffer(),
                            symbol.selectionRange().start()))));
        }
        view.serverMenus().showStructurePopup(rows);
    }
}
