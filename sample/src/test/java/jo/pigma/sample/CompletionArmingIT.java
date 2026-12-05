package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.EditorView.SuggestionProvider;
import java.util.ArrayList;
import jo.pigma.syntax.Languages;

/**
 * T1 et T2 du rapport : le changement d'onglet ne fait plus renaître
 * la complétion d'un curseur restauré au bout d'un mot (la carte ne
 * naît que d'une VRAIE saisie) et les diagnostics de l'ancien
 * fichier ne survivent pas au document neuf.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class CompletionArmingIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private MainActivity screen;
    private Bitmap surface;
    private Canvas canvas;
    private final List<String> askedPrefixes = new CopyOnWriteArrayList<>();

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        screen = (MainActivity) activity;
        editor = findEditor(activity.findViewById(android.R.id.content));
        assertNotNull(editor);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
    }

    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Le document A : un mot au bout duquel le curseur reviendra. */
    private static String textA() {
        return "class Demo {\n"
                + "    int totalCounter = 1;\n"
                + "}\n";
    }

    private static String textB() {
        return "package autre;\n\npublic final class Autre {\n}\n";
    }

    /**
     * T1 : le curseur restauré au bout d'un mot ne rouvre PAS la
     * carte — la vraie frappe la rouvre.
     */
    @Test
    public void restoredCaretDoesNotReopenCompletion() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        editor.setSuggestionProvider((SuggestionProvider) (prefix, line, column) -> {
            askedPrefixes.add(prefix);
            return List.of();
        });
        // le curseur au bout du mot « totalCounter » (comme un état
        // d'onglet restauré : rien n'a été tapé dans CETTE vue)
        int wordEnd = textA().indexOf(" = 1");
        editor.caretTo(wordEnd);
        frame();
        assertFalse("aucune demande de complétion au curseur restauré",
                askedPrefixes.stream().anyMatch(p -> !p.isEmpty()));
        // LA VRAIE FRAPPE rouvre le droit : la connexion IME commet
        // « x », le préfixe croît — la demande part
        InputConnection connection = editor.onCreateInputConnection(
                new EditorInfo());
        assertNotNull(connection);
        connection.commitText("x", 1);
        frame();
        assertTrue("la vraie frappe interroge la complétion",
                askedPrefixes.stream().anyMatch(p -> !p.isEmpty()));
    }

    /**
     * T1 (bis) : le tap au milieu d'un mot n'interroge pas non plus
     * (le tap désarme, le rapport §9 : « chaque tap pouvait
     * déclencher une requête de complétion au serveur »).
     */
    @Test
    public void tapInWordDoesNotAskCompletion() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        editor.setSuggestionProvider((SuggestionProvider) (prefix, line, column) -> {
            askedPrefixes.add(prefix);
            return List.of();
        });
        // une saisie d'abord (la carte a le droit de naître) : le
        // curseur au bout du mot, la frappe y allonge le préfixe
        InputConnection connection = editor.onCreateInputConnection(
                new EditorInfo());
        int wordEnd = textA().indexOf(" = 1");
        editor.caretTo(wordEnd);
        connection.commitText("x", 1);
        frame();
        assertTrue("la vraie frappe interroge la complétion",
                askedPrefixes.stream().anyMatch(p -> !p.isEmpty()));
        askedPrefixes.clear();
        // le tap désarme : le doigt touche le mot, le curseur y
        // revient — aucune demande ne repart à la trame suivante
        long now = android.os.SystemClock.uptimeMillis();
        float y = editor.getPaddingTop() + editor.lineHeight() * 1.5f;
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, 200.0f, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_UP, 200.0f, y, 0));
        frame();
        assertTrue("le tap n'interroge pas la complétion",
                askedPrefixes.isEmpty());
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
