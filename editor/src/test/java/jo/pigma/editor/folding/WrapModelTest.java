package jo.pigma.editor.folding;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * LA COUPE SUIT L'ÉDITION INCRÉMENTALEMENT : la frappe ne paie plus
 * le document — la fenêtre de lignes de l'édition se re-mesure, la
 * queue des rangées se décale du delta de lignes. La propriété y
 * tient : après CHAQUE édition incrémentale, le modèle répond
 * EXACTEMENT comme un rebuild complet du même document (les rangées
 * par ligne, le cumul, la bascule).
 */
public class WrapModelTest {

    /** Un modèle complet d'un document aux lignes données. */
    private static WrapModel full(int[] lengths, int columns) {
        WrapModel model = new WrapModel();
        model.rebuild(lengths, new int[lengths.length], columns);
        return model;
    }

    /** La frappe SIMPLE (colonne au milieu d'une ligne) : une ligne
     * de la fenêtre se re-mesure, la queue ne bouge pas. */
    @Test
    public void singleLineEditMatchesFullRebuild() {
        WrapModel edited = full(new int[] {5, 12, 3}, 10);
        // la ligne 1 passe de 12 à 25 colonnes (la frappe allonge)
        edited.updateForEdit(new int[] {25}, new int[1], 1, 1, 1);
        WrapModel rebuilt = full(new int[] {5, 25, 3}, 10);
        for (int line = 0; line < 3; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.rowsBefore(3), edited.rowsBefore(3));
        assertEquals(rebuilt.isWrapped(), edited.isWrapped());
        assertEquals(3, edited.lineCount());
    }

    /** L'ENTRÉE AU MILIEU (une ligne devient deux) : la queue se
     * décale d'UN, sa mesure ne se relit jamais. */
    @Test
    public void enterSplitsTheLineAndShiftsTheTail() {
        WrapModel edited = full(new int[] {5, 12, 3, 7, 9}, 10);
        // la ligne 1 (12 colonnes) devient deux lignes de 6 et 6
        edited.updateForEdit(new int[] {6, 6}, new int[2], 1, 2, 1);
        WrapModel rebuilt = full(new int[] {5, 6, 6, 3, 7, 9}, 10);
        for (int line = 0; line < 6; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.rowsBefore(6), edited.rowsBefore(6));
        assertEquals(6, edited.lineCount());
    }

    /** LA SUPPRESSION D'UNE LIGNE ENTIÈRE : deux anciennes meurent,
     * une vit — la queue remonte, la coupure se retire du compte. */
    @Test
    public void lineDeletionShiftsTheTailUp() {
        WrapModel edited = full(new int[] {5, 30, 3, 7, 9}, 10);
        assertTrue(edited.isWrapped());
        // « 30 » meurt : la ligne 2 (3) prend sa place
        edited.updateForEdit(new int[] {3}, new int[1], 1, 1, 2);
        WrapModel rebuilt = full(new int[] {5, 3, 7, 9}, 10);
        for (int line = 0; line < 4; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        // la ligne coupée a disparu : la bascule s'éteint
        assertFalse(edited.isWrapped());
        assertEquals(4, edited.lineCount());
    }

    /** LA CAPACITÉ POUSSE (le collé multi-lignes dépasse la capa) :
     * la tête et la queue migrent, la fenêtre se pose neuve. */
    @Test
    public void growthMigratesHeadAndTail() {
        WrapModel edited = full(new int[] {5, 12}, 10);
        // un collé de TROIS lignes au milieu de la ligne 1
        edited.updateForEdit(new int[] {6, 6, 6}, new int[3], 1, 3, 1);
        WrapModel rebuilt = full(new int[] {5, 6, 6, 6}, 10);
        for (int line = 0; line < 4; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.rowsBefore(4), edited.rowsBefore(4));
        assertEquals(4, edited.lineCount());
    }

    /** LE REMPLACEMENT ENTIER (l'ouverture) : la fenêtre EST le
     * document — le modèle s'y re-pose d'une pièce. */
    @Test
    public void wholeDocumentSwapRebuildsInOneWindow() {
        WrapModel edited = full(new int[] {5, 12}, 10);
        edited.updateForEdit(new int[] {4, 40, 2}, new int[3], 0, 3, 2);
        WrapModel rebuilt = full(new int[] {4, 40, 2}, 10);
        for (int line = 0; line < 3; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertTrue(edited.isWrapped());
        assertEquals(3, edited.lineCount());
    }

    /** LA COUPE INCRÉMENTALE COMME LE REBUILD : les mêmes mesures
     * de fenêtre rendent les mêmes rangées (l'indent y resserre le
     * pas — la continuité visuelle du bloc). */
    @Test
    public void indentedWindowStepsLikeTheRebuild() {
        WrapModel edited = full(new int[] {5, 12}, 10);
        // la ligne 1 devient longue ET indentée de 4 (le pas se
        // resserre à max(8, 10-4))
        edited.updateForEdit(new int[] {26}, new int[] {4}, 1, 1, 1);
        WrapModel rebuilt = full(new int[] {5, 26}, 10);
        rebuilt.rebuild(new int[] {5, 26}, new int[] {0, 4}, 10);
        assertEquals(rebuilt.rowsOf(1), edited.rowsOf(1));
    }
}
