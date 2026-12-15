package jo.pigma.editor.internal.input;

import jo.pigma.editor.input.EditorContract;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.editor.popups.KeyboardCard;

/**
 * LE PONT DU CLAVIER : le contrat interne du paquet input — la
 * classe y lit la vue par son hôte, rien ne se publie (l'API
 * publique reste petite). La carte ouverte reçoit le clavier
 * (l'éditeur garde la connexion et lui rend les verdicts des
 * touches), la composition du clavier logiciel vit ici, la carte
 * de complétion ne prend que la validation.
 */
public final class InputBridge implements EditorContract {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Un pont neuf.
     *
     * @param host la vue hôte
     */
    public InputBridge(Host host) {
        this.host = host;
    }


    @Override
    public int caret() {
        return host.caret();
    }

    @Override
    public int documentRevision() {
        return host.documentRevision();
    }

    @Override
    public int composingStart() {
        return host.composingStart();
    }

    @Override
    public int composingEnd() {
        return host.composingEnd();
    }

    @Override
    public void setComposing(int start, int end) {
        host.setComposingStart(start);
        host.setComposingEnd(end);
    }

    @Override
    public boolean acceptGhostText() {
        return host.acceptGhostText();
    }

    @Override
    public boolean hasSelection() {
        return host.hasSelection();
    }

    @Override
    public int selectionStart() {
        return host.selectionStart();
    }

    @Override
    public int selectionEnd() {
        return host.selectionEnd();
    }

    @Override
    public CharSequence selectedText() {
        return host.selectedText();
    }

    @Override
    public int length() {
        return host.buffer().length();
    }

    @Override
    public CharSequence document() {
        // L'ÉDITION INTELLIGENTE lit le tampon SANS copie (le tampon
        // EST un CharSequence) — ses scans restent bornés, la frappe
        // ne paie jamais la copie du document
        return host.buffer();
    }

    @Override
    public CharSequence textBetween(int start, int end) {
        return host.buffer().getText(start, end);
    }

    @Override
    public void applyEdit(int start, int end, CharSequence text) {
        // la règle des popups : la carte ouverte
        // reçoit le clavier — l'éditeur garde la connexion et
        // lui rend les verdicts des touches (la validation
        // Entrée, le texte tapé, la composition du clavier
        // logiciel qui remplace ce qu'elle avait posé). La
        // carte décline : la touche retourne à la vie normale
        // de l'éditeur.
        KeyboardCard carte = host.openCard();
        if (carte != null) {
            if (text != null && text.length() == 1
                    && text.charAt(0) == '\n') {
                if (carte.onEnter()) {
                    return;
                }
            } else if (host.composingStart() >= 0
                    && start == host.composingStart() && end == host.composingEnd()
                    && carte.onComposition(text)) {
                return;
            } else if (carte.onText(text)) {
                return;
            }
        }
        // la carte de COMPLÉTION suit : elle ne prend jamais
        // le texte tapé (il poursuit vers le tampon — la
        // carte se re-filtre à la trame suivante), seule la
        // validation lui revient
        if (text != null && text.length() == 1
                && text.charAt(0) == '\n'
                && host.completionCard().onEnter()) {
            return;
        }
        if (applyDifferential(start, end, text)) {
            return;
        }
        host.applyEdit(start, end, text);
    }

