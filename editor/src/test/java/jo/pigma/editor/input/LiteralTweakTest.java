package jo.pigma.editor.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import jo.pigma.editor.input.LiteralTweak.Mode;
import jo.pigma.editor.input.LiteralTweak.Number;

/**
 * LE LITTÉRAL AJUSTABLE à l'éprouve : la table du plan — le caret
 * devant, dedans, juste après ; le cran d'une unité du dernier
 * chiffre écrit ; le format conservé (décimales, suffixe de type,
 * unité de balisage) ; le moins unaire qui traverse zéro ; ce qui
 * ne s'ajuste pas (chaîne, commentaire de ligne, exposant,
 * hexadécimal, collé à un identifiant ou un accès membre, la
 * rangée hors norme, le non signé négatif) ; le débordement borné.
 */
public class LiteralTweakTest {

    /** Le littéral au caret dans un document de code. */
    private static Number at(String doc, int caret) {
        return LiteralTweak.numberAt(doc, caret, Mode.CODE);
    }

    @Test
    public void leCaretDevantDedansEtApres() {
        // |10, 1|0, 10| : le caret n'importe où dans le littéral ou
        // juste après lui — « a = 10 » porte le nombre à [4, 6)
        assertEquals(4, at("a = 10", 4).start());
        assertEquals(4, at("a = 10", 5).start());
        assertEquals(4, at("a = 10", 6).start());
        // le blanc au-delà : plus rien
        assertNull(at("a = 10 ", 7));
    }

    @Test
    public void leCranVautUneUniteDuDernierChiffre() {
        // l'entier : 1 ; « 1.50 » : 0,01
        assertEquals(1.0, at("a = 5", 4).step(), 0.0001);
        assertEquals(0.01, at("a = 1.50", 7).step(), 0.0001);
    }

    @Test
    public void leMoinsUnaireTraverseZero() {
        // « a = -5 » : le moins unaire (index 4) fait partie de la plage
        Number literal = at("a = -5", 5);
        assertEquals(4, literal.start());
        assertEquals(-5.0, literal.value(), 0.0001);
        assertEquals("-4", literal.format(literal.value() + literal.step()));
        Number zero = at("a = 0", 4);
        assertEquals("-1", zero.format(zero.value() - zero.step()));
    }

    @Test
    public void leMoinsBinaireNeComptePas() {
        // « a - 1 » : le moins binaire ne fait pas partie de la plage
        Number literal = at("a - 1", 5);
        assertEquals(4, literal.start());
        assertEquals("2", literal.format(literal.value() + literal.step()));
    }

    @Test
    public void leFormatSeConserve() {
        // mêmes décimales : 0.99 + 0.01 = 1.00
        Number decimal = at("a = 0.99", 7);
        assertEquals("1.00", decimal.format(decimal.value() + decimal.step()));
        // les suffixes de type demeurent
        Number floated = at("a = 10f", 6);
        assertEquals("11f", floated.format(floated.value() + floated.step()));
        Number longs = at("a = 5L", 5);
        assertEquals("6L", longs.format(longs.value() + longs.step()));
        // le séparateur de milliers se digère (la valeur demeure)
        Number grouped = at("a = 1_000", 8);
        assertEquals(1000.0, grouped.value(), 0.0001);
        assertEquals("1001", grouped.format(grouped.value() + grouped.step()));
        // l'entier de dix chiffres vit
        Number big = at("a = 1234567890", 12);
        assertEquals("1234567891", big.format(big.value() + big.step()));
    }

    @Test
    public void leDebordementEntierSeBorne() {
        // Int.MAX_VALUE + 1 se borne, jamais l'exception
        Number max = at("a = 2147483647", 13);
        assertEquals("2147483647", max.format(max.value() + max.step()));
        Number min = at("a = -2147483648", 14);
        assertEquals("-2147483648", min.format(min.value() - min.step()));
    }

    @Test
    public void laQuoteNEstimePas() {
        assertNull(at("val s = \"16\"", 11));
        assertNull(at("val s = \"a, 5\"", 12));
        // hors chaîne, l'argument vit (« f(\"16\", 5 » : le 5 vit à [8, 9))
        assertEquals(5.0, at("f(\"16\", 5", 8).value(), 0.0001);
    }

    @Test
    public void leDoubleBarreNEstimePas() {
        assertNull(at("// padding = 16", 13));
        assertNull(at("val a = 1 // et 2", 15));
    }

    @Test
    public void lHexadecimalEtLExposantNEstimentPas() {
        assertNull(at("val c = 0xFF", 11));
        assertNull(at("val a = 1e3", 10));
        assertNull(at("val a = 1.5e-3", 12));
    }

    @Test
    public void leColleAUnIdentifiantNEstimePas() {
        assertNull(at("val x16 = 1", 6));
        assertNull(at("val a = x.5", 9));
        // la valeur suivante vit pourtant (« val a = b + 1 » : le 1 vit à [12, 13))
        assertEquals(1.0, at("val a = b + 1", 13).value(), 0.0001);
    }

    @Test
    public void leNonSigneNegatifRefuse() {
        assertNull(at("val a = -5u", 10));
        assertNull(at("val a = -5uL", 11));
    }

    @Test
    public void laRangeeHorsNormeNESeBalaiePas() {
        StringBuilder doc = new StringBuilder("val a = ");
        for (int at = 0; at < LiteralTweak.MAX_LINE_COLS; at++) {
            doc.append('7');
        }
        assertNull(at(doc.toString(), doc.length()));
    }

    @Test
    public void leChiffreViseParLeCaretGagne() {
        // plusieurs nombres sur la rangée : celui que le caret touche
        assertEquals(10.0, at("a = 10 + 20", 5).value(), 0.0001);
        assertEquals(20.0, at("a = 10 + 20", 11).value(), 0.0001);
        // « 10+20| » : le SECOND (le caret juste après sa fin)
        assertEquals(20.0, at("a = 10+20", 8).value(), 0.0001);
    }

    @Test
    public void lUniteDeBalisageSeConserve() {
        // XML : la valeur CITÉE de l'attribut s'ajuste, l'unité vit
        // (le « 16dp » de la rangée vit à [31, 35))
        String line = "<Button android:layout_margin=\"16dp\" />";
        Number literal = LiteralTweak.numberAt(line, 33, Mode.MARKUP);
        assertEquals("dp", literal.suffix());
        assertEquals(16.0, literal.value(), 0.0001);
        assertEquals("17dp", literal.format(literal.value() + literal.step()));
        // le pourcentage vit pareil (le « 50% » vit à [21, 24))
        String alpha = "<View android:alpha=\"50%\" />";
        Number percent = LiteralTweak.numberAt(alpha, 22, Mode.MARKUP);
        assertEquals("%", percent.suffix());
        assertEquals("51%", percent.format(percent.value() + percent.step()));
        // hors citation (le contenu d'élément), rien ne s'ajuste
        assertNull(LiteralTweak.numberAt("<item>16</item>", 6, Mode.MARKUP));
    }

}
