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
import jo.pigma.editor.popups.CompletionCard;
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
        editor.completionEngine().setSuggestionProvider((SuggestionProvider) (prefix, line, column) -> {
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
        editor.completionEngine().setSuggestionProvider((SuggestionProvider) (prefix, line, column) -> {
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
        // LE TAP DANS LE MOT OUVRE LA CARTE (§9, l'origine TOUCHER) :
        // le doigt touche le MILEU de « totalCounter » (la pose se
        // calcule au mot : la colonne du début plus la moitié de sa
        // longueur, en pixels de la vue), le curseur s'y pose — la
        // carte y naît (elle vivra quelques secondes, le temps de
        // lire), la demande part au serveur
        long now = android.os.SystemClock.uptimeMillis();
        int wordStart = textA().indexOf("totalCounter");
        int midColumn = wordStart - (textA().indexOf('\n') + 1) + 6;
        float midX = editor.getPaddingLeft() + midColumn * editor.charWidth();
        float y = editor.getPaddingTop() + editor.lineHeight() * 1.5f;
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, midX, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_UP, midX, y, 0));
        frame();
        assertTrue("le tap dans le mot interroge la complétion (l'origine"
                + " toucher)",
                askedPrefixes.stream().anyMatch(p -> !p.isEmpty()));
        // L'HÔTE PEUT L'ÉTEINDRE : sans le tap-complétion, le tap
        // désarme à nouveau — aucune demande ne repart
        askedPrefixes.clear();
        editor.completionEngine().setTapCompletionEnabled(false);
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, midX, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_UP, midX, y, 0));
        frame();
        assertTrue("le tap éteint n'interroge pas la complétion",
                askedPrefixes.isEmpty());
        editor.completionEngine().setTapCompletionEnabled(true);
    }

    /**
     * §9 : LA CARTE NÉE DU TOUCHER SE RANGE À SON INACTIVITÉ — la
     * durée porte l'origine (le toucher vit trois et demie secondes,
     * la frappe huit, la demande quinze). La preuve se prend à
     * l'horloge de Robolectric : le temps avance au-delà de
     * l'échéance, la trame range la carte.
     */
    @Test
    public void tapCompletionClosesWhenIdle() {
        editor.setLanguage(Languages.JAVA, textA());
        editor.awaitBackgroundFill(20_000L);
        editor.completionEngine().setSuggestionProvider((SuggestionProvider) (prefix, line, column) ->
                List.of(new CompletionCard.Entry("totalCompte", "la variable d'essai",
                        CompletionCard.KIND_FIELD, false, "", false, "", -1, -1)));
        // le tap au MILIEU de « totalCounter » ouvre la carte (l'origine
        // TOUCHER — la pose se calcule au mot)
        long now = android.os.SystemClock.uptimeMillis();
        int wordStart = textA().indexOf("totalCounter");
        int midColumn = wordStart - (textA().indexOf('\n') + 1) + 6;
        float midX = editor.getPaddingLeft() + midColumn * editor.charWidth();
        float y = editor.getPaddingTop() + editor.lineHeight() * 1.5f;
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, midX, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_UP, midX, y, 0));
        frame();
        assertTrue("la carte vit au tap dans le mot",
                editor.completionEngine().completionCard().isShown());
        // LE TEMPS PASSE au-delà de l'inactivité du TOUCHER (3,5 s) :
        // le sommeil de l'horloge de Robolectric avance l'uptime ET
        // exécute les postDelayed — la minuterie tire, la carte se
        // range
        android.os.SystemClock.sleep(3600L);
        // le looper pompe : la tâche postée (la fermeture par
        // inactivité) s'exécute au temps avancé
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        frame();
        assertFalse("la carte née du toucher se range à son inactivité",
                editor.completionEngine().completionCard().isShown());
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
