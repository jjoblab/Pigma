package jo.pigma.editor.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * LA FRAPPE PROGRAMMATIQUE à l'éprouve : la barre de symboles doit
 * taper EXACTEMENT comme le clavier — la paire se ferme, le fermant
 * se saute, la citation s'apparie, la paire vide s'efface entière,
 * la sélection se remplace, l'Entrée s'indente. Le contrat y vit en
 * faux complet sur un tampon de chaîne : les gestes s'y
 * journalisent, les unités d'annulation s'y comptent (le batch en
 * groupe).
 */
public class SmartTyperTest {

    /** La frappe d'un caractère sur le texte donné. */
    private static FakeEditorContract typed(String doc, int caret, char ch) {
        FakeEditorContract fake = new FakeEditorContract(doc, caret);
        new SmartTyper(fake).typeChar(ch);
        return fake;
    }

    @Test
    public void laParentheseSeFermeDepuisLaBarre() {
        // LE SYMPTÔME : « ( » depuis la barre n'ajoutait PAS le fermant
        // (l'insertion directe contournait l'édition intelligente)
        FakeEditorContract fake = typed("fun main ", 9, '(');
        assertEquals("fun main ()", fake.text());
        assertEquals(10, fake.caret);
    }

    @Test
    public void lAccoladeSeFermeDepuisLaBarre() {
        FakeEditorContract fake = typed("fun main()", 10, '{');
        assertEquals("fun main(){}", fake.text());
        assertEquals(11, fake.caret);
    }

    @Test
    public void laCitationSApparieDepuisLaBarre() {
        FakeEditorContract fake = typed("val s = ", 8, '"');
        assertEquals("val s = \"\"", fake.text());
        assertEquals(9, fake.caret);
    }

    @Test
    public void leFermantSeSauteDepuisLaBarre() {
        FakeEditorContract fake = typed("()", 1, ')');
        assertEquals("()", fake.text());
        assertEquals(2, fake.caret);
        // le saut ne touche pas au tampon : AUCUNE édition journalisée
        assertTrue(fake.journal.isEmpty());
    }

    @Test
    public void laSelectionVivanteSeRemplace() {
        // la référence remplace la sélection par la frappe (elle
        // n'encadre pas) : la barre fait pareil que le clavier
        FakeEditorContract fake = new FakeEditorContract("val n = abc", 11);
        fake.setSelection(8, 11);
        new SmartTyper(fake).typeChar('(');
        assertEquals("val n = (", fake.text());
        assertEquals(9, fake.caret);
    }

    @Test
    public void laPaireVideSEffaceEntiereDepuisLaBarre() {
        FakeEditorContract fake = new FakeEditorContract("()", 1);
        new SmartTyper(fake).pressBackspace();
        assertEquals("", fake.text());
        assertEquals(0, fake.caret);
    }

    @Test
    public void laPairePoseeVitEnUnSeulGeste() {
        FakeEditorContract fake = new FakeEditorContract("", 0);
        new SmartTyper(fake).typeChar('(');
        // la paire vit en UNE édition (un seul geste au journal : le
        // tampon ne reçoit qu'un remplacement)
        assertEquals(1, fake.journal.size());
    }

    @Test
    public void laSuppressionOrdinaireDepuisLaBarre() {
        FakeEditorContract fake = new FakeEditorContract("abc", 2);
        new SmartTyper(fake).pressBackspace();
        assertEquals("ac", fake.text());
        assertEquals(1, fake.caret);
    }

    @Test
    public void laCarteAChampPrendLEffacementDabord() {
        FakeEditorContract fake = new FakeEditorContract("()", 1);
        fake.backspaceTaken = true;
        new SmartTyper(fake).pressBackspace();
        assertEquals("()", fake.text());
        assertTrue(fake.journal.isEmpty());
    }

    @Test
    public void laTabulationPoseSonUniteDEspaces() {
        FakeEditorContract fake = new FakeEditorContract("fun", 3);
        new SmartTyper(fake).pressTab(4);
        assertEquals("fun    ", fake.text());
        assertEquals(7, fake.caret);
    }

    @Test
    public void laTabulationPoseLeFantomeDabord() {
        FakeEditorContract fake = new FakeEditorContract("fun", 3);
        fake.ghostTaken = true;
        new SmartTyper(fake).pressTab(4);
        assertEquals("fun", fake.text());
    }

    @Test
    public void lExtraitLongSePoseEnUnSeulGeste() {
        FakeEditorContract fake = new FakeEditorContract("a", 1);
        new SmartTyper(fake).typeText("bcd");
        assertEquals("abcd", fake.text());
        assertEquals(4, fake.caret);
        assertEquals(1, fake.journal.size());
    }

    @Test
    public void leCrochetOrphelinNeFermePasDepuisLaBarre() {
        // l'équilibre des signes gouverne aussi la barre : le fermant
        // final attend son ouvrant
        FakeEditorContract fake = new FakeEditorContract(
                "fun main() \n    code\n}", 11);
        new SmartTyper(fake).typeChar('{');
        // null verdict → insertion ordinaire du seul « { »
        assertEquals("fun main() {\n    code\n}", fake.text());
    }

