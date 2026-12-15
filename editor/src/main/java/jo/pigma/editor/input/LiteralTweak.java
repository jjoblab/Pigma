package jo.pigma.editor.input;

/**
 * LE LITTÉRAL AJUSTABLE SOUS LE CARET (la recette de la référence,
 * réécrite) : un nombre — entier ou décimal, signé, à suffixe de
 * type (« f », « L », « u », « uL ») ou d'unité de balisage (« dp »,
 * « sp », « px », « % »…) — que la pastille d'ajustement peut
 * réécrire EN PLACE, d'un cran à la fois : le cran vaut UNE unité
 * du dernier chiffre écrit (l'entier : 1 ; « 1.50 » : 0,01), le
 * FORMAT se conserve (mêmes décimales, même suffixe).
 *
 * <p>LE REGARD EST LEXICAL ET LOCAL À LA RANGÉE : le caret vit
 * n'importe où dans le littéral ou juste APRÈS lui ; une rangée de
 * plus de {@value #MAX_LINE_COLS} colonnes ne se balaie pas (le
 * fichier minifié y paierait la pose du curseur) ; en CODE, un
 * nombre DANS UNE CHAÎNE ou APRÈS « // » ne s'ajuste pas ; en
 * BALISAGE (xml, html), c'est la valeur CITÉE de l'attribut qui
 * s'ajuste (l'unité vit dedans). Le jeton collé à un identifiant à
 * sa gauche (« x16 ») ou à un accès membre (« a.5 ») ne compte
 * pas ; l'exposant (« 1e3 ») et l'hexadécimal ne s'ajustent pas
 * (le sélecteur de couleur de la référence reste à venir) ; le
 * moins UNAIRE collé au nombre fait partie de la plage (le cran
 * traverse zéro), le moins binaire (« a - 1 ») n'en fait pas
 * partie ; les non signés négatifs refusent.</p>
 */
public final class LiteralTweak {

    /** La rangée la plus longue que le regard balaie (le hors norme ne paie jamais la pose du curseur). */
    public static final int MAX_LINE_COLS = 1_000;

    /** Le langage de la rangée : le CODE écarte ses chaînes, le BALISAGE édite ses valeurs citées. */
    public enum Mode {
        /** Kotlin, Java, Groovy, JSON : les nombres dans les chaînes ne s'ajustent pas. */
        CODE,
        /** XML, HTML : les valeurs d'attributs vivent CITÉES — c'est elles qui s'ajustent. */
        MARKUP
    }

    /** Le littéral ajustable : la plage [début, fin) du texte RÉÉCRIT, la valeur, le format. */
    public record Number(int start, int end, double value, int decimals,
            boolean floating, String suffix, boolean intBounded) {

        /** Le cran d'un pas : une unité du dernier chiffre écrit. */
        public double step() {
            return decimals == 0 ? 1.0 : Math.pow(10.0, -decimals);
        }

        /**
         * La nouvelle valeur RÉÉCRITE AU FORMAT DU LITTÉRAL : mêmes
         * décimales, même suffixe ; l'entier borné à son type
         * d'origine (le débordement se borne, jamais l'exception).
         *
         * @param newValue la valeur demandée
         * @return le texte de remplacement
         */
        public String format(double newValue) {
            double candidate = newValue;
            if (intBounded) {
                candidate = Math.max(Integer.MIN_VALUE,
                        Math.min(Integer.MAX_VALUE, candidate));
            }
            if (!floating) {
                long whole = Math.round(candidate);
                return (whole < 0 ? "-" : "") + Math.abs(whole) + suffix;
            }
            double scale = Math.pow(10.0, decimals);
            long scaled = Math.round(Math.abs(candidate) * scale);
            String sign = candidate < 0.0 && scaled != 0L ? "-" : "";
            long unit = Math.round(scale);
            long frac = scaled % unit;
            String whole = Long.toString(scaled / unit);
            String part = decimals == 0 ? ""
                    : "." + String.format("%0" + decimals + "d", frac);
            return sign + whole + part + suffix;
        }
    }

