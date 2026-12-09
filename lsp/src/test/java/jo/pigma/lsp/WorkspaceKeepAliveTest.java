package jo.pigma.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.junit.Test;

/**
 * LA POLITIQUE DU REGISTRE — l'histoire des clients d'un IDE à UNE
 * vue : le passage d'onglet ne doit JAMAIS tuer le serveur du
 * langage (la poignée de main ne s'y repaie pas). Le CATALOGUE y
 * connaît les serveurs PAR LANGAGE (le passage n'a plus à reporter
 * la définition), la politique keep-alive garde les serveurs au-delà
 * du dernier détachement (l'arrêt explicite seul les ferme), et
 * l'ordre ATTACHE PUIS DÉTACHE (celui de la façade au passage
 * d'onglet) ne laisse jamais le compte des éditeurs tomber à zéro.
 */
public class WorkspaceKeepAliveTest {

    /**
     * Le serveur d'essai : il compte ses poignées de main et ses
     * documents ouverts (la survie s'y lit).
     */
    private static final class CountingServer implements LanguageServer,
            TextDocumentService, WorkspaceService, LanguageClientAware {

        /** Le compte des poignées de main (UN par montage). */
        static final AtomicInteger handshakes = new AtomicInteger();

        /** Le compte des documents ouverts vivants. */
        static final AtomicInteger openDocuments = new AtomicInteger();

        /** Le client du serveur (les publications y partent). */
        private LanguageClient client;

        @Override
        public void connect(LanguageClient client) {
            this.client = client;
        }

        @Override
        public CompletableFuture<InitializeResult> initialize(
                InitializeParams params) {
            handshakes.incrementAndGet();
            ServerCapabilities capabilities = new ServerCapabilities();
            capabilities.setHoverProvider(true);
            capabilities.setTextDocumentSync(TextDocumentSyncKind.Full);
            return CompletableFuture.completedFuture(
                    new InitializeResult(capabilities));
        }

        @Override
        public CompletableFuture<Object> shutdown() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void exit() {
        }

        @Override
        public TextDocumentService getTextDocumentService() {
            return this;
        }

        @Override
        public WorkspaceService getWorkspaceService() {
            return this;
        }

        @Override
        public void didChangeConfiguration(
                org.eclipse.lsp4j.DidChangeConfigurationParams params) {
        }

        @Override
        public void didChangeWatchedFiles(
                org.eclipse.lsp4j.DidChangeWatchedFilesParams params) {
        }

        @Override
        public void didChange(
                org.eclipse.lsp4j.DidChangeTextDocumentParams params) {
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            openDocuments.incrementAndGet();
        }

        @Override
        public void didSave(
                org.eclipse.lsp4j.DidSaveTextDocumentParams params) {
        }

        @Override
        public void didClose(
                org.eclipse.lsp4j.DidCloseTextDocumentParams params) {
            openDocuments.decrementAndGet();
        }
    }

