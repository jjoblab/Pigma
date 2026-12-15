package jo.pigma.editor.internal.suggest;

/**
 * LA PORTE DE L'APPEL OUVERT (la recette de l'éditeur de référence) :
 * la question de l'aide aux paramètres ne part QUE quand le curseur
 * vit entre les parenthèses d'un appel — une PORTE LOCALE BON
 * MARCHÉ qui épargne le serveur des questions sans objet.
 *
 * <p>La règle de la référence remonte du curseur en comptant les
 * signes : un fermant monte la profondeur, l'ouvrante de l'appel à
 * profondeur nulle la clôt, un finisseur d'instruction (« ; », une
 * accolade ouvrante) ou un INDEXEUR (« [ ») à profondeur nulle
 * coupe la recherche. Le regard d'ici avance plutôt : la fenêtre se
 * balaie une fois, en ÉCARTANT CE QUI N'EST PAS DU CODE (une
 * parenthèse dans une chaîne ou un commentaire n'ouvre RIEN — le
 * défaut du terrain : « la signature se déclenchait partout », une
 * ouvrante perdue dans un texte éclairait le document entier),
 * puis la candidate vit seule.</p>
 */
public final class CallGate {

    /**
     * La garde de la fenêtre (le plafond de la référence : 4000
     * caractères — un appel orphelin au fond d'un gros fichier ne
     * coûte jamais la pose du curseur).
     */
    public static final int WINDOW_CHARS = 4000;

    /** La recette statique ne s'installe pas. */
    private CallGate() {
    }

    /**
     * L'OUVRANTE DE L'APPEL QUI PORTE LE CURSEUR : LE RETOUR DE LA
     * RÉFÉRENCE (EditorTextUtil.caretInsideCall) — depuis le curseur
     * en REMONTANT, un fermant monte la profondeur, la parenthèse
     * ouvrante À PROFONDEUR NULLE est l'ouvrante de l'appel, un
     * finisseur d'instruction (« ; ») ou une accolade ouvrante à
     * profondeur nulle coupe la recherche, un indexeur (« [ ») à
     * profondeur nulle coupe aussi (l'index n'est pas un appel). Les
     * signes qui ne sont pas du code (chaînes, commentaires de ligne
     * et de bloc, caractères) ne comptent pas — la marque du code se
     * pose en un balayage AVANT unique de la fenêtre (la machine
     * lexicale avance en ordre).
     *
     * <p>Le terrain : « le popup signature ne s'affiche plus » — le
     * balayage AVANT d'avant comptait l'accolade du CORPS DE LA
     * CLASSE dans la profondeur : la parenthèse d'un appel dans une
     * méthode n'était jamais « à profondeur nulle », la porte ne
     * s'ouvrait jamais. Le retour remonte depuis le caret : seuls les
     * signes qui l'enferment comptent — l'accolade de la classe vit
     * bien AVANT l'ouvrante de l'appel, elle ne pèse plus rien.</p>
     *
     * @param doc   le document entier
     * @param caret la position du curseur
     * @return la position de l'ouvrante, -1 hors appel
     */
    public static int openParenAt(CharSequence doc, int caret) {
        int length = doc.length();
        if (caret <= 0 || caret > length) {
            return -1;
        }
        int windowStart = Math.max(0, caret - WINDOW_CHARS);
        // LA MARQUE DU CODE : un balayage AVANT unique de la fenêtre
        // pose quels signes comptent (les chaînes, les commentaires —
        // la machine lexicale avance en ordre, elle ne se lit pas à
        // l'envers)
        int window = caret - windowStart;
        boolean[] code = new boolean[window];
        LexState state = new LexState();
        for (int at = windowStart; at < caret; at++) {
            char sign = doc.charAt(at);
            code[at - windowStart] = state.inCode(doc, at, sign);
        }
        // LE RETOUR : depuis le curseur en remontant, la profondeur
        // ne compte QUE ce qui enferme le curseur. Une accolade
        // ouvrante à profondeur nulle coupe (le corps d'un bloc
        // n'est pas un appel) ; à profondeur vécue, elle s'annule
        // avec sa fermante déjà traversée (la paire lambda
        // « run({ … }, » n'y enterre pas l'appel — la référence y
        // laisse passer : ici la paire s'annule, le retour ouvre un
        // cran de plus qu'elle)
        int depth = 0;
        for (int at = caret - 1; at >= windowStart; at--) {
            if (!code[at - windowStart]) {
                continue;
            }
            char sign = doc.charAt(at);
            if (sign == ')' || sign == ']' || sign == '}') {
                depth++;
            } else if (sign == '(') {
                if (depth == 0) {
                    return at;
                }
                depth--;
            } else if (sign == '[') {
                if (depth == 0) {
                    return -1;
                }
                depth--;
            } else if (sign == '{') {
                if (depth == 0) {
                    return -1;
                }
                depth--;
            } else if (sign == ';' && depth == 0) {
                return -1;
            }
        }
        return -1;
    }

