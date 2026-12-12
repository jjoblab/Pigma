package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.sample.di.DemoGraph;
import jo.pigma.sample.ui.editor.EditorHost;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.ui.sheet.MetricsSheet;

/**
 * LES FICHIERS RÉELS AU DOIGT (phase 2 de la refonte — le livrable
 * du plan : « ouvrir, modifier, enregistrer, rouvrir ») : la
 * frappe marque l'onglet du point (« modifié = point »), le bouton
 * ENREGISTRER écrit le fichier (l'onglet se nettoie, la
 * réouverture À NEUF montre le texte saisi), le BROUILLON d'un
 * processus tué revient (le texte non enregistré, le point, le
 * curseur), et l'ARRÊT enregistre tout (le plan :
 * « enregistrement automatique à l'arrêt »).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class RealFilesIT {

    /** L'écran de démonstration, son contrôleur de cycle de vie. */
    private ActivityController<MainActivity> controller;

    private MainActivity screen;

    private EditorView editor() {
        return findEditor(screen.findViewById(android.R.id.content));
    }

    /**
     * LA FRAPPE MARQUE L'ONGLET, L'ENREGISTREMENT NETTOIE : le point
     * apparaît au libellé de l'onglet dès la modification, le bouton
     * d'enregistrement écrit le fichier réel (l'onglet se nettoie,
     * la réouverture à neuf montre le texte enregistré — plus le
     * texte de démonstration).
     */
    @Test
    public void typingMarksAndSavingClearsTheTabDot() throws Exception {
        openScreen();
        EditorView editor = editor();
        editor.insertAtCaret("int sauvegarde = 3;\n");
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        assertTrue("la ligne porte le point du modifié",
                screen.statusLine().contains("●"));
        // LE BOUTON ENREGISTRER (le tiroir y mène — l'hôte du tiroir
        // est l'écran)
        screen.onSaveDocument();
        attendreQue(() -> {
            try {
                return new String(Files.readAllBytes(fileOf("Java").toPath()),
                        StandardCharsets.UTF_8)
                        .contains("int sauvegarde = 3;");
            } catch (Exception any) {
                return false;
            }
        });
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        assertTrue("la ligne se nettoie après l'enregistrement",
                !screen.statusLine().contains("●"));
        // la réouverture À NEUF (le harnais y repasse) montre le
        // texte ENREGISTRÉ : le fichier est devenu la référence
        ((App) screen.getApplication()).graph().reopenCurrentTab();
        assertTrue("la réouverture montre le texte enregistré",
                editor.getBuffer().toString().contains("int sauvegarde = 3;"));
    }

    /**
     * LE BROUILLON D'UN PROCESSUS TUÉ REVIENT : la frappe part au
     * cache (l'écriture amortie), un graphe NEUF (la mémoire d'un
     * processus mort) rouvre le document : le texte non enregistré
     * revient, le point s'affiche, le curseur suit.
     */
    @Test
    public void killedProcessDraftComesBack() throws Exception {
        openScreen();
        EditorView editor = editor();
        editor.caretTo(20);
        editor.insertAtCaret("int brouillon = 7;");
        // l'écriture amortie part au service : on l'attend
        attendreQue(() -> fileOfDraft("Java").isFile());
        // UN PROCESSUS TUÉ : la mémoire s'en va, les FICHIERS et le
        // CACHE demeurent — un graphe neuf les relit
        DemoGraph fresh = new DemoGraph(screen.getApplication());
        EditorView second = new EditorView(screen);
        MetricsSheet sheet = new MetricsSheet(screen, screen);
        EditorHost host = new EditorHost(screen, second,
                fresh.languages(), fresh.main(), sheet,
                fresh.repository(), fresh.openDocuments(), () -> { });
        host.attach();
        host.startup();
        assertTrue("le brouillon l'emporte sur le fichier",
                second.getBuffer().toString().contains("int brouillon = 7;"));
        assertTrue("le point du non enregistré s'affiche",
                fresh.openDocuments().opened("Java").dirty);
    }

    /**
     * L'ARRÊT ENREGISTRE TOUT : la frappe non sauvée, l'écran qui se
     * ferme POUR DE BON (un finish, pas une rotation) — le fichier
     * porte le texte, le brouillon se nettoie.
     */
    @Test
    public void finishingSavesEverything() throws Exception {
        openScreen();
        EditorView editor = editor();
        editor.insertAtCaret("int arret = 9;\n");
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
        screen.finish();
        controller.pause().stop().destroy();
        assertTrue("le fichier porte le texte d'arrêt",
                new String(Files.readAllBytes(fileOf("Java").toPath()),
                        StandardCharsets.UTF_8).contains("int arret = 9;"));
        assertTrue("le brouillon se nettoie à l'enregistrement",
                !fileOfDraft("Java").isFile());
    }

    // ── les outils ────────────────────────────────────────────────

    private void openScreen() {
        controller = Robolectric.buildActivity(MainActivity.class);
        screen = controller.setup().get();
    }

    private String tabText(int index) {
        return screen.tabLayout().getTabAt(index).getText()
                .toString();
    }

    private File fileOf(String name) {
        return new File(new File(screen.getFilesDir(), "projects/demo"),
                name + ".java");
    }

    private File fileOfDraft(String name) {
        return new File(new File(screen.getCacheDir(), "drafts"),
                name + ".draft");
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
