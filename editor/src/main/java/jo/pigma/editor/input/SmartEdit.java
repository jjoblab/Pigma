package jo.pigma.editor.input;

import java.util.HashMap;
import java.util.Map;

/**
 * L'ÉDITION INTELLIGENTE DU CLAVIER (la recette de CodeAssist, portée
 * au tampon de l'éditeur) : la paire qui se ferme d'elle-même
 * (« ( » pose « () », le caret entre les deux), le fermant déjà
 * présent se SAUTE (taper « ) » devant le « ) » auto-posé avance
 * sans rien insérer), la citation s'apparie, le retour arrière d'une
 * paire VIDE retire l'ouvrant ET son fermant, et l'Entrée s'indente —
 * l'indentation de la ligne se continue, un niveau s'ouvre après un
 * ouvrant, la paire vide s'étale sur trois lignes, le fermant devant
 * le caret descend sur SA ligne alignée à son ouvreur, la queue
 * d'opérateur s'indente d'un cran.
 *
 * <p>Pure sur un {@link CharSequence} (le tampon l'est déjà — aucune
 * copie par frappe) : les verdicts y vivent en
 * {@link Replacement}, une transaction atomique chacun (le saut du
 * fermant mis à part, qui ne touche pas au texte) ; null laisse la
 * frappe suivre sa vie ordinaire. Les scans se BORNENT
 * ({@value #SCAN_LIMIT} caractères) — un crochet orphelin au fond
 * d'un gros fichier ne coûte jamais la frappe.</p>
 */
public final class SmartEdit {

    /** Les ouvrants qui ferment leur partenaire. */
    private static final Map<Character, Character> OPEN_TO_CLOSE = new HashMap<>();

    /** Les fermants qui se sautent (l'inverse de {@link #OPEN_TO_CLOSE}). */
    private static final Map<Character, Character> CLOSE_TO_OPEN = new HashMap<>();

    static {
        OPEN_TO_CLOSE.put('(', ')');
        OPEN_TO_CLOSE.put('[', ']');
        OPEN_TO_CLOSE.put('{', '}');
        for (Map.Entry<Character, Character> pair : OPEN_TO_CLOSE.entrySet()) {
            CLOSE_TO_OPEN.put(pair.getValue(), pair.getKey());
        }
    }

    /** Les citations qui s'apparient. */
    private static final String QUOTES = "\"'";

    /** Le plafond des scans d'équilibre (un crochet orphelin au fond
     * d'un gros fichier ne doit jamais coûter la frappe). */
    private static final int SCAN_LIMIT = 50_000;

    /**
     * LE VERDICT D'UNE FRAPPE : la plage remplacée, le texte posé, la
     * position du curseur APRÈS la pose (l'auto-closing le laisse
     * ENTRE les deux signes — jamais au bout). Un verdict au texte
     * VIDE et à la plage VIDE ne touche pas au tampon : il ne pose que
     * le caret (le saut du fermant déjà présent).
     */
    public record Replacement(int start, int end, String text, int caret) {
    }

    /** La recette statique ne s'installe pas. */
    private SmartEdit() {
    }

