package jo.pigma.sample.lsp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * LE LANCEUR DE SERVEURS (phase 3 de la refonte — le plan §3) : le
 * serveur EXTERNE configurable se lance par processus standard
 * (une commande et ses arguments, p. ex. via Termux — la décision
 * du plan §10), le protocole cadre sur l'entrée et la sortie. Le
 * journal des serveurs y écoute : la sortie du processus s'y
 * écrit (les erreurs lisibles, le trafic), un fil par serveur —
 * jamais le fil d'interface.
 */
public final class ServerLauncher {

    private ServerLauncher() {
    }

    /**
     * LE SERVEUR EXTERNE SE LANCE : la ligne de commande se coupe
     * en mots (la commande, puis ses arguments), le processus part
     * avec sa sortie d'erreur fondue dans la sortie (le journal y
     * lit tout).
     *
     * @param commandLine la ligne de commande (jamais null, non
     *                    vide)
     * @param journal     le journal des serveurs (la sortie s'y
     *                    écrit, ligne à ligne)
     * @return le processus lancé, jamais null
     * @throws IOException le lancement échoue (la commande
     *                     n'existe pas, l'appareil refuse)
     */
    public static Process launch(String commandLine, ServerJournal journal)
            throws IOException {
        String[] words = commandLine.trim().split("\\s+");
        Process process = new ProcessBuilder(words)
                .redirectErrorStream(true)
                .start();
        journal.add("lancement : " + commandLine);
        Thread reader = new Thread(() -> {
            try (BufferedReader lines = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            StandardCharsets.UTF_8))) {
                for (String line = lines.readLine(); line != null;
                        line = lines.readLine()) {
                    journal.add(line);
                }
            } catch (IOException closed) {
                // le processus meurt : la lecture s'arrête, le
                // journal a dit
            }
        }, "pigma-serveur-externe");
        reader.setDaemon(true);
        reader.start();
        return process;
    }
}
