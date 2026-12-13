# Pigma en 5 minutes

Un éditeur de code embarquable pour Android : coloration
incrémentale multi-langages, plis, recherche/remplacement, minimap,
complétion sans serveur, et un client LSP complet quand vous en
avez un. Ce guide part d'un projet vide et va jusqu'au serveur de
langage — chaque extrait se copie tel quel.

![L'écran de démonstration](docs/capture-guide.png)

*L'écran de démonstration (le module `:sample` du dépôt) : la vue
posée dans un écran Material, la gouttière, les onglets de langages,
la feuille de mesures.*

## 1. La dépendance (une seule)

**La voie publiée** (JitPack construit le dépôt sur demande — le tag
`v1.10.0` vit, aucune compilation locale) :

`settings.gradle.kts` :

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven(url = "https://jitpack.io")
    }
}
```

`build.gradle.kts` de l'application hôte :

```kotlin
dependencies {
    // TOUT y vit : le tampon, la coloration, l'annotateur et le
    // client LSP sont exposés en api par la bibliothèque
    implementation("com.github.jjoblab.Pigma:editor:1.10.0")
}
```

**La voie des sources** (un clone du dépôt à côté du vôtre) :

`settings.gradle.kts` :

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
include(":editor") // ou votre inclusion du projet
```

`build.gradle.kts` de l'application hôte :

```kotlin
dependencies {
    // TOUT y vit : le tampon, la coloration, l'annotateur et le
    // client LSP sont exposés en api par la bibliothèque
    implementation(project(":editor"))
}
```

La bibliothèque demande `minSdk 26` et `compileSdk 35`. Java 17.
Aucune autre dépendance à déclarer — Material n'est nécessaire qu'aux
écrans qui l'utilisent déjà.

## 2. La vue (deux lignes)

```java
import jo.pigma.editor.EditorView;

EditorView editor = new EditorView(this);   // l'activité
setContentView(editor);                     // ou addView dans votre layout
```

La vue démarre vide et prend tout seul le focus, le clavier et le
toucher. `editor.getBuffer()` expose le tampon (`TextBuffer`),
`editor.getUndoStack()` l'annulation (vos boutons « Annuler » y
branchent `undo()`/`redo()`, `canUndo()`/`canRedo()`).

## 3. Le langage et le contenu

```java
import jo.pigma.syntax.Languages;
import jo.pigma.editor.EditorThemes;

// UN SEUL TRAIT (le chantier 95) : le langage, le texte, les EXTRAITS
// du langage au registre, le document aux FICHIERS RÉCENTS (la carte
// des récents le rouvre au doigt — votre runnable dit comment)
editor.openDocument(Languages.JAVA, "package demo;\n\nclass Hello {\n}\n",
        "Hello.java", () -> editor.openDocument(Languages.JAVA, leTexte,
                "Hello.java", null));

// ou l'original, nu : le langage et le texte seuls
editor.setLanguage(Languages.JAVA, "package demo;\n\nclass Hello {\n}\n");
```

