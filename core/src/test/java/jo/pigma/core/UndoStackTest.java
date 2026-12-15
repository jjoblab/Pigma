package jo.pigma.core;

import org.junit.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Tests de la pile d'annulation : états, capacité, branches. */
public class UndoStackTest {

    /** Les indicateurs d'état suivent les annulations et rétablissements. */
    @Test
    public void canUndoAndCanRedoTrackOperations() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        assertFalse(stack.canUndo());
        assertFalse(stack.canRedo());
        apply(stack, tx -> tx.insert(1, "b"));
        assertTrue(stack.canUndo());
        assertFalse(stack.canRedo());
        stack.undo();
        assertFalse(stack.canUndo());
        assertTrue(stack.canRedo());
        stack.redo();
        assertTrue(stack.canUndo());
        assertFalse(stack.canRedo());
        assertEquals("ab", buffer.toString());
    }

    /** Une nouvelle édition efface la branche de rétablissement. */
    @Test
    public void freshEditClearsTheRedoBranch() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        apply(stack, tx -> tx.insert(1, "b"));
        apply(stack, tx -> tx.insert(2, "c"));
        stack.undo();
        assertTrue(stack.canRedo());
        apply(stack, tx -> tx.insert(2, "Z"));
        assertFalse(stack.canRedo());
        assertEquals("abZ", buffer.toString());
    }

    /** L'annulation décrit les changements appliqués au tampon. */
    @Test
    public void undoReturnsTheAppliedChanges() {
        TextBuffer buffer = TextBuffer.create("abcdef");
        UndoStack stack = new UndoStack(buffer);
        try (TextTransaction transaction = stack.newTransaction()) {
            transaction.replace(1, 3, "X");
            transaction.insert(0, "Y");
        }
        List<TextChange> undone = stack.undo();
        assertEquals(2, undone.size());
        assertEquals(0, undone.get(0).start());
        assertEquals(1, undone.get(0).end());
        assertEquals("", undone.get(0).text());
        assertEquals(1, undone.get(1).start());
        assertEquals(2, undone.get(1).end());
        assertEquals("bc", undone.get(1).text());
        assertEquals("abcdef", buffer.toString());
        List<TextChange> redone = stack.redo();
        assertEquals(2, redone.size());
        assertEquals("X", redone.get(0).text());
        assertEquals("Y", redone.get(1).text());
        assertEquals("YaXdef", buffer.toString());
    }

    /** Une pile bornée oublie les unités les plus anciennes. */
    @Test
    public void boundedStackForgetsOldestUnits() {
        TextBuffer buffer = TextBuffer.create("");
        UndoStack stack = new UndoStack(buffer, 3);
        for (int i = 0; i < 5; i++) {
            apply(stack, tx -> tx.insert(0, "x"));
        }
        assertEquals("xxxxx", buffer.toString());
        for (int i = 0; i < 3; i++) {
            assertTrue(stack.canUndo());
            stack.undo();
        }
        assertEquals("xx", buffer.toString());
        assertFalse(stack.canUndo());
    }

    /** La capacité minimale est 1 ; en dessous, refus. */
    @Test
    public void limitBelowOneIsRejected() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        assertThrows(IllegalArgumentException.class, () -> stack.setLimit(0));
        assertThrows(IllegalArgumentException.class, () -> new UndoStack(buffer, 0));
        assertEquals(256, stack.getLimit());
    }

    /** Réduire la capacité oublie aussitôt les unités les plus anciennes. */
    @Test
    public void shrinkingTheLimitTrimsOldUnits() {
        TextBuffer buffer = TextBuffer.create("");
        UndoStack stack = new UndoStack(buffer);
        for (int i = 0; i < 5; i++) {
            apply(stack, tx -> tx.insert(0, "x"));
        }
        stack.setLimit(2);
        stack.undo();
        stack.undo();
        assertFalse(stack.canUndo());
        assertEquals("xxx", buffer.toString());
    }

    /** Annuler et rétablir sur pile vide ne lèvent pas. */
    @Test
    public void emptyOperationsAreSafe() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        assertTrue(stack.undo().isEmpty());
        assertTrue(stack.redo().isEmpty());
        assertEquals("a", buffer.toString());
        assertEquals(0, buffer.getRevision());
    }

    /** Le cycle se dit à l'écoute : l'abonnement dit l'état courant, puis chaque changement. */
    @Test
    public void listenerHearsTheCycle() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        List<String> heard = new java.util.ArrayList<>();
        UndoStack.Listener ear = (canUndo, canRedo) -> heard.add(
                (canUndo ? "u" : "-") + (canRedo ? "r" : "-"));
        stack.addListener(ear);
        // l'abonnement dit l'état courant : rien à annuler
        assertEquals(List.of("--"), heard);
        apply(stack, tx -> tx.insert(1, "b"));
        assertEquals(List.of("--", "u-"), heard);
        stack.undo();
        assertEquals(List.of("--", "u-", "-r"), heard);
        stack.redo();
        assertEquals(List.of("--", "u-", "-r", "u-"), heard);
        stack.clear();
        assertEquals(List.of("--", "u-", "-r", "u-", "--"), heard);
        stack.removeListener(ear);
    }

    /** La frappe qui ne change pas les états se tait : le silence du cycle stable. */
    @Test
    public void stableCycleStaysSilent() {
        TextBuffer buffer = TextBuffer.create("a");
        UndoStack stack = new UndoStack(buffer);
        List<Integer> heard = new java.util.ArrayList<>();
        stack.addListener((canUndo, canRedo) -> heard.add(1));
        assertEquals(1, heard.size());
        // la seconde frappe garde (vrai, faux) : le cycle se tait
        apply(stack, tx -> tx.insert(1, "b"));
        apply(stack, tx -> tx.insert(2, "c"));
        assertEquals(2, heard.size());
        // l'annulation vide la pile, la rétablissement la remplit :
        // deux changements, deux cris
        stack.undo();
        stack.undo();
        assertEquals(4, heard.size());
    }

    /** Ouvre une transaction, applique l'édition et l'engage. */
    private static void apply(UndoStack stack, Consumer<TextTransaction> edit) {
        try (TextTransaction transaction = stack.newTransaction()) {
            edit.accept(transaction);
        }
    }

    /** LE BATCH D'ANNULATION (la facture IME de la
     * référence — l'éditeur de référence regroupe la composition en MultiAction
     * atomique) : les éditions qui vivent entre begin et end
     * s'engagent en UNE unité — la composition entière d'un clavier
     * se défait d'UN SEUL geste (le terrain : « l'annulation y
     * défaisait lettre par lettre »). */
    @Test
    public void batchEditEngagesAsOneUndoUnit() {
        TextBuffer buffer = TextBuffer.create("mot ");
        UndoStack stack = new UndoStack(buffer);
        // la composition d'un clavier : trois mises à jour, un batch
        stack.beginBatchEdit();
        stack.editTransaction().replace(4, 4, "a");
        stack.editTransaction().replace(4, 5, "ab");
        stack.editTransaction().replace(4, 6, "abc");
        stack.endBatchEdit();
        assertEquals("mot abc", buffer.toString());
        // UNE annulation défait la composition ENTIÈRE
        stack.undo();
        assertEquals("mot ", buffer.toString());
    }

    /** LE BATCH IMBRIQUÉ : seuls les begin/end comptent — la sortie
     * du DERNIER niveau engage l'unité groupée (le miroir des
     * batchs imbriqués de la référence). */
    @Test
    public void nestedBatchesEngageAtTheLastLevel() {
        TextBuffer buffer = TextBuffer.create("x");
        UndoStack stack = new UndoStack(buffer);
        stack.beginBatchEdit();
        stack.beginBatchEdit();
        stack.editTransaction().replace(1, 1, "un");
        stack.endBatchEdit();
        // le niveau INTÉRIEUR se ferme : l'unité ne s'engage pas
        // encore (le niveau extérieur vit)
        stack.editTransaction().replace(3, 3, " et deux");
        stack.endBatchEdit();
        assertEquals("xun et deux", buffer.toString());
        // une seule unité : les deux gestes s'y défaisent ensemble
        stack.undo();
        assertEquals("x", buffer.toString());
        stack.redo();
        assertEquals("xun et deux", buffer.toString());
    }

    /** L'ANNULATION pendant un batch : le batch vivant s'engage
     * D'ABORD (jamais la pile ne reste bloquée ouverte), puis le
     * geste annule l'unité groupée. */
    @Test
    public void undoDuringBatchEngagesItFirst() {
        TextBuffer buffer = TextBuffer.create("");
        UndoStack stack = new UndoStack(buffer);
        stack.beginBatchEdit();
        stack.editTransaction().replace(0, 0, "abc");
        // le geste de l'hôte arrive AU MILIEU du batch : la pile
        // engage le groupé, l'annulation le défait — pas d'état
        // ouvert, pas d'exception
        stack.undo();
        assertEquals("", buffer.toString());
        assertFalse("plus rien à annuler", stack.canUndo());
    }

    /** LE BATCH VIDE s'engage sans unité : rien à annuler, la pile
     * demeure honnête. */
    @Test
    public void emptyBatchLeavesHistoryAlone() {
        TextBuffer buffer = TextBuffer.create("déjà");
        UndoStack stack = new UndoStack(buffer);
        stack.beginBatchEdit();
        stack.endBatchEdit();
        assertFalse("le batch vide n'engage rien", stack.canUndo());
        assertEquals("déjà", buffer.toString());
    }
}