    /**
     * La frappe d'un caractère : le fermant déjà présent se SAUTE, la
     * paire se FERME, la citation s'apparie — sinon null (l'insertion
     * ordinaire).
     *
     * @param doc   le tampon entier (aucune copie)
     * @param caret la position du curseur (frappe au caret, sans sélection)
     * @param ch    le caractère tapé
     * @return le verdict, null pour l'insertion ordinaire
     */
    public static Replacement onChar(CharSequence doc, int caret, char ch) {
        char next = charOrNull(doc, caret);
        // 1. LE FERMANT SE SAUTE : taper le signe qui se tient déjà là
        // (l'auto-posé) avance d'une case sans rien insérer
        if ((CLOSE_TO_OPEN.containsKey(ch) || QUOTES.indexOf(ch) >= 0)
                && next == ch) {
            return new Replacement(caret, caret, "", caret + 1);
        }
        // 2. LA PAIRE SE FERME : l'ouvrant pose son couple, le caret
        // entre les deux — MAIS seulement si le document ne porte pas
        // déjà un fermant orphelin qui attend cet ouvrant (le « { »
        // d'un « fun … { \n … \n } » trouve son partenaire au bout)
        if (OPEN_TO_CLOSE.containsKey(ch) && shouldAutoClose(next)
                && bracketsBalanced(doc, ch)) {
            String pair = String.valueOf(ch)
                    + String.valueOf(OPEN_TO_CLOSE.get(ch));
            return new Replacement(caret, caret, pair, caret + 1);
        }
        // 3. LA CITATION S'APPARIE : la troisième d'affilée ouvre la
        // triple (Kotlin) et passe seule ; après un identifiant le
        // guillemet n'apparie pas (l'apostrophe française de « l'a »)
        if (QUOTES.indexOf(ch) >= 0 && shouldAutoClose(next)
                && !isIdentChar(charOrNull(doc, caret - 1))
                && !(charOrNull(doc, caret - 1) == ch
                        && charOrNull(doc, caret - 2) == ch)) {
            String pair = String.valueOf(ch) + String.valueOf(ch);
            return new Replacement(caret, caret, pair, caret + 1);
        }
        return null;
    }

    /**
     * L'ENTRÉE S'INDENTE : l'indentation de la ligne se continue ; la
     * paire vide s'étale sur trois lignes (le fermant dé-denté) ; un
     * niveau s'ouvre après un ouvrant (ou la flèche Kotlin) — le
     * fermant déjà posé à droite descend sur SA ligne à l'indent de
     * base ; le fermant devant le caret s'aligne à son OUVREUR et
     * ouvre le corps un cran plus bas ; la queue d'opérateur prend le
     * cran de continuation.
     *
     * @param doc   le tampon entier (aucune copie)
     * @param caret la position du curseur
     * @return le verdict (toujours un saut de ligne indenté), jamais null
     */
    public static Replacement onEnter(CharSequence doc, int caret) {
        int lineStart = lineStartOf(doc, caret);
        String indent = leadingIndent(doc, lineStart, caret);
        String unit = detectIndentUnit(doc);

        // LA PAIRE VIDE S'ÉTALE (le terrain du terrain : « quand
        // j'appuie sur enter… les espaces ne sont pas ajoutés ») : le
        // caret entre « { » et « } » ouvre les trois lignes de la
        // leçon de la référence — le corps un cran profond, le fermant
        // revenu à l'indent de base
        char before = charOrNull(doc, caret - 1);
        char after = charOrNull(doc, caret);
        if (OPEN_TO_CLOSE.containsKey(before)
                && OPEN_TO_CLOSE.get(before) == after) {
            String middle = "\n" + indent + unit;
            String body = middle + "\n" + indent;
            return new Replacement(caret, caret, body,
                    caret + middle.length());
        }

        // UN NIVEAU S'OUVRE : la ligne finit sur un ouvrant (ou la
        // flèche Kotlin) — le fermant déjà posé à droite du caret
        // descend sur SA propre ligne à l'indent de base, le caret
        // s'assoit sur la ligne du corps un cran profond
        boolean deeper = lineEndsOpener(doc, lineStart, caret);
        int nextNonBlank = nextNonBlankOnLine(doc, caret);
        if (deeper && nextNonBlank >= 0
                && CLOSE_TO_OPEN.containsKey(charOrNull(doc, nextNonBlank))) {
            int bodyStart = swallowBlanksBack(doc, caret, lineStart);
            String middle = "\n" + indent + unit;
            // le fermant reste DERRIÈRE la pose (la plage s'arrête À lui,
            // la dernière ligne s'insère devant) — « { » ouvre le corps
            // un cran profond, le fermant revient à l'indent de base
            String body = middle + "\n" + indent;
            return new Replacement(bodyStart, nextNonBlank, body,
                    bodyStart + middle.length());
        }

        // LE FERMANT DEVANT LE CARET : la ligne ne finit pas sur un
        // ouvrant, mais le premier signe qui suit le caret est un
        // fermant — il descend sur SA ligne, ALIGNÉ À SON OUVREUR (le
        // « } » sous le « Surface(…) { » qui l'a ouvert), le caret un
        // cran dessous ; l'ouvrant sur CETTE ligne cède sa propre
        // indent, un ouvrant plus haut rend le cran de la ligne
        if (!deeper && nextNonBlank >= 0
                && CLOSE_TO_OPEN.containsKey(charOrNull(doc, nextNonBlank))) {
            String closerIndent = matchingOpenerIndent(doc, nextNonBlank);
            String base = closerIndent != null ? closerIndent : indent;
            // LE CARET SEUL DANS LES BLANCS DE TÊTE (la leçon de la
            // référence : « aucune nouvelle ligne de tête — la ligne
            // blanche courante devient la ligne du corps, aucun vide
            // égaré ne demeure ») : les blancs deviennent le corps un
            // cran profond, le fermant reste sur sa ligne à l'indent
            // de l'ouvreur
            if (firstNonBlankIsAt(doc, lineStart, caret)) {
                String bodyHead = base + unit;
                String insert = bodyHead + "\n" + base;
                return new Replacement(lineStart, nextNonBlank, insert,
                        lineStart + bodyHead.length());
            }
            String middle = "\n" + base + unit;
            String body = middle + "\n" + base;
            int bodyStart = swallowBlanksBack(doc, caret, lineStart);
            return new Replacement(bodyStart, nextNonBlank, body,
                    bodyStart + middle.length());
        }

        // LA QUEUE D'OPÉRATEUR : la ligne finit sur un opérateur
        // pendu (« = », « . », « && »…) ou une virgule de liste
        // ouverte — le cran de continuation s'y pose (la queue
        // d'arguments d'un appel multi-lignes)
        String extra = "";
        if (!deeper && lineEndsDanglingOperator(doc, lineStart, caret)) {
            extra = unit;
        } else if (deeper) {
            extra = unit;
        }
        String insert = "\n" + indent + extra;
        return new Replacement(caret, caret, insert,
                caret + insert.length());
    }