    /**
     * LA MISE À JOUR DIFFÉRENTIELLE DE LA COMPOSITION (la facture
     * IME de la référence) : quand la connexion remplace
     * SA propre région de composition, l'édition se réduit à son
     * résidu — la croissance n'insère QUE le suffixe, le retrait ne
     * supprime QUE le surplus, l'égalité ne touche à rien. Le miroir
     * de {@code setComposingTextCompat} de l'éditeur de référence
     * (EditorInputConnection.java:482-496) : le remplacement complet
     * y re-posait le texte déjà en place — chaque frappe du mot
     * composé devenait une transaction de la LONGUEUR DU MOT (un
     * didChange qui porte tout le mot au serveur, une unité
     * d'annulation par lettre remplacée), la résiduelle ne porte
     * que la frappe neuve.
     *
     * <p>La même réduction sert L'ANTI-DOUBLON DU COMMIT (le
     * {@code commitTextInternal} de l'éditeur de référence, EditorInputConnection.java
     * :280-304) : Gboard y committe le mot ENTIÈR après l'avoir
     * composé — le texte committé commence par la composition vivante
     * et la dépasse : seul le suffixe se pose, le mot déjà là ne se
     * re-pose pas (l'égalité pure ne touche à rien du tout).</p>
     *
     * @param start le début posé par la connexion (sa région)
     * @param end   la fin posée par la connexion
     * @param text  le texte posé (null : vide)
     * @return vrai quand l'édition résiduelle s'est jouée (rien à
     *         faire de plus), faux quand l'appelant poursuit
     */
    private boolean applyDifferential(int start, int end, CharSequence text) {
        // la réduction ne vit QUE sur la région de composition exacte
        // — la sélection remplacée (le coller du clavier) et les
        // verdicts de l'édition intelligente gardent le remplacement
        // complet que le protocole y promet
        if (host.composingStart() != start || host.composingEnd() != end
                || start < 0 || end < start || end > host.buffer().length()) {
            return false;
        }
        String posed = text == null ? "" : text.toString();
        String current = host.buffer().getText(start, end).toString();
        if (current.equals(posed)) {
            // l'égalité : rien ne change — AUCUNE transaction (le
            // commit du mot composé à l'identique ne re-pose rien)
            return true;
        }
        if (posed.length() > current.length()
                && posed.startsWith(current)) {
            // la croissance (et l'anti-doublon du commit) : SEUL le
            // suffixe s'insère à la suite de la composition vivante
            host.applyEdit(end, end, posed.substring(current.length()));
            return true;
        }
        if (posed.length() < current.length()
                && current.startsWith(posed)) {
            // le retrait : SEUL le surplus se supprime à la queue de
            // la composition (la correction du clavier qui raccourcit)
            host.applyEdit(end - (current.length() - posed.length()), end,
                    "");
            return true;
        }
        return false;
    }

    @Override
    public void beginBatch() {
        host.beginBatch();
    }

    @Override
    public void endBatch() {
        host.endBatch();
    }

    @Override
    public void clearComposing() {
        host.clearComposing();
    }

    @Override
    public void deleteAround(int left, int right) {
        // le retour arrière de la carte ouverte efface dans la
        // carte (le clavier lui est délégué)
        KeyboardCard carte = host.openCard();
        if (carte != null && left == 1 && right == 0
                && carte.onBackspace()) {
            return;
        }
        host.deleteAround(left, right);
    }

    /**
     * LA CARTE OUVERTE PREND L'ENTRÉE : la validation d'un champ —
     * l'aller-à se valide, le saut de ligne ne se pose JAMAIS dans
     * le tampon derrière une carte vivante. La touche d'action y
     * passe AVANT l'indentation intelligente (son verdict posait le
     * curseur APRÈS le saut qu'il croyait avoir écrit : la carte
     * avait pris l'édition, le verdict le savait pas).
     *
     * @return vrai quand la carte a pris la validation
     */
    @Override
    public boolean enterTaken() {
        KeyboardCard carte = host.openCard();
        return carte != null && carte.onEnter();
    }

    /**
     * LA CARTE DE COMPLÉTION PREND L'ENTRÉE : le candidat choisi se
     * pose (la validation lui revient avant le tampon, la sélection
     * vivante aussi — la même facture que la frappe du clavier : le
     * commit y interroge la carte AVANT la pose).
     *
     * @return vrai quand la carte a pris la validation
     */
    @Override
    public boolean completionEnterTaken() {
        return host.completionCard().onEnter();
    }

    /**
     * LE CARACTÈRE DE VALIDATION DE LA COMPLÉTION (les
     * commitCharacters du protocole) : le candidat RETENU se pose
     * — le caractère se tapera après lui, par sa voie ordinaire.
     *
     * @param ch le caractère tapé
     * @return vrai quand le candidat retenu s'est posé
     */
    @Override
    public boolean completionCommitTaken(char ch) {
        return host.completionCard().onCommitChar(ch);
    }

