package jo.pigma.editor.changes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Le diff de LIGNES entre le texte de référence et le tampon, en
 * étirements ({@link LineChange}). Le coût suit la taille du
 * CHANGEMENT, jamais celle du fichier : la tête et la queue communes
 * se rognent d'abord (une édition dans un grand document ne laisse à
 * comparer que la région qui a bougé), le milieu part dans l'algorithme
 * de Myers (la différence minimale, O(ND) — le classique publié en
 * 1986), et le plafond borne la dette : un milieu si différent que la
 * recherche le dépasserait se dit REMPLACÉ d'une traite — la réponse
 * honnête d'une réécriture de toute façon.
 *
 * <p>Le plafond se compte DEUX fois : en pas de recherche (le budget
 * d'édits) et en mémoire (le budget de la trace des frontières — le
 * carré du pas s'y multiplie). Un diff qui dépasse l'un ou l'autre
 * rend UN étirement couvrant le milieu entier.</p>
 */
public final class LineDiffer {

    /** Le budget d'édits par défaut : au-delà, le milieu entier se dit remplacé. */
    public static final int DEFAULT_MAX_EDITS = 4_000;

    /**
     * Le budget de la trace, en entiers : le pas de recherche s'y
     * borne au carré du budget (la frontière de chaque pas s'y
     * archive — la marche arrière y relit le script).
     */
    private static final int TRACE_INT_BUDGET = 2_000_000;

    private static final byte KEEP = 0;
    private static final byte DELETE = 1;
    private static final byte INSERT = 2;

    /**
     * La ligne de la BASE qui vit sous une ligne du tampon : les
     * étirements qu'elle traverse portent le décalage (les lignes
     * d'avant se suivent, celles d'après glissent du compte des
     * leurs). Une ligne DANS un étirement n'a pas de ligne sous
     * elle — l'ajout comme le remplacement y écrivent du neuf : -1
     * le dit (le blame en ligne y dit le non déposé).
     *
     * @param changes les étirements, dans l'ordre du document
     * @param line    l'indice de la ligne du tampon
     * @return la ligne de la base, -1 quand la ligne n'y vit pas
     */
    public static int baseLineOf(List<LineChange> changes, int line) {
        int delta = 0;
        for (LineChange change : changes) {
            if (line < change.newStart()) {
                break;
            }
            if (line < change.newEnd()) {
                return -1;
            }
            delta += (change.oldEnd() - change.oldStart())
                    - (change.newEnd() - change.newStart());
        }
        return line + delta;
    }

    /**
     * Les étirements qui mènent de base à current, dans l'ordre du
     * document. La convention des lignes suit le tampon : le saut de
     * fin de document n'ouvre pas de ligne vide après lui.
     *
     * @param base     le texte de référence
     * @param current  le texte courant
     * @param maxEdits le plafond de pas de recherche (le défaut :
     *                 {@link #DEFAULT_MAX_EDITS})
     * @return les étirements, vide quand les textes se valent
     */
    public static List<LineChange> lineChanges(String base, String current,
            int maxEdits) {
        if (base == null || current == null || base.equals(current)) {
            return List.of();
        }
        String[] a = linesOf(base);
        String[] b = linesOf(current);
        int head = 0;
        while (head < a.length && head < b.length && a[head].equals(b[head])) {
            head++;
        }
        int tail = 0;
        while (tail < a.length - head && tail < b.length - head
                && a[a.length - 1 - tail].equals(b[b.length - 1 - tail])) {
            tail++;
        }
        int aMid = a.length - tail - head;
        int bMid = b.length - tail - head;
        if (aMid <= 0 && bMid <= 0) {
            return List.of();
        }
        if (aMid <= 0 || bMid <= 0) {
            // un côté du milieu est vide : la croissance ou la perte
            // tient en un étirement, la recherche n'a rien à aligner
            return List.of(new LineChange(head, head + bMid, head, head + aMid));
        }
        byte[] script = myers(a, head, a.length - tail, b, head,
                b.length - tail, maxEdits);
        if (script == null) {
            return List.of(new LineChange(head, head + bMid, head, head + aMid));
        }
        return group(script, head);
    }

    /**
     * Les lignes d'un texte : le découpage au saut de ligne, moins la
     * ligne vide qu'un saut FINAL ne fait qu'achever (la convention du
     * tampon — un document fini par son saut n'y compte pas de ligne
     * vide après lui). La carte de retour y lit les lignes d'avant.
     */
    public static String[] linesOf(String text) {
        if (text.isEmpty()) {
            return new String[0];
        }
        String[] raw = text.split("\n", -1);
        int count = raw.length;
        if (count > 1 && raw[count - 1].isEmpty()) {
            count--;
        }
        return Arrays.copyOf(raw, count);
    }

    /**
     * L'algorithme de Myers sur les milieux : le côté ancien
     * {@code [aFrom, aTo)} contre le côté neuf
     * {@code [bFrom, bTo)} — le script en pas GARDER, SUPPRIMER,
     * INSÉRER, ou null quand le plafond (les pas ou la trace) se
     * dépasse (le milieu se dit alors remplacé). La frontière de
     * chaque pas s'archive dans la trace : la marche arrière y
     * relit le chemin du script.
     */
    private static byte[] myers(String[] a, int aFrom, int aTo,
            String[] b, int bFrom, int bTo, int maxEdits) {
        int n = aTo - aFrom;
        int m = bTo - bFrom;
        int span = n + m;
        int max = Math.min(Math.min(span, maxEdits),
                (int) Math.sqrt(TRACE_INT_BUDGET / 2));
        if (max < 1) {
            return null;
        }
        int offset = max + 1;
        int[] v = new int[2 * max + 3];
        int[][] trace = new int[max + 1][];
        int found = -1;
        for (int d = 0; d <= max; d++) {
            trace[d] = v.clone();
            for (int k = -d; k <= d; k += 2) {
                int x;
                if (k == -d || (k != d && v[offset + k - 1] < v[offset + k + 1])) {
                    x = v[offset + k + 1];
                } else {
                    x = v[offset + k - 1] + 1;
                }
                int y = x - k;
                while (x < n && y < m && a[aFrom + x].equals(b[bFrom + y])) {
                    x++;
                    y++;
                }
                v[offset + k] = x;
                if (x >= n && y >= m) {
                    found = d;
                    break;
                }
            }
            if (found >= 0) {
                break;
            }
        }
        if (found < 0) {
            return null;
        }
        return walkBack(trace, found, offset, n, m);
    }

    /**
     * La marche arrière de la trace : le script se ramasse de la fin,
     * chaque pas y dit GARDER (la diagonale), INSÉRER (le texte neuf
     * avance) ou SUPPRIMER (l'ancien avance). Pour le pas d, la
     * frontière d'avant vit à trace[d] — clonée au début de
     * l'itération d, donc après le pas d-1.
     */
    private static byte[] walkBack(int[][] trace, int found, int offset,
            int n, int m) {
        byte[] collected = new byte[n + m];
        int at = collected.length;
        int x = n;
        int y = m;
        for (int d = found; d >= 1; d--) {
            int[] frontier = trace[d];
            int k = x - y;
            int prevK = (k == -d || (k != d
                    && frontier[offset + k - 1] < frontier[offset + k + 1]))
                    ? k + 1 : k - 1;
            int prevX = frontier[offset + prevK];
            int prevY = prevX - prevK;
            while (x > prevX && y > prevY) {
                collected[--at] = KEEP;
                x--;
                y--;
            }
            if (x == prevX) {
                collected[--at] = INSERT;
                y--;
            } else {
                collected[--at] = DELETE;
                x--;
            }
        }
        while (x > 0 && y > 0) {
            collected[--at] = KEEP;
            x--;
            y--;
        }
        return Arrays.copyOfRange(collected, at, collected.length);
    }

    /**
     * Les pas consécutifs se groupent en étirements : une course de
     * suppressions et d'insertions entre deux lignes gardées en tient
     * UN — ses plages couvrent les deux côtés de la course.
     */
    private static List<LineChange> group(byte[] script, int head) {
        List<LineChange> out = new ArrayList<>();
        int i = head;
        int j = head;
        int k = 0;
        while (k < script.length) {
            if (script[k] == KEEP) {
                i++;
                j++;
                k++;
                continue;
            }
            int oldStart = i;
            int newStart = j;
            while (k < script.length && script[k] != KEEP) {
                if (script[k] == DELETE) {
                    i++;
                } else {
                    j++;
                }
                k++;
            }
            out.add(new LineChange(newStart, j, oldStart, i));
        }
        return out;
    }

    private LineDiffer() {
    }
}
