package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import java.time.Duration;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.popups.SelectionBar;
import jo.pigma.syntax.Languages;

/**
 * LA BARRE DE CHANGEMENT et la carte de retour git sur le vrai cadre
 * (le correctif du marqueur git) : la barre vit dans le repère des
 * LIGNES — après défilement (le caret posé au fond du document y fait
 * défiler la fenêtre) et après pincement (le zoom), la barre peinte
 * reste attachée à sa ligne, pas à l'écran ; le doigt dans la zone
 * tactile de la bande ouvre la carte de retour (les anciennes lignes,
 * la restauration), le doigt juste HORS la zone n'ouvre rien.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class GutterChangeBarsIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private android.graphics.Bitmap surface;
    private android.graphics.Canvas canvas;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        editor = findEditor(activity.findViewById(android.R.id.content));
        assertNotNull("la vue d'éditeur vit à l'écran", editor);
        editor.measure(
                View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        surface = android.graphics.Bitmap.createBitmap(VIEW_WIDTH,
                VIEW_HEIGHT, android.graphics.Bitmap.Config.ARGB_8888);
        canvas = new android.graphics.Canvas(surface);
    }

    /** Dessine une trame fraîche. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Vide le looper (les différés de l'analyse). */
    private void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /** La pause de frappe (le différé des barres de changement). */
    private void pause() {
        Shadows.shadowOf(Looper.getMainLooper())
                .idleFor(Duration.ofMillis(600));
    }

    private void tap(float x, float y) {
        editor.dispatchTouchEvent(MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis() + 40L,
                MotionEvent.ACTION_UP, x, y, 0));
    }

    /** Le milieu vertical d'une ligne (px). */
    private float lineCenterY(int line) {
        return editor.getPaddingTop() + (line + 0.5f) * editor.lineHeight();
    }

    /**
     * LA BARRE SUIT LE DÉFILEMENT : une ligne neuve porte sa barre ;
     * la fenêtre défile au fond du document (le caret y va), la
     * barre peinte accompagne SA ligne — la même ordonnée de ligne,
     * pas une ordonnée d'écran clouée. La position peinte se lit au
     * pixel du centre de la bande (le vert de l'ajout au thème clair).
     */
    @Test
    public void theStripeFollowsTheScroll() {
        StringBuilder longDoc = new StringBuilder("class Demo {\n");
        for (int at = 0; at < 1200; at++) {
            longDoc.append("    int valeur").append(at)
                    .append(" = ").append(at).append(";\n");
        }
        longDoc.append("}\n");
        editor.setLanguage(Languages.JAVA, longDoc.toString());
        frame();
        idle();
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        frame();
        editor.setChangeBase(editor.getBuffer().toString());
        int insertion = editor.getBuffer().getLineStart(1);
        editor.setSelection(insertion, insertion);
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        connection.commitText("int neuf = 9;\n", 1);
        pause();
        frame();
        assertTrue("la barre vit à la pause (publication du diff)",
                awaitStretches(1));
        frame();
        // le pixel de la bande : le centre de la colonne de bande
        float stripeX = editor.harnessStripeCenterX();
        int added = surface.getPixel((int) stripeX,
                (int) lineCenterY(1));
        int beside = surface.getPixel((int) stripeX,
                (int) lineCenterY(2));
        assertTrue("la ligne modifiée porte la bande (pré-requis)",
                added != beside);
        // la fenêtre défile : le caret au fond du document
        int farLine = editor.getBuffer().getLineCount() - 1;
        editor.caretTo(editor.getBuffer().getLineStart(farLine));
        long deadline = System.currentTimeMillis() + 5_000L;
        while (editor.harnessScrollY() <= 0.0f
                && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            frame();
        }
        assertTrue("la fenêtre a défilé (pré-requis)",
                editor.harnessScrollY() > 0.0f);
        // la barre suit : la bande de la ligne 1 vit à l'écran à
        // l'ordonnée de SA ligne moins le défilement — la preuve du
        // pixel : la bande ne reste pas à l'ancienne ordonnée
        frame();
        float expectedTop = editor.getPaddingTop()
                + 1 * editor.lineHeight() - editor.harnessScrollY();
        boolean foundAtLine = expectedTop >= 0.0f
                && expectedTop < editor.getHeight();
        if (foundAtLine) {
            // la ligne 1 reste visible : la bande y vit encore, à
            // l'ordonnée attendue (top de ligne 1 moins défilement)
            int[] band = scanColumn((int) stripeX,
                    (int) expectedTop, (int) (expectedTop
                            + editor.lineHeight()));
            assertTrue("la bande vit à l'ordonnée de SA ligne ("
                    + expectedTop + " px)", band != null);
        } else {
            // la ligne 1 a quitté l'écran : la bande a quitté
            // l'ancienne ordonnée avec elle (pas de bande clouée)
            int[] stale = scanColumn((int) stripeX,
                    (int) lineCenterY(1) - 2, (int) lineCenterY(1) + 2);
            assertNull("la bande a quitté l'écran avec sa ligne",
                    stale);
        }
    }

    /**
     * LA BARRE SUIT LE PINCEMENT : le zoom change l'échelle et le
     * défilement se réajuste (le point focal garde sa place) — la
     * bande reste attachée à sa ligne après le geste.
     */
    @Test
    public void theStripeSurvivesThePinch() {
        StringBuilder longDoc = new StringBuilder("class Demo {\n");
        for (int at = 0; at < 1200; at++) {
            longDoc.append("    int valeur").append(at)
                    .append(" = ").append(at).append(";\n");
        }
        longDoc.append("}\n");
        editor.setLanguage(Languages.JAVA, longDoc.toString());
        frame();
        idle();
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        frame();
        editor.setChangeBase(editor.getBuffer().toString());
        int insertion = editor.getBuffer().getLineStart(1);
        editor.setSelection(insertion, insertion);
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        connection.commitText("int neuf = 9;\n", 1);
        pause();
        frame();
        assertTrue("la barre vit (publication du diff)",
                awaitStretches(1));
        frame();
        float stripeX = editor.harnessStripeCenterX();
        // le pincement : deux doigts qui s'écartent (le zoom avant),
        // centrés sur la bande
        float cy = lineCenterY(1);
        long now = android.os.SystemClock.uptimeMillis();
        editor.dispatchTouchEvent(MotionEvent.obtain(now, now,
                MotionEvent.ACTION_POINTER_DOWN, stripeX - 100.0f, cy,
                0));
        int steps = 6;
        for (int pas = 1; pas <= steps; pas++) {
            float spread = 100.0f + pas * 40.0f;
            MotionEvent pointer = MotionEvent.obtain(now, now + pas * 50L,
                    MotionEvent.ACTION_MOVE, stripeX - spread, cy, 0);
            editor.dispatchTouchEvent(pointer);
        }
        editor.dispatchTouchEvent(MotionEvent.obtain(now,
                now + 400L, MotionEvent.ACTION_UP,
                stripeX - 340.0f, cy, 0));
        idle();
        frame();
        // l'échelle a bougé (pré-requis du pincement) : la bande vit
        // toujours — attachée à sa ligne à la NOUVELLE échelle
        float expectedTop = editor.getPaddingTop()
                + 1 * editor.lineHeight() - editor.harnessScrollY();
        int[] band = scanColumn((int) stripeX,
                (int) expectedTop, (int) (expectedTop
                        + editor.lineHeight()));
        assertTrue("la bande survit au pincement à l'ordonnée de SA "
                + "ligne (" + expectedTop + " px)", band != null);
    }

    /**
     * LE TAP DANS LA ZONE TACTILE OUVRE LA CARTE DE RETOUR : la zone
     * déborde l'interstice de la bande (le doigt vise large) — le tap
     * dedans ouvre la carte (les anciennes lignes), le tap juste
     * dehors ne l'ouvre pas.
     */
    @Test
    public void theTapInTheTouchZoneOpensTheRevertCard() {
        StringBuilder longDoc = new StringBuilder("class Demo {\n");
        for (int at = 0; at < 1200; at++) {
            longDoc.append("    int valeur").append(at)
                    .append(" = ").append(at).append(";\n");
        }
        longDoc.append("}\n");
        editor.setLanguage(Languages.JAVA, longDoc.toString());
        frame();
        idle();
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        frame();
        editor.setChangeBase(editor.getBuffer().toString());
        int insertion = editor.getBuffer().getLineStart(1);
        editor.setSelection(insertion, insertion);
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        connection.commitText("int neuf = 9;\n", 1);
        pause();
        assertTrue("la barre vit (publication du diff)",
                awaitStretches(1));
        frame();
        // le tap juste HORS la zone (à gauche) : rien ne s'ouvre
        float zoneLeft = editor.harnessStripeTouchLeftX();
        float zoneRight = editor.harnessStripeTouchRightX();
        tap(zoneLeft - 10.0f, lineCenterY(1));
        assertFalse("le tap hors zone n'ouvre rien",
                editor.revertCard().isShown());
        // le tap DANS la zone : la carte s'ouvre
        tap((zoneLeft + zoneRight) / 2.0f, lineCenterY(1));
        assertTrue("le tap dans la zone ouvre la carte de retour",
                editor.revertCard().isShown());
        // la frontière : le bord droit de la zone ouvre, juste
        // après ne ferme rien (le chevron de pli garde sa vie)
        editor.revertCard().close();
        tap(zoneRight - 1.0f, lineCenterY(1));
        assertTrue("le tap au bord droit de la zone ouvre",
                editor.revertCard().isShown());
        editor.revertCard().close();
        tap(zoneRight + 2.0f, lineCenterY(1));
        assertFalse("le tap juste après la zone n'ouvre pas",
                editor.revertCard().isShown());
    }

    /**
     * LA PASTILLE « TOUT SÉLECTIONNER » : la sélection existante
     * s'étend au document entier — et ne COPIE rien (le
     * presse-papiers reste vide).
     */
    @Test
    public void theSelectAllPillSelectsTheDocument() {
        String base = "class A {\n    int total() {\n        return 1;\n"
                + "    }\n}\n";
        editor.setLanguage(Languages.JAVA, base);
        frame();
        idle();
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        frame();
        // une sélection partielle vit la barre
        int start = base.indexOf("return");
        editor.setSelection(start, start + 6);
        frame();
        idle();
        SelectionBar bar = editor.completionEngine().selectionBar();
        assertTrue("la barre de sélection vit (pré-requis)",
                bar.isShown());
        // le presse-papiers vide avant l'action
        assertNull("rien au presse-papiers avant l'action",
                editor.harnessClipboardText());
        // LE TAP sur la pastille
        float pillX = bar.chipCenterX("Tout sélectionner");
        assertTrue("la pastille vit (pré-requis)", pillX > 0.0f);
        tap(pillX, bar.centerY());
        frame();
        idle();
        assertTrue("la sélection couvre le document",
                editor.hasSelection()
                        && editor.selectedText().length()
                                == editor.getBuffer().length());
        assertNull("la pastille ne copie RIEN",
                editor.harnessClipboardText());
    }

    /**
     * Cherche la bande peinte dans une colonne entre deux bornes : la
     * couleur du pixel doit différer du voisin hors bande.
     *
     * @return les bornes trouvées, null sans bande
     */
    private int[] scanColumn(int x, int fromY, int toY) {
        fromY = Math.max(0, Math.min(VIEW_HEIGHT - 1, fromY));
        toY = Math.max(0, Math.min(VIEW_HEIGHT - 1, toY));
        if (toY <= fromY) {
            return null;
        }
        // la couleur de fond hors bande (au-dessus de la première)
        int reference = surface.getPixel(x,
                Math.max(0, fromY - (int) editor.lineHeight()));
        for (int y = fromY; y <= toY; y++) {
            if (surface.getPixel(x, y) != reference) {
                return new int[] {y, toY};
            }
        }
        return null;
    }


    /** Attend la publication du diff d'arrière-plan (le looper pompé). */
    private boolean awaitStretches(int expected) {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (System.currentTimeMillis() < deadline) {
            idle();
            if (editor.changeStretchCount() == expected) {
                return true;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return editor.changeStretchCount() == expected;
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
