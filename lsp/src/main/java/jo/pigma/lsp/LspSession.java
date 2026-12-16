package jo.pigma.lsp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.ClientInfo;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionContext;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DeclarationParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.ImplementationParams;
import org.eclipse.lsp4j.TypeDefinitionParams;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.FoldingRange;
import org.eclipse.lsp4j.FoldingRangeRequestParams;
import org.eclipse.lsp4j.FormattingOptions;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintParams;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.TextDocumentSyncOptions;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceSymbolParams;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.TextDocumentPositionParams;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;

/**
 * La liaison cliente : lsp4j porte le protocole (les requêtes partent
 * par le proxy du serveur, les réponses y reviennent, le JSON-RPC et
 * gson vivent dessous), la liaison n'ajoute que le vocabulaire du
 * dépôt — les types du domaine, l'écouteur des notifications, la
 * synchronisation du document par delta, l'arrêt propre. Trois
 * raccordements : {@link #beside(LanguageServer, Listener)} (le
 * serveur dans le même processus — les tubes), {@link #overProcess}
 * (un serveur lancé, le cadrage vit dans lsp4j) et {@link #over}
 * (des flux donnés).
 */
public final class LspSession {

    /**
     * La taille des tubes de la liaison partagée ({@link #beside}) : le
     * défaut du protocole partagé ne porte que 1024 octets — un didChange
     * plein texte y remplit le tampon d'un souffle. Le large tampon y
     * respire ; le fil écrivain (voir son champ) tient le reste.
     */
    private static final int PIPE_SIZE = 1 << 18;

    /**
     * L'écouteur des notifications du serveur : les diagnostics
     * publiés et les messages de journal. Les méthodes courent sur le
     * fil de lecture de lsp4j — l'hôte marshalle vers son fil
     * d'interface.
     */
    public interface Listener {

        /**
         * Le canal de la liaison s'est fermé (le lecteur lsp4j en
         * témoigne : le serveur est mort ou le tube a cassé — le
         * scénario du serveur réel qui tombe juste après sa
         * réponse d'initialisation). L'hôte y range son état et
         * l'écran y dit la liaison morte (le toast de l'app).
         *
         * @param byServer vrai quand la fermeture vient du serveur
         *                  (mort du processus), faux quand la
         *                  liaison se débranche elle-même
         */
        default void onStopped(boolean byServer) {
        }

        /**
         * Le serveur publie les diagnostics d'un document : la liste
         * ENTIÈRE remplace la précédente (le protocole est à
         * remplacement).
         *
         * @param uri         le document concerné
         * @param diagnostics la liste complète, jamais {@code null}
         */
        default void onDiagnostics(String uri, List<LspDiagnostic> diagnostics) {
        }

        /**
         * LE SERVEUR DEMANDE DE MODIFIER LES DOCUMENTS
         * ({@code workspace/applyEdit} — les correctifs par commande,
         * les refactorisations, l'organisation des imports) : l'hôte
         * pose les remplacements (le courant, puis les autres fichiers
         * qu'il tient) et répond vrai quand TOUT est posé. La
         * réponse peut venir plus tard (le fil d'interface). Sans
         * gestionnaire, le serveur apprend que rien n'a été posé.
         *
         * @param label le libellé du serveur (peut être null)
         * @param edits les remplacements par URI, jamais null
         * @return le futur du verdict (vrai : tout posé)
         */
        default CompletableFuture<Boolean> onApplyEdit(String label,
                java.util.Map<String, List<LspTextEdit>> edits) {
            return CompletableFuture.completedFuture(Boolean.FALSE);
        }

        /**
         * Le serveur journalise un message.
         *
         * @param message le texte
         */
        default void onLogMessage(String message) {
        }

        /**
         * Le serveur MONTRE un message à l'utilisateur
         * (window/showMessage — la fenêtre du protocole) : l'hôte y
         * pose son toast ou sa bannière, la sévérité du protocole
         * (1 erreur, 2 avertissement, 3 information, 4 indice)
         * porte le ton.
         *
         * @param message  le texte à montrer, jamais null
         * @param severity la sévérité du protocole (0 : absente)
         */
        default void onShowMessage(String message, int severity) {
        }

        /**
         * La progression d'un travail du serveur ({@code $/progress}
         * — l'indexation du serveur de langage en tête) : chaque phase
         * y remonte, la naissance ({@code begin}) porte le titre, les
         * comptes rendus ({@code report}) le message et le pourcentage,
         * la fin ({@code end}) referme le travail. L'hôte y lit l'état
         * de ses serveurs EN DIRECT (la carte d'indexation de l'atelier).
         *
         * @param token    le jeton du travail (le serveur le crée par
         *                 {@code window/workDoneProgress/create})
         * @param progress la phase décodée, jamais null
         */
        default void onProgress(String token, LspProgress progress) {
        }

        /**
         * L'écouteur VEUT-IL la progression ? La capacité client
         * {@code window.workDoneProgress} ne se déclare QUE sur son
         * verdict (la discipline du dépôt demeure : rien ne se
         * déclare sans gestionnaire) — un écouteur qui ne surcharge
         * pas cette méthode ne reçoit rien et le serveur se tait.
         *
         * @return vrai quand l'hôte branché lit la progression
         */
        default boolean wantsProgress() {
            return false;
        }
    }

    /** Ce que l'arrêt doit fermer (le processus, les tubes — pas les flux d'autrui). */
    private final List<AutoCloseable> toClose;

    /**
     * LE FIL ÉCRIVAIN — TOUTES les écritures au serveur y passent (un
     * seul fil, FIFO : l'ORDRE DU PROTOCOLE y tient — la notification
     * d'avant la requête y arrive devant). Le défaut du terrain : le
     * fil d'appel écrivait LUI-MÊME au tube (le didChange du texte
     * ENTIER — la synchronisation pleine du serveur — depuis le fil
     * d'interface) ; le tube de la liaison partagée ne porte que 1024
     * octets de tampon, le serveur in-process y lit ses messages sur
     * UN fil — pendant son analyse (la complétion du classpath), il
     * ne lit PAS, le tampon se remplit, l'écriture y GÈLE le fil
     * d'interface : l'ANR de la frappe. Le fil écrivain prend le gel
     * à sa place (les messages y attendent en file — l'écran ne les
     * voit jamais), le fil d'appel ne fait qu'y REMETTRE.
     */
    private final java.util.concurrent.ExecutorService writer;

    /**
     * Le proxy distant ENVELOPPÉ DU FIL ÉCRIVAIN — le standard et les
     * requêtes expérimentales (le même billet, les deux contrats).
     */
    private final LanguageServer remote;

    /**
     * La racine de l'espace de travail de la négociation (les
     * serveurs réels s'y orientent — EmmyLua y lit ses ressources).
     */
    private String rootUri = "file:///";
    /**
     * Les versions des documents ouverts : une par URI, la stricte
     * croissance s'y tient par document (le protocole l'exige par
     * identifiant — un compteur unique partagé faisait redescendre la
     * version d'un document quand un autre en montait, les serveurs
     * y rejettent la notification).
     */
    private final java.util.Map<String, java.util.concurrent.atomic.AtomicInteger>
            documentVersions = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Le genre de synchronisation négocié à l'initialisation : vrai —
     * le serveur déclare l'incrémental, les changements partent par
     * plage ; faux — le serveur veut le texte entier (EmmyLua, le
     * serveur de démonstration du sample) ou ne dit rien (le défaut
     * sûr : la notification sans plage est légale partout).
     */
    private volatile boolean incrementalSync;

    /**
     * Ce que le serveur a déclaré savoir (la négociation de
     * l'initialisation l'a rempli — NONE avant).
     */
    private volatile LspCapabilities capabilities = LspCapabilities.NONE;

    /**
     * La légende des jetons sémantiques du serveur (les genres et les
     * modificateurs, dans l'ordre des indices de la réponse) — la
     * négociation de l'initialisation la remplit.
     */
    private volatile List<String> semanticTokenTypes = List.of();

    /** Les modificateurs de la légende des jetons sémantiques. */
    private volatile List<String> semanticTokenModifiers = List.of();

    /**
     * L'ombre du dernier texte synchronisé par document : la base du
     * delta — la plage d'un changement s'y lit dans les coordonnées du
     * document AVANT le changement (le protocole l'exige).
     */
    private final Map<String, String> documentShadows = new HashMap<>();

    private volatile boolean running;

    /**
     * LE SERVICE DES REQUÊTES EXPÉRIMENTALES du serveur (le Go-to-Super,
     * la décompilation) : le MÊME proxy que le standard — le lanceur
     * porte les DEUX contrats à sa construction (la clé du fil : le
     * typage des réponses s'y résout). Null si le proxy assemblé ne
     * porte que le standard (un serveur inconnu).
     */
    private final ExperimentalService experimental;

