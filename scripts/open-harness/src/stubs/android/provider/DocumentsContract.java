package android.provider;

import android.net.Uri;

/**
 * Contrat de documents de démonstration : les uri des dossiers SAF
 * s'y bâtissent (le harnais n'en ouvre aucun — l'accès du sample
 * y compile).
 */
public final class DocumentsContract {

    private DocumentsContract() {
    }

    /**
     * L'uri des enfants d'un dossier.
     *
     * @param treeUri     l'uri du dossier
     * @param parentDocId l'identifiant du dossier parent
     * @return l'uri des enfants
     */
    public static Uri buildChildDocumentsUriUsingTree(Uri treeUri,
            String parentDocId) {
        return Uri.parse(treeUri + "/children/" + parentDocId);
    }

    /**
     * L'identifiant d'un dossier (le document de l'arbre).
     *
     * @param treeUri l'uri du dossier
     * @return l'identifiant du document
     */
    public static String getTreeDocumentId(Uri treeUri) {
        return "root";
    }

    /**
     * L'uri d'un document se bâtît (l'enfant du dossier).
     *
     * @param treeUri     l'uri du dossier
     * @param documentId  l'identifiant du document
     * @return l'uri du document
     */
    public static Uri buildDocumentUriUsingTree(Uri treeUri,
            String documentId) {
        return Uri.parse(treeUri + "/document/" + documentId);
    }

    /** Les colonnes du document SAF (le registre du cadre). */
    public static final class Document {

        /** La colonne de l'identifiant du document. */
        public static final String COLUMN_DOCUMENT_ID = "document_id";

        /** La colonne du nom lisible. */
        public static final String COLUMN_DISPLAY_NAME = "display_name";

        /** La colonne du type MIME. */
        public static final String COLUMN_MIME_TYPE = "mime_type";

        /** Le type MIME d'un répertoire. */
        public static final String MIME_TYPE_DIR = "vnd.android.document/directory";

        private Document() {
        }
    }
}
