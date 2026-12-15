package jo.pigma.editor.popups;

import java.util.ArrayList;
import java.util.List;

/**
 * LA LIGNE DE SIGNATURE FENÊTRÉE, pure et mesurable : la découpe en
 * segments (le nom et son ouvrante, les paramètres, la queue) vit
 * ici, la fenêtre autour du paramètre ACTIF aussi — l'élision « … »
 * ne vit QUE dans la liste des paramètres : LE NOM NE S'ABRÈGE
 * JAMAIS (le défaut du terrain : « pour Scaffold le popup
 * n'affiche que Scaffold(...… » — l'ajustement à la largeur mangeait
 * le nom et les paramètres ensemble ; ici la place qui manque ferme
 * d'abord la fenêtre (le rayon se réduit), puis abrège les
 * paramètres SEULS).
 */
final class SignatureLine {

    /** Un segment : le texte, son encre d'accent (le paramètre actif), son atténuation (l'élision). */
    record Segment(String text, boolean active, boolean muted) {
    }

    /** La mesure d'un texte (le pinceau réel y vit ; le test y met sa règle). */
    interface Metrics {

        /** La largeur du texte. */
        float measure(String text);
    }

    /** Le seuil de paramètres au-delà duquel la fenêtre s'ouvre. */
    static final int WINDOW_THRESHOLD = 5;

    /** Le rayon de la fenêtre autour du paramètre actif (± 1 voisin). */
    static final int WINDOW_RADIUS = 1;

    /** L'élision (une seule, à l'encre atténuée). */
    private static final String ELLIPSIS = "\u2026";

    /** La classe statique ne s'installe pas. */
    private SignatureLine() {
    }

    /**
     * La ligne de signature du libellé : le nom et son ouvrante TOUJOURS
     * (l'appel se lit), le paramètre ACTIF à l'accent, ses voisins quand
     * la place les permet, l'élision « … » de part et d'autre quand la
     * fenêtre est ouverte, la queue (le fermant et sa suite) toujours.
     *
     * @param label           la ligne de la signature (nom(paramètres)…)
     * @param activeParameter l'index du paramètre actif (borné)
     * @param metrics         la mesure des textes
     * @param room            la place disponible (px) — 0 : illimitée
     * @return les segments de la ligne, jamais vide
     */
    static List<Segment> of(String label, int activeParameter,
            Metrics metrics, float room) {
        return of(label, activeParameter, null, metrics, room);
    }

    /**
     * La ligne de signature du libellé, avec les PLAGES du serveur
     *  : quand le serveur porte les décalages
     * `[début, fin)` de CHAQUE paramètre — la forme `labelOffsetSupport`
     * du protocole — ils PRIMENT sur la découpe locale (la virgule des
     * génériques `Function1<A, B>` ne trompe plus la fenêtre) ; des
     * plages absentes ou qui dérivent retombent sur la découpe par
     * virgules.
     *
     * @param label           la ligne de la signature (nom(paramètres)…)
     * @param activeParameter l'index du paramètre actif (borné)
     * @param parameterRanges les plages [début, fin) de chaque paramètre
     *                        dans le libellé (null : découpe locale)
     * @param metrics         la mesure des textes
     * @param room            la place disponible (px) — 0 : illimitée
     * @return les segments de la ligne, jamais vide
     */
    static List<Segment> of(String label, int activeParameter,
            int[][] parameterRanges, Metrics metrics, float room) {
        List<Segment> segments = new ArrayList<>();
        int open = label.indexOf('(');
        int close = label.lastIndexOf(')');
        if (open < 0 || close <= open) {
            segments.add(new Segment(label, false, false));
            return segments;
        }
        int[][] params = usable(parameterRanges, open, close);
        if (params == null) {
            params = parameterRanges(label, open, close);
        }
        int active = Math.max(0, Math.min(activeParameter,
                Math.max(0, params.length - 1)));
        int radius = params.length > WINDOW_THRESHOLD ? WINDOW_RADIUS
                : params.length;
        segments = windowed(label, open, params, active, radius);
        if (room <= 0.0f || fits(segments, metrics, room)) {
            return segments;
        }
        // LA PLACE MANQUE : la fenêtre se FERME d'abord (le rayon à
        // zéro — l'actif seul), le nom demeure
        if (params.length > WINDOW_THRESHOLD && radius > 0) {
            segments = windowed(label, open, params, active, 0);
            if (fits(segments, metrics, room)) {
                return segments;
            }
        }
        return shortened(segments, metrics, room);
    }

