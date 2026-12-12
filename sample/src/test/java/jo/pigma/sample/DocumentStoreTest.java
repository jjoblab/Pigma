package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import jo.pigma.sample.data.DocumentStore;
import jo.pigma.sample.data.DocumentStore.Loaded;

/**
 * LES TESTS DU DÉPÔT DES DOCUMENTS (phase 2 de la refonte — le
 * livrable du plan : « tests d'écriture atomique ») : l'écriture
 * survit à sa lecture (aucun temporaire ne traîne), les FINS DE
 * LIGNE d'origine se conservent (le retour-chariot ne se perd
 * pas), l'ENCODAGE et sa marque d'ordre se conservent (UTF-8, UTF-16),
 * et la GARDE DE DATE refuse d'écraser un fichier qui a changé sur
 * le disque depuis sa lecture.
 */
public final class DocumentStoreTest {

    /** Le répertoire de travail des tests (jeté après). */
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    /**
     * L'ÉCRITURE ATOMIQUE : le contenu survit à l'aller-retour, le
     * temporaire ne traîne pas (le renommage l'a consommé).
     */
    @Test
    public void atomicWriteSurvivesRoundTrip() throws IOException {
        File file = folder.newFile("Demo.java");
        String content = "class Demo {\n    int total = 1;\n}\n";
        DocumentStore.write(file, content, null);
        Loaded loaded = DocumentStore.read(file);
        assertEquals("le contenu survit", content, loaded.text());
        List<String> left = filesNamedLike(file, ".tmp");
        assertTrue("aucun temporaire ne traîne : " + left, left.isEmpty());
    }

    /**
     * LES FINS DE LIGNE d'origine se conservent : un fichier écrit
     * avec des retours-chariot se relit avec ses retours-chariot,
     * l'éditeur vit pourtant en fins simples.
     */
    @Test
    public void windowsLineEndingsSurviveTheEditor() throws IOException {
        File file = folder.newFile("Windows.java");
        String crlf = "class Demo {\r\n    int total = 1;\r\n}\r\n";
        Files.write(file.toPath(), crlf.getBytes(StandardCharsets.UTF_8));
        Loaded loaded = DocumentStore.read(file);
        assertEquals("la lecture rend des fins simples à l'éditeur",
                "class Demo {\n    int total = 1;\n}\n", loaded.text());
        assertEquals("le style d'origine se détecte", "\r\n",
                loaded.lineEnding());
        DocumentStore.write(file,
                "class Demo {\n    int change = 2;\n}\n", loaded);
        byte[] raw = Files.readAllBytes(file.toPath());
        String back = new String(raw, StandardCharsets.UTF_8);
        assertEquals("le retour-chariot se ré-applique à l'écriture",
                "class Demo {\r\n    int change = 2;\r\n}\r\n", back);
    }

    /**
     * LA MARQUE D'ORDRE UTF-8 se conserve : un fichier marqué se
     * relit sans sa marque dans l'éditeur, la marque se ré-écrit.
     */
    @Test
    public void utf8ByteOrderMarkSurvivesTheEditor() throws IOException {
        File file = folder.newFile("Marque.java");
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = "class Demo {\n}\n".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, withBom, 0, bom.length);
        System.arraycopy(body, 0, withBom, bom.length, body.length);
        Files.write(file.toPath(), withBom);
        Loaded loaded = DocumentStore.read(file);
        assertEquals("la marque ne parasite pas le texte",
                "class Demo {\n}\n", loaded.text());
        assertTrue("la marque se détecte", loaded.bom());
        DocumentStore.write(file, "class Change {\n}\n", loaded);
        byte[] again = Files.readAllBytes(file.toPath());
        assertEquals("la marque se ré-écrit la première", (byte) 0xEF,
                again[0]);
    }

    /**
     * L'ENCODAGE UTF-16LE (marque d'ordre) se conserve pareillement.
     */
    @Test
    public void utf16EncodingSurvivesTheEditor() throws IOException {
        File file = folder.newFile("Unicode.java");
        String text = "class Démo {\n    int été = 1;\n}\n";
        byte[] withBom = new byte[2 + text.length() * 2];
        withBom[0] = (byte) 0xFF;
        withBom[1] = (byte) 0xFE;
        byte[] body = text.getBytes(StandardCharsets.UTF_16LE);
        System.arraycopy(body, 0, withBom, 2, body.length);
        Files.write(file.toPath(), withBom);
        Loaded loaded = DocumentStore.read(file);
        assertEquals("le texte Unicode survit", text, loaded.text());
        assertEquals("l'encodage se détecte", "UTF-16LE", loaded.encoding());
        DocumentStore.write(file, "class Été {\n}\n", loaded);
        Loaded back = DocumentStore.read(file);
        assertEquals("l'encodage se conserve à l'écriture", "UTF-16LE",
                back.encoding());
        assertEquals("le texte Unicode revient", "class Été {\n}\n",
                back.text());
    }

    /**
     * LA GARDE DE DATE : un fichier changé sur le disque DEPUIS sa
     * lecture refuse l'écrasement (un autre outil y a écrit —
     * l'édition ne s'efface pas en silence).
     */
    @Test
    public void externallyChangedFileRefusesTheOverwrite()
            throws IOException {
        File file = folder.newFile("Conflit.java");
        DocumentStore.write(file, "class Avant {\n}\n", null);
        Loaded loaded = DocumentStore.read(file);
        // UN AUTRE OUTIL écrit entre-temps (la date de modification
        // avance — franchement : la milliseconde de l'horloge ne
        // suffit pas toujours à distinguer deux écritures)
        Files.write(file.toPath(),
                "class AutreOutil {\n}\n".getBytes(StandardCharsets.UTF_8));
        assertTrue("la date du disque avance",
                file.setLastModified(loaded.modifiedAt() + 10_000L));
        assertNotEquals("le disque a changé", loaded.modifiedAt(),
                file.lastModified());
        assertThrows("l'écrasement se refuse",
                DocumentStore.ConflictException.class,
                () -> DocumentStore.write(file, "class Après {\n}\n",
                        loaded));
        assertEquals("le fichier de l'autre outil demeure",
                "class AutreOutil {\n}\n",
                new String(Files.readAllBytes(file.toPath()),
                        StandardCharsets.UTF_8));
    }

    /**
     * La garde satisfaite (le disque inchangé) laisse l'écriture
     * passer — le flux normal.
     */
    @Test
    public void unchangedFileAcceptsTheOverwrite() throws IOException {
        File file = folder.newFile("Normal.java");
        DocumentStore.write(file, "class Avant {\n}\n", null);
        Loaded loaded = DocumentStore.read(file);
        DocumentStore.write(file, "class Après {\n}\n", loaded);
        assertEquals("l'écriture passe",
                "class Après {\n}\n",
                new String(Files.readAllBytes(file.toPath()),
                        StandardCharsets.UTF_8));
        assertFalse("le temporaire ne traîne pas",
                filesNamedLike(file, ".tmp").size() > 0);
    }

    private List<String> filesNamedLike(File file, String suffix) {
        File parent = file.getParentFile();
        String[] names = parent.list((dir, name) ->
                name.startsWith(file.getName()) && name.endsWith(suffix));
        return List.of(names == null ? new String[0] : names);
    }
}
