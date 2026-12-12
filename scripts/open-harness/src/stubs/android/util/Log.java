package android.util;

/**
 * Journal du cadre de démonstration : les lignes s'y écrivent sans
 * effet (le harnais lit la sortie standard, le journal du bac ne
 * vit pas).
 */
public final class Log {

    private Log() {
    }

    /**
     * Une ligne de débogage.
     *
     * @param tag l'étiquette
     * @param msg le message
     * @return la longueur écrite
     */
    public static int d(String tag, String msg) {
        return println(tag, "D", msg);
    }

    /**
     * Une ligne d'erreur.
     *
     * @param tag l'étiquette
     * @param msg le message
     * @return la longueur écrite
     */
    public static int e(String tag, String msg) {
        return println(tag, "E", msg);
    }

    /**
     * Une ligne d'avertissement.
     *
     * @param tag l'étiquette
     * @param msg le message
     * @return la longueur écrite
     */
    public static int w(String tag, String msg) {
        return println(tag, "W", msg);
    }

    /**
     * Une ligne d'information.
     *
     * @param tag l'étiquette
     * @param msg le message
     * @return la longueur écrite
     */
    public static int i(String tag, String msg) {
        return println(tag, "I", msg);
    }

    /**
     * Une ligne d'erreur avec sa pile.
     *
     * @param tag l'étiquette
     * @param msg le message
     * @param tr  la pile de l'erreur
     * @return la longueur écrite
     */
    public static int e(String tag, String msg, Throwable tr) {
        String stack = tr == null ? "" : " — " + tr;
        return println(tag, "E", msg + stack);
    }

    /**
     * La ligne s'écrit (la sortie standard du bac).
     *
     * @param tag  l'étiquette
     * @param kind le genre de ligne
     * @param msg  le message
     * @return la longueur écrite
     */
    private static int println(String tag, String kind, String msg) {
        String line = kind + "/" + (tag == null ? "" : tag) + ": "
                + (msg == null ? "" : msg);
        System.out.println(line);
        return line.length();
    }
}
