package jo.pigma.editor.internal.layout;

import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.FoldModel;

/**
 * La géométrie texte de la vue : la correspondance offset ↔ pixel et
 * ses dépendances (les plis, le soft wrap, les bornes de
 * défilement). Extraite de la vue pour être TESTÉE EN JVM — sans
 * Android, sans canevas : la vue ne garde que le câblage et les
 * pinceaux.
 *
 * <p>Le modèle vit sur UNE source de vérité par dépendance : le
 * tampon porte les offsets, le modèle des plis porte les lignes
 * cachées, le modèle de coupe porte les rangées. Les mesures
 * (corps, interligne, largeur de colonne) se posent par
 * {@link #metrics} — la vue les tient de sa police, le test les
 * pose à la main.</p>
 *
 * <p>LES INVARIANTS (éprouvés par le test) : l'indice visuel d'une
 * ligne cachée vaut celui de la visible qui la suit ; la première
 * ligne visible vue du défilement (y = 0) tombe sur une ligne
 * ENTIÈRE, jamais au milieu d'une ligne coupée ; le défilement
 * horizontal vit au soft wrap coupé (rien n'y dépasse, le plancher
 * reste zéro).</p>
 */
public final class LayoutModel {

    /** Les mesures de la géométrie (posées par la vue ou le test). */
    public static final class Metrics {

        /** Le bord haut du texte (le padding haut de la vue, px). */
        public final float textTop;

        /** L'interligne (une rangée, plis et coupes compris, px). */
        public final float lineHeight;

        /** La largeur d'une colonne (espacement fixe, px). */
        public final float charWidth;

        /** La hauteur visible du texte (hauteur de la vue, px). */
        public final float viewHeight;

        /**
         * Les mesures de la géométrie.
         *
         * @param textTop    le bord haut du texte, en pixels
         * @param lineHeight l'interligne, en pixels
         * @param charWidth  la largeur de colonne, en pixels
         * @param viewHeight la hauteur visible, en pixels
         */
        public Metrics(float textTop, float lineHeight, float charWidth,
                float viewHeight) {
            this.textTop = textTop;
            this.lineHeight = lineHeight;
            this.charWidth = charWidth;
            this.viewHeight = viewHeight;
        }
    }

    private final TextBuffer buffer;
    private final FoldModel folds;

    /** La coupe du soft wrap (null : le soft wrap est éteint). */
    private SoftWrapModel wrap;

    /** Les longueurs des lignes de la coupe (la chirurgie d'édition
     * y vit — le modèle de coupe les PARTAGE : la fenêtre s'y pose,
     * la queue s'y décale, plus jamais le document ne se re-balaye
     * à la frappe). */
    private int[] wrapLengths = new int[0];

    /** Les indents de suite des lignes de la coupe (partagés comme
     * les longueurs). */
    private int[] wrapIndents = new int[0];

    private Metrics metrics =
            new Metrics(0.0f, 1.0f, 1.0f, 0.0f);

    /** La VERSION de la géométrie : chaque muteur
     * (texte, plis, coupe, mesures) l'incrémente — les bornes
     * mémoïsées et le préfixe des rangées y meurent. La vue y
     * défile SANS re-balayer le document : le défilement paie O(1)
     * aux bornes, O(log n) au repérage de ligne. */
    private int geometryVersion;

    /** Le nombre de rangées visibles mémoïsé (‑1 : à rebâtir). */
    private int cachedVisibleRows = -1;

    /** Le cumul des rangées par ligne (null : à rebâtir) — la
     * préparation du repérage O(log n) : rowPrefix[i] porte les
     * rangées visibles d'AVANT la ligne i. */
    private int[] rowPrefix;

    /** La borne verticale mémoïsée (NaN : à rebâtir). */
    private float cachedMaxScrollY = Float.NaN;

    /** La borne horizontale mémoïsée (NaN : à rebâtir) et la
     * largeur qui l'a servie. */
    private float cachedMaxScrollX = Float.NaN;

    private float cachedMaxScrollXWidth = Float.NaN;

