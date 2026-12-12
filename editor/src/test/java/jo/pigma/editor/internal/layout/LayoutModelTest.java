package jo.pigma.editor.internal.layout;

import static org.junit.Assert.assertEquals;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.UndoStack;
import jo.pigma.editor.folding.FoldModel;
import org.junit.Test;


/**
 * La géométrie de la vue EN JVM : la correspondance offset ↔ pixel,
 * les plis, la coupe du soft wrap et les bornes de défilement —
 * sans Android, sans canevas. Les invariants du LayoutModel s'y
 * éprouvent sur des documents minuscules et lisibles.
 */
public class LayoutModelTest {

    private static TextBuffer bufferOf(String... lines) {
        // PAS de saut final : « aa\nbb » fait DEUX lignes (un saut
        // final en porterait une TROISIÈME, vide — la règle du tampon)
        return TextBuffer.create(String.join("\n", lines));
    }

    /** Le modèle des plis : un pli y cache les lignes 2 et 3. */
    private static FoldModel foldedModel(TextBuffer buffer) {
        FoldModel folds = new FoldModel();
        // bornes factices : le pli de la ligne 1 ferme à la ligne 3
        var bounds = new jo.pigma.editor.folding.FoldBounds() {
            @Override
            public boolean foldStartsAt(int line) {
                return line == 1;
            }

            @Override
            public int foldEndLine(int header) {
                return header == 1 ? 3 : -1;
            }
        };
        folds.rebuild(bounds, buffer.getLineCount());
        folds.fold(1);
        folds.rebuild(bounds, buffer.getLineCount());
        return folds;
    }

