package jo.pigma.editor.internal.render;

import android.graphics.Canvas;

import jo.pigma.editor.changes.LineChange;
import jo.pigma.editor.folding.FoldBounds;
import jo.pigma.editor.gutter.Gutter;
import jo.pigma.editor.gutter.GutterColumns;

/**
 * LE PEINTRE DE LA GOUTTIÈRE : le panneau flottant (le fond
 * translucide, l'ombre d'élévation), les numéros de ligne, le glyphe
 * de chaque ligne (point d'arrêt, ampoule, erreur, avertissement,
 * aperçu, essai, information — la vue dit le glyphe, le peintre le
 * pose), le marqueur de pli (le replié porte son carré au plus,
 * l'ouvert son chevron haut et son filet jusqu'à la fermeture) et
 * les barres de changement (le vert de l'ajouté, l'ambre du
 * modifié, le chevron rouge de la suppression à la frontière).
 *
 * <p>Le peintre ne détient AUCUN état : la gouttière et ses colonnes
 * vivent chez l'hôte, les mesures (la ligne de base, la hauteur
 * d'une ligne, les métriques de police) s'y lisent au moment de
 * peindre.</p>
 */
public final class GutterPainter {

    /** La vue hôte (l'état et les mesures y vivent). */
    private final Host host;

    /**
     * Un peintre neuf.
     *
     * @param host la vue hôte
     */
    public GutterPainter(Host host) {
        this.host = host;
    }

