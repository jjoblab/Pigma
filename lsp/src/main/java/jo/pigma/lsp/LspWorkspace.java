package jo.pigma.lsp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.services.LanguageServer;

/**
 * Le registre des serveurs de langage d'un espace de travail (la
 * leçon de la référence : son projet LSP y partage les serveurs entre
 * les éditeurs). Un espace porte un serveur par langage : le premier
 * éditeur qui s'y attache monte la connexion (la poignée de main y
 * court une seule fois), les suivants s'y RACCROCHENT — le document
 * part par {@code didOpen} au serveur vivant, les publications y
 * reviennent DISPATCHÉES par URI (l'avis du document A n'atteint que
 * l'éditeur A). Le dernier éditeur qui se détache ferme le serveur :
 * la durée de vie du processus y suit les documents ouverts, pas les
 * écrans.
 *
 * <p>LES DEUX POLITIQUES DE DURÉE DE VIE : par défaut le serveur
 * meurt au dernier détachement (la durée de vie suit les documents
 * ouverts) ; {@link #setKeepAlive(boolean)} la change — le serveur
 * SURVIT aux détachements (un IDE à UNE vue qui change d'onglet n'y
 * repaie jamais la poignée de main) et seul l'arrêt explicite
 * ({@link #shutdown(String)} ou {@link #shutdownAll()}) le ferme.
 *
 * <p>LE CATALOGUE DU REGISTRE : {@link #register(String, ServerDefinition)}
 * connaît les serveurs PAR LANGAGE — le passage d'onglet d'une
 * façade ({@code LspEditor.switchDocument}) n'a plus à reporter la
 * définition du langage qui arrive.
 *
 * <p>Un éditeur seul vit exactement comme avant : l'espace n'y change
 * rien (le raccrochage y est invisible — un serveur, un document, un
 * avis). La façade ({@code LspEditor} du module éditeur) reste l'API
 * de l'hôte ; l'espace vit dessous.
 */
public final class LspWorkspace {

    /**
     * La définition d'un serveur : son nom (l'état observable le dit)
     * et sa fabrique (in-process ou par processus — l'espace n'en
     * connaît que le fournisseur).
     */
    public interface ServerDefinition {

        /**
         * Le nom affichable du serveur (le toast, l'état d'écran).
         *
         * @return le nom, jamais {@code null}
         */
        String name();

        /**
         * La liaison neuve du serveur, l'écouteur du registre y pose :
         * les publications du serveur y reviennent (le dispatch par
         * URI les porte aux éditeurs), la mort du canal y ferme la
         * connexion partagée.
         *
         * @param publications l'écouteur des avis (URI, diagnostics)
         * @param death        l'écouteur de la mort du canal
         * @return la liaison montée, jamais {@code null}
         * @throws IOException si la liaison ne monte pas (les tubes)
         */
        LspSession openSession(LspSession.Listener publications,
                java.util.function.Consumer<LspSession> death)
                throws IOException;
    }

    /**
     * L'écouteur du cycle d'un serveur de l'espace (la machine à
     * états de la façade y transporte ses toasts).
     */
    public interface ServerListener {

        /**
         * L'état du serveur vient de changer (CONNECTING à la
         * poignée de main, CONNECTED au document ouvert partagé,
         * DISCONNECTED à la mort du canal ou du processus).
         *
         * @param serverName le nom du serveur, jamais {@code null}
         * @param connected  vrai si le serveur vit (poignée de main
         *                   passée), faux sinon
         * @param reason     la cause de la mort ({@code null} sinon)
         */
        void onServerStateChanged(String serverName, boolean connected, String reason);
    }

    /**
     * L'écouteur de la progression des travaux des serveurs de
     * l'espace ({@code $/progress} — l'indexation d'un serveur de
     * langage en tête) : chaque phase de chaque serveur y remonte
     * avec le NOM du serveur qui parle. L'hôte y lit l'état de ses
     * serveurs EN DIRECT (la pastille d'indexation de l'atelier, la
     * carte des travaux en cours).
     *
     * <p>La capacité client {@code window.workDoneProgress} ne se
     * déclare qu'à la pose de cet écouteur (la discipline du dépôt :
     * rien ne se déclare sans gestionnaire) — sans écouteur,
     * les serveurs se taisent et rien ne change pour eux.</p>
     */
    public interface ProgressListener {

