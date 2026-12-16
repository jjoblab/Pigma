package jo.pigma.lsp;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionContext;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.FoldingRange;
import org.eclipse.lsp4j.FoldingRangeRequestParams;
import org.eclipse.lsp4j.FormattingOptions;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionItemLabelDetails;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.InsertTextFormat;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.ParameterInformation;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * La liaison sur le serveur du même processus : l'ouverture négocie
 * (lsp4j porte la requête et sa réponse), le document ouvert publie
 * ses diagnostics, le survol répond, l'arrêt ferme proprement — et
 * les requêtes concurrentes gardent chacune leur réponse (lsp4j
 * corrèle par identifiant, le test l'éprouve de bout en bout).
 */
public class LspSessionTest {

    /**
     * Le serveur d'essai : il répond à l'initialisation, publie un
     * diagnostic par document ouvert, répond au survol — les autres
     * notifications se taisent (lsp4j les remplit par défaut).
     */
    private static final class TrialServer implements LanguageServer,
            TextDocumentService, LanguageClientAware {

        private LanguageClient client;

        private volatile String text = "";

        /**
         * Le genre de synchronisation déclaré à l'initialisation : la
         * valeur par défaut (incrémental) porte les tests du delta ;
         * null ne déclare rien (le défaut sûr du client) ; Full joue
         * le serveur intégral.
         */
        volatile TextDocumentSyncKind declaredSync = TextDocumentSyncKind.Incremental;

        /** Les notifications de changement reçues (le delta s'y lit). */
        private volatile int changeCount;

        /** La plage de la dernière notification (null : texte entier). */
        volatile Range lastChangeRange;

        /** Le texte du dernier didSave reçu (null : aucun). */
        volatile String lastSavedText;

        /** Vrai : l'aide aux paramètres se tait (le serveur ne sait pas). */
        volatile boolean signatureSilent;

        /**
         * Vrai : la réponse de complétion se déclare RACCOURCIE (l'enveloppe
         * isIncomplete — le client y re-questionne à la frappe).
         */
        volatile boolean completionShortened;

        /** Vrai : l'initialisation déclare toutes les fonctions (l'essai des capacités). */
        volatile boolean declareAll;

        /**
         * Les déclencheurs de complétion annoncés à l'initialisation
         * (null : le jeu de l'atelier, « . » et « @ » — les serveurs
         * forge-lsp y annoncent aussi {@code < / : =} en XML).
         */
        volatile java.util.List<String> declaredTriggers;

        /** Vrai : l'aller-à la définition rend des liens (la seconde forme du protocole). */
        volatile boolean definitionByLink;

        /** Les capacités CLIENTES reçues à l'initialisation (L2/L3). */
        volatile org.eclipse.lsp4j.ClientCapabilities receivedClientCapabilities;

        /** Vrai : le renommage rend la carte par URI (l'ancienne forme), sinon les changements de documents. */
        volatile boolean renameByMap;

        /** Vrai : les symboles du document rendent la forme à plat (l'information), sinon la forme riche. */
        volatile boolean symbolByInfo;

        /** La légende des jetons sémantiques du serveur d'essai. */
        private static final List<String> TOKEN_TYPES =
                List.of("keyword", "variable", "function", "constant");

        /** Les modificateurs de la légende des jetons. */
        private static final List<String> TOKEN_MODIFIERS = List.of("declaration");

        /** Le titre de la correction rapide rendue (null : aucune). */
        volatile String quickFixTitle = "Supprimer la parenthèse en trop";

        @Override
        public void connect(LanguageClient client) {
            this.client = client;
        }

        @Override
        public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
            if (params.getCapabilities() != null) {
                receivedClientCapabilities = params.getCapabilities();
            }
            ServerCapabilities capabilities = new ServerCapabilities();
            capabilities.setHoverProvider(true);
            if (declareAll) {
                CompletionOptions completion = new CompletionOptions();
                completion.setResolveProvider(Boolean.TRUE);
                completion.setTriggerCharacters(
                        declaredTriggers != null ? declaredTriggers
                                : List.of(".", "@"));
                capabilities.setCompletionProvider(completion);
                capabilities.setSignatureHelpProvider(
                        new org.eclipse.lsp4j.SignatureHelpOptions());
                capabilities.setDefinitionProvider(true);
                capabilities.setReferencesProvider(true);
                capabilities.setCodeActionProvider(true);
                capabilities.setDocumentHighlightProvider(true);
                capabilities.setDocumentFormattingProvider(true);
                capabilities.setRenameProvider(true);
                capabilities.setDocumentSymbolProvider(true);
                capabilities.setWorkspaceSymbolProvider(true);
                capabilities.setFoldingRangeProvider(true);
                capabilities.setInlayHintProvider(true);
                capabilities.setSemanticTokensProvider(
                        new SemanticTokensWithRegistrationOptions(
                                new SemanticTokensLegend(TOKEN_TYPES, TOKEN_MODIFIERS)));
            }
            if (declaredSync != null) {
                capabilities.setTextDocumentSync(declaredSync);
            }
            return CompletableFuture.completedFuture(new InitializeResult(capabilities));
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
        public org.eclipse.lsp4j.services.WorkspaceService getWorkspaceService() {
            return new org.eclipse.lsp4j.services.WorkspaceService() {
                @Override
                public void didChangeConfiguration(
                        org.eclipse.lsp4j.DidChangeConfigurationParams params) {
                }

                @Override
                public void didChangeWatchedFiles(
                        org.eclipse.lsp4j.DidChangeWatchedFilesParams params) {
                }

                @Override
                public java.util.concurrent.CompletableFuture<
                        org.eclipse.lsp4j.jsonrpc.messages.Either<
                                java.util.List<? extends SymbolInformation>,
                                java.util.List<? extends org.eclipse.lsp4j.WorkspaceSymbol>>>
                        symbol(org.eclipse.lsp4j.WorkspaceSymbolParams params) {
                    // L'ESPACE DE TRAVAIL du procès : la forme à plat y
                    // vit (l'information à plat — la réponse ordinaire),
                    // la question posée s'y lit
                    lastSymbolQuery = params.getQuery() == null ? ""
                            : params.getQuery();
                    return java.util.concurrent.CompletableFuture
                            .completedFuture(
                                    org.eclipse.lsp4j.jsonrpc.messages.Either
                                            .forLeft(java.util.List.of(
                                                    new SymbolInformation("total",
                                                            SymbolKind.Method,
                                                            new org.eclipse.lsp4j.Location(
                                                                    "file:///demo.java",
                                                                    new Range(
                                                                            new Position(0, 0),
                                                                            new Position(0, 5)))),
                                                    new SymbolInformation("graine",
                                                            SymbolKind.Field,
                                                            new org.eclipse.lsp4j.Location(
                                                                    "file:///demo.java",
                                                                    new Range(
                                                                            new Position(1, 4),
                                                                            new Position(1, 10)))))));
                }
            };
        }

        /** La question des symboles reçue. */
        volatile String lastSymbolQuery;

        /** L'URI du dernier changement reçu. */
        volatile String lastChangeUri;
        /** La version du dernier changement reçu. */
        volatile Integer lastChangeVersion;

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            text = params.getTextDocument().getText();
            publish();
        }

        @Override
        public void didChange(DidChangeTextDocumentParams params) {
            changeCount++;
            lastChangeUri = params.getTextDocument().getUri();
            lastChangeVersion = params.getTextDocument().getVersion();
            TextDocumentContentChangeEvent single = params.getContentChanges().get(0);
            lastChangeRange = single.getRange();
            // un vrai serveur applique les changements dans l'ordre :
            // la plage remplacée, ou le texte entier sans plage
            StringBuilder applied = new StringBuilder(text);
            for (TextDocumentContentChangeEvent change
                    : params.getContentChanges()) {
                if (change.getRange() == null) {
                    applied = new StringBuilder(change.getText());
                    continue;
                }
                int start = offsetOf(applied, change.getRange().getStart());
                int end = offsetOf(applied, change.getRange().getEnd());
                applied.replace(start, end, change.getText());
            }
            text = applied.toString();
            publish();
        }

        /** Le décalage d'une position (ligne, colonne) dans le texte. */
        private static int offsetOf(CharSequence content, Position position) {
            int offset = 0;
            for (int line = 0; line < position.getLine() && offset < content.length(); line++) {
                int jump = indexOfNewline(content, offset);
                if (jump < 0) {
                    return content.length();
                }
                offset = jump + 1;
            }
            return Math.min(content.length(), offset + position.getCharacter());
        }

        /** Le décalage du prochain saut de ligne, ou -1. */
        private static int indexOfNewline(CharSequence content, int from) {
            for (int at = from; at < content.length(); at++) {
                if (content.charAt(at) == '\n') {
                    return at;
                }
            }
            return -1;
        }

        @Override
        public void didClose(DidCloseTextDocumentParams params) {
        }

        @Override
        public void didSave(DidSaveTextDocumentParams params) {
            lastSavedText = params.getText();
        }

        @Override
        public CompletableFuture<Hover> hover(HoverParams params) {
            return CompletableFuture.completedFuture(new Hover(
                    new MarkupContent("markdown", "mot sous le curseur")));
        }

        @Override
        public CompletableFuture<Either<List<CompletionItem>, CompletionList>>
                completion(CompletionParams params) {
            CompletionItem first = new CompletionItem("premiere");
            first.setKind(CompletionItemKind.Function);
            first.setDetail("la fonction première");
            first.setSortText("1");
            first.setInsertText("premiere");
            first.setDocumentation(new MarkupContent("markdown",
                    "La **première** fonction."));
            // LE LABELDETAILS DU PROTOCOLE : la FORME à
            // droite (les paramètres), le FQN/paquet SOUS le nom
            CompletionItemLabelDetails details =
                    new CompletionItemLabelDetails();
            details.setDetail("(nom: String)");
            details.setDescription("demo.premiere");
            first.setLabelDetails(details);
            CompletionItem second = new CompletionItem("poids");
            second.setKind(CompletionItemKind.Class);
            second.setDeprecated(Boolean.TRUE);
            second.setSortText("2");
            CompletionItem third = new CompletionItem("prime");
            third.setKind(CompletionItemKind.Snippet);
            third.setInsertText("prime");
            third.setInsertTextFormat(InsertTextFormat.PlainText);
            TextEdit edit = new TextEdit(
                    new Range(new Position(0, 0), new Position(0, 0)), "prime");
            third.setTextEdit(Either.forLeft(edit));
            List<CompletionItem> items = List.of(first, second, third);
            if (completionShortened) {
                // l'enveloppe qui avoue sa coupe (le isIncomplete du
                // protocole — le client y re-questionne à la frappe)
                return CompletableFuture.completedFuture(
                        Either.forRight(new CompletionList(true, items)));
            }
            return CompletableFuture.completedFuture(
                    Either.forLeft(items));
        }

        @Override
        public CompletableFuture<CompletionItem> resolveCompletionItem(
                CompletionItem unresolved) {
            CompletionItem answered = new CompletionItem(
                    unresolved == null ? null : unresolved.getLabel());
            answered.setDocumentation(new MarkupContent("markdown",
                    "La documentation résolue de " + answered.getLabel()));
            return CompletableFuture.completedFuture(answered);
        }

        @Override
        public CompletableFuture<SignatureHelp> signatureHelp(
                SignatureHelpParams params) {
            if (signatureSilent) {
                return CompletableFuture.completedFuture(null);
            }
            // deux signatures — l'active est la seconde ; le paramètre
            // actif manque (la première adaptation du domaine le borne)
            SignatureInformation first = new SignatureInformation(
                    "essai(int a)");
            SignatureInformation second = new SignatureInformation(
                    "essai(int a, int b)");
            second.setParameters(List.of(
                    new ParameterInformation("int a"),
                    new ParameterInformation("int b")));
            return CompletableFuture.completedFuture(new SignatureHelp(
                    List.of(first, second), 1, null));
        }

        @Override
        public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(
                DefinitionParams params) {
            if (definitionByLink) {
                LocationLink link = new LocationLink("file:///demo.java",
                        new Range(new Position(2, 4), new Position(2, 10)),
                        new Range(new Position(2, 4), new Position(2, 10)),
                        null);
                return CompletableFuture.completedFuture(Either.forRight(List.of(link)));
            }
            // deux places : la déclaration dans le document interrogé,
            // une autre dans un AUTRE document (la façade la proposera
            // à l'écouteur de l'hôte)
            Location declaration = new Location("file:///demo.java",
                    new Range(new Position(2, 4), new Position(2, 10)));
            Location elsewhere = new Location("file:///autre.java",
                    new Range(new Position(5, 0), new Position(5, 6)));
            return CompletableFuture.completedFuture(
                    Either.forLeft(List.of(declaration, elsewhere)));
        }

        @Override
        public CompletableFuture<List<? extends Location>> references(
                ReferenceParams params) {
            Location first = new Location("file:///demo.java",
                    new Range(new Position(2, 4), new Position(2, 10)));
            Location second = new Location("file:///demo.java",
                    new Range(new Position(7, 12), new Position(7, 18)));
            boolean withDeclaration = params.getContext().isIncludeDeclaration();
            if (withDeclaration) {
                return CompletableFuture.completedFuture(List.of(first, second));
            }
            return CompletableFuture.completedFuture(List.of(second));
        }

        @Override
        public CompletableFuture<List<Either<org.eclipse.lsp4j.Command, CodeAction>>> codeAction(
                CodeActionParams params) {
            if (quickFixTitle == null) {
                return CompletableFuture.completedFuture(List.of());
            }
            WorkspaceEdit edit = new WorkspaceEdit();
            TextEdit removal = new TextEdit(
                    new Range(new Position(0, 0), new Position(0, 1)), "");
            if (renameByMap) {
                edit.setChanges(java.util.Map.of("file:///demo.java", List.of(removal)));
            } else {
                org.eclipse.lsp4j.TextDocumentEdit documentChange =
                        new org.eclipse.lsp4j.TextDocumentEdit(
                                new org.eclipse.lsp4j.VersionedTextDocumentIdentifier(
                                        "file:///demo.java", 1),
                                List.of(Either.forLeft(removal)));
                edit.setDocumentChanges(List.of(Either.forLeft(documentChange)));
            }
            CodeAction quickFix = new CodeAction(quickFixTitle);
            quickFix.setKind("quickfix.import");
            quickFix.setEdit(edit);
            return CompletableFuture.completedFuture(
                    List.of(Either.forRight(quickFix)));
        }

        @Override
        public CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(
                PrepareRenameParams params) {
            // le mot sous la position se renomme (la plage nue du protocole)
            return CompletableFuture.completedFuture(Either3.forFirst(
                    new Range(new Position(0, 0), new Position(0, 4))));
        }

        @Override
        public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
            WorkspaceEdit edit = new WorkspaceEdit();
            TextEdit replacement = new TextEdit(
                    new Range(new Position(0, 0), new Position(0, 4)),
                    params.getNewName());
            if (renameByMap) {
                edit.setChanges(java.util.Map.of("file:///demo.java",
                        List.of(replacement)));
            } else {
                org.eclipse.lsp4j.TextDocumentEdit documentChange =
                        new org.eclipse.lsp4j.TextDocumentEdit(
                                new org.eclipse.lsp4j.VersionedTextDocumentIdentifier(
                                        "file:///demo.java", 2),
                                List.of(Either.forLeft(replacement)));
                edit.setDocumentChanges(List.of(Either.forLeft(documentChange)));
            }
            return CompletableFuture.completedFuture(edit);
        }

        @Override
        public CompletableFuture<List<? extends DocumentHighlight>> documentHighlight(
                DocumentHighlightParams params) {
            DocumentHighlight first = new DocumentHighlight(
                    new Range(new Position(0, 0), new Position(0, 4)),
                    org.eclipse.lsp4j.DocumentHighlightKind.Read);
            DocumentHighlight second = new DocumentHighlight(
                    new Range(new Position(3, 8), new Position(3, 12)),
                    org.eclipse.lsp4j.DocumentHighlightKind.Write);
            return CompletableFuture.completedFuture(List.of(first, second));
        }

        @Override
        public CompletableFuture<List<? extends TextEdit>> formatting(
                DocumentFormattingParams params) {
            // le formatage du serveur d'essai : les espaces de fin de
            // ligne s'y coupent
            List<TextEdit> edits = new java.util.ArrayList<>();
            edits.add(new TextEdit(
                    new Range(new Position(1, 6), new Position(1, 9)), ""));
            return CompletableFuture.completedFuture(edits);
        }

        @Override
        public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(
                DocumentSymbolParams params) {
            if (symbolByInfo) {
                // la forme à plat du protocole : l'information du
                // symbole (la place y vaut la sélection)
                SymbolInformation flat = new SymbolInformation("essai",
                        SymbolKind.Method, new Location("file:///demo.java",
                        new Range(new Position(2, 4), new Position(2, 9))));
                return CompletableFuture.completedFuture(List.of(Either.forLeft(flat)));
            }
            DocumentSymbol method = new DocumentSymbol("essai", SymbolKind.Method,
                    new Range(new Position(2, 0), new Position(4, 1)),
                    new Range(new Position(2, 4), new Position(2, 9)));
            DocumentSymbol field = new DocumentSymbol("MAX", SymbolKind.Field,
                    new Range(new Position(0, 4), new Position(0, 18)),
                    new Range(new Position(0, 10), new Position(0, 13)));
            return CompletableFuture.completedFuture(List.of(
                    Either.forRight(method), Either.forRight(field)));
        }

        @Override
        public CompletableFuture<List<FoldingRange>> foldingRange(
                FoldingRangeRequestParams params) {
            // le pli du serveur d'essai : les lignes 2 à 4 se replient
            return CompletableFuture.completedFuture(List.of(new FoldingRange(2, 4)));
        }

        @Override
        public CompletableFuture<List<InlayHint>> inlayHint(InlayHintParams params) {
            // l'indice du serveur d'essai : le compte des usages au
            // bout de la ligne de déclaration
            InlayHint hint = new InlayHint(new Position(0, 18),
                    Either.forLeft("2 usage(s)"));
            return CompletableFuture.completedFuture(List.of(hint));
        }

        @Override
        public CompletableFuture<SemanticTokens> semanticTokensFull(
                SemanticTokensParams params) {
            // l'encodage relatif du protocole : « MAX » (3 caractères,
            // constant, déclaration — le genre 3, le modificateur 1)
            // à la ligne 0 colonne 10, « essai » (6 caractères,
            // function — le genre 2) à la ligne 2 colonne 4
            return CompletableFuture.completedFuture(new SemanticTokens(List.of(
                    0, 10, 3, 3, 1,
                    2, 4, 6, 2, 0)));
        }

        private void publish() {
            int unbalanced = 0;
            int depth = 0;
            for (int at = 0; at < text.length(); at++) {
                char c = text.charAt(at);
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    if (depth == 0) {
                        unbalanced++;
                    } else {
                        depth--;
                    }
                }
            }
            int total = unbalanced + depth;
            Diagnostic diagnostic = new Diagnostic(
                    new Range(new Position(0, 0), new Position(0, 1)),
                    "parenthèses non appariées : " + total,
                    total == 0 ? DiagnosticSeverity.Information : DiagnosticSeverity.Error,
                    "trial-server");
            client.publishDiagnostics(new PublishDiagnosticsParams(
                    "file:///demo.java", List.of(diagnostic)));
        }
    }

    /** Les diagnostics arrivent à l'écouteur, l'ouverture et le survol répondent. */
    @Test
    public void sessionSpeaksTheProtocol() throws Exception {
        BlockingQueue<List<LspDiagnostic>> received = new ArrayBlockingQueue<>(4);
        LspSession session = LspSession.beside(new TrialServer(), new LspSession.Listener() {
            @Override
            public void onDiagnostics(String uri, List<LspDiagnostic> diagnostics) {
                received.add(diagnostics);
            }
        });

        InitializeResult result = session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertEquals(Boolean.TRUE, result.getCapabilities().getHoverProvider().getLeft());

        session.didOpen("file:///demo.java", "int f() {\n  return 1;\n}\n)\n", "java");
        List<LspDiagnostic> diagnostics = received.poll(5, TimeUnit.SECONDS);
        assertEquals(1, diagnostics.size());
        assertEquals(1, diagnostics.get(0).severity());
        assertTrue(diagnostics.get(0).message().contains("1"));

        String hover = session.hover("file:///demo.java",
                new LspPosition(1, 9)).get(5, TimeUnit.SECONDS).value();
        assertEquals("mot sous le curseur", hover);
        assertTrue("le balisage du survol survit",
                session.hover("file:///demo.java",
                        new LspPosition(1, 9)).get(5, TimeUnit.SECONDS).markdown());

        LspSignatureHelp signature = session.signatureHelp("file:///demo.java",
                new LspPosition(1, 9)).get(5, TimeUnit.SECONDS);
        assertEquals("la signature active revient", "essai(int a, int b)",
                signature.signatures().get(signature.activeSignature()).label());
        assertEquals("le paramètre actif absent vaut le premier", 0,
                signature.activeParameter());
        assertEquals("les surcharges du serveur vivent", 2,
                signature.signatures().size());
        assertEquals("les paramètres documentés vivent", "int a",
                signature.signatures().get(1).parameters().get(0).label());

        session.shutdown();
        assertTrue("la liaison s'arrête", !session.isRunning());
    }

    /**
     * LA SAUVEGARDE SE DIT AU SERVEUR (didSave — le rapport §3.2) :
     * la notification porte le TEXTE EXACT du document, le serveur
     * qui rejoue l'analyse à la sauvegarde y tient son document.
     */
    @Test
    public void saveCarriesTheExactText() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        String document = "int f() {\n  return 1;\n}\n";
        session.didOpen("file:///demo.java", document, "java");
        session.didSave("file:///demo.java", document + "// sauvé\n");
        long deadline = System.currentTimeMillis() + 5000L;
        while (server.lastSavedText == null
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertEquals("la sauvegarde porte le texte exact",
                document + "// sauvé\n", server.lastSavedText);
        session.shutdown();
    }

    /**
     * LES DÉCLENCHEURS ANNONCÉS ATTEIGNENT LES CAPACITÉS (les plans
     * de parité XML/Java de l'atelier : le constat « le
     * consommateur ne lit pas les triggerCharacters » y vivait depuis
     * le plan Kotlin §3.3). Le serveur parle, la façade écoute :
     * l'ordre d'annonce y survit (une intention du serveur), les
     * doublons s'y éliminent, et un serveur sans annonce vaut la
     * liste VIDE — l'éditeur retombe sur ses déclencheurs de repli.
     */
    @Test
    public void announcedTriggersReachTheCapabilities() throws Exception {
        TrialServer server = new TrialServer();
        server.declareAll = true;
        server.declaredTriggers =
                java.util.List.of("<", "/", ":", "=", "@", ".", "@", "<");
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);

        assertEquals("les déclencheurs annoncés, dans l'ordre du serveur",
                java.util.List.of("<", "/", ":", "=", "@", "."),
                session.capabilities().completionTriggers());
        session.shutdown();
    }

    /**
     * SANS ANNONCE : la liste est VIDE (le serveur n'a rien dit —
     * l'éditeur garde alors son repli natif, la carte ne meurt pas
     * au premier serveur muet).
     */
    @Test
    public void silentServerAnnouncesNoTrigger() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertTrue("le serveur muet n'annonce rien",
                session.capabilities().completionTriggers().isEmpty());
        session.shutdown();
    }

    /**
     * LA FENÊTRE DU SERVEUR PARLE (le rapport la voulait muette) :
     * un window/showMessage du serveur monte à l'écouteur — le
     * texte et la sévérité y voyagent, l'hôte y pose son toast.
     */
    @Test
    public void serverMessageReachesTheListener() throws Exception {
        java.util.concurrent.BlockingQueue<String> shown =
                new java.util.concurrent.ArrayBlockingQueue<>(2);
        java.util.concurrent.atomic.AtomicInteger severitySeen =
                new java.util.concurrent.atomic.AtomicInteger();
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server,
                new LspSession.Listener() {
                    @Override
                    public void onShowMessage(String message, int severity) {
                        // la sévérité se pose AVANT le message : le
                        // consommateur qui sort le message de la file
                        // lit une sévérité déjà là (la machine lente y
                        // perdait la course autrement)
                        severitySeen.set(severity);
                        shown.add(message);
                    }
                });
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "int f() {\n  return 1;\n}\n)\n", "java");
        // le serveur d'essai pousse sa fenêtre : l'écouteur la reçoit
        org.eclipse.lsp4j.MessageParams message =
                new org.eclipse.lsp4j.MessageParams();
        message.setType(org.eclipse.lsp4j.MessageType.Info);
        message.setMessage("la fenêtre du serveur parle");
        // le message peut partir AVANT que le lecteur client soit
        // prêt (la machine lente de la CI y perd le premier essai) :
        // l'envoi se réessaille tant que l'écouteur n'a rien reçu —
        // la fenêtre demeure bornée
        String received = null;
        long deadline = System.currentTimeMillis() + 5_000L;
        while (received == null && System.currentTimeMillis() < deadline) {
            server.client.showMessage(message);
            received = shown.poll(200, TimeUnit.MILLISECONDS);
        }
        assertNotNull("le message du serveur monte à l'écouteur", received);
        assertEquals("la fenêtre du serveur parle", received);
        assertEquals("la sévérité voyage (l'information)",
                org.eclipse.lsp4j.MessageType.Info.getValue(),
                severitySeen.get());
        session.shutdown();
    }

    /**
     * L2/L3 du rapport : le client ne déclare que ce qu'il gère —
     * les symboles du document, les plis et les jetons sémantiques
     * s'y déclarent (la façade les consomme), applyEdit et la
     * progression de travail ne s'y déclarent pas (aucun
     * gestionnaire ne les reçoit), les gabarits de complétion non
     * plus (le parseur n'y vit pas, L1).
     */
    @Test
    public void clientDeclaresOnlyWhatItHandles() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        org.eclipse.lsp4j.ClientCapabilities received =
                server.receivedClientCapabilities;
        assertNotNull("les capacités clientes voyagent", received);
        org.eclipse.lsp4j.TextDocumentClientCapabilities text =
                received.getTextDocument();
        assertNotNull("le volet texte vit", text);
        assertTrue("les symboles du document se déclarent (L2)",
                text.getDocumentSymbol() != null);
        assertTrue("les plis du serveur se déclarent (L2)",
                text.getFoldingRange() != null);
        assertTrue("les jetons sémantiques se déclarent (L2)",
                text.getSemanticTokens() != null);
        assertFalse("les gabarits de complétion ne se déclarent pas (L1)",
                Boolean.TRUE.equals(text.getCompletion().getCompletionItem()
                        .getSnippetSupport()));
        assertTrue("applyEdit se déclare (les correctifs par commande l'exigent)",
                Boolean.TRUE.equals(received.getWorkspace().getApplyEdit()));
        assertFalse("la progression de travail ne se déclare pas (L3)",
                Boolean.TRUE.equals(received.getWindow().getWorkDoneProgress()));
        session.shutdown();
    }

    /**
     * La progression de travail se déclare et SEULEMENT quand l'hôte
     * la veut : l'écouteur qui surcharge
     * {@code wantsProgress} déclare la capacité
     * {@code window.workDoneProgress}, le serveur crée son jeton puis
     * raconte son travail — les trois phases du protocole
     * ({@code begin}, {@code report}, {@code end}) remontent DÉCODÉES
     * à l'écouteur (le titre, le message, le pourcentage).
     */
    @Test
    public void workDoneProgressFlowsWhenTheHostWantsIt() throws Exception {
        BlockingQueue<LspProgress> received = new ArrayBlockingQueue<>(8);
        BlockingQueue<String> tokens = new ArrayBlockingQueue<>(8);
        LspSession.Listener listener = new LspSession.Listener() {
            @Override
            public void onProgress(String token, LspProgress progress) {
                tokens.add(token);
                received.add(progress);
            }

            @Override
            public boolean wantsProgress() {
                return true;
            }
        };
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, listener);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertTrue("la progression de travail se déclare (l'écouteur la veut)",
                Boolean.TRUE.equals(server.receivedClientCapabilities
                        .getWindow().getWorkDoneProgress()));
        // le serveur crée son jeton puis raconte son indexation
        server.client.createProgress(
                new org.eclipse.lsp4j.WorkDoneProgressCreateParams(
                        Either.forLeft("indexation-demo")))
                .get(5, TimeUnit.SECONDS);
        org.eclipse.lsp4j.WorkDoneProgressBegin begin =
                new org.eclipse.lsp4j.WorkDoneProgressBegin();
        begin.setTitle("Indexation des sources");
        begin.setCancellable(Boolean.FALSE);
        server.client.notifyProgress(new org.eclipse.lsp4j.ProgressParams(
                Either.forLeft("indexation-demo"), Either.forLeft(begin)));
        org.eclipse.lsp4j.WorkDoneProgressReport report =
                new org.eclipse.lsp4j.WorkDoneProgressReport();
        report.setMessage("12 sur 40 fichiers");
        report.setPercentage(30);
        server.client.notifyProgress(new org.eclipse.lsp4j.ProgressParams(
                Either.forLeft("indexation-demo"), Either.forLeft(report)));
        org.eclipse.lsp4j.WorkDoneProgressEnd end =
                new org.eclipse.lsp4j.WorkDoneProgressEnd();
        server.client.notifyProgress(new org.eclipse.lsp4j.ProgressParams(
                Either.forLeft("indexation-demo"), Either.forLeft(end)));
        LspProgress first = received.poll(5, TimeUnit.SECONDS);
        assertNotNull("la naissance du travail remonte", first);
        assertEquals("le titre de la naissance voyage",
                "Indexation des sources", first.title());
        assertEquals("la phase de naissance se dit",
                LspProgress.PHASE_BEGIN, first.phase());
        LspProgress second = received.poll(5, TimeUnit.SECONDS);
        assertNotNull("le compte rendu remonte", second);
        assertEquals("le message du compte rendu voyage",
                "12 sur 40 fichiers", second.message());
        assertEquals("le pourcentage voyage", Integer.valueOf(30),
                second.percentage());
        assertEquals(LspProgress.PHASE_REPORT, second.phase());
        LspProgress third = received.poll(5, TimeUnit.SECONDS);
        assertNotNull("la fin remonte", third);
        assertEquals(LspProgress.PHASE_END, third.phase());
        assertEquals("le jeton voyage à chaque étape",
                "indexation-demo", tokens.poll(5, TimeUnit.SECONDS));
        session.shutdown();
    }

    /**
     * Un serveur qui raconte sa progression SANS passer par la création
     * de jeton reste consommable : la notification se traite telle
     * quelle (le protocole tolère un jeton non créé — le compte rendu
     * remonte pareillement, l'écouteur décide).
     */
    @Test
    public void progressWithoutTokenCreationStillFlows() throws Exception {
        BlockingQueue<LspProgress> received = new ArrayBlockingQueue<>(4);
        LspSession.Listener listener = new LspSession.Listener() {
            @Override
            public void onProgress(String token, LspProgress progress) {
                received.add(progress);
            }

            @Override
            public boolean wantsProgress() {
                return true;
            }
        };
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, listener);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        org.eclipse.lsp4j.WorkDoneProgressReport report =
                new org.eclipse.lsp4j.WorkDoneProgressReport();
        report.setMessage("à mi-chemin");
        server.client.notifyProgress(new org.eclipse.lsp4j.ProgressParams(
                Either.forLeft("sans-creation"), Either.forLeft(report)));
        LspProgress step = received.poll(5, TimeUnit.SECONDS);
        assertNotNull("le compte rendu remonte sans création de jeton", step);
        assertEquals("à mi-chemin", step.message());
        session.shutdown();
    }

    /** Le serveur qui ne sait pas rend null, jamais une signature vide. */
    @Test
    public void signatureHelpAnswersNullWhenTheServerDoesNotKnow() throws Exception {
        TrialServer server = new TrialServer();
        server.signatureSilent = true;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertNull("le serveur muet rend null",
                session.signatureHelp("file:///demo.java",
                        new LspPosition(0, 0)).get(5, TimeUnit.SECONDS));
        session.shutdown();
    }

    /** Plusieurs requêtes en vol : chacune reçoit SA réponse (la corrélation). */
    @Test
    public void concurrentRequestsKeepTheirAnswers() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        var first = session.hover("file:///a.java", new LspPosition(0, 0));
        var second = session.hover("file:///b.java", new LspPosition(0, 0));
        assertEquals("mot sous le curseur", first.get(5, TimeUnit.SECONDS).value());
        assertEquals("mot sous le curseur", second.get(5, TimeUnit.SECONDS).value());
        session.shutdown();
    }

    /**
     * LA COMPLÉTION ENTIÈRE (le défaut du rapport des popups) : les
     * candidats du serveur arrivaient réduits à leurs libellés — la
     * nature, le détail, l'obsolescence, la documentation balisée,
     * le texte d'insertion, le remplacement propre et l'ordre du
     * serveur survivent désormais à l'adaptation.
     */
    @Test
    public void completionAnswersEntireCandidates() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspCompletionItem> candidates = session.completion(
                "file:///demo.java", new LspPosition(0, 2))
                .get(5, TimeUnit.SECONDS);
        assertEquals("les trois candidats du serveur vivent", 3,
                candidates.size());
        LspCompletionItem first = candidates.get(0);
        assertEquals("le libellé survit", "premiere", first.label());
        assertEquals("la nature du protocole survit", 3, first.kind());
        assertEquals("le détail survit", "la fonction première", first.detail());
        assertEquals("l'ordre du serveur survit", "1", first.sortText());
        assertEquals("le texte d'insertion survit", "premiere",
                first.insertText());
        assertEquals("la documentation balisée survit", "La **première** fonction.",
                first.documentation());
        assertTrue("le genre du balisage survit", first.markdownDoc());
        LspCompletionItem second = candidates.get(1);
        assertTrue("l'obsolescence survit", second.deprecated());
        LspCompletionItem third = candidates.get(2);
        assertTrue("le remplacement propre survit",
                third.textEdit() != null);
        assertEquals("le remplacement porte son texte", "prime",
                third.textEdit().newText());
        session.shutdown();
    }

    /**
     * LE LABELDETAILS ET LA COUPE AVOUÉE : la seconde
     * colonne du protocole (description = le FQN/paquet sous le nom,
     * detail = la forme à droite) survit à l'adaptation ; la requête
     * ANNULABLE porte l'honnêteté de la liste (l'enveloppe
     * isIncomplete — le client y sait re-questionner à la frappe,
     * la liste complète se rétrécit au client seul).
     */
    @Test
    public void completionCarriesLabelDetailsAndHonesty() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        // LA LISTE COMPLÈTE : la coupe se déclare fausse
        LspSession.CompletionRequest complete = session.completionCancellable(
                "file:///demo.java", new LspPosition(0, 2));
        List<LspCompletionItem> candidates = complete.items()
                .get(5, TimeUnit.SECONDS);
        assertFalse("la liste entière se déclare entière",
                complete.incomplete().get(5, TimeUnit.SECONDS));
        LspCompletionItem first = candidates.get(0);
        assertEquals("la forme survit (le labelDetails.detail)",
                "(nom: String)", first.labelShape());
        assertEquals("le FQN sous le nom survit (le labelDetails.description)",
                "demo.premiere", first.packageHint());
        // le candidat NU ne porte ni forme ni paquet
        LspCompletionItem second = candidates.get(1);
        assertEquals("le candidat nu ne porte pas de forme", "",
                second.labelShape());
        assertEquals("le candidat nu ne porte pas de paquet", "",
                second.packageHint());
        // LA LISTE RACCOURCIE : l'enveloppe avoue sa coupe
        server.completionShortened = true;
        LspSession.CompletionRequest shortened = session.completionCancellable(
                "file:///demo.java", new LspPosition(0, 2));
        assertEquals("les candidats raccourcis vivent quand même", 3,
                shortened.items().get(5, TimeUnit.SECONDS).size());
        assertTrue("la coupe se déclare (le isIncomplete du protocole)",
                shortened.incomplete().get(5, TimeUnit.SECONDS));
        session.shutdown();
    }

    /**
     * LA RÉSOLUTION DU CANDIDAT (le completionItem/resolve du
     * protocole) : le serveur y remplit la documentation du candidat
     * — les champs portés demeurent, les vides se remplissent, la
     * capacité se déclare à l'initialisation.
     */
    @Test
    public void resolveFillsTheDocumentationOfTheCandidate() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspCompletionItem> candidates = session.completion(
                "file:///demo.java", new LspPosition(0, 2))
                .get(5, TimeUnit.SECONDS);
        // le candidat SANS documentation se résout (celui qui en porte
        // ne demande rien — la vue ne questionne que les vides)
        LspCompletionItem bare = candidates.get(1);
        assertTrue("le candidat de l'essai ne porte rien",
                bare.documentation().isEmpty());
        LspCompletionItem resolved = session.resolveCompletionItem(bare)
                .get(5, TimeUnit.SECONDS);
        assertEquals("la documentation résolue remplit le candidat",
                "La documentation résolue de poids",
                resolved.documentation());
        assertTrue("la documentation résolue est balisée",
                resolved.markdownDoc());
        assertEquals("le libellé porté demeure", "poids",
                resolved.label());
        assertTrue("l'obsolescence portée demeure", resolved.deprecated());
        assertNull("le candidat nul se résout en nul",
                session.resolveCompletionItem(null).get(5, TimeUnit.SECONDS));
        session.shutdown();
    }

    /**
     * Le changement ne porte que la plage remplacée : l'ombre tient le
     * reste — remplacement isolé, remplacement à la suite (l'ombre se
     * met à jour), ajout en fin, suppression au travers des lignes.
     */
    @Test
    public void didChangeSpeaksInDeltas() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "ligne1\nligne2\nligne3", "java");
        session.didChange("file:///demo.java", "ligne1\nligneX\nligne3");
        awaitServerText(server, "ligne1\nligneX\nligne3");
        assertEquals("la notification compte", 1, server.changeCount);
        session.didChange("file:///demo.java", "ligne1\nligneXYZ\nligne3");
        awaitServerText(server, "ligne1\nligneXYZ\nligne3");
        assertEquals("le second delta s'applique sur l'ombre mise à jour",
                2, server.changeCount);
        session.didChange("file:///demo.java", "ligne1\nligneXYZ\nligne3\najout");
        awaitServerText(server, "ligne1\nligneXYZ\nligne3\najout");
        assertEquals("l'ajout en fin tient", 3, server.changeCount);
        session.didChange("file:///demo.java", "ligne1\nligneXYZ");
        awaitServerText(server, "ligne1\nligneXYZ");
        assertEquals("la suppression au travers des lignes tient", 4, server.changeCount);
        session.shutdown();
    }

    /**
     * La version croît strictement PAR DOCUMENT : deux documents
     * alternés ne se partagent pas leur compteur (le défaut du
     * rapport — la version d'un document redescendait quand un
     * autre en montait, les serveurs y rejettent la notification).
     */
    @Test
    public void didChangeVersionsGrowPerDocument() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///a.java", "a1", "java");
        session.didOpen("file:///b.java", "b1", "java");
        session.didChange("file:///a.java", "a2");
        awaitChangeCount(server, 1);
        assertEquals("le document a porte la version 1", 1,
                server.lastChangeVersion.intValue());
        session.didChange("file:///b.java", "b2");
        awaitChangeCount(server, 2);
        assertEquals("le document b REPART À 1 (son compteur à lui)", 1,
                server.lastChangeVersion.intValue());
        session.didChange("file:///a.java", "a3");
        awaitChangeCount(server, 3);
        assertEquals("le document a monte à 2 sans redescendre", 2,
                server.lastChangeVersion.intValue());
        session.shutdown();
    }

    /** Attend que le serveur ait reçu le nombre de changements donné. */
    private static void awaitChangeCount(TrialServer server, int expected)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (server.changeCount < expected
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertEquals("le serveur a reçu ses changements", expected,
                server.changeCount);
    }

    /** Aucun écart net (les événements amortis s'annulent) : rien ne part. */
    @Test
    public void didChangeSkipsWhenNothingMoved() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "abc", "java");
        session.didChange("file:///demo.java", "abc");
        Thread.sleep(300L);
        assertEquals("aucune notification n'est partie", 0, server.changeCount);
        assertEquals("le serveur tient son texte", "abc", server.text);
        session.shutdown();
    }

    /** Sans ouverture, l'ombre manque : le texte entier repart (le repli). */
    @Test
    public void didChangeWithoutOpenSendsTheWholeText() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didChange("file:///demo.java", "texte entier");
        awaitServerText(server, "texte entier");
        assertEquals(1, server.changeCount);
        session.shutdown();
    }

    /**
     * Le serveur intégral (EmmyLua, la démo du sample) reçoit le texte
     * entier : une plage envoyée à un serveur intégral le
     * désynchroniserait — la négociation tranche.
     */
    @Test
    public void fullSyncServerReceivesTheWholeText() throws Exception {
        TrialServer server = new TrialServer();
        server.declaredSync = TextDocumentSyncKind.Full;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "ligne1\nligne2\nligne3", "java");
        session.didChange("file:///demo.java", "ligne1\nligneX\nligne3");
        awaitServerText(server, "ligne1\nligneX\nligne3");
        assertEquals("une notification sans plage", 1, server.changeCount);
        assertEquals("la notification ne porte pas de plage",
                null, server.lastChangeRange);
        session.shutdown();
    }

    /**
     * Le serveur silencieux (aucune capacité de synchronisation
     * déclarée) reçoit le texte entier aussi — le défaut sûr : la
     * notification sans plage reste légale pour tout serveur.
     */
    @Test
    public void silentSyncServerReceivesTheWholeText() throws Exception {
        TrialServer server = new TrialServer();
        server.declaredSync = null;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "abc", "java");
        session.didChange("file:///demo.java", "abd");
        awaitServerText(server, "abd");
        assertEquals("une notification sans plage", 1, server.changeCount);
        assertEquals("la notification ne porte pas de plage",
                null, server.lastChangeRange);
        session.shutdown();
    }

    /**
     * Attend que le serveur d'essai tienne le texte attendu (les
     * notifications traversent les tubes, elles arrivent un peu plus
     * tard que l'envoi).
     */
    private static void awaitServerText(TrialServer server, String expected)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (!expected.equals(server.text)) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("le serveur ne tient pas : " + server.text);
            }
            Thread.sleep(20L);
        }
    }

    /** Les fonctions nouvelles de l'éditeur de référence : la négociation des capacités. */
    @Test
    public void capabilitiesFollowTheDeclaration() throws Exception {
        TrialServer server = new TrialServer();
        server.declareAll = true;
        LspSession session = LspSession.beside(server, null);
        LspCapabilities before = session.capabilities();
        assertTrue("la liaison sans initialisation ne sait rien",
                !before.hover() && !before.definition() && !before.rename());
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        LspCapabilities capabilities = session.capabilities();
        assertTrue("le survol déclaré", capabilities.hover());
        assertTrue("la complétion déclarée", capabilities.completion());
        assertTrue("l'aide aux paramètres déclarée", capabilities.signatureHelp());
        assertTrue("la définition déclarée", capabilities.definition());
        assertTrue("les références déclarées", capabilities.references());
        assertTrue("le renommage déclaré", capabilities.rename());
        assertTrue("les corrections déclarées", capabilities.codeAction());
        assertTrue("le surlignage déclaré", capabilities.documentHighlight());
        assertTrue("le formatage déclaré", capabilities.formatting());
        assertTrue("les symboles du document déclarés", capabilities.documentSymbol());
        assertTrue("les plis du serveur déclarés", capabilities.foldingRange());
        assertTrue("les indices déclarés", capabilities.inlayHint());
        assertTrue("les jetons sémantiques déclarés", capabilities.semanticTokens());
        session.shutdown();
        LspSession silent = LspSession.beside(new TrialServer(), null);
        silent.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertTrue("le serveur silencieux ne déclare que le survol",
                silent.capabilities().hover() && !silent.capabilities().definition()
                        && !silent.capabilities().formatting());
        silent.shutdown();
    }

    /** L'aller-à la définition : les places des deux formes du protocole. */
    @Test
    public void definitionAnswersThePlaces() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspLocation> places = session.definition("file:///demo.java",
                new LspPosition(7, 15)).get(5, TimeUnit.SECONDS);
        assertEquals("deux places rendues", 2, places.size());
        assertEquals("la déclaration vit dans le document",
                "file:///demo.java", places.get(0).uri());
        assertEquals("la plage y suit", 2, places.get(0).range().start().line());
        assertEquals("l'autre document y reste",
                "file:///autre.java", places.get(1).uri());
        // la seconde forme du protocole (les liens) s'y adapte aussi
        server.definitionByLink = true;
        List<LspLocation> linked = session.definition("file:///demo.java",
                new LspPosition(7, 15)).get(5, TimeUnit.SECONDS);
        assertEquals("le lien rend une place", 1, linked.size());
        assertEquals("la cible du lien compte", "file:///demo.java", linked.get(0).uri());
        assertEquals("la plage cible suit", 2, linked.get(0).range().start().line());
        session.shutdown();
    }

    /** Les références : la déclaration compte selon la demande. */
    @Test
    public void referencesRespectTheDeclaration() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspLocation> withDeclaration = session.references("file:///demo.java",
                new LspPosition(7, 15), true).get(5, TimeUnit.SECONDS);
        assertEquals("la déclaration compte", 2, withDeclaration.size());
        List<LspLocation> withoutDeclaration = session.references("file:///demo.java",
                new LspPosition(7, 15), false).get(5, TimeUnit.SECONDS);
        assertEquals("sans la déclaration, l'usage seul", 1, withoutDeclaration.size());
        assertEquals("la plage de l'usage suit", 7, withoutDeclaration.get(0).range().start().line());
        session.shutdown();
    }

    /** Les corrections rapides : le titre et les remplacements des deux formes. */
    @Test
    public void codeActionsCarryTheEdits() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspCodeAction> actions = session.codeActions("file:///demo.java",
                new LspRange(new LspPosition(0, 0), new LspPosition(0, 1)),
                List.of()).get(5, TimeUnit.SECONDS);
        assertEquals("une action rendue", 1, actions.size());
        assertEquals("le titre suit", "Supprimer la parenthèse en trop",
                actions.get(0).title());
        assertEquals("le genre suit (l'import s'y distingue)", "quickfix.import",
                actions.get(0).kind());
        assertEquals("un remplacement porte", 1, actions.get(0).edits().size());
        assertEquals("la plage du remplacement suit",
                new LspPosition(0, 0), actions.get(0).edits().get(0).range().start());
        // l'ancienne forme du protocole (la carte par URI) s'y lit aussi
        server.renameByMap = true;
        List<LspCodeAction> mapped = session.codeActions("file:///demo.java",
                new LspRange(new LspPosition(0, 0), new LspPosition(0, 1)),
                List.of()).get(5, TimeUnit.SECONDS);
        assertEquals("l'action de la carte par URI porte ses remplacements",
                1, mapped.get(0).edits().size());
        session.shutdown();
    }

    /** L'ALLER AU SYMBOLE : la question part, la forme à plat y rentre entière. */
    @Test
    public void workspaceSymbolAnswersTheFlatForm() throws Exception {
        TrialServer server = new TrialServer();
        server.declareAll = true;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        assertTrue("la capacité se déclare",
                session.capabilities().workspaceSymbol());
        List<jo.pigma.lsp.LspWorkspaceSymbol> symbols = session
                .workspaceSymbol("tot").get(5, TimeUnit.SECONDS);
        assertEquals("la question posée se lit", "tot", server.lastSymbolQuery);
        assertEquals("les symboles se rendent", 2, symbols.size());
        assertEquals("le nom suit", "total", symbols.get(0).name());
        assertEquals("le genre suit", 6, symbols.get(0).kind());
        assertEquals("l'URI de la place suit", "file:///demo.java",
                symbols.get(0).location().uri());
        assertEquals("la ligne de la place suit", 0,
                symbols.get(0).location().range().start().line());
        assertEquals("le second symbole vit aussi", "graine",
                symbols.get(1).name());
        session.shutdown();
    }

    /** La préparation du renommage : la plage renommable du protocole. */
    @Test
    public void prepareRenameAnswersTheRange() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        LspRange renamable = session.prepareRename("file:///demo.java",
                new LspPosition(0, 2)).get(5, TimeUnit.SECONDS);
        assertTrue("la plage renommable suit",
                renamable != null && renamable.start().line() == 0
                        && renamable.end().character() == 4);
        session.shutdown();
    }

    /** Le renommage : les remplacements du document, le nom neuf dedans. */
    @Test
    public void renameAnswersTheEdits() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspTextEdit> edits = session.rename("file:///demo.java",
                new LspPosition(0, 2), "compte").get(5, TimeUnit.SECONDS);
        assertEquals("un remplacement rendu", 1, edits.size());
        assertEquals("le nom neuf s'y écrit", "compte", edits.get(0).newText());
        assertEquals("la plage renommée suit", 0, edits.get(0).range().start().line());
        server.renameByMap = true;
        List<LspTextEdit> mapped = session.rename("file:///demo.java",
                new LspPosition(0, 2), "compte").get(5, TimeUnit.SECONDS);
        assertEquals("l'ancienne forme du protocole porte pareil",
                "compte", mapped.get(0).newText());
        session.shutdown();
    }

    /** Le surlignage du document : les occurrences du symbole. */
    @Test
    public void documentHighlightAnswersTheRanges() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspRange> ranges = session.documentHighlight("file:///demo.java",
                new LspPosition(0, 2)).get(5, TimeUnit.SECONDS);
        assertEquals("deux occurrences surlignées", 2, ranges.size());
        assertEquals("la première plage suit", 0, ranges.get(0).start().line());
        assertEquals("la seconde plage suit", 3, ranges.get(1).start().line());
        session.shutdown();
    }

    /** Le formatage : les remplacements du document entier. */
    @Test
    public void formattingAnswersTheEdits() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspTextEdit> edits = session.formatting("file:///demo.java", 4, true)
                .get(5, TimeUnit.SECONDS);
        assertEquals("un remplacement rendu", 1, edits.size());
        assertEquals("les espaces de fin s'y coupent",
                new LspPosition(1, 6), edits.get(0).range().start());
        assertEquals("le remplacement est vide", "", edits.get(0).newText());
        session.shutdown();
    }

    /** Les symboles du document : la table des matières, les deux formes du protocole. */
    @Test
    public void documentSymbolAnswersTheOutline() throws Exception {
        TrialServer server = new TrialServer();
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspDocumentSymbol> symbols = session.documentSymbol("file:///demo.java")
                .get(5, TimeUnit.SECONDS);
        assertEquals("deux symboles rendus", 2, symbols.size());
        assertEquals("la méthode première", "essai", symbols.get(0).name());
        assertEquals("son genre suit (6 : méthode)", 6, symbols.get(0).kind());
        assertEquals("la sélection du nom suit", 4,
                symbols.get(0).selectionRange().start().character());
        assertEquals("le champ second", "MAX", symbols.get(1).name());
        assertEquals("le genre du champ suit (8 : champ)", 8, symbols.get(1).kind());
        // la forme à plat du protocole (l'information) s'y adapte aussi
        server.symbolByInfo = true;
        List<LspDocumentSymbol> flat = session.documentSymbol("file:///demo.java")
                .get(5, TimeUnit.SECONDS);
        assertEquals("la forme à plat rend son symbole", 1, flat.size());
        assertEquals("le nom suit", "essai", flat.get(0).name());
        assertEquals("la place y vaut la sélection", 4,
                flat.get(0).selectionRange().start().character());
        session.shutdown();
    }

    /** Les plis du serveur : la plage de lignes repliable. */
    @Test
    public void foldingRangesAnswerTheBlocks() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspFoldingRange> folds = session.foldingRanges("file:///demo.java")
                .get(5, TimeUnit.SECONDS);
        assertEquals("un pli rendu", 1, folds.size());
        assertEquals("l'en-tête du pli suit", 2, folds.get(0).startLine());
        assertEquals("la fin du pli suit", 4, folds.get(0).endLine());
        session.shutdown();
    }

    /** Les indices dans le texte : l'étiquette à la position donnée. */
    @Test
    public void inlayHintsAnswerTheLabels() throws Exception {
        LspSession session = LspSession.beside(new TrialServer(), null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspInlayHint> hints = session.inlayHints("file:///demo.java",
                new LspRange(new LspPosition(0, 0), new LspPosition(3, 0)))
                .get(5, TimeUnit.SECONDS);
        assertEquals("un indice rendu", 1, hints.size());
        assertEquals("l'étiquette suit", "2 usage(s)", hints.get(0).label());
        assertEquals("la position suit", 0, hints.get(0).position().line());
        assertEquals("la colonne suit", 18, hints.get(0).position().character());
        session.shutdown();
    }

    /** Les jetons sémantiques : l'encodage relatif se décode à la légende. */
    @Test
    public void semanticTokensDecodeAgainstTheLegend() throws Exception {
        TrialServer server = new TrialServer();
        server.declareAll = true;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        List<LspSemanticToken> tokens = session.semanticTokens("file:///demo.java")
                .get(5, TimeUnit.SECONDS);
        assertEquals("deux jetons rendus", 2, tokens.size());
        assertEquals("le premier genre suit (la légende)",
                "constant", tokens.get(0).type());
        assertEquals("sa plage suit", 10, tokens.get(0).range().start().character());
        assertEquals("sa longueur suit", 13, tokens.get(0).range().end().character());
        assertEquals("son modificateur suit (la légende)",
                List.of("declaration"), tokens.get(0).modifiers());
        assertEquals("le second genre suit", "function", tokens.get(1).type());
        assertEquals("sa ligne suit", 2, tokens.get(1).range().start().line());
        assertEquals("sa colonne suit", 4, tokens.get(1).range().start().character());
        assertTrue("aucun modificateur sur le second",
                tokens.get(1).modifiers().isEmpty());
        session.shutdown();
    }

    // =====================================================================
    // LE FIL ÉCRIVAIN — les écritures au serveur ne gèlent plus le fil
    // d'appel. Le terrain : « il y a parfois des ANR quand je tape » —
    // le didChange PLEIN TEXTE (la synchronisation déclarée du serveur
    // in-process) remplissait le tube de la liaison, le serveur y
    // analysait sans lire, l'écriture gélait le FIL D'INTERFACE.
    // =====================================================================

    /**
     * Le serveur qui TRAVAILLE sans lire : son didChange tient le fil
     * du protocole (l'analyse du serveur in-process), le client y
     * envoie quand même — l'ordre d'arrivée s'y compte, la complétion
     * s'y laisse COUPER (le {@code CancelChecker} du protocole).
     */
    private static final class BusyServer implements LanguageServer,
            TextDocumentService {

        /** Vrai : le premier didChange y TIENT jusqu'au compte à rebours. */
        volatile boolean hold;

        /** Le compte à rebours qui libère le didChange tenu. */
        final java.util.concurrent.CountDownLatch working =
                new java.util.concurrent.CountDownLatch(1);

        /** La sieste de chaque didChange (ms) quand il ne tient pas. */
        volatile long napMs;

        /** Le nombre de didChange arrivés. */
        final java.util.concurrent.atomic.AtomicInteger changes =
                new java.util.concurrent.atomic.AtomicInteger();

        /** L'ordre d'arrivée des messages (leurs noms, dans l'ordre). */
        final List<String> arrivals = java.util.Collections
                .synchronizedList(new java.util.ArrayList<>());

        /**
         * Vrai : la complétion y reste EN VOL (jamais répondue — la
         * coupe du framework y vit) ; faux : elle répond une liste
         * vide d'emblée.
         */
        volatile boolean completionWaits;

        /**
         * La complétion EN VOL côté serveur : le cadre y annule le
         * futur quand {@code $/cancelRequest} arrive (RemoteEndpoint
         * cancel le futur reçu) — le test y lit la coupe.
         */
        final java.util.concurrent.atomic.AtomicReference<CompletableFuture<
                Either<List<CompletionItem>, CompletionList>>> flying =
                new java.util.concurrent.atomic.AtomicReference<>();

        @Override
        public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
            ServerCapabilities capabilities = new ServerCapabilities();
            capabilities.setTextDocumentSync(TextDocumentSyncKind.Full);
            return CompletableFuture.completedFuture(new InitializeResult(capabilities));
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
        public org.eclipse.lsp4j.services.WorkspaceService getWorkspaceService() {
            return new org.eclipse.lsp4j.services.WorkspaceService() {
                @Override
                public void didChangeConfiguration(
                        org.eclipse.lsp4j.DidChangeConfigurationParams params) {
                }

                @Override
                public void didChangeWatchedFiles(
                        org.eclipse.lsp4j.DidChangeWatchedFilesParams params) {
                }
            };
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            arrivals.add("didOpen");
        }

        @Override
        public void didChange(DidChangeTextDocumentParams params) {
            arrivals.add("didChange" + changes.incrementAndGet());
            if (hold) {
                try {
                    working.await(20L, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            } else if (napMs > 0L) {
                try {
                    Thread.sleep(napMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        @Override
        public void didSave(DidSaveTextDocumentParams params) {
        }

        @Override
        public void didClose(DidCloseTextDocumentParams params) {
        }

        @Override
        public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(
                CompletionParams params) {
            arrivals.add("completion");
            if (!completionWaits) {
                return CompletableFuture.completedFuture(Either.forLeft(List.of()));
            }
            CompletableFuture<Either<List<CompletionItem>, CompletionList>> answer =
                    new CompletableFuture<>();
            flying.set(answer);
            return answer;
        }
    }

    /**
     * LE FIL D'APPEL NE GÈLE JAMAIS SUR LE TUBE PLEIN : le serveur tient
     * son didChange (il analyse — il ne lit plus), le client y pousse
     * DEUX didChange PLEIN TEXTE de 300 Ko (plus que le tube de la
     * liaison) — le fil écrivain prend le gel à sa place, le fil
     * d'appel rend LA MAIN. Le défaut du terrain : l'écriture vivait au
     * fil d'appel (le fil d'interface de l'atelier — l'ANR de la
     * frappe) ; le test y serait resté COLLÉ au second didChange.
     */
    @Test(timeout = 30_000L)
    public void theCallingThreadNeverBlocksOnTheFullPipe() throws Exception {
        BusyServer server = new BusyServer();
        server.hold = true;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        // 300 Ko : plus que le tube de la liaison — l'écriture y gèle
        // tant que le serveur ne lit pas
        String big = "x".repeat(300 * 1024);
        session.didOpen("file:///demo.java", big, "java");
        long start = System.nanoTime();
        session.didChange("file:///demo.java", big + "y");
        session.didChange("file:///demo.java", big + "z");
        long heldMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue("le fil d'appel rend la main (" + heldMs + " ms)",
                heldMs < 1_500L);
        // le serveur se réveille : les deux didChange y finissent
        server.working.countDown();
        long deadline = System.currentTimeMillis() + 10_000L;
        while (server.changes.get() < 2
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertEquals("les deux didChange arrivent", 2, server.changes.get());
        session.shutdown();
    }

    /**
     * L'ORDRE DU PROTOCOLE TIENT AU FIL ÉCRIVAIN : la notification
     * d'avant la requête y arrive DEVANT (le didChange doit devancer la
     * complétion qui l'interroge — le serveur répondrait sur le texte
     * d'avant sinon). La sieste du didChange y étire l'écart : une
     * requête qui CONTOURNERAIT le fil y sauterait devant.
     */
    @Test(timeout = 30_000L)
    public void theProtocolOrderHoldsOnTheWriterThread() throws Exception {
        BusyServer server = new BusyServer();
        server.napMs = 400L;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        session.didOpen("file:///demo.java", "abc", "java");
        // la notification part, le serveur y dort 400 ms — la requête
        // part JUSTE APRÈS depuis le MÊME fil : elle ne peut pas le
        // devancer
        session.didChange("file:///demo.java", "abcd");
        List<LspCompletionItem> candidates = session.completion(
                "file:///demo.java", new LspPosition(0, 4)).get(5, TimeUnit.SECONDS);
        assertTrue("la complétion répond", candidates.isEmpty());
        assertEquals("le didChange arrive devant la complétion",
                List.of("didOpen", "didChange1", "completion"),
                server.arrivals);
        session.shutdown();
    }

    /**
     * L'ANNULATION SE PROPAGE AU FIL : la coupe du futur rendu retire la
     * requête ({@code $/cancelRequest} part au serveur — lsp4j l'envoie
     * à l'annulation du futur DE LA REQUÊTE, jamais d'un dérivé) — le
     * cadre du serveur y COUPE le futur reçu (RemoteEndpoint cancel le
     * futur de la requête en vol). L'anti-rebond du popup en vit (la
     * frappe retire la requête d'avant).
     */
    @Test(timeout = 30_000L)
    public void theCancellationReachesTheWire() throws Exception {
        BusyServer server = new BusyServer();
        server.completionWaits = true;
        LspSession session = LspSession.beside(server, null);
        session.initialize("pigma-test").get(5, TimeUnit.SECONDS);
        LspSession.CompletionRequest request = session.completionCancellable(
                "file:///demo.java", new LspPosition(0, 0));
        // la requête vole : le serveur y tient son futur sans réponse
        long deadline = System.currentTimeMillis() + 5_000L;
        while (server.flying.get() == null
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertNotNull("la complétion arrive au serveur", server.flying.get());
        assertTrue("la coupe se dit", request.cancel());
        long cutDeadline = System.currentTimeMillis() + 5_000L;
        while ((server.flying.get() == null || !server.flying.get().isCancelled())
                && System.currentTimeMillis() < cutDeadline) {
            Thread.sleep(20L);
        }
        assertNotNull("le futur du serveur vit",
                server.flying.get());
        assertTrue("le $/cancelRequest atteint le serveur (son futur y est coupé)",
                server.flying.get().isCancelled());
        session.shutdown();
    }
}
