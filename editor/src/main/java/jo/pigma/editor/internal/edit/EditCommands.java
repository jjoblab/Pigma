package jo.pigma.editor.internal.edit;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextTransaction;
import jo.pigma.core.UndoStack;
import jo.pigma.editor.popups.LocalHistory;
import jo.pigma.editor.popups.SurroundCard;
import jo.pigma.syntax.LanguageSyntax;

/**
 * LES COMMANDES D'ÉDITION : le commentaire de ligne (posé ou retiré
 * sur l'étendue), l'entourage (la sélection et les lignes), les
 * insertions (le candidat de complétion sur sa plage, le texte au
 * curseur, l'extrait et son champ), le presse-papiers (copier,
 * coller, tout copier), l'édition appliquée (l'unité d'annulation,
 * l'historique local, le curseur), la suppression autour du curseur
 * et le décalage de l'ancre après une zone remplacée.
 *
 * <p>Le contrôleur ne détient AUCUN état : chaque commande lit la
 * vue au moment demandé et lui rend ses gestes (l'édition, la
 * sélection, le curseur) par son hôte.</p>
 */
public final class EditCommands {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Des commandes neuves.
     *
     * @param host la vue hôte
     */
    public EditCommands(Host host) {
        this.host = host;
    }

    /**
     * Commente ou décommente les lignes de la sélection (la ligne du
     * curseur sans sélection) : les lignes déjà commentées perdent
     * leur préfixe, les autres le gagnent à leur indentation — une
     * seule unité d'annulation, un seul geste pour l'historique.
     */
    public void toggleLineComment() {
        String prefix = lineCommentPrefix();
        if (prefix.isEmpty()) {
            return;
        }
        int from = host.buffer().lineOfOffset(Math.min(host.selectionStart(), host.buffer().length()));
        int to = host.buffer().lineOfOffset(Math.max(host.selectionEnd(), host.caret()));
        int lineCount = host.buffer().getLineCount();
        if (lineCount == 0) {
            return;
        }
        to = Math.min(to, lineCount - 1);
        host.setPendingEditLabel("commentaire");
        // LA PORTE D'ÉDITION GROUPÉE : commenter des lignes n'y rebâtit
        // la géométrie qu'UNE fois (le dessin du tout remplacer)
        host.beginBatchedEdit();
        try (TextTransaction transaction = host.undoStack().newTransaction()) {
            for (int line = from; line <= to; line++) {
                int lineStart = host.buffer().getLineStart(line);
                int lineEnd = host.buffer().getLineEnd(line);
                String content = host.buffer().getText(lineStart, lineEnd).toString();
                int first = 0;
                while (first < content.length()
                        && content.charAt(first) == ' ') {
                    first++;
                }
                if (content.startsWith(prefix, first)) {
                    int cutEnd = first + prefix.length();
                    if (cutEnd < content.length() && content.charAt(cutEnd) == ' ') {
                        cutEnd++;
                    }
                    if (cutEnd <= content.length()) {
                        transaction.replace(lineStart + first,
                                lineStart + cutEnd, "");
                    }
                } else {
                    if (first < content.length()) {
                        transaction.replace(lineStart + first, lineStart + first,
                                prefix + " ");
                    } else {
                        transaction.replace(lineStart, lineStart, prefix);
                    }
                }
            }
        } finally {
            host.endBatchedEdit();
        }
        host.invalidate();
    }

    /**
     * Le préfixe de commentaire de fin de ligne du langage courant —
     * vide quand le langage n'en porte pas (XML, JSON : l'action de
     * commentaire s'y cache).
     */
    public String lineCommentPrefix() {
        String name = host.language() == null ? "" : host.language().name();
        switch (name) {
            case "Java":
            case "Kotlin":
                return "//";
            case "Lua":
            case "SQL":
                return "--";
            default:
                return "";
        }
    }

    /**
     * Copie la sélection au presse-papiers du système (tronquée au
     * plafond de transaction — la copie monstre ne tue pas l'appel).
     * La barre s'y rafraîchit : la pastille Coller en naît.
     */
    public void copySelection() {
        if (!host.hasSelection()) {
            return;
        }
        CharSequence selected = host.selectedText();
        host.placeClipboard("sélection Pigma", selected);
        host.forgetClipboardProbeFrame();
        host.invalidate();
    }

