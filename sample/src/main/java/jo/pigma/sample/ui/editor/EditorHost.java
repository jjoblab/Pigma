package jo.pigma.sample.ui.editor;

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.ai.AiAssistant;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.editor.popups.PopupStyle;
import jo.pigma.editor.popups.QuickActionCard;
import jo.pigma.lsp.LspWorkspace;
import jo.pigma.sample.DemoLanguageServer;
import jo.pigma.sample.DemoTexts;
import jo.pigma.sample.FakeAiBackend;
import jo.pigma.sample.CrashJournal;
import jo.pigma.sample.data.DocumentStore;
import jo.pigma.sample.data.Drafts;
import jo.pigma.sample.data.ProjectRepository;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.domain.OpenDocuments;
import jo.pigma.sample.lsp.HostNavigation;
import jo.pigma.sample.lsp.ServerJournal;
import jo.pigma.sample.lsp.ServerLauncher;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.sample.ui.sheet.MetricsSheet;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;

/**
 * L'HÔTE DE L'ÉDITEUR (phase 1 de la refonte — le câblage vivait dans
 * l'écran) : branche {@link EditorView} + {@link LspEditor} et les
 * fournisseurs à un document. Le serveur de langage (la façade, son
 * cycle de connexion, ses deux boutons), le DUO (le registre partagé
 * de l'espace de travail, le second éditeur), l'IA DE DÉMONSTRATION
 * (le moteur faux, jamais un fournisseur) et les opérations de
 * document (l'ouverture d'un onglet, les gros fichiers, le hors
 * normes par langage, les intentions de l'ampoule) y vivent — l'écran
 * ne garde que la coque : la navigation, l'état, la disposition.
 *
 * <p>Le comportement est CELUI DE L'ÉCRAN D'AVANT, au trait près :
 * chaque toast, chaque section du journal des plantages, chaque
 * libellé de bouton — les essais d'intégration y lisent.</p>
 */
public final class EditorHost {

    /**
     * Le document de la démo Java (l'URI stable du protocole).
     */
    private static final String DOC_URI = "file:///demo.java";

    /** La consolidation : le cycle des langages du hors normes. */
    private static final String[] HUGE_CYCLE =
            {"XML", "JSON", "KOTLIN", "LUA", "SQL", "JAVA"};

    private final Activity activity;
    private final EditorView editor;
    private final LanguageRegistry languages;
    private final MainViewModel model;
    private final MetricsSheet sheet;
    private final ProjectRepository repository;
    private final OpenDocuments openDocuments;

    /**
     * LE JOURNAL DES SERVEURS (phase 3 : les connexions, les morts
     * avec leurs raisons, la sortie du serveur externe — l'écran
     * des serveurs y lit).
     */
    private final ServerJournal serverJournal = new ServerJournal();

    /** La navigation de l'hôte (les places d'ailleurs, phase 3). */
    private HostNavigation navigation;

    /**
     * Le service d'écriture (phase 2 : AUCUNE écriture de disque sur
     * le fil d'interface — la règle du plan §9.1) : l'enregistrement,
     * les brouillons et la sauvegarde d'arrêt y passent, les
     * résultats reviennent au fil d'interface.
     */
    private final java.util.concurrent.ExecutorService writeService =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    /**
     * Le rafraîchissement de l'écran (le statut, la feuille) : les
     * opérations de document l'appellent quand l'écran doit suivre.
     */
    private final Runnable screenRefresh;

    /** La façade du serveur de langage, attachée à la vue. */
    private LspEditor lsp;

    /** Le bouton LSP : branche (et débranche) le serveur de démonstration. */
    private final Button lspButton;

    /** Le bouton LSP Lua : branche le serveur EmmyLua réel par processus. */
    private final Button lspLuaButton;

    /** L'étiquette du serveur branché (la feuille la lit). */
    private String lspLabel;

    /** La position dans le cycle du hors normes par langage. */
    private int hugeCycleAt;

    /**
     * L'INSTANTANÉ DE BROUILLON en attente (la dernière salve gagne —
     * le texte et le curseur s'y posent, jamais le fil d'interface).
     */
    private record DraftSnapshot(String name, String text, int caret) {
    }

    /** La dernière salve de brouillon (null : rien à écrire). */
    private volatile DraftSnapshot latestDraft;

    /** Une écriture de brouillon est-elle déjà en vol ? */
    private final java.util.concurrent.atomic.AtomicBoolean draftScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /** Le registre partagé (le bouton Duo y attache deux éditeurs). */
    private LspWorkspace workspace;

    /** La façade du second éditeur (null : le mode duo vit éteint). */
    private LspEditor duo;

    /** Le second éditeur (l'espace de travail partagé s'y éprouve). */
    private EditorView duoEditor;

    /** LE MOTEUR DE DÉMONSTRATION (B6) : l'« IA de démonstration » —
     * jamais un fournisseur, déterministe, sans réseau. */
    private FakeAiBackend demoBackend;

    /** La façade de l'IA de démonstration (null : éteinte — aucune
     * action d'IA ne se propose, la preuve du « désactivé par
     * défaut »). */
    private AiAssistant demoAssistant;

    /** La colonne du contenu (le second éditeur du Duo s'y pose). */
    private LinearLayout contentColumn;

    /** Le menu coulissant (l'étiquette du bouton Duo s'y cherche). */
    private LinearLayout menuColumn;

    /**
     * L'hôte se construit : la vue y vit, les deux boutons de serveur
     * y naissent (leurs machines sont ici).
     *
     * @param activity       l'écran hôte (les toasts y parlent)
     * @param editor         la vue d'éditeur branchée
     * @param languages      le registre des langages
     * @param model          l'état de l'écran
     * @param sheet          la feuille des mesures
     * @param repository     le dépôt de projets (phase 2 : les fichiers réels)
     * @param openDocuments  les documents ouverts (phase 2 : le côté fichier)
     * @param screenRefresh  le rafraîchissement de l'écran (statut, feuille)
     */
    public EditorHost(Activity activity, EditorView editor,
            LanguageRegistry languages, MainViewModel model,
            MetricsSheet sheet, ProjectRepository repository,
            OpenDocuments openDocuments, Runnable screenRefresh) {
        this.activity = activity;
        this.editor = editor;
        this.languages = languages;
        this.model = model;
        this.sheet = sheet;
        this.repository = repository;
        this.openDocuments = openDocuments;
        this.screenRefresh = screenRefresh;
        lspButton = new Button(activity);
        lspButton.setText("LSP");
        lspButton.setContentDescription("Brancher le serveur de langage JSON");
        lspButton.setOnClickListener(this::onLspToggleClicked);
        lspLuaButton = new Button(activity);
        lspLuaButton.setText("LSP Lua");
        lspLuaButton.setContentDescription("Brancher le serveur de langage Lua");
        lspLuaButton.setOnClickListener(this::onLspLuaClicked);
    }

