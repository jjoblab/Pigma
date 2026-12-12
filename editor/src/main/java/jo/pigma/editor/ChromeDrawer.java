package jo.pigma.editor;

import android.graphics.Canvas;
import jo.pigma.editor.changes.LineDiffer;
import jo.pigma.editor.folding.StickyLines;
import jo.pigma.editor.gutter.Gutter;
import jo.pigma.editor.gutter.Minimap;
import jo.pigma.editor.render.LinePlan;

/**
 * LE DESSINATEUR DU DÉCOR (le satellite du paquet de la vue) : les
 * lignes épinglées et leur marqueur de pli, la minimap et ses
 * animations, le fantôme de complétion, le blame en ligne, la loupe
 * du long-appui, l'aperçu du texte traîné et la carte de complétion.
 * Le dessinateur lit l'état de la vue par le champ (la visibilité de
 * paquet y paie l'accès), la trame de la vue l'appelle à son rang.
 */
final class ChromeDrawer {

    /** La vue porte l'état que le dessinateur lit. */
    private final EditorView view;

    /** Le dessinateur naît au sein de la vue qu'il dessert. */
    ChromeDrawer(EditorView view) {
        this.view = view;
    }

    /**
     * LES ANIMATIONS ET LA MINIMAP : le flot des cartes et le
     * clignotement des champs réclament la trame suivante, le
     * sélecteur de couleur se pose au littéral du caret, les
     * animations de popup se jouent trame après trame, la view.minimap
     * (sa réglette de structure au défilement, sa barre
     * d'annulation/rétablissement) se dessine au bord droit, la
     * fenêtre visible est payée (le reste remplit au fil de fond)
     * et l'odomètre de trame clôt (la pire trame retient son temps
     * moteur et sa signature de mémoire — la première lecture de
     * l'horloge vit dans la trame qui la consomme).
     */
    void drawAnimationsAndMinimap(Canvas canvas, long frameBegin) {
        // LE CLIGNOTEMENT DU CURSEUR à INVALIDATION BORNÉE (la
        // facture de la référence) : la trame du demi-cycle ne
        // redessine QUE le rectangle du curseur — la gouttière, la
        // view.minimap, la sélection et les cartes ne se repeignent plus
        // au rythme du caret (le rectangle sale dit à la vue ce
        // qu'elle repeint — le demi-cycle repeint l'allumé par
        // l'éteint). Le curseur hors fenêtre (caret défilé, dépôt
        // d'un traîné hors cadre) retombe à la trame pleine : la
        // géométrie suit le dessin, jamais l'inverse — et la
        // trame suivante se réclame au repos, jamais de fil
        // d'horloge (la leçon du paquetage : la trame portante anime)
        if (view.isFocused() && !view.hasSelection()) {
            if (view.overlayPainter.caretDirtyBounds(view.caretDirtyRect)) {
                view.postInvalidateDelayed(EditorView.CARET_BLINK_MS, view.caretDirtyRect.left,
                        view.caretDirtyRect.top, view.caretDirtyRect.right,
                        view.caretDirtyRect.bottom);
            } else {
                view.postInvalidateDelayed(EditorView.CARET_BLINK_MS);
            }
        }
        // LE FLOT DES CARTES ET LE CLIGNOTEMENT DES CHAMPS : la trame
        // suivante se réclame tant qu'une carte glisse à sa pose neuve
        // ou qu'une barre à champ vit (son curseur clignote — la trame
        // porte le clignote, à la leçon des animations du paquetage)
        if (view.cardsDrawer.popupsAnimating()) {
            view.invalidate();
        }
        // le sélecteur de couleur, par-dessus tout : posé au littéral
        // #RRGGBB du caret, la teinte y vit sous le doigt
        if (view.colorPickerCard != null && view.colorPickerCard.isShown()) {
            int pickerLine = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float pickerTop = view.getPaddingTop()
                    + view.visibleIndexOf(pickerLine) * view.lineHeight - view.scrollY;
            view.colorPickerCard.draw(canvas, pickerTop, pickerTop + view.lineHeight,
                    view.popupMetrics());
        }
        // une animation de popup vit (ouverture ou sortie) : la trame
        // suivante se réclame — le fondu se joue trame après trame,
        // sans fil d'horloge (la trame portante anime)
        if (view.completionCard.isAnimating() || view.infoPopup.isAnimating()
                || view.diagnosticCard.isAnimating()) {
            view.invalidate();
        }
        // LA MINIMAP par-dessus tout (la carte du document au bord
        // droit — la fenêtre courante s'y cadre, SA BARRE
        // d'annulation/rétablissement en tête) : les lignes du
        // document entier y passent, une rangée fine chacune
        int firstVisible = view.firstVisibleLine();
        int lastVisible = view.lineOfVisibleIndex(
                (int) ((view.getHeight() - view.getPaddingTop() + view.scrollY) / view.lineHeight));
        if (view.minimapEnabled) {
            // LA RÉGLETTE DE STRUCTURE : le défilement la montre, l'instant
            // passé il l'efface ; les graduations se relisent aux bornes de
            // plis au changement du document (jamais à la trame)
            long nowMillis = android.os.SystemClock.uptimeMillis();
            boolean justScrolled = view.scrollY != view.scrubLastScroll;
            if (justScrolled) {
                view.scrubLastScroll = view.scrollY;
                view.minimap.noteScrolled(nowMillis);
                // l'effacement à venir s'arme : la trame du fondu partira
                // seule (l'instant passé, la réglette s'efface)
                view.postInvalidateDelayed(view.minimap.fadeBeginsIn(nowMillis));
            }
            if (view.scrubberTicksRevision != view.buffer.getRevision()) {
                view.scrubberTicks = Minimap.ticksOf(view.foldBounds,
                        view.buffer.getLineCount());
                view.scrubberTicksRevision = view.buffer.getRevision();
            }
            float scrubAlpha = view.minimap.appearAlpha(nowMillis);
            if (scrubAlpha > 0.0f && scrubAlpha < 1.0f) {
                view.invalidate();
            }
            view.minimap.setColors(view.theme.defaultColor(),
                    (view.themeBackground & 0x00FFFFFF) | 0x14000000, EditorView.CARET_COLOR);
            view.minimap.draw(canvas, view.getWidth(), view.getHeight(), view.scrollY,
                    view.maxScroll(), view.buffer.getLineCount(), view.scrubberTicks,
                    view.scrubDragging, view.touchActions().scrubberBubbleText(firstVisible),
                    nowMillis);
        }
        // la fenêtre visible est payée : le reste remplit au fil de fond
        view.ensureFill();
        view.odometer.endFrame(System.nanoTime() - frameBegin);
    }