    @Test
    public void laBaliseNeFermePasSAccoladePointue() {
        // « < » et « > » ne forment pas une paire auto-fermée (la
        // référence ne les ferme pas : ce sont des comparaisons en
        // code, la balise se referme à la main)
        FakeEditorContract fake = typed("<TextView", 9, '<');
        assertEquals("<TextView<", fake.text());
    }

    // ------------------------------------------- l'Entrée (le retour indenté)

    @Test
    public void lEntreeDepuisLaBarreIndenteLOuvranT() {
        // LE SYMPTÔME DU TERRAIN : « class … ComponentActivity() { | »
        // puis Entrée — le caret tombait en colonne 0 (l'insertion
        // directe posait un saut nu)
        FakeEditorContract fake = new FakeEditorContract(
                "class MainActivity : ComponentActivity() { ", 43);
        new SmartTyper(fake).pressEnter();
        assertEquals("class MainActivity : ComponentActivity() {\n    ",
                fake.text());
        assertEquals(47, fake.caret);
    }

    @Test
    public void leSautCommittEPrendLaVoieDeLEntree() {
        // le « \n » committé par un clavier logiciel (le chemin
        // commitText) s'insérait NU — il vit maintenant pareil que
        // l'événement clavier
        FakeEditorContract fake = new FakeEditorContract(
                "class MainActivity : ComponentActivity() { ", 43);
        new SmartTyper(fake).typeChar('\n');
        assertEquals("class MainActivity : ComponentActivity() {\n    ",
                fake.text());
        assertEquals(47, fake.caret);
    }

    @Test
    public void lEntreeEtaleLaPaireVideSurTroisRangees() {
        FakeEditorContract fake = new FakeEditorContract("fun a() {}", 9);
        new SmartTyper(fake).pressEnter();
        assertEquals("fun a() {\n    \n}", fake.text());
        assertEquals(14, fake.caret);
    }

    @Test
    public void laSelectionSeRemplacePuisLEntreeSIndente() {
        // la sélection vivante se remplace, l'Entrée s'indente — les
        // DEUX gestes ne forment qu'UNE unité d'annulation (le
        // batch les groupe : E1, E1)
        FakeEditorContract fake = new FakeEditorContract(
                "fun a() { sel }", 9);
        fake.setSelection(10, 13);
        new SmartTyper(fake).pressEnter();
        // la sélection « sel » s'efface, l'accolade fermante descend
        // sur SA rangée, le caret ouvre le corps
        assertEquals("fun a() {\n    \n}", fake.text());
        assertEquals(2, fake.journal.size());
        assertEquals("E1", fake.journal.get(0));
        assertEquals("E1", fake.journal.get(1));
        assertEquals(0, fake.batchDepth);
    }

    @Test
    public void laCarteAChampPrendLaValidationDabord() {
        FakeEditorContract fake = new FakeEditorContract("fun a() {", 9);
        fake.enterTaken = true;
        new SmartTyper(fake).pressEnter();
        assertEquals("fun a() {", fake.text());
        assertTrue(fake.journal.isEmpty());
    }

    @Test
    public void laCarteDeCompletionPrendLaValidationEnsuite() {
        FakeEditorContract fake = new FakeEditorContract("fun a() {", 9);
        fake.completionTaken = true;
        new SmartTyper(fake).pressEnter();
        assertEquals("fun a() {", fake.text());
        assertTrue(fake.journal.isEmpty());
    }

    @Test
    public void lEntreeNueSurUneRangeeSimple() {
        FakeEditorContract fake = new FakeEditorContract("foo", 3);
        new SmartTyper(fake).pressEnter();
        assertEquals("foo\n", fake.text());
        assertEquals(4, fake.caret);
    }

    @Test
    public void leCommitDeValidationPoseLeCandidatPuisSeTape() {
        // LE CARACTÈRE DE VALIDATION (les commitCharacters du
        // protocole) : le candidat RETENU se pose D'ABORD — le
        // caractère se tape APRÈS lui, par sa voie ORDINAIRE (la
        // paire intelligente y vit aussi)
        FakeEditorContract fake = new FakeEditorContract("val pre", 7);
        fake.commitCharacters = "(";
        new SmartTyper(fake).typeChar('(');
        assertTrue("le candidat s'est posé avant l'édition",
                fake.journal.get(0).equals("C("));
        assertEquals("la paire intelligente vit après la pose",
                "val pre()", fake.text());
        assertEquals(8, fake.caret);
        // le caractère ORDINAIRE ne pose rien (la frappe demeure)
        FakeEditorContract ordinaire = new FakeEditorContract("val pre", 7);
        ordinaire.commitCharacters = "(";
        new SmartTyper(ordinaire).typeChar('x');
        assertTrue("le caractère ordinaire ne pose pas de candidat",
                ordinaire.journal.isEmpty()
                        || !ordinaire.journal.get(0).startsWith("C"));
        assertEquals("val prex", ordinaire.text());
    }
}
