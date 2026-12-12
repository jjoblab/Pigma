package jo.pigma.editor.changes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import jo.pigma.editor.changes.LineChange.Kind;

/**
 * Le diff de lignes : les étirements couvrent exactement les régions
 * bougées (la tête et la queue communes se rognent — une édition dans
 * un grand document ne diff que sa région), une course de pas
 * consécutifs tient UN étirement, le plafond se dépasse honnêtement
 * (le milieu entier se dit remplacé), et la convention des lignes
 * suit le tampon (le saut final n'ouvre pas de ligne vide).
 */
public class LineDifferTest {

    /** Les textes égaux ne changent rien — le cas le plus courant est gratuit. */
    @Test
    public void equalTextsYieldNothing() {
        assertTrue(LineDiffer.lineChanges("a\nb\nc", "a\nb\nc", 100).isEmpty());
        assertTrue(LineDiffer.lineChanges("", "", 100).isEmpty());
        assertTrue(LineDiffer.lineChanges(null, "a", 100).isEmpty());
    }

    /** Le saut de fin de document n'ouvre pas de ligne vide : rien ne change. */
    @Test
    public void trailingNewlineIsNoLineChange() {
        assertTrue(LineDiffer.lineChanges("a\nb", "a\nb\n", 100).isEmpty());
    }