    /**
     * LE PARAMÈTRE ACTIF d'un appel : les virgules de profondeur
     * nulle entre l'ouvrante et le curseur — hors code (une virgule
     * dans une chaîne ne sépare rien), tous signes ouvrants comptés.
     *
     * @param doc       le document entier
     * @param openParen la position de l'ouvrante de l'appel
     * @param caret     la position du curseur
     * @return l'index du paramètre actif (0 : le premier)
     */
    public static int activeParameterAt(CharSequence doc, int openParen,
            int caret) {
        int from = Math.max(0, openParen) + 1;
        int to = Math.min(Math.max(caret, from), doc.length());
        int active = 0;
        int depth = 0;
        LexState state = new LexState();
        for (int at = from; at < to; at++) {
            char sign = doc.charAt(at);
            if (!state.inCode(doc, at, sign)) {
                continue;
            }
            if (sign == '(' || sign == '[' || sign == '{') {
                depth++;
            } else if (sign == ')' || sign == ']' || sign == '}') {
                depth--;
            } else if (sign == ',' && depth <= 0) {
                active++;
            }
        }
        return active;
    }

    /**
     * L'ÉTAT LEXICAL de la fenêtre : ce qui est du code et ce qui ne
     * l'est pas (les chaînes, les commentaires, les caractères). La
     * machine avance caractère par caractère — les guillemets triples
     * (le brut Kotlin) y vivent aussi.
     */
    private static final class LexState {

        /** Le dernier signe n'était-il pas une échappée ? */
        private boolean escapes;

        /** Le signe qui ouvre la chaîne vivante (guillemet, apostrophe). */
        private char quote;

        /** La chaîne à triple guillemet vit-elle ? */
        private boolean rawString;

        /** Le commentaire de bloc vit-il ? */
        private boolean blockComment;

        /**
         * Le signe à la position est-il du code ? La machine avance
         * une fois par position (l'appelant la fait avancer en
         * ordre).
         *
         * @param doc  le document
         * @param at   la position du signe
         * @param sign le signe
         * @return vrai quand le signe compte comme code
         */
        boolean inCode(CharSequence doc, int at, char sign) {
            boolean code;
            if (blockComment) {
                code = false;
                if (sign == '*' && next(doc, at) == '/') {
                    blockComment = false;
                }
            } else if (rawString) {
                code = false;
                if (sign == '"' && next(doc, at) == '"'
                        && next(doc, at + 1) == '"') {
                    rawString = false;
                }
            } else if (quote != '\0') {
                code = false;
                if (escapes) {
                    escapes = false;
                } else if (sign == '\\') {
                    escapes = true;
                } else if (sign == quote || sign == '\n') {
                    quote = '\0';
                }
            } else if (sign == '/' && next(doc, at) == '/') {
                code = false;
                lineComment = true;
            } else if (lineComment) {
                code = false;
                if (sign == '\n') {
                    lineComment = false;
                }
            } else if (sign == '/' && next(doc, at) == '*') {
                code = false;
                blockComment = true;
            } else if (sign == '"' && next(doc, at) == '"'
                    && next(doc, at + 1) == '"') {
                code = false;
                rawString = true;
            } else if (sign == '"' || sign == '\'') {
                code = false;
                quote = sign;
            } else {
                code = true;
            }
            return code;
        }

        /** Le commentaire de ligne vit-il ? */
        private boolean lineComment;

        /** Le signe suivant (0 hors tampon). */
        private static char next(CharSequence doc, int at) {
            return at + 1 < doc.length() ? doc.charAt(at + 1) : '\0';
        }
    }
}
