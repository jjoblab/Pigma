package jo.pigma.editor.internal.suggest;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.analysis.SymbolIndex;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.EditorView.CompletionDocAnswer;
import jo.pigma.editor.EditorView.CompletionDocResolver;
import jo.pigma.editor.EditorView.SignatureHelp;
import jo.pigma.editor.EditorView.SuggestionProvider;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.syntax.LanguageKeywords;
import jo.pigma.syntax.LanguageSyntax;

/**
 * LE CONTRÔLEUR DES SUGGESTIONS : la fusion des candidats de la
 * complétion (les mots-clés du langage, l'index local des symboles,
 * les mots de la fenêtre du caret, les candidats du fournisseur), la
 * documentation du candidat choisi (la résolution asynchrone du
 * protocole) et l'aide aux paramètres par l'index local.
 *
 * <p>Le contrôleur ne détient AUCUN état entre deux trames : la
 * carte vivante garde la liste (l'état observable), la vue garde
 * l'origine du mot en cours. Le nom de la documentation en vol y
 * vit : la résolution ne se re-part pas tant que le serveur n'a pas
 * répondu.</p>
 */
public final class SuggestionController {

    /** La vue hôte (l'état et les cartes y vivent). */
    private final Host host;

    /** Le nom de la documentation demandée (null : rien en vol). */
    private String pendingDocName;

    /**
     * Un contrôleur neuf.
     *
     * @param host la vue hôte
     */
    public SuggestionController(Host host) {
        this.host = host;
    }

    /**
     * LA FUSION DES CANDIDATS : les candidats locaux (mots-clés du
     * langage, index des symboles, mots de la fenêtre) puis ceux du
     * fournisseur (sans doublon de nom) ; la carte VIVANTE dont la
     * fraîche liste se vide garde sa liste d'avant FILTRÉE au
     * préfixe neuf ; la documentation résolue d'une entrée d'avant
     * survit à la re-fusion (le nom dit l'identité, le contenu
     * demeure) ; la documentation du candidat choisi part au
     * résolveur (la résolution en vol ne se re-part pas).
     *
     * @param caret     le décalage du curseur
     * @param wordStart le début du mot au curseur
     */
    public void mergeSuggestions(int caret, int wordStart) {
        CompletionCard card = host.completionCard();
        TextBuffer buffer = host.buffer();
        String prefix = buffer.getText(wordStart, caret).toString();
        // (le préfixe vide — après un « . » — ne propose aucun mot-clé
        // local : seul le serveur sait ce que le point ouvre)
        List<CompletionCard.Entry> merged = prefix.isEmpty()
                ? new ArrayList<>()
                : new ArrayList<>(localCompletionEntries(prefix, caret));
        SuggestionProvider provider = host.suggestionProvider();
        if (provider != null) {
            int line = buffer.lineOfOffset(caret);
            List<CompletionCard.Entry> served = provider.completionsFor(
                    prefix, line, caret - buffer.getLineStart(line));
            for (CompletionCard.Entry servedEntry : served) {
                if (servedEntry == null || servedEntry.name().isEmpty()) {
                    continue;
                }
                boolean duplicate = false;
                for (CompletionCard.Entry entry : merged) {
                    if (entry.name().equals(servedEntry.name())) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    merged.add(servedEntry);
                }
            }
        }
        // la carte VIVANTE dont la fraîche liste se vide garde sa
        // liste d'avant FILTRÉE au préfixe neuf (la référence : la carte ne
        // se referme pas à la frappe — l'index court, ses candidats
        // d'avant restent une indication)
        if (merged.isEmpty() && card.isShown()) {
            List<CompletionCard.Entry> kept = new ArrayList<>();
            for (CompletionCard.Entry entry : card.entries()) {
                if (entry.name().regionMatches(true, 0, prefix, 0,
                        prefix.length())) {
                    kept.add(entry);
                }
            }
            merged = kept;
        }
        // LA DOCUMENTATION VIT DANS LA CARTE : la documentation du
        // candidat résolue (l'asynchrone du serveur) survit à la
        // re-fusion de la trame — l'entrée neuve du fournisseur peut
        // porter son documentation vide (le cache d'en-dessous peut
        // n'avoir pas encore la réponse) : l'entrée D'AVANT la lui
        // rend (le nom dit l'identité, le contenu demeure)
        if (card.isShown()) {
            for (int at = 0; at < merged.size(); at++) {
                CompletionCard.Entry fresh = merged.get(at);
                if (fresh.documentation().isEmpty()) {
                    CompletionCard.Entry old = card
                            .documentationOf(fresh.name());
                    if (old != null) {
                        merged.set(at, new CompletionCard.Entry(fresh.name(),
                                fresh.detail(), fresh.kind(), fresh.deprecated(),
                                old.documentation(), old.markdownDoc(),
                                fresh.insertText(), fresh.insertStart(),
                                fresh.insertEnd()));
                    }
                }
            }
        }
        card.set(merged, prefix);
        askChosenDocumentation();
    }

