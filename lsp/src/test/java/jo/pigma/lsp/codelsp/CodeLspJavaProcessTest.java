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
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspSession;
import jo.pigma.lsp.LspTextEdit;

import org.eclipse.lsp4j.InitializeResult;
import org.junit.Assume;
import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Le protocole complet contre le VRAI serveur Java du dépôt code-lsp
 * (lspjava — ECJ embarqué), par processus, sur un vrai projet de trois
 * classes écrit sur disque : la négociation ouvre, les documents
 * partent, la faute de frappe publie son erreur puis se tait après
 * l'édition, le survol, la complétion des membres du projet, la
 * définition vers le fichier déclaré, les usages, le plan du document
 * et le formatage répondent, l'arrêt ferme le serveur. Le
 * raccordement qu'un éditeur embarqué doit tenir sur un serveur réel
 * — le même que la vue branche sur l'appareil.
 *
 * <p>La distribution autonome se résout par la variable d'environnement
 * {@code CODELSP_DISTS}, sinon par téléchargement de la release GitHub
 * publique du dépôt. Introuvable, le test s'ignore (le build reste
 * vert là où le réseau manque).</p>
 */
public class CodeLspJavaProcessTest extends CodeLspProcessHarness {

    /** Le livre du catalogue : un type du projet, javadoc comprise. */
    private static final String BOOK_SOURCE = """
            package com.exemple.biblio;

            /** Un livre du catalogue de la mediatheque. */
            public class Livre {

                private final String titre;
                private final int annee;

                public Livre(String titre, int annee) {
                    this.titre = titre;
                    this.annee = annee;
                }

                public String getTitre() {
                    return titre;
                }

                public int getAnnee() {
                    return annee;
                }
            }
            """;

    /** Le catalogue : le type qui garde les livres et les rend. */
    private static final String LIBRARY_SOURCE = """
            package com.exemple.biblio;

            import java.util.ArrayList;
            import java.util.List;

            /** Le catalogue qui garde les livres. */
            public class Bibliotheque {

                private final List<Livre> livres = new ArrayList<>();

                public void ajouter(Livre livre) {
                    livres.add(livre);
                }

                public int total() {
                    return livres.size();
                }
            }
            """;

    /** Le point d'entrée avec la faute de frappe : getTitr n'existe pas. */
    private static final String MAIN_WITH_TYPO = """
            package com.exemple.biblio;

            /** Le point d'entree de la demonstration. */
            public class Main {

                public static void main(String[] args) {
                    Bibliotheque catalogue = new Bibliotheque();
                    Livre premier = new Livre("Les Recits", 1944);
                    catalogue.ajouter(premier);
                    System.out.println(catalogue.total());
                    System.out.println(premier.getTitr());
                }
            }
            """;

    /** Le point d'entrée corrigé : getTitre existe. */
    private static final String MAIN_FIXED = MAIN_WITH_TYPO.replace("getTitr()", "getTitre()");

