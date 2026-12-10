import jo.pigma.core.*;
import java.util.*;

/** Reproducteur fuzz du noyau (le tampon texte contre un modèle de référence). */
public class CoreFuzz {
    static List<Integer> ref(String t) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\n') starts.add(i + 1);
            else if (c == '\r') {
                if (i + 1 < t.length() && t.charAt(i + 1) == '\n') { starts.add(i + 2); i++; }
                else starts.add(i + 1);
            }
        }
        return starts;
    }
    static String rnd(Random r, int max) {
        String alpha = "ab\r\n\r\n \t";
        int n = r.nextInt(max + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(alpha.charAt(r.nextInt(alpha.length())));
        return sb.toString();
    }
    public static void main(String[] a) {
        int bad = 0;
        for (int seed = 0; seed < 4000 && bad < 5; seed++) {
            Random r = new Random(seed);
            String model = rnd(r, 12);
            TextBuffer buf = TextBuffer.create(model);
            UndoStack undo = new UndoStack(buf);
            List<String> states = new ArrayList<>();
            states.add(model);
            for (int step = 0; step < 40; step++) {
                int len = model.length();
                int s = r.nextInt(len + 1);
                int e = s + r.nextInt(Math.min(4, len - s) + 1);
                String ins = rnd(r, 3); if (s == e && ins.isEmpty()) continue;
                try (TextTransaction tx = undo.newTransaction()) {
                    tx.replace(s, e, ins);
                    tx.commit();
                }
                model = model.substring(0, s) + ins + model.substring(e);
                states.add(model);
                // text
                if (!buf.toString().equals(model)) { System.out.println("TEXT seed=" + seed + " step=" + step); bad++; break; }
                List<Integer> want = ref(model);
                List<Integer> got = new ArrayList<>();
                for (int l = 0; l < buf.getLineCount(); l++) got.add(buf.getLineStart(l));
                if (!want.equals(got)) {
                    System.out.println("LINES seed=" + seed + " step=" + step + " model=" + model.replace("\r","\\r").replace("\n","\\n") + " edit=[" + s + "," + e + ")'" + ins.replace("\r","\\r").replace("\n","\\n") + "' want=" + want + " got=" + got);
                    bad++; break;
                }
            }
            if (bad > 0) continue;
            // undo all
            int n = states.size() - 1;
            for (int i = n; i > 0; i--) {
                undo.undo();
                if (!buf.toString().equals(states.get(i - 1))) { System.out.println("UNDO seed=" + seed + " at " + i); bad++; break; }
                List<Integer> want = ref(states.get(i - 1));
                List<Integer> got = new ArrayList<>();
                for (int l = 0; l < buf.getLineCount(); l++) got.add(buf.getLineStart(l));
                if (!want.equals(got)) { System.out.println("UNDO-LINES seed=" + seed + " at " + i); bad++; break; }
            }
            if (bad > 0) continue;
            for (int i = 1; i <= n; i++) {
                undo.redo();
                if (!buf.toString().equals(states.get(i))) { System.out.println("REDO seed=" + seed + " at " + i); bad++; break; }
            }
        }
        System.out.println(bad == 0 ? "OK: 4000 graines sans écart" : "ÉCARTS: " + bad);
    }
}
