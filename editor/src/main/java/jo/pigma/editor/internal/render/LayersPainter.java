package jo.pigma.editor.internal.render;

import java.util.List;

import android.graphics.Canvas;
import android.graphics.Paint;

import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.folding.StructureGuides;
import jo.pigma.editor.folding.StructureGuides.Guide;
import jo.pigma.editor.selection.SelectionRenderer;
import jo.pigma.lsp.LspDiagnostic;
import jo.pigma.lsp.LspRange;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;

/**
 * LE PEINTRE DES COUCHES DU TEXTE : la bande de portée, la teinte de
 * sélection, les teintes de recherche (la courante plus dense), les
 * teintes du serveur (les occurrences du symbole au curseur), les
 * guides de blocs, le surlignage des deux bouts d'une paire et son
 * fil, et les soulignés de diagnostic (les âmes ondulées du serveur
 * et les traits de l'appariement local).
 *
 * <p>Le peintre détient SES pinceaux (teintes fixes — le thème ne
 * les touche pas) et le moteur de teinte de sélection ; l'état
 * (sélection, recherche, plages du serveur, diagnostics, portée,
 * paire) vit chez l'hôte et s'y lit au moment de peindre. Les âmes
 * ondulées se dessinent par le peintre des surcouches (le chemin
 * sinueux y vit, réutilisé).</p>
 */
public final class LayersPainter {

    /** La couleur du fil perdu des guides (l'ombre des colonnes). */
    private static final int GUIDE_SHADOW_COLOR = 0x2B808080;

    /**
     * La couleur du guide actif (l'encre du curseur — le guide du
     * bloc du caret s'illumine, lisible sur tout fond.
     */
    private static final int GUIDE_ACCENT_COLOR = 0xCC2962FF;

    /** La vue hôte (l'état et les mesures y vivent). */
    private final Host host;

    /** Le peintre des surcouches (l'âme ondulée y vit). */
    private final OverlayPainter overlay;

    /** La teinte de sélection (le moteur s'y nourrit). */
    private final SelectionRenderer selectionRenderer =
            new SelectionRenderer();

    /** Le texte vu du moteur de sélection (le tampon de l'hôte). */
    private final SelectionRenderer.Lines selectionLines =
            new SelectionRenderer.Lines() {
                @Override
                public int lineStart(int line) {
                    return host.buffer().getLineStart(line);
                }

                @Override
                public int lineEnd(int line) {
                    return host.buffer().getLineEnd(line);
                }

                @Override
                public boolean isHidden(int line) {
                    return host.isHidden(line);
                }

                @Override
                public int visibleIndexOf(int line) {
                    return host.visibleIndexOf(line);
                }
            };

    /** Le surlignage des deux bouts d'une paire (le trait du signe). */
    private final Paint bracketPaint = new Paint();

    /** Le fil de la paire d'accolades (la jambe et son coude). */
    private final Paint pairLinkPaint = new Paint();

    /** Les guides d'indentation de L2 (un par niveau de profondeur). */
    private final Paint guidePaint = new Paint();

    /** La bande de fond de la portée du curseur. */
    private final Paint scopePaint = new Paint();

    /** La teinte des correspondances de recherche. */
    private final Paint searchPaint = new Paint();

    /** La teinte de la correspondance courante (plus dense). */
    private final Paint searchCurrentPaint = new Paint();

    /**
     * La teinte des occurrences du serveur de langage (le surlignage
     * du protocole — bleu, la teinte de la recherche est ambre : les
     * deux se lisent d'un coup d'œil).
     */
    private final Paint serverHighlightPaint = new Paint();

    /** Le souligné des diagnostics d'appariement. */
    private final Paint diagnosticPaint = new Paint();

