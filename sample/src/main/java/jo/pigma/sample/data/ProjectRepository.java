package jo.pigma.sample.data;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.main.MainViewModel;

/**
 * LE DÉPÔT DE PROJETS (phase 2 de la refonte — les fichiers
 * deviennent réels) : le PROJET D'EXEMPLE vit dans l'espace privé
 * de l'application (un vrai répertoire, de vrais fichiers —
 * [Samples] le copie au premier lancement), son contenu se garde
 * EN MÉMOIRE à l'ouverture (l'éditeur n'attend jamais un disque,
 * les fins de ligne et l'encodage déjà détectés), et les dossiers
 * SAF (le Storage Access Framework — « Ouvrir un dossier ») s'y
 * lisent et s'y écrivent par le résolveur de contenu (sans
 * dépendance nouvelle : les contrats de documents du cadre).
 *
 * <p>La décision du plan §10 s'applique : les projets d'exemple
 * dans l'espace privé (un chemin réel — les serveurs de langage y
 * sauront lire), les dossiers SAF en lecture/écriture sans serveur
 * externe au départ.</p>
 */
public final class ProjectRepository {

    /** Une entrée de dossier SAF : le nom lisible, l'uri du document. */
    public record FolderEntry(String name, Uri documentUri, boolean directory) {
    }

    private final File projectDir;

    /** Le contenu du projet d'exemple, lu une fois (l'écran n'attend pas). */
    private final LinkedHashMap<String, DocumentStore.Loaded> contents =
            new LinkedHashMap<>();

    /**
     * Le dépôt s'ouvre : le projet d'exemple se COPIE au premier
     * lancement (le répertoire absent — [Samples] l'écrit), son
     * contenu se lit ensuite (l'encodage et les fins de ligne
     * détectés une fois pour toutes).
     *
     * @param filesDir  l'espace privé de l'application
     * @param languages le registre (le nom d'un document dit son
     *                  fichier)
     */
    public ProjectRepository(File filesDir, LanguageRegistry languages) {
        projectDir = new File(filesDir, "projects/demo");
        Samples.ensureDemoProject(projectDir, languages);
        for (String name : MainViewModel.TAB_LABELS) {
            try {
                contents.put(name,
                        DocumentStore.read(fileOf(name, languages)));
            } catch (IOException unreadable) {
                // un fichier d'exemple illisible ne peut pas arriver
                // (Samples vient de l'écrire ou de le relire) — le
                // contenu de démonstration demeure le repli
                contents.put(name, new DocumentStore.Loaded(
                        languages.textOf(name), "UTF-8", false, "\n", -1));
            }
        }
    }

    /**
     * Le fichier d'un document du projet (l'espace privé — un vrai
     * chemin).
     *
     * @param name      le nom du document (Java, XML…)
     * @param languages le registre (l'extension y vit)
     * @return le fichier, jamais null
     */
    public File fileOf(String name, LanguageRegistry languages) {
        return new File(projectDir, languages.fileNameOf(name));
    }

    /**
     * Le contenu lu d'un document du projet (l'encodage et les fins
     * de ligne déjà détectés — l'écran n'attend jamais le disque).
     *
     * @param name le nom du document
     * @return le contenu, null si le document n'est pas du projet
     */
    public DocumentStore.Loaded content(String name) {
        return contents.get(name);
    }

    /**
     * Le contenu enregistré remplace celui de la mémoire (après une
     * écriture — la garde de date repart du disque réel).
     *
     * @param name  le nom du document
     * @param fresh le contenu relu du disque
     */
    public void saved(String name, DocumentStore.Loaded fresh) {
        contents.put(name, fresh);
    }

