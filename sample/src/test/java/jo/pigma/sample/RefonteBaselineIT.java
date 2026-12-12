package jo.pigma.sample;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LES MESURES DE RÉFÉRENCE de la refonte du sample (phase 0 du plan) :
 * imprimées, JAMAIS attendues — elles dépendent de la machine, le
 * critère 6 du plan (« pas de régression ») se lira en REJOUANT ce
 * banc après chaque phase et en comparant la ligne « MESURE » au
 * tableau de {@code docs/refonte/phase-0.md}. Deux lectures :
 *
 * <p>(a) le DÉMARRAGE de l'écran de démonstration — la construction
 * de l'activité puis la première trame payée au vrai canevas natif
 * (proxy machine du démarrage à froid : l'appareil relève le sien au
 * panneau, ces nombres gardent le régime) ;</p>
 *
 * <p>(b) l'OUVERTURE DU HORS NORMES (52 004 lignes) — la pose du
 * document, son remplissage de fond, la trame qui suit le fond
 * (le pire de frappe y demeurera mesuré par le panneau appareil).</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class RefonteBaselineIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

    /**
     * LE DÉMARRAGE : l'écran se construit (chronométré), la vue
     * respire, la première trame se paie, le fond remplit la démo
     * Java — le tableau de la phase 0 y prend sa première colonne.
     */
    @Test
    public void printDemoScreenBaseline() {
        long begin = System.nanoTime();
        Activity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        long constructionMs = (System.nanoTime() - begin) / 1_000_000L;
        arriveOn(activity);
        // la première trame : AVANT le remplissage du fond (le vrai
        // chemin à froid — la fenêtre visible seule se colore)
        long firstFrameNanos = frame();
        editor.awaitBackgroundFill(20_000L);
        System.out.printf(
                "MESURE refonte-0 démarrage : écran construit %d ms, "
                        + "première trame %.2f ms (moteur %.2f ms), "
                        + "fond de la démo %.1f ms%n",
                constructionMs,
                firstFrameNanos / 1_000_000.0,
                editor.odometer().lastFrameEngineNanos() / 1_000_000.0,
                editor.backgroundFillNanos() / 1_000_000.0);
        assertTrue("la première trame se paie", firstFrameNanos > 0);
    }

    /**
     * L'OUVERTURE DU HORS NORMES : le document de 52 004 lignes se
     * pose (chronométré), le fond remplit TOUT, la trame qui suit se
     * paie au vrai canevas — la base que le critère 6 compare.
     */
    @Test
    public void printHugeFileBaseline() {
        arriveOn(Robolectric.buildActivity(MainActivity.class).setup().get());
        String huge = DemoTexts.hugeFile();
        long begin = System.nanoTime();
        editor.openDocument(Languages.JAVA, huge, "Hors normes", null);
        long openingMs = (System.nanoTime() - begin) / 1_000_000L;
        assertEquals("le hors normes porte ses 52 004 lignes",
                52_004, editor.getBuffer().getLineCount());
        assertTrue("le fond remplit le hors normes",
                editor.awaitBackgroundFill(60_000L));
        long frameNanos = frame();
        System.out.printf(
                "MESURE refonte-0 hors normes : %d lignes, "
                        + "ouverture %d ms, fond %.1f ms, "
                        + "trame après fond %.2f ms (moteur %.2f ms)%n",
                editor.getBuffer().getLineCount(),
                openingMs,
                editor.backgroundFillNanos() / 1_000_000.0,
                frameNanos / 1_000_000.0,
                editor.odometer().lastFrameEngineNanos() / 1_000_000.0);
        assertTrue("la trame après fond se paie", frameNanos > 0);
    }

    /**
     * L'écran de démonstration se construit, la vue s'y trouve, la
     * surface native s'y prépare (le patron de {@code ReadingsIT}).
     */
    private void arriveOn(Activity activity) {
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        editor = findEditor(root);
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        editor.setSelection(0, 0);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
    }

    /** Dessine une trame fraîche ; rend SA durée en nanosecondes. */
    private long frame() {
        surface.eraseColor(0);
        long begin = System.nanoTime();
        editor.draw(canvas);
        return System.nanoTime() - begin;
    }

    /** La première vue d'éditeur de l'arbre (le patron de ReadingsIT). */
    private static EditorView findEditor(android.view.View view) {
        if (view instanceof EditorView found) {
            return found;
        }
        if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                EditorView found = findEditor(group.getChildAt(index));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
