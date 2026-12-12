package jo.pigma.editor.internal.render;

import java.util.List;

import android.graphics.Canvas;

import jo.pigma.analysis.SemanticAnnotation;
import jo.pigma.analysis.SemanticDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.EditorThemes;
import jo.pigma.editor.internal.diag.FrameOdometer;
import jo.pigma.editor.render.LinePlan;
import jo.pigma.lsp.LspInlayHint;
import jo.pigma.lsp.LspSemanticToken;
import jo.pigma.syntax.Scope;
import jo.pigma.syntax.SyntaxDocument;
import jo.pigma.syntax.SyntaxTheme;

/**
 * LE PEINTRE DU CORPS DU TEXTE : les jetons d'une ligne (le plan cuit
 * pris au cache des plans de l'odomètre), les chips de couleur des
 * littéraux, les ligatures d'opérateurs, la ligne coupée du soft wrap
 * (chaque rangée rend sa tranche), le placeholder du pli replié,
 * l'indice du serveur au bout de la ligne, le souligné de composition
 * — et LA CUISSON DU PLAN elle-même : la fusion des couches
 * (L3 les annotations de l'atelier, L4 les jetons du serveur) s'y
 * paie par cuisson, jamais par trame.
 *
 * <p>Le peintre détient le pinceau des indices du serveur et le
 * cache des fenêtres de texte (chips et ligatures y relisent la
 * ligne sans la recopier) ; l'état (le tampon, les documents, les
 * jetons du serveur, la composition) vit chez l'hôte et s'y lit au
 * moment de peindre. Le dessin des jetons se fait par le
 * {@code Painter} du texte, le plan par l'odomètre des trames.</p>
 */
public final class TextBodyPainter {

    /** Colonnes au-delà desquelles le dessin d'une ligne s'arrête. */
    private static final int MAX_DRAWN_COLUMNS = 10_000;

    /** La vue hôte (l'état et les mesures y vivent). */
    private final Host host;

    /** Le peintre du texte (jetons, chips, ligatures, placeholder). */
    private final Painter painter;

    /** L'odomètre des trames (le cache des plans y vit). */
    private final FrameOdometer odometer;

    /**
     * L'encre des indices du serveur (l'étiquette au bout de la ligne
     * — le texte n'en bouge pas, l'encre secondaire la dessine).
     */
    private final android.graphics.Paint inlayPaint =
            new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    /** La fenêtre de texte d'une ligne (le cache des chips/ligatures). */
    private CharSequence[] windowTexts = new CharSequence[0];

    /** La révision du cache des fenêtres (-1 : aucune). */
    private int windowTextRevision = -1;

    /**
     * Un peintre du corps neuf, câblé au texte et à l'odomètre.
     *
     * @param host     la vue hôte
     * @param painter  le peintre du texte (jetons et placeholder)
     * @param odometer l'odomètre des trames (le cache des plans)
     */
    public TextBodyPainter(Host host, Painter painter,
            FrameOdometer odometer) {
        this.host = host;
        this.painter = painter;
        this.odometer = odometer;
        inlayPaint.setColor(0xFF8A8A93);
    }

    /**
     * L'état du corps, lu au moment de peindre.
     */
    public interface Host {

        /**
         * Le tampon du texte.
         *
         * @return le tampon, jamais {@code null}
         */
        TextBuffer buffer();

        /**
         * Le document de coloration (L1 : les jetons par ligne).
         *
         * @return le document, jamais {@code null}
         */
        SyntaxDocument syntaxDocument();

        /**
         * Le document sémantique (L3 : les annotations).
         *
         * @return le document, null hors ouverture
         */
        SemanticDocument semanticDocument();

        /**
         * Les jetons sémantiques du serveur (L4).
         *
         * @return les jetons, jamais {@code null} (vide : aucun)
         */
        List<LspSemanticToken> serverSemantics();

        /**
         * Les lignes couvertes par les jetons du serveur.
         *
         * @return l'ensemble des lignes servies
         */
        java.util.BitSet servedLines();

        /**
         * Les indices du serveur au bout des lignes.
         *
         * @return les indices, jamais {@code null} (vide : aucun)
         */
        List<LspInlayHint> inlayHints();

        /**
         * Le thème courant (les couleurs résolues).
         *
         * @return le thème, jamais {@code null}
         */
        SyntaxTheme theme();

        /**
         * Le début de la région de composition du clavier.
         *
         * @return l'offset de début, -1 sans composition
         */
        int composingStart();

