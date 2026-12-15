package jo.pigma.lsp;

import java.util.concurrent.CompletableFuture;
import java.util.List;

import org.eclipse.lsp4j.TextDocumentPositionParams;
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest;

/**
 * LES REQUÊTES EXPÉRIMENTALES du serveur (le goto riche —
 * le contrat commun des serveurs assemblés) : le « Go to Super » et la
 * « source décompilée ». Un serveur standard qui ne les connaît pas ne
 * les reçoit JAMAIS (la capacité s'annonce dans {@code experimental}
 * avant que la façade n'interroge) — aucune interférence avec le
 * protocole 3.17.
 *
 * <p><b>LA CLÉ DU FIL</b> (le diagnostic de la relève du goto) : le typage des
 * RÉPONSES se résout dans le LANCEUR du client par ses INTERFACES
 * DISTANTES — la liaison pose donc CE contrat à côté du standard
 * {@link org.eclipse.lsp4j.services.LanguageServer} à la construction
 * du lanceur (jamais un proxy d'interface seul : la réponse y arrive
 * non typée, nulle en silence).</p>
 */
public interface ExperimentalService {

    /**
     * La méthode de BASE d'une redéfinition (GO TO Super) — le membre
     * du supertype, sinon le supertype direct du type en contexte.
     *
     * @param params la position du caret sur le nom
     * @return le futur des cibles (vide honnête : le caret ne porte
     *         pas de super)
     */
    @JsonRequest("textDocument/superDefinition")
    CompletableFuture<List<LspSuperTarget>> superDefinition(
            TextDocumentPositionParams params);

    /**
     * La source d'un FQCN binaire (attachée ou décompilée) : la
     * définition a répondu une URI {@code jar:file:…!/…class} — la
     * source lecture-seule se demande ici.
     *
     * @param params le FQCN demandé
     * @return le futur de la réponse (source nulle : introuvable)
     */
    @JsonRequest("textDocument/decompiledSource")
    CompletableFuture<LspDecompiledSource> decompiledSource(
            LspFqcnRequest params);
}
