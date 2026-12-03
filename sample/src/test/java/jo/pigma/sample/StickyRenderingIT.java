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

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * LE BANDEAU ÉPINGLÉ (le « sticky line ») à la trame réelle (mode
 * graphique NATIF) : pendant le défilement, les blocs englobants de
 * la première ligne visible s'épinglent au sommet — la chaîne se
 * lit aux faits : le dernier rang porte le pli le plus interne, le
 * filet vit à son bas, le texte épinglé y porte son encre, le tap
 * du bandeau ramène l'en-tête à SA place, le retrait de l'hôte
 * éteint le bandeau.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class StickyRenderingIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

    /**
     * L'écran de démonstration se construit, la vue respire, le gros
     * fichier Java s'y ouvre (le défilement y vit), la première trame
     * se paie.
     */
    private void arrive() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        editor = findEditor(root);
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        editor.setLanguage(Languages.JAVA, DemoTexts.hugeFile("JAVA"));
        editor.awaitBackgroundFill(20_000L);
        editor.setSelection(0, 0);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
        frame();
    }

    /** Dessine une trame fraîche sur le vrai canevas natif. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Un contact court : pose et lève. */
    private void tap(float x, float y) {
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, x, y, 0));
    }

    /**
     * Le pli englobant le plus interne de la première ligne visible —
     * la vérité de la structure, lue comme la vue la lit.
     */
    private int innermostEnclosingFold(int first) {
        for (int header = first - 1; header >= 0; header--) {
            if (editor.getStructureDocument().foldStartsAt(header)
                    && editor.getStructureDocument().foldEndLine(header)
                    >= first) {
                return header;
            }
        }
        return -1;
    }

    /** L'encre d'un rang du bandeau : les pixels encrés du rang. */
    private int bandInk(int row, int background) {
        int y1 = (int) (editor.getPaddingTop()
                + row * editor.lineHeight()) + 1;
        int y2 = y1 + 22;
        int x1 = (int) editor.getPaddingLeft();
        int x2 = x1 + 40 * (int) editor.charWidth();
        int ink = 0;
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                if (surface.getPixel(x, y) != background) {
                    ink++;
                }
            }
        }
        return ink;
    }

    /**
     * LA CHAÎNE S'ÉPINGLE, LE BANDEAU SE PEINT : le défilement profond
     * pose les en-têtes englobants au sommet — le dernier rang porte
     * le pli le plus interne, le filet vit à son bas, le texte y
     * porte son encre. L'atterrissage se choisit à la STRUCTURE : le
     * gros fichier de la démo vit en blocs auto-contenus (une classe
     * de quinze lignes par bloc), la première ligne visible se pose
     * DANS un pli (le centrage du caret s'y mesure d'abord).
     */
    @Test
    public void stickyBandPinsWhileScrolling() {
        arrive();
        // le centrage du caret se mesure : l'écart entre la ligne du
        // caret et la première ligne visible qu'il révèle
        editor.caretTo(editor.getBuffer().length() * 3 / 4);
        frame();
        int centering = editor.getBuffer().lineOfOffset(
                editor.getCaretOffset()) - editor.firstVisibleLine();
        // l'atterrissage : un pli profond au corps épais (la classe
        // du bloc porte au moins six lignes), la fenêtre s'y pose
        // DEUX lignes sous son en-tête
        int header = -1;
        for (int line = 30000; line < 40000; line++) {
            if (editor.getStructureDocument().foldStartsAt(line)
                    && editor.getStructureDocument().foldEndLine(line)
                    >= line + 6) {
                header = line;
                break;
            }
        }
        assertTrue("un pli profond au corps épais existe (pré-requis)",
                header >= 0);
        editor.caretTo(editor.getBuffer().getLineStart(header + 2 + centering));
        frame();
        editor.awaitBackgroundFill(20_000L);
        frame();
        assertTrue("la fenêtre a défilé (pré-requis)",
                editor.scrollY() > 0.0f);
        int count = editor.stickyLineCount();
        assertTrue("des en-têtes s'épinglent (" + count + ")", count >= 1);
        int first = editor.firstVisibleLine();
        int inner = innermostEnclosingFold(first);
        assertTrue("un pli englobant existe (pré-requis)", inner >= 0);
        assertEquals("le dernier rang épingle le pli le plus interne",
                inner, editor.stickyLine(count - 1));
        // LE FILET vit au bas du bandeau : le fond couvre, le filet
        // borde, le dessous redevient le panneau
        float bandBottom = editor.stickyBandBottom();
        assertTrue("le bandeau vit", bandBottom > editor.getPaddingTop());
        int plain = surface.getPixel(5, (int) editor.getPaddingTop() + 2);
        int filet = surface.getPixel(5, (int) bandBottom - 1);
        int below = surface.getPixel(5, (int) bandBottom + 6);
        assertTrue("le filet du bandeau vit à son bas", filet != plain);
        assertEquals("le dessous du filet redevient le panneau", plain, below);
        // LE TEXTE ÉPINGLÉ porte son encre au dernier rang
        int ink = bandInk(count - 1, plain);
        assertTrue("l'en-tête épinglé porte son texte (" + ink + " pixels)",
                ink >= 3);
        // LE TAP DU BANDEAU ramène l'en-tête de SA rangée à SA place
        int outer = editor.stickyLine(0);
        tap(editor.getPaddingLeft() + 20.0f,
                editor.getPaddingTop() + editor.lineHeight() / 2.0f);
        frame();
        assertEquals("le tap du bandeau ramène l'en-tête externe à sa place",
                outer, editor.firstVisibleLine());
        // LE RETRAIT DE L'HÔTE éteint le bandeau
        editor.setStickyLinesShown(false);
        frame();
        assertEquals("le bandeau retiré n'épingle plus rien", 0,
                editor.stickyLineCount());
    }

    private static EditorView findEditor(android.view.View view) {
        if (view instanceof EditorView found) {
            return found;
        }
        if (view instanceof ViewGroup group) {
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