    /**
     * Peint la gouttière : le panneau d'abord (le fond translucide et
     * l'ombre d'élévation — la gouttière flotte au-dessus du texte),
     * puis chaque ligne visible (le numéro, le glyphe, le marqueur
     * de pli), puis les barres de changement par-dessus la colonne.
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawGutter(Canvas canvas, int first, int last, int count) {
        Gutter gutter = host.gutter();
        GutterColumns columns = host.columns();
        float markerCx = columns.iconsCenter();
        // le panneau d'abord : le fond translucide et l'ombre
        // d'élévation (la gouttière flotte au-dessus du texte — les
        // numéros et marqueurs s'y dessinent dessus)
        gutter.drawPanel(canvas, 0.0f, host.viewHeight(),
                host.paddingLeft() - host.dp(8));
        int caretLine = host.caretLine();
        for (int line = first; line <= last && line < count; line++) {
            if (host.isHidden(line)) {
                continue;
            }
            if (host.lineNumbersEnabled()) {
                gutter.drawNumber(canvas, line, host.lineBaseline(line),
                        columns.numbersRight());
            }
            float cy = host.lineBaseline(line)
                    + (host.fontTop() + host.fontBottom()) / 2.0f;
            // UN GLYPHE PAR LIGNE dans la colonne délimitée des
            // icônes : la discipline de l'éditeur de référence — sa
            // gouttière n'y tient qu'un glyphe, les empilements
            // d'hier s'y recouvraient (le dernier dessiné cachait
            // les autres). La priorité vit au glyphe
            int glyph = host.gutterGlyph(line, caretLine);
            if (glyph != 0) {
                gutter.drawMarker(canvas, glyph, markerCx, cy);
            }
            // LE MARQUEUR DE PLI DE LA GOUTTIÈRE (le retour de
            // terrain : il vivait dans drawStructure, DANS la
            // translation du corps — il défilait avec le texte) : le
            // replié porte son carré au plus, l'ouvert son chevron
            // haut et son filet — posé au panneau, hors défilement
            if (host.foldBounds().foldStartsAt(line)) {
                drawFoldMarker(canvas, line, host.folds().isFolded(line));
            }
        }
        // LES BARRES DE CHANGEMENT par-dessus la colonne : l'interstice
        // qui leur est réservé les porte, la hauteur suit la mise en
        // page VISIBLE (les plis compactent)
        drawChangeStripes(canvas, count);
    }

    /**
     * Peint le marqueur de pli d'une ligne d'en-tête : le replié
     * porte son carré au plus à la ligne d'ouverture ; l'ouvert
     * porte son chevron haut et son filet vertical pointillé
     * jusqu'à la fermeture (le chevron de l'ouverture vit seul —
     * celui de la fermante doublait l'information).
     *
     * @param canvas   le canevas de la trame
     * @param line     la ligne d'en-tête du pli
     * @param isFolded vrai si le pli est replié
     */
    private void drawFoldMarker(Canvas canvas, int line, boolean isFolded) {
        Gutter gutter = host.gutter();
        // LES CHEVRONS DANS LE PANNEAU DE LA GOUTTIÈRE à la référence
        // (EditorGutterComponentImpl y dessine ses chevrons dans la
        // COLONNE DES PLIS — APRÈS les numéros, DANS le panneau,
        // jamais dans le corps du texte) : le pli REPLIÉ porte son
        // carré au plus à la ligne d'ouverture ; le pli OUVERT porte
        // DEUX chevrons — haut à l'ouverture, bas à la fermeture —
        // joints par le filet vertical pointillé
        float baseline = host.lineBaseline(line);
        float mid = baseline + (host.fontTop() + host.fontBottom()) / 2.0f;
        // LA COLONNE DES PLIS (la géométrie délimitée porte son
        // centre : l'ancre à 16 dp du filet — le retour du terrain
        // avait porté le carré de 12 dp DANS le panneau, à deux dp du
        // filet) : le centre suit le filet, la mise en page sans
        // numéros resserre la gouttière et le chevron y suit
        float cx = host.columns().foldCenter(host.lineNumbersEnabled());
        if (isFolded) {
            gutter.drawFoldAnchor(canvas, Gutter.FOLD_COLLAPSED, cx, mid);
            return;
        }
        // le pli ouvert : les bornes hautes et basses, le filet entre
        int endLine = host.foldBounds().foldEndLine(line);
        if (endLine < 0) {
            gutter.drawFoldAnchor(canvas, Gutter.FOLD_COLLAPSED, cx, mid);
            return;
        }
        // LE CHEVRON DE L'OUVERTURE VIT (le retour de terrain
        // l'avait tué AVEC celui de la fermeture : le pli
        // ouvert ne portait plus AUCUNE icône — l'utilisateur ne voyait
        // plus où plier) : le « moins » dirigé vers le bas naît à la
        // ligne d'ouverture, SEUL — la ligne de l'accolade fermante ne
        // porte toujours rien (le chevron bas doublait l'information)
        gutter.drawFoldAnchor(canvas, Gutter.FOLD_EXPANDED_TOP, cx, mid);
        // LE PLI OUVERT NE MARQUE QUE SA NAISSANCE (le retour du
        // terrain : le chevron de la ligne fermante doublait
        // l'information et surchargeait le bord) : la BORNE BASSE et
        // son filet portent l'étendue, rien ne se dessine à la ligne
        // de l'accolade fermante
        if (endLine < host.lineCount() && !host.isHidden(endLine)) {
            float endBaseline = host.lineBaseline(endLine);
            float endMid = endBaseline
                    + (host.fontTop() + host.fontBottom()) / 2.0f;
            gutter.drawFoldLine(canvas, cx, mid + host.dp(6),
                    endMid - host.dp(6));
        } else {
            // la borne basse cachée (pli dans le pli) : le filet va
            // jusqu'au bas de la fenêtre visible
            gutter.drawFoldLine(canvas, cx, mid + host.dp(6),
                    host.viewHeight());
        }
    }

