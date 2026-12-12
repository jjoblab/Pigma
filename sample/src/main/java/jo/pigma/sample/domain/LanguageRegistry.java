package jo.pigma.sample.domain;

import jo.pigma.sample.DemoTexts;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;

/**
 * LE REGISTRE DES LANGAGES de la démonstration (phase 1 de la
 * refonte — l'écran tenait ses tables de correspondance en champs
 * privés) : le nom d'un document de démonstration y dit son LANGAGE
 * de coloration, son IDENTIFIANT de protocole LSP, l'URI STABLE de
 * son document (le serveur n'y voit jamais le contenu d'un onglet
 * sous l'URI d'un autre) et son TEXTE de démonstration.
 *
 * <p>Une seule source de vérité pour l'écran et pour l'espace de
 * travail ; le texte de démonstration vit aujourd'hui chez
 * {@link DemoTexts} (les projets d'exemple de la phase 2 y
 * prendront la place — le registre ne changera pas).</p>
 */
public final class LanguageRegistry {

    /**
     * Le langage de coloration d'un nom de document de démonstration.
     *
     * @param name le nom ("Java", "XML", "JSON", "Kotlin", "Lua", "SQL",
     *             ou la clef du cycle en capitales)
     * @return le langage correspondant, Java par défaut
     */
    public LanguageSyntax languageOf(String name) {
        switch (name) {
            case "XML":
            case "xml":
                return Languages.XML;
            case "JSON":
                return Languages.JSON;
            case "Kotlin":
            case "KOTLIN":
                return Languages.KOTLIN;
            case "Lua":
            case "LUA":
                return Languages.LUA;
            case "Python":
                return Languages.PYTHON;
            case "JavaScript":
                return Languages.JAVASCRIPT;
            case "TypeScript":
                return Languages.TYPESCRIPT;
            case "HTML":
                return Languages.HTML;
            case "CSS":
                return Languages.CSS;
            case "SQL":
                return Languages.SQL;
            case "Texte":
            case "TEXTE":
                return Languages.PLAIN;
            default:
                return Languages.JAVA;
        }
    }

    /**
     * L'identifiant de langage au protocole d'un document (le didOpen
     * l'emporte — le serveur y sait quel langage il lit).
     *
     * @param name le nom du document
     * @return l'identifiant du langage
     */
    public String languageIdOf(String name) {
        return switch (name) {
            case "XML" -> "xml";
            case "HTML" -> "html";
            case "CSS" -> "css";
            case "JSON" -> "json";
            case "Kotlin" -> "kotlin";
            case "Lua" -> "lua";
            case "Python" -> "python";
            case "JavaScript" -> "javascript";
            case "TypeScript" -> "typescript";
            case "SQL" -> "sql";
            default -> "java";
        };
    }

    /**
     * L'URI du document d'un onglet (le protocole y route : chaque
     * onglet est son document, le serveur ne voit jamais le contenu
     * d'un onglet sous l'URI d'un autre).
     *
     * @param name le nom du document
     * @return l'URI du document
     */
    public String uriOf(String name) {
        return "file:///demo." + extensionOf(name);
    }

    /**
     * Le texte de démonstration d'un langage.
     *
     * @param name le nom du document
     * @return le texte de démonstration
     */
    public String textOf(String name) {
        switch (name) {
            case "XML":
                return DemoTexts.XML;
            case "JSON":
                return DemoTexts.JSON;
            case "Kotlin":
                return DemoTexts.KOTLIN;
            case "Lua":
                return DemoTexts.LUA;
            case "Python":
                return DemoTexts.PYTHON;
            case "JavaScript":
                return DemoTexts.JAVASCRIPT;
            case "TypeScript":
                return DemoTexts.TYPESCRIPT;
            case "HTML":
                return DemoTexts.HTML;
            case "CSS":
                return DemoTexts.CSS;
            case "SQL":
                return DemoTexts.SQL;
            case "Tests":
                return DemoTexts.TESTS;
            default:
                return DemoTexts.JAVA;
        }
    }

