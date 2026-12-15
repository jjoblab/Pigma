package jo.pigma.editor;

import android.view.MotionEvent;
import java.util.List;
import jo.pigma.editor.changes.LineChange;
import jo.pigma.editor.gutter.Minimap;

/**
 * LE ROUTEUR DES GESTES (le satellite du paquet de la vue) : le contact
 * du doigt y arrive, le verdict s'y rend du plus précis au plus général —
 * la carte d'abord (le doigt tombé sur elle s'y consomme), le badge, la
 * loupe, les poignées de sélection, le texte traîné, le pincement, la
 * glissade d'inertie et le bornage du défilement. Le routeur lit l'état
 * de la vue par le champ (la visibilité de paquet y paie l'accès), la
 * vue garde les overrides Android qui délèguent.
 */
final class TouchRouter {

    /** La vue porte l'état que le routeur lit. */
    private final EditorView view;

    /** Le routeur naît au sein de la vue qu'il dessert. */
    TouchRouter(EditorView view) {
        this.view = view;
    }

    /**
     * LE TRI DES CARTES À LA DESCENTE DU DOIGT : les cartes vivantes,
     * dessinées dans la vue — le doigt qui tombe SUR une carte lui
     * appartient (elle agit et le geste entier se consomme) ; le
     * doigt hors des cartes poursuit sa vie vers l'éditeur (le caret
     * bouge, la sélection suit). Les cartes ancrées au caret se
     * rangent d'abord (usages, sélecteur, cibles, problèmes,
     * presse-papiers, structure, les sept du plan des view.popups,
     * l'aperçu de l'assistant) : une carte posée au caret d'avant ne
     * doit jamais manger le tap qui vise le texte — le tap qui la
     * VISE la rouvre.
     *
     * @param event l'événement de la descente du doigt
     * @return vrai si le geste appartient à une carte (le geste se
     *         consomme), faux s'il poursuit vers l'éditeur
     */
    boolean cardTouchAtDown(MotionEvent event) {
        // LES CARTES ANCRAU CARET SE RANGENT D'ABORD (usages,
        // sélecteur) : une carte posée au caret d'avant ne doit
        // jamais manger le tap qui vise le texte ou une autre
        // carte — le tap qui la VISE la rouvre (le picker au
        // littéral, les usages au débordement)
        boolean caretOnUsage = view.usageCard != null && view.usageCard.isShown()
                && view.usageCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnPicker = view.colorPickerCard != null
                && view.colorPickerCard.isShown()
                && view.colorPickerCard.onTouchArea(event.getX(),
                        event.getY(), event.getActionMasked());
        boolean caretOnTarget = view.targetCard != null && view.targetCard.isShown()
                && view.targetCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnProblems = view.problemsCard != null
                && view.problemsCard.isShown()
                && view.problemsCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnClipboard = view.clipboardCard != null
                && view.clipboardCard.isShown()
                && view.clipboardCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnStructure = view.structureCard != null
                && view.structureCard.isShown()
                && view.structureCard.onTouchArea(event.getX(), event.getY());
        // LES SEPT NOUVELLES du plan des view.popups (l'import, la
        // définition en aperçu, l'aller au symbole, les fichiers
        // récents, l'aperçu du renommage, l'entourer de, les
        // extraits) : posées au caret pareillement — le tap qui
        // les VISE les prend, le tap ailleurs les range
        boolean caretOnImport = view.importBubbleCard != null
                && view.importBubbleCard.isShown()
                && view.importBubbleCard.onTouchArea(event.getX(), event.getY());
        // LA PASTILLE DU NOMBRE : posée au littéral pareillement — le
        // tap qui la VISE arme sa zone (le cran, la poignée), le tap
        // ailleurs la range
        boolean caretOnNumberTweak = view.numberTweakCard != null
                && view.numberTweakCard.isShown()
                && view.numberTweakCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnPreview = view.previewCard != null
                && view.previewCard.isShown()
                && view.previewCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnGoto = view.gotoCard != null && view.gotoCard.isShown()
                && view.gotoCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnRecent = view.recentCard != null
                && view.recentCard.isShown()
                && view.recentCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnRenamePreview = view.renamePreviewCard != null
                && view.renamePreviewCard.isShown()
                && view.renamePreviewCard.onTouchArea(event.getX(), event.getY());
        // L'APERÇU DE L'ASSISTANT (B3) : posé au caret pareillement
        // — le tap qui le VISE le prend, le tap ailleurs le range
        // (la proposition rejetée se jette)
        boolean caretOnAiDiff = view.aiDiffCard != null
                && view.aiDiffCard.isShown()
                && view.aiDiffCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnSurround = view.surroundCard != null
                && view.surroundCard.isShown()
                && view.surroundCard.onTouchArea(event.getX(), event.getY());
        boolean caretOnSnippet = view.snippetCard != null
                && view.snippetCard.isShown()
                && view.snippetCard.onTouchArea(event.getX(), event.getY());
        if (!caretOnUsage) {
            view.popups.dismiss(view.usageCard);
        }
        if (!caretOnPicker) {
            view.popups.dismiss(view.colorPickerCard);
        }
        if (!caretOnTarget) {
            view.popups.dismiss(view.targetCard);
        }
        if (!caretOnProblems) {
            view.popups.dismiss(view.problemsCard);
        }
        if (!caretOnClipboard) {
            view.popups.dismiss(view.clipboardCard);
        }
        if (!caretOnStructure) {
            view.popups.dismiss(view.structureCard);
        }
        if (!caretOnImport) {
            view.popups.dismiss(view.importBubbleCard);
        }
        if (!caretOnNumberTweak) {
            view.popups.dismiss(view.numberTweakCard);
        }
        if (!caretOnPreview) {
            view.popups.dismiss(view.previewCard);
        }
        if (!caretOnGoto) {
            view.popups.dismiss(view.gotoCard);
        }
        if (!caretOnRecent) {
            view.popups.dismiss(view.recentCard);
        }
        if (!caretOnRenamePreview) {
            view.popups.dismiss(view.renamePreviewCard);
        }
        if (!caretOnAiDiff) {
            view.popups.dismiss(view.aiDiffCard);
        }
        if (!caretOnSurround) {
            view.popups.dismiss(view.surroundCard);
        }
        if (!caretOnSnippet) {
            view.popups.dismiss(view.snippetCard);
        }
        boolean touchedSearch = view.searchBar != null && view.searchBar.isShown()
                && view.searchBar.onTouchArea(event.getX(), event.getY());
        boolean touchedGoto = !touchedSearch && view.gotoBar != null && view.gotoBar.isShown()
                && view.gotoBar.onTouchArea(event.getX(), event.getY());
        boolean touchedRename = !touchedSearch && !touchedGoto
                && view.renameBar != null && view.renameBar.isShown()
                && view.renameBar.onTouchArea(event.getX(), event.getY());
        boolean touchedAiEdit = !touchedSearch && !touchedGoto && !touchedRename
                && view.aiEditBar != null && view.aiEditBar.isShown()
                && view.aiEditBar.onTouchArea(event.getX(), event.getY());
        // la barre et ses cartes ne prennent le doigt que d'une
        // sélection VIVANTE : une sélection morte sans trame
        // intermédiaire y laisserait une barre périmée — le doigt
        // passerait à travers le texte (la sélection se range à
        // la trame suivante, la barre l'ignore entre-temps)
        boolean selectionAlive = view.hasSelection() && !view.touch.isHandleDragging();
        boolean touchedCompletion = view.completionCard != null && view.completionCard.isShown()
                && view.completionCard.onTouchArea(event.getX(), event.getY());
        boolean touchedSignature = view.signatureCard != null && view.signatureCard.isShown()
                && view.signatureCard.onTouchArea(event.getX(), event.getY());
        view.downOnCard = touchedSearch || touchedGoto || touchedRename || touchedAiEdit
                || touchedCompletion || touchedSignature
                || (view.historyCard != null && view.historyCard.isShown() && selectionAlive
                        && view.historyCard.onTouchArea(event.getX(), event.getY()))
                || (view.revertCard != null && view.revertCard.isShown()
                        && view.revertCard.onTouchArea(event.getX(), event.getY()))
                || (view.usageCard != null && view.usageCard.isShown()
                        && view.usageCard.onTouchArea(event.getX(), event.getY()))
                || (view.colorPickerCard != null && view.colorPickerCard.isShown()
                        && view.colorPickerCard.onTouchArea(event.getX(),
                                event.getY(), event.getActionMasked()))
                || (view.targetCard != null && view.targetCard.isShown()
                        && view.targetCard.onTouchArea(event.getX(), event.getY()))
                || (view.problemsCard != null && view.problemsCard.isShown()
                        && view.problemsCard.onTouchArea(event.getX(), event.getY()))
                || (view.clipboardCard != null && view.clipboardCard.isShown()
                        && view.clipboardCard.onTouchArea(event.getX(), event.getY()))
                || (view.structureCard != null && view.structureCard.isShown()
                        && view.structureCard.onTouchArea(event.getX(), event.getY()))
                || (view.importBubbleCard != null && view.importBubbleCard.isShown()
                        && view.importBubbleCard.onTouchArea(event.getX(), event.getY()))
                || caretOnNumberTweak
                || (view.previewCard != null && view.previewCard.isShown()
                        && view.previewCard.onTouchArea(event.getX(), event.getY()))
                || (view.gotoCard != null && view.gotoCard.isShown()
                        && view.gotoCard.onTouchArea(event.getX(), event.getY()))
                || (view.recentCard != null && view.recentCard.isShown()
                        && view.recentCard.onTouchArea(event.getX(), event.getY()))
                || (view.renamePreviewCard != null && view.renamePreviewCard.isShown()
                        && view.renamePreviewCard.onTouchArea(event.getX(), event.getY()))
                || (view.aiDiffCard != null && view.aiDiffCard.isShown()
                        && view.aiDiffCard.onTouchArea(event.getX(), event.getY()))
                || (view.surroundCard != null && view.surroundCard.isShown()
                        && view.surroundCard.onTouchArea(event.getX(), event.getY()))
                || (view.snippetCard != null && view.snippetCard.isShown()
                        && view.snippetCard.onTouchArea(event.getX(), event.getY()))
                || (view.diagnosticCard != null && view.diagnosticCard.isShown()
                        && view.diagnosticCard.onTouchArea(event.getX(), event.getY()))
                || (view.quickActionCard != null && view.quickActionCard.isShown()
                        && view.quickActionCard.onTouchArea(event.getX(), event.getY()))
                || (view.selectionBar != null && view.selectionBar.isShown() && selectionAlive
                        && view.selectionBar.onTouchArea(event.getX(), event.getY()))
                || (view.overflowCard != null && view.overflowCard.isShown() && selectionAlive
                        && view.overflowCard.onTouchArea(event.getX(), event.getY()));
        if (view.downOnCard) {
            // le doigt vise un CHAMP de la carte : le clavier se
            // lève — la carte ne prend jamais le focus, le clavier
            // reste à l'éditeur qui route les frappes à la carte
            if ((touchedSearch && view.searchBar.keyboardWanted())
                    || (touchedGoto && view.gotoBar.keyboardWanted())
                    || (touchedRename && view.renameBar.keyboardWanted())
                    || (touchedAiEdit && view.aiEditBar.keyboardWanted())) {
                view.imeReporter().openKeyboard();
            }
            // le geste naît PROPRE : le tap n'a pas encore traîné
            // (la traîne y naîtra au MOVE au-delà du seuil — l'appui
            // s'y retient, le view.touch du texte n'y vit pas)
            view.cardDragged = false;
            view.cardLastY = event.getY();
            view.cardDownX = event.getX();
            view.cardDownY = event.getY();
            // LE LONG-APPUI SUR LA CARTE DE SIGNATURE la GONFLE (la référence :
            // le peek révèle la signature ENTIÈRE + la documentation) — le
            // timeout du long-appui du système (500 ms) ; le relâchement le
            // GARDE, le tap suivant le replie, la traîne le retire
            view.removeCallbacks(view.signaturePeek);
            if (touchedSignature) {
                view.postDelayed(view.signaturePeek, 500L);
            }
            // LA RÉPÉTITION DE L'APPUI TENU sur un cran de la pastille
            // du nombre : le premier cran s'y diffère, les suivants
            // s'y accélèrent (la poignée n'y vit pas — son glissement
            // se joue à la traîne)
            view.removeCallbacks(view.numberTweakRepeat);
            if (caretOnNumberTweak && view.numberTweakCard.onStepButton()) {
                view.postDelayed(view.numberTweakRepeat,
                        view.numberTweakCard.firstRepeatDelay());
            }
            return true;
        }
        return false;
    }