        /**
         * Une phase de la progression d'un travail du serveur.
         *
         * @param serverName le nom du serveur qui parle, jamais null
         * @param token      le jeton du travail côté serveur
         * @param progress   la phase décodée (begin, report, end)
         */
        void onServerProgress(String serverName, String token, LspProgress progress);
    }

    /** Les écouteurs de progression de l'espace (l'indexation y remonte). */
    private final List<ProgressListener> progressListeners = new ArrayList<>();

    /** L'état d'un serveur de l'espace : la connexion partagée. */
    private static final class Connection {

        /** La définition qui l'a montée (le nom y vit). */
        final ServerDefinition definition;

        /** La liaison au serveur (le handshake y court ou vit). */
        LspSession session;

        /** Les URI des documents ouverts (le compte des usagers). */
        final List<String> openedUris = new ArrayList<>();

        /** Les éditeurs raccrochés (le dernier parti ferme tout). */
        int attachedEditors;

        /** L'état observable : vrai quand la poignée de main a passé. */
        volatile boolean handshaken;

        /** La cause de la mort (l'écouteur la dit). */
        volatile String deadReason;

        /** La mort CONSUMÉE : la liaison s'est éteinte (onSessionDead y passe),
         *  la prochaine attache du langage remonte une connexion NEUVE —
         *  sans ce drapeau, {@code handshaken} seul confondait « poignée de
         *  main en cours » (le montage d'une connexion fraîche) et « morte
         *  pour de bon » (un document y restait en queue POUR TOUJOURS :
         *  openQueued ne parle qu'à la poignée de main qui passe). */
        volatile boolean dead;

        Connection(ServerDefinition definition) {
            this.definition = definition;
        }
    }

    /** Les serveurs de l'espace par langage (un par langage). */
    private final Map<String, Connection> servers = new HashMap<>();

    /** Les publications par URI (le dispatch des avis). */
    private final Map<String, List<LspDiagnostic>> diagnosticsByUri =
            new HashMap<>();

    /** Les écouteurs des publications par URI (une liste par URI). */
    private final Map<String, List<DocumentListener>> listeners =
            new HashMap<>();

    /** Les écouteurs du cycle des serveurs (les toasts y naissent). */
    private final List<ServerListener> serverListeners =
            new CopyOnWriteArrayList<>();

    /**
     * La politique de durée de vie : faux (défaut) — le dernier
     * détaché ferme le serveur ; vrai — le serveur SURVIT aux
     * détachements, l'arrêt explicite seul le ferme.
     */
    private boolean keepAlive;

    /**
     * Les définitions connues par langage (le catalogue du registre).
     */
    private final Map<String, ServerDefinition> catalog = new HashMap<>();

    /**
     * La racine de l'espace (posée par l'hôte : le dossier du
     * PROJET — le serveur d'un IDE n'a pas à vivre dans le dossier
     * d'un document). Null : la racine se déduit du premier document.
     */
    private String workspaceRoot;

    /**
     * L'écouteur des documents (la façade par document s'y pose —
     * les publications du serveur lui reviennent par URI).
     */
    public interface DocumentListener {

        /**
         * Les diagnostics du document viennent d'être publiés (le
         * serveur les rend pour CE document seul).
         *
         * @param uri         l'URI du document, jamais {@code null}
         * @param diagnostics les avis publiés, jamais {@code null}
         */
        void onDiagnostics(String uri, List<LspDiagnostic> diagnostics);

        /**
         * Le serveur partagé demande de modifier les documents
         * ({@code workspace/applyEdit}) : l'écouteur pose ce qui le
         * regarde et répond vrai quand TOUT est posé.
         *
         * @param label le libellé du serveur (peut être null)
         * @param edits les remplacements par URI, jamais null
         * @return le futur du verdict (faux : rien n'est promis)
         */
        default CompletableFuture<Boolean> onApplyEdit(String label,
                Map<String, List<LspTextEdit>> edits) {
            return CompletableFuture.completedFuture(Boolean.FALSE);
        }
    }

    /**
     * La définition d'un serveur se CONNAÎT au registre (le
     * catalogue) : les passages d'onglet d'une façade n'ont plus à
     * la reporter — le langage qui arrive y trouve son serveur.
     *
     * @param languageId le langage de la définition, jamais null
     * @param definition la définition, jamais null
     */
    public synchronized void register(String languageId,
            ServerDefinition definition) {
        Objects.requireNonNull(languageId);
        Objects.requireNonNull(definition);
        catalog.put(languageId, definition);
    }

