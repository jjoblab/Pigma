package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LES IMAGES DE RÉFÉRENCE : l'écran de démonstration rendu dans des
 * états figés, comparé PIXEL PAR PIXEL (tolérance zéro) entre la
 * référence (build/golden/avant) et la passe courante
 * (build/golden/apres). Toute différence d'un pixel est une
 * régression du rendu — le file PNG des deux passes se garde
 * pour l'inspection (le message d'échec nomme l'état et le compte
 * de pixels differents).
 *
 * <p>La première exécution ÉCRIT la référence (le dossier avant/
 * vide) ; les suivantes comparent. Les états couvrent les couches
 * du rendu : document seul, sélection avec poignées, complétion
 * ouverte, carte de diagnostic, bande sticky défilée, minimap avec
 * barre d'undo.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class GoldenFramesIT {

    /** Largeur de l'écran éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'écran éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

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

    /** Le content de démonstration (assez de rows pour le sticky). */
    private static String demoText() {
        StringBuilder text = new StringBuilder();
        text.append("package demo;\n\n");
        for (int at = 0; at < 60; at++) {
            text.append("    private int champ").append(at)
                    .append(" = ").append(at).append(";\n");
            text.append("    private void methode").append(at)
                    .append("(int valeur) {\n");
            text.append("        champ").append(at)
                    .append(" = champ").append(at)
                    .append(" + valeur;\n");
            text.append("    }\n\n");
        }
        return text.toString();
    }

    /**
     * Le document seul : content coloré, gouttière, aucun artifice —
     * la base du rendu.
     */
    @Test
    public void goldenPlainDocument() {
        editor.setLanguage(Languages.JAVA, demoText());
        editor.awaitBackgroundFill(20_000L);
        frame();
        verifie("document-seul");
    }

    /**
     * La sélection avec poignées : deux mots choisis, les poignées
     * et le fond de sélection peints.
     */
    @Test
    public void goldenSelectionHandles() {
        editor.setLanguage(Languages.JAVA, demoText());
        editor.awaitBackgroundFill(20_000L);
        String content = demoText();
        int debut = content.indexOf("champ1");
        editor.setSelection(debut, debut + 6);
        frame();
        verifie("selection-poignees");
    }

    /**
     * La complétion ouverte : la carte au caret (candidats du
     * document), peinte au-dessus du content.
     */
    @Test
    public void goldenCompletionOpen() {
        editor.setLanguage(Languages.JAVA, demoText());
        editor.awaitBackgroundFill(20_000L);
        editor.completionEngine().requestCompletion();
        frame();
        verifie("completion-ouverte");
    }

    /**
     * La carte de diagnostic : une row porte un diagnostic local
     * (parenthèse non appariée), la carte au toucher s'y peint.
     */
    @Test
    public void goldenDiagnosticCard() {
        String content = demoText() + "class Paire {\n    int ouverte( ;\n}\n";
        editor.setLanguage(Languages.JAVA, content);
        editor.awaitBackgroundFill(20_000L);
        // la parenthèse non fermée porte le diagnostic local : le
        // tap sur SA row ouvre la carte (le rendu l'éprouve)
        String rows[] = content.split("\n");
        int targetRow = rows.length - 2;
        int rowStart = 0;
        for (int at = 0; at < targetRow; at++) {
            rowStart += rows[at].length() + 1;
        }
        editor.caretTo(rowStart + 3);
        float x = editor.getPaddingLeft() + 4 * editor.charWidth();
        float y = editor.getPaddingTop()
                + editor.lineHeight() * (targetRow + 0.5f);
        long maintenant = android.os.SystemClock.uptimeMillis();
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                maintenant, maintenant,
                android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                maintenant, maintenant,
                android.view.MotionEvent.ACTION_UP, x, y, 0));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        frame();
        verifie("carte-diagnostic");
    }

    /**
     * La bande sticky avec défilement : la fenêtre descend au
     * milieu du document, l'en-tête de méthode s'épingle en haut,
     * le défilement horizontal décale le content.
     */
    @Test
    public void goldenStickyBandScrolled() {
        String content = demoText();
        editor.setLanguage(Languages.JAVA, content);
        editor.awaitBackgroundFill(20_000L);
        // le caret posé au MILIEU du document fait défiler la
        // fenêtre (l'en-tête de méthode s'épingle en haut)
        editor.caretTo(content.indexOf("methode30"));
        frame();
        assertTrue("la fenêtre a défilé (pré-requis)",
                editor.scrollY() > 0.0f);
        frame();
        verifie("bande-sticky-defilee");
    }

    /**
     * La minimap avec la barre d'undo : une édition pose la
     * barre (l'ajouté en vert), la minimap peinte à droite.
     */
    @Test
    public void goldenMinimapUndoBar() {
        editor.setLanguage(Languages.JAVA, demoText());
        editor.awaitBackgroundFill(20_000L);
        editor.setChangeBase(demoText());
        editor.setSelection(0, 6);
        editor.applyEdit(0, 6, "public");
        editor.awaitBackgroundFill(20_000L);
        frame();
        verifie("minimap-barre-undo");
    }

    // ---------------------------------------------------------- outils

    /**
     * Rend l'état courant, écrit le PNG dans la passe (apres) et
     * compare à la référence (avant) — la première écriture crée
     * la référence.
     *
     * @param state le nom de l'état (le file PNG le porte)
     */
    private void verifie(String state) {
        File racine = new File("build/golden");
        File avant = new File(racine, "avant");
        File apres = new File(racine, "apres");
        File referenceFile = new File(avant, state + ".png");
        File currentFile = new File(apres, state + ".png");
        try {
            avant.mkdirs();
            apres.mkdirs();
            ecritPng(currentFile);
            if (!referenceFile.exists()) {
                ecritPng(referenceFile);
                return;
            }
        } catch (Exception echec) {
            throw new AssertionError("écriture impossible : " + echec);
        }
        compare(referenceFile, currentFile, state);
    }

    private void ecritPng(File file) throws Exception {
        try (OutputStream sortie = new FileOutputStream(file)) {
            surface.compress(Bitmap.CompressFormat.PNG, 100, sortie);
        }
    }

    private void compare(File avant, File apres, String state) {
        try {
            Bitmap attendu = charge(avant);
            Bitmap rendu = charge(apres);
            assertEquals("taille : " + state,
                    attendu.getWidth(), rendu.getWidth());
            int differents = 0;
            int premier = -1;
            for (int y = 0; y < attendu.getHeight(); y++) {
                for (int x = 0; x < attendu.getWidth(); x++) {
                    if (attendu.getPixel(x, y) != rendu.getPixel(x, y)) {
                        differents++;
                        if (premier < 0) {
                            premier = y * attendu.getWidth() + x;
                        }
                    }
                }
            }
            assertEquals("pixels différents : " + state
                    + " (premier au " + premier + ")", 0, differents);
        } catch (Exception echec) {
            throw new AssertionError("comparaison impossible : " + echec);
        }
    }

    private Bitmap charge(File file) throws Exception {
        byte[] octets = Files.readAllBytes(file.toPath());
        Bitmap image = android.graphics.BitmapFactory.decodeByteArray(
                octets, 0, octets.length);
        assertTrue("PNG lisible : " + file, image != null);
        return image;
    }

    private static EditorView findEditor(View view) {
        if (view instanceof EditorView found) {
            return found;
        }
        if (view instanceof android.view.ViewGroup group) {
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
