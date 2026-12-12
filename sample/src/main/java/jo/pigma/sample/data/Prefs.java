package jo.pigma.sample.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

/**
 * LES PRÉFÉRENCES TYPISTES (phase 2 de la refonte) : les
 * préférences partagées du cadre derrière une façade typée —
 * jamais une clé brute hors d'ici. Les derniers projets ouverts
 * (les dossiers SAF) s'y retiennent (l'accueil du plan les
 * relira) ; les réglages de la phase 5 (thème, taille de police,
 * fins de ligne par défaut) s'y poseront.
 */
public final class Prefs {

    /** Le nom du fichier de préférences de la démonstration. */
    private static final String FILE = "pigma";

    /** La clé des derniers projets ouverts (uris, la plus récente dernière). */
    private static final String RECENT_FOLDERS = "projets.recents";

    private final SharedPreferences prefs;

    /**
     * La façade s'ouvre sur le fichier de préférences de
     * l'application.
     *
     * @param context le contexte de l'application
     */
    public Prefs(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /**
     * Les derniers projets ouverts (les uris des dossiers SAF, la
     * plus récente DERNIÈRE — la file d'un accueil).
     *
     * @return les uris, jamais null (vide : aucun dossier ouvert)
     */
    public List<Uri> recentFolders() {
        List<Uri> folders = new ArrayList<>();
        String raw = prefs.getString(RECENT_FOLDERS, "");
        if (raw == null || raw.isEmpty()) {
            return folders;
        }
        for (String part : raw.split("\n")) {
            if (!part.isEmpty()) {
                folders.add(Uri.parse(part));
            }
        }
        return folders;
    }

    /**
     * Un dossier ouvert se RETIENT (le plus récent dernier, sans
     * doublon — la file borne à huit).
     *
     * @param folder l'uri du dossier choisi
     */
    public void addRecentFolder(Uri folder) {
        List<Uri> folders = recentFolders();
        folders.remove(folder);
        folders.add(folder);
        while (folders.size() > 8) {
            folders.remove(0);
        }
        StringBuilder raw = new StringBuilder();
        for (Uri uri : folders) {
            if (raw.length() > 0) {
                raw.append('\n');
            }
            raw.append(uri.toString());
        }
        prefs.edit().putString(RECENT_FOLDERS, raw.toString()).apply();
    }
}