    /**
     * LES EN-TÊTES ÉPINGLÉS (le « view.sticky line » des éditeurs
     * modernes) : pendant le défilement, les blocs
     * englobants de la première ligne visible — la méthode, sa classe
     * — se posent au sommet de la vue : l'en-tête sorti de l'écran par
     * le haut y reste lisible, le lecteur ne perd jamais son bloc. Le
     * bandeau se peint PAR-DESSUS le corps (le texte défile dessous),
     * le texte de l'en-tête au stylo du corps (la coloration du jeton
     * s'y lit pareil), le fond au fond du thème, un filet discret au
     * bas le borne.
     */
    void drawStickyLines(Canvas canvas, int first) {
        if (!view.stickyLinesShown) {
            return;
        }
        // LA LIGNE DE RÉFÉRENCE VIT SOUS LA BANDE (S3 du rapport) :
        // la bande masque count rangées — le calcul des en-têtes se
        // fait sur la première ligne ENCORE VISIBLE, et l'ajout d'un
        // en-tête abaisse la référence : la boucle se joue jusqu'à
        // la stabilité (un en-tête de plus ne change plus la ligne
        // sous la bande)
        int reference = first;
        for (int round = 0; round <= StickyLines.MAX_PINNED + 1; round++) {
            view.sticky.update(reference, view.foldBounds, view.buffer.getLineCount(),
                    view::isHidden);
            int below = view.lineOfVisibleIndex(
                    (int) ((view.scrollY + view.sticky.count() * view.lineHeight) / view.lineHeight));
            if (below <= reference) {
                break;
            }
            reference = below;
        }
        if (view.sticky.count() == 0) {
            return;
        }
        // LE FOND SE PEINT DANS L'ESPACE VUE, EN RESPECTANT LA
        // GOUTTIÈRE (S1 du rapport) : le panneau de la gouttière
        // demeure visible sous la bande — les numéros de ligne et
        // les chevrons de pli des rangées épinglées s'y redessinent
        // par-dessus ; le fond ne couvre que la zone de texte
        float bottom = view.stickyBandBottom();
        float gutterRight = view.getPaddingLeft() - view.dp(8);
        canvas.drawRect(gutterRight, 0.0f, view.getWidth(), bottom, view.stickyPaint);
        canvas.drawRect(gutterRight, bottom - view.dp(1), view.getWidth(), bottom,
                view.stickyBorderPaint);
        // LA POUSSÉE PROGRESSIVE (§6, la suite du rapport) : le
        // dernier rang (le plus interne) glisse du PIXEL PARTIEL du
        // défilement (view.scrollY modulo la hauteur de ligne) —
        // l'en-tête qui arrive SE POUSSE doucement sous les siens
        // au lieu d'y sauter ; les rangées établies demeurent posées
        float partial = view.scrollY % view.lineHeight;
        float push = (view.sticky.count() >= StickyLines.MAX_PINNED
                || view.lastRowPushes(first)) ? partial : 0.0f;
        // LA GOUTTIÈRE DES RANGÉES ÉPINGLÉES : le numéro de ligne et
        // le CHEVRON DE PLI de chaque en-tête y vivent (S1 et sa
        // suite) — posés au panneau, hors défilement, comme ceux du
        // corps
        if (view.lineNumbersEnabled) {
            for (int row = 0; row < view.sticky.count(); row++) {
                float rowPush = row == view.sticky.count() - 1 ? push : 0.0f;
                view.gutter.drawNumber(canvas, view.sticky.header(row),
                        view.stickyBaseline(row) + rowPush, view.columns.numbersRight());
                // le chevron du pli épinglé : la rangée porte SON
                // pli (l'en-tête EST une ouverture de pli — le
                // chevron y vit comme au corps)
                if (view.foldBounds.foldStartsAt(view.sticky.header(row))) {
                    drawStickyFoldMarker(canvas, view.sticky.header(row),
                            view.stickyBaseline(row) + rowPush,
                            view.folds.isFolded(view.sticky.header(row)));
                }
            }
        }
        // LE TEXTE ÉPINGLÉ SE PEINT DANS LA TRANSLATION DU CORPS,
        // DÉCOUPÉ À LA ZONE DE TEXTE (S2 du rapport) : le défilement
        // horizontal y glisse le texte sous la bande opaque, la
        // découpe le borne à sa zone — jamais sur la gouttière
        int textSave = canvas.save();
        canvas.translate(-view.scrollX, 0.0f);
        canvas.clipRect(view.scrollX + gutterRight, 0.0f,
                view.scrollX + view.getWidth(), bottom);
        for (int row = 0; row < view.sticky.count(); row++) {
            int line = view.sticky.header(row);
            int start = view.buffer.getLineStart(line);
            int end = view.buffer.getLineEnd(line);
            if (end > start) {
                float rowPush = row == view.sticky.count() - 1 ? push : 0.0f;
                view.body.drawTokens(canvas, line, start, end,
                        view.stickyBaseline(row) + rowPush);
            }
        }
        canvas.restore();
    }

