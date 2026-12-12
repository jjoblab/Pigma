package jo.pigma.editor.changes;

/**
 * UN ÉTIREMENT de lignes changées contre le texte de référence : les
 * lignes {@code [newStart, newEnd)} du tampon remplacent les lignes
 * {@code [oldStart, oldEnd)} de la base. Une course de suppressions et
 * d'insertions entre deux lignes gardées y vit comme UNE entité — la
 * modification d'une ligne est un échange (une ancienne plage, une
 * neuve), pas une suppression suivie d'un ajout.
 *
 * <p>La nature s'en DÉDUIT (elle ne se transporte pas) : rien dans la
 * base dit l'ajout, rien dans le tampon dit la suppression, le reste
 * est la modification — les gouttières des éditeurs de référence y
 * peignent la barre verte, ambre, le chevron rouge.</p>
 */
public record LineChange(int newStart, int newEnd, int oldStart, int oldEnd) {

    /** La nature d'un étirement : l'ajout, la modification, la suppression. */
    public enum Kind { ADDED, MODIFIED, DELETED }

    /** La nature déduite des deux plages. */
    public Kind kind() {
        if (oldEnd == oldStart) {
            return Kind.ADDED;
        }
        if (newEnd == newStart) {
            return Kind.DELETED;
        }
        return Kind.MODIFIED;
    }
}
