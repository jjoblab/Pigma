package jo.pigma.editor.internal.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * LA PORTE DE L'APPEL OUVERT à l'éprouve : la règle de la référence
 * (le finisseur d'instruction, l'accolade et l'indexeur à profondeur
 * NULLE coupent — pas les imbriqués), les signes HORS CODE ne
 * comptent pas (une parenthèse, une virgule dans une chaîne ou un
 * commentaire n'ouvrent rien — le défaut du terrain : « la signature
 * se déclenchait partout »), la virgule du paramètre actif vit hors
 * code aussi.
 */
public class CallGateTest {

    /** La porte à la position. */
    private static boolean inside(String doc, int caret) {
        return CallGate.openParenAt(doc, caret) >= 0;
    }

    @Test
    public void lAppelOuvertPorteLaCarte() {
        assertTrue(inside("foo(1, ", 6));
        assertTrue(inside("foo(", 4));
        assertTrue(inside("foo(a, b|", 8));
    }

    @Test
    public void horsAppelLaCarteSeTait() {
        // LE SYMPTÔME : « déclenchée partout » — hors appel, rien
        assertFalse(inside("val x = 1", 9));
        assertFalse(inside("foo(); bar", 10));
        assertFalse(inside("foo()", 5));
    }

    @Test
    public void leFinisseurCoupeALaProfondeurNulle() {
        // « ; » à profondeur nulle coupe (l'appel s'est refermé ou
        // n'a jamais vécu) ; le point-virgule dans les PARENTHESES
        // d'un appel coupe AUSSI (la règle du retour de la référence :
        // un finisseur d'instruction en remontant du curseur n'y est
        // jamais franchi — « foo(a; b » n'est pas un appel vivant)
        assertFalse(inside("foo(); bar", 10));
        assertTrue(inside("run({ a; b }, ", 14));
        assertFalse(inside("foo(a; b", 8));
    }

    /** LE TERRAIN : « le popup signature ne s'affiche plus » — l'appel
     * dans le CORPS D'UNE CLASSE (l'accolade de la classe avant
     * l'ouvrante ne pèse plus rien au retour ; l'accolade de la
     * MÉTHODE derrière l'appel non plus). */
    @Test
    public void lAppelDansLeCorpsDeLaClassePorte() {
        String doc = "package exemple;\n"
                + "public final class Lot {\n"
                + "    static double total(int graine, int taille) {\n"
                + "        if (graine > MAX) { return arrondi(graine, ";
        assertTrue(inside(doc, doc.length()));
        String deux = "class A {\n    void f() {\n        total(";
        assertTrue(inside(deux, deux.length()));
    }

    @Test
    public void lAccoladeEtLIndexeurCoupentANulle() {
        // la règle de la référence : « { » et « [ » à profondeur
        // nulle ne sont pas un appel — les IMBRIQUÉS vivent
        assertFalse(inside("fun a() { ", 10));
        assertFalse(inside("val a = xs[0] + ", 16));
        assertTrue(inside("val xs = listOf(a[0], ", 22));
        assertTrue(inside("val xs = listOf(", 16));
        assertFalse(inside("val a = xs[", 11));
    }

    @Test
    public void lAppelFermeNePortePlus() {
        assertFalse(inside("foo(1, 2) + bar", 14));
        assertTrue(inside("foo(1, 2) + bar(", 16));
    }

    @Test
    public void laParentheseDansUneQuoteNOuvreRien() {
        // LE DÉFAUT DU TERRAIN : une ouvrante perdue dans un texte
        // éclairait le document entier — la chaîne ne compte pas
        assertFalse(inside("val s = \"foo(\"", 14));
        assertFalse(inside("val s = \"(a, b)\" + tail", 22));
        // la chaîne fermée, l'appel VIVANT derrière porte la carte
        assertTrue(inside("val s = \"(a)\"; foo(", 19));
    }

    @Test
    public void leBlocVerbauxNeComptentPas() {
        assertFalse(inside("// foo(", 7));
        assertFalse(inside("/* ( */ val x = 1", 17));
        assertTrue(inside("/* ( */ foo(", 12));
    }

    @Test
    public void laQuoteTripleNeComptePas() {
        assertFalse(inside("val s = \"\"\"(a, b\"\"\"", 17));
        assertTrue(inside("val s = \"\"\"(a)\"\"\"; foo(", 23));
    }

    @Test
    public void leParametreActifSeCompteHorsCode() {
        // les virgules de profondeur nulle — hors chaîne
        assertEquals(0, CallGate.activeParameterAt("foo(a|", 3, 5));
        assertEquals(1, CallGate.activeParameterAt("foo(a, b|", 3, 8));
        assertEquals(2, CallGate.activeParameterAt("foo(a, b, c|", 3, 11));
        // la virgule dans une chaîne ne sépare rien
        assertEquals(0, CallGate.activeParameterAt("foo(\"a, b\"|", 3, 11));
        // les imbriqués ne comptent pas
        assertEquals(1, CallGate.activeParameterAt("foo(g(1, 2), |", 3, 14));
    }

    @Test
    public void laDeclarationNePortePasLaCarte() {
        // « fun f(| » : l'ouvrante de la DÉCLARATION est une
        // parenthèse ouvrante non fermée — la porte l'ouvre (la
        // référence pareil), c'est le fournisseur qui ne répond rien
        // sur une déclaration
        assertTrue(inside("fun f(", 6));
    }

    @Test
    public void laParentheseEchappeeNeComptePas() {
        assertFalse(inside("val c = '('", 11));
        assertEquals(0, CallGate.activeParameterAt("foo('(')", 3, 7));
    }
}
