package jo.pigma.editor.internal.diag;

import java.util.function.Supplier;

import org.junit.Test;

import jo.pigma.editor.render.LinePlan;
import jo.pigma.editor.render.RenderCache.PlanBaker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

/**
 * L'odomètre des trames : l'ouverture remet la part moteur à zéro,
 * le temps moteur s'accumule pendant la trame, la clôture retient la
 * dernière et la pire (durée, part moteur, mémoire rendue — gardée
 * hors pointe), la remise à zéro efface l'attribution seule, et le
 * cache des plans que l'odomètre tient compte comme la trame le sert
 * (cuissons, reprises, passages rapides — le relevé est cumulatif
 * depuis la construction).
 */
public class FrameOdometerTest {

    /** Compteur de cuissons observable par le test. */
    private int baked;

    /** La cuisson fabrique un plan reconnaissable. */
    private final PlanBaker<LinePlan> baker = (line, stamp, content) -> {
        baked++;
        return new LinePlan(new String[] {content.toString()},
                new int[] {0xFFFFFFFF}, new int[] {0},
                new float[] {0.0f}, new boolean[] {false});
    };

    /** Le fournisseur paresseux du texte d'une ligne. */
    private final Supplier<CharSequence> content = () -> "return;";

    /**
     * La trame entière : l'ouverture, le temps moteur, la clôture — la
     * dernière se lit, la pire avec son attribution, le compteur avance.
     */
    @Test
    public void theFrameClosesWithWorstAttribution() {
        FrameOdometer odometer = new FrameOdometer(8);
        odometer.beginFrame();
        odometer.addEngineNanos(1_000_000L);
        odometer.endFrame(5_000_000L);
        assertEquals(5_000_000L, odometer.odometer().lastFrameNanos());
        assertEquals(1_000_000L, odometer.odometer().lastFrameEngineNanos());
        assertEquals(5_000_000L, odometer.odometer().worstFrameNanos());
        assertEquals(1_000_000L, odometer.odometer().worstFrameEngineNanos());
        assertEquals(1L, odometer.odometer().frameCount());

        // la trame suivante ouvre à part moteur nulle : la lecture de
        // la dernière ne ment pas sur la trame qui la porte
        odometer.beginFrame();
        assertEquals(0L, odometer.odometer().lastFrameEngineNanos());
        odometer.endFrame(2_000_000L);
        // la pire ne descend pas : la pointe reste la pire, la
        // dernière la remplace
        assertEquals(5_000_000L, odometer.odometer().worstFrameNanos());
        assertEquals(1_000_000L, odometer.odometer().worstFrameEngineNanos());
        assertEquals(2_000_000L, odometer.odometer().lastFrameNanos());
        assertEquals(2L, odometer.odometer().frameCount());
    }

    /**
     * La remise à zéro efface la pire et son attribution : les pointes
     * repartent au changement de contexte, le compteur demeure.
     */
    @Test
    public void theWorstResetKeepsTheCount() {
        FrameOdometer odometer = new FrameOdometer(8);
        odometer.beginFrame();
        odometer.endFrame(9_000_000L);
        odometer.resetWorstFrame();
        assertEquals(0L, odometer.odometer().worstFrameNanos());
        assertEquals(0L, odometer.odometer().worstFrameEngineNanos());
        assertEquals(0L, odometer.odometer().worstFrameMemoryDelta());
        assertEquals(1L, odometer.odometer().frameCount());
        odometer.beginFrame();
        odometer.endFrame(4_000_000L);
        assertEquals(4_000_000L, odometer.odometer().worstFrameNanos());
    }

    /**
     * La mémoire rendue de la pire ne se relit que sur une pointe : la
     * trame qui ne bat pas la pire garde le relevé de la pire, la
     * mémoire de la pire n'est pas celle d'une trame ordinaire.
     */
    @Test
    public void theWorstMemoryStaysUnreadOutsidePeaks() {
        FrameOdometer odometer = new FrameOdometer(8);
        // aucune trame : aucun relevé
        assertEquals(0L, odometer.odometer().worstFrameMemoryDelta());
        // la première trame bat la pire nulle : le relevé naît
        odometer.beginFrame();
        odometer.endFrame(5_000_000L);
        // la trame suivante ne bat pas la pire : le relevé demeure
        odometer.beginFrame();
        odometer.endFrame(1_000_000L);
        assertEquals(0L, odometer.odometer().lastFrameEngineNanos());
        // et la remise à zéro l'efface
        odometer.resetWorstFrame();
        assertEquals(0L, odometer.odometer().worstFrameMemoryDelta());
    }

    /**
     * Le cache des plans tenu par l'odomètre : le chemin rapide sert
     * la même instance, la reprise par contenu partage, l'invalidation
     * recuit — les compteurs suivent chaque passage.
     */
    @Test
    public void theOdometerServesThePlansItCounts() {
        FrameOdometer odometer = new FrameOdometer(8);
        Object stamp = new Object();
        LinePlan first = odometer.frame(0, stamp, "", content, baker);
        // la cuisson première
        assertEquals(1, baked);
        assertEquals(1L, odometer.odometer().renderCacheBakes());
        // le chemin rapide : même entrée, même plan, aucune lecture
        assertSame(first, odometer.frame(0, stamp, "", content, baker));
        assertEquals(1L, odometer.odometer().renderCacheSlotHits());
        // la reprise par contenu : une autre entrée, le même texte
        LinePlan reused = odometer.frame(1, new Object(), "", content, baker);
        assertSame(first, reused);
        assertEquals(1L, odometer.odometer().renderCacheKeyHits());
        // l'invalidation : les plans recuisent à la demande, les
        // compteurs demeurent (le relevé est cumulatif)
        odometer.invalidatePlans();
        LinePlan recooked = odometer.frame(0, stamp, "", content, baker);
        assertNotSame(first, recooked);
        assertEquals(2, baked);
        assertEquals(2L, odometer.odometer().renderCacheBakes());
        assertEquals(1L, odometer.odometer().renderCacheKeyHits());
        assertEquals(1L, odometer.odometer().renderCacheSlotHits());
    }
}
