package jo.pigma.editor.internal.suggest;

/**
 * LE RANG DES CANDIDATS DE COMPLÉTION (la recette de l'éditeur de
 * référence) : la liste qui se raffine à chaque lettre ne garde pas
 * l'ordre du serveur seul — la QUALITÉ de la correspondance du
 * préfixe tapé y dit le palier, le serveur y dit sa pertinence.
 *
 * <p>Les paliers de la référence : la correspondance EXACTE d'abord,
 * le préfixe SENSIBLE à la casse, le préfixe PLIÉ (la casse y est
 * ignorée), les BOSSONS DU CHAMEAU (« CS » y attrape
 * « ColumnScope » — chaque lettre tapée y suit un bossse du nom), la
 * SOUS-SÉQUENCE (les lettres s'y suivent dans l'ordre, même éparces).
 * La FAUTE DE FRAPPE bornée (« Colunm » y attrape « Column ») vit en
 * DERNIER RECOURS : le palier ne s'ouvre QUE quand aucun candidat ne
 * répond aux paliers d'avant — une liste honnête ne devine jamais
 * tant qu'elle sait.</p>
 */
public final class CompletionRank {

    /** Le candidat EST le mot tapé (la casse y compte). */
    public static final int TIER_EXACT = 0;

    /** Le mot tapé y préfixe le candidat, la casse y compte. */
    public static final int TIER_PREFIX_CASE = 1;

    /** Le mot tapé y préfixe le candidat, la casse pliée. */
    public static final int TIER_PREFIX_FOLDED = 2;

    /** Les lettres tapées suivent les bossse du chameau du candidat. */
    public static final int TIER_HUMPS = 3;

    /** Les lettres tapées s'y suivent dans l'ordre (la sous-séquence). */
    public static final int TIER_SUBSEQUENCE = 4;

    /** La faute bornée — le palier du dernier recours (jamais seul). */
    public static final int TIER_TYPO = 5;

    /** Aucun palier ne répond (le candidat reste hors liste). */
    public static final int TIER_NONE = -1;

    /** La recette statique ne s'installe pas. */
    private CompletionRank() {
    }

    /**
     * LE PALIER D'UN CANDIDAT pour le mot tapé : la meilleure
     * correspondance du candidat, la faute bornée EXCLUE (elle ne vit
     * qu'en dernier recours — le palier du candidat qui ne répond
     * qu'à la faute se demande à part, par
     * {@link #typoTier(String, Iterable)}).
     *
     * @param typed le mot tapé (vide : tout candidat répond au palier
     *              du préfixe plié — la liste entière vit)
     * @param name  le nom du candidat
     * @return le palier, {@link #TIER_NONE} quand rien ne répond
     */
    public static int tier(String typed, String name) {
        if (name == null || name.isEmpty()) {
            return TIER_NONE;
        }
        if (typed == null || typed.isEmpty()) {
            return TIER_PREFIX_FOLDED;
        }
        if (typed.equals(name)) {
            return TIER_EXACT;
        }
        if (name.startsWith(typed)) {
            return TIER_PREFIX_CASE;
        }
        if (name.regionMatches(true, 0, typed, 0, typed.length())) {
            return TIER_PREFIX_FOLDED;
        }
        if (humpsMatch(typed, name)) {
            return TIER_HUMPS;
        }
        if (subsequence(typed, name)) {
            return TIER_SUBSEQUENCE;
        }
        return TIER_NONE;
    }

    /**
     * LE PALIER DE LA FAUTE pour une liste : la faute bornée ne s'ouvre
     * QUE si AUCUN candidat ne répond aux paliers d'avant — le
     * dernier recours de la référence.
     *
     * @param typed le mot tapé
     * @param names les noms des candidats de la liste
     * @return {@link #TIER_TYPO} quand la faute seule répond,
     *         {@link #TIER_NONE} quand un palier d'avant vit (ou que
     *         rien ne répond)
     */
    public static int typoTier(String typed, Iterable<String> names) {
        if (typed == null || typed.length() < 2) {
            return TIER_NONE;
        }
        boolean anyAlive = false;
        for (String name : names) {
            int rank = tier(typed, name);
            if (rank != TIER_NONE) {
                anyAlive = true;
                break;
            }
        }
        if (anyAlive) {
            return TIER_NONE;
        }
        return TIER_TYPO;
    }

    /**
     * Le candidat répond-il à la faute bornée ? Une seule édition
     * (substitution, retrait, ajout — la TRANSPOSITION du plan y vaut
     * UNE : « Colunm » y attrape « Column ») sépare le mot tapé du
     * préfixe du candidat de SA longueur ; « Colum » n'y passe pas
     * (c'est un préfixe honnête — le palier plié s'en charge).
     *
     * @param typed le mot tapé
     * @param name  le nom du candidat
     * @return vrai quand une édition au plus sépare le mot du préfixe
     */
    public static boolean typoNear(String typed, String name) {
        if (typed == null || name == null || typed.length() < 2
                || Math.abs(typed.length() - name.length()) > 1) {
            return false;
        }
        int span = Math.min(typed.length(), name.length());
        return editDistanceAtMostOne(typed, name.substring(0, span));
    }