    /**
     * LE LITTÉRAL BOOLÉEN SOUS LE CARET (l'interrupteur du plan H
     * — la leçon de la référence : son « true/false → switch ») : le
     * mot « true » ou « false » ENTIER, le caret au début, au milieu,
     * à la fin ou juste après lui ; en CODE, hors chaîne et hors
     * commentaire ; en BALISAGE, la valeur CITÉE de l'attribut
     * (« clickable="true" »).
     *
     * @param doc   le document entier
     * @param caret la position du curseur
     * @param mode  le langage de la rangée
     * @return le littéral, null quand rien ne s'y ajuste
     */
    public static Bool boolAt(CharSequence doc, int caret, Mode mode) {
        if (doc == null || caret < 0 || caret > doc.length()) {
            return null;
        }
        int lineStart = caret;
        while (lineStart > 0 && doc.charAt(lineStart - 1) != '\n') {
            if (caret - lineStart >= MAX_LINE_COLS) {
                return null;
            }
            lineStart--;
        }
        int lineEnd = caret;
        while (lineEnd < doc.length() && doc.charAt(lineEnd) != '\n') {
            if (lineEnd - lineStart >= MAX_LINE_COLS) {
                return null;
            }
            lineEnd++;
        }
        String line = doc.subSequence(lineStart, lineEnd).toString();
        int col = caret - lineStart;
        // LES CANDIDATS de la rangée : « true » et « false » y vivent
        // chacun à SES occurrences, le mot ENTIER seulement (les
        // frontières se vérifient des deux côtés)
        for (String word : new String[] {"true", "false"}) {
            int at = line.indexOf(word);
            while (at >= 0) {
                int end = at + word.length();
                boolean whole = (at == 0 || !Character
                        .isJavaIdentifierPart(line.charAt(at - 1)))
                        && (end >= line.length() || !Character
                                .isJavaIdentifierPart(line.charAt(end)));
                // le caret TOUCHE le mot : au début, au milieu, à la
                // fin ou juste après lui
                if (whole && col >= at && col <= end) {
                    if (mode == Mode.CODE && (end > codeEnd(line)
                            || insideQuotes(line, at))) {
                        return null;
                    }
                    if (mode == Mode.MARKUP && !insideQuotes(line, at)) {
                        return null;
                    }
                    return new Bool(lineStart + at, lineStart + end,
                            "true".equals(word));
                }
                at = line.indexOf(word, at + 1);
            }
        }
        return null;
    }

    /**
     * Le littéral booléen : sa plage [début, fin), sa valeur —
     * l'INTERRUPTEUR la réécrit d'un cran (le texte de l'autre
     * mot).
     */
    public record Bool(int start, int end, boolean value) {

        /** Le texte de l'autre état (la bascule s'y écrit). */
        public String toggled() {
            return value ? "false" : "true";
        }
    }

    /** La recette statique ne s'installe pas. */
    private LiteralTweak() {
    }

    /**
     * LE LITTÉRAL NUMÉRIQUE SOUS LE CARET : le caret au début, au
     * milieu, à la fin du littéral ou juste APRÈS lui ; de plusieurs
     * nombres sur la rangée, celui que le caret touche.
     *
     * @param doc   le document entier
     * @param caret la position du curseur
     * @param mode  le langage de la rangée
     * @return le littéral, null quand rien ne s'ajuste
     */
    public static Number numberAt(CharSequence doc, int caret, Mode mode) {
        if (doc == null || caret < 0 || caret > doc.length()) {
            return null;
        }
        int lineStart = caret;
        while (lineStart > 0 && doc.charAt(lineStart - 1) != '\n') {
            if (caret - lineStart >= MAX_LINE_COLS) {
                return null;
            }
            lineStart--;
        }
        int lineEnd = caret;
        while (lineEnd < doc.length() && doc.charAt(lineEnd) != '\n') {
            if (lineEnd - lineStart >= MAX_LINE_COLS) {
                return null;
            }
            lineEnd++;
        }
        String line = doc.subSequence(lineStart, lineEnd).toString();
        int col = caret - lineStart;
        int codeEnd = codeEnd(line);
        int at = 0;
        while (at < line.length()) {
            Token token = tokenAt(line, at);
            if (token == null) {
                at++;
                continue;
            }
            at = token.end;
            if (col < token.start || col > token.end) {
                continue;
            }
            // en CODE, le littéral vit dans le code, hors chaîne
            if (mode == Mode.CODE && (token.end > codeEnd
                    || insideQuotes(line, token.start))) {
                return null;
            }
            // en BALISAGE, seul le nombre CITÉ s'ajuste (la valeur de l'attribut)
            if (mode == Mode.MARKUP && !insideQuotes(line, token.start)) {
                continue;
            }
            // LES BORNES DU JETON DEVIENNENT TAMPON : le jeton vit en
            // positions DE RANGÉE (relatives à la ligne découpée) — la
            // carte qui s'ancre au littéral et l'édition qui la
            // remplace parlent en DÉCALAGES DU DOCUMENT (le défaut du
            // terrain : la pastille naissait à la colonne du nombre
            // lue comme un décalage du document — la première ligne ;
            // le cran remplacait du texte SANS RAPPORT avec le nombre)
            return classified(line, token, lineStart);
        }
        return null;
    }

