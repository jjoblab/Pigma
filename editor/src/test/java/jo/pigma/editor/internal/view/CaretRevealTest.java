package jo.pigma.editor.internal.view;

import static org.junit.Assert.assertEquals;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.FoldModel;
import jo.pigma.editor.internal.layout.LayoutModel;
import org.junit.Test;

/**
 * LA RÉVÉLATION DU CURSEUR à l'éprouve (la leçon de la référence —
 * son « bring the caret into view » ne vit pas que du vertical) :
 * le saut de l'Entrée sur une longue ligne défilée ramène la
 * fenêtre au caret, la frappe au bout de la ligne y déborde, le
 * retour à la colonne zéro sur un texte défilé la ramène à gauche.
 * JVM pure : l'hôte y vit en faux complet sur la géométrie réelle.
 */
public class CaretRevealTest {

    /** L'hôte faux : la géométrie y vit en clair, la révélation s'y journalise. */
    private static final class FakeHost implements CaretAndViewport.Host {

        final TextBuffer buffer;
        final LayoutModel layout;

        int caret;
        float scrollX;
        float scrollY;

        FakeHost(TextBuffer buffer, LayoutModel layout, int caret,
                float scrollX, float scrollY) {
            this.buffer = buffer;
            this.layout = layout;
            this.caret = caret;
            this.scrollX = scrollX;
            this.scrollY = scrollY;
        }

        @Override
        public TextBuffer buffer() {
            return buffer;
        }

        @Override
        public int caret() {
            return caret;
        }

        @Override
        public void setCaret(int offset) {
            caret = offset;
        }

        @Override
        public void clearSelectionAnchor() {
        }

        @Override
        public void revealCaret() {
        }

        @Override
        public void moveCaretVertically(int lines) {
        }

        @Override
        public void ensureCaretVisible() {
        }

        @Override
        public void invalidate() {
        }

        @Override
        public void syncLayoutMetrics() {
        }

        @Override
        public float revealLine(int line, float topInset, float bottomInset) {
            return layout.revealLine(line, scrollY, 0.0f, bottomInset);
        }

        @Override
        public void setScrollY(float value) {
            scrollY = value;
        }

        @Override
        public void setScrollX(float value) {
            scrollX = value;
        }

        @Override
        public float maxScrollX() {
            return layout.maxScrollX(viewWidth() - paddingLeft() - paddingRight());
        }

        @Override
        public float viewWidth() {
            // la vue : 14 colonnes de texte (le caret y vit en colonnes lisibles)
            return 140.0f;
        }

        @Override
        public float paddingRight() {
            return 0.0f;
        }

        @Override
        public float stickyBandBottom() {
            return 0.0f;
        }

        @Override
        public float scrollX() {
            return scrollX;
        }

        @Override
        public float scrollY() {
            return scrollY;
        }

        @Override
        public float lineHeight() {
            return 10.0f;
        }

        @Override
        public float charWidth() {
            return 10.0f;
        }

        @Override
        public float paddingTop() {
            return 0.0f;
        }

        @Override
        public float paddingLeft() {
            return 0.0f;
        }

        @Override
        public int lineOfVisibleIndex(int index) {
            return index;
        }
    }

    /** Le faux neuf : une ligne longue (60 colonnes), la vue en voit 14. */
    private static FakeHost host(String line, int caret, float scrollX) {
        TextBuffer buffer = TextBuffer.create(line);
        LayoutModel layout = new LayoutModel(buffer, new FoldModel());
        layout.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 100.0f));
        return new FakeHost(buffer, layout, caret, scrollX, 0.0f);
    }

    /**
     * LE SAUT DE L'ENTRÉE SUR UNE LIGNE DÉFILÉE (le symptôme du
     * terrain : « en appuyant sur enter pour aller à la ligne…
     * il doit aussi y avoir un Scroll automatique pour voir le
     * caret ») : la colonne zéro vit à GAUCHE de la fenêtre — la
     * révélation la ramène, avec SA marge de trois caractères.
     */
    @Test
    public void lentreeDefileeRameneLeCadreAuCaret() {
        FakeHost fake = host("x".repeat(60) + "\n", 61, 300.0f);
        new CaretAndViewport(fake).ensureCaretVisible();
        // le caret (colonne 0) à gauche du bord : la fenêtre revient à
        // lui moins TROIS colonnes de marge
        assertEquals(0.0f, fake.scrollX, 0.0f);
    }

    /** La frappe au BOUT de la ligne déborde à droite : la fenêtre
     * avance pour le voir, TROIS colonnes d'air au bord. */
    @Test
    public void laFinDeRangeeDebordeALaDroite() {
        // caret en colonne 17, la fenêtre (défilée de 4) montre les
        // colonnes 4 à 18 : il déborde
        FakeHost fake = host("x".repeat(60), 17, 40.0f);
        new CaretAndViewport(fake).ensureCaretVisible();
        // la fenêtre saute pour le voir : scrollX = caretX - largeur + marge
        assertEquals(17 * 10.0f - 140.0f + 30.0f, fake.scrollX, 0.001f);
    }

    /** Le curseur DÉJÀ VISIBLE ne bouge rien (la révélation se tait). */
    @Test
    public void leCaretVisibleNeBougeRien() {
        FakeHost fake = host("x".repeat(60), 10, 20.0f);
        new CaretAndViewport(fake).ensureCaretVisible();
        assertEquals(20.0f, fake.scrollX, 0.0f);
    }

    /** La révélation verticale garde UNE RANGÉE d'air au bord bas
     * (la leçon de la référence : le saut de l'Entrée y respire). */
    @Test
    public void laRevelationVerticaleGardeUneRangeeDair() {
        TextBuffer buffer = TextBuffer.create(String.join("\n",
                "un", "deux", "trois", "quatre", "cinq", "six",
                "sept", "huit", "neuf", "dix", "onze", "douze"));
        LayoutModel layout = new LayoutModel(buffer, new FoldModel());
        // 10 rangées visibles
        layout.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 100.0f));
        // le caret à la ligne 9 (la DERNIÈRE rangée visible au scroll 0) :
        // sa révélation le descend d'UNE rangée d'air
        FakeHost fake = new FakeHost(buffer, layout,
                buffer.getLineStart(9), 0.0f, 0.0f);
        new CaretAndViewport(fake).ensureCaretVisible();
        assertEquals(10.0f, fake.scrollY, 0.0f);
    }
}
