package jo.pigma.editor.internal.doc;

import java.util.concurrent.atomic.AtomicBoolean;

import jo.pigma.analysis.JavaDeclarations;
import jo.pigma.analysis.SemanticDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.syntax.BackgroundFill;
import jo.pigma.syntax.LanguageSyntax;
import jo.pigma.syntax.Languages;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;

/**
 * LE CHANGEMENT DE DOCUMENT : la vue des documents (la langue, la
 * coloration syntaxique, la structure, la sémantique) et le fil de
 * fond qui la remplit vivent ici. Le changement se joue en deux
 * actes verrouillés : le démontage de l'ancien document (le fil de
 * fond s'arrête, l'analyse se suspend, les documents se détachent)
 * puis la pose du neuf (les documents s'ouvrent sur le tampon, le
 * fil repart) — la chirurgie d'état de la vue s'y exécute par le
 * hôte, dans l'ordre exact que la frontière exige (l'analyse se
 * suspend AVANT le remplacement du texte, le fil repart APRÈS
 * l'ouverture des documents neufs).
 *
 * <p>LA FRONTIÈRE DE LA RÉFÉRENCE : une langue {@code null} sert la
 * famille neutre, un texte {@code null} devient vide — l'ouverture
 * d'un document inconnu ne crashe JAMAIS l'atelier (la recette de la
 * référence : la langue null devient l'EmptyLanguage à la frontière,
 * jamais la NPE au cœur du moteur).</p>
 *
 * <p>Le changement ne détient AUCUN état de la vue : chaque geste
 * d'état y retourne par son hôte.</p>
 */
public final class DocumentSwitcher {

    /** La vue hôte (la chirurgie d'état et le tampon y vivent). */
    private final Host host;

    /** La langue du document courant. */
    private LanguageSyntax language;

    /** L1 : le document de coloration (les jetons par ligne). */
    private SyntaxDocument syntax;

    /** L2 : la structure d'appariement par-dessus les jetons du moteur. */
    private StructureDocument structure;

    /** L3 : l'annotateur sémantique, fusionné à la cuisson des plans. */
    private SemanticDocument semantic;

    /** Le fil de fond du remplissage (clichés révision-vérifiés). */
    private BackgroundFill backgroundFill;

    /**
     * Le journal du garde de langue null : une ligne en tout, jamais
     * la tempête.
     */
    private static final AtomicBoolean UNARMED_LANGUAGE_LOGGED =
            new AtomicBoolean(false);

    /**
     * Un changement de document neuf, câblé à la vue qu'il orchestre.
     *
     * @param host la vue hôte
     */
    public DocumentSwitcher(Host host) {
        this.host = host;
    }

    /**
     * La chirurgie d'état de la vue au changement de document :
     * l'ordre des gestes est le contrat (chaque geste porte sa
     * raison d'être dans la vue).
     */
    public interface Host {

        /**
         * Le tampon du texte (le document s'y ouvre, la comparaison
         * du même document s'y lit).
         *
         * @return le tampon, jamais {@code null}
         */
        TextBuffer buffer();

        /**
         * La réouverture du MÊME document : le lexage, l'analyse et
         * les plans cuits restent — la sélection, la recherche, la
         * popup, les plis et le défilement repartent.
         */
        void reopenSameDocument();

        /**
         * Les barres de changement meurent avec leur document : une
         * base d'un autre texte y peindrait des mensonges.
         */
        void clearChangeBars();

        /**
         * L'analyse se suspend : la fenêtre entre le démontage et la
         * pose ne lexe plus.
         */
        void suspendAnalysis();

        /**
         * L'état d'analyse de l'ancien texte n'a plus de cours
         * (l'index, les diagnostics, la passe en cours).
         */
        void analysisLost();

        /**
         * La remise à zéro transitoire (composition, poignée,
         * fantôme, minuteries, drapeau, mot) — le document change.
         */
        void resetTransientUi();

        /** Le contexte des popups se perd — le gestionnaire range TOUT. */
        void popupsContextLost();

        /** Le document change sous la façade du serveur : péremption. */
        void tellDocumentChanged();

        /** Les vues du serveur se rangent (l'ancien texte n'y vit plus). */
        void clearServerViews();

        /** L'histoire locale du précédent n'y désigne plus rien. */
        void clearLocalHistory();

        /** La sélection ne désigne plus rien, la recherche non plus. */
        void forgetSelectionAndSearch();

        /**
         * Remplace tout le texte (une transaction) et repart sans
         * annulation : le chargement n'est pas une édition à défaire.
         *
         * @param text le texte neuf, jamais {@code null}
         */
        void replaceWholeText(String text);

        /** Les documents neufs sont ouverts : l'analyse repart. */
        void resumeAnalysis();

        /** Les plis de l'ancien n'y ont plus de sens. */
        void clearFolds();

        /** L'odomètre repart au document neuf. */
        void resetFrameStats();

        /** Les plans portent des couleurs résolues : tout recuit. */
        void invalidatePlans();

