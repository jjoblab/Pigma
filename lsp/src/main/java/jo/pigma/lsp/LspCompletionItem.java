package jo.pigma.lsp;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionItemLabelDetails;
import org.eclipse.lsp4j.InsertReplaceEdit;
import org.eclipse.lsp4j.InsertTextFormat;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/**
 * Un candidat de complétion du serveur, ENTIER : le défaut du rapport
 * des popups — l'adaptation d'avant n'en gardait que le libellé, la
 * nature, le détail, la documentation, le texte d'insertion, l'ordre
 * du serveur et l'obsolescence se perdaient en chemin. Le candidat
 * porte tout ; la carte de complétion y nourrit ses colonnes (l'icône
 * de nature, le détail à droite, le barré de l'obsolescence) et le
 * panneau de documentation du candidat choisi.
 *
 * <p>Le billet du protocole ({@code raw}) demeure À L'INTÉRIEUR : la
 * résolution du candidat (le {@code completionItem/resolve} du
 * protocole) redemande AU SERVEUR le candidat ENTIER — la réponse y
 * REMPLIT la documentation (le serveur la retient souvent à la
 * sélection seule). Le billet ne sort jamais du module : la liaison
 * s'en sert, le domaine n'en parle pas.</p>
 */
public final class LspCompletionItem {

    /** Le libellé montré (jamais null, vide s'ignore à l'adaptation). */
    private final String label;

    /** La nature du protocole (valeur 1 à 25, 0 pour absente). */
    private final int kind;

    /** Le détail de droite (le type, la signature — vide pour aucun). */
    private final String detail;

    /** La documentation (le texte, nu ou balisé — vide pour aucune). */
    private final String documentation;

    /** La documentation est-elle balisée (Markdown du protocole) ? */
    private final boolean markdownDoc;

    /** Le texte à insérer (vide : le libellé s'insère). */
    private final String insertText;

    /** Le remplacement posé par le serveur (null : le préfixe remplacé). */
    private final LspTextEdit textEdit;

    /** Les remplacements qui suivent l'insertion (jamais null). */
    private final List<LspTextEdit> additionalTextEdits;

    /** L'ordre du serveur (vide : le libellé). */
    private final String sortText;

    /** Le texte de filtrage (vide : le libellé). */
    private final String filterText;

    /** Le candidat est-il obsolète (le barré de la carte) ? */
    private final boolean deprecated;

    /**
     * La FORME du candidat (le labelDetails.detail du protocole — les
     * paramètres d'une fonction, sa lambda, le type d'un champ).
     */
    private final String labelShape;

    /**
     * Le FQN/paquet du candidat (le labelDetails.description du
     * protocole — la seconde ligne de la rangée à la référence).
     */
    private final String packageHint;

    /**
     * LES CARACTÈRES DE VALIDATION (les commitCharacters du
     * protocole — leur frappe POSE le candidat retenu, le caractère
     * se tape après lui).
     */
    private final String commitCharacters;

    /** Le billet du protocole — la résolution le renverra (jamais rendu). */
    private final CompletionItem raw;

    private LspCompletionItem(String label, int kind, String detail,
            String documentation, boolean markdownDoc, String insertText,
            LspTextEdit textEdit, List<LspTextEdit> additionalTextEdits,
            String sortText, String filterText, boolean deprecated,
            String labelShape, String packageHint, String commitCharacters,
            CompletionItem raw) {
        this.label = label;
        this.kind = kind;
        this.detail = detail;
        this.documentation = documentation;
        this.markdownDoc = markdownDoc;
        this.insertText = insertText;
        this.textEdit = textEdit;
        this.additionalTextEdits = additionalTextEdits;
        this.sortText = sortText;
        this.filterText = filterText;
        this.deprecated = deprecated;
        this.labelShape = labelShape;
        this.packageHint = packageHint;
        this.commitCharacters = commitCharacters == null ? "" : commitCharacters;
        this.raw = raw;
    }

    /**
     * L'adaptation d'un candidat du protocole : les champs utiles y
     * rentrent — la nature en valeur du protocole, la documentation en
     * texte (le balisage s'y dit), le texte d'insertion (le champ nu,
     * sinon le texte du remplacement), le remplacement même, les
     * remplacements qui suivent, l'ordre du serveur, l'obsolescence.
     * Le billet du protocole y demeure (la résolution le veut).
     *
     * @param item le candidat du protocole
     * @return le candidat du domaine, null quand le libellé manque
     */
    public static LspCompletionItem fromLsp(CompletionItem item) {
        if (item == null || item.getLabel() == null || item.getLabel().isEmpty()) {
            return null;
        }
        CompletionItemKind nature = item.getKind();
        Either<String, MarkupContent> doc = item.getDocumentation();
        boolean markdownDoc = doc != null && doc.isRight()
                && doc.getRight() != null && "markdown".equals(doc.getRight().getKind());
        String documentation = documentationText(doc);
        LspTextEdit edit = editOf(item);
        CompletionItemLabelDetails details = item.getLabelDetails();
        return new LspCompletionItem(
                item.getLabel(),
                nature == null ? 0 : nature.getValue(),
                text(item.getDetail()),
                documentation,
                markdownDoc,
                insertionText(item),
                edit,
                editsOf(item.getAdditionalTextEdits()),
                text(item.getSortText()),
                text(item.getFilterText()),
                Boolean.TRUE.equals(item.getDeprecated()),
                details == null ? "" : text(details.getDetail()),
                details == null ? "" : text(details.getDescription()),
                commitsOf(item.getCommitCharacters()),
                item);
    }

