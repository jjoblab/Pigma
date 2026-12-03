package jo.pigma.syntax.lexers.generated;

/*
 * Description du lexeur Python du moteur de coloration (voie generee).
 *
 * Le modele est celui de l'etude : le lexeur decoupe une FENETRE (une
 * ligne du document) et rend un etat de fin qui ouvre la fenetre
 * suivante. Les constructions qui traversent les lignes vivent donc en
 * ETATS : les chaines triples (guillemet ou apostrophe), les
 * gabarits de f-chaine (« { ... } » y ouvre une expression), les
 * commentaires n'existent pas au-dela de la ligne. Seul YYINITIAL
 * (pile vide) est redemarrable.
 *
 * Python imbrique : un f-gabarit ouvre une expression (« { ... } »)
 * qui peut contenir des chaines, elles-memes gabarits. Ce contexte
 * est une PILE, encodee canoniquement dans l'entier d'etat (4 bits
 * par contexte, profondeur 6) — deux piles egales, meme entier,
 * l'inverse reconstruit la pile exacte.
 *
 * Approximations documentees : une chaine classique non fermee dans
 * la fenetre retombe a l'etat initial (une telle chaine ne traverse
 * pas les lignes en Python — tout contexte vivant au-dessus meurt
 * avec elle en fin de fenetre) ; les prefixes r/b/u couvrent
 * l'usage courant (les echappements d'une chaine crue se colorent
 * malgre tout — la couleur ne change pas le sens) ; match et case
 * sont des mots-cles mous (la couleur les suppose codes) ; le
 * contenu d'un gabarit se lexe comme du code, les especes de
 * format (« {x:>10} ») se lexe en ponctuation et operateurs.
 */

%%

%class PythonLexer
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
    public static final int RAW_STRING = 5;
    public static final int STRING_ESCAPE = 6;
    public static final int COMMENT_LINE = 7;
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
     * Les chaines classiques ne traversent pas les lignes : un tel
     * contexte (et tout ce qui vit au-dessus) meurt a la frontiere.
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
        return state == STR_D || state == STR_S
                || state == FSTR_D || state == FSTR_S;
    }
%}

%state TRIPLE_D, TRIPLE_S, STR_D, STR_S, FSTR_D, FSTR_S, FTRIPLE_D, FTRIPLE_S, TEMPLATE

LineTerminator = \r\n | [\r\n]
WhiteSpace = {LineTerminator} | [ \t\f\x0B]

Identifier = [:jletter:] [:jletterdigit:]*

Keyword = False | None | True | and | as | assert | async | await |
           break | case | class | continue | def | del | elif | else |
           except | finally | for | from | global | if | import | in |
           is | lambda | match | nonlocal | not | or | pass | raise |
           return | try | while | with | yield

DecDigits = [0-9] [0-9_]*
Exponent = [eE] [+\-]? {DecDigits}
IntLiteral = 0 [xX] [0-9a-fA-F_]+ | 0 [oO] [0-7_]+ | 0 [bB] [01_]+ | {DecDigits}
PointFloat = {DecDigits} ("." {DecDigits}?)? {Exponent}? | "." {DecDigits} {Exponent}?
Number = {PointFloat} [jJ]? | {IntLiteral} [jJ]?

Operator = "**=" | "//=" | ">>=" | "<<=" | "**" | "//" | "..." | "==" |
           "!=" | "<=" | ">=" | "->" | "<<" | ">>" | "+=" | "-=" | "*=" |
           "/=" | "%=" | "&=" | "|=" | "^=" | ":=" | "+" | "-" | "*" |
           "/" | "%" | "<" | ">" | "=" | "&" | "|" | "^" | "~" | "@"

Punct = "(" | ")" | "{" | "}" | "[" | "]" | ";" | "," | "." | ":"

FPrefix = ([rR] [fF] | [fF] [rR] | [fF])
NPrefix = ([rR] | [bB] | [uU] | [rR] [bB] | [bB] [rR])?

%%

