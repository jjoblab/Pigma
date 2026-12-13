# Pigma

Bibliothèque d'éditeur de code embarquable pour Android, en Java 17 —
version **1.10.0** (tag `v1.10.0`, `gradle.properties`).

La documentation de conception vit dans `docs/` : architecture cible,
étude du moteur de coloration, registre de portage, décisions et
démonstrations par étape de travail (`docs/chantiers/`). La feuille de
route (`ROADMAP.md`) tient l'état des 156 chantiers — le journal des
mises à jour y dit ce qui est fait et ce qui reste. L'intégration en
5 minutes se lit dans `INTEGRATION.md` (avec capture d'écran).

## Les langages

**24 langages** déclarés dans `Languages` : neuf lexeurs générés par
JFlex (Java, XML, JSON, Kotlin, Lua, Python, JavaScript, HTML, CSS —
descriptions versionnées, code généré committé) et quinze langages
par la famille générique (SQL, texte brut, TypeScript, C, C++, C#,
Go, Rust, Swift, PHP, Ruby, Shell, YAML, TOML, INI). `byFileName`
devine le langage d'un nom de fichier ; un fichier inconnu retombe sur
la famille neutre, jamais sur `null`.

## Les modules

Chaque module porte son `README.md` :

| Module | Rôle | README |
| --- | --- | --- |
| `:core` | le modèle de texte (tampon, transactions, annulation par batchs) | `core/README.md` |
| `:syntax` | le moteur de coloration (L1 jetons, L2 appariement, 24 langages) | `syntax/README.md` |
| `:analysis` | l'annotateur sémantique (L3 déclarations, diagnostics) | `analysis/README.md` |
| `:ai` | le contrat de l'hôte pour l'IA (Pigma n'en connaît aucune) | `ai/README.md` |
| `:editor` | la vue d'édition, les popups, la façade LspEditor, l'assistant | `editor/README.md` |
| `:lsp` | le client de serveur de langage (lsp4j, la seule dépendance extérieure) | `lsp/README.md` |
| `:sample` | l'application de démonstration (la preuve d'intégration) | `sample/README.md` |

L'hôte n'a que `:editor` à déclarer — il expose le reste en `api`
(l'intégration minimale se lit dans `editor/README.md`).

## Compiler

Prérequis : JDK 17 ou plus récent, SDK Android (fichier `local.properties`
à la racine avec `sdk.dir=...`, ou variable `ANDROID_HOME`), Python 3 pour
les contrôles de politique.

    ./gradlew :sample:assembleDebug

L'APK de démonstration est produit dans `sample/build/outputs/apk/debug/`.

## Lancer le sample

Installer l'APK sur un appareil ou un émulateur :

    adb install sample/build/outputs/apk/debug/sample-debug.apk

## L'application de démonstration (après la refonte)

La refonte du sample (`docs/refonte/plan.md`) a vidé l'écran au
profit d'un squelette : `MainActivity` ne tient que le CYCLE DE VIE
et le ROUTAGE (638 lignes, contre 1572 avant) — le reste vit dans
ses paquets, chacun à son office :

| Paquet | Rôle |
| --- | --- |
| `di/DemoGraph` | la construction manuelle des dépendances (aucun cadre d'injection) et LA PORTE DES SCÉNARIOS — l'écran s'y attache, les tests y passent (plus jamais un accesseur `harness*()`) |
| `ui/editor/EditorHost` | le câblage de l'éditeur : la façade LSP, le Duo, les documents réels (ouvrir, enregistrer, brouillons), la navigation d'ailleurs |
| `data/` | les fichiers réels : le dépôt atomique (`DocumentStore`), le projet d'exemple (`Samples`), l'espace privé et SAF (`ProjectRepository`), les brouillons (`Drafts`) |
| `domain/` | le langage d'un nom de document (`LanguageRegistry`), les documents ouverts (`OpenDocuments`) |
| `lsp/` | les serveurs de langage : le catalogue, le lanceur externe, le journal de trafic, la navigation de l'hôte, LA CONFIRMATION DES REMPLACEMENTS (l'annulation d'un bloc) |
| `ui/main`, `ui/drawer`, `ui/sheet`, `ui/widgets` | le modèle d'écran, le tiroir, la feuille des mesures, la barre d'état |
| `ui/servers`, `ui/problems`, `ui/settings`, `ui/folder` | les écrans : serveurs, problèmes, réglages, le choix de dossier |
| `ai/` | la porte de l'assistant (jamais un fournisseur sans accord) |

Le FILET DE CARACTÉRISATION demeure : les 39 essais d'intégration
Robolectric du sample (135 tests exécutés, éprouvant l'écran AU TRAIT
PRÈS) — chaque phase a poussé sur du vert ; les quatre échecs
restants sont les seuils de pixels du bac (documentés au chantier
161) et la barre de l'assistant au simulateur (reproduits avant toute
retouche — voir `docs/chantiers/161.md`). L'APK de production ne
dépend toujours que de `:editor` (plus AndroidX/Material) — la
preuve d'intégration minimale tient. L'APK pèse 9,4 Mo, dont 6,2 Mo
pour le serveur natif EmmyLua arm64 embarqué.

## Les thèmes : la palette de l'hôte

Six palettes vivent dans `EditorThemes` (`LIGHT`, `DARK`, `SOLAR`,
`FOREST`, `OCEAN`, `COFFEE`) — chacune porte ses portées de coloration
ET son fond. La vue s'y reconfigure À CHAUD : aucune retokenisation (les
jetons portent des portées, la couleur se résout au dessin), la
gouttière se teinte, les guides suivent, et les POPUPS se recalent
(leur fond prend la teinte du thème, leurs encres s'inversent au
fond sombre — un style clair posé sur un fond sombre ne devient
jamais illisible).

Un hôte apporte SA palette par `applyTheme` — un `SyntaxTheme`
(les portées nommées, hiérarchiques par points : `keyword.control`
hérite de `keyword`) et la couleur ARGB du fond :

```java
SyntaxTheme mienne = SyntaxTheme.of(Map.ofEntries(
        Map.entry("keyword", 0xFF0033B3),
        Map.entry("comment", 0xFF008000),
        Map.entry("string", 0xFFA31515),
        Map.entry("number", 0xFF098658),
        Map.entry("operator", 0xFF1B1B1F),
        Map.entry("punct", 0xFF1B1B1F)),
        0xFF1B1B1F);  // l'encre par défaut (les jetons sans avis)
editorView.applyTheme(mienne, 0xFFFDFDFD);  // le fond du thème
```

Les portées reconnues par les lexeurs du dépôt : `keyword`,
`keyword.control`, `comment`, `comment.doc`, `string`,
`string.escape`, `number`, `operator`, `punct`, `tag`, `entity`,
`key` — une portée absente retombe sur son parent, puis sur
l'encre par défaut (une palette partielle ne casse jamais le
rendu). La luminance du fond décide le reste : la gouttière, les
popups et les marqueurs s'y calent seuls.

