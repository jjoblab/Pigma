package android.content;

import android.database.Cursor;
import android.net.Uri;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Résolveur de contenu de démonstration : les requêtes et les
 * flux du SAF s'y refusent honnêtement (le harnais n'ouvre aucun
 * dossier — l'accès du sample y compile, jamais un dossier du bac
 * n'y voyage).
 */
public class ContentResolver {

    /**
     * Une requête se fait (aucune source au bac : null se rend —
     * l'appelant y borne son itération).
     *
     * @param uri            l'uri questionnée
     * @param projection     les colonnes demandées
     * @param selection      le filtre (sans effet ici)
     * @param selectionArgs  les arguments du filtre
     * @param sortOrder      l'ordre demandé
     * @return null (aucune ligne au bac)
     */
    public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) {
        return null;
    }

    /**
     * Un flux d'entrée s'ouvre (aucun document au bac : null se
     * rend — l'appelant y ferme son absence).
     *
     * @param uri l'uri du document
     * @return null (aucun flux au bac)
     */
    public InputStream openInputStream(Uri uri) {
        return null;
    }

    /**
     * Un flux de sortie s'ouvre (aucun document au bac : null se
     * rend).
     *
     * @param uri  l'uri du document
     * @param mode le mode d'écriture
     * @return null (aucun flux au bac)
     */
    public OutputStream openOutputStream(Uri uri, String mode) {
        return null;
    }
}
