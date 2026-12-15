package jo.pigma.lsp;

/**
 * Une cible « GO TO Super » du serveur ({@code
 * textDocument/superDefinition} — le contrat du fil des serveurs
 * assemblés) : l'emplacement du même-nommé dans un SUPERTYPE ou du
 * supertype DIRECT du type en contexte, avec son LIBELLÉ picker.
 *
 * <p>Le {@code path} suit le contrat du serveur : un chemin NU
 * ({@code /projet/Base.java}) ou une URI ({@code file:///…/Base.kt},
 * {@code jar:file:…!/…class}) — la façade NORMALISE (préfixe
 * {@code file://} quand aucun schéma ne vit).</p>
 *
 * @param path  le chemin ou l'URI du document porteur, jamais null
 * @param start l'offset du NOM déclaré dans ce document
 * @param end   la fin (exclusive) du nom
 * @param label le libellé picker (« nom  ·  conteneur ») affiché tel
 *              quel par la carte des cibles
 */
public record LspSuperTarget(String path, int start, int end, String label) {
}
