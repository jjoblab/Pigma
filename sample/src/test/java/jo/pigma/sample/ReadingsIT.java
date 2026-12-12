package jo.pigma.sample;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;
import java.util.concurrent.TimeUnit;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.AnalysisBridge.DiagnosticEntry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * LES QUATRE LECTURES de l'hôte à la trame réelle (mode graphique
 * NATIF) : la recherche insensible à la casse, les entrées de
 * diagnostic, la composition IME et les mots propres du blame — la
 * lacune de preuve du doc 126 (aucune preuve dédiée de ces lectures)
 * s'y ferme, chaque fait se lit au harnais.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ReadingsIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

    /**
     * L'écran de démonstration se construit, la vue respire, la
     * première trame se paie.
     */
    private void arrive() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        editor = findEditor(root);
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        editor.awaitBackgroundFill(20_000L);
        editor.setSelection(0, 0);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
        frame();
    }

    /** Dessine une trame fraîche sur le vrai canevas natif. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Le looper principal se vide (les travaux différés s'y joignent). */
    private void idle() {
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()).idle();
    }

    /** Le sommeil silencieux (l'analyse amortie y passe). */
    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * LA RECHERCHE DISTINGUE LA CASSE : « CLASS » sans la casse
     * trouve le « class » de la démo, avec la casse n'en trouve
     * aucun.
     */
    @Test
    public void searchReadsCaseSensitivity() {
        arrive();
        editor.search("CLASS", true);
        assertEquals("la recherche sensible à la casse ne trouve rien",
                0, editor.searchFlows().searchMatchCount());
        editor.search("CLASS", false);
        assertTrue("la recherche insensible à la casse trouve la classe ("
                + editor.searchFlows().searchMatchCount() + ")",
                editor.searchFlows().searchMatchCount() >= 1);
        editor.search("");
        assertEquals("la recherche vide se rend", 0,
                editor.searchFlows().searchMatchCount());
    }

    /**
     * LES ENTRÉES DE DIAGNOSTIC portent la ligne, la plage et le
     * message : l'accolade fermante en trop s'y lit, l'hôte y bâtit
     * son panneau sans re-analyser.
     */
    @Test
    public void diagnosticEntriesCarryLineAndMessage() {
        arrive();
        assertEquals("la démo part propre", 0, editor.analysisBridge().diagnosticCount());
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        editor.caretTo(editor.getBuffer().length());
        connection.commitText("}", 1);
        // l'analyse est amortie : la passe repart à l'échéance, les
        // diagnostics de paire arrivent (la file s'y draine)
        sleepQuietly(400);
        idle();
        frame();
        idle();
        frame();
        assertTrue("l'accolade en trop diagnostique ("
                + editor.analysisBridge().diagnosticCount() + ")", editor.analysisBridge().diagnosticCount() >= 1);
        List<DiagnosticEntry> entries = editor.analysisBridge().diagnosticEntries();
        assertEquals("les entrées suivent le compte", editor.analysisBridge().diagnosticCount(),
                entries.size());
        DiagnosticEntry entry = entries.get(entries.size() - 1);
        assertTrue("la ligne se lit", entry.line() >= 0);
        assertTrue("la plage se lit", entry.end() >= entry.start()
                && entry.start() >= 0);
        assertTrue("le message se lit", entry.message() != null
                && !entry.message().isEmpty());
        // le retour au texte propre (le scénario repart) : l'analyse
        // amortie passe aussi après l'annulation
        editor.getUndoStack().undo();
        sleepQuietly(400);
        idle();
        frame();
        idle();
        frame();
        assertEquals("l'annulation rend la démo propre", 0,
                editor.analysisBridge().diagnosticCount());
    }

    /**
     * LA COMPOSITION IME se lit : fausse au repos, vraie pendant la
     * composition, fausse à sa fin.
     */
    @Test
    public void composingReadsAtTheCaret() {
        arrive();
        assertFalse("aucune composition au repos", editor.imeReporter().isComposing());
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        editor.setSelection(0, 0);
        connection.setComposingText("ab", 1);
        frame();
        assertTrue("la composition vit pendant l'écriture", editor.imeReporter().isComposing());
        connection.finishComposingText();
        frame();
        assertFalse("la composition finie ne vit plus", editor.imeReporter().isComposing());
    }

    /**
     * LES MOTS PROPRES peignent le récit : « UNCOMMITTED » posé par
     * l'hôte vit à la fin de la ligne ajoutée où le caret repose —
     * la localisation du filet se lit à l'encre.
     */
    @Test
    public void ownWordsPaintTheBlame() {
        arrive();
        // le récit du dépôt : la base égale la démo, le fournisseur
        // raconte la référence — la ligne AJOUTÉE porte le mot propre
        editor.setChangeBase(editor.getBuffer().toString());
        editor.setBlameProvider(line -> "la référence");
        editor.completionEngine().setOwnWords("UNCOMMITTED", null, null, null);
        // une ligne ajoutée : le caret y repose (le repos seul montre
        // le récit)
        int at = editor.getBuffer().getLineEnd(2);
        InputConnection connection =
                editor.onCreateInputConnection(new EditorInfo());
        editor.caretTo(at);
        connection.commitText("\n// ajoute", 1);
        frame();
        editor.awaitBackgroundFill(20_000L);
        // le repos du caret (450 ms) : l'horloge du harnais y avance
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(600, TimeUnit.MILLISECONDS);
        frame();
        int row = 3;
        int y1 = (int) (editor.getPaddingTop()
                + row * editor.lineHeight()) + 1;
        int y2 = y1 + 22;
        int x1 = (int) (editor.getPaddingLeft()
                + 12 * editor.charWidth());
        int x2 = x1 + 30 * (int) editor.charWidth();
        int background = surface.getPixel(5, y1);
        int ink = 0;
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                if (surface.getPixel(x, y) != background) {
                    ink++;
                }
            }
        }
        assertTrue("le mot propre du blame vit à la fin de la ligne ("
                + ink + " pixels)", ink >= 3);
        // le retour au texte propre (le scénario repart)
        editor.getUndoStack().undo();
        editor.setChangeBase(null);
        editor.setBlameProvider(null);
        frame();
    }

    private static EditorView findEditor(android.view.View view) {
        if (view instanceof EditorView found) {
            return found;
        }
        if (view instanceof ViewGroup group) {
            for (int at = 0; at < group.getChildCount(); at++) {
                EditorView found = findEditor(group.getChildAt(at));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