    /**
     * Un peintre des couches neuf, pinceaux réglés.
     *
     * @param host        la vue hôte
     * @param overlay     le peintre des surcouches (l'âme ondulée)
     * @param caretColor  l'encre du curseur (la paire s'y teinte)
     * @param oneUnit     un device pixel (l'unité des traits)
     */
    public LayersPainter(Host host, OverlayPainter overlay,
            int caretColor, float oneUnit) {
        this.host = host;
        this.overlay = overlay;
        bracketPaint.setStyle(Paint.Style.STROKE);
        bracketPaint.setStrokeWidth(oneUnit * 1.5f);
        bracketPaint.setColor(caretColor);
        // le fil de la paire : l'encre du curseur, un peu transparent
        // (il guide l'œil sans crier sur le texte)
        pairLinkPaint.setStyle(Paint.Style.STROKE);
        pairLinkPaint.setColor((caretColor & 0x00FFFFFF) | 0x66000000);
        guidePaint.setStrokeWidth(oneUnit);
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
        scopePaint.setStyle(Paint.Style.FILL);
        scopePaint.setColor(0x0D2962FF);
        searchPaint.setStyle(Paint.Style.FILL);
        searchPaint.setColor(0x38FFC107);
        searchCurrentPaint.setStyle(Paint.Style.FILL);
        searchCurrentPaint.setColor(0x80FFC107);
        serverHighlightPaint.setStyle(Paint.Style.FILL);
        serverHighlightPaint.setColor(0x332979FF);
        diagnosticPaint.setStyle(Paint.Style.STROKE);
        diagnosticPaint.setStrokeWidth(oneUnit * 2.0f);
        diagnosticPaint.setColor(0xFFFF3B30);
    }

    /**
     * L'état des couches, lu au moment de peindre.
     */
    public interface Host {

        /**
         * Le tampon du texte.
         *
         * @return le tampon, jamais {@code null}
         */
        TextBuffer buffer();

        /**
         * La sélection vit-elle (une borne posée distincte).
         *
         * @return vrai si le texte se teinte
         */
        boolean hasSelection();

        /**
         * Le début de la sélection.
         *
         * @return l'offset de début
         */
        int selectionStart();

        /**
         * La fin de la sélection.
         *
         * @return l'offset de fin
         */
        int selectionEnd();

        /**
         * Le curseur (le caret de frappe).
         *
         * @return l'offset du curseur
         */
        int selectionCaret();

        /**
         * La requête de recherche courante.
         *
         * @return la requête, null sans recherche
         */
        String searchQuery();

        /**
         * Les correspondances de la recherche.
         *
         * @return les débuts des correspondances, vide sans recherche
         */
        int[] searchMatches();

        /**
         * L'indice de la correspondance courante.
         *
         * @return l'indice, -1 sans courant
         */
        int searchCurrentIndex();

        /**
         * Les plages surlignées par le serveur de langage.
         *
         * @return les plages (coordonnées LSP), vide sans serveur
         */
        List<LspRange> serverHighlights();

        /**
         * Les diagnostics publiés par le serveur de langage.
         *
         * @return les diagnostics du protocole, vide sans serveur
         */
        List<LspDiagnostic> serverDiagnostics();

        /**
         * Les diagnostics d'appariement local.
         *
         * @return le document local, null hors analyse
         */
        DiagnosticsDocument diagnostics();

        /**
         * La révision de l'état d'analyse local.
         *
         * @return la révision (le tampon la compare à la sienne)
         */
        int analysisRevision();

        /**
         * La portée englobante du curseur (la bande de fond).
         *
         * @return la portée, null hors structure
         */
        StructureDocument.BlockRange scopeRange();

        /**
         * La paire d'accolades du curseur (le fil).
         *
         * @return la paire, null hors paire
         */
        StructureDocument.BracketPair bracketPair();

        /**
         * La ligne du curseur.
         *
         * @return l'indice de la ligne du caret
         */
        int caretLine();

        /**
         * Les colonnes d'un niveau d'indentation (les guides de L2).
         *
         * @return le nombre de colonnes par niveau
         */
        int tabColumns();

        /**
         * La ligne vit-elle cachée sous un pli.
         *
         * @param line l'indice de la ligne
         * @return vrai cachée
         */
        boolean isHidden(int line);

