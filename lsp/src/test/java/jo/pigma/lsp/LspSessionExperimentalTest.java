package jo.pigma.lsp;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentPositionParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.junit.Assert;
import org.junit.Test;

/**
 * LES REQUÊTES EXPÉRIMENTALES de la liaison (le goto riche — le
 * Go-to-Super et la source décompilée) : le fil du contrat passe par
 * le LANCEUR DU CLIENT aux DEUX interfaces (le standard PLUS
 * l'expérimental — la clé du diagnostic : le typage des RÉPONSES s'y
 * résout, un proxy d'interface seul laisse la réponse NULLE en
 * silence). L'éprouveur rejoue le pont in-process des serveurs
 * assemblés (tubes croisés du {@code beside}).
 */
public class LspSessionExperimentalTest {

    /** Le serveur d'essai : il porte LE CONTRAT EXPÉRIMENTAL. */
    private static final class SuperServer implements LanguageServer,
            TextDocumentService, LanguageClientAware, ExperimentalService {

        private LanguageClient client;

        /** Les cibles que le serveur rend (le test y pose son scénario). */
        volatile List<LspSuperTarget> targets = List.of();

        /** La source décompilée que le serveur rend (null : introuvable). */
        volatile String decompiled;

        /** Vrai : l'initialisation annonce le contrat expérimental. */
        volatile boolean declareSuper;

        @Override
        public void connect(LanguageClient client) {
            this.client = client;
        }

        @Override
        public CompletableFuture<InitializeResult> initialize(
                InitializeParams params) {
            ServerCapabilities capabilities = new ServerCapabilities();
            if (declareSuper) {
                capabilities.setExperimental(java.util.Map.of(
                        "superDefinitionProvider", true));
            }
            return CompletableFuture.completedFuture(
                    new InitializeResult(capabilities));
        }

        @Override
        public CompletableFuture<Object> shutdown() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void exit() {
            // le protocole de l'essai : rien à la sortie
        }

        @Override
        public TextDocumentService getTextDocumentService() {
            return this;
        }

        @Override
        public WorkspaceService getWorkspaceService() {
            return null;
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            // le protocole de l'essai : rien à l'ouverture
        }

        @Override
        public void didChange(DidChangeTextDocumentParams params) {
            // le protocole de l'essai : rien au changement
        }

        @Override
        public void didClose(DidCloseTextDocumentParams params) {
            // le protocole de l'essai : rien à la fermeture
        }

        @Override
        public void didSave(DidSaveTextDocumentParams params) {
            // le protocole de l'essai : rien à la sauvegarde
        }

        @Override
        public CompletableFuture<List<LspSuperTarget>> superDefinition(
                TextDocumentPositionParams params) {
            return CompletableFuture.completedFuture(targets);
        }

        @Override
        public CompletableFuture<LspDecompiledSource> decompiledSource(
                LspFqcnRequest params) {
            return CompletableFuture.completedFuture(
                    new LspDecompiledSource(decompiled));
        }
    }

    /** Le serveur STANDARD SEUL : AUCUN contrat expérimental — la
     * question ne doit JAMAIS partir au fil. */
    private static final class StandardServer implements LanguageServer,
            TextDocumentService, LanguageClientAware {

        private LanguageClient client;

        @Override
        public void connect(LanguageClient client) {
            this.client = client;
        }

        @Override
        public CompletableFuture<InitializeResult> initialize(
                InitializeParams params) {
            return CompletableFuture.completedFuture(
                    new InitializeResult(new ServerCapabilities()));
        }

        @Override
        public CompletableFuture<Object> shutdown() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void exit() {
            // le protocole de l'essai : rien à la sortie
        }

        @Override
        public TextDocumentService getTextDocumentService() {
            return this;
        }

        @Override
        public WorkspaceService getWorkspaceService() {
            return null;
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            // le protocole de l'essai : rien à l'ouverture
        }

        @Override
        public void didChange(DidChangeTextDocumentParams params) {
            // le protocole de l'essai : rien au changement
        }

        @Override
        public void didClose(DidCloseTextDocumentParams params) {
            // le protocole de l'essai : rien à la fermeture
        }

        @Override
        public void didSave(DidSaveTextDocumentParams params) {
            // le protocole de l'essai : rien à la sauvegarde
        }

    }