        /**
         * La fin de la région de composition du clavier.
         *
         * @return l'offset de fin (exclu)
         */
        int composingEnd();

        /**
         * La largeur d'une colonne.
         *
         * @return la largeur en pixels
         */
        float charWidth();

        /**
         * La hauteur d'une ligne.
         *
         * @return la hauteur en pixels
         */
        float lineHeight();

        /**
         * La marge interne gauche.
         *
         * @return la marge en pixels
         */
        float paddingLeft();

        /**
         * La marge interne droite.
         *
         * @return la marge en pixels
         */
        float paddingRight();

        /**
         * La largeur de la vue.
         *
         * @return la largeur en pixels
         */
        int viewWidth();

        /**
         * La conversion des device pixels.
         *
         * @param units les unités à convertir
         * @return les pixels
         */
        float dp(int units);

        /**
         * La première colonne de la rangée du soft wrap.
         *
         * @param line la ligne coupée
         * @param row  la rangée (1 la première suite)
         * @return la colonne de début, 0 sans coupe
         */
        int wrapRowStartColumn(int line, int row);

        /**
         * La ligne de fin d'un pli.
         *
         * @param line la ligne d'en-tête du pli
         * @return l'indice de la ligne fermante
         */
        int foldEndLine(int line);
    }

    /**
     * La taille du texte du corps change : l'indice du serveur suit
     * (l'étiquette vit à la taille du texte, un peu plus petite).
     *
     * @param textPx la taille du texte en pixels
     */
    public void applyInlayTextSize(float textPx) {
        inlayPaint.setTextSize(textPx * 0.85f);
    }

    /**
     * Les jetons d'une ligne : le plan pris au cache (l'odomètre en
     * tient la montre — le moteur y compte son temps), le dessin par
     * le peintre du texte, les ligatures par-dessus.
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne
     * @param start    l'offset de début de la ligne
     * @param drawEnd  la coupe du pli (offset de fin révélée)
     * @param baseline la ligne de base du texte
     */
    public void drawTokens(Canvas canvas, int line, int start, int drawEnd,
            float baseline) {
        long engineBegin = System.nanoTime();
        SyntaxDocument.LineTokens entry = host.syntaxDocument().lineTokens(line);
        odometer.addEngineNanos(System.nanoTime() - engineBegin);
        int lineEnd = host.buffer().getLineEnd(line);
        LinePlan plan = odometer.frame(line, entry, fusionLabel(line),
                () -> host.buffer().getText(start, lineEnd), this::bakeLine);
        // LA COUPE DU PLI S'APPLIQUE VRAIMENT (le retour de terrain
        // sur les plis : les segments au-delà de l'ouvrant ne se
        // dessinent pas, celui qui l'englobe se tranche) — le peintre
        // y peint la coupe, la vue tranche la fenêtre
        int reveal = Math.min(drawEnd, lineEnd);
        painter.drawTokens(canvas, plan, reveal - start,
                host.paddingLeft(), baseline);
        // LES LIGATURES (la leçon de la référence : FiraCode y fond
        // les paires d'opérateurs en UN glyphe) par-dessus le plan
        drawLigatures(canvas, line, reveal, baseline);
    }

    /**
     * Le plan cuit d'une ligne prise au cache (le blame en ligne y
     * lit ses segments — le dessin du récit se fait hors trame).
     *
     * @param line      l'indice de la ligne
     * @param start     l'offset de début de la fenêtre
     * @param end       l'offset de fin de la fenêtre
     * @return le plan de rendu, jamais {@code null}
     */
    public LinePlan planOf(int line, int start, int end) {
        return odometer.frame(line, host.syntaxDocument().lineTokens(line),
                fusionLabel(line),
                () -> host.buffer().getText(start, end), this::bakeLine);
    }

    /**
     * La tranche de jetons d'une rangée du soft wrap : le plan de la
     * ligne entière sert de source, la rangée y dessine SES colonnes.
     *
     * @param canvas     le canevas de la trame
     * @param line       l'indice de la ligne
     * @param start      l'offset de début de la ligne
     * @param fromCol    la première colonne de la rangée
     * @param toCol      la borne de colonne (exclue)
     * @param baseline   la ligne de base de la rangée
     * @param indentCols l'indent de la suite (0 la première rangée)
     */
    private void drawTokenRange(Canvas canvas, int line, int start,
            int fromCol, int toCol, float baseline, int indentCols) {
        long engineBegin = System.nanoTime();
        SyntaxDocument.LineTokens entry = host.syntaxDocument().lineTokens(line);
        odometer.addEngineNanos(System.nanoTime() - engineBegin);
        int lineEnd = host.buffer().getLineEnd(line);
        LinePlan plan = odometer.frame(line, entry, fusionLabel(line),
                () -> host.buffer().getText(start, lineEnd), this::bakeLine);
        painter.drawTokenRange(canvas, plan, fromCol, toCol,
                host.paddingLeft() + indentCols * host.charWidth(), baseline);
    }