    /**
     * La définition connue d'un langage (le catalogue du registre).
     *
     * @param languageId le langage demandé
     * @return la définition, null quand le langage n'y vit pas
     */
    public synchronized ServerDefinition registered(String languageId) {
        return catalog.get(languageId);
    }

    /**
     * La politique de durée de vie des serveurs : faux (défaut) —
     * le dernier éditeur détaché ferme le serveur (la durée de vie
     * suit les documents ouverts) ; vrai — le serveur SURVIT aux
     * détachements et seul l'arrêt explicite le ferme. Un IDE à
     * UNE vue qui change d'onglet y garde ses serveurs chauds.
     *
     * @param keepAlive vrai pour garder les serveurs vivants
     */
    public synchronized void setKeepAlive(boolean keepAlive) {
        this.keepAlive = keepAlive;
    }

    /** La politique de durée de vie courante (faux par défaut). */
    public synchronized boolean keepAlive() {
        return keepAlive;
    }

    /**
     * LA RACINE DE L'ESPACE : le dossier du PROJET, pas celui d'un
     * document. Posée avant la première attache, elle sert à la
     * poignée de main de TOUS les serveurs ; les documents qui
     * vivent dans des sous-dossiers n'y dérivent plus la racine.
     *
     * @param rootUri l'URI de la racine du projet (null : la racine
     *                se déduit du premier document, l'ancien droit)
     */
    public synchronized void setWorkspaceRoot(String rootUri) {
        this.workspaceRoot = rootUri;
    }

    /**
     * L'arrêt EXPLICITE du serveur d'un langage (la politique
     * keep-alive délègue la fermeture à cette seule voie) : ses
     * documents se ferment, ses éditeurs raccrochés l'apprennent
     * par l'état (la mort du canal).
     *
     * @param languageId le langage du serveur à fermer
     */
    public synchronized void shutdown(String languageId) {
        Connection connection = servers.get(languageId);
        if (connection == null) {
            return;
        }
        servers.remove(languageId);
        pending.remove(connection);
        for (String uri : new ArrayList<>(connection.openedUris)) {
            listeners.remove(uri);
            diagnosticsByUri.remove(uri);
        }
        connection.attachedEditors = 0;
        connection.openedUris.clear();
        connection.handshaken = false;
        if (connection.session != null) {
            connection.session.shutdown();
        }
        tellServer(connection.definition.name(), false, "arrêt demandé");
    }

    /**
     * L'arrêt EXPLICITE de TOUS les serveurs de l'espace (la
     * fermeture d'un projet y passe — les serveurs ne survivent
     * jamais à leur hôte).
     */
    public synchronized void shutdownAll() {
        for (String languageId : new ArrayList<>(servers.keySet())) {
            shutdown(languageId);
        }
    }

