package jo.pigma.editor;

import android.graphics.Canvas;
import jo.pigma.editor.popups.BulbIcon;
import jo.pigma.editor.popups.DiagnosticCard;

/**
 * LE DESSINATEUR DES CARTES (le satellite du paquet de la vue) : les
 * cartes flottantes par-dessus le texte, l'ampoule du diagnostic, la
 * barre de sélection et ses compagnes, le popup d'information et sa
 * carte de renommage — chacun se pose à sa ligne et s'y dessine. Le
 * dessinateur lit l'état de la vue par le champ (la visibilité de
 * paquet y paie l'accès), la trame de la vue l'appelle à son rang.
 */
final class CardsDrawer {

    /** La vue porte l'état que le dessinateur lit. */
    private final EditorView view;

    /** Le dessinateur naît au sein de la vue qu'il dessert. */
    CardsDrawer(EditorView view) {
        this.view = view;
    }

    /** Le défilement de la trame d'avant (les flots s'y translatent — la carte colle au texte). */
    private float frameScrollX;

    /** Le défilement de la trame d'avant (les flots s'y translatent). */
    private float frameScrollY;

    /**
     * LES POPUPS ANIMENT-ELLES ? — le flot d'une carte vers sa pose
     * neuve (le retour du terrain : « une animation plus fluide »), ou
     * le clignotement d'un champ délégué (une barre à champ vit : son
     * curseur clignote). La vue y réclame la trame suivante (le
     * clignote et le flot se portent par les trames, jamais de fil
     * d'horloge — la leçon du paquetage).
     */
    boolean popupsAnimating() {
        return (view.usageCard != null && view.usageCard.isShown() && view.usageCard.floating())
                || (view.targetCard != null && view.targetCard.isShown() && view.targetCard.floating())
                || (view.problemsCard != null && view.problemsCard.isShown() && view.problemsCard.floating())
                || (view.clipboardCard != null && view.clipboardCard.isShown() && view.clipboardCard.floating())
                || (view.structureCard != null && view.structureCard.isShown() && view.structureCard.floating())
                || (view.importBubbleCard != null && view.importBubbleCard.isShown() && view.importBubbleCard.floating())
                || (view.numberTweakCard != null && view.numberTweakCard.isShown() && view.numberTweakCard.floating())
                || (view.previewCard != null && view.previewCard.isShown() && view.previewCard.floating())
                || (view.gotoCard != null && view.gotoCard.isShown() && view.gotoCard.floating())
                || (view.recentCard != null && view.recentCard.isShown() && view.recentCard.floating())
                || (view.renamePreviewCard != null && view.renamePreviewCard.isShown() && view.renamePreviewCard.floating())
                || (view.aiDiffCard != null && view.aiDiffCard.isShown() && view.aiDiffCard.floating())
                || (view.surroundCard != null && view.surroundCard.isShown() && view.surroundCard.floating())
                || (view.snippetCard != null && view.snippetCard.isShown() && view.snippetCard.floating())
                || (view.completionCard != null && view.completionCard.isShown() && view.completionCard.floating())
                || (view.searchBar != null && view.searchBar.isShown())
                || (view.gotoBar != null && view.gotoBar.isShown())
                || (view.renameBar != null && view.renameBar.isShown())
                || (view.aiEditBar != null && view.aiEditBar.isShown());
    }