## Tester et vérifier

    ./gradlew test      # tests unitaires de tous les modules
    ./gradlew check     # tests + style + politique de langue + références interdites

`check` exécute les tests, Checkstyle (configuration minimale), le contrôle
de politique de langue et de commentaires (`scripts/check-code-policy`), le
contrôle des références interdites (`scripts/check-forbidden-refs`) et le
contrôle d'à-jour des lexeurs générés (`scripts/check-lexers-fresh`).

Les comptes du dépôt (au 2026-12-13) : 204 tests JVM verts sur les
cinq modules purs, 223 sur `:editor`, 135 exécutés sur `:sample`
(131 verts — voir ci-dessus les quatre échecs du bac). La CI GitHub
est suspendue par choix du propriétaire (lancement manuel
`workflow_dispatch` seul — `.github/workflows/check.yml`).

## Harnais d'ouverture

Le harnais JVM (`scripts/open-harness/`) éprouve l'application de
démonstration sans appareil : il compile le dépôt contre des stubs
Android minimaux (horloge virtuelle pour les différés, canevas qui
enregistre les dessins au lieu de peindre) et déroule les scénarios —
**52 scénarios, 502 vérifications** au source (50 `isolated()`
plus les deux « Entrée + Suppr » de chaque langage) : ouverture,
remplissage du fond, langages, thème, frappe et clavier par
événements, sélection et poignées, appui long, recherche et
remplacement, fichier hors normes, plis, fusion sémantique, serveur
de langage, popups de seconde génération, pincement, minimap,
registre partagé, cycle de connexion, état sauvegardé, copie des
mesures — les trois passages du jour de la correction du clavier
(commit `9847cce`) y rendent **49-50/52 verts** (le meilleur état
documenté ; les échecs restants : l'ANR du tout remplacer, la
pastille ANNULER de la minimap, l'oscillation du second éditeur) :

    bash scripts/open-harness/run.sh

Prérequis : un JDK et les jars du client LSP dans un cache Gradle
(`GRADLE_USER_HOME`, `~/.gradle` ou `$TOOLS/gradle-home` — un
`./gradlew check` préalable les y dépose). Le code de sortie est non
nul si un scénario échoue ; la décision 007 consigne pourquoi le
harnais vit dans le dépôt.

## Lexeurs générés

Les descriptions de lexeurs vivent dans `syntax/src/main/lexers/`
(commentaires en français) ; le **code généré est versionné** dans
`syntax/src/main/java/jo/pigma/syntax/lexers/generated/` (décision 005 :
le build sur téléphone ne télécharge aucun outil). Retoucher une
description exige de régénérer :

    java -cp jflex.jar:java-cup-runtime-11b-20160615-3.jar jflex.Main \
        --nobak -d syntax/src/main/java/jo/pigma/syntax/lexers/generated \
        syntax/src/main/lexers/<langage>.flex

`check` compare ensuite code généré et descriptions **si JFlex est
trouvable** (variable `JFLEX_CP`, ou `TOOLS` pointant un répertoire avec
`jflex.jar` et son jar cup) ; sans lui, le contrôle s'ignore en le
disant — les machines d'outillage le gardent actif.

## Banc d'essai et reproducteurs

Les bancs (faisabilité de la génération de lexeurs, profil du dépôt de
référence) vivent dans `bench/`, hors du build courant : voir
`bench/README.md`. Les reproducteurs de défauts (le fuzz du noyau, le
désaccord incrémental du lexeur, le plantage CRLF) vivent dans
`fuzz/`, hors du build aussi — lancés à la main quand un défaut se
signal.

## Crochet pre-commit

Après le clonage, installer le crochet pour que chaque commit passe les
contrôles de politique (langue et commentaires, références
interdites, et le contrôle structurel de la refonte : aucune
méthode `harness*()` dans `src/main`, l'UI principale passe par le
graphe) :

    cp scripts/hooks/pre-commit .git/hooks/pre-commit
