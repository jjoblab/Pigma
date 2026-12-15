package jo.pigma.lsp;

/**
 * La réponse de la source décompilée ({@code
 * textDocument/decompiledSource}) : la source attachée ou décompilée
 * du FQCN demandé.
 *
 * @param source la source servie, null quand le serveur ne la tient
 *               pas (honnête — jamais un contenu inventé)
 */
public record LspDecompiledSource(String source) {
}
