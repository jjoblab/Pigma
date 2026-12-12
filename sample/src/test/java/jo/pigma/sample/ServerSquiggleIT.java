package jo.pigma.sample;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;

import jo.pigma.editor.EditorView;
import jo.pigma.lsp.LspDiagnostic;
import jo.pigma.lsp.LspPosition;
import jo.pigma.lsp.LspRange;
import jo.pigma.syntax.Languages;

/**
 * LES ÂMES ONDULÉES DU SERVEUR (§3.3 du rapport d'analyse externe) :
 * « les diagnostics du serveur ne dessinent aucun squiggle » — la
 * preuve se prend à la trame réelle (mode NATIF) : une erreur posée
 * par le protocole se peint en corde sinusoïdale ROUGE sous sa
 * plage (multi-lignes : chaque ligne de la plage porte sa corde),
 * l'avertissement en AMBRE, et le changement de document les range.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ServerSquiggleIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    /** Le rouge de l'erreur (la palette de la vue). */
    private static final int ERROR_COLOR = 0xFFFF3B30;

    /** L'ambre de l'avertissement (la palette de la vue). */
    private static final int WARNING_COLOR = 0xFFFF9500;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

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
        editor.setLanguage(Languages.JAVA,
                "class Demo {\n"
                + "    int graine = 1;\n"
                + "    int taille = 2;\n"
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

    /**
     * L'encre d'une couleur dans la bande SOUS une ligne (la corde
     * ondulée y vit : la ligne de base plus trois densités).
     */
    private int squiggleInk(int line, int color) {
        // la corde vit à la ligne de base plus trois densités ; la
        // ligne de base de la vue : paddingTop moins le haut de la
        // police (négatif) plus le rang visible — la bande balaie
        // les deux rangées de la ligne au cas où
        int y1 = (int) editor.getPaddingTop() + line
                * (int) editor.lineHeight() + 2;
        int y2 = (int) editor.getPaddingTop() + (line + 2)
                * (int) editor.lineHeight();
        int ink = 0;
        for (int y = Math.max(0, y1); y < y2 && y < VIEW_HEIGHT; y++) {
            for (int x = (int) editor.getPaddingLeft();
                    x < (int) editor.getPaddingLeft() + 400
                    && x < VIEW_WIDTH; x++) {
                int c = surface.getPixel(x, y);
                if ((c & 0xFFFFFF) == (color & 0xFFFFFF)) {
                    ink++;
                }
            }
        }
        return ink;
    }

    /**
     * L'ERREUR DU SERVEUR SE PEINT EN CORDE ONDULÉE : une plage
     * d'erreur posée par le protocole (deux lignes) porte SA corde
     * sous CHAQUE ligne de sa plage, l'avertissement porte la sienne
     * en ambre — et le changement de document les range.
     */
    @Test
    public void serverErrorPaintsSquiggleUnderItsRange() {
        // l'erreur : « graine » de la ligne 1 (multi-lignes : la
        // plage court jusqu'au « taille » de la ligne 2)
        editor.analysisBridge().setServerDiagnostics(List.of(
                new LspDiagnostic(
                        new LspRange(new LspPosition(1, 8),
                                new LspPosition(2, 12)),
                        1, "la variable n'existe pas"),
                new LspDiagnostic(
                        new LspRange(new LspPosition(1, 4),
                                new LspPosition(1, 8)),
                        2, "le nom se déprécie")));
        frame();
        int errorInk1 = squiggleInk(1, ERROR_COLOR);
        int errorInk2 = squiggleInk(2, ERROR_COLOR);
        int warnInk1 = squiggleInk(1, WARNING_COLOR);
        assertTrue("la corde d'erreur vit sous la première ligne ("
                + errorInk1 + " px)", errorInk1 > 20);
        assertTrue("la corde d'erreur vit sous la deuxième ligne de la"
                + " plage multi-lignes (" + errorInk2 + " px)",
                errorInk2 > 20);
        assertTrue("la corde d'avertissement vit en ambre ("
                + warnInk1 + " px)", warnInk1 > 20);
        // LE CHANGEMENT DE DOCUMENT LES RANGE (T2) : un autre texte
        // ouvre, les cordes d'avant ne s'y peignent plus
        editor.setLanguage(Languages.JAVA, "package autre;\n");
        frame();
        assertTrue("le changement de document range les cordes",
                squiggleInk(1, ERROR_COLOR) == 0
                        && squiggleInk(1, WARNING_COLOR) == 0);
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
