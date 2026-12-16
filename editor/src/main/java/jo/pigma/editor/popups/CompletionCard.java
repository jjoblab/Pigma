package jo.pigma.editor.popups;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.editor.EditorView;

/**
 * La carte de complétion à la facture de l'atelier : les candidats du
 * mot courant en COLONNES — l'icône de nature à gauche, le nom au
 * milieu (les caractères qui poursuivent le préfixe tapé passent à
 * l'accent et au gras), le détail à droite (la nature et la ligne de
 * la déclaration, aligné à droite, atténué) — puis un PIED DE CARTE
 * (le compte des candidats, l'indice des touches), une barre de
 * défilement quand la fenêtre ne montre pas tout, et la rangée
 * courante surlignée d'un filet d'accent. La carte se pose au caret
 * (dessous si elle tient, dessus sinon), bornée aux murs.
 *
 * <p>La carte ne prend jamais le focus : le texte tapé poursuit sa
 * vie vers le tampon — la carte se re-filtre à la trame suivante. La
 * flèche verticale déléguée y navigue, la validation déléguée insère
 * (le préfixe se remplace par le candidat entier), le doigt sur une
 * rangée l'insère aussi.</p>
 */
public final class CompletionCard {

    /** Le plafond de rangées montrées quand la place abonde — celui
     * de la référence (son MaxListHeight = 560 dp à la rangée de
     * 40 dp : quatorze rangées ; sa liste n'y compte pas les
     * rangées, elle plafonne la HAUTEUR — la rangée y tient le
     * compte). */
    private static final int MAX_ROWS = 14;

    /** Le plancher de rangées quand la place manque sous le caret. */
    private static final int MIN_ROWS = 3;

    /** La hauteur du pied de carte (dp). */
    private static final int FOOTER_DP = 32;

    /** La respiration intérieure de la carte (dp). */
    private static final int PAD_DP = 4;

    /** La marge aux murs de la vue (dp). */
    private static final int MARGIN_DP = 8;

    /** L'écart entre le caret et la carte (dp). */
    private static final int GAP_DP = 2;

    /** La colonne d'icône : sa largeur (dp). */
    private static final int ICON_DP = 28;

    /** Le côté d'une icône de nature (dp). */
    private static final int ICON_SIDE_DP = 20;

    /** Le filet d'accent de la rangée courante (dp). */
    private static final int ACCENT_BAR_DP = 4;

    /**
     * L'EMPLACEMENT RÉSERVÉ DE L'INFO (dp) : la colonne de droite de
     * chaque rangée — le ⓘ d'un candidat documenté y vit, l'espace y
     * demeure vide sinon (l'alignement des types à droite y tient,
     * la facture de la référence).
     */
    private static final int INFO_SLOT_DP = 18;

    /** Le rayon du glyphe d'info (dp). */
    private static final int INFO_RADIUS_DP = 6;

    /** La hauteur de la bande de RETOUR de la documentation plein écran (dp). */
    private static final int DOC_BACK_DP = 40;

    /** La nature inconnue : le carré neutre, aucune lettre dedans. */
    public static final int KIND_UNKNOWN = 0;

    /** Un mot du texte : la pastille neutre. */
    public static final int KIND_WORD = 1;

    /** Un mot-clé du langage. */
    public static final int KIND_KEYWORD = 2;

    /** Une méthode (une fonction déclarée). */
    public static final int KIND_FUNCTION = 3;

    /** Un type (une classe). */
    public static final int KIND_CLASS = 4;

    /** Un champ (une variable déclarée). */
    public static final int KIND_FIELD = 5;

    /** Un module (une unité importable). */
    public static final int KIND_MODULE = 6;

    /**
     * Un candidat : son nom, son origine (LE FQN sous le mot — le
     * paquet d'un type, la classe déclarante d'un membre ; vide pour
     * un local), son détail (le TYPE, la signature), sa nature (l'icône),
     * son obsolescence (le BARRÉ du nom), sa documentation (le panneau
     * adjacent du candidat CHOISI — le balisage du serveur y vit)
     * et son insertion propre (le texte à poser, la plage à remplacer
     * — le remplacement du serveur PRIME sur le préfixe tapé).
     *
     * <p>LA RANGÉE À DEUX LIGNES (le terrain du terrain : « le fqn
     * sous le mot en cours comme codeassist, pas à son opposé ») : le
     * nom sur la première ligne, l'ORIGINE dessous à gauche et le type
     * à droite — la facture de la référence.</p>
     *
     * @param name       le nom insérable, jamais vide
     * @param origin     le FQN sous le nom, vide pour aucun
     * @param detail     le type / la signature, vide pour aucun
     * @param kind       la nature, une des constantes KIND_ de la carte
     * @param deprecated le candidat est-il obsolète (le barré) ?
     * @param documentation la documentation du candidat, vide pour aucune
     * @param markdownDoc  la documentation est-elle balisée ?
     * @param insertText le texte à poser, vide : le nom se pose
     * @param insertStart le début de la plage remplacée, -1 : le mot tapé
     * @param insertEnd   la fin de la plage remplacée, -1 : le curseur
     * @param commitCharacters les caractères dont la frappe POSE le
     *                        candidat retenu (collés, vide pour aucun)
     */
    public record Entry(String name, String origin, String detail, int kind,
            boolean deprecated, String documentation, boolean markdownDoc,
            String insertText, int insertStart, int insertEnd,
            String commitCharacters) {

        /** Le candidat normalisé : les textes jamais nuls, la plage saine. */
        public Entry {
            origin = origin == null ? "" : origin;
            documentation = documentation == null ? "" : documentation;
            insertText = insertText == null ? "" : insertText;
            commitCharacters = commitCharacters == null ? "" : commitCharacters;
            if (insertStart < 0 || insertEnd < insertStart) {
                insertStart = -1;
                insertEnd = -1;
            }
        }

        /**
         * Le candidat d'avant (sans origine ni caractère de
         * validation) : la rangée d'une ligne de l'ancienne
         * facture — l'origine s'y vit vide.
         *
         * @param name   le nom insérable, jamais vide
         * @param detail le détail de droite, vide pour aucun
         * @param kind   la nature, une des constantes KIND_ de la carte
         * @param deprecated le candidat est-il obsolète ?
         * @param documentation la documentation, vide pour aucune
         * @param markdownDoc  la documentation est-elle balisée ?
         * @param insertText le texte à poser, vide : le nom se pose
         * @param insertStart le début de la plage remplacée, -1 : le mot tapé
         * @param insertEnd   la fin de la plage remplacée, -1 : le curseur
         */
        public Entry(String name, String detail, int kind, boolean deprecated,
                String documentation, boolean markdownDoc, String insertText,
                int insertStart, int insertEnd) {
            this(name, "", detail, kind, deprecated, documentation,
                    markdownDoc, insertText, insertStart, insertEnd, "");
        }

        /**
         * Le candidat d'avant (sans caractère de validation) : la
         * rangée d'origine de la facture complète.
         *
         * @param name       le nom insérable, jamais vide
         * @param origin     le FQN sous le nom, vide pour aucun
         * @param detail     le type / la signature, vide pour aucun
         * @param kind       la nature, une des constantes KIND_ de la carte
         * @param deprecated le candidat est-il obsolète (le barré) ?
         * @param documentation la documentation du candidat, vide pour aucune
         * @param markdownDoc  la documentation est-elle balisée ?
         * @param insertText le texte à poser, vide : le nom se pose
         * @param insertStart le début de la plage remplacée, -1 : le mot tapé
         * @param insertEnd   la fin de la plage remplacée, -1 : le curseur
         */
        public Entry(String name, String origin, String detail, int kind,
                boolean deprecated, String documentation, boolean markdownDoc,
                String insertText, int insertStart, int insertEnd) {
            this(name, origin, detail, kind, deprecated, documentation,
                    markdownDoc, insertText, insertStart, insertEnd, "");
        }

        /**
         * Le candidat nu : ni obsolescence, ni documentation, ni
         * remplacement propre (le nom se pose, le mot tapé se remplace).
         *
         * @param name   le nom insérable, jamais vide
         * @param detail le détail de droite, vide pour aucun
         * @param kind   la nature, une des constantes KIND_ de la carte
         */
        public Entry(String name, String detail, int kind) {
            this(name, "", detail, kind, false, "", false, "", -1, -1, "");
        }
    }

    /** La largeur minimale du panneau de documentation (dp). */
    private static final int DOC_MIN_DP = 150;

    /** La largeur maximale du panneau de documentation (dp). */
    private static final int DOC_MAX_DP = 260;

    /** La marge entre la carte et le panneau de documentation (dp). */
    private static final int DOC_GAP_DP = 6;

    /** Le pinceau du barré des candidats obsolètes. */
    private final Paint strikePaint = new Paint();

    /** Le panneau de documentation du candidat choisi. */
    private final MarkdownPane docPane = new MarkdownPane(1.0f);

    private List<Entry> entries = List.of();

    /** Le préfixe tapé — ses caractères passent à l'accent dans les noms. */
    private String prefix = "";

    /** Le candidat courant VISIBLE (-1 : la carte est vide) — le fond de sélection le porte. */
    private int highlighted = -1;

    /**
     * Le candidat courant est-il CHOISI (la flèche ou le doigt — pas
     * la naissance) ? B6 : l'Entrée ne valide qu'un choix explicite,
     * le saut de ligne demandé ne meurt plus dans la carte.
     */
    private boolean chosen;

