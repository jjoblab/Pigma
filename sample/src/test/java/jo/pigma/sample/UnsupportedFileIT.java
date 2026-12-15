package jo.pigma.sample;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * REPRODUCTION du terrain (jour trois) : « lorsque j'ouvre d'autres
 * types de fichiers que ceux supportés par Pigma ça crash — testé
 * avec joide, l'application a crashé ».
 *
 * <p>Le chemin de l'hôte : l'octet lu se décode en UTF-8 (le binaire
 * devient du mojibake à caractères de contrôle), la langue se résout
 * par le nom de fichier (inconnu → la famille neutre). L'éditeur doit
 * TOUJOURS ouvrir, mesurer et dessiner — la recette de la référence
 * (le retour du terrain) : n'importe quel fichier s'ouvre sans crash.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class UnsupportedFileIT {

    /** L'activité de démonstration porte la vue. */
    private Activity activity() {
        return Robolectric.setupActivity(MainActivity.class);
    }

    /** La vue mesurée, disposée, dessinée — le parcours réel de
     * l'ouverture d'un onglet. */
    private void openAndDraw(EditorView view, String text) {
        view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1920,
                        android.view.View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 1080, 1920);
        Bitmap surface = Bitmap.createBitmap(1080, 1920,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(surface);
        view.draw(canvas);
    }

    /** Un faux PNG : la signature (0x89 'P' 'N' G CR LF 0x1A LF) puis
     * des octets pseudo-aléatoires — décodés en UTF-8 comme l'hôte. */
    private static String mojibakePng(int length) {
        byte[] bytes = new byte[length];
        bytes[0] = (byte) 0x89;
        bytes[1] = 'P';
        bytes[2] = 'N';
        bytes[3] = 'G';
        bytes[4] = '\r';
        bytes[5] = '\n';
        bytes[6] = 0x1A;
        bytes[7] = '\n';
        Random random = new Random(42);
        for (int i = 8; i < length; i++) {
            bytes[i] = (byte) random.nextInt(256);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** LE BINAIRE DÉCODÉ S'OUVRE : un « .png » lu comme texte ne
     * crashe ni l'ouverture, ni la mesure, ni le dessin. */
    @Test
    public void binaryAsTextOpensDrawsAndSurvives() {
        Activity activity = activity();
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        openAndDraw(view, "");
        view.setLanguage(Languages.PLAIN, mojibakePng(64 * 1024));
        openAndDraw(view, "");
        assertTrue("la vue a dessiné le mojibake sans crash",
                view.getBuffer() != null);
    }

    /** LA LIGNE GÉANTE : un binaire de 1 Mo sans saut de ligne est
     * UNE ligne — elle s'ouvre et se dessine (le plafond de dessin
     * du moteur y coupe). */
    @Test
    public void giantSingleLineOpensAndDraws() {
        Activity activity = activity();
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        StringBuilder builder = new StringBuilder();
        Random random = new Random(7);
        for (int i = 0; i < 300_000; i++) {
            builder.append((char) ('a' + random.nextInt(26)));
        }
        view.setLanguage(Languages.PLAIN, builder.toString());
        openAndDraw(view, "");
        assertTrue("la ligne géante a dessiné",
                view.getBuffer() != null);
    }

    /** LA LANGUE NULL : la frontière de la référence — null devient
     * la famille neutre, JAMAIS une NPE (le vecteur de crash réel
     * relevé : openDocument(null, …) tuait sur language.name()). */
    @Test
    public void nullLanguageFallsBackInsteadOfCrashing() {
        Activity activity = activity();
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        view.setLanguage(null, "n'importe quel texte");
        openAndDraw(view, "");
        assertTrue("la langue null s'est ouverte en famille neutre",
                view.getBuffer() != null);
    }

    /** LE NUL ET LES CONTRÔLES : le texte à caractères de contrôle
     * (NUL, ESC, 0x7F) s'ouvre — ils s'affichent, jamais la métrique
     * ne casse. */
    @Test
    public void controlCharactersOpenAndDraw() {
        Activity activity = activity();
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        StringBuilder weird = new StringBuilder();
        for (int control = 1; control < 32; control++) {
            weird.append((char) control);
        }
        weird.append('\u007F').append('\u0000').append('x');
        view.setLanguage(Languages.PLAIN, weird.toString());
        openAndDraw(view, "");
        assertTrue("les contrôles ont dessiné",
                view.getBuffer() != null);
    }

    /** L'INTERACTION SUR LE BINAIRE : après l'ouverture d'un fichier
     * exotique, l'utilisateur TAPPE dedans (le caret s'y pose), y
     * frappe au clavier (la connexion d'entrée y compose), y touche
     * longuement (le mot s'y sélectionne) — rien ne crashe. */
    @Test
    public void typingIntoBinaryDocumentSurvives() {
        Activity activity = activity();
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        String mojibake = mojibakePng(4096);
        view.setLanguage(Languages.PLAIN, mojibake);
        openAndDraw(view, "");
        // LE TAP au milieu de l'écran : le caret se pose dans le texte
        long down = android.os.SystemClock.uptimeMillis();
        view.dispatchTouchEvent(android.view.MotionEvent.obtain(
                down, down, android.view.MotionEvent.ACTION_DOWN,
                540f, 960f, 0));
        view.dispatchTouchEvent(android.view.MotionEvent.obtain(
                down, down + 80, android.view.MotionEvent.ACTION_UP,
                540f, 960f, 0));
        openAndDraw(view, "");
        // LA FRAPPE par la connexion d'entrée — le chemin IME
        android.view.inputmethod.EditorInfo info =
                new android.view.inputmethod.EditorInfo();
        android.view.inputmethod.InputConnection connection =
                view.onCreateInputConnection(info);
        if (connection != null) {
            connection.commitText("x", 1);
            connection.setComposingText("abc", 1);
            connection.finishComposingText();
            connection.deleteSurroundingText(1, 0);
        }
        openAndDraw(view, "");
        // LE LONG-APPUI : le mot s'y sélectionne
        view.dispatchTouchEvent(android.view.MotionEvent.obtain(
                down, down, android.view.MotionEvent.ACTION_DOWN,
                540f, 900f, 0));
        try {
            Thread.sleep(700);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        view.dispatchTouchEvent(android.view.MotionEvent.obtain(
                down, down + 750, android.view.MotionEvent.ACTION_UP,
                540f, 900f, 0));
        openAndDraw(view, "");
        assertTrue("la frappe dans le binaire n'a pas crashé",
                view.getBuffer() != null);
    }
}
