package jo.pigma.sample;

/**
 * Textes de démonstration par langage : chacun exerce les formes de
 * jeton de son lexeur (mots, chaînes, nombres, commentaires, balises,
 * clés) et reste assez court pour lire la coloration d'un coup d'œil.
 * Le gros fichier, généré, sert la fenêtre paresseuse : seule la
 * partie visible se paie à l'ouverture.
 */
public final class DemoTexts {

    /** Démonstration Java : mots-clés, javadoc, bloc, chaînes, nombres. */
    public static final String JAVA = """
            package exemple;

            /**
             * Calcule le total pondéré d'un lot.
             */
            public final class Lot {
                // constantes de pondération
                private static final double SEUIL = 0.125e-3;
                private static final int MAX = 0x1F_FF;

                static double total(int graine, int taille) {
                    if (graine > MAX && taille != -1) {
                        return graine * taille * SEUIL;
                    }
                    return (double) graine / taille;
                }
            }
            """;

    /** Démonstration Tests : les annotations de test, la flèche d'exécution à la gouttière. */
    public static final String TESTS = """
            package exemple;

            import org.junit.jupiter.api.Test;
            import org.junit.jupiter.api.RepeatedTest;

            import static org.junit.jupiter.api.Assertions.assertEquals;

            /**
             * Les essais du lot (la flèche d'exécution vit à la
             * gouttière, à la ligne de l'annotation).
             */
            public final class LotTest {
                @Test
                void leTotalSuitLaTaille() {
                    assertEquals(2.0, Lot.total(4, 2));
                }

                @Test
                void leTotalPlafonne() {
                    assertEquals(0.5, Lot.total(4, 4));
                }

                @RepeatedTest(3)
                void leTotalRepete() {
                    assertEquals(1.0, Lot.total(2, 2));
                }
            }
            """;

