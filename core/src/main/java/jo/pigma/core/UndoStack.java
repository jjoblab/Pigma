package jo.pigma.core;

import jo.pigma.core.internal.UndoUnit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pile d'annulation d'un tampon : les transactions engagées y deviennent
 * des unités annulables une à une, dans l'ordre inverse de leur
 * engagement.
 *
 * <p>Une nouvelle transaction engageée efface le rétablissement (une
 * édition fraîche rend les branches abandonnées incohérentes). L'annulation
 * et le rétablissement d'une unité renotifient les écouteurs du tampon et
 * font avancer sa révision. Une seule transaction peut être ouverte à la
 * fois ; annuler ou rétablir au milieu d'une transaction ouverte est
 * interdit.</p>
 *
 * <p>Le cycle se dit à l'écoute : {@link #addListener(Listener)}
 * rapporte chaque changement des états d'annulation et de
 * rétablissement (l'hôte y grise ses boutons sans re-sonder la pile
 * à chaque frappe).</p>
 */
public final class UndoStack {

    private static final int DEFAULT_LIMIT = 256;

    private final TextBuffer buffer;
    private final Deque<UndoUnit> undoUnits = new ArrayDeque<>();
    private final Deque<UndoUnit> redoUnits = new ArrayDeque<>();
    private int limit;
    private TextTransaction openTransaction;

    // ── LE BATCH D'ANNULATION (chantier 162, la facture IME de la
    // référence) : une composition de clavier — Gboard y compose
    // lettre par lettre — vaut UNE unité d'annulation (sora : les
    // batchs imbriqués y deviennent des MultiActions atomiques,
    // fusionnés dans le temps). La profondeur y compte les
    // begin/end imbriqués, la transaction partagée y vit.
    private int batchDepth;
    private TextTransaction batchTransaction;

    /** L'écoute du cycle d'annulation : la pile y dit ses états dès
     * qu'ils changent (l'hôte y grise ses boutons — plus de sondage
     * par frappe, la demande P1 du filet de l'hôte). */
    public interface Listener {

        /**
         * Les états d'annulation et de rétablissement viennent de
         * changer.
         *
         * @param canUndo  vrai s'il reste quelque chose à annuler
         * @param canRedo  vrai s'il reste quelque chose à rétablir
         */
        void onUndoChanged(boolean canUndo, boolean canRedo);
    }

    /** Les écouteurs du cycle (la liste copiée à l'écriture). */
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    /** Les derniers états annoncés (le silence quand rien ne change). */
    private boolean toldCanUndo;

    /** Les derniers états annoncés (le silence quand rien ne change). */
    private boolean toldCanRedo;

    /**
     * Abonne un écouteur du cycle d'annulation : la pile lui dit
     * l'état courant dès l'abonnement, puis chacun de ses
     * changements.
     *
     * @param listener l'écouteur, jamais {@code null}
     */
    public void addListener(Listener listener) {
        listeners.add(listener);
        listener.onUndoChanged(canUndo(), canRedo());
    }

    /**
     * Désabonne un écouteur du cycle.
     *
     * @param listener l'écouteur à retirer
     */
    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /**
     * Dit le cycle aux écouteurs — seulement quand les états
     * CHANGENT (la frappe qui ne change rien se tait).
     */
    private void fireUndoChanged() {
        boolean canUndo = canUndo();
        boolean canRedo = canRedo();
        if (canUndo == toldCanUndo && canRedo == toldCanRedo) {
            return;
        }
        toldCanUndo = canUndo;
        toldCanRedo = canRedo;
        for (Listener listener : listeners) {
            listener.onUndoChanged(canUndo, canRedo);
        }
    }

    /**
     * Pile sur le tampon donné, capacité par défaut de
     * {@value #DEFAULT_LIMIT} unités.
     *
     * @param buffer tampon annulé par cette pile, jamais {@code null}
     */
    public UndoStack(TextBuffer buffer) {
        this(buffer, DEFAULT_LIMIT);
    }

