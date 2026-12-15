package jo.pigma.editor.popups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import jo.pigma.editor.popups.SignatureLine.Metrics;
import jo.pigma.editor.popups.SignatureLine.Segment;

/**
 * LA LIGNE DE SIGNATURE FENÊTRÉE à l'éprouve : le nom et son
 * ouvrante TOUJOURS (le défaut du terrain : « pour Scaffold le
 * popup n'affichait que Scaffold(...… » — l'ajustement mangeait le
 * nom), la fenêtre autour de l'actif avec ses élisions de part et
 * d'autre, la place qui manque ferme la fenêtre d'abord puis
 * abrège les paramètres SEULS. La mesure y vit en règle simple : un
 * caractère = une unité.
 */
public class SignatureLineTest {

    /** La mesure d'un caractère par caractère. */
    private static final Metrics CHARS = text -> text.length();

    /** La ligne jointe du libellé. */
    private static String joined(List<Segment> segments) {
        StringBuilder text = new StringBuilder();
        for (Segment segment : segments) {
            text.append(segment.text());
        }
        return text.toString();
    }

    @Test
    public void leNomNEstJamaisOpen() {
        // LE SYMPTÔME : la signature réelle de Scaffold (dix
        // paramètres et plus, les lambdas compris) ne laissait voir
        // que « Scaffold(...… »
        String label = "Scaffold(modifier: Modifier = Modifier, "
                + "topBar: @Composable () -> Unit = {}, "
                + "bottomBar: @Composable () -> Unit = {}, "
                + "content: @Composable () -> Unit)";
        List<Segment> segments = SignatureLine.of(label, 0, CHARS, 40.0f);
        String line = joined(segments);
        assertTrue("la ligne commence par le nom : " + line,
                line.startsWith("Scaffold("));
        assertTrue("la ligne garde un bout du paramètre actif : " + line,
                line.contains("mod"));
        assertTrue("la ligne vit dans la place : " + line,
                line.length() <= 40);
    }

    @Test
    public void lActifEtSesVoisinsSeMontrent() {
        String label = "call(a1, b2, c3, d4, e5, f6, g7, h8)";
        List<Segment> segments = SignatureLine.of(label, 3, CHARS, 100.0f);
        String line = joined(segments);
        assertTrue(line.startsWith("call("));
        assertTrue("l'actif se montre : " + line, line.contains("d4"));
        assertTrue("ses voisins se montrent : " + line,
                line.contains("c3") && line.contains("e5"));
        assertTrue("l'élision vit de part et d'autre : " + line,
                line.startsWith("call(…, ") && line.contains(", …"));
    }

    @Test
    public void lActifSeulQuandLaPlaceManque() {
        // la fenêtre se FERME d'abord : l'actif seul, ses élisions,
        // le nom intact
        String label = "call(a1, b2, c3, d4, e5, f6, g7, h8)";
        List<Segment> segments = SignatureLine.of(label, 3, CHARS, 18.0f);
        String line = joined(segments);
        assertTrue(line.startsWith("call(…, "));
        assertTrue("l'actif vit : " + line, line.contains("d4"));
        assertTrue(line.endsWith(", …)"));
    }

    @Test
    public void lActifSElitQuandLaPlaceSerre() {
        // même l'actif abrégé garde le nom ENTIER
        String label = "Scaffold(veryLongParameterName: Int, "
                + "anotherLongParameterName: Int, "
                + "aThirdLongParameterName: Int, "
                + "aFourthLongParameterName: Int, "
                + "aFifthLongParameterName: Int, "
                + "aSixthLongParameterName: Int)";
        List<Segment> segments = SignatureLine.of(label, 0, CHARS, 26.0f);
        String line = joined(segments);
        assertTrue("le nom demeure ENTIER : " + line,
                line.startsWith("Scaffold("));
        assertTrue("l'actif s'abrège à l'élision : " + line,
                line.contains("\u2026"));
        assertTrue(line.length() <= 26);
    }

    @Test
    public void lAppelCourtSeMontreEntier() {
        String label = "foo(a: Int, b: Int)";
        List<Segment> segments = SignatureLine.of(label, 1, CHARS, 100.0f);
        assertEquals(label, joined(segments));
        // l'actif vit à l'accent
        boolean foundActive = false;
        for (Segment segment : segments) {
            foundActive |= segment.active();
        }
        assertTrue(foundActive);
    }