    /** Démonstration XML : commentaire, CDATA, entités, attributs. */
    public static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- configuration de démonstration -->
            <config id="demo" version="2">
                <owner name="Pigma" role="editor"/>
                <limites min="0" max="1000000" ratio="0.5"/>
                <entites code="&#169;" hex="&#x263A;"/>
                <mesures consolidation="vrai"
                         unite="ko">
                    12, 34, 56
                </mesures>
                <brut><![CDATA[donnée brute <non> interprétée]]></brut>
            </config>
            """;

    /** Démonstration JSON : clés, chaînes, nombres, littéraux. */
    public static final String JSON = """
            {
              "fichier": "démonstration du moteur",
              "version": 3,
              "actif": true,
              "cache": null,
              "nombres": [0, 42, -7, 3.5, 2.5e-8],
              "textes": ["simple", "échappé \\" et \\\\", "unicode \\u263A"],
              "imbrication": {
                "cle": "valeur",
                "liste": [1, 2, 3]
              }
            }
            """;

    /** Démonstration TypeScript : les mots propres du langage (le
     * lexeur JavaScript armé), les gabarits, les regex, les types. */
    public static final String TYPESCRIPT = """
            declare namespace Comptes {
                interface Entree {
                    readonly id: number;
                    nom: string;
                    etiquettes?: string[];
                }

                enum Etat {
                    Ouvert,
                    Ferme
                }
            }

            abstract class Registre<T extends object> implements Iterable<T> {
                protected entrees: Map<string, T> = new Map();

                abstract filtre(entree: T): boolean;

                compte(cle: string): number {
                    const motif = /[\\s,]+/g;
                    return `entree : ${cle} (${this.entrees.size})`.split(motif).length;
                }
            }

            const etat = Comptes.Etat.Ferme as number satisfies number;
            """;

    /** Démonstration SQL : mots-clés sans casse, commentaires, chaîne. */
    public static final String SQL = """
            -- requête de démonstration (famille générique)
            SELECT nom, age, poids
            FROM usagers
            WHERE age BETWEEN 18 AND 99
              AND actif = true
            ORDER BY nom DESC;

            /* un commentaire
               de plusieurs lignes */
            SELECT COUNT(*) AS total FROM 'commandes';
            """;

    /**
     * Démonstration Kotlin : gabarits de chaîne (le traversant
     * multi-lignes compris, pile de contextes à l'appui), chaîne brute,
     * commentaire imbriqué, formes de nombres.
     */
    public static final String KOTLIN = """
            package exemple

            data class Lot(val graine: Int, val taille: Int = 1) {
                /* imbriqué : /* interne */ la suite */
                val poids = if (graine > 0x1F_FF) graine * 0.125e-3 else 0.5f

                fun total(marge: Double = 0.0) = (poids - marge).coerceAtLeast(0.0)

                fun template(n: Int): String {
                    val simple = "graine $graine sur $taille"
                    val imbrique = "total ${total()} pour ${"n = $n"} chars"
                    return "$simple ; $imbrique"
                }

                fun brut(n: Int): String = \"\"\"
                    Lot(graine=$graine) {
                        template = ${template(n).length} chars
                        ${if (n in 1..9) "petit" else "grand"}
                    }
                \"\"\".trimIndent()
            }

            fun main() {
                val lot = Lot(graine = 12)
                println(lot.template(3))
                println(lot.brut(3))
            }
            """;


    /**
     * Démonstration Lua : mots-clés, chaînes des deux guillemets,
     * longue chaîne et longue commentaire à niveaux, nombres hexa et
     * flottants, bit à bit et division entière — le texte de travail
     * du serveur LSP Lua du sample.
     */
    public static final String LUA = """
            -- Compteur de caisse : démonstration Lua.
            local caisse = {}
            local seuil = 1e3
            local marge = 3.5e-2
            local hexa = 0x1p4

            --[==[ Longue commentaire à niveau 2 :
            ]] et ]=] n'y ferment rien. ]==]

            function caisse.ajouter(valeur)
              caisse.total = (caisse.total or 0) + valeur
              if caisse.total > seuil then
                caisse.total = seuil
              end
              return caisse.total
            end

            local notice = [[
            Première ligne de la notice.
            Deuxième ligne : les échappes n'y vivent pas.]]

            for i = 1, 10 do
              local pair = i // 2
              local bas = i & 0x3
              if i % 2 ~= 0 then
                goto continue
              end
              print('pair ' .. tostring(pair), "bas " .. tostring(bas))
              ::continue::
            end

            return setmetatable(caisse, {
              __index = function(table, cle)
                return "manquant : " .. tostring(cle)
              end,
            })
            """;

    public static final String PYTHON = """
            # Panier d'achats : démonstration Python.
            import re

            class Panier:
                \"\"\"Le panier porte ses lignes et leur poids.\"\"\"

                SEUIL = 0b1010_1100

                def __init__(self, nom):
                    self.nom = nom
                    self._lignes = {}

                def ajoute(self, cle: str, poids: float = 1.0) -> bool:
                    if (n := len(cle)) > 3 and cle not in self._lignes:
                        self._lignes[cle] = poids
                        return True
                    raise ValueError(f'la ligne {cle!r} dépasse {n} caractères')

                def notice(self, cle: str) -> str:
                    # le f-gabarit ouvre une expression, l'expression se lexe comme du code
                    return (f"la {cle} pèse {self._lignes.get(cle, 0):>{len(cle) + 2}} "
                            f"sur {sum(self._lignes.values()):.2f} au total")

                def brut(self):
                    motif = re.compile(r"\\d+\\.\\d*")
                    octets = b"brut"
                    triple = '''la notice
            traverse les lignes'''
                    return f'''{motif.pattern} et {octets!r} et {triple}'''

                def __iter__(self):
                    for cle, poids in sorted(self._lignes.items()):
                        yield cle, poids
            """;

    public static final String JAVASCRIPT = """
            // Panier d'achats : démonstration JavaScript.
            const MOTIF = /^[a-z]+[-_]\\d{2,}$/gi;

            export class Panier extends Base {
              #lignes = new Map();

              constructor(nom) {
                super(nom);
              }

              ajoute(cle, poids = 1.0) {
                if (!MOTIF.test(cle) || this.#lignes.has(cle)) {
                  return false;
                }
                this.#lignes.set(cle, poids);
                return true;
              }

              notice(nom) {
                const modele = `${nom} porte ${this.#lignes.size} ligne(s) :
            ${[...this.#lignes.keys()].join(", ")} — et ${`encore ${nom}`}`;
                let total = 0n;
                for (const poids of this.#lignes.values()) total += poids;
                return modele ?? `${total}`;
              }

              division(a, b) {
                return a / b;
              }
            }
            """;

    public static final String HTML = """
            <!DOCTYPE html>
            <!-- La page du panier : la démo traverse les lignes. -->
            <html lang="fr">
            <head>
              <meta charset="utf-8">
              <title>Panier &amp; Caisse</title>
              <link rel="stylesheet" href="panier.css">
            </head>
            <body class="page" data-role="main">
              <h1 id="titre">Le panier</h1>
              <input type="text" name="ligne" value="pommes" disabled>
              <button type="button" onclick="ajoute()">Ajouter &nbsp;&mdash; 2&nbsp;&euro;</button>
              <my-panier data-open />
            </body>
            </html>
            """;

    public static final String CSS = """
            /* La feuille du panier : la démo traverse les lignes. */
            @import url("base.css");

            :root {
              --marge: 1.5rem;
              --accent: #0af;
            }

            .page, .panier {
              margin: 0 auto;
              padding: calc(var(--marge) * 2) 0;
              max-width: 48em;
            }

            #titre::after {
              content: " :";
              color: #ff5733;
            }

            a:hover, a:focus {
              text-decoration: underline dotted;
            }

            @media screen and (min-width: 600px) {
              .page .colonne {
                display: grid;
                gap: 0.75rem 1rem;
              }
            }
            """;

    /**
     * Gros fichier Java de démonstration, généré : environ deux mille
     * lignes, une ligne monstre au milieu (hors plafond moteur de
     * coloration, dessin coupé) — la fenêtre visible seule se paie à
     * l'ouverture, le remplissage suit par tranches.
     *
     * @return le texte du gros fichier, jamais {@code null}
     */
    public static String bigFile() {
        StringBuilder text = new StringBuilder();
        text.append("// Gros fichier de demonstration : seule la fenetre visible se paie a l'ouverture.\n");
        for (int block = 0; block < 111; block++) {
            text.append("/* Bloc ").append(block)
                    .append(" : le remplissage suit en arriere-plan, par tranches. */\n");
            text.append("package bloc").append(block).append(";\n\n");
            text.append("/** Calculs du bloc ").append(block).append(". */\n");
            text.append("public final class Bloc").append(block).append(" {\n");
            text.append("    private static final double SEUIL = 0.125e-3;\n");
            text.append("    private static final int MAX = 0x1F_FF;\n\n");
            text.append("    static double total(int graine, int taille) {\n");
            text.append("        if (graine > MAX && taille != -1) {\n");
            text.append("            return graine * taille * SEUIL;\n");
            text.append("        }\n");
            text.append("        return (double) graine / taille;\n");
            text.append("    }\n");
            text.append("}\n\n");
            if (block == 2) {
                text.append("// ligne monstre : non coloree au-dela du plafond moteur, dessin coupe\n");
                text.append("// ").append("x".repeat(25_000)).append('\n');
            }
        }
        return text.toString();
    }

    /**
     * Le fichier hors normes du plan : 52 000 lignes, plus de 2,5
     * millions de caractères — le mode gros fichier s'y active (L1 y
     * reste, la fenêtre se paie, le fond remplit par tranches). Le
     * texte se génère au premier appel puis se cache : le bouton ne
     * paie la construction qu'une fois.
     *
     * @return le texte de 52 000 lignes environ
     */
    public static synchronized String hugeFile() {
        return hugeFile("JAVA");
    }

    /**
     * Le fichier hors normes pour chaque langage (la consolidation) :
     * le bloc propre au langage répété jusqu'à 52 000 lignes — la
     * fenêtre, les tranches et le mode gros fichier s'y éprouvent sur
     * chacun. Chaque texte se génère au premier appel puis se cache.
     *
     * @param language la clef du langage : "JAVA", "XML", "JSON",
     *                 "KOTLIN", "LUA" ou "SQL"
     * @return le texte de 52 000 lignes environ
     */
    public static synchronized String hugeFile(String language) {
        String cached = hugeFileCaches.get(language);
        if (cached != null) {
            return cached;
        }
        String block;
        String header;
        switch (language) {
            case "LUA":
                header = "-- Fichier hors normes : 52 000 lignes, mode gros fichier.\n\n";
                block = "--[==[ Bloc 0 : longue commentaire a niveau 2. ]==]\n"
                        + "local bloc_0 = {\n"
                        + "  seuil = 0.125e-3,\n"
                        + "  max = 0x1FFF,\n"
                        + "  graine = 12,\n"
                        + "  taille = 24,\n"
                        + "}\n\n"
                        + "function bloc_0.total()\n"
                        + "  local calcule = bloc_0.graine * bloc_0.taille\n"
                        + "  if calcule > bloc_0.max then\n"
                        + "    calcule = calcule // 2\n"
                        + "  end\n"
                        + "  return calcule\n"
                        + "end\n\n"
                        + "local notice_0 = [[\n"
                        + "Longue chaine du bloc 0 : elle traverse les lignes.\n"
                        +"]]\n\n";
                break;
            case "XML":
                header = "<!-- Fichier hors normes : 52 000 lignes, mode gros fichier. -->\n\n";
                block = "<!-- Bloc 0. -->\n"
                        + "<bloc numero=\"0\">\n"
                        + "  <seuil unite=\"e-3\">0.125</seuil>\n"
                        + "  <max>8191</max>\n"
                        + "  <total graine=\"12\" taille=\"24\">\n"
                        + "    <calcule>graine * taille * seuil</calcule>\n"
                        + "  </total>\n"
                        + "</bloc>\n\n";
                break;
            case "JSON":
                header = "[\n";
                block = "{\n"
                        + "  \"bloc\": 0,\n"
                        + "  \"seuil\": 0.125e-3,\n"
                        + "  \"max\": 8191,\n"
                        + "  \"graine\": 12,\n"
                        + "  \"taille\": 24,\n"
                        + "  \"calcule\": \"graine * taille * seuil\",\n"
                        + "  \"reparti\": [1, 2, 3, 5, 8],\n"
                        + "  \"actif\": true\n"
                        + "},\n";
                break;
            case "KOTLIN":
                header = "// Fichier hors normes : 52 000 lignes, mode gros fichier.\n\n";
                block = "/* Bloc 0. */\n"
                        + "class G0 {\n"
                        + "    private val seuil = 0.125e-3\n\n"
                        + "    fun total(graine: Int, taille: Int): Double {\n"
                        + "        if (graine > 8191 && taille != -1) {\n"
                        + "            return graine * taille * seuil\n"
                        + "        }\n"
                        + "        return graine.toDouble() / taille\n"
                        + "    }\n"
                        + "}\n\n";
                break;
            case "SQL":
                header = "-- Fichier hors normes : 52 000 lignes, mode gros fichier.\n\n";
                block = "-- Bloc 0.\n"
                        + "CREATE TABLE bloc_0 (\n"
                        + "    id INTEGER PRIMARY KEY,\n"
                        + "    seuil REAL DEFAULT 0.125e-3,\n"
                        + "    graine INTEGER NOT NULL,\n"
                        + "    taille INTEGER NOT NULL,\n"
                        + "    calcule TEXT DEFAULT 'graine * taille'\n"
                        + ");\n\n"
                        + "INSERT INTO bloc_0 (graine, taille) VALUES (12, 24);\n\n";
                break;
            default:
                header = "// Fichier hors normes de demonstration : 52 000 lignes, mode gros fichier.\n"
                        + "// La fenetre visible se paie, le remplissage suit en arriere-plan.\n\n";
                block = "/* Bloc 0. */\n"
                        + "public final class G0 {\n"
                        + "    private static final double SEUIL = 0.125e-3;\n"
                        + "    private static final int MAX = 0x1F_FF;\n\n"
                        + "    static double total(int graine, int taille) {\n"
                        + "        if (graine > MAX && taille != -1) {\n"
                        + "            return graine * taille * SEUIL;\n"
                        + "        }\n"
                        + "        return (double) graine / taille;\n"
                        + "    }\n"
                        + "}\n\n";
                break;
        }
        int blockLines = countNewlines(block);
        int headerLines = countNewlines(header);
        int blocks = (52_000 - headerLines + blockLines - 1) / blockLines;
        StringBuilder text = new StringBuilder(3_000_000);
        text.append(header);
        for (int at = 0; at < blocks; at++) {
            text.append(block.replace("Bloc 0", "Bloc " + at)
                    .replace("G0", "G" + at)
                    .replace("bloc_0", "bloc_" + at)
                    .replace("notice_0", "notice_" + at)
                    .replace("numero=\"0\"", "numero=\"" + at + "\"")
                    .replace("\"bloc\": 0", "\"bloc\": " + at));
        }
        if ("JSON".equals(language)) {
            text.append("]\n");
        }
        String built = text.toString();
        hugeFileCaches.put(language, built);
        return built;
    }

    private static int countNewlines(String text) {
        int count = 0;
        for (int at = 0; at < text.length(); at++) {
            if (text.charAt(at) == '\n') {
                count++;
            }
        }
        return count;
    }

    private static final java.util.Map<String, String> hugeFileCaches =
            new java.util.HashMap<>();

    private DemoTexts() {
    }
}
