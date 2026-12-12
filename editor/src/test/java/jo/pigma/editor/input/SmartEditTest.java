package jo.pigma.editor.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import jo.pigma.editor.input.SmartEdit.Replacement;

/**
 * L'édition intelligente (la refonte du clignotement) à l'éprouve JVM pure : la
 * recette de la référence, portée au tampon — la paire se ferme, le
 * fermant se saute, la citation s'apparie, la paire vide s'efface
 * entière, l'Entrée s'indente (paire vide étalée, cran après
 * l'ouvrant, fermant aligné à son ouvreur).
 */
public class SmartEditTest {

    /** Le verdict de la frappe d'un caractère sur le texte donné. */
    private static Replacement onChar(String doc, int caret, char ch) {
        return SmartEdit.onChar(doc, caret, ch);
    }

    @Test
    public void laParentheseSeFerme() {
        Replacement verdict = onChar("fun main ", 9, '(');
        assertEquals("()", verdict.text());
        assertEquals(10, verdict.caret());
    }

    @Test
    public void lAccoladeSeFerme() {
        Replacement verdict = onChar("fun main()", 10, '{');
        assertEquals("{}", verdict.text());
        assertEquals(11, verdict.caret());
    }

    @Test
    public void leCrochetSeFerme() {
        Replacement verdict = onChar("val xs", 6, '[');
        assertEquals("[]", verdict.text());
        assertEquals(7, verdict.caret());
    }

    @Test
    public void leFermantSeSaute() {
        // « () » auto-posé : taper « ) » devant le « ) » avance
        Replacement verdict = onChar("()", 1, ')');
        assertNotNull(verdict);
        assertEquals("", verdict.text());
        assertEquals(2, verdict.caret());
    }

    @Test
    public void lAccoladeOrphelineNeFermePas() {
        // le fermant final attend son ouvrant : le « { » ne pose pas
        // de paire — il trouverait son partenaire dans l'orphelin
        Replacement verdict = onChar("fun main() \n    code\n}", 11, '{');
        assertNull(verdict);
    }

    @Test
    public void laCitationSApparie() {
        Replacement verdict = onChar("val s = ", 8, '"');
        assertEquals("\"\"", verdict.text());
        assertEquals(9, verdict.caret());
    }

    @Test
    public void lapostropheSurUnIdentifiantNePairePas() {
        // l'apostrophe après un mot (le possessif) n'apparie pas
        Replacement verdict = onChar("le chat", 7, '\'');
        assertNull(verdict);
    }

    @Test
    public void laPaireVideSEffaceEntiereAuRetour() {
        Replacement verdict = SmartEdit.onBackspace("()", 1);
        assertNotNull(verdict);
        assertEquals("", verdict.text());
        assertEquals(0, verdict.caret());
        assertEquals(0, verdict.start());
        assertEquals(2, verdict.end());
    }

    @Test
    public void laPairePleineNEffaceQueLouvran() {
        Replacement verdict = SmartEdit.onBackspace("(x)", 1);
        assertNull(verdict);
    }

    @Test
    public void lEntreeContinueLIndentation() {
        Replacement verdict = SmartEdit.onEnter("fun a() {\n    x", 18);
        assertNotNull(verdict);
        assertEquals("\n    ", verdict.text());
        assertEquals(23, verdict.caret());
    }

    @Test
    public void laPaireVideSouvreTroisRangees() {
        // « fun a() {|} » : le caret entre « { » et « } » — le corps
        // un cran profond (4 espaces), le fermant revenu à l'indent
        Replacement verdict = SmartEdit.onEnter("fun a() {}", 9);
        assertNotNull(verdict);
        assertEquals("\n    \n", verdict.text());
        assertEquals(14, verdict.caret());
    }

    @Test
    public void lOuvrantOuvreSonCran() {
        // « fun a() {| » : le cran s'ouvre au retour — le caret y vit
        Replacement verdict = SmartEdit.onEnter("fun a() {", 9);
        assertNotNull(verdict);
        assertEquals("\n    ", verdict.text());
        assertEquals(14, verdict.caret());
    }

    @Test
    public void leFermantAvantLeCaretDescend() {
        // « fun a() {\n    |} » : le caret dans les blancs, le fermant
        // sur SA ligne — le caret ouvre le corps un cran profond,
        // le fermant reste aligné à son ouvreur (la colonne 0)
        Replacement verdict = SmartEdit.onEnter("fun a() {\n    }", 14);
        assertNotNull(verdict);
        // les blancs deviennent le corps (un cran profond), le fermant
        // reste sur sa ligne — aucun vide égaré (la leçon de la
        // référence)
        assertEquals("    \n", verdict.text());
        assertEquals(14, verdict.caret());
    }

    @Test
    public void lUniteDIndentDeDeux() {
        // un document indenté de deux espaces : le cran en prend deux
        Replacement verdict = SmartEdit.onEnter("if (x) {\n  y", 14);
        assertNotNull(verdict);
        assertEquals("\n  ", verdict.text());
    }

    @Test
    public void laFlecheKotlinOuvreSonCran() {
        // « list.map { it ->| » : la flèche ouvre le corps du lambda
        Replacement verdict = SmartEdit.onEnter("list.map { it ->", 15);
        assertNotNull(verdict);
        assertEquals("\n    ", verdict.text());
    }
}