    /**
     * Colle le texte du presse-papiers sur la sélection (une unité
     * d'annulation) ; sans sélection, le texte se pose au curseur.
     */
    public void pasteFromClipboard() {
        CharSequence clip = host.clipboardText();
        if (clip == null || clip.length() == 0) {
            return;
        }
        int start = host.hasSelection() ? host.selectionStart() : Math.min(host.caret(), host.buffer().length());
        int end = host.hasSelection() ? host.selectionEnd() : start;
        host.setPendingEditLabel("collage");
        applyEdit(start, end, clip.toString());
    }

    /**
     * Copie TOUT le document au presse-papiers du système — « tout
     * copier », tronqué au plafond de transaction. La barre s'y
     * rafraîchit : la pastille Coller en naît.
     */
    public void copyAllText() {
        host.placeClipboard("document Pigma", host.buffer().toString());
        host.forgetClipboardProbeFrame();
        host.invalidate();
    }

    /**
     * Insère un candidat de complétion : le préfixe tapé se remplace
     * par le candidat entier — une seule unité d'annulation (la carte
     * et le clavier délégué y passent, l'hôte aussi).
     *
     * @param candidate le candidat à insérer, jamais vide
     */
    public void insertCompletion(String candidate) {
        insertCompletion(candidate, -1, -1);
    }

    /**
     * Insère un candidat de complétion sur SA PLAGE : le
     * REMPLACEMENT du serveur PRIME (sa plage s'y pose — la plage du
     * protocole dit ce que le candidat remplace, le préfixe tapé
     * d'avant ne restait qu'une approximation) ; sans remplacement,
     * le préfixe tapé se remplace comme toujours — une seule unité
     * d'annulation.
     *
     * @param candidate le texte à insérer, jamais vide
     * @param start     le début de la plage remplacée, négatif : le mot tapé
     * @param end       la fin de la plage remplacée, négatif : le curseur
     */
    public void insertCompletion(String candidate, int start, int end) {
        if (candidate == null || candidate.isEmpty()) {
            return;
        }
        int from = start >= 0 && start <= host.buffer().length() ? start
                : host.suggestionWordStart();
        if (from < 0) {
            return;
        }
        int to = end >= from && end <= host.buffer().length() ? end
                : Math.min(host.caret(), host.buffer().length());
        // (la plage VIDE s'insère aussi : après un « . », aucun préfixe
        // n'est tapé — le candidat se pose au curseur)
        if (to >= from) {
            host.setPendingEditLabel("complétion");
            applyEdit(from, to, candidate);
        }
    }

    /**
     * Pose un texte au curseur (une unité d'annulation) : l'hôte y met
     * ce qu'il veut — une intention de son ampoule, un gabarit… ; la
     * sélection vivante se remplace.
     *
     * @param text le texte posé, null ou vide : rien
     */
    public void insertAtCaret(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        host.setPendingEditLabel("insertion");
        int start = host.hasSelection() ? host.selectionStart()
                : Math.min(host.caret(), host.buffer().length());
        int end = host.hasSelection() ? host.selectionEnd() : start;
        applyEdit(start, end, text);
    }

    /**
     * INSCRIT UN EXTRAIT au caret : le corps s'y pose (la sélection
     * d'avant se remplace), le CHAMP se pose SÉLECTIONNÉ (la frappe
     * le remplace — le trou se remplit d'un geste).
     *
     * @param body     le corps du squelette
     * @param fieldAt  le début du champ dans le corps
     * @param fieldEnd la fin du champ dans le corps
     */
    public void insertSnippet(String body, int fieldAt, int fieldEnd) {
        if (body == null || body.isEmpty()) {
            return;
        }
        int caret = Math.min(host.caret(), host.buffer().length());
        host.setPendingEditLabel("extrait");
        applyEdit(caret, caret, body);
        int fieldStart = caret + Math.min(fieldAt, body.length());
        int fieldStop = caret + Math.min(Math.max(fieldEnd, fieldAt),
                body.length());
        host.setSelection(fieldStart, fieldStop);
    }