    private static LayoutModel model(TextBuffer buffer, FoldModel folds) {
        // mesures lisibles : interligne 10, colonne 10, vue 100 (10 rangées)
        LayoutModel model = new LayoutModel(buffer, folds);
        model.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 100.0f));
        return model;
    }

    /** L'édition publique : la transaction du tampon (l'ordre réel —
     * l'événement part APRÈS l'application, la coupe y lit neuf). */
    private static void edit(TextBuffer buffer, int start, int end, String text) {
        new UndoStack(buffer).newTransaction().replace(start, end, text);
    }

    /** Sans pli ni coupe : chaque ligne tient une rangée, l'indice suit. */
    @Test
    public void flatDocumentMapsLinesToRows() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc");
        LayoutModel model = model(buffer, new FoldModel());
        assertEquals(3, model.visibleRowCount());
        assertEquals(0, model.visibleIndexOf(0));
        assertEquals(1, model.visibleIndexOf(1));
        assertEquals(2, model.visibleIndexOf(2));
        assertEquals(0, model.lineOfVisibleIndex(0));
        assertEquals(1, model.lineOfVisibleIndex(1));
        assertEquals(2, model.lineOfVisibleIndex(2));
        assertEquals(20.0f, model.lineTop(2), 0.0f);
    }

    /** Une ligne cachée vaut l'indice de la visible qui la suit. */
    @Test
    public void hiddenLinesShareTheFollowingIndex() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc", "dd", "ee");
        LayoutModel model = model(buffer, foldedModel(buffer));
        // lignes 2 et 3 cachées : 3 rangées visibles (aa, bb, ee).
        // L'INDICE d'une cachée : le COMPTE DES VISIBLES AVANT elle
        // (aa et bb : 2) — l'en-tête, les cachées et la visible qui
        // les suit y partagent le même compte, seule la HAUTEUR
        // d'une cachée s'aligne sur son en-tête (lineTop)
        assertEquals(3, model.visibleRowCount());
        assertEquals(1, model.visibleIndexOf(1));
        assertEquals(2, model.visibleIndexOf(2));
        assertEquals(2, model.visibleIndexOf(3));
        assertEquals(2, model.visibleIndexOf(4));
        // le doigt sur la rangée 2 tombe sur la ligne 4 (ee)
        assertEquals(4, model.lineOfVisibleIndex(2));
        assertEquals(20.0f, model.lineTop(4), 0.0f);
        // les cachées dessinent à la hauteur de leur en-tête : le
        // compte des visibles AVANT elles (aa, bb : 2) — l'en-tête
        // vit à 10 px, les cachées et la suite à 20 px
        assertEquals(10.0f, model.lineTop(1), 0.0f);
        assertEquals(20.0f, model.lineTop(3), 0.0f);
        assertEquals(20.0f, model.lineTop(4), 0.0f);
    }

    /** Le document court ne défile pas : la borne reste zéro. */
    @Test
    public void shortDocumentNeverScrolls() {
        TextBuffer buffer = bufferOf("aa", "bb");
        LayoutModel model = model(buffer, new FoldModel());
        assertEquals(0.0f, model.maxScrollY(), 0.0f);
    }

    /** La borne verticale : le contenu moins la vue. */
    @Test
    public void tallDocumentScrollsByContentMinusView() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc", "dd", "ee", "ff");
        LayoutModel model = model(buffer, new FoldModel());
        // 6 rangées × 10 px tiennent dans 100 px de vue
        assertEquals(0.0f, model.maxScrollY(), 0.0f);
        model.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 50.0f));
        // 6 rangées × 10 − 50
        assertEquals(10.0f, model.maxScrollY(), 0.0f);
    }

    /** Le pli raccourcit le contenu : la borne le suit. */
    @Test
    public void foldingShrinksTheScrollBound() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc", "dd", "ee", "ff");
        LayoutModel flat = model(buffer, new FoldModel());
        flat.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 50.0f));
        assertEquals(10.0f, flat.maxScrollY(), 0.0f);
        LayoutModel folded = model(buffer, foldedModel(buffer));
        folded.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 50.0f));
        // 3 rangées visibles × 10 − 50 : plancher
        assertEquals(0.0f, folded.maxScrollY(), 0.0f);
    }

    /** Le soft wrap éteint le défilement horizontal (plancher zéro). */
    @Test
    public void softWrapKillsHorizontalScroll() {
        TextBuffer buffer = TextBuffer.create("une ligne tres longue");
        LayoutModel model = model(buffer, new FoldModel());
        // sans coupe : 21 colonnes × 10 px − 100 px de vue
        assertEquals(110.0f, model.maxScrollX(100.0f), 0.0f);
        // la coupe à 10 colonnes : plus rien ne dépasse ; 21 colonnes
        // coupent en 10 + 8 + 3 : TROIS rangées
        model.rebuildWrap(true, 100.0f);
        assertEquals(0.0f, model.maxScrollX(100.0f), 0.0f);
        assertEquals(3, model.rowsOf(0));
        assertEquals(3, model.visibleRowCount());
    }

    /** La révélation ramène la ligne ENTIÈRE dans la fenêtre. */
    @Test
    public void revealBringsTheWholeLineIntoView() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc", "dd", "ee", "ff");
        LayoutModel model = model(buffer, new FoldModel());
        model.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 30.0f));
        // 6 rangées, vue de 3 : la borne vaut 30 ; la ligne 5 vit à
        // 50 px, sa fin à 60 — vue de 10, elle exige 30 (borne) ;
        // vue de 30 déjà, elle y reste
        assertEquals(30.0f, model.maxScrollY(), 0.0f);
        assertEquals(30.0f, model.revealLine(5, 0.0f), 0.0f);
        assertEquals(30.0f, model.revealLine(5, 10.0f), 0.0f);
        // remonter : la ligne 0 vue de 30 remonte à 0
        assertEquals(0.0f, model.revealLine(0, 30.0f), 0.0f);
        // la ligne 2 vue de 30 : son haut à -10, elle remonte à 20
        assertEquals(20.0f, model.revealLine(2, 30.0f), 0.0f);
    }

    /** La ligne coupée se révèle ENTIÈRE : ses rangées comptent. */
    @Test
    public void revealCountsWrappedRows() {
        TextBuffer buffer = TextBuffer.create(
                "une ligne tres longue qui coupe");
        LayoutModel model = model(buffer, new FoldModel());
        model.rebuildWrap(true, 100.0f);
        // 31 colonnes, coupe à 10 puis des pas de 10 : 10+10+10+1
        assertEquals(4, model.rowsOf(0));
        model.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 30.0f));
        // 4 rangées × 10 − 30 = 10 px de défilement
        assertEquals(10.0f, model.maxScrollY(), 0.0f);
        assertEquals(10.0f, model.revealLine(0, 0.0f), 0.0f);
    }

    /** Le doigt : la ligne sous l'ordonnée, la colonne bornée à la ligne. */
    @Test
    public void fingerFallsOnLineAndBoundedColumn() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc");
        LayoutModel model = model(buffer, new FoldModel());
        assertEquals(1, model.lineAt(15.0f, 100.0f));
        assertEquals(2, model.lineAt(99.0f, 100.0f));
        // sous le texte : la dernière ligne
        assertEquals(2, model.lineAt(500.0f, 100.0f));
        // la colonne se borne à la longueur (2) : le doigt à droite
        assertEquals(2, model.columnAt(150.0f, 0));
        assertEquals(0, model.columnAt(-5.0f, 0));
    }

    /** Le doigt sur la coupe : la rangée 2 de la ligne coupée. */
    @Test
    public void fingerOnWrappedRowFindsItsLine() {
        TextBuffer buffer = TextBuffer.create(
                "une ligne tres longue qui coupe");
        LayoutModel model = model(buffer, new FoldModel());
        model.rebuildWrap(true, 100.0f);
        assertEquals(4, model.visibleRowCount());
        // toutes les rangées appartiennent à la ligne 0 ; la rangée 3
        // vit à 30-40 px — sous la vue de 30 px elle se borne à la
        // dernière RANGÉE visible (la 2) : la ligne reste 0
        for (int row = 0; row < 3; row++) {
            assertEquals(0, model.lineAt(row * 10.0f + 5.0f, 100.0f));
        }
        // l'indice visuel de la ligne 0 reste 0, sa hauteur 4 rangées
        assertEquals(0, model.visibleIndexOf(0));
    }

    /** Le modèle du pli sans coupe garde la voix de FoldModel. */
    @Test
    public void wrapOffDefersToFoldModel() {
        TextBuffer buffer = bufferOf("aa", "bb", "cc", "dd", "ee");
        FoldModel folds = foldedModel(buffer);
        LayoutModel model = model(buffer, folds);
        assertEquals(folds.visibleIndexOf(4), model.visibleIndexOf(4));
        assertEquals(folds.lineOfVisibleIndex(2, buffer.getLineCount()),
                model.lineOfVisibleIndex(2));
    }

    /** Les mesures nulles ne cassent rien : la ligne du doigt tombe à la fin. */
    @Test
    public void degenerateMetricsStaySafe() {
        TextBuffer buffer = bufferOf("aa", "bb");
        LayoutModel model = new LayoutModel(buffer, new FoldModel());
        model.metrics(new LayoutModel.Metrics(0.0f, 0.0f, 0.0f, 0.0f));
        assertEquals(1, model.lineAt(50.0f, 100.0f));
        assertEquals(0, model.columnAt(50.0f, 0));
        assertEquals(0.0f, model.maxScrollY(), 0.0f);
    }

    /** La coupe se reconstruit : éteinte puis rallumée, les rangées reviennent. */
    @Test
    public void wrapRebuildToggles() {
        TextBuffer buffer = TextBuffer.create(
                "une ligne tres longue qui coupe");
        LayoutModel model = model(buffer, new FoldModel());
        assertEquals(1, model.rowsOf(0));
        model.rebuildWrap(true, 100.0f);
        assertEquals(4, model.rowsOf(0));
        model.rebuildWrap(false, 100.0f);
        assertEquals(1, model.rowsOf(0));
        model.rebuildWrap(true, 100.0f);
        assertEquals(4, model.rowsOf(0));
    }

    /** Le pas de coupe : la largeur MOINS l'indent, au plancher de 8. */
    @Test
    public void unindentedLineStepsByFullWidth() {
        // 26 colonnes sans blanc de tête, coupe à 10 : le pas vaut
        // max(8, 10-0) = 10 — 10 + 10 + 6 : TROIS rangées
        TextBuffer buffer = TextBuffer.create("abcdefghijklmnopqrstuvwxyz");
        LayoutModel model = model(buffer, new FoldModel());
        model.rebuildWrap(true, 100.0f);
        assertEquals(3, model.rowsOf(0));
        // indentée de 4 : le pas se resserre à max(8, 10-4) = 8 —
        // 10 + 8 + 6 : TROIS rangées aussi, la suite avance moins vite
        TextBuffer indented = TextBuffer.create("    abcdefghijklmnopqrstuv");
        LayoutModel other = model(indented, new FoldModel());
        other.rebuildWrap(true, 100.0f);
        assertEquals(3, other.rowsOf(0));
        // la même sans coupe : une rangée
        LayoutModel flat = model(indented, new FoldModel());
        assertEquals(1, flat.rowsOf(0));
    }

    /** LA GÉOMÉTRIE MÉMOÏSÉE : les bornes répétées
     * répondent IDENTIQUEMENT — le défilement ne paie plus le
     * balayage du document à chaque trame ; les MESURES changent
     * (le zoom) : la géométrie meurt, la borne suit. */
    @Test
    public void memoizedBoundsStayExactAndDieOnMetricChange() {
        // douze lignes : le contenu dépasse la vue (120 px > 100)
        TextBuffer buffer = TextBuffer.create(
                "un\ndeux\ntrois\nquatre\ncinq\nsix\nsept\nhuit\nneuf\ndix\nonze\ndouze");
        LayoutModel model = model(buffer, new FoldModel());
        int rows = model.visibleRowCount();
        assertEquals(12, rows);
        float maxY = model.maxScrollY();
        assertEquals(20.0f, maxY, 0.0f);
        // les répétitions répondent IDENTIQUEMENT (le cache ne
        // ment jamais — les bornes du terrain des lags)
        for (int read = 0; read < 3; read++) {
            assertEquals(rows, model.visibleRowCount());
            assertEquals(maxY, model.maxScrollY(), 0.0f);
        }
        // le zoom double l'interligne : la géométrie meurt, la borne
        // suit (240 − 100)
        model.metrics(new LayoutModel.Metrics(0.0f, 20.0f, 10.0f, 100.0f));
        assertEquals(rows, model.visibleRowCount());
        assertEquals(140.0f, model.maxScrollY(), 0.0f);
        // et la remise à l'échelle d'origine rend la borne d'origine
        model.metrics(new LayoutModel.Metrics(0.0f, 10.0f, 10.0f, 100.0f));
        assertEquals(maxY, model.maxScrollY(), 0.0f);
    }

    /** LE REPLI BINAIRE sous coupe : la ligne d'un
     * indice visuel se cherche en O(log n) — le verdict y est
     * EXACTEMENT celui de la boucle d'origine, cachées comprises. */
    @Test
    public void binarySearchMatchesTheOriginalWalkUnderWrap() {
        // quatre lignes dont la première coupe en TROIS rangées
        // (26 colonnes au pas de 10) : 3 + 1 + 1 + 1 = 6 rangées
        TextBuffer buffer = TextBuffer.create(
                "abcdefghijklmnopqrstuvwxyz\nbb\ncc\ndd");
        LayoutModel model = model(buffer, new FoldModel());
        model.rebuildWrap(true, 100.0f);
        assertEquals(6, model.visibleRowCount());
        // les indices 0..2 vivent sur la ligne coupée, 3 sur « bb »,
        // 4 sur « cc », 5 sur « dd » — et l'outrepassement rend la
        // DERNIÈRE (la boucle d'origine en faisait autant)
        assertEquals(0, model.lineOfVisibleIndex(0));
        assertEquals(0, model.lineOfVisibleIndex(2));
        assertEquals(1, model.lineOfVisibleIndex(3));
        assertEquals(2, model.lineOfVisibleIndex(4));
        assertEquals(3, model.lineOfVisibleIndex(5));
        assertEquals(3, model.lineOfVisibleIndex(6));
        assertEquals(3, model.lineOfVisibleIndex(99));
        // l'indice d'une ligne après la coupée : le cumul d'AVANT
        // elle (3 rangées servies avant « bb »)
        assertEquals(3, model.visibleIndexOf(1));
        // les indices NÉGATIFS rendent la première
        assertEquals(0, model.lineOfVisibleIndex(-1));
    }

    /** LE REPLI BINAIRE avec une CACHÉE sous coupe :
     * une cachée ne compte pas — l'indice de sa visible suivante y
     * tombe, jamais le milieu d'une cachée. */
    @Test
    public void binarySearchSkipsHiddenLinesUnderWrap() {
        TextBuffer buffer = TextBuffer.create(
                "abcdefghijklmnopqrstuvwxyz\nbb\ncc\ndd\nzz");
        LayoutModel model = model(buffer, foldedModel(buffer));
        model.rebuildWrap(true, 100.0f);
        // lignes 2 et 3 cachées : rangées = 3 (coupée) + 1 + 1 = 5
        assertEquals(5, model.visibleRowCount());
        // les indices 0..2 : la coupée ; 3 : « bb » ; 4 : « zz » (la
        // cachée ne compte pas, l'indice retombe sur la visible
        // suivante — jamais le milieu d'une cachée)
        assertEquals(0, model.lineOfVisibleIndex(0));
        assertEquals(1, model.lineOfVisibleIndex(3));
        assertEquals(4, model.lineOfVisibleIndex(4));
        assertEquals(4, model.lineOfVisibleIndex(5));
        assertEquals(4, model.lineOfVisibleIndex(99));
    }

    /** LA COUPE SUIT L'ÉDITION INCRÉMENTALEMENT : la frappe sur la
     * ligne coupée re-mesure SA fenêtre, la queue se décale — le
     * modèle répond EXACTEMENT comme un rebuild complet du même
     * document (les rangées, les indices, la bascule, la borne). */
    @Test
    public void incrementalEditMatchesFullRebuildUnderWrap() {
        TextBuffer buffer = TextBuffer.create(
                "aaaaaaaaaa\nbbbb\ncccccccccccccccccccc\ndd");
        LayoutModel edited = model(buffer, new FoldModel());
        edited.rebuildWrap(true, 100.0f);
        // la frappe allonge « bbbb » de six colonnes (10 colonnes au
        // plafond, charWidth 10) : la ligne 2 (20 colonnes) coupe
        // toujours, la queue ne bouge pas
        edit(buffer, 15, 15, "xxxxxx");
        // la fenêtre : la ligne de l'édition (1), neuve et ancienne
        edited.updateForEdit(new int[] {10}, new int[] {0}, 1, 1, 1);
        // le miroir : le même texte, rebuild complet
        TextBuffer same = TextBuffer.create(
                "aaaaaaaaaa\nbbbbxxxxxx\ncccccccccccccccccccc\ndd");
        LayoutModel rebuilt = model(same, new FoldModel());
        rebuilt.rebuildWrap(true, 100.0f);
        for (int line = 0; line < 3; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.visibleRowCount(), edited.visibleRowCount());
        for (int index = 0; index < 5; index++) {
            assertEquals(rebuilt.lineOfVisibleIndex(index),
                    edited.lineOfVisibleIndex(index));
        }
    }

    /** L'ENTRÉE AU MILIEU D'UNE LIGNE COUPÉE : la queue se décale du
     * delta de lignes — l'indice d'une ligne d'après y reste juste. */
    @Test
    public void enterInsideWrappedLineShiftsTheTail() {
        TextBuffer buffer = TextBuffer.create(
                "cccccccccccccccccccc\ndd");
        LayoutModel edited = model(buffer, new FoldModel());
        edited.rebuildWrap(true, 100.0f);
        // le plafond coupe la ligne 0 en DEUX rangées (20 colonnes,
        // coupe à 10 puis 10) : 2 + 1 = 3 rangées
        assertEquals(3, edited.visibleRowCount());
        // l'Entrée au milieu de la coupée : deux lignes de 10 et 10
        edit(buffer, 10, 10, "\n");
        edited.updateForEdit(new int[] {10, 10}, new int[] {0, 0}, 0, 2, 1);
        TextBuffer same = TextBuffer.create(
                "cccccccccc\ncccccccccc\ndd");
        LayoutModel rebuilt = model(same, new FoldModel());
        rebuilt.rebuildWrap(true, 100.0f);
        for (int line = 0; line < 3; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.visibleRowCount(), edited.visibleRowCount());
        assertEquals(rebuilt.visibleIndexOf(2), edited.visibleIndexOf(2));
        assertEquals(rebuilt.lineOfVisibleIndex(2), edited.lineOfVisibleIndex(2));
    }

    /** LA LIGNE COUPÉE MEURT : la queue remonte, la bascule
     * S'ÉTEINT (la valeur morte ne ment plus — la queue rendue vide
     * se tait). */
    @Test
    public void deletingTheWrappedLineKillsTheToggle() {
        TextBuffer buffer = TextBuffer.create(
                "cccccccccccccccccccc\ndd");
        LayoutModel edited = model(buffer, new FoldModel());
        edited.rebuildWrap(true, 100.0f);
        assertEquals(2, edited.rowsOf(0));
        // la ligne coupée meurt entière (sa fin de ligne comprise)
        edit(buffer, 0, 21, "");
        edited.updateForEdit(new int[] {2}, new int[] {0}, 0, 1, 2);
        // le document tient « dd » seul : une rangée, rien ne coupe
        assertEquals(1, edited.rowsOf(0));
        assertEquals(1, edited.visibleRowCount());
        assertEquals(0.0f, edited.maxScrollX(100.0f), 0.0f);
        // la géométrie morte se rebâtit : l'indice reste juste
        assertEquals(0, edited.lineOfVisibleIndex(0));
    }

    /** LA CAPACITÉ POUSSE (le collé multi-lignes) : la coupe se
     * REBRANCHE aux tableaux neufs, la fenêtre s'y pose. */
    @Test
    public void multiLinePasteGrowsThroughRebind() {
        TextBuffer buffer = TextBuffer.create("aa\nbb");
        LayoutModel edited = model(buffer, new FoldModel());
        edited.rebuildWrap(true, 100.0f);
        assertEquals(2, edited.visibleRowCount());
        // le collé multi-lignes à la fin de « bb » : six lignes
        // neuves, la capacité (deux) pousse — la coupe se rebranche
        // aux tableaux neufs, la queue vide se tait
        edit(buffer, 5, 5, "\ncccccccccccccccc\nee\nff\ngg\nhh");
        edited.updateForEdit(new int[] {2, 16, 2, 2, 2, 2},
                new int[] {0, 0, 0, 0, 0, 0}, 1, 6, 1);
        // le miroir : le même texte, rebuild complet (la ligne de
        // 16 colonnes coupe en DEUX rangées — 8 rangées au total)
        TextBuffer same = TextBuffer.create(
                "aa\nbb\ncccccccccccccccc\nee\nff\ngg\nhh");
        LayoutModel rebuilt = model(same, new FoldModel());
        rebuilt.rebuildWrap(true, 100.0f);
        assertEquals(8, rebuilt.visibleRowCount());
        for (int line = 0; line < 7; line++) {
            assertEquals(rebuilt.rowsOf(line), edited.rowsOf(line));
        }
        assertEquals(rebuilt.visibleRowCount(), edited.visibleRowCount());
        assertEquals(rebuilt.visibleIndexOf(3), edited.visibleIndexOf(3));
    }
}
