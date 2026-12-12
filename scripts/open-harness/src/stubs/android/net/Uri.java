package android.net;

/**
 * Uri de démonstration : la chaîne s'y pose, l'égalité vit par la
 * valeur (les dossiers récents s'y dédupliquent — la file du
 * sample y survit).
 */
public final class Uri {

    /** La valeur portée (jamais null). */
    private final String value;

    private Uri(String value) {
        this.value = value == null ? "" : value;
    }

    /**
     * Une uri se parse (la chaîne y devient l'uri — le dossier SAF
     * y arrive).
     *
     * @param value la chaîne de l'uri
     * @return l'uri, jamais null
     */
    public static Uri parse(String value) {
        return new Uri(value);
    }

    /** La valeur de l'uri (sa chaîne). */
    @Override
    public String toString() {
        return value;
    }

    /**
     * Le dernier segment du chemin (le nom du dossier choisi — le
     * journal du plantage y dit sa section).
     *
     * @return le dernier segment, ou la chaîne vide
     */
    public String getLastPathSegment() {
        String[] parts = value.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (!parts[i].isEmpty()) {
                return parts[i];
            }
        }
        return "";
    }

    /** L'égalité par la valeur (les uri s'y dédupliquent). */
    @Override
    public boolean equals(Object other) {
        return other instanceof Uri && ((Uri) other).value.equals(value);
    }

    /** Le code de la valeur. */
    @Override
    public int hashCode() {
        return value.hashCode();
    }
}