    /**
     * LE FIL DU CONTRAT : les cibles du super voyagent et REVIENT
     * TYPÉES — le champ {@code path} porte le chemin NU du moteur Java
     * comme l'URI du moteur Kotlin, le libellé picker traverse.
     */
    @Test
    public void leSuperVoyageAuServeurEtRevientType() throws Exception {
        SuperServer server = new SuperServer();
        server.targets = List.of(
                new LspSuperTarget("/projet/Base.java", 42, 48, "onCreate  ·  Base"),
                new LspSuperTarget("file:///projet/Base.kt", 10, 14, "run  ·  Base"));
        LspSession session = LspSession.beside(server, null);
        try {
            List<LspSuperTarget> answered = session.superDefinition(
                    "file:///projet/Impl.kt", new LspPosition(2, 8))
                    .get(10, TimeUnit.SECONDS);
            Assert.assertEquals("les DEUX cibles du fil", 2, answered.size());
            Assert.assertEquals("/projet/Base.java", answered.get(0).path());
            Assert.assertEquals(42, answered.get(0).start());
            Assert.assertEquals(48, answered.get(0).end());
            Assert.assertEquals("onCreate  ·  Base", answered.get(0).label());
            Assert.assertEquals("file:///projet/Base.kt", answered.get(1).path());
        } finally {
            session.shutdown();
        }
    }

    /** La liste vide du serveur traverse telle quelle (l'honnêteté). */
    @Test
    public void laReponseVideTraverseTelleQuelle() throws Exception {
        SuperServer server = new SuperServer();
        server.targets = List.of();
        LspSession session = LspSession.beside(server, null);
        try {
            List<LspSuperTarget> answered = session.superDefinition(
                    "file:///projet/Impl.kt", new LspPosition(0, 0))
                    .get(10, TimeUnit.SECONDS);
            Assert.assertTrue("aucun super : la réponse VIDE honnête", answered.isEmpty());
        } finally {
            session.shutdown();
        }
    }

    /**
     * LA DÉCOMPILATION : la source demandée par FQCN revient du fil —
     * et la réponse NULLE traverse pareil (le serveur ne la tient pas).
     */
    @Test
    public void laSourceDecompileeVoyageEtSaNulleAussi() throws Exception {
        SuperServer server = new SuperServer();
        server.decompiled = "class Base {\n    void onCreate() {}\n}\n";
        LspSession session = LspSession.beside(server, null);
        try {
            Assert.assertEquals("la source du fil",
                    "class Base {\n    void onCreate() {}\n}\n",
                    session.decompiledSource("demo.Base").get(10, TimeUnit.SECONDS));
            server.decompiled = null;
            Assert.assertNull("la source nulle traverse",
                    session.decompiledSource("demo.Rien").get(10, TimeUnit.SECONDS));
        } finally {
            session.shutdown();
        }
    }

    /**
     * Le serveur SANS le contrat : la question part au fil quand même
     * (le proxy la connaît) et le serveur répond par l'ERREUR du fil
     * — le super s'y achève en panne (la façade conditionne sa question
     * à la capacité annoncée, jamais le serveur ne reçoit ce qu'il
     * ne sait pas) ; la décompilation rend NULL (l'honnêteté prime).
     */
    @Test
    public void leServeurSansContratRepondParLeRefus() throws Exception {
        StandardServer server = new StandardServer();
        LspSession session = LspSession.beside(server, null);
        try {
            try {
                session.superDefinition("file:///projet/Impl.kt",
                        new LspPosition(0, 0)).get(10, TimeUnit.SECONDS);
                Assert.fail("le serveur standard répond par le refus du fil");
            } catch (java.util.concurrent.ExecutionException attendue) {
                // le refus du fil : le serveur ne connaît pas la méthode
            }
            Assert.assertNull("la décompilation rend null sans contrat",
                    session.decompiledSource("demo.Base").get(10, TimeUnit.SECONDS));
        } finally {
            session.shutdown();
        }
    }

    /**
     * L'ANNONCE DE LA CAPACITÉ : la clé {@code experimental
     * .superDefinitionProvider} à vrai vaut OUI (la façade y
     * conditionne son entrée de menu), l'absence vaut NON — le miroir
     * exact de l'annonce des serveurs assemblés.
     */
    @Test
    public void lAnnonceExperimentaleSeLit() throws Exception {
        SuperServer server = new SuperServer();
        server.declareSuper = true;
        LspSession session = LspSession.beside(server, null);
        try {
            session.initialize("pigma-test").get(10, TimeUnit.SECONDS);
            session.initialize("pigma-test").get(10, TimeUnit.SECONDS);
            Assert.assertTrue("l'annonce à vrai vaut oui",
                    session.capabilities().superDefinition());
        } finally {
            session.shutdown();
        }
        SuperServer silent = new SuperServer();
        LspSession quiet = LspSession.beside(silent, null);
        try {
            quiet.initialize("pigma-test").get(10, TimeUnit.SECONDS);
            Assert.assertFalse("sans annonce, la capacité vaut non",
                    quiet.capabilities().superDefinition());
        } finally {
            quiet.shutdown();
        }
    }
}
