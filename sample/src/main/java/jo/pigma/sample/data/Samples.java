package jo.pigma.sample.data;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.main.MainViewModel;

/**
 * LES PROJETS D'EXEMPLE (phase 2 de la refonte — la décision du
 * plan §4 : « au premier lancement, copie d'un projet d'exemple
 * (Java, Kotlin, Lua, XML, JSON, SQL) dans l'espace privé ») : les
 * douze documents de démonstration deviennent DE VRAIS FICHIERS —
 * un document d'onglet, un fichier, écrits à l'octet près du
 * texte qu'ils montraient avant (les essais de caractérisation
 * n'y voient rien).
 *
 * <p>La copie ne court qu'AU PREMIER lancement (le répertoire
 * absent) ; les lancements suivants lisent les fichiers tels
 * qu'enregistrés — le projet de l'utilisateur demeure le sien.</p>
 */
public final class Samples {

    private Samples() {
    }

    /**
     * Le projet d'exemple se COPIE s'il est absent : un fichier par
     * document d'onglet (le texte de la démonstration — l'octet
     * près), le répertoire au complet sinon ne se touche pas.
     *
     * @param projectDir le répertoire du projet d'exemple
     * @param languages  le registre (le nom d'un document dit son
     *                   fichier et son texte)
     */
    public static void ensureDemoProject(File projectDir,
            LanguageRegistry languages) {
        if (projectDir.isDirectory()) {
            return;
        }
        try {
            Files.createDirectories(projectDir.toPath());
        } catch (IOException noDir) {
            throw new java.io.UncheckedIOException(
                    "le projet d'exemple ne se crée pas", noDir);
        }
        List<String> names = List.of(MainViewModel.TAB_LABELS);
        for (String name : names) {
            File file = new File(projectDir, languages.fileNameOf(name));
            try {
                DocumentStore.write(file, languages.textOf(name), null);
            } catch (IOException unwritable) {
                throw new java.io.UncheckedIOException(
                        "le projet d'exemple ne s'écrit pas : " + file,
                        unwritable);
            }
        }
    }
}