    /**
     * La ligne coupée du soft wrap : chaque RANGÉE rend sa tranche à
     * SA ligne visuelle (la baseline avance d'un interligne par
     * rangée), la suite s'indente au premier caractère non blanc de la
     * ligne (la leçon de la référence — la continuité visuelle du
     * bloc s'y lit). Le plan cuit de la ligne entière sert de source :
     * chaque rangée y dessine SES colonnes.
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne
     * @param start    l'offset de début de la ligne
     * @param end      l'offset de fin révélée (la coupe du pli)
     * @param baseline la ligne de base de la première rangée
     * @param rows     le nombre de rangées visuelles
     */
    public void drawWrappedLine(Canvas canvas, int line, int start, int end,
            float baseline, int rows) {
        int wrapCols = host.wrapRowStartColumn(line, 1) > 0
                ? host.wrapRowStartColumn(line, 1) : 40;
        // l'indent de suite : le premier non-blanc de la ligne
        int indent = 0;
        while (start + indent < end
                && host.buffer().charAt(start + indent) == ' ') {
            indent++;
        }
        int columns = (int) ((host.viewWidth() - host.paddingLeft()
                - host.paddingRight()) / host.charWidth());
        int step = Math.max(8, columns - indent);
        for (int row = 0; row < rows; row++) {
            int fromCol = row == 0 ? 0 : wrapCols + (row - 1) * step;
            // la première rangée se borne à la coupe du pli aussi (un
            // en-tête replié coupé avant sa largeur de rangée n'en
            // montre pas plus : le placeholder y remplace la suite)
            int toCol = row == 0 ? Math.min(wrapCols, end - start)
                    : Math.min(end - start, wrapCols + row * step);
            if (fromCol >= end - start) {
                break;
            }
            float rowBaseline = baseline + row * host.lineHeight();
            // la suite s'indente : ses colonnes se décalent de
            // l'indent (la première rangée demeure au bord)
            drawTokenRange(canvas, line, start, fromCol, toCol, rowBaseline,
                    row == 0 ? 0 : indent);
        }
    }

    /**
     * Les CHIPS DE COULEUR (la leçon de la référence : son éditeur y
     * encadre chaque littéral hexadécimal DE SA PROPRE COULEUR —
     * #efe vit dans un encadré #efe) : la passe relit la ligne au
     * tampon, chaque littéral #RGB/#RGBA/#RRGGBB/#RRGGBBAA porte un
     * rectangle arrondi rempli de sa couleur, liseré discret — le
     * double-tap sur le littéral ouvre le sélecteur.
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne
     * @param drawEnd  la coupe du pli (offset de fin révélée)
     * @param baseline la ligne de base du texte
     */
    public void drawColorChips(Canvas canvas, int line, int drawEnd,
            float baseline) {
        int lineStart = host.buffer().getLineStart(line);
        int lineEnd = host.buffer().getLineEnd(line);
        // la coupe du pli borne la fenêtre : les chips au-delà de
        // l'ouvrant ne vivent plus (le placeholder y naît)
        int window = Math.min(Math.min(lineEnd, drawEnd) - lineStart, 512);
        CharSequence text = lineWindow(line);
        painter.drawColorChips(canvas, text, window, host.paddingLeft(),
                baseline);
    }

    /**
     * Les LIGATURES d'opérateurs dessinées (la leçon de la
     * référence : FiraCode y fond les paires d'opérateurs en UN
     * glyphe) — la vue tranche la fenêtre de la ligne (la coupe du
     * pli borne), le peintre y peint les glyphes unifiés.
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne
     * @param reveal   l'offset de fin révélée (la coupe du pli)
     * @param baseline la ligne de base du texte
     */
    private void drawLigatures(Canvas canvas, int line, int reveal,
            float baseline) {
        int lineStart = host.buffer().getLineStart(line);
        int lineEnd = host.buffer().getLineEnd(line);
        // la coupe du pli borne la fenêtre : les ligatures au-delà de
        // l'ouvrant ne vivent plus (le placeholder y naît)
        int window = Math.min(Math.min(lineEnd, reveal) - lineStart, 512);
        CharSequence text = lineWindow(line);
        painter.drawLigatures(canvas, text, window, host.paddingLeft(),
                baseline);
    }

