package jo.pigma.syntax;

import java.io.StringReader;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jo.pigma.syntax.generic.GenericLexer;
import jo.pigma.syntax.generic.LexerProfile;
import jo.pigma.syntax.lexer.FlexLexerAdapter;
import jo.pigma.syntax.lexer.JavascriptLexerAdapter;
import jo.pigma.syntax.lexer.KotlinLexerAdapter;
import jo.pigma.syntax.lexer.LuaLexerAdapter;
import jo.pigma.syntax.lexer.PythonLexerAdapter;
import jo.pigma.syntax.lexers.generated.CssLexer;
import jo.pigma.syntax.lexers.generated.HtmlLexer;
import jo.pigma.syntax.lexers.generated.JavaLexer;
import jo.pigma.syntax.lexers.generated.JsonLexer;
import jo.pigma.syntax.lexers.generated.XmlLexer;

/**
 * Registre des langages livrés avec le moteur : les lexeurs générés
 * (Java, XML, JSON, Kotlin, Lua, Python, JavaScript, HTML, CSS — le
 * JavaScript arme aussi TypeScript) et la famille générique armée de
 * ses profils — SQL, le texte neutre, et la longue traîne des
 * langages courants qu'un projet croise (C, C++, C#, Go, Rust,
 * Swift, PHP, Ruby, Shell, YAML, TOML, INI). Un hôte ajoute ses
 * langages par ses propres descripteurs ; ce registre ne sert que de
 * point de départ cohérent.
 */
public final class Languages {