    /**
     * Le nom de la documentation en vol se range (le document a
     * changé : la réponse qui revient ne dit plus rien).
     */
    public void forgetPendingDocumentation() {
        pendingDocName = null;
    }

    /**
     * La documentation du candidat CHOISI se demande : celle qui
     * manque part au résolveur (le {@code completionItem/resolve}
     * du protocole) ; la résolution en vol ne se RE-PART PAS (sans
     * garde, la trame suivante redemandait CE qu'un serveur lent
     * n'avait pas encore rendu — la tempête de questions).
     */
    /** La documentation du candidat choisi part au résolveur. */
    public void askChosenDocumentation() {
        CompletionDocResolver resolver = host.completionDocResolver();
        if (resolver == null) {
            return;
        }
        CompletionCard card = host.completionCard();
        int at = card.highlighted();
        if (at < 0 || at >= card.entries().size()) {
            return;
        }
        CompletionCard.Entry chosen = card.entries().get(at);
        if (!chosen.documentation().isEmpty()) {
            return;
        }
        if (chosen.name().equals(pendingDocName)) {
            return;
        }
        pendingDocName = chosen.name();
        final String name = chosen.name();
        resolver.documentationFor(chosen, (documentation, markdown) ->
                host.post(() -> {
                    if (name.equals(pendingDocName)) {
                        pendingDocName = null;
                    }
                    if (documentation != null && !documentation.isEmpty()
                            && card.setDocumentation(name, documentation,
                                    markdown)) {
                        host.invalidate();
                    }
                }));
    }

    /**
     * Les candidats locaux de la complétion : les mots-clés du
     * langage d'abord (la complétion de base SANS serveur — la leçon
     * de la référence), puis l'index local des symboles (la nature y
     * porte l'icône, la nature et la ligne de déclaration portent la
     * colonne de droite — la facture de l'atelier). Le serveur
     * branché évince le tout (son fournisseur y prime).
     *
     * @param prefix le préfixe tapé
     * @return les candidats détaillés, jamais null
     */
    public List<CompletionCard.Entry> localCompletionEntries(
            String prefix, int caret) {
        List<CompletionCard.Entry> entries = new ArrayList<>();
        LanguageSyntax syntax = host.language();
        if (syntax != null) {
            for (String keyword : LanguageKeywords.of(syntax)) {
                if (prefix.isEmpty() || keyword.regionMatches(true, 0,
                        prefix, 0, prefix.length())) {
                    entries.add(new CompletionCard.Entry(keyword,
                            "mot-clé", CompletionCard.KIND_KEYWORD));
                }
                if (entries.size() >= 12) {
                    break;
                }
            }
        }
        SymbolIndex index = host.symbolIndex();
        if (index == null) {
            // L'INDEX EN COURS DE CONSTRUCTION NE VIDE PAS LA CARTE
            // (la leçon de l'éditeur de référence : sa complétion de base naît du TEXTE
            // lui-même — les identifiants déjà tapés s'y proposent
            // sans serveur ni index) : les mots du document autour du
            // caret répondent à leur place (une fenêtre bornée, jamais
            // le document pour une complétion)
            return wordsOfWindow(prefix, entries, 4096, caret);
        }
        for (SymbolIndex.Candidate candidate : index.queryDetailed(prefix, 8)) {
            String nature = candidate.nature();
            int kind = CompletionCard.KIND_WORD;
            if ("type".equals(nature)) {
                kind = CompletionCard.KIND_CLASS;
            } else if ("méthode".equals(nature)) {
                kind = CompletionCard.KIND_FUNCTION;
            } else if ("champ".equals(nature)) {
                kind = CompletionCard.KIND_FIELD;
            }
            String detail = "mot".equals(nature) ? ""
                    : nature + (candidate.line() >= 0 ? " · ligne " + (candidate.line() + 1)
                            : "");
            entries.add(new CompletionCard.Entry(candidate.name(), detail, kind));
            if (entries.size() >= 20) {
                break;
            }
        }
        return entries;
    }