    /**
     * Peint les barres de changement de la gouttière : chaque
     * étirement peint sa barre dans l'interstice qui lui est réservé
     * — le vert de l'ajouté, l'ambre du modifié, de la première à la
     * dernière ligne VISIBLE de l'étirement ; le chevron rouge de la
     * suppression vit à la FRONTIÈRE (là où vivaient les lignes
     * parties : au-dessus de la ligne qui suit, sous la dernière
     * ligne en fin de document). Un étirement qui naît caché (replié)
     * ne se peint pas : la référence ne se lit pas à travers un pli.
     *
     * @param canvas le canevas de la trame
     * @param count  le nombre de lignes du document
     */
    private void drawChangeStripes(Canvas canvas, int count) {
        if (host.changeStretches().isEmpty() || count <= 0) {
            return;
        }
        Gutter gutter = host.gutter();
        float cx = host.columns().stripeCenter(host.lineNumbersEnabled());
        // LE DÉFILEMENT : les barres vivent dans le repère des lignes,
        // pas dans celui de l'écran — sans lui la barre restait clouée
        // à l'écran et glissait par rapport au texte au pincement (le
        // zoom ajuste le défilement pour garder le point focal)
        float scroll = host.scrollY();
        for (LineChange change : host.changeStretches()) {
            if (change.newStart() >= count
                    && change.kind() != LineChange.Kind.DELETED) {
                continue;
            }
            if (change.newStart() < count && host.isHidden(change.newStart())) {
                // la naissance de l'étirement vit sous un pli : la
                // barre ne se devine pas, elle se montre ou se tait
                continue;
            }
            if (change.kind() == LineChange.Kind.DELETED) {
                // la FRONTIÈRE : le haut de la ligne qui suit la
                // disparition, le bas du document si la fin y passait
                float boundary = change.newStart() >= count
                        ? host.paddingTop()
                                + (host.visibleIndexOf(count - 1) + 1)
                                * host.lineHeight() - scroll
                        : host.paddingTop()
                                + host.visibleIndexOf(change.newStart())
                                * host.lineHeight() - scroll;
                gutter.drawChangeStripe(canvas, Gutter.CHANGE_DELETED, cx,
                        boundary - host.lineHeight() * 0.3f,
                        boundary + host.lineHeight() * 0.3f);
                continue;
            }
            int lastLine = Math.min(change.newEnd() - 1, count - 1);
            float top = host.paddingTop()
                    + host.visibleIndexOf(change.newStart()) * host.lineHeight()
                    - scroll;
            float bottom = host.paddingTop()
                    + (host.visibleIndexOf(lastLine) + 1) * host.lineHeight()
                    - scroll;
            if (bottom <= top || bottom < 0.0f || top > host.viewHeight()) {
                continue;
            }
            gutter.drawChangeStripe(canvas,
                    change.kind() == LineChange.Kind.ADDED
                            ? Gutter.CHANGE_ADDED : Gutter.CHANGE_MODIFIED,
                    cx, top, bottom);
        }
    }

    /** La vue hôte du peintre de la gouttière. */
    public interface Host {

        /** La gouttière (le panneau, les numéros, les marqueurs). */
        Gutter gutter();

        /** Les colonnes délimitées de la gouttière. */
        GutterColumns columns();

        /** Les bornes composées des plis. */
        FoldBounds foldBounds();

        /** L'état replié des plis. */
        jo.pigma.editor.folding.FoldModel folds();

        /** Les étirements de changement (les barres). */
        java.util.List<LineChange> changeStretches();

        /** Le glyphe d'une ligne (0 : aucun — la vue décide). */
        int gutterGlyph(int line, int caretLine);

        /** La ligne du curseur. */
        int caretLine();

        /** Le nombre de lignes du document. */
        int lineCount();

        /** La ligne est-elle cachée par un pli. */
        boolean isHidden(int line);

        /** L'indice visible d'une ligne (les plis compactent). */
        int visibleIndexOf(int line);

        /** Les numéros de ligne se dessinent-ils. */
        boolean lineNumbersEnabled();

        /** La ligne de base d'une ligne visible. */
        float lineBaseline(int line);

        /** La hauteur d'une ligne. */
        float lineHeight();

        /** Le haut de la police. */
        float fontTop();

        /** Le bas de la police. */
        float fontBottom();

        /** La hauteur de la vue. */
        float viewHeight();

        /** Le défilement vertical (px) — les barres de changement le soustraient. */
        float scrollY();

        /** Le padding interne haut. */
        float paddingTop();

        /** Le padding interne gauche. */
        float paddingLeft();

        /** La conversion dp → px. */
        float dp(int value);
    }
}
