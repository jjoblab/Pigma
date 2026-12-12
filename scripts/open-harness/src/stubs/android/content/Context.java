package android.content;

import android.content.res.Resources;
import android.view.inputmethod.InputMethodManager;

import java.util.HashMap;
import java.util.Map;

/**
 * Contexte de démonstration : les services se servent depuis un
 * registre fixe (presse-papiers, méthode de saisie), les ressources
 * sont uniques, les préférences partagées vivent EN MÉMOIRE (une par
 * nom — la façade typée du sample y survit).
 */
public class Context {

    /** Nom du service presse-papiers. */
    public static final String CLIPBOARD_SERVICE = "clipboard";

    /** Nom du service de méthode de saisie. */
    public static final String INPUT_METHOD_SERVICE = "input_method";

    /** Le mode privé (la seule valeur qui y importe). */
    public static final int MODE_PRIVATE = 0;

    private static final ClipboardManager CLIPBOARD = new ClipboardManager();
    private static final InputMethodManager INPUT_METHOD = new InputMethodManager();
    private static final Resources RESOURCES = new Resources();
    private static final ContentResolver RESOLVER = new ContentResolver();

    /** Les préférences par nom (une instance par fichier — la valeur y survit aux lectures). */
    private static final Map<String, SharedPreferences> PREFS =
            new HashMap<>();

    /**
     * Le service demandé.
     *
     * @param name nom du service
     * @return l'instance du registre, ou null si inconnu
     */
    public Object getSystemService(String name) {
        if (CLIPBOARD_SERVICE.equals(name)) {
            return CLIPBOARD;
        }
        if (INPUT_METHOD_SERVICE.equals(name)) {
            return INPUT_METHOD;
        }
        return null;
    }

    /** L'information d'application du harnais (le répertoire natif vide). */
    private final ApplicationInfo applicationInfo = new ApplicationInfo();

    /** L'information d'application (le répertoire des natives s'y lit). */
    public ApplicationInfo getApplicationInfo() {
        return applicationInfo;
    }

    /**
     * Le répertoire de cache du harnais (UNIQUE PAR EXÉCUTION — jamais
     * l'état d'une passe d'avant : le serveur hors processus du sample
     * y branche sur du neuf).
     */
    private static final java.io.File CACHE_DIR =
            freshDir("pigma-harness-cache");

    /**
     * Le répertoire du stockage interne (unique par exécution — l'état
     * ne fuit jamais d'une passe à l'autre : les fichiers réels du
     * sample y vivent, vierges à chaque passage).
     */
    private static final java.io.File FILES_DIR =
            freshDir("pigma-harness-files");

    /**
     * Un répertoire frais par exécution (la fuite d'état d'une passe
     * à l'autre se ferme : le document relu au démarrage y redevient
     * la démo vierge).
     *
     * @param prefix le préfixe du répertoire
     * @return le répertoire, jamais null
     */
    private static java.io.File freshDir(String prefix) {
        try {
            return java.nio.file.Files.createTempDirectory(prefix)
                    .toFile();
        } catch (java.io.IOException noDir) {
            return new java.io.File(
                    System.getProperty("java.io.tmpdir", "/tmp"),
                    prefix + "-" + System.nanoTime());
        }
    }

    /** Le répertoire de cache du harnais (unique par exécution). */
    public java.io.File getCacheDir() {
        return CACHE_DIR;
    }

    /**
     * Le répertoire du stockage interne (unique par exécution).
     *
     * @return le répertoire, jamais null
     */
    public java.io.File getFilesDir() {
        return FILES_DIR;
    }

    /**
     * Les préférences partagées d'un fichier (une instance par nom —
     * les valeurs y survivent, la mémoire du harnais).
     *
     * @param name le nom du fichier
     * @param mode le mode (sans effet ici)
     * @return les préférences, jamais null
     */
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return PREFS.computeIfAbsent(name == null ? "" : name,
                ignored -> new SharedPreferences());
    }

    /**
     * Le résolveur de contenu (les dossiers SAF s'y questionnent —
     * le harnais n'en ouvre aucun, l'accès compile).
     *
     * @return le résolveur, jamais null
     */
    public ContentResolver getContentResolver() {
        return RESOLVER;
    }

    /** Les ressources (métriques fixes). */
    /** Le thème porteur (le harnais n'en porte pas : un objet quelconque). */
    public Object getTheme() {
        return theme;
    }

    /** Le thème du harnais (un objet quelconque, rangé sans effet). */
    private final Object theme = new Object();

    public Resources getResources() {
        return RESOURCES;
    }

    /** Le presse-papiers du registre (le harnais y lit la copie). */
    public static ClipboardManager harnessClipboard() {
        return CLIPBOARD;
    }

    /** La méthode de saisie du registre. */
    public static InputMethodManager harnessInputMethod() {
        return INPUT_METHOD;
    }
}
