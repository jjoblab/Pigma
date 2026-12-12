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
 * Le protocole complet contre le VRAI serveur Kotlin du dépôt
 * code-lsp (lspkotlin — grammaire du compilateur vendorée), par
 * processus, sur un vrai projet de deux fichiers écrit sur disque,
 * nourri par le jar de la bibliothèque standard (l'option --jar du
 * serveur, la même que la vue branche sur l'appareil) : la négociation
 * ouvre, l'appel inconnu publie son erreur puis se tait après l'édition,
 * le survol, la complétion des membres du projet, la définition et le
 * plan du document répondent, l'arrêt ferme le serveur.
 *
 * <p>La distribution autonome se résout par la variable d'environnement
 * {@code CODELSP_DISTS}, sinon par téléchargement de la release GitHub
 * publique du dépôt. Introuvable, le test s'ignore (le build reste
 * vert là où le réseau manque).</p>
 */
public class CodeLspKotlinProcessTest extends CodeLspProcessHarness {

    /** Le catalogue : une donnée de classe et son conteneur. */
    private static final String CATALOG_SOURCE = """
            package com.exemple.catalogue

            data class Oeuvre(val titre: String, val annee: Int)

            class Catalogue {
                private val oeuvres = mutableListOf<Oeuvre>()

                fun ajouter(oeuvre: Oeuvre) {
                    oeuvres.add(oeuvre)
                }

                fun total(): Int = oeuvres.size
            }
            """;

    /** Le point d'entrée avec l'appel inconnu : totaux n'existe pas. */
    private static final String MAIN_WITH_TYPO = """
            package com.exemple.catalogue

            fun main() {
                val catalogue = Catalogue()
                val premier = Oeuvre("Les Recits", 1944)
                catalogue.ajouter(premier)
                println(catalogue.total())
                println(catalogue.totaux())
            }
            """;

    /** Le point d'entrée corrigé : total existe. */
    private static final String MAIN_FIXED = MAIN_WITH_TYPO.replace("totaux()", "total()");

    /**
     * Le protocole complet sur le processus réel du serveur Kotlin.
     *
     * @throws Exception si le serveur ne répond pas dans le délai
     */
    @Test
    public void realKotlinServerSpeaksTheProtocolOverTheProcess() throws Exception {
        Path dist = CodeLspServers.distribution(CodeLspServers.KOTLIN);
        Assume.assumeTrue("distribution lspkotlin introuvable (CODELSP_DISTS ou release)",
                dist != null);
        Path stdlibJar = CodeLspServers.kotlinStdlibJar(dist);
        Assume.assumeTrue("jar de la bibliothèque standard introuvable dans " + dist,
                stdlibJar != null);
        Path workspace = Files.createTempDirectory("pigma-codelsp-kotlin-");
        Path sourceDir = workspace.resolve("src/main/kotlin/com/exemple/catalogue");
        Files.createDirectories(sourceDir);
        Path catalogue = sourceDir.resolve("Catalogue.kt");
        Path main = sourceDir.resolve("Main.kt");
        Files.writeString(catalogue, CATALOG_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(main, MAIN_WITH_TYPO, StandardCharsets.UTF_8);
        Path sourceRoot = workspace.resolve("src/main/kotlin");
        Process process = launch(dist, CodeLspServers.KOTLIN, sourceRoot,
                workspace.resolve("stderr-kotlin.log"),
                "--jar", stdlibJar.toString());
        LspSession session = sessionOver(process);
        try {
            InitializeResult negotiated = session.initialize("pigma-harnais")
                    .get(60, TimeUnit.SECONDS);
            assertNotNull("l'initialisation négocie", negotiated);
            assertTrue("le survol est annoncé",
                    session.capabilities().hover());
            assertTrue("la complétion est annoncée",
                    session.capabilities().completion());

            String catalogUri = catalogue.toUri().toString();
            String mainUri = main.toUri().toString();
            session.didOpen(catalogUri, CATALOG_SOURCE, "kotlin");
            session.didOpen(mainUri, MAIN_WITH_TYPO, "kotlin");

            // la passe d'index du moteur est ASYNCHRONE : on sonde la
            // complétion membre sur un récepteur typé par la bibliothèque
            // standard (les membres de List) jusqu'à ce qu'elle réponde —
            // l'index couvre alors le classpath nourri (le guichet du
            // moteur : tant qu'il n'est pas couvert, la publication reste
            // muette sur les références)
            boolean indexCovered = false;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
            while (!indexCovered && System.nanoTime() < deadline) {
                try {
                    List<LspCompletionItem> probe = session.completion(catalogUri,
                                    positionOf(CATALOG_SOURCE, "oeuvres.",
                                            "oeuvres.".length()))
                            .get(5, TimeUnit.SECONDS);
                    indexCovered = !probe.isEmpty();
                } catch (java.util.concurrent.TimeoutException indexNotReady) {
                    // l'index couvre encore le classpath : on ressonde
                }
                if (!indexCovered) {
                    sleep();
                }
            }
            assertTrue("l'index du moteur couvre le classpath nourri "
                    + "(complétion membre non vide)", indexCovered);

            // le toucher du document (une ligne vide ajoutée à la fin,
            // AUCUNE position ne bouge) rouvre la publication : l'appel
            // inconnu y publie son erreur
            session.didChange(mainUri, MAIN_WITH_TYPO + "\n");
            awaitDiagnostics(mainUri,
                    list -> list.stream().anyMatch(d -> d.severity() == 1),
                    "l'appel inconnu (totaux) publie une erreur");

            // l'édition corrige : la republication doit se taire
            session.didChange(mainUri, MAIN_FIXED);
            awaitDiagnostics(mainUri,
                    list -> list.stream().noneMatch(d -> d.severity() == 1),
                    "plus aucune erreur après la correction de l'appel");

            // le survol de la donnée de classe : sa signature parle d'elle
            LspHover hover = session.hover(mainUri,
                            positionOf(MAIN_FIXED, "Oeuvre(", 2))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le survol décrit la classe : " + hover.value(),
                    hover.value().contains("Oeuvre"));

            // la complétion des membres : ajouter et total existent
            List<LspCompletionItem> completions = session.completion(mainUri,
                            positionOf(MAIN_FIXED, "catalogue.", "catalogue.".length()))
                    .get(60, TimeUnit.SECONDS);
            boolean ajouterServed = false;
            for (LspCompletionItem candidate : completions) {
                ajouterServed |= candidate.label().startsWith("ajouter");
            }
            assertTrue("la complétion propose ajouter : " + completions,
                    ajouterServed);

            // la définition de la donnée de classe : son fichier
            List<LspLocation> definitions = session.definition(mainUri,
                            positionOf(MAIN_FIXED, "Oeuvre(", 2))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("la définition rend au moins une cible", definitions.size() >= 1);
            assertTrue("la définition pointe Catalogue.kt : " + definitions,
                    definitions.stream().anyMatch(
                            place -> place.uri().endsWith("Catalogue.kt")));

            // le plan du document : le conteneur et sa donnée y figurent
            List<LspDocumentSymbol> plan = session.documentSymbol(catalogUri)
                    .get(60, TimeUnit.SECONDS);
            boolean containerServed = false;
            for (LspDocumentSymbol symbol : plan) {
                containerServed |= "Catalogue".equals(symbol.name())
                        || "Oeuvre".equals(symbol.name());
            }
            assertTrue("le plan rend le conteneur ou la donnée : " + plan,
                    containerServed);
        } finally {
            session.shutdown();
        }
        assertTrue("le serveur meurt à l'arrêt",
                process.waitFor(10, TimeUnit.SECONDS));
    }
}