    /**
     * LE GESTE APPARTIENT À SA CARTE : les MOVE y suivent le doigt
     * (le champ et la bande du sélecteur de couleur y vivent — la
     * teinte change à CHAQUE cran), l'UP y clôt (la rangée armée
     * des usages s'y joue, la cellule de palette s'applique) — SAUF
     * la traîne au-delà du seuil : le geste dévienu TIR ne joue
     * plus sa rangée au relâchement (le défaut du terrain : le tir
     * qui visait le défilement jouait sa rangée — « c'est dismiss
     * direct »), il DÉFILE la liste à la place (px par px, borné
     * aux murs). La copie choisie de l'historique du presse-papiers
     * se colle au caret au relâchement.
     *
     * @param event l'événement du geste en cours
     */
    void routeCardGesture(MotionEvent event) {
        // LE GESTE APPARTIENT À SA CARTE : les MOVE y suivent le
        // doigt (le champ et la bande du sélecteur de couleur y
        // vivent — la teinte change à CHAQUE cran), l'UP y clôt
        // (la rangée armée des usages s'y joue, la cellule de
        // palette s'applique) — SAUF la traîne au-delà du seuil : le
        // geste dévienu TIR ne joue plus sa rangée au relâchement
        // (le défaut du terrain : le tir qui visait le défilement
        // jouait sa rangée — « c'est dismiss direct »), il DÉFILE
        // la liste à la place (px par px, borné aux murs)
        if (view.colorPickerCard != null && view.colorPickerCard.isShown()) {
            view.colorPickerCard.onTouchArea(event.getX(), event.getY(),
                    event.getActionMasked());
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // LA POIGNÉE DE LA PASTILLE DU NOMBRE : la traîne
            // horizontale y vit à ELLE (un cran par tranche de 6 dp,
            // jamais le défilement des listes)
            if (view.numberTweakCard != null && view.numberTweakCard.dragging()) {
                if (view.numberTweakCard.onMove(event.getX())) {
                    view.invalidate();
                }
            }
            if (!view.cardDragged
                    && (Math.abs(event.getX() - view.cardDownX) > view.touchSlop()
                    || Math.abs(event.getY() - view.cardDownY) > view.touchSlop())) {
                view.cardDragged = true;
                // la traîne retire le gonflement en attente (un doigt qui
                // défile ne gonfle pas l'aperçu)
                view.removeCallbacks(view.signaturePeek);
            }
            if (view.cardDragged) {
                float dy = event.getY() - view.cardLastY;
                if (!(view.numberTweakCard != null && view.numberTweakCard.dragging())
                        && cardListScrolled(dy)) {
                    view.invalidate();
                }
            }
            view.cardLastY = event.getY();
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // le relâchement (ou l'annulation du parent) retire le gonflement
            // en attente — le tien du doigt reste, le tap suivant le replie
            view.removeCallbacks(view.signaturePeek);
            // LA RÉPÉTITION DE LA PASTILLE DU NOMBRE s'y retire aussi
            // (l'UP jouera son cran seul s'il en reste un)
            view.removeCallbacks(view.numberTweakRepeat);
            // LA PASTILLE DU NOMBRE : son relâchement y vit AVANT tout
            // — le glissement se CLÔT (son batch s'engage en UNE unité)
            // même quand la traîne a vieilli le geste ; l'annulation
            // du parent la range sans jouer
            if (view.numberTweakCard != null && view.numberTweakCard.isShown()) {
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    view.numberTweakCard.onCancel();
                } else {
                    view.numberTweakCard.onRelease();
                }
                view.invalidate();
            }
            // LE DÉFILEMENT FLUIDE SE POSE (la refonte du clignotement) : les fenêtres des
            // cartes vivantes se rangent à la rangée la plus proche — le
            // résidu du traîné ne reste jamais suspendu
            if (view.cardDragged) {
                if (view.completionCard != null && view.completionCard.isShown()) {
                    view.completionCard.settleScroll();
                }
                if (view.importBubbleCard != null && view.importBubbleCard.isShown()) {
                    view.importBubbleCard.settleScroll();
                }
                if (view.overflowCard != null && view.overflowCard.isShown()) {
                    view.overflowCard.settleScroll();
                }
                view.invalidate();
            }
            if (!view.cardDragged) {
                if (view.usageCard != null) {
                    view.usageCard.onRelease();
                }
                if (view.targetCard != null) {
                    view.targetCard.onRelease();
                }
                if (view.problemsCard != null) {
                    view.problemsCard.onRelease();
                }
                if (view.structureCard != null) {
                    view.structureCard.onRelease();
                }
                if (view.importBubbleCard != null) {
                    view.importBubbleCard.onRelease();
                }
                if (view.previewCard != null) {
                    view.previewCard.onRelease();
                }
                if (view.gotoCard != null) {
                    view.gotoCard.onRelease();
                }
                if (view.recentCard != null) {
                    view.recentCard.onRelease();
                }
                if (view.renamePreviewCard != null) {
                    view.renamePreviewCard.onRelease();
                }
                if (view.aiDiffCard != null) {
                    view.aiDiffCard.onRelease();
                }
                if (view.surroundCard != null) {
                    view.surroundCard.onRelease();
                }
                if (view.snippetCard != null) {
                    view.snippetCard.onRelease();
                }
                // LA CARTE DE DIAGNOSTIC joue son relâchement
                // pareillement (le retour du terrain : elle se
                // fermait au DOWN, sa liste ne se défilait jamais)
                if (view.diagnosticCard != null) {
                    view.diagnosticCard.onRelease();
                }
                // LE DÉBORDEMENT joue sa rangée au relâchement (le terrain
                // du terrain : l'action partait à la DESCENTE du doigt)
                if (view.overflowCard != null) {
                    view.overflowCard.onRelease();
                }
                // LES QUATRE DU TERRAIN (le retour du doigt : « la sélection
                // est faite sans même que j'ai eu le temps de choisir ») :
                // la complétion, la signature, les actions rapides et la
                // barre de sélection ARMENT au DOWN et JOUENT au
                // relâchement — la discipline de TOUTE la famille des
                // listes (la traîne au-delà du seuil ne joue jamais, elle
                // défile)
                if (view.completionCard != null) {
                    view.completionCard.onRelease();
                }
                if (view.signatureCard != null) {
                    view.signatureCard.onRelease();
                }
                if (view.quickActionCard != null) {
                    view.quickActionCard.onRelease();
                }
                if (view.selectionBar != null) {
                    view.selectionBar.onRelease();
                }
                if (view.clipboardCard != null && view.clipboardCard.onRelease()) {
                    // la copie choisie se COLLE au caret (l'historique du presse-papiers — le
                    // collage d'avant renaît au doigt)
                    String paste = view.clipboardCard.pendingPaste();
                    view.clipboardCard.takePendingPaste();
                    view.pendingEditLabel = "collage (historique)";
                    int caret = Math.min(view.selection.caret(), view.buffer.length());
                    view.editCommands.applyEdit(caret, caret, paste == null ? "" : paste);
                }
            }
            view.downOnCard = false;
            view.cardDragged = false;
        }
    }

    /**
     * LE RELÂCHEMENT DU DOIGT : chaque geste vivant y clôt — le
     * pouce de la réglette rend son geste, la popup d'info rend le
     * sien (le tap sans traînée vit sa vie d'avant, le bouton
     * ANNULER y joue), le pincement se dénoue, la poignée lâchée
     * clôt sa sélection, le texte traîné se dépose, le fantôme
     * joueé s'achève, le défilement flingue, la pastille du
     * diagnostic se tape, la barre de la view.minimap, le bandeau
     * épinglé, la gouttière (le point d'arrêt au double-tap, la
     * barre de changement), le tap du corps posant le curseur et
     * sa complétion d'origine toucher — l'ordre des verdicts est
     * celui d'avant, du plus précis au plus général.
     *
     * @param event l'événement du relâchement
     */
    void onFingerUp(MotionEvent event) {
            // le doigt rend le POUCE de la réglette (où qu'il
            // finisse — la bulle s'éteint, la réglette s'effacera à
            // son instant)
            view.scrubDragging = false;
            if (view.downOnInfo) {
                // le doigt rend : le geste de DÉFILEMENT se
                // consomme (le corps défilé garde sa popup) ; le
                // TAP sans traînée vit SA vie d'avant — la popup
                // se range ET le curseur se pose au doigt (le tap
                // de fermeture n'a jamais été un geste mort : le
                // comportement d'origine demeure au pixel près)
                if (view.infoPopup.onUp()) {
                    view.invalidate();
                    return;
                }
                // LE BOUTON ANNULER (B2) : le tap sur la pastille
                // armée coupe le VOL (la réponse en vol se laisse
                // arrêter au doigt) — le geste se consomme là :
                // la popup vit, le curseur ne bouge pas, l'issue
                // dira sa phrase à la place du corps d'attente
                if (view.infoPopup.cancelHit(event.getX(), event.getY())
                        && view.infoCancelAction != null) {
                    view.infoCancelAction.run();
                    view.downOnInfo = false;
                    view.invalidate();
                    return;
                }
                view.serverMenus().dismissInfoPopup();
                view.requestFocus();
                // T1 : le tap pose le curseur — la saisie d'avant
                // n'y arme plus la complétion (le tap au milieu
                // d'un mot n'interroge pas le serveur). LA MIGRATION ÉVÉNEMENTIELLE
                // (P0-4) : le désarmement PRÉCÈDE la pose — le mouvement
                // du curseur est un événement qui re-filtre la carte,
                // armée, il l'y re-ferait naître.
                view.suggestionsArmed = false;
                view.caretViewport.caretTo(view.caretViewport.offsetNearest(event.getX(), event.getY()));
                view.imeReporter().clearComposing();
                view.touch.rememberTap(event.getX(), event.getY());
                view.downOnInfo = false;
                view.invalidate();
                return;
            }
            if (view.pinch.isPinching() || view.pinch.hasPinchedThisGesture()) {
                // le pincement se referme : l'appui final ne vaut
                // pas un tap (le curseur ne saute pas au doigt qui
                // reste le dernier levé)
                view.pinch.reset();
                view.touch.forgetTap();
                view.invalidate();
                return;
            }
            if (view.touch.isHandleDragging()) {
                // la poignée se lâche : la sélection reste posée,
                // l'appui ne compte pas pour un tap (le suivant ne
                // serait pas un double-tap) ; la trame se redemande —
                // la loupe s'y range, la barre de sélection y naît
                // (sans elle, la dernière trame — loupe comprise —
                // resterait gelée à l'écran)
                view.touch.releaseHandle();
                view.touch.forgetTap();
                view.invalidate();
                return;
            }
            if (view.touch.isTextDragging()) {
                // le dépôt : le texte sélectionné se déplace au
                // curseur de dépôt — l'appui ne compte pas pour un
                // tap non plus ; le défilement au bord se range
                view.edgeScroller.cancel();
                view.touchActions().dropTextAtSelection(view.touch.dropOffset());
                view.touch.releaseTextDrag();
                view.touch.forgetTap();
                return;
            }
            if (view.touch.isMapDragging()) {
                view.touch.releaseMap();
                view.touch.forgetTap();
                return;
            }
            if (view.ghostGesturePlayed) {
                // le geste du fantôme se clôt : le relâchement ne vaut
                // ni un tap ni un geste — la proposition posée demeure
                view.ghostGesturePlayed = false;
                return;
            }
            if (view.touch.isDragging()) {
                // le balayage se rend (son lâcher ne vaut pas un
                // tap — le geste a grandi) ; LA GLISSADE D'INERTIE
                // y naît (le doigt qui lâche, le
                // texte continue : la recette de la référence)
                view.touch.settle();
                launchGlide();
            } else if (view.touchActions().tapDiagnosticBadge(event.getX(), event.getY())) {
                // LA PASTILLE FLOTTE AU-DESSUS DU MOT (B4, le
                // retour du terrain à la leçon de la référence) :
                // son tap s'y éprouve AVANT toute autre branche —
                // elle vit sur le texte, le curseur s'y poserait
                // à sa place
                view.requestFocus();
                view.touch.forgetTap();
            } else if (event.getX() > view.getWidth() - view.minimap.barWidth()) {
                // LA BARRE DES PASTILLES en tête de bande (le tap y
                // joue la pile — la barre PLUS LARGE que la bande :
                // les deux pastilles y vivent ENTIÈREMENT) ; la
                // réglette dessous ne prend plus le tap — le POUCE
                // seul la tient, le texte au bord du rail garde ses
                // taps (l'approche de la référence)
                view.requestFocus();
                int button = view.minimap.buttonAt(event.getX(), event.getY(),
                        view.getWidth());
                if (button >= 0) {
                    view.minimap.pressButton(button);
                    view.imeReporter().clearComposing();
                    view.touch.forgetTap();
                    return;
                }
                if (event.getY() < view.minimap.barHeight()) {
                    // le tap sur la barre (hors pastille) se consomme
                    // sans jouer
                    view.touch.forgetTap();
                    return;
                }
            } else if (view.stickyLinesShown
                    && view.sticky.count() > 0
                    && event.getY() < view.stickyBandBottom()) {
                // LE TAP SUR LE BANDEAU ÉPINGLÉ (le « view.sticky line ») :
                // l'en-tête touché remonte à SA place — la vue y
                // défile, le bloc s'y rouvre à l'écran (le lecteur
                // suit son bloc). La chaîne VIDE n'a pas de bandeau :
                // le doigt levé dans le haut de la vue retombe au
                // corps (le retour d'appareil : sans la
                // garde, `Math.min(count - 1, …)` fabriquait l'indice
                // -1, le `header(-1)` jetait IndexOutOfBounds).
                int row = Math.min(view.sticky.count() - 1,
                        Math.max(0, (int) ((event.getY() - view.getPaddingTop())
                                / view.lineHeight)));
                view.scrollY = view.clampToRange(
                        view.visibleIndexOf(view.sticky.header(row)) * view.lineHeight,
                        0.0f, view.maxScroll());
                view.imeReporter().clearComposing();
                view.touch.forgetTap();
                view.invalidate();
            } else if (event.getX() < view.getPaddingLeft()) {
                // la gouttière : la colonne des marqueurs d'abord —
                // l'erreur ouvre sa carte de diagnostic, l'ampoule
                // ouvre ses actions rapides — le pli de la ligne
                // touchée se retourne sinon (le clavier ne s'y ouvre
                // pas)
                view.requestFocus();
                int line = view.lineOfVisibleIndex(
                        (int) ((event.getY() - view.getPaddingTop() + view.scrollY) / view.lineHeight));
                if (event.getX() < view.columns.markersZoneRight()
                        && view.touchActions().handleGutterMarkerTap(line)) {
                    view.imeReporter().clearComposing();
                    view.touch.forgetTap();
                    return;
                }
                // LE DOUBLE-TAP SUR LE NUMÉRO pose le point d'arrêt
                // (la leçon de la référence : son view.gutter y toggle au
                // double-clic) — la COLONNE DES NUMÉROS SEULE (entre
                // les marqueurs et le bord du panneau : la colonne
                // des plis garde son pli au double-tap)
                if (view.touch.tappedTwice(event.getX(), event.getY(), view.touchSlop())
                        && view.lineNumbersEnabled
                        && event.getX() > view.columns.markersZoneRight()
                        && event.getX() < view.columns.numbersRight()) {
                    view.touchActions().toggleBreakpoint(line);
                    view.imeReporter().clearComposing();
                    view.touch.forgetTap();
                    return;
                }
                // LA BARRE DE CHANGEMENT touchée : l'étirement qui
                // la porte ouvre sa carte — les anciennes lignes, la
                // restauration en une unité d'annulation
                // (la zone TACTILE déborde l'interstice de 4 dp : un
                // doigt ne vise pas une barre de 2,5 dp — elle va du
                // bord des numéros au chevron de pli)
                if (event.getX() >= view.columns.stripeTouchLeft(view.lineNumbersEnabled)
                        && event.getX() < view.columns.stripeTouchRight(view.lineNumbersEnabled)) {
                    LineChange touched = view.touchActions().changeStretchAtTap(line,
                            event.getY());
                    if (touched != null) {
                        view.serverMenus().openRevertCard(touched);
                        view.imeReporter().clearComposing();
                        view.touch.forgetTap();
                        return;
                    }
                }
                view.toggleFoldAt(line);
                view.imeReporter().clearComposing();
            } else if (view.touch.heldLongEnough()
                    || view.touch.tappedTwice(event.getX(), event.getY(), view.touchSlop())) {
                // l'appui long ou le double-tap : le mot sous le
                // doigt se sélectionne (la frappe suivante le
                // remplacera) — SAUF le littéral de couleur (la
                // leçon de la référence : son sélecteur s'ouvre au
                // DOUBLE-TAP sur le littéral, le chip y vit) et
                // SAUF le souligné d'un diagnostic (B4 : le
                // double-tap précis du stylet y ouvre la carte —
                // la pastille sert le doigt, ce chemin sert la
                // précision)
                view.requestFocus();
                int offset = view.caretViewport.offsetNearest(event.getX(), event.getY());
                if (!view.serverMenus().openColorPickerAtTap(offset)
                        && !view.serverMenus().openDiagnosticAtTap(offset)) {
                    view.touchActions().selectWordAt(event.getX(), event.getY());
                }
                view.imeReporter().clearComposing();
            } else {
                view.requestFocus();
                // LA PASTILLE D'ABORD (B4) : le
                // doigt masque le texte — le tap sur un mot diagnostiqué
                // pose une pastille au-dessus du mot, le tap sur la
                // pastille ouvre la carte. L'OUVERTURE DIRECTE vit au
                // DOUBLE-TAP sur le souligné (le stylet y garde son
                // chemin précis), la pastille sert le doigt — elle
                // COMPLÈTE le tap direct, elle ne le remplace pas
                int offset = view.caretViewport.offsetNearest(event.getX(), event.getY());
                if (view.touchActions().tapDiagnosticBadge(event.getX(), event.getY())) {
                    // la pastille a pris le geste : la carte s'ouvre
                } else {
                    // LE PLACEHOLDER DU PLI REPLIÉ (B5) : le tap
                    // au-delà de la fin visible de l'en-tête d'un
                    // pli replié ROUVRE le bloc (la leçon
                    // de la référence — son « ... » s'y clique) ; le
                    // curseur ne se pose pas dans la région cachée
                    int tapLine = view.buffer.lineOfOffset(
                            Math.min(offset, view.buffer.length()));
                    if (view.folds.isFolded(tapLine)
                            && view.foldBounds.foldStartsAt(tapLine)
                            && event.getX() > view.bodyHost.foldPlaceholderLeft(tapLine)) {
                        view.toggleFoldAt(tapLine);
                    } else {
                        view.touchActions().placeCaretAt(event.getX(), event.getY());
                        // le tap sur un mot diagnostiqué y pose la
                        // pastille (elle meurt au geste qui déplace
                        // le curseur ailleurs)
                        view.touchActions().offerDiagnosticBadge(offset);
                        view.imeReporter().clearComposing();
                        view.imeReporter().showSoftInput();
                    }
                }
            }
            view.touch.rememberTap(event.getX(), event.getY());
    }

    /**
     * LE MOUVEMENT DU DOIGT : le geste vivant y suit — le corps
     * défilé de la popup d'info, le pincement à deux doigts, le
     * pouce de la réglette, la poignée traînée (la loupe vit),
     * l'engagement du traîné-déposé au-delà du seuil, le dépôt qui
     * suit le doigt (le défilement au bord s'y programme), le
     * marqueur de gouttière au bord gauche, l'appui long qui
     * sélectionne le mot (puis l'étend), l'engagement du
     * défilement au-delà du seuil, le geste du fantôme (le balayage
     * horizontal décide), et le défilement lui-même (le texte suit,
     * la carte née du toucher s'y range) — l'ordre des verdicts est
     * celui d'avant.
     *
     * @param event l'événement du mouvement
     */
    void onFingerMove(MotionEvent event) {
            if (view.downOnInfo) {
                // le corps défilé suit le doigt — la trame suivante
                // le porte
                view.infoPopup.onDrag(event.getY());
                view.invalidate();
                return;
            }
            if (view.pinch.isPinching()) {
                if (event.getPointerCount() >= 2) {
                    view.pinchMove(event);
                }
                return;
            }
            if (view.touch.isMapDragging()) {
                // le doigt tient le POUCE de la réglette : la fenêtre
                // suit le VOYAGE du doigt (la poignée ne saute jamais
                // au doigt — elle garde sa prise), cran à cran
                float trackH = view.minimap.trackHeight(view.getHeight());
                float thumbH = view.minimap.thumbHeight();
                view.scrubThumbTop = Math.max(0.0f,
                        Math.min(trackH - thumbH,
                                view.scrubThumbTop + (event.getY() - view.scrubLastY)));
                view.scrubLastY = event.getY();
                view.scrollY = view.clampToRange(
                        Minimap.scrollForThumb(view.scrubThumbTop, trackH,
                                thumbH, view.maxScroll()),
                        0.0f, view.maxScroll());
                view.invalidate();
                return;
            }
            if (view.touch.isHandleDragging()) {
                dragSelectionBound(event.getX(), event.getY());
                return;
            }
            if (view.touch.isTextArmed() && !view.touch.isTextDragging()
                    && !view.touch.heldLongEnough()
                    && view.touch.beyondSlop(event.getX(), event.getY(), view.touchSlop())) {
                // le traîné s'engage : le texte de la sélection
                // suivra le doigt jusqu'au dépôt (l'appui long qui
                // glisse garde sa voie : l'étendue de sélection)
                view.requestFocus();
                view.imeReporter().clearComposing();
                view.serverMenus().dismissInfoPopup();
                view.touch.engageTextDrag();
            }
            if (view.touch.isTextDragging()) {
                // le curseur de dépôt suit le doigt : le caractère
                // le plus proche (il se dessine à la place du
                // curseur le temps du geste) ; le doigt près du
                // bord programme le défilement — le point de dépôt
                // reste lisible pendant que la vue glisse
                view.touch.finger(event.getX(), event.getY());
                view.touchActions().scheduleEdgeScroll();
                view.touch.dropAt(view.caretViewport.offsetNearest(event.getX(), event.getY()));
                view.invalidate();
                return;
            }
            if (!view.touch.isDragging() && view.touch.heldLongEnough()
                    && view.touch.startX() < view.dp(24)
                    && Math.abs(event.getX() - view.touch.startX()) <= view.touchSlop()
                    && Math.abs(event.getY() - view.touch.startY()) <= view.touchSlop()) {
                // l'appui long IMMOBILE de la colonne des marqueurs :
                // le point d'arrêt se pose (la ligne en pose le
                // retire) — le geste du débogueur, le tap simple
                // reste au pli
                int line = view.lineOfVisibleIndex(
                        (int) ((event.getY() - view.getPaddingTop() + view.scrollY) / view.lineHeight));
                view.touchActions().toggleBreakpoint(line);
                view.imeReporter().clearComposing();
                view.touch.forgetTap();
                return;
            }
            if (!view.touch.isDragging() && view.touch.heldLongEnough()
                    && view.touch.beyondSlop(event.getX(), event.getY(), view.touchSlop())) {
                // l'appui long qui glisse : la sélection s'étend au
                // doigt — le mot sous l'appui sème la sélection
                // s'il n'y en a pas, la borne la plus proche du
                // doigt suit ensuite (le défilement n'y a pas
                // droit non plus)
                view.requestFocus();
                view.imeReporter().clearComposing();
                if (!view.hasSelection()) {
                    // LE DOIGT TIENT LA FENÊTRE : le mot se sélectionne
                    // SANS révélation (le traîné qui suit défile
                    // LUI-MÊME au bord — la révélation ramenait la
                    // fenêtre au curseur à chaque engagement, le
                    // traîné ne révélait jamais rien)
                    view.touchActions().selectWordAt(view.touch.startX(),
                            view.touch.startY(), false);
                }
                view.serverMenus().dismissInfoPopup();
                engageSelectionDrag(event.getX(), event.getY());
                dragSelectionBound(event.getX(), event.getY());
                return;
            }
            if (!view.touch.isDragging()
                    && view.touch.beyondSlop(event.getX(), event.getY(), view.touchSlop())) {
                view.touch.engageScroll();
            }
            // LE GESTE DU FANTÔME (B4) : le balayage HORIZONTAL décide
            // de la proposition — ample à droite : TOUT se pose ; court
            // à droite : LE MOT suivant se pose (le reste demeure) ; à
            // gauche : la proposition se REJETE. Le geste se consomme
            // (le défilement n'y a pas droit) et ne se joue qu'UNE fois
            // par contact.
            if (view.ghost.isShown() && !view.ghostGesturePlayed
                    && !view.touch.isHandleDragging() && !view.touch.isTextDragging()
                    && Math.abs(event.getX() - view.touch.startX())
                            > 2 * view.touchSlop()
                    && Math.abs(event.getX() - view.touch.startX())
                            > 2 * Math.abs(event.getY() - view.touch.startY())) {
                float dx = event.getX() - view.touch.startX();
                if (dx > view.dp(96)) {
                    view.completionEngine().acceptGhostText();
                } else if (dx > 0) {
                    view.completionEngine().acceptGhostWord();
                } else {
                    view.completionEngine().rejectGhostText();
                }
                view.ghostGesturePlayed = true;
                view.touch.settle();
                view.touch.forgetTap();
                return;
            }
            if (view.touch.isDragging()) {
                // le défilement à DEUX axes : le texte suit le
                // doigt en hauteur et en largeur (la ligne longue
                // s'y révèle — le pincement l'a agrandie, le
                // geste plat la parcourt)
                view.scrollY = view.clampToRange(view.scrollY - (event.getY() - view.touch.startY()),
                        0.0f, view.maxScroll());
                view.scrollX = view.clampToRange(view.scrollX - (event.getX() - view.touch.startX()),
                        0.0f, view.maxScrollX());
                // LE DÉFILEMENT RANGE LA CARTE NÉE DU TOUCHER
                // (§9) : le corps qui glisse emporte la carte du
                // tap — la carte née de la FRAPPE y survit (elle
                // se re-filtrera au repos), la carte du tap y
                // meurt (son ancre a bougé sous le doigt)
                if (view.completionOrigin == EditorView.COMPLETION_ORIGIN_TAP
                        && view.completionCard.isShown()) {
                    view.completionCard.set(List.of(), "");
                    view.suggestionWordStart = -1;
                }
                view.touch.slideTo(event.getX(), event.getY());
                // LA TRAME S'ALIGNÉ AU VSYNC : le
                // déplacement se coalesce à la prochaine trame
                // d'animation — plusieurs ACTION_MOVE ne paient
                // plus chacune leur trame (la leçon de la
                // référence : postInvalidateOnAnimation au drag)
                view.postInvalidateOnAnimation();
            }
    }

    /**
     * LA GLISSADE D'INERTIE NAÎT : le balayage assez
     * rapide part en fling — {@link OverScroller} porte la physique,
     * la boucle {@link #computeScroll()} reboucle chaque trame au
     * vsync ({@code postInvalidateOnAnimation} — la leçon de la
     * référence : la glissade y vit « comme un doigt de plus »). La
     * glissade ne part QUE vers une borne ouverte (un fling contre
     * un mur meurt né).
     */
    void launchGlide() {
        if (view.velocity == null) {
            return;
        }
        view.velocity.computeCurrentVelocity(1000);
        float vx = view.velocity.getXVelocity();
        float vy = view.velocity.getYVelocity();
        int minFling = android.view.ViewConfiguration
                .get(view.getContext()).getScaledMinimumFlingVelocity();
        if (Math.abs(vx) < minFling && Math.abs(vy) < minFling) {
            return;
        }
        float maxY = view.maxScroll();
        float maxX = view.maxScrollX();
        boolean goesY = vy < 0.0f && view.scrollY < maxY
                || vy > 0.0f && view.scrollY > 0.0f;
        boolean goesX = vx < 0.0f && view.scrollX < maxX
                || vx > 0.0f && view.scrollX > 0.0f;
        if (!goesY && !goesX) {
            return;
        }
        view.glide.fling((int) view.scrollX, (int) view.scrollY,
                (int) -vx, (int) -vy,
                0, (int) Math.ceil(maxX),
                0, (int) Math.ceil(maxY));
        view.gliding = true;
        view.postInvalidateOnAnimation();
    }

    /**
     * LA BOUCLE DE LA GLISSADE : chaque trame y lit
     * la position de la physique, la borne y calle, la trame
     * suivante s'y réclame — la glissade finie (ou collée à sa
     * borne), le drapeau se rend. La carte née du TAP suit le sort
     * du drag : son ancre glisse, elle meurt pareil.
     */
    /** La boucle de la glissade, routée par le satellite. */
    void computeGlide() {
        if (!view.gliding) {
            return;
        }
        if (!view.glide.computeScrollOffset()) {
            view.gliding = false;
            return;
        }
        float y = view.clampToRange(view.glide.getCurrY(), 0.0f, view.maxScroll());
        float x = view.clampToRange(view.glide.getCurrX(), 0.0f, view.maxScrollX());
        if (y == view.scrollY && x == view.scrollX) {
            // collé à sa borne : la course ne sert plus rien
            view.glide.abortAnimation();
            view.gliding = false;
            return;
        }
        view.scrollY = y;
        view.scrollX = x;
        if (view.completionOrigin == EditorView.COMPLETION_ORIGIN_TAP
                && view.completionCard.isShown()) {
            view.completionCard.set(List.of(), "");
            view.suggestionWordStart = -1;
        }
        view.postInvalidateOnAnimation();
    }

    void onFingerDown(MotionEvent event) {
            view.touch.begin(event.getX(), event.getY());
            view.pinch.reset();
            // le geste du fantôme renaît : chaque contact porte SON
            // verdict (le balayage horizontal ne se joue qu'une fois)
            view.ghostGesturePlayed = false;
            // LA MINIMAP ET SA BARRE D'ANNULER/RÉTABLIR prennent
            // leur geste au DOWN : la barre COIFFE la région (les
            // pastilles y jouent au tap), la carte du document
            // LA RÉGLETTE DE STRUCTURE : SEUL LE POUCE prend le doigt
            // (l'approche de l'éditeur de référence : le texte au bord
            // du rail garde ses taps — la bande ne dévore plus le bord
            // droit du texte, le défaut du terrain). La BARRE des
            // pastilles tient SA zone (la barre d'outils ne devient pas
            // une sélection), le doigt sur la POIGNÉE tient la
            // réglette : le glissé suivra, la fenêtre avec lui
            if (view.minimapEnabled
                    && event.getX() > view.getWidth() - view.minimap.barWidth()
                    && event.getY() < view.minimap.barHeight()) {
                return;
            }
            if (view.minimapEnabled
                    && view.minimap.inThumbZone(event.getX(), event.getY(),
                            view.getWidth(), view.getHeight(), view.scrollY, view.maxScroll())) {
                view.touch.holdsMap();
                view.scrubDragging = true;
                view.scrubLastY = event.getY();
                view.scrubThumbTop = Minimap.thumbTopFor(
                        view.minimap.trackHeight(view.getHeight()),
                        view.minimap.thumbHeight(), view.scrollY, view.maxScroll());
                return;
            }
            // un nouvel appui masque la popup d'info (l'appui long
            // pourra en rouvrir une sur le mot touché) et range les
            // cartes de diagnostic et d'ampoule — les cartes ancrées
            // au caret (usages, sélecteur de couleur) se rangent
            // pareillement : le doigt qui reprend le texte ne doit
            // jamais tomber sur une carte flottante d'avant.
            // LE CORPS DÉFILÉ prend son doigt D'ABORD : la popup
            // de documentation vit sous le doigt (le défaut du
            // rapport : le corps qui dépassait se coupait, le
            // défilement y remplace la coupe) — l'appui SUR la
            // popup arme son défilement, le relâchement sans
            // traînée la range (la façon d'avant demeure)
            if (view.infoPopup.onDown(event.getX(), event.getY())) {
                view.downOnInfo = true;
                return;
            }
            // LA FAMILLE FLOTTANTE SE RANGE (D-P4) : le doigt qui
            // reprend le texte ne doit jamais tomber sur une carte
            // flottante d'avant — l'info, le diagnostic, les
            // actions rapides, les usages, le sélecteur ; le
            // gestionnaire les range d'un trait (les barres à
            // champ demeurent : leur rangement leur appartient)
            boolean floatingWasShown = view.popups.anyFloatingShown();
            view.popups.dismissFloating();
            if (floatingWasShown) {
                view.invalidate();
            }
            // une sélection vivante se saisit d'abord par ses
            // poignées (le défilement n'y a pas droit)
            grabSelectionHandle(event.getX(), event.getY());
            // le traîné-déposé : un appui dans le TEXTE de la
            // sélection (pas sur une poignée) l'arme — le glissé
            // qui suit, avant le seuil de l'appui long, déplacera
            // le texte au doigt
            view.touch.armTextDrag(!view.touch.isHandleDragging()
                    && event.getX() >= view.getPaddingLeft()
                    && view.hasSelection()
                    && view.selectionStart() <= view.caretViewport.offsetNearest(event.getX(), event.getY())
                    && view.caretViewport.offsetNearest(event.getX(), event.getY()) <= view.selectionEnd());
    }

    boolean onTouch(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            // LA GLISSADE D'INERTIE MEURT AU CONTACT NEUF : le doigt qui se pose reprend le défilement à sa
            // main — le pistage de vitesse naît propre
            view.glide.abortAnimation();
            view.gliding = false;
            if (view.velocity != null) {
                view.velocity.recycle();
            }
            view.velocity = android.view.VelocityTracker.obtain();
            view.velocity.addMovement(event);
            if (cardTouchAtDown(event)) {
                return true;
            }
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE
                && view.velocity != null) {
            view.velocity.addMovement(event);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                && view.velocity != null) {
            view.velocity.addMovement(event);
        }
        if (view.downOnCard) {
            routeCardGesture(event);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onFingerDown(event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                // le second doigt se pose : le pincement s'engage (les
                // gestes en cours se rangent — la poignée se lâche, la
                // sélection reste posée)
                if (event.getPointerCount() >= 2) {
                    view.engagePinch(event);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // un doigt du pincement s'en va : le zoom se dénoue, le
                // doigt qui demeure peut glisser sans sauter
                if (view.pinch.isPinching()) {
                    view.endPinch(event);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                onFingerMove(event);
                break;
            case MotionEvent.ACTION_UP:
                onFingerUp(event);
                if (view.velocity != null) {
                    view.velocity.recycle();
                    view.velocity = null;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                // le système reprend le geste (la navigation par geste,
                // une vue parente) : les traînements se rangent comme
                // au lâcher — sinon la loupe resterait posée à jamais
                // et la barre de sélection ne naîtrait jamais (l'état
                // de poignée tenue tuerait les deux) ; le pincement
                // s'y range pareillement ; la glissade d'inertie
                // aussi
                view.glide.abortAnimation();
                view.gliding = false;
                if (view.velocity != null) {
                    view.velocity.recycle();
                    view.velocity = null;
                }
                view.pinch.reset();
                view.downOnInfo = false;
                if (view.touch.isHandleDragging() || view.touch.isTextDragging()
                        || view.touch.isDragging()) {
                    view.edgeScroller.cancel();
                    view.touch.settle();
                    view.touch.forgetTap();
                    view.invalidate();
                }
                break;
            default:
                break;
        }
        return true;
    }

    /**
     * La traîne du doigt sur la carte DÉFILE la première liste vivante
     * (le retour du terrain : « même celui avec Scroll je ne peux
     * scroller ») : une seule carte flottante vit à la fois (l'exclusion
     * mutuelle du gestionnaire), la complétion y vit seule aussi — la
     * carte vivante prend la traîne, les autres y dorment.
     *
     * @param dy le delta du doigt depuis la trame d'avant (px, positif
     *           vers le bas)
     * @return vrai quand une fenêtre de rangées a bougé
     */
    boolean cardListScrolled(float dy) {
        boolean moved = false;
        if (view.usageCard != null && view.usageCard.isShown()) {
            moved |= view.usageCard.dragRows(dy);
        }
        if (view.targetCard != null && view.targetCard.isShown()) {
            moved |= view.targetCard.dragRows(dy);
        }
        if (view.problemsCard != null && view.problemsCard.isShown()) {
            moved |= view.problemsCard.dragRows(dy);
        }
        if (view.structureCard != null && view.structureCard.isShown()) {
            moved |= view.structureCard.dragRows(dy);
        }
        if (view.importBubbleCard != null && view.importBubbleCard.isShown()) {
            moved |= view.importBubbleCard.dragRows(dy);
        }
        if (view.previewCard != null && view.previewCard.isShown()) {
            moved |= view.previewCard.dragRows(dy);
        }
        if (view.gotoCard != null && view.gotoCard.isShown()) {
            moved |= view.gotoCard.dragRows(dy);
        }
        if (view.recentCard != null && view.recentCard.isShown()) {
            moved |= view.recentCard.dragRows(dy);
        }
        if (view.renamePreviewCard != null && view.renamePreviewCard.isShown()) {
            moved |= view.renamePreviewCard.dragRows(dy);
        }
        if (view.surroundCard != null && view.surroundCard.isShown()) {
            moved |= view.surroundCard.dragRows(dy);
        }
        if (view.snippetCard != null && view.snippetCard.isShown()) {
            moved |= view.snippetCard.dragRows(dy);
        }
        if (view.clipboardCard != null && view.clipboardCard.isShown()) {
            moved |= view.clipboardCard.dragRows(dy);
        }
        if (view.completionCard != null && view.completionCard.isShown()) {
            moved |= view.completionCard.dragRows(dy);
        }
        if (view.diagnosticCard != null && view.diagnosticCard.isShown()) {
            moved |= view.diagnosticCard.dragRows(dy);
        }
        // LE DÉBORDEMENT défile pareillement (le terrain du terrain :
        // « corrigé aussi le poppup débordement Scroll… ») — la traîne y
        // suit le doigt pixel par pixel
        if (view.overflowCard != null && view.overflowCard.isShown()) {
            moved |= view.overflowCard.dragRows(dy);
        }
        return moved;
    }

    /**
     * La poignée sous le doigt se saisit : la borne la plus proche
     * devient la borne traînée, l'autre se fixe. Une cible de
     * 24 dp de rayon (48 dp de diamètre — la consigne d'ergonomie).
     */
    void grabSelectionHandle(float x, float y) {
        if (!view.hasSelection()) {
            return;
        }
        float[] start = view.touchActions().handleCenter(view.selectionStart());
        float[] end = view.touchActions().handleCenter(view.selectionEnd());
        float toStart = view.touchActions().distanceTo(x, y, start[0], start[1]);
        float toEnd = view.touchActions().distanceTo(x, y, end[0], end[1]);
        float radius = view.dp(24);
        if (Math.min(toStart, toEnd) > radius) {
            return;
        }
        view.requestFocus();
        view.imeReporter().clearComposing();
        view.touch.holdsHandle(toStart <= toEnd ? 1 : 2,
                toStart <= toEnd ? view.selectionEnd() : view.selectionStart(), y);
    }

    /**
     * L'engagement du traînement sans poignée saisie (l'appui long
     * qui glisse) : la borne la plus proche du doigt devient la borne
     * traînée.
     */
    void engageSelectionDrag(float x, float y) {
        float[] start = view.touchActions().handleCenter(view.selectionStart());
        float[] end = view.touchActions().handleCenter(view.selectionEnd());
        int bound = view.touchActions().distanceTo(x, y, start[0], start[1])
                <= view.touchActions().distanceTo(x, y, end[0], end[1]) ? 1 : 2;
        view.touch.holdsHandle(bound, bound == 1 ? view.selectionEnd() : view.selectionStart(), y);
    }

    /**
     * La borne traînée suit le doigt : l'offset sous le doigt borne
     * la sélection côté traîné, la borne fixe la garde de l'autre
     * côté — la sélection ne s'inverse pas en cours de traînement.
     * Le doigt près des bords fait défiler (une ligne par événement).
     */
    void dragSelectionBound(float x, float y) {
        autoScrollNearEdges(x, y);
        view.touch.finger(x, y);
        int offset = view.caretViewport.offsetNearest(x, y);
        if (view.touch.draggedBound() == 1) {
            view.selection.setCaret(Math.min(offset, view.touch.fixedBound()));
            view.selection.setAnchor(view.touch.fixedBound());
        } else {
            view.selection.setCaret(Math.max(offset, view.touch.fixedBound()));
            view.selection.setAnchor(view.touch.fixedBound());
        }
        view.invalidate();
    }

    /**
     * Le défilement de suivi : le doigt dans la bande du haut ou du
     * bas fait défiler d'une ligne (la saisie suit alors le texte
     * révélé).
     */
    void autoScrollNearEdges(float x, float y) {
        float band = view.dp(24);
        float top = view.getPaddingTop();
        float bottom = view.getHeight() - view.getPaddingBottom();
        float left = view.getPaddingLeft();
        float right = view.getWidth() - view.getPaddingRight();
        if (y < top + band) {
            view.scrollY = view.clampToRange(view.scrollY - view.lineHeight, 0.0f, view.maxScroll());
        } else if (y > bottom - band) {
            view.scrollY = view.clampToRange(view.scrollY + view.lineHeight, 0.0f, view.maxScroll());
        }
        // le traîné de la borne vers le bord latéral fait défiler
        // horizontalement (la colonne atteinte s'y révèle) — la
        // sélection suit le texte révélé
        if (x < left + band) {
            view.scrollX = view.clampToRange(view.scrollX - view.charWidth * 2.0f, 0.0f, view.maxScrollX());
        } else if (x > right - band) {
            view.scrollX = view.clampToRange(view.scrollX + view.charWidth * 2.0f, 0.0f, view.maxScrollX());
        }
    }
}