    /**
     * LE CÂBLAGE DU SERVEUR DE LANGAGE VIT DANS LA FAÇADE : l'attache
     * et les écouteurs (le cycle de la connexion au doigt, les
     * diagnostics à la feuille), les intentions de l'hôte à l'ampoule.
     */
    public void attach() {
        lsp = LspEditor.attach(editor);
        // LA NAVIGATION DE L'HÔTE (phase 3) : les places d'ailleurs
        // ouvrent l'onglet du document cible, les remplacements des
        // autres documents se posent — l'éditeur ne tient qu'un
        // document, l'hôte en tient douze
        navigation = new HostNavigation(activity, this, languages,
                repository, openDocuments);
        lsp.setNavigationListener(navigation);
        // le cycle de la connexion au doigt : le toast y dit la
        // liaison en cours, vivante, morte (avec sa raison) — la
        // machine à états de la bibliothèque y parle à l'écran
        lsp.setConnectionListener((status, reason) -> {
            serverJournal.add("connexion : " + status
                    + (reason == null ? "" : " — " + reason));
            activity.runOnUiThread(() ->
                    onLspConnectionChanged(status, reason));
        });
        lsp.setDiagnosticsListener(fresh -> activity.runOnUiThread(() -> {
            sheet.updateDiagnostics();
            editor.invalidate();
        }));
        // les intentions de l'hôte : l'ampoule jaune de la gouttière
        // les porte avec celles de l'éditeur
        editor.setQuickActionProvider(this::hostQuickActions);
        // LE BROUILLON S'AMORTIT (phase 2) : la salve de frappes ne
        // paie QU'UNE écriture — la capture se fait ICI (le fil
        // d'interface seul touche le tampon), l'écriture part au
        // service dès la première salve et la DERNIÈRE capture gagne
        // (une seule tâche en vol, jamais la file de la vue : les
        // essais de caractérisation y restent maîtres de leur fil)
        editor.getBuffer().addListener(new jo.pigma.core.TextListener() {
            @Override
            public void textChanged(jo.pigma.core.TextBuffer buffer,
                    int start, int removedLength, int insertedLength,
                    int revision) {
                String name = model.currentTab();
                if (name == null || openDocuments.opened(name) == null) {
                    return;
                }
                latestDraft = new DraftSnapshot(name, buffer.toString(),
                        editor.getCaretOffset());
                if (draftScheduled.compareAndSet(false, true)) {
                    writeService.execute(() -> {
                        draftScheduled.set(false);
                        DraftSnapshot snapshot = latestDraft;
                        latestDraft = null;
                        if (snapshot != null) {
                            Drafts.write(draftsDir(), snapshot.name(),
                                    snapshot.caret(), java.util.List.of(),
                                    snapshot.text());
                        }
                    });
                }
            }
        });
    }

    /**
     * LE DÉMARRAGE de la démo : la vue de bibliothèque démarre vide,
     * l'hôte charge son contenu — ici la démo Java (le chargement
     * n'est pas une édition à défaire, l'histoire repart vide) ; LES
     * EXTRAITS du langage s'y posent, le document s'y enregistre AUX
     * RÉCENTS, la RÉFÉRENCE DES BARRES et la FLÈCHE D'EXÉCUTION DES
     * TESTS aussi, le style des popups y est celui de l'hôte.
     */
    public void startup() {
        // LE PREMIER DOCUMENT (phase 2 : le fichier réel) : le
        // BROUILLON d'un processus tué — plus récent que le fichier —
        // l'emporte (le texte non enregistré revient, le point
        // s'affiche, le curseur et les plis suivent) ; le fichier
        // sinon (le texte de la démonstration à l'octet près)
        DocumentStore.Loaded javaFile = repository.content("Java");
        Drafts.Draft javaDraft = Drafts.read(draftsDir(), "Java");
        boolean fromDraft = javaDraft != null && javaFile.modifiedAt() >= 0
                && javaDraft.writtenAt() > javaFile.modifiedAt();
        String firstText = fromDraft ? javaDraft.text() : DemoTexts.JAVA;
        openDocuments.open("Java", javaFile.text(), javaFile.encoding(),
                javaFile.bom(), javaFile.lineEnding(), null, fromDraft);
        editor.openDocument(Languages.JAVA, firstText,
                "Java (démo)", () -> openDemoDocument("Java"));
        if (fromDraft) {
            editor.caretTo(Math.min(javaDraft.caret(),
                    javaDraft.text().length()));
            for (int fold : javaDraft.folds()) {
                editor.toggleFoldAt(fold);
            }
        }
        // la RÉFÉRENCE DES BARRES : le texte ENREGISTRÉ du fichier
        // (l'écart au disque, pas l'écart à la démonstration)
        editor.setChangeBase(javaFile.text());
        // LA FLÈCHE D'EXÉCUTION DES TESTS (l'onglet Tests la porte) :
        // le tap à la gouttière y dit sa ligne — l'hôte du sample y
        // dit la sienne (le sien exécuterait, le toaste)
        editor.setTestLineListener(line -> Toast.makeText(activity,
                "Exécution du test — ligne " + (line + 1),
                Toast.LENGTH_SHORT).show());
        // le premier onglet vit : son document porte son URI (les
        // passages suivants y sauvegarderont son état)
        model.setCurrentDocument("Java", "Java (démo)");
        editor.setHostDocument(languages.uriOf("Java"));
        // le style des popups : l'hôte pose le sien — fond translucide
        // un peu plus léger, coins plus ronds, largeur accrue (l'API
        // de la bibliothèque, tout y se règle)
        editor.serverMenus().setPopupStyle(PopupStyle.builder()
                .backgroundArgb(0xD9F6F8FA)
                .borderArgb(0xA8B5B5B5)
                .cornerRadiusDp(20)
                .minCardWidthDp(400)
                .maxCardWidthDp(500)
                .build());
        editor.getUndoStack().clear();
    }