    /** L'attente bornée d'une condition (les fils de lecture y terminent). */
    private static void await(String message, long millis,
            java.util.function.BooleanSupplier condition)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(message, condition.getAsBoolean());
    }

    /** L'écouteur vide (les essais ne s'y nourrissent pas). */
    private static final LspWorkspace.DocumentListener DEAF =
            (uri, diagnostics) -> {
            };

    /**
     * LA POLITIQUE KEEP-ALIVE : le serveur SURVIT au dernier
     * détachement (ses documents se ferment pareil au protocole), un
     * RACCROCHAGE n'y repaie pas la poignée de main, l'arrêt
     * explicite seul le ferme.
     */
    @Test
    public void keepAliveHoldsTheServerBeyondTheLastEditor() throws Exception {
        CountingServer.handshakes.set(0);
        CountingServer.openDocuments.set(0);
        LspWorkspace workspace = new LspWorkspace();
        workspace.setKeepAlive(true);

        LspSession first = workspace.attach("java",
                LspWorkspace.inProcess("essai", CountingServer::new),
                "file:///a.java", "class A {}\n", DEAF);
        assertNotNull(first);
        await("la poignée de main passe", 10_000L,
                () -> workspace.liveServers() == 1);
        assertEquals(1, CountingServer.handshakes.get());

        // le DERNIER éditeur part : le serveur SURVIT (la politique)
        workspace.detach("java", "file:///a.java", DEAF);
        Thread.sleep(300L);
        assertEquals("le serveur survit au dernier détachement (keep-alive)",
                1, workspace.liveServers());
        await("le document s'est fermé pareil au protocole", 10_000L,
                () -> CountingServer.openDocuments.get() == 0);

        // le RACCROCHAGE : aucune poignée de main de plus (le serveur
        // vivait déjà — le passage d'onglet n'y paie rien)
        LspSession second = workspace.attach("java", null,
                "file:///b.java", "class B {}\n", DEAF);
        assertNotNull("le raccrochage sans définition rapportée trouve le catalogue",
                second);
        assertSame("le raccrochage reprend LA MÊME liaison", first, second);
        await("le document neuf s'ouvre", 10_000L,
                () -> CountingServer.openDocuments.get() >= 1);
        assertEquals("aucune poignée de main de plus au raccrochage",
                1, CountingServer.handshakes.get());

        // L'ARRÊT EXPLICITE : le seul qui ferme (la politique délègue
        // la fermeture à cette voie)
        workspace.shutdown("java");
        Thread.sleep(300L);
        assertEquals("l'arrêt explicite ferme le serveur", 0,
                workspace.liveServers());
    }

    /**
     * LE CATALOGUE : {@code register} connaît la définition d'un
     * langage — l'attache SANS définition la trouve, un langage
     * inconnu échoue honnêtement (null).
     */
    @Test
    public void theCatalogAnswersWithoutAReportedDefinition() throws Exception {
        CountingServer.handshakes.set(0);
        LspWorkspace workspace = new LspWorkspace();
        LspWorkspace.ServerDefinition definition =
                LspWorkspace.inProcess("essai", CountingServer::new);

        // l'attache SANS définition d'un langage inconnu échoue
        assertNull("un langage sans définition échoue honnêtement",
                workspace.attach("kotlin", null, "file:///a.kt", "val a = 1\n",
                        DEAF));

        // le catalogue connaît le langage : l'attache SANS définition monte
        workspace.register("kotlin", definition);
        assertSame("le catalogue rend la définition enregistrée", definition,
                workspace.registered("kotlin"));
        LspSession session = workspace.attach("kotlin", null,
                "file:///a.kt", "val a = 1\n", DEAF);
        assertNotNull("l'attache sans définition trouve le catalogue", session);
        await("la poignée de main passe", 10_000L,
                () -> workspace.liveServers() == 1);
        assertEquals(1, CountingServer.handshakes.get());
        workspace.shutdownAll();
        Thread.sleep(300L);
        assertEquals(0, workspace.liveServers());
    }

    /**
     * L'ORDRE DU PASSAGE D'ONGLET : la façade attache le document
     * qui ARRIVE avant de détacher l'ancien — le compte des éditeurs
     * ne tombe jamais à zéro, le serveur ne meurt PAS entre les deux
     * (même SANS la politique keep-alive).
     */
    @Test
    public void theTabSwitchOrderNeverKillsTheServer() throws Exception {
        CountingServer.handshakes.set(0);
        CountingServer.openDocuments.set(0);
        LspWorkspace workspace = new LspWorkspace();
        LspWorkspace.DocumentListener listener = DEAF;

        LspSession sessionA = workspace.attach("java",
                LspWorkspace.inProcess("essai", CountingServer::new),
                "file:///a.java", "class A {}\n", listener);
        assertNotNull(sessionA);
        await("la poignée de main passe", 10_000L,
                () -> workspace.liveServers() == 1);

        // L'ORDRE DE LA FAÇADE : attacher le neuf AVANT de détacher
        // l'ancien (le compte des éditeurs ne tombe jamais à zéro)
        LspSession sessionB = workspace.attach("java", null,
                "file:///b.java", "class B {}\n", listener);
        workspace.detach("java", "file:///a.java", listener);
        Thread.sleep(300L);

        assertEquals("le serveur a survécu au passage d'onglet (même langage)",
                1, workspace.liveServers());
        assertEquals("aucune poignée de main de plus au passage",
                1, CountingServer.handshakes.get());
        assertSame("le document neuf vit sur LA MÊME liaison", sessionA,
                sessionB);
        await("l'ancien document s'est fermé, le neuf vit", 10_000L,
                () -> CountingServer.openDocuments.get() == 1);
        workspace.shutdownAll();
    }
}