La coloration part immédiatement : les premières lignes se
colorent à la première trame, le reste part en fil de fond par
tranches annulables (un fichier de 52 000 lignes ouvre en ~12 ms,
le fond finit sans bloquer l'interface). Lire le texte :
`editor.getBuffer().toString()`.

### Les langages livrés (la longue traîne, chantier 128)

Les lexeurs dédiés servent Java, XML, JSON, Kotlin, Lua, Python,
JavaScript, HTML et CSS — le JavaScript arme AUSSI TypeScript
(`Languages.TYPESCRIPT`, extensions `ts`/`mts`/`cts` : les gabarits,
les regex et les types s'y lisent ; les mots contextuels `type`,
`is`, `module` y demeurent non teintés — `.type` reste une
propriété). La famille générique armée d'un profil sert la longue
traîne sans description dédiée : SQL, le texte neutre, C, C++, C#,
Go, Rust, Swift, PHP, Ruby, Shell, YAML, TOML, INI —
`Languages.byFileName("build.gradle.kts")` y trouve le sien.

VOTRE langage se profile en pure donnée (commentaires, chaînes,
mots-clés) :

```java
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.generic.GenericLexer;
import jo.pigma.syntax.generic.LexerProfile;

// la table des portées vit avec le lexeur qu'elle sert : la
// FAMILLE la publie (FAMILY_SCOPES — le filet de l'hôte n'y copie
// plus la sienne), le descripteur la clone à l'armement
LexerProfile MON_PROFIL = new LexerProfile(
        "Tsql",                      // nom affichable
        java.util.List.of("--"),     // commentaires de fin de ligne
        "/*", "*/",                  // commentaire de bloc (ou null, null)
        java.util.List.of("''"),     // paires de chaîne (2 caractères)
        (char) 0,                    // l'échappement (0 : aucun)
        java.util.Set.of("select"),  // les mots-clés
        false);                      // la casse des mots-clés
LanguageSyntax MON_LANGAGE = new LanguageSyntax(
        "Tsql", java.util.List.of("tsql"),
        () -> new GenericLexer(MON_PROFIL),
        GenericLexer.FAMILY_SCOPES,   // la table de la famille, partagée
        LanguageSyntax.initialStateOnly());
```

### Plusieurs documents, un éditeur (A3)

Un hôte à onglets partage UNE vue entre plusieurs documents :
l'état de l'onglet qu'on quitte se sauvegarde, celui de l'onglet
qu'on ouvre se rend — l'annulation, la position, les plis et la
sélection survivent au voyage (le changement de document y range
les popups, comme à toute ouverture) :

```java
// l'onglet A rend la main : son état se garde PAR ONGLET
EditorView.DocumentState stateA = editor.saveState();
// l'onglet B s'ouvre (son état se rend au retour)
editor.restoreState(stateB);

// l'identité du document côté hôte (un URI, une clé) vit avec
// l'état : editor.setHostDocument(uri) la pose, saveState() la
// transporte, restoreState(...) la rend (editor.hostDocument() la lit)
```

`setLanguage(...)` demeure le CHARGEMENT intégral d'un fichier (tout
se remet à zéro) ; `restoreState(...)` est le RETOUR à un document
déjà ouvert. Un curseur rendu DANS une région repliée l'ouvre (le
curseur ne vit jamais caché).

## 4. Le thème

```java
// six thèmes prêts, fond assorti
editor.applyTheme(EditorThemes.DARK, EditorThemes.DARK_BACKGROUND);
editor.applyTheme(EditorThemes.LIGHT, EditorThemes.LIGHT_BACKGROUND);
// SOLAR, FOREST, OCEAN, COFFEE aussi prêts
```

La bascule ne re-lexe RIEN : les jetons restent, seules les
encres changent (mesurée : aucune retokenisation).

## 4 bis. Les réglages de l'hôte (l'écran de préférences)

Votre écran de préférences parle à la vue au fil de l'eau — chaque
réglage vit sa propre méthode, la vue redessine seule :

```java
editor.setTextSizeSp(16.0f);          // la taille du corps du texte
editor.setSoftWrap(true);             // le retour à la ligne
editor.setMinimapEnabled(true);      // la carte du document au bord droit
editor.setTabSize(4);                // le taquet : guides et formatage serveur
editor.setLineNumbersEnabled(false);  // la numérotation (marqueurs et plis restent)
editor.setStickyLinesShown(false);    // les en-têtes épinglés au défilement
```

