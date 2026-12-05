package jo.pigma.lsp.codelsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import jo.pigma.lsp.LspDiagnostic;
import jo.pigma.lsp.LspPosition;
import jo.pigma.lsp.LspSession;

import org.junit.Assert;

/**
 * Le socle commun des bancs de projet réel contre les serveurs de
 * code-lsp : le lancement du processus (jar autonome, transport stdio,
 * racine du projet), la course des diagnostics par URI (la dernière
 * publication d'un document remplace la précédente, l'attente s'y
 * arrête), et le repérage d'une position dans un texte (ligne et
 * colonne 0-based, le protocole ne connaît que ça).
 *
 * <p>Les rappels du client arrivent sur le fil de lecture du
 * protocole : la carte des dernières publications est la seule
 * structure partagée, et l'attente interroge la carte depuis le fil du
 * test — jamais d'assertion dans un rappel.</p>
 */
abstract class CodeLspProcessHarness {

    /** Le délai généreux d'un vrai serveur qui indexe un projet à froid. */
    private static final long REAL_SERVER_SECONDS = 90;

    /** L'intervalle d'interrogation de la carte des publications. */
    private static final long POLL_MILLIS = 200;

    /** Les derniers diagnostics publiés, par URI de document. */
    private final Map<String, List<LspDiagnostic>> latestByUri = new ConcurrentHashMap<>();

    /**
     * La liaison au processus du serveur, rappels branchés sur la carte.
     *
     * @param process le processus du serveur lancé sur stdio
     * @return la liaison prête pour l'initialisation
     */
    final LspSession sessionOver(Process process) {
        return LspSession.overProcess(process, new LspSession.Listener() {
            @Override
            public void onDiagnostics(String uri, List<LspDiagnostic> diagnostics) {
                latestByUri.put(uri, List.copyOf(diagnostics));
            }
        });
    }

    /**
     * Le lancement d'un serveur code-lsp : un jar autonome sur stdio,
     * la racine du projet analysé, le journal des erreurs du processus
     * dans le projet de test (aucune sortie perdue).
     *
     * @param dist la racine de la distribution du serveur
     * @param serverName le nom du serveur (lspjava, lspkotlin, lspxml)
     * @param racine la racine du projet réel à analyser
     * @param stderrLog le fichier journal du flux d'erreurs
     * @param extraOptions des options supplémentaires (ex. --jar)
     * @return le processus démarré
     * @throws IOException si le processus ne démarre pas
     */
    final Process launch(Path dist, String serverName, Path racine,
            Path stderrLog, String... extraOptions) throws IOException {
        Path jar = CodeLspServers.jar(dist, serverName);
        Assert.assertNotNull("jar du serveur introuvable dans " + dist, jar);
        String[] command = new String[6 + extraOptions.length];
        command[0] = "java";
        command[1] = "-jar";
        command[2] = jar.toString();
        command[3] = "--stdio";
        command[4] = "--racine";
        command[5] = racine.toString();
        System.arraycopy(extraOptions, 0, command, 6, extraOptions.length);
        return new ProcessBuilder(command)
                .directory(racine.toFile())
                .redirectError(stderrLog.toFile())
                .start();
    }

    /**
     * L'attente des diagnostics d'un document : la publication la plus
     * récente doit satisfaire la condition (le serveur republie TOUT le
     * document, jamais un delta de diagnostics).
     *
     * @param uri l'URI du document
     * @param condition la condition sur la liste publiée
     * @param message le message d'échec si le délai expire
     * @return la dernière liste publiée, qui satisfait la condition
     */
    final List<LspDiagnostic> awaitDiagnostics(String uri,
            Predicate<List<LspDiagnostic>> condition, String message) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(REAL_SERVER_SECONDS);
        List<LspDiagnostic> latest = latestByUri.get(uri);
        while (System.nanoTime() < deadline) {
            if (latest != null && condition.test(latest)) {
                return latest;
            }
            sleep();
            latest = latestByUri.get(uri);
        }
        Assert.fail(message + " — dernières publications : " + latestByUri);
        return latest;
    }

    /**
     * La position 0-based d'un point repéré dans un texte : la ligne et
     * la colonne de l'offset donné dans la première occurrence du motif.
     *
     * @param text le texte du document
     * @param needle le motif à repérer (une occurrence au moins)
     * @param offsetWithinNeedle l'offset dans le motif (0 = son début)
     * @return la position protocole correspondante
     */
    static final LspPosition positionOf(String text, String needle, int offsetWithinNeedle) {
        int index = text.indexOf(needle);
        Assert.assertTrue("motif introuvable dans le document : " + needle, index >= 0);
        int target = index + offsetWithinNeedle;
        int line = 0;
        int lineStart = 0;
        for (int at = 0; at < target; at++) {
            if (text.charAt(at) == '\n') {
                line++;
                lineStart = at + 1;
            }
        }
        return new LspPosition(line, target - lineStart);
    }

    static void sleep() {
        try {
            Thread.sleep(POLL_MILLIS);
        } catch (InterruptedException problem) {
            Thread.currentThread().interrupt();
        }
    }
}
