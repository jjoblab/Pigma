package jo.pigma.lsp;

import org.eclipse.lsp4j.ParameterInformation;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Tuple.Two;
import org.eclipse.lsp4j.MarkupContent;

import java.util.ArrayList;
import java.util.List;

/**
 * L'aide aux paramètres du serveur, AVEC SES SURCHARGES : le défaut
 * du rapport des popups — l'adaptation d'avant gardait la signature
 * ACTIVE seule, les surcharges du serveur mouraient en chemin (une
 * rangée par surcharge devait vivre, le sélecteur « 1 sur 3 » avec).
 * Le domaine porte TOUTES les signatures, chacune avec sa
 * documentation et ses paramètres documentés ; l'index de la
 * signature active et du paramètre actif s'y ajoutent (la frappe les
 * déplace — les virgules font avancer le paramètre, le changement
 * d'appel peut changer la signature active).
 *
 * @param signatures       les surcharges, au moins une
 * @param activeSignature   l'index de la signature active (0 sans désignation)
 * @param activeParameter   l'index du paramètre actif (0 sans désignation)
 */
public record LspSignatureHelp(List<LspSignature> signatures,
        int activeSignature, int activeParameter) {

    /**
     * Une surcharge : sa ligne de signature (le nom appelé, ses
     * paramètres entre parenthèses), sa documentation, ses paramètres
     * — chacun avec sa ligne et sa documentation propre.
     *
     * @param label         la ligne de la signature
     * @param documentation la documentation de la signature (vide pour aucune)
     * @param parameters    les paramètres, chacun avec sa documentation
     */
    public record LspSignature(String label, String documentation,
            List<LspParameter> parameters) {
    }

    /**
     * Un paramètre de signature : sa ligne (le type et le nom), sa
     * documentation propre (le serveur la porte souvent — la carte
     * la montre sur le paramètre ACTIF) et ses DÉCALAGES dans la ligne
     * de signature (la forme `[start, end]` du protocole — la carte y
     * surligne l'actif sans re-découper la ligne ; −1 quand le serveur
     * n'en porte pas).
     *
     * @param label         la ligne du paramètre
     * @param documentation la documentation du paramètre (vide pour aucune)
     * @param start         le début du paramètre dans la ligne de signature (−1 sans)
     * @param end           la fin du paramètre dans la ligne de signature (−1 sans)
     */
    public record LspParameter(String label, String documentation,
            int start, int end) {

        /** Le paramètre SANS décalages (la compatibilité d'avant). */
        public LspParameter(String label, String documentation) {
            this(label, documentation, -1, -1);
        }
    }

    /**
     * L'adaptation d'une réponse du protocole : les surcharges ENTIERES
     * y rentrent (la documentation de chacune, les paramètres et la
     * leur), l'index de la signature active se BORNE à la liste (le
     * serveur peut désigner hors bornes — la première y vit, jamais
     * l'effondrement), le paramètre actif ne descend jamais sous zéro.
     *
     * @param help la réponse du serveur (null : le serveur ne sait pas)
     * @return l'aide complète, null si le serveur n'en porte aucune
     */
    public static LspSignatureHelp fromLsp(SignatureHelp help) {
        if (help == null || help.getSignatures() == null
                || help.getSignatures().isEmpty()) {
            return null;
        }
        List<LspSignature> signatures = new ArrayList<>();
        for (SignatureInformation information : help.getSignatures()) {
            if (information == null) {
                continue;
            }
            signatures.add(signatureOf(information));
        }
        if (signatures.isEmpty()) {
            return null;
        }
        int activeSignature = help.getActiveSignature() == null ? 0
                : help.getActiveSignature();
        if (activeSignature < 0 || activeSignature >= signatures.size()) {
            activeSignature = 0;
        }
        int activeParameter = help.getActiveParameter() == null ? 0
                : Math.max(0, help.getActiveParameter());
        return new LspSignatureHelp(signatures, activeSignature, activeParameter);
    }

    /** L'adaptation d'une signature du protocole. */
    private static LspSignature signatureOf(SignatureInformation information) {
        String label = information.getLabel() == null ? "" : information.getLabel();
        String documentation = documentationText(information.getDocumentation());
        List<LspParameter> parameters = new ArrayList<>();
        if (information.getParameters() != null) {
            for (ParameterInformation parameter : information.getParameters()) {
                if (parameter == null) {
                    continue;
                }
                parameters.add(parameterOf(parameter, label));
            }
        }
        return new LspSignature(label, documentation, List.copyOf(parameters));
    }

    /**
     * L'adaptation d'un paramètre du protocole : les deux formes du
     * libellé s'y lisent (la chaîne nue, la paire de décalages dans la
     * ligne de signature — la coupe s'y extrait, bornée à la ligne, ET
     * les décalages VOYAGENT : la carte y surligne l'actif sans
     * re-découper la ligne, la découpe ne se trompe jamais sur la
     * virgule des génériques `Function1<A, B>`).
     */
    private static LspParameter parameterOf(ParameterInformation parameter,
            String signatureLabel) {
        String documentation = documentationText(parameter.getDocumentation());
        Either<String, Two<Integer, Integer>> label = parameter.getLabel();
        if (label == null) {
            return new LspParameter("", documentation);
        }
        if (label.isLeft()) {
            return new LspParameter(label.getLeft() == null ? "" : label.getLeft(),
                    documentation);
        }
        Two<Integer, Integer> offsets = label.getRight();
        if (offsets == null || offsets.getFirst() == null
                || offsets.getSecond() == null) {
            return new LspParameter("", documentation);
        }
        int from = Math.max(0, Math.min(offsets.getFirst(), signatureLabel.length()));
        int to = Math.max(from, Math.min(offsets.getSecond(), signatureLabel.length()));
        return new LspParameter(signatureLabel.substring(from, to), documentation, from, to);
    }

    /** Le texte d'une documentation du protocole (nue ou balisée). */
    private static String documentationText(
            Either<String, MarkupContent> documentation) {
        if (documentation == null) {
            return "";
        }
        if (documentation.isLeft()) {
            return documentation.getLeft() == null ? "" : documentation.getLeft();
        }
        return documentation.getRight() == null
                || documentation.getRight().getValue() == null
                ? "" : documentation.getRight().getValue();
    }
}
