package jo.pigma.sample.lsp;

import android.app.Activity;
import android.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jo.pigma.lsp.LspTextEdit;
import jo.pigma.sample.data.DocumentStore;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.editor.EditorHost;

/**
 * LA CONFIRMATION DES REMPLACEMENTS (phase 4 de la refonte — le plan
 * §4.4 : « un écran de confirmation listant les fichiers touchés et
 * un “annuler tout” (instantané des fichiers avant écriture) »).
 *
 * <p>Les remplacements des autres documents ({@code
 * workspace/applyEdit} — un renommage multi-fichiers, un correctif
 * par commande) ne s'écrivent JAMAIS sans avis : l'instantané de
 * chaque fichier se prend AVANT l'écriture, la confirmation liste
 * les documents touchés (leurs noms, leurs remplacements), et
 * l'application LÈVE une seconde fenêtre — l'annulation d'un bloc
 * y remet les instantanés (le renommage entier se défait d'un
 * geste).</p>
 */
public final class EditConfirmation {

    /**
     * Le lot courant (la confirmation en attente — les boutons du
     * dialogue et les essais y passent par les MÊMES méthodes : le
     * geste du clic n'est pas ce qui s'éprouve, le bloc oui).
     */
    private static List<Pending> latest;

    private EditConfirmation() {
    }

    /**
     * LA CONFIRMATION SE POSE : les remplacements par URI s'y
     * listent (le document du projet y dit son nom), l'instantané
     * de chaque fichier se prend avant toute écriture. [Appliquer]
     * écrit tout (au service d'écriture — jamais le fil
     * d'interface) puis propose l'annulation d'un bloc ; [Annuler
     * tout] ne touche à rien.
     *
     * @param activity  l'écran (la fenêtre y vit)
     * @param host      l'hôte de l'éditeur (l'écriture y passe)
     * @param languages le registre (l'URI dit le document)
     * @param edits     les remplacements par URI, jamais null
     */
    public static void confirm(Activity activity, EditorHost host,
            LanguageRegistry languages, Map<String, List<LspTextEdit>> edits) {
        List<Pending> pending = new ArrayList<>();
        for (Map.Entry<String, List<LspTextEdit>> entry : edits.entrySet()) {
            String name = languages.tabNameOfUri(entry.getKey());
            if (name == null) {
                continue;
            }
            DocumentStore.Loaded loaded =
                    host.repository().content(name);
            String updated = apply(loaded.text(), entry.getValue());
            pending.add(new Pending(name, loaded, updated,
                    entry.getValue().size()));
        }
        if (pending.isEmpty()) {
            return;
        }
        latest = pending;
        StringBuilder listing = new StringBuilder();
        for (Pending change : pending) {
            listing.append(languages.fileNameOf(change.name()))
                    .append(" — ").append(change.count)
                    .append(" remplacement(s)\n");
        }
        new AlertDialog.Builder(activity)
                .setTitle("Modifier " + pending.size() + " document(s) ?")
                .setMessage(listing.toString().trim())
                .setPositiveButton("Appliquer", (dialog, which) ->
                        applyLatest(activity, host))
                .setNegativeButton("Annuler tout", (dialog, which) ->
                        discardLatest())
                .show();
    }

    /**
     * L'APPLICATION : chaque document s'écrit (au service), la
     * fenêtre d'après propose L'ANNULATION D'UN BLOC (les
     * instantanés se tiennent — « un renommage sur plusieurs
     * fichiers s'applique, se confirme et s'annule d'un bloc », dit
     * le critère global §9).
     */
    public static void applyLatest(Activity activity, EditorHost host) {
        List<Pending> pending = latest;
        if (pending == null) {
            return;
        }
        for (Pending change : pending) {
            host.writeExternalDocument(change.name(), change.updated(),
                    change.loaded());
        }
        new AlertDialog.Builder(activity)
                .setTitle(pending.size() + " document(s) modifié(s)")
                .setMessage("l'annulation d'un bloc remet les "
                        + "instantanés d'avant l'écriture")
                .setPositiveButton("Annuler tout", (dialog, which) ->
                        undoLatest(activity, host))
                .setNegativeButton("Garder", (dialog, which) ->
                        discardLatest())
                .show();
    }

    /**
     * L'ANNULATION D'UN BLOC : les instantanés d'avant l'écriture
     * reviennent (le renommage entier se défait d'un geste — le
     * critère global §9).
     */
    public static void undoLatest(Activity activity, EditorHost host) {
        List<Pending> pending = latest;
        if (pending == null) {
            return;
        }
        for (Pending change : pending) {
            // la garde de date exige l'état FRAIS du dépôt (l'écriture
            // d'avant a fait avancer l'horodatage du disque —
            // l'instantané du texte seul suffit)
            jo.pigma.sample.data.DocumentStore.Loaded fresh =
                    host.repository().content(change.name());
            host.writeExternalDocument(change.name(),
                    change.loaded().text(), fresh);
        }
        discardLatest();
    }

    private static void discardLatest() {
        latest = null;
    }

    /**
     * Le refus des essais (le bouton « Annuler tout » du dialogue
     * appelle [discardLatest] — le geste du clic n'est pas ce qui
     * s'éprouve, le bloc oui).
     */
    public static void discardForTests() {
        discardLatest();
    }

    /** Un document à modifier : son nom, son instantané, son texte
     *  remplacé, le compte des remplacements. */
    private record Pending(String name, DocumentStore.Loaded loaded,
            String updated, int count) {
    }

    /**
     * LES REMPLACEMENTS S'APPLIQUENT au texte (les plages du
     * protocole, la dernière d'abord).
     *
     * @param text  le texte à fins simples
     * @param edits les remplacements, jamais null
     * @return le texte remplacé
     */
    private static String apply(String text, List<LspTextEdit> edits) {
        final String base = text;
        List<LspTextEdit> ordered = new ArrayList<>(edits);
        ordered.sort((a, b) -> Long.compare(
                offsetOf(base, b.range().start().line(),
                        b.range().start().character()),
                offsetOf(base, a.range().start().line(),
                        a.range().start().character())));
        for (LspTextEdit edit : ordered) {
            int start = offsetOf(text, edit.range().start().line(),
                    edit.range().start().character());
            int end = offsetOf(text, edit.range().end().line(),
                    edit.range().end().character());
            text = text.substring(0, start) + edit.newText()
                    + text.substring(Math.min(end, text.length()));
        }
        return text;
    }

    /**
     * Le décalage d'une position (ligne, caractère) dans le texte à
     * fins simples.
     */
    private static int offsetOf(String text, int line, int character) {
        int at = 0;
        for (int seen = 0; seen < line && at < text.length(); at++) {
            if (text.charAt(at) == '\n') {
                seen++;
            }
        }
        return at + character;
    }
}
