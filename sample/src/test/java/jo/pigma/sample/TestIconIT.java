package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import android.os.Looper;

import jo.pigma.editor.EditorView;

/**
 * LA FLÈCHE D'EXÉCUTION DES TESTS SUR LE VRAI CADRE : l'onglet Tests
 * ouvre son document, l'annotation de test y porte la flèche à la
 * colonne des icônes (la preuve s'y lit AUX PIXELS — le vert de
 * l'exécution, l'angle du triangle), le tap à la colonne dit SA
 * ligne à l'hôte (l'hôte seul exécute — Pigma décore), la ligne sans
 * annotation ne dit rien.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class TestIconIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        editor = findEditor(activity.findViewById(android.R.id.content));
        assertTrue(editor != null);
        editor.measure(
                View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
    }

    /** La flèche vit à la colonne, le tap dit sa ligne, la ligne sans test se tait. */
    @Test
    public void theRunArrowTakesItsLine() {
        MainActivity screen = (MainActivity) activity;
        // l'onglet Tests ouvre son document (le dernier de la rangée)
        screen.tabLayout().getTabAt(screen.testsTabIndex()).select();
        idle();
        frame();
        idle();
        frame();
        idle();
        // la ligne du premier @Test : l'annotation s'y lit au tampon
        int testLine = -1;
        for (int line = 0; line < editor.getBuffer().getLineCount(); line++) {
            String text = editor.getBuffer().getText(
                    editor.getBuffer().getLineStart(line),
                    editor.getBuffer().getLineEnd(line)).toString().strip();
            if (text.startsWith("@Test")) {
                testLine = line;
                break;
            }
        }
        assertTrue("une annotation de test vit dans la démo (pré-requis)",
                testLine >= 0);
        // la preuve aux pixels : la flèche peint sa colonne à la ligne
        // de l'annotation (la colonne sans glyphe reste le panneau nu)
        int ink = iconInk(testLine, 0);
        assertTrue("la flèche d'exécution vit à la colonne ("
                + ink + " pixels)", ink >= 3);
        // l'écouteur d'essai y enregistre sa ligne (le sien du sample
        // y cède — l'essai écoute lui-même)
        AtomicInteger heard = new AtomicInteger(-1);
        editor.setTestLineListener(heard::set);
        tap(12.0f, lineMiddle(testLine));
        assertEquals("la flèche dit sa ligne à l'hôte", testLine, heard.get());
        // la ligne sans annotation ne dit rien (le package n'est pas
        // un test)
        tap(12.0f, lineMiddle(0));
        assertEquals("la ligne sans test se tait", testLine, heard.get());
    }

    /** Le milieu vertical d'une ligne (px écran). */
    private float lineMiddle(int line) {
        return editor.getPaddingTop() + line * editor.lineHeight()
                + editor.lineHeight() / 2.0f;
    }

    /**
     * L'encre de la colonne des icônes à une ligne : les pixels qui
     * diffèrent du panneau nu (la même colonne à une ligne sans
     * glyphe — le fond du panneau y vit, la flèche n'y est pas).
     *
     * @param line      la ligne éprouvée
     * @param plainLine la ligne sans glyphe (la référence du panneau)
     * @return le compte de pixels distincts de la colonne
     */
    private int iconInk(int line, int plainLine) {
        int y1 = (int) (editor.getPaddingTop()
                + line * editor.lineHeight()) + 6;
        int y2 = y1 + (int) editor.lineHeight() - 12;
        int plainY = (int) (editor.getPaddingTop()
                + plainLine * editor.lineHeight()) + 6;
        int diffs = 0;
        for (int y = y1; y <= y2; y++) {
            for (int x = 4; x <= 20; x++) {
                if (surface.getPixel(x, y) != surface.getPixel(x, plainY)) {
                    diffs++;
                }
            }
        }
        return diffs;
    }

    /** Dessine une trame sur le vrai canevas. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Vide la file du fil d'interface (les différés y courent). */
    private void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /** Un contact court : pose et lève. */
    private void tap(float x, float y) {
        editor.dispatchTouchEvent(MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(MotionEvent.obtain(
                SystemClock.uptimeMillis(),
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_UP, x, y, 0));
    }

    private static EditorView findEditor(View root) {
        if (root instanceof EditorView) {
            return (EditorView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int at = 0; at < group.getChildCount(); at++) {
                EditorView found = findEditor(group.getChildAt(at));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