    /**
     * LA SOURCE DÉCOMPILÉE d'un FQCN binaire (le goto riche — le contrat
     * expérimental des serveurs assemblés) : la question part à la
     * LIAISON du LANGAGE donné, la première vivante sinon (une classe
     * Android vit chez le moteur Java, l'onglet actif peut être Kotlin
     * — l'espace interroge qui SAIT, pas qui affiche).
     *
     * @param languageId le langage à interroger d'abord (null : la
     *                   première liaison vivante)
     * @param fqcn        le nom canonique de la classe
     * @return le futur de la source (nulle : personne ne la tient —
     *         l'honnêteté prime, jamais un contenu inventé)
     */
    public synchronized java.util.concurrent.CompletableFuture<String> decompile(
            String languageId, String fqcn) {
        LspSession chosen = null;
        if (languageId != null) {
            Connection preferred = servers.get(languageId);
            chosen = preferred == null ? null : preferred.session;
        }
        if (chosen == null) {
            for (Connection connection : servers.values()) {
                if (connection.session != null && !connection.dead) {
                    chosen = connection.session;
                    break;
                }
            }
        }
        if (chosen == null) {
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
        return chosen.decompiledSource(fqcn);
    }

    /**
     * MONTE le serveur d'un langage SANS document — la préchauffe de
     * l'espace : la connexion naît et la poignée de main y court AVANT
     * le premier éditeur (le terrain du JoIDE : « l'indexation ne
     * partait qu'à l'ouverture d'un FICHIER » — le serveur ne montait
     * qu'à la première attache, son indexation attendait l'éditeur).
     * La définition vient du CATALOGUE (un {@link #register} l'y a
     * posée) ; sans définition connue, l'honnêteté rend faux.
     *
     * <p>Une connexion vivante ne se remonte pas (aucune poignée de
     * main de plus) ; une morte part au garbage — le montage repart
     * de zéro, la règle de l'attache. Le document viendra ensuite :
     * l'{@link #attach} d'un éditeur se RACCROCHE à la connexion
     * montée ici, son {@code didOpen} part au serveur vivant après
     * la poignée de main, comme toujours.</p>
     *
     * @param languageId le langage du serveur à monter, jamais
     *                   {@code null}
     * @return vrai quand la connexion vit ou se monte (la fabrique a
     *         passé), faux si le langage est inconnu du catalogue ou
     *         la fabrique a échoué
     */
    public synchronized boolean mount(String languageId) {
        Objects.requireNonNull(languageId);
        ServerDefinition known = catalog.get(languageId);
        if (known == null) {
            // aucun serveur connu : l'honnêteté rend faux (l'hôte
            // dira sa langue muette)
            return false;
        }
        Connection connection = servers.get(languageId);
        if (connection != null && !connection.dead) {
            // déjà montée (une attache, un montage précédent) : rien à repayer
            return true;
        }
        if (connection != null) {
            // la morte part avec sa queue pendante (la règle de l'attache)
            pending.remove(connection);
        }
        return openConnection(languageId, known,
                workspaceRoot != null ? workspaceRoot : "file:///") != null;
    }

    /**
     * Un éditeur s'attache au serveur de son langage : la connexion
     * existante s'y raccroche (le document part par {@code didOpen}
     * au serveur vivant), la première attache la MONTE (la poignée
     * de main y court une seule fois — les suivants l'attendent).
     *
     * <p>La définition peut être NULL : le CATALOGUE du registre y
     * répond (une définition y fut enregistrée par {@link #register}
     * ou une attache passée) ; sans définition connue, l'attache
     * échoue honnêtement (null — la façade dira « la liaison ne
     * monte pas »).</p>
     *
     * @param languageId l'identifiant du langage au protocole ("java",
     *                   "lua"…), jamais {@code null}
     * @param definition la définition du serveur, ou null pour le
     *                   catalogue du registre
     * @param uri        l'URI du document, jamais {@code null}
     * @param text       le texte du document, jamais {@code null}
     * @param listener   l'écouteur des publications de CE document
     * @return la liaison au serveur partagé, {@code null} si la
     *         fabrique a échoué (la cause y reste muette : la façade
     *         y dira « la liaison ne monte pas »)
     */
    public synchronized LspSession attach(String languageId,
            ServerDefinition definition, String uri, String text,
            DocumentListener listener) {
        ServerDefinition known = definition;
        if (known == null) {
            known = catalog.get(languageId);
        } else {
            // le catalogue se nourrit : la définition posée y reste
            // (les passages d'onglet suivants n'ont plus à la reporter)
            catalog.put(languageId, known);
        }
        if (known == null) {
            // aucun serveur connu pour ce langage : l'attache échoue
            // honnêtement (la façade y dira sa déconnexion)
            return null;
        }
        Connection connection = servers.get(languageId);
        if (connection == null || connection.dead) {
            // Une connexion MORTE ne se rallume jamais (le rapport du
            // terrain : la langue restait muette jusqu'au redémarrage de
            // l'app — l'attache y raccrochait des documents sur une liaison
            // éteinte, la queue n'attendait personne) : le remplacement
            // repart de zéro, l'ancienne part au garbage (sa queue pendante
            // avec elle).
            if (connection != null) {
                pending.remove(connection);
            }
            connection = openConnection(languageId, known,
                    workspaceRoot != null ? workspaceRoot : rootOf(uri));
            if (connection == null) {
                // la fabrique a échoué : le serveur n'existe pas (le
                // langage n'y garde aucune trace — un nouvel essai y
                // repartira propre)
                return null;
            }
        }
        connection.attachedEditors++;
        listenersFor(uri).add(listener);
        // le document part au serveur : la poignée de main passée le
        // permet, l'attente sinon la queue (l'avis reviendra par URI)
        synchronized (connection.openedUris) {
            if (connection.handshaken && !connection.openedUris.contains(uri)) {
                connection.openedUris.add(uri);
                connection.session.didOpen(uri, text, languageId);
            } else if (!connection.openedUris.contains(uri)) {
                connection.openedUris.add(uri);
                queueDocument(connection, uri, text, languageId);
            }
        }
        return connection.session;
    }

    /**
     * LE BLOC DE MONTAGE PARTAGÉ — la connexion neuve d'un langage : la
     * fabrique y ouvre la liaison (les publications partent au dispatch,
     * la mort du canal ferme la connexion partagée, la progression porte
     * le NOM du serveur), la racine s'y pose, la poignée de main y court
     * (les documents des attacheurs suivants partiront APRÈS — la leçon
     * du branchement : un didOpen pendant l'initialize, le serveur réel
     * le rejette). L'{@link #attach} y passe à sa première attache, le
     * {@link #mount} à la préchauffe de l'espace.
     *
     * @param languageId le langage de la connexion, jamais {@code null}
     * @param known      la définition du serveur, jamais {@code null}
     * @param rootUri    la racine de l'espace (le dossier du projet)
     * @return la connexion montée (poignée de main en cours), ou
     *         {@code null} si la fabrique a échoué (la connexion part,
     *         le langage n'y garde aucune trace — un nouvel essai y
     *         repartira propre)
     */
    private Connection openConnection(String languageId,
            ServerDefinition known, String rootUri) {
        Connection connection = new Connection(known);
        servers.put(languageId, connection);
        final Connection mounting = connection;
        // le nom du serveur tel que l'écouteur de progression le
        // dira (la définition capturée doit être FINALE)
        final ServerDefinition serverDef = known;
        try {
            connection.session = known.openSession(
                    new LspSession.Listener() {
                        @Override
                        public void onDiagnostics(String published,
                                List<LspDiagnostic> fresh) {
                            publish(published, fresh);
                        }

                        @Override
                        public CompletableFuture<Boolean> onApplyEdit(
                                String label,
                                Map<String, List<LspTextEdit>> edits) {
                            return dispatchApplyEdit(label, edits);
                        }

                        @Override
                        public void onProgress(String token,
                                LspProgress progress) {
                            // l'indexation du serveur remonte avec SON
                            // NOM (la carte des travaux de l'hôte dit
                            // QUI parle — « Indexation des sources »
                            // sans nom ne dit rien à l'atelier)
                            dispatchProgress(serverDef.name(), token, progress);
                        }

                        @Override
                        public boolean wantsProgress() {
                            // QUALIFIÉ : sans le qualificatif, la
                            // méthode se rappellerait ELLE-MÊME (la
                            // classe anonyme la surcharge) — la
                            // volonté de l'ESPACE se demande à l'espace
                            return LspWorkspace.this.wantsProgress();
                        }
                    },
                    died -> onSessionDead(mounting.session));
        } catch (IOException noPipe) {
            // la fabrique a échoué : le serveur n'existe pas (le
            // langage n'y garde aucune trace — un nouvel essai y
            // repartira propre)
            servers.remove(languageId);
            return null;
        }
        // la connexion naît : la poignée de main y court (les
        // documents des attacheurs suivants partiront APRÈS)
        final Connection mounted = connection;
        mounted.session.setRootUri(rootUri);
        CompletableFuture<InitializeResult> handshake =
                mounted.session.initialize("pigma");
        mounted.handshaken = false;
        handshake.whenComplete((result, failure) -> {
            final Connection died = mounted;
            if (failure != null || result == null) {
                // la négociation a échoué : la connexion meurt au
                // départ — les attacheurs y l'apprendront
                died.deadReason = failure != null
                        ? failure.getMessage() : "aucune réponse";
                died.session.shutdown();
                tellServer(died.definition.name(), false,
                        died.deadReason);
                return;
            }
            died.handshaken = true;
            tellServer(died.definition.name(), true, null);
            // les documents des attenteurs partent (la poignée de
            // main complète les y autorise — la leçon du
            // branchement : un didOpen pendant l'initialize, le
            // serveur réel le rejette)
            openQueued(died);
        });
        return connection;
    }

    /**
     * Le document en queue d'ouverture (la poignée de main pas
     * encore passée — la suite de l'attache l'ouvrira).
     */
    private final Map<Connection, Map<String, String[]>> pending =
            new HashMap<>();

    /**
     * Un document part quand la poignée de main aura passé : la queue
     * le porte jusqu'à la suite du handshake (le texte y vit avec
     * son langage).
     */
    private void queueDocument(Connection connection, String uri,
            String text, String languageId) {
        Map<String, String[]> queue = pending.computeIfAbsent(
                connection, key -> new HashMap<>());
        queue.put(uri, new String[] {text, languageId});
    }

    /** Ouvre les documents en queue (le handshake a passé). */
    private synchronized void openQueued(Connection connection) {
        Map<String, String[]> queue = pending.remove(connection);
        if (queue == null) {
            return;
        }
        for (Map.Entry<String, String[]> entry : queue.entrySet()) {
            connection.session.didOpen(entry.getKey(),
                    entry.getValue()[0], entry.getValue()[1]);
        }
    }

    /**
     * Le texte du document change (le serveur partagé s'y
     * synchronise — la façade y pousse les frappes). La connexion du
     * langage court encore sa poignée de main ? La salve REJOINT LA
     * QUEUE du didOpen (le texte intégral y remplace l'entrée en
     * attente) : la façade croit volontiers sa liaison ouverte — le
     * nom du serveur voisin l'y a dit (deux connexions du même nom,
     * l'écouteur filtré par le nom seul ne les distingue pas) — et
     * l'avis parti trop tôt mourait SANS RETOUR : le document ne se
     * synchronisait jamais, le scénario du registre partagé échouait
     * un passage sur deux au harnais.
     *
     * @param languageId le langage du document
     * @param uri       l'URI du document
     * @param text      le texte neuf
     */
    public synchronized void didChange(String languageId, String uri,
            String text) {
        Connection connection = servers.get(languageId);
        if (connection == null) {
            return;
        }
        if (!connection.handshaken) {
            queueDocument(connection, uri, text, languageId);
            return;
        }
        connection.session.didChange(uri, text);
    }

    /**
     * La SAUVEGARDE d'un document se dit au serveur de son langage
     * (didSave du protocole, le texte porté — les serveurs qui
     * rejouent l'analyse à la sauvegarde y tiennent le document
     * exact). La poignée de main court encore ? La sauvegarde
     * rejoint la queue du didOpen (le texte intégral y remplace
     * l'entrée en attente) — la même file qui sauve le didChange.
     *
     * @param languageId le langage du document
     * @param uri        l'URI du document sauvegardé
     * @param text       le texte complet sauvegardé
     */
    public synchronized void didSave(String languageId, String uri,
            String text) {
        Connection connection = servers.get(languageId);
        if (connection == null) {
            return;
        }
        if (!connection.handshaken) {
            queueDocument(connection, uri, text, languageId);
            return;
        }
        connection.session.didSave(uri, text);
    }

    /**
     * Un éditeur se détache du serveur de son document : le dernier
     * parti ferme le serveur (la durée de vie du processus y suit
     * les documents, pas les écrans), les autres vivent — SAUF la
     * politique keep-alive : le serveur y survit (son document se
     * ferme pareil au protocole, l'arrêt explicite seul le ferme).
     *
     * @param languageId le langage du document
     * @param uri        l'URI du document
     * @param listener   l'écouteur parti
     */
    public synchronized void detach(String languageId, String uri,
            DocumentListener listener) {
        Connection connection = servers.get(languageId);
        if (connection == null) {
            return;
        }
        List<DocumentListener> at = listeners.get(uri);
        if (at != null) {
            at.remove(listener);
        }
        connection.attachedEditors--;
        // le document se ferme au serveur quand plus aucun écouteur
        // ne le lit (le protocole y range son texte)
        if (at == null || at.isEmpty()) {
            diagnosticsByUri.remove(uri);
            if (connection.handshaken && connection.openedUris.remove(uri)
                    && connection.session != null) {
                // didClose au protocole : le serveur range le texte
                connection.session.didClose(uri);
            }
        }
        if (connection.attachedEditors <= 0 && !keepAlive) {
            // le dernier éditeur parti : le serveur meurt (les
            // ressources du processus s'y rendent)
            servers.remove(languageId);
            pending.remove(connection);
            if (connection.session != null) {
                connection.session.shutdown();
            }
            tellServer(connection.definition.name(), false,
                    connection.deadReason);
        }
    }

    /**
     * Le serveur de la façade est mort (le canal s'est fermé) : la
     * connexion partagée l'apprend — les éditeurs raccrochés y
     * suivent (la façade y porte sa machine à états).
     *
     * @param liaisonMorte la liaison morte
     */
    public synchronized void onSessionDead(LspSession liaisonMorte) {
        for (Map.Entry<String, Connection> entry : servers.entrySet()) {
            Connection connection = entry.getValue();
            if (connection.session == liaisonMorte) {
                connection.handshaken = false;
                connection.dead = true;
                connection.deadReason = "le serveur s'est arrêté";
                connection.openedUris.clear();
                tellServer(connection.definition.name(), false,
                        connection.deadReason);
                break;
            }
        }
    }

    /**
     * La publication du serveur (dispatch par URI) : les écouteurs
     * du document y reçoivent seuls l'avis — l'éditeur du document B
     * ne voit JAMAIS celui du document A.
     *
     * @param uri         l'URI du document publié
     * @param diagnostics les avis publiés
     */
    public synchronized void publish(String uri,
            List<LspDiagnostic> diagnostics) {
        diagnosticsByUri.put(uri, List.copyOf(diagnostics));
        List<DocumentListener> at = listeners.get(uri);
        if (at != null) {
            for (DocumentListener listener : at) {
                listener.onDiagnostics(uri, diagnostics);
            }
        }
    }

    /**
     * Les diagnostics courants d'un document (le panneau de l'hôte
     * s'y lit sans attente).
     *
     * @param uri l'URI du document
     * @return les avis publiés, jamais {@code null} (vide : aucun)
     */
    public synchronized List<LspDiagnostic> diagnosticsOf(String uri) {
        return diagnosticsByUri.getOrDefault(uri, List.of());
    }

    /**
     * Un écouteur du cycle des serveurs se pose (les toasts de
     * l'hôte y naissent).
     *
     * @param listener l'écouteur, jamais {@code null}
     */
    public void addServerListener(ServerListener listener) {
        serverListeners.add(listener);
        // l'état courant s'y dit à l'arrivée (le raccrochage d'un
        // serveur déjà vivant : l'événement de sa naissance est
        // parti sans le nouvel abonné)
        for (Connection connection : servers.values()) {
            listener.onServerStateChanged(connection.definition.name(),
                    connection.handshaken, connection.deadReason);
        }
    }

    /**
     * Un écouteur du cycle s'en va (la façade qui se rattache en pose
     * un NEUF : l'ancien part — le rapport du terrain : chaque
     * attache en ajoutait un SANS jamais le retirer, les événements
     * y parlaient N fois à une façade qui n'en attendait qu'un).
     *
     * @param listener l'écouteur parti
     */
    public void removeServerListener(ServerListener listener) {
        if (listener == null) {
            return;
        }
        serverListeners.remove(listener);
    }

    /**
     * La liaison d'un langage vit-elle (la poignée de main PASSÉE) ?
     * La façade y lit l'état d'un serveur déjà vivant qu'elle raccroche :
     * aucun événement ne reviendra lui dire « branché » (sa naissance
     * est partie bien avant son écouteur).
     *
     * @param languageId le langage demandé
     * @return vrai quand le serveur du langage vit et a passé sa poignée de main
     */
    public synchronized boolean isAlive(String languageId) {
        Connection connection = servers.get(languageId);
        return connection != null && connection.handshaken;
    }

    /**
     * Un écouteur de la progression des travaux se pose : chaque phase
     * de chaque serveur de l'espace y remonte (le nom du serveur en
     * tête). La capacité client {@code window.workDoneProgress} suit
     * la pose — les serveurs déjà vivants ne l'ont pas déclarée à
     * leur poignée de main : leurs travaux futurs partiront à
     * l'écouteur dès qu'une nouvelle liaison la déclarera.
     *
     * @param listener l'écouteur, jamais {@code null}
     */
    public void addProgressListener(ProgressListener listener) {
        progressListeners.add(listener);
    }

    /**
     * L'espace veut-il la progression ? (la capacité client se déclare
     * sur ce verdict — la discipline du dépôt : rien sans
     * gestionnaire)
     *
     * @return vrai quand au moins un écouteur écoute
     */
    private boolean wantsProgress() {
        return !progressListeners.isEmpty();
    }

    /**
     * La progression d'un serveur part aux écouteurs de l'espace (le
     * nom du serveur en tête — c'est LUI que l'hôte affiche).
     */
    private void dispatchProgress(String serverName, String token,
            LspProgress progress) {
        for (ProgressListener listener : progressListeners) {
            listener.onServerProgress(serverName, token, progress);
        }
    }

    /** Le compte des serveurs vivants (le harnais y lit l'état). */
    public synchronized int liveServers() {
        int alive = 0;
        for (Connection connection : servers.values()) {
            if (connection.handshaken) {
                alive++;
            }
        }
 return alive;
    }

    /** Le compte des documents partagés par URI (le harnais y lit). */
    public synchronized int sharedDocuments() {
        int opened = 0;
        for (Connection connection : servers.values()) {
            opened += connection.openedUris.size();
        }
        return opened;
    }

    /**
     * La demande d'édition du serveur partagé va à l'éditeur d'un des
     * documents qu'elle touche (le premier qui a un écouteur) : il pose
     * son document et passe les autres à l'hôte.
     */
    private CompletableFuture<Boolean> dispatchApplyEdit(String label,
            Map<String, List<LspTextEdit>> edits) {
        for (String touched : edits.keySet()) {
            List<DocumentListener> attached = listeners.get(touched);
            if (attached != null && !attached.isEmpty()) {
                return attached.get(0).onApplyEdit(label, edits);
            }
        }
        // aucun document touché n'est ouvert : le premier éditeur attaché
        // (l'hôte tient les fichiers fermés)
        for (List<DocumentListener> attached : listeners.values()) {
            if (!attached.isEmpty()) {
                return attached.get(0).onApplyEdit(label, edits);
            }
        }
        return CompletableFuture.completedFuture(Boolean.FALSE);
    }

    /** La fabrique des listes d'écouteurs par URI. */
    private List<DocumentListener> listenersFor(String uri) {
        return listeners.computeIfAbsent(uri,
                key -> new CopyOnWriteArrayList<>());
    }

    /** Le dit du cycle aux écouteurs (le fil du lecteur y appelle). */
    private void tellServer(String name, boolean connected, String reason) {
        for (ServerListener listener : serverListeners) {
            listener.onServerStateChanged(name, connected, reason);
        }
    }

    /** La racine d'une URI de document (le dossier du serveur). */
    private static String rootOf(String uri) {
        if (uri == null) {
            return "file:///";
        }
        int slash = uri.lastIndexOf('/');
        return slash >= 0 ? uri.substring(0, slash + 1) : uri + "/";
    }

    /**
     * La définition in-process : le serveur vit dans la même
     * machine (lsp4j porte les tubes).
     *
     * @param name   le nom du serveur
     * @param server le serveur déjà construit
     * @return la définition, prête à l'espace
     */
    public static ServerDefinition inProcess(String name,
            Supplier<LanguageServer> server) {
        return new ServerDefinition() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public LspSession openSession(LspSession.Listener publications,
                    java.util.function.Consumer<LspSession> death)
                    throws IOException {
                return LspSession.beside(server.get(),
                        bridging(publications, death));
            }
        };
    }