    @Test
    public void leLibelleSansParentheseSeMontre() {
        List<Segment> segments = SignatureLine.of("pas de parenthese",
                0, CHARS, 100.0f);
        assertEquals("pas de parenthese", joined(segments));
    }

    @Test
    public void leLambdaCompteCommeUnParametre() {
        // le lambda « content: @Composable () -> Unit » est UN
        // paramètre (les virgules imbriquées ne coupent pas)
        String label = "call(a: Int, content: @Composable () -> Unit)";
        List<Segment> segments = SignatureLine.of(label, 1, CHARS, 100.0f);
        assertEquals(label, joined(segments));
    }

    @Test
    public void lActifBordeAuxExtremes() {
        String label = "call(a1, b2, c3, d4, e5, f6, g7, h8)";
        // le DERNIER actif : l'élision vit avant lui, pas après
        List<Segment> segments = SignatureLine.of(label, 7, CHARS, 100.0f);
        String line = joined(segments);
        assertTrue(line.contains("h8"));
        assertTrue("pas d'élision de fin inutile : " + line,
                !line.endsWith(", …)"));
        // le PREMIER actif : l'élision vit après lui, pas avant
        List<Segment> first = SignatureLine.of(label, 0, CHARS, 100.0f);
        assertTrue(joined(first).startsWith("call(a1"));
    }

    // ------------------------------------------------------------------
    // les plages du serveur et les génériques.
    // ------------------------------------------------------------------

    @Test
    public void laVirguleDesGeneriquesNeCoupePas() {
        // le terrain de la référence : « onTextLayout: Function1<TextLayoutResult, Unit> »
        // — la virgule du GÉNÉRIQUE n'est pas un séparateur 
        String label = "Text(text: String, onTextLayout: Function1<TextLayoutResult, Unit>, style: TextStyle)";
        assertEquals(3, SignatureLine.parameterCount(label, null));
        List<Segment> segments = SignatureLine.of(label, 1, CHARS, 1000.0f);
        // l'actif est le paramètre ENTIÈR (générique compris) : la ligne
        // jointe redonne le libellé tel quel
        assertEquals(label, joined(segments));
        assertTrue("l'actif porte l'accent : " + segments,
                segments.stream().anyMatch(segment -> segment.active()
                        && segment.text().contains("Function1")));
    }

    @Test
    public void laFlecheNeFermePasUnGenerique() {
        // le type lambda `(Int) -> Unit` : le `>` de la FLÈCHE n'est pas
        // une fermeture de générique — la profondeur demeure droite
        String label = "call(transform: (Int) -> Unit, other: Map<A, B>)";
        assertEquals(2, SignatureLine.parameterCount(label, null));
    }

    @Test
    public void lesPlagesDuServeurPriment() {
        // les plages `[début, fin)` du protocole PRIMENT sur la découpe
        // locale — la fenêtre s'y lit, jamais la virgule des génériques
        String label = "Text(text: String, modifier: Modifier, onTextLayout: Function1<A, B>)";
        String[] params = {"text: String", "modifier: Modifier",
                "onTextLayout: Function1<A, B>"};
        int at = label.indexOf('(') + 1;
        int[][] ranges = new int[params.length][];
        for (int index = 0; index < params.length; index++) {
            int start = label.indexOf(params[index], at);
            ranges[index] = new int[] {start, start + params[index].length()};
            at = start + params[index].length();
        }
        assertEquals(3, SignatureLine.parameterCount(label, ranges));
        List<Segment> segments = SignatureLine.of(label, 2, ranges, CHARS, 1000.0f);
        assertEquals(label, joined(segments));
        assertTrue("l'actif est le TROISIÈME (les plages du serveur) : " + segments,
                segments.stream().anyMatch(segment -> segment.active()
                        && segment.text().startsWith("onTextLayout")));
    }

    @Test
    public void lesPlagesQuiDeriventRetombentSurLaDecoupe() {
        // des plages hors bornes ou désordonnées s'IGNORENT — la
        // découpe locale par virgules reprend (jamais un faux surlignage)
        String label = "call(a: Int, b: Int)";
        int[][] folles = {{15, 2}};
        assertEquals(2, SignatureLine.parameterCount(label, folles));
        List<Segment> segments = SignatureLine.of(label, 1, folles, CHARS, 100.0f);
        assertEquals(label, joined(segments));
    }
}