    /**
     * La fenêtre de texte d'une ligne (512 colonnes au plus, cachée
     * par révision : les chips et les ligatures y relisent la ligne
     * sans la recopier à chaque trame).
     *
     * @param line l'indice de la ligne
     * @return la fenêtre de texte, jamais {@code null}
     */
    private CharSequence lineWindow(int line) {
        int revision = host.buffer().getRevision();
        int count = host.buffer().getLineCount();
        if (windowTextRevision != revision || windowTexts.length < count) {
            windowTexts = new CharSequence[count];
            windowTextRevision = revision;
        }
        CharSequence cached = windowTexts[line];
        if (cached == null) {
            int start = host.buffer().getLineStart(line);
            int length = Math.min(
                    host.buffer().getLineEnd(line) - start, 512);
            cached = host.buffer().getText(start, start + length);
            windowTexts[line] = cached;
        }
        return cached;
    }

    /**
     * Le placeholder du pli replié : la nature du pli se lit à son
     * ouvrant — « {…} » pour un bloc, « (…) » pour un groupe, « […] »
     * pour un tableau, « … » seul quand l'en-tête n'ouvre rien (les
     * imports). L'ouvrant déjà présent dans l'en-tête ne se répète
     * pas : le placeholder naît SUR lui (le bug d'usage B5 : le
     * dessin d'avant posait « {...} » après un en-tête finissant par
     * « { » — l'écran montrait « method {{...} ») ; l'en-tête sans
     * ouvrant s'affiche entier et le placeholder suit SA FIN (jamais
     * la colonne −1 — il vivait dans la gouttière avant le retour de
     * terrain).
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne d'en-tête
     * @param baseline la ligne de base du texte
     */
    public void drawFoldPlaceholder(Canvas canvas, int line, float baseline) {
        String head = host.buffer().getText(
                host.buffer().getLineStart(line),
                host.buffer().getLineEnd(line));
        String placeholder = foldPlaceholderText(line, head);
        // LA COLONNE DU PLACEHOLDER : l'OUVRANT quand l'en-tête en
        // porte un (il naît SUR lui — B5), la FIN du texte visible
        // sinon (l'en-tête sans ouvrant s'affiche entier : « import x; … »)
        // — jamais la colonne −1 qui le posait dans LA GOUTTIÈRE
        int column = lastOpenerColumn(head);
        if (column < 0) {
            column = head.length();
        }
        // AUCUN scrollX ici : le dessin vit dans le canevas translaté
        // du corps (la translation y porte déjà le défilement — la
        // soustraction d'avant le comptait DEUX fois, le placeholder
        // dérivait à gauche dès que la vue défilait)
        float x = host.paddingLeft() + column * host.charWidth();
        painter.drawFoldPlaceholder(canvas, placeholder, x, baseline);
    }

    /**
     * Le texte du placeholder : « ouvrant…fermant » quand l'en-tête
     * ouvre et que la ligne de fin ferme (le fermant d'origine y
     * survit avec son éventuel suffixe), « … » sinon. Le commentaire
     * de bloc replié garde sa forme « /&#42;…&#42;/ ».
     */
    private String foldPlaceholderText(int line, String head) {
        String trimmed = head.stripLeading();
        if (trimmed.startsWith("/*")) {
            return "/*...*/";
        }
        if (trimmed.startsWith("//")) {
            return "//...";
        }
        int openerColumn = lastOpenerColumn(head);
        if (openerColumn < 0) {
            return "...";
        }
        char opener = head.charAt(openerColumn);
        char closer = closerOf(opener);
        if (closer == 0) {
            return "...";
        }
        int end = host.foldEndLine(line);
        String endText = end < host.buffer().getLineCount()
                ? host.buffer().getText(host.buffer().getLineStart(end),
                        host.buffer().getLineEnd(end)).strip() : "";
        // le fermant d'origine survit : le premier fermant de la
        // nature convient, son suffixe (« ; », « ) ») reste au texte
        int closerAt = endText.indexOf(closer);
        if (closerAt >= 0) {
            return opener + "..." + endText.substring(closerAt,
                    Math.min(endText.length(), closerAt + 3));
        }
        return opener + "..." + closer;
    }

