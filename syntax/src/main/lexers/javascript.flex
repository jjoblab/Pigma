package jo.pigma.syntax.lexers.generated;

/*
 * Description du lexeur JavaScript du moteur de coloration (voie
 * generee).
 *
 * Le modele est celui de l'etude : le lexeur decoupe une FENETRE (une
 * ligne du document) et rend un etat de fin qui ouvre la fenetre
 * suivante. Les constructions qui traversent les lignes vivent donc en
 * ETATS : les gabarits de chaine (« ` ... ${ ... } ... ` »), les
 * expressions de gabarit (un retour a la ligne y est legal), les
 * commentaires de bloc. Seul YYINITIAL (pile vide) est redemarrable.
 *
 * JavaScript imbrique : un gabarit ouvre une expression (« ${ ... } »)
 * qui peut contenir des chaines, des gabarits, des accolades. Ce
 * contexte est une PILE, encodee canoniquement dans l'entier d'etat
 * (4 bits par contexte, profondeur 6) — deux piles egales, meme
 * entier, l'inverse reconstruit la pile exacte.
 *
 * La barre oblique porte l'ambiguite de JavaScript : division ou
 * litteral regex. Le lexeur tient deux etats de code — YYINITIAL ou
 * une VALEUR est attendue (la barre y ouvre un regex), VALUE ou une
 * valeur vient d'etre lue (la barre y divise) : chaque jeton du code
 * fait avancer l'un des deux, un operateur attend une valeur, une
 * valeur ne l'attend plus.
 *
 * Approximations documentees : un regex non ferme dans la fenetre
 * retombe a l'etat initial (un regex ne traverse pas les lignes — tout
 * contexte vivant au-dessus meurt avec lui) ; dans une expression de
 * gabarit, la barre oblique divise toujours (un litteral regex dans
 * « ${ ... } » est rare — sa coloration s'y perd) ; les classes de
 * caracteres du regex (« [a/b] ») se parent en contenu sans
 * discernement ; les mots orderinaires du langage (get, set, static,
 * of) se colorent comme les mots-cles (des mots mous — la couleur
 * les suppose codes).
 */

%%

%class JavascriptLexer
%public
%implements jo.pigma.syntax.lexer.FlexLexer
%unicode
%type int

%eofval{
    return YYEOF;
%eofval}

%{
    /* Types de jeton : petits entiers sans couleur, la table de
       portees du langage fait le reste. */
    public static final int KEYWORD = 1;
    public static final int IDENTIFIER = 2;
    public static final int NUMBER = 3;
    public static final int STRING = 4;
    public static final int TEMPLATE_STRING = 5;
    public static final int STRING_ESCAPE = 6;
    public static final int COMMENT_LINE = 7;
    public static final int COMMENT_BLOCK = 8;
    public static final int REGEX = 9;
    public static final int OPERATOR = 10;
    public static final int PUNCT = 11;
    public static final int WHITESPACE = 12;
    public static final int ERROR = 99;

    /* ---- pile de contextes, encodee dans l'entier d'etat ---- */

    /** Profondeur maximale : 4 bits par contexte, 31 bits d'etat. */
    private static final int MAX_PILE_DEPTH = 6;

    private final java.util.ArrayDeque<Integer> pile =
            new java.util.ArrayDeque<>();

    /**
     * Ouvre un contexte : l'etat courant reprendra a sa fermeture.
     * Au-dela de la profondeur maximale, l'ouverture s'ignore.
     */
    private void pushState() {
        if (pile.size() < MAX_PILE_DEPTH) {
            pile.addLast(Integer.valueOf(yystate()));
        }
    }

    /**
     * Ferme un contexte.
     *
     * @return l'etat a reprendre, YYINITIAL si la pile est vide
     */
    private int popState() {
        return pile.isEmpty() ? YYINITIAL : pile.removeLast().intValue();
    }

    /**
     * L'etat compose a transporter a la fenetre suivante : plat dans
     * les 4 bits bas, la pile au-dessus (fond vers sommet, 4 bits par
     * contexte). Encodage bijectif : deux piles egales, meme entier.
     *
     * @return l'etat compose, 0 hors construction traversante
     */
    public int contextState() {
        if (!survivesLineBoundary()) {
            pile.clear();
            yybegin(YYINITIAL);
            return YYINITIAL;
        }
        int code = 0;
        for (int element : pile) {
            code = (code << 4) | element;
        }
        return yystate() | (code << 4);
    }

    /**
     * Restore l'etat compose apres yyreset : le plat reprend, la pile
     * se reconstruit du sommet au fond.
     *
     * @param composite l'etat rendu par contextState
     */
    public void restoreContext(int composite) {
        int flat = composite & 0xF;
        int code = composite >>> 4;
        pile.clear();
        while (code != 0) {
            pile.addFirst(Integer.valueOf(code & 0xF));
            code >>>= 4;
        }
        yybegin(flat);
    }

    /**
     * Les chaines classiques et les regex ne traversent pas les
     * lignes : un tel contexte (et tout ce qui vit au-dessus) meurt a
     * la frontiere.
     *
     * @return vrai si l'etat compose traverse la fin de fenetre
     */
    private boolean survivesLineBoundary() {
        if (diesAtBoundary(yystate())) {
            return false;
        }
        for (int element : pile) {
            if (diesAtBoundary(element)) {
                return false;
            }
        }
        return true;
    }

    private boolean diesAtBoundary(int state) {
        return state == STR_D || state == STR_S || state == REGEXLIT;
    }
%}