    /**
     * LES ENTRÉES D'UN DOSSIER SAF : les enfants directs du dossier
     * choisi (le nom lisible, l'uri du document — les répertoires
     * marqués, l'écran n'ouvre que les fichiers).
     *
     * @param context  le contexte (le résolveur de contenu)
     * @param treeUri  l'uri du dossier (le choix du cadre)
     * @return les entrées, la plus récente d'abord si le cadre le
     *         dit — jamais null
     */
    public List<FolderEntry> listSafFolder(Context context, Uri treeUri) {
        List<FolderEntry> entries = new ArrayList<>();
        android.database.Cursor cursor = null;
        try {
            android.net.Uri children = android.provider.DocumentsContract
                    .buildChildDocumentsUriUsingTree(treeUri,
                            android.provider.DocumentsContract
                                    .getTreeDocumentId(treeUri));
            cursor = context.getContentResolver().query(children,
                    new String[]{
                            android.provider.DocumentsContract.Document
                                    .COLUMN_DOCUMENT_ID,
                            android.provider.DocumentsContract.Document
                                    .COLUMN_DISPLAY_NAME,
                            android.provider.DocumentsContract.Document
                                    .COLUMN_MIME_TYPE},
                    null, null, null);
            while (cursor != null && cursor.moveToNext()) {
                String documentId = cursor.getString(0);
                String displayName = cursor.getString(1);
                String mimeType = cursor.getString(2);
                boolean directory = android.provider.DocumentsContract.Document
                        .MIME_TYPE_DIR.equals(mimeType);
                entries.add(new FolderEntry(displayName,
                        android.provider.DocumentsContract
                                .buildDocumentUriUsingTree(treeUri, documentId),
                        directory));
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return entries;
    }

    /**
     * LA LECTURE SAF : le document se lit par le résolveur de
     * contenu (l'encodage et les fins de ligne se détectent comme
     * au dépôt des fichiers).
     *
     * @param context le contexte (le résolveur)
     * @param uri     l'uri du document
     * @return le document lu, jamais null
     * @throws IOException le document ne se lit pas
     */
    public DocumentStore.Loaded readSaf(Context context, Uri uri)
            throws IOException {
        File scratch = File.createTempFile("pigma-saf", ".tmp",
                context.getCacheDir());
        try (InputStream in = context.getContentResolver()
                .openInputStream(uri)) {
            if (in == null) {
                throw new IOException("le document ne s'ouvre pas : " + uri);
            }
            try (OutputStream out = java.nio.file.Files
                    .newOutputStream(scratch.toPath())) {
                // LA COPIE MANUELLE (le minimum du catalogue est 26 —
                // InputStream.transferTo exige l'API 33 : le lint
                // l'a crié, la boucle s'y tient — 8 Ko par passe, le
                // tampon rendu)
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, read);
                }
            }
        }
        return DocumentStore.read(scratch);
    }

    /**
     * L'ÉCRITURE SAF : le texte part au document par le résolveur
     * de contenu (les fins de ligne et l'encodage d'origine se
     * ré-appliquent).
     *
     * @param context le contexte (le résolveur)
     * @param uri     l'uri du document
     * @param text    le texte (fins {@code \n})
     * @param from    la lecture d'origine (l'encodage, la fin de
     *                ligne)
     * @throws IOException l'écriture échoue
     */
    public void writeSaf(Context context, Uri uri, String text,
            DocumentStore.Loaded from) throws IOException {
        String lineEnding = from == null || from.lineEnding() == null
                ? "\n" : from.lineEnding();
        String encoding = from == null ? "UTF-8" : from.encoding();
        String out = "\r\n".equals(lineEnding)
                ? text.replace("\n", "\r\n") : text;
        byte[] body = out.getBytes(
                "UTF-16LE".equals(encoding) ? StandardCharsets.UTF_16LE
                : "UTF-16BE".equals(encoding) ? StandardCharsets.UTF_16BE
                        : StandardCharsets.UTF_8);
        try (OutputStream os = context.getContentResolver()
                .openOutputStream(uri, "wt")) {
            if (os == null) {
                throw new IOException("le document ne s'écrit pas : " + uri);
            }
            os.write(body);
            os.flush();
        }
    }
}