    /**
     * Le chevron du pli d'une rangée épinglée : la rangée vit au
     * sommet, hors défilement — son chevron y suit (le même dessin
     * que la gouttière du corps : l'en-tête épinglé EST une
     * ouverture de pli, son chevron ouvert y vit, SANS le filet —
     * l'étendue du bloc se lit au corps).
     */
    void drawStickyFoldMarker(Canvas canvas, int line, float baseline,
            boolean isFolded) {
        float mid = baseline + (view.fontMetrics.top + view.fontMetrics.bottom) / 2.0f;
        float cx = view.columns.foldCenter(view.lineNumbersEnabled);
        if (isFolded) {
            view.gutter.drawFoldAnchor(canvas, Gutter.FOLD_COLLAPSED, cx, mid);
        } else {
            view.gutter.drawFoldAnchor(canvas, Gutter.FOLD_EXPANDED_TOP, cx, mid);
        }
    }

    /**
     * LE FANTÔME SE PEINT (B4) : au caret, APRÈS le texte — la
     * première ligne y suit le curseur, les suivantes vivent aux
     * lignes d'après (la proposition multi-lignes s'y devine
     * entière). Les masques s'y éprouvent à CHAQUE trame (un texte
     * qui bouge, un curseur qui bouge, un état qui masque : le
     * fantôme meurt — sa proposition parlait du texte d'avant).
     *
     * @param canvas le canevas de la vue (la translation du défilement y vit)
     */
    void drawGhostText(Canvas canvas) {
        if (!view.ghost.isShown()) {
            return;
        }
        if (view.buffer.getRevision() != view.ghostRevision
                || view.selection.caret() != view.ghostOffset
                || view.completionEngine().ghostMaskedNow()) {
            // la proposition parlait du texte d'avant : elle meurt
            view.ghost.masked();
            view.ghostText = "";
            return;
        }
        int line = view.buffer.lineOfOffset(Math.min(view.ghostOffset, view.buffer.length()));
        if (line < view.firstVisibleLine() || line > view.lastVisibleLine()) {
            return;
        }
        int column = view.ghostOffset - view.buffer.getLineStart(line);
        float x = view.getPaddingLeft() + column * view.charWidth + view.caretWidth;
        float baseline = view.lineBaseline(line);
        String[] lines = view.ghostText.split("\n", -1);
        for (int at = 0; at < lines.length; at++) {
            float lineTop = view.getPaddingTop()
                    + view.visibleIndexOf(line) * view.lineHeight - view.scrollY
                    + at * view.lineHeight;
            if (lineTop > view.getHeight()) {
                break; // la proposition se coupe à la fenêtre
            }
            float lineX = at == 0 ? x : view.getPaddingLeft();
            canvas.drawText(lines[at], lineX, baseline + at * view.lineHeight,
                    view.ghostPaint);
        }
    }

