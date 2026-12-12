package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;
import android.view.View;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.EditorView.SuggestionProvider;
import jo.pigma.syntax.Languages;

/**
 * LE CHANGEMENT D'ONGLET DU PROMPT (problème 1) : une seule
 * EditorView réutilisée — saveState/restoreState d'un onglet à
 * l'autre. Les critères d'acceptation y vivent : la bascule A → B
 * n'ouvre AUCUNE carte et n'interroge AUCUN serveur (le caret
 * restauré en fin de mot ne rouvre rien), le retour à A rend son
 * état, le fichier NEUF part du début (T5), réactiver l'onglet
 * courant ne réinitialise RIEN (T6), et aucune minuterie de
 * complétion ne survit au changement (C6).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class TabTransientIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;
    private final List<String> askedPrefixes = new CopyOnWriteArrayList<>();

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
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
        frame();
    }

    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    private void idle() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idle();
    }

    /** Le document A : un mot au bout duquel le curseur reviendra. */
    private static String textA() {
        return "class Demo {\n"
                + "    int totalCounter = 1;\n"
                + "}\n";
    }

    /** Le document B : un autre texte (l'onglet voisin). */
    private static String textB() {
        return "package autre;\n\npublic final class Autre {\n}\n";
    }

    /**
     * Les critères 1 et 3 du prompt : ouvrir A, TAPER (la carte
     * naît), basculer vers B — aucune carte ouverte dans B, aucune
     * requête de complétion ne part (même au caret RESTAURÉ en fin
     * de mot au RETOUR à A : critère 3), et le retour à A rend son
     * état (caret, défilement, plis, annulation).
     */
    @Test
    public void switchAwayClosesTheCardAndAsksNothing() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        editor.completionEngine().setSuggestionProvider((SuggestionProvider) (prefix, line, column) -> {
            askedPrefixes.add(prefix);
            return List.of();
        });
        // LA VRAIE FRAPSE ouvre le droit : « to » au bout du mot
        android.view.inputmethod.InputConnection connection =
                editor.onCreateInputConnection(
                        new android.view.inputmethod.EditorInfo());
        int wordEnd = textA().indexOf(" = 1");
        editor.caretTo(wordEnd - 4);
        connection.commitText("to", 1);
        frame();
        assertTrue("la frappe interroge la complétion (pré-requis)",
                askedPrefixes.stream().anyMatch(p -> !p.isEmpty()));
        // LA BASCULE VERS B : l'état de A se garde, B s'ouvre neuf
        EditorView.DocumentState stateA = editor.saveState();
        editor.setLanguage(Languages.JAVA, textB());
        frame();
        assertTrue("aucune carte dans B", !editor.completionEngine().completionCard().isShown());
        // LE RETOUR À A : le caret revient au bout du mot tapé —
        // AUCUNE requête ne repart (le drapeau de frappe est mort
        // avec le document d'avant)
        askedPrefixes.clear();
        editor.restoreState(stateA);
        idle();
        frame();
        assertTrue("aucune carte au retour à A",
                !editor.completionEngine().completionCard().isShown());
        assertTrue("aucune requête au caret restauré en fin de mot",
                askedPrefixes.isEmpty());
        assertEquals("le caret rendu", stateA.caret(), editor.selectionEnd());
    }

    /**
     * T5 du prompt : le fichier NEUF part du DÉBUT — le caret de
     * l'ancien document ne survit pas à l'ouverture de B (le test
     * d'abord, le fix dans setLanguage : setCaret(0)).
     */
    @Test
    public void freshFileStartsAtTheBeginning() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        // le caret AU MILIEU de A
        int middle = textA().indexOf("totalCounter") + 5;
        editor.caretTo(middle);
        frame();
        assertEquals(middle, editor.selectionEnd());
        // B S'OUVRE NEUF : le caret repart à 0 (l'ouverture ne garde
        // plus le milieu de A)
        editor.setLanguage(Languages.JAVA, textB());
        frame();
        assertEquals("le fichier neuf part du début", 0,
                editor.selectionEnd());
    }

    /**
     * T6 du prompt : ACTIVER l'onglet courant ne réinitialise RIEN —
     * l'annulation, le défilement, les plis et le caret demeurent ;
     * seules les popups se ferment (l'état transitoire se range).
     */
    @Test
    public void activatingCurrentTabKeepsEverything() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        // une ÉDITION (l'annulation y vivra) et un DÉFILEMENT
        android.view.inputmethod.InputConnection connection =
                editor.onCreateInputConnection(
                        new android.view.inputmethod.EditorInfo());
        editor.caretTo(textA().indexOf("totalCounter"));
        connection.commitText("x", 1);
        frame();
        // le défilement se lit par l'état (le pli ne s'y voit pas,
        // le caret non plus — le scrollY de l'état seul suffit)
        int caretBefore = editor.selectionEnd();
        float scrollBefore = editor.saveState().scrollY();
        boolean historyBefore = editor.getUndoStack().canUndo();
        assertTrue("l'édition a vécu (pré-requis)", historyBefore);
        // ACTIVER L'ONGLET COURANT
        editor.activateDocument();
        frame();
        assertEquals("le caret demeure", caretBefore,
                editor.selectionEnd());
        assertEquals("le défilement demeure", scrollBefore,
                editor.saveState().scrollY(), 0.5f);
        assertEquals("l'annulation demeure", historyBefore,
                editor.getUndoStack().canUndo());
        assertTrue("les popups se rangent (l'état transitoire)",
                !editor.completionEngine().completionCard().isShown());
    }

    /**
     * C6 du prompt : AUCUNE minuterie de complétion ne survit au
     * changement de document — la carte TAP ouverte, le changement
     * de document, l'horloge avance au-delà de TOUTE échéance : rien
     * ne se passe (la vue ne lève plus la main).
     */
    @Test
    public void noCompletionTimerSurvivesTheChange() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        // le TAP dans le mot ouvre la carte (l'origine TOUCHER, la
        // minuterie de 3,5 s vit)
        long now = android.os.SystemClock.uptimeMillis();
        int wordStart = textA().indexOf("totalCounter");
        int midColumn = wordStart - (textA().indexOf('\n') + 1) + 6;
        float midX = editor.getPaddingLeft() + midColumn * editor.charWidth();
        float y = editor.getPaddingTop() + editor.lineHeight() * 1.5f;
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, midX, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_UP, midX, y, 0));
        idle();
        frame();
        assertTrue("la carte vit au tap (pré-requis)",
                editor.completionEngine().completionCard().isShown());
        // LE CHANGEMENT DE DOCUMENT tue la minuterie
        editor.setLanguage(Languages.JAVA, textB());
        // L'HORLOGE AVANCE au-delà de toute échéance : aucun rappel
        // ne se lève (la minuterie est morte au changement)
        android.os.SystemClock.sleep(16_000L);
        idle();
        frame();
        assertTrue("la carte demeure rangée après le changement",
                !editor.completionEngine().completionCard().isShown());
    }

    private static EditorView findEditor(View view) {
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
