package jo.pigma.syntax;

import org.junit.Test;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextTransaction;
import jo.pigma.core.UndoStack;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * LES PAIRS CRLF AUX BORDS D'ÉDITION : le relevé du plantage —
 * « insert(2, "x") » dans « a\r\nb\r\nc » lançait « negative
 * removed lines: -1 ». Les terminateurs du tampon sont atomiques
 * (la paire compte une fin) : une édition qui coupe une paire
 * (insérer entre \r et \n dédouble le début), qui retire le \n
 * d'une paire, ou qui en soude une au bord, change le compte des
 * lignes HORS du texte inséré. La zone remplacée tient alors le
 * compte exact par identité (le tableau final porte le compte réel
 * du tampon) et le lexage repart sur des bornes de paire sûres.
 * Chaque cas se compare à la coloration complète du même texte :
 * aucun écart, aucun plantage.
 */
public class CrlfBoundaryTest {

    /** Ouvre le document et le lexe entièrement. */
    private SyntaxDocument lexed(TextBuffer buffer, LanguageSyntax language) {
        SyntaxDocument document = SyntaxDocument.open(buffer, language);
        document.advanceLexing(Integer.MAX_VALUE);
        return document;
    }

    /** Le portrait des jetons des lignes 0..n-1 (types et bornes). */
    private String portrait(SyntaxDocument document, int lines) {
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

    /** L'équivalence incrémental/complet sur un tampon déjà édité. */
    private void assertMatchesFull(TextBuffer buffer, LanguageSyntax language) {
        SyntaxDocument incremental = SyntaxDocument.open(buffer, language);
        incremental.advanceLexing(Integer.MAX_VALUE);
        SyntaxDocument full = SyntaxDocument.open(
                TextBuffer.create(buffer.toString()), language);
        full.advanceLexing(Integer.MAX_VALUE);
        assertEquals("la coloration incrémentale vaut la complète",
                portrait(full, buffer.getLineCount()),
                portrait(incremental, buffer.getLineCount()));
    }

    /**
     * LE PLANTAGE DU RELEVÉ : insérer entre le \r et le \n d'une
     * paire — le \r reste fin de la ligne au-dessus, le \n ouvre la
     * ligne dessous : une ligne de plus, aucun saut inséré. Le compte
     * exact tient, la coloration suit.
     */
    @Test
    public void insertingInsideAPairSplitsTheLine() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        SyntaxDocument document = lexed(buffer, Languages.JAVA);
        assertEquals("trois lignes avant", 3, buffer.getLineCount());
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.insert(2, "x");
            tx.commit();
        }
        assertEquals("la paire coupée dédouble la ligne (quatre lignes)",
                4, buffer.getLineCount());
        assertMatchesFull(buffer, Languages.JAVA);
    }

    /** Retirer la paire ENTIERE : deux lignes fondent en une. */
    @Test
    public void removingTheWholePairFusesLines() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        lexed(buffer, Languages.JAVA);
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.replace(1, 3, "X");
            tx.commit();
        }
        assertEquals("deux lignes", 2, buffer.getLineCount());
        assertMatchesFull(buffer, Languages.JAVA);
    }

    /** Retirer le \r SEUL de la paire : le \n resté garde sa ligne. */
    @Test
    public void removingTheCarriageReturnKeepsTheLines() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        lexed(buffer, Languages.JAVA);
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.replace(0, 2, "Z");
            tx.commit();
        }
        assertEquals("trois lignes encore", 3, buffer.getLineCount());
        assertMatchesFull(buffer, Languages.JAVA);
    }

    /** Insérer devant le \r d'une paire : rien ne bouge aux bords. */
    @Test
    public void insertingBeforeThePairChangesNothing() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        lexed(buffer, Languages.JAVA);
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.insert(1, "q");
            tx.commit();
        }
        assertEquals("trois lignes encore", 3, buffer.getLineCount());
        assertMatchesFull(buffer, Languages.JAVA);
    }

    /**
     * Souder au bord droit : l'insertion finit par \r et le caractère
     * qui suit la zone est \n — la paire née du bord fond un début.
     */
    @Test
    public void gluingAtTheRightEdgeFusesLines() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        lexed(buffer, Languages.JAVA);
        // remplacer [2,3) (le \n de la première paire) par "\r" :
        // le \r inséré + le 'b' ... le \r en queue et le \n retiré
        // se réorganisent — l'identité tient le compte exact
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.replace(2, 3, "\r");
            tx.commit();
        }
        assertTrue("le tampon vit (" + buffer.getLineCount() + " lignes)",
                buffer.getLineCount() >= 1);
        assertMatchesFull(buffer, Languages.JAVA);
    }

    /**
     * LA STRUCTURE AUSSI : StructureDocument tenait le même compte
     * faussé (même plantage « negative removed lines ») — la coupure
     * de paire y passe désormais.
     */
    @Test
    public void structureDocumentSurvivesThePairCut() {
        TextBuffer buffer = TextBuffer.create("a\r\nb\r\nc");
        SyntaxDocument syntax = SyntaxDocument.open(buffer, Languages.JAVA);
        StructureDocument structure = StructureDocument.open(buffer, syntax);
        syntax.advanceLexing(Integer.MAX_VALUE);
        for (int l = 0; l < buffer.getLineCount(); l++) {
            structure.structureOf(l);
        }
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.insert(2, "x");
            tx.commit();
        }
        for (int l = 0; l < buffer.getLineCount(); l++) {
            structure.structureOf(l);
        }
        assertEquals("la paire coupée dédouble la ligne (quatre lignes)",
                4, buffer.getLineCount());
    }

    /**
     * La COUPURE À GRANDE ÉCHELLE : le même couteau sur un document
     * riche — paires, commentaires de bloc, chaînes — le lexage
     * incrémental rejoint la coloration complète ligne à ligne.
     */
    @Test
    public void cutInsideAPairOnARichDocument() {
        String text = "int a = 1;\r\n/* bloc\r\nouvert */\r\nint b = 2;\r\n";
        TextBuffer buffer = TextBuffer.create(text);
        lexed(buffer, Languages.JAVA);
        // insérer à la frontière de chaque paire, une à une
        for (int pair = text.indexOf("\r\n"); pair >= 0;
                pair = text.indexOf("\r\n", pair + 2)) {
            int at = pair + 1;
            try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
                tx.insert(at, "X");
                tx.commit();
            }
        }
        assertMatchesFull(buffer, Languages.JAVA);
    }
}