    /**
     * LES PATRONS D'ENTOUREMENT courants : les PAIRES de signes
     * toujours, les BLOCS du langage courant (les mots-clés
     * d'encadrement du langage posé — la vue sait son langage).
     */
    public List<SurroundCard.Choice> surroundChoices() {
        List<SurroundCard.Choice> found = new ArrayList<>();
        found.add(new SurroundCard.Choice("( )", "(…)", () -> wrapSelection("(", ")")));
        found.add(new SurroundCard.Choice("{ }", "{…}", () -> wrapSelection("{", "}")));
        found.add(new SurroundCard.Choice("[ ]", "[…]", () -> wrapSelection("[", "]")));
        found.add(new SurroundCard.Choice("\" \"", "\"…\"", () -> wrapSelection("\"", "\"")));
        found.add(new SurroundCard.Choice("' '", "'…'", () -> wrapSelection("'", "'")));
        String name = host.language() == null || host.language().name() == null
                ? "" : host.language().name();
        if ("Lua".equals(name)) {
            found.add(new SurroundCard.Choice("if", "if … then … end",
                    () -> wrapLines("if ", " then", "end")));
            found.add(new SurroundCard.Choice("for", "for … do … end",
                    () -> wrapLines("for ", " do", "end")));
            found.add(new SurroundCard.Choice("while", "while … do … end",
                    () -> wrapLines("while ", " do", "end")));
            found.add(new SurroundCard.Choice("function", "function … end",
                    () -> wrapLines("function ", "", "end")));
        } else {
            // les blocs d'accolades (Java, Kotlin, C… — le défaut des
            // langages d'accolades)
            found.add(new SurroundCard.Choice("if", "if (…) { … }",
                    () -> wrapLines("if (", ") {", "}")));
            found.add(new SurroundCard.Choice("for", "for (…) { … }",
                    () -> wrapLines("for (", ") {", "}")));
            found.add(new SurroundCard.Choice("while", "while (…) { … }",
                    () -> wrapLines("while (", ") {", "}")));
            found.add(new SurroundCard.Choice("try", "try { … } catch { … }",
                    () -> wrapLines("try {", "", "} catch (Exception e) {\n    \n}")));
        }
        return found;
    }

    /**
     * ENTOURE LA SÉLECTION d'une paire de signes : l'ouvrant se pose
     * au début, le fermant à la fin — UNE unité d'annulation (les
     * deux insertions y passent ensemble), la sélection DEMEURE (le
     * contenu se retravaille aussitôt).
     *
     * @param opening l'ouvrant qui coiffe
     * @param closing le fermant qui clôt
     */
    public void wrapSelection(String opening, String closing) {
        int start = host.selectionStart();
        int end = host.selectionEnd();
        List<jo.pigma.lsp.LspTextEdit> edits = new ArrayList<>();
        edits.add(new jo.pigma.lsp.LspTextEdit(rangeAt(start, start), opening));
        edits.add(new jo.pigma.lsp.LspTextEdit(rangeAt(end, end), closing));
        host.applyTextEdits(edits);
        // la sélection DEMEURE (le contenu entouré reste au doigt)
        host.setSelection(start + opening.length(), end + opening.length());
    }

    /**
     * ENTOURE LES LIGNES de la sélection d'un bloc : la tête coiffe
     * la première ligne (au début de son texte), la queue clôt (au
     * bout de la dernière), l'intervalle s'y insère à la fin de la
     * première — UNE unité d'annulation, la sélection demeure.
     *
     * @param head      la tête du bloc (elle coiffe la première ligne)
     * @param between   l'intervalle entre la tête et le corps
     * @param tail      la queue du bloc (elle clôt la dernière)
     */
    public void wrapLines(String head, String between, String tail) {
        int start = host.selectionStart();
        int end = host.selectionEnd();
        int firstLine = host.buffer().lineOfOffset(start);
        int lastLine = host.buffer().lineOfOffset(Math.min(end, host.buffer().length() - 1));
        int lineStart = host.buffer().getLineStart(firstLine);
        int lineEnd = host.buffer().getLineEnd(Math.min(lastLine,
                host.buffer().getLineCount() - 1));
        List<jo.pigma.lsp.LspTextEdit> edits = new ArrayList<>();
        edits.add(new jo.pigma.lsp.LspTextEdit(rangeAt(lineStart, lineStart),
                head + "\n"));
        if (!between.isEmpty()) {
            edits.add(new jo.pigma.lsp.LspTextEdit(rangeAt(lineEnd, lineEnd),
                    "\n" + between));
        }
        edits.add(new jo.pigma.lsp.LspTextEdit(rangeAt(lineEnd, lineEnd),
                "\n" + tail));
        host.applyTextEdits(edits);
        // la sélection DEMEURE (le contenu entouré reste au doigt)
        host.setSelection(lineStart + head.length() + 1,
                Math.min(lineStart + head.length() + 1 + (end - start),
                        host.buffer().length()));
    }

