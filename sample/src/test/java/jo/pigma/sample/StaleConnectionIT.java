package jo.pigma.sample;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;

/**
 * LA NOTIFICATION PÉRIMÉE À L'ÉCRAN (la course vue au plein du bac à
 * sable : la suite complète chargée, TabDocumentIT échouait « le
 * serveur Java ne vit plus à l'onglet XML »). La notification
 * CONNECTED part au fil de lecture AVANT le débranchement (le passage
 * d'onglet d'un autre langage) et se vide de la file APRÈS lui :
 * l'écran ne doit pas re-marquer « vivante » une liaison morte.
 *
 * <p>Le looper principal vit EN PAUSE pendant la course — elle y
 * devient DÉTERMINISTE : les notifications s'accumulent sans se
 * vider, le débranchement part en ligne droite, tout se vide ensuite
 * d'un coup (l'ordre que la machine chargée produisait au hasard).</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class StaleConnectionIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    @Test
    public void theStaleConnectedDrainedAfterDetachDoesNotReviveTheScreen() {
        Activity activity =
                Robolectric.buildActivity(MainActivity.class).setup().get();
        MainActivity screen = (MainActivity) activity;
        EditorView editor = findEditor(
                activity.findViewById(android.R.id.content));
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        editor.measure(
                View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);

        // LE LOOPER EN PAUSE : les notifications du serveur s'y
        // accumulent sans se vider — la course y devient rejouable
        Shadows.shadowOf(Looper.getMainLooper()).pause();

        // la liaison se branche (le bouton de l'écran) : la poignée
        // de main court au fil de lecture
        Button lspButton = findButton(
                activity.findViewById(android.R.id.content), "LSP");
        assertTrue("le bouton LSP vit (pré-requis)", lspButton != null);
        lspButton.performClick();
        // la poignée de main vit : la façade l'annonce AVANT de la
        // publier (le looper en pause retient la notification en file)
        assertTrue("la poignée de main vit (pré-requis)",
                await(10_000L, () -> screen.editorHost().lsp().isConnected()));

        // L'ONGLET D'AUTRE LANGAGE : le débranchement part AVANT que
        // le CONNECTED en file ne se vide
        screen.tabLayout().getTabAt(1).select();
        Button after = findButton(
                activity.findViewById(android.R.id.content), "LSP");
        assertTrue("la liaison s'est débranchée (pré-requis)",
                "LSP".contentEquals(after.getText()));

        // LE CONNECTED EN FILE SE VIDE APRÈS LE DÉBRANCHEMENT : la
        // course du bac — il ne doit rien ressusciter
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Button revived = findButtonByPrefix(
                activity.findViewById(android.R.id.content), "LSP");
        assertTrue("la liaison morte ne se re-marque pas vivante à l'écran"
                        + " (le bouton dit « " + revived.getText() + " »)",
                "LSP".contentEquals(revived.getText()));
    }

    /** Attend une condition bornée (la poignée de main vit au fil de
     *  lecture — le looper en pause ne la draine pas). */
    private static boolean await(long millis,
            java.util.function.BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(20L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }

    /** Le premier bouton dont le texte COMMENCE par le préfixe (le
     *  bouton LSP dit « LSP » ou « LSP ✔ » selon son état). */
    private static Button findButtonByPrefix(View root, String prefix) {
        if (root instanceof Button
                && ((Button) root).getText().toString().startsWith(prefix)) {
            return (Button) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int at = 0; at < group.getChildCount(); at++) {
                Button found = findButtonByPrefix(group.getChildAt(at), prefix);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Button findButton(View root, String label) {
        if (root instanceof Button
                && label.contentEquals(((Button) root).getText())) {
            return (Button) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int at = 0; at < group.getChildCount(); at++) {
                Button found = findButton(group.getChildAt(at), label);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static EditorView findEditor(View root) {
        if (root instanceof EditorView) {
            return (EditorView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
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