    /** L'insertion pure : un étirement AJOUTÉ aux bonnes plages. */
    @Test
    public void pureInsertionIsOneAddedStretch() {
        List<LineChange> out = LineDiffer.lineChanges(
                "a\nb\nc", "a\nb\nX\nY\nc", 100);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.ADDED, only.kind());
        assertEquals(2, only.newStart());
        assertEquals(4, only.newEnd());
        assertEquals(2, only.oldStart());
        assertEquals(2, only.oldEnd());
    }

    /** La suppression pure : un étirement SUPPRIMÉ, vide dans le tampon. */
    @Test
    public void pureDeletionIsOneDeletedStretch() {
        List<LineChange> out = LineDiffer.lineChanges(
                "a\nb\nc\nd", "a\nd", 100);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.DELETED, only.kind());
        assertEquals(1, only.newStart());
        assertEquals(1, only.newEnd());
        assertEquals(1, only.oldStart());
        assertEquals(3, only.oldEnd());
    }

    /** La ligne changée : un échange (une ancienne plage, une neuve). */
    @Test
    public void modifiedLineIsOneModifiedStretch() {
        List<LineChange> out = LineDiffer.lineChanges(
                "a\nb\nc\nd", "a\nB\nc\nd", 100);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.MODIFIED, only.kind());
        assertEquals(1, only.newStart());
        assertEquals(2, only.newEnd());
        assertEquals(1, only.oldStart());
        assertEquals(2, only.oldEnd());
    }

    /** La tête et la queue se rognent : le milieu bougé seul se diff. */
    @Test
    public void headAndTailAreTrimmed() {
        StringBuilder base = new StringBuilder();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            base.append("ligne ").append(i).append('\n');
            current.append(i == 20 ? "CHANGÉ" : "ligne " + i).append('\n');
        }
        List<LineChange> out = LineDiffer.lineChanges(
                base.toString(), current.toString(), 4_000);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.MODIFIED, only.kind());
        assertEquals(20, only.newStart());
        assertEquals(21, only.newEnd());
        assertEquals(20, only.oldStart());
        assertEquals(21, only.oldEnd());
    }

    /** Une course de pas consécutifs tient UN étirement. */
    @Test
    public void consecutiveRunsGroupIntoOneStretch() {
        // la ligne 4 changée, la ligne 5 partie : une course entre les
        // lignes gardées 3 et 6 — un étirement, deux plages inégales
        List<LineChange> out = LineDiffer.lineChanges(
                "a\nb\nc\nd\ne\nf\ng", "a\nb\nc\nd\nX\ng", 100);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.MODIFIED, only.kind());
        assertEquals(4, only.newStart());
        assertEquals(5, only.newEnd());
        assertEquals(4, only.oldStart());
        assertEquals(6, only.oldEnd());
    }

    /** Deux régions séparées : deux étirements, dans l'ordre du document. */
    @Test
    public void separateChangesYieldSeparateStretches() {
        String base = "un\ndeux\ntrois\nquatre\ncinq\nsix\nsept";
        String current = "un\nDEUX\ntrois\nquatre\nCINQ\nsix\nsept";
        List<LineChange> out = LineDiffer.lineChanges(base, current, 100);
        assertEquals(2, out.size());
        assertEquals(1, out.get(0).newStart());
        assertEquals(4, out.get(1).newStart());
        assertEquals(Kind.MODIFIED, out.get(0).kind());
        assertEquals(Kind.MODIFIED, out.get(1).kind());
    }

    /** Le plafond dépassé : le milieu entier se dit REMPLACÉ — la réponse honnête. */
    @Test
    public void exceededBudgetFallsBackToWholeReplacement() {
        StringBuilder base = new StringBuilder();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            base.append("ancien ").append(i).append('\n');
            current.append("neuf ").append(i).append('\n');
        }
        List<LineChange> out = LineDiffer.lineChanges(
                base.toString(), current.toString(), 5);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.MODIFIED, only.kind());
        assertEquals(0, only.newStart());
        assertEquals(10, only.newEnd());
        assertEquals(0, only.oldStart());
        assertEquals(10, only.oldEnd());
    }

    /** La base vide : tout est ajouté ; le tampon vide : tout est supprimé. */
    @Test
    public void emptySidesSayTheirWholeStory() {
        List<LineChange> added = LineDiffer.lineChanges("", "x\ny\nz", 100);
        assertEquals(1, added.size());
        assertEquals(Kind.ADDED, added.get(0).kind());
        assertEquals(0, added.get(0).newStart());
        assertEquals(3, added.get(0).newEnd());
        List<LineChange> deleted = LineDiffer.lineChanges("x\ny\nz", "", 100);
        assertEquals(1, deleted.size());
        assertEquals(Kind.DELETED, deleted.get(0).kind());
        assertEquals(0, deleted.get(0).newStart());
        assertEquals(3, deleted.get(0).oldEnd());
    }

    /** La suppression en fin de document : l'étirement vide vit au bout du tampon. */
    @Test
    public void deletionAtDocumentEndLandsAtItsEdge() {
        List<LineChange> out = LineDiffer.lineChanges("a\nb\nc", "a\nb", 100);
        assertEquals(1, out.size());
        LineChange only = out.get(0);
        assertEquals(Kind.DELETED, only.kind());
        assertEquals(2, only.newStart());
        assertEquals(2, only.newEnd());
        assertEquals(2, only.oldStart());
        assertEquals(3, only.oldEnd());
    }

    /** La ligne de la base sous une ligne du tampon : les étirements portent le décalage. */
    @Test
    public void baseLineWalksTheStretches() {
        // deux lignes ajoutées au sommet : tout glisse de deux, la
        // première ligne AVANT l'étirement reste elle-même (les
        // lignes du tampon vivent sous les leurs)
        List<LineChange> head = LineDiffer.lineChanges("a\nb\nc", "x\ny\na\nb\nc", 100);
        assertEquals(-1, LineDiffer.baseLineOf(head, 0));
        assertEquals(-1, LineDiffer.baseLineOf(head, 1));
        assertEquals(0, LineDiffer.baseLineOf(head, 2));
        assertEquals(2, LineDiffer.baseLineOf(head, 4));
        // une ligne remplacée : la ligne DANS l'étirement n'a pas de
        // ligne sous elle (-1), celle d'après glisse du compte
        List<LineChange> mid = LineDiffer.lineChanges("a\nb\nc", "a\nB\nc", 100);
        assertEquals(0, LineDiffer.baseLineOf(mid, 0));
        assertEquals(-1, LineDiffer.baseLineOf(mid, 1));
        assertEquals(2, LineDiffer.baseLineOf(mid, 2));
        // une ligne partie : celles d'après glissent d'une
        List<LineChange> gone = LineDiffer.lineChanges("a\nb\nc", "a\nc", 100);
        assertEquals(0, LineDiffer.baseLineOf(gone, 0));
        assertEquals(2, LineDiffer.baseLineOf(gone, 1));
    }
}
