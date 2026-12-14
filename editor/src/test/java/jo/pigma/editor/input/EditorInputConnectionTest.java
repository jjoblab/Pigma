package jo.pigma.editor.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * LA CONNEXION DU CLAVIER à l'éprouve : les chemins d'Entrée (le
 * « \n » committé par le protocole, la touche action) vivent PAREIL
 * — l'Entrée s'indente après un ouvrant, aucun ne pose un saut de
 * ligne nu (le terrain : le commit du clavier logiciel insérait
 * « \n » sans indentation, la touche par événements indentait).
 * L'événement clavier (KEYCODE_ENTER par sendKeyEvent) partage le
 * MÊME typer que la touche action — l'accès final du KeyEvent
 * interdit son talon JVM, la voie commune s'y prouve ici.
 */
public class EditorInputConnectionTest {

    /** La connexion sur un faux contrat (le tampon y vit en chaîne). */
    private static EditorInputConnection connection(FakeEditorContract fake) {
        return new EditorInputConnection(null, fake);
    }

    @Test
    public void leCommitDuSautIndenteAprEsLouvranT() {
        // LE SYMPTÔME : le clavier logiciel commet « \n » (le chemin
        // commitText) — le saut s'insérait NU, le caret tombait en
        // colonne 0
        FakeEditorContract fake = new FakeEditorContract(
                "class MainActivity : ComponentActivity() { ", 43);
        connection(fake).commitText("\n", 1);
        assertEquals("class MainActivity : ComponentActivity() {\n    ",
                fake.text());
        assertEquals(47, fake.caret);
    }

    @Test
    public void leCommitDUneParentheseFermeSaPaire() {
        // le commit d'un caractère unique vit PAREIL que la barre :
        // la paire se ferme, le caret vit ENTRE les deux signes
        FakeEditorContract fake = new FakeEditorContract("fun main ", 9);
        connection(fake).commitText("(", 1);
        assertEquals("fun main ()", fake.text());
        assertEquals(10, fake.caret);
    }

    @Test
    public void laToucheActionIndente() {
        // la touche action du clavier (le clavier Gboard sans sa
        // barre) vit PAREIL que le commit : l'Entrée s'indente
        FakeEditorContract fake = new FakeEditorContract(
                "class MainActivity : ComponentActivity() { ", 43);
        connection(fake).performEditorAction(0);
        assertEquals("class MainActivity : ComponentActivity() {\n    ",
                fake.text());
        assertEquals(47, fake.caret);
    }

    @Test
    public void laSuppressionAutourEffaceLaPaireVide() {
        // le chemin deleteSurroundingText des claviers (Gboard y
        // passe pour le retour arrière) — la paire vide s'efface
        // ENTIÈRE aussi
        FakeEditorContract fake = new FakeEditorContract("()", 1);
        connection(fake).deleteSurroundingText(1, 0);
        assertEquals("", fake.text());
    }

    @Test
    public void leCommitPendantLaCompositionRemplaceLaRegion() {
        // la composition vivante garde son remplacement ordinaire
        // (le protocole : la région composée se remplace) — le saut
        // ne prend PAS la voie de l'Entrée pendant une composition
        FakeEditorContract fake = new FakeEditorContract("abc", 3);
        connection(fake).setComposingText("d", 1);
        assertEquals("abcd", fake.text());
        assertEquals(4, fake.caret);
    }

    @Test
    public void laCarteAChampPrendLeffacementDuClavier() {
        // le chemin deleteSurroundingText des claviers (Gboard y
        // passe pour le retour arrière) : la carte à champ prend
        // l'effacement AVANT le tampon
        FakeEditorContract fake = new FakeEditorContract("()", 1);
        fake.backspaceTaken = true;
        connection(fake).deleteSurroundingText(1, 0);
        assertEquals("()", fake.text());
        assertTrue(fake.journal.isEmpty());
    }
}
