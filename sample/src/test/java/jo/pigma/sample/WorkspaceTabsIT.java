package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.util.List;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.lsp.LspWorkspace;
import jo.pigma.syntax.Languages;

/**
 * LES ONGLETS MULTILINGUES D'UN REGISTRE — l'histoire des clients
 * d'un IDE à UNE vue : le passage d'un onglet JAVA à un onglet XML
 * ne TUE pas le serveur Java (la façade attache le neuf AVANT de
 * détacher l'ancien, la politique keep-alive garde les serveurs
 * au-delà du dernier détachement) ; le RETOUR vers Java repart sans
 * nouvelle poignée de main et l'écouteur du registre entend le
 * document COURANT (l'URI de la façade, pas celle d'origine).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class WorkspaceTabsIT {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView own;
    private Bitmap surface;
    private Canvas canvas;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        own = new EditorView(activity);
        // la vue se POSE dans la fenêtre (les posts de la façade y
        // vivent — une vue détachée ne joue JAMAIS sa file d'actions)
        ((ViewGroup) activity.findViewById(android.R.id.content)).addView(own);
        own.measure(
                View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        View.MeasureSpec.EXACTLY));
        own.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
    }

    /** Une trame de rendu (les popups et la vue s'y peignent). */
    private void frame() {
        surface.eraseColor(0);
        own.draw(canvas);
    }

    /** Le looper se vide (les posts de la façade y vivent). */
    private void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /** L'attente bornée d'une condition (les fils de lecture y
     * terminent — le looper se draine à chaque tour : les posts de
     * la façade y vivent). */
    private boolean await(long millis,
            java.util.function.BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            idle();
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

    /**
     * LE PASSAGE ENTRE LANGAGES : le serveur Java survit au séjour
     * XML (deux serveurs vivants), le retour ne repaie pas la
     * poignée de main, et l'avis du document de retour ATTEINT la
     * façade (l'écouteur entend l'URI courante — deux parenthèses
     * orphelines y laissent leur trace).
     */
    @Test
    public void theLanguageSwitchKeepsTheServersAlive() throws Exception {
        LspWorkspace workspace = new LspWorkspace();
        workspace.setKeepAlive(true);
        LspEditor lsp = LspEditor.attach(own);
        final List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
        lsp.setDiagnosticsListener(new LspEditor.DiagnosticsListener() {
            @Override
            public void onDiagnostics(List<jo.pigma.lsp.LspDiagnostic> diagnostics) {
                if (!diagnostics.isEmpty()) {
                    heard.add("avis:" + diagnostics.size());
                }
            }
        });

        // l'onglet JAVA se branche au registre (deux parenthèses
        // orphelines : l'avis s'y verra)
        own.setLanguage(Languages.JAVA, "class A {\n}\n)\n)\n");
        frame();
        idle();
        lsp.attachToWorkspace(workspace,
                LspWorkspace.inProcess("démo java",
                        () -> new DemoLanguageServer(null)),
                "file:///a.java", "java");
        assertTrue("la liaison Java vit",
                await(10_000L, lsp::isConnected));
        assertTrue("l'avis du document Java arrive à la façade",
                await(10_000L, () -> !heard.isEmpty()));
        assertEquals("un seul serveur vit (java)", 1,
                workspace.liveServers());

        // LE PASSAGE vers un document XML : le serveur XML monte, le
        // serveur Java SURVIT (la façade attache le neuf avant de
        // détacher l'ancien — le compte ne tombe jamais à zéro)
        own.setLanguage(Languages.XML, "<configuration>\n  <seuil valeur=\"12\"/>\n</configuration>\n");
        frame();
        idle();
        lsp.switchDocument("file:///b.xml", "xml",
                LspWorkspace.inProcess("démo xml",
                        () -> new DemoLanguageServer(null)));
        assertTrue("la liaison XML vit",
                await(10_000L, lsp::isConnected));
        assertTrue("le serveur XML est monté", await(10_000L,
                () -> workspace.liveServers() == 2));
        idle();
        frame();
        idle();

        // LE RETOUR vers Java : la définition vient du CATALOGUE du
        // registre (aucune définition reportée au passage), le
        // serveur Java vivait déjà — l'avis du document de retour
        // atteint la façade (l'écouteur entend l'URI COURANTE)
        int avisAvant = heard.size();
        own.setLanguage(Languages.JAVA, "class A {\n}\n)\n)\n");
        frame();
        idle();
        lsp.switchDocument("file:///a.java", "java");
        assertTrue("la liaison Java revit", await(10_000L,
                lsp::isConnected));
        assertTrue("l'avis du retour arrive à la façade (l'URI courante)",
                await(10_000L, () -> heard.size() > avisAvant));
        assertEquals("les DEUX serveurs vivent encore (keep-alive)", 2,
                workspace.liveServers());

        // l'arrêt explicite seul ferme (la politique délègue)
        workspace.shutdownAll();
        assertTrue("l'arrêt explicite ferme tout", await(10_000L,
                () -> workspace.liveServers() == 0));
    }
}
