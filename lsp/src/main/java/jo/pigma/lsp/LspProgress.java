package jo.pigma.lsp;

/**
 * Une phase de la progression d'un travail du serveur (la notification
 * {@code $/progress} du protocole) : l'indexation d'un serveur de
 * langage s'y raconte en direct — le titre du travail à sa naissance
 * ({@code begin}), le message et le pourcentage à chaque compte rendu
 * ({@code report}), le mot de la fin ({@code end}).
 *
 * <p><b>La philosophie demeure</b> : rien ne se déclare sans
 * gestionnaire — la capacité client {@code window.workDoneProgress}
 * ne se pose QUE si l'hôte a branché son écouteur de progression ; le
 * serveur qui la voit alors sait que ses comptes rendus auront un
 * lecteur. L'hôte y lit l'état de ses serveurs en direct (la pastille
 * d'indexation de l'atelier, la carte des travaux en cours).</p>
 *
 * @param phase      la phase du travail : {@code "begin"}, {@code "report"} ou
 *                   {@code "end"}, jamais null
 * @param title      le titre du travail (porté par {@code begin},
 *                   null ensuite)
 * @param message    le compte rendu courant (peut être null)
 * @param percentage le pourcentage 0-100 du protocole (peut être
 *                   null : le serveur ne le connaît pas toujours)
 * @param cancellable le travail peut-il s'annuler (porté par
 *                   {@code begin}, null sinon)
 */
public record LspProgress(String phase, String title, String message,
        Integer percentage, Boolean cancellable) {

    /** La phase de naissance du travail. */
    public static final String PHASE_BEGIN = "begin";

    /** La phase de compte rendu du travail. */
    public static final String PHASE_REPORT = "report";

    /** La phase de fin du travail. */
    public static final String PHASE_END = "end";
}