    /**
     * La plage LSP d'un trou d'insertion (une ligne, deux colonnes) :
     * les remplacements du protocole s'y posent, l'unité d'annulation
     * en découle (les insertions d'un entourage y passent ensemble).
     */
    public jo.pigma.lsp.LspRange rangeAt(int start, int end) {
        int line = host.buffer().lineOfOffset(Math.min(start, host.buffer().length()));
        int lineStart = host.buffer().getLineStart(line);
        return new jo.pigma.lsp.LspRange(
                new jo.pigma.lsp.LspPosition(line, Math.max(0, start - lineStart)),
                new jo.pigma.lsp.LspPosition(line, Math.max(0, end - lineStart)));
    }

    /**
     * Pose UNE édition directe (B2 : le chemin de pose de
     * l'assistant — une réponse qui se pose vaut UNE unité
     * d'annulation) : la plage se remplace par le texte, la version
     * d'historique s'y enregistre, le curseur se pose à la fin du
     * texte posé, la sélection se réduit. L'hôte qui programme ses
     * propres remplacements y passe aussi.
     *
     * @param start le début de la plage remplacée
     * @param end   la fin de la plage remplacée
     * @param text  le texte posé, jamais null
     */
    public void applyEdit(int start, int end, CharSequence text) {
        // LES BORNES SE CALLENT (le terrain : « même quand
        // j'appuie sur delete » — une composition IME résiduelle ou une
        // plage d'analyse périmée pouvait sortir du tampon, getText y
        // levait IndexOutOfBounds et l'atelier mourait) : le clamp est la
        // police du chemin de pose — toute plage y rentre
        int length = host.buffer().length();
        int from = Math.max(0, Math.min(start, length));
        int to = Math.max(from, Math.min(end, length));
        // LA VERSION D'HISTORIQUE (B7) : le texte d'avant se garde,
        // la plage porte la région OCCUPÉE APRÈS le geste (le texte
        // posé y vit) — la restauration remettra la plage exacte à son
        // état d'avant (une insertion s'y retire entière)
        String before = host.buffer().getText(from, to).toString();
        int line = host.buffer().lineOfOffset(from);
        int occupiedStart = from;
        int occupiedEnd = Math.min(from + text.length(), host.buffer().length());
        // LE BATCH D'ANNULATION : la transaction d'une
        // édition directe vit au partage — un batch IME ouvert y
        // groupe ses éditions (la composition entière = UNE unité
        // d'annulation), sinon l'unité du geste seul demeure
        TextTransaction transaction = host.undoStack().editTransaction();
        try {
            transaction.replace(from, to, text);
        } catch (RuntimeException failure) {
            // LA POLICE DU GESTE : le tampon revient à son état
            // d'avant (rollback), l'exception remonte — l'atelier
            // ne meurt plus d'une transaction à moitié posée
            transaction.rollback();
            throw failure;
        } finally {
            host.undoStack().yieldEditTransaction(transaction);
        }
        host.localHistory().record(System.currentTimeMillis(), host.pendingEditLabel(),
                line, occupiedStart, occupiedEnd, before);
        host.setCaret(Math.min(from + text.length(), host.buffer().length()));
        // LE CURSEUR NEUF SE RÉVÈLE (la leçon de la référence — son
        // « bring the caret into view » court APRÈS CHAQUE édition :
        // la frappe au bout d'une longue ligne y ramène la fenêtre,
        // le saut de l'Entrée y respire au bord bas) ; la porte
        // d'édition groupée y diffère son train final qui s'en charge
        if (!host.batchedEdit()) {
            host.ensureCaretVisible();
        }
        // toute édition directe réduit la sélection (le curseur porte
        // la fin, l'ancre ne survit pas à ce qu'elle désignait)
        host.setAnchor(-1);
        host.invalidate();
    }

