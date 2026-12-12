package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.syntax.Languages;

/**
 * LE PLAN DE PARITÉ DE L'ATELIER (le popup) (le popup contre
 * l'éditeur de référence) : le « @ » ouvre la complétion (F1), la
 * rafale de frappe ne fait qu'UNE requête en vol (F2 — l'anti-rebond
 * de 110 ms, la coalescence du mot qui croît, l'annulation
 * {@code $/cancelRequest} de la requête qui ne vaut plus) et la
 * carte vit des ÉVÉNEMENTS, plus de la trame de dessin (F3 — P0-4).
 *
 * <p>Le harnais : le serveur de langage de démo PARQUE ses
 * complétions — la requête y demeure EN VOL jusqu'à la relâche du
 * test ; les compteurs y disent les requêtes reçues et les
 * annulations qui TRAVERSENT le protocole jusqu'au futur du
 * serveur.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class CompletionBurstIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;
    private DemoLanguageServer server;
    private InputConnection keyboard;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        editor = findEditor(activity.findViewById(android.R.id.content));
        assertNotNull(editor);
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
        idle();
    }

    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    private void idle() {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    /**
     * Le montage : la langue posée, la façade branchée au serveur de
     * démo qui PARQUE ses complétions, le clavier branché à la vue.
     */
    private void connectParked() throws Exception {
        editor.setLanguage(Languages.JAVA,
                "class Demo {\n    int totalCounter = 1;\n}\n");
        editor.awaitBackgroundFill(20_000L);
        frame();
        LspEditor lsp = LspEditor.attach(editor);
        server = new DemoLanguageServer(null);
        server.parkCompletions();
        lsp.connectInProcess(server, "file:///demo.java", "java");
        assertTrue("la liaison vit (pré-requis)",
                await(10_000L, lsp::isConnected));
        idle();
        frame();
        keyboard = editor.onCreateInputConnection(new EditorInfo());
        assertNotNull(keyboard);
    }

    /** Le temps de l'anti-rebond passe (la requête auto y part). */
    private void passDebounce() {
        android.os.SystemClock.sleep(150L);
        idle();
    }

    /**
     * F1 + F2 : le « @ » ouvre la complétion (le préfixe vide après
     * le déclencheur interroge le serveur), et LA RAFALE de cinq
     * caractères en cent millisecondes ne fait qu'UNE requête en
     * vol — la coalescence : le mot qui croît ne re-questionne pas,
     * la réponse relâchée fait naître la carte.
     */
    @Test
    public void atSignOpensTheCardAndTheBurstMakesOneRequestInFlight()
            throws Exception {
        connectParked();
        // LE « @ » DANS UN CORPS : le déclencheur y arme le préfixe vide
        int lineStart = "class Demo {\n    ".length();
        editor.caretTo(lineStart);
        idle();
        keyboard.commitText("@", 1);
        idle();
        passDebounce();
        assertTrue("le « @ » a fait partir UNE requête (F1 — l'aller "
                        + "traverse les fils du protocole)",
                await(10_000L, () -> server.completionRequestCount() == 1));
        assertEquals("rien d'annulé", 0, server.completionCancellationCount());

        // LA RAFALE : cinq caractères en cent millisecondes — le MÊME
        // mot qui croît (la coalescence : aucune requête neuve)
        for (char typed : new char[] {'a', 'b', 'c', 'd', 'e'}) {
            keyboard.commitText(String.valueOf(typed), 1);
            android.os.SystemClock.sleep(20L);
        }
        idle();
        assertTrue("la rafale coalesce sur le mot qui croît — toujours "
                        + "UNE requête en vol (F2)",
                await(10_000L, () -> server.completionRequestCount() == 1));
        assertEquals("rien d'annulé pendant la rafale",
                0, server.completionCancellationCount());

        // LA RÉPONSE SE RELÂCHE : la carte naît des candidats neufs —
        // l'arrivée est un ÉVÉNEMENT (F3), elle ne dépend d'aucune
        // trame de dessin
        server.releaseOldestCompletion("abcdeSuite");
        // le retour traverse les fils du protocole : le post qui porte
        // la réponse vit au LOOPER — l'attente le POMPE (chaque tour
        // y idle, la réponse y pose la carte)
        assertTrue("la carte naît de la réponse relâchée (le retour "
                        + "traverse les fils du protocole)",
                await(10_000L, () -> {
                    idle();
                    return editor.completionEngine().completionCard().isShown()
                            && editor.completionEngine().completionCard().entries().stream()
                                    .anyMatch(entry -> entry.name()
                                            .equals("abcdeSuite"));
                }));
        frame();
    }

    /**
     * F2 (bis) : le mot qui CHANGE retire la requête en vol —
     * {@code $/cancelRequest} traverse le protocole jusqu'au futur
     * du serveur (il s'y compte), et la requête du mot neuf part
     * seule à l'anti-rebond.
     */
    @Test
    public void changingTheWordCancelsTheRequestInFlight() throws Exception {
        connectParked();
        // LE MOT A : la frappe à son bout, l'anti-rebond part
        editor.caretTo("class Demo {\n    int totalCounter"
                .length());
        idle();
        keyboard.commitText("x", 1);
        idle();
        passDebounce();
        assertTrue("la requête du mot A vole (l'aller traverse "
                + "les fils du protocole)",
                await(10_000L, () -> server.completionRequestCount() == 1));

        // LE MOT B : un espace, puis un autre mot — le préfixe saute
        keyboard.commitText(" ot", 1);
        idle();
        // L'ANNULATION TRAVERSE : le serveur la compte au futur parqué
        assertTrue("la requête du mot A se retire ($/cancelRequest "
                        + "traverse le protocole)",
                await(10_000L, () -> server.completionCancellationCount() == 1));

        // LA REQUÊTE DU MOT B part seule à l'anti-rebond : deux
        // requêtes au total, une en vol
        passDebounce();
        assertTrue("la requête du mot B part seule",
                await(10_000L, () -> server.completionRequestCount() == 2));
        assertEquals("une seule annulation", 1,
                server.completionCancellationCount());
        frame();
    }

    /** Attend une condition bornée (la poignée de main vit au fil de lecture lsp4j). */
    private static boolean await(long millis,
            java.util.function.BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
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