<YYINITIAL> {
    "#" [^\r\n]*       { return COMMENT_LINE; }
    {WhiteSpace}       { return WHITESPACE; }
    {FPrefix} "\"\"\"" { pushState(); yybegin(FTRIPLE_D); return STRING; }
    {FPrefix} "'''"    { pushState(); yybegin(FTRIPLE_S); return STRING; }
    {FPrefix} \"       { pushState(); yybegin(FSTR_D); return STRING; }
    {FPrefix} \'       { pushState(); yybegin(FSTR_S); return STRING; }
    {NPrefix} "\"\"\"" { pushState(); yybegin(TRIPLE_D); return RAW_STRING; }
    {NPrefix} "'''"    { pushState(); yybegin(TRIPLE_S); return RAW_STRING; }
    {NPrefix} \"       { pushState(); yybegin(STR_D); return STRING; }
    {NPrefix} \'       { pushState(); yybegin(STR_S); return STRING; }
    {Number}           { return NUMBER; }
    {Keyword}          { return KEYWORD; }
    {Identifier}       { return IDENTIFIER; }
    {Operator}         { return OPERATOR; }
    {Punct}            { return PUNCT; }
    [^]                { return ERROR; }
}

<TEMPLATE> {
    "#" [^\r\n]*      { return COMMENT_LINE; }
    {WhiteSpace}     { return WHITESPACE; }
    {FPrefix} \"     { pushState(); yybegin(FSTR_D); return STRING; }
    {FPrefix} \'     { pushState(); yybegin(FSTR_S); return STRING; }
    {NPrefix} \"     { pushState(); yybegin(STR_D); return STRING; }
    {NPrefix} \'     { pushState(); yybegin(STR_S); return STRING; }
    "}"              { int resume = popState();
                       yybegin(resume);
                       return (resume == FSTR_D || resume == FSTR_S
                               || resume == FTRIPLE_D || resume == FTRIPLE_S)
                               ? STRING : PUNCT; }
    {Number}         { return NUMBER; }
    {Keyword}        { return KEYWORD; }
    {Identifier}    { return IDENTIFIER; }
    {Operator}      { return OPERATOR; }
    {Punct}         { return PUNCT; }
    [^]             { return ERROR; }
}

<TRIPLE_D> {
    "\"\"\""         { yybegin(popState()); return RAW_STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \"               { return RAW_STRING; }
    [^\"\\]+         { return RAW_STRING; }
    [^]              { return RAW_STRING; }
}

<TRIPLE_S> {
    "'''"            { yybegin(popState()); return RAW_STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \'               { return RAW_STRING; }
    [^\'\\]+         { return RAW_STRING; }
    [^]              { return RAW_STRING; }
}

<STR_D> {
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \"               { yybegin(popState()); return STRING; }
    [^\"\\]+         { return STRING; }
    [^]              { return STRING; }
}

<STR_S> {
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \'               { yybegin(popState()); return STRING; }
    [^\'\\]+         { return STRING; }
    [^]              { return STRING; }
}

<FSTR_D> {
    "{{"             { return STRING; }
    "}}"             { return STRING; }
    "{"              { pushState(); yybegin(TEMPLATE); return STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \"               { yybegin(popState()); return STRING; }
    [^\"\\{]+        { return STRING; }
    [^]              { return STRING; }
}

<FSTR_S> {
    "{{"             { return STRING; }
    "}}"             { return STRING; }
    "{"              { pushState(); yybegin(TEMPLATE); return STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \'               { yybegin(popState()); return STRING; }
    [^\'\\{]+        { return STRING; }
    [^]              { return STRING; }
}

<FTRIPLE_D> {
    "{{"             { return STRING; }
    "}}"             { return STRING; }
    "{"              { pushState(); yybegin(TEMPLATE); return STRING; }
    "\"\"\""         { yybegin(popState()); return STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \"               { return STRING; }
    [^\"\\{]+        { return STRING; }
    [^]              { return STRING; }
}

<FTRIPLE_S> {
    "{{"             { return STRING; }
    "}}"             { return STRING; }
    "{"              { pushState(); yybegin(TEMPLATE); return STRING; }
    "'''"            { yybegin(popState()); return STRING; }
    \\ [^\r\n]       { return STRING_ESCAPE; }
    \'               { return STRING; }
    [^\'\\{]+        { return STRING; }
    [^]              { return STRING; }
}