    /**
     * LA RESTAURATION (la rotation, le processus tué) : l'onglet et
     * le texte reviennent — le texte comme un contenu posé (pas une
     * édition à défaire : l'histoire repart vide), l'onglet restauré
     * redevient le courant (l'état des autres onglets repart vide,
     * le passage suivant les rouvrira propres).
     *
     * @param tab  l'indice de l'onglet restauré
     * @param text le texte restauré
     */
    public void restoreDemoDocument(int tab, String text) {
        String name = MainViewModel.TAB_LABELS[tab];
        editor.setLanguage(languages.languageOf(name), text);
        editor.getUndoStack().clear();
        model.setCurrentDocument(name, name + " (démo)");
        editor.setHostDocument(languages.uriOf(name));
        CrashJournal.setSection(model.currentScenario());
        model.setLoggedFirstColoration(false);
        screenRefresh.run();
    }

    /**
     * Les conteneurs du Duo s'y posent (l'écran les rend après sa
     * disposition) : la colonne du contenu reçoit le second éditeur,
     * le menu porte l'étiquette du bouton.
     *
     * @param contentColumn la colonne du contenu de l'écran
     * @param menuColumn    le menu coulissant de l'écran
     */
    public void bindContainers(LinearLayout contentColumn,
            LinearLayout menuColumn) {
        this.contentColumn = contentColumn;
        this.menuColumn = menuColumn;
    }

    /**
     * LE CURSEUR SAUTE à une place du document courant (l'aller-à
     * la définition d'ailleurs y mène — la place du protocole, la
     * ligne et le caractère).
     *
     * @param range la place visée, jamais null
     */
    public void jumpTo(jo.pigma.lsp.LspRange range) {
        int line = Math.max(0, range.start().line());
        int character = Math.max(0, range.start().character());
        jo.pigma.core.TextBuffer buffer = editor.getBuffer();
        int offset = Math.min(buffer.length(),
                buffer.getLineStart(line) + character);
        editor.caretTo(offset);
    }

    /**
     * La navigation de l'hôte (les places d'ailleurs — l'écran des
     * serveurs et les essais y lisent).
     */
    public HostNavigation navigation() {
        return navigation;
    }

    /**
     * Le journal des serveurs (l'écran des serveurs y lit).
     */
    public ServerJournal journal() {
        return serverJournal;
    }

    /**
     * Le dépôt de projets (la navigation et les essais y lisent les
     * textes réels).
     */
    public ProjectRepository repository() {
        return repository;
    }

    /**
     * L'état de l'écran (les essais y lisent l'onglet courant).
     */
    public MainViewModel model() {
        return model;
    }

    /** Le bouton LSP (le tiroir le pose à sa rangée). */
    public Button lspButton() {
        return lspButton;
    }

    /** Le bouton LSP Lua (le tiroir le pose à sa rangée). */
    public Button lspLuaButton() {
        return lspLuaButton;
    }

    /** La façade du serveur de langage (le harnais la lit). */
    public LspEditor lsp() {
        return lsp;
    }

    /** L'étiquette du serveur branché (la feuille la lit). */
    public String lspLabel() {
        return lspLabel;
    }

    /** La façade du second éditeur (le scénario Duo y lit l'état). */
    public LspEditor duo() {
        return duo;
    }

    /** Le registre partagé (le scénario y compte les serveurs). */
    public LspWorkspace workspace() {
        return workspace;
    }

    /** Le second éditeur (le scénario y frappe le document XML). */
    public EditorView duoEditor() {
        return duoEditor;
    }

    /** Le moteur de démonstration (null : éteint — le harnais le lit). */
    public FakeAiBackend demoBackend() {
        return demoBackend;
    }

    /** La façade de l'IA de démonstration (null : éteinte — le
     *  harnais la lit). */
    public AiAssistant demoAssistant() {
        return demoAssistant;
    }

    // ── Les documents ─────────────────────────────────────────────

    /**
     * Ouvre le document de démonstration d'un langage — le document
     * D'ONGLET : l'état de l'onglet qu'on quitte se garde, celui de
     * l'onglet qu'on ouvre se rend (l'annulation, la position, les
     * plis, la sélection survivent au voyage) ; le serveur de
     * langage suit — la liaison du langage de l'onglet y change de
     * document (didClose, didOpen au texte restauré), la liaison
     * d'un autre langage se débranche (le serveur de démonstration
     * ne voit que des documents Java : aucun autre onglet ne lui
     * parle).
     *
     * @param name le nom du langage (Java, XML, JSON, Kotlin, Lua, SQL)
     */
    public void openDemoDocument(String name) {
        // L'ÉTAT DE L'ONGLET QUI S'EN VA se garde — au PASSAGE d'un
        // autre onglet seulement : la réouverture du MÊME onglet (les
        // récents, le retour du harnais) rouvre le document vivant,
        // l'instantané sauvegardé y serait périmé (l'écran a vécu
        // depuis son départ). Le côté FICHIER suit : le point de
        // l'onglet se marque avant le départ (phase 2)
        boolean passing = model.isPassingTo(name);
        if (passing) {
            markCurrentDirty();
            writeDraftNow();
            model.saveLeavingState(editor.saveState());
        }
        // T6 DU PROMPT ONGLETS : RÉACTIVER L'ONGLET COURANT ne
        // réinitialise RIEN — l'annulation, le défilement, les plis
        // et le caret demeurent (ouvrir LE même texte par
        // openDocument repartirait de zéro ; le tap sur l'onglet
        // déjà affiché ne doit rien casser)
        if (!passing && model.currentTab() != null
                && model.currentTab().equals(name)) {
            editor.activateDocument();
            return;
        }
        // LE PREMIER PASSAGE du processus (phase 2 : le document
        // devient un vrai fichier) : le BROUILLON d'un processus
        // tué — plus récent que le fichier — l'emporte sur le
        // fichier (le texte non enregistré revient, le point
        // s'affiche, le curseur et les plis suivent) ; les
        // passages suivants lisent le document du modèle (l'état
        // de l'écran a vécu depuis)
        boolean fromDraft = false;
        int draftCaret = -1;
        java.util.List<Integer> draftFolds = java.util.List.of();
        if (openDocuments.opened(name) == null) {
            DocumentStore.Loaded loaded = repository.content(name);
            String text = loaded.text();
            Drafts.Draft draft = Drafts.read(draftsDir(), name);
            long fileWritten = repository.content(name).modifiedAt();
            if (draft != null && draft.writtenAt() > fileWritten
                    && fileWritten >= 0) {
                text = draft.text();
                fromDraft = true;
                draftCaret = draft.caret();
                draftFolds = draft.folds();
            }
            openDocuments.open(name, loaded.text(), loaded.encoding(),
                    loaded.bom(), loaded.lineEnding(), null, fromDraft);
            if (fromDraft) {
                editor.openDocument(languages.languageOf(name), text,
                        name + " (démo)", () -> openDemoDocument(name));
                editor.setHostDocument(languages.uriOf(name));
                editor.caretTo(Math.min(draftCaret, text.length()));
                for (int fold : draftFolds) {
                    editor.toggleFoldAt(fold);
                }
                afterDocumentOpened(name);
                return;
            }
        }
        EditorView.DocumentState state = passing ? model.savedStateOf(name) : null;
        if (state != null) {
            // l'onglet REVIENT : son état se rend (le didOpen du
            // serveur y emportera le texte restauré)
            editor.restoreState(state);
        } else {
            // UN SEUL TRAIT à l'éditeur : le langage, le texte, les
            // EXTRAITS du langage, l'enregistrement AUX RÉCENTS —
            // l'hôte n'inscrit plus que ses SURCHARGES propres (le
            // même document rouvre son état cuit — le trait de la vue)
            editor.openDocument(languages.languageOf(name),
                    openDocuments.opened(name).loadedText,
                    name + " (démo)", () -> openDemoDocument(name));
            editor.setHostDocument(languages.uriOf(name));
        }
        afterDocumentOpened(name);
    }