    /**
     * Le modèle de la géométrie d'un document.
     *
     * @param buffer le tampon portant les offsets, jamais null
     * @param folds  le modèle des plis du document, jamais null
     */
    public LayoutModel(TextBuffer buffer, FoldModel folds) {
        if (buffer == null || folds == null) {
            throw new NullPointerException("buffer and folds must not be null");
        }
        this.buffer = buffer;
        this.folds = folds;
    }

    /**
     * Pose les mesures courantes (la vue au zoom, le test à la main).
     *
     * @param fresh les mesures, jamais null
     */
    public void metrics(Metrics fresh) {
        if (fresh == null) {
            throw new NullPointerException("metrics must not be null");
        }
        if (fresh.textTop != metrics.textTop
                || fresh.lineHeight != metrics.lineHeight
                || fresh.charWidth != metrics.charWidth
                || fresh.viewHeight != metrics.viewHeight) {
            metrics = fresh;
            invalidateGeometry();
        } else {
            metrics = fresh;
        }
    }

    /**
     * LA GÉOMÉTRIE MEURT : tout muteur du document
     * (le texte du tampon, les plis, la coupe du wrap, les mesures)
     * y réclame — les bornes mémoïsées et le préfixe des rangées
     * repartent nus, la prochaine lecture les rebâtit UNE fois.
     */
    public void invalidateGeometry() {
        geometryVersion++;
        cachedVisibleRows = -1;
        cachedMaxScrollY = Float.NaN;
        cachedMaxScrollX = Float.NaN;
        cachedMaxScrollXWidth = Float.NaN;
        rowPrefix = null;
    }

    /**
     * Reconstruit la coupe du soft wrap : les longueurs et indents
     * se lisent au tampon, les colonnes viennent de la largeur
     * visible. Une largeur nulle ou négative ÉTEINT la coupe.
     *
     * @param softWrap   vrai pour couper les lignes longues
     * @param viewWidth  la largeur visible du texte, en pixels
     */
    public void rebuildWrap(boolean softWrap, float viewWidth) {
        if (!softWrap || metrics.charWidth <= 0.0f || viewWidth <= 0.0f) {
            boolean died = wrap != null;
            wrap = null;
            if (died) {
                invalidateGeometry();
            }
            return;
        }
        int columns = (int) (viewWidth / metrics.charWidth);
        int count = buffer.getLineCount();
        int[] lengths = new int[count];
        int[] indents = new int[count];
        for (int line = 0; line < count; line++) {
            int start = buffer.getLineStart(line);
            int end = buffer.getLineEnd(line);
            lengths[line] = end - start;
            int indent = 0;
            while (start + indent < end
                    && buffer.charAt(start + indent) == ' ') {
                indent++;
            }
            indents[line] = indent;
        }
        // la chirurgie d'édition vit sur CES tableaux (le modèle les
        // partage — la fenêtre s'y pose, la queue s'y décale, plus
        // jamais le document ne se re-balaye à la frappe)
        wrapLengths = lengths;
        wrapIndents = indents;
        wrap = new SoftWrapModel(lengths, indents, columns);
        invalidateGeometry();
    }

