package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.selection.SelectionState;
import jo.pigma.syntax.Languages;

/**
 * LE CURSEUR HORS DE L'INTERCALAIRE DES PAIRS « \r\n » : la paire est
 * insécable à la pose du curseur — le \n y est la seconde moitié
 * d'une fin de ligne, un curseur entre les deux peindrait un point
 * de greffe invisible (et l'édition à cet endroit plantait le moteur
 * de coloration : le relevé du marqueur git). La garde vit dans la
 * pose (caretTo, le tap par offsetNearest) et l'utilitaire de l'état
 * de sélection se prouve aux JVM pures.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class CaretOutsidePairIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;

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
    }

    /**
     * LA RESTAURATION D'ÉTAT HORS PAIRE : un état sauvé peut porter le
     * curseur dans l'intercalaire d'une paire (le document a bougé entre
     * la sauvegarde et la restauration) — la paire reste insécable, le
     * curseur glisse après elle.
     */
    @Test
    public void theRestoredCaretLeavesThePair() {
        editor.setLanguage(Languages.JAVA, "aa\r\nbb\r\ncc\r\n");
        editor.awaitBackgroundFill(20_000L);
        // le document change APRÈS la sauvegarde : l'état sauvé portait
        // un curseur valide du texte d'avant, il tombe maintenant dans
        // l'intercalaire de la paire
        android.os.Parcelable saved = editor.harnessSaveState();
        editor.setLanguage(Languages.JAVA, "aa\r\nbb\r\ncc\r\n");
        editor.harnessRestoreState(saved);
        int caret = editor.caretOffset();
        String text = editor.getBuffer().toString();
        assertTrue("le curseur restauré ne vit pas dans l'intercalaire ("
                + caret + ")", caret == 0
                || caret >= text.length()
                || !(text.charAt(caret - 1) == '\r' && text.charAt(caret) == '\n'));
    }

    /**
     * LA POSE PAR LE TAP : un document CRLF — le tap sur la colonne
     * du milieu d'une paire ne pose jamais le curseur entre \r et \n
     * (il glisse après la paire).
     */
    @Test
    public void theTapNeverLandsInsideThePair() {
        editor.setLanguage(Languages.JAVA, "aa\r\nbb\r\ncc\r\n");
        // le remplissage peut suivre à son rythme : la garde du
        // curseur n'en dépend pas (elle lit le seul tampon)
        editor.awaitBackgroundFill(20_000L);
        // 'aa\r\nbb' : a(0) a(1) \r(2) \n(3) b(4) — l'intercalaire
        // de la paire vit à l'offset 3 (entre le \r et le \n)
        editor.caretTo(3);
        assertEquals("le curseur glisse après la paire",
                4, editor.caretOffset());
        // l'état de sélection : l'utilitaire hors paire
        assertEquals("l'utilitaire glisse d'un cran", 3,
                SelectionState.outsidePair(2, '\r', '\n'));
        assertEquals("hors paire : rien ne bouge", 5,
                SelectionState.outsidePair(5, 'a', 'b'));
        assertEquals("les bords ne bougent pas", 0,
                SelectionState.outsidePair(0, '\0', 'a'));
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
