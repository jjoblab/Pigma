package jo.pigma.sample;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.EditorView.InfoAnswer;
import jo.pigma.editor.EditorView.InfoPopupProvider;
import jo.pigma.syntax.Languages;

/**
 * LE SURVOL À TAILLE D'HOMME (§4 n°1 et n°2 du rapport d'analyse
 * externe) : une réponse COURTE ne donne plus une boîte minuscule
 * (le plancher de 280 dp y vit, borné à la place), et la hauteur
 * épouse LA PLACE DISPONIBLE au-dessus ou en dessous de l'ancre (la
 * plus grande des deux, au moins six rangées) — le plafond à 45
 * pour cent de la vue ne rabote plus la boîte quand l'ancre vit
 * près du haut (la place en dessous domine).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class InfoPopupSizingIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;
    private float density;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        editor = findEditor(root);
        assertNotNull("la vue d'éditeur vit à l'écran", editor);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        density = editor.getResources().getDisplayMetrics().density;
        editor.setLanguage(Languages.JAVA,
                "class Demo {\n"
                + "    int total = 1;\n"
                + "    int graine = 2;\n"
                + "}\n");
        editor.awaitBackgroundFill(20_000L);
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

    /** Le document de l'éditeur. */
    private String text() {
        return editor.getBuffer().toString();
    }

    /**
     * N°1 : LA RÉPONSE COURTE GARDE UNE VRAIE BOÎTE — le plancher de
     * 280 dp (borné à la place) vit : la boîte ne se rabote plus à
     * la longueur d'un mot.
     */
    @Test
    public void shortAnswerKeepsMinimumWidth() {
        // un fournisseur d'info à réponse d'UN MOT (la réponse la
        // plus courte qui soit)
        editor.serverMenus().setInfoProvider((InfoPopupProvider) (line, column, word, answer) ->
                answer.answer("total : int", false));
        int total = text().indexOf("total");
        editor.setSelection(total, total + 5);
        editor.serverMenus().showSelectionDocs();
        frame();
        RectF box = editor.serverMenus().infoPopupBox();
        assertTrue("la popup vit", !box.isEmpty());
        assertTrue("la réponse courte garde le plancher de largeur ("
                + box.width() + " px, " + 280 * density + " attendus au moins)",
                box.width() >= 280.0f * density - 2.0f);
    }

    /**
     * N°2 : LA HAUTEUR ÉPOUSE LA PLACE DISPONIBLE — l'ancre vit vers
     * le HAUT de la vue (la place en dessous domine) : la boîte d'une
     * longue réponse y grandit bien au-delà des 45 pour cent de la
     * vue d'avant (1800 × 0,45 = 810 px) — jusqu'à six rangées au
     * moins, et jusqu'à la place sous l'ancre.
     */
    @Test
    public void tallAnswerGrowsIntoAvailableSpace() {
        // une réponse LONGUE : soixante paragraphes (assez pour
        // dépasser TOUT plafond — seule la place disponible borne)
        StringBuilder longBody = new StringBuilder();
        for (int at = 0; at < 60; at++) {
            longBody.append("Paragraphe ").append(at)
                    .append(" : le récit détaillé de la variable et de")
                    .append(" sa raison d'être dans le document.\n\n");
        }
        String body = longBody.toString();
        editor.serverMenus().setInfoProvider((InfoPopupProvider) (line, column, word, answer) ->
                answer.answer(body, false));
        // l'ancre au PREMIER mot de la ligne 1 (vers le haut de la vue)
        int total = text().indexOf("total");
        editor.setSelection(total, total + 5);
        editor.serverMenus().showSelectionDocs();
        // la réponse voyage par l'écouteur : le looper la livre
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        frame();
        RectF box = editor.serverMenus().infoPopupBox();
        assertTrue("la popup vit", !box.isEmpty());
        // la place sous l'ancre : la vue moins l'ancre et sa ligne
        float anchorTop = editor.getPaddingTop() + editor.lineHeight();
        float below = VIEW_HEIGHT - anchorTop - editor.lineHeight() - 4 * density;
        // la boîte grandit dans la place : au moins 55 % de la vue
        // (plus que les 45 % d'avant), jamais au-delà de la place
        assertTrue("la longue réponse grandit au-delà des 45 % de la vue ("
                + box.height() + " px)", box.height() > 0.55f * VIEW_HEIGHT);
        assertTrue("la boîte ne dépasse pas la place sous l'ancre ("
                + box.height() + " px, place " + below + ")",
                box.height() <= below + 2.0f);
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