`setTabSize` borne son compte (2 à 8 — un réglage importé n'y casse
jamais le dessin) : les guides de structure s'y réalignent, le
formatage du serveur y règle ses tabulations. `setLineNumbersEnabled`
ne touche QUE la colonne des numéros — l'erreur, l'ampoule, le point
d'arrêt et les plis y restent (vingt dp rendus au texte).
`setStickyLinesShown` retire le bandeau épinglé (posé par défaut :
pendant le défilement, les blocs englobants de la première ligne
visible se posent au sommet — le tap d'un rang y ramène son
en-tête). La valeur courante se relit : `getTextSizeSp()`,
`isSoftWrap()`, `isMinimapEnabled()`, `tabSize()`,
`isLineNumbersEnabled()`, `isStickyLinesShown()`.

## 5. Le serveur de langage (facultatif, trois lignes)

La façade `LspEditor` câble TOUT à votre place — la synchronisation
du document, le survol, la complétion, la signature, les
diagnostics, le renommage, le formatage :

```java
import jo.pigma.editor.lsp.LspEditor;

LspEditor lsp = LspEditor.attach(editor);

// en processus (votre serveur Java — un serveur de démonstration
// vit au sample) :
lsp.connectInProcess(new MonServeur(), "file:///doc.java", "java");

// ou par processus externe (jar, binaire natif) :
// lsp.connectProcess(process, "file:///doc.lua", "lua");

// ou le serveur EMMYLUA RÉEL, d'UN SEUL TRAIT (l'espace de travail au
// cache, le document écrit, le processus parti, la liaison branchée) :
// lsp.connectEmmyLua(context, leTexteLua);
```

Chaque fonction se coupe individuellement (`setHoverEnabled(false)`,
`setCompletionEnabled(false)`, `setSignatureHelpEnabled(false)`,
`setDiagnosticsEnabled(false)`), l'état de la connexion parle à un
écouteur (`setConnectionListener`), et `lsp.disconnect()` coupe
proprement. Sans serveur, l'éditeur vit déjà : complétion par
mots-clés et symboles du document, diagnostics d'appariement des
signes, plis, guides de blocs.

### Plusieurs langages, un registre (l'IDE à une vue — chantier 144)

Un IDE réel sert plusieurs langages et change d'onglet sans arrêter
ses serveurs : le REGISTRE porte un serveur par langage, les
onglets s'y partagent les liaisons.

```java
import jo.pigma.lsp.LspWorkspace;

LspWorkspace espace = new LspWorkspace();
espace.setWorkspaceRoot("file:///mon-projet");  // la racine du PROJET
espace.setKeepAlive(true);                      // les serveurs survivent aux onglets
espace.register("java", LspWorkspace.inProcess("forge java", () -> monServeurJava()));
espace.register("kotlin", LspWorkspace.inProcess("forge kotlin", () -> monServeurKotlin()));

LspEditor lsp = LspEditor.attach(editor);
lsp.attachToWorkspace(espace, espace.registered("java"),
        "file:///src/A.java", "java");

// le passage d'onglet : la définition vient du CATALOGUE, le
// serveur du langage ne repaie jamais la poignée de main
lsp.switchDocument("file:///src/B.xml", "xml",
        LspWorkspace.inProcess("forge xml", () -> monServeurXml()));
lsp.switchDocument("file:///src/A.java", "java");   // le catalogue répond

// la fermeture du projet (l'arrêt explicite seul ferme — la
// politique keep-alive délègue tout ici) :
espace.shutdownAll();
```

Le câblage du client en processus partagé reçoit le serveur TEL
QUEL : `LanguageClientAware`, une méthode `connect(LanguageClient)`,
un setter `setClient(LanguageClient)` — et le CLIENT RICHE (un
setter qui attend une interface étendant `LanguageClient`, la
piste de forge) passe en PROXY DYNAMIQUE : le protocole voyage,
les notifications propres au serveur se taisent. Le registre
ferme un serveur isolé par `espace.shutdown("kotlin")`.

### La progression des serveurs en direct (l'indexation — chantier 146)

