package jo.pigma.editor.internal.doc;

import java.util.List;

import jo.pigma.editor.EditorView.DocumentState;

/**
 * LA vie du document DU DOCUMENT : ce qui survit au voyage d'un onglet — la
 * sauvegarde et la restauration de l'état (le texte et son langage,
 * le curseur et la sélection, le défilement, les plis repliés,
 * l'historique d'annulation, l'identité de l'hôte), la réouverture
 * du MÊME document (le lexage et les plans cuits restent) et la
 * remise à zéro transitoire (ce qui ne survit PAS au changement de
 * document : la composition, la poignée, le fantôme, les
 * minuteries, le drapeau de frappe).
 *
 * <p>La vie du document ne détient AUCUN état : l'état vit dans la vue,
 * chaque geste y retourne par son hôte.</p>
 */
public final class DocumentSession {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Une vie du document neuve.
     *
     * @param host la vue hôte
     */
    public DocumentSession(Host host) {
        this.host = host;
    }

    /**
     * Sauvegarde l'état du document OUVERT : le texte et son
     * langage, le curseur et la sélection, le défilement, les plis
     * repliés, l'historique d'annulation et l'identité de l'hôte.
     *
     * @return l'état, jamais {@code null}
     */
    public DocumentState saveState() {
        return new DocumentState(host.language(), host.text(),
                Math.min(host.caret(), host.length()),
                host.anchor(),
                host.scrollX(), host.scrollY(),
                List.copyOf(host.foldedHeaders()),
                host.exportHistory(),
                host.hostDocument());
    }

    /**
     * Rouvre le document d'un état sauvegardé : ÉCHANGE le document
     * courant SANS perdre l'état de celui qu'on quitte — l'hôte
     * sauvegarde AVANT de changer d'onglet. Le curseur, la
     * sélection, le défilement, les plis et L'ANNULATION du document
     * rendu reviennent ; l'identité de l'hôte revient avec. Le
     * changement de contexte y joue comme à toute ouverture.
     *
     * <p>Un invariant demeure : un curseur rendu DANS une région
     * repliée l'ouvre (le curseur ne vit jamais caché — la politique
     * de la vue prime sur l'état rendu).</p>
     *
     * @param state l'état à rouvrir, null : rien ne se passe
     */
    public void restoreState(DocumentState state) {
        if (state == null) {
            return;
        }
        // les deux chemins de la vue : le même texte réouvre son
        // état cuit, l'autre texte part au remplacement intégral —
        // les deux y perdent le contexte (popups, pastille)
        host.loadDocument(state.language(), state.text());
        host.setHostDocument(state.hostDocument());
        // L'ANNULATION rendue : ses unités parlent des offsets du
        // texte rendu (la pile fut vidée au changement — l'historique
        // transporté la regarnit)
        host.importHistory(state.history());
        // LES PLIS rendus : les bornes se relisent au document rouvert
        // (un en-tête sans ouvrant s'ignore à la reconstruction)
        for (int header : state.foldedLines()) {
            if (header >= 0 && header < host.lineCount()) {
                host.foldLine(header);
            }
        }
        host.rebuildFoldLayout();
        // LE CURSEUR ET LA SÉLECTION rendus, PUIS le défilement (le
        // curseur ne doit pas ramener la fenêtre : la position
        // sauvegardée est la vérité du voyage)
        if (state.anchor() >= 0 && state.anchor() != state.caret()) {
            host.setSelection(state.anchor(), state.caret());
        } else {
            host.clearSelectionAnchor();
            host.setCaret(Math.max(0,
                    Math.min(state.caret(), host.length())));
        }
        host.setScroll(state.scrollX(), state.scrollY());
        host.clampCaret();
        // la carte se range APRÈS la pose du caret — la réponse en
        // vol de la frappe d'avant (un postDifféré de la fusion des
        // suggestions) peut arriver après le désarmement du
        // changement : la carte y naîtrait au caret restauré sans
        // qu'on ait rien sollicité
        host.closeCompletionCard();
        host.forgetSuggestionWord();
        host.invalidate();
    }

    /** La vue hôte de la vie du document. */
    public interface Host {

        /** Le langage courant. */
        jo.pigma.syntax.LanguageSyntax language();

        /** Le texte intégral du document. */
        String text();

        /** La longueur du tampon. */
        int length();

        /** Le nombre de lignes du document. */
        int lineCount();

        /** Le décalage du curseur. */
        int caret();

        /** L'ancre de sélection (-1 : aucune). */
        int anchor();

        /** Le défilement horizontal. */
        float scrollX();

        /** Le défilement vertical. */
        float scrollY();

        /** L'identité de l'hôte (l'onglet qui possède le document). */
        Object hostDocument();

        /** Les en-têtes repliés. */
        java.util.SortedSet<Integer> foldedHeaders();

        /** L'historique d'annulation exporté. */
        jo.pigma.core.UndoStack.History exportHistory();

        /** Charge un document (le texte et son langage). */
        void loadDocument(jo.pigma.syntax.LanguageSyntax language, String text);

        /** Pose l'identité de l'hôte. */
        void setHostDocument(Object identity);

        /** Regarnit l'historique d'annulation. */
        void importHistory(jo.pigma.core.UndoStack.History history);

        /** Replie la ligne d'en-tête. */
        void foldLine(int header);

        /** Reconstruit le mapping des plis. */
        void rebuildFoldLayout();

        /** Pose la sélection. */
        void setSelection(int start, int end);

        /** Retire l'ancre de sélection. */
        void clearSelectionAnchor();

        /** Pose le curseur. */
        void setCaret(int offset);

        /** Pose le défilement. */
        void setScroll(float x, float y);

        /** Le curseur se borne au document. */
        void clampCaret();

        /** La carte de complétion se range. */
        void closeCompletionCard();

        /** L'origine du mot en cours se range. */
        void forgetSuggestionWord();

        /** Redessine la vue. */
        void invalidate();

        /** La documentation en vol se range. */
        void forgetPendingDocumentation();
    }
}