    /**
     * La colonne du DERNIER ouvrant de l'en-tête ({@code -1} s'il
     * n'en porte pas) : le dessin du placeholder y naît, l'ouvrant
     * visible reste le sien (aucun doublon), la coupe du pli s'y
     * borne.
     *
     * @param head le texte de l'en-tête
     * @return la colonne de l'ouvrant, -1 s'il n'en porte pas
     */
    public static int lastOpenerColumn(String head) {
        for (int at = head.length() - 1; at >= 0; at--) {
            char sign = head.charAt(at);
            if (sign == '{' || sign == '(' || sign == '[') {
                return at;
            }
        }
        return -1;
    }

    /** Le fermant de la nature de l'ouvrant, 0 s'il n'en a pas. */
    private static char closerOf(char opener) {
        switch (opener) {
            case '{':
                return '}';
            case '(':
                return ')';
            case '[':
                return ']';
            default:
                return 0;
        }
    }

    /**
     * L'indice du serveur sur une ligne (le protocole inlayHint) :
     * l'étiquette se dessine au bout du contenu de la ligne, l'encre
     * secondaire — le texte n'en bouge pas ; sans place à l'écran,
     * l'indice se tait.
     *
     * @param canvas   le canevas de la trame
     * @param line     la ligne visible courante
     * @param drawEnd  la coupe du pli (offset de fin révélée)
     * @param baseline la ligne de base de la ligne
     */
    public void drawInlayHint(Canvas canvas, int line, int drawEnd,
            float baseline) {
        List<LspInlayHint> inlayHints = host.inlayHints();
        if (inlayHints.isEmpty()) {
            return;
        }
        // la coupe du pli borne l'indice : l'indication au-delà de
        // l'ouvrant ne vit plus (le placeholder y naît)
        int revealCols = Math.min(drawEnd, host.buffer().getLineEnd(line))
                - host.buffer().getLineStart(line);
        for (LspInlayHint hint : inlayHints) {
            if (hint.position().line() != line) {
                continue;
            }
            int start = host.buffer().getLineStart(line);
            int end = host.buffer().getLineEnd(line);
            int column = Math.max(0,
                    Math.min(hint.position().character(), end - start));
            if (column >= revealCols) {
                return;
            }
            float x = host.paddingLeft() + column * host.charWidth()
                    + host.dp(6);
            if (x + inlayPaint.measureText(hint.label())
                    < host.viewWidth() - host.paddingRight()) {
                canvas.drawText(hint.label(), x, baseline, inlayPaint);
            }
            return;
        }
    }

    /**
     * Le souligné de la composition du clavier : la région composée
     * se trace sous ses colonnes.
     *
     * @param canvas   le canevas de la trame
     * @param line     l'indice de la ligne
     * @param start    l'offset de début de la ligne
     * @param end      l'offset de fin révélée
     * @param baseline la ligne de base du texte
     */
    public void drawComposeUnderline(Canvas canvas, int line, int start,
            int end, float baseline) {
        int from = Math.max(host.composingStart(), start);
        int to = Math.min(host.composingEnd(), end);
        if (to <= from) {
            return;
        }
        painter.drawComposeUnderline(canvas, from - start, to - start,
                host.paddingLeft(), baseline);
    }

    /**
     * L'étiquette de fusion d'une ligne : ce que les couches au-dessus
     * du lexer (L3 les annotations, L4 les jetons du serveur) y disent
     * — la clé de partage du cache s'en scelle. Deux lignes de même
     * texte ne partagent un plan QUE si leurs couches y disent la
     * même chose (la ligne sans jeton serveur garde la couleur du
     * lexer, sa jumelle couverte prend la sienne). L'étiquette se
     * bâtit sans allocation courante : un entier mixte (le compte des
     * annotations, l'empreinte des jetons du serveur de la ligne).
     *
     * @param line l'indice de la ligne
     * @return l'étiquette, la chaîne vide sans aucune couche
     */
    private String fusionLabel(int line) {
        boolean served = !host.serverSemantics().isEmpty()
                && host.servedLines().get(line);
        int notes = host.semanticDocument() == null ? 0
                : host.semanticDocument().annotationsAt(line).size();
        if (!served && notes == 0) {
            return "";
        }
        return (served ? "s" : "-") + notes;
    }

