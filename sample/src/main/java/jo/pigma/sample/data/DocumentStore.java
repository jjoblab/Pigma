package jo.pigma.sample.data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * LE DÉPÔT DES DOCUMENTS (phase 2 de la refonte — les fichiers
 * deviennent réels) : la lecture détecte l'ENCODAGE (la marque
 * d'ordre des UTF-8/UTF-16, UTF-8 sinon) et les FINS DE LIGNE
 * d'origine (le retour-chariot compte, le style dominant l'emporte) ;
 * l'écriture est ATOMIQUE (un fichier temporaire puis le renommage
 * — jamais un document à moitié écrit) et REFUSE d'écraser un
 * fichier qui a changé sur le disque depuis sa lecture (la garde
 * de date de modification — [ConflictException]).
 *
 * <p>L'éditeur vit en fins de ligne {@code \n} : la lecture y
 * ramène le texte, l'écriture ré-applique le style d'origine. Un
 * fichier aux fins mixtes repart du style dominant — la détection
 * le dit au premier appel.</p>
 */
public final class DocumentStore {

    /** Le plafond d'un fichier éditable (chantier 160) : au-delà, la
     * lecture se REFUSE honnêtement (IOException lisible) au lieu
     * de monter un texte géant dans la mémoire de l'atelier — un
     * mobile n'y édite pas, il y ANR. La référence s'y refuse aussi
     * (la démo sora ouvre son gros échantillon par pages dédiées). */
    public static final long MAX_EDITABLE_BYTES = 2L * 1024 * 1024;

    /** La fenêtre du reniflement binaire (chantier 160) : un octet
     * NUL dans l'en-tête dit le binaire — le mojibake n'entre
     * JAMAIS dans l'éditeur. */
    private static final int BINARY_SNIFF_BYTES = 8192;

    /**
     * Le document lu : le texte (fins {@code \n}), l'encodage
     * détecté, la marque d'ordre, la fin de ligne d'origine, la
     * date de modification du disque (la garde d'écriture la
     * redemande).
     */
    public record Loaded(String text, String encoding, boolean bom,
            String lineEnding, long modifiedAt) {
    }

    /**
     * LE DISCOURS ENTRE DEUX ÉCRITURES : le fichier a changé sur le
     * disque depuis sa lecture (un autre outil y a écrit) —
     * l'écrasement se refuse, l'hôte décide (recharger, garder,
     * comparer).
     */
    public static final class ConflictException extends IOException {
        public ConflictException(File file) {
            super("le fichier a changé sur le disque depuis sa lecture : "
                    + file);
        }
    }

    private DocumentStore() {
    }

