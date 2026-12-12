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
import jo.pigma.syntax.Languages;

/**
 * LA RECHERCHE ET LE REMPLACEMENT sur le vrai cadre : la requête vide
 * ne trouve rien, le remplacement global remplace TOUT en UNE unité
 * d'annulation (un geste suffit à revenir), et les PLIS vivent sur
 * les fins de ligne CRLF (le document à paires se plie comme celui
 * à « \n »).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class SearchReplaceIT {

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
     * LE REMPLACEMENT GLOBAL EN UNE UNITÉ D'ANNULATION : trois
     * correspondances remplacées, UN retour ramène tout.
     */
    @Test
    public void replaceAllIsOneUndoUnit() {
        editor.setLanguage(Languages.JAVA,
                "int un = 1;\nint deux = 2;\nint trois = 3;\n");
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        editor.search("int");
        assertEquals("trois correspondances", 3, editor.searchFlows().searchMatchCount());
        int done = editor.replaceAll("long");
        assertEquals("trois remplacements", 3, done);
        assertEquals("le texte porte les remplacements",
                "long un = 1;\nlong deux = 2;\nlong trois = 3;\n",
                editor.getBuffer().toString());
        editor.getUndoStack().undo();
        assertEquals("UN retour ramène TOUT",
                "int un = 1;\nint deux = 2;\nint trois = 3;\n",
                editor.getBuffer().toString());
    }

    /**
     * LA REQUÊTE VIDE NE TROUVE RIEN : la recherche se range, le
     * remplacement du vide ne touche à rien.
     */
    @Test
    public void theEmptyQueryFindsNothing() {
        editor.setLanguage(Languages.JAVA, "abc def\n");
        editor.awaitBackgroundFill(20_000L);
        editor.search("abc");
        assertEquals("une correspondance", 1, editor.searchFlows().searchMatchCount());
        editor.search("");
        assertEquals("la requête vide range la recherche",
                0, editor.searchFlows().searchMatchCount());
        int done = editor.replaceAll("X");
        assertEquals("le remplacement du vide ne touche à rien",
                0, done);
        assertEquals("le texte est intact", "abc def\n",
                editor.getBuffer().toString());
    }

    /**
     * LES PLIS SUR LES PAIRS CRLF : le document à paires se plie —
     * la ligne repliée cache les siennes, la rouverture les rend.
     */
    @Test
    public void foldsLiveOnCrlfDocuments() {
        editor.setLanguage(Languages.JAVA,
                "class A {\r\n    int b = 1;\r\n    int c = 2;\r\n}\r\n");
        assertTrue("le remplissage de fond finit",
                editor.awaitBackgroundFill(20_000L));
        int hiddenBefore = editor.hiddenLineCount();
        editor.toggleFoldAt(0);
        assertTrue("le pli cache ses lignes sur CRLF ("
                + editor.hiddenLineCount() + " cachées)",
                editor.hiddenLineCount() > hiddenBefore);
        editor.toggleFoldAt(0);
        assertEquals("la rouverture rend les lignes",
                hiddenBefore, editor.hiddenLineCount());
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