    /**
     * LE RETOUR ARRIÈRE D'UNE PAIRE VIDE : « (|) » s'efface ENTIER
     * (l'ouvrant et le fermant auto-posé) — sinon null (la
     * suppression ordinaire d'un caractère).
     *
     * @param doc   le tampon entier (aucune copie)
     * @param caret la position du curseur
     * @return le verdict, null pour la suppression ordinaire
     */
    public static Replacement onBackspace(CharSequence doc, int caret) {
        char before = charOrNull(doc, caret - 1);
        char after = charOrNull(doc, caret);
        boolean emptyPair = (OPEN_TO_CLOSE.containsKey(before)
                && OPEN_TO_CLOSE.get(before) == after)
                || (QUOTES.indexOf(before) >= 0 && before == after);
        if (!emptyPair) {
            return null;
        }
        return new Replacement(caret - 1, caret + 1, "", caret - 1);
    }

    // --------------------------------------------------- la mécanique privée

    /** Le caractère à la position, 0 hors tampon (le nul ne se confond à rien). */
    private static char charOrNull(CharSequence doc, int at) {
        return at >= 0 && at < doc.length() ? doc.charAt(at) : '\0';
    }

    /** L'ouvrant appelle-t-il son fermant : le suivant est blanc ou fermant. */
    private static boolean shouldAutoClose(char next) {
        return next == '\0' || Character.isWhitespace(next)
                || next == ')' || next == ']' || next == '}'
                || next == ',' || next == ';';
    }

