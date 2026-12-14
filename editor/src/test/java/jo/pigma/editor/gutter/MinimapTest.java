package jo.pigma.editor.gutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * LA BARRE DES PASTILLES à l'éprouve : les deux pastilles vivent
 * CÔTE À CÔTE, ENTIÈREMENT dans la vue (le défaut du terrain : la
 * paire de 60 dip se calait dans la bande de 28 — le dessin
 * débordait à gauche sur le texte), la zone tactile prend LA MÊME
 * géométrie que le dessin (le rectangle de la barre, ses moitiés),
 * la réglette vit dessous dans sa bande étroite. La densité y
 * vaut UN : chaque valeur se lit en dip.
 */
public class MinimapTest {

    /** La réglette avec ses actions branchées. */
    private static Minimap wired() {
        Minimap minimap = new Minimap(1.0f);
        minimap.setUndoRedoActions(new Minimap.UndoRedoActions() {
            @Override
            public boolean canUndo() {
                return true;
            }

            @Override
            public boolean canRedo() {
                return true;
            }

            @Override
            public void undo() {
            }

            @Override
            public void redo() {
            }
        });
        return minimap;
    }

    @Test
    public void laBarrePorteLesDeuxPastillesSansDebord() {
        Minimap minimap = wired();
        // la barre : deux pastilles de 28, l'écart de 4, les marges
        // de 4 — 68 dip
        assertEquals(68.0f, minimap.barWidth(), 0.01f);
        // ancrée au coin : elle vit ENTIÈREMENT dans la vue
        float view = 360.0f;
        assertEquals(292.0f, minimap.barLeft(view), 0.01f);
        assertTrue("la barre vit dans la vue",
                minimap.barLeft(view) + minimap.barWidth() <= view + 0.01f);
        // la barre est PLUS LARGE que la bande de la réglette
        assertTrue(minimap.barWidth() > minimap.width());
    }

    @Test
    public void laZoneTactileSuitLeTrace() {
        Minimap minimap = wired();
        float view = 360.0f;
        // LE SYMPTÔME : les zones se coupaient en moitiés de 14 dip
        // dans la bande étroite — décalées du dessin. Ici : chaque
        // pastille dessinée vit dans SA moitié
        // — la première pastille dessinée occupe [296, 324]
        assertEquals(0, minimap.buttonAt(300.0f, 28.0f, view));
        assertEquals(0, minimap.buttonAt(315.0f, 5.0f, view));
        assertEquals(0, minimap.buttonAt(324.0f, 50.0f, view));
        // — la seconde occupe [328, 356]
        assertEquals(1, minimap.buttonAt(340.0f, 28.0f, view));
        assertEquals(1, minimap.buttonAt(330.0f, 5.0f, view));
        // — la frontière vit au milieu de la barre (326)
        assertEquals(0, minimap.buttonAt(325.0f, 28.0f, view));
        assertEquals(1, minimap.buttonAt(327.0f, 28.0f, view));
    }

    @Test
    public void horsBarreLaZoneSeTait() {
        Minimap minimap = wired();
        float view = 360.0f;
        // sous la barre : la réglette ne prend pas le tap
        assertEquals(-1, minimap.buttonAt(340.0f, 60.0f, view));
        // à gauche de la barre : le texte garde son tap
        assertEquals(-1, minimap.buttonAt(280.0f, 28.0f, view));
        // hors de la vue
        assertEquals(-1, minimap.buttonAt(370.0f, 28.0f, view));
        assertEquals(-1, minimap.buttonAt(340.0f, -1.0f, view));
    }

    @Test
    public void sansActionsLaBarreSeTait() {
        Minimap minimap = new Minimap(1.0f);
        assertEquals(0.0f, minimap.barHeight(), 0.01f);
        assertEquals(-1, minimap.buttonAt(340.0f, 10.0f, 360.0f));
        // sans barre, la réglette ne prend que sa respiration de tête
        assertEquals(6.0f, minimap.trackTop(), 0.01f);
    }

    @Test
    public void laRegletteVitSousLaBarreDansSaBande() {
        Minimap minimap = wired();
        // la barre coiffe, la réglette respire dessous
        assertTrue(minimap.trackTop() > minimap.barHeight());
        // la hauteur de la réglette rend la barre
        float view = 400.0f;
        assertTrue(minimap.trackHeight(view) < view - minimap.barHeight());
    }
}
