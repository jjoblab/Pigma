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
        host.applyEdit(start, end, text);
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

    /** La vue hôte du pont du clavier. */
    public interface Host {

        /** Le décalage du curseur. */
        int caret();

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

        /** Ouvre le batch d'annulation (chantier 162). */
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
    }
}
