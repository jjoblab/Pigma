package jo.pigma.editor.input;

import java.util.Arrays;

import jo.pigma.editor.input.SmartEdit.Replacement;

/**
 * LA FRAPPE PROGRAMMATIQUE : la barre de symboles d'un hôte y tape
 * comme le CLAVIER — la même édition intelligente (la paire se
 * ferme, le fermant déjà présent se SAUTE, la citation s'apparie,
 * la paire vide s'efface entière), la même unité d'annulation, le
 * même armement de la complétion. La vue y publie l'API de la
 * barre ({@code typeText}, {@code pressBackspace}…) ; la connexion
 * du clavier y délègue ses propres verdicts — UNE seule recette,
 * la barre et le clavier ne divergent plus jamais (le défaut : la
 * barre contournait l'édition intelligente par une insertion
 * directe au tampon).
 *
 * <p>Le clavier et la barre partagent le même
 * {@link EditorContract} : les cartes à champ vivantes reçoivent la
 * frappe de la barre exactement comme celle du clavier.</p>
 */
public final class SmartTyper {

    /** Le contrat de la vue (le même que le clavier). */
    private final EditorContract editor;

    /**
     * Un typer neuf.
     *
     * @param contract le contrat interne de la vue
     */
    public SmartTyper(EditorContract contract) {
        editor = contract;
    }

    /**
     * TAPE UN TEXTE comme le clavier : le caractère seul prend la
     * voie de la frappe intelligente, le reste (le coller de la
     * barre, l'extrait) se pose en UNE unité d'annulation — la
     * sélection vivante se remplace, le curseur se pose à la fin
     * du texte posé.
     *
     * @param text le texte tapé (null ou vide : rien)
     */
    public void typeText(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (text.length() == 1) {
            typeChar(text.charAt(0));
            return;
        }
        int start = editStart();
        int end = editEnd();
        editor.applyEdit(start, end, text);
        editor.armTyping();
    }

    /**
     * TAPE UN CARACTÈRE comme le clavier : la frappe intelligente
     * d'abord (la paire qui se ferme, le fermant qui se SAUTE, la
     * citation qui s'apparie) sur le curseur nu, sinon l'insertion
     * ordinaire — la sélection vivante se remplace (la référence
     * n'encadre pas la sélection : sa frappe y remplace aussi).
     * LE SAUT DE LIGNE prend la voie de l'Entrée (le terrain : le
     * « \n » committé par un clavier logiciel s'insérait NU — le
     * clavier par événements, lui, indentait : les deux voies
     * vivent maintenant pareil).
     *
     * @param ch le caractère tapé
     */
    public void typeChar(char ch) {
        if (ch == '\n' && editor.composingStart() < 0) {
            pressEnter();
            return;
        }
        // LE CARACTÈRE DE VALIDATION DE LA COMPLÉTION (les
        // commitCharacters du protocole) : le candidat RETENU se pose
        // D'ABORD — le caractère se tape après lui, par sa voie
        // ORDINAIRE (la paire intelligente y vit aussi)
        editor.completionCommitTaken(ch);
        int start = editStart();
        int end = editEnd();
        if (editor.composingStart() < 0 && !editor.hasSelection()
                && start == end) {
            Replacement verdict = SmartEdit.onChar(editor.document(),
                    start, ch);
            if (verdict != null) {
                playVerdict(verdict);
                return;
            }
        }
        int revisionBefore = editor.documentRevision();
        editor.applyEdit(start, end, String.valueOf(ch));
        if (editor.documentRevision() != revisionBefore) {
            editor.armTyping();
        }
        editor.clearComposing();
    }

    /**
     * LE RETOUR ARRIÈRE comme le clavier : la carte à champ vivante
     * prend la touche AVANT le tampon, la paire vide s'efface
     * ENTIÈRE (« (|) » perd l'ouvrant ET son fermant auto-posé),
     * sinon la suppression ordinaire d'un caractère.
     */
    public void pressBackspace() {
        if (editor.backspaceTaken()) {
            return;
        }
        if (editor.composingStart() < 0 && !editor.hasSelection()) {
            Replacement verdict = SmartEdit.onBackspace(editor.document(),
                    editor.caret());
            if (verdict != null) {
                editor.applyEdit(verdict.start(), verdict.end(),
                        verdict.text());
                editor.setSelection(verdict.caret(), verdict.caret());
                editor.armTyping();
                return;
            }
        }
        editor.deleteAround(1, 0);
        editor.armTyping();
    }

