package jo.pigma.sample;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.ViewGroup;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.sample.ui.settings.SettingsActivity;

/**
 * LES RÉGLAGES AU DOIGT (phase 5 de la refonte — le plan §4.7-4.8) :
 * l'assistant IA vit ÉTEINT sans accord (la porte des réglages
 * l'ouvre — « jamais un fournisseur sans accord »), l'écran des
 * réglages vit, et le RACCOURCI CLAVIER Ctrl+S enregistre le
 * document courant.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class SettingsIT {

    /**
     * LA PORTE DE L'IA : sans accord (le défaut), la bascule
     * refuse — l'assistant demeure éteint ; l'accord posé, la
     * démonstration s'allume (le faux moteur, jamais un
     * fournisseur).
     */
    @Test
    public void aiStaysOffWithoutConsent() {
        MainActivity screen = openScreen();
        assertFalse("l'accord vit éteint par défaut",
                ((App) screen.getApplication()).graph().prefs().aiEnabled());
        assertFalse("la bascule refuse sans accord",
                screen.onToggleDemoAi());
        assertTrue("l'assistant demeure éteint",
                screen.harnessEditorHost().demoAssistant() == null);
        // l'accord se pose (les réglages y mènent)
        ((App) screen.getApplication()).graph().prefs().setAiEnabled(true);
        assertTrue("l'accord posé, la démonstration s'allume",
                screen.onToggleDemoAi());
        assertNotNull("l'assistant vit",
                screen.harnessEditorHost().demoAssistant());
    }

    /**
     * L'ÉCRAN DES RÉGLAGES vit : l'activité se lance, la porte du
     * tiroir y mène.
     */
    @Test
    public void settingsScreenOpens() {
        Activity settings = Robolectric.buildActivity(
                SettingsActivity.class).setup().get();
        assertNotNull("l'écran des réglages vit", settings);
        assertTrue("le titre se porte",
                "Réglages".contentEquals(settings.getTitle()));
    }

    /**
     * LE RACCOURCI CLAVIER : Ctrl+S enregistre le document courant
     * (le plan §6 : « raccourcis : enregistrer »).
     */
    @Test
    public void ctrlSavesTheDocument() throws Exception {
        MainActivity screen = openScreen();
        EditorView editor = editor(screen);
        editor.insertAtCaret("int raccourci = 5;\n");
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        // Ctrl+S (le clavier matériel)
        long when = android.os.SystemClock.uptimeMillis();
        android.view.KeyEvent down = new android.view.KeyEvent(
                when, when, android.view.KeyEvent.ACTION_DOWN,
                android.view.KeyEvent.KEYCODE_S, 0,
                android.view.KeyEvent.META_CTRL_ON);
        assertTrue("le raccourci se consomme",
                screen.onKeyDown(android.view.KeyEvent.KEYCODE_S, down));
        long fin = System.currentTimeMillis() + 5_000L;
        File file = new File(
                new File(screen.getFilesDir(), "projects/demo"),
                "Java.java");
        while (!new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8).contains("int raccourci = 5;")) {
            if (System.currentTimeMillis() > fin) {
                throw new AssertionError("l'attente a expiré");
            }
            Thread.sleep(20);
        }
    }

    // ── les outils ────────────────────────────────────────────────

    private static MainActivity openScreen() {
        Activity activity = Robolectric.buildActivity(MainActivity.class)
                .setup().get();
        return (MainActivity) activity;
    }

    private static EditorView editor(Activity activity) {
        return findEditor(activity.findViewById(android.R.id.content));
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