    /**
     * La carte de complétion : les candidats du mot courant en rangées
     * verticales au caret — la pose se recalcule au dessin, le caret la
     * suit (le clavier délégué y navigue, le doigt y insère).
     */
    void drawCompletionCard(Canvas canvas) {
        view.completionCard.draw(canvas, view.popupMetrics());
    }

    /**
     * LE BLAME EN LIGNE : le récit du dépôt (l'auteur, l'âge, le
     * geste) se lit à la fin de la ligne où le caret REPOSE — 450 ms
     * sans bouger (la marche du code ne le fait pas clignoter), la
     * sélection le range. Une ligne DANS un étirement de changement
     * n'a pas de ligne sous elle : le « non déposé » s'y lit. La
     * ligne coupée par le repli doux ne le porte pas (sa fin
     * visuelle n'est pas la fin de sa ligne).
     */
    void drawInlineBlame(Canvas canvas) {
        if (view.blameProvider == null || view.changeBase == null || view.hasSelection()) {
            view.blameShownLine = -1;
            return;
        }
        int line = view.caretLine();
        if (line != view.blameTrackedLine) {
            view.blameTrackedLine = line;
            view.blameShownLine = -1;
            view.removeCallbacks(view.blameRest);
            view.postDelayed(view.blameRest, 450);
        }
        if (view.blameShownLine < 0 || view.blameShownLine != line
                || line < view.firstVisibleLine() || line > view.lastVisibleLine()
                || view.isHidden(line)) {
            return;
        }
        // la ligne coupée ne porte pas de fin unique — le récit y
        // attendrait sa dernière rangée
        if (view.softWrap && view.wrapModel.rowsOf(line) > 1) {
            return;
        }
        int baseLine = LineDiffer.baseLineOf(view.changeStretches, line);
        String text = baseLine < 0 ? view.blameUncommittedWord
                : view.blameProvider.blameOf(baseLine);
        if (text == null || text.isEmpty()) {
            return;
        }
        int lineStart = view.buffer.getLineStart(line);
        int lineEnd = view.buffer.getLineEnd(line);
        LinePlan plan = view.body.planOf(line, lineStart, lineEnd);
        String[] pieces = plan.texts();
        if (pieces.length == 0) {
            return;
        }
        float[] xs = plan.xs();
        float endX = view.getPaddingLeft() + xs[xs.length - 1]
                + view.textPaint.measureText(pieces[pieces.length - 1])
                - view.scrollX + view.dp(24);
        canvas.drawText(text, endX, view.lineBaseline(line), view.blamePaint);
    }

