package jo.pigma.sample.lsp;

import java.util.List;

/**
 * LE CATALOGUE DES SERVEURS DE LANGAGE (phase 3 de la refonte — le
 * plan §3) : les serveurs CONNUS de la démonstration — le serveur
 * DE DÉMONSTRATION (en processus, jamais un fournisseur), le
 * serveur EmmyLua (un exécutable réel embarqué), et le serveur
 * EXTERNE configurable (une commande et ses arguments — la
 * décision du plan §10 : jdtls et kotlin-language-server ne se
 * lancent pas simplement sur Android ; la démo ne les embarque
 * pas, elle propose la commande configurable, p. ex. via Termux
 * ou une connexion à venir).
 *
 * <p>L'écran des serveurs y lit sa liste ; le branchement vit à
 * l'hôte de l'éditeur (la façade s'y branche).</p>
 */
public final class ServerCatalog {

    /** Un serveur connu : son nom, son espèce, sa description. */
    public record Server(String name, String kind, String description) {
    }

    private ServerCatalog() {
    }

    /**
     * Les serveurs CONNUS de la démonstration (l'écran des serveurs
     * y lit sa liste).
     *
     * @return les serveurs, jamais null
     */
    public static List<Server> known() {
        return List.of(
                new Server("Serveur de démonstration", "en processus",
                        "Le serveur de test de la bibliothèque — jamais un "
                                + "fournisseur : les diagnostics, la "
                                + "complétion et le renommage du protocole "
                                + "s'y éprouvent au doigt."),
                new Server("EmmyLua 0.25.1", "processus réel",
                        "Le serveur Lua réel — un exécutable indépendant "
                                + "embarqué dans l'application, lancé par "
                                + "processus (lsp4j cadre les messages sur "
                                + "son entrée et sa sortie standard)."),
                new Server("Serveur externe", "commande configurable",
                        "Une commande et ses arguments (p. ex. via Termux) "
                                + "— le lancement par processus standard, "
                                + "le protocole sur l'entrée et la sortie."));
    }
}