    /**
     * Le protocole complet sur le processus réel du serveur Java.
     *
     * @throws Exception si le serveur ne répond pas dans le délai
     */
    @Test
    public void realJavaServerSpeaksTheProtocolOverTheProcess() throws Exception {
        Path dist = CodeLspServers.distribution(CodeLspServers.JAVA);
        Assume.assumeTrue("distribution lspjava introuvable (CODELSP_DISTS ou release)",
                dist != null);
        Path workspace = Files.createTempDirectory("pigma-codelsp-java-");
        Path sourceDir = workspace.resolve("src/main/java/com/exemple/biblio");
        Files.createDirectories(sourceDir);
        Path book = sourceDir.resolve("Livre.java");
        Path library = sourceDir.resolve("Bibliotheque.java");
        Path main = sourceDir.resolve("Main.java");
        Files.writeString(book, BOOK_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(library, LIBRARY_SOURCE, StandardCharsets.UTF_8);
        Files.writeString(main, MAIN_WITH_TYPO, StandardCharsets.UTF_8);
        Path sourceRoot = workspace.resolve("src/main/java");
        Process process = launch(dist, CodeLspServers.JAVA, sourceRoot,
                workspace.resolve("stderr-java.log"));
        LspSession session = sessionOver(process);
        try {
            InitializeResult negotiated = session.initialize("pigma-harnais")
                    .get(60, TimeUnit.SECONDS);
            assertNotNull("l'initialisation négocie", negotiated);
            assertTrue("le survol est annoncé",
                    session.capabilities().hover());
            assertTrue("la complétion est annoncée",
                    session.capabilities().completion());

            session.didOpen(book.toUri().toString(), BOOK_SOURCE, "java");
            session.didOpen(library.toUri().toString(), LIBRARY_SOURCE, "java");
            String mainUri = main.toUri().toString();
            session.didOpen(mainUri, MAIN_WITH_TYPO, "java");

            // la faute de frappe : au moins une erreur doit se publier
            awaitDiagnostics(mainUri,
                    list -> list.stream().anyMatch(d -> d.severity() == 1),
                    "la faute de frappe (getTitr) publie une erreur");

            // l'édition corrige : la republication doit se taire
            session.didChange(mainUri, MAIN_FIXED);
            awaitDiagnostics(mainUri,
                    list -> list.stream().noneMatch(d -> d.severity() == 1),
                    "plus aucune erreur après la correction de la faute");

            // le survol du type du projet : sa javadoc parle du catalogue
            LspHover hover = session.hover(mainUri,
                            positionOf(MAIN_FIXED, "Livre premier", 2))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le survol du type décrit le projet : " + hover.value(),
                    hover.value().contains("catalogue") || hover.value().contains("Livre"));

            // la complétion des membres : getTitre et getAnnee existent
            List<LspCompletionItem> completions = session.completion(mainUri,
                            positionOf(MAIN_FIXED, "premier.", "premier.".length()))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("la complétion rend des membres : " + completions.size(),
                    completions.size() >= 2);
            boolean titreServed = false;
            for (LspCompletionItem candidate : completions) {
                titreServed |= candidate.label().startsWith("getTitre");
            }
            assertTrue("la complétion propose getTitre : " + completions,
                    titreServed);

            // la définition du type : le fichier qui le déclare
            List<LspLocation> definitions = session.definition(mainUri,
                            positionOf(MAIN_FIXED, "Livre premier", 2))
                    .get(60, TimeUnit.SECONDS);
            assertTrue("la définition rend au moins une cible", definitions.size() >= 1);
            assertTrue("la définition pointe Livre.java : " + definitions,
                    definitions.stream().anyMatch(
                            place -> place.uri().endsWith("Livre.java")));

            // les usages de la méthode : au moins l'appel de Main
            List<LspLocation> usages = session.references(mainUri,
                            positionOf(MAIN_FIXED, "catalogue.ajouter", "catalogue.".length()),
                            true)
                    .get(60, TimeUnit.SECONDS);
            assertTrue("les usages rendent au moins l'appel : " + usages,
                    usages.size() >= 1);

            // le renommage préparé : la plage du nom de la variable
            LspRange renamable = session.prepareRename(mainUri,
                            positionOf(MAIN_FIXED, "Livre premier", "Livre ".length()))
                    .get(60, TimeUnit.SECONDS);
            assertNotNull("le renommage préparé rend la plage du nom", renamable);

            // le renommage : les éditions renomment la variable choisie
            List<LspTextEdit> renames = session.rename(mainUri,
                            positionOf(MAIN_FIXED, "Livre premier", "Livre ".length()),
                            "oeuvreMajeure")
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le renommage rend des éditions : " + renames, renames.size() >= 1);
            boolean renamed = false;
            for (LspTextEdit edit : renames) {
                renamed |= edit.newText().contains("oeuvreMajeure");
            }
            assertTrue("une édition porte le nom choisi : " + renames, renamed);

            // le plan du document : la classe du catalogue y figure
            List<LspDocumentSymbol> plan = session.documentSymbol(
                            library.toUri().toString())
                    .get(60, TimeUnit.SECONDS);
            assertTrue("le plan rend la classe : " + plan,
                    plan.stream().anyMatch(symbol -> "Bibliotheque".equals(symbol.name())));

            // le formatage : l'indentation exagérée est rétablie
            String deformed = LIBRARY_SOURCE.replace("    ", "        ");
            session.didChange(library.toUri().toString(), deformed);
            List<LspTextEdit> edits = session.formatting(
                            library.toUri().toString(), 4, true)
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
