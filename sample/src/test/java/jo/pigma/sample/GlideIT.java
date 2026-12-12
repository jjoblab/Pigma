package jo.pigma.sample;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;

import java.util.Random;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LA GLISSADE DU DOIGT (chantier 161, le terrain du jour trois : «
 * Pigma manque fluidité, parfois quand je fais scroller je ressens
 * des lags ») : le balayage qui lâche CONTINUE — l'inertie de la
 * référence (OverScroller + computeScroll rebouclé au vsync). Avant
 * le chantier, le défilement s'arrêtait NET au lever du doigt.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class GlideIT {

    /** Un document long : deux mille lignes, il y a de quoi glisser. */
    private static String longDocument() {
        Random random = new Random(11);
        StringBuilder builder = new StringBuilder();
        for (int line = 0; line < 2000; line++) {
            builder.append("ligne ").append(line).append(" ");
            builder.append((char) ('a' + random.nextInt(26)));
            builder.append('\n');
        }
        return builder.toString();
    }

    /** La vue mesurée, disposée, dessinée — le parcours réel. */
    private EditorView prepared() {
        Activity activity = Robolectric.setupActivity(MainActivity.class);
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1920,
                        android.view.View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 1080, 1920);
        return view;
    }

    private void draw(EditorView view) {
        Bitmap surface = Bitmap.createBitmap(1080, 1920,
                Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(surface));
    }

    /**
     * LE BALAYAGE QUI LÂCHE CONTINUE : un geste rapide vers le haut
     * (le texte monte), le doigt lève — la glissade d'inertie porte
     * le défilement AU-DELÀ de la dernière position du doigt.
     */
    @Test
    public void fastSwipeKeepsScrollingAfterTheFingerLeaves() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, longDocument());
        draw(view);
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        // LE GESTE : descente au milieu, montée rapide (huit
        // échantillons de 16 ms, 160 px chacun — 10 000 px/s), relâcher
        long down = SystemClock.uptimeMillis();
        view.dispatchTouchEvent(MotionEvent.obtain(
                down, down, MotionEvent.ACTION_DOWN, 540f, 1500f, 0));
        long at = down;
        for (int step = 1; step <= 8; step++) {
            at += 16;
            view.dispatchTouchEvent(MotionEvent.obtain(
                    down, at, MotionEvent.ACTION_MOVE,
                    540f, 1500f - 160f * step, 0));
        }
        view.dispatchTouchEvent(MotionEvent.obtain(
                down, at + 16, MotionEvent.ACTION_UP, 540f, 1500f - 160f * 8, 0));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        draw(view);
        float atRelease = scrollOf(view);
        // LA GLISSADE : les trames suivantes portent l'inertie — le
        // temps y avance (16 ms par trame, le pas du vsync), le
        // défilement AVANCE sans aucun doigt
        float furthest = atRelease;
        for (int frame = 0; frame < 300; frame++) {
            org.robolectric.Shadows.shadowOf(
                    android.os.Looper.getMainLooper()).idleFor(
                    16, java.util.concurrent.TimeUnit.MILLISECONDS);
            view.computeScroll();
            furthest = Math.max(furthest, scrollOf(view));
        }
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        assertTrue("la glissade a porté au-delà du relâcher ("
                        + atRelease + " → " + furthest + ")",
                furthest > atRelease + 100.0f);
        // LE CONTACT NEUF TUE LA GLISSADE (le doigt reprend la main)
        long stop = SystemClock.uptimeMillis() + 1000;
        view.dispatchTouchEvent(MotionEvent.obtain(
                stop, stop, MotionEvent.ACTION_DOWN, 540f, 500f, 0));
        float afterStop = scrollOf(view);
        view.computeScroll();
        assertTrue("le contact neuf a figé le défilement",
                scrollOf(view) == afterStop);
    }

    /** La position de défilement courante (l'API publique y suffit). */
    private float scrollOf(EditorView view) {
        return view.scrollY();
    }
}