        /** Le haut du document s'affiche : le défilement repart. */
        void resetScroll();

        /**
         * Un fichier neuf part du début : le caret se pose à zéro et
         * s'y rend visible.
         */
        void moveCaretToStart();

        /** Le clavier repart neuf au document neuf. */
        void restartInput();

        /** La vue se repeint à l'ouverture. */
        void invalidate();
    }

    /**
     * Ouvre les documents initiaux (le constructeur de la vue) : la
     * langue se pose, les trois documents s'ouvrent sur le tampon, le
     * fil de fond démarre.
     *
     * @param initial la langue initiale, jamais {@code null}
     */
    public void open(LanguageSyntax initial) {
        language = initial;
        syntax = SyntaxDocument.open(host.buffer(), initial);
        structure = StructureDocument.open(host.buffer(), syntax);
        semantic = SemanticDocument.open(host.buffer(), syntax,
                structure, new JavaDeclarations());
        backgroundFill = BackgroundFill.start(syntax);
    }

    /**
     * Change de document : le texte est remplacé (une transaction,
     * donc annulable) et un nouveau document de coloration s'ouvre —
     * le haut du document s'affiche, le remplissage repart. La
     * langue rendue est celle qui a servi (la famille neutre quand
     * l'hôte résout mal) : les extraits du langage s'y inscrivent.
     *
     * <p>LA FRONTIÈRE : une langue {@code null} sert la famille
     * neutre ({@link Languages#PLAIN}) et un texte {@code null}
     * devient vide — l'ouverture d'un document inconnu ne crashe
     * JAMAIS l'atelier.</p>
     *
     * @param language descripteur du langage, {@code null} toléré (la
     *                 famille neutre le remplace)
     * @param text     texte du document, {@code null} toléré (vide)
     * @return la langue qui a servi le document, jamais {@code null}
     */
    public LanguageSyntax switchTo(LanguageSyntax language, String text) {
        // LA FRONTIÈRE DE LA RÉFÉRENCE : un hôte qui
        // résout mal sa langue (extension inconnue, lecteur qui rend
        // null) ne crashe plus l'atelier — la famille neutre sert le
        // document, le journal le dit UNE fois (la leçon de l'éditeur de référence : la
        // langue null devient l'EmptyLanguage à la frontière, jamais
        // une NPE au cœur du moteur).
        if (language == null) {
            language = Languages.PLAIN;
            if (UNARMED_LANGUAGE_LOGGED.compareAndSet(false, true)) {
                android.util.Log.w("PigmaEditor",
                        "setLanguage(null) : la famille neutre sert le "
                                + "document (le garde du chantier 160)");
            }
        }
        if (text == null) {
            text = "";
        }
        // le même texte au même langage : le document ouvert EST déjà
        // exact — le re-ouvrir ne doit ni relancer le fond ni recuire
        // les plans. Le relevé 15 l'impose : sept réouvertures du même
        // texte hors normes y ont relancé le lexage à chaque fois
        // (436-1101 ms de fond, ~50 Mo de jetons à recycler par passe)
        // — la réouverture ne porte plus que l'état de la vue
        if (syntax != null && language == this.language
                && text.length() == host.buffer().length()
                && text.contentEquals(host.buffer())) {
            host.reopenSameDocument();
            return language;
        }
        this.language = language;
        // LA RÉFÉRENCE DES BARRES meurt avec son document : une base
        // d'un autre texte y peindrait des mensonges (l'hôte la repose
        // à l'ouverture du nouveau document)
        host.clearChangeBars();
        // le fil de fond s'arrête avant le détachement : sa tranche en
        // cours finit sur l'ancien document, le nouveau partira sien
        backgroundFill.stop();
        // l'analyse se suspend : l'écouteur du panneau est notifié
        // APRÈS le remplacement du texte mais AVANT l'ouverture des
        // nouveaux documents — démarrer une passe dans cette fenêtre
        // lexe les ANCIENS jetons dans le NOUVEAU texte (le harnais
        // l'a épinglé au changement du fichier hors normes)
        host.suspendAnalysis();
        syntax.detach();
        structure.detach();
        // l'annotateur s'éteint AVANT le remplacement : l'écouteur du
        // panneau peut lire pendant la transaction (l'ancien annotateur
        // découperait ses anciens jetons dans le nouveau texte — le
        // harnais l'a épinglé). L'analyse suit : l'index, les
        // diagnostics ET LA PASSE EN COURS de l'ancien document n'y ont
        // plus de cours (une tranche postée qui revient trouve la
        // passe close et s'arrête seule)
        semantic = null;
        host.analysisLost();
        // T4 : la remise à zéro transitoire (composition, poignée,
        // fantôme, minuteries, drapeau, mot) — le document change
        host.resetTransientUi();
        // LE CHANGEMENT DE CONTEXTE (D-P4) : le document change — le
        // gestionnaire range TOUT, la liste inscrite y vit ENTIÈRE
        // (aucune carte ne reste sur le carreau — le popup fantôme
        // naissait d'une liste de fermeture qui oubliait une carte :
        // la complétion d'avant y restait vivante, invisible)
        host.popupsContextLost();
        // le document change SOUS la façade du serveur (A4) : ses
        // réponses en vol se périment — aucune carte ne s'ouvrira du
        // document d'avant dans le texte neuf. Les vues du serveur
        // (surlignages, indices, plis, jetons) parlaient de l'ancien
        // texte : elles se rangent ici — PAS à la réouverture du même
        // (le texte n'a pas bougé, les plans cuits y restent)
        host.tellDocumentChanged();
        host.clearServerViews();
        // autre document : l'histoire locale du précédent n'y désigne
        // plus rien (les lignes d'avant parlent d'un autre texte)
        host.clearLocalHistory();
        // autre document : la sélection n'y désigne plus rien, la
        // recherche non plus
        host.forgetSelectionAndSearch();
        host.replaceWholeText(text);
        syntax = SyntaxDocument.open(host.buffer(), language);
        structure = StructureDocument.open(host.buffer(), syntax);
        semantic = SemanticDocument.open(host.buffer(), syntax,
                structure, new JavaDeclarations());
        backgroundFill = BackgroundFill.start(syntax);
        // l'ouverture du document relance le fond : le kick ne vivait
        // qu'au premier DESSIN — un hôte qui ouvre un texte sans trame
        // (le harnais qui attend awaitBackgroundFill, l'activité en
        // arrière-plan) gardait un préfixe vide pour toujours
        kickFill();
        // les nouveaux documents sont ouverts : la fenêtre de
        // suspension se referme, l'analyse repartira sur la demande
        host.resumeAnalysis();
        // autre document : les plis de l'ancien n'y ont plus de sens
        host.clearFolds();
        host.resetFrameStats();
        // autre langage : les plans portent des couleurs résolues, tout
        // recuit (sans retokeniser — le nouveau document lexe à la demande)
        host.invalidatePlans();
        host.resetScroll();
        // T5 : UN FICHIER NEUF PART DU DÉBUT — le caret posé à 0
        // explicitement (le clamp seul laissait le caret de l'ancien
        // document là où il était : l'ouverture de B gardait le
        // milieu de A)
        host.moveCaretToStart();
        // T3 : le clavier repart neuf (la composition de l'ancien
        // texte n'y poursuivra pas le document neuf)
        host.restartInput();
        // la salve du fond attend la fin de la trame d'ouverture (le
        // kick de la trame la relance) : le premier dessin du gros
        // fichier ne la paie plus
        host.invalidate();
        return language;
    }

