package jo.pigma.editor.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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

    /** LE TERRAIN : « la pastille du nombre n'est pas à la bonne
     * position et ne fait rien quand j'appuie dessus » — les bornes
     * du littéral d'une rangée QUI N'EST PAS LA PREMIÈRE doivent
     * être des DÉCALAGES DU DOCUMENT (la colonne du nombre dans SA
     * rangée ne dit pas où il vit dans le document). */
    @Test
    public void lesBornesSontDesDeCalagesDuDocument() {
        String doc = "package exemple;\n\nval a = 10\nval b = 20";
        // « 10 » vit sur SA ligne à la colonne 8, dans le document à
        // [26, 28) ; « 20 » à [37, 39)
        Number ten = at(doc, 28);
        assertEquals(26, ten.start());
        assertEquals(28, ten.end());
        assertEquals("10", doc.substring(ten.start(), ten.end()));
        Number twenty = at(doc, 39);
        assertEquals(37, twenty.start());
        assertEquals("20", doc.substring(twenty.start(), twenty.end()));
        // le moins unaire d'une rangée avancée : la plage l'inclut,
        // toujours en décalages du document (l'affectation « = -5 »
        // porte un moins UNAIRE ; « return -5 » en porte un binaire
        // pour l'heuristique — l'identifiant devant lui)
        String negative = "fun f() {\n    x = -5\n}";
        Number minus = at(negative, 20);
        assertEquals(18, minus.start());
        assertEquals("-5", negative.substring(minus.start(), minus.end()));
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

    // ── L'INTERRUPTEUR BOOLÉEN (le « true/false → switch » du plan H) ──

    /** Le littéral booléen au caret dans un document de code. */
    private static LiteralTweak.Bool boolAt(String doc, int caret) {
        return LiteralTweak.boolAt(doc, caret, Mode.CODE);
    }

    @org.junit.Test
    public void leBooleenAuCaretDevantDedansEtApres() {
        // |true, tr|ue, tru|e, true| : le caret n'importe où dans le
        // mot ou juste après lui
        assertEquals(0, boolAt("true", 0).start());
        assertEquals(0, boolAt("true", 2).start());
        assertEquals(0, boolAt("true", 4).start());
        assertEquals(4, boolAt("true", 4).end());
        // le blanc au-delà : plus rien
        assertNull(boolAt("true ", 5));
        // false pareillement — la valeur se lit
        assertFalse(boolAt("val x = false", 12).value());
        assertTrue(boolAt("val x = true", 11).value());
    }

    @org.junit.Test
    public void leBooleenEntierSeul() {
        // le mot COLLÉ à un identifiant ne compte pas
        assertNull(boolAt("truthy", 2));
        assertNull(boolAt("xTrue", 4));
        assertNull(boolAt("my_true_word", 6));
        // les deux mots d'une rangée : celui que le caret touche
        // (« true » vit à [7, 11), « false » à [17, 22))
        assertEquals(7, boolAt("if (a) true else false", 11).start());
        assertEquals(17, boolAt("if (a) true else false", 21).start());
    }

    @org.junit.Test
    public void leBooleenHorsCodeNeComptePas() {
        // dans une chaîne : rien
        assertNull(boolAt("val s = \"true\"", 11));
        // après un commentaire de ligne : rien
        assertNull(boolAt("val a = 1 // true", 14));
    }

    @org.junit.Test
    public void leBooleenDuBalisageVitDansSaCitation() {
        // MARKUP : la valeur CITÉE de l'attribut seule
        LiteralTweak.Bool xml = LiteralTweak.boolAt(
                "android:clickable=\"true\"", 22, Mode.MARKUP);
        assertEquals(true, xml.value());
        assertEquals("false", xml.toggled());
        // hors citation : rien
        assertNull(LiteralTweak.boolAt("true", 1, Mode.MARKUP));
    }

    @org.junit.Test
    public void laBasculeSeReecrit() {
        // true → false, false → true (le texte de l'autre état)
        assertEquals("false", boolAt("true", 1).toggled());
        assertEquals("true", boolAt("false", 1).toggled());
}
}