    /**
     * L'ancre survit aux éditions qui ne viennent pas d'elle : décalée
     * après la zone remplacée, tenue avant, ramenée au début de la
     * zone si elle vivait dedans (une ancre intérieure ne désigne plus
     * rien de stable).
     *
     * @param start          début de la zone remplacée
     * @param removedLength  caractères retirés
     * @param insertedLength caractères insérés
     */
    public void shiftSelection(int start, int removedLength, int insertedLength) {
        if (host.anchor() < 0) {
            return;
        }
        if (host.anchor() <= start) {
            return;
        }
        if (host.anchor() >= start + removedLength) {
            host.setAnchor(host.anchor() + insertedLength - removedLength);
        } else {
            host.setAnchor(start);
        }
    }

    /**
     * Supprime autour du curseur (le chemin Suppr : la demande IME et
     * l'événement clavier y passent). Une sélection en cours passe
     * avant : c'est ELLE que Suppr efface, pas le voisin du curseur.
     *
     * @param leftLength  caractères à gauche du curseur
     * @param rightLength caractères à droite du curseur
     */
    public void deleteAround(int leftLength, int rightLength) {
        host.clearComposing();
        if (host.hasSelection()) {
            applyEdit(host.selectionStart(), host.selectionEnd(), "");
            return;
        }
        // le curseur se calle aussi (un état de course peut le porter
        // au-delà du tampon — le clamp de applyEdit y veillera)
        int caret = Math.min(host.caret(), host.buffer().length());
        // L'EMOJI ENTIER (la facture IME de la
        // référence : sa machine à états du retour arrière y emporte
        // le CLUSTER) : la suppression d'UNE unité à gauche emporte
        // la paire de substitution entière, ses sélecteurs de
        // variation, ses articulateurs ZWJ et le cluster qui y
        // précède (l'emoji composé, le drapeau) — jamais la moitié
        // d'un emoji ne reste orpheline
        if (leftLength == 1 && rightLength == 0) {
            leftLength = clusterWidthLeft(caret);
        } else if (leftLength == 0 && rightLength == 1) {
            rightLength = clusterWidthRight(caret);
        }
        int start = Math.max(0, caret - leftLength);
        int end = Math.min(host.buffer().length(), caret + rightLength);
        if (end > start) {
            applyEdit(start, end, "");
        }
    }

    /**
     * La largeur du CLUSTER Unicode à gauche du curseur (le retour
     * arrière d'une unité) : la paire de substitution entière, les
     * sélecteurs de variation qui la suivent, l'articulateur ZWJ et
     * le cluster qui y précède (les emojis composés — la famille,
     * les métiers), les indicateurs régionaux appariés (les
     * drapeaux) — borné à huit marches, jamais de boucle folle.
     */
    private int clusterWidthLeft(int caret) {
        TextBuffer text = host.buffer();
        if (caret <= 0) {
            return 1;
        }
        int start = caret;
        start -= codePointWidthBefore(text, start);
        for (int march = 0; march < 8 && start > 0; march++) {
            char sign = text.charAt(start - 1);
            if (sign == '\u200D') {
                // l'articulateur : le cluster précédent s'y consomme
                // AUSSI (l'emoji composé ne survit pas amputé)
                start -= 1;
                start -= codePointWidthBefore(text, start);
                continue;
            }
            if (sign == '\uFE0F' || sign == '\uFE0E' || sign == '\u20E3') {
                start--;
                continue;
            }
            // les indicateurs régionaux appariés (le drapeau) : une
            // paire de RI cous ensemble
            if (start >= 2 && isRegionalIndicator(text.charAt(start - 1))
                    && isRegionalIndicator(text.charAt(start - 2))) {
                start -= 2;
                continue;
            }
            break;
        }
        return caret - start;
    }