    /**
     * LA LECTURE : les octets se décodent selon leur marque d'ordre
     * (UTF-8, UTF-16LE, UTF-16BE — sans marque, UTF-8), les fins de
     * ligne se détectent (le style dominant), le texte revient en
     * {@code \n}.
     *
     * @param file le fichier à lire, jamais null
     * @return le document lu, jamais null
     * @throws IOException le fichier ne se lit pas
     */
    public static Loaded read(File file) throws IOException {
        // LA FRONTIÈRE (chantier 160, le terrain du jour trois : «
        // l'ouverture d'un type de fichier non supporté crashe ») :
        // le GROS se refuse AVANT l'octet lu (file.length est à prix
        // nul — jamais le readAllBytes de l'OOM), le BINAIRE se
        // refuse au reniflement (un NUL dans l'en-tête dit le
        // .png/.jar/.so — le mojibake n'entre pas). La lecture
        // honnête lève un message lisible, l'hôte le SERT au toast.
        if (file.length() > MAX_EDITABLE_BYTES) {
            throw new IOException("fichier trop volumineux pour l'éditeur : "
                    + file.length() / (1024 * 1024) + " Mo (le plafond : "
                    + MAX_EDITABLE_BYTES / (1024 * 1024)
                    + " Mo) — pas de lecture");
        }
        byte[] raw = Files.readAllBytes(file.toPath());
        String encoding = "UTF-8";
        boolean bom = false;
        int from = 0;
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0xEF
                && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF) {
            bom = true;
            from = 3;
        } else if (raw.length >= 2 && (raw[0] & 0xFF) == 0xFF
                && (raw[1] & 0xFF) == 0xFE) {
            encoding = "UTF-16LE";
            bom = true;
            from = 2;
        } else if (raw.length >= 2 && (raw[0] & 0xFF) == 0xFE
                && (raw[1] & 0xFF) == 0xFF) {
            encoding = "UTF-16BE";
            bom = true;
            from = 2;
        }
        // LE RENIFLEMENT DU BINAIRE — APRÈS la marque d'ordre (un
        // UTF-16 porte des octets nuls LÉGITIMES, il ne se refuse
        // jamais) : un NUL dans l'en-tête d'un octet-par-caractère
        // dit le .png/.jar/.so — le mojibake n'entre pas dans
        // l'atelier, la lecture lève un message lisible.
        if ("UTF-8".equals(encoding)) {
            for (int at = from; at < Math.min(raw.length,
                    from + BINARY_SNIFF_BYTES); at++) {
                if (raw[at] == 0) {
                    throw new IOException("fichier binaire — pas éditable "
                            + "en texte (" + file.getName() + ")");
                }
            }
        }
        String text = new String(raw, from, raw.length - from, encoding);
        // LES FINS DE LIGNE d'origine : le style dominant l'emporte
        // (un fichier à deux styles repart du dominant — la lecture
        // à chaud le dit)
        int withReturn = 0;
        int alone = 0;
        for (int at = 0; at < text.length(); at++) {
            if (text.charAt(at) == '\n') {
                if (at > 0 && text.charAt(at - 1) == '\r') {
                    withReturn++;
                } else {
                    alone++;
                }
            }
        }
        String lineEnding = withReturn > 0 && alone == 0 ? "\r\n" : "\n";
        if (text.indexOf('\r') >= 0) {
            text = text.replace("\r\n", "\n");
        }
        return new Loaded(text, encoding, bom, lineEnding,
                file.lastModified());
    }

    /**
     * L'ÉCRITURE ATOMIQUE : le texte part dans un fichier
     * temporaire du même répertoire, le renommage remplace le
     * fichier d'un bloc (jamais un document à moitié écrit). La
     * fin de ligne d'origine se ré-applique, l'encodage et sa
     * marque d'ordre aussi.
     *
     * @param file      le fichier à écrire, jamais null
     * @param text      le texte (fins {@code \n}), jamais null
     * @param from      la lecture d'origine (l'encodage, la fin de
     *                  ligne, la marque, la garde de date — null :
     *                  UTF-8, {@code \n}, sans marque, sans garde)
     * @throws IOException            l'écriture échoue
     * @throws ConflictException      le disque a changé depuis la
     *                                lecture
     */
    public static void write(File file, String text, Loaded from)
            throws IOException {
        String encoding = from == null ? "UTF-8" : from.encoding();
        boolean bom = from != null && from.bom();
        String lineEnding = from == null || from.lineEnding() == null
                ? "\n" : from.lineEnding();
        long known = from == null ? -1 : from.modifiedAt();
        if (known >= 0 && file.exists()
                && file.lastModified() != known) {
            throw new ConflictException(file);
        }
        String out = "\r\n".equals(lineEnding)
                ? text.replace("\n", "\r\n") : text;
        Path target = file.toPath();
        Path temporary = target.resolveSibling(
                file.getName() + ".tmp");
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(temporary, encode(out, encoding, bom));
        try {
            Files.move(temporary, target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (UnsupportedOperationException plain) {
            // le système de fichiers ne connaît pas le renommage
            // atomique (certaines cartes SD) : le renommage simple
            // demeure — le temporaire d'abord l'a déjà protégé
            Files.move(temporary, target,
                    StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * L'encodage du texte : la marque d'ordre s'écrit la première
     * (celle de la lecture d'origine), UTF-8 sinon.
     */
    private static byte[] encode(String text, String encoding, boolean bom) {
        byte[] body = text.getBytes(
                "UTF-16LE".equals(encoding) ? StandardCharsets.UTF_16LE
                : "UTF-16BE".equals(encoding) ? StandardCharsets.UTF_16BE
                        : StandardCharsets.UTF_8);
        if (!bom) {
            return body;
        }
        byte[] withBom = new byte[body.length
                + ("UTF-8".equals(encoding) ? 3 : 2)];
        if ("UTF-8".equals(encoding)) {
            withBom[0] = (byte) 0xEF;
            withBom[1] = (byte) 0xBB;
            withBom[2] = (byte) 0xBF;
        } else if ("UTF-16LE".equals(encoding)) {
            withBom[0] = (byte) 0xFF;
            withBom[1] = (byte) 0xFE;
        } else {
            withBom[0] = (byte) 0xFE;
            withBom[1] = (byte) 0xFF;
        }
        System.arraycopy(body, 0, withBom,
                withBom.length - body.length, body.length);
        return withBom;
    }
}
