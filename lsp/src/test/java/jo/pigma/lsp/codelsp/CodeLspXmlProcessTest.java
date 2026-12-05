package jo.pigma.lsp.codelsp;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import jo.pigma.lsp.LspCompletionItem;
import jo.pigma.lsp.LspDocumentSymbol;
import jo.pigma.lsp.LspHover;
import jo.pigma.lsp.LspLocation;
import jo.pigma.lsp.LspSession;
import jo.pigma.lsp.LspTextEdit;

import org.eclipse.lsp4j.InitializeResult;
import org.junit.Assume;
import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Le protocole complet contre le VRAI serveur XML du dépôt code-lsp
 * (lspxml — parseur maison, zéro dépendance), par processus, sur un
 * vrai projet Android écrit sur disque : manifeste, chaînes,
 * disposition et menu, la balise d'item NON fermée comme faute
 * structurelle délibérée. La négociation ouvre, la faute publie son
 * erreur puis se tait après l'édition, la complétion des chaînes du
 * projet répond après « @string/ », la définition mène au fichier qui
 * déclare, les usages partent de la déclaration, le plan du manifeste
 * et le formatage répondent, l'arrêt ferme le serveur.
 *
 * <p>La distribution autonome se résout par la variable d'environnement
 * {@code CODELSP_DISTS}, sinon par téléchargement de la release GitHub
 * publique du dépôt. Introuvable, le test s'ignore (le build reste
 * vert là où le réseau manque).</p>
 */
public class CodeLspXmlProcessTest extends CodeLspProcessHarness {

    /** Le manifeste du projet : application et écran déclarés. */
    private static final String MANIFEST_SOURCE = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">

                <application android:label="@string/app_name">
                    <activity android:name=".EcranCatalogue" />
                </application>
            </manifest>
            """;

    /** Les chaînes du projet : trois déclarations référencées ailleurs. */
    private static final String STRINGS_SOURCE = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">Catalogue</string>
                <string name="titre_catalogue">Mes oeuvres</string>
                <string name="recherche_indice">Chercher un titre</string>
            </resources>
            """;

    /** La disposition : deux vues qui référencent les chaînes. */
    private static final String LAYOUT_SOURCE = """
            <?xml version="1.0" encoding="utf-8"?>
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:orientation="vertical">

                <TextView
                    android:id="@+id/titre"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:text="@string/titre_catalogue" />

                <Button
                    android:id="@+id/action_recherche"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/app_name" />
            </LinearLayout>
            """;

    /** Le menu avec la faute : la balise item n'est PAS fermée. */
    private static final String MENU_BROKEN = """
            <?xml version="1.0" encoding="utf-8"?>
            <menu xmlns:android="http://schemas.android.com/apk/res/android">

                <item
                    android:id="@+id/menu_recherche"
                    android:showAsAction="never"
                    android:title="@string/recherche_indice"
                <item
                    android:id="@+id/menu_catalogue"
                    android:title="@string/titre_catalogue" />
            </menu>
            """;

    /** Le menu corrigé : la balise item est fermée. */
    private static final String MENU_FIXED = MENU_BROKEN.replace(
            "recherche_indice\"\n    <item",
            "recherche_indice\" />\n    <item");

