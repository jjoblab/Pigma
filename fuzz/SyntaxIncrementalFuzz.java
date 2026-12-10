import jo.pigma.core.*;
import jo.pigma.syntax.*;
import java.util.*;

/** Fuzz incrémental du lexeur (les fragments aléatoires contre la relecture intégrale). */
public class SyntaxIncrementalFuzz {
    static final String[] PIECES = {
        "/*", "*/", "//", "\"", "'", "\"\"\"", "\n", "\n", "\r\n", " ", "class A {", "}", "{", "int x = 1;", "foo(", ")",
        "<!--", "-->", "<a href=\"", "\\", "#", "--[[", "]]", "\"\"\"", "`", "${", "/**", "@Override", "0x1F", "1.5e3", "fun ", "val "
    };
    static String random(Random r, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(PIECES[r.nextInt(PIECES.length)]);
        return sb.toString();
    }
    static String dump(SyntaxDocument d, int lines) {
        StringBuilder sb = new StringBuilder();
        for (int l = 0; l < lines; l++) {
            SyntaxDocument.LineTokens t = d.lineTokens(l);
            sb.append(l).append(':');
            if (t != null) {
                for (int i = 0; i < t.ends().length; i++) {
                    sb.append(t.types()[i]).append('@').append(t.ends()[i]).append(',');
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }
    public static void main(String[] a) throws Exception {
        LanguageSyntax[] langs = {Languages.JAVA, Languages.KOTLIN, Languages.XML, Languages.JSON, Languages.LUA, Languages.PYTHON, Languages.JAVASCRIPT, Languages.HTML, Languages.CSS, Languages.SQL};
        String[] names = {"JAVA","KOTLIN","XML","JSON","LUA","PYTHON","JAVASCRIPT","HTML","CSS","SQL"};
        int total = 0;
        for (int li = 0; li < langs.length; li++) {
            int bad = 0;
            for (int seed = 0; seed < 300 && bad < 2; seed++) {
                Random r = new Random(seed * 31 + li);
                TextBuffer buf = TextBuffer.create(random(r, 25));
                SyntaxDocument inc = SyntaxDocument.open(buf, langs[li]);
                inc.advanceLexing(Integer.MAX_VALUE);
                for (int step = 0; step < 15 && bad < 2; step++) {
                    int len = buf.length();
                    int s = r.nextInt(len + 1);
                    int e = s + r.nextInt(Math.min(6, len - s) + 1);
                    String ins = r.nextInt(3) == 0 ? "" : random(r, 2);
                    String before = buf.toString();
                    try (TextTransaction tx = new UndoStack(buf).newTransaction()) { tx.replace(s, e, ins); tx.commit(); }
                    catch (Throwable t) { bad++; System.out.println("EXC " + names[li] + " seed=" + seed + " " + t.getMessage() + " avant=" + before.replace("\r","\\r").replace("\n","\\n") + " edit=[" + s + "," + e + ")'" + ins.replace("\r","\\r").replace("\n","\\n") + "'"); break; }
                    inc.advanceLexing(Integer.MAX_VALUE);
                    TextBuffer fresh = TextBuffer.create(buf.toString());
                    SyntaxDocument full = SyntaxDocument.open(fresh, langs[li]);
                    full.advanceLexing(Integer.MAX_VALUE);
                    int lines = buf.getLineCount();
                    String x = dump(inc, lines), y = dump(full, lines);
                    total++;
                    if (!x.equals(y)) {
                        bad++;
                        System.out.println("ÉCART " + names[li] + " seed=" + seed + " step=" + step + " texte=" + buf.toString().replace("\r","\\r").replace("\n","\\n"));
                    }
                }
            }
            System.out.println(names[li] + ": " + (bad == 0 ? "OK" : "ÉCARTS " + bad));
        }
        System.out.println("comparaisons: " + total);
    }
}