    /** La première rangée de la fenêtre (le défilement la garde sur le courant). */
    private int topRow;

    private float poseX;

    private float poseY;

    private float cardW;

    private float cardH;

    /** Le nombre de rangées montrées (la place le resserre). */
    private int shownRows;

    private float density = 1.0f;

    /** Le style posé par l'hôte : fond translucide, encres, tailles, largeur, forme. */
    private PopupStyle style = PopupStyle.defaults();

    /** L'animation d'ouverture et de sortie (le fondu et la glisse). */
    private final PopupAnimation animation = new PopupAnimation();

    /** La visibilité posée de la trame d'avant (les transitions s'y lisent). */
    private boolean wasShown;

    /** La carte s'est-elle rangée à la trame d'avant (la re-naissance s'y reconnaît). */
    private boolean wasClosing;

    /** L'horodatage du dernier rangement (ms) — la grâce de la re-naissance s'y mesure. */
    private long lastClosedAtMs;

    /** La grâce de la re-naissance (ms) : au-delà, la carte re-naît VRAIMENT (fondu). */
    private static final long REBIRTH_GRACE_MS = 400L;

    /**
     * Le côté posé : 0 indécis (le mot neuf re-choisit), 1 dessous,
     * -1 dessus — STABLE tant que le mot vit (la carte ne saute pas
     * de côté à la frappe).
     */
    private int belowSide;

    private boolean below;

    /**
     * LA COHABITATION  : la signature vit AU-DESSUS de
     * la ligne — la carte qui devrait basculer AU-DESSUS (le dessous
     * ne tient plus le plancher) y resterait sur elle : elle DEMEURE
     * en dessous, RÉTRÉCIE au lieu du plancher (le clavier ouvert n'y
     * cache plus la liste — le terrain : « le popups se rétrécit »).
     */
    private boolean signatureAlive;

    private EditorView editor;

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectionPaint = new Paint();
    private final Paint accentBarPaint = new Paint();
    private final Paint scrollbarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconLetterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Le filet des icônes plates à la référence. */
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Le plein des icônes plates à la référence. */
    private final Paint iconGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint footerRulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Une carte neuve, ses pinceaux propres au style par défaut.
     *
     * @param density la densité de l'écran (le dp en pixels)
     */
    public CompletionCard(float density) {
        this.density = density;
        applyStyle();
    }

    /**
     * Pose le style de l'hôte : le fond translucide, les encres, la
     * taille des textes, la largeur des cartes, la forme — les
     * pinceaux s'y reconfigurent entiers.
     *
     * @param fresh le style posé, null pour celui par défaut
     */
    public void setStyle(PopupStyle fresh) {
        style = fresh == null ? PopupStyle.defaults() : fresh;
        applyStyle();
    }

    /** Le style courant (le harnais le lit). */
    public PopupStyle style() {
        return style;
    }