    /**
     * Ce qui suit TOUTE ouverture de document (la fin de la méthode
     * d'avant) : la référence des barres, le blame, le serveur,
     * l'IA, le scénario — le point de l'onglet se recalcule au
     * rafraîchissement.
     */
    private void afterDocumentOpened(String name) {
        // LA RÉFÉRENCE DES BARRES DE CHANGEMENT suit l'onglet : le
        // texte ENREGISTRÉ du document y vit la référence (le
        // fichier — la barre dit l'écart au disque, pas l'écart au
        // texte de démonstration ; les barres vivent à la frappe :
        // le vert de l'ajouté, l'ambre du modifié, le chevron de
        // la suppression)
        editor.setChangeBase(openDocuments.opened(name).loadedText);
        // LE BLAME SUIT LA RÉFÉRENCE : le récit factice de la démo y
        // vit (l'auteur, l'âge, le geste) ; la ligne reposée du caret
        // y lit le sien, la ligne changée y lit son non déposé
        editor.setBlameProvider(line -> {
            if (line % 12 == 11) {
                return null;
            }
            return (line % 3 == 0 ? "jo, il y a 2 jours"
                    : line % 3 == 1 ? "jo, il y a 3 semaines"
                            : "jo, hier · la réglette")
                    + " · ligne " + line;
        });
        // LE SERVEUR SUIT L'ONGLET : la liaison ne parle que le
        // langage de son document — même langage, le document change
        // de côté protocole ; autre langage, la liaison se débranche
        // (aucune requête ne part pour un document qu'elle ne connaît
        // pas)
        if (lsp.hasConnection() && model.lspLanguage() != null) {
            if (model.lspLanguage().equals(languages.languageIdOf(name))) {
                lsp.switchDocument(languages.uriOf(name),
                        languages.languageIdOf(name));
            } else {
                detachLsp();
            }
        }
        // L'IA DE DÉMONSTRATION suit l'onglet pareillement (le nom et
        // le langage voyagent dans chaque demande, la politique s'y
        // éprouve)
        if (demoAssistant != null) {
            demoAssistant.setDocument(name + " (démo)",
                    languages.languageIdOf(name));
        }
        model.setCurrentDocument(name, name + " (démo)");
        CrashJournal.setSection(model.currentScenario());
        model.setLoggedFirstColoration(false);
        screenRefresh.run();
    }

    /**
     * Un GROS DOCUMENT prend la vue (le tiroir y mène) : le gros
     * fichier Java, le hors normes.
     *
     * @param label    le libellé du bouton (le scénario le nomme)
     * @param language le langage du document
     * @param text     le texte du document
     */
    public void openBigDocument(String label, LanguageSyntax language,
            String text) {
        editor.setLanguage(language, text);
        // le document ouvert n'est plus celui d'un onglet : l'état
        // des onglets y demeure, le prochain passage ne
        // sauvegardera pas le hors normes sous un nom d'onglet
        model.leaveCurrentDocument(
                "Gros".equals(label) ? "gros fichier Java"
                : "50k l.".equals(label) ? "fichier 52 000 lignes"
                : label + " (démo)");
        CrashJournal.setSection(model.currentScenario());
        model.setLoggedFirstColoration(false);
        screenRefresh.run();
    }

    /**
     * Le hors normes par langage AVANCE (le tiroir y mène) : chaque
     * clic ouvre le langage suivant du cycle (XML, JSON, Kotlin,
     * SQL, Java…) — le texte se génère au clic (jamais à l'ouverture
     * de l'application), la consolidation y éprouve le moteur sur
     * chacun.
     */
    public void openHugeCycleNext() {
        String key = HUGE_CYCLE[hugeCycleAt % HUGE_CYCLE.length];
        hugeCycleAt++;
        editor.setLanguage(languages.languageOf(key),
                DemoTexts.hugeFile(key));
        model.leaveCurrentDocument("fichier 52 000 lignes (" + key + ")");
        CrashJournal.setSection("fichier 52 000 lignes (" + key + ")");
        model.setLoggedFirstColoration(false);
        screenRefresh.run();
    }

    // ── L'ampoule ─────────────────────────────────────────────────

    /**
     * Les intentions de l'hôte à une ligne (l'ampoule les porte) : la
     * date du jour au curseur, l'ouverture de la recherche.
     *
     * @param line   l'indice de la ligne
     * @param column la colonne du curseur
     * @return les actions de l'hôte, jamais null
     */
    private List<QuickActionCard.Entry> hostQuickActions(int line, int column) {
        return List.of(
                new QuickActionCard.Entry("Insérer la date du jour",
                        this::insertToday, QuickActionCard.Glyph.CALENDAR),
                new QuickActionCard.Entry("Ouvrir la recherche",
                        editor::toggleSearchPopup,
                        QuickActionCard.Glyph.SEARCH));
    }