    /**
     * Le NOMBRE de paramètres du libellé (les plages du serveur
     * PRIMENT — l'indice d'aperçu et la fenêtre s'y lisent) : la
     * découpe par virgules compte sinon.
     */
    static int parameterCount(String label, int[][] parameterRanges) {
        int open = label.indexOf('(');
        int close = label.lastIndexOf(')');
        if (open < 0 || close <= open) {
            return 0;
        }
        int[][] usable = usable(parameterRanges, open, close);
        return usable != null ? usable.length
                : parameterRanges(label, open, close).length;
    }

    /**
     * Les plages du serveur sont-elles UTILISABLES (présentes, dans
     * les bornes du libellé, ordonnées, entre les parenthèses) ?
     * `null` sinon — la découpe locale reprend.
     */
    private static int[][] usable(int[][] parameterRanges, int open, int close) {
        if (parameterRanges == null || parameterRanges.length == 0) {
            return null;
        }
        int previousEnd = open;
        for (int[] range : parameterRanges) {
            if (range.length != 2 || range[0] < previousEnd
                    || range[1] <= range[0] || range[1] > close) {
                return null;
            }
            previousEnd = range[1];
        }
        return parameterRanges;
    }

    /**
     * La ligne fenêtrée au rayon donné : les paramètres cachés
     * n'y vivent PAS (seule leur élision « … » le dit), les
     * paramètres montrés gardent le séparateur du libellé qui les
     * joint, l'actif porte l'accent — le nom et la queue demeurent.
     */
    private static List<Segment> windowed(String label, int open,
            int[][] params, int active, int radius) {
        List<Segment> segments = new ArrayList<>();
        // LE NOM ET SON OUVRANTE : toujours — l'appel se lit (le nom
        // ne s'abrège jamais)
        segments.add(new Segment(label.substring(0, open + 1), false,
                false));
        boolean anyWindow = params.length > WINDOW_THRESHOLD;
        int lastShownEnd = open + 1;
        int lastShown = -1;
        for (int param = 0; param < params.length; param++) {
            boolean show = !anyWindow || Math.abs(param - active) <= radius;
            if (!show) {
                continue;
            }
            if (lastShown >= 0) {
                // le séparateur du libellé entre deux paramètres montrés
                if (params[param][0] > lastShownEnd) {
                    segments.add(new Segment(label.substring(lastShownEnd,
                            params[param][0]), false, false));
                }
            } else if (param > 0) {
                // le premier montré n'est pas le premier : son
                // devancier caché se dit à l'élision
                segments.add(new Segment(ELLIPSIS + ", ", false, true));
            }
            segments.add(new Segment(
                    label.substring(params[param][0], params[param][1]),
                    param == active, false));
            lastShownEnd = params[param][1];
            lastShown = param;
        }
        // la queue : le fermant et sa suite — l'élision de fin vit
        // AVANT elle quand le dernier paramètre montré n'est pas le
        // dernier du libellé
        int close = label.lastIndexOf(')');
        if (lastShown >= 0 && lastShown < params.length - 1) {
            segments.add(new Segment(", " + ELLIPSIS, false, true));
            if (close >= 0 && close < label.length()) {
                segments.add(new Segment(label.substring(close), false,
                        false));
            }
        } else if (lastShownEnd < label.length()) {
            segments.add(new Segment(label.substring(lastShownEnd), false,
                    false));
        }
        return segments;
    }

