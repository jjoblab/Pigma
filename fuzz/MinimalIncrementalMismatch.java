import jo.pigma.core.*;
import jo.pigma.syntax.*;
import java.util.*;

/** Reproducteur du désaccord incrémental du lexeur (l'édition contre la relecture). */
public class MinimalIncrementalMismatch {
    static String dump(SyntaxDocument d, int lines) {
        StringBuilder sb = new StringBuilder();
        for (int l = 0; l < lines; l++) {
            SyntaxDocument.LineTokens t = d.lineTokens(l);
            sb.append(l).append(':');
            if (t != null) for (int i = 0; i < t.ends().length; i++) sb.append(t.types()[i]).append('@').append(t.ends()[i]).append(',');
            sb.append(' ');
        }
        return sb.toString();
    }
    static String esc(String s) { return s.replace("\n","\\n"); }
    public static void main(String[] a) {
        String[] P = {"/*", "*/", "\n", "a", "\"", "//", "'"};
        LanguageSyntax[] L = {Languages.JAVA, Languages.PYTHON, Languages.LUA, Languages.XML, Languages.KOTLIN};
        String[] N = {"JAVA","PYTHON","LUA","XML","KOTLIN"};
        for (int li = 0; li < L.length; li++) {
            Random r = new Random(7);
            String best = null; String bestInfo = null;
            for (int it = 0; it < 60000; it++) {
                StringBuilder sb = new StringBuilder();
                int n = r.nextInt(5);
                for (int i = 0; i < n; i++) sb.append(P[r.nextInt(P.length)]);
                String base = sb.toString();
                int s = r.nextInt(base.length() + 1);
                int e = s + r.nextInt(Math.min(3, base.length() - s) + 1);
                String ins = r.nextInt(3) == 0 ? "" : P[r.nextInt(P.length)];
                TextBuffer buf = TextBuffer.create(base);
                SyntaxDocument inc = SyntaxDocument.open(buf, L[li]);
                inc.advanceLexing(Integer.MAX_VALUE);
                try (TextTransaction tx = new UndoStack(buf).newTransaction()) { tx.replace(s, e, ins); tx.commit(); }
                inc.advanceLexing(Integer.MAX_VALUE);
                SyntaxDocument full = SyntaxDocument.open(TextBuffer.create(buf.toString()), L[li]);
                full.advanceLexing(Integer.MAX_VALUE);
                int lines = buf.getLineCount();
                if (!dump(inc, lines).equals(dump(full, lines))) {
                    String info = "base='" + esc(base) + "' edit=[" + s + "," + e + ")->'" + esc(ins) + "'  inc=" + dump(inc, lines) + " full=" + dump(full, lines);
                    if (best == null || base.length() + ins.length() < best.length()) { best = base + ins; bestInfo = info; }
                }
            }
            System.out.println(N[li] + ": " + (bestInfo == null ? "OK" : bestInfo));
        }
    }
}
