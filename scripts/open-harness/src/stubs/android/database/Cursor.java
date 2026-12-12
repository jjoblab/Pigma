package android.database;

/**
 * Curseur de démonstration : les lignes s'y parcourent (aucune au
 * bac — la boucle de l'appelant y meurt née).
 */
public class Cursor {

    /**
     * La ligne suivante se joue (aucune au bac : faux dès l'origine).
     *
     * @return vrai quand une ligne y vit
     */
    public boolean moveToNext() {
        return false;
    }

    /**
     * La chaîne d'une colonne de la ligne courante.
     *
     * @param columnIndex l'indice de la colonne
     * @return null (aucune ligne au bac)
     */
    public String getString(int columnIndex) {
        return null;
    }

    /**
     * L'entier d'une colonne de la ligne courante.
     *
     * @param columnIndex l'indice de la colonne
     * @return 0 (aucune ligne au bac)
     */
    public int getInt(int columnIndex) {
        return 0;
    }

    /** Le curseur se ferme (sans effet au bac). */
    public void close() {
    }
}
