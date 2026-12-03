package jo.pigma.editor.gutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * La géométrie délimitée des colonnes : les zones voisines ne se
 * touchent jamais — au moins deux points de gouttière respirent
 * entre elles, le champ des numéros tient son budget de quatre
 * glyphes, l'interstice de la barre vit strictement entre le champ
 * et les plis (le défaut du terrain : un numéro à quatre chiffres
 * recouvrait les icônes, l'icône d'aperçu vivait dans le champ).
 */
public class GutterColumnsTest {

    /** Au berceau de la densité unitaire, le dp vaut le pixel. */
    @Test
    public void adjacentColumnsNeverTouchWithNumbers() {
        GutterColumns columns = new GutterColumns(1.0f);
        assertEquals(80.0f, columns.width(true), 0.0f);
        // la colonne des icônes : le centre 12, le côté 18 — la
        // zone [3, 21], la même dans les deux mises en page
        assertEquals(12.0f, columns.iconsCenter(), 0.0f);
        assertEquals(18.0f, columns.iconsSide(), 0.0f);
        float iconsRight = columns.iconsCenter() + columns.iconsSide() / 2.0f;
        // le champ des numéros : son budget de quatre glyphes, deux
        // points d'air au moins avant lui
        assertEquals(27.0f, columns.numbersRight() - columns.numbersFieldLeft(), 0.0f);
        assertTrue("les icônes respirent avant le champ des numéros",
                columns.numbersFieldLeft() - iconsRight >= 2.0f);
        // l'interstice de la barre : strictement entre le champ et
        // les plis, deux points d'air de chaque côté
        float stripeLeft = 2.0f * columns.stripeCenter(true)
                - columns.stripeRight(true);
        assertTrue("la barre respire après le champ des numéros",
                stripeLeft - columns.numbersRight() >= 2.0f);
        float foldsLeft = columns.foldCenter(true) - columns.foldSide() / 2.0f;
        assertTrue("la barre respire avant la colonne des plis",
                foldsLeft - columns.stripeRight(true) >= 2.0f);
        // le centre des plis demeure à 16 dp du filet
        assertEquals(80.0f - 16.0f, columns.foldCenter(true), 0.0f);
    }

    /** Sans numéros, le champ part et rend sa place : les zones restent délimitées. */
    @Test
    public void adjacentColumnsNeverTouchWithoutNumbers() {
        GutterColumns columns = new GutterColumns(1.0f);
        assertEquals(52.0f, columns.width(false), 0.0f);
        float iconsRight = columns.iconsCenter() + columns.iconsSide() / 2.0f;
        float stripeLeft = 2.0f * columns.stripeCenter(false)
                - columns.stripeRight(false);
        assertTrue("les icônes respirent avant l'interstice",
                stripeLeft - iconsRight >= 2.0f);
        float foldsLeft = columns.foldCenter(false) - columns.foldSide() / 2.0f;
        assertTrue("l'interstice respire avant les plis",
                foldsLeft - columns.stripeRight(false) >= 2.0f);
        // l'ancre des plis suit le filet, la colonne des icônes ne bouge pas
        assertEquals(52.0f - 16.0f, columns.foldCenter(false), 0.0f);
        assertEquals(12.0f, columns.iconsCenter(), 0.0f);
        // la zone tactile des marqueurs s'arrête au bord de la zone suivante
        assertEquals(23.0f, columns.markersZoneRight(), 0.0f);
    }

    /** Le pixel suit la densité : la géométrie se rend au berceau de l'écran. */
    @Test
    public void pixelsFollowDensity() {
        GutterColumns columns = new GutterColumns(2.0f);
        assertEquals(160.0f, columns.width(true), 0.0f);
        assertEquals(24.0f, columns.iconsCenter(), 0.0f);
        assertEquals(100.0f, columns.numbersRight(), 0.0f);
        assertEquals(46.0f, columns.markersZoneRight(), 0.0f);
        assertEquals(160.0f - 32.0f, columns.foldCenter(true), 0.0f);
    }
}