    /**
     * L'ABRÉVIATION DES PARAMÈTRES SEULS : le paramètre VIVANT le
     * plus long se raccourcit à l'élision jusqu'à la place — le nom,
     * l'élision de fenêtre et la queue demeurent (le nom ne
     * s'abrège JAMAIS).
     */
    private static List<Segment> shortened(List<Segment> segments,
            Metrics metrics, float room) {
        List<Segment> fixed = new ArrayList<>(segments);
        while (!fits(fixed, metrics, room)) {
            int longest = -1;
            int longestLength = 0;
            for (int at = 1; at < fixed.size() - 1; at++) {
                Segment segment = fixed.get(at);
                // seuls les paramètres MONTRÉS s'abrègent (l'actif ou
                // un voisin) — jamais le nom, jamais la queue, jamais
                // l'élision de fenêtre
                if (!segment.muted() && segment.text().length() > longestLength
                        && segment.text().length() > 2 + ELLIPSIS.length()) {
                    longestLength = segment.text().length();
                    longest = at;
                }
            }
            if (longest < 0) {
                // plus rien d'abrégeable (les paramètres tiennent à
                // l'unité près) : la ligne part telle quelle (le
                // dessin coupe à sa place)
                return fixed;
            }
            Segment victim = fixed.get(longest);
            String body = victim.text();
            if (body.endsWith(ELLIPSIS)) {
                body = body.substring(0, body.length() - ELLIPSIS.length());
            }
            body = body.substring(0, body.length() - 1) + ELLIPSIS;
            fixed.set(longest, new Segment(body, victim.active(),
                    victim.muted()));
        }
        return fixed;
    }

    /** La ligne tient-elle la place ? */
    private static boolean fits(List<Segment> segments, Metrics metrics,
            float room) {
        return totalOf(segments, metrics) <= room;
    }

    /** La largeur totale de la ligne. */
    private static float totalOf(List<Segment> segments, Metrics metrics) {
        float total = 0.0f;
        for (Segment segment : segments) {
            total += metrics.measure(segment.text());
        }
        return total;
    }

    /**
     * Les plages des paramètres [début, fin) — séparées par les
     * virgules de profondeur nulle entre les parenthèses
     * extérieures, sans leurs espaces de bord ; les plages vides
     * (l'appel sans argument) s'ignorent. La profondeur compte AUSSI
     * les génériques `<>` ( la virgule d'un
     * `Function1<A, B>` n'est pas un séparateur) ; la flèche `->`
     * d'un type lambda ne ferme pas un générique (le `>` d'une
     * flèche s'y ignore).
     */
    private static int[][] parameterRanges(String label, int open, int close) {
        List<int[]> ranges = new ArrayList<>();
        int depth = 0;
        int start = open + 1;
        for (int at = open + 1; at < close; at++) {
            char sign = label.charAt(at);
            if (sign == '(' || sign == '[' || sign == '{' || sign == '<') {
                depth++;
            } else if (sign == ')' || sign == ']' || sign == '}') {
                depth--;
            } else if (sign == '>') {
                // le `>` d'une FLÈCHE `->` n'est pas une fermeture de
                // générique — le type lambda `(Int) -> Unit` demeure
                if (at == 0 || label.charAt(at - 1) != '-') {
                    depth--;
                }
            } else if (sign == ',' && depth == 0) {
                addTrimmed(ranges, label, start, at);
                start = at + 1;
            }
        }
        addTrimmed(ranges, label, start, close);
        return ranges.toArray(new int[0][]);
    }

    /** La plage bordée s'ajoute quand elle vit. */
    private static void addTrimmed(List<int[]> ranges, String label,
            int start, int end) {
        while (start < end && label.charAt(start) == ' ') {
            start++;
        }
        while (end > start && label.charAt(end - 1) == ' ') {
            end--;
        }
        if (end > start) {
            ranges.add(new int[] {start, end});
        }
    }
}
