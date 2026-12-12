package jo.pigma.sample.data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * LES BROUILLONS (phase 2 de la refonte — la robustesse du plan
 * §5 : « état des documents non enregistrés restauré après un
 * processus tué ») : le texte courant d'un document et sa
 * position (curseur, plis) se posent dans le cache de
 * l'application — jamais l'espace des fichiers — pendant
 * l'édition (l'écriture y est amortie : la salve d'éditions n'y
 * paie qu'une écriture). Un brouillon NEUF (plus récent que le
 * fichier) l'emporte sur le fichier au premier passage du
 * processus suivant ; l'enregistrement l'EFFACE (« nettoyés à
 * l'enregistrement », dit le plan).
 *
 * <p>Le format : une en-tête d'une ligne (le curseur, les plis,
 * la date d'écriture), la ligne « · », le texte jusqu'à la fin —
 * aucun outil externe ne le lit, la robustesse du cache suffit.</p>
 */
public final class Drafts {

    /** Un brouillon lu : le texte, le curseur, les plis, l'heure d'écriture. */
    public record Draft(int caret, List<Integer> folds, String text,
            long writtenAt) {
    }

    private Drafts() {
    }

    /**
     * Le brouillon d'un document se POSE (le cache de
     * l'application le porte — jamais l'espace des fichiers).
     *
     * @param draftsDir le répertoire des brouillons
     * @param name      le nom du document
     * @param caret     la position du curseur (offset de caractère)
     * @param folds     les lignes pliées, jamais null
     * @param text      le texte courant, jamais null
     */
    public static void write(File draftsDir, String name, int caret,
            List<Integer> folds, String text) {
        try {
            Files.createDirectories(draftsDir.toPath());
            StringBuilder foldsList = new StringBuilder();
            for (int fold : folds) {
                if (foldsList.length() > 0) {
                    foldsList.append(',');
                }
                foldsList.append(fold);
            }
            String header = "PIGMA-BROUILLON caret " + caret
                    + " plis " + foldsList
                    + " ecrit " + System.currentTimeMillis();
            Files.write(fileOf(draftsDir, name).toPath(),
                    (header + "\n·\n" + text)
                            .getBytes(StandardCharsets.UTF_8));
        } catch (IOException unwritten) {
            // un brouillon qui ne s'écrit pas ne doit jamais casser
            // l'édition — le fichier demeure la référence
        }
    }

    /**
     * Le brouillon d'un document se LIT (null : aucun brouillon —
     * le fichier seul demeure).
     *
     * @param draftsDir le répertoire des brouillons
     * @param name      le nom du document
     * @return le brouillon, null s'il n'existe pas
     */
    public static Draft read(File draftsDir, String name) {
        File file = fileOf(draftsDir, name);
        if (!file.isFile()) {
            return null;
        }
        try {
            String raw = new String(Files.readAllBytes(file.toPath()),
                    StandardCharsets.UTF_8);
            int separator = raw.indexOf("\n·\n");
            if (separator < 0) {
                return null;
            }
            String header = raw.substring(0, separator);
            String text = raw.substring(separator + 3);
            int caret = 0;
            List<Integer> folds = new ArrayList<>();
            long writtenAt = file.lastModified();
            String[] words = header.split(" ");
            for (int at = 0; at < words.length - 1; at++) {
                if ("caret".equals(words[at])) {
                    caret = Integer.parseInt(words[at + 1]);
                } else if ("plis".equals(words[at]) && !words[at + 1].isEmpty()) {
                    for (String fold : words[at + 1].split(",")) {
                        folds.add(Integer.parseInt(fold));
                    }
                }
            }
            return new Draft(caret, folds, text, writtenAt);
        } catch (IOException | NumberFormatException unreadable) {
            return null;
        }
    }

    /**
     * Le brouillon s'EFFACE (l'enregistrement nettoie — le fichier
     * redevient la seule référence).
     *
     * @param draftsDir le répertoire des brouillons
     * @param name      le nom du document
     */
    public static void delete(File draftsDir, String name) {
        File file = fileOf(draftsDir, name);
        if (file.isFile() && !file.delete()) {
            file.deleteOnExit();
        }
    }

    /**
     * Le fichier d'un brouillon : le nom lisible du document ne
     * porte que des lettres sûres (le point devient un trait bas).
     */
    private static File fileOf(File draftsDir, String name) {
        return new File(draftsDir,
                name.replace('/', '_') + ".draft");
    }
}