Un serveur de langage qui indexe le raconte désormais : la
notification `$/progress` du protocole remonte à VOTRE écouteur,
avec le NOM du serveur qui parle (la pastille « Indexation 42 % »
de l'atelier, la carte des travaux en cours). La capacité client
`window.workDoneProgress` ne se déclare qu'à la pose de
l'écouteur — rien ne change pour un hôte qui n'en veut pas.

```java
espace.addProgressListener((serveur, jeton, phase) -> {
    // phase.phase() : "begin" (phase.title() dit le travail),
    //                  "report" (phase.message(), phase.percentage()),
    //                  "end" (le travail se referme)
    barreDEtat.afficher(serveur, phase.percentage()); // « forge-lsp-java : 42 % »
});
```

L'écouteur se pose AVANT l'attache des serveurs (la capacité se
déclare à la poignée de main) ; posé après, les serveurs déjà
vivants ne l'ont pas déclarée — leurs travaux futurs partiront dès
qu'une nouvelle liaison la déclarera.

### Le colis manquant : la dépendance qui s'ajoute (chantier 146)

Un correctif du serveur peut dire « c'est la DÉPENDANCE qui
manque, pas l'import » (le genre `quickfix.dependency` —
l'import ne résout dans AUCUN candidat du classpath) : le serveur
ne SAIT PAS télécharger, c'est L'HÔTE qui tient le build. Pigma
route ce correctif vers VOTRE écouteur — l'atelier y écrit la
dépendance dans le build, la télécharge, réindexe, et le
diagnostic meurt de lui-même.

```java
lsp.setDependencyFixListener(action -> {
    String fqcn = String.valueOf(action.data().get("fqcn"));
    // « retrofit2.Response » → chercher l'artefact, l'ajouter au
    // build.gradle, relancer la résolution : le serveur se
    // re-nourrit du modèle rafraîchi
    atelier.ajouterDependanceDepuisFqcn(fqcn);
});
```

Sans écouteur, ces correctifs ne s'affichent même pas (honnête —
l'hôte qui ne les gère pas ne les voit pas) ; avec lui, ils
paraissent à l'ampoule ET à la carte de diagnostic, au glyphe du
COLIS (la flèche basse qui dit le téléchargement).

## 6. L'IA (facultatif, trois lignes — VOTRE moteur)

Pigma ne connaît AUCUNE intelligence artificielle : ni fournisseur,
ni modèle, ni clé, ni réseau. Il branche VOTRE moteur à l'éditeur —
vous implémentez `AiBackend` (le module `:ai`, pur), la façade fait
le reste :

```java
import jo.pigma.ai.AiBackend;
import jo.pigma.ai.ContextBuilder;
import jo.pigma.editor.ai.AiAssistant;

AiAssistant ai = new AiAssistant(editor, myBackend,
        new ContextBuilder(
                (name, lang) -> !name.contains("secret"), // la POLITIQUE
                null));                                    // ou VOTRE filtre
ai.setDocument("doc.java", "java");
ai.setTestListener(test -> { /* vous seul créez le fichier */ });
```

- **Ce que l'éditeur apporte** : les entrées à l'ampoule
  (« Expliquer », « Documenter », « Écrire le test ») et à l'étage
  des correctifs (« Expliquer l'erreur », « Corriger avec
  l'assistant ») — uniquement les tâches que votre moteur déclare ;
  la pastille « Modifier avec l'IA… » à la barre de sélection (la
  barre d'instruction y demande CE que vous voulez, la sélection
  voyage) ; le CONTEXTE PRÉPARÉ (préfixe/suffixe bornés au budget en
  caractères, sélection, bloc englobant de la profondeur
  d'accolades, diagnostics) ; le vol ANNULABLE au doigt ; les
  réponses VÉRIFIÉES — le texte qui se lit arrive balisé, la réponse
  qui ÉCRIT se PROPOSE à l'aperçu (Avant / Après, Accepter /
  Rejeter / Réessayer : l'acceptation seule pose, par UNE unité
  d'annulation, un texte qui a bougé ne se pose pas) ; une phrase
  par famille de panne ; le contrôle des ERREURS NÉES (l'analyse
  relancée signale une erreur neuve dans la zone posée).
- **La complétion en ligne** (le texte fantôme, désactivée par
  défaut) : `ai.setInlineCompletionEnabled(true)` — la frappe
  déclenche la question à la temporisation (300–500 ms,
  `ai.setGhostTimeoutMs`), la proposition se devine au caret
  (JAMAIS écrite au tampon avant l'acceptation), TAB pose tout,
  le balayage court à droite pose LE mot, le balayement ample pose
  tout, le balayage à gauche rejette ; la composition IME, la
  sélection, la carte de complétion, le pli et le document qui
  change masquent toujours la proposition.
- **Ce que vous gardez** : où partent les données, ce qui les paie,
  vos secrets (la politique exclut vos documents AVANT que le
  contexte ne se lise, le filtre masque ce qui resterait ;
  `DefaultContextFilter`, le filet par défaut, ne remplace jamais
  une politique sérieuse).
- **Les positions ABSOLUES voyagent (chantier 113)** :
  `AiRequest.caret()` et `AiRequest.selectionStart()` portent les
  positions DANS LE TAMPON (`-1` quand absentes ; la fin de la
  sélection se déduit : `selectionStart + selection.length()`).
  Un hôte qui n'en a pas que faire construit avec l'ANCIENNE
  signature (sans les deux entiers) : elle demeure. Un remplacement
  `AiResult.Replacement` cible des offsets absolus — le caret de la
  complétion en ligne est le point d'insertion : désormais la
  demande le dit, le préfixe TRONQUÉ au budget ne suffit plus à
  votre moteur pour les déduire.
- **Quand `capabilities()` se relit** : à CHAQUE moment qui
  compte — l'ouverture de l'ampoule (`quickActionsAt`), la barre
  d'instruction (`openEditBar`), l'envol même (`start` : une tâche
  non déclarée au départ ne part pas), et `refreshEditAction()`
  quand l'hôte la rappelle (au branchement, à chaque
  `setDocument`, et quand VOS réglages changent d'avis — c'est LE
  moment de la rappeler). Vous n'avez PAS à recréer l'assistant
  quand les capacités de votre moteur changent à la course :
  l'entrée suivante les relit — la pastille « Modifier avec
  l'IA… » se repose par `refreshEditAction()` SEULEMENT.
- Les chaînes se localisent (`setPopupStrings` — les vingt-huit
  chaînes de l'assistant y vivent avec toutes les autres).

## 7. Le pont Compose (une vue interop, trois règles)

`EditorView` est une `View` Android : dans une application Jetpack
Compose, elle s'embarque telle quelle par `AndroidView` — aucun
wrapping n'est nécessaire. Trois règles seulement, apprises d'un hôte
réel (l'appui complet vit dans le tutoriel de JoIDE, étape 44) :

1. **L'usine crée UNE fois** : la vue s'y construit et y reçoit ses
   écouteurs (le tampon, la sélection). La mise à jour
   (`update = { … }`) reste **idempotente** — le document ne se
   REcharge pas à la recomposition : l'URI posée dans
   `setHostDocument` est l'identité.
2. **Les rappels toujours frais** : les lambdas capturés dans
   l'usine dateraient (la valeur d'une composition passée) — ils se
   reposent dans `update`, à chaque recomposition.
3. **Chaque effet n'est appliqué que s'il CHANGE** : trois gardes
   (document par URI, thème/fond par identité, taille par valeur)
   évitent les retokenisations en boucle.

```kotlin
@Composable
fun PigmaEditor(
    state: EditorHostState,          // détient la vue, expose ses gestes
    document: Document?,            // uri + langage + contenu initial
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx -> EditorView(ctx).also(state::attach) },
        update = { v ->
            state.onText = onText                    // frais à chaque passe
            if (document != null && v.hostDocument() != document.uri) {
                v.setLanguage(document.language, document.content)
                v.setHostDocument(document.uri)      // l'identité du document
            }
            if (state.appliedTheme !== state.wantedTheme) {
                v.applyTheme(state.wantedTheme, state.background)
                state.appliedTheme = state.wantedTheme   // les encres seulement
            }
        },
        onRelease = { state.detach() },
    )
}
```

**Lecture.** `EditorHostState` est un simple holder (la vue y vit en
douce — `attach`/`detach`), le recomposeur ne la touche jamais
directement. Les gestes de l'hôte (recherche, annulation, goto)
appellent la vue par l'état, jamais par une valeur capturée. Le
même pont porte `setDocumentChangeListener` pour notifier Compose
d'un texte changé : la vue reste la source de vérité, l'état Compose
n'en est qu'un écho.

**Le chevauchement des écouteurs (la demande du filet).**
`setDocumentChangeListener(Runnable)` et `addTextListener(TextListener)`
côtoient le même texte : le PREMIER est le crochet à UN réceptacle
(l'appel séquentiel, le dernier posé y gagne — le pont Compose s'y
branche), le SECOND accumule SES écouteurs (`beforeTextChanged` pour
les filtres en vol, `onTextChanged` au fil du texte — l'annulation,
l'assiette du marqueur sale s'y lisent). Un hôte qui veut TOUT voit
toujours `buffer.getRevision()` croître : c'est la vérité du voyage,
les deux canaux n'en sont que des échos.

## Ce que vous avez déjà, sans rien brancher

- **Coloration L1/L2/L3** : lexeurs JFlex (Java, XML, JSON, Kotlin,
  Lua, Python, JavaScript, HTML, CSS — le JavaScript arme aussi
  TypeScript), la famille générique armée de ses profils (SQL, texte
  neutre, C, C++, C#, Go, Rust, Swift, PHP, Ruby, Shell, YAML, TOML,
  INI), pliage de blocs, annotateur sémantique Java.
- **L'édition** : annulation/rétablissement groupé, sélection au
  doigt avec poignées et loupe, double-tap au mot, traîné-déposé,
  copier/couper/coller par la barre de sélection.
- **La navigation** : gouttière (numéros, marqueurs de diagnostic,
  points d'arrêt), minimap avec pastilles annuler/rétablir
  (`setMinimapEnabled(true)` la pose — elle ne vit plus par défaut,
  l'hôte seul la demande), recherche/remplacement (feuille basse),
  aller-à la ligne, en-têtes épinglés au défilement (le « sticky
  line » — `setStickyLinesShown(false)` les retire).
- **Le clavier** : connexion IME complète (composition, accents,
  claviers par événements), complétion qui survit à la frappe,
  signature des appels, documentation au survol.
- **Les thèmes hôtes** : `setPopupStyle(PopupStyle.builder()...)`
  règle l'apparence des popups ; la gouttière, les guides et la
  minimap suivent le thème posé. NOTE : un style posé n'est pas un
  style figé — `applyTheme(...)` RE-TEINTE les pastilles posées par
  votre style (la lisibilité l'exige sur le nouveau fond : le
  bandeau épinglé et le filet suivent pareil), le reste de votre
  style demeure.

## L'écran de démonstration

Le module `:sample` du dépôt montre tout, câblé dans un écran
Material réel : onglets de douze langages (Java, XML, HTML, CSS,
JSON, Kotlin, Lua, Python, JavaScript, TypeScript, SQL, tests),
tiroir de thèmes, feuille
basse de mesures, serveur LSP de démonstration en processus,
serveur Lua natif par processus. `./gradlew :sample:assembleDebug`
produit l'APK à installer.

## En cas de doute

- `docs/ARCHITECTURE.md` — les six modules et leurs invariants.
- `docs/chantiers/` — le journal des fonctionnalités, chantier par
  chantier (126 chantiers documentés).
- `ROADMAP.md` — ce qui est fait, ce qui vient.