    /**
     * L'équilibre des signes du document : quand les fermants
     * l'emportent déjà, l'ouvrant qui arrive trouvera son partenaire
     * parmi eux (le « { » d'un corps dont le « } » final vit déjà) —
     * la paire auto-posée laisserait un fermant orphelin.
     */
    private static boolean bracketsBalanced(CharSequence doc, char open) {
        if (doc.length() > SCAN_LIMIT) {
            return true; // au plafond, la paire se ferme (l'honnêteté coûterait trop)
        }
        char close = OPEN_TO_CLOSE.get(open);
        int opens = 0;
        int closes = 0;
        for (int at = 0; at < doc.length(); at++) {
            char sign = doc.charAt(at);
            if (sign == open) {
                opens++;
            } else if (sign == close) {
                closes++;
            }
        }
        return opens >= closes;
    }

    /** Le caractère d'identifiant (lettre, chiffre, souligné). */
    private static boolean isIdentChar(char sign) {
        return sign != '\0' && (Character.isLetterOrDigit(sign) || sign == '_');
    }

    /** Le début de la ligne qui porte la position. */
    private static int lineStartOf(CharSequence doc, int pos) {
        int at = Math.min(pos, doc.length()) - 1;
        while (at >= 0 && doc.charAt(at) != '\n') {
            at--;
        }
        return at + 1;
    }

    /** L'indentation de tête de la ligne (jusqu'à la position). */
    private static String leadingIndent(CharSequence doc, int lineStart, int pos) {
        StringBuilder indent = new StringBuilder();
        int at = lineStart;
        while (at < pos && at < doc.length()
                && (doc.charAt(at) == ' ' || doc.charAt(at) == '\t')) {
            indent.append(doc.charAt(at));
            at++;
        }
        return indent.toString();
    }