        /**
         * L'indice VISIBLE d'une ligne (hors lignes cachées).
         *
         * @param line l'indice de la ligne
         * @return la rangée visible, -1 hors fenêtre
         */
        int visibleIndexOf(int line);

        /**
         * Le nombre de lignes visibles à l'écran.
         *
         * @return le nombre de rangées
         */
        int visibleLineCount();

        /**
         * La ligne de base d'une ligne (la corde des âmes ondulées).
         *
         * @param line l'indice de la ligne
         * @return l'ordonnée de la ligne de base
         */
        float lineBaseline(int line);

        /**
         * La marge interne gauche (la gouttière y vit avant).
         *
         * @return la marge en pixels
         */
        float paddingLeft();

        /**
         * La marge interne haute.
         *
         * @return la marge en pixels
         */
        float paddingTop();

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
         * Le défilement horizontal.
         *
         * @return le décalage en pixels
         */
        float scrollX();

        /**
         * Le défilement vertical.
         *
         * @return le décalage en pixels
         */
        float scrollY();

        /**
         * La hauteur d'une ligne.
         *
         * @return la hauteur en pixels
         */
        float lineHeight();

        /**
         * La largeur d'une colonne.
         *
         * @return la largeur en pixels
         */
        float charWidth();

        /**
         * La conversion des device pixels.
         *
         * @param units les unités à convertir
         * @return les pixels
         */
        float dp(int units);

        /**
         * Le sommet de la police (le cadre de la paire s'y borne).
         *
         * @return le sommet en pixels
         */
        float fontTop();

        /**
         * Le bas de la police.
         *
         * @return le bas en pixels
         */
        float fontBottom();

        /**
         * Le document de coloration (L1).
         *
         * @return le document, jamais {@code null}
         */
        SyntaxDocument syntaxDocument();

        /**
         * Le document de structure (L2).
         *
         * @return le document, null avant l'ouverture
         */
        StructureDocument structureDocument();
    }

    /**
     * Le pinceau de la teinte de sélection (partagé : la loupe et la
     * pastille du texte traîné y teintent leur sélection).
     *
     * @return le pinceau de la teinte, jamais {@code null}
     */
    public Paint selectionPaint() {
        return selectionRenderer.paint();
    }