    /** Un jeton de la rangée : les bornes [début, fin) du texte brut. */
    private record Token(int start, int end, String text, boolean hex) {
    }

    /**
     * Le jeton numérique qui COMMENCE à la position (null : rien n'y
     * commence) — les frontières de collage se vérifient : un mot à
     * gauche (« x16 »), un point d'accès membre (« a.5 »), un mot à
     * droite ne comptent pas.
     */
    private static Token tokenAt(String line, int at) {
        char first = line.charAt(at);
        if (!Character.isDigit(first)) {
            return null;
        }
        // le collage à GAUCHE : un identifiant ou un accès membre
        if (at > 0) {
            char before = line.charAt(at - 1);
            if (Character.isLetterOrDigit(before) || before == '_'
                    || before == '$') {
                return null;
            }
            if (before == '.' && at > 1) {
                char member = line.charAt(at - 2);
                if (Character.isLetterOrDigit(member) || member == '_'
                        || member == '$') {
                    return null;
                }
            }
        }
        int end = at + 1;
        boolean hex = false;
        StringBuilder text = new StringBuilder().append(first);
        if (first == '0' && end < line.length()
                && (line.charAt(end) == 'x' || line.charAt(end) == 'X')) {
            hex = true;
            text.append(line.charAt(end));
            end++;
            while (end < line.length() && (Character.digit(
                    line.charAt(end), 16) >= 0 || line.charAt(end) == '_')) {
                text.append(line.charAt(end));
                end++;
            }
        } else {
            while (end < line.length() && (Character.isDigit(line.charAt(end))
                    || line.charAt(end) == '_')) {
                text.append(line.charAt(end));
                end++;
            }
            if (end < line.length() && line.charAt(end) == '.') {
                text.append('.');
                end++;
                while (end < line.length()
                        && (Character.isDigit(line.charAt(end))
                                || line.charAt(end) == '_')) {
                    text.append(line.charAt(end));
                    end++;
                }
            }
            if (end < line.length()
                    && (line.charAt(end) == 'e' || line.charAt(end) == 'E')) {
                int probe = end + 1;
                if (probe < line.length()
                        && (line.charAt(probe) == '+' || line.charAt(probe) == '-')) {
                    probe++;
                }
                if (probe < line.length() && Character.isDigit(line.charAt(probe))) {
                    text.append(line, end, probe + 1);
                    while (probe + 1 < line.length()
                            && Character.isDigit(line.charAt(probe + 1))) {
                        probe++;
                    }
                    end = probe + 1;
                    text = new StringBuilder(line.substring(at, end));
                }
            }
            // le suffixe de TYPE ou d'UNITÉ (dp, sp, px, %…) : la
            // plus longue pièce qui s'y colle
            for (String unit : UNITS) {
                if (line.regionMatches(end, unit, 0, unit.length())) {
                    text.append(unit);
                    end += unit.length();
                    break;
                }
            }
        }
        // le collage à DROITE : un mot colle son voisin
        if (end < line.length()) {
            char after = line.charAt(end);
            if (Character.isLetterOrDigit(after) || after == '_'
                    || after == '$') {
                return null;
            }
        }
        return new Token(at, end, text.toString(), hex);
    }

