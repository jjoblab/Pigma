package jo.pigma.syntax;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.Test;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextTransaction;
import jo.pigma.core.UndoStack;

import static org.junit.Assert.assertEquals;

/**
 * LE BANC D'ÉQUIVALENCE INCRÉMENTAL/COMPLET : des éditions aléatoires
 * (graines fixes, reproductibles) sur chaque langage du dépôt, en
 * fins de ligne « \n » ET « \r\n » — la coloration qui suit les
 * éditions doit valoir la coloration complète du même texte, jeton
 * par jeton, ligne par ligne. Le relevé y trouvait des écarts après
 * suppression multi-lignes (la convergence se déclarait sur la
 * première ligne de la zone au lieu de la dernière) ; le banc
 * permanent veille sur la régression.
 */
public class SyntaxIncrementalFuzzTest {

    /** Les pièces du corpus (tokens et fragments des dix langages). */
    private static final String[] PIECES = {
        "/*", "*/", "//", "\"", "'", "\"\"\"", "\n", "\n", "\r\n", " ",
        "class A {", "}", "{", "int x = 1;", "foo(", ")",
        "<!--", "-->", "<a href=\"", "\\", "#", "--[[", "]]", "`", "${",
        "/**", "@Override", "0x1F", "1.5e3", "fun ", "val "
    };

    /** Les langages éprouvés avec leurs noms. */
    private static final LanguageSyntax[] LANGUAGES = {
        Languages.JAVA, Languages.KOTLIN, Languages.XML, Languages.JSON,
        Languages.LUA, Languages.PYTHON, Languages.JAVASCRIPT,
        Languages.HTML, Languages.CSS, Languages.SQL
    };

    private static final String[] NAMES = {
        "JAVA", "KOTLIN", "XML", "JSON", "LUA", "PYTHON",
        "JAVASCRIPT", "HTML", "CSS", "SQL"
    };

    /** Le corpus aléatoire d'une graine. */
    private static String random(Random r, int pieces) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pieces; i++) {
            sb.append(PIECES[r.nextInt(PIECES.length)]);
        }
        return sb.toString();
    }

    /** Le portrait des jetons des lignes 0..n-1. */
    private static String portrait(SyntaxDocument document, int lines) {
        StringBuilder sb = new StringBuilder();
        for (int l = 0; l < lines; l++) {
            SyntaxDocument.LineTokens tokens = document.lineTokens(l);
            sb.append(l).append(':');
            for (int i = 0; i < tokens.ends().length; i++) {
                sb.append(tokens.types()[i]).append('@')
                        .append(tokens.ends()[i]).append(',');
            }
            sb.append(' ');
        }
        return sb.toString();
    }

    /**
     * Une graine : le document naît aléatoirement, quinze éditions
     * suivent — chacune remplace une fenêtre courte par un fragment
     * du corpus. Après CHAQUE édition, la coloration incrémentale se
     * compare à la coloration complète du texte courant.
     */
    private List<String> runSeed(int seed, LanguageSyntax language) {
        Random r = new Random(seed);
        List<String> failures = new ArrayList<>();
        TextBuffer buffer = TextBuffer.create(random(r, 25));
        SyntaxDocument incremental = SyntaxDocument.open(buffer, language);
        incremental.advanceLexing(Integer.MAX_VALUE);
        for (int step = 0; step < 15; step++) {
            int length = buffer.length();
            int start = r.nextInt(length + 1);
            int end = start + r.nextInt(Math.min(6, length - start) + 1);
            String inserted = r.nextInt(3) == 0 ? "" : random(r, 2);
            try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
                tx.replace(start, end, inserted);
                tx.commit();
            } catch (Throwable t) {
                failures.add("plante à l'étape " + step + " : " + t);
                return failures;
            }
            incremental.advanceLexing(Integer.MAX_VALUE);
            SyntaxDocument full = SyntaxDocument.open(
                    TextBuffer.create(buffer.toString()), language);
            full.advanceLexing(Integer.MAX_VALUE);
            int lines = buffer.getLineCount();
            if (!portrait(incremental, lines).equals(portrait(full, lines))) {
                failures.add("écart à l'étape " + step + " : '"
                        + buffer.toString().replace("\r", "\\r")
                                .replace("\n", "\\n")
                        + "'");
            }
        }
        return failures;
    }

    /**
     * Les dix langages, trois cents graines chacun : aucune ne
     * plante, aucun écart ne survit.
     */
    @Test
    public void incrementalColoringMatchesFullColoring() {
        int failures = 0;
        StringBuilder report = new StringBuilder();
        for (int li = 0; li < LANGUAGES.length; li++) {
            List<String> languageFailures = new ArrayList<>();
            for (int seed = 0; seed < 300; seed++) {
                languageFailures.addAll(runSeed(seed * 31 + li, LANGUAGES[li]));
                if (languageFailures.size() > 2) {
                    break;
                }
            }
            if (!languageFailures.isEmpty()) {
                failures += languageFailures.size();
                report.append(NAMES[li]).append(": ")
                        .append(languageFailures).append('\n');
            }
        }
        assertEquals("la coloration incrémentale vaut la complète ("
                + report + ")", 0, failures);
    }
}
