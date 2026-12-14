package jo.pigma.editor.internal.usage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.List;

import org.junit.Test;

import jo.pigma.editor.internal.usage.OccurrenceScan.WordRange;

/**
 * LE REPI TEXTUEL DES OCCURRENCES à l'éprouve : le mot sous le caret
 * (au début, au milieu, à la FIN — « import| »), le mot composé
 * (soulignés, chiffres), le blanc et la ponctuation sans teinte,
 * l'occurrence seule sans teinte, la casse qui distingue, les
 * frontières du mot entier (« important » ne dit pas « import »), le
 * hors norme sans balayage.
 */
public class OccurrenceScanTest {

    /** Les bornes du mot à la position. */
    private static WordRange wordAt(String doc, int caret) {
        return OccurrenceScan.wordAt(doc, caret);
    }

    /** Le nombre d'occurrences du mot à la position. */
    private static int countOf(String doc, int caret) {
        List<WordRange> found = OccurrenceScan.wholeWord(doc,
                wordAt(doc, caret));
        return found.size();
    }

    @Test
    public void leCaretALaFinDuTermeLePrend() {
        // « import| » : le caret collé à la FIN du mot-clé
        WordRange word = wordAt("import android.os.Bundle", 6);
        assertNotNull(word);
        assertEquals(0, word.start());
        assertEquals(6, word.end());
    }

    @Test
    public void leCaretAuMilieuDuTermeLePrend() {
        WordRange word = wordAt("import android.os.Bundle", 3);
        assertNotNull(word);
        assertEquals(0, word.start());
        assertEquals(6, word.end());
    }

    @Test
    public void leCaretAuDebutDuTermeLePrend() {
        WordRange word = wordAt("import android.os.Bundle", 0);
        assertNotNull(word);
        assertEquals(0, word.start());
    }

    @Test
    public void leTermeComposeSePrendEntier() {
        // soulignés et chiffres : « my_var2 » est UN mot
        WordRange word = wordAt("val my_var2 = 1\nval my_var2 = 2", 8);
        assertNotNull(word);
        assertEquals(4, word.start());
        assertEquals(11, word.end());
        assertEquals(2, countOf("val my_var2 = 1\nval my_var2 = 2", 8));
    }

    @Test
    public void leBlancNePortePasDeTerme() {
        // un blanc SANS mot à sa gauche proche : aucun mot ne se prend
        assertNull(wordAt("a  b", 2));
        assertNull(wordAt(";.()", 2));
    }

    @Test
    public void laPonctuationNePortePasDeTerme() {
        // la ponctuation SANS mot derrière elle : aucun mot
        assertNull(wordAt(";.()", 0));
        assertNull(wordAt("a + b", 2));
        // le caret à la FIN d'un mot avant une ponctuation prend le
        // mot (« foo|(); »)
        WordRange end = wordAt("foo();", 3);
        assertNotNull(end);
        assertEquals(0, end.start());
        assertEquals(3, end.end());
    }

    @Test
    public void leChiffreSeulNeSilluminePas() {
        // le mot commence par un chiffre : ce n'est pas un
        // identifiant — la teinte ne naît pas (« 16dp »)
        assertNull(wordAt("margin = 16dp", 10));
    }

    @Test
    public void lesImportsSEclairentTous() {
        // LE SYMPTÔME : caret sur « import » — toutes les
        // occurrences de « import » s'illuminent
        String doc = "import a.B\nimport c.D\nimport e.F";
        assertEquals(3, countOf(doc, 0));
        assertEquals(3, countOf(doc, 6));
    }

    @Test
    public void leSegmentDePaquetSEclaire() {
        // « android » : le segment du paquet, autant de fois qu'il
        // vit dans le document
        String doc = "import android.a\nimport android.b\nandroid.util.Log";
        assertEquals(3, countOf(doc, 8));
    }

    @Test
    public void lOccurrenceSeuleNeSePointePas() {
        // un mot qui n'apparaît qu'une fois ne dit rien
        assertEquals(0, countOf("fun unique() {}", 4));
    }

    @Test
    public void laCasseDistingue() {
        // sensible à la casse : « Foo » n'est pas « foo » — chaque
        // mot ne s'illumine qu'avec SES occurrences
        List<WordRange> upper = OccurrenceScan.wholeWord("Foo foo Foo",
                wordAt("Foo foo Foo", 0));
        List<WordRange> lower = OccurrenceScan.wholeWord("Foo foo Foo",
                wordAt("Foo foo Foo", 4));
        assertEquals(2, upper.size());
        // « foo » seul : moins de deux occurrences, rien à dire
        assertEquals(0, lower.size());
    }

    @Test
    public void leTermeEntierSeulCompte() {
        // « important » ne dit pas « import » (frontière
        // d'identifiant) : une seule occurrence réelle, rien à dire
        List<WordRange> found = OccurrenceScan.wholeWord(
                "import important", wordAt("import important", 0));
        assertEquals(0, found.size());
    }

    @Test
    public void leTermeViseCompteParmiLesOccurrences() {
        // le mot SOUS le caret fait partie de la teinte
        String doc = "val a = foo() + foo() + foo()";
        List<WordRange> found = OccurrenceScan.wholeWord(doc,
                wordAt(doc, 16));
        assertEquals(3, found.size());
        assertEquals(8, found.get(0).start());
        assertEquals(16, found.get(1).start());
        assertEquals(24, found.get(2).start());
    }

    @Test
    public void leTermeUnicodeSePrend() {
        // lettre accentuée : le mot Unicode vit aux frontières
        WordRange word = wordAt("val été = 1\nval été = 2", 5);
        assertNotNull(word);
        assertEquals(4, word.start());
        assertEquals(7, word.end());
        assertEquals(2, countOf("val été = 1\nval été = 2", 5));
    }

    @Test
    public void leTermeNulNeRetourneRien() {
        assertEquals(0, OccurrenceScan.wholeWord("foo bar", null).size());
    }

    @Test
    public void leHorsNormeNeBalaiePas() {
        // au-delà du plafond, la teinte se tait (le hors norme ne
        // paie jamais la pose du curseur)
        StringBuilder doc = new StringBuilder();
        for (int at = 0; at < OccurrenceScan.SCAN_CHAR_LIMIT / 8 + 10; at++) {
            doc.append("foo bar ");
        }
        WordRange word = wordAt(doc.toString(), 0);
        assertNotNull(word);
        assertEquals(0, OccurrenceScan.wholeWord(doc.toString(), word).size());
    }
}
