package jo.pigma.editor.internal.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Paint;
import android.graphics.Rect;
import org.junit.Test;

/**
 * LES BORNES DU CLIGNOTEMENT : la géométrie du rectangle sale du
 * demi-cycle du curseur — miroir exact du dessin (le caret, la
 * hauteur du glyphe, la translation du défilement retirée : les
 * bornes vivent chez la vue) et ses refus (le caret défilé hors
 * fenêtre, caché par un pli, le curseur de dépôt hors cadre).
 *
 * <p>Le faux hôte y détient la géométrie : un corps de texte
 * monospace d'une colonne de 10 px, une police de −25 à +7 px, une
 * ligne de 37 px, la gouttière de 160 px, un cadre de 1080 px.</p>
 */
public final class CaretDirtyBoundsTest {

    /** LE CLIGNOTEMENT N'EST PAS LA PHASE : le rectangle couvre le
     * curseur allumé comme éteint — la géométrie seule s'y éprouve. */
    @Test
    public void boundsCoverTheGlyphOfTheCaretColumn() {
        OverlayPainter painter = new OverlayPainter(host(), new Paint());
        Rect out = new Rect();
        assertTrue(painter.caretDirtyBounds(out));
        // la barre : la colonne du caret moins la marge, la
        // hauteur du GLYPHE (jamais la ligne entière)
        assertEquals(159, out.left);
        assertEquals(165, out.right);
        assertEquals(36, out.top);
        assertEquals(60, out.bottom);
    }

    /** LE DÉFILEMENT HORIZONTAL se retire : les bornes vivent aux
     * coordonnées de la VUE (le dessin vit dans sa translation). */
    @Test
    public void horizontalScrollMovesTheBoundsWithTheView() {
        FakeHost host = host();
        host.scrollX = 60.0f;
        OverlayPainter painter = new OverlayPainter(host, new Paint());
        Rect out = new Rect();
        assertTrue(painter.caretDirtyBounds(out));
        assertEquals(99, out.left);
        assertEquals(105, out.right);
    }

    /** LE CARET HORS FENÊTRE ne rapporte rien à repeindre (il est
     * défilé au-delà de la dernière ligne visible). */
    @Test
    public void caretBeyondTheWindowReportsNothing() {
        FakeHost host = host();
        host.caret = 90;
        host.lineOf = 9;
        host.lastVisible = 5;
        OverlayPainter painter = new OverlayPainter(host, new Paint());
        assertFalse(painter.caretDirtyBounds(new Rect()));
    }

    /** LE CURSEUR DE DÉPÔT : pendant le traîné-déposé, les bornes
     * suivent LE POINT DE DÉPÔT (la même géométrie que le dessin). */
    @Test
    public void draggingTakesTheDropOffsetInsteadOfTheCaret() {
        FakeHost host = host();
        host.dragging = true;
        host.drop = 3;
        OverlayPainter painter = new OverlayPainter(host, new Paint());
        Rect out = new Rect();
        assertTrue(painter.caretDirtyBounds(out));
        assertEquals(189, out.left);
        assertEquals(195, out.right);
    }

    /** LE CURSEUR DÉFILÉ HORS DU CADRE : entièrement à gauche ou à
     * droite du cadre, il ne rapporte rien (la borne vide ne sert
     * pas — l'appelant retombe à la trame pleine). */
    @Test
    public void caretScrolledOutOfTheFrameReportsNothing() {
        FakeHost host = host();
        host.scrollX = 2_000.0f;
        OverlayPainter painter = new OverlayPainter(host, new Paint());
        assertFalse(painter.caretDirtyBounds(new Rect()));
    }

    // ------------------------------------------------------------ le faux hôte

    /** L'hôte de l'éprouvette : la géométrie d'un écran de harnais. */
    private FakeHost host() {
        return new FakeHost();
    }

    /** La géométrie fausse (les champs s'y posent au berceau). */
    private static final class FakeHost implements OverlayPainter.Host {

        int caret;
        int drop = -1;
        int lineOf;
        int lastVisible = 50;
        boolean dragging;
        float scrollX;

        @Override
        public int caret() {
            return caret;
        }

        @Override
        public int length() {
            return 10_000;
        }

        @Override
        public int selectionStart() {
            return 0;
        }

        @Override
        public int selectionEnd() {
            return 0;
        }

        @Override
        public boolean hasSelection() {
            return false;
        }

        @Override
        public boolean isTextDragging() {
            return dragging;
        }

        @Override
        public int dropOffset() {
            return drop;
        }

        @Override
        public int lineOfOffset(int offset) {
            return lineOf;
        }

        @Override
        public int lineStart(int line) {
            return 0;
        }

        @Override
        public boolean isHidden(int line) {
            return false;
        }

        @Override
        public int firstVisibleLine() {
            return 0;
        }

        @Override
        public int lastVisibleLine() {
            return lastVisible;
        }

        @Override
        public int visibleIndexOf(int line) {
            return line;
        }

        @Override
        public float[] handleCenter(int offset) {
            return new float[2];
        }

        @Override
        public Paint squigglePaint() {
            return new Paint();
        }

        @Override
        public Paint handlePaint() {
            return new Paint();
        }

        @Override
        public Paint handleCorePaint() {
            return new Paint();
        }

        @Override
        public float squiggleBottom(float baseline) {
            return baseline + 2.0f;
        }

        @Override
        public float caretWidth() {
            return 4.0f;
        }

        @Override
        public boolean caretLit() {
            return true;
        }

        @Override
        public float fontBottom() {
            return 7.0f;
        }

        @Override
        public float charWidth() {
            return 10.0f;
        }

        @Override
        public float lineHeight() {
            return 37.0f;
        }

        @Override
        public float fontTop() {
            return -25.0f;
        }

        @Override
        public float scrollX() {
            return scrollX;
        }

        @Override
        public float scrollY() {
            return 0.0f;
        }

        @Override
        public float paddingTop() {
            return 32.0f;
        }

        @Override
        public float paddingLeft() {
            return 160.0f;
        }

        @Override
        public float dp(int value) {
            return 2.0f * value;
        }

        @Override
        public float viewportWidth() {
            return 1_080.0f;
        }
    }
}