    /**
     * Le protocole complet sur le processus réel du serveur XML.
     *
     * @throws Exception si le serveur ne répond pas dans le délai
     */
    @Test
    public void realXmlServerSpeaksTheProtocolOverTheProcess() throws Exception {
        Path dist = CodeLspServers.distribution(CodeLspServers.XML);
        Assume.assumeTrue("distribution lspxml introuvable (CODELSP_DISTS ou release)",
                dist != null);
        Path workspace = Files.createTempDirectory("pigma-codelsp-xml-");
        Path valuesDir = Files.createDirectories(
                workspace.resolve("res/values"));
        Path layoutDir = Files.createDirectories(
                workspace.resolve("res/layout"));
        Path menuDir = Files.createDirectories(
                workspace.resolve("res/menu"));
        Path manifest = workspace.resolve("AndroidManifest.xml");
        Path strings = valuesDir.resolve("strings.xml");
        Path layout = layoutDir.resolve("ecran_catalogue.xml");
        Path menu = menuDir.resolve("menu_catalogue.xml");
        Files.writeString(manifest, MANIFEST_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(strings, STRINGS_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(layout, LAYOUT_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(menu, MENU_BROKEN, StandardCharsets.UTF_8);
        Process process = launch(dist, CodeLspServers.XML, workspace,
                workspace.resolve("stderr-xml.log"));
        LspSession session = sessionOver(process);
        try {
            InitializeResult negotiated = session.initialize("pigma-harnais")
                    .get(60, TimeUnit.SECONDS);
            assertNotNull("l'initialisation négocie", negotiated);
            assertTrue("le survol est annoncé",
                    session.capabilities().hover());
            assertTrue("la complétion est annoncée",
                    session.capabilities().completion());

            String manifestUri = manifest.toUri().toString();
            String stringsUri = strings.toUri().toString();
            String layoutUri = layout.toUri().toString();
            String menuUri = menu.toUri().toString();
            session.didOpen(manifestUri, MANIFEST_SOURCE, "xml");
            session.didOpen(stringsUri, STRINGS_SOURCE, "xml");
            session.didOpen(layoutUri, LAYOUT_SOURCE, "xml");
            session.didOpen(menuUri, MENU_BROKEN, "xml");

            // la faute structurelle : au moins une erreur doit se publier
            awaitDiagnostics(menuUri,
                    list -> list.stream().anyMatch(d -> d.severity() == 1),
                    "la balise non fermée publie une erreur");

            // l'édition corrige : la republication doit se taire
            session.didChange(menuUri, MENU_FIXED);
            awaitDiagnostics(menuUri,
                    list -> list.stream().noneMatch(d -> d.severity() == 1),
                    "plus aucune erreur après la fermeture de la balise");

            // la complétion des chaînes du projet après « @string/ »
            List<LspCompletionItem> completions = session.completion(layoutUri,
                            positionOf(LAYOUT_SOURCE, "@string/",
                                    "@string/".length()))
                    .get(60, TimeUnit.SECONDS);
            boolean titreServed = false;
            for (LspCompletionItem candidate : completions) {
                titreServed |= candidate.label().contains("titre_catalogue")
                        || candidate.label().contains("app_name");
            }
            assertTrue("la complétion propose les chaînes du projet : "
                    + completions, titreServed);

            // la définition de la référence : le fichier qui déclare —
            // le repère se pose DANS le nom, pas sur l'arobase
            List<LspLocation> definitions = session.definition(layoutUri,
                            positionOf(LAYOUT_SOURCE, "@string/titre_catalogue",
                                    "@string/".length()))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("la définition rend au moins une cible", definitions.size() >= 1);
            assertTrue("la définition pointe strings.xml : " + definitions,
                    definitions.stream().anyMatch(
                            place -> place.uri().endsWith("strings.xml")));

            // les usages partent de la DÉCLARATION : les vues répondent
            List<LspLocation> usages = session.references(stringsUri,
                            positionOf(STRINGS_SOURCE, "\"titre_catalogue\"", 2),
                            false)
                    .get(60, TimeUnit.SECONDS);
            assertTrue("les usages rendent au moins la disposition : " + usages,
                    usages.size() >= 1);
            assertTrue("les usages touchent la disposition : " + usages,
                    usages.stream().anyMatch(
                            place -> place.uri().endsWith("ecran_catalogue.xml")));

            // le plan du manifeste : la racine y figure
            List<LspDocumentSymbol> plan = session.documentSymbol(manifestUri)
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le plan rend la racine : " + plan,
                    plan.stream().anyMatch(symbol -> "manifest".equals(symbol.name())));

            // le formatage : l'indentation exagérée est rétablie
            String deformed = LAYOUT_SOURCE.replace("    ", "        ");
            session.didChange(layoutUri, deformed);
            List<LspTextEdit> edits = session.formatting(layoutUri, 4, true)
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le formatage rend des éditions : " + edits.size(),
                    edits.size() >= 1);
        } finally {
            session.shutdown();
        }
        assertTrue("le serveur meurt à l'arrêt",
                process.waitFor(10, TimeUnit.SECONDS));
    }
}
