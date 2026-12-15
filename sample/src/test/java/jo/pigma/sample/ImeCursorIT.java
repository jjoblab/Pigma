package jo.pigma.sample;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.inputmethod.CursorAnchorInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowInputMethodManager;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextListener;
import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

/**
 * LA FACTURE IME DE LA RÉFÉRENCE, LA LONGUE TRAÎNÉE (la vague après
 * le rapport l'éditeur tiers↔Pigma) : la mise à jour
 * de composition devient DIFFÉRENTIELLE (la croissance n'insère que
 * le suffixe, le retrait ne supprime que le surplus, l'égalité ne
 * touche rien — l'éditeur de référence (setComposingTextCompat:482-496), le commit
 * Gboard ne re-pose pas le mot déjà composé (l'anti-doublon de
 * commitTextInternal:280-304), la sélection et la région candidates
 * SE DISENT au clavier (updateSelection — l'éditeur de référence ne l'oublie pas,
 * CodeEditor.java:4594-4612), et le clavier flottant situe le
 * curseur (requestCursorUpdates → CursorAnchorInfo,
 * CodeEditor.java:1912-1949).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, shadows = ImeCursorIT.RecordingImm.class)
public final class ImeCursorIT {

    /**
     * L'ombre qui ÉCOUTE le clavier : updateSelection et
     * updateCursorAnchorInfo s'y enregistrent — le harnais y lit ce
     * que l'éditeur a dit au cadre (l'ombre de Robolectric ne tient
     * aucun relevé de ces deux appels, la nôtre les garde).
     */
    @Implements(InputMethodManager.class)
    public static class RecordingImm extends ShadowInputMethodManager {

        /** Les relevés de sélection : [début, fin, candidates, candidates]. */
        public static final List<int[]> selections = new ArrayList<>();

        /** Les ancres du curseur rendues au cadre. */
        public static final List<CursorAnchorInfo> anchors =
                new ArrayList<>();

        @Implementation
        protected void updateSelection(View view, int selStart,
                int selEnd, int candidatesStart, int candidatesEnd) {
            selections.add(new int[] {selStart, selEnd,
                    candidatesStart, candidatesEnd});
        }

        @Implementation
        protected void updateCursorAnchorInfo(View view,
                CursorAnchorInfo cursorAnchorInfo) {
            anchors.add(cursorAnchorInfo);
    
        }
    }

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

    /** L'enregistreur des mutations du tampon (la traîne des deltas). */
    private static final class MutationLog implements TextListener {
        final List<int[]> mutations = new ArrayList<>();

        @Override
        public void textChanged(TextBuffer buffer, int start,
                int removedLength, int insertedLength, int revision) {
            mutations.add(new int[] {start, removedLength, insertedLength});
        }
    }

    @Before
    public void resetRecordings() {
        RecordingImm.selections.clear();
        RecordingImm.anchors.clear();
    }

    /**
     * LA COMPOSITION SE MET À JOUR DIFFÉRENTIELLEMENT : la croissance
     * du mot composé n'insère QUE le suffixe (plus le remplacement
     * complet de la longueur du mot à chaque frappe), le retrait ne
     * supprime QUE le surplus, l'égalité ne touche RIEN (aucune
     * mutation du tampon — le remplacement d'avant re-posait le mot
     * entier à chaque frappe : un didChange de la longueur du mot
     * partait au serveur à CHAQUE lettre).
     */
    @Test
    public void compositionUpdatesAreDifferential() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "fin");
        view.caretTo(0);
        MutationLog log = new MutationLog();
        view.getBuffer().addListener(log);
        InputConnection connection = connectionOf(view);
        // la croissance lettre à lettre (la vraie marche de Gboard) :
        // « m », « mo », « mot » — chaque frappe n'insère que SA lettre
        connection.setComposingText("m", 1);
        connection.setComposingText("mo", 1);
        connection.setComposingText("mot", 1);
        // m : [0, 0, 1] ; mo : [1, 0, 1] ; mot : [2, 0, 1]
        assertEquals(3, log.mutations.size());
        assertMutation(log.mutations.get(0), 0, 0, 1);
        assertMutation(log.mutations.get(1), 1, 0, 1);
        assertMutation(log.mutations.get(2), 2, 0, 1);
        assertEquals("motfin", view.getBuffer().toString());
        // le RETRAIT : « mo » ne supprime que le « t » de trop
        connection.setComposingText("mo", 1);
        assertEquals(4, log.mutations.size());
        assertMutation(log.mutations.get(3), 2, 1, 0);
        assertEquals("mofin", view.getBuffer().toString());
        // L'ÉGALITÉ : « mo » encore — AUCUNE mutation (le tampon ne
        // bouge pas, aucune unité d'annulation ne naît)
        connection.setComposingText("mo", 1);
        assertEquals(4, log.mutations.size());
        assertEquals("mofin", view.getBuffer().toString());
        connection.finishComposingText();
    }

    /** La mutation attendue : [début, retiré, inséré]. */
    private static void assertMutation(int[] mutation, int start,
            int removed, int inserted) {
        assertEquals("début", start, mutation[0]);
        assertEquals("retiré", removed, mutation[1]);
        assertEquals("inséré", inserted, mutation[2]);
    }

    /**
     * LE COMMIT GBOARD NE RE-POSE PAS LE MOT DÉJÀ COMPOSÉ
     * (l'anti-doublon de la référence) : le texte committé commence
     * par la composition vivante et la dépasse — SEUL le suffixe se
     * pose, la composition déjà en place demeure ; le commit à
     * l'identique ne touche à RIEN (la facture
     * commitTextInternal:280-304 de l'éditeur de référence — le remplacement complet y
     * re-posait le mot pour rien).
     */
    @Test
    public void gboardCommitDoesNotDuplicateTheComposedWord() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "fin");
        view.caretTo(0);
        MutationLog log = new MutationLog();
        view.getBuffer().addListener(log);
        InputConnection connection = connectionOf(view);
        // la vraie marche de Gboard : le batch tient la composition
        // et son commit (le geste « annuler » défait le mot ENTIER)
        connection.beginBatchEdit();
        connection.setComposingText("mo", 1);
        assertEquals("mofin", view.getBuffer().toString());
        // Gboard committe le mot ENTIER après l'avoir composé : seul
        // le « t » manque — SEUL lui se pose (le « mo » déjà là ne se
        // re-pose pas)
        connection.commitText("mot", 1);
        assertEquals("motfin", view.getBuffer().toString());
        connection.endBatchEdit();
        // les mutations : l'insertion de « mo » (0,0,2), puis le
        // suffixe « t » SEUL (2,0,1) — jamais un remplacement qui
        // retirerait « mo » pour le re-poser
        assertEquals(2, log.mutations.size());
        assertMutation(log.mutations.get(0), 0, 0, 2);
        assertMutation(log.mutations.get(1), 2, 0, 1);
        // le caret vit à la fin du mot committé
        assertEquals(3, view.getCaretOffset());
        // le batch du clavier tient : UNE annulation défait le mot
        // composé ET son suffixe commit — ENSEMBLE
        view.undo();
        assertEquals("fin", view.getBuffer().toString());
    }

    /**
     * LA SÉLECTION ET LA RÉGION CANDIDATES SE DISENT AU CLAVIER :
     * l'éditeur ne rapportait JAMAIS updateSelection — le clavier
     * vivait sourd sur le curseur (Gboard relit sa région pour
     * surligner son mot). Le rapport part en fin de message : la
     * frappe pose le texte PUIS le curseur, le clavier ne lit qu'un
     * état, le dernier.
     */
    @Test
    public void selectionAndCandidatesAreReportedToTheKeyboard() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "abcdef");
        view.caretTo(0);
        InputConnection connection = connectionOf(view);
        RecordingImm.selections.clear();
        idle();
        // la pose du curseur se dit : [0, 0, -1, -1] (aucune
        // composition, aucune sélection)
        assertFalse(RecordingImm.selections.isEmpty());
        int[] first = RecordingImm.selections.get(0);
        assertEquals(0, first[0]);
        assertEquals(0, first[1]);
        assertEquals(-1, first[2]);
        assertEquals(-1, first[3]);
        // la sélection du clavier se dit : [2, 4, -1, -1]
        connection.setSelection(2, 4);
        idle();
        int[] selected = RecordingImm.selections.get(
                RecordingImm.selections.size() - 1);
        assertEquals(2, selected[0]);
        assertEquals(4, selected[1]);
        assertEquals(-1, selected[2]);
        assertEquals(-1, selected[3]);
        // la composition se dit EN RÉGION CANDIDATES : le clavier y
        // relit le mot qu'il compose (la frappe pose le texte PUIS le
        // curseur : le rapport ne porte qu'un état)
        view.caretTo(6);
        RecordingImm.selections.clear();
        connection.setComposingText("xy", 1);
        idle();
        int[] composing = RecordingImm.selections.get(
                RecordingImm.selections.size() - 1);
        // le curseur vit à la fin du mot composé : la sélection [8, 8]
        assertEquals(8, composing[0]);
        assertEquals(8, composing[1]);
        // la région candidates porte la composition vivante : [6, 8]
        assertEquals(6, composing[2]);
        assertEquals(8, composing[3]);
        connection.finishComposingText();
        idle();
        // la composition morte se dit aussi : la région candidates
        // rend (-1, -1) — le clavier ne surligne plus rien
        int[] after = RecordingImm.selections.get(
                RecordingImm.selections.size() - 1);
        assertEquals(-1, after[2]);
        assertEquals(-1, after[3]);
    }

    /**
     * LE CLAVIER FLOTTANT SITUE LE CURSEUR : requestCursorUpdates y
     * arrive — l'ancre part immédiatement (la matrice écran, la
     * plage de sélection, le texte en composition, le repère
     * d'insertion à la colonne du curseur) ; le monitor l'y porte à
     * CHAQUE mouvement (le drapeau) — la facture
     * updateCursorAnchor de la référence (CodeEditor.java:1912-1949),
     * que le mode monitor y suive AUSSI.
     */
    @Test
    public void floatingKeyboardFollowsTheCaretThroughCursorUpdates() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "abcdef");
        view.caretTo(3);
        InputConnection connection = connectionOf(view);
        // les rapports différés de la pose du curseur se vident
        // D'ABORD : la fenêtre d'observation ne compte que la demande
        idle();
        RecordingImm.anchors.clear();
        // le monitor demandé : l'ancre part maintenant et à chaque
        // mouvement
        boolean served = connection.requestCursorUpdates(
                InputConnection.CURSOR_UPDATE_MONITOR
                        | InputConnection.CURSOR_UPDATE_IMMEDIATE);
        assertTrue(served);
        assertEquals(1, RecordingImm.anchors.size());
        CursorAnchorInfo anchor = RecordingImm.anchors.get(0);
        assertEquals(3, anchor.getSelectionStart());
        assertEquals(3, anchor.getSelectionEnd());
        assertEquals(-1, anchor.getComposingTextStart());
        // le repère d'insertion vit à la colonne du curseur (la
        // chasse réelle, au padding près)
        float column = view.getPaddingLeft() + 3 * view.charWidth();
        assertEquals(column, anchor.getInsertionMarkerHorizontal(),
                0.5f);
        assertTrue((anchor.getInsertionMarkerFlags()
                & CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION) != 0);
        // LE MONITOR SUIT : le curseur bouge, l'ancre repart
        idle();
        RecordingImm.anchors.clear();
        connection.setSelection(5, 5);
        idle();
        assertEquals(1, RecordingImm.anchors.size());
        CursorAnchorInfo moved = RecordingImm.anchors.get(0);
        float column5 = view.getPaddingLeft() + 5 * view.charWidth();
        assertEquals(column5, moved.getInsertionMarkerHorizontal(),
                0.5f);
        // l'ancre du curseur porte aussi le texte en composition
        idle();
        RecordingImm.anchors.clear();
        view.caretTo(6);
        connection.setComposingText("xy", 1);
        idle();
        CursorAnchorInfo composing = RecordingImm.anchors.get(
                RecordingImm.anchors.size() - 1);
        assertEquals(6, composing.getComposingTextStart());
        assertEquals("xy", composing.getComposingText().toString());
        connection.finishComposingText();
    }

    /**
     * SANS LE MONITOR, L'ANCRE NE SUIT PAS : la demande sans le
     * drapeau veut un relevé unique — le mouvement du curseur ne
     * repart plus l'ancre (la sélection, elle, se dit toujours,
     * l'ancre ne vit que sur demande).
     */
    @Test
    public void anchorDoesNotFollowWithoutTheMonitorFlag() {
        EditorView view = prepared();
        view.setLanguage(Languages.PLAIN, "abcdef");
        view.caretTo(2);
        InputConnection connection = connectionOf(view);
        RecordingImm.anchors.clear();
        connection.requestCursorUpdates(
                InputConnection.CURSOR_UPDATE_IMMEDIATE);
        assertEquals(1, RecordingImm.anchors.size());
        // le curseur bouge : l'ancre ne repart PAS (le relevé était
        // unique — la sélection, elle, se dit toujours)
        connection.setSelection(4, 4);
        idle();
        assertEquals(1, RecordingImm.anchors.size());
        assertFalse(RecordingImm.selections.isEmpty());
        Bitmap surface = Bitmap.createBitmap(1080, 1920,
                Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(surface));
        assertNotNull(view.getBuffer());
    }
}
