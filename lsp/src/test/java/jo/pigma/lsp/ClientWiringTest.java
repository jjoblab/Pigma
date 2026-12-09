package jo.pigma.lsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.jsonrpc.services.JsonNotification;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.junit.Test;

/**
 * LE CÂBLAGE DU CLIENT — les conventions (l'histoire des clients) :
 * un serveur réel choisit SA porte ({@code LanguageClientAware}, une
 * méthode {@code connect}, un setter {@code setClient} — au client
 * standard OU AU CLIENT RICHE, une interface propre qui étend le
 * protocole). Chaque forme y éprouve le câblage : les publications
 * du serveur ATTEIGNENT l'écouteur (le tuyau vit), les notifications
 * propres au serveur riche ne tuent JAMAIS la liaison (le proxy les
 * tait), un serveur sans convention vit honnête (rien n'arrive —
 * la liaison ne se plaint pas).
 */
public class ClientWiringTest {

    /**
     * LE CLIENT RICHE : le protocole standard PLUS une notification
     * propre au serveur (la piste de forge — son canal de changement
     * d'espace de travail).
     */
    public interface RichClient extends LanguageClient {

        /** Le canal propre au serveur (une notification que le protocole ignore). */
        @JsonNotification("forgeLsp/workspace/changed")
        void workspaceChanged(String generation);
    }

    /**
     * Le serveur à la convention du SETTER RICHE : {@code setClient(RichClient)}
     * — la porte des serveurs forge réels (un client riche attendu).
     */
    private static final class RichSetterServer extends PublishingServer {

        /** Le client riche reçu (le câblage le pose — null sinon). */
        RichClient received;

        /** Le setter riche : LA convention de ce serveur. */
        public void setClient(RichClient client) {
            this.received = client;
            this.client = client;
        }
    }

    /**
     * Le serveur à la convention de la MÉTHODE : {@code connect(LanguageClient)}
     * — la porte répandue des serveurs maison.
     */
    private static final class PlainConnectServer extends PublishingServer {

        /** La méthode de câblage : LA convention de ce serveur. */
        public void connect(LanguageClient client) {
            this.client = client;
        }
    }

    /**
     * Le serveur SANS convention : aucune porte — il vit honnête, ses
     * publications n'atteignent personne (l'absence se dit par
     * l'absence).
     */
    private static final class MuteServer extends PublishingServer {
    }

    /**
     * Le socle des serveurs d'essai : l'initialisation et
     * l'ouverture publient UN avis (la preuve du tuyau), les textes
     * se rangent par URI.
     */
    private abstract static class PublishingServer implements LanguageServer,
            TextDocumentService, WorkspaceService {

        /** Le client câblé (null : le serveur reste sourd). */
        LanguageClient client;

        @Override
        public CompletableFuture<InitializeResult> initialize(
                InitializeParams params) {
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
        public void didSave(
                org.eclipse.lsp4j.DidSaveTextDocumentParams params) {
        }

        @Override
        public void didChange(
                org.eclipse.lsp4j.DidChangeTextDocumentParams params) {
        }

        @Override
        public void didClose(
                org.eclipse.lsp4j.DidCloseTextDocumentParams params) {
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            if (client == null) {
                return;
            }
            client.publishDiagnostics(new PublishDiagnosticsParams(
                    params.getTextDocument().getUri(),
                    List.of(new Diagnostic(
                            new Range(new Position(0, 0), new Position(0, 1)),
                            "l'avis du câblage", DiagnosticSeverity.Error,
                            "câblage"))));
        }
    }

    /** L'attente d'un avis publié (la preuve que le tuyau vit). */
    private static String awaitPublication(BlockingQueue<String> seen)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            String head = seen.poll(100L, TimeUnit.MILLISECONDS);
            if (head != null) {
                return head;
            }
        }
        return null;
    }

    /** L'écouteur des essais : la file des URI publiées. */
    private static LspSession.Listener listenerOf(BlockingQueue<String> seen) {
        return new LspSession.Listener() {
            @Override
            public void onStopped(boolean byServer) {
                // les liaisons d'essai ne meurent pas
            }

            @Override
            public void onDiagnostics(String uri, List<LspDiagnostic> fresh) {
                seen.add(uri + ":" + fresh.size());
            }
        };
    }

    /**
     * LE SETTER RICHE : le serveur reçoit son client riche par
     * {@code setClient(RichClient)} — le proxy dynamique y porte le
     * protocole (les publications ATTEIGNENT l'écouteur) et la
     * notification propre au serveur se tait SANS tuer la liaison
     * (le serveur continue de répondre).
     */
    @Test
    public void theRichSetterReceivesTheClient() throws Exception {
        RichSetterServer server = new RichSetterServer();
        BlockingQueue<String> seen = new ArrayBlockingQueue<>(8);
        LspSession session = LspSession.beside(server, listenerOf(seen));
        assertTrue("le câblage pose le client riche",
                server.received != null);
        server.didOpen(new DidOpenTextDocumentParams(
                new org.eclipse.lsp4j.TextDocumentItem(
                        "file:///riche.java", "java", 1, "class A {}\n")));
        String published = awaitPublication(seen);
        assertNotNull("la publication du serveur riche atteint l'écouteur",
                published);
        // la notification propre au serveur se tait : le proxy la
        // rejette SANS lever (la liaison vit — une publication de
        // plus y passe : le tuyau ne s'est pas cassé)
        server.received.workspaceChanged("génération 3");
        Thread.sleep(200L);
        assertTrue("la liaison survit à la notification propre au serveur",
                session.isRunning());
        server.didOpen(new DidOpenTextDocumentParams(
                new org.eclipse.lsp4j.TextDocumentItem(
                        "file:///riche2.java", "java", 1, "class C {}\n")));
        String after = awaitPublication(seen);
        assertNotNull("le tuyau vit après la notification propre au serveur",
                after);
        session.shutdown();
    }

    /**
     * LA MÉTHODE : le serveur reçoit son client par
     * {@code connect(LanguageClient)} — les publications atteignent
     * l'écouteur.
     */
    @Test
    public void thePlainConnectReceivesTheClient() throws Exception {
        PlainConnectServer server = new PlainConnectServer();
        BlockingQueue<String> seen = new ArrayBlockingQueue<>(8);
        LspSession session = LspSession.beside(server, listenerOf(seen));
        assertTrue("le câblage pose le client par la méthode",
                server.client != null);
        server.didOpen(new DidOpenTextDocumentParams(
                new org.eclipse.lsp4j.TextDocumentItem(
                        "file:///methode.java", "java", 1, "class B {}\n")));
        String published = awaitPublication(seen);
        assertNotNull("la publication du serveur câblé atteint l'écouteur",
                published);
        session.shutdown();
    }

    /**
     * AUCUNE CONVENTION : le serveur vit sa vie sans canal de retour
     * — la liaison répond toujours (l'initialisation a passé), ses
     * publications n'atteignent personne (l'absence honnête).
     */
    @Test
    public void theConventionlessServerLivesMute() throws Exception {
        MuteServer server = new MuteServer();
        BlockingQueue<String> seen = new ArrayBlockingQueue<>(8);
        LspSession session = LspSession.beside(server, listenerOf(seen));
        assertTrue("le serveur sans convention répond quand même",
                session.isRunning());
        assertEquals("aucune publication n'arrive (le canal de retour manque)",
                0, seen.size());
        session.shutdown();
    }
}