    /**
     * Les mots d'une fenêtre du tampon autour du caret (le socle de
     * la complétion SANS index) : les identifiants de la fenêtre qui
     * poursuivent le préfixe s'y proposent, sans doublon, au plafond
     * posé.
     */
    private List<CompletionCard.Entry> wordsOfWindow(String prefix,
            List<CompletionCard.Entry> entries, int window, int caret) {
        TextBuffer buffer = host.buffer();
        int from = Math.max(0, caret - window);
        int to = Math.min(buffer.length(), caret + window / 2);
        List<String> seen = new ArrayList<>();
        for (CompletionCard.Entry entry : entries) {
            seen.add(entry.name());
        }
        for (int at = from; at < to && entries.size() < 20; ) {
            char c = buffer.charAt(at);
            if (Character.isJavaIdentifierStart(c)) {
                int start = at;
                while (at < to && Character.isJavaIdentifierPart(buffer.charAt(at))) {
                    at++;
                }
                String word = buffer.getText(start, at).toString();
                if (word.length() >= 2
                        && word.regionMatches(true, 0, prefix, 0, prefix.length())
                        && !seen.contains(word)) {
                    seen.add(word);
                    entries.add(new CompletionCard.Entry(word, "mot",
                            CompletionCard.KIND_WORD));
                }
            } else {
                at++;
            }
        }
        return entries;
    }

    /**
     * L'aide aux paramètres par l'index local : l'appel se lit en
     * remontant du curseur vers sa parenthèse ouvrante non fermée (la
     * fenêtre se borne à 256 caractères — jamais le document pour un
     * appel) ; le nom de l'appel se cherche dans les déclarations, la
     * ligne de la déclaration devient la signature (coupée de son
     * bloc ouvrant) ; les virgules de profondeur nulle entre
     * l'ouvrante et le curseur disent le paramètre actif.
     *
     * @param caret le décalage du curseur dans le tampon
     * @return la signature et son paramètre actif, null hors appel
     */
    public SignatureHelp localSignatureAt(int caret) {
        TextBuffer buffer = host.buffer();
        SymbolIndex index = host.symbolIndex();
        if (caret <= 0 || caret > buffer.length() || index == null) {
            return null;
        }
        int windowStart = Math.max(0, caret - 256);
        // l'ouvrante non fermée : en remontant du curseur, les
        // fermantes se consomment, l'ouvrante à profondeur nulle est
        // celle de l'appel ; un finisseur d'instruction avant elle
        // coupe la recherche
        int depth = 0;
        int openParen = -1;
        for (int at = caret - 1; at >= windowStart; at--) {
            char c = buffer.charAt(at);
            if (c == ')') {
                depth++;
            } else if (c == '(') {
                if (depth == 0) {
                    openParen = at;
                    break;
                }
                depth--;
            } else if (c == ';' || c == '{' || c == '}') {
                return null;
            }
        }
        if (openParen < 0) {
            return null;
        }
        // le nom de l'appel : le mot avant l'ouvrante
        int nameEnd = openParen;
        while (nameEnd > windowStart
                && Character.isWhitespace(buffer.charAt(nameEnd - 1))) {
            nameEnd--;
        }
        int nameStart = nameEnd;
        while (nameStart > windowStart && isWordChar(buffer.charAt(nameStart - 1))) {
            nameStart--;
        }
        if (nameStart == nameEnd) {
            return null;
        }
        String callName = buffer.getText(nameStart, nameEnd).toString();
        // le paramètre actif : les virgules de profondeur nulle
        int active = 0;
        int nested = 0;
        for (int at = openParen + 1; at < caret; at++) {
            char c = buffer.charAt(at);
            if (c == '(' || c == '[' || c == '{') {
                nested++;
            } else if (c == ')' || c == ']' || c == '}') {
                nested--;
            } else if (c == ',' && nested == 0) {
                active++;
            }
        }
        // la déclaration du nom : sa ligne devient la signature
        for (SymbolIndex.Symbol symbol : index.symbols()) {
            if (symbol.name().equals(callName)) {
                int lineStart = buffer.getLineStart(symbol.line());
                int lineEnd = buffer.getLineEnd(symbol.line());
                String text = buffer.getText(lineStart, lineEnd).toString();
                if (text.endsWith("{")) {
                    text = text.substring(0, text.length() - 1).trim();
                }
                if (text.isEmpty() || text.indexOf('(') < 0) {
                    return null;
                }
                return new SignatureHelp(
                        List.of(new SignatureHelp.Overload(text, List.of())),
                        0, active);
            }
        }
        return null;
    }

    /** Le caractère d'un mot (lettre, chiffre, souligné, ou étendu). */
    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /** La vue hôte du contrôleur des suggestions. */
    public interface Host {

        /** Le tampon du document. */
        TextBuffer buffer();

        /** La carte de complétion (la liste y vit). */
        CompletionCard completionCard();

        /** Le langage courant (null : aucun — les mots-clés se taisent). */
        LanguageSyntax language();

        /** L'index local des symboles (null : en construction ou aucun). */
        SymbolIndex symbolIndex();

        /** Le fournisseur de complétion de l'hôte (null : aucun). */
        SuggestionProvider suggestionProvider();

        /** Le résolveur de documentation (null : aucun). */
        CompletionDocResolver completionDocResolver();

        /** Reprend un Runnable sur le fil de la vue. */
        void post(Runnable action);

        /** Redessine la vue. */
        void invalidate();
    }
}
