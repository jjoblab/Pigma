import jo.pigma.core.*;
import jo.pigma.syntax.*;

/** Reproducteur du plantage CRLF du lexeur (la transaction aux frontières de paires). */
public class ReproCrlfCrash {
    public static void main(String[] a) {
        TextBuffer buf = TextBuffer.create("a\r\nb\r\nc");
        SyntaxDocument d = SyntaxDocument.open(buf, Languages.JAVA);
        d.advanceLexing(Integer.MAX_VALUE);
        try (TextTransaction tx = new UndoStack(buf).newTransaction()) {
            tx.insert(2, "x");   // entre le \r et le \n du premier CRLF
            tx.commit();
            System.out.println("OK, lignes=" + buf.getLineCount());
        } catch (Throwable t) {
            System.out.println("ERR " + t);
        }
    }
}
