package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import jo.pigma.editor.EditorView;
import jo.pigma.lsp.LspPosition;
import jo.pigma.sample.lsp.EditConfirmation;
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspTextEdit;

/**
 * LE RENOMMAGE MULTI-FICHIERS AU DOIGT (phase 4 de la refonte — le
 * critère global §9 : « un renommage sur plusieurs fichiers
 * s'applique, se confirme et s'annule d'un bloc ») : les
 * remplacements des autres documents ({@code workspace/applyEdit})
 * déclenchent LA CONFIRMATION (les documents touchés s'y listent —
 * rien ne s'écrit sans avis), l'application écrit les fichiers
 * réels, et L'ANNULATION D'UN BLOC remet les instantanés d'avant
 * l'écriture (le renommage entier se défait d'un geste).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class RenameIT {

    /**
     * LE RENOMMAGE SE CONFIRME ET S'ANNULE D'UN BLOC : deux
     * remplacements sur le document XML arrivent (l'URI du protocole
     * le dit) — la confirmation vit (les documents touchés s'y
     * listent, RIEN ne s'écrit encore), [Appliquer] écrit le fichier
     * réel, la fenêtre d'après propose l'annulation — [Annuler tout]
     * remet l'instantané d'avant.
     */
    @Test
    public void renameConfirmsAndUndoesAsOneBlock() throws Exception {
        MainActivity screen = openScreen();
        String original = fileText(screen);
        boolean posed = screen.harnessEditorHost().navigation()
                .onExternalEdits(Map.of("file:///demo.xml", List.of(
                        edit(0, 0, 0, 5, "<!--x"),
                        edit(1, 0, 1, 3, "<!--"))));
        assertTrue("l'hôte a tout posé", posed);
        // LA CONFIRMATION vit — rien ne s'est encore écrit
        AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("la confirmation vit", confirmation);
        assertEquals("les documents touchés se listent",
                "Modifier 1 document(s) ?",
                org.robolectric.Shadows.shadowOf(confirmation)
                        .getTitle().toString());
        assertTrue("rien ne s'écrit sans avis",
                original.equals(fileText(screen)));
        // [Appliquer] : le fichier réel prend les remplacements — le
        // bouton du dialogue et l'essai passent par la MÊME méthode
        // (le geste du clic n'est pas ce qui s'éprouve, le bloc oui)
        EditConfirmation.applyLatest(screen, screen.harnessEditorHost());
        attendreQue(() -> {
            try {
                return !original.equals(fileText(screen));
            } catch (Exception any) {
                return false;
            }
        });
        assertTrue("le premier remplacement s'applique",
                fileText(screen).startsWith("<!--x"));
        // LA FENÊTRE D'APRÈS propose l'annulation d'un bloc
        AlertDialog undo = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("l'annulation d'un bloc se propose",
                "1 document(s) modifié(s)",
                org.robolectric.Shadows.shadowOf(undo)
                        .getTitle().toString());
        // [Annuler tout] : l'instantané d'avant revient — d'un bloc
        EditConfirmation.undoLatest(screen, screen.harnessEditorHost());
        attendreQue(() -> {
            try {
                return original.equals(fileText(screen));
            } catch (Exception any) {
                return false;
            }
        });
        assertEquals("l'instantané d'avant l'écriture revient",
                original, fileText(screen));
    }

    /**
     * [Annuler tout] À LA CONFIRMATION ne touche à rien : le
     * refus est un refus — le fichier demeure.
     */
    @Test
    public void refusingTheConfirmationWritesNothing() throws Exception {
        MainActivity screen = openScreen();
        String original = fileText(screen);
        screen.harnessEditorHost().navigation()
                .onExternalEdits(Map.of("file:///demo.xml",
                        List.of(edit(0, 0, 0, 5, "<!--x"))));
        AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(confirmation);
        EditConfirmation.discardForTests();
        Thread.sleep(150);
        assertEquals("le refus ne touche à rien", original, fileText(screen));
    }

    // ── les outils ────────────────────────────────────────────────

    private static LspTextEdit edit(int sl, int sc, int el, int ec,
            String newText) {
        return new LspTextEdit(
                new LspRange(new LspPosition(sl, sc),
                        new LspPosition(el, ec)), newText);
    }

    private static MainActivity openScreen() {
        Activity activity = Robolectric.buildActivity(MainActivity.class)
                .setup().get();
        return (MainActivity) activity;
    }

    private static String fileText(Activity activity) throws Exception {
        File file = new File(
                new File(activity.getFilesDir(), "projects/demo"),
                "XML.xml");
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    private static void attendreQue(java.util.function.BooleanSupplier until)
            throws InterruptedException {
        long fin = System.currentTimeMillis() + 5_000L;
        while (!until.getAsBoolean()) {
            if (System.currentTimeMillis() > fin) {
                throw new AssertionError("l'attente a expiré");
            }
            Thread.sleep(20);
        }
    }
}
