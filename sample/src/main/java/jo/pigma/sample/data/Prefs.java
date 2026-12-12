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

    /** La palette de l'éditeur (l'indice des palettes connues). */
    private static final String THEME_INDEX = "editeur.palette";

    /** La taille de police de l'éditeur (sp). */
    private static final String TEXT_SIZE = "editeur.police";

    /** L'enregistrement automatique à l'arrêt (vrai par défaut). */
    private static final String AUTOSAVE = "documents.autosauvegarde";

    /** La feuille des mesures visible au démarrage (vrai par défaut). */
    private static final String SHEET_AT_STARTUP = "mesures.auDemarrage";

    /** L'assistant IA activé (faux par défaut — le plan §4.7). */
    private static final String AI_ENABLED = "ia.activee";

    /** La clé du fournisseur d'IA (jamais journalisée). */
    private static final String AI_KEY = "ia.cle";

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

    /** L'indice de la palette de l'éditeur (0 par défaut : claire). */
    public int themeIndex() {
        return prefs.getInt(THEME_INDEX, 0);
    }

    /** La palette de l'éditeur se retient. */
    public void setThemeIndex(int index) {
        prefs.edit().putInt(THEME_INDEX, index).apply();
    }

    /** La taille de police de l'éditeur (14 sp par défaut). */
    public float textSizeSp() {
        return prefs.getFloat(TEXT_SIZE, 14.0f);
    }

    /** La taille de police se retient. */
    public void setTextSizeSp(float sizeSp) {
        prefs.edit().putFloat(TEXT_SIZE, sizeSp).apply();
    }

    /** L'enregistrement automatique à l'arrêt (vrai par défaut). */
    public boolean autosave() {
        return prefs.getBoolean(AUTOSAVE, true);
    }

    /** L'enregistrement automatique se règle. */
    public void setAutosave(boolean enabled) {
        prefs.edit().putBoolean(AUTOSAVE, enabled).apply();
    }

    /** La feuille des mesures visible au démarrage (vrai par défaut). */
    public boolean sheetAtStartup() {
        return prefs.getBoolean(SHEET_AT_STARTUP, true);
    }

    /** La feuille au démarrage se règle. */
    public void setSheetAtStartup(boolean visible) {
        prefs.edit().putBoolean(SHEET_AT_STARTUP, visible).apply();
    }

    /** L'assistant IA activé (faux par défaut — « activable dans les
     *  préférences », dit le plan). */
    public boolean aiEnabled() {
        return prefs.getBoolean(AI_ENABLED, false);
    }

    /** L'assistant IA se règle. */
    public void setAiEnabled(boolean enabled) {
        prefs.edit().putBoolean(AI_ENABLED, enabled).apply();
    }

    /** La clé du fournisseur d'IA (jamais journalisée — la chaîne
     *  vide par défaut). */
    public String aiKey() {
        return prefs.getString(AI_KEY, "");
    }

    /** La clé du fournisseur se retient (jamais journalisée). */
    public void setAiKey(String key) {
        prefs.edit().putString(AI_KEY, key == null ? "" : key).apply();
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
