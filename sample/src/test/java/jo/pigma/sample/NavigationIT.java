package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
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

import static org.junit.Assert.assertNotNull;

import jo.pigma.editor.EditorView;
import jo.pigma.lsp.LspLocation;
import jo.pigma.lsp.LspPosition;
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspTextEdit;

/**
 * LA NAVIGATION DE L'HÔTE AU DOIGT (phase 3 de la refonte — les
 * livrables du plan : « définition vers un autre fichier ; correctif
 * par commande qui écrit un autre fichier ») : les places
 * d'ailleurs ouvrent L'ONGLET du document cible et le curseur y
 * saute ; les remplacements des autres documents ({@code
 * workspace/applyEdit}) ÉCRIVENT le fichier réel (atomique, les
 * fins de ligne et l'encodage d'origine).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class NavigationIT {

    /**
     * LES PLACES D'AILLEURS OU VRENT L'ONGLET CIBLE : la définition
     * vise le document XML (l'URI du protocole le dit) — l'onglet
     * XML s'ouvre, le curseur saute à la place.
     */
    @Test
    public void externalPlacesOpenTheTargetTab() {
        MainActivity screen = openScreen();
        // la définition d'ailleurs vise le document XML, ligne 2,
        // caractère 4
        LspLocation place = new LspLocation("file:///demo.xml",
                new LspRange(new LspPosition(2, 4), new LspPosition(2, 9)));
        screen.harnessEditorHost().navigation()
                .onExternalPlaces("file:///demo.xml", List.of(place));
        assertEquals("l'onglet du document cible s'ouvre",
                "XML", screen.harnessEditorHost().model().currentTab());
        EditorView editor = editor(screen);
        int caretLine = editor.getBuffer()
                .positionOfOffset(editor.getCaretOffset()).line();
        assertTrue("le curseur saute à la place (ligne " + caretLine + ")",
                caretLine == 2);
    }

    /**
     * LES REMPLACEMENTS DES AUTRES DOCUMENTS ÉCRIVENT LE FICHIER :
     * un correctif par commande vise le document XML — le texte s'y
     * remplace, LE FICHIER RÉEL le porte (le dépôt y lit la
     * référence fraîche).
     */
    @Test
    public void externalEditsWriteTheOtherFile() throws Exception {
        MainActivity screen = openScreen();
        String original = fileText(screen, "XML");
        LspTextEdit replacement = new LspTextEdit(
                new LspRange(new LspPosition(0, 0), new LspPosition(0, 5)),
                "<!--x");
        boolean posed = screen.harnessEditorHost().navigation()
                .onExternalEdits(Map.of("file:///demo.xml",
                        List.of(replacement)));
        assertTrue("l'hôte a tout posé", posed);
        // la CONFIRMATION de la phase 4 vit — rien ne s'écrit sans
        // avis, l'application passe par le bloc
        android.app.AlertDialog confirmation =
                org.robolectric.shadows.ShadowAlertDialog
                        .getLatestAlertDialog();
        assertNotNull("la confirmation vit", confirmation);
        jo.pigma.sample.lsp.EditConfirmation.applyLatest(screen,
                screen.harnessEditorHost());
        attendreQue(() -> {
            try {
                return !original.equals(fileText(screen, "XML"));
            } catch (Exception any) {
                return false;
            }
        });
        assertTrue("le remplacement s'applique au début du fichier",
                fileText(screen, "XML").startsWith("<!--x"));
        assertTrue("le dépôt porte la référence fraîche",
                screen.harnessEditorHost().repository()
                        .content("XML").text().startsWith("<!--x"));
    }

    /**
     * UNE URI INCONNUE ne fait pas du projet : rien ne s'ouvre (le
     * document d'ailleurs se refuse).
     */
    @Test
    public void unknownUriRefusesToOpen() {
        MainActivity screen = openScreen();
        String before = screen.harnessEditorHost().model().currentTab();
        screen.harnessEditorHost().navigation()
                .onExternalPlaces("file:///ailleurs.foo", List.of());
        assertEquals("rien ne s'ouvre", before,
                screen.harnessEditorHost().model().currentTab());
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

    private static String fileText(Activity activity, String name)
            throws Exception {
        File file = new File(
                new File(activity.getFilesDir(), "projects/demo"),
                name + ".xml");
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
