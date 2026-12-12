package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.Looper;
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

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LES BARRES DE CHANGEMENT SUR LE VRAI CADRE : la référence se pose à
 * l'ouverture (le texte de la démonstration), les barres ne vivent
 * qu'après la PAUSE de frappe (le différé ne court pas à chaque
 * caractère), la référence re-posée éteint tout, et la référence
 * MEURT avec son document (l'ouverture d'un autre texte range les
 * barres — une base d'un autre document y peindrait des mensonges).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class ChangeBarsIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;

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
    }

    /** La référence posée, les barres vivent à la pause de frappe — et meurent à la re-pose. */
    @Test
    public void theBarsLiveAtTheTypingPause() {
        // l'ouverture de la démonstration y pose la référence : le
        // texte s'y vaut, rien ne se peint
        assertEquals(0, editor.changeStretchCount());
        // une ligne neuve sous la première : la pause passée, la barre vit
        int insertion = editor.getBuffer().getLineStart(1);
        editor.setSelection(insertion, insertion);
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        connection.commitText("int neuf = 9;\n", 1);
        // le différé ne court pas à chaque caractère : la PAUSE passée,
        // la file s'y vide — le diff court au fil d'arrière-plan, le
        // harnais y attend sa publication
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600));
        assertTrue("la barre vit à la pause (publication du diff)",
                awaitStretches(1));
        // la référence re-posée au texte courant : plus rien ne se peint
        editor.setChangeBase(editor.getBuffer().toString());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600));
        assertTrue("la référence re-posée éteint tout (publication)",
                awaitStretches(0));
        // la référence meurt avec son document : l'autre texte n'en
        // porte plus
        editor.setLanguage(Languages.JAVA, "class Autre {}\n");
        assertEquals(0, editor.changeStretchCount());
        editor.setChangeBase("class Autre {}\nneuf\n");
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600));
        assertTrue("la barre vit sur l'autre document",
                awaitStretches(1));
    }


    /** Attend la publication du diff d'arrière-plan (le looper pompé). */
    private boolean awaitStretches(int expected) {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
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