    /**
     * La bande de portée : le bloc englobant du curseur se teinte en
     * fond — la plage se borne à la fenêtre visible, les lignes
     * cachées par un pli ne l'élargissent pas.
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawScopeBand(Canvas canvas, int first, int last,
            int count) {
        StructureDocument.BlockRange scopeRange = host.scopeRange();
        if (scopeRange == null) {
            return;
        }
        int from = Math.max(scopeRange.fromLine(), first);
        int to = Math.min(Math.min(scopeRange.toLine(), last), count - 1);
        while (from <= to && host.isHidden(from)) {
            from++;
        }
        while (to >= from && host.isHidden(to)) {
            to--;
        }
        if (from > to) {
            return;
        }
        float top = host.paddingTop() + host.visibleIndexOf(from)
                * host.lineHeight() - host.scrollY();
        float bottom = host.paddingTop()
                + (host.visibleIndexOf(to) + 1) * host.lineHeight()
                - host.scrollY();
        canvas.drawRect(host.paddingLeft(), top,
                host.viewWidth() - host.paddingRight(), bottom,
                scopePaint);
    }

    /**
     * La teinte de sélection, ligne visible par ligne visible : de la
     * borne d'entrée à la fin du texte de la ligne (les lignes
     * entièrement dedans se teintent entières, celles cachées par un
     * pli ne se dessinent pas — le plis les remplace visuellement).
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawSelection(Canvas canvas, int first, int last,
            int count) {
        if (!host.hasSelection()) {
            return;
        }
        selectionRenderer.draw(canvas, selectionLines,
                host.selectionStart(), host.selectionEnd(),
                first, last, count,
                new SelectionRenderer.Geometry(host.paddingLeft(),
                        host.paddingTop(), host.lineHeight(),
                        host.charWidth(), host.scrollY()));
    }

    /**
     * Les teintes de recherche : chaque correspondance DANS la fenêtre
     * visible se teinte, la courante plus dense — le parcours des
     * correspondances reste linéaire (le plafond le borne), le test
     * d'appartenance écarte l'essentiel.
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawSearchHighlights(Canvas canvas, int first, int last,
            int count) {
        String query = host.searchQuery();
        int[] matches = host.searchMatches();
        if (query == null || matches.length == 0) {
            return;
        }
        int queryLength = query.length();
        TextBuffer buffer = host.buffer();
        int windowStart = buffer.getLineStart(first);
        int windowEnd = last + 1 < count
                ? buffer.getLineStart(last + 1) : buffer.length();
        for (int m = 0; m < matches.length; m++) {
            int start = matches[m];
            if (start >= windowEnd) {
                break;
            }
            int end = start + queryLength;
            if (end <= windowStart) {
                continue;
            }
            int line = buffer.lineOfOffset(start);
            if (host.isHidden(line)) {
                continue;
            }
            int lineStart = buffer.getLineStart(line);
            int columnStart = Math.max(start, windowStart) - lineStart;
            int columnEnd = Math.min(end, windowEnd) - lineStart;
            float left = host.paddingLeft() + columnStart
                    * host.charWidth();
            float right = host.paddingLeft() + columnEnd
                    * host.charWidth();
            float top = host.paddingTop() + host.visibleIndexOf(line)
                    * host.lineHeight() - host.scrollY();
            canvas.drawRect(left, top, right, top + host.lineHeight(),
                    m == host.searchCurrentIndex()
                            ? searchCurrentPaint : searchPaint);
        }
    }

    /**
     * Les teintes du serveur de langage : les occurrences du symbole
     * au curseur (le surlignage du protocole) se teintent en bleu —
     * la recherche reste ambre, les deux familles se lisent d'un coup
     * d'œil. Chaque plage vit en lignes/colonnes : la fenêtre la
     * découpe ligne par ligne (une plage peut franchir une borne de
     * ligne).
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawServerHighlights(Canvas canvas, int first, int last,
            int count) {
        List<LspRange> serverHighlights = host.serverHighlights();
        if (serverHighlights.isEmpty()) {
            return;
        }
        TextBuffer buffer = host.buffer();
        int windowStart = buffer.getLineStart(first);
        int windowEnd = last + 1 < count
                ? buffer.getLineStart(last + 1) : buffer.length();
        for (LspRange range : serverHighlights) {
            // les bornes du serveur datent du texte qu'il a vu — les
            // éditions depuis peuvent raccourcir la ligne : la colonne
            // y dépasse alors la ligne (l'appareil l'a vu en plantage
            // du dessin). La position se BORNE au texte vivant,
            // jamais ne lève : une plage hors texte s'ignore
            int start = offsetOfPositionClamped(
                    range.start().line(), range.start().character());
            int end = offsetOfPositionClamped(
                    range.end().line(), range.end().character());
            if (start < 0 || end < 0 || start >= end
                    || start >= windowEnd || end <= windowStart) {
                continue;
            }
            // chaque tranche de ligne de la plage se teinte : la
            // colonne borne la première et la dernière, les
            // intermédiaires prennent la ligne entière
            int line = buffer.lineOfOffset(Math.max(start, windowStart));
            int lastLine = buffer.lineOfOffset(Math.min(end, windowEnd));
            for (; line <= lastLine; line++) {
                if (host.isHidden(line)) {
                    continue;
                }
                int lineStart = buffer.getLineStart(line);
                int columnStart = line == buffer.lineOfOffset(start)
                        ? start - lineStart : 0;
                int lineEnd = buffer.getLineEnd(line);
                int columnEnd = line == buffer.lineOfOffset(end)
                        ? end - lineStart : lineEnd - lineStart;
                float left = host.paddingLeft() + columnStart
                        * host.charWidth();
                float right = host.paddingLeft() + columnEnd
                        * host.charWidth();
                float top = host.paddingTop() + host.visibleIndexOf(line)
                        * host.lineHeight() - host.scrollY();
                canvas.drawRect(left, top, right, top + host.lineHeight(),
                        serverHighlightPaint);
            }
        }
    }

    /**
     * La position (ligne, colonne) d'un protocole, bornée au texte
     * vivant : la ligne hors tampon rend -1 (la plage s'ignore), la
     * colonne hors ligne se borne à la fin de la ligne — les
     * coordonnées du serveur datent du texte qu'il a vu, jamais une
     * exception de dessin ne doit partir de là.
     *
     * @param line   la ligne
     * @param column la colonne (unités UTF-16)
     * @return l'offset borné, -1 si la ligne n'existe pas
     */
    private int offsetOfPositionClamped(int line, int column) {
        TextBuffer buffer = host.buffer();
        if (line < 0 || line >= buffer.getLineCount()) {
            return -1;
        }
        int lineEnd = buffer.getLineEnd(line);
        int lineStart = buffer.getLineStart(line);
        if (column < 0) {
            return lineStart;
        }
        return Math.min(lineStart + column, lineEnd);
    }

