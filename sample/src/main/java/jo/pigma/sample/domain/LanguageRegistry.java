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
            default -> "java";
        };
    }
}