    /** Reconfigure les pinceaux au style courant. */
    private void applyStyle() {
        cardPaint.setColor(style.backgroundArgb());
        borderPaint.setColor(style.borderArgb());
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.0f);
        textPaint.setColor(style.textArgb());
        // LA FACTURE DE LA RÉFÉRENCE : le nom des rangées à 12 sp (son
        // labelStyle), la seconde ligne à 11 sp (son detailStyle)
        textPaint.setTextSize(Math.max(9.0f, style.textSizeSp() - 1.5f) * density * style.fontScale());
        accentPaint.setColor(style.accentArgb());
        accentPaint.setTextSize(Math.max(9.0f, style.textSizeSp() - 1.5f) * density * style.fontScale());
        detailPaint.setColor(style.hintArgb());
        detailPaint.setTextSize(Math.max(8.0f, style.secondarySizeSp() - 1.5f) * density * style.fontScale());
        footerPaint.setColor(style.secondaryArgb());
        footerPaint.setTextSize((style.secondarySizeSp() - 2.0f) * density * style.fontScale());
        selectionPaint.setColor((style.accentArgb() & 0x00FFFFFF) | 0x33000000);
        accentBarPaint.setColor(style.accentArgb());
        scrollbarPaint.setColor((style.borderArgb() & 0x00FFFFFF) | 0x66000000);
        strikePaint.setColor(style.hintArgb());
        docPane.setStyle(style);
        iconPaint.setStyle(Paint.Style.FILL);
        iconLetterPaint.setColor(0xFFFFFFFF);
        iconLetterPaint.setTextSize((style.secondarySizeSp() - 3.0f) * density * style.fontScale());
        iconLetterPaint.setFakeBoldText(true);
        // les icônes PLATES de la référence : le filet de 1,5 dp, la
        // lettre prend la COULEUR de sa nature (pas le blanc sur
        // pastille — le glyphe plat se lit sur le fond de la carte)
        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeWidth(1.5f * density);
        iconGlyphPaint.setStyle(Paint.Style.FILL);
        footerRulePaint.setColor(style.borderArgb());
    }

    /**
     * Branche la carte à son éditeur : l'insertion y parle (le préfixe
     * s'y remplace par le candidat).
     *
     * @param editor l'éditeur complété
     */
    public void bind(EditorView editor) {
        this.editor = editor;
    }

    /**
     * Pose les candidats détaillés du mot courant et le préfixe tapé —
     * le candidat courant SURVIT au changement de liste (la leçon de
     * la référence : le préfixe croît à la frappe, la sélection ne
     * saute pas au premier — l'item sélectionné reste sélectionné tant
     * que son nom vit dans la nouvelle liste, la fenêtre le garde
     * visible). La liste vide range la carte.
     *
     * @param candidates les candidats, déjà filtrés, jamais null
     * @param typedPrefix le préfixe tapé (vide pour aucun surlignage)
     */
    public void set(List<Entry> candidates, String typedPrefix) {
        List<Entry> fresh = List.copyOf(candidates);
        boolean changed = !fresh.equals(entries);
        String kept = null;
        if (changed && highlighted >= 0 && highlighted < entries.size()) {
            kept = entries.get(highlighted).name();
        }
        // LA MAIN ARMÉE SURVIT PAR SON NOM : le doigt tombé sur une
        // rangée (DOWN) peut voir la liste se REMPLACER avant son
        // relâchement (UP) — la réponse du serveur y arrive, la carte
        // se re-filtre (le terrain : « IndexOutOfBoundsException » du
        // relâchement — la rangée armée 0, la liste devenue VIDE, la
        // main ne pose plus ce qui n'existe plus). La rangée armée se
        // RETROUVE par son nom dans la liste neuuve — le candidat
        // visé vit encore ; disparu, la main se RANGE (l'UP ne joue
        // rien). Le miroir exact du candidat courant retenu (le kept
        // ci-dessus) — la main et le regard y suivent la même liste.
        String armedName = changed && armedRow >= 0 && armedRow < entries.size()
                ? entries.get(armedRow).name() : null;
        String armedInfoName = changed && armedInfoRow >= 0
                && armedInfoRow < entries.size()
                ? entries.get(armedInfoRow).name() : null;
        boolean wasEmpty = entries.isEmpty();
        entries = fresh;
        prefix = typedPrefix == null ? "" : typedPrefix;
        if (changed) {
            armedRow = indexOfName(armedName);
            armedInfoRow = indexOfName(armedInfoName);
            // le mot neuf range l'écart de documentation d'avant (le
            // « ‹ Retour » du plein cadre ne survit pas à la liste
            // qui re-naît)
            docDismissedFor = null;
            // la carte qui RE-NAÎT re-choisit son côté (le mot
            // d'avant a rangé son côté — le clavier a pu bouger
            // entre-temps) ; la carte vivante garde le sien
            if (wasEmpty && !fresh.isEmpty()) {
                belowSide = 0;
            }
            // LE CANDIDAT COURANT SE MONTRE DÈS LA NAISSANCE (le retour
            // du terrain : « la complétion n'a plus le fond de sélection
            // pour la suggestion dans la liste ») — le PREMIER rang
            // porte le fond à la naissance, la carte vivante RETIENT
            // son candidat à travers la re-filtration (le « kept »
            // ci-dessus). La validation demeure à B6 : le CHOIX
            // EXPLICITE seul (flèche, doigt) arme l'Entrée — la
            // surbrillance de naissance ne vaut pas un choix
            highlighted = -1;
            boolean keptChosen = false;
            if (kept != null) {
                for (int at = 0; at < entries.size(); at++) {
                    if (entries.get(at).name().equals(kept)) {
                        highlighted = at;
                        // le CHOISI d'avant seul survit (le candidat
                        // courant de NAISSANCE n'est pas un choix — B6
                        // demeure : l'Entrée ne valide qu'un choix
                        // explicite, à travers la re-filtration)
                        keptChosen = chosen;
                        break;
                    }
                }
            }
            chosen = keptChosen;
            if (highlighted < 0 && !entries.isEmpty()) {
                highlighted = 0;
            }
            keepCurrentVisible();
        }
    }

    /**
     * Le rang du premier porteur du nom (−1 : absent) — la main armée
     * et le candidat courant s'y retrouvent quand la liste re-naît.
     *
     * @param name le nom cherché, null pour « rien à retrouver »
     * @return le rang du porteur, −1 sinon
     */
    private int indexOfName(String name) {
        if (name == null) {
            return -1;
        }
        for (int at = 0; at < entries.size(); at++) {
            if (entries.get(at).name().equals(name)) {
                return at;
            }
        }
        return -1;
    }

    /**
     * L'entrée D'AVANT qui porte la documentation du nom demandé (la
     * re-fusion de la trame y rend la documentation résolue — le nom
     * dit l'identité, le contenu demeure) ; null quand le nom vit
     * sans documentation.
     *
     * @param name le nom du candidat documenté
     * @return l'entrée qui porte la documentation, null sinon
     */
    public Entry documentationOf(String name) {
        for (Entry entry : entries) {
            if (entry.name().equals(name) && !entry.documentation().isEmpty()) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Pose la documentation d'un candidat — le panneau adjacent s'y
     * nourrit (le candidat CHOISI s'y documente : la documentation
     * PORTÉE d'abord, la résolution du serveur ensuite). La
     * documentation vit DANS l'entrée : elle y survit au re-filtre.
     *
     * @param name     le nom du candidat documenté
     * @param doc      la documentation, vide pour ranger le panneau
     * @param markdown la documentation est-elle balisée ?
     * @return vrai quand le candidat vit à la carte
     */
    public boolean setDocumentation(String name, String doc, boolean markdown) {
        for (int at = 0; at < entries.size(); at++) {
            if (entries.get(at).name().equals(name)) {
                Entry old = entries.get(at);
                Entry fresh = new Entry(old.name(), old.origin(), old.detail(), old.kind(),
                        old.deprecated(), doc == null ? "" : doc, markdown,
                        old.insertText(), old.insertStart(), old.insertEnd());
                List<Entry> rebuilt = new ArrayList<>(entries);
                rebuilt.set(at, fresh);
                entries = List.copyOf(rebuilt);
                return true;
            }
        }
        return false;
    }

    /**
     * Pose les candidats de noms seuls — les colonnes de détail et
     * d'icône vivent vides (la nature neutre).
     *
     * @param candidates les candidats, déjà filtrés, jamais null
     * @param typedPrefix le préfixe tapé (vide pour aucun surlignage)
     */
    public void setNames(List<String> candidates, String typedPrefix) {
        List<Entry> wrapped = new ArrayList<>();
        for (String name : candidates) {
            wrapped.add(new Entry(name, "", KIND_UNKNOWN));
        }
        set(wrapped, typedPrefix);
    }

    /** La carte vit-elle ? (au moins un candidat) */
    public boolean isShown() {
        return !entries.isEmpty();
    }

    /** Les candidats montrés. */
    public List<String> words() {
        List<String> names = new ArrayList<>();
        for (Entry entry : entries) {
            names.add(entry.name());
        }
        return names;
    }

    /** Les candidats détaillés montrés (le harnais y lit les colonnes). */
    public List<Entry> entries() {
        return entries;
    }

    /** Le préfixe tapé. */
    public String prefix() {
        return prefix;
    }

    /** L'index du candidat courant (-1 : la carte est vide). */
    public int highlighted() {
        return highlighted;
    }

    /** Le candidat courant est-il CHOISI (B6 : l'Entrée n'agit qu'alors). */
    public boolean chosen() {
        return chosen;
    }

    /** Le nom du candidat dont la documentation est ÉCARTÉE (le « ‹ Retour » du plein cadre). */
    private String docDismissedFor;

    /**
     * La documentation REMPLACE-T-ELLE la liste ? (petit écran sans
     * place à droite : le panneau y vit PLEIN CADRE avec son retour,
     * la facture de la référence — la bascule liste ↔ documentation).
     */
    private boolean docFlippedNow;

    /** La rangée dont le ⓘ est ARMÉ (le relâchement y demande la documentation). */
    private int armedInfoRow = -1;

    /** Le relâchement rangera le panneau plein cadre (le « ‹ Retour » armé). */
    private boolean armedDismissDoc;

    /** Le défilement du panneau de documentation (px — le doigt y traîne, la documentation y vit ENTIÈRE). */
    private float docScrollY;

    /** La hauteur du CONTENU du panneau de documentation (px, dernier dessin). */
    private float docContentH;

    /** La hauteur de la FENÊTRE du panneau de documentation (px, dernier dessin). */
    private float docWindowH;

    /** Le bord gauche du panneau de documentation à côté (px, dernier dessin — le doigt s'y vise). */
    private float docPaneX;

    /** La largeur du panneau de documentation à côté (px, dernier dessin). */
    private float docPaneW;

    /** Le nom du candidat dont la documentation est défilée (le changement y remet le rouleau à zéro). */
    private String docScrolledFor;

    /** La première rangée de la fenêtre courante. */
    public int topRow() {
        return topRow;
    }

    /**
     * La documentation remplace-t-elle la liste ? (la décision de la
     * DERNIÈRE trame — le harnais le lit).
     */
    boolean docFlipped() {
        return docFlippedNow;
    }

    /** Le nom dont la documentation est écartée (le harnais le lit). */
    String docDismissedFor() {
        return docDismissedFor;
    }

    /** Le nombre de rangées montrées. */
    public int shownRows() {
        return shownRows;
    }

    /**
     * LE FLOT de pose (le retour du terrain : la carte qui suit le
     * caret ne SAUTE plus à sa pose nouvelle — elle y GLISSE).
     */
    private final PopupFloat flot = new PopupFloat();

    /** Le décalage horizontal du flot de pose (px — nul au repos). */
    public float floatOffsetX() {
        return flot.offsetX();
    }

    /** Le décalage vertical du flot de pose (px — nul au repos). */
    public float floatOffsetY() {
        return flot.offsetY();
    }

    /** Le flot de pose vit-il (la vue y réclame la trame suivante). */
    public boolean floating() {
        return flot.isRunning();
    }

    /**
     * La flèche verticale déléguée navigue : le candidat courant
     * avance ou recule, borné aux murs de la liste ; la fenêtre le
     * suit.
     *
     * @param step négatif vers le haut, positif vers le bas
     * @return vrai quand la carte a pris la flèche
     */
    public boolean onArrow(int step) {
        if (entries.isEmpty()) {
            return false;
        }
        int target = highlighted < 0 ? 0
                : Math.min(entries.size() - 1, Math.max(0, highlighted + step));
        highlighted = target;
        chosen = true;
        keepCurrentVisible();
        // le CHOISI a bougé : sa documentation se demande À SA survenue
        // (la migration événementielle — P0-4 : plus de trame qui re-fusionne pour le
        // demander)
        if (editor != null) {
            editor.completionEngine().cardChosenDocumentation();
        }
        return true;
    }

    /**
     * La validation déléguée insère le candidat courant — son texte
     * PROPRE se pose (le texte d'insertion ou le remplacement du
     * serveur PRIME sur le nom — l'insertion vit chez l'éditeur, une
     * unité d'annulation).
     *
     * @return vrai quand la carte a pris la validation
     */
    public boolean onEnter() {
        if (!chosen || highlighted < 0 || highlighted >= entries.size()) {
            return false;
        }
        insert(entries.get(highlighted));
        return true;
    }

    /**
     * LE CARACTÈRE DE VALIDATION (les commitCharacters du protocole)
     * : sa frappe POSE le candidat RETENU (le clavier y parlait déjà
     * par l'Entrée — le caractère se tapera APRÈS lui, par sa voie
     * ordinaire) ; le candidat sans le caractère ne se pose pas (la
     * frappe ordinaire demeure).
     *
     * @param ch le caractère tapé
     * @return vrai quand le candidat retenu s'est posé
     */
    public boolean onCommitChar(char ch) {
        if (!isShown() || highlighted < 0 || highlighted >= entries.size()) {
            return false;
        }
        Entry entry = entries.get(highlighted);
        if (entry.commitCharacters().indexOf(ch) < 0) {
            return false;
        }
        insert(entry);
        return true;
    }

    /** Le reste du défilement à la rangée près (les traînées partielles s'y accumulent). */
    private float dragRemainder;

    /**
     * LE DÉCALAGE FLUIDE DE LA FENÊTRE (px) : le résidu sous la
     * rangée se VOIT — les rangées suivent le doigt pixel par pixel
     * (le terrain du terrain : « je ne peux toujours pas faire
     * défiler la liste dans les popup view ») ; la rangée entière se
     * consomme quand il l'atteint, le résidu retombe à zéro.
     *
     * @return la translation courante des rangées (px, positif vers le bas)
     */
    public float rowOffset() {
        return dragRemainder;
    }

    /**
     * LE DÉFILEMENT SE POSE (le relâchement du doigt) : le résidu se
     * RANGER — la fenêtre se pose à la rangée la plus proche (le
     * snap du défilement fluide : à moitié passée, la rangée se
     * consomme ; le résidu restant s'efface d'un coup).
     */
    public void settleScroll() {
        float rowH = rowHeight();
        if (rowH > 0.0f && Math.abs(dragRemainder) >= rowH / 2.0f) {
            dragRows(dragRemainder > 0.0f ? rowH : -rowH);
        }
        dragRemainder = 0.0f;
    }

    /**
     * Le doigt TRAÎNE dans la carte : la fenêtre de candidats suit la
     * traîne (px par px — le reste sous une rangée s'accumule et se
     * VOIT) ; la carte ne prend jamais le focus, le défilement y vit
     * au doigt.
     *
     * @param dy le delta du doigt depuis la trame d'avant (px, positif
     *           vers le bas)
     * @return vrai quand la fenêtre a bougé (le résidu se peint)
     */
    public boolean dragRows(float dy) {
        if (!isShown()) {
            return false;
        }
        // LA DOCUMENTATION SE DÉFILE AU DOIGT (à côté comme en plein
        // cadre) : la documentation du candidat y vit ENTIÈRE — le
        // doigt tombé dans le panneau y traîne, le plein cadre y
        // défile pareillement
        if (docFlippedNow || docDownInPane) {
            return docScrolled(dy);
        }
        dragRemainder += dy;
        float rowH = rowHeight();
        if (rowH <= 0.0f) {
            dragRemainder = 0.0f;
            return false;
        }
        int rows = (int) (dragRemainder / rowH);
        if (rows == 0) {
            // pas une rangée entière : le résidu se VOIT (le défilement
            // fluide — la carte réclame sa trame)
            return true;
        }
        int floor = Math.max(0, entries.size() - shownRows);
        int target = Math.max(0, Math.min(floor, topRow - rows));
        if (target == topRow) {
            // au MUR de la liste : le résidu se dissipe (le doigt
            // n'étire pas la fenêtre)
            dragRemainder = 0.0f;
            return false;
        }
        topRow = target;
        dragRemainder -= rows * rowH;
        return true;
    }

    /** Le rang armé au DOWN (−1 : rien) — l'UP joue, la traîne défile. */
    private int armedRow = -1;

    /** Le doigt est-il tombé dans le PANNEAU de documentation à côté (sa traîne y défile) ? */
    private boolean docDownInPane;

    /**
     * Le panneau de documentation DÉFILE au doigt : sa surface se
     * prend comme une carte (la documentation vit ENTIÈRE — la
     * fenêtre y glisse, px par px, bornée à ses murs).
     *
     * @param dy le delta du doigt (px, positif vers le bas)
     * @return vrai quand la fenêtre a bougé
     */
    private boolean docScrolled(float dy) {
        float room = docContentH - docWindowH;
        if (room <= 0.0f) {
            return false;
        }
        float before = docScrollY;
        docScrollY = Math.max(0.0f, Math.min(room, docScrollY - dy));
        return docScrollY != before;
    }

    /**
     * Le doigt tombé sur la carte lui appartient : la rangée s'ARME
     * au DOWN (l'UP la joue — le terrain du terrain : « la
     * sélection est faite sans même que j'ai eu le temps de choisir
     * », l'insertion à la DESCENTE ne laissait AUCUNE place au choix) ;
     * la traîne au-delà du seuil défile la liste au lieu de jouer (la
     * discipline de la famille des listes). Hors de la carte : faux —
     * le geste poursuit sa vie vers l'éditeur.
     *
     * @param x l'abscisse du doigt (px, coordonnées de la vue)
     * @param y l'ordonnée du doigt (px, coordonnées de la vue)
     * @return vrai quand la carte a pris le geste
     */
    public boolean onTouchArea(float x, float y) {
        if (!isShown() || y < poseY || y >= poseY + cardH) {
            return false;
        }
        // LE PANNEAU DE DOCUMENTATION À CÔTÉ : sa surface se prend
        // comme la carte — le doigt tombé dedans y traînera le
        // défilement de la documentation (la documentation vit
        // ENTIÈRE, la fenêtre y glisse)
        if (x >= poseX + cardW) {
            if (x < docPaneX || x >= docPaneX + docPaneW) {
                return false;
            }
            armedRow = -1;
            armedInfoRow = -1;
            armedDismissDoc = false;
            docDownInPane = true;
            return true;
        }
        if (x < poseX) {
            return false;
        }
        docDownInPane = false;
        // LA DOCUMENTATION PLEIN CADRE (petit écran) : tout tap y
        // RANGÉ le panneau — le retour prime, la liste renaît
        if (docFlippedNow) {
            armedRow = -1;
            armedInfoRow = -1;
            armedDismissDoc = true;
            return true;
        }
        float rowH = rowHeight();
        float rowsBottom = poseY + dp(PAD_DP) + shownRows * rowH;
        armedRow = -1;
        armedInfoRow = -1;
        if (y < rowsBottom) {
            // le hit-test suit le défilement FLUIDE (le résidu y se
            // déduit — la rangée visée est celle peinte sous le doigt)
            int row = (int) ((y - poseY - dp(PAD_DP) - rowOffset()) / rowH) + topRow;
            if (row >= topRow && row < topRow + shownRows && row < entries.size()) {
                // LE ⓘ DU CANDIDAT : le tap sur
                // l'emplacement d'info SÉLECTIONNE la rangée et y
                // demande SA documentation — l'insertion n'y vit pas
                float infoLeft = typeColumnEnd() - dp(6);
                if (x >= infoLeft && !entries.get(row).documentation().isEmpty()) {
                    armedInfoRow = row;
                    highlighted = row;
                } else {
                    armedRow = row;
                    highlighted = row;
                }
            }
        }
        return true;
    }

    /**
     * Le relâchement joue la rangée armée (l'insertion s'y exécute,
     * la carte se range APRÈS) — la traîne au-delà du seuil ne joue
     * JAMAIS (le geste dévienu TIR a défilé la liste).
     *
     * @return vrai quand la rangée armée s'est jouée
     */
    public boolean onRelease() {
        // LE RETOUR DU PLEIN CADRE : la documentation s'écarte, la
        // liste renaît (le tap y joue le « ‹ Retour »)
        if (armedDismissDoc) {
            armedDismissDoc = false;
            if (highlighted >= 0 && highlighted < entries.size()) {
                docDismissedFor = entries.get(highlighted).name();
            }
            return true;
        }
        // LE ⓘ DU CANDIDAT : la rangée se SÉLECTIONNE et SA
        // documentation se demande (la résolution du serveur y
        // répond — le panneau naît à son retour) ; l'insertion n'y
        // vit pas
        if (armedInfoRow >= 0 && armedInfoRow < entries.size()) {
            Entry info = entries.get(armedInfoRow);
            armedInfoRow = -1;
            chosen = true;
            if (editor != null) {
                editor.completionEngine().cardChosenDocumentation();
            }
            keepCurrentVisible();
            return true;
        }
        // LA MAIN NE POSE PAS CE QUI N'EXISTE PLUS : la rangée armée
        // vivait dans une liste remplacée depuis (la garde de la
        // re-naissance par le nom tient l'ordinaire — le terrain du
        // crash : « Index 0 out of bounds for length 0 », la liste
        // VIDE au relâchement ; la borne tient le reste)
        if (armedRow < 0 || armedRow >= entries.size()) {
            armedRow = -1;
            return false;
        }
        Entry chosen = entries.get(armedRow);
        armedRow = -1;
        if (chosen != null) {
            insert(chosen);
        }
        return true;
    }

    /**
     * Dessine la carte : la pose se recalcule d'abord — le caret la
     * suit (défilement, navigation) — puis la fenêtre de rangées (le
     * candidat courant surligné, son filet d'accent, l'icône de
     * nature, le nom à l'accent sur le préfixe, le BARRÉ de
     * l'obsolescence, le détail à droite), la barre de défilement si
     * la fenêtre cache des rangées, le pied de carte (le compte,
     * l'indice des touches), et le PANNEAU DE DOCUMENTATION du
     * candidat choisi quand il en porte (à DROITE de la carte quand
     * la place y vit, DESSOUS sinon).
     *
     * @param canvas  le canevas de la vue
     * @param metrics la géométrie courante de la vue
     */
    public void draw(Canvas canvas, PopupMetrics metrics) {
        density = metrics.density();
        boolean shown = !entries.isEmpty();
        if (shown != wasShown) {
            // la transition de visibilité joue l'animation : la carte
            // naît au-caret, la carte qui se range s'efface — la
            // RE-FILTRATION de la liste n'y passe pas (elle reste
            // stable, la carte ne clignote pas à la frappe). LA
            // RE-NAISSANCE EN RAFALE NON PLUS (la leçon de l'éditeur de référence : sa
            // carte ouverte reste ouverte pendant toute la frappe du
            // mot — jamais de re-fondu par cran) : une carte qui
            // s'efface (sa liste a transité par vide) et re-vit à la
            // TRAME QUI SUIT ne rejoue PAS son ouverture — sans cela
            // chaque frappe (la liste filtrée se vide puis re-naît des
            // mots du tampon) relançait le fondu de 110 ms : la carte
            // restait quasi invisible pendant qu'on tape, vivante au
            // doigt mais jamais peinte (le popup fantôme)
            long sinceCloseMs = System.currentTimeMillis() - lastClosedAtMs;
            if (shown) {
                if (!wasClosing || sinceCloseMs > REBIRTH_GRACE_MS) {
                    animation.open();
                } else {
                    animation.reset();
                    wasShown = true;
                }
            } else {
                animation.close();
                lastClosedAtMs = System.currentTimeMillis();
            }
            wasClosing = !shown;
            wasShown = shown;
        }
        if (!shown && !animation.isClosing()) {
            cardH = 0.0f;
            shownRows = 0;
            return;
        }
        if (!shown) {
            return;
        }
        int save = canvas.save();
        // le fondu et la glisse de la transition : l'alpha porte la
        // carte entière, la glisse la fait naître au caret
        canvas.translate(0.0f, animation.shiftPx(density));
        // LE FLOT de pose : la carte glisse à sa pose nouvelle au lieu
        // d'y sauter (le retour du terrain — « une animation plus
        // fluide »)
        canvas.translate(flot.offsetX(), flot.offsetY());
        int alpha = (int) (animation.alphaFactor() * 255.0f);
        canvas.saveLayerAlpha(poseX - dp(2), poseY - dp(2),
                poseX + cardW + dp(2), poseY + cardH + dp(2),
                Math.max(0, Math.min(255, alpha)));
        place(metrics);
        float radius = dp(style.cornerRadiusDp());
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, cardPaint);
        canvas.drawRoundRect(poseX, poseY, poseX + cardW, poseY + cardH,
                radius, radius, borderPaint);
        float rowH = rowHeight();
        float pad = dp(PAD_DP);
        float rowsBottom = poseY + pad + shownRows * rowH;
        // LA BASCULE LISTE ↔ DOCUMENTATION (la facture de
        // de la référence sur petit écran) : quand la place manque à
        // droite, la documentation du candidat courant REMPLACE la
        // liste (plein cadre avec son « ‹ Retour ») ; la place y vit —
        // le panneau revient à côté
        docFlippedNow = wantsFlippedDoc(metrics);
        // LE CONTENEUR CLIPPE LES RANGÉES (la leçon de la référence) : le
        // défilement fluide y peint sous la fenêtre, jamais au-delà —
        // la documentation PLEIN CADRE y vit sur la carte ENTIÈRE
        // (jusqu'au pied, la bande de retour y demande sa place)
        int clipSave = canvas.save();
        canvas.clipRect(poseX, poseY, poseX + cardW,
                docFlippedNow ? poseY + cardH : rowsBottom);
        if (docFlippedNow) {
            drawFlippedDoc(canvas, metrics, rowsBottom);
        } else {
            drawRows(canvas, metrics, rowH, pad, rowsBottom, radius);
        }
        drawScrollbar(canvas, rowsBottom);
        canvas.restoreToCount(clipSave);
        drawFooter(canvas, rowsBottom);
        if (!docFlippedNow) {
            drawDocumentation(canvas, metrics);
        }
        canvas.restore();
        canvas.restore();
    }

    /**
     * Les rangées de la liste (le nom, le type à droite de la première
     * ligne, l'origine dessous, l'emplacement d'info).
     */
    private void drawRows(Canvas canvas, PopupMetrics metrics, float rowH,
            float pad, float rowsBottom, float radius) {
        for (int at = topRow; at < topRow + shownRows && at < entries.size(); at++) {
            float top = poseY + pad + (at - topRow) * rowH + rowOffset();
            if (at == highlighted) {
                // LE FOND DE SÉLECTION AUX COINS DE LA CARTE (le terrain
                // du terrain : « le popupview complétion sont top left
                // et right à un corner radius, quand son fond de
                // sélection est sur le premier de la liste il doit aussi
                // avoir ce corner radius ») : à la façon de la référence —
                // son conteneur CLIPPE le fond de la rangée — la
                // PREMIÈRE rangée visible porte les coins HAUTS de la
                // carte, le filet d'accent y suit (le fond carré débordait
                // des coins arrondis)
                boolean first = at == topRow;
                float selRadius = first ? radius : 0.0f;
                drawRowBackground(canvas, selectionPaint,
                        poseX + 1.0f, top, poseX + cardW - 1.0f, top + rowH,
                        selRadius);
                drawRowBackground(canvas, accentBarPaint,
                        poseX + 1.0f, top, poseX + 1.0f + dp(ACCENT_BAR_DP),
                        top + rowH,
                        first ? Math.min(selRadius, dp(ACCENT_BAR_DP)) : 0.0f);
            }
            drawIcon(canvas, entries.get(at).kind(),
                    poseX + dp(10), top + rowH * 0.40f);
            // LA RANGÉE À LA FACTURE DE LA RÉFÉRENCE : le
            // NOM sur la première ligne, le TYPE à SA DROITE (la forme
            // de la fonction, le type de retour), l'ORIGINE (le FQN,
            // le paquet, la classe déclarante) SOUS le mot à gauche —
            // et L'EMPLACEMENT D'INFO à droite de toute rangée : le ⓘ
            // d'un candidat documenté y vit, l'espace y demeure vide
            // sinon (l'alignement des types à droite y tient)
            String name = ellipsize(entries.get(at).name(), nameColumnWidth());
            float nameX = poseX + dp(ICON_DP) + dp(8);
            drawLabel(canvas, name, nameX, top + rowH * 0.42f, at == highlighted);
            if (entries.get(at).deprecated()) {
                // l'OBSOLÈTE : le nom se barre (la référence barre ses
                // candidats déconseillés — le serveur le dit, la carte
                // l'affiche)
                strikePaint.setStrokeWidth(1.0f);
                float nameW = textPaint.measureText(name);
                canvas.drawLine(nameX,
                        top + rowH * 0.34f,
                        nameX + nameW,
                        top + rowH * 0.34f, strikePaint);
            }
            // LE TYPE À DROITE DE LA PREMIÈRE LIGNE : la forme ou le
            // type de retour, juste avant l'emplacement d'info
            String detail = entries.get(at).detail();
            if (!detail.isEmpty()) {
                String shownDetail = shrink(detail, detailPaint, detailColumnWidth());
                canvas.drawText(shownDetail,
                        typeColumnEnd() - detailPaint.measureText(shownDetail),
                        top + rowH * 0.42f, detailPaint);
            }
            // LE ⓘ DE LA DOCUMENTATION : l'emplacement demeure, le
            // glyphe vit seul sur les candidats documentés
            if (!entries.get(at).documentation().isEmpty()) {
                drawInfoGlyph(canvas, infoColumnCenter(), top + rowH * 0.42f);
            }
            String origin = entries.get(at).origin();
            if (!origin.isEmpty()) {
                String shownOrigin = shrink(origin, detailPaint,
                        secondLineColumnWidth());
                canvas.drawText(shownOrigin, nameX,
                        top + rowH * 0.82f, detailPaint);
            }
        }
    }

    /**
     * La documentation REMPLACE-T-ELLE la liste ? La place manque à
     * droite (le petit écran de la référence), le candidat courant
     * PORTE une documentation, et son « ‹ Retour » ne l'a pas écartée.
     *
     * @param metrics la géométrie courante de la vue
     * @return vrai quand le panneau vit PLEIN CADRE à la place des rangées
     */
    private boolean wantsFlippedDoc(PopupMetrics metrics) {
        if (highlighted < 0 || highlighted >= entries.size()) {
            return false;
        }
        Entry entry = entries.get(highlighted);
        if (entry.documentation().isEmpty()) {
            return false;
        }
        if (entry.name().equals(docDismissedFor)) {
            return false;
        }
        float margin = dp(MARGIN_DP);
        float roomRight = metrics.viewWidth() - margin
                - (poseX + cardW + dp(DOC_GAP_DP));
        return roomRight < dp(DOC_MIN_DP);
    }

    /**
     * La documentation PLEIN CADRE (petit écran — la bascule de la
     * référence) : la bande « ‹ Retour » en tête, le nom du candidat
     * à son opposé, le corps dessous — la liste y dort le temps de
     * la lecture.
     */
    private void drawFlippedDoc(Canvas canvas, PopupMetrics metrics,
            float rowsBottom) {
        Entry entry = entries.get(highlighted);
        float pad = dp(PAD_DP);
        float backH = dp(DOC_BACK_DP);
        // LA BANDE DE RETOUR (le « ‹ Retour » de la référence)
        canvas.drawText("‹", poseX + dp(14), poseY + pad + backH * 0.62f,
                footerPaint);
        canvas.drawText("Retour", poseX + dp(24), poseY + pad + backH * 0.62f,
                footerPaint);
        String label = ellipsize(entry.name(),
                cardW - dp(90) - 2 * dp(14));
        canvas.drawText(label,
                poseX + cardW - dp(14) - footerPaint.measureText(label),
                poseY + pad + backH * 0.62f, footerPaint);
        // le filet sous la bande
        canvas.drawLines(new float[] {
                poseX + dp(8), poseY + pad + backH,
                poseX + cardW - dp(8), poseY + pad + backH }, footerRulePaint);
        // LE CORPS (la documentation balisée ou nue du candidat) —
        // la documentation vit ENTIÈRE : la fenêtre y DÉFILE au
        // doigt (le rouleau se remet à zéro au candidat neuf)
        boolean rich = entry.markdownDoc()
                || MarkdownDoc.isRich(entry.documentation());
        List<MarkdownDoc.Block> blocks = rich
                ? MarkdownDoc.parse(entry.documentation())
                : plainBlocks(entry.documentation());
        float contentX = poseX + dp(8);
        float contentW = cardW - 2 * dp(8);
        float contentTop = poseY + pad + backH + dp(4);
        float avail = poseY + cardH - dp(FOOTER_DP) - dp(4) - contentTop;
        List<MarkdownPane.Row> laid = docPane.layout(blocks, contentW, 0);
        docResetScrollIfNew(entry.name());
        docContentH = docPane.height(laid);
        docWindowH = avail;
        float room = Math.max(0.0f, docContentH - docWindowH);
        docScrollY = Math.max(0.0f, Math.min(docScrollY, room));
        canvas.save();
        canvas.clipRect(contentX, contentTop, contentX + contentW,
                poseY + cardH - dp(FOOTER_DP));
        canvas.translate(0.0f, -docScrollY);
        docPane.draw(canvas, laid, contentX, contentTop, contentW);
        canvas.restore();
    }

    /**
     * Le panneau de documentation du candidat CHOISI (la référence
     * documente son candidat retenu — la documentation du serveur
     * y vit, la résolution y répond) : À DROITE de la carte quand
     * la place y vit (la hauteur s'y accorde) ; la place manquante y
     * bascule la documentation PLEIN CADRE à la place de la liste
     * (voir {@link #wantsFlippedDoc}).
     */
    private void drawDocumentation(Canvas canvas, PopupMetrics metrics) {
        if (highlighted < 0 || highlighted >= entries.size()) {
            return;
        }
        Entry entry = entries.get(highlighted);
        if (entry.documentation().isEmpty()) {
            return;
        }
        boolean rich = entry.markdownDoc()
                || MarkdownDoc.isRich(entry.documentation());
        List<MarkdownDoc.Block> blocks = rich
                ? MarkdownDoc.parse(entry.documentation())
                : plainBlocks(entry.documentation());
        float margin = dp(MARGIN_DP);
        float gap = dp(DOC_GAP_DP);
        float roomRight = metrics.viewWidth() - margin - (poseX + cardW + gap);
        // la place manquante y bascule la documentation PLEIN CADRE
        // (wantsFlippedDoc l'a déjà décidé — le panneau à côté ne
        // s'y peint pas)
        if (roomRight < dp(DOC_MIN_DP)) {
            docPaneX = 0.0f;
            docPaneW = 0.0f;
            return;
        }
        float paneW = Math.min(roomRight, dp(DOC_MAX_DP));
        float paneX = poseX + cardW + gap;
        float paneY = poseY;
        float paneH = cardH;
        // LA DOCUMENTATION VIT ENTIÈRE : le panneau ne RACCOURCIT
        // plus la documentation à ses seize rangées — la fenêtre y
        // DÉFILE au doigt (le rouleau se remet à zéro au candidat neuf)
        docResetScrollIfNew(entry.name());
        List<MarkdownPane.Row> rows = docPane.layout(blocks,
                paneW - 2 * dp(8), 0);
        float contentH = docPane.height(rows);
        paneH = Math.min(paneH, contentH + 2 * dp(8));
        if (paneH < dp(40)) {
            docPaneX = 0.0f;
            docPaneW = 0.0f;
            return;
        }
        // LA SURFACE DU PANNEAU SE PREND AU DOIGT (son défilement
        // s'y joue — le doigt tombé dedans y traîne)
        docPaneX = paneX;
        docPaneW = paneW;
        docContentH = contentH;
        docWindowH = paneH - 2 * dp(8);
        float room = Math.max(0.0f, docContentH - docWindowH);
        docScrollY = Math.max(0.0f, Math.min(docScrollY, room));
        canvas.drawRoundRect(paneX, paneY, paneX + paneW, paneY + paneH,
                dp(style.cornerRadiusDp()), dp(style.cornerRadiusDp()), cardPaint);
        canvas.drawRoundRect(paneX, paneY, paneX + paneW, paneY + paneH,
                dp(style.cornerRadiusDp()), dp(style.cornerRadiusDp()), borderPaint);
        int save = canvas.save();
        canvas.clipRect(paneX + dp(2), paneY + dp(2),
                paneX + paneW - dp(2), paneY + paneH - dp(2));
        canvas.translate(0.0f, -docScrollY);
        docPane.draw(canvas, rows, paneX + dp(8), paneY + dp(8),
                paneW - 2 * dp(8));
        canvas.restoreToCount(save);
    }

    /**
     * Le rouleau de la documentation se remet à zéro au candidat
     * NEUF (le candidat neuf parle d'ailleurs — sa documentation
     * repart de sa tête).
     */
    private void docResetScrollIfNew(String name) {
        if (!java.util.Objects.equals(docScrolledFor, name)) {
            docScrolledFor = name;
            docScrollY = 0.0f;
        }
    }

    /** Les paragraphes d'un texte NU (le panneau y fait la même facture). */
    private List<MarkdownDoc.Block> plainBlocks(String text) {
        List<MarkdownDoc.Block> blocks = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (!line.isBlank()) {
                blocks.add(new MarkdownDoc.Block(MarkdownDoc.PARAGRAPH, 0,
                        List.of(new MarkdownDoc.Span(line, false, false, false,
                                "")), "", ""));
            }
        }
        return blocks;
    }

    /**
     * L'animation vit-elle encore (la vue y invalide la trame
     * suivante — le fondu se joue trame après trame).
     */
    public boolean isAnimating() {
        return animation.isRunning();
    }

    /**
     * Le facteur d'opacité PEINT de la carte (0 : invisible, 1 :
     * pleine) — le harnais y éprouve le fantôme (une carte vivante
     * au doigt mais peinte éteinte : le bug de l'alpha au repos).
     */
    public float paintedAlpha() {
        return animation.alphaFactor();
    }

    /** L'abscisse posée (le harnais la lit). */
    public float poseX() {
        return poseX;
    }

    /** L'ordonnée posée (le harnais la lit). */
    public float poseY() {
        return poseY;
    }

    /** La largeur de la carte (le harnais la lit). */
    public float width() {
        return cardW;
    }

    /** La hauteur de la carte (le harnais la lit). */
    public float height() {
        return cardH;
    }

    /**
     * L'ordonnée du centre d'une rangée (le harnais y vise le doigt).
     *
     * @param index l'index du candidat
     * @return l'ordonnée du centre, -1 hors carte
     */
    public float rowCenterY(int index) {
        if (!isShown() || index < topRow || index >= topRow + shownRows) {
            return -1.0f;
        }
        return poseY + dp(PAD_DP)
                + (index - topRow + 0.5f) * rowHeight() + rowOffset();
    }

    /** La hauteur d'une rangée : le plancher de la référence (≥ 40 dp). */
    float rowHeight() {
        return dp(40) * style.fontScale();
    }

    /**
     * Pose la carte au caret — DESSOUS d'abord (le côté naturel d'une
     * complétion : la liste descend du mot tapé), AU-DESSUS seulement
     * quand le dessous ne tient pas le plancher de rangées — et la
     * fenêtre de rangées prend TOUTE la place du côté choisi : au
     * moins {@value #MIN_ROWS}, au plus {@value #MAX_ROWS}, jamais
     * plus que les candidats posés. La carte ne rétrécit plus à une
     * rangée au premier caret haut : le côté qui a la place la garde.
     */
    private void place(PopupMetrics metrics) {
        float margin = dp(MARGIN_DP);
        float gap = dp(GAP_DP);
        float rowH = rowHeight();
        float pad = dp(PAD_DP);
        // LA LARGEUR DE LA RÉFÉRENCE (CodeEditor.kt : « popupWidth =
        // if (compact) (maxWidth * 0.85f).coerceIn(240.dp, 340.dp)
        // else 440.dp ») : 85 pour cent du panneau sur petit écran,
        // bornée [240, 340] ; 440 dp fixes sur grand écran (≥ 600 dp)
        // — la carte de la référence n'y suit PAS son contenu, sa
        // largeur est POSÉE par le panneau : la même taille pour le
        // mot court et le mot long (le contenu s'y coupe, la carte ne
        // grossit pas)
        float referenceWidth = metrics.viewWidth() >= dp(600)
                ? dp(440)
                : Math.max(dp(240), Math.min(dp(340),
                        metrics.viewWidth() * 0.85f));
        cardW = Math.min(referenceWidth,
                metrics.viewWidth() - 2 * margin);
        int rows = Math.min(MAX_ROWS, entries.size());
        float belowTop = metrics.caretY() + metrics.lineHeight() + gap;
        float belowSpace = metrics.viewHeight() - margin - belowTop;
        float aboveSpace = metrics.caretY() - gap - margin;
        // LE CÔTÉ EST STABLE (la leçon de la référence : la lookup ne
        // saute pas de côté à la frappe — le clavier logiciel réduit
        // la place du dessous trame après trame, une carte qui
        // re-choisit son côté à chaque pose DISPARAÎT aux yeux de
        // l'utilisateur). Le côté choisi au premier mot vit tant que
        // le mot vit : il ne se re-choisit qu'au mot neuf (le préfixe
        // qui raccourcit à rien) — et le côté qui ne tient PLUS
        // (moins de MIN_ROWS) cède à l'autre.
        if (belowSide == 0) {
            below = belowSpace >= aboveSpace
                    || rowsFit(belowSpace, pad, rowH) >= MIN_ROWS;
            belowSide = below ? 1 : -1;
        } else {
            below = belowSide > 0;
            if (below && rowsFit(belowSpace, pad, rowH) < MIN_ROWS
                    && rowsFit(aboveSpace, pad, rowH) > rowsFit(belowSpace,
                            pad, rowH)) {
                below = false;
                belowSide = -1;
            } else if (!below
                    && rowsFit(aboveSpace, pad, rowH) < MIN_ROWS
                    && rowsFit(belowSpace, pad, rowH) > rowsFit(aboveSpace,
                            pad, rowH)) {
                below = true;
                belowSide = 1;
            }
        }
        float space = below ? belowSpace : aboveSpace;
        int fitting = rowsFit(space, pad, rowH);
        // LA COHABITATION  : le flip AU-DESSUS écraserait
        // la signature qui y vit — la carte RESTE en dessous, RÉTRÉCIE
        // au plancher qu'elle peut payer (au moins une rangée — le
        // clavier ouvert n'y cache plus la liste)
        if (!below && signatureAlive) {
            below = true;
            space = belowSpace;
            fitting = rowsFit(space, pad, rowH);
            rows = Math.max(1, Math.min(rows, Math.max(fitting, 1)));
        } else {
            rows = Math.max(MIN_ROWS, Math.min(rows, Math.max(fitting, MIN_ROWS)));
        }
        shownRows = Math.min(rows, entries.size());
        cardH = 2 * pad + shownRows * rowH + dp(FOOTER_DP);
        if (below) {
            poseY = Math.min(belowTop,
                    Math.max(margin, metrics.viewHeight() - cardH - margin));
        } else {
            poseY = Math.max(margin, metrics.caretY() - gap - cardH);
        }
        poseX = Math.max(margin,
                Math.min(metrics.caretX(), metrics.viewWidth() - cardW - margin));
        clampWindow();
        // LA POSE POSÉE : le flot s'y nourrit (la carte glisse à sa pose
        // nouvelle au lieu d'y sauter — le retour du terrain)
        flot.poseTo(poseX, poseY);
    }

    /**
     * Le mot neuf : le côté se re-choisit (la carte rangeait son côté
     * au mot d'avant — le clavier peut avoir bougé entre-temps, la
     * place du dessous n'est plus celle du mot précédent).
     */
    public void newWord() {
        belowSide = 0;
    }

    /**
     * Pose la présence de la signature (la cohabitation : la
     * carte qui devrait basculer AU-DESSUS de la ligne y
     * resterait sur la signature — elle demeure en dessous,
     * rétrécie).
     *
     * @param alive la signature vit-elle à cette trame ?
     */
    public void setSignatureAlive(boolean alive) {
        signatureAlive = alive;
    }

    /**
     * Le nombre de rangées que la place donnée tient (le pied de
     * carte et les deux respirations payés d'abord).
     */
    private int rowsFit(float space, float pad, float rowH) {
        if (rowH <= 0.0f) {
            return 0;
        }
        return (int) Math.floor((space - 2 * pad - dp(FOOTER_DP)) / rowH);
    }

    /**
     * La largeur qu'il faut : le plus large nom SA colonne de type
     * (ligne 1), la plus large ORIGINE (ligne 2), l'emplacement
     * d'info, respirations comprises.
     */
    private float measuredWidth() {
        float widestName = 0.0f;
        float widestOrigin = 0.0f;
        float widestDetail = 0.0f;
        for (Entry entry : entries) {
            widestName = Math.max(widestName, textPaint.measureText(entry.name()));
            if (!entry.origin().isEmpty()) {
                widestOrigin = Math.max(widestOrigin,
                        detailPaint.measureText(entry.origin()));
            }
            if (!entry.detail().isEmpty()) {
                widestDetail = Math.max(widestDetail,
                        detailPaint.measureText(entry.detail()));
            }
        }
        float firstLine = widestName + dp(16) + widestDetail;
        return dp(ICON_DP) + dp(8) + Math.max(firstLine, widestOrigin)
                + dp(INFO_SLOT_DP) + 2 * dp(14);
    }

    /** La largeur de la colonne du nom (le type réclame la sienne sur SA ligne). */
    private float nameColumnWidth() {
        return cardW - dp(ICON_DP) - dp(8) - detailReserved() - dp(INFO_SLOT_DP)
                - 2 * dp(14);
    }

    /**
     * La largeur de la colonne de la seconde ligne (l'origine y vit
     * seule, à gauche, à l'opposé du type).
     */
    private float secondLineColumnWidth() {
        return cardW - dp(ICON_DP) - dp(8) - 2 * dp(14);
    }

    /** La largeur de la colonne du type (la première ligne). */
    private float detailColumnWidth() {
        return detailReserved() - dp(8);
    }

    /**
     * Le bord DROIT de la colonne du type (la première ligne) — le
     * type s'y aligne à droite, juste avant l'emplacement d'info.
     */
    private float typeColumnEnd() {
        return poseX + cardW - dp(14) - dp(INFO_SLOT_DP);
    }

    /** Le centre de l'emplacement d'info (le ⓘ d'un candidat documenté). */
    private float infoColumnCenter() {
        return typeColumnEnd() + dp(INFO_SLOT_DP) / 2.0f;
    }

    /**
     * Le ⓘ DE LA DOCUMENTATION : le petit rond barré d'un i — la
     * couleur neutre de la carte, jamais l'accent (le candidat parle,
     * l'information chuchote).
     */
    private void drawInfoGlyph(Canvas canvas, float cx, float baseline) {
        iconStrokePaint.setColor(style.hintArgb());
        iconStrokePaint.setStrokeWidth(1.2f * density);
        canvas.drawCircle(cx, baseline - dp(4), dp(INFO_RADIUS_DP),
                iconStrokePaint);
        iconLetterPaint.setColor(style.hintArgb());
        String glyph = "i";
        canvas.drawText(glyph,
                cx - iconLetterPaint.measureText(glyph) / 2.0f,
                baseline - dp(1), iconLetterPaint);
    }

    /**
     * La largeur réservée au détail (nulle sans aucun détail) : un
     * tiers de la carte, plafonné au plus large détail.
     */
    private float detailReserved() {
        for (Entry entry : entries) {
            if (!entry.detail().isEmpty()) {
                return Math.min(dp(140), measuredDetailWidth() + dp(8));
            }
        }
        return 0.0f;
    }

    /** Le plus large détail des candidats. */
    private float measuredDetailWidth() {
        float widest = 0.0f;
        for (Entry entry : entries) {
            if (!entry.detail().isEmpty()) {
                widest = Math.max(widest, detailPaint.measureText(entry.detail()));
            }
        }
        return widest;
    }

    /**
     * La fenêtre garde le candidat courant visible : elle descend ou
     * remonte d'entier, jamais plus loin que les murs de la liste.
     */
    private void keepCurrentVisible() {
        if (highlighted < topRow) {
            topRow = highlighted;
        } else if (highlighted >= topRow + shownRows) {
            topRow = highlighted - shownRows + 1;
        }
        clampWindow();
    }

    /** La fenêtre vit dans les murs de la liste. */
    private void clampWindow() {
        int maxTop = Math.max(0, entries.size() - Math.max(1, shownRows));
        topRow = Math.min(Math.max(0, topRow), maxTop);
    }

    /**
     * Le nom, caractère par caractère : les positions qui poursuivent
     * le préfixe tapé (sous-séquence gloutonne, cas ignorée) passent à
     * l'accent et au gras, les autres gardent l'encre des noms.
     */
    private void drawLabel(Canvas canvas, String label, float x,
            float baseline, boolean boldPlain) {
        boolean[] matched = matchedPositions(label);
        float cursor = x;
        int at = 0;
        while (at < label.length()) {
            boolean isMatch = matched[at];
            int end = at;
            while (end + 1 < label.length() && matched[end + 1] == isMatch) {
                end++;
            }
            String segment = label.substring(at, end + 1);
            Paint paint = isMatch ? accentPaint : textPaint;
            paint.setFakeBoldText(isMatch || boldPlain);
            canvas.drawText(segment, cursor, baseline, paint);
            paint.setFakeBoldText(false);
            cursor += paint.measureText(segment);
            at = end + 1;
        }
    }

    /**
     * L'icône de NATURE d'un symbole, PARTAGÉE (R-F — la carte de
     * structure y dessine les mêmes glyphes que la complétion) : la
     * nature se peint à sa couleur, à la colonne demandée.
     *
     * @param canvas le canevas de la vue
     * @param kind   la nature, une des constantes KIND_
     * @param left   le bord gauche de l'icône (px)
     * @param cy     le centre vertical (px)
     */
    public void drawKindIcon(Canvas canvas, int kind, float left, float cy) {
        drawIcon(canvas, kind, left, cy);
    }

    /**
     * L'icône de nature : un carré arrondi teinté par la nature, une
     * lettre au centre (f pour une méthode, C pour un type…) ; la
     * nature neutre garde le carré vide et pâle.
     */
    /**
     * L'icône de nature À LA RÉFÉRENCE (ses icônes de complétion y
     * sont des GLYPHES PLATS au filet coloré — jamais des pastilles
     * pleines à lettre : la classe y est un carré au « C », la
     * méthode un « m » dans un rond, le mot-clé un losange plein
     * discret, le champ un point) : le glyphe porte la couleur de sa
     * nature, le filet l'accompagne.
     */
    private void drawIcon(Canvas canvas, int kind, float left, float cy) {
        float side = dp(ICON_SIDE_DP);
        float cx = left + side / 2.0f;
        iconStrokePaint.setColor(iconColor(kind));
        iconGlyphPaint.setColor(iconColor(kind));
        switch (kind) {
            case KIND_CLASS: {
                // la CLASSE : le carré aux coins doux, le « C » au
                // centre (l'icône de classe de la référence)
                canvas.drawRoundRect(left + dp(1), cy - side * 0.42f,
                        left + side - dp(1), cy + side * 0.42f,
                        dp(2), dp(2), iconStrokePaint);
                drawIconLetter(canvas, "C", cx, cy);
                return;
            }
            case KIND_FUNCTION: {
                // la MÉTHODE : le rond au « m » (le violet de la
                // référence y vit)
                canvas.drawCircle(cx, cy, side * 0.42f, iconStrokePaint);
                drawIconLetter(canvas, "m", cx, cy);
                return;
            }
            case KIND_FIELD: {
                // le CHAMP : le petit rond plein (la pastille discrète)
                canvas.drawCircle(cx, cy, side * 0.22f, iconGlyphPaint);
                return;
            }
            case KIND_KEYWORD: {
                // le MOT-CLÉ : le losange plein discret (le gris de la
                // référence — un mot du langage ne crie pas)
                float s = side * 0.30f;
                android.graphics.Path diamond = new android.graphics.Path();
                diamond.moveTo(cx, cy - s);
                diamond.lineTo(cx + s, cy);
                diamond.lineTo(cx, cy + s);
                diamond.lineTo(cx - s, cy);
                diamond.close();
                canvas.drawPath(diamond, iconGlyphPaint);
                return;
            }
            case KIND_MODULE: {
                // le MODULE : le carré plein discret
                canvas.drawRect(cx - side * 0.22f, cy - side * 0.22f,
                        cx + side * 0.22f, cy + side * 0.22f, iconGlyphPaint);
                return;
            }
            case KIND_WORD: {
                // le MOT DU TEXTE : le rond creux discret
                canvas.drawCircle(cx, cy, side * 0.26f, iconStrokePaint);
                return;
            }
            default: {
                // la NATURE INCONNUE : le rond pointillé discret
                iconStrokePaint.setPathEffect(
                        new android.graphics.DashPathEffect(
                                new float[] { dp(2), dp(2) }, 0.0f));
                canvas.drawCircle(cx, cy, side * 0.26f, iconStrokePaint);
                iconStrokePaint.setPathEffect(null);
            }
        }
    }

    /** La lettre d'icône au centre de son cercle (le glyphe plat). */
    private void drawIconLetter(Canvas canvas, String letter, float cx,
            float cy) {
        // la lettre prend la couleur de sa nature (le glyphe plat de
        // la référence — pas le blanc sur pastille pleine)
        iconLetterPaint.setColor(iconStrokePaint.getColor());
        float letterW = iconLetterPaint.measureText(letter);
        canvas.drawText(letter, cx - letterW / 2.0f, cy + dp(4),
                iconLetterPaint);
    }

    /** La teinte de l'icône selon la nature. */
    private int iconColor(int kind) {
        switch (kind) {
            case KIND_FUNCTION:
                return 0xFF8E44AD;
            case KIND_CLASS:
                return 0xFF2878B5;
            case KIND_FIELD:
                return 0xFF00897B;
            case KIND_KEYWORD:
                return 0xFF5F6368;
            case KIND_MODULE:
                return 0xFFC2185B;
            case KIND_WORD:
                return 0xFF95A5A6;
            default:
                return 0xFFCFD8DC;
        }
    }

    /** La lettre de l'icône selon la nature (vide pour la neutre). */
    /**
     * La barre de défilement : la fenêtre montre-t-elle moins que la
     * liste ? Le pouce se pose au prorata des rangées visibles.
     */
    private void drawScrollbar(Canvas canvas, float rowsBottom) {
        if (shownRows >= entries.size()) {
            return;
        }
        float trackTop = poseY + dp(PAD_DP);
        float trackBottom = rowsBottom - dp(2);
        float thumb = (trackBottom - trackTop) * shownRows / entries.size();
        float trackSpan = trackBottom - trackTop - thumb;
        // le pouce suit le défilement FLUIDE (le résidu sous la rangée
        // y voyage au prorata)
        float rowH = rowHeight();
        float drifted = rowH > 0.0f ? rowOffset() / rowH : 0.0f;
        float position = topRow + drifted;
        float thumbTop = entries.size() <= 1 ? trackTop
                : trackTop + trackSpan * Math.max(0.0f,
                        Math.min(entries.size() - shownRows, position))
                        / (entries.size() - shownRows);
        canvas.drawRect(poseX + cardW - dp(5), thumbTop,
                poseX + cardW - dp(3), thumbTop + thumb, scrollbarPaint);
    }

    /**
     * Le pied de carte : le compte des candidats (ce que la fenêtre
     * cache le dit aussi), l'indice des touches à droite.
     */
    private void drawFooter(Canvas canvas, float footerTop) {
        float baseline = footerTop + dp(FOOTER_DP) * 0.68f;
        String count = entries.size() == 1 ? "1 candidat"
                : entries.size() + " candidats";
        if (shownRows < entries.size()) {
            count += " · " + (entries.size() - shownRows) + " cachés";
        }
        canvas.drawText(count, poseX + dp(14), baseline, footerPaint);
        String hint = "↑↓ naviguer · Entrée insère";
        canvas.drawText(hint,
                poseX + cardW - dp(14) - footerPaint.measureText(hint),
                baseline, footerPaint);
        // un filet sépare les rangées du pied
        footerRulePaint.setStrokeWidth(1.0f);
        footerRulePaint.setStyle(Paint.Style.STROKE);
        canvas.drawLine(poseX + dp(8), footerTop, poseX + cardW - dp(8),
                footerTop, footerRulePaint);
    }

    /**
     * Les positions du nom qui poursuivent le préfixe (sous-séquence
     * gloutonne, cas ignorée).
     */
    private boolean[] matchedPositions(String label) {
        boolean[] matched = new boolean[label.length()];
        if (prefix.isEmpty()) {
            return matched;
        }
        String target = label.toLowerCase();
        String filter = prefix.toLowerCase();
        int inFilter = 0;
        for (int at = 0; at < target.length() && inFilter < filter.length(); at++) {
            if (target.charAt(at) == filter.charAt(inFilter)) {
                matched[at] = true;
                inFilter++;
            }
        }
        return matched;
    }

    /**
     * Coupe le nom à la largeur de sa colonne — la queue se garde, la
     * tête s'abrège en « … ».
     */
    private String ellipsize(String label, float available) {
        if (textPaint.measureText(label) <= available || label.length() < 2) {
            return label;
        }
        String tail = label.substring(1);
        while (tail.length() > 1 && textPaint.measureText("…" + tail) > available) {
            tail = tail.substring(1);
        }
        return "…" + tail;
    }

    /**
     * Coupe un texte de droite à la largeur : la TÊTE se garde (le
     * détail se lit par sa fin — la ligne de déclaration), la queue
     * s'abrège en « … » devant.
     */
    private String shrink(String text, Paint paint, float maxWidth) {
        if (paint.measureText(text) <= maxWidth || text.length() < 2) {
            return text;
        }
        String head = text.substring(0, text.length() - 1);
        while (head.length() > 1 && paint.measureText(head + "…") > maxWidth) {
            head = head.substring(0, head.length() - 1);
        }
        return head + "…";
    }

    /**
     * Insère un candidat : son texte PROPRE se pose sur SA plage (le
     * remplacement du serveur PRIME — le texte d'insertion sinon, le
     * nom en dernier) ; l'insertion vit chez l'éditeur (une unité
     * d'annulation).
     */
    private void insert(Entry entry) {
        if (editor == null) {
            return;
        }
        if (editor.completionEngine().acceptCompletion(entry)) {
            // le gardien a posé le remplacement lui-même : la carte
            // se consomme là aussi (la migration événementielle — une carte morte qui
            // flotte mange les gestes)
            editor.completionEngine().consumeCompletionCard();
            return;
        }
        String text = !entry.insertText().isEmpty() ? entry.insertText()
                : entry.name();
        editor.completionEngine().insertCompletion(text, entry.insertStart(), entry.insertEnd());
    }

    /** Le rectangle, le chemin et les rayons de la rangée à coins arrondis (réutilisés, jamais alloués à la trame). */
    private final RectF rowRect = new RectF();
    private final float[] rowRadii = new float[8];
    private final Path rowPath = new Path();

    /**
     * Le fond d'une rangée, aux coins HAUTS arrondis quand la rangée
     * vit au sommet de la fenêtre (le fond suit les coins de la
     * carte — la référence clippe son conteneur, la carte peint ses
     * propres coins). Rayon nul : le rectangle droit (la rangée du
     * milieu ne s'arrondit JAMAIS).
     *
     * @param canvas le canevas de la vue
     * @param paint  la peinture du fond (la sélection, le filet d'accent)
     * @param left   la gauche du fond
     * @param top    le haut du fond
     * @param right  la droite du fond
     * @param bottom le bas du fond
     * @param radius le rayon des coins hauts (0 : droit)
     */
    private void drawRowBackground(Canvas canvas, Paint paint,
            float left, float top, float right, float bottom, float radius) {
        if (radius <= 0.0f) {
            canvas.drawRect(left, top, right, bottom, paint);
            return;
        }
        rowRect.set(left, top, right, bottom);
        float[] radii = rowRadii;
        radii[0] = radius;
        radii[1] = radius;
        radii[2] = radius;
        radii[3] = radius;
        radii[4] = 0.0f;
        radii[5] = 0.0f;
        radii[6] = 0.0f;
        radii[7] = 0.0f;
        rowPath.reset();
        rowPath.addRoundRect(rowRect, radii, Path.Direction.CW);
        canvas.drawPath(rowPath, paint);
    }

    private float dp(int value) {
        return value * density;
    }
}