    /**
     * La couche de structure : les guides des blocs, puis le
     * surlignage des deux bouts de la paire du curseur et son fil
     * (la jambe et le coude — quand les deux bornes se voient).
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawStructure(Canvas canvas, int first, int last,
            int count) {
        drawBlockGuides(canvas, first, last, count);
        StructureDocument.BracketPair bracketPair = host.bracketPair();
        if (bracketPair == null) {
            return;
        }
        boolean fromVisible = highlightPairEnd(canvas, first, last,
                bracketPair.fromLine(), bracketPair.fromColumn());
        boolean toVisible = highlightPairEnd(canvas, first, last,
                bracketPair.toLine(), bracketPair.toColumn());
        // le FIL DE LA PAIRE (l'autre fil) : quand les deux bornes se
        // voient, une jambe verticale joint l'ouvrante à la fermante —
        // au bord GAUCHE de l'ouvrante, du bas de son cadre au haut de
        // celui de la fermante — puis un COUDE HORIZONTAL la rejoint
        // quand leurs colonnes diffèrent (le zigzag qui guide l'œil
        // de l'une à l'autre)
        if (fromVisible && toVisible) {
            drawPairLink(canvas);
        }
    }

    /**
     * Le surlignage d'un bout de la paire (le cadre du signe) : vrai
     * si le bout vit dans la fenêtre visible.
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param line   la ligne du bout
     * @param column la colonne du bout
     * @return vrai si le cadre s'est peint
     */
    private boolean highlightPairEnd(Canvas canvas, int first, int last,
            int line, int column) {
        if (line < first || line > last || host.isHidden(line)) {
            return false;
        }
        float baseline = host.lineBaseline(line);
        float x = host.paddingLeft() + column * host.charWidth();
        canvas.drawRect(x - host.dp(1), baseline + host.fontTop()
                + host.dp(2), x + host.charWidth() + host.dp(1),
                baseline + host.fontBottom() - host.dp(2), bracketPaint);
        return true;
    }