    /**
     * L'ENTRÉE comme le clavier : la carte à champ vivante prend la
     * validation AVANT le tampon, la carte de complétion ensuite
     * (le candidat choisi se pose — la même facture que le clavier)
     * ; la sélection vivante se REMPLACE puis l'Entrée s'indente
     * (le remplacement et l'indent ne forment qu'UNE unité
     * d'annulation) ; le curseur nu prend le verdict de
     * {@link SmartEdit#onEnter} — sinon le saut de ligne nu.
     */
    public void pressEnter() {
        editor.clearComposing();
        if (editor.enterTaken()) {
            return;
        }
        if (editor.completionEnterTaken()) {
            return;
        }
        if (editor.hasSelection()) {
            // LA SÉLECTION SE REMPLACE PUIS L'ENTRÉE S'INDENTE : les
            // deux gestes ne forment qu'UNE unité d'annulation (le
            // retour en arrière les reprend ensemble)
            int start = editor.selectionStart();
            int end = editor.selectionEnd();
            editor.beginBatch();
            try {
                editor.applyEdit(start, end, "");
                playEnterVerdict(start);
            } finally {
                editor.endBatch();
            }
            editor.armTyping();
            return;
        }
        playEnterVerdict(editor.caret());
        editor.armTyping();
    }

    /**
     * LA TABULATION comme le clavier : la proposition fantôme se
     * pose entière d'abord (la touche TAB du clavier y fait pareil),
     * sinon l'unité d'espaces se pose au curseur (la sélection se
     * remplace, une seule unité d'annulation).
     *
     * @param columns les colonnes de l'unité (bornées à l'honnête)
     */
    public void pressTab(int columns) {
        if (editor.acceptGhostText()) {
            return;
        }
        int bounded = Math.max(1, Math.min(16, columns));
        char[] spaces = new char[bounded];
        Arrays.fill(spaces, ' ');
        typeText(new String(spaces));
    }

    /**
     * LE VERDICT D'ENTRÉE se joue (le corps de la voie commune) : le
     * verdict de {@link SmartEdit#onEnter} se pose avec SON curseur,
     * sinon le saut de ligne nu.
     *
     * @param at la position de l'Entrée
     */
    private void playEnterVerdict(int at) {
        if (editor.composingStart() < 0) {
            Replacement verdict = SmartEdit.onEnter(editor.document(), at);
            if (verdict != null) {
                editor.applyEdit(verdict.start(), verdict.end(),
                        verdict.text());
                editor.setSelection(verdict.caret(), verdict.caret());
                return;
            }
        }
        editor.applyEdit(at, at, "\n");
        editor.setSelection(at + 1, at + 1);
    }

    // ------------------------------------------------- la mécanique privée

    /**
     * Le début de la pose ordinaire (la facture du commit du
     * clavier) : la composition d'abord, la sélection ensuite, le
     * curseur enfin.
     */
    private int editStart() {
        return editor.composingStart() >= 0 ? editor.composingStart()
                : editor.hasSelection() ? editor.selectionStart()
                : editor.caret();
    }

    /** La fin de la pose ordinaire (le miroir de {@link #editStart()}). */
    private int editEnd() {
        return editor.composingEnd() >= 0 ? editor.composingEnd()
                : editor.hasSelection() ? editor.selectionEnd()
                : editor.caret();
    }

    /**
     * LE VERDICT SE JOUE (la facture de la connexion du clavier) :
     * la plage se remplace (une unité d'annulation), le curseur se
     * pose À SA position — l'auto-closing le laisse ENTRE les deux
     * signes, jamais au bout ; le verdict au texte vide ne touche
     * pas au tampon (le saut du fermant), seul le curseur bouge.
     *
     * @param verdict le verdict de l'édition intelligente
     */
    private void playVerdict(Replacement verdict) {
        if (verdict.text().isEmpty() && verdict.start() == verdict.end()) {
            editor.moveCaret(1);
            editor.armTyping();
            return;
        }
        editor.applyEdit(verdict.start(), verdict.end(), verdict.text());
        editor.setSelection(verdict.caret(), verdict.caret());
        editor.clearComposing();
        editor.armTyping();
    }
}