    /**
     * LA COUPE SUIT L'ÉDITION INCRÉMENTALEMENT : la fenêtre de lignes
     * de l'édition se pose dans les tableaux partagés, la queue se
     * décale du delta de lignes — la frappe ne paie plus le document
     * (le second balayage du rebuild et ses tableaux neufs y
     * mouraient : la coupe mesurée au fil de la référence). Le
     * document ENTIER ne se re-balaye qu'aux bascules (l'ouverture,
     * la largeur, le corps) — l'édition y passe SA fenêtre.
     *
     * <p>L'appel vit APRÈS l'édition du tampon (la fenêtre se lit
     * neuve) ; la coupe morte ({@code wrap == null}) ne s'y
     * maintient pas — la bascule la rallume par un rebuild
     * complet.</p>
     *
     * @param windowLengths la longueur des lignes de la fenêtre neuve
     * @param windowIndents l'indent de suite des lignes de la fenêtre
     * @param firstLine     la première ligne de la fenêtre
     * @param windowLines   le compte de lignes NEUVES de la fenêtre
     * @param destroyed     le compte de lignes ANCIENNES détruites
     */
    public void updateForEdit(int[] windowLengths, int[] windowIndents,
            int firstLine, int windowLines, int destroyed) {
        if (wrap == null) {
            return;
        }
        int newCount = buffer.getLineCount();
        int oldCount = newCount + destroyed - windowLines;
        int oldWindowEnd = firstLine + destroyed;
        int newWindowEnd = firstLine + windowLines;
        int tailLines = oldCount - oldWindowEnd;
        if (wrapLengths.length < newCount) {
            // la capacité pousse (le double, l'amorti) : la coupe se
            // REBRANCHE aux tableaux neufs (elle tenait les anciens)
            int capacity = Math.max(newCount, wrapLengths.length * 2);
            int[] freshLengths = new int[capacity];
            int[] freshIndents = new int[capacity];
            System.arraycopy(wrapLengths, 0, freshLengths, 0, firstLine);
            System.arraycopy(wrapIndents, 0, freshIndents, 0, firstLine);
            if (tailLines > 0) {
                System.arraycopy(wrapLengths, oldWindowEnd,
                        freshLengths, newWindowEnd, tailLines);
                System.arraycopy(wrapIndents, oldWindowEnd,
                        freshIndents, newWindowEnd, tailLines);
            }
            wrapLengths = freshLengths;
            wrapIndents = freshIndents;
            wrap.rebind(wrapLengths, wrapIndents);
        } else if (tailLines > 0) {
            System.arraycopy(wrapLengths, oldWindowEnd,
                    wrapLengths, newWindowEnd, tailLines);
            System.arraycopy(wrapIndents, oldWindowEnd,
                    wrapIndents, newWindowEnd, tailLines);
        }
        if (newCount < oldCount) {
            // la queue rendue vide se tait (isWrapped n'y lirait plus
            // une ligne disparue)
            java.util.Arrays.fill(wrapLengths, newCount, oldCount, 0);
            java.util.Arrays.fill(wrapIndents, newCount, oldCount, 0);
        }
        System.arraycopy(windowLengths, 0, wrapLengths, firstLine, windowLines);
        System.arraycopy(windowIndents, 0, wrapIndents, firstLine, windowLines);
        invalidateGeometry();
    }

    /**
     * Le nombre de RANGÉES visibles : les lignes cachées n'y
     * comptent pas, les lignes coupées y comptent leurs rangées.
     *
     * <p>Le compte vit MÉMOÏSÉ par version de
     * géométrie — le défilement ne re-balaye plus le document à
     * chaque trame (le balayage complet restait le prix de CHAQUE
     * ACTION_MOVE — la cause première des lags du terrain).</p>
     *
     * @return le nombre de rangées affichables
     */
    public int visibleRowCount() {
        if (cachedVisibleRows >= 0) {
            return cachedVisibleRows;
        }
        ensureRowPrefix();
        return cachedVisibleRows;
    }

    /**
     * Le nombre de rangées d'une ligne (1 sans coupe).
     *
     * @param line l'indice de la ligne
     * @return ses rangées, au moins 1
     */
    public int rowsOf(int line) {
        if (wrap == null) {
            return 1;
        }
        return wrap.rowsOf(line);
    }

    /**
     * L'INDICE VISUEL d'une ligne : les rangées des lignes visibles
     * d'avant se comptent (une ligne cachée vaut l'indice de la
     * visible qui la suit — la règle du modèle des plis reprise au
     * rang près).
     *
     * @param line l'indice de la ligne
     * @return son indice visuel (rangée d'ouverture)
     */
    public int visibleIndexOf(int line) {
        if (wrap == null) {
            return folds.visibleIndexOf(line);
        }
        ensureRowPrefix();
        return rowPrefix[line];
    }

