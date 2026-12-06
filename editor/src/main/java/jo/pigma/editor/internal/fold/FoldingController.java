package jo.pigma.editor.internal.fold;

import java.util.List;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.FoldBounds;
import jo.pigma.editor.folding.FoldModel;
import jo.pigma.lsp.LspFoldingRange;
import jo.pigma.syntax.StructureDocument;

/**
 * LE CONTRÔLEUR DES PLIS : les bornes composées (l'ouvrant du lexer
 * d'abord — le pli local prime — la région du serveur complète par-
 * dessus), le basculement d'un pli (le curseur dans la région
 * repliée remonte à la fin de l'en-tête), le décalage des en-têtes
 * après une édition, la révélation du curseur (le pli le plus
 * interne qui le cache s'ouvre) et la reconstruction du plan des
 * lignes cachées.
 *
 * <p>Le contrôleur détient les bornes composées (la vue et le
 * modèle de plis y parlent) ; l'état replié vit dans le modèle de
 * plis, le reste se lit chez l'hôte au moment demandé.</p>
 */
public final class FoldingController implements FoldBounds {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Un contrôleur neuf.
     *
     * @param host la vue hôte
     */
    public FoldingController(Host host) {
        this.host = host;
    }

    /**
     * Bascule le pli d'une ligne d'en-tête : replié s'ouvre, ouvert
     * se replie (le curseur dans la région repliée remonte à la fin
     * de l'en-tête — juste après l'ouvrant, la paire s'y encadre).
     *
     * @param line la ligne d'en-tête
     */
    public void toggleFoldAt(int line) {
        FoldModel folds = host.folds();
        if (!foldStartsAt(line)) {
            return;
        }
        if (folds.isFolded(line)) {
            folds.unfold(line);
        } else {
            folds.fold(line);
            // le curseur dans la région repliée : il remonte à la fin de
            // l'en-tête (juste après l'ouvrant, la paire s'y encadre)
            int end = foldEndLine(line);
            TextBuffer buffer = host.buffer();
            int caretLine = buffer.lineOfOffset(
                    Math.min(host.caret(), buffer.length()));
            if (caretLine > line && caretLine <= end) {
                host.setCaret(buffer.getLineEnd(line));
            }
        }
        host.rebuildFoldLayout();
        host.ensureCaretVisible();
        host.invalidate();
    }

    /**
     * Décale les en-têtes de plis suivant l'édition (les lignes après
     * le point d'édition bougent du delta de lignes), puis reconstruit
     * le plan des cachées — un pli dont l'en-tête n'ouvre plus rien se
     * dissout à la reconstruction.
     *
     * @param start le point d'édition
     */
    public void shiftFolds(int start) {
        FoldModel folds = host.folds();
        TextBuffer buffer = host.buffer();
        if (!folds.hasFolds()) {
            host.setTrackedLineCount(buffer.getLineCount());
            return;
        }
        int line = buffer.lineOfOffset(start);
        int delta = buffer.getLineCount() - host.trackedLineCount();
        folds.shift(line, delta, buffer.getLineCount());
        host.rebuildFoldLayout();
        revealCaret();
    }

    /**
     * Le curseur ne vit jamais dans une ligne cachée : le pli le plus
     * interne qui le cache s'ouvre (l'édition y arrive).
     */
    public void revealCaret() {
        FoldModel folds = host.folds();
        if (!folds.hasFolds()) {
            return;
        }
        TextBuffer buffer = host.buffer();
        int line = buffer.lineOfOffset(
                Math.min(host.caret(), buffer.length()));
        // la reconstruction peut annuler les plis (dernier ouvert) :
        // la garde se relit à chaque tour
        while (folds.isHidden(line)) {
            int container = folds.headerHiding(line, this);
            if (container < 0) {
                return;
            }
            folds.unfold(container);
            host.rebuildFoldLayout();
        }
    }

    /**
     * Reconstruit les lignes cachées et le mapping visible des plis
     * courants (une passe en O(lignes), aux changements de plis et aux
     * éditions — jamais par trame).
     */
    public void rebuildFoldLayout() {
        host.setTrackedLineCount(host.buffer().getLineCount());
        host.folds().rebuild(this, host.trackedLineCount());
    }

    @Override
    public boolean foldStartsAt(int line) {
        StructureDocument structure = host.structure();
        if (structure != null && structure.foldStartsAt(line)) {
            return true;
        }
        return serverFoldEnd(line) >= 0;
    }

    @Override
    public int foldEndLine(int header) {
        StructureDocument structure = host.structure();
        if (structure != null && structure.foldStartsAt(header)) {
            return structure.foldEndLine(header);
        }
        return serverFoldEnd(header);
    }

    /**
     * La fin de la région du serveur ouverte à cette ligne (-1 :
     * aucune).
     *
     * @param header la ligne d'en-tête
     * @return la dernière ligne couverte, -1 sans région
     */
    private int serverFoldEnd(int header) {
        for (LspFoldingRange range : host.serverFolds()) {
            if (range.startLine() == header) {
                return range.endLine();
            }
        }
        return -1;
    }

    /** La vue hôte du contrôleur des plis. */
    public interface Host {

        /** Le tampon du document. */
        TextBuffer buffer();

        /** Le modèle de plis (l'état replié y vit). */
        FoldModel folds();

        /** L'analyse de structure (null : aucune — le serveur seul). */
        StructureDocument structure();

        /** Les régions de plis du serveur. */
        List<LspFoldingRange> serverFolds();

        /** Le décalage du curseur. */
        int caret();

        /** Le compte de lignes suivi (le delta des éditions s'y lit). */
        int trackedLineCount();

        /** Pose le compte de lignes suivi. */
        void setTrackedLineCount(int count);

        /** Pose le curseur. */
        void setCaret(int offset);

        /** Le curseur redevient visible (le défilement y suit). */
        void ensureCaretVisible();

        /** Reconstruit le mapping des plis. */
        void rebuildFoldLayout();

        /** Redessine la vue. */
        void invalidate();
    }
}