    /**
     * Le LANGAGE d'un nom de fichier (phase 2 : un document externe
     * — un dossier SAF — porte son langage à son extension).
     *
     * <p>LA FRONTIÈRE (chantier 160) : l'inconnu sert la famille
     * NEUTRE — plus jamais Java par défaut (la coloration absurde
     * du terrain : un « .png » s'ouvrait en Java).</p>
     *
     * @param fileName le nom du fichier (Java.java, script.lua…)
     * @return le langage du fichier, la famille neutre par défaut
     */
    public LanguageSyntax languageOfFileName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1);
        return languageOf(tabNameOfExtension(extension));
    }

    /**
     * Le nom d'onglet d'une extension (l'inverse du nom de fichier —
     * les dossiers SAF s'y ouvrent).
     *
     * <p>LA FRONTIÈRE (chantier 160) : l'inconnu devient « Texte » —
     * la famille neutre, plus jamais « Java » (la coloration absurde
     * du terrain).</p>
     *
     * @param extension l'extension du fichier
     * @return le nom d'onglet du langage, « Texte » par défaut
     */
    public String tabNameOfExtension(String extension) {
        return switch (extension.toLowerCase(java.util.Locale.ROOT)) {
            case "xml" -> "XML";
            case "html" -> "HTML";
            case "css" -> "CSS";
            case "json" -> "JSON";
            case "kt" -> "Kotlin";
            case "lua" -> "Lua";
            case "py" -> "Python";
            case "js" -> "JavaScript";
            case "ts" -> "TypeScript";
            case "sql" -> "SQL";
            default -> "Texte";
        };
    }

    /**
     * LE NOM D'ONGLET D'UNE URI du protocole (phase 3 : l'aller-à la
     * définition d'un serveur peut viser UN AUTRE document — l'hôte
     * y ouvre l'onglet du document cible). L'URI du projet porte
     * l'extension du langage ({@code file:///demo.xml} → XML) ; une
     * URI inconnue rend null (le document d'ailleurs ne fait pas du
     * projet).
     *
     * @param uri l'URI du document visé
     * @return le nom d'onglet du document, null si l'URI ne fait pas
     *         du projet
     */
    public String tabNameOfUri(String uri) {
        if (uri == null) {
            return null;
        }
        String fileName = uri.substring(uri.lastIndexOf('/') + 1);
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return null;
        }
        String extension = fileName.substring(dot + 1);
        String name = strictTabNameOfExtension(extension);
        return name;
    }

    /**
     * Le nom d'onglet STRICT d'une extension (null : l'extension ne
     * fait pas des langages de la démonstration).
     */
    private String strictTabNameOfExtension(String extension) {
        return switch (extension.toLowerCase(java.util.Locale.ROOT)) {
            case "java" -> "Java";
            case "xml" -> "XML";
            case "html" -> "HTML";
            case "css" -> "CSS";
            case "json" -> "JSON";
            case "kt" -> "Kotlin";
            case "lua" -> "Lua";
            case "py" -> "Python";
            case "js" -> "JavaScript";
            case "ts" -> "TypeScript";
            case "sql" -> "SQL";
            default -> null;
        };
    }

    /**
     * Le NOM DE FICHIER du document d'un onglet (phase 2 : le
     * document devient un vrai fichier de l'espace privé — le nom
     * lisible porte l'extension du langage).
     *
     * @param name le nom du document
     * @return le nom de fichier (Java.java, XML.xml…)
     */
    public String fileNameOf(String name) {
        return name + "." + extensionOf(name);
    }

    /** L'extension de fichier du langage d'un nom de document. */
    private String extensionOf(String name) {
        return switch (name) {
            case "XML" -> "xml";
            case "HTML" -> "html";
            case "CSS" -> "css";
            case "JSON" -> "json";
            case "Kotlin" -> "kt";
            case "Lua" -> "lua";
            case "Python" -> "py";
            case "JavaScript" -> "js";
            case "TypeScript" -> "ts";
            case "SQL" -> "sql";
            case "Texte" -> "txt";
            default -> "java";
        };
    }
}