    /**
     * La langue du document courant.
     *
     * @return la langue, possiblement {@code null} avant l'ouverture
     */
    public LanguageSyntax language() {
        return language;
    }

    /**
     * Le document de coloration (L1) : les jetons par ligne.
     *
     * @return le document, {@code null} entre le démontage et la pose
     */
    public SyntaxDocument syntax() {
        return syntax;
    }

    /**
     * Le document de structure (L2) : l'appariement des paires et
     * des portées.
     *
     * @return le document, {@code null} entre le démontage et la pose
     */
    public StructureDocument structure() {
        return structure;
    }

    /**
     * Le document sémantique (L3) : les annotations au-dessus des
     * jetons.
     *
     * @return le document, {@code null} avant l'ouverture ou pendant
     *         la fenêtre de changement
     */
    public SemanticDocument semantic() {
        return semantic;
    }

    /**
     * Relance le fil de fond si du travail reste (dessin, édition,
     * ouverture).
     */
    public void kickFill() {
        backgroundFill.kick();
    }

    /**
     * La réattache : le fil s'arrête au détachement de la vue, une
     * fenêtre morte le fait repartir sur le document courant.
     */
    public void reattach() {
        if (backgroundFill != null && backgroundFill.stopped()) {
            backgroundFill = BackgroundFill.start(syntax);
        }
    }

    /**
     * Le détachement : la tranche en cours finit, le fil s'arrête —
     * sa publication ne tirera plus hors fenêtre.
     */
    public void stopFill() {
        backgroundFill.stop();
    }

    /**
     * Attend le remplissage complet (harnais, tests) : le fil de fond
     * ne laisse jamais le document incohérent, l'attente n'observe.
     *
     * @param timeoutMillis borne d'attente en millisecondes
     * @return vrai si le préfixe est complet au retour
     */
    public boolean awaitFill(long timeoutMillis) {
        return backgroundFill.awaitIdle(timeoutMillis);
    }

    /**
     * Durée de la dernière passe du fil de fond (ouverture à
     * remplissage complet) : la montre du fond.
     *
     * @return la durée en nanosecondes, 0 si aucune passe n'a fini
     */
    public long fillNanos() {
        return backgroundFill.fillNanos();
    }

    /**
     * Tranches lexées par la dernière passe du fil de fond.
     *
     * @return le nombre de tranches, 0 si aucune passe
     */
    public long fillSlices() {
        return backgroundFill.sliceCount();
    }
}
