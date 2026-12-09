package jo.pigma.editor.folding;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * La chaîne des en-têtes épinglés (le « sticky line ») : les blocs
 * englobants de la première ligne visible s'épinglent du plus externe
 * au plus interne, la lecture descend dans sa fenêtre bornée, le cap
 * tient à trois en-têtes. Les bornes y vivent en paires (en-tête,
 * fin) sur une table plate — le lexeur n'y a rien à voir.
 */
public class StickyLinesTest {

    /** Les en-têtes épinglés éprouvés. */
    private final StickyLines sticky = new StickyLines();

    /** Des bornes plates : chaque paire ouvre à la ligne et couvre
     * jusqu'à sa fin. */
    private static FoldBounds bounds(final int... pairs) {
        return new FoldBounds() {
            @Override
            public boolean foldStartsAt(int line) {
                for (int at = 0; at < pairs.length; at += 2) {
                    if (pairs[at] == line) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public int foldEndLine(int header) {
                for (int at = 0; at < pairs.length; at += 2) {
                    if (pairs[at] == header) {
                        return pairs[at + 1];
                    }
                }
                return header;
            }
        };
    }

    /** Le bloc fini ne couvre plus : la chaîne s'arrête au parent. */
    @Test
    public void nestedChainPinsOutermostFirst() {
        sticky.update(40, bounds(0, 99, 10, 50), 100, line -> false);
        assertEquals(2, sticky.count());
        assertEquals(0, sticky.header(0));
        assertEquals(10, sticky.header(1));
        assertEquals(40, sticky.servedLine());
    }

    /** Le bloc fini ne couvre plus : seul le parent s'épingle. */
    @Test
    public void endedBlockDoesNotPin() {
        sticky.update(40, bounds(0, 99, 10, 19), 100, line -> false);
        assertEquals(1, sticky.count());
        assertEquals(0, sticky.header(0));
    }

    /** Le sommet du document n'épingle rien (aucun bloc au-dessus). */
    @Test
    public void topOfDocumentPinsNothing() {
        sticky.update(0, bounds(0, 99), 100, line -> false);
        assertEquals(0, sticky.count());
        sticky.update(1, null, 100, line -> false);
        assertEquals(0, sticky.count());
    }

    /** La fenêtre borne la lecture : l'en-tête au-delà ne s'épingle
     * pas, celui dedans s'épingle (la fenêtre couvre le hors normes
     * de la référence : 52 004 lignes). */
    @Test
    public void scanWindowBoundsTheChain() {
        sticky.update(70000, bounds(0, 99999), 100000, line -> false);
        assertEquals("l'en-tête au-delà de la fenêtre ne s'épingle pas",
                0, sticky.count());
        sticky.update(65536, bounds(0, 99999), 100000, line -> false);
        assertEquals("l'en-tête dans la fenêtre s'épingle",
                1, sticky.count());
        assertEquals(0, sticky.header(0));
    }

    /** La chaîne tenue se ressert sans re-balayer : le défilement
     * DANS le pli le plus interne ne paie que quelques lectures, le
     * balayage ne repart qu'à sa sortie. */
    @Test
    public void heldChainServesWithoutRescan() {
        int[] probes = {0};
        FoldBounds counted = new FoldBounds() {
            @Override
            public boolean foldStartsAt(int line) {
                probes[0]++;
                return line == 0 || line == 10;
            }

            @Override
            public int foldEndLine(int header) {
                return header == 0 ? 99 : 50;
            }
        };
        sticky.update(40, counted, 100, line -> false);
        assertEquals(2, sticky.count());
        int afterScan = probes[0];
        sticky.update(45, counted, 100, line -> false);
        assertEquals("la chaîne tenue se ressert", 2, sticky.count());
        assertEquals(0, sticky.header(0));
        assertEquals(10, sticky.header(1));
        assertTrue("la relecture tient en quelques lectures ("
                + (probes[0] - afterScan) + ")",
                probes[0] - afterScan <= 5);
    }

    /** Le cap tient : au plus trois en-têtes, les plus internes
     * gagnent. */
    @Test
    public void capKeepsInnermostThree() {
        sticky.update(35, bounds(0, 99, 10, 50, 20, 40, 30, 35), 100,
                line -> false);
        assertEquals(StickyLines.MAX_PINNED, sticky.count());
        assertEquals(10, sticky.header(0));
        assertEquals(20, sticky.header(1));
        assertEquals(30, sticky.header(2));
    }

    /** L'en-tête caché par un pli replié ne s'épingle pas (un bloc
     * replié cache sa descendance — la première ligne visible n'y
     * vit jamais). */
    @Test
    public void hiddenHeaderDoesNotPin() {
        sticky.update(40, bounds(0, 99, 10, 50), 100, line -> line == 10);
        assertEquals(1, sticky.count());
        assertEquals(0, sticky.header(0));
    }

    /** La chaîne VIDE garde -1 (rapport appareil du 2026-12-09 :
     *  `IndexOutOfBoundsException: Index -1 out of bounds for
     *  length 0` — le doigt levé dans le bandeau SANS en-tête
     *  fabriquait l'indice -1 ; le header() hors bornes rend -1,
     *  la vue ne jette plus jamais). */
    @Test
    public void emptyChainGuardsOutOfBoundsHeader() {
        sticky.update(5, null, 10, line -> false);
        assertEquals(0, sticky.count());
        assertEquals(-1, sticky.header(0));
        assertEquals(-1, sticky.header(-1));
        assertEquals(-1, sticky.header(99));
    }
}
