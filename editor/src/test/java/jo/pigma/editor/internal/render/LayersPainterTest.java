package jo.pigma.editor.internal.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Les parties pures du peintre des couches (JVM, sans canevas) : la
 * couleur de l'âme ondulée suit la sévérité du protocole (l'erreur
 * en rouge, l'avertissement en ambre, l'information en bleu discret,
 * l'inconnu en gris neutre) — le contrat que les scénarios de
 * rendu du harnais lisent à la trame.
 */
public final class LayersPainterTest {

    /**
     * La sévérité du protocole dit sa couleur : chaque niveau nomme
     * la sienne, le niveau inconnu retombe au neutre (jamais une
     * couleur qui crierait une gravité qu'il n'a pas).
     */
    @Test
    public void severityNamesItsSquiggleColor() {
        assertEquals(0xFFFF3B30, LayersPainter.squiggleColorOf(1));
        assertEquals(0xFFFF9500, LayersPainter.squiggleColorOf(2));
        assertEquals(0xFF007AFF, LayersPainter.squiggleColorOf(3));
        assertEquals(0xFF8E8E93, LayersPainter.squiggleColorOf(4));
        assertEquals(0xFF8E8E93, LayersPainter.squiggleColorOf(0));
        assertEquals(0xFF8E8E93, LayersPainter.squiggleColorOf(-1));
    }
}
