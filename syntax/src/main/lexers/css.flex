package jo.pigma.syntax.lexers.generated;

/*
 * Description du lexeur CSS du moteur de coloration.
 *
 * Le modele fenetre-par-fenetre (une ligne, un etat de fin) s'applique
 * a toutes les constructions qui traversent les lignes : le preambule
 * d'une regle-a (@media, @supports), le corps d'une declaration, le
 * commentaire. Seul YYINITIAL est redemarrable.
 *
 * La grammaire CSS se lit en ETATS : YYINITIAL attend un selecteur,
 * PRELUDE le preambule d'une regle-a (son accolade ouvrante rend au
 * niveau des selecteurs — les regles s'y nichent), DECL un nom de
 * propriete, VALUE sa valeur (jusqu'au point-virgule ou l'accolade
 * fermante). Le meme mot se colore selon son etat : « red » dans un
 * selecteur est un nom de selecteur, dans une valeur un identifiant.
 *
 * Approximations documentees : le commentaire se rend a l'etat de son
 * proprietaire (quatre etats de commentaire, un par contexte) ; la
 * niche CSS moderne (« .a { .b { … } } ») ne se compte pas (une
 * accolade fermante rend au niveau des selecteurs — l'usage du nid
 * reste rare) ; les unites se parent avec leurs nombres ; les
 * selecteurs d'attribut se parent sans leur grammaire propre (leur
 * contenu se lexe en noms et chaine).
 */

%%

%class CssLexer
%public
%implements jo.pigma.syntax.lexer.FlexLexer
%unicode
%type int

%eofval{
    return YYEOF;
%eofval}

%{
    /* Types de jeton : regles-a, identifiants, nombres et unites,
       chaines, commentaire, operateurs, ponctuation, nom de propriete,
       nom de selecteur, couleur hexadecimale. */
    public static final int KEYWORD = 1;
    public static final int IDENTIFIER = 2;
    public static final int NUMBER = 3;
    public static final int STRING = 4;
    public static final int COMMENT = 5;
    public static final int OPERATOR = 6;
    public static final int PUNCT = 7;
    public static final int PROPERTY = 8;
    public static final int SELECTOR_NAME = 9;
    public static final int HEX = 10;
    public static final int WHITESPACE = 11;
    public static final int ERROR = 99;
%}

%state PRELUDE, DECL, VALUE, IN_COMMENT_TEXT, IN_COMMENT_PRELUDE, IN_COMMENT_DECL, IN_COMMENT_VALUE

Name = [-]* [A-Za-z_] [A-Za-z0-9_-]*
DecDigits = [0-9]+
Exponent = [eE] [-+]? {DecDigits}
Number = {DecDigits} ("." {DecDigits}?)? {Exponent}? | "." {DecDigits} {Exponent}?
Unit = "%" | [A-Za-z]+
HexColor = "#" [0-9a-fA-F]{3} | "#" [0-9a-fA-F]{6} | "#" [0-9a-fA-F]{8}
Str = \" [^\"\r\n]* \" | \' [^\'\r\n]* \'
WhiteSpace = [ \t\r\n]+

%%

<YYINITIAL> {
    "/*"              { yybegin(IN_COMMENT_TEXT); return COMMENT; }
    "@" {Name}        { yybegin(PRELUDE); return KEYWORD; }
    "." {Name}        { return SELECTOR_NAME; }
    "#" {Name}        { return SELECTOR_NAME; }
    "::" {Name}       { return SELECTOR_NAME; }
    ":" {Name}        { return SELECTOR_NAME; }
    {Name}            { return SELECTOR_NAME; }
    "*"               { return SELECTOR_NAME; }
    ">" | "+" | "~"   { return OPERATOR; }
    ","               { return PUNCT; }
    "{"               { yybegin(DECL); return PUNCT; }
    "}"               { return PUNCT; }
    "(" | ")" | "[" | "]" | "="  { return PUNCT; }
    {Str}             { return STRING; }
    {Number} {Unit}?  { return NUMBER; }
    {WhiteSpace}      { return WHITESPACE; }
    [^]               { return ERROR; }
}

<PRELUDE> {
    "/*"              { yybegin(IN_COMMENT_PRELUDE); return COMMENT; }
    "{"               { yybegin(YYINITIAL); return PUNCT; }
    ";"               { yybegin(YYINITIAL); return PUNCT; }
    {Name}            { return IDENTIFIER; }
    "(" | ")" | "," | ":" | "="  { return PUNCT; }
    ">" | "<" | ">=" | "<="  { return OPERATOR; }
    {Str}             { return STRING; }
    {Number} {Unit}?  { return NUMBER; }
    {WhiteSpace}      { return WHITESPACE; }
    [^]               { return ERROR; }
}

<DECL> {
    "/*"              { yybegin(IN_COMMENT_DECL); return COMMENT; }
    {Name}            { return PROPERTY; }
    ":"               { yybegin(VALUE); return OPERATOR; }
    ";"               { return PUNCT; }
    "}"               { yybegin(YYINITIAL); return PUNCT; }
    {Str}             { return STRING; }
    {Number} {Unit}?  { return NUMBER; }
    "(" | ")"         { return PUNCT; }
    {WhiteSpace}      { return WHITESPACE; }
    [^]               { return ERROR; }
}

<VALUE> {
    "/*"              { yybegin(IN_COMMENT_VALUE); return COMMENT; }
    {Name}            { return IDENTIFIER; }
    {HexColor}        { return HEX; }
    {Str}             { return STRING; }
    {Number} {Unit}?  { return NUMBER; }
    ";"               { yybegin(DECL); return PUNCT; }
    "}"               { yybegin(YYINITIAL); return PUNCT; }
    ","               { return PUNCT; }
    "(" | ")"         { return PUNCT; }
    "!" {Name}        { return KEYWORD; }
    "/" | "*" | "+"   { return OPERATOR; }
    {WhiteSpace}      { return WHITESPACE; }
    [^]               { return ERROR; }
}

<IN_COMMENT_TEXT> {
    "*/"                          { yybegin(YYINITIAL); return COMMENT; }
    ([^*] | \*+ [^*/])+           { return COMMENT; }
    "*"                           { return COMMENT; }
}

<IN_COMMENT_PRELUDE> {
    "*/"                          { yybegin(PRELUDE); return COMMENT; }
    ([^*] | \*+ [^*/])+           { return COMMENT; }
    "*"                           { return COMMENT; }
}

<IN_COMMENT_DECL> {
    "*/"                          { yybegin(DECL); return COMMENT; }
    ([^*] | \*+ [^*/])+           { return COMMENT; }
    "*"                           { return COMMENT; }
}

<IN_COMMENT_VALUE> {
    "*/"                          { yybegin(VALUE); return COMMENT; }
    ([^*] | \*+ [^*/])+           { return COMMENT; }
    "*"                           { return COMMENT; }
}
