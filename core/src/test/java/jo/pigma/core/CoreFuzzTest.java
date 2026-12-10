package jo.pigma.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * LE BANC DU NOYAU : des éditions aléatoires aux frontières des
 * paires « \r\n » (graines fixes, reproductibles) — le texte, la
 * table des débuts de ligne, l'annulation et le rétablissement se
 * comparent à un modèle de référence À CHAQUE FRAPPE. Le noyau y est
 * sain (les 4000 graines du balayage initial) ; le banc permanent veille
 * sur la régression des frontières CRLF.
 */
public class CoreFuzzTest {

    /** L'alphabet du corpus (frontières de paires incluses). */
    private static final String ALPHABET = "ab\r\n\r\n \t";

    /** Le corpus aléatoire d'une graine. */
    private static String random(Random r, int max) {
        int n = r.nextInt(max + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(ALPHABET.charAt(r.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Le modèle de référence : les débuts de ligne d'un texte. */
    private static List<Integer> referenceStarts(String text) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                starts.add(i + 1);
            } else if (c == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    starts.add(i + 2);
                    i++;
                } else {
                    starts.add(i + 1);
                }
            }
        }
        return starts;
    }

    /** Les débuts de ligne que le tampon annonce. */
    private static List<Integer> bufferStarts(TextBuffer buffer) {
        List<Integer> got = new ArrayList<>();
        for (int l = 0; l < buffer.getLineCount(); l++) {
            got.add(buffer.getLineStart(l));
        }
        return got;
    }

    /**
     * Le modèle d'une graine : quarante éditions aléatoires (le texte,
     * les débuts de ligne à chaque pas), puis l'annulation complète et
     * le rétablissement — chaque état intermédiaire se re-vérifie.
     */
    @Test
    public void editionsUndoRedoMatchTheModel() {
        int failures = 0;
        StringBuilder report = new StringBuilder();
        for (int seed = 0; seed < 2000; seed++) {
            Random r = new Random(seed);
            String model = random(r, 12);
            TextBuffer buffer = TextBuffer.create(model);
            UndoStack undo = new UndoStack(buffer);
            List<String> states = new ArrayList<>();
            states.add(model);
            boolean bad = false;
            for (int step = 0; step < 40 && !bad; step++) {
                int length = model.length();
                int start = r.nextInt(length + 1);
                int end = start + r.nextInt(Math.min(4, length - start) + 1);
                String inserted = random(r, 3);
                if (start == end && inserted.isEmpty()) {
                    continue;
                }
                try (TextTransaction tx = undo.newTransaction()) {
                    tx.replace(start, end, inserted);
                    tx.commit();
                }
                model = model.substring(0, start) + inserted
                        + model.substring(end);
                states.add(model);
                if (!buffer.toString().equals(model)) {
                    report.append("TEXTE seed=").append(seed)
                            .append(" étape=").append(step).append(' ');
                    failures++;
                    bad = true;
                    continue;
                }
                if (!bufferStarts(buffer).equals(referenceStarts(model))) {
                    report.append("LIGNES seed=").append(seed)
                            .append(" étape=").append(step).append(' ');
                    failures++;
                    bad = true;
                }
            }
            if (bad) {
                continue;
            }
            int steps = states.size() - 1;
            for (int i = steps; i > 0 && !bad; i--) {
                undo.undo();
                String expected = states.get(i - 1);
                if (!buffer.toString().equals(expected)) {
                    report.append("ANNULATION seed=").append(seed)
                            .append(" à ").append(i).append(' ');
                    failures++;
                    bad = true;
                    continue;
                }
                if (!bufferStarts(buffer).equals(referenceStarts(expected))) {
                    report.append("ANNULATION-LIGNES seed=").append(seed)
                            .append(" à ").append(i).append(' ');
                    failures++;
                    bad = true;
                }
            }
            if (bad) {
                continue;
            }
            for (int i = 1; i <= steps && !bad; i++) {
                undo.redo();
                if (!buffer.toString().equals(states.get(i))) {
                    report.append("RÉTABLISSEMENT seed=").append(seed)
                            .append(" à ").append(i).append(' ');
                    failures++;
                    bad = true;
                }
            }
        }
        assertEquals("le noyau suit le modèle (" + report + ")", 0, failures);
        assertTrue("deux mille graines sont passées", failures == 0);
    }

    /**
     * LA RÉVISION DE SON ÉDITION : le tampon lit sa révision HORS du
     * verrou pour notifier — un autre fil qui édite entre-temps y
     * porterait une valeur plus récente ; l'écouteur reçoit CELLE de
     * l'édition qui le notifie (la valeur capturée sous le verrou).
     */
    @Test
    public void theListenerReceivesItsOwnRevision() {
        TextBuffer buffer = TextBuffer.create("abc");
        final int[] received = {-1};
        final int[] latest = {0};
        buffer.addListener(new TextListener() {
            @Override
            public void textChanged(TextBuffer changed, int start,
                    int removedLength, int insertedLength, int revision) {
                received[0] = revision;
                latest[0] = changed.getRevision();
            }
        });
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.insert(0, "X");
            tx.commit();
        }
        assertEquals("l'écouteur reçoit la révision de SON édition",
                received[0], latest[0]);
        assertEquals("la révision suivit l'édition (1)", 1, received[0]);
    }

    /**
     * L'ÉCOUTEUR FAUTIF N'ARRÊTE PAS LA CHAÎNE : une exception dans
     * un écouteur se consigne, les SUIVANTS restent notifiés et le
     * tampon finit son édition intact (le relevé du plantage CRLF :
     * l'exception remontait à l'appelant, le moteur de coloration
     * jamais notifié, les structures se désynchronisaient).
     */
    @Test
    public void aFaultyListenerDoesNotStopTheChain() {
        TextBuffer buffer = TextBuffer.create("abc");
        final boolean[] second = {false};
        buffer.addListenerFront(new TextListener() {
            @Override
            public void textChanged(TextBuffer changed, int start,
                    int removedLength, int insertedLength, int revision) {
                throw new IllegalStateException("je suis cassé");
            }
        });
        buffer.addListener(new TextListener() {
            @Override
            public void textChanged(TextBuffer changed, int start,
                    int removedLength, int insertedLength, int revision) {
                second[0] = true;
            }
        });
        try (TextTransaction tx = new UndoStack(buffer).newTransaction()) {
            tx.insert(0, "X");
            tx.commit();
        }
        assertTrue("l'écouteur suivant reste notifié", second[0]);
        assertEquals("le tampon finit son édition intact", "Xabc",
                buffer.toString());
    }
}