    /**
     * LES CARTES FLOTTANTES : les barres et cartes posées au caret
     * (la recherche, l'aller-à, le renommage, la barre d'instruction
     * de l'assistant, les usages, les cibles, les problèmes, le
     * presse-papiers, la structure, la bulle de l'import, la
     * définition en aperçu, l'aller au symbole, les fichiers
     * récents, l'aperçu du renommage, l'entourer de, les extraits)
     * glissent à leur pose nouvelle (au flot), par-dessus tout —
     * le clavier délégué, la pose se recalcule ici : le caret les
     * suit, le harnais la lit.
     */
    void drawFloatingCards(Canvas canvas) {
        // LE DÉFILEMENT TRANSLATE LES FLOTS AVANT LA POSE (le retour
        // du terrain : « quand je Scrolle, il bouge » — la carte
        // ancrée au texte doit COLLER à son ancre au défilement, pas
        // y glisser en retard) : chaque flot vivant se décale du
        // delta du défilement AVANT que la pose de la trame ne se
        // calcule — la pose qui ne doit qu'au défilement n'y fait
        // naître AUCUN glissement, celle du caret y garde SA course
        shiftFloatsForScroll();
        // les cartes de recherche et d'aller-à, par-dessus tout :
        // dessinées dans la vue, posées au
        // caret, le clavier délégué (la pose se recalcule ici : le
        // caret les suit, le harnais la lit)
        if (view.searchBar != null && view.searchBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des view.popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(view.searchBar.floatOffsetX(), view.searchBar.floatOffsetY());
            view.searchBar.draw(canvas, view.popupMetrics());
            canvas.restore();
        }
        if (view.gotoBar != null && view.gotoBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des view.popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(view.gotoBar.floatOffsetX(), view.gotoBar.floatOffsetY());
            view.gotoBar.draw(canvas, view.popupMetrics());
            canvas.restore();
        }
        // la carte de renommage, par-dessus tout elle aussi : posée au
        // caret, le clavier délégué — la pose se recalcule ici, le
        // caret la suit (le harnais la lit)
        if (view.renameBar != null && view.renameBar.isShown()) {
            // AU FLOT : la barre glisse à sa pose nouvelle au lieu d'y
            // sauter (le retour du terrain — « l'animation des view.popups
            // recherche et aller a la ligne n'est pas fluide »)
            int flotSave = canvas.save();
            canvas.translate(view.renameBar.floatOffsetX(), view.renameBar.floatOffsetY());
            view.renameBar.draw(canvas, view.popupMetrics());
            canvas.restore();
        }
        // LA BARRE D'INSTRUCTION DE L'ASSISTANT, par-dessus tout elle
        // aussi : posée au caret, le clavier délégué — la pose se
        // recalcule ici, le caret la suit (le harnais la lit)
        if (view.aiEditBar != null && view.aiEditBar.isShown()) {
            int flotSave = canvas.save();
            canvas.translate(view.aiEditBar.floatOffsetX(), view.aiEditBar.floatOffsetY());
            view.aiEditBar.draw(canvas, view.popupMetrics());
            canvas.restore();
        }
        // la carte des usages, par-dessus tout : posée au caret, la
        // rangée choisie y navigue (le harnais la lit)
        if (view.usageCard != null && view.usageCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.usageCard.floatOffsetX(), view.usageCard.floatOffsetY());
            view.usageCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        // les QUATRE nouvelles (le choix de cibles/la liste des problèmes/l'historique du presse-papiers/la structure du fichier du rapport) : posées au
        // caret pareillement — le choix de cibles, la liste des
        // problèmes, l'historique du presse-papiers, la structure (sa
        // ligne courante se lit au caret)
        if (view.targetCard != null && view.targetCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.targetCard.floatOffsetX(), view.targetCard.floatOffsetY());
            view.targetCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.problemsCard != null && view.problemsCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.problemsCard.floatOffsetX(), view.problemsCard.floatOffsetY());
            view.problemsCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.clipboardCard != null && view.clipboardCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.clipboardCard.floatOffsetX(), view.clipboardCard.floatOffsetY());
            view.clipboardCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.structureCard != null && view.structureCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.structureCard.floatOffsetX(),
                    view.structureCard.floatOffsetY());
            view.structureCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    caretLineIndex, view.popupMetrics());
            canvas.restore();
        }
        // LES SEPT NOUVELLES du plan des view.popups,
        // posées au caret pareillement : la bulle de l'import (AU-DESSUS
        // DU MOT — la leçon de la pastille du diagnostic), la
        // définition en aperçu, l'aller au symbole, les fichiers
        // récents, l'aperçu du renommage, l'entourer de, les extraits
        if (view.importBubbleCard != null && view.importBubbleCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.importBubbleCard.floatOffsetX(), view.importBubbleCard.floatOffsetY());
            view.importBubbleCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.previewCard != null && view.previewCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.previewCard.floatOffsetX(), view.previewCard.floatOffsetY());
            view.previewCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        // LA PASTILLE DU NOMBRE : posée AU-DESSUS de la ligne du
        // littéral, CENTRÉE sur le nombre (la leçon de la référence :
        // sa pastille y vit centrée au-dessus du littéral — jamais au
        // bord gauche du nombre qui la pousserait loin de lui sur un
        // nombre avancé dans la rangée) — la complétion et l'aide aux
        // paramètres parlent d'abord (la pastille se met en retrait),
        // la ligne hors fenêtre la range
        if (view.numberTweakCard != null && view.numberTweakCard.isShown()) {
            if ((view.completionCard != null && view.completionCard.isShown())
                    || (view.signatureCard != null && view.signatureCard.isShown())) {
                view.popups.dismiss(view.numberTweakCard);
            } else if (view.numberTweakCard.literal() != null) {
                int numberLine = view.buffer.lineOfOffset(
                        Math.min(view.numberTweakCard.literal().start(),
                                view.buffer.length()));
                if (view.isHidden(numberLine)) {
                    view.popups.dismiss(view.numberTweakCard);
                } else {
                    int numberLineStart = view.buffer.getLineStart(numberLine);
                    float anchorTop = view.getPaddingTop()
                            + view.visibleIndexOf(numberLine) * view.lineHeight
                            - view.scrollY;
                    float middle = (view.numberTweakCard.literal().start()
                            + view.numberTweakCard.literal().end()) / 2.0f
                            - numberLineStart;
                    float anchorX = view.getPaddingLeft()
                            + middle * view.charWidth - view.scrollX;
                    int flotSave = canvas.save();
                    canvas.translate(view.numberTweakCard.floatOffsetX(),
                            view.numberTweakCard.floatOffsetY());
                    view.numberTweakCard.draw(canvas, anchorTop,
                            anchorTop + view.lineHeight, anchorX,
                            view.popupMetrics());
                    canvas.restore();
                    // le pop d'entrée vit : la trame suivante se
                    // réclame (la même recette que les autres cartes)
                    if (view.numberTweakCard.isPopAnimating()) {
                        view.invalidate();
                    }
                }
            } else if (view.numberTweakCard.boolLiteral() != null) {
                // L'INTERRUPTTEUR BOOLÉEN (le « true/false → switch » du
                // plan H) : la même ligne, le même CENTRE sur le mot
                int boolLine = view.buffer.lineOfOffset(
                        Math.min(view.numberTweakCard.boolLiteral().start(),
                                view.buffer.length()));
                if (view.isHidden(boolLine)) {
                    view.popups.dismiss(view.numberTweakCard);
                } else {
                    int boolLineStart = view.buffer.getLineStart(boolLine);
                    float anchorTop = view.getPaddingTop()
                            + view.visibleIndexOf(boolLine) * view.lineHeight
                            - view.scrollY;
                    float middle = (view.numberTweakCard.boolLiteral().start()
                            + view.numberTweakCard.boolLiteral().end()) / 2.0f
                            - boolLineStart;
                    float anchorX = view.getPaddingLeft()
                            + middle * view.charWidth - view.scrollX;
                    int flotSave = canvas.save();
                    canvas.translate(view.numberTweakCard.floatOffsetX(),
                            view.numberTweakCard.floatOffsetY());
                    view.numberTweakCard.draw(canvas, anchorTop,
                            anchorTop + view.lineHeight, anchorX,
                            view.popupMetrics());
                    canvas.restore();
                    if (view.numberTweakCard.isPopAnimating()) {
                        view.invalidate();
                    }
                }
            }
        }
        if (view.gotoCard != null && view.gotoCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.gotoCard.floatOffsetX(), view.gotoCard.floatOffsetY());
            view.gotoCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.recentCard != null && view.recentCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.recentCard.floatOffsetX(), view.recentCard.floatOffsetY());
            view.recentCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.renamePreviewCard != null && view.renamePreviewCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.renamePreviewCard.floatOffsetX(), view.renamePreviewCard.floatOffsetY());
            view.renamePreviewCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        // L'APERÇU DE LA MODIFICATION DE L'ASSISTANT (B3), posé au
        // caret pareillement : la proposition s'y lit (Avant / Après),
        // les verdicts y vivent
        if (view.aiDiffCard != null && view.aiDiffCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.aiDiffCard.floatOffsetX(), view.aiDiffCard.floatOffsetY());
            view.aiDiffCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.surroundCard != null && view.surroundCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.surroundCard.floatOffsetX(), view.surroundCard.floatOffsetY());
            view.surroundCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
        if (view.snippetCard != null && view.snippetCard.isShown()) {
            int caretLineIndex = view.buffer.lineOfOffset(
                    Math.min(view.selection.caret(), view.buffer.length()));
            float caretTop = view.getPaddingTop()
                    + view.visibleIndexOf(caretLineIndex) * view.lineHeight - view.scrollY;
            // AU FLOT : la carte glisse à sa pose nouvelle au lieu
            // d'y sauter (le retour du terrain)
            int flotSave = canvas.save();
            canvas.translate(view.snippetCard.floatOffsetX(), view.snippetCard.floatOffsetY());
            view.snippetCard.draw(canvas, caretTop, caretTop + view.lineHeight,
                    view.popupMetrics());
            canvas.restore();
        }
    }

    /**
     * LE DÉFILEMENT DE LA TRAME SE REPORT AUX FLOTS : le delta du
     * défilement depuis la trame d'avant se transpose à toute carte
     * flottante vivante — l'ancre document ne bouge pas, la carte y
     * reste collée ; l'ancre vue (le caret) qui a AUSSI bougé garde
     * sa course de glissement sur la différence.
     */
    private void shiftFloatsForScroll() {
        float dx = frameScrollX - view.scrollX;
        float dy = frameScrollY - view.scrollY;
        frameScrollX = view.scrollX;
        frameScrollY = view.scrollY;
        if (dx == 0.0f && dy == 0.0f) {
            return;
        }
        // LES BARRES À CHAMP d'abord : elles vivent au caret
        // pareillement — le pur défilement n'y fait naître aucun flot
        if (view.searchBar != null && view.searchBar.isShown()) {
            view.searchBar.shiftFloat(dx, dy);
        }
        if (view.gotoBar != null && view.gotoBar.isShown()) {
            view.gotoBar.shiftFloat(dx, dy);
        }
        if (view.renameBar != null && view.renameBar.isShown()) {
            view.renameBar.shiftFloat(dx, dy);
        }
        if (view.aiEditBar != null && view.aiEditBar.isShown()) {
            view.aiEditBar.shiftFloat(dx, dy);
        }
        shiftIfShown(view.usageCard, dx, dy);
        shiftIfShown(view.targetCard, dx, dy);
        shiftIfShown(view.problemsCard, dx, dy);
        shiftIfShown(view.clipboardCard, dx, dy);
        shiftIfShown(view.structureCard, dx, dy);
        shiftIfShown(view.importBubbleCard, dx, dy);
        shiftIfShown(view.numberTweakCard, dx, dy);
        shiftIfShown(view.previewCard, dx, dy);
        shiftIfShown(view.gotoCard, dx, dy);
        shiftIfShown(view.recentCard, dx, dy);
        shiftIfShown(view.renamePreviewCard, dx, dy);
        shiftIfShown(view.aiDiffCard, dx, dy);
        shiftIfShown(view.surroundCard, dx, dy);
        shiftIfShown(view.snippetCard, dx, dy);
    }

    /** La carte vivante se décale du delta du défilement (la morte n'y touche pas). */
    private static void shiftIfShown(jo.pigma.editor.popups.CardBase card,
            float dx, float dy) {
        if (card != null && card.isShown()) {
            card.shiftFloat(dx, dy);
        }
    }

    /**
     * La popup d'info ancrée : un rectangle arrondi au-dessus de la
     * ligne d'ancrage (sous elle sans la place), borné aux bords de la
     * vue, le texte coupé à la largeur disponible — elle se dessine en
     * dernier, par-dessus le bandeau.
     */
    void drawInfoPopup(Canvas canvas) {
        if (view.infoPopup.text() == null && !view.infoPopup.isAnimating()) {
            return;
        }
        if (view.infoPopup.text() != null) {
            float anchorTop = view.getPaddingTop()
                    + view.visibleIndexOf(view.infoPopup.line()) * view.lineHeight - view.scrollY;
            // la barre de sélection vit : la documentation s'y empile —
            // la popup s'ancre au-dessus de la barre (le « i » l'a ouverte
            // sur la sélection)
            if (view.selectionBar.isShown()) {
                anchorTop = Math.min(anchorTop, view.selectionBar.poseY());
            }
            view.infoPopup.draw(canvas, anchorTop, view.popupMetrics());
        } else {
            // la sortie se joue sur la dernière pose (les ancrages ne
            // servent plus)
            view.infoPopup.draw(canvas, 0.0f, view.popupMetrics());
        }
    }

    /**
     * Dessine la pastille du diagnostic : l'AMPOULE au trait — LA MÊME
     * que l'étage des correctifs de la carte (le retour du terrain :
     * le petit icône du trait diagnostiqué doit ouvrir la même lecture
     * que la carte — le corps en cercle, le culot en barres, l'encre à
     * l'accent) — vivant AU-DESSUS DU MOT diagnostiqué (la leçon de la
     * référence : son ampoule flotte au-dessus du curseur ; la
     * gouttière porte déjà LE marqueur du diagnostic — la pastille
     * n'y parle plus de la ligne, elle parle du mot). Elle NAÎT par
     * le POP de la référence : l'échelle part de la MOITIÉ, ancrée
     * au pied de la pastille (elle monte depuis la ligne vers le
     * mot), l'opacité suit — le ressort amorti y joue sa signature.
     * Elle meurt à son échéance, le dessin ne la rend plus.
     */
    void drawDiagnosticBadge(Canvas canvas) {
        if (view.diagnosticBadgeLine < 0
                || System.nanoTime() > view.diagnosticBadgeUntilNanos
                || view.isHidden(view.diagnosticBadgeLine)) {
            return;
        }
        float cx = view.touchActions().diagnosticBadgeCenterX();
        float cy = view.touchActions().diagnosticBadgeCenterY();
        float side = view.dp(18);
        // LA COULEUR SUIT LA SÉVITÉ (le retour du terrain : « change
        // la couleur de l'ampoule pour rouge si erreur et jaune si
        // warn ») : l'ERREUR parle ROUGE, l'avertissement JAUNE —
        // la teinte se repose à CHAQUE trame (le pinceau est partagé,
        // l'accent y revient pour les severités muettes)
        int bulbColor = view.popupStyle.accentArgb();
        if (view.diagnosticBadgeSeverity == DiagnosticCard.SEVERITY_ERROR) {
            bulbColor = 0xFFF44336;
        } else if (view.diagnosticBadgeSeverity == DiagnosticCard.SEVERITY_WARNING) {
            bulbColor = 0xFFFFC107;
        }
        view.badgeBulbPaint.setColor(bulbColor);
        // le pop de naissance (la référence : l'échelle part de la
        // moitié, ancrée AU PIED de la pastille — l'ampoule monte
        // depuis la ligne vers le mot), le fondu au-dessus
        float scale = view.badgePop.scale();
        float alpha = view.badgePop.alpha();
        int save = canvas.save();
        if (scale != 1.0f) {
            float pivotY = cy + side / 2.0f;
            canvas.translate(cx, pivotY);
            canvas.scale(scale, scale);
            canvas.translate(-cx, -pivotY);
        }
        canvas.saveLayerAlpha(cx - side, cy - side, cx + side, cy + side,
                Math.max(0, Math.min(255, (int) (alpha * 255.0f))));
        BulbIcon.draw(canvas, view.badgeBulbPaint, cx, cy, side);
        canvas.restore();
        canvas.restore();
        if (view.badgePop.isRunning()) {
            view.invalidate();
        }
    }

    /**
     * LA CARTE DE RETOUR d'un changement : au bord de la gouttière, à
     * la première ligne VISIBLE de son étirement. Elle se peint HORS de
     * la barre de sélection (elle y vivait derrière le retour anticipé
     * « aucune barre » : sans sélection la carte ne s'affichait jamais)
     * et suit le défilement tant qu'elle vit.
     */
    void drawRevertCard(Canvas canvas) {
        if (!view.revertCard.isShown() || view.revertCard.change() == null
                || view.buffer.getLineCount() <= 0) {
            return;
        }
        int lastLine = view.buffer.getLineCount() - 1;
        int from = Math.max(0, Math.min(view.revertCard.change().newStart(), lastLine));
        int to = Math.max(from, Math.min(view.revertCard.change().newEnd() - 1, lastLine));
        float revertTop = view.getPaddingTop()
                + view.visibleIndexOf(from) * view.lineHeight - view.scrollY;
        float revertBottom = view.getPaddingTop()
                + (view.visibleIndexOf(to) + 1) * view.lineHeight - view.scrollY;
        view.revertCard.draw(canvas, revertTop, revertBottom, view.getPaddingLeft(),
                view.popupMetrics());
    }

    /**
     * La barre de sélection, sa carte de débordement et sa carte
     * d'historique, par-dessus tout : posées sur la sélection,
     * re-posées à chaque trame — la sélection bouge, les cartes la
     * suivent.
     */
    void drawSelectionBar(Canvas canvas) {
        drawRevertCard(canvas);
        if (!view.selectionBar.isShown() && !view.overflowCard.isShown()
                && !view.historyCard.isShown()) {
            return;
        }
        float top = view.selectionTopPx();
        float bottom = view.selectionBottomPx();
        float centerX = view.selectionCenterX();
        if (view.historyCard.isShown()) {
            view.historyCard.draw(canvas, view.selectionBar.poseY(), bottom, centerX,
                    view.popupMetrics());
        }
        if (view.overflowCard.isShown()) {
            view.overflowCard.draw(canvas, view.selectionBar.poseY(), bottom, centerX,
                    view.popupMetrics());
        }
        view.selectionBar.draw(canvas, top, bottom, centerX, view.popupMetrics());
    }

    /**
     * La carte de signature : l'aide aux paramètres au caret — la
     * pose se recalcule au dessin, le caret la suit.
     */
    void drawSignatureCard(Canvas canvas) {
        view.signatureCard.draw(canvas, view.popupMetrics());
        // le pop d'entrée vit (fondu, échelle, montée) : la trame
        // suivante se réclame — sans fil d'horloge, la trame portante
        // anime (la même recette que la complétion)
        if (view.signatureCard.isPopAnimating()) {
            view.invalidate();
        }
    }

    /**
     * La carte de diagnostic : les erreurs et avertissements de la
     * ligne ancrée — posée sous la ligne (au-dessus sans la place),
     * bornée aux murs.
     */
    void drawDiagnosticCard(Canvas canvas) {
        if (!view.diagnosticCard.isShown()) {
            return;
        }
        int line = Math.min(view.diagnosticCard.line(),
                Math.max(0, view.buffer.getLineCount() - 1));
        float top = view.getPaddingTop()
                + view.visibleIndexOf(line) * view.lineHeight - view.scrollY;
        view.diagnosticCard.draw(canvas, top, top + view.lineHeight, view.popupMetrics());
    }

    /**
     * La carte d'actions rapides : l'ampoule de la gouttière y ouvre
     * les actions de la ligne ancrée — posée sous la ligne
     * (au-dessus sans la place), bornée aux murs.
     */
    void drawQuickActionCard(Canvas canvas) {
        if (!view.quickActionCard.isShown()) {
            return;
        }
        int line = Math.min(view.quickActionCard.line(),
                Math.max(0, view.buffer.getLineCount() - 1));
        float top = view.getPaddingTop()
                + view.visibleIndexOf(line) * view.lineHeight - view.scrollY;
        view.quickActionCard.draw(canvas, top, top + view.lineHeight, view.popupMetrics());
    }
}