    /** Les suffixes de TYPE et d'UNITÉ (dp, sp, px, %…), du plus long au plus court (le plus long gagne). */
    private static final String[] UNITS =
            { "uL", "UL", "dp", "sp", "px", "pt", "mm", "in", "%", "f", "F", "L", "u", "U" };

    /**
     * Le jeton se CLASSE en littéral ajustable (ou rien) : le
     * hexadécimal et l'exposant ne s'ajustent pas ; le suffixe se
     * détache, les décimales se comptent, le moins unaire collé fait
     * partie de la plage — les bornes [début, fin) deviennent des
     * DÉCALAGES DU DOCUMENT (la rangée découpée vit en positions
     * relatives : {@code lineStart} les translate — le moins unaire
     * collé fait partie de la plage AVANT la translation, il vit
     * dans la rangée).
     */
    private static Number classified(String line, Token token, int lineStart) {
        if (token.hex) {
            return null;
        }
        String raw = token.text;
        if (raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0) {
            return null;
        }
        String suffix = "";
        for (String unit : UNITS) {
            if (raw.endsWith(unit)) {
                suffix = unit;
                break;
            }
        }
        String body = raw.substring(0, raw.length() - suffix.length())
                .replace("_", "");
        if (body.isEmpty()) {
            return null;
        }
        boolean floating = body.indexOf('.') >= 0
                || "f".equals(suffix) || "F".equals(suffix);
        int decimals = 0;
        int dot = body.indexOf('.');
        if (dot >= 0) {
            decimals = body.length() - dot - 1;
        }
        double value;
        try {
            value = Double.parseDouble(body);
        } catch (NumberFormatException failure) {
            return null;
        }
        int start = token.start;
        // LE MOINS UNAIRE COLLÉ fait partie de la plage (le cran
        // traverse zéro) — le binaire (« a - 1 ») n'en fait pas partie
        if (start > 0 && line.charAt(start - 1) == '-'
                && unaryMinus(line, start - 1)) {
            start--;
            value = -value;
        }
        // les non signés négatifs refusent
        if (suffix.startsWith("u") || suffix.startsWith("U")) {
            if (value < 0.0) {
                return null;
            }
        }
        boolean longSuffix = "L".equals(suffix) || "u".equals(suffix)
                || "U".equals(suffix) || "uL".equals(suffix)
                || "UL".equals(suffix);
        boolean intBounded = !floating && !longSuffix
                && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
        return new Number(start + lineStart, token.end + lineStart, value,
                decimals, floating, suffix, intBounded);
    }

    /**
     * Le moins est-il UNAIRE ? Le signe qui précède (les blancs
     * sautés) n'est ni un identifiant, ni une fermeture, ni une
     * citation.
     */
    private static boolean unaryMinus(String line, int minus) {
        int at = minus - 1;
        while (at >= 0 && line.charAt(at) == ' ') {
            at--;
        }
        if (at < 0) {
            return true;
        }
        char sign = line.charAt(at);
        return !(Character.isLetterOrDigit(sign) || sign == '_'
                || sign == ')' || sign == ']' || sign == '"'
                || sign == '\'');
    }

    /**
     * La fin du CODE de la rangée : le début d'un commentaire « // »
     * hors chaîne, sinon la fin de la rangée.
     */
    private static int codeEnd(String line) {
        boolean inString = false;
        int at = 0;
        while (at < line.length()) {
            char sign = line.charAt(at);
            if (inString) {
                if (sign == '\\') {
                    at++;
                } else if (sign == '"') {
                    inString = false;
                }
            } else if (sign == '"') {
                inString = true;
            } else if (sign == '/' && at + 1 < line.length()
                    && line.charAt(at + 1) == '/') {
                return at;
            }
            at++;
        }
        return line.length();
    }

    /** La position vit-elle dans une citation « … » de la rangée (les citations simples de la rangée seule) ? */
    private static boolean insideQuotes(String line, int at) {
        boolean inString = false;
        int walk = 0;
        while (walk < at) {
            char sign = line.charAt(walk);
            if (inString && sign == '\\') {
                walk++;
            } else if (sign == '"') {
                inString = !inString;
            }
            walk++;
        }
        return inString;
    }
}