    /**
     * Cuit le plan d'une ligne : textes tranchés jusqu'au plafond de
     * dessin, couleurs résolues depuis les portées, colonnes de début
     * et abscisses en pixels (la marge s'ajoute au dessin ; la coupe du
     * pli et la tranche de rangée lisent les colonnes). Une ligne sans
     * jeton (ligne monstre, hors plafond moteur) se cuit en texte brut.
     *
     * @param line    l'indice de la ligne
     * @param stamp   l'entrée de jetons (identité de clé du cache)
     * @param content le texte de la ligne
     * @return le plan cuit, jamais {@code null}
     */
    private LinePlan bakeLine(int line, Object stamp, CharSequence content) {
        SyntaxDocument.LineTokens entry = (SyntaxDocument.LineTokens) stamp;
        if (entry.tokenCount() == 0) {
            int drawn = Math.min(content.length(), MAX_DRAWN_COLUMNS);
            return new LinePlan(
                    new String[] {content.subSequence(0, drawn).toString()},
                    new int[] {host.theme().defaultColor()},
                    new int[] {0},
                    new float[] {0.0f},
                    null);
        }
        // la fusion L3 se paie par cuisson (pas par trame) : les
        // annotations de la ligne, une passe
        List<SemanticAnnotation> notes = host.semanticDocument() == null
                ? List.of() : host.semanticDocument().annotationsAt(line);
        int lineStart = host.buffer().getLineStart(line);
        int kept = 0;
        for (int at = 0; at < entry.tokenCount(); at++) {
            int start = entry.startAt(at);
            int end = entry.endAt(at);
            if (end <= start) {
                continue;
            }
            if (start >= MAX_DRAWN_COLUMNS) {
                break;
            }
            kept++;
        }
        String[] texts = new String[kept];
        int[] colors = new int[kept];
        int[] cols = new int[kept];
        float[] xs = new float[kept];
        boolean[] bolds = new boolean[kept];
        int at = 0;
        for (int token = 0; token < entry.tokenCount(); token++) {
            int start = entry.startAt(token);
            int end = entry.endAt(token);
            if (end <= start) {
                continue;
            }
            if (start >= MAX_DRAWN_COLUMNS) {
                break;
            }
            int endColumn = Math.min(end, MAX_DRAWN_COLUMNS);
            Scope scope = entry.scopeAt(token);
            texts[at] = content.subSequence(start, endColumn).toString();
            colors[at] = scope == null
                    ? host.theme().defaultColor() : host.theme().colorOf(scope);
            xs[at] = start * host.charWidth();
            // la colonne de début vit au plan (la coupe du pli et la
            // tranche de rangée y lisent des colonnes — l'abscisse
            // seule y mensongeit à chasse réelle)
            cols[at] = start;
            if (scope == null && !notes.isEmpty()) {
                // fusion L3 > L2 > L1 : seul un neutre peut se colorer —
                // une couleur L1 affichée ne change jamais
                for (SemanticAnnotation note : notes) {
                    if (note.covers(lineStart + start, lineStart + endColumn)) {
                        colors[at] = EditorThemes.semanticColor(
                                host.theme(), note.nature());
                        bolds[at] = (note.modifiers()
                                & SemanticAnnotation.BOLD) != 0;
                        break;
                    }
                }
            }
            // fusion L4 : le serveur prime sur l'atelier — le jeton qui
            // couvre le span y porte sa couleur (le genre à la palette),
            // la déclaration y porte le gras ; un genre sans nature
            // dans la palette laisse la couleur d'avant (la chaîne
            // ouverte ne casse jamais le rendu). La règle de L3 y vit
            // aussi : SEUL un neutre se recolore — le serveur de démo
            // dit un jeton par mot du texte brut, les mots des
            // commentaires et des chaînes n'y changent pas la couleur
            // locale (la fusion ne casse pas la coloration)
            if (scope == null && !host.serverSemantics().isEmpty()) {
                for (LspSemanticToken served : host.serverSemantics()) {
                    if (served.range().start().line() == line
                            && served.range().start().character() < endColumn
                            && served.range().end().character() > start) {
                        String nature = EditorThemes.serverTokenNature(
                                served.type());
                        if (nature != null) {
                            colors[at] = EditorThemes.semanticColor(
                                    host.theme(), nature);
                            bolds[at] = served.modifiers()
                                    .contains("declaration");
                        }
                        break;
                    }
                }
            }
            at++;
        }
        return new LinePlan(texts, colors, cols, xs, bolds);
    }
}