%state VALUE, STR_D, STR_S, TEMPLATE, EXPR, REGEXLIT, BLOCK

LineTerminator = \r\n | [\r\n]
WhiteSpace = {LineTerminator} | [ \t\f\x0B]

Identifier = [:jletter:] [:jletterdigit:]*

Keyword = async | await | break | case | catch | class | const |
           continue | debugger | default | delete | do | else | export |
           extends | false | finally | for | from | function | get |
           if | import | in | instanceof | let | new | null | of |
           return | set | static | super | switch | this | throw |
           true | try | typeof | undefined | var | void | while |
           with | yield |
           abstract | accessor | as | asserts | declare | enum |
           implements | infer | interface | keyof | namespace |
           override | private | protected | public | readonly |
           satisfies

DecDigits = [0-9] [0-9_]*
Exponent = [eE] [+\-]? {DecDigits}
IntLiteral = 0 [xX] [0-9a-fA-F_]+ | 0 [oO] [0-7_]+ | 0 [bB] [01_]+ | {DecDigits}
PointFloat = {DecDigits} ("." {DecDigits}?)? {Exponent}? | "." {DecDigits} {Exponent}?
Number = {IntLiteral} [nN]? | {PointFloat}

Operator = ">>>=" | "===" | "!==" | "**=" | "<<=" | ">>=" | ">>>" | "..." |
           "=>" | "==" | "!=" | "<=" | ">=" | "&&" | "||" | "??" | "?." |
           "++" | "--" | "+=" | "-=" | "*=" | "/=" | "%=" | "&=" | "|=" |
           "^=" | "**" | "<<" | ">>" | "+" | "-" | "*" | "/" | "%" | "<" |
           ">" | "=" | "&" | "|" | "^" | "~" | "!" | "?"

Punct = "(" | ")" | "{" | "}" | "[" | "]" | ";" | "," | ":" | "."

%%