    /**
     * Le fil de la paire d'accolades : la jambe verticale au bord
     * gauche de l'OUVRANTE, le coude horizontal vers la FERMANTE
     * quand leur colonne diffère — l'encre du curseur, un trait
     * assumé (il GUIDE l'œil de l'ouvrante à la fermante, il ne
     * chuchote pas). Les bornes à la même ligne ne se joignent pas
     * (les deux cadres se lisent seuls).
     *
     * @param canvas le canevas de la trame
     */
    private void drawPairLink(Canvas canvas) {
        StructureDocument.BracketPair bracketPair = host.bracketPair();
        if (bracketPair.toLine() <= bracketPair.fromLine()) {
            return;
        }
        float left = host.paddingLeft();
        float fromX = left + bracketPair.fromColumn()
                * host.charWidth() - host.dp(2);
        float toX = left + bracketPair.toColumn() * host.charWidth();
        float fromTop = host.paddingTop()
                + host.visibleIndexOf(bracketPair.fromLine())
                * host.lineHeight() - host.scrollY();
        float toTop = host.paddingTop()
                + host.visibleIndexOf(bracketPair.toLine())
                * host.lineHeight() - host.scrollY();
        float yFrom = fromTop + host.lineHeight() - host.dp(2);
        float yTo = toTop + host.dp(2);
        if (yTo <= yFrom) {
            return;
        }
        pairLinkPaint.setStrokeWidth(
                Math.max(1.25f, host.charWidth() * 0.09f));
        // la jambe verticale : du bas de l'ouvrante au haut de la fermante
        canvas.drawLine(fromX, yFrom, fromX, yTo, pairLinkPaint);
        // le coude : quand la fermante vit à une autre colonne, le
        // trait la rejoint horizontalement — la jonction touche les DEUX
        if (Math.abs(fromX - toX) > host.charWidth() * 0.5f) {
            canvas.drawLine(fromX, yTo, toX, yTo, pairLinkPaint);
        }
    }

    /**
     * Les guides verticaux des blocs : la table des guides se bâtit
     * sur la fenêtre visible élargie (collée à la révision courante —
     * une table périmée ne s'y trace jamais), chaque guide se tire
     * de la ligne SOUS l'ouvrante à la ligne SUR la fermante, les
     * lignes cachées par un pli ne l'élargissent pas. Le guide de la
     * portée active (le bloc du caret) s'illumine à l'encre du
     * curseur.
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    private void drawBlockGuides(Canvas canvas, int first, int last,
            int count) {
        StructureDocument structure = host.structureDocument();
        if (structure == null) {
            return;
        }
        StructureGuides table = StructureGuides.of(host.buffer(),
                host.syntaxDocument(), structure,
                first, Math.min(last, count - 1), host.tabColumns());
        if (table.size() == 0) {
            return;
        }
        int caretLine = host.caretLine();
        int caretColumn = host.selectionCaret()
                - host.buffer().getLineStart(caretLine);
        int[] active = table.activeGuides(caretLine, caretColumn);
        float left = host.paddingLeft();
        float windowTop = host.paddingTop() - host.scrollY();
        float windowBottom = windowTop + host.visibleLineCount()
                * host.lineHeight();
        float accentWidth = Math.max(2.0f, host.charWidth() * 0.11f);
        float shadowWidth = Math.max(1.0f, host.charWidth() * 0.06f);
        guidePaint.setStrokeWidth(shadowWidth);
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
        for (int at = 0; at < table.size(); at++) {
            Guide guide = table.guide(at);
            // les lignes cachées par un pli ne guident pas : la
            // hauteur visible de l'ouvrant décide du départ
            int fromVisible = host.visibleIndexOf(guide.openingLine());
            int toVisible = host.visibleIndexOf(guide.closingLine());
            float top = host.paddingTop() + (fromVisible + 1)
                    * host.lineHeight() - host.scrollY();
            float bottom = host.paddingTop() + toVisible
                    * host.lineHeight() - host.scrollY();
            top = Math.max(top, windowTop);
            bottom = Math.min(bottom, windowBottom);
            if (bottom <= top) {
                continue;
            }
            float x = left + guide.column() * host.charWidth();
            if (contains(active, at)) {
                guidePaint.setStrokeWidth(accentWidth);
                guidePaint.setColor(GUIDE_ACCENT_COLOR);
            } else {
                guidePaint.setStrokeWidth(shadowWidth);
                guidePaint.setColor(GUIDE_SHADOW_COLOR);
            }
            canvas.drawLine(x, top, x, bottom, guidePaint);
        }
        // les réglages d'ombre reviennent (le pinceau se partage)
        guidePaint.setStrokeWidth(shadowWidth);
        guidePaint.setColor(GUIDE_SHADOW_COLOR);
    }

    /** Le tableau contient-il la valeur. */
    private static boolean contains(int[] table, int value) {
        for (int item : table) {
            if (item == value) {
                return true;
            }
        }
        return false;
    }

