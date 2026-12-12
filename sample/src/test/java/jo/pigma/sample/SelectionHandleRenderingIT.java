package jo.pigma.sample;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LA POIGNÉE SUIT SON TEXTE AU DÉFILEMENT HORIZONTAL : le centre de
 * la bulle vit aux coordonnées de la VUE (le tactile y saisit), le
 * dessin se peint DANS la translation -scrollX du corps — le défaut
 * du rapport y soustrayait scrollX DEUX FOIS : la bulle glissait
 * sous le doigt dès que la vue défilait en largeur, la zone de
 * saisie ne coïncidait plus avec la bulle peinte. La preuve se
 * prend à la trame réelle (mode NATIF) : la ligne longue s'ouvre,
 * la sélection s'y pose, le glissement horizontal y pose un
 * scrollX (mesuré au bord gauche du texte défilé), la bulle peinte
 * vit là où le doigt la saisit — pas décalée du défilement.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SelectionHandleRenderingIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;
    private float density;

    /**
     * L'écran de démonstration se construit, la vue respire, une
     * ligne LONGUE s'y ouvre (le défilement horizontal y vit : la
     * ligne dépasse la vue d'au moins quatre-vingts colonnes).
     */
    private void arrive() {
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
        StringBuilder text = new StringBuilder();
        text.append("// la ligne longue : le corps y defile en largeur\n");
        text.append("int total = "
                + "alpha + beta + gamma + ".repeat(20) + "omega;\n");
        text.append("// fin\n");
        editor.setLanguage(Languages.JAVA, text.toString());
        editor.awaitBackgroundFill(20_000L);
        density = editor.getContext().getResources()
                .getDisplayMetrics().density;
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
     * Un contact qui se pose et traîne SANS se lever : le doigt
     * demeure posé — le relâchement vaudrait un tap qui pose le
     * curseur et vide la sélection (la poignée n'y vivrait plus).
     * C'est le scénario du défaut : la poignée se lit PENDANT le
     * défilement, le doigt encore posé.
     */
    private void dragHeld(float fromX, float fromY, float toX, float toY) {
        long now = android.os.SystemClock.uptimeMillis();
        editor.dispatchTouchEvent(MotionEvent.obtain(now, now,
                MotionEvent.ACTION_DOWN, fromX, fromY, 0));
        editor.dispatchTouchEvent(MotionEvent.obtain(now, now,
                MotionEvent.ACTION_MOVE, toX, toY, 0));
    }

    /**
     * L'encre de la poignée se compte dans un carré au centre
     * proposé : la bulle (l'accent du thème) y domine — le reste de
     * la fenêtre n'y vit pas.
     */
    private int handleInk(float centerX, float centerY) {
        int radius = (int) (10.0f * density);
        int ink = 0;
        for (int y = Math.max(0, (int) centerY - radius);
                y <= Math.min(VIEW_HEIGHT - 1, (int) centerY + radius); y++) {
            for (int x = Math.max(0, (int) centerX - radius);
                    x <= Math.min(VIEW_WIDTH - 1, (int) centerX + radius); x++) {
                int color = surface.getPixel(x, y);
                // la bulle de la poignée : l'accent du thème
                // (0xE62979FF — le bleu 2979FF) — sa teinte s'y
                // reconnaît au canal rouge bas, bleu haut
                if ((color >> 16 & 0xFF) < 0x80
                        && (color >> 8 & 0xFF) < 0xB0
                        && (color >> 0 & 0xFF) > 0xB0) {
                    ink++;
                }
            }
        }
        return ink;
    }

    /**
     * LA BULLE PEINTE ET LA ZONE DE SAISIE COÏNCIDENT au défilement
     * horizontal : la sélection posée sur la ligne longue, le
     * glissement y pose un défilement (mesuré au texte : la
     * première colonne encrée a fui de son crantage) — la bulle se
     * peint SOUS sa borne (le centre que le tactile calcule), pas
     * décalée du défilement (le fantôme du défaut : scrollX soustrait
     * deux fois).
     */
    @Test
    public void handleStaysUnderItsBoundWhenScrolledHorizontally() {
        arrive();
        // la sélection couvre un « gamma » PROFOND de la ligne (le
        // 3e : sa borne de fin vit vers la colonne 100 — visible
        // AVANT le défilement ET après les 600 px du geste : colonne
        // 100 × 8 px ≈ 800 px, moins 600 il reste ~200 px à droite
        // du bord de la zone de texte)
        int lineStart = editor.getBuffer().getLineStart(1);
        int lineEnd = editor.getBuffer().getLineEnd(1);
        String lineText = editor.getBuffer().getText(lineStart, lineEnd)
                .toString();
        int gamma = -1;
        for (int nth = 0; nth < 4; nth++) {
            gamma = lineText.indexOf("gamma", gamma + 1);
        }
        int bound = lineStart + gamma + 5;
        editor.setSelection(lineStart + gamma + 2, bound);
        frame();
        assertTrue("la sélection vit", editor.hasSelection());
        // pré-requis : SANS défilement, la bulle de la borne de fin
        // se peint au centre du tactile (si ceci échoue, le défaut
        // n'est pas le défilement mais le dessin lui-même)
        int column0 = bound - lineStart;
        float centerX0 = editor.getPaddingLeft() + column0 * editor.charWidth();
        float centerY0 = editor.getPaddingTop() + 2 * editor.lineHeight()
                + 5.0f * density;
        int ink0 = handleInk(centerX0, centerY0);
        assertTrue("la bulle se peint sans défilement (" + ink0
                + " px d'encre)", ink0 > 30);
        // le repère : la première colonne encrée de la bande de la
        // ligne 1 AVANT le défilement (la colonne 0 du texte)
        // LE GLISSEMENT pose le défilement horizontal : le doigt
        // traîne de droite à gauche (le corps suit), le seuil de
        // glisse y est franchi — le défilement se lit de la vue (la
        // même convention que le tactile). Le geste vit à mi-hauteur,
        // LOIN des poignées (le doigt n'en saisit aucune : le geste
        // reste un défilement, la sélection survit)
        dragHeld(900.0f, 600.0f, 300.0f, 600.0f);
        frame();
        assertTrue("la sélection survit au défilement", editor.hasSelection());
        float scrolled = editor.scrollX();
        assertTrue("le corps a défilé en largeur (" + scrolled + " px)",
                scrolled > 100.0f);
        // LE CENTRE THÉORIQUE : celui du tactile — paddingLeft plus
        // la colonne de la borne fois la largeur de glyphe, moins
        // le défilement horizontal (la convention de la vue)
        int column = bound - lineStart;
        float centerX = editor.getPaddingLeft() + column * editor.charWidth()
                - scrolled;
        float centerY = editor.getPaddingTop()
                + editor.lineHeight() + editor.lineHeight()
                + 5.0f * density;
        // LA BULLE s'y peint : l'encre de la poignée vit au centre
        // théorique (la bulle du défaut s'y peignait décalée du
        // scrollX — deux fois soustrait)
        int atCenter = handleInk(centerX, centerY);
        float shiftedX = centerX + scrolled;
        int atShifted = handleInk(shiftedX, centerY);
        assertTrue("la bulle se peint au centre du tactile (" + atCenter
                + " pixels d'encre)", atCenter > 30);
        assertTrue("aucune bulle décalée du défilement (" + atShifted
                + " pixels d'encre fantôme)", atShifted < atCenter / 2);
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