    /**
     * Le candidat RÉSOLU : la réponse du protocole y remplit les
     * champs qui manquaient (la documentation surtout — le serveur la
     * retient à la sélection) ; les champs déjà portés demeurent
     * (la réponse du protocole répète le candidat entier, l'absent y
     * vaut « inchangé » pour ce candidat, pas « effacé »).
     *
     * @param resolved la réponse du serveur, null pour garder l'original
     * @return le candidat portant la documentation résolue
     */
    public LspCompletionItem merged(CompletionItem resolved) {
        if (resolved == null) {
            return this;
        }
        Either<String, MarkupContent> doc = resolved.getDocumentation();
        String freshDoc = documentationText(doc);
        boolean markdown = doc != null && doc.isRight()
                && doc.getRight() != null && "markdown".equals(doc.getRight().getKind());
        // LA RÉSOLUTION APPORTE SOUVENT LES IMPORTS : les serveurs
        // (jdtls, kotlin-language-server…) ne calculent les
        // additionalTextEdits — l'import automatique — qu'au
        // completionItem/resolve ; le candidat résolu les rend
        List<LspTextEdit> freshAdditional = additionalTextEdits.isEmpty()
                ? editsOf(resolved.getAdditionalTextEdits())
                : additionalTextEdits;
        LspTextEdit freshEdit = textEdit != null ? textEdit : editOf(resolved);
        return new LspCompletionItem(
                label,
                kind,
                detail.isEmpty() ? text(resolved.getDetail()) : detail,
                documentation.isEmpty() ? freshDoc : documentation,
                documentation.isEmpty() ? markdown : markdownDoc,
                insertText,
                freshEdit,
                freshAdditional,
                sortText,
                filterText,
                deprecated,
                labelShape,
                packageHint,
                commitCharacters,
                raw);
    }

    public String label() {
        return label;
    }

    /** La nature du protocole (0 : absente). */
    public int kind() {
        return kind;
    }

    /** Le détail de droite (vide pour aucun). */
    public String detail() {
        return detail;
    }

    /** La documentation (vide pour aucune). */
    public String documentation() {
        return documentation;
    }

    /** La documentation est-elle balisée (Markdown) ? */
    public boolean markdownDoc() {
        return markdownDoc;
    }

    /** Le texte à insérer (vide : le libellé s'insère). */
    public String insertText() {
        return insertText;
    }

    /** Le remplacement posé par le serveur (null : le préfixe remplacé). */
    public LspTextEdit textEdit() {
        return textEdit;
    }

    /** Les remplacements qui suivent l'insertion (jamais null). */
    public List<LspTextEdit> additionalTextEdits() {
        return additionalTextEdits;
    }

    /** L'ordre du serveur (vide : le libellé). */
    public String sortText() {
        return sortText;
    }

    /**
     * Le texte de FILTRAGE : ce que le préfixe tapé doit commencer
     * (le serveur y dit le nom nu quand son libellé porte un
     * complément — « ArrayList - java.util »), le libellé sinon.
     *
     * @return le texte de filtrage, jamais vide
     */
    public String filterKey() {
        return filterText.isEmpty() ? label : filterText;
    }

    /** Le candidat est-il obsolète ? */
    public boolean deprecated() {
        return deprecated;
    }

    /**
     * La FORME du candidat (le labelDetails.detail du protocole —
     * vide quand le serveur n'en porte pas).
     */
    public String labelShape() {
        return labelShape;
    }

    /**
     * Le FQN/paquet du candidat (le labelDetails.description du
     * protocole — vide quand le serveur n'en porte pas).
     */
    public String packageHint() {
        return packageHint;
    }

    /**
     * LES CARACTÈRES DE VALIDATION du candidat (les commitCharacters
     * du protocole, collés — vide quand le serveur n'en porte pas :
     * la frappe ordinaire demeure).
     */
    public String commitCharacters() {
        return commitCharacters;
    }

    /** Le billet du protocole (la résolution le renvoie — package seul). */
    CompletionItem raw() {
        return raw;
    }

    /** Le texte d'un champ nu (null devient vide). */
    private static String text(String value) {
        return value == null ? "" : value;
    }