    /** Langage Java (lexeur généré). */
    public static final LanguageSyntax JAVA = new LanguageSyntax(
            "Java", List.of("java", "jav"),
            () -> new FlexLexerAdapter(
                    () -> new JavaLexer(new StringReader(""))),
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("comment"),
                    Scope.of("comment"),
                    Scope.of("comment.doc"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage XML (lexeur généré). */
    public static final LanguageSyntax XML = new LanguageSyntax(
            "XML", List.of("xml", "xsd", "xsl"),
            () -> new FlexLexerAdapter(
                    () -> new XmlLexer(new StringReader(""))),
            new Scope[] {
                    null,
                    Scope.of("punct"),
                    Scope.of("tag"),
                    Scope.of("string"),
                    Scope.of("comment"),
                    Scope.of("string"),
                    Scope.of("comment"),
                    Scope.of("entity"),
                    null,
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage JSON (lexeur généré). */
    public static final LanguageSyntax JSON = new LanguageSyntax(
            "JSON", List.of("json", "jsonc"),
            () -> new FlexLexerAdapter(
                    () -> new JsonLexer(new StringReader(""))),
            new Scope[] {
                    null,
                    Scope.of("punct"),
                    Scope.of("string"),
                    Scope.of("number"),
                    Scope.of("keyword"),
                    null,
                    Scope.of("key")
            },
            LanguageSyntax.initialStateOnly());

    /** Langage Kotlin (lexeur généré, gabarits et pile de contextes). */
    public static final LanguageSyntax KOTLIN = new LanguageSyntax(
            "Kotlin", List.of("kt", "kts"),
            KotlinLexerAdapter::new,
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("string.raw"),
                    Scope.of("string.escape"),
                    Scope.of("comment"),
                    Scope.of("comment"),
                    Scope.of("comment.doc"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage Lua (lexeur généré, longues constructions à niveaux). */
    public static final LanguageSyntax LUA = new LanguageSyntax(
            "Lua", List.of("lua"),
            LuaLexerAdapter::new,
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("string.raw"),
                    Scope.of("string.escape"),
                    Scope.of("comment"),
                    Scope.of("comment"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage Python (lexeur généré, chaînes triples et f-chaînes). */
    public static final LanguageSyntax PYTHON = new LanguageSyntax(
            "Python", List.of("py", "pyw"),
            PythonLexerAdapter::new,
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("string.raw"),
                    Scope.of("string.escape"),
                    Scope.of("comment"),
                    null,
                    null,
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage JavaScript (lexeur généré, gabarits et littéraux regex). */
    public static final LanguageSyntax JAVASCRIPT = new LanguageSyntax(
            "JavaScript", List.of("js", "mjs"),
            JavascriptLexerAdapter::new,
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("string.template"),
                    Scope.of("string.escape"),
                    Scope.of("comment"),
                    Scope.of("comment"),
                    Scope.of("string.regexp"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage TypeScript (le lexeur JavaScript armé des mots-clés
     * propres : les gabarits, les regex et les types s'y lisent.
     * Approximations documentées : les mots contextuels (type, is,
     * module) demeurent non teintés — « .type » y reste une propriété
     * — et les modificateurs (public, as…) se teintent aussi dans un
     * fichier JavaScript). */
    public static final LanguageSyntax TYPESCRIPT = new LanguageSyntax(
            "TypeScript", List.of("ts", "mts", "cts"),
            JavascriptLexerAdapter::new,
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("string.template"),
                    Scope.of("string.escape"),
                    Scope.of("comment"),
                    Scope.of("comment"),
                    Scope.of("string.regexp"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage HTML (lexeur généré, balises et attributs). */
    public static final LanguageSyntax HTML = new LanguageSyntax(
            "HTML", List.of("html", "htm"),
            () -> new FlexLexerAdapter(
                    () -> new HtmlLexer(new StringReader(""))),
            new Scope[] {
                    null,
                    Scope.of("punct"),
                    Scope.of("tag"),
                    Scope.of("string"),
                    Scope.of("comment"),
                    null,
                    Scope.of("comment"),
                    Scope.of("entity"),
                    null,
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Langage CSS (lexeur généré, sélecteurs, déclarations, valeurs). */
    public static final LanguageSyntax CSS = new LanguageSyntax(
            "CSS", List.of("css"),
            () -> new FlexLexerAdapter(
                    () -> new CssLexer(new StringReader(""))),
            new Scope[] {
                    null,
                    Scope.of("keyword"),
                    null,
                    Scope.of("number"),
                    Scope.of("string"),
                    Scope.of("comment"),
                    Scope.of("operator"),
                    Scope.of("punct"),
                    Scope.of("key"),
                    Scope.of("entity"),
                    Scope.of("number"),
                    null
            },
            LanguageSyntax.initialStateOnly());

    /** Profil SQL de la famille générique. */
    public static final LexerProfile SQL_PROFILE = new LexerProfile(
            "SQL",
            List.of("--"),
            "/*",
            "*/",
            List.of("''"),
            (char) 0,
            Set.of("select", "from", "where", "and", "or", "not", "insert",
                    "into", "values", "update", "set", "delete", "create",
                    "table", "drop", "alter", "join", "left", "right",
                    "inner", "outer", "on", "as", "order", "by", "group",
                    "having", "limit", "offset", "distinct", "null",
                    "true", "false", "count", "sum", "avg", "min", "max",
                    "primary", "key", "foreign", "references", "index",
                    "view", "if", "exists", "case", "when", "then",
                    "else", "end", "begin", "commit", "rollback",
                    "with", "union", "all", "between", "like", "in",
                    "is", "asc", "desc"),
            false);

    /** Langage SQL (famille générique). */
    public static final LanguageSyntax SQL = new LanguageSyntax(
            "SQL", List.of("sql"),
            () -> new GenericLexer(SQL_PROFILE),
            // la table de la famille, partagée avec les profils ci-dessous
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil neutre de la famille générique : ni commentaire, ni
     * chaîne, ni mot-clé — la frappe se lit sans couleur (la demande
     * P2 du filet de l'hôte : l'hôte n'y bricole plus son profil
     * vide pour le texte, le Markdown, l'HTML sans leur langue). */
    public static final LexerProfile PLAIN_PROFILE = new LexerProfile(
            "Texte",
            List.of(),
            null,
            null,
            List.of(),
            (char) 0,
            Set.of(),
            true);

    /** Langage NEUTRE : rien ne se colore (le texte, le journal, le
     * fichier sans langue — l'hôte y pose le sien quand le langage
     * manque). */
    public static final LanguageSyntax PLAIN = new LanguageSyntax(
            "Texte", List.of("txt", "text", "log"),
            () -> new GenericLexer(PLAIN_PROFILE),
            new Scope[] {
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            },
            LanguageSyntax.initialStateOnly());

    // ------------------------------------------------- la longue traîne
    // Les profils qui suivent arment la famille générique : de la
    // donnée, pas du code — commentaires, chaînes, mots-clés. Le
    // lexeur générique y lit sans description dédiée ni génération ;
    // les approximations (les échappements d'une paire, les mots
    // contextuels) se notent par profil.

    /** Profil C de la famille générique (C89 + stdbool). */
    public static final LexerProfile C_PROFILE = new LexerProfile(
            "C",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\"", "''"),
            '\\',
            Set.of("auto", "break", "case", "char", "const", "continue",
                    "default", "do", "double", "else", "enum", "extern",
                    "float", "for", "goto", "if", "int", "long",
                    "register", "return", "short", "signed", "sizeof",
                    "static", "struct", "switch", "typedef", "union",
                    "unsigned", "void", "volatile", "while",
                    "bool", "true", "false"),
            true);

    /** Langage C (famille générique). */
    public static final LanguageSyntax C = new LanguageSyntax(
            "C", List.of("c", "h"),
            () -> new GenericLexer(C_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil C++ de la famille générique (C + les mots du C++ usuel). */
    public static final LexerProfile CPP_PROFILE = new LexerProfile(
            "C++",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\"", "''"),
            '\\',
            Set.of("alignas", "alignof", "asm", "auto", "bool", "break",
                    "case", "catch", "char", "char16_t", "char32_t",
                    "char8_t", "class", "concept", "const", "const_cast",
                    "constexpr", "consteval", "constinit", "continue",
                    "decltype", "default", "delete", "do", "double",
                    "dynamic_cast", "else", "enum", "explicit", "export",
                    "extern", "false", "float", "for", "friend", "goto",
                    "if", "inline", "int", "long", "mutable", "namespace",
                    "new", "noexcept", "nullptr", "operator", "private",
                    "protected", "public", "register", "reinterpret_cast",
                    "requires", "return", "short", "signed", "sizeof",
                    "static", "static_assert", "static_cast", "struct",
                    "switch", "template", "this", "thread_local", "throw",
                    "true", "try", "typedef", "typeid", "typename",
                    "union", "unsigned", "using", "virtual", "void",
                    "volatile", "wchar_t", "while"),
            true);

    /** Langage C++ (famille générique). */
    public static final LanguageSyntax CPP = new LanguageSyntax(
            "C++", List.of("cpp", "cc", "cxx", "hpp", "hh", "hxx"),
            () -> new GenericLexer(CPP_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil C# de la famille générique (les chaînes textuelles @
     * « ... » y vivent comme des chaînes droites — approximation). */
    public static final LexerProfile CSHARP_PROFILE = new LexerProfile(
            "C#",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\"", "''"),
            '\\',
            Set.of("abstract", "as", "async", "await", "base", "bool",
                    "break", "byte", "case", "catch", "char", "checked",
                    "class", "const", "continue", "decimal", "default",
                    "delegate", "do", "double", "else", "enum", "event",
                    "explicit", "extern", "false", "finally", "fixed",
                    "float", "for", "foreach", "get", "goto", "if",
                    "implicit", "in", "init", "int", "interface",
                    "internal", "is", "lock", "long", "namespace", "new",
                    "null", "object", "operator", "out", "override",
                    "params", "partial", "private", "protected", "public",
                    "readonly", "record", "ref", "return", "sbyte",
                    "sealed", "set", "short", "sizeof", "stackalloc",
                    "static", "string", "struct", "switch", "this",
                    "throw", "true", "try", "typeof", "uint", "ulong",
                    "unchecked", "unsafe", "ushort", "using", "var",
                    "virtual", "void", "volatile", "when", "where",
                    "while", "yield"),
            true);

    /** Langage C# (famille générique). */
    public static final LanguageSyntax CSHARP = new LanguageSyntax(
            "C#", List.of("cs"),
            () -> new GenericLexer(CSHARP_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil Go de la famille générique (les chaînes brutes ` ... `
     * y vivent comme des chaînes droites — approximation). */
    public static final LexerProfile GO_PROFILE = new LexerProfile(
            "Go",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\"", "``"),
            '\\',
            Set.of("break", "case", "chan", "const", "continue",
                    "default", "defer", "else", "fallthrough", "for",
                    "func", "go", "goto", "if", "import", "interface",
                    "iota", "map", "nil", "package", "range", "return",
                    "select", "struct", "switch", "true", "false",
                    "type", "var"),
            true);

    /** Langage Go (famille générique). */
    public static final LanguageSyntax GO = new LanguageSyntax(
            "Go", List.of("go"),
            () -> new GenericLexer(GO_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil Rust de la famille générique (le littéral de caractère
     * 'x' vit comme une chaîne ; la durée de vie 'a s'y lit pareil —
     * approximation). */
    public static final LexerProfile RUST_PROFILE = new LexerProfile(
            "Rust",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\"", "''"),
            '\\',
            Set.of("as", "async", "await", "break", "const", "continue",
                    "crate", "dyn", "else", "enum", "extern", "false",
                    "fn", "for", "if", "impl", "in", "let", "loop",
                    "match", "mod", "move", "mut", "pub", "ref",
                    "return", "self", "Self", "static", "struct",
                    "super", "trait", "true", "type", "unsafe", "use",
                    "where", "while"),
            true);

    /** Langage Rust (famille générique). */
    public static final LanguageSyntax RUST = new LanguageSyntax(
            "Rust", List.of("rs"),
            () -> new GenericLexer(RUST_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil Swift de la famille générique. */
    public static final LexerProfile SWIFT_PROFILE = new LexerProfile(
            "Swift",
            List.of("//"),
            "/*",
            "*/",
            List.of("\"\""),
            '\\',
            Set.of("actor", "any", "as", "associatedtype", "async",
                    "await", "break", "case", "catch", "class",
                    "continue", "default", "defer", "deinit", "didSet",
                    "do", "dynamic", "else", "enum", "extension",
                    "fallthrough", "false", "final", "for", "func",
                    "get", "guard", "if", "import", "in", "indirect",
                    "init", "inout", "internal", "is", "lazy", "let",
                    "mutating", "nil", "open", "operator", "override",
                    "private", "protocol", "public", "repeat",
                    "required", "rethrows", "return", "self", "set",
                    "some", "static", "struct", "subscript", "super",
                    "switch", "throw", "throws", "true", "try",
                    "typealias", "unowned", "var", "weak", "where",
                    "while", "willSet"),
            true);

    /** Langage Swift (famille générique). */
    public static final LanguageSyntax SWIFT = new LanguageSyntax(
            "Swift", List.of("swift"),
            () -> new GenericLexer(SWIFT_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil PHP de la famille générique (mots-clés insensibles à la
     * casse — « FUNCTION » y est un mot-clé comme « function »). */
    public static final LexerProfile PHP_PROFILE = new LexerProfile(
            "PHP",
            List.of("//", "#"),
            "/*",
            "*/",
            List.of("\"\"", "''"),
            '\\',
            Set.of("abstract", "and", "array", "as", "bool", "break",
                    "callable", "case", "catch", "class", "clone",
                    "const", "continue", "declare", "default", "do",
                    "echo", "else", "elseif", "empty", "enddeclare",
                    "endfor", "endforeach", "endif", "endswitch",
                    "endwhile", "enum", "extends", "false", "final",
                    "finally", "float", "fn", "for", "foreach",
                    "function", "global", "goto", "if", "implements",
                    "include", "include_once", "instanceof",
                    "insteadof", "interface", "int", "isset", "list",
                    "match", "namespace", "new", "null", "or", "print",
                    "private", "protected", "public", "readonly",
                    "require", "require_once", "return", "static",
                    "string", "switch", "throw", "trait", "true", "try",
                    "unset", "use", "var", "while", "xor", "yield"),
            false);

    /** Langage PHP (famille générique). */
    public static final LanguageSyntax PHP = new LanguageSyntax(
            "PHP", List.of("php"),
            () -> new GenericLexer(PHP_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil Ruby de la famille générique (les blocs =begin/=end ne
     * s'y ouvrent pas — pas de préfixe de bloc en tête de ligne). */
    public static final LexerProfile RUBY_PROFILE = new LexerProfile(
            "Ruby",
            List.of("#"),
            null,
            null,
            List.of("\"\"", "''"),
            '\\',
            Set.of("alias", "and", "attr_accessor", "attr_reader",
                    "attr_writer", "begin", "break", "case", "class",
                    "def", "do", "else", "elsif", "end", "ensure",
                    "false", "for", "if", "in", "module", "next", "nil",
                    "not", "or", "redo", "rescue", "retry", "require",
                    "require_relative", "return", "self", "super",
                    "then", "true", "undef", "unless", "until", "when",
                    "while", "yield"),
            true);

    /** Langage Ruby (famille générique). */
    public static final LanguageSyntax RUBY = new LanguageSyntax(
            "Ruby", List.of("rb", "ruby", "rake"),
            () -> new GenericLexer(RUBY_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil Shell de la famille générique (aucun échappement de
     * chaîne — le « \\ » du Shell y vit comme un caractère —
     * approximation). */
    public static final LexerProfile SHELL_PROFILE = new LexerProfile(
            "Shell",
            List.of("#"),
            null,
            null,
            List.of("\"\"", "''"),
            (char) 0,
            Set.of("alias", "case", "coproc", "do", "done", "echo",
                    "elif", "else", "esac", "exit", "export", "fi",
                    "for", "function", "if", "in", "local", "read",
                    "readonly", "return", "select", "set", "shift",
                    "source", "then", "trap", "unset", "until",
                    "while"),
            true);

    /** Langage Shell (famille générique). */
    public static final LanguageSyntax SHELL = new LanguageSyntax(
            "Shell", List.of("sh", "bash", "zsh"),
            () -> new GenericLexer(SHELL_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil YAML de la famille générique (booléens insensibles à la
     * casse — « True » y est un booléen comme « true »). */
    public static final LexerProfile YAML_PROFILE = new LexerProfile(
            "YAML",
            List.of("#"),
            null,
            null,
            List.of("\"\"", "''"),
            (char) 0,
            Set.of("true", "false", "null", "yes", "no", "on", "off"),
            false);

    /** Langage YAML (famille générique). */
    public static final LanguageSyntax YAML = new LanguageSyntax(
            "YAML", List.of("yaml", "yml"),
            () -> new GenericLexer(YAML_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil TOML de la famille générique. */
    public static final LexerProfile TOML_PROFILE = new LexerProfile(
            "TOML",
            List.of("#"),
            null,
            null,
            List.of("\"\"", "''"),
            (char) 0,
            Set.of("true", "false"),
            true);

    /** Langage TOML (famille générique). */
    public static final LanguageSyntax TOML = new LanguageSyntax(
            "TOML", List.of("toml"),
            () -> new GenericLexer(TOML_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    /** Profil INI de la famille générique (« ; » et « # » y ouvrent
     * un commentaire — les deux usages). */
    public static final LexerProfile INI_PROFILE = new LexerProfile(
            "INI",
            List.of(";", "#"),
            null,
            null,
            List.of("\"\""),
            (char) 0,
            Set.of(),
            true);

    /** Langage INI (famille générique). */
    public static final LanguageSyntax INI = new LanguageSyntax(
            "INI", List.of("ini", "properties", "conf", "cfg"),
            () -> new GenericLexer(INI_PROFILE),
            GenericLexer.FAMILY_SCOPES,
            LanguageSyntax.initialStateOnly());

    private Languages() {
    }

    /**
     * Le langage servi pour l'extension d'un nom de fichier, parmi les
     * langages livrés. L'ordre y décide des extensions partagées : « h »
     * sert le C avant le C++, « mjs » le JavaScript avant que « mts »
     * ne serve le TypeScript.
     *
     * <p>LA FRONTIÈRE (chantier 160, le terrain du jour trois : «
     * l'ouverture d'un type de fichier non supporté crashe ») : une
     * extension inconnue sert la famille NEUTRE ({@link #PLAIN}),
     * JAMAIS {@code null} — la recette de la référence (sora-editor :
     * la langue introuvable devient l'EmptyLanguage, le fichier
     * s'ouvre sans couleur plutôt que de tuer l'application). Un
     * hôte qui veut DISTINGUER l'inconnu teste
     * {@code byFileName(name) == PLAIN} ou tient sa propre table.</p>
     *
     * @param fileName nom de fichier, jamais {@code null}
     * @return le descripteur du langage, {@link #PLAIN} si aucun ne
     *         sert cette extension — jamais {@code null}
     */
    public static LanguageSyntax byFileName(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? name : name.substring(dot + 1);
        for (LanguageSyntax candidate : new LanguageSyntax[] {
                JAVA, XML, JSON, KOTLIN, LUA, PYTHON, JAVASCRIPT,
                TYPESCRIPT, HTML, CSS, SQL, C, CPP, CSHARP, GO, RUST,
                SWIFT, PHP, RUBY, SHELL, YAML, TOML, INI, PLAIN}) {
            if (candidate.servesExtension(extension)) {
                return candidate;
            }
        }
        return PLAIN;
    }
}
