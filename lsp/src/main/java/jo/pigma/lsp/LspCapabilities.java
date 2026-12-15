package jo.pigma.lsp;

import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que le serveur déclare savoir à l'initialisation : une fonction
 * par fournisseur (le survol, la complétion, la définition, le
 * renommage…). La façade y lit ce qu'elle peut brancher — demander
 * une fonction que le serveur n'a pas déclarée y offense le protocole
 * (la leçon de l'éditeur de référence : les capacités y
 * décident aussi — le formateur ne se pose que sur la déclaration du
 * serveur).
 *
 * @param hover             le survol
 * @param completion        la complétion
 * @param completionResolve la résolution des candidats de complétion
 *                          (la documentation à la sélection)
 * @param signatureHelp     l'aide aux paramètres
 * @param definition        l'aller-à la définition
 * @param references        les références du symbole
 * @param prepareRename     la préparation du renommage (la plage
 *                          renommable)
 * @param rename            le renommage du symbole
 * @param codeAction        les corrections rapides
 * @param documentHighlight les occurrences du symbole
 * @param formatting        le formatage du document
 * @param documentSymbol    les symboles du document (la table des
 *                          matières)
 * @param workspaceSymbol   les symboles de l'espace de travail
 *                          (l'aller au symbole)
 * @param foldingRange      les plis du serveur
 * @param inlayHint         les indices posés dans le texte
 * @param semanticTokens    les jetons sémantiques (la coloration du
 *                          serveur)
 * @param superDefinition   le Go-to-Super ({@code experimental
 *                          .superDefinitionProvider} — le contrat
 *                          des serveurs assemblés)
 * @param completionTriggers les caractères déclencheurs de complétion
 *                          annoncés par le serveur (l'ordre y est
 *                          préservé — le protocole parle, l'éditeur
 *                          écoute : la carte s'ouvre sur CE que le
 *                          serveur sait compléter, plus une liste en
 *                          dur qui ignore sa déclaration ; vide quand
 *                          le serveur n'en annonce aucun)
 */
public record LspCapabilities(boolean hover, boolean completion,
        boolean completionResolve, boolean signatureHelp,
        boolean definition, boolean references, boolean prepareRename, boolean rename,
        boolean codeAction, boolean documentHighlight, boolean formatting,
        boolean documentSymbol, boolean workspaceSymbol, boolean foldingRange,
        boolean inlayHint, boolean semanticTokens, boolean declaration,
        boolean implementation, boolean typeDefinition, boolean superDefinition,
        List<String> completionTriggers) {

    /** Le serveur qui n'a rien déclaré (la liaison sans initialisation). */
    public static final LspCapabilities NONE = new LspCapabilities(
            false, false, false, false, false, false, false, false, false, false,
            false, false, false, false, false, false, false, false, false, false,
            List.of());

    /**
     * Les capacités de la réponse d'initialisation : chaque
     * fournisseur déclaré vaut vrai (la valeur nue ou les options —
     * les deux formes du protocole ; l'absence vaut non).
     *
     * @param result la réponse du protocole, null pour rien
     * @return les capacités du serveur
     */
    public static LspCapabilities fromResult(InitializeResult result) {
        if (result == null || result.getCapabilities() == null) {
            return NONE;
        }
        return fromLsp(result.getCapabilities());
    }

    /**
     * Les capacités d'un objet de capacités lsp4j.
     *
     * @param capabilities les capacités du protocole
     * @return les capacités du domaine
     */
    public static LspCapabilities fromLsp(ServerCapabilities capabilities) {
        boolean renameDeclared = declared(capabilities.getRenameProvider());
        Boolean prepareDeclared = renameDeclared
                && capabilities.getRenameProvider().getRight() != null
                && Boolean.TRUE.equals(
                        capabilities.getRenameProvider().getRight().getPrepareProvider())
                ? Boolean.TRUE : Boolean.FALSE;
        return new LspCapabilities(
                declared(capabilities.getHoverProvider()),
                capabilities.getCompletionProvider() != null,
                capabilities.getCompletionProvider() != null
                        && Boolean.TRUE.equals(
                                capabilities.getCompletionProvider().getResolveProvider()),
                capabilities.getSignatureHelpProvider() != null,
                declared(capabilities.getDefinitionProvider()),
                declared(capabilities.getReferencesProvider()),
                prepareDeclared,
                renameDeclared,
                declared(capabilities.getCodeActionProvider()),
                declared(capabilities.getDocumentHighlightProvider()),
                declared(capabilities.getDocumentFormattingProvider()),
                declared(capabilities.getDocumentSymbolProvider()),
                declared(capabilities.getWorkspaceSymbolProvider()),
                declared(capabilities.getFoldingRangeProvider()),
                declared(capabilities.getInlayHintProvider()),
                capabilities.getSemanticTokensProvider() != null,
                declared(capabilities.getDeclarationProvider()),
                declared(capabilities.getImplementationProvider()),
                declared(capabilities.getTypeDefinitionProvider()),
                experimentalDeclared(capabilities, "superDefinitionProvider"),
                triggersAnnonces(capabilities));
    }

    /**
     * Le fournisseur EXPÉRIMENTAL déclaré ({@code experimental} du
     * protocole — le Go-to-Super des serveurs assemblés) : la clé à
     * vrai vaut oui, l'absence vaut non.
     *
     * @param capabilities les capacités du protocole
     * @param clef          le nom du fournisseur expérimental
     * @return vrai quand le serveur l'a déclaré
     */
    private static boolean experimentalDeclared(ServerCapabilities capabilities,
            String clef) {
        Object experimental = capabilities.getExperimental();
        // la forme du fil : lsp4j désérialise le membre libre en
        // JsonObject Gson (le protocole n'y connaît que « quelque
        // chose »)
        if (experimental instanceof com.google.gson.JsonObject annonce) {
            return annonce.has(clef) && annonce.get(clef).getAsBoolean();
        }
        // la forme en mémoire : un serveur assemblé dans le même
        // processus peut y poser la carte vivante
        if (experimental instanceof java.util.Map<?, ?> annonces) {
            Object annonce = annonces.get(clef);
            return Boolean.TRUE.equals(annonce);
        }
        return false;
    }

    /**
     * Les caractères déclencheurs annoncés par le serveur : ceux de
     * la complétion, DÉDUPLIQUÉS en gardant l'ordre d'annonce (le
     * premier gagne — l'ordre du serveur est une intention). La
     * liste vide vaut pour « le serveur n'a rien dit » : l'éditeur
     * retombe alors sur ses déclencheurs de repli.
     *
     * @param capabilities les capacités du protocole
     * @return les déclencheurs annoncés, jamais null
     */
    private static List<String> triggersAnnonces(ServerCapabilities capabilities) {
        if (capabilities.getCompletionProvider() == null
                || capabilities.getCompletionProvider().getTriggerCharacters() == null) {
            return List.of();
        }
        List<String> annonces = new ArrayList<>();
        for (String trigger : capabilities.getCompletionProvider().getTriggerCharacters()) {
            if (trigger != null && !trigger.isEmpty() && !annonces.contains(trigger)) {
                annonces.add(trigger);
            }
        }
        return List.copyOf(annonces);
    }

    /**
     * Le fournisseur déclaré : la valeur nue vraie ou les options
     * (les deux formes du protocole) ; l'absence ou la valeur fausse
     * vaut non.
     *
     * @param provider la déclaration du protocole
     * @return vrai quand le serveur sait faire
     */
    private static boolean declared(Either<Boolean, ?> provider) {
        return provider != null && (Boolean.TRUE.equals(provider.getLeft())
                || provider.getRight() != null);
    }
}