    /**
     * La loupe de précision : pendant le traînement d'une poignée OU du
     * traîné-déposé, la ligne de la borne traînée (du point de dépôt)
     * se redessine agrandie au-dessus du doigt — la colonne exacte se
     * lit, le doigt ne la cache pas. Le contenu se peint sous
     * homothétie dans une fenêtre découpée (la teinte de sélection, les
     * jetons, le curseur — la borne traînée EST le curseur, le point
     * de dépôt aussi), le cadre arrondi la borne par-dessus ; la loupe
     * ne vit que le temps du traînement.
     */
    void drawLoupe(Canvas canvas) {
        if (!view.touch.isHandleDragging() && !view.touch.isTextDragging()) {
            return;
        }
        if (view.touch.isTextDragging() && view.touch.dropOffset() < 0) {
            return;
        }
        int offset = Math.min(
                view.touch.isTextDragging() ? view.touch.dropOffset() : view.selection.caret(),
                view.buffer.length());
        int line = view.buffer.lineOfOffset(offset);
        if (view.isHidden(line)) {
            return;
        }
        int lineStart = view.buffer.getLineStart(line);
        int column = offset - lineStart;
        // la loupe se centre sur la borne (le contenu suit), fuit le
        // doigt en hauteur (le doigt cache la ligne, jamais la loupe)
        float centerX = view.getPaddingLeft() + column * view.charWidth - view.scrollX;
        float lineTop = view.getPaddingTop() + view.visibleIndexOf(line) * view.lineHeight - view.scrollY;
        float width = Math.min(view.getWidth() - view.getPaddingLeft() - view.getPaddingRight(),
                view.dp(160));
        float height = view.lineHeight * EditorView.LOUPE_SCALE + view.dp(8);
        float left = view.clampToRange(centerX - width / 2.0f, view.getPaddingLeft(),
                Math.max(view.getPaddingLeft(), view.getWidth() - view.getPaddingRight() - width));
        float top = view.touch.fingerY() - view.dp(12) - height;
        if (top < view.getPaddingTop()) {
            top = Math.min(view.touch.fingerY() + view.dp(12),
                    Math.max(view.getPaddingTop(), view.getHeight() - view.getPaddingBottom() - height));
        }
        // le contenu : la ligne rendue UNE FOIS à l'échelle 1 (hors
        // trame), blittée à l'échelle — le relevé 16 : le pire du
        // geste de copie (16,55, ni moteur ni collecteur) venait des
        // glyphes rastérisés à l'échelle 2 à chaque trame ; le blit
        // ne paie plus que la texture, la première trame non plus
        view.touchActions().ensureLoupeLine(line, lineStart, lineTop);
        float srcLeft = view.clampToRange(
                centerX - width / (2.0f * EditorView.LOUPE_SCALE), view.getPaddingLeft(),
                Math.max(view.getPaddingLeft(),
                        view.getPaddingLeft() + view.loupeLine.getWidth() - width / EditorView.LOUPE_SCALE));
        canvas.save();
        canvas.clipRect(left, top, left + width, top + height);
        // l'assiette : la couleur de fond du thème remplit la découpe
        canvas.drawColor(view.themeBackground);
        android.graphics.Rect source = new android.graphics.Rect(
                (int) srcLeft, 0,
                (int) (srcLeft + width / EditorView.LOUPE_SCALE), (int) view.lineHeight);
        android.graphics.RectF target = new android.graphics.RectF(
                left, top + view.dp(4), left + width, top + height - view.dp(4));
        canvas.drawBitmap(view.loupeLine, source, target, null);
        // la teinte de sélection par-dessus (directe : la région
        // source, à l'échelle)
        if (view.hasSelection()) {
            int selStart = Math.max(view.selectionStart(), lineStart);
            int selEnd = Math.min(view.selectionEnd(), view.buffer.getLineEnd(line));
            if (selEnd > selStart) {
                float tintLeft = left + (view.getPaddingLeft()
                        + (selStart - lineStart) * view.charWidth - srcLeft) * EditorView.LOUPE_SCALE;
                float tintRight = left + (view.getPaddingLeft()
                        + (selEnd - lineStart) * view.charWidth - srcLeft) * EditorView.LOUPE_SCALE;
                canvas.drawRect(tintLeft, top + view.dp(4), tintRight,
                        top + height - view.dp(4), view.layers.selectionPaint());
            }
        }
        // la borne au centre (la loupe s'y centre par construction) :
        // un trait direct, pas de texte à rastériser
        float caretCenter = left + width / 2.0f;
        canvas.drawRect(caretCenter - view.caretWidth * EditorView.LOUPE_SCALE, top + view.dp(4),
                caretCenter, top + height - view.dp(4), view.caretPaint);
        canvas.restore();
        canvas.drawRoundRect(left, top, left + width, top + height,
                view.dp(6), view.dp(6), view.loupeBorder);
    }

