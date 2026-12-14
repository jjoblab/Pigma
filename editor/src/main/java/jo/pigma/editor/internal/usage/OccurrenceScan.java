package jo.pigma.editor.internal.usage;

import java.util.ArrayList;
import java.util.List;

/**
 * LE REPI TEXTUEL DES OCCURRENCES (la recette de la référence) : quand
 * le serveur se tait — un mot-clé (« import »), un segment de paquet
 * (« android »), un symbole non résolu — ou quand aucun serveur ne
 * vit (xml, gradle, texte simple), le mot entier sous le caret
 * s'illumine quand même : la teinte part d'un balayage textuel du
 * document, sensible à la casse, aux frontières d'identifiant.
 *
 * <p>La référence y demande la réponse du moteur D'ABORD et ne
 * recourt au balayage QUE sur son silence : le résolu (seuls les
 * noms qui SONT ce symbole, un « x » local d'une autre fonction reste
 * éteint) prime toujours sur le textuel. Le balayage lui-même est
 * PUR : les chaînes et les commentaires y comptent (la référence
 * n'y filtre pas non plus). Un mot qui n'apparaît qu'UNE fois ne se
 * pointe pas (l'usage seul ne dit rien) ; le hors norme ne paie
 * jamais la teinte ({@value #SCAN_CHAR_LIMIT} caractères).</p>
 */
public final class OccurrenceScan {

    /** Les bornes d'un mot, [début, fin) en offsets du document. */
    public record WordRange(int start, int end) {
    }

    /**
     * Le plafond du balayage textuel (un hors norme — un fichier
     * minifié — ne coûte jamais la pose du curseur ; la teinte s'y
     * tait, l'édition reste entière).
     */
    public static final int SCAN_CHAR_LIMIT = 256_000;

    /** La recette statique ne s'installe pas. */
    private OccurrenceScan() {
    }

    /**
     * LE MOT IDENTIFIANT SOUS LE CARET : le caret au début, au
     * milieu, À LA FIN du mot (« import| » vit sur « import ») ou
     * juste APRÈS sa fin. Le blanc et la ponctuation ne portent pas
     * de mot ; le mot commence par une lettre, « _ » ou « $ » (les
     * mots-clés y passent : import, when, android).
     *
     * @param doc   le document entier
     * @param caret la position du curseur
     * @return les bornes du mot, null hors identifiant
     */
    public static WordRange wordAt(CharSequence doc, int caret) {
        int length = doc.length();
        int at = Math.max(0, Math.min(caret, length));
        // LE CARET QUI REGARDE UN SIGNE NON-MOT : le mot vit derrière
        // lui (la fin du mot — « import| » ; le blanc après « foo |»)
        if (at == length || !isWordChar(doc.charAt(at))) {
            if (at > 0 && isWordChar(doc.charAt(at - 1))) {
                at--;
            }
        }
        if (at >= length || !isWordChar(doc.charAt(at))) {
            return null;
        }
        int start = at;
        while (start > 0 && isWordChar(doc.charAt(start - 1))) {
            start--;
        }
        int end = at + 1;
        while (end < length && isWordChar(doc.charAt(end))) {
            end++;
        }
        // IDENTIFIANT SEUL : le premier signe d'une lettre (ou _ $) —
        // « 16dp », « + », les blancs ne s'illuminent pas
        char first = doc.charAt(start);
        if (!Character.isLetter(first) && first != '_' && first != '$') {
            return null;
        }
        return new WordRange(start, end);
    }

    /**
     * LES OCCURRENCES DU MOT ENTIER : balayage textuel sensible à la
     * casse, aux frontières d'identifiant (le « import » de
     * « important » ne compte pas). Le mot sous le caret compte
     * parmi elles ; moins de DEUX occurrences ne se pointent pas (un
     * usage seul ne dit rien — la leçon de la référence).
     *
     * @param doc  le document entier (l'instantané du tampon)
     * @param word le mot visé (null : rien)
     * @return les occurrences, vide quand il n'y en a pas à dire
     */
    public static List<WordRange> wholeWord(CharSequence doc, WordRange word) {
        if (word == null || doc.length() > SCAN_CHAR_LIMIT) {
            return List.of();
        }
        int needleStart = word.start();
        int needleEnd = word.end();
        int needleLength = needleEnd - needleStart;
        if (needleLength <= 0 || needleEnd > doc.length()) {
            return List.of();
        }
        List<WordRange> found = new ArrayList<>();
        int length = doc.length();
        char first = doc.charAt(needleStart);
        int at = 0;
        while (at + needleLength <= length) {
            if (doc.charAt(at) == first && matchesAt(doc, at,
                    needleStart, needleLength)
                    && (at == 0 || !isWordChar(doc.charAt(at - 1)))
                    && (at + needleLength == length
                            || !isWordChar(doc.charAt(at + needleLength)))) {
                found.add(new WordRange(at, at + needleLength));
                at += needleLength;
                continue;
            }
            at++;
        }
        if (found.size() < 2) {
            return List.of();
        }
        return found;
    }

    /** Le mot de la position se compare-t-il au mot visé ? */
    private static boolean matchesAt(CharSequence doc, int at,
            int needleStart, int needleLength) {
        for (int k = 1; k < needleLength; k++) {
            if (doc.charAt(at + k) != doc.charAt(needleStart + k)) {
                return false;
            }
        }
        return true;
    }

    /** Le caractère d'identifiant (lettre — Unicode compris —, chiffre, souligné, dollar). */
    private static boolean isWordChar(char sign) {
        return Character.isLetterOrDigit(sign) || sign == '_' || sign == '$';
    }
}
