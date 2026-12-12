package jo.pigma.editor;

import android.graphics.Canvas;
import jo.pigma.editor.popups.VirtualRows;

import java.util.List;
import jo.pigma.analysis.SemanticDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.internal.render.TextBodyPainter;
import jo.pigma.lsp.LspInlayHint;
import jo.pigma.lsp.LspSemanticToken;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/** L'hôte du corps du texte (l'état y se lit au moment de peindre). */
final class BodyHost implements TextBodyPainter.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    BodyHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public SyntaxDocument syntaxDocument() {
        return view.documents.syntax();
    }

    @Override
    public SemanticDocument semanticDocument() {
        return view.documents.semantic();
    }

    @Override
    public List<LspSemanticToken> serverSemantics() {
        return view.serverSemantics;
    }

    @Override
    public java.util.BitSet servedLines() {
        return view.servedLines;
    }

    @Override
    public List<LspInlayHint> inlayHints() {
        return view.inlayHints;
    }

    @Override
    public SyntaxTheme theme() {
        return view.theme;
    }

    @Override
    public int composingStart() {
        return view.composingStart;
    }

    @Override
    public int composingEnd() {
        return view.composingEnd;
    }

    @Override
    public float charWidth() {
        return view.charWidth;
    }

    @Override
    public float lineHeight() {
        return view.lineHeight;
    }

    @Override
    public float paddingLeft() {
        return view.getPaddingLeft();
    }

    @Override
    public float paddingRight() {
        return view.getPaddingRight();
    }

    @Override
    public int viewWidth() {
        return view.getWidth();
    }

    @Override
    public float dp(int units) {
        return view.dp(units);
    }

    @Override
    public int wrapRowStartColumn(int line, int row) {
        return view.wrapModel.rowStartColumn(line, row);
    }

    @Override
    public int foldEndLine(int line) {
        return view.foldBounds.foldEndLine(line);
    }

    void drawTextBody(Canvas canvas, int first, int last, int count) {
        // le corps du texte défile horizontalement : la translation
        // n'y porte QUE lui (la gouttière, les cartes et le bandeau
        // demeurent posés à la vue — le view.scrollX y est soustrait à la
        // main aux rares endroits qui convertissent un point)
        int textSave = canvas.save();
        canvas.translate(-view.scrollX, 0.0f);
        view.layers.drawSelection(canvas, first, last, count);
        view.layers.drawSearchHighlights(canvas, first, last, count);
        view.layers.drawServerHighlights(canvas, first, last, count);
        for (int line = first; line <= last && line < count; line++) {
            if (view.isHidden(line)) {
                continue;
            }
            int start = view.buffer.getLineStart(line);
            int end = view.buffer.getLineEnd(line);
            float baseline = view.lineBaseline(line);
            // LE SOFT WRAP (la leçon de la référence : la ligne qui
            // dépasse coupe à la largeur, chaque RANGÉE rend sa
            // tranche à sa ligne visuelle — la suite s'indente au
            // premier caractère non blanc)
            int rows = view.softWrap ? view.wrapModel.rowsOf(line) : 1;
            // L'EN-TÊTE REPLIÉ COUPE À SON OUVRANT (B6) : l'accolade
            // ouvrante est comprise dans ce
            // qui disparaît — « method { » replié n'affiche plus son
            // ouvrant, le placeholder « {...} » le remplace, l'écran
            // ne le montre pas deux fois
            boolean foldedHere = view.folds.isFolded(line);
            int drawEnd = end;
            if (foldedHere) {
                int cut = TextBodyPainter.lastOpenerColumn(
                        view.buffer.getText(start, end).toString());
                if (cut >= 0) {
                    drawEnd = Math.max(start, start + cut);
                }
            }
            if (end > start) {
                if (rows <= 1) {
                    // LE CHIP DE COULEUR se peint SOUS le texte (le
                    // fond translucide y teinte le littéral, le
                    // liseré le borde — la leçon de la référence :
                    // le littéral reste LISIBLE, jamais caché) — la
                    // coupe du pli s'y respire aussi (les chips
                    // au-delà de l'ouvrant ne vivent plus, le
                    // placeholder les remplace)
                    view.body.drawColorChips(canvas, line, drawEnd, baseline);
                    view.body.drawTokens(canvas, line, start, drawEnd, baseline);
                } else {
                    view.body.drawWrappedLine(canvas, line, start, drawEnd, baseline,
                            drawEnd == end ? rows : 1);
                }
            }
            // LE PLACEHOLDER DU PLI REPLIÉ (la leçon de la référence :
            // la ligne d'en-tête d'un pli replié y montre « {... } » —
            // « /**...*/ » pour un bloc de documentation, « //... »
            // pour un commentaire, « ... » pour les imports) : la
            // nature du pli se lit au premier caractère de l'en-tête
            if (view.folds.isFolded(line)) {
                view.body.drawFoldPlaceholder(canvas, line, baseline);
            }
            view.body.drawInlayHint(canvas, line, drawEnd, baseline);
            if (view.composingStart >= 0 && rows <= 1) {
                view.body.drawComposeUnderline(canvas, line, start, drawEnd, baseline);
            }
        }
        view.layers.drawStructure(canvas, first, last, count);
        // LE BLAME EN LIGNE : le récit du dépôt à la fin de la ligne
        // où le caret repose (la marche du code ne le fait pas
        // clignoter — le repos seul le montre)
        view.chromeDrawer.drawInlineBlame(canvas);
        view.overlayPainter.drawCaret(canvas);
        view.chromeDrawer.drawGhostText(canvas);
        view.overlayPainter.drawSelectionHandles(canvas);
        view.chromeDrawer.drawDragPreview(canvas);
        // LE BANDEAU ÉPINGLÉ par-dessus le corps (le texte défile
        // dessous), AVANT les cartes et le bandeau (ils vivent
        // au-dessus de lui)
        view.chromeDrawer.drawStickyLines(canvas, first);
        canvas.restore();
    }

    void drawAnalysisAndCards(Canvas canvas, int first, int last,
            int count) {
        view.chromeDrawer.drawLoupe(canvas);
        // les soulignés de diagnostic par-dessus le texte, le bandeau
        // par-dessus tout, la popup d'info par-dessus le bandeau — P0-4
        // du rapport : les mises à jour partent des ÉVÉNEMENTS, pas de
        // la trame. La complétion y a migré la première (la migration événementielle :
        // le texte muté [modelListener], le curseur déplacé
        // [view.selectionSuggestListener], la réponse du serveur arrivée
        // [refreshSuggestions] — les autres dérivés suivront, un à la
        // fois, éprouve à l'appui)
        view.analysisBridge.refreshAnalysis();
        view.completionEngine.updateSignature();
        view.completionEngine.updateSelectionBar();
        view.serverMenus.updateQuickActions();
        view.layers.drawDiagnostics(canvas, first, last, count);
        view.cardsDrawer.drawDiagnosticBadge(canvas);
        view.chromeDrawer.drawCompletionCard(canvas);
        view.cardsDrawer.drawInfoPopup(canvas);
        view.cardsDrawer.drawSignatureCard(canvas);
        view.cardsDrawer.drawDiagnosticCard(canvas);
        view.cardsDrawer.drawQuickActionCard(canvas);
        view.cardsDrawer.drawSelectionBar(canvas);
    }

    void drawBackgroundLayers(Canvas canvas, int first, int last,
            int count) {
        view.gutterPainter.drawGutter(canvas, first, last, count);
        view.layers.drawScopeBand(canvas, first, last, count);
    }

    public VirtualRows activeVirtualRows() {
        if (view.gotoCard != null && view.gotoCard.isShown()) {
            return view.gotoCard;
        }
        if (view.structureCard != null && view.structureCard.isShown()) {
            return view.structureCard;
        }
        if (view.targetCard != null && view.targetCard.isShown()) {
            return view.targetCard;
        }
        if (view.problemsCard != null && view.problemsCard.isShown()) {
            return view.problemsCard;
        }
        if (view.clipboardCard != null && view.clipboardCard.isShown()) {
            return view.clipboardCard;
        }
        if (view.recentCard != null && view.recentCard.isShown()) {
            return view.recentCard;
        }
        if (view.renamePreviewCard != null && view.renamePreviewCard.isShown()) {
            return view.renamePreviewCard;
        }
        if (view.surroundCard != null && view.surroundCard.isShown()) {
            return view.surroundCard;
        }
        if (view.snippetCard != null && view.snippetCard.isShown()) {
            return view.snippetCard;
        }
        if (view.importBubbleCard != null && view.importBubbleCard.isShown()) {
            return view.importBubbleCard;
        }
        return null;
    }

    float foldPlaceholderLeft(int line) {
        String head = view.buffer.getText(view.buffer.getLineStart(line),
                view.buffer.getLineEnd(line));
        // LA BORNE TACTILE SUIT LE PLACEHOLDER (coordonnées de la vue —
        // le doigt n'y vit pas dans le canevas translaté) : sur
        // l'OUVRANT quand l'en-tête en porte un, à la FIN du texte
        // visible sinon (l'en-tête sans ouvrant s'affiche entier — le
        // tap au-delà de SA fin rouvre, jamais la colonne −1 de
        // l'ouvrant manquant qui mangeait toute la ligne)
        int column = TextBodyPainter.lastOpenerColumn(head);
        if (column < 0) {
            column = head.length();
        }
        return view.getPaddingLeft() + column * view.charWidth - view.scrollX;
    }
}