    /**
     * La largeur du CLUSTER à droite du curseur (la Suppression
     * avant d'une unité) : la paire entière, les sélecteurs qui la
     * suivent — borné pareillement.
     */
    private int clusterWidthRight(int caret) {
        TextBuffer text = host.buffer();
        int length = text.length();
        if (caret >= length) {
            return 1;
        }
        int end = caret;
        end += codePointWidthAfter(text, end);
        for (int march = 0; march < 8 && end < length; march++) {
            char sign = text.charAt(end);
            if (sign == '\uFE0F' || sign == '\uFE0E' || sign == '\u20E3'
                    || sign == '\u200D') {
                end++;
                if (sign == '\u200D') {
                    end += codePointWidthAfter(text, end);
                }
                continue;
            }
            break;
        }
        return end - caret;
    }

    /** La largeur du CODE POINT avant la position (la paire de
     * substitution compte DEUX unités UTF-16, le BMP une). */
    private static int codePointWidthBefore(TextBuffer text, int at) {
        if (at >= 2 && Character.isHighSurrogate(text.charAt(at - 2))
                && Character.isLowSurrogate(text.charAt(at - 1))) {
            return 2;
        }
        return 1;
    }

    /** La largeur du CODE POINT après la position (la paire entière). */
    private static int codePointWidthAfter(TextBuffer text, int at) {
        if (at + 1 < text.length() && Character.isHighSurrogate(text.charAt(at))
                && Character.isLowSurrogate(text.charAt(at + 1))) {
            return 2;
        }
        return 1;
    }

    /** Un indicateur régional (les drapeaux s'y cousent par paire). */
    private static boolean isRegionalIndicator(char sign) {
        return sign >= '\uD83C' && sign <= '\uDDED'
                && Character.isHighSurrogate(sign);
    }

    /** La vue hôte des commandes d'édition. */
    public interface Host {

        /** Le tampon du document. */
        TextBuffer buffer();

        /** La pile d'annulation (l'unité d'édition y vit). */
        UndoStack undoStack();

        /** L'historique local (l'étiquette et la plage s'y posent). */
        LocalHistory localHistory();

        /** Le début de la sélection vivante (le curseur sinon). */
        int selectionStart();

        /** La fin de la sélection vivante (le curseur sinon). */
        int selectionEnd();

        /** Le texte sélectionné (vide sans sélection). */
        CharSequence selectedText();

        /** Une sélection vit-elle ? */
        boolean hasSelection();

        /** Le décalage du curseur. */
        int caret();

        /** L'origine du mot en cours de complétion (-1 : aucune). */
        int suggestionWordStart();

        /** Le langage courant (null : aucun). */
        LanguageSyntax language();

        /** L'étiquette de l'édition qui vient (l'historique la lit). */
        String pendingEditLabel();

        /** Pose l'étiquette de l'édition qui vient. */
        void setPendingEditLabel(String label);

        /**
         * Ouvre la porte d'édition groupée : un geste
         * multi-éditions y diffère le train final (la géométrie, la
         * révélation du curseur) à sa fermeture.
         */
        void beginBatchedEdit();

        /** La porte d'édition groupée vit-elle (le train final se diffère) ? */
        boolean batchedEdit();

        /** Le curseur redevient visible (le défilement y suit). */
        void ensureCaretVisible();

        /** Ferme la porte : le train final différé se joue une fois. */
        void endBatchedEdit();

        /** Le texte du presse-papiers (null : rien à coller). */
        CharSequence clipboardText();

        /** Pose le presse-papiers du système. */
        void placeClipboard(String label, CharSequence text);

        /** La sonde du presse-papiers se range (la pastille vient de naître). */
        void forgetClipboardProbeFrame();

        /** Applique les remplacements du protocole (une unité). */
        boolean applyTextEdits(List<jo.pigma.lsp.LspTextEdit> edits);

        /** Pose la sélection (l'étendue). */
        void setSelection(int start, int end);

        /** Pose le curseur. */
        void setCaret(int offset);

        /** Pose l'ancre de sélection (-1 : la retire). */
        void setAnchor(int offset);

        /** L'ancre de sélection (-1 : aucune). */
        int anchor();

        /** Range la composition du clavier logiciel. */
        void clearComposing();

        /** Redessine la vue. */
        void invalidate();
    }
}
