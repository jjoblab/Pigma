package jo.pigma.editor.folding;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Les en-têtes épinglés (le « sticky line » des éditeurs modernes) :
 * pendant le défilement, les blocs englobants de la première ligne
 * visible — la méthode, sa classe — s'épinglent au sommet de la vue :
 * l'en-tête sorti de l'écran par le haut y reste lisible, le lecteur
 * ne perd jamais son bloc.
 *
 * <p>La chaîne se lit quand la fenêtre la quitte : tant que le pli
 * le plus interne épingle couvre la première ligne visible, la
 * chaîne tient (quatre lectures par trame — le défilement dans un
 * bloc géant ne re-balaye rien). À la sortie du pli interne, la
 * lecture descend de la première ligne visible, chaque en-tête qui
 * ouvre un bloc couvrant la cible s'épingle, la cible devient
 * l'en-tête trouvé (le parent couvre son enfant). La chaîne se sert
 * du plus externe au plus interne, au plus {@link #MAX_PINNED}
 * en-têtes. La lecture vit dans une fenêtre bornée : un bloc dont
 * l'en-tête vit au-delà de {@link #SCAN_WINDOW} lignes au-dessus de
 * la première visible ne s'épingle pas — le coût d'un balayage reste
 * borné, l'approximation se documente (la fenêtre couvre le hors
 * normes de la référence : 52 004 lignes).</p>
 */
public final class StickyLines {

    /** Le plus grand nombre d'en-têtes épinglés. */
    public static final int MAX_PINNED = 3;

    /** La fenêtre de lecture descendante (lignes au-dessus de la
     * première visible) — elle couvre le hors normes de la référence
     * (52 004 lignes). */
    public static final int SCAN_WINDOW = 65536;

    private final List<Integer> headers = new ArrayList<>();
    private int servedLine = -1;

    /**
     * Recalcule la chaîne des en-têtes englobants de la ligne : la
     * chaîne servie tient-elle encore (le pli le plus interne
     * épingle couvre la ligne) ? elle se sert telle quelle. Sinon la
     * lecture descend de la ligne visible, chaque en-tête ouvrant un
     * bloc qui couvre la cible s'épingle (le plus proche d'abord, son
     * parent ensuite — la chaîne s'ordonne du plus externe au plus
     * interne).
     *
     * @param firstLine la première ligne visible
     * @param bounds     les bornes des plis, null pour aucun
     * @param lineCount  le nombre de lignes du document
     * @param hidden     la ligne est-elle cachée par un pli replié
     */
    public void update(int firstLine, FoldBounds bounds, int lineCount,
            IntPredicate hidden) {
        headers.clear();
        servedLine = firstLine;
        if (bounds == null || firstLine <= 0 || firstLine >= lineCount) {
            return;
        }
        if (holds(firstLine, bounds, hidden)) {
            headers.addAll(held);
            return;
        }
        int target = firstLine;
        int floor = Math.max(0, firstLine - SCAN_WINDOW);
        for (int line = firstLine - 1;
                line >= floor && headers.size() < MAX_PINNED; line--) {
            if (bounds.foldStartsAt(line)
                    && !hidden.test(line)
                    && bounds.foldEndLine(line) >= target) {
                headers.add(0, line);
                target = line;
            }
        }
        held.clear();
        held.addAll(headers);
    }

    /** La chaîne tenue : la dernière chaîne balayée, servie tant
     * qu'elle couvre. */
    private final List<Integer> held = new ArrayList<>();

    /**
     * La chaîne tenue couvre-t-elle encore la ligne : chaque en-tête
     * ouvre toujours un pli (l'édition n'y a rien déplacé), le plus
     * interne couvre la ligne (le parent couvre l'enfant par
     * nichage).
     */
    private boolean holds(int firstLine, FoldBounds bounds,
            IntPredicate hidden) {
        if (held.isEmpty()) {
            return false;
        }
        for (int at = 0; at < held.size(); at++) {
            int header = held.get(at);
            if (header >= firstLine || hidden.test(header)
                    || !bounds.foldStartsAt(header)) {
                return false;
            }
        }
        int inner = held.get(held.size() - 1);
        return bounds.foldEndLine(inner) >= firstLine;
    }

    /**
     * Le nombre d'en-têtes épinglés.
     *
     * @return de 0 à {@link #MAX_PINNED}
     */
    public int count() {
        return headers.size();
    }

    /**
     * L'en-tête épinglé d'indice donné.
     *
     * <p>La chaîne vide garde -1 (le rapport appareil du 2026-12-09 :
     * `java.lang.IndexOutOfBoundsException: Index -1 out of bounds
     * for length 0` — un doigt levé dans le bandeau SANS en-tête
     * calculait l'indice -1, la vue plantait au `header(-1)` ; la
     * lecture d'un indice hors bornes rend -1, jamais la vue ne
     * jette — le contrat se durcit, l'appelant borné reste roi).</p>
     *
     * @param row l'indice, 0 le plus externe
     * @return l'indice de la ligne d'en-tête, -1 si la chaîne est
     *         vide ou l'indice hors bornes
     */
    public int header(int row) {
        if (row < 0 || row >= headers.size()) {
            return -1;
        }
        return headers.get(row);
    }

    /**
     * La première ligne visible servie par la dernière lecture.
     *
     * @return l'indice de la ligne
     */
    public int servedLine() {
        return servedLine;
    }
}
