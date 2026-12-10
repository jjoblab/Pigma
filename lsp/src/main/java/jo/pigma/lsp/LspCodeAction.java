package jo.pigma.lsp;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/**
 * Une action du serveur : un titre, son genre ({@code quickfix},
 * {@code refactor…} — le genre du protocole y dit la nature de
 * l'action, la SUGGESTION D'IMPORT s'y distingue : {@code quickfix.import})
 * et les remplacements qu'elle pose — le correctif de l'ampoule (la
 * correction rapide), l'action de source (l'import, l'organiseur).
 * La réponse du protocole porte la commande ou l'action ; l'action
 * seule porte ses remplacements — la commande vit d'un serveur qui la
 * connaît, l'action ici s'y applique. Les remplacements des AUTRES
 * documents que celui-ci se laissent : un éditeur vit sur un
 * document, l'hôte qui tient plusieurs documents y lit l'action du
 * protocole lui-même.
 *
 * <p>Les DONNÉES LIBRES du serveur ({@code data}) voyagent aussi :
 * l'action sans remplacement ni commande les porte (le genre
 * {@code quickfix.dependency} y cache le nom qualifié de la classe
 * manquante — l'hôte y lit sa recherche d'artefact), l'action
 * résolue les rend au serveur ({@code codeAction/resolve}).</p>
 *
 * @param title le titre montré à l'ampoule
 * @param kind  le genre du protocole (vide : la correction rapide
 *              ordinaire)
 * @param edits les remplacements du document courant
 * @param command la commande à exécuter chez le serveur (null : aucune)
 * @param commandArguments les arguments de la commande, jamais null
 * @param data  les données libres du serveur, jamais null (vide :
 *              le serveur n'en porte pas)
 */
