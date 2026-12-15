package jo.pigma.editor.internal.popups;

import jo.pigma.editor.input.LiteralTweak;

/**
 * LA PORTE DE LA PASTILLE DU NOMBRE : les règles PURES de sa
 * naissance — la sélection vivante, la composition du clavier, la
 * complétion et l'aide aux paramètres parlent d'abord (la pastille
 * se met en retrait), le littéral doit vivre sous le curseur.
 */
public final class NumberTweakGate {

    /** La recette statique ne s'installe pas. */
    private NumberTweakGate() {
    }

    /**
     * La pastille naît-elle ? La sélection est EFFONDRÉE, la
     * composition du clavier est morte, la complétion et l'aide aux
     * paramètres ne vivent pas, un littéral ajustable vit sous le
     * curseur.
     *
     * @param selectionAlive la sélection vit-elle (curseur ≠ ancre)
     * @param composing      la composition du clavier vit-elle
     * @param completionLive la carte de complétion vit-elle
     * @param signatureLive  la carte d'aide aux paramètres vit-elle
     * @param literal        le littéral sous le curseur (null : rien)
     * @return vrai quand la pastille peut naître
     */
    public static boolean reveals(boolean selectionAlive, boolean composing,
            boolean completionLive, boolean signatureLive,
            LiteralTweak.Number literal) {
        return reveals(selectionAlive, composing, completionLive,
                signatureLive, literal != null);
    }

    /**
     * La pastille naît-elle ? La forme de L'UNION des littéraux — le
     * nombre ET le booléen de L'INTERRUPTTEUR (le « true/false →
     * switch » du plan H) y vivent de la même porte.
     *
     * @param selectionAlive la sélection vit-elle (curseur ≠ ancre)
     * @param composing      la composition du clavier vit-elle
     * @param completionLive la carte de complétion vit-elle
     * @param signatureLive  la carte d'aide aux paramètres vit-elle
     * @param literalAlive   un littéral ajustable vit sous le curseur
     * @return vrai quand la pastille peut naître
     */
    public static boolean reveals(boolean selectionAlive, boolean composing,
            boolean completionLive, boolean signatureLive,
            boolean literalAlive) {
        return !selectionAlive && !composing && !completionLive
                && !signatureLive && literalAlive;
    }

    /**
     * LE MODE DU REGARD pour le langage nommé : le BALISAGE (XML,
     * HTML) édite ses valeurs CITÉES, le CODE écarte ses chaînes.
     *
     * @param languageName le nom du langage du document (null : code)
     * @return le mode du regard du détecteur
     */
    public static LiteralTweak.Mode modeOf(String languageName) {
        if ("XML".equals(languageName) || "HTML".equals(languageName)) {
            return LiteralTweak.Mode.MARKUP;
        }
        return LiteralTweak.Mode.CODE;
    }
}
