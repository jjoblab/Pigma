package jo.pigma.editor;

import jo.pigma.analysis.SymbolIndex;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.EditorView.CompletionDocResolver;
import jo.pigma.editor.EditorView.SuggestionProvider;
import jo.pigma.editor.internal.suggest.SuggestionController;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.syntax.LanguageSyntax;

/** L'hôte du contrôleur des view.completionEngine().suggestions(la vue y dit son état). */
final class SuggestionsHost
        implements SuggestionController.Host {

    /** L'hôte vit près de la vue : il lit son état par le champ. */
    private final EditorView view;

    /** L'hôte naît au sein de la vue qu'il dessert. */
    SuggestionsHost(EditorView view) {
        this.view = view;
    }

    @Override
    public TextBuffer buffer() {
        return view.buffer;
    }

    @Override
    public CompletionCard completionCard() {
        return view.completionCard;
    }

    @Override
    public LanguageSyntax language() {
        return view.documents.language();
    }

    @Override
    public SymbolIndex symbolIndex() {
        return view.symbolIndex;
    }

    @Override
    public SuggestionProvider suggestionProvider() {
        return view.suggestionProvider;
    }

    @Override
    public CompletionDocResolver completionDocResolver() {
        return view.completionDocResolver;
    }

    @Override
    public void post(Runnable action) {
        view.post(action);
    }

    @Override
    public void invalidate() {
        view.invalidate();
    }
}