    /**
     * Les caractères de validation collés (null ou vide du protocole
     * : aucun caractère ne valide).
     */
    private static String commitsOf(List<String> characters) {
        if (characters == null || characters.isEmpty()) {
            return "";
        }
        StringBuilder joined = new StringBuilder();
        for (String character : characters) {
            if (character != null && !character.isEmpty()) {
                joined.append(character.charAt(0));
            }
        }
        return joined.toString();
    }

    /** Le texte d'une documentation du protocole (nue ou balisée). */
    private static String documentationText(Either<String, MarkupContent> doc) {
        if (doc == null) {
            return "";
        }
        if (doc.isLeft()) {
            return text(doc.getLeft());
        }
        return doc.getRight() == null || doc.getRight().getValue() == null
                ? "" : doc.getRight().getValue();
    }

    /**
     * Le remplacement du candidat : les deux formes du protocole s'y
     * lisent (le remplacement simple, l'insérer-remplacer — la plage
     * de REMPLACEMENT y sert : le mot se tape, le candidat remplace
     * ce qui est tapé).
     */
    private static LspTextEdit editOf(CompletionItem item) {
        Either<TextEdit, InsertReplaceEdit> edit = item.getTextEdit();
        if (edit == null || edit.isLeft()) {
            if (edit == null || edit.getLeft() == null) {
                return null;
            }
            LspTextEdit plain = LspTextEdit.fromLsp(edit.getLeft());
            return new LspTextEdit(plain.range(),
                    plainOf(plain.newText(), item.getInsertTextFormat()));
        }
        InsertReplaceEdit both = edit.getRight();
        if (both == null) {
            return null;
        }
        org.eclipse.lsp4j.Range range = both.getReplace() != null
                ? both.getReplace() : both.getInsert();
        String newText = plainOf(both.getNewText(), item.getInsertTextFormat());
        return range == null ? null
                : new LspTextEdit(LspRange.fromLsp(range), newText);
    }

    /** Les remplacements qui suivent (null devient vide). */
    private static List<LspTextEdit> editsOf(List<TextEdit> edits) {
        List<LspTextEdit> converted = new ArrayList<>();
        if (edits != null) {
            for (TextEdit edit : edits) {
                if (edit != null) {
                    converted.add(LspTextEdit.fromLsp(edit));
                }
            }
        }
        return List.copyOf(converted);
    }

    /**
     * Le texte d'insertion du protocole : le champ nu, sinon le texte
     * du remplacement (la coquille du protocole le pose pour les deux
     * formes) — le gabarit fragmenté ne s'insère pas d'un texte, il
     * se laisse (le détail vit avec lui, la carte ne le demande pas).
     */
    private static String insertionText(CompletionItem item) {
        InsertTextFormat format = item.getInsertTextFormat();
        String plain = item.getInsertText();
        if (plain != null && !plain.isEmpty()) {
            return plainOf(plain, format);
        }
        String fromEdit = item.getTextEditText();
        if (fromEdit != null && !fromEdit.isEmpty()) {
            return plainOf(fromEdit, format);
        }
        return "";
    }

    /**
     * Le texte posé en CLAIR : un gabarit du protocole (Snippet)
     * perd ses champs — {@code ${1:nom}} devient {@code nom},
     * {@code $1}, {@code $0} et {@code ${1}} disparaissent, les
     * échappements ({@code \\$}, {@code \\}}, {@code \\\\}) se rendent ; un
     * texte brut passe tel quel (un « $ » de texte brut reste).
     */
    static String plainOf(String value, InsertTextFormat format) {
        if (value == null) {
            return "";
        }
        if (format != InsertTextFormat.Snippet) {
            return value;
        }
        StringBuilder out = new StringBuilder();
        int at = 0;
        while (at < value.length()) {
            char c = value.charAt(at);
            if (c == '\\' && at + 1 < value.length()
                    && "$}\\".indexOf(value.charAt(at + 1)) >= 0) {
                out.append(value.charAt(at + 1));
                at += 2;
            } else if (c == '$' && at + 1 < value.length()
                    && Character.isDigit(value.charAt(at + 1))) {
                at++;
                while (at < value.length() && Character.isDigit(value.charAt(at))) {
                    at++;
                }
            } else if (c == '$' && at + 1 < value.length()
                    && value.charAt(at + 1) == '{') {
                int close = at + 2;
                int depth = 1;
                while (close < value.length() && depth > 0) {
                    char d = value.charAt(close);
                    if (d == '\\') {
                        close++;
                    } else if (d == '{') {
                        depth++;
                    } else if (d == '}') {
                        depth--;
                    }
                    close++;
                }
                String inner = value.substring(at + 2,
                        Math.max(at + 2, Math.min(close - 1, value.length())));
                int colon = inner.indexOf(':');
                boolean numbered = !inner.isEmpty()
                        && Character.isDigit(inner.charAt(0));
                if (numbered && colon >= 0) {
                    out.append(plainOf(inner.substring(colon + 1), format));
                }
                at = close;
            } else {
                out.append(c);
                at++;
            }
        }
        return out.toString();
    }
}