    /**
     * La couleur de l'âme ondulée selon la sévérité du protocole :
     * 1 l'erreur (rouge), 2 l'avertissement (ambre), le reste
     * l'information (bleu discret).
     *
     * @param severity la sévérité du protocole
     * @return la couleur ARGB du souligné
     */
    static int squiggleColorOf(int severity) {
        return switch (severity) {
            case 1 -> 0xFFFF3B30;
            case 2 -> 0xFFFF9500;
            case 3 -> 0xFF007AFF;
            default -> 0xFF8E8E93;
        };
    }

    /**
     * Les soulignés de diagnostic : les âmes ondulées du serveur
     * (chaque plage du protocole se souligne de sa première à sa
     * dernière ligne, la couleur y suit la sévérité), puis les
     * traits de l'appariement local (la révision y doit suivre le
     * tampon).
     *
     * @param canvas le canevas de la trame
     * @param first  la première ligne visible
     * @param last   la dernière ligne visible
     * @param count  le nombre de lignes du document
     */
    public void drawDiagnostics(Canvas canvas, int first, int last,
            int count) {
        TextBuffer buffer = host.buffer();
        // LES ÂMES ONDULÉES DU SERVEUR : chaque plage du protocole se
        // souligne de sa première à sa dernière ligne — la couleur y
        // suit la sévérité
        for (LspDiagnostic diagnostic : host.serverDiagnostics()) {
            int start = Math.min(diagnostic.range().start().toOffset(buffer),
                    buffer.length());
            int end = Math.min(Math.max(diagnostic.range().end()
                    .toOffset(buffer), start), buffer.length());
            if (end <= start) {
                end = Math.min(start + 1, buffer.length());
            }
            int firstLine = buffer.lineOfOffset(start);
            int lastLine = buffer.lineOfOffset(Math.min(end,
                    Math.max(0, buffer.length() - 1)));
            for (int line = Math.max(firstLine, first);
                    line <= Math.min(lastLine, last); line++) {
                if (host.isHidden(line)) {
                    continue;
                }
                int lineStart = buffer.getLineStart(line);
                int lineEnd = buffer.getLineEnd(line);
                int from = Math.max(start, lineStart) - lineStart;
                int to = Math.min(Math.max(end - 1, start), lineEnd - 1)
                        - lineStart + 1;
                if (to <= from) {
                    to = from + 1;
                }
                float baseline = host.lineBaseline(line);
                float x1 = host.paddingLeft() + from * host.charWidth()
                        - host.scrollX();
                float x2 = host.paddingLeft() + to * host.charWidth()
                        - host.scrollX();
                overlay.drawSquiggle(canvas, x1, x2, baseline,
                        squiggleColorOf(diagnostic.severity()));
            }
        }
        DiagnosticsDocument diagnostics = host.diagnostics();
        if (diagnostics == null
                || host.analysisRevision() != buffer.getRevision()) {
            return;
        }
        for (DiagnosticsDocument.Diagnostic diagnostic
                : diagnostics.betweenLines(first, last)) {
            int line = buffer.lineOfOffset(Math.min(diagnostic.start(),
                    Math.max(0, buffer.length() - 1)));
            if (line < first || line > last || host.isHidden(line)) {
                continue;
            }
            int column = diagnostic.start() - buffer.getLineStart(line);
            float baseline = host.lineBaseline(line);
            // le souligné du diagnostic se décale du texte : la
            // colonne vit dans le corps défilant, le scrollX y
            // s'applique (le dessin se fait hors translation)
            float x = host.paddingLeft() + column * host.charWidth()
                    - host.scrollX();
            canvas.drawLine(x, baseline + host.dp(3),
                    x + host.charWidth(), baseline + host.dp(3),
                    diagnosticPaint);
        }
    }
}