    private LspSession(Launcher<LanguageServer> launcher, List<AutoCloseable> toClose,
            java.util.Map<String, List<org.eclipse.lsp4j.Diagnostic>> rawDiagnostics,
            Listener listener) {
        this.rawDiagnostics = rawDiagnostics;
        this.toClose = toClose;
        this.listener = listener;
        this.running = true;
        this.writer = java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "lsp-ecrivain");
            thread.setDaemon(true);
            return thread;
        });
        this.remote = onWriter(launcher.getRemoteProxy());
        this.experimental = remote instanceof ExperimentalService service
                ? service : null;
    }

    /**
     * Le service ENVELOPPÉ DU FIL ÉCRIVAIN : chaque appel y part au fil
     * — la REQUÊTE (le futur du protocole) y est envoyée puis rendue,
     * la NOTIFICATION (le void) y part seule, le sous-service (le
     * service du document, celui de l'espace) s'y enveloppe aussi (son
     * appel ne doit pas contourner le fil). L'ORDRE FIFO y tient (un
     * seul fil, la file est l'ordre d'appel) — le protocole l'exige :
     * le didChange doit devancer la complétion qui l'interroge.
     *
     * @param service le service nu du lanceur, jamais null
     * @return le même service, ses écritures au fil
     */
    private <T> T onWriter(T service) {
        List<Class<?>> faces = new ArrayList<>();
        for (Class<?> type = service.getClass(); type != null;
                type = type.getSuperclass()) {
            for (Class<?> face : type.getInterfaces()) {
                if (!faces.contains(face)) {
                    faces.add(face);
                }
            }
        }
        Object wrapped = java.lang.reflect.Proxy.newProxyInstance(
                service.getClass().getClassLoader(),
                faces.toArray(new Class<?>[0]),
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        if ("equals".equals(method.getName()) && args != null) {
                            return proxy == args[0];
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("toString".equals(method.getName())) {
                            return "au-fil-ecrivain(" + service + ")";
                        }
                        return null;
                    }
                    Class<?> answer = method.getReturnType();
                    if (CompletableFuture.class.isAssignableFrom(answer)) {
                        return writerCall(() -> {
                            try {
                                @SuppressWarnings("unchecked")
                                CompletableFuture<?> ticket =
                                        (CompletableFuture<?>) method.invoke(service, args);
                                return ticket;
                            } catch (java.lang.reflect.InvocationTargetException target) {
                                throw new java.util.concurrent.CompletionException(
                                        target.getCause() == null ? target : target.getCause());
                            } catch (IllegalAccessException impossible) {
                                // une méthode PUBLIQUE d'interface : la
                                // réflexion n'y refuse jamais — le mort
                                // théorique se dit quand même
                                throw new IllegalStateException(impossible);
                            }
                        });
                    }
                    if (answer == org.eclipse.lsp4j.services.TextDocumentService.class
                            || answer == org.eclipse.lsp4j.services.WorkspaceService.class) {
                        return onWriter(method.invoke(service, args));
                    }
                    // LA NOTIFICATION (le void) : l'ordre FIFO y suffit,
                    // l'appelant n'attend jamais
                    try {
                        writer.execute(() -> {
                            try {
                                method.invoke(service, args);
                            } catch (Exception sendFailed) {
                                // le canal peut être mort : la
                                // notification ne remonte jamais
                            }
                        });
                    } catch (Exception queueClosed) {
                        // la liaison s'est arrêtée : l'écouteur le dira
                    }
                    return null;
                });
        @SuppressWarnings("unchecked")
        T cast = (T) wrapped;
        return cast;
    }

    /**
     * LA REQUÊTE AU FIL : l'envoi part au fil écrivain (FIFO — il y
     * suit les notifications d'avant), la réponse du billet rend au
     * futur rendu. L'ANNULATION du futur rendu COUPE la requête : le
     * billet du fil ({@code $/cancelRequest} — lsp4j l'envoie à
     * l'annulation du futur DE LA REQUÊTE, jamais d'un dérivé) s'y
     * annule avec — l'anti-rebond du popup en vit.
     *
     * @param call l'envoi de la requête (au fil)
     * @return le futur de la réponse, coupable à l'annulation
     */
    private CompletableFuture<Object> writerCall(
            java.util.function.Supplier<CompletableFuture<?>> call) {
        CompletableFuture<Object> answer = new CompletableFuture<>();
        java.util.concurrent.atomic.AtomicReference<CompletableFuture<?>> ticket =
                new java.util.concurrent.atomic.AtomicReference<>();
        CompletableFuture<CompletableFuture<?>> sending;
        try {
            sending = CompletableFuture.supplyAsync(call::get, writer);
        } catch (Exception queueClosed) {
            // la liaison s'est arrêtée : la requête ne partira pas
            return CompletableFuture.failedFuture(queueClosed);
        }
        sending.whenComplete((wire, failure) -> {
            if (failure != null) {
                answer.completeExceptionally(failure.getCause() == null
                        ? failure : failure.getCause());
                return;
            }
            ticket.set(wire);
            if (answer.isCancelled()) {
                // coupée pendant l'envoi : le billet part quand même
                // (le fil l'a pris) — la coupe lui dit son annulation
                wire.cancel(true);
                return;
            }
            wire.whenComplete((value, wireFailure) -> {
                if (wireFailure != null) {
                    answer.completeExceptionally(wireFailure);
                } else {
                    answer.complete(value);
                }
            });
        });
        answer.whenComplete((value, failure) -> {
            if (failure instanceof java.util.concurrent.CancellationException) {
                sending.cancel(true);
                CompletableFuture<?> wire = ticket.get();
                if (wire != null) {
                    wire.cancel(true);
                }
            }
        });
        return answer;
    }

    /**
     * LE LANCEUR DU CLIENT AUX DEUX CONTRATS — le standard
     * ({@link LanguageServer}) PLUS les requêtes expérimentales
     * ({@link ExperimentalService}) : c'est la CLÉ DU FIL, le
     * diagnostic du goto riche — le typage des RÉPONSES se résout dans
     * le lanceur par ses INTERFACES DISTANTES, un proxy d'interface
     * seul ({@code ServiceEndpoints.toServiceObject}) laisse la
     * réponse non typée, NULLE en silence.
     *
     * @param endpoint le client du protocole (les notifications)
     * @param input    ce que le serveur écrit
     * @param output   ce que la liaison écrit au serveur
     * @return le lanceur démarrable, son proxy porte les deux contrats
     */
    private static Launcher<LanguageServer> clientLauncher(ClientEndpoint endpoint,
            InputStream input, OutputStream output) {
        // Les DEUX contrats du fil : le standard PLUS les requêtes
        // expérimentales — le typage des RÉPONSES s'y résout (un proxy
        // d'interface seul laisse la réponse non typée, nulle en
        // silence). Le cast brut traverse la variance de la signature
        // lsp4j (les interfaces ne se covarient pas en réflexion).
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Collection<Class<? extends LanguageServer>> contracts =
                (java.util.Collection) java.util.List.of(
                        LanguageServer.class, ExperimentalService.class);
        return new Launcher.Builder<LanguageServer>()
                .setLocalService(endpoint)
                .setRemoteInterfaces(contracts)
                .setClassLoader(LanguageServer.class.getClassLoader())
                .setInput(input)
                .setOutput(output)
                .create();
    }

    /**
     * La liaison au-dessus d'un serveur DU MÊME processus : deux paires
     * de tubes, un lanceur de chaque côté — le serveur reçoit le
     * client par LES CONVENTIONS DU CÂBLAGE ({@link #wireClient} :
     * {@code LanguageClientAware}, {@code connect},
     * {@code setClient} — le client riche y vit en proxy), les
     * messages ne quittent jamais la machine.
     *
     * @param server   le serveur de langage (le vôtre, ou un de démonstration)
     * @param listener l'écouteur des notifications, null pour ignorer
     * @return la liaison démarrée
     * @throws IOException si les tubes ne se posent pas
     */
    public static LspSession beside(LanguageServer server, Listener listener)
            throws IOException {
        Objects.requireNonNull(server);
        // LES TUBES LARGE : le défaut du protocole partagé ne portait
        // que 1024 octets de tampon — le didChange du texte ENTIER y
        // remplissait le tampon dès la première synchronisation, le
        // fil écrivain y gelait le temps que le serveur lise (et le fil
        // d'interface gelait avec lui avant le fil écrivain). Le
        // large tampon y respire (256 Ko) ; le fil écrivain tient le
        // reste — jamais le gel ne remonte au fil d'interface.
        PipedInputStream clientIn = new PipedInputStream(PIPE_SIZE);
        PipedOutputStream serverOut = new PipedOutputStream(clientIn);
        PipedInputStream serverIn = new PipedInputStream(PIPE_SIZE);
        PipedOutputStream clientOut = new PipedOutputStream(serverIn);
        ClientEndpoint endpoint = new ClientEndpoint(listener);
        Launcher<LanguageServer> clientSide = clientLauncher(
                endpoint, clientIn, clientOut);
        java.util.concurrent.Future<Void> listening = clientSide.startListening();
        Launcher<LanguageClient> serverSide = LSPLauncher.createServerLauncher(
                server, serverIn, serverOut);
        serverSide.startListening();
        wireClient(server, serverSide.getRemoteProxy());
        LspSession session = new LspSession(clientSide, new ArrayList<>(),
                endpoint.rawDiagnostics, endpoint.listener);
        // la mort du canal se voit AUSSI en processus partagé (le
        // harnais y ferme les canaux sous la façade : l'état y
        // apprend la liaison morte — le même droit que le hors
        // processus)
        session.watchReader(listening, listener);
        // l'arrêt ferme d'abord les écritures : chaque lecteur voit la
        // fin de flux (pas de tube cassé), puis les lectures se
        // ferment — les tubes meurent avec la liaison
        session.toClose.add(() -> {
            serverOut.close();
            clientOut.close();
            Thread.sleep(50L);
            clientIn.close();
            serverIn.close();
        });
        return session;
    }

    /**
     * LE CÂBLAGE DU CLIENT AU SERVEUR EN PROCESSUS PARTAGÉ — les
     * conventions du client. lsp4j ne câble JAMAIS le client à la
     * place du lanceur : chaque serveur réel choisit sa porte. Les
     * quatre connues y vivent, dans l'ordre de préférence :
     * <ol>
     *   <li>{@link LanguageClientAware#connect} — LE raccordement
     *       standard de lsp4j ;</li>
     *   <li>une méthode publique {@code connect(LanguageClient)} —
     *       la convention répandue des serveurs maison ;</li>
     *   <li>une méthode publique {@code setClient(LanguageClient)} —
     *       l'autre convention répandue ;</li>
     *   <li>une méthode publique {@code connect(T)} ou
     *       {@code setClient(T)} où {@code T} est une INTERFACE
     *       qui étend {@code LanguageClient} — un serveur au CLIENT
     *       RICHE (ses notifications propres, une piste de forge) :
     *       le client y passe en PROXY DYNAMIQUE, le protocole
     *       standard voyage au client vrai, les méthodes propres au
     *       serveur se taisent honnêtement (une notification qui ne
     *       peut pas voyager se jette — le serveur n'en meurt
     *       jamais, la réponse qui ne peut partir rend son défaut).</li>
     * </ol>
     * Aucune convention trouvée : le serveur vit sans canal de
     * retour (honnête — ses publications n'atteindront jamais la
     * liaison, le lecteur le dit par l'absence).
     *
     * @param server le serveur de langage, jamais {@code null}
     * @param client le client du protocole (le proxy distant du
     *               lanceur), jamais {@code null}
     */
    static void wireClient(Object server, LanguageClient client) {
        // 1 — LE raccordement standard de lsp4j
        if (server instanceof LanguageClientAware aware) {
            aware.connect(client);
            return;
        }
        Class<?> type = server.getClass();
        for (java.lang.reflect.Method method : type.getMethods()) {
            if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
                continue;
            }
            String name = method.getName();
            if (method.getParameterCount() != 1
                    || (!"connect".equals(name) && !"setClient".equals(name))) {
                continue;
            }
            Class<?> parameter = method.getParameterTypes()[0];
            if (!parameter.isInterface()
                    || !LanguageClient.class.isAssignableFrom(parameter)) {
                continue;
            }
            method.setAccessible(true);
            try {
                if (parameter == LanguageClient.class) {
                    // 2 et 3 — la convention standard : le client vrai
                    method.invoke(server, client);
                } else {
                    // 4 — LE CLIENT RICHE : le proxy dynamique porte
                    // le protocole, les méthodes propres se taisent
                    method.invoke(server, richProxy(parameter, client));
                }
                return;
            } catch (ReflectiveOperationException wiringFailed) {
                // la convention existe mais refuse : la suivante
                // s'essaie (un setter qui jette n'est pas un câblage)
            }
        }
    }

    /**
     * Le proxy dynamique d'un client riche : l'interface propre au
     * serveur y vit PAR-DESSUS le client standard — chaque méthode
     * du protocole part au client vrai, chaque méthode propre au
     * serveur (une notification qui ne peut pas voyager sur
     * l'interface standard) se tait (le retour honnête y répond :
     * rien posé, aucun avenir pendu).
     *
     * @param richInterface l'interface du client attendue par le
     *                       serveur (elle étend LanguageClient)
     * @param client         le client du protocole, jamais null
     * @return le proxy implémentant l'interface riche
     */
    private static Object richProxy(Class<?> richInterface,
            LanguageClient client) {
        return java.lang.reflect.Proxy.newProxyInstance(
                richInterface.getClassLoader(),
                new Class<?>[] {richInterface},
                (proxy, method, args) -> {
                    Class<?> declaring = method.getDeclaringClass();
                    if (declaring == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> proxy == args[0];
                            case "hashCode" -> System.identityHashCode(proxy);
                            default -> proxy.getClass().getInterfaces()[0]
                                    .getSimpleName() + "(pigma)";
                        };
                    }
                    // le protocole standard part au client vrai
                    if (declaring.isInstance(client)) {
                        try {
                            return method.invoke(client, args);
                        } catch (ReflectiveOperationException forwarded) {
                            if (forwarded.getCause() instanceof RuntimeException thrown) {
                                throw thrown;
                            }
                            return honestDefault(method.getReturnType());
                        }
                    }
                    // la méthode propre au serveur : elle ne peut pas
                    // voyager — elle se tuit (notification sans effet,
                    // réponse au défaut honnête)
                    return honestDefault(method.getReturnType());
                });
    }

    /**
     * Le retour honnête d'une méthode qui ne peut pas voyager : rien
     * pour les notifications, un avenir tenu pour les réponses (le
     * serveur n'attend jamais en vain).
     *
     * @param returnType le type de retour de la méthode
     * @return null pour un retour nul, l'avenir vide sinon
     */
    private static Object honestDefault(Class<?> returnType) {
        if (CompletableFuture.class.isAssignableFrom(returnType)) {
            return CompletableFuture.completedFuture(null);
        }
        return null;
    }

    /**
     * La liaison à un serveur lancé : lsp4j cadre les messages
     * (Content-Length) sur l'entrée et la sortie standard du processus.
     *
     * @param process  le serveur démarré, ses canaux vivants
     * @param listener l'écouteur des notifications, null pour ignorer
     * @return la liaison démarrée
     */
    public static LspSession overProcess(Process process, Listener listener) {
        Objects.requireNonNull(process);
        LspSession session = over(process.getInputStream(),
                process.getOutputStream(), listener);
        // LE STDERR SE DRAINE (D8) : un serveur bavard sur son erreur
        // remplit le tuyau, l'écriture s'y bloque, le serveur se fige
        // — le fil de vidange le jette au journal, le processus respire
        Thread stderrDrain = new Thread(() -> {
            try {
                process.getErrorStream().transferTo(System.err);
            } catch (Exception drainFailed) {
                // le processus peut mourir avant le fil : le vidage
                // s'arrête de soi
            }
        }, "pigma-lsp-stderr");
        stderrDrain.setDaemon(true);
        stderrDrain.start();
        // L'ARRÊT EN DEUX TEMPS (D8) : le shutdown/exit du protocole
        // est déjà parti (la fermeture ordonnée de la façade) — le
        // processus reçoit sa grâce, puis le tue-loup borné
        session.toClose.add(() -> {
            try {
                if (!process.waitFor(500L, TimeUnit.MILLISECONDS)) {
                    process.destroy();
                    if (!process.waitFor(500L, TimeUnit.MILLISECONDS)) {
                        process.destroyForcibly();
                    }
                }
            } catch (InterruptedException waitInterrupted) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        });
        return session;
    }

    /**
     * La racine de l'espace de travail des négociations qui
     * suivent (l'initialize la porte aux serveurs réels — la
     * référence y pose l'URI du projet ; l'app y pose le DOSSIER
     * de travail du serveur : une URI de dossier PROPRE, sans
     * fragment « .. » — les serveurs réels la normalisent mal).
     *
     * @param uri l'URI racine (un dossier), jamais null
     */
    public void setRootUri(String uri) {
        rootUri = Objects.requireNonNull(uri);
    }

    /**
     * La liaison sur des flux donnés (un serveur branché autrement) :
     * l'arrêt ferme les flux — la lecture de lsp4j s'arrête avec eux.
     *
     * @param input   ce que le serveur écrit
     * @param output  ce que la liaison écrit au serveur
     * @param listener l'écouteur des notifications, null pour ignorer
     * @return la liaison démarrée
     */
    public static LspSession over(InputStream input, OutputStream output, Listener listener) {
        Objects.requireNonNull(input);
        Objects.requireNonNull(output);
        ClientEndpoint endpoint = new ClientEndpoint(listener);
        Launcher<LanguageServer> launcher = clientLauncher(endpoint, input, output);
        java.util.concurrent.Future<Void> listening = launcher.startListening();
        LspSession session = new LspSession(launcher, new ArrayList<>(),
                endpoint.rawDiagnostics, endpoint.listener);
        // la mort du canal se voit : le lecteur lsp4j finit quand le
        // flux d'entrée se ferme (le processus meurt, le tube casse)
        // — l'écouteur y apprend la liaison morte, la façade y
        // arrête ses envois (la référence fait pareil : la lecture
        // finie y propage l'état)
        session.watchReader(listening, listener);
        // l'écriture se ferme la première (le serveur voit la fin de
        // flux), la lecture ensuite — notre lecteur ne subit pas de
        // tube cassé
        session.toClose.add(() -> {
            output.close();
            Thread.sleep(50L);
            input.close();
        });
        return session;
    }

    /**
     * L'ouverture du protocole : la négociation des capacités, puis la
     * notification {@code initialized} qui la conclut — la poignée de
     * main complète du protocole (les serveurs réels l'exigent : sans
     * elle, EmmyLua refuse le premier document). La réponse porte le
     * {@link InitializeResult} de lsp4j (le client n'impose pas de
     * sous-ensemble).
     *
     * @param clientName le nom du client (le serveur l'affiche)
     * @return le futur des capacités du serveur
     */
    public CompletableFuture<InitializeResult> initialize(String clientName) {
        InitializeParams params = new InitializeParams();
        params.setClientInfo(new ClientInfo(clientName));
        params.setCapabilities(realClientCapabilities(listener));
        // la racine de l'espace de travail et son dossier (la
        // leçon de la référence : EmmyLua s'y oriente — le serveur
        // sans racine ne sait où lire ses ressources). L'URI du
        // document OUVERT y sert de racine (l'espace de travail de
        // l'app : le document y vit)
        params.setRootUri(rootUri);
        org.eclipse.lsp4j.WorkspaceFolder folder =
                new org.eclipse.lsp4j.WorkspaceFolder();
        folder.setUri(rootUri);
        folder.setName("pigma");
        params.setWorkspaceFolders(java.util.List.of(folder));
        return remote.initialize(params).thenApply(result -> {
            incrementalSync = declaresIncrementalSync(result);
            capabilities = LspCapabilities.fromResult(result);
            captureSemanticLegend(result);
            remote.initialized(new InitializedParams());
            return result;
        });
    }

    /**
     * Les capacités RÉELLES du client (la leçon de la référence :
     * elle y déclare tout ce que son client sait faire — un
     * {@code ClientCapabilities} vide offense les serveurs réels
     * prudents, qui y refusent de travailler). La nôtre sait : la
     * synchronisation de document (incrémentale et intégrale), le
     * survol, la complétion, l'aide aux paramètres, les
     * diagnostics publiés, le surlignage des occurrences, le
     * renommage, l'aller-à la définition, les références, le
     * formatage, les inlays et les actions de code — PLUS les
     * symboles du document, les plis et les jetons sémantiques que
     * la façade consomme (L2). Rien ne se déclare sans gestionnaire
     * (L3) : applyEdit n'y vit pas ; la progression de travail
     * ({@code window.workDoneProgress}) s'y déclare dès que
     * l'écouteur la veut ({@link Listener#wantsProgress}) — elle a
     * désormais un canal ({@link Listener#onProgress}).
     *
     * @param listener l'écouteur de la liaison (sa volonté y déclare
     *                 ou non la progression)
     * @return les capacités déclarées, jamais {@code null}
     */
    private static ClientCapabilities realClientCapabilities(Listener listener) {
        java.util.List<String> markups = java.util.List.of("markdown", "plaintext");
        org.eclipse.lsp4j.TextDocumentClientCapabilities text =
                new org.eclipse.lsp4j.TextDocumentClientCapabilities();
        // didSave (le rapport §3.2) : la sauvegarde se déclare —
        // les serveurs qui rejouent l'analyse à la sauvegarde (le
        // formatage à l'écriture, les actions à la sauvegarde) y
        // reçoivent le texte exact avec la notification
        text.setSynchronization(
                new org.eclipse.lsp4j.SynchronizationCapabilities(
                        true, true, true, true));
        text.setHover(new org.eclipse.lsp4j.HoverCapabilities(markups, true));
        // L1 du rapport : le client ne PARSE pas les gabarits LSP
        // (les $1, ${1:nom}, $0 d'un insertTextFormat Snippet
        // s'inséreraient bruts) — snippetSupport=false : les
        // serveurs prudents répondent en texte plein, l'insertion
        // reste juste. Un parseur viendra le renverser.
        text.setCompletion(new org.eclipse.lsp4j.CompletionCapabilities(
                new org.eclipse.lsp4j.CompletionItemCapabilities(false)));
        // les DÉCALAGES des paramètres
        // (`labelOffsetSupport`) : le serveur y répond la forme
        // `[start, end]` de chaque paramètre — la carte surligne
        // l'actif sans re-découper la ligne (la virgule des
        // génériques `Function1<A, B>` ne trompe plus la découpe).
        org.eclipse.lsp4j.ParameterInformationCapabilities parametresInformation =
                new org.eclipse.lsp4j.ParameterInformationCapabilities(true);
        org.eclipse.lsp4j.SignatureInformationCapabilities informationsSignature =
                new org.eclipse.lsp4j.SignatureInformationCapabilities(markups);
        informationsSignature.setParameterInformation(parametresInformation);
        text.setSignatureHelp(new org.eclipse.lsp4j.SignatureHelpCapabilities(
                informationsSignature, true));
        text.setPublishDiagnostics(
                new org.eclipse.lsp4j.PublishDiagnosticsCapabilities(true));
        text.setDocumentHighlight(
                new org.eclipse.lsp4j.DocumentHighlightCapabilities());
        text.setRename(new org.eclipse.lsp4j.RenameCapabilities(true, true));
        text.setDefinition(new org.eclipse.lsp4j.DefinitionCapabilities());
        text.setReferences(new org.eclipse.lsp4j.ReferencesCapabilities());
        text.setFormatting(new org.eclipse.lsp4j.FormattingCapabilities());
        text.setRangeFormatting(new org.eclipse.lsp4j.RangeFormattingCapabilities());
        text.setCodeAction(new org.eclipse.lsp4j.CodeActionCapabilities());
        text.setInlayHint(new org.eclipse.lsp4j.InlayHintCapabilities());
        // L2 du rapport : les capacités que la façade CONSOMME se
        // déclarent — les symboles du document (la réglette de
        // structure), les plis du serveur (la colonne des plis), les
        // jetons sémantiques (la coloration du serveur prime sur le
        // lexeur local) ; un serveur qui les propose peut les donner
        text.setDocumentSymbol(
                new org.eclipse.lsp4j.DocumentSymbolCapabilities());
        text.setFoldingRange(
                new org.eclipse.lsp4j.FoldingRangeCapabilities());
        text.setSemanticTokens(
                new org.eclipse.lsp4j.SemanticTokensCapabilities());
        org.eclipse.lsp4j.WorkspaceClientCapabilities workspace =
                new org.eclipse.lsp4j.WorkspaceClientCapabilities();
        workspace.setWorkspaceFolders(true);
        // workspace/applyEdit se DÉCLARE : le client le gère (l'écouteur
        // pose les remplacements) — sans lui les correctifs par commande
        // des serveurs réels (jdtls…) ne font rien ; executeCommand aussi
        workspace.setApplyEdit(true);
        org.eclipse.lsp4j.WorkspaceEditCapabilities workspaceEdit =
                new org.eclipse.lsp4j.WorkspaceEditCapabilities();
        // documentChanges : la forme des remplacements du protocole que
        // le client lit (la clé « changes » seule ne porte pas les
        // versions de document)
        workspaceEdit.setDocumentChanges(Boolean.TRUE);
        workspace.setWorkspaceEdit(workspaceEdit);
        workspace.setExecuteCommand(
                new org.eclipse.lsp4j.ExecuteCommandCapabilities(false));
        org.eclipse.lsp4j.WindowClientCapabilities window =
                new org.eclipse.lsp4j.WindowClientCapabilities();
        // L3 (ibid.) TENU : la progression de travail ne se déclare
        // QUE si l'écouteur la veut — la notification {@code $/progress}
        // a désormais un canal (Listener.onProgress), la capacité suit
        // la volonté de l'hôte
        if (listener != null && listener.wantsProgress()) {
            window.setWorkDoneProgress(Boolean.TRUE);
        }
        return new ClientCapabilities(workspace, text, window, null);
    }

    /**
     * La légende des jetons sémantiques de la réponse (les indices de
     * la réponse s'y traduisent en noms — le décodage s'y nourrit).
     *
     * @param result la réponse d'initialisation
     */
    private void captureSemanticLegend(InitializeResult result) {
        if (result == null || result.getCapabilities() == null) {
            return;
        }
        SemanticTokensWithRegistrationOptions provider =
                result.getCapabilities().getSemanticTokensProvider();
        if (provider == null || provider.getLegend() == null) {
            return;
        }
        SemanticTokensLegend legend = provider.getLegend();
        if (legend.getTokenTypes() != null) {
            semanticTokenTypes = List.copyOf(legend.getTokenTypes());
        }
        if (legend.getTokenModifiers() != null) {
            semanticTokenModifiers = List.copyOf(legend.getTokenModifiers());
        }
    }

    /**
     * Ce que le serveur a déclaré savoir à l'initialisation : les
     * fonctions y se coupent une à une côté façade (demander une
     * fonction que le serveur n'a pas déclarée offense le protocole).
     *
     * @return les capacités négociées, NONE avant l'initialisation
     */
    public LspCapabilities capabilities() {
        return capabilities;
    }

    /**
     * Le serveur déclare-t-il la synchronisation incrémentale ? Les
     * deux formes du protocole s'y lisent (l'entier ou les options) ;
     * l'absence de déclaration vaut non (le texte entier part, la
     * notification sans plage reste légale pour tout serveur).
     *
     * @param result la réponse d'initialisation
     * @return vrai si le serveur accepte les changements par plage
     */
    private static boolean declaresIncrementalSync(InitializeResult result) {
        ServerCapabilities capabilities = result == null ? null : result.getCapabilities();
        if (capabilities == null) {
            return false;
        }
        Either<TextDocumentSyncKind, TextDocumentSyncOptions> sync =
                capabilities.getTextDocumentSync();
        if (sync == null) {
            return false;
        }
        if (sync.isLeft()) {
            return sync.getLeft() == TextDocumentSyncKind.Incremental;
        }
        TextDocumentSyncOptions options = sync.getRight();
        return options != null && options.getChange() == TextDocumentSyncKind.Incremental;
    }

    /**
     * Annonce un document au serveur : le texte entier, le langage
     * déclaré. Le serveur publiera ses diagnostics dessus. L'ombre de
     * synchronisation naît ici — les changements suivants s'y
     * différencieront.
     *
     * @param uri        l'identifiant du document (son URI)
     * @param text       le texte initial
     * @param languageId le langage déclaré
     */
    public void didOpen(String uri, String text, String languageId) {
        documentShadows.put(uri, text);
        documentVersions.put(uri, new AtomicInteger());
        remote.getTextDocumentService().didOpen(
                new DidOpenTextDocumentParams(
                        new TextDocumentItem(uri, languageId, 1, text)));
    }

    /**
     * Annonce la SAUVEGARDE d'un document (le protocole y reçoit le
     * texte — les serveurs qui rejouent l'analyse à la sauvegarde
     * y tiennent le document exact). L'ombre de synchronisation
     * s'y rafraîchit.
     *
     * @param uri  l'identifiant du document sauvegardé
     * @param text le texte complet sauvegardé
     */
    public void didSave(String uri, String text) {
        documentShadows.put(uri, text);
        org.eclipse.lsp4j.DidSaveTextDocumentParams params =
                new org.eclipse.lsp4j.DidSaveTextDocumentParams(
                        new TextDocumentIdentifier(uri));
        params.setText(text);
        try {
            remote.getTextDocumentService().didSave(params);
        } catch (Exception sendFailed) {
            // le canal peut être mort : la sauvegarde locale n'en
            // dépend pas
        }
    }

    /**
     * Annonce la fermeture d'un document (le protocole y range son
     * texte : l'espace de travail partagé ferme le document au
     * dernier lecteur parti — le serveur vit tant qu'un document
     * s'y lit). L'ombre de synchronisation s'en va : une réouverture
     * y repartira du texte entier.
     *
     * @param uri l'identifiant du document fermé
     */
    public void didClose(String uri) {
        documentShadows.remove(uri);
        documentVersions.remove(uri);
        try {
            remote.getTextDocumentService().didClose(
                    new DidCloseTextDocumentParams(
                            new TextDocumentIdentifier(uri)));
        } catch (Exception sendFailed) {
            // le canal peut être déjà mort : la fermeture locale
            // n'en dépend pas
        }
    }

    /**
     * Annonce un changement. Le genre suit la négociation : le serveur
     * incrémental reçoit la plage remplacée (préfixe et suffixe communs
     * — sur un document d'un million de caractères, quelques octets le
     * remplacent), le serveur intégral ou silencieux reçoit le texte
     * entier (la notification sans plage, légale partout — un serveur
     * intégral qui reçoit une plage désynchronise : EmmyLua y perd son
     * document). La liaison garde l'ombre du dernier texte synchronisé
     * dans les deux cas — la plage s'y différencie. Sans ombre (un
     * changement sans ouverture), le texte entier repart (le repli du
     * protocole) ; sans écart, rien ne part du tout.
     *
     * @param uri  le document changé
     * @param text le texte complet après le changement
     */
    public void didChange(String uri, String text) {
        String shadow = documentShadows.put(uri, text);
        if (shadow != null && shadow.equals(text)) {
            // l'écart net des événements amortis est nul : le serveur
            // tient déjà le document exact, la version ne bouge pas
            return;
        }
        TextDocumentContentChangeEvent change = new TextDocumentContentChangeEvent();
        if (incrementalSync && shadow != null) {
            // la plage de l'écart dans les coordonnées de l'ombre (le
            // document AVANT le changement — le protocole l'exige),
            // le texte inséré entre préfixe et suffixe communs
            int prefix = commonPrefix(shadow, text);
            int suffix = commonSuffix(shadow, text, prefix);
            change.setRange(new Range(positionIn(shadow, prefix),
                    positionIn(shadow, shadow.length() - suffix)));
            change.setText(text.substring(prefix, text.length() - suffix));
        } else {
            // le texte entier : ce que le serveur a déclaré vouloir
            change.setText(text);
        }
        DidChangeTextDocumentParams params = new DidChangeTextDocumentParams();
        int version = documentVersions
                .computeIfAbsent(uri, fresh -> new AtomicInteger())
                .incrementAndGet();
        params.setTextDocument(new VersionedTextDocumentIdentifier(uri,
                version));
        params.setContentChanges(List.of(change));
        remote.getTextDocumentService().didChange(params);
    }

    /**
     * La longueur du préfixe commun aux deux textes.
     *
     * @param before l'ancien texte
     * @param after  le nouveau texte
     * @return le nombre de caractères identiques depuis le début
     */
    private static int commonPrefix(String before, String after) {
        int at = 0;
        int limit = Math.min(before.length(), after.length());
        while (at < limit && before.charAt(at) == after.charAt(at)) {
            at++;
        }
        return at;
    }

    /**
     * La longueur du suffixe commun, bornée pour ne pas recouvrir le
     * préfixe.
     *
     * @param before l'ancien texte
     * @param after  le nouveau texte
     * @param prefix la longueur du préfixe commun
     * @return le nombre de caractères identiques depuis la fin
     */
    private static int commonSuffix(String before, String after, int prefix) {
        int at = 0;
        int limit = Math.min(before.length(), after.length()) - prefix;
        while (at < limit
                && before.charAt(before.length() - 1 - at) == after.charAt(after.length() - 1 - at)) {
            at++;
        }
        return at;
    }

    /**
     * La position du protocole (ligne, colonne) d'un décalage dans un
     * texte donné — les colonnes y sont en unités UTF-16, comme les
     * index de {@link String}.
     *
     * @param text   le texte portant les coordonnées
     * @param offset le décalage, 0 à la longueur du texte
     * @return la position (ligne, colonne)
     */
    private static Position positionIn(String text, int offset) {
        int line = 0;
        int lineStart = 0;
        int at = 0;
        while (at < offset) {
            char sign = text.charAt(at);
            if (sign == '\r' && at + 1 < text.length()
                    && text.charAt(at + 1) == '\n') {
                line++;
                lineStart = at + 2;
                at += 2;
            } else if (sign == '\n' || sign == '\r') {
                line++;
                lineStart = at + 1;
                at++;
            } else {
                at++;
            }
        }
        return new Position(line, offset - lineStart);
    }

    /**
     * Demande l'information flottante à une position : la réponse porte
     * le contenu du survol ET SON BALISAGE (le Markdown des serveurs
     * survit — l'adaptation d'avant le fondait en texte nu) ; le
     * survol muet (vide) dit que le serveur n'en a pas.
     *
     * @param uri      le document interrogé
     * @param position la position du curseur
     * @return le futur du survol, jamais null (le muet : aucun contenu)
     */
    public CompletableFuture<LspHover> hover(String uri, LspPosition position) {
        HoverParams params = new HoverParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .hover(params).thenApply(LspHover::fromLsp);
    }

    /**
     * Demande les complétions à une position : la réponse porte les
     * candidats ENTIERS du serveur (la nature, le détail, la
     * documentation, le texte d'insertion, le remplacement, l'ordre,
     * l'obsolescence — le libellé seul ne suffit plus à nourrir la
     * carte) ; les deux formes du protocole — la liste nue ou
     * l'enveloppe — y rentrent.
     *
     * @param uri      le document interrogé
     * @param position la position du curseur
     * @return le futur des candidats, jamais null (vide : aucun)
     */
    public CompletableFuture<List<LspCompletionItem>> completion(
            String uri, LspPosition position) {
        CompletionParams params = new CompletionParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .completion(params).thenApply(LspSession::completionItems);
    }

    /**
     * Une complétion ANNULABLE : le futur des candidats ET le futur
     * BRUT du protocole — l'annulation du brut part au serveur
     * ({@code $/cancelRequest} — lsp4j l'envoie à l'annulation du
     * futur de la REQUÊTE), l'annulation d'un futur DÉRIVÉ n'y irait
     * jamais (un {@code thenApply} n'annule pas sa source).
     */
    public static final class CompletionRequest {

        private final java.util.concurrent.CompletableFuture<
                Either<List<CompletionItem>, CompletionList>> wire;
        private final java.util.concurrent.CompletableFuture<
                List<LspCompletionItem>> items;
        private final java.util.concurrent.CompletableFuture<Boolean> incomplete;

        private CompletionRequest(
                java.util.concurrent.CompletableFuture<
                        Either<List<CompletionItem>, CompletionList>> wire,
                java.util.concurrent.CompletableFuture<
                        List<LspCompletionItem>> items,
                java.util.concurrent.CompletableFuture<Boolean> incomplete) {
            this.wire = wire;
            this.items = items;
            this.incomplete = incomplete;
        }

        /** Le futur des candidats (la réponse y arrive). */
        public java.util.concurrent.CompletableFuture<
                List<LspCompletionItem>> items() {
            return items;
        }

        /**
         * La réponse annonce-t-elle sa liste RACCOURCIE
         * ({@code isIncomplete} du protocole) ? Le client y sait
         * qu'une frappe qui ÉTEND le mot doit RE-QUESTIONNER (la
         * liste tronquée ne se rétrécit pas honnêtement).
         */
        public java.util.concurrent.CompletableFuture<Boolean> incomplete() {
            return incomplete;
        }

        /**
         * RETIRE la requête : {@code $/cancelRequest} part au serveur
         * (le futur des candidats s'annule avec).
         *
         * @return vrai si la requête vivait encore
         */
        public boolean cancel() {
            boolean cancelled = wire.cancel(true);
            items.cancel(true);
            incomplete.cancel(true);
            return cancelled;
        }
    }

    /**
     * Demande les complétions ANNULABLES à une position (le plan de parité
     * du popup — l'anti-rebond et la coalescence de l'éditeur y
     * retirent la requête qui ne vaut plus) : la réponse porte les
     * candidats ENTIERS du serveur, comme
     * {@link #completion(String, LspPosition)}.
     *
     * @param uri      le document interrogé
     * @param position la position du curseur
     * @return la requête annulable, jamais null
     */
    public CompletionRequest completionCancellable(
            String uri, LspPosition position) {
        CompletionParams params = new CompletionParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        java.util.concurrent.CompletableFuture<
                Either<List<CompletionItem>, CompletionList>> raw = remote
                .getTextDocumentService().completion(params);
        // la COUPE se dit AVANT les candidats (l'écouteur du drapeau y
        // court le premier — le client tient l'honnêteté de sa liste
        // avant de la remplir)
        java.util.concurrent.CompletableFuture<Boolean> shortened =
                raw.thenApply(LspSession::listIncomplete);
        java.util.concurrent.CompletableFuture<List<LspCompletionItem>> candidates =
                raw.thenApply(LspSession::completionItems);
        return new CompletionRequest(raw, candidates, shortened);
    }

    /**
     * La réponse annonce-t-elle sa liste RACCOURCIE (le
     * {@code isIncomplete} du protocole — une enveloppe nue ne
     * l'annonce jamais : sa liste y vit entière).
     *
     * @param answer la réponse du serveur (liste nue ou enveloppe)
     * @return vrai quand le serveur avoue sa coupe
     */
    private static boolean listIncomplete(
            Either<List<CompletionItem>, CompletionList> answer) {
        return answer != null && answer.getRight() != null
                && answer.getRight().isIncomplete();
    }

    /**
     * Demande l'aide aux paramètres à une position : la réponse porte
     * la signature active et son paramètre actif (le serveur peut
     * proposer plusieurs signatures — les surcharges — l'active seule
     * revient, la première sans désignation).
     *
     * @param uri      le document interrogé
     * @param position la position du curseur
     * @return le futur de la signature, null quand le serveur ne sait
     *         pas (hors appel, nom inconnu)
     */
    public CompletableFuture<LspSignatureHelp> signatureHelp(String uri,
            LspPosition position) {
        SignatureHelpParams params = new SignatureHelpParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .signatureHelp(params).thenApply(LspSignatureHelp::fromLsp);
    }

    /**
     * Demande la définition du symbole à la position : la réponse
     * porte les places pointées (les positions nues ou les liens —
     * les deux formes du protocole y rentrent).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur des places, jamais null (vide : le serveur ne
     *         sait pas)
     */
    public CompletableFuture<List<LspLocation>> definition(String uri,
            LspPosition position) {
        DefinitionParams params = new DefinitionParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .definition(params).thenApply(LspLocation::fromAnswer);
    }

    /**
     * Demande la DÉCLARATION du symbole à la position
     * ({@code textDocument/declaration}).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur des places, jamais null (vide : le serveur ne sait pas)
     */
    public CompletableFuture<List<LspLocation>> declaration(String uri,
            LspPosition position) {
        DeclarationParams params = new DeclarationParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .declaration(params).thenApply(LspLocation::fromAnswer);
    }

    /**
     * Demande les IMPLÉMENTATIONS du symbole à la position
     * ({@code textDocument/implementation} — les classes qui
     * réalisent une interface, les méthodes qui redéfinissent).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur des places, jamais null (vide : aucune)
     */
    public CompletableFuture<List<LspLocation>> implementation(String uri,
            LspPosition position) {
        ImplementationParams params = new ImplementationParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .implementation(params).thenApply(LspLocation::fromAnswer);
    }

    /**
     * Demande la DÉFINITION DU TYPE du symbole à la position
     * ({@code textDocument/typeDefinition}).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur des places, jamais null (vide : aucune)
     */
    public CompletableFuture<List<LspLocation>> typeDefinition(String uri,
            LspPosition position) {
        TypeDefinitionParams params = new TypeDefinitionParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .typeDefinition(params).thenApply(LspLocation::fromAnswer);
    }

    /**
     * Demande les CIBLES DU SUPER du symbole à la position
     * ({@code textDocument/superDefinition} — le contrat expérimental du
     * Go-to-Super : le membre du supertype, sinon le supertype direct du
     * type en contexte, chaque cible avec son libellé picker et les
     * OFFSETS du nom dans SON document).
     *
     * <p>Un serveur qui ne connaît pas le contrat répond par une ERREUR
     * du fil : l'avenir s'y achève en panne (la capacité annoncée à
     * l'initialisation dit l'intention — la façade y conditionne sa
     * question, jamais le serveur ne reçoit ce qu'il ne sait pas).</p>
     *
     * @param uri      le document interrogé
     * @param position la position du caret
     * @return le futur des cibles (vide : le caret ne porte pas de
     *         super ; panne : le serveur ne connaît pas le contrat)
     */
    public CompletableFuture<List<LspSuperTarget>> superDefinition(String uri,
            LspPosition position) {
        TextDocumentPositionParams params = new TextDocumentPositionParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return experimental.superDefinition(params);
    }

    /**
     * Demande la SOURCE DÉCOMPILÉE d'un FQCN binaire
     * ({@code textDocument/decompiledSource} — la définition a répondu
     * une URI {@code jar:file:…!/…class} : la source lecture-seule se
     * demande ici).
     *
     * @param fqcn le nom canonique de la classe
     * @return le futur de la source (nulle : le serveur ne la tient
     *         pas ou ne connaît pas le contrat — l'honnêteté prime)
     */
    public CompletableFuture<String> decompiledSource(String fqcn) {
        return experimental.decompiledSource(new LspFqcnRequest(fqcn))
                .thenApply(answer -> answer == null ? null : answer.source())
                .exceptionally(error -> null);
    }

    /**
     * Demande les références du symbole à la position : chaque usage
     * du symbole dans l'espace de travail y revient.
     *
     * @param uri                le document interrogé
     * @param position           la position du symbole
     * @param includeDeclaration la déclaration compte-t-elle parmi les
     *                           références
     * @return le futur des places, jamais null (vide : aucune)
     */
    public CompletableFuture<List<LspLocation>> references(String uri,
            LspPosition position, boolean includeDeclaration) {
        ReferenceParams params = new ReferenceParams(
                new TextDocumentIdentifier(uri), position.toLsp(),
                new ReferenceContext(includeDeclaration));
        return remote.getTextDocumentService()
                .references(params).thenApply(LspLocation::fromLsp);
    }

    /** Les diagnostics d'origine du dernier avis du serveur, par document. */
    private final java.util.Map<String, List<org.eclipse.lsp4j.Diagnostic>> rawDiagnostics;

    /** L'écouteur de la liaison (la progression s'y déclare sur sa volonté). */
    private final Listener listener;

    /**
     * Demande les corrections rapides d'une plage : le contexte porte
     * les diagnostics que l'appelant y tient (les correctifs du
     * protocole s'y nourrissent — la façade y passe ceux du serveur
     * sur la ligne).
     *
     * @param uri        le document interrogé
     * @param range      la plage interrogée (la ligne du curseur)
     * @param context    les diagnostics de la plage côté appelant,
     *                   null pour un contexte vide
     * @return le futur des actions, jamais null (vide : aucune)
     */
    public CompletableFuture<List<LspCodeAction>> codeActions(String uri,
            LspRange range, List<LspDiagnostic> context) {
        CodeActionParams params = new CodeActionParams(
                new TextDocumentIdentifier(uri), range.toLsp(),
                new CodeActionContext(diagnosticsOfContext(uri, context)));
        return remote.getTextDocumentService()
                .codeAction(params).thenCompose(answer -> {
                    // LES CORRECTIFS PARESSEUX : un serveur réel rend souvent
                    // l'action SANS ses remplacements (le titre et des
                    // données) — le codeAction/resolve les apporte
                    List<CompletableFuture<LspCodeAction>> pending = new ArrayList<>();
                    int resolving = 0;
                    if (answer != null) {
                        for (Either<Command, CodeAction> entry : answer) {
                            if (entry != null && entry.isRight()
                                    && entry.getRight() != null
                                    && entry.getRight().getEdit() == null
                                    && entry.getRight().getCommand() == null
                                    && entry.getRight().getData() != null) {
                                if (resolving >= MAX_RESOLVED_ACTIONS) {
                                    continue;
                                }
                                resolving++;
                                final CodeAction lazy = entry.getRight();
                                pending.add(remote
                                        .getTextDocumentService()
                                        .resolveCodeAction(lazy)
                                        .handle((resolved, failure) ->
                                                LspCodeAction.fromLsp(Either.forRight(
                                                        failure == null && resolved != null
                                                                ? resolved : lazy), uri)));
                            } else {
                                pending.add(CompletableFuture.completedFuture(
                                        LspCodeAction.fromLsp(entry, uri)));
                            }
                        }
                    }
                    return CompletableFuture.allOf(
                            pending.toArray(new CompletableFuture[0]))
                            .thenApply(done -> {
                                List<LspCodeAction> actions = new ArrayList<>();
                                for (CompletableFuture<LspCodeAction> one : pending) {
                                    LspCodeAction action = one.join();
                                    if (action != null) {
                                        actions.add(action);
                                    }
                                }
                                return actions;
                            });
                });
    }

    /**
     * Exécute une commande du serveur ({@code workspace/executeCommand}) :
     * les correctifs « par commande » (le titre et la commande, pas de
     * remplacements) passent par là ; le serveur répond en posant ses
     * remplacements par {@code workspace/applyEdit}.
     *
     * @param command le nom de la commande
     * @param arguments les arguments tels que le serveur les a donnés
     * @return le futur de la réponse (peut être nul)
     */
    public CompletableFuture<Object> executeCommand(String command,
            List<Object> arguments) {
        org.eclipse.lsp4j.ExecuteCommandParams params =
                new org.eclipse.lsp4j.ExecuteCommandParams(command,
                        arguments == null ? List.of() : arguments);
        return remote.getWorkspaceService().executeCommand(params);
    }

    /** Le plafond d'actions résolues paresseusement par question. */
    private static final int MAX_RESOLVED_ACTIONS = 10;

    /**
     * Les diagnostics du contexte de correction, la forme lsp4j du
     * protocole.
     *
     * @param context les diagnostics du domaine, null pour aucun
     * @return la liste du protocole, jamais null
     */
    private List<Diagnostic> diagnosticsOfContext(String uri,
            List<LspDiagnostic> context) {
        List<Diagnostic> ofProtocol = new ArrayList<>();
        List<Diagnostic> originals = rawDiagnostics.getOrDefault(uri, List.of());
        if (context != null) {
            for (LspDiagnostic diagnostic : context) {
                if (diagnostic != null) {
                    // le diagnostic D'ORIGINE du serveur (même plage, même
                    // message) passe tel quel — le code et les données y vivent
                    Diagnostic original = null;
                    for (Diagnostic candidate : originals) {
                        if (candidate.getRange() != null
                                && candidate.getRange().equals(diagnostic.range().toLsp())
                                && diagnostic.message().equals(
                                        LspDiagnostic.fromLsp(candidate).message())) {
                            original = candidate;
                            break;
                        }
                    }
                    if (original != null) {
                        ofProtocol.add(original);
                        continue;
                    }
                    ofProtocol.add(new Diagnostic(diagnostic.range().toLsp(),
                            diagnostic.message(), severityOf(diagnostic.severity()),
                            "pigma"));
                }
            }
        }
        return ofProtocol;
    }

    /**
     * La sévérité du protocole pour la valeur du domaine (0 : sans
     * sévérité — null au protocole).
     *
     * @param severity la valeur du domaine
     * @return la sévérité lsp4j, null si absente
     */
    private static DiagnosticSeverity severityOf(int severity) {
        return severity >= 1 && severity <= 4
                ? DiagnosticSeverity.forValue(severity) : null;
    }

    /**
     * Demande la plage renommable à la position : le serveur y dit
     * si le symbole se renomme et quelle plage il occupe (le
     * comportement par défaut du protocole — la troisième forme —
     * rend null : renommable, la plage est le mot sous la position).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur de la plage renommable, null quand le serveur
     *         refuse l'endroit (ou n'en dit rien)
     */
    public CompletableFuture<LspRange> prepareRename(String uri,
            LspPosition position) {
        PrepareRenameParams params = new PrepareRenameParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .prepareRename(params).thenApply(LspSession::prepareRenameRange);
    }

    /**
     * La plage renommable de la réponse du protocole : la plage nue,
     * le résultat détaillé (sa plage compte), null quand le serveur
     * n'en dit rien.
     *
     * @param answer la réponse du protocole
     * @return la plage du domaine, null si absente
     */
    private static LspRange prepareRenameRange(
            Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior> answer) {
        if (answer == null) {
            return null;
        }
        if (answer.isFirst() && answer.getFirst() != null) {
            return LspRange.fromLsp(answer.getFirst());
        }
        if (answer.isSecond() && answer.getSecond() != null
                && answer.getSecond().getRange() != null) {
            return LspRange.fromLsp(answer.getSecond().getRange());
        }
        return null;
    }

    /**
     * Demande le renommage du symbole à la position : la réponse
     * porte l'édition de l'espace de travail — les remplacements du
     * document interrogé seuls reviennent (les autres documents se
     * laissent : un éditeur n'en tient qu'un).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @param newName  le nom posé
     * @return le futur des remplacements du document, jamais null
     *         (vide : le serveur ne sait pas)
     */
    public CompletableFuture<List<LspTextEdit>> rename(String uri,
            LspPosition position, String newName) {
        RenameParams params = new RenameParams(
                new TextDocumentIdentifier(uri), position.toLsp(), newName);
        return remote.getTextDocumentService()
                .rename(params).thenApply(edit -> LspCodeAction.editsOf(edit, uri));
    }

    /**
     * Le renommage ENTIER : les remplacements de CHAQUE document que le
     * serveur touche (le courant et les autres), par URI — {@link
     * #rename} ne garde que ceux du document courant.
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @param newName  le nom neuf
     * @return le futur des remplacements par document, jamais null
     */
    public CompletableFuture<java.util.Map<String, List<LspTextEdit>>> renameAll(
            String uri, LspPosition position, String newName) {
        RenameParams params = new RenameParams(
                new TextDocumentIdentifier(uri), position.toLsp(), newName);
        return remote.getTextDocumentService()
                .rename(params).thenApply(LspCodeAction::editsByUri);
    }

    /**
     * Demande les occurrences du symbole à la position : les plages
     * surlignées du document (le surlignage du protocole).
     *
     * @param uri      le document interrogé
     * @param position la position du symbole
     * @return le futur des plages, jamais null (vide : aucune)
     */
    public CompletableFuture<List<LspRange>> documentHighlight(String uri,
            LspPosition position) {
        DocumentHighlightParams params = new DocumentHighlightParams(
                new TextDocumentIdentifier(uri), position.toLsp());
        return remote.getTextDocumentService()
                .documentHighlight(params).thenApply(answer -> {
                    List<LspRange> ranges = new ArrayList<>();
                    if (answer != null) {
                        for (DocumentHighlight highlight : answer) {
                            if (highlight != null && highlight.getRange() != null) {
                                ranges.add(LspRange.fromLsp(highlight.getRange()));
                            }
                        }
                    }
                    return ranges;
                });
    }

    /**
     * Demande le formatage du document entier : la réponse porte les
     * remplacements à poser (les plages du document AVANT le
     * remplacement — du dernier au premier pour les poser).
     *
     * @param uri           le document à formater
     * @param tabSize       la taille d'une tabulation
     * @param insertSpaces  vrai pour des espaces plutôt que des tabulations
     * @return le futur des remplacements, jamais null (vide : rien à
     *         changer, ou le serveur ne sait pas)
     */
    public CompletableFuture<List<LspTextEdit>> formatting(String uri, int tabSize,
            boolean insertSpaces) {
        DocumentFormattingParams params = new DocumentFormattingParams(
                new TextDocumentIdentifier(uri),
                new FormattingOptions(tabSize, insertSpaces));
        return remote.getTextDocumentService()
                .formatting(params).thenApply(LspSession::textEditsOf);
    }

    /**
     * Demande les symboles du document ({@code textDocument/
     * documentSymbol}) : la table des matières du document — les deux
     * formes du protocole y rentrent (le symbole riche ou
     * l'information à plat).
     *
     * @param uri le document interrogé
     * @return le futur des symboles, jamais null (vide : aucun, ou le
     *         serveur ne sait pas)
     */
    public CompletableFuture<List<LspDocumentSymbol>> documentSymbol(String uri) {
        DocumentSymbolParams params = new DocumentSymbolParams(
                new TextDocumentIdentifier(uri));
        return remote.getTextDocumentService()
                .documentSymbol(params).thenApply(LspDocumentSymbol::fromAnswer);
    }

    /**
     * Demande les symboles de L'ESPACE DE TRAVAIL ({@code workspace/
     * symbol}) : le nom cherché partout sans quitter le document —
     * chaque réponse y porte sa place (le document et l'intervalle du
     * nom). L'aller au symbole s'y nourrit (la forme à plat du protocole
     * est la réponse ordinaire ; la forme neuve y vit aussi).
     *
     * @param query la question posée (la suite tapée, vide pour tout)
     * @return le futur des symboles, jamais null (vide : aucun, ou le
     *         serveur ne sait pas)
     */
    public CompletableFuture<List<LspWorkspaceSymbol>> workspaceSymbol(String query) {
        WorkspaceSymbolParams params = new WorkspaceSymbolParams(
                query == null ? "" : query);
        return remote.getWorkspaceService()
                .symbol(params).thenApply(LspWorkspaceSymbol::fromAnswer);
    }

    /**
     * Demande les plis du document ({@code textDocument/
     * foldingRange}) : le serveur y dit quelles plages de lignes se
     * replient — le lexer en tient déjà localement, le serveur en
     * porte d'autres (les siens).
     *
     * @param uri le document interrogé
     * @return le futur des plis, jamais null (vide : aucun)
     */
    public CompletableFuture<List<LspFoldingRange>> foldingRanges(String uri) {
        FoldingRangeRequestParams params = new FoldingRangeRequestParams(
                new TextDocumentIdentifier(uri));
        return remote.getTextDocumentService()
                .foldingRange(params).thenApply(LspFoldingRange::fromLsp);
    }

    /**
     * Demande les indices à poser dans le texte ({@code textDocument/
     * inlayHint}) sur une plage donnée (le document entier à
     * l'ordinaire) : le serveur y rend les étiquettes à dessiner dans
     * la ligne — le texte n'en bouge pas.
     *
     * @param uri   le document interrogé
     * @param range la plage interrogée (le document entier)
     * @return le futur des indices, jamais null (vide : aucun)
     */
    public CompletableFuture<List<LspInlayHint>> inlayHints(String uri, LspRange range) {
        InlayHintParams params = new InlayHintParams(
                new TextDocumentIdentifier(uri), range.toLsp());
        return remote.getTextDocumentService()
                .inlayHint(params).thenApply(LspInlayHint::fromLsp);
    }

    /**
     * Demande les jetons sémantiques du document ({@code textDocument/
     * semanticTokens/full}) : l'encodage relatif s'y décode à la
     * légende de la négociation (les indices y deviennent des noms —
     * « variable », « function »…).
     *
     * @param uri le document interrogé
     * @return le futur des jetons, jamais null (vide : aucun, ou le
     *         serveur ne sait pas)
     */
    public CompletableFuture<List<LspSemanticToken>> semanticTokens(String uri) {
        SemanticTokensParams params = new SemanticTokensParams(
                new TextDocumentIdentifier(uri));
        return remote.getTextDocumentService()
                .semanticTokensFull(params).thenApply(answer -> {
                    List<Integer> data = answer == null ? null : answer.getData();
                    return LspSemanticToken.decode(data, semanticTokenTypes,
                            semanticTokenModifiers);
                });
    }

    /**
     * Les remplacements du domaine d'une réponse de remplacements
     * lsp4j.
     *
     * @param answer la réponse du protocole
     * @return les remplacements du domaine, jamais null
     */
    private static List<LspTextEdit> textEditsOf(List<? extends TextEdit> answer) {
        List<LspTextEdit> edits = new ArrayList<>();
        if (answer != null) {
            for (TextEdit edit : answer) {
                if (edit != null) {
                    edits.add(LspTextEdit.fromLsp(edit));
                }
            }
        }
        return edits;
    }

    /**
     * RÉSOUT un candidat de complétion : le {@code completionItem/resolve}
     * du protocole — le serveur y remplit la documentation du candidat
     * (il la retient souvent à la sélection seule). La question part du
     * billet porté par le candidat (l'adaptation le garde à cet effet) ;
     * la réponse REMPLIT les champs vides (la documentation surtout),
     * les champs déjà portés demeurent. Un serveur sans la capacité
     * rend une réponse en erreur : le futur l'y dit, l'appelant y
     * garde son candidat d'avant (la documentation du panneau reste
     * celle du candidat — souvent vide, la carte n'en meurt pas).
     *
     * @param candidate le candidat à résoudre (le billet du protocole y vit)
     * @return le futur du candidat résolu, jamais null (l'original y
     *         revient si le serveur ne dit rien de neuf)
     */
    public CompletableFuture<LspCompletionItem> resolveCompletionItem(
            LspCompletionItem candidate) {
        if (candidate == null) {
            return CompletableFuture.completedFuture(null);
        }
        return remote.getTextDocumentService()
                .resolveCompletionItem(candidate.raw())
                .thenApply(candidate::merged)
                .exceptionally(failed -> candidate);
    }

    /**
     * La fermeture propre du protocole : la requête d'arrêt (le serveur
     * finit, une seconde d'attente — il peut être mort), la
     * notification de sortie, puis les canaux se ferment (le lecteur
     * de lsp4j s'arrête, le processus meurt s'il y en a un). L'appel
     * ne vit plus au fil d'interface (la façade l'y envoie à son
     * exécuteur de fond) : l'attente y reste, l'écran ne la voit plus.
     */
    public void shutdown() {
        running = false;
        try {
            remote.shutdown().get(1, TimeUnit.SECONDS);
        } catch (Exception waitFailed) {
            // le serveur peut déjà être mort : la fermeture n'en dépend pas
        }
        try {
            remote.exit();
        } catch (Exception sendFailed) {
            // le canal peut être cassé : les closes suivent quand même
        }
        for (AutoCloseable closeable : toClose) {
            try {
                closeable.close();
            } catch (Exception closeFailed) {
                // chaque canal se ferme pour soi
            }
        }
        // LE FIL ÉCRIVAIN SE REND le dernier : les messages en file y
        // finissent leur envoi (la sortie y suit l'arrêt — l'ordre y
        // tient), puis le fil meurt (daemon — il ne survivra pas à la
        // liaison)
        writer.shutdown();
    }

    /** La liaison vit-elle encore ? (le diagnostic de la liaison) */
    public boolean isRunning() {
        return running;
    }

    /**
     * Surveille la fin du lecteur : la liaison qui meurt du côté du
     * serveur (le processus s'en va, le tube se ferme) y signale
     * l'écouteur — le débranchement volontaire n'y compte pas
     * ({@code running} descend d'abord, la lecture finit ensuite).
     *
     * @param listening le future du lecteur lsp4j
     * @param listener  l'écouteur de la liaison
     */
    private void watchReader(java.util.concurrent.Future<Void> listening,
            Listener listener) {
        Thread watcher = new Thread(() -> {
            try {
                listening.get();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Exception readerFailed) {
                // le lecteur meurt en erreur : la liaison est morte
            }
            if (running) {
                running = false;
                listener.onStopped(true);
            }
        }, "lsp-reader-watch");
        watcher.setDaemon(true);
        watcher.start();
    }

    /**
     * Les canaux de la liaison meurent sans la poignée de main
     * d'arrêt (le harnais y reproduit le serveur mort de
     * l'appareil : toute requête suivante échoue « flux fermé » —
     * la liaison reste posée, l'écran doit survivre).
     */
    public void harnessCloseStreams() {
        for (AutoCloseable closeable : toClose) {
            try {
                closeable.close();
            } catch (Exception closeFailed) {
                // chaque canal se ferme pour soi
            }
        }
    }

    /**
     * Les candidats ENTIERS de la réponse de complétion : les deux
     * formes du protocole — la liste nue ou l'enveloppe — s'y lisent,
     * chaque entrée y devient un candidat du domaine (le libellé seul
     * ne suffit plus : la nature, le détail, la documentation, le
     * texte d'insertion, l'ordre et l'obsolescence y montent).
     *
     * @param answer la réponse du serveur (liste nue ou enveloppe)
     * @return les candidats, vide si rien
     */
    private static List<LspCompletionItem> completionItems(
            Either<List<CompletionItem>, CompletionList> answer) {
        List<CompletionItem> items = null;
        if (answer != null) {
            if (answer.getLeft() != null) {
                items = answer.getLeft();
            } else if (answer.getRight() != null) {
                items = answer.getRight().getItems();
            }
        }
        if (items == null) {
            return List.of();
        }
        List<LspCompletionItem> candidates = new ArrayList<>(items.size());
        for (CompletionItem item : items) {
            LspCompletionItem candidate = LspCompletionItem.fromLsp(item);
            if (candidate != null) {
                candidates.add(candidate);
            }
        }
        return candidates;
    }

    /**
     * Le bout client du protocole : les notifications du serveur y
     * arrivent (lsp4j les y dispatche), les deux qui concernent ce
     * dépôt vont à l'écouteur, les autres se taisent — le reste de
     * l'interface est par défaut dans lsp4j.
     */
    private static final class ClientEndpoint implements LanguageClient {

        private final Listener listener;

        /** Les diagnostics d'origine du dernier avis du serveur, par document (la façade les lit). */
        private final java.util.Map<String, List<org.eclipse.lsp4j.Diagnostic>> rawDiagnostics =
                new java.util.concurrent.ConcurrentHashMap<>();

        private ClientEndpoint(Listener listener) {
            this.listener = listener == null ? new Listener() {
            } : listener;
        }

        @Override
        public void telemetryEvent(Object object) {
            // ce dépôt n'écoute pas la télémétrie
        }

        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            // LES DIAGNOSTICS D'ORIGINE se gardent entiers (le code, la
            // source, les données du serveur) : la correction rapide les
            // rend tels quels au serveur — sans eux, les serveurs réels
            // (jdtls, kotlin-language-server) ne proposent aucun correctif
            rawDiagnostics.put(params.getUri(), params.getDiagnostics() == null
                    ? List.of() : List.copyOf(params.getDiagnostics()));
            List<LspDiagnostic> diagnostics = new ArrayList<>();
            if (params.getDiagnostics() != null) {
                for (org.eclipse.lsp4j.Diagnostic diagnostic : params.getDiagnostics()) {
                    diagnostics.add(LspDiagnostic.fromLsp(diagnostic));
                }
            }
            listener.onDiagnostics(params.getUri(), diagnostics);
        }

        @Override
        public void showMessage(MessageParams messageParams) {
            // la fenêtre du serveur PARLE désormais (le rapport la
            // voulait muette : « les fenêtres du serveur ne
            // s'ouvrent pas ici » — l'hôte décide, le canal y vit)
            if (messageParams != null && messageParams.getMessage() != null) {
                MessageType severity = messageParams.getType();
                listener.onShowMessage(messageParams.getMessage(),
                        severity == null ? 0 : severity.getValue());
            }
        }

        @Override
        public CompletableFuture<org.eclipse.lsp4j.ApplyWorkspaceEditResponse> applyEdit(
                org.eclipse.lsp4j.ApplyWorkspaceEditParams params) {
            // workspace/applyEdit : le serveur écrit dans les documents
            // (les correctifs par commande passent TOUS par là)
            java.util.Map<String, List<LspTextEdit>> byUri = params == null
                    ? java.util.Map.of() : LspCodeAction.editsByUri(params.getEdit());
            String label = params == null ? null : params.getLabel();
            return listener.onApplyEdit(label, byUri).handle((applied, failure) ->
                    new org.eclipse.lsp4j.ApplyWorkspaceEditResponse(
                            failure == null && Boolean.TRUE.equals(applied)));
        }

        @Override
        public CompletableFuture<MessageActionItem> showMessageRequest(
                ShowMessageRequestParams requestParams) {
            // la demande À CHOIX du serveur : aucun canal de choix
            // ne vit côté hôte — la réponse nulle dit « annulé » au
            // protocole (le message simple, lui, voyage par
            // onShowMessage)
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void logMessage(MessageParams messageParams) {
            if (messageParams != null && messageParams.getMessage() != null) {
                listener.onLogMessage(messageParams.getMessage());
            }
        }

        @Override
        public java.util.concurrent.CompletableFuture<Void> createProgress(
                org.eclipse.lsp4j.WorkDoneProgressCreateParams params) {
            // le serveur crée un JETON de travail (window/workDoneProgress/
            // create) : accepté sans réserve — les notifications $/progress
            // qui suivent partent à l'écouteur (la capacité n'a été déclarée
            // que si l'hôte la voulait, le serveur ne demande jamais pour
            // rien)
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }

        @Override
        public void notifyProgress(org.eclipse.lsp4j.ProgressParams params) {
            // $/progress : le compte rendu d'un travail du serveur
            // (l'indexation du serveur de langage en tête) — les trois
            // formes du protocole s'y décodent (begin porte le titre,
            // report le message et le pourcentage, end referme),
            // l'écouteur y lit l'état de ses serveurs EN DIRECT
            if (params == null || params.getValue() == null
                    || !params.getValue().isLeft()
                    || params.getValue().getLeft() == null) {
                return;
            }
            // le jeton du protocole vit dans un Either (chaîne ou
            // entier) — les DEUX formes se déballent, la chaîne à
            // gauche d'abord, l'entier à droite se dit en lettres
            String token = "";
            if (params.getToken() != null) {
                token = params.getToken().isLeft()
                        ? params.getToken().getLeft()
                        : String.valueOf(params.getToken().getRight());
            }
            org.eclipse.lsp4j.WorkDoneProgressNotification step =
                    params.getValue().getLeft();
            LspProgress progress;
            if (step instanceof org.eclipse.lsp4j.WorkDoneProgressBegin begin) {
                progress = new LspProgress(LspProgress.PHASE_BEGIN,
                        begin.getTitle(), begin.getMessage(),
                        begin.getPercentage(), begin.getCancellable());
            } else if (step instanceof org.eclipse.lsp4j.WorkDoneProgressReport report) {
                progress = new LspProgress(LspProgress.PHASE_REPORT,
                        null, report.getMessage(),
                        report.getPercentage(), null);
            } else if (step instanceof org.eclipse.lsp4j.WorkDoneProgressEnd end) {
                progress = new LspProgress(LspProgress.PHASE_END,
                        null, end.getMessage(), null, null);
            } else {
                return;
            }
            listener.onProgress(token, progress);
        }
    }
}
