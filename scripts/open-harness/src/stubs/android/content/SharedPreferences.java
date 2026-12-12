package android.content;

import java.util.HashMap;
import java.util.Map;

/**
 * Préférences partagées de démonstration : les valeurs vivent EN
 * MÉMOIRE (la mémoire du harnais — la façade typée du sample y
 * survit à l'écran).
 */
public class SharedPreferences {

    /** Les valeurs posées (la mémoire du bac). */
    private final Map<String, Object> values = new HashMap<>();

    /**
     * La chaîne posée (la valeur par défaut se rend si absente).
     *
     * @param key      la clé
     * @param defValue la valeur par défaut
     * @return la valeur posée, ou la valeur par défaut
     */
    public String getString(String key, String defValue) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : defValue;
    }

    /**
     * L'entier posé (la valeur par défaut se rend si absent).
     *
     * @param key      la clé
     * @param defValue la valeur par défaut
     * @return la valeur posée, ou la valeur par défaut
     */
    public int getInt(String key, int defValue) {
        Object value = values.get(key);
        return value instanceof Integer ? (Integer) value : defValue;
    }

    /**
     * Le flottant posé (la valeur par défaut se rend si absent).
     *
     * @param key      la clé
     * @param defValue la valeur par défaut
     * @return la valeur posée, ou la valeur par défaut
     */
    public float getFloat(String key, float defValue) {
        Object value = values.get(key);
        return value instanceof Float ? (Float) value : defValue;
    }

    /**
     * Le booléen posé (la valeur par défaut se rend si absent).
     *
     * @param key      la clé
     * @param defValue la valeur par défaut
     * @return la valeur posée, ou la valeur par défaut
     */
    public boolean getBoolean(String key, boolean defValue) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : defValue;
    }

    /**
     * L'éditeur des valeurs (les écritures s'y groupent — l'apply
     * les pose).
     *
     * @return l'éditeur, jamais null
     */
    public Editor edit() {
        return new Editor();
    }

    /** L'éditeur des valeurs (les écritures groupées). */
    public final class Editor {

        /** Les écritures groupées (posées à l'apply). */
        private final Map<String, Object> staged = new HashMap<>();

        /**
         * Une chaîne se pose.
         *
         * @param key   la clé
         * @param value la valeur
         * @return l'éditeur (chaîné)
         */
        public Editor putString(String key, String value) {
            staged.put(key, value);
            return this;
        }

        /**
         * Un entier se pose.
         *
         * @param key   la clé
         * @param value la valeur
         * @return l'éditeur (chaîné)
         */
        public Editor putInt(String key, int value) {
            staged.put(key, value);
            return this;
        }

        /**
         * Un flottant se pose.
         *
         * @param key   la clé
         * @param value la valeur
         * @return l'éditeur (chaîné)
         */
        public Editor putFloat(String key, float value) {
            staged.put(key, value);
            return this;
        }

        /**
         * Un booléen se pose.
         *
         * @param key   la clé
         * @param value la valeur
         * @return l'éditeur (chaîné)
         */
        public Editor putBoolean(String key, boolean value) {
            staged.put(key, value);
            return this;
        }

        /** Les écritures groupées se posent (la mémoire du bac). */
        public void apply() {
            values.putAll(staged);
            staged.clear();
        }
    }
}