    /**
     * La définition par processus : l'exécutable vit hors de la
     * machine (les flux standard portent le protocole).
     *
     * @param name    le nom du serveur
     * @param builder le processus du serveur (déjà configuré)
     * @return la définition, prête à l'espace
     */
    public static ServerDefinition ofProcess(String name,
            Supplier<Process> builder) {
        return new ServerDefinition() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public LspSession openSession(LspSession.Listener publications,
                    java.util.function.Consumer<LspSession> death)
                    throws IOException {
                return LspSession.overProcess(builder.get(),
                        bridging(publications, death));
            }
        };
    }

    /**
     * Le pont des fabriques : les publications du serveur partent au
     * dispatch, la mort du canal à la connexion partagée (les deux
     * ensemble — la fabrique n'en porte qu'une). La progression
     * traverse ({@code $/progress} — la fabrique ne la connaît pas,
     * l'écouteur de l'espace la veut).
     */
    private static LspSession.Listener bridging(
            LspSession.Listener publications,
            java.util.function.Consumer<LspSession> death) {
        return new LspSession.Listener() {
            @Override
            public void onStopped(boolean byServer) {
                death.accept(null);
            }

            @Override
            public void onDiagnostics(String published,
                    List<LspDiagnostic> fresh) {
                if (publications != null) {
                    publications.onDiagnostics(published, fresh);
                }
            }

            @Override
            public CompletableFuture<Boolean> onApplyEdit(String label,
                    Map<String, List<LspTextEdit>> edits) {
                return publications == null
                        ? CompletableFuture.completedFuture(Boolean.FALSE)
                        : publications.onApplyEdit(label, edits);
            }

            @Override
            public void onProgress(String token, LspProgress progress) {
                if (publications != null) {
                    publications.onProgress(token, progress);
                }
            }

            @Override
            public boolean wantsProgress() {
                return publications != null && publications.wantsProgress();
            }
        };
    }
}