    /**
     * Pile sur le tampon donné, capacité limitée : au-delà, les unités les
     * plus anciennes sont oubliées (elles ne sont plus annulables).
     *
     * @param buffer tampon annulé par cette pile, jamais {@code null}
     * @param limit  nombre maximal d'unités retenues, au moins 1
     */
    public UndoStack(TextBuffer buffer, int limit) {
        if (buffer == null) {
            throw new NullPointerException("buffer must not be null");
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        this.buffer = buffer;
        this.limit = limit;
    }

    /**
     * Ouvre une transaction sur le tampon : les éditions y sont appliquées
     * immédiatement et l'engagement les regroupe en une unité annulable.
     *
     * @return la transaction ouverte, jamais {@code null}
     */
    public TextTransaction newTransaction() {
        if (openTransaction != null) {
            throw new IllegalStateException("a transaction is already open");
        }
        openTransaction = new TextTransaction(buffer, this);
        return openTransaction;
    }

    /**
     * OUVRE LE BATCH D'ANNULATION (chantier 162) : les éditions qui
     * vivent jusqu'au {@link #endBatchEdit()} s'engagent en UNE
     * unité — la composition d'un clavier logiciel s'y défait d'un
     * seul geste (le terrain : l'annulation y défaisait lettre par
     * lettre). Les begin/end s'imbriquent : seule la sortie du
     * DERNIER engage l'unité.
     */
    public void beginBatchEdit() {
        if (batchTransaction == null) {
            batchTransaction = newTransaction();
        }
        batchDepth++;
    }

    /**
     * FERME LE BATCH D'ANNULATION (chantier 162) : la sortie du
     * dernier niveau ENGAGE l'unité groupée (toutes les éditions du
     * batch, une annulation) ; l'échec de l'engagement ROULE la
     * transaction entière en arrière et remonte.
     */
    public void endBatchEdit() {
        batchDepth = Math.max(0, batchDepth - 1);
        if (batchDepth > 0 || batchTransaction == null) {
            return;
        }
        TextTransaction transaction = batchTransaction;
        batchTransaction = null;
        try {
            transaction.commit();
        } catch (RuntimeException failure) {
            transaction.rollback();
            throw failure;
        }
    }

    /**
     * Le batch vivant se rend TOUT ENTIER (chantier 162) : le geste
     * de l'hôte qui vient (annuler, rétablir, changer de document)
     * n'y trouve plus de transaction ouverte — l'engagement groupé
     * s'y pose d'abord.
     */
    public void endAllBatches() {
        if (batchTransaction == null) {
            batchDepth = 0;
            return;
        }
        batchDepth = 1;
        endBatchEdit();
    }

    /**
     * La transaction d'une édition directe (chantier 162) : le BATCH
     * OUVERT la sert — l'édition s'y groupe — sinon une transaction
     * neuve s'ouvre (l'unité d'annulation d'un seul geste).
     *
     * @return la transaction où l'édition se pose
     */
    public TextTransaction editTransaction() {
        return batchTransaction != null ? batchTransaction : newTransaction();
    }

    /**
     * La transaction d'édition se rend (chantier 162) : la
     * transaction PARTAGÉE du batch vit (elle s'engage à sa sortie),
     * la neuve s'y engage.
     *
     * @param transaction la transaction rendue
     */
    public void yieldEditTransaction(TextTransaction transaction) {
        if (transaction != batchTransaction) {
            transaction.close();
        }
    }

    /**
     * Oublie toute l'histoire : ni annulable, ni rétablissable. L'hôte
     * l'appelle après un chargement de contenu intégral (ouvrir un
     * fichier) : le chargement n'est pas une édition à défaire.
     */
    public void clear() {
        // le batch vivant se rend d'abord : l'histoire s'efface
        // ENTIÈRE, aucune transaction ne reste ouverte derrière
        endAllBatches();
        undoUnits.clear();
        redoUnits.clear();
        fireUndoChanged();
    }

    /**
     * Indique si au moins une unité est annulable.
     *
     * @return vrai s'il reste quelque chose à annuler
     */
    public boolean canUndo() {
        return !undoUnits.isEmpty();
    }

    /**
     * Indique si au moins une unité est rétablissable.
     *
     * @return vrai s'il reste quelque chose à rétablir
     */
    public boolean canRedo() {
        return !redoUnits.isEmpty();
    }

    /**
     * Annule la dernière unité engagée : les inverses des éditions sont
     * rejoués en ordre inverse, le tampon revient à l'état d'avant.
     *
     * @return les changements appliqués au tampon par l'annulation, dans
     *         l'ordre où ils ont été appliqués ; liste vide si rien à annuler
     */
    public List<TextChange> undo() {
        // le batch vivant se rend d'abord (chantier 162) : une
        // annulation pendant une composition ENGAGE le geste composé
        // — jamais l'état ouvert ne bloque la pile
        endAllBatches();
        if (openTransaction != null) {
            throw new IllegalStateException("a transaction is open");
        }
        if (undoUnits.isEmpty()) {
            return List.of();
        }
        UndoUnit unit = undoUnits.removeLast();
        List<TextChange> changes = replay(unit, true);
        redoUnits.addLast(unit);
        trim(redoUnits);
        fireUndoChanged();
        return changes;
    }

    /**
     * Rétablit la dernière unité annulée : les éditions sont rejouées dans
     * leur ordre d'application.
     *
     * @return les changements appliqués au tampon par le rétablissement ;
     *         liste vide si rien à rétablir
     */
    public List<TextChange> redo() {
        endAllBatches();
        if (openTransaction != null) {
            throw new IllegalStateException("a transaction is open");
        }
        if (redoUnits.isEmpty()) {
            return List.of();
        }
        UndoUnit unit = redoUnits.removeLast();
        List<TextChange> changes = replay(unit, false);
        undoUnits.addLast(unit);
        trim(undoUnits);
        fireUndoChanged();
        return changes;
    }

    /**
     * Capacité maximale de la pile ; la réduire aussitôt oublie les unités
     * les plus anciennes.
     *
     * @return le nombre maximal d'unités retenues
     */
    public int getLimit() {
        return limit;
    }

    /**
     * Change la capacité maximale de la pile, au moins 1 ; les unités les
     * plus anciennes au-delà de la nouvelle capacité sont oubliées.
     *
     * @param newLimit nombre maximal d'unités retenues
     */
    public void setLimit(int newLimit) {
        if (newLimit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        limit = newLimit;
        trim(undoUnits);
        trim(redoUnits);
        fireUndoChanged();
    }

    /**
     * L'historique de la pile, transportable : les unités à annuler et
     * à rétablir, chacune ses éditions dans l'ordre d'application —
     * l'aller-retour d'un état de document (l'hôte à onglets) y porte
     * l'annulation d'un document à l'autre.
     *
     * @return l'historique, jamais {@code null} (vide : rien à annuler)
     */
    public History exportHistory() {
        return new History(copyUnits(undoUnits), copyUnits(redoUnits));
    }

    /**
     * Remplace l'historique de la pile par un historique transporté :
     * les unités à annuler et à rétablir reprennent leur ordre de
     * pile, la capacité demeure la sienne (les unités au-delà
     * s'oublient). L'historique null vide la pile.
     *
     * @param history l'historique importé, null pour tout oublier
     * @throws IllegalStateException une transaction est ouverte
     */
    public void importHistory(History history) {
        if (openTransaction != null) {
            throw new IllegalStateException("a transaction is open");
        }
        undoUnits.clear();
        redoUnits.clear();
        if (history == null) {
            return;
        }
        for (List<UndoEdit> edits : history.undoable()) {
            undoUnits.addLast(unitOf(edits));
        }
        for (List<UndoEdit> edits : history.redoable()) {
            redoUnits.addLast(unitOf(edits));
        }
        trim(undoUnits);
        trim(redoUnits);
        fireUndoChanged();
    }

    /** Une édition d'unité transportable : le début de la plage, le
     * texte ôté, le texte posé. */
    public record UndoEdit(int start, String removedText,
            String insertedText) {
    }

    /** L'historique transportable d'une pile : les unités annulables
     * et rétablissables dans leur ORDRE DE PILE (chaque liste va de
     * la plus ancienne à la plus récente unité). */
    public record History(List<List<UndoEdit>> undoable,
            List<List<UndoEdit>> redoable) {

        /** L'historique vide (aucune unité nulle part). */
        public History() {
            this(List.of(), List.of());
        }
    }

    // ------------------------------------------------------------ interne

    /** Les unités d'une pile, copiées en liste transportable (de la
     * plus ancienne à la plus récente). */
    private List<List<UndoEdit>> copyUnits(Deque<UndoUnit> units) {
        List<List<UndoEdit>> copy = new ArrayList<>(units.size());
        for (UndoUnit unit : units) {
            List<UndoEdit> edits = new ArrayList<>(unit.entries().size());
            for (UndoUnit.Entry entry : unit.entries()) {
                edits.add(new UndoEdit(entry.start(),
                        entry.removedText(), entry.insertedText()));
            }
            copy.add(List.copyOf(edits));
        }
        return List.copyOf(copy);
    }

    /** L'unité d'une liste d'éditions transportées. */
    private UndoUnit unitOf(List<UndoEdit> edits) {
        List<UndoUnit.Entry> entries = new ArrayList<>(edits.size());
        for (UndoEdit edit : edits) {
            entries.add(new UndoUnit.Entry(edit.start(),
                    edit.removedText(), edit.insertedText()));
        }
        return new UndoUnit(entries);
    }

    /**
     * Rejoue une unité dans le sens voulu et décrit chaque changement
     * appliqué au tampon.
     */
    private List<TextChange> replay(UndoUnit unit, boolean backwards) {
        List<UndoUnit.Entry> entries = unit.entries();
        List<TextChange> changes = new ArrayList<>(entries.size());
        if (backwards) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                UndoUnit.Entry entry = entries.get(i);
                int end = entry.start() + entry.insertedText().length();
                buffer.replace(entry.start(), end, entry.removedText());
                changes.add(TextChange.replace(entry.start(), end, entry.removedText()));
            }
        } else {
            for (UndoUnit.Entry entry : entries) {
                int end = entry.start() + entry.removedText().length();
                buffer.replace(entry.start(), end, entry.insertedText());
                changes.add(TextChange.replace(entry.start(), end, entry.insertedText()));
            }
        }
        return changes;
    }

    /**
     * Oublie les unités les plus anciennes au-delà de la capacité.
     */
    private void trim(Deque<UndoUnit> units) {
        while (units.size() > limit) {
            units.removeFirst();
        }
    }

    void push(UndoUnit unit) {
        undoUnits.addLast(unit);
        trim(undoUnits);
        redoUnits.clear();
        openTransaction = null;
        fireUndoChanged();
    }

    void discard(TextTransaction transaction) {
        if (openTransaction == transaction) {
            openTransaction = null;
        }
    }
}