    /**
     * L'intention de date : la date du jour se pose au curseur (une
     * unité d'annulation).
     */
    private void insertToday() {
        editor.insertAtCaret(java.time.LocalDate.now().toString());
    }

    // ── Le serveur de langage ─────────────────────────────────────

    /**
     * Branche le serveur de démonstration : UNE ligne d'écran (la
     * façade négocie l'initialisation, envoie le document, pose les
     * fournisseurs, reçoit les diagnostics — tout ce que l'écran
     * câblait avant elle). Débrancher coupe tout (le même
     * détachement que le serveur Lua).
     */
    private void onLspToggleClicked(View button) {
        // une liaison posée (vivante OU morte : la nettoyer) se
        // débranche ; le bouton ne rebranche jamais par-dessus
        if (lsp.hasConnection()) {
            detachLsp();
            return;
        }
        connectDemoServer();
    }

    /**
     * LE SERVEUR DE DÉMONSTRATION SE BRANCHE (le bouton du tiroir,
     * l'écran des serveurs — phase 3) : UNE ligne d'écran (la
     * façade négocie l'initialisation, envoie le document, pose les
     * fournisseurs, reçoit les diagnostics).
     */
    public void connectDemoServer() {
        try {
            lsp.connectInProcess(new DemoLanguageServer(DOC_URI), DOC_URI, "java");
        } catch (java.io.IOException noPipe) {
            Toast.makeText(activity, "la liaison LSP ne monte pas : " + noPipe.getMessage(),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        model.setLspLanguage("java");
        lspLabel = "serveur de démo";
        CrashJournal.setSection("LSP démo (branché)");
        lspButton.setText("LSP ✔");
        sheet.updateDiagnostics();
    }

    /**
     * LE SERVEUR EXTERNE SE BRANCHE (phase 3 — l'écran des serveurs
     * y mène) : la commande se lance par processus standard, la
     * façade cadre le protocole sur son entrée et sa sortie, la
     * sortie se journalise (les erreurs lisibles, le trafic).
     *
     * @param commandLine la commande et ses arguments, jamais null
     */
    public void connectExternalServer(String commandLine) {
        if (lsp.hasConnection()) {
            detachLsp();
        }
        if (commandLine == null || commandLine.trim().isEmpty()) {
            Toast.makeText(activity, "aucune commande à lancer",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Process server = ServerLauncher.launch(commandLine, serverJournal);
            lsp.connectProcess(server, DOC_URI, "java");
            model.setLspLanguage("java");
            lspLabel = "serveur externe";
            CrashJournal.setSection("LSP externe (branché)");
            lspButton.setText("LSP ✔");
            sheet.updateDiagnostics();
        } catch (java.io.IOException noLaunch) {
            Toast.makeText(activity, "le serveur externe ne part pas : "
                    + noLaunch.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /**
     * L'AUTRE DOCUMENT S'ÉCRIT (la navigation y mène — phase 3 :
     * les remplacements des autres documents, {@code
     * workspace/applyEdit}) : l'écriture part au service (atomique,
     * l'encodage et les fins de ligne d'origine), le dépôt suit —
     * le document OUVERT garde son état vivant (la confirmation de
     * la phase suivante y veillera).
     *
     * @param name    le nom du document du projet
     * @param updated le texte remplace (fins {@code \n})
     * @param from    la lecture d'origine (la garde de date, les
     *                fins de ligne)
     */
    public void writeExternalDocument(String name, String updated,
            DocumentStore.Loaded from) {
        java.io.File file = repository.fileOf(name, languages);
        writeService.execute(() -> {
            try {
                DocumentStore.write(file, updated, from);
                repository.saved(name, DocumentStore.read(file));
                serverJournal.add("document touché : "
                        + languages.fileNameOf(name));
            } catch (java.io.IOException failed) {
                serverJournal.add("l'écriture échoue : " + failed.getMessage());
            }
        });
    }

    /**
     * Branche le serveur Lua RÉEL — EmmyLua 0.25.1, un exécutable
     * indépendant embarqué dans l'application (le paquetage Android
     * l'extrait vers {@code nativeLibraryDir}, seul répertoire où un
     * exécutable vit depuis l'appareil) : la liaison le lance par
     * processus, lsp4j cadre les messages sur son entrée et sa sortie
     * standard, la négociation y apprend la synchronisation intégrale
     * (le texte entier part à chaque changement amorti). L'espace de
     * travail vit dans le cache : la bibliothèque standard Lua s'y
     * extrait, le document y est un vrai fichier. Débrancher coupe le
     * processus.
     */
    private void onLspLuaClicked(View button) {
        // une liaison posée (vivante OU morte : la nettoyer) se
        // débranche d'abord — le serveur neuf part propre
        if (lsp.hasConnection()) {
            detachLsp();
            return;
        }
        connectEmmyLuaServer();
    }

    /**
     * LE SERVEUR EMMYLUA SE BRANCHE (le bouton du tiroir, l'écran
     * des serveurs — phase 3) : l'éditeur passe au Lua (le serveur
     * analyse ce que l'écran montre, la coloration suit), UN SEUL
     * TRAIT à la façade (l'espace de travail, le fichier, le
     * processus, la liaison).
     */
    public void connectEmmyLuaServer() {
        // l'éditeur passe au Lua : le serveur analyse ce que l'écran
        // montre, la coloration suit (le lexeur Lua généré)
        editor.setLanguage(Languages.LUA, DemoTexts.LUA);
        editor.getUndoStack().clear();
        model.leaveCurrentDocument("Lua (démo)");
        CrashJournal.setSection("LSP Lua (branchement)");
        model.setLoggedFirstColoration(false);
        screenRefresh.run();

        try {
            lsp.connectEmmyLua(activity, DemoTexts.LUA);
            model.setLspLanguage("lua");
        } catch (java.io.IOException noServer) {
            Toast.makeText(activity, "le serveur Lua ne part pas : "
                    + noServer.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        // l'état de la connexion y décide désormais : le toast
        // « serveur connecté » naît de la machine à états (le
        // branchement seul ne vaut pas connexion — le handshake y
        // peut échouer)
        CrashJournal.setSection("LSP Lua (branchement)");
        sheet.updateDiagnostics();
    }

    /**
     * Le changement d'état de la connexion du serveur de langage :
     * l'écran le dit au doigt (le toast) — la liaison en cours, le
     * serveur vivant, le serveur mort avec sa raison (la stderr du
     * serveur EmmyLua y complète : sa dernière ligne dit la cause
     * exacte de la mort).
     *
     * @param status le nouvel état de la connexion
     * @param reason la cause du changement (null : pas de cause)
     */
    private void onLspConnectionChanged(LspEditor.ConnectionStatus status,
            String reason) {
        switch (status) {
            case CONNECTING:
                Toast.makeText(activity, "connexion au serveur…",
                        Toast.LENGTH_SHORT).show();
                break;
            case CONNECTED:
                // LA NOTIFICATION PÉRIMÉE (la course du plein du bac à
                // sable : le CONNECTED d'une liaison morte, en file
                // AVANT le débranchement, se vide APRÈS lui) ne
                // re-marque pas « vivante » une liaison débranchée —
                // l'état COURANT de la façade tranche, pas la file de
                // l'écran (StaleConnectionIT l'épingle)
                if (!lsp.isConnected()) {
                    break;
                }
                Toast.makeText(activity, "serveur connecté ✔",
                        Toast.LENGTH_SHORT).show();
                // les deux boutons de serveur suivent l'état réel de
                // la liaison (le branchement ne vaut pas connexion :
                // la machine à états y décide, le harnais y clique
                // sur le texte)
                lspButton.setText("LSP ✔");
                lspLuaButton.setText("LSP Lua ✔");
                screenRefresh.run();
                break;
            case DISCONNECTED:
            default:
                lspButton.setText("LSP");
                lspLuaButton.setText("LSP Lua");
                lspLabel = null;
                String stderr = lsp.lastEmmyLuaError(activity);
                String message = reason != null || stderr != null
                        ? "serveur déconnecté"
                                + (reason != null ? " — " + reason : "")
                                + (stderr != null ? " — " + stderr : "")
                        : "serveur déconnecté";
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                screenRefresh.run();
                break;
        }
    }

    /**
     * Débranche la liaison vivante (le serveur de démo ou le processus
     * EmmyLua) : la façade coupe tout (les fournisseurs se retirent,
     * la liaison s'arrête, le processus meurt, les caches se
     * rangent) — l'écran ne range que ses boutons et sa feuille.
     */
    public void detachLsp() {
        lsp.disconnect();
        model.setLspLanguage(null);
        lspLabel = null;
        CrashJournal.setSection(model.currentScenario());
        lspButton.setText("LSP");
        lspLuaButton.setText("LSP Lua");
        sheet.updateDiagnostics();
    }

    /**
     * Le serveur de la façade meurt : la liaison se coupe sous lui
     * sans débrancher la façade (le harnais y reproduit le crash de
     * l'appareil — la future de correctifs échoue « flux fermé »,
     * la réponse arrive null).
     */
    public void killServer() {
        lsp.harnessKillSession();
    }

    // ── Les fichiers réels (phase 2) ────────────────────────────────

    /** Le répertoire des brouillons (le cache de l'application). */
    private java.io.File draftsDir() {
        return new java.io.File(activity.getCacheDir(), "drafts");
    }

    /**
     * La sale-té du document COURANT se marque : le tampon se
     * compare au texte enregistré (le point de l'onglet vit au
     * rafraîchissement de l'écran).
     */
    public void markCurrentDirty() {
        String name = model.currentTab();
        if (name != null) {
            openDocuments.markDirty(name, editor.getBuffer().toString());
        }
    }

    /**
     * La sale-té d'un document (le point de l'onglet s'y affiche —
     * l'écran demande au rafraîchissement).
     *
     * @param name le nom du document
     * @return le document porte un changement non enregistré
     */
    public boolean isDirty(String name) {
        OpenDocuments.Doc doc = openDocuments.opened(name);
        return doc != null && doc.dirty;
    }

    /**
     * LE BROUILLON du document courant se pose (l'édition l'amortit :
     * la salve de frappes n'y paie qu'une écriture) — le texte, le
     * curseur, les plis partent au cache (le service d'écriture,
     * jamais le fil d'interface). Un document PROPRE n'y écrit
     * rien : son brouillon s'efface (le fichier seul demeure).
     */
    public void writeDraftNow() {
        String name = model.currentTab();
        if (name == null) {
            return;
        }
        markCurrentDirty();
        OpenDocuments.Doc doc = openDocuments.opened(name);
        if (doc == null) {
            return;
        }
        if (!doc.dirty) {
            writeService.execute(() -> Drafts.delete(draftsDir(), name));
            return;
        }
        String text = editor.getBuffer().toString();
        int caret = editor.getCaretOffset();
        java.util.List<Integer> folds = editor.saveState().foldedLines();
        writeService.execute(() ->
                Drafts.write(draftsDir(), name, caret, folds, text));
    }

    /**
     * L'ÉCRITURE AMORTIE s'arme : la frappe ordinaire programme un
     * brouillon (une écriture par salve, jamais une par frappe).
     */
    private final Runnable draftWrite = this::writeDraftNow;

    /**
     * L'ENREGISTREMENT du document courant (le tiroir y mène —
     * phase 2) : l'écriture part au service (atomique, l'encodage
     * et les fins de ligne d'origine ré-appliqués, la garde de
     * date au disque) ; le point s'efface au retour, le brouillon
     * se nettoie (« nettoyés à l'enregistrement », dit le plan).
     */
    public void saveCurrentDocument() {
        String name = model.currentTab();
        if (name == null || openDocuments.opened(name) == null) {
            Toast.makeText(activity,
                    "document de démonstration — rien à enregistrer",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        markCurrentDirty();
        OpenDocuments.Doc doc = openDocuments.opened(name);
        String text = editor.getBuffer().toString();
        String encoding = doc.encoding;
        boolean bom = doc.bom;
        String lineEnding = doc.lineEnding;
        long known = repository.content(name).modifiedAt();
        android.net.Uri safUri = doc.safUri;
        writeService.execute(() -> {
            try {
                if (safUri != null) {
                    repository.writeSaf(activity, safUri, text,
                            new DocumentStore.Loaded(text, encoding, bom,
                                    lineEnding, -1));
                } else {
                    java.io.File file = repository.fileOf(name, languages);
                    DocumentStore.write(file, text,
                            new DocumentStore.Loaded(doc.loadedText, encoding,
                                    bom, lineEnding, known));
                    repository.saved(name, DocumentStore.read(file));
                }
                Drafts.delete(draftsDir(), name);
                activity.runOnUiThread(() -> {
                    openDocuments.saved(name, text, encoding, bom,
                            lineEnding);
                    Toast.makeText(activity,
                            "enregistré : " + languages.fileNameOf(name),
                            Toast.LENGTH_SHORT).show();
                    screenRefresh.run();
                });
            } catch (DocumentStore.ConflictException changed) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "le fichier a changé sur le disque depuis sa "
                                + "lecture — rechargez-le avant "
                                + "d'enregistrer",
                        Toast.LENGTH_LONG).show());
            } catch (java.io.IOException failed) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "l'enregistrement échoue : " + failed.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    /**
     * L'ARRÊT (l'écran se ferme pour de bon — la rotation n'en est
     * pas un) : tout document SALE s'enregistre (le courant du
     * tampon, les autres de l'état sauvegardé au modèle), les
     * brouillons se nettoient, le service d'écriture se vide avant
     * le départ (le plan : l'enregistrement automatique à l'arrêt
     * ne perd rien).
     */
    public void shutdown() {
        markCurrentDirty();
        // les documents SALES s'enregistrent (le courant du tampon,
        // les autres de l'état sauvegardé au modèle) — les noms
        // écrits se retiennent : leurs brouillons se nettoieront
        // APRÈS le vidage du service (l'écriture amortie en vol ne
        // doit pas les recréer)
        java.util.List<String> written = new java.util.ArrayList<>();
        for (String name : MainViewModel.TAB_LABELS) {
            OpenDocuments.Doc doc = openDocuments.opened(name);
            if (doc == null || !doc.dirty || doc.safUri != null) {
                continue;
            }
            String text = name.equals(model.currentTab())
                    ? editor.getBuffer().toString()
                    : model.savedStateOf(name) != null
                            ? model.savedStateOf(name).text() : null;
            if (text == null) {
                continue;
            }
            try {
                java.io.File file = repository.fileOf(name, languages);
                DocumentStore.write(file, text,
                        new DocumentStore.Loaded(doc.loadedText,
                                doc.encoding, doc.bom, doc.lineEnding,
                                repository.content(name).modifiedAt()));
                repository.saved(name, DocumentStore.read(file));
                openDocuments.saved(name, text, doc.encoding, doc.bom,
                        doc.lineEnding);
                written.add(name);
            } catch (java.io.IOException failed) {
                // l'arrêt ne lève pas : le brouillon demeure (la
                // prochaine ouverture le proposera)
            }
        }
        writeService.shutdown();
        try {
            writeService.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (String name : written) {
            Drafts.delete(draftsDir(), name);
        }
    }

    /**
     * Les écritures en attente s'achèvent (le départ d'un scénario
     * y attend — jamais l'utilisateur).
     */
    public void awaitPendingWrites() {
        java.util.concurrent.CompletableFuture<Void> done =
                new java.util.concurrent.CompletableFuture<>();
        writeService.execute(() -> done.complete(null));
        done.join();
    }

    /**
     * UN DOSSIER SAF s'ouvre (phase 2 — « Ouvrir un dossier ») : les
     * entrées se listent (les fichiers seulement), la lecture suit
     * au service d'écriture (le résolveur de contenu y vit — jamais
     * le fil d'interface), le document choisi prend la vue.
     *
     * @param uri        l'uri du dossier choisi (le cadre la donne)
     * @param onEntries   les entrées lues y reviennent (le fil
     *                    d'interface les reçoit)
     */
    public void openSafFolder(android.net.Uri uri,
            java.util.function.Consumer<java.util.List<ProjectRepository.FolderEntry>>
                    onEntries) {
        writeService.execute(() -> {
            java.util.List<ProjectRepository.FolderEntry> entries =
                    repository.listSafFolder(activity, uri);
            activity.runOnUiThread(() -> onEntries.accept(entries));
        });
    }

    /**
     * UN DOCUMENT EXTERNE prend la vue (un document du dossier SAF —
     * phase 2) : la lecture part au service, le document s'ouvre à
     * son retour (le langage de l'extension, l'encodage et les fins
     * de ligne détectés, le point suit l'édition).
     *
     * @param displayName le nom lisible du document
     * @param uri         l'uri du document (SAF)
     */
    public void openExternalDocument(String displayName,
            android.net.Uri uri) {
        writeService.execute(() -> {
            try {
                DocumentStore.Loaded loaded =
                        repository.readSaf(activity, uri);
                activity.runOnUiThread(() -> {
                    editor.setLanguage(
                            languages.languageOfFileName(displayName),
                            loaded.text());
                    editor.getUndoStack().clear();
                    model.leaveCurrentDocument(displayName);
                    openDocuments.open(displayName, loaded.text(),
                            loaded.encoding(), loaded.bom(),
                            loaded.lineEnding(), uri, false);
                    CrashJournal.setSection("SAF : " + displayName);
                    model.setLoggedFirstColoration(false);
                    screenRefresh.run();
                });
            } catch (java.io.IOException unreadable) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "le document ne s'ouvre pas : "
                                + unreadable.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    /**
     * L'ÉTAT DE LA BARRE (phase 2 : le plan y prévoit ligne:colonne,
     * langage, encodage, fins de ligne, état LSP) : le document
     * courant y dit tout.
     *
     * @return l'état de la barre, jamais null
     */
    public StatusBarInfo statusInfo() {
        String name = model.currentTab();
        OpenDocuments.Doc doc = name == null ? null : openDocuments.opened(name);
        return new StatusBarInfo(name,
                doc == null ? null : doc.encoding,
                doc == null ? null : doc.lineEnding,
                lspLabel,
                doc != null && doc.dirty);
    }

    /**
     * L'état de la barre : le langage, l'encodage, la fin de
     * ligne, l'étiquette du serveur (null : colonne omise) et la
     * sale-té du document (le point « modifié »).
     */
    public record StatusBarInfo(String language, String encoding,
            String lineEnding, String lspLabel, boolean dirty) {
    }

    // ── Le Duo ────────────────────────────────────────────────────

    /**
     * Le DUO s'attache ou se détache : deux éditeurs, UN serveur (le
     * registre partagé de l'espace de travail — la leçon de l'éditeur
     * de référence). Le premier éditeur monte le serveur, le second
     * s'y RACCROCHE : la poignée de main ne court qu'une fois, l'avis
     * du document A n'atteint que l'éditeur A (le dispatch par URI).
     * Le re-tap détache tout.
     */
    public void toggleDuo() {
        if (duo != null) {
            detachDuo();
            return;
        }
        attachDuo();
    }

    /**
     * Le branchement Duo : le registre naît (s'il ne vit pas), les
     * deux éditeurs s'y attachent — le document Java de l'onglet
     * courant au premier, un fragment XML au second. Un seul serveur
     * de démo les porte (le multi-documents).
     */
    private void attachDuo() {
        workspace = new LspWorkspace();
        // le second éditeur : un fragment XML de démonstration (le
        // document du registre — l'avis y reviendra par SON URI)
        String xml = "<?xml version=\"1.0\"?>\n<configuration>\n  <seuil valeur=\"12\"/>\n</configuration>\n";
        duoEditor = new EditorView(activity);
        duoEditor.setLanguage(languages.languageOf("XML"), xml);
        // la façade du second au registre (l'URI du document XML —
        // le document s'attache au LANGAGE du premier : UN seul
        // serveur les porte, la liaison partagée du multi-documents,
        // la poignée de main n'y court qu'une fois — deux langages
        // y feraient DEUX serveurs, le compte du harnais n'y
        // tiendrait que par la chance du calendrier)
        try {
            LspWorkspace.ServerDefinition demo = LspWorkspace.inProcess(
                    "serveur de démo", () -> new DemoLanguageServer(null));
            duo = LspEditor.attach(duoEditor);
            duo.attachToWorkspace(workspace, demo,
                    "file:///duo.xml", "java");
            // la façade du premier au registre AUSSI (le document de
            // l'onglet courant — le MÊME serveur les porte, le
            // raccrochage n'y remonte pas la liaison)
            lsp.attachToWorkspace(workspace, demo,
                    DOC_URI, "java");
        } catch (java.io.IOException noPipe) {
            Toast.makeText(activity, "la liaison ne monte pas : " + noPipe.getMessage(),
                    Toast.LENGTH_SHORT).show();
            workspace = null;
            return;
        }
        // le second éditeur se pose dans la colonne du contenu (la
        // feuille basse de l'appareil y vit réelle ; la colonne du
        // harnais porte le duo — 120 dp de hauteur)
        duoEditor.layout(0, 0, 240, dp(120));
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(120));
        contentColumn.addView(duoEditor, pairParams);
        duoButtonLabel("Duo ✔");
        CrashJournal.setSection("Duo (registre partagé)");
        Toast.makeText(activity, "deux éditeurs, un serveur",
                Toast.LENGTH_SHORT).show();
    }

    /**
     * Le détachement Duo : les deux façades quittent le registre (le
     * dernier parti ferme le serveur — la durée de vie du processus
     * y suit les documents), le second éditeur se retire.
     */
    private void detachDuo() {
        if (duo != null) {
            duo.disconnect();
            duo = null;
        }
        lsp.disconnect();
        if (duoEditor != null) {
            for (int at = contentColumn.getChildCount() - 1; at >= 0; at--) {
                if (contentColumn.getChildAt(at) == duoEditor) {
                    contentColumn.removeViewAt(at);
                }
            }
            duoEditor = null;
        }
        workspace = null;
        duoButtonLabel("Duo");
        CrashJournal.setSection("Duo (détaché)");
    }

    /** L'étiquette du bouton Duo (le harnais y clique). */
    private void duoButtonLabel(String label) {
        for (int at = 0; at < menuColumn.getChildCount(); at++) {
            android.view.View child = menuColumn.getChildAt(at);
            if (child instanceof android.view.ViewGroup group) {
                for (int inner = 0; inner < group.getChildCount(); inner++) {
                    android.view.View leaf = group.getChildAt(inner);
                    if (leaf instanceof Button && "Duo".contentEquals(
                            ((Button) leaf).getText())
                            || leaf instanceof Button && "Duo ✔".contentEquals(
                            ((Button) leaf).getText())) {
                        ((Button) leaf).setText(label);
                    }
                }
            }
        }
    }

    // ── L'IA de démonstration ─────────────────────────────────────

    /**
     * LA BASCULE de l'IA de démonstration (le tiroir y mène) :
     * allumée, le moteur faux se branche (les entrées naissent des
     * tâches qu'il déclare, le test écrit se rend à l'hôte — un toast
     * le dit, lui seul sait où créer le fichier —, la complétion en
     * ligne s'arme, le budget généreux de la démonstration lit les
     * extraits entiers) ; éteinte, tout se range (la preuve du
     * « désactivé par défaut »).
     *
     * @return l'état NOUVEAU de l'IA (allumée ?)
     */
    public boolean toggleDemoAi() {
        if (demoAssistant == null) {
            demoBackend = new FakeAiBackend();
            demoAssistant = new AiAssistant(editor, demoBackend,
                    new jo.pigma.ai.ContextBuilder(null, null));
            // le budget généreux de la démonstration : les extraits
            // de démo se lisent entiers (le moteur faux ne paie
            // rien — la vraie économie vit chez l'hôte)
            demoAssistant.setContextBudget(200_000);
            demoAssistant.setTestListener(test -> Toast.makeText(activity,
                    "Le test écrit (" + test.length()
                            + " caractères) se rend à l'hôte — "
                            + "lui seul crée le fichier",
                    Toast.LENGTH_LONG).show());
            demoAssistant.setInlineCompletionEnabled(true);
            demoAssistant.setDocument(
                    model.currentTab() + " (démo)",
                    languages.languageIdOf(model.currentTab()));
            Toast.makeText(activity,
                    "IA de démonstration — jamais un fournisseur : "
                            + "les réponses se devinent du code même",
                    Toast.LENGTH_LONG).show();
        } else {
            demoAssistant.detach();
            demoAssistant = null;
            demoBackend = null;
        }
        return demoAssistant != null;
    }

    /**
     * LES ÉTATS JOUÉS du moteur de démonstration (le tiroir y mène) :
     * normale, indisponible, délai, refus, muette, démesurée — les
     * phrases de panne de l'assistant s'y éprouvent au doigt (le
     * bouton n'agit que moteur allumé).
     *
     * @return le nom du mode joué, null si l'IA est éteinte
     */
    public String cycleDemoAiMode() {
        if (demoBackend == null) {
            return null;
        }
        FakeAiBackend.Mode[] played = FakeAiBackend.Mode.values();
        FakeAiBackend.Mode next = played[
                (demoBackend.mode().ordinal() + 1) % played.length];
        demoBackend.setMode(next);
        return next.name().toLowerCase(Locale.ROOT);
    }

    /** Les dip deviennent des pixels de l'écran. */
    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }
}
