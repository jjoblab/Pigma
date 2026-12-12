package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.InputConnection;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LA FACTURE IME DE LA RÉFÉRENCE (chantier 162, le terrain du jour
 * trois : « l'IME n'est pas aussi bien géré que Sora editor ») : la
 * composition d'un clavier vaut UNE unité d'annulation, sa région se
 * décale aux éditions externes, l'emoji se supprime ENTIER, la
 * position du clavier se joue, le texte extrait s'y lit.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class ImeBatchIT {

    /** La vue mesurée, disposée, dessinée — le parcours réel. */
    private EditorView prepared() {
        Activity activity = Robolectric.setupActivity(MainActivity.class);
        EditorView view = new EditorView(activity);
        activity.setContentView(view, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1920,
                        android.view.View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 1080, 1920);
        return view;
    }

    /** La connexion d'entrée de la vue (le chemin du clavier). */
    private InputConnection connectionOf(EditorView view) {
        return view.onCreateInputConnection(new EditorInfo());
    }

    private void idle() {
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
    }

    /**
     * LA COMPOSITION VAUT UNE UNITÉ D'ANNULATION : Gboard y compose
     * lettre par lettre sous batch — le geste « annuler » défait le
     * MOT ENTIER (le terrain : l'annulation y défaisait lettre par
     * lettre, la facture de la référence y groupe la composition en
     * MultiAction atomique).
     */
    @Test
    public void composedWordUndoesAsOneUnit() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "fin");
        view.caretTo(0);
        InputConnection connection = connectionOf(view);
        // LA COMPOSITION D'UN CLAVIER : batch ouvert, trois mises à
        // jour de la composition, le commit, batch fermé
        connection.beginBatchEdit();
        connection.setComposingText("a", 1);
        connection.setComposingText("ab", 1);
        connection.setComposingText("mot", 1);
        connection.commitText("mot", 1);
        connection.endBatchEdit();
        idle();
        assertEquals("motfin", view.getBuffer().toString());
        // UNE annulation défait le mot composé ENTIER
        view.undo();
        assertEquals("fin", view.getBuffer().toString());
        // le rétablissement ramène le mot entier
        view.redo();
        assertEquals("motfin", view.getBuffer().toString());
    }

    /**
     * LA RÉGION DE COMPOSITION SE DÉCALE aux éditions externes : un
     * remplacement posé AVANT la composition pendant qu'elle vit —
     * la mise à jour suivante du clavier remplace SA plage, pas une
     * plage périmée (le miroir du ComposingText de la référence).
     */
    @Test
    public void composingRegionShiftsOnExternalEdit() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "a   b");
        view.caretTo(2);
        InputConnection connection = connectionOf(view);
        connection.setComposingText("xy", 1);
        // « a xy  b » : la composition vit à [2, 4)
        assertEquals("a xy  b", view.getBuffer().toString());
        // l'édition EXTERNE (un correctif LSP, un fantôme) : « a »
        // devient « une » — le delta (+2) DÉCALE la composition
        view.applyEdit(0, 1, "une");
        idle();
        // la composition suit : sa prochaine mise à jour remplace
        // « xy » à SA place neuve [4, 6), jamais une plage périmée
        connection.setComposingText("xyz", 1);
        assertEquals("une xyz  b", view.getBuffer().toString());
        connection.finishComposingText();
    }

    /**
     * L'EMOJI SE SUPPRIME ENTIER : le retour arrière devant un emoji
     * (une paire de substitution) emporte les DEUX unités UTF-16 —
     * jamais la moitié d'un emoji ne reste orpheline.
     */
    @Test
    public void backspaceRemovesTheWholeEmoji() {
        EditorView view = prepared();
        // « voici 😀 ! » — l'emoji vit en paire de substitution
        String emoji = new String(Character.toChars(0x1F600));
        view.setLanguage(Languages.PLAIN, "voici " + emoji + "!");
        view.caretTo("voici ".length() + emoji.length());
        InputConnection connection = connectionOf(view);
        connection.deleteSurroundingText(1, 0);
        idle();
        assertEquals("voici !", view.getBuffer().toString());
    }

    /**
     * L'EMOJI COMPOSÉ se supprime ENTIER : le ZWJ et le cluster qui
     * précède partent AVEC (la famille composée ne survit pas
     * amputée — la machine à états de la référence).
     */
    @Test
    public void backspaceRemovesTheComposedEmojiFamily() {
        EditorView view = prepared();
        String adult = new String(Character.toChars(0x1F468));   // l'adulte
        String zwj = "\u200D";
        String child = new String(Character.toChars(0x1F466));  // l'enfant
        String family = adult + zwj + child;
        view.setLanguage(Languages.PLAIN, "a " + family + " b");
        view.caretTo("a ".length() + family.length());
        InputConnection connection = connectionOf(view);
        connection.deleteSurroundingText(1, 0);
        idle();
        assertEquals("a  b", view.getBuffer().toString());
    }

    /**
     * LA POSITION DU CLAVIER SE JOUE : le commit à position positive
     * compte depuis la FIN du texte posé, le négatif depuis son
     * début — le protocole y dit, l'éditeur y obéit.
     */
    @Test
    public void commitPositionsTheCaretAsAsked() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "motcle");
        view.caretTo(0);
        InputConnection connection = connectionOf(view);
        // positif 1 : la fin du texte posé (le geste ordinaire)
        connection.commitText("###", 1);
        assertEquals("###motcle", view.getBuffer().toString());
        assertEquals(3, view.getCaretOffset());
        // négatif -1 : une unité AVANT le début du texte posé
        connection.commitText("!!!", -1);
        assertEquals("###!!!motcle", view.getBuffer().toString());
        assertEquals(2, view.getCaretOffset());
    }

    /**
     * LE TEXTE EXTRAIT se lit (le mode extrait des claviers en
     * paysage) : le document court part entier, la sélection s'y
     * pose — jamais la liaison ne porte un hors normes.
     */
    @Test
    public void extractedTextCarriesTheDocumentAndSelection() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "du texte court");
        view.caretTo(3);
        InputConnection connection = connectionOf(view);
        ExtractedText extracted = connection.getExtractedText(null, 0);
        assertEquals("du texte court", extracted.text.toString());
        assertEquals(3, extracted.selectionStart);
        Bitmap surface = Bitmap.createBitmap(1080, 1920,
                Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(surface));
        assertFalse(extracted.text.toString().isEmpty());
    }
}
