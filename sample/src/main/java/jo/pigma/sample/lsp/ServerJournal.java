package jo.pigma.sample.lsp;

import java.util.ArrayList;
import java.util.List;

/**
 * LE JOURNAL DES SERVEURS (phase 3 de la refonte — le plan §4.3 :
 * « journal de trafic repliable ») : les lignes de vie des
 * serveurs de langage — les connexions, les déconnexions avec
 * leurs raisons, la sortie du serveur externe (les erreurs
 * lisibles). Il vit en mémoire, BORÉ aux dernières lignes (la
 * démonstration n'y archive rien), chaque écriture y est sûre
 * (les fils des serveurs y écrivent).
 */
public final class ServerJournal {

    /** Le plafond des lignes gardées (les dernières l'emportent). */
    private static final int KEEP = 200;

    private final List<String> lines = new ArrayList<>();

    /**
     * Une ligne s'y écrit (la dernière gagne, le plafond jette la
     * première).
     *
     * @param line la ligne, jamais null
     */
    public synchronized void add(String line) {
        lines.add(line);
        while (lines.size() > KEEP) {
            lines.remove(0);
        }
    }

    /**
     * Les lignes gardées (une copie — l'écran y lit sans fil).
     *
     * @return les lignes, jamais null
     */
    public synchronized List<String> snapshot() {
        return new ArrayList<>(lines);
    }
}