    /**
     * La LIGNE d'un indice visuel : la dernière ligne dont l'indice
     * visible la précède ou l'égale.
     *
     * <p>La coupe du wrap vit au préfixe des
     * rangées — la recherche y est BINAIRE (la boucle depuis la
     * ligne 0 restait le prix de CHAQUE trame sous wrap — le
     * terrain des lags au défilement).</p>
     *
     * @param index l'indice visuel (rangée)
     * @return la ligne qui y commence ou la survit
     */
    public int lineOfVisibleIndex(int index) {
        if (wrap == null) {
            return folds.lineOfVisibleIndex(index, buffer.getLineCount());
        }
        ensureRowPrefix();
        int count = buffer.getLineCount();
        if (index < 0) {
            return 0;
        }
        // la première ligne dont le cumul APRÈS elle dépasse
        // l'indice — une cachée ne compte pas, la recherche y passe
        int low = 0;
        int high = count - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (rowPrefix[mid + 1] <= index) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        // low peut être caché (son cumul ne bouge pas) : la première
        // visible qui suit — le miroir de la boucle d'origine
        while (low < count - 1 && folds.isHidden(low)) {
            low++;
        }
        return low;
    }

    /**
     * Le préfixe des rangées se bâtit s'il est mort : une passe
     * O(n) PAR VERSION de géométrie (le texte, les plis, la coupe,
     * les mesures) — le repérage suivant y vit en O(1)/O(log n).
     */
    private void ensureRowPrefix() {
        if (rowPrefix != null && rowPrefix.length == buffer.getLineCount() + 1) {
            return;
        }
        int count = buffer.getLineCount();
        int[] prefix = new int[count + 1];
        for (int line = 0; line < count; line++) {
            prefix[line + 1] = prefix[line]
                    + (folds.isHidden(line) ? 0 : rowsOf(line));
        }
        rowPrefix = prefix;
        cachedVisibleRows = prefix[count];
    }

    /**
     * Le bord HAUT d'une ligne, défilement exclus : la rangée
     * d'ouverture fois l'interligne, posée depuis le bord haut du
     * texte.
     *
     * @param line l'indice de la ligne
     * @return son bord haut, en pixels hors défilement
     */
    public float lineTop(int line) {
        return metrics.textTop + visibleIndexOf(line) * metrics.lineHeight;
    }

    /**
     * Le défilement VERTICAL maximal : le contenu moins la hauteur
     * visible, jamais négatif (un document court ne défile pas).
     *
     * @return la borne du défilement vertical, en pixels
     */
    public float maxScrollY() {
        if (!Float.isNaN(cachedMaxScrollY)) {
            return cachedMaxScrollY;
        }
        float content = metrics.textTop
                + visibleRowCount() * metrics.lineHeight;
        cachedMaxScrollY = Math.max(0.0f, content - metrics.viewHeight);
        return cachedMaxScrollY;
    }

    /**
     * Le défilement HORIZONTAL maximal : la plus large ligne du
     * document moins la largeur visible — NUL au soft wrap (les
     * lignes y coupent, rien ne dépasse, le plancher reste zéro).
     *
     * @param viewWidth la largeur visible du texte, en pixels
     * @return la borne du défilement horizontal, en pixels
     */
    public float maxScrollX(float viewWidth) {
        if (wrap != null) {
            return 0.0f;
        }
        if (!Float.isNaN(cachedMaxScrollX)
                && cachedMaxScrollXWidth == viewWidth) {
            return cachedMaxScrollX;
        }
        float widest = 0.0f;
        int count = buffer.getLineCount();
        for (int line = 0; line < count; line++) {
            float width = (buffer.getLineEnd(line)
                    - buffer.getLineStart(line)) * metrics.charWidth;
            widest = Math.max(widest, width);
        }
        cachedMaxScrollX = Math.max(0.0f, widest - viewWidth);
        cachedMaxScrollXWidth = viewWidth;
        return cachedMaxScrollX;
    }

    /**
     * Le défilement qui RÉVÈLE une ligne entière : le bord haut de
     * la ligne vu du défilement courant, ramené dans la fenêtre (la
     * première ligne visible y tombe ENTIÈRE — jamais au milieu
     * d'une coupée).
     *
     * @param line    l'indice de la ligne à révéler
     * @param scrollY le défilement vertical courant, en pixels
     * @return le défilement corrigé, borné à {@link #maxScrollY()}
     */
    public float revealLine(int line, float scrollY) {
        return revealLine(line, scrollY, 0.0f);
    }

