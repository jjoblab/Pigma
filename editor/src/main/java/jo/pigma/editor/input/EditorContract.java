package jo.pigma.editor.input;

/**
 * Le contrat interne du paquet input (l'arborescence du prompt, §3) :
 * ce dont la connexion IME a besoin de la vue. HORS API publique —
 * l'hôte ne le voit jamais, il ne se documente pas, il peut changer.
 *
 * <p>L'implémentation vit dans la vue (une classe anonyme y accède à
 * ses membres privés) : les douze membres internes ne se publient
 * pas, l'API publique reste petite.</p>
 */
public interface EditorContract {

    /** La position du curseur (décalage UTF-16). */
    int caret();

    /** La révision du tampon (elle bouge à CHAQUE édition réelle du document). */
    int documentRevision();

    /** Le début de la zone de composition (-1 : pas de composition). */
    int composingStart();

    /** La fin de la zone de composition (-1 : pas de composition). */
    int composingEnd();

    /**
     * La zone de composition se pose (chaque mise à jour de l'IME la
     * remplace).
     *
     * @param start le début posé
     * @param end   la fin posée
     */
    void setComposing(int start, int end);

    /** Une sélection tient-elle (l'ancre et le curseur diffèrent) ? */
    boolean hasSelection();

    /** Le bord gauche de la sélection. */
    int selectionStart();

    /** Le bord droit de la sélection. */
    int selectionEnd();

    /** Le texte sélectionné (null : rien). */
    CharSequence selectedText();

    /** La longueur du document (les bornes s'y amarrent). */
    int length();

    /**
     * LE TAMPON ENTIER (le {@link CharSequence} du tampon — l'édition
     * intelligente y lit ses signes SANS copie : le tampon de l'éditeur
     * l'implémente déjà).
     *
     * @return le document lisible, jamais null
     */
    CharSequence document();

    /**
     * Le texte du document entre deux bornes (la lecture
     * contextuelle du clavier — ses prédictions et sa capitalisation
     * s'y calculent).
     *
     * @param start le début (inclus)
     * @param end   la fin (exclue)
     * @return le texte demandé
     */
    CharSequence textBetween(int start, int end);

    /**
     * Applique une édition atomique (une unité d'annulation).
     *
     * @param start le début remplacé
     * @param end   la fin remplacée
     * @param text  le texte posé
     */
    void applyEdit(int start, int end, CharSequence text);

    /**
     * OUVRE le batch d'annulation (la facture IME de
     * la référence) : les éditions qui vivent jusqu'au end s'y
     * groupent — la composition entière d'un clavier vaut UNE unité
     * d'annulation (le terrain : l'annulation y défaisait la lettre
     * une à une).
     */
    void beginBatch();

    /**
     * FERME le batch d'annulation : l'unité groupée s'y engage (les
     * niveaux s'y décomptent — la sortie du dernier seul engage).
     */
    void endBatch();

    /** Range la zone de composition. */
    void clearComposing();

    /**
     * Supprime autour du curseur.
     *
     * @param left  les caractères avant
     * @param right les caractères après
     */
    void deleteAround(int left, int right);

    /**
     * LA CARTE OUVERTE PREND-ELLE L'ENTRÉE ? (la validation d'un
     * champ — l'aller-à se valide, le saut de ligne ne se pose
     * JAMAIS dans le tampon derrière une carte vivante). La touche
     * d'action du clavier et la frappe « \n » y passent AVANT
     * l'indentation intelligente — son verdict posait le curseur
     * APRÈS le saut qu'il croyait avoir écrit : la carte avait pris
     * l'édition, le verdict le savait pas.
     *
     * @return vrai quand la carte a pris la validation (la touche est servie)
     */
    boolean enterTaken();

    /**
     * LA CARTE DE COMPLÉTION PREND-ELLE L'ENTRÉE ? (le candidat
     * choisi se pose — la validation lui revient AVANT le tampon,
     * la sélection vivante aussi : la même facture que la frappe
     * du clavier).
     *
     * @return vrai quand la carte a pris la validation
     */
    boolean completionEnterTaken();

    /**
     * LA CARTE DE COMPLÉTION PREND-ELLE LE CARACTÈRE ? (les
     * commitCharacters du protocole : la frappe d'un caractère de
     * validation POSE le candidat retenu — le caractère se tapera
     * APRÈS lui, par sa voie ordinaire).
     *
     * @param ch le caractère tapé
     * @return vrai quand le candidat retenu s'est posé
     */
    boolean completionCommitTaken(char ch);

    /**
     * LA CARTE OUVERTE PREND-ELLE LE RETOUR ARRIÈRE ? (le champ
     * s'y efface — les chiffres de l'aller-à, la requête de la
     * recherche ; le tampon n'y perd rien tant que la carte vit).
     * La touche y passe AVANT la paire intelligente — son verdict
     * déplacait le curseur derrière une édition que la carte avait
     * déjà servie.
     *
     * @return vrai quand la carte a pris l'effacement (la touche est servie)
     */
    boolean backspaceTaken();

    /**
     * TOUT le TEXTE FANTÔME se pose (la touche TAB — la proposition
     * vivante au caret, une unité d'annulation ; faux : rien ne
     * vivait, la touche reprend sa vie).
     *
     * @return vrai quand une proposition se posa
     */
    boolean acceptGhostText();

    /** Déplace le curseur (delta en caractères). */
    void moveCaret(int delta);

    /** Déplace le curseur verticalement (delta en lignes). */
    void moveCaretVertically(int delta);

    /**
     * Pose la sélection (le clavier la déplace : le champ de
     * recherche du clavier, la poignée du texte).
     *
     * @param start le bord gauche
     * @param end   le bord droit
     */
    void setSelection(int start, int end);

    /**
     * UNE VRAIE Saisie vient d'arriver (la complétion et la signature
     * ne naissent QUE d'elle — le défaut T1 du rapport : la carte
     * renaissait à la trame suivante du seul fait que le curseur
     * revenait au bout d'un mot, sans qu'on ait tapé : un changement
     * d'onglet au curseur restauré rouvrait la carte et interrogeait
     * le serveur).
     */
    void armTyping();

    /**
     * LE CLAVIER FLOTTANT SITUE LE CURSEUR (la facture
     * IME de la référence) : la demande {@code requestCursorUpdates}
     * du protocole y arrive — le mode dit si le clavier veut l'ancre
     * UNE fois (l'immédiat) ou à CHAQUE mouvement (le monitor). La
     * vue y bâtit sa {@link android.view.inputmethod.CursorAnchorInfo}
     * (la matrice écran, la plage de sélection, le texte en
     * composition, le repère d'insertion) et la rend au cadre — le
     * clavier flottant y accroche son panneau de candidats, le zoom
     * du curseur s'y guide.
     *
     * @param mode le mode demandé (les drapeaux de InputConnection :
     *             monitor, immédiat)
     * @return vrai (la demande se sert)
     */
    boolean reportCursorAnchor(int mode);
}
