package jo.pigma.editor.internal.doc;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import jo.pigma.core.TextBuffer;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Le changement de document : la frontière de langue (null sert la
 * famille neutre, jamais la NPE), le même-document court-circuite
 * (la réouverture ne porte que l'état de la vue), et l'ordre des
 * gestes est le contrat du démontage-pose (l'analyse se suspend
 * AVANT le remplacement du texte, reprend APRÈS l'ouverture des
 * documents neufs — démarrer une passe dans la fenêtre lexe les
 * anciens jetons dans le texte neuf).
 */
public class DocumentSwitcherTest {

    /** Le journal des gestes que le changeur ordonne à la vue. */
    private final List<String> gestures = new ArrayList<>();

    /** Le tampon réel (le changeur y ouvre les documents). */
    private final TextBuffer buffer = TextBuffer.create("class A {}");

    /** L'hôte enregistreur : chaque geste laisse son nom au journal. */
    private final DocumentSwitcher.Host host =
            new DocumentSwitcher.Host() {
                @Override
                public TextBuffer buffer() {
                    return buffer;
                }

                @Override
                public void reopenSameDocument() {
                    gestures.add("reopen");
                }

                @Override
                public void clearChangeBars() {
                    gestures.add("clearChangeBars");
                }

                @Override
                public void suspendAnalysis() {
                    gestures.add("suspend");
                }

                @Override
                public void analysisLost() {
                    gestures.add("analysisLost");
                }

                @Override
                public void resetTransientUi() {
                    gestures.add("resetTransientUi");
                }

                @Override
                public void popupsContextLost() {
                    gestures.add("popupsLost");
                }

                @Override
                public void tellDocumentChanged() {
                    gestures.add("tellChanged");
                }

                @Override
                public void clearServerViews() {
                    gestures.add("clearServerViews");
                }

                @Override
                public void clearLocalHistory() {
                    gestures.add("clearHistory");
                }

                @Override
                public void forgetSelectionAndSearch() {
                    gestures.add("forgetSelection");
                }

                @Override
                public void replaceWholeText(String text) {
                    gestures.add("replace:" + text);
                }

                @Override
                public void resumeAnalysis() {
                    gestures.add("resume");
                }

                @Override
                public void clearFolds() {
                    gestures.add("clearFolds");
                }

                @Override
                public void resetFrameStats() {
                    gestures.add("resetOdometer");
                }

                @Override
                public void invalidatePlans() {
                    gestures.add("invalidatePlans");
                }

                @Override
                public void resetScroll() {
                    gestures.add("resetScroll");
                }

                @Override
                public void moveCaretToStart() {
                    gestures.add("caretToStart");
                }

                @Override
                public void restartInput() {
                    gestures.add("restartInput");
                }

                @Override
                public void invalidate() {
                    gestures.add("invalidate");
                }
            };

    /** Le changeur câblé à l'hôte enregistreur. */
    private final DocumentSwitcher documents = new DocumentSwitcher(host);

    /** Le fil de fond ne survit pas à l'épreuve. */
    @After
    public void stopFill() {
        documents.stopFill();
    }

    /**
     * La frontière de langue : null sert la famille neutre — la langue
     * rendue est celle qui a servi, jamais null, jamais la NPE.
     */
    @Test
    public void nullLanguageServesTheNeutralFamily() {
        documents.open(Languages.JAVA);
        LanguageSyntax served = documents.switchTo(null, "texte neuf");
        assertSame(Languages.PLAIN, served);
        assertSame(Languages.PLAIN, documents.language());
        // la pose a eu lieu : les documents neufs vivent
        assertTrue(gestures.contains("suspend"));
        assertTrue(gestures.contains("replace:texte neuf"));
    }

    /**
     * Le même document court-circuite : la réouverture ne démonte
     * rien (aucune suspension, aucun remplacement) — elle ne porte
     * que l'état de la vue.
     */
    @Test
    public void theSameDocumentShortCircuits() {
        documents.open(Languages.JAVA);
        gestures.clear();
        LanguageSyntax served =
                documents.switchTo(Languages.JAVA, "class A {}");
        assertSame(Languages.JAVA, served);
        assertEquals(List.of("reopen"), gestures);
    }

    /**
     * L'ordre des gestes est le contrat : la suspension AVANT le
     * remplacement, la reprise APRÈS la pose des documents neufs (la
     * fenêtre ne lexe plus les anciens jetons dans le texte neuf).
     */
    @Test
    public void theGestureOrderIsTheContract() {
        documents.open(Languages.JAVA);
        gestures.clear();
        documents.switchTo(Languages.XML, "<a/>");
        int suspend = gestures.indexOf("suspend");
        int replace = gestures.indexOf("replace:<a/>");
        int resume = gestures.indexOf("resume");
        int invalidate = gestures.indexOf("invalidate");
        assertTrue(suspend >= 0 && replace >= 0 && resume >= 0
                && invalidate >= 0);
        assertTrue("la suspension précède le remplacement",
                suspend < replace);
        assertTrue("la reprise suit le remplacement", replace < resume);
        assertTrue("la reprise précède la peinture", resume < invalidate);
        // le démontage commence aux barres, la pose finit à la peinture
        assertEquals("clearChangeBars", gestures.get(0));
        assertEquals("invalidate", gestures.get(gestures.size() - 1));
    }

    /**
     * Le texte null devient vide : la pose remplace par le texte vide,
     * la frontière tient au trait d'entrée.
     */
    @Test
    public void nullTextBecomesEmpty() {
        documents.open(Languages.JAVA);
        gestures.clear();
        documents.switchTo(Languages.XML, null);
        assertTrue(gestures.contains("replace:"));
    }
}