public record LspCodeAction(String title, String kind, List<LspTextEdit> edits,
        String command, List<Object> commandArguments,
        java.util.Map<String, Object> data) {

    /** L'action à remplacements seuls (sans commande). */
    public LspCodeAction(String title, String kind, List<LspTextEdit> edits) {
        this(title, kind, edits, null, List.of());
    }

    /** L'action à remplacements et commande, sans données libres. */
    public LspCodeAction(String title, String kind, List<LspTextEdit> edits,
            String command, List<Object> commandArguments) {
        this(title, kind, edits, command, commandArguments, java.util.Map.of());
    }

    /** L'action porte-t-elle une commande à exécuter chez le serveur ? */
    public boolean hasCommand() {
        return command != null && !command.isEmpty();
    }

    private static List<Object> argumentsOf(Command command) {
        return command.getArguments() == null ? List.of()
                : new ArrayList<>(command.getArguments());
    }

    /**
     * L'adaptation d'une réponse d'action : la commande garde son
     * titre, l'action porte ses remplacements.
     *
     * @param action l'entrée du protocole (la commande ou l'action)
     * @param uri    le document interrogé (les remplacements d'un
     *               autre document se laissent)
     * @return l'action du domaine, null quand l'entrée ne dit rien
     */
    public static LspCodeAction fromLsp(Either<Command, CodeAction> action,
            String uri) {
        if (action == null) {
            return null;
        }
        if (action.isLeft()) {
            Command command = action.getLeft();
            return command == null || command.getTitle() == null
                    ? null : new LspCodeAction(command.getTitle(), "", List.of(),
                            command.getCommand(), argumentsOf(command));
        }
        CodeAction rich = action.getRight();
        if (rich == null || rich.getTitle() == null) {
            return null;
        }
        Command attached = rich.getCommand();
        return new LspCodeAction(rich.getTitle(),
                rich.getKind() == null ? "" : rich.getKind(),
                editsOf(rich.getEdit(), uri),
                attached == null ? null : attached.getCommand(),
                attached == null ? List.of() : argumentsOf(attached),
                dataOf(rich.getData()));
    }

    /**
     * Les données libres du serveur se normalisent en carte (gson y
     * rend une carte chaîne-valeur quand le serveur envoie un objet
     * JSON — le reste se tait honnêtement, une carte vide).
     *
     * @param data la valeur brute du protocole (peut être null)
     * @return la carte lue, jamais null (vide : rien de lisible)
     */
    private static java.util.Map<String, Object> dataOf(Object data) {
        if (data instanceof java.util.Map<?, ?> map) {
            java.util.Map<String, Object> read = new java.util.LinkedHashMap<>();
            for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() instanceof String key) {
                    read.put(key, entry.getValue());
                }
            }
            return java.util.Collections.unmodifiableMap(read);
        }
        return java.util.Map.of();
    }

    /**
     * Les remplacements d'une édition d'espace de travail pour UN
     * document : les deux formes du protocole s'y lisent (la carte
     * par URI, la liste des changements de documents) — les autres
     * documents se laissent (l'éditeur n'en tient qu'un). Le
     * renommage s'y sert aussi (sa réponse porte la même édition).
     *
     * @param edit l'édition de l'espace de travail du protocole
     * @param uri  le document interrogé
     * @return les remplacements du document, jamais null
     */
    public static List<LspTextEdit> editsOf(WorkspaceEdit edit, String uri) {
        List<LspTextEdit> edits = new ArrayList<>();
        if (edit == null) {
            return edits;
        }
        if (edit.getDocumentChanges() != null) {
            for (Either<TextDocumentEdit, org.eclipse.lsp4j.ResourceOperation> change
                    : edit.getDocumentChanges()) {
                if (change != null && change.isLeft()
                        && uri.equals(change.getLeft().getTextDocument().getUri())) {
                    for (Either<TextEdit, org.eclipse.lsp4j.SnippetTextEdit> text
                            : change.getLeft().getEdits()) {
                        // le remplacement simple seul se pose ; le
                        // fragment (le gabarit du protocole) ne
                        // s'écrit pas d'un texte — il se laisse
                        if (text != null && text.isLeft()) {
                            edits.add(LspTextEdit.fromLsp(text.getLeft()));
                        }
                    }
                }
            }
            return edits;
        }
        List<TextEdit> targeted = edit.getChanges() == null ? null : edit.getChanges().get(uri);
        if (targeted != null) {
            for (TextEdit text : targeted) {
                edits.add(LspTextEdit.fromLsp(text));
            }
        }
        return edits;
    }

    /**
     * Les remplacements d'une modification de l'espace de travail, PAR
     * document (le renommage touche souvent d'autres fichiers que le
     * courant) ; le remplacement-fragment (gabarit) se laisse, comme
     * dans {@link #editsOf}.
     *
     * @param edit la modification du serveur, null pour aucune
     * @return les remplacements par URI (l'ordre d'arrivée), jamais null
     */
    public static java.util.Map<String, List<LspTextEdit>> editsByUri(
            WorkspaceEdit edit) {
        java.util.Map<String, List<LspTextEdit>> byUri = new java.util.LinkedHashMap<>();
        if (edit == null) {
            return byUri;
        }
        if (edit.getDocumentChanges() != null) {
            for (Either<TextDocumentEdit, org.eclipse.lsp4j.ResourceOperation> change
                    : edit.getDocumentChanges()) {
                if (change != null && change.isLeft()) {
                    List<LspTextEdit> list = byUri.computeIfAbsent(
                            change.getLeft().getTextDocument().getUri(),
                            key -> new ArrayList<>());
                    for (Either<TextEdit, org.eclipse.lsp4j.SnippetTextEdit> text
                            : change.getLeft().getEdits()) {
                        if (text != null && text.isLeft()) {
                            list.add(LspTextEdit.fromLsp(text.getLeft()));
                        }
                    }
                }
            }
            return byUri;
        }
        if (edit.getChanges() != null) {
            for (java.util.Map.Entry<String, List<TextEdit>> entry
                    : edit.getChanges().entrySet()) {
                List<LspTextEdit> list = new ArrayList<>();
                for (TextEdit text : entry.getValue()) {
                    list.add(LspTextEdit.fromLsp(text));
                }
                byUri.put(entry.getKey(), list);
            }
        }
        return byUri;
    }
}