    /**
     * LA CARTE OUVERTE PREND LE RETOUR ARRIÈRE : le champ s'y efface
     * (les chiffres de l'aller-à, la requête de la recherche) — le
     * tampon n'y perd rien tant que la carte vit. La touche y passe
     * AVANT la paire intelligente (même faute, même remède).
     *
     * @return vrai quand la carte a pris l'effacement
     */
    @Override
    public boolean backspaceTaken() {
        KeyboardCard carte = host.openCard();
        return carte != null && carte.onBackspace();
    }

    @Override
    public void moveCaret(int delta) {
        host.moveCaret(delta);
    }

    @Override
    public void moveCaretVertically(int delta) {
        // la flèche verticale de la carte ouverte navigue la
        // carte (les correspondances de la recherche) ; celle
        // de la carte de complétion navigue ses candidats — le
        // texte tapé, lui, poursuit vers le tampon
        KeyboardCard carte = host.openCard();
        if (carte != null && carte.onArrow(delta)) {
            return;
        }
        if (host.completionCard().isShown()
                && host.completionCard().onArrow(delta)) {
            // le candidat choisi a bougé : sa documentation
            // se demande (le panneau adjacent s'y nourrit)
            host.askChosenDocumentation();
            return;
        }
        host.moveCaretVertically(delta);
    }

    @Override
    public void setSelection(int start, int end) {
        host.setSelection(start, end);
    }

    @Override
    public void armTyping() {
        // la FRAPPE reprend ses droits (§9) : l'origine
        // redevient la frappe, la carte y vivra huit
        // secondes d'inactivité
        host.armTypingOrigin();
        host.armSuggestions();
    }

    @Override
    public boolean reportCursorAnchor(int mode) {
        return host.reportCursorAnchor(mode);
    }

    /** La vue hôte du pont du clavier. */
    public interface Host {

        /** Le décalage du curseur. */
        int caret();

        /** La révision du tampon (elle bouge à chaque édition réelle). */
        int documentRevision();

        /** Le début de la zone de composition (-1 : aucune). */
        int composingStart();

        /** La fin de la zone de composition (-1 : aucune). */
        int composingEnd();

        /** Pose la zone de composition. */
        void setComposingStart(int start);

        /** Pose la fin de la zone de composition. */
        void setComposingEnd(int end);

        /** Le tampon du document. */
        jo.pigma.core.TextBuffer buffer();

        /** La barre à champ vivante (null : aucune). */
        KeyboardCard openCard();

        /** La carte de complétion (la validation lui revient). */
        CompletionCard completionCard();

        /** La documentation du candidat se demande. */
        void askChosenDocumentation();

        /** Le texte fantôme s'accepte-t-il ? */
        boolean acceptGhostText();

        /** Une sélection vit-elle ? */
        boolean hasSelection();

        /** Le début de la sélection vivante. */
        int selectionStart();

        /** La fin de la sélection vivante. */
        int selectionEnd();

        /** Le texte sélectionné. */
        CharSequence selectedText();

        /** Applique l'édition (une unité d'annulation). */
        void applyEdit(int start, int end, CharSequence text);

        /** Ouvre le batch d'annulation. */
        void beginBatch();

        /** Ferme le batch d'annulation (l'unité groupée s'engage). */
        void endBatch();

        /** Range la composition du clavier logiciel. */
        void clearComposing();

        /** Supprime autour du curseur (la sélection d'abord). */
        void deleteAround(int left, int right);

        /** Déplace le curseur d'un caractère. */
        void moveCaret(int delta);

        /** Déplace le curseur d'une ligne. */
        void moveCaretVertically(int delta);

        /** Pose la sélection. */
        void setSelection(int start, int end);

        /** La frappe reprend ses droits (l'origine et l'armement). */
        void armTypingOrigin();

        /** Arme la naissance de la complétion. */
        void armSuggestions();

        /** Le clavier flottant situe le curseur : la
         * vue y bâtit son ancre et la rend au cadre.
         *
         * @param mode le mode demandé (monitor, immédiat)
         * @return vrai (la demande se sert)
         */
        boolean reportCursorAnchor(int mode);
    }
}