<YYINITIAL, VALUE> {
    "//" [^\r\n]*   { return COMMENT_LINE; }
    "/*"            { pushState(); yybegin(BLOCK); return COMMENT_BLOCK; }
    {WhiteSpace}    { return WHITESPACE; }
    \"              { pushState(); yybegin(STR_D); return STRING; }
    \'              { pushState(); yybegin(STR_S); return STRING; }
    `               { pushState(); yybegin(TEMPLATE); return TEMPLATE_STRING; }
    "}"             { yybegin(VALUE); return PUNCT; }
    ")"             { yybegin(VALUE); return PUNCT; }
    "]"             { yybegin(VALUE); return PUNCT; }
    "++"            { yybegin(VALUE); return OPERATOR; }
    "--"            { yybegin(VALUE); return OPERATOR; }
    {Keyword}       { String word = yytext().toString();
                      yybegin("true".equals(word) || "false".equals(word)
                              || "null".equals(word)
                              || "undefined".equals(word) ? VALUE : YYINITIAL);
                      return KEYWORD; }
    {Number}        { yybegin(VALUE); return NUMBER; }
    {Identifier}    { yybegin(VALUE); return IDENTIFIER; }
    {Operator}      { yybegin(YYINITIAL); return OPERATOR; }
    {Punct}         { yybegin(YYINITIAL); return PUNCT; }
    [^]             { yybegin(YYINITIAL); return ERROR; }
}

<YYINITIAL> {
    "/" [^/*=\r\n \t]  { yypushback(1); yybegin(REGEXLIT); return REGEX; }
    "/"                { yybegin(YYINITIAL); return OPERATOR; }
}

<VALUE> {
    "/"                { yybegin(YYINITIAL); return OPERATOR; }
}

<REGEXLIT> {
    \\ [^\r\n]       { return REGEX; }
    "/" [a-zA-Z]*    { yybegin(VALUE); return REGEX; }
    [^/\\\r\n]+      { return REGEX; }
    [^]              { pile.clear(); yybegin(YYINITIAL); return REGEX; }
}

<STR_D> {
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \"               { int resume = popState();
                       yybegin(resume == EXPR || resume == TEMPLATE
                               || resume == BLOCK ? resume : VALUE);
                       return STRING; }
    [^\"\\]+         { return STRING; }
    [^]              { return STRING; }
}

<STR_S> {
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \'               { int resume = popState();
                       yybegin(resume == EXPR || resume == TEMPLATE
                               || resume == BLOCK ? resume : VALUE);
                       return STRING; }
    [^\'\\]+         { return STRING; }
    [^]              { return STRING; }
}

<TEMPLATE> {
    `                { int resume = popState();
                       yybegin(resume == EXPR || resume == TEMPLATE
                               || resume == BLOCK ? resume : VALUE);
                       return TEMPLATE_STRING; }
    "${"             { pushState(); yybegin(EXPR); return TEMPLATE_STRING; }
    "$"              { return TEMPLATE_STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    [^`$\\]+         { return TEMPLATE_STRING; }
    [^]              { return TEMPLATE_STRING; }
}

<EXPR> {
    "//" [^\r\n]*   { return COMMENT_LINE; }
    "/*"            { pushState(); yybegin(BLOCK); return COMMENT_BLOCK; }
    {WhiteSpace}    { return WHITESPACE; }
    \"              { pushState(); yybegin(STR_D); return STRING; }
    \'              { pushState(); yybegin(STR_S); return STRING; }
    `               { pushState(); yybegin(TEMPLATE); return TEMPLATE_STRING; }
    "{"             { pushState(); return PUNCT; }
    "}"             { int resume = popState();
                       yybegin(resume);
                       return (resume == TEMPLATE || resume == EXPR)
                               ? PUNCT : TEMPLATE_STRING; }
    {Number}        { return NUMBER; }
    {Keyword}       { return KEYWORD; }
    {Identifier}    { return IDENTIFIER; }
    {Operator}      { return OPERATOR; }
    {Punct}         { return PUNCT; }
    [^]             { return ERROR; }
}

<BLOCK> {
    "/*"                    { pushState(); return COMMENT_BLOCK; }
    "*/"                    { yybegin(popState()); return COMMENT_BLOCK; }
    "/"                     { return COMMENT_BLOCK; }
    ([^*/] | \*+ [^*/])+    { return COMMENT_BLOCK; }
    "*"                     { return COMMENT_BLOCK; }
    [^]                     { return COMMENT_BLOCK; }
}