    /**
     * L'aperçu flottant du texte traîné : la première ligne de la
     * sélection — raccourcie à une vingtaine de colonnes — flotte
     * dans une pastille teintée SOUS le doigt (la loupe vit au-dessus
     * : elle porte OÙ le texte se pose, la pastille porte QUOI il
     * déplace). Les glyphes sont ceux du texte déjà rendu : le cache
     * du traîné reste chaud, la trame ne paie qu'un drawText court.
     */
    void drawDragPreview(Canvas canvas) {
        if (!view.touch.isTextDragging() || !view.hasSelection()) {
            return;
        }
        int start = view.selectionStart();
        int firstLineEnd = Math.min(view.buffer.getLineEnd(view.buffer.lineOfOffset(start)),
                view.selectionEnd());
        String carried = view.buffer.getText(start, firstLineEnd).trim();
        if (carried.isEmpty()) {
            return;
        }
        String shown = carried.length() > 20
                ? carried.substring(0, 19) + "…" : carried;
        float chipWidth = shown.length() * view.charWidth + view.dp(16);
        float chipHeight = view.lineHeight + view.dp(8);
        float left = view.clampToRange(view.touch.fingerX() - chipWidth / 2.0f, view.getPaddingLeft(),
                Math.max(view.getPaddingLeft(), view.getWidth() - view.getPaddingRight() - chipWidth));
        float top = Math.min(view.touch.fingerY() + view.dp(10),
                Math.max(view.getPaddingTop(), view.getHeight() - view.getPaddingBottom() - chipHeight));
        canvas.drawRoundRect(left, top, left + chipWidth, top + chipHeight,
                view.dp(6), view.dp(6), view.layers.selectionPaint());
        // le texte de la pastille : la couleur par défaut du thème (le
        // pinceau est partagé, ses drapeaux se posent avant l'usage)
        view.textPaint.setColor(view.theme.defaultColor());
        view.textPaint.setFakeBoldText(false);
        canvas.drawText(shown, left + view.dp(8), top + view.dp(4) - view.fontMetrics.top, view.textPaint);
    }
}