    /**
     * L'UNITÉ D'INDENTATION du document (la recette de la référence) :
     * la tabulation quand ses lignes dominent, sinon L'ACCROISSEMENT
     * le plus fréquent entre lignes voisines (l'histogramme des
     * crans — robuste aux alignements isolés), borné à {2, 4, 8}
     * espaces, quatre par défaut. Le scan se borne
     * ({@value #INDENT_SCAN_LIMIT} caractères).
     */
    private static String detectIndentUnit(CharSequence doc) {
        int limit = Math.min(doc.length(), INDENT_SCAN_LIMIT);
        int tabLines = 0;
        int spaceLines = 0;
        Map<Integer, Integer> increments = new HashMap<>();
        int previousWidth = 0;
        int at = 0;
        while (at < limit) {
            int run = at;
            boolean sawTab = false;
            while (run < doc.length()
                    && (doc.charAt(run) == ' ' || doc.charAt(run) == '\t')) {
                if (doc.charAt(run) == '\t') {
                    sawTab = true;
                }
                run++;
            }
            char lineChar = run < doc.length() ? doc.charAt(run) : '\n';
            if (lineChar != '\n' && lineChar != '*') {
                if (sawTab) {
                    tabLines++;
                } else {
                    spaceLines++;
                    int width = run - at;
                    int growth = width - previousWidth;
                    if (growth >= 1 && growth <= 8) {
                        increments.merge(growth, 1, Integer::sum);
                    }
                    previousWidth = width;
                }
            }
            at = run;
            while (at < doc.length() && doc.charAt(at) != '\n') {
                at++;
            }
            at++;
        }
        if (tabLines > spaceLines && tabLines >= 2) {
            return "\t";
        }
        int bestUnit = 4;
        int bestCount = 0;
        for (Map.Entry<Integer, Integer> entry : increments.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestUnit = entry.getKey();
            }
        }
        if (bestCount < 2) {
            bestUnit = 4;
        }
        if (bestUnit != 2 && bestUnit != 4 && bestUnit != 8) {
            bestUnit = 4;
        }
        StringBuilder spaces = new StringBuilder();
        for (int step = 0; step < bestUnit; step++) {
            spaces.append(' ');
        }
        return spaces.toString();
    }

    /** Le plafond du scan d'unité d'indentation. */
    private static final int INDENT_SCAN_LIMIT = 10_000;

    /**
     * La fin du code de la ligne finit-elle sur un ouvrant (ou la
     * flèche Kotlin) : le corps s'ouvre un cran dessous.
     */
    private static boolean lineEndsOpener(CharSequence doc, int lineStart, int pos) {
        int end = Math.min(pos, doc.length());
        int last = -1;
        for (int at = end - 1; at >= lineStart; at--) {
            char sign = doc.charAt(at);
            if (sign == ' ' || sign == '\t') {
                continue;
            }
            last = at;
            break;
        }
        if (last < 0) {
            return false;
        }
        char sign = doc.charAt(last);
        if (OPEN_TO_CLOSE.containsKey(sign)) {
            return true;
        }
        // la flèche Kotlin (un lambda qui s'ouvre)
        if (sign == '>' && last > lineStart && doc.charAt(last - 1) == '-') {
            return true;
        }
        return false;
    }

    /**
     * La fin du code de la ligne pend-t-elle sur un opérateur (ou une
     * virgule de liste ouverte) : la continuation s'indente d'un cran.
     */
    private static boolean lineEndsDanglingOperator(CharSequence doc, int lineStart, int pos) {
        int end = Math.min(pos, doc.length());
        int last = -1;
        for (int at = end - 1; at >= lineStart; at--) {
            char sign = doc.charAt(at);
            if (sign == ' ' || sign == '\t') {
                continue;
            }
            last = at;
            break;
        }
        if (last < 0) {
            return false;
        }
        char sign = doc.charAt(last);
        return "+-*/%=&|<>.,(?:".indexOf(sign) >= 0;
    }

    /**
     * Le premier signe non blanc de la ligne après la position (le
     * fermant qui se tient devant le caret), -1 à la fin de ligne.
     */
    private static int nextNonBlankOnLine(CharSequence doc, int pos) {
        int at = Math.min(pos, doc.length());
        while (at < doc.length()
                && (doc.charAt(at) == ' ' || doc.charAt(at) == '\t')) {
            at++;
        }
        return at < doc.length() && doc.charAt(at) != '\n' ? at : -1;
    }

    /** Le caret recule sur les blancs qui le précèdent (la ligne cassée ne garde pas de queue). */
    private static int swallowBlanksBack(CharSequence doc, int pos, int lineStart) {
        int at = Math.min(pos, doc.length());
        while (at > lineStart
                && (doc.charAt(at - 1) == ' ' || doc.charAt(at - 1) == '\t')) {
            at--;
        }
        return at;
    }

    /**
     * L'indentation de la ligne qui porte l'OUVRANT du fermant donné
     * (le « } » descend sous le « Surface(…) { » qui l'a ouvert) : le
     * scan de profondeur se borne en arrière
     * ({@value #SCAN_LIMIT}) ; null sans partenaire trouvé.
     */
    private static String matchingOpenerIndent(CharSequence doc, int closerPos) {
        char closer = charOrNull(doc, closerPos);
        if (!CLOSE_TO_OPEN.containsKey(closer)) {
            return null;
        }
        char opener = CLOSE_TO_OPEN.get(closer);
        int depth = 0;
        int at = Math.min(closerPos, doc.length() - 1);
        int floor = Math.max(0, closerPos - SCAN_LIMIT);
        while (at >= floor) {
            char sign = doc.charAt(at);
            if (sign == closer) {
                depth++;
            } else if (sign == opener) {
                depth--;
                if (depth == 0) {
                    return leadingIndent(doc, lineStartOf(doc, at), at);
                }
            }
            at--;
        }
        return null;
    }

    /**
     * Le CARET vit-il seul dans les blancs de tête de sa ligne (la
     * ligne blanche devient la ligne du corps — aucun vide égaré) ?
     */
    private static boolean firstNonBlankIsAt(CharSequence doc, int lineStart, int pos) {
        return nextNonBlankOnLine(doc, lineStart) == pos;
    }
}
