package jo.pigma.sample.domain;

import android.net.Uri;

import java.util.HashMap;
import java.util.Map;

/**
 * LES DOCUMENTS OUVERTS (phase 2 de la refonte) : le modèle
 * fichier-côté de chaque document ouvert — le texte CHARGÉ (la
 * référence du « modifié » : le tampon s'y compare), l'encodage,
 * les fins de ligne, la sale-té, l'uri SAF le cas échéant. Le
 * passage d'onglet (l'état de la vue) demeure au
 * [MainViewModel] ; le point du « modifié » sur l'onglet, la
 * garde d'écriture et l'enregistrement se lisent ici.
 */
public final class OpenDocuments {

    /**
     * Un document ouvert : le texte chargé (référence du
     * « modifié »), l'encodage et ses fins de ligne (l'écriture les
     * ré-applique), la sale-té, l'uri SAF (null : le fichier du
     * projet).
     */
    public static final class Doc {
        /** Le nom lisible du document (Java, XML…). */
        public final String name;
        /** Le texte chargé depuis le disque (fins {@code \n}). */
        public final String loadedText;
        /** L'encodage détecté à la lecture. */
        public final String encoding;
        /** La marque d'ordre de l'encodage d'origine. */
        public final boolean bom;
        /** Les fins de ligne d'origine ({@code \n} ou {@code \r\n}). */
        public final String lineEnding;
        /** L'uri SAF du document (null : le fichier du projet). */
        public final Uri safUri;
        /** Le document porte un changement non enregistré. */
        public boolean dirty;

        Doc(String name, String loadedText, String encoding, boolean bom,
                String lineEnding, Uri safUri, boolean dirty) {
            this.name = name;
            this.loadedText = loadedText;
            this.encoding = encoding;
            this.bom = bom;
            this.lineEnding = lineEnding;
            this.safUri = safUri;
            this.dirty = dirty;
        }
    }

    private final Map<String, Doc> docs = new HashMap<>();

    /**
     * Un document s'ouvre (la PREMIÈRE fois du processus seulement :
     * le modèle de l'écran garde l'état de la vue, ici se garde le
     * côté fichier). Le brouillon d'un processus tué l'emporte sur
     * le fichier (la sale-té suit).
     *
     * @param name        le nom lisible du document
     * @param loadedText  le texte chargé (fichier ou brouillon)
     * @param encoding    l'encodage détecté
     * @param bom         la marque d'ordre
     * @param lineEnding  les fins de ligne d'origine
     * @param safUri      l'uri SAF (null : le fichier du projet)
     * @param fromDraft   le texte vient d'un brouillon (non
     *                    enregistré — le point s'affiche)
     * @return le document ouvert, jamais null
     */
    public Doc open(String name, String loadedText, String encoding,
            boolean bom, String lineEnding, Uri safUri, boolean fromDraft) {
        Doc doc = new Doc(name, loadedText, encoding, bom, lineEnding,
                safUri, fromDraft);
        docs.put(name, doc);
        return doc;
    }

    /**
     * Le document ouvert s'y lit (null : pas encore ouvert ce
     * processus — le premier passage consulte le brouillon).
     *
     * @param name le nom du document
     * @return le document, null s'il ne s'est jamais ouvert
     */
    public Doc opened(String name) {
        return docs.get(name);
    }

    /**
     * La sale-té se MARQUE : le texte courant du document se
     * compare au texte chargé (le point de l'onglet s'affiche ou
     * s'efface).
     *
     * @param name        le nom du document
     * @param currentText le texte courant de l'éditeur
     */
    public void markDirty(String name, String currentText) {
        Doc doc = docs.get(name);
        if (doc == null) {
            return;
        }
        doc.dirty = !doc.loadedText.equals(currentText);
    }

    /**
     * L'enregistrement se POSE : le texte enregistré devient la
     * référence (le point s'efface), l'encodage et les fins de
     * ligne suivent la réécriture.
     *
     * @param name       le nom du document
     * @param savedText  le texte enregistré (fins {@code \n})
     * @param encoding   l'encodage écrit
     * @param bom        la marque d'ordre écrite
     * @param lineEnding les fins de ligne écrites
     */
    public void saved(String name, String savedText, String encoding,
            boolean bom, String lineEnding) {
        Doc doc = docs.get(name);
        if (doc == null) {
            return;
        }
        docs.put(name, new Doc(name, savedText, encoding, bom, lineEnding,
                doc.safUri, false));
    }
}
