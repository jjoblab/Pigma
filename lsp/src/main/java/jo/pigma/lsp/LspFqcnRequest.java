package jo.pigma.lsp;

/**
 * La demande de FQCN binaire ({@code textDocument/decompiledSource}) :
 * le nom canonique de la classe dont la source se demande.
 *
 * @param fqcn le nom canonique (p. ex. « androidx.activity.ComponentActivity »)
 */
public record LspFqcnRequest(String fqcn) {
}
