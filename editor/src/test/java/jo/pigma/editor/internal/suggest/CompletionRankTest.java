package jo.pigma.editor.internal.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/**
 * LE RANG DES CANDIDATS — la table du plan de complétion : les paliers
 * de la référence (exact, préfixe casse, préfixe plié, bosselles,
 * sous-séquence), la faute bornée en DERNIER RECOURS, les bosselles
 * (« CS » y attrape « ColumnScope »), la sous-séquence dans l'ordre.
 */
public class CompletionRankTest {

    @Test
    public void exact() {
        assertEquals(CompletionRank.TIER_EXACT,
                CompletionRank.tier("Column", "Column"));
        assertEquals(CompletionRank.TIER_EXACT,
                CompletionRank.tier("coLumn", "coLumn"));
    }

    @Test
    public void prefixCassePuisPlie() {
        assertEquals(CompletionRank.TIER_PREFIX_CASE,
                CompletionRank.tier("Col", "Column"));
        // la casse pliée vit SOUS la casse stricte
        assertEquals(CompletionRank.TIER_PREFIX_FOLDED,
                CompletionRank.tier("col", "Column"));
        assertEquals(CompletionRank.TIER_PREFIX_FOLDED,
                CompletionRank.tier("COL", "Column"));
    }

    @Test
    public void prefixVideToutVit() {
        assertEquals(CompletionRank.TIER_PREFIX_FOLDED,
                CompletionRank.tier("", "nimporte"));
        assertEquals(CompletionRank.TIER_PREFIX_FOLDED,
                CompletionRank.tier(null, "nimporte"));
    }

    @Test
    public void bossellesDuChameau() {
        // « CS » y attrape « ColumnScope » (le plan de complétion)
        assertEquals(CompletionRank.TIER_HUMPS,
                CompletionRank.tier("CS", "ColumnScope"));
        // les lettres qui suivent un bossse y vivent en continuation
        assertTrue(CompletionRank.humpsMatch("CoSc", "ColumnScope"));
        assertTrue(CompletionRank.humpsMatch("csc", "ColumnScope"));
        // le trait de soulignement naît un bossse
        assertTrue(CompletionRank.humpsMatch("ID", "layout_id"));
        // l'ordre y est tenu : les lettres éparces sans bossse ne passent pas
        assertFalse(CompletionRank.humpsMatch("CSz", "ColumnScope"));
        // une lettre qui suit un bossse y vit en continuation (« SC »
        // y attrape le S du bossse puis le c qui le suit)
        assertTrue(CompletionRank.humpsMatch("SC", "ColumnScope"));
        // un mot plus long que le nom ne vit jamais
        assertFalse(CompletionRank.humpsMatch("ColumnScopeExtra", "ColumnScope"));
    }

    @Test
    public void sousSequenceDansLOrdre() {
        assertEquals(CompletionRank.TIER_SUBSEQUENCE,
                CompletionRank.tier("Cln", "Column"));
        assertTrue(CompletionRank.subsequence("CS", "ColumnScope"));
        // l'ordre y est tenu
        assertFalse(CompletionRank.subsequence("lC", "Column"));
        assertFalse(CompletionRank.subsequence("Clnz", "Column"));
    }

    @Test
    public void rienNeRepond() {
        assertEquals(CompletionRank.TIER_NONE,
                CompletionRank.tier("zzz", "Column"));
        assertEquals(CompletionRank.TIER_NONE, CompletionRank.tier("Col", ""));
    }

    @Test
    public void fauteBornee() {
        // « Colunm » y attrape « Column » (la table du plan)
        assertTrue(CompletionRank.typoNear("Colunm", "Column"));
        assertTrue(CompletionRank.typoNear("Columm", "Column"));
        assertTrue(CompletionRank.typoNear("Columnn", "Column"));
        // le préfixe honnête ne passe pas par la faute
        assertFalse(CompletionRank.typoNear("Col", "Column"));
        // deux fautes ne passent pas
        assertFalse(CompletionRank.typoNear("Cilunm", "Column"));
        // un mot trop court ne devine jamais
        assertFalse(CompletionRank.typoNear("C", "Column"));
    }

    @Test
    public void laFauteEnDernierRecoursSeulement() {
        // une liste où un candidat répond au palier d'avant (la
        // sous-séquence de « Colunm » dans « Columnmaster ») : la
        // faute meurt
        assertEquals(CompletionRank.TIER_NONE,
                CompletionRank.typoTier("Colunm",
                        List.of("Columnmaster", "Color")));
        // une liste muette : la faute seule s'ouvre
        assertEquals(CompletionRank.TIER_TYPO,
                CompletionRank.typoTier("Colunm",
                        List.of("Button", "Text")));
        // le mot trop court ne devine jamais
        assertEquals(CompletionRank.TIER_NONE,
                CompletionRank.typoTier("C", List.of("Button")));
        assertEquals(CompletionRank.TIER_NONE,
                CompletionRank.typoTier(null, List.of("Button")));
    }
}