    /**
     * Le défilement qui révèle une ligne entière, AU-DESSOUS d'une
     * marge haute (la bande des en-têtes épinglés y vit : le caret
     * et les sauts n'atterrissent plus SOUS la bande — S4 du
     * rapport des en-têtes épinglés). La marge ne joue qu'en haut :
     * la ligne remonte jusqu'à la marge, jamais au-dessus.
     *
     * @param line    l'indice de la ligne à révéler
     * @param scrollY le défilement vertical courant, en pixels
     * @param topMargin la marge haute à respecter, en pixels
     * @return le défilement corrigé, borné à {@link #maxScrollY()}
     */
    public float revealLine(int line, float scrollY, float topMargin) {
        return revealLine(line, scrollY, topMargin, 0.0f);
    }

    /**
     * Le défilement qui révèle une ligne entière, entre une marge
     * haute et une marge BASSE (la leçon de la référence — son
     * « bring the caret into view » : la ligne révélée au bord bas y
     * garde UNE RANGÉE d'air sous elle, le saut de ligne qui vient
     * d'y naître ne colle pas au bord de l'écran). La marge basse ne
     * joue qu'en bas : la ligne descend jusqu'à la marge, jamais au-delà.
     *
     * @param line        l'indice de la ligne à révéler
     * @param scrollY     le défilement vertical courant, en pixels
     * @param topMargin   la marge haute à respecter, en pixels
     * @param bottomMargin la marge basse à respecter, en pixels
     * @return le défilement corrigé, borné à {@link #maxScrollY()}
     */
    public float revealLine(int line, float scrollY, float topMargin,
            float bottomMargin) {
        if (metrics.viewHeight <= 0.0f) {
            // la vue n'est pas disposée (hauteur nulle, l'ouverture
            // d'un document y précède le premier layout) : RIEN ne se
            // révèle — le défilement demeure, le premier layout y
            // passera (l'avant y forgeait un défilement absurde : la
            // ligne zéro « sortait » d'une fenêtre de hauteur nulle)
            return scrollY;
        }
        float top = lineTop(line) - scrollY;
        float bottom = top + rowsOf(line) * metrics.lineHeight;
        float fixed = scrollY;
        if (top < topMargin) {
            fixed = scrollY + top - topMargin;
        } else if (bottom > metrics.viewHeight - bottomMargin) {
            fixed = scrollY + bottom - metrics.viewHeight + bottomMargin;
        }
        return clamp(fixed, 0.0f, maxScrollY());
    }

    /**
     * La LIGNE du doigt : l'indice visuel sous l'ordonnée, borné à
     * la dernière ligne (le doigt sous le texte y tombe).
     *
     * @param y       l'ordonnée du doigt, défilement déduit, px
     * @param maxHeight la hauteur où le doigt se borne (la vue)
     * @return la ligne visée
     */
    public int lineAt(float y, float maxHeight) {
        if (metrics.lineHeight <= 0.0f) {
            return buffer.getLineCount() - 1;
        }
        int index = (int) (y / metrics.lineHeight);
        if (index < 0) {
            return lineOfVisibleIndex(0);
        }
        return lineOfVisibleIndex(
                Math.min(index, visibleRowCount() - 1));
    }

    /**
     * La COLONNE du doigt : l'abscisse en colonnes, bornée à la
     * fin de la ligne visée (le doigt à droite du texte n'y sort
     * pas — l'offset reste DANS la ligne).
     *
     * @param x    l'abscisse du doigt, défilement déduit, px
     * @param line la ligne visée
     * @return la colonne, entre 0 et la longueur de la ligne
     */
    public int columnAt(float x, int line) {
        if (metrics.charWidth <= 0.0f) {
            return 0;
        }
        int column = (int) (x / metrics.charWidth);
        int length = buffer.getLineEnd(line) - buffer.getLineStart(line);
        return Math.max(0, Math.min(column, length));
    }

    /** La borne d'une valeur, aux murs donnés. */
    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(value, max));
    }
}
