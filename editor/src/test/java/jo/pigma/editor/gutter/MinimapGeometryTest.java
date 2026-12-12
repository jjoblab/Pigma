package jo.pigma.editor.gutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import jo.pigma.editor.folding.FoldBounds;

/**
 * La géométrie PURE de la réglette : le trajet du pouce mappe TOUT
 * le défilement (et son inverse le démappe — le glissé du pouce s'y
 * convertit en fenêtre), le seuil de mérite se lit au multiple de
 * l'écran, et les graduations se lisent aux bornes de plis (le
 * premier niveau dit le TYPE, la suite le MEMBRE — la pile des plis
 * ouverts y compte les niveaux). La preuve s'y écrit SANS le
 * canevas.
 */
public class MinimapGeometryTest {

    /** Le pouce au sommet du rail dit la fenêtre au sommet du document. */
    @Test
    public void thumbTopMapsTheWholeScroll() {
        float track = 500.0f;
        float thumb = 44.0f;
        // le voyage du pouce : le rail moins la poignée
        assertEquals(0.0f, Minimap.thumbTopFor(track, thumb, 0.0f, 1000.0f), 0.0f);
        assertEquals(track - thumb,
                Minimap.thumbTopFor(track, thumb, 1000.0f, 1000.0f), 0.0f);
        // la moitié du défilement dit la moitié du voyage
        assertEquals((track - thumb) / 2.0f,
                Minimap.thumbTopFor(track, thumb, 500.0f, 1000.0f), 0.5f);
        // les débords se bornent (le pouce ne quitte jamais le rail)
        assertEquals(0.0f, Minimap.thumbTopFor(track, thumb, -50.0f, 1000.0f), 0.0f);
        assertEquals(track - thumb,
                Minimap.thumbTopFor(track, thumb, 5000.0f, 1000.0f), 0.0f);
        // sans voyage (le rail porte à peine la poignée) ou sans
        // défilement : le pouce reste au sommet
        assertEquals(0.0f, Minimap.thumbTopFor(thumb, thumb, 500.0f, 1000.0f), 0.0f);
        assertEquals(0.0f, Minimap.thumbTopFor(track, thumb, 500.0f, 0.0f), 0.0f);
    }

    /** Le défilement d'un pouce tenu : l'inverse du mapping du haut. */
    @Test
    public void scrollForThumbInvertsTheMapping() {
        float track = 500.0f;
        float thumb = 44.0f;
        for (float ratio : new float[] {0.0f, 0.25f, 0.5f, 0.75f, 1.0f}) {
            float scroll = 1000.0f * ratio;
            float top = Minimap.thumbTopFor(track, thumb, scroll, 1000.0f);
            assertEquals(scroll,
                    Minimap.scrollForThumb(top, track, thumb, 1000.0f), 0.01f);
        }
        // les débords se bornent (la fenêtre ne quitte jamais le document)
        assertEquals(0.0f, Minimap.scrollForThumb(-30.0f, track, thumb, 1000.0f), 0.0f);
        assertEquals(1000.0f,
                Minimap.scrollForThumb(track, track, thumb, 1000.0f), 0.0f);
    }

    /** Un document plus court qu'une fois et demie l'écran ne mérite pas la réglette. */
    @Test
    public void shortDocumentsDoNotWorthTheBand() {
        assertFalse(Minimap.worthShowing(1000.0f, 1000.0f));
        assertFalse(Minimap.worthShowing(1400.0f, 1000.0f));
        assertTrue(Minimap.worthShowing(1500.0f, 1000.0f));
        assertFalse(Minimap.worthShowing(2000.0f, 0.0f));
    }

    /** Les graduations : le premier niveau dit le type, la suite le membre. */
    @Test
    public void ticksReadTheNestingLevels() {
        Set<Integer> headers = new HashSet<>(List.of(2, 4, 7, 11));
        FoldBounds bounds = new FoldBounds() {
            @Override
            public boolean foldStartsAt(int line) {
                return headers.contains(line);
            }

            @Override
            public int foldEndLine(int header) {
                switch (header) {
                    case 2: return 9;
                    case 4: return 6;
                    case 7: return 8;
                    case 11: return 14;
                    default: return -1;
                }
            }
        };
        List<Minimap.Tick> ticks = Minimap.ticksOf(bounds, 15);
        assertEquals(4, ticks.size());
        // la classe au sommet : niveau zéro, le type
        assertEquals(2, ticks.get(0).line());
        assertEquals(9, ticks.get(0).endLine());
        assertEquals(0, ticks.get(0).level());
        assertTrue(ticks.get(0).isType());
        // ses méthodes : le premier niveau, les membres
        assertEquals(4, ticks.get(1).line());
        assertEquals(1, ticks.get(1).level());
        assertFalse(ticks.get(1).isType());
        assertEquals(7, ticks.get(2).line());
        assertEquals(1, ticks.get(2).level());
        // la classe suivante (hors la première) : niveau zéro de nouveau
        assertEquals(11, ticks.get(3).line());
        assertEquals(0, ticks.get(3).level());
        assertTrue(ticks.get(3).isType());
        // sans bornes ni lignes : rien
        assertTrue(Minimap.ticksOf(null, 15).isEmpty());
        assertTrue(Minimap.ticksOf(bounds, 0).isEmpty());
    }
}