    /**
     * LES BOSSONS DU CHAMEAU : chaque lettre tapée y suit un bossse du
     * nom (le passage de minuscule à majuscule, la lettre qui suit un
     * trait de soulignement) — ou la lettre QUI SUIT directement la
     * lettre d'avant (« CoSc » y vit : C et o se suivent, S suit un
     * bossse, c la suit). Le tout, plié, de gauche à droite.
     *
     * @param typed le mot tapé
     * @param name  le nom du candidat
     * @return vrai quand les bossse répondent aux lettres tapées
     */
    public static boolean humpsMatch(String typed, String name) {
        if (typed == null || typed.isEmpty() || name == null
                || typed.length() > name.length()) {
            return false;
        }
        int at = 0;
        for (int index = 0; index < typed.length(); index++) {
            char wanted = typed.charAt(index);
            if (index > 0 && at < name.length()
                    && fold(name.charAt(at)) == fold(wanted)) {
                at++;
                continue;
            }
            int found = nextHump(name, at, wanted);
            if (found < 0) {
                return false;
            }
            at = found + 1;
        }
        return true;
    }

    /**
     * La sous-séquence pliée : les lettres tapées s'y suivent dans le
     * nom, dans l'ordre, même éparces.
     *
     * @param typed le mot tapé
     * @param name  le nom du candidat
     * @return vrai quand toutes les lettres s'y suivent
     */
    public static boolean subsequence(String typed, String name) {
        if (typed == null || name == null
                || typed.length() > name.length()) {
            return false;
        }
        int at = 0;
        for (int index = 0; index < typed.length(); index++) {
            char wanted = typed.charAt(index);
            boolean found = false;
            while (at < name.length()) {
                if (fold(name.charAt(at)) == fold(wanted)) {
                    found = true;
                    at++;
                    break;
                }
                at++;
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * Le prochain bossse du nom qui porte la lettre voulue : la
     * position zéro (le nom y naît), le passage de minuscule à
     * majuscule, la lettre qui suit un trait de soulignement ou un
     * chiffre.
     *
     * @param name   le nom du candidat
     * @param from    la position où la recherche part
     * @param wanted  la lettre tapée
     * @return la position du bossse, -1 quand aucun ne répond
     */
    private static int nextHump(String name, int from, char wanted) {
        for (int at = Math.max(0, from); at < name.length(); at++) {
            if (!isHumpStart(name, at)) {
                continue;
            }
            if (fold(name.charAt(at)) == fold(wanted)) {
                return at;
            }
        }
        return -1;
    }

    /**
     * La position y naît-elle un bossse ? La première lettre du nom,
     * le passage de minuscule à majuscule, la lettre qui suit un trait
     * de soulignement ou un chiffre.
     */
    private static boolean isHumpStart(String name, int at) {
        if (at <= 0) {
            return true;
        }
        char before = name.charAt(at - 1);
        char sign = name.charAt(at);
        if (before == '_' || Character.isDigit(before)) {
            return true;
        }
        return Character.isLowerCase(before) && Character.isUpperCase(sign);
    }

    /** Le pli de la casse (l'ASCII y suffit — l'identifiant). */
    private static char fold(char sign) {
        return Character.toLowerCase(sign);
    }

    /**
     * La distance d'édition bornée à UN : une substitution, un retrait,
     * un ajout ou une TRANSPOSITION (deux lettres voisines échangées —
     * « Colunm » / « Column ») au plus sépare les deux mots.
     */
    private static boolean editDistanceAtMostOne(String left, String right) {
        if (Math.abs(left.length() - right.length()) > 1) {
            return false;
        }
        int index = 0;
        int shifts = 0;
        int first = left.length();
        int second = right.length();
        while (index < Math.min(first, second)) {
            if (left.charAt(index) != right.charAt(index)) {
                shifts++;
                if (shifts > 1) {
                    return false;
                }
                // LA TRANSPOSITION : deux lettres voisines échangées
                // (le « Colunm » du plan — m et n permutés)
                if (index + 1 < Math.min(first, second)
                        && left.charAt(index + 1) == right.charAt(index)
                        && left.charAt(index) == right.charAt(index + 1)) {
                    return left.substring(index + 2)
                            .equals(right.substring(index + 2));
                }
                if (first == second) {
                    // la substitution : la suite doit être IDENTIQUE
                    return left.substring(index + 1)
                            .equals(right.substring(index + 1));
                }
                if (first > second) {
                    // un retrait côté gauche : la suite se compare à la
                    // lettre suivante de gauche
                    return left.substring(index + 1)
                            .equals(right.substring(index));
                }
                // un ajout côté gauche : la suite de gauche se
                // compare à la lettre suivante de droite
                return left.substring(index)
                        .equals(right.substring(index + 1));
            }
            index++;
        }
        return Math.abs(first - second) <= 1 - shifts;
    }
}
