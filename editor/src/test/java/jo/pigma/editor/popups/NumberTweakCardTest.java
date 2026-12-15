package jo.pigma.editor.popups;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.editor.input.LiteralTweak;

import org.junit.Test;

import android.graphics.Canvas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * LA PASTILLE D'AJUSTEMENT DU NOMBRE (JVM, sans canevas réel) : le
 * cran d'un bouton vaut UNE unité du dernier chiffre écrit et UNE
 * édition annulable ; l'appui tenu RÉPÈTE en accélérant (l'UP ne
 * rejoue pas ce que la répétition a posé) ; la poignée GLISSE à un
 * cran par tranche de 6 dp — sa valeur de base FIGÉE, tout le
 * glissement ne vaut QU'UNE unité d'annulation (le batch s'ouvre au
 * premier cran et se clôt au relâchement — même à la fermeture
 * sauvage) ; le curseur se RECALE à sa position relative.
 */
public class NumberTweakCardTest {

    /** Le meneur des éditions : ses appels s'y consignent. */
    private static final class RecordingEdits implements NumberTweakCard.Edits {

        /** Les textes posés, dans l'ordre. */
        final List<String> placed = new ArrayList<>();

        /** Le compte des ouvertures de batch. */
        int begun;

        /** Le compte des clôtures de batch. */
        int ended;

        @Override
        public void gestureBegins() {
            begun++;
        }

        @Override
        public void gestureEnds() {
            ended++;
        }

        @Override
        public void replace(int start, int end, String text) {
            placed.add(text);
        }
    }

    /** La carte éprouvée, à la densité unité. */
    private final NumberTweakCard card = new NumberTweakCard(1.0f);

    /** Le meneur consigné. */
    private final RecordingEdits edits = new RecordingEdits();

    /** La géométrie d'un écran de 360 dp. */
    private final PopupMetrics metrics = new PopupMetrics(
            16.0f, 16.0f, 16.0f, 16.0f, 360.0f, 640.0f,
            24.0f, 8.0f, 1.0f, 16.0f, 320.0f);

    /** Le littéral d'un nombre dans le texte donné. */
    private static LiteralTweak.Number numberIn(String doc, int caret) {
        return LiteralTweak.numberAt(doc, caret, LiteralTweak.Mode.CODE);
    }

    /** La carte se pose (la pose des zones s'y joue), puis vit. */
    private void settle() {
        card.draw(new Canvas(), 320.0f, 344.0f, 96.0f, metrics);
    }

    /** Le doigt se pose sur une zone par son milieu. */
    private boolean touchMiddleOf(NumberTweakCard.Zone zone) {
        float x;
        if (zone == NumberTweakCard.Zone.MINUS) {
            x = card.poseX() + 24.0f;
        } else if (zone == NumberTweakCard.Zone.PLUS) {
            x = card.poseX() + card.width() - 24.0f;
        } else {
            x = card.poseX() + card.width() / 2.0f;
        }
        return card.onTouchArea(x, card.poseY() + card.height() / 2.0f);
    }

    /**
     * Le littéral du curseur ouvre la pastille ; la liste vide
     * d'ailleurs ne la rouvre pas.
     */
    @Test
    public void theLiteralAtTheCaretOpensTheCard() {
        assertFalse("la pastille part rangée", card.isShown());
        LiteralTweak.Number literal = numberIn("val x = 10", 10);
        card.open(literal);
        assertTrue("la pastille ouvre", card.isShown());
        assertEquals("le littéral se lit", 10.0,
                card.literal().value(), 0.0);
        assertEquals("le cran vaut l'unité du dernier chiffre", 1.0,
                card.literal().step(), 0.0);
    }

    /**
     * Le cran d'un bouton : UNE unité du dernier chiffre écrit, UNE
     * édition ordinaire SANS batch (une annulation défait un cran).
     */
    @Test
    public void thePlusButtonStepsOneUnitWithoutBatch() {
        card.bind(edits);
        card.open(numberIn("val x = 10", 10));
        settle();
        assertTrue("le bouton de hausse s'arme",
                touchMiddleOf(NumberTweakCard.Zone.PLUS));
        assertTrue("le relâchement joue", card.onRelease());
        assertEquals("un cran se pose", List.of("11"), edits.placed);
        assertEquals("aucun batch n'ouvre", 0, edits.begun);
        assertEquals("aucun batch ne clôt", 0, edits.ended);
        // la hausse traverse zéro (le moins unaire vit dans la plage)
        card.open(numberIn("val x = -5", 10));
        settle();
        assertTrue("le bouton de hausse s'arme encore",
                touchMiddleOf(NumberTweakCard.Zone.PLUS));
        card.onRelease();
        assertEquals("la traversée de zéro se pose", "-4", edits.placed.get(1));
    }

    /**
     * La POIGNÉE : une tranche de 6 dp vaut UN cran ; la valeur de
     * base demeure FIGÉE au début du geste ; tout le glissement ne
     * vaut QU'UNE unité d'annulation (le batch s'ouvre au premier
     * cran et se clôt au relâchement).
     */
    @Test
    public void theHandleDragsOneStepPerSixDpInOneBatch() {
        card.bind(edits);
        card.open(numberIn("val x = 10", 10));
        settle();
        assertTrue("la poignée s'arme", touchMiddleOf(NumberTweakCard.Zone.VALUE));
        assertTrue(card.dragging());
        float startX = card.poseX() + card.width() / 2.0f;
        // le doigt glisse de 30 dp : cinq crans (10 → 15)
        for (int dp = 6; dp <= 30; dp += 6) {
            card.onMove(startX + dp);
        }
        // un mouvement de moins d'une tranche ne pose rien
        assertFalse("la sous-tranche ne pose rien",
                card.onMove(startX + 32.0f));
        card.onRelease();
        assertEquals("cinq crans se posent",
                List.of("11", "12", "13", "14", "15"), edits.placed);
        assertEquals("le batch s'ouvre UNE fois", 1, edits.begun);
        assertEquals("le batch se clôt UNE fois", 1, edits.ended);
        // la base se FIGE : le cran se compte ABSOLUMENT depuis la
        // descente — retourner à la tranche nulle repose la base
        edits.placed.clear();
        card.open(numberIn("val x = 10", 10));
        settle();
        assertTrue("la poignée s'arme encore",
                touchMiddleOf(NumberTweakCard.Zone.VALUE));
        card.onMove(startX + 12.0f);
        card.onMove(startX + 6.0f);
        card.onMove(startX);
        card.onRelease();
        assertEquals("la base figée repose à la tranche nulle",
                List.of("12", "11", "10"), edits.placed);
    }

    /**
     * La fermeture SAUVAGE d'un glissement vivant clôt son batch —
     * jamais de porte restée béante.
     */
    @Test
    public void closingMidDragEndsTheBatch() {
        card.bind(edits);
        card.open(numberIn("val x = 10", 10));
        settle();
        touchMiddleOf(NumberTweakCard.Zone.VALUE);
        card.onMove(card.poseX() + card.width() / 2.0f + 6.0f);
        card.close();
        assertFalse("la pastille se range", card.isShown());
        assertEquals("le batch vivant se clôt", 1, edits.ended);
    }

    /**
     * L'appui tenu RÉPÈTE en accélérant : chaque cran se pose, le
     * délai se resserre au plancher ; l'UP ne rejoue pas le cran
     * que la répétition a déjà posé.
     */
    @Test
    public void theHoldRepeatsAndAccelerates() {
        card.bind(edits);
        card.open(numberIn("val x = 10", 10));
        settle();
        assertTrue("le bouton de hausse s'arme",
                touchMiddleOf(NumberTweakCard.Zone.PLUS));
        assertEquals("le premier délai se lit", 350L,
                card.firstRepeatDelay());
        long previous = card.firstRepeatDelay();
        for (int at = 0; at < 5; at++) {
            assertTrue("le cran de répétition se pose", card.repeatTick());
            long next = card.nextRepeatDelay();
            assertTrue("l'accélération resserre le délai (cran " + at + ")",
                    next <= previous);
            previous = next;
        }
        assertEquals("cinq crans de répétition se posent",
                List.of("11", "12", "13", "14", "15"), edits.placed);
        assertTrue("le relâchement se consomme", card.onRelease());
        assertEquals("l'UP n'ajoute pas son cran", 5, edits.placed.size());
    }

    /**
     * Le curseur se RECALE à sa position relative : devant le
     * nombre il demeure devant, derrière il demeure derrière,
     * dedans il se borne au texte neuf.
     */
    @Test
    public void theCaretStaysRelativeToTheNumber() {
        // devant : |10 → |11
        assertEquals("devant il demeure devant", 0,
                NumberTweakCard.aimedCaret(0, 0, 2, 2));
        // derrière : 10| → 11|
        assertEquals("derrière il demeure derrière", 2,
                NumberTweakCard.aimedCaret(2, 0, 2, 2));
        // derrière, le nombre qui raccourcit : 10| → 9|
        assertEquals("derrière il suit la fin neuve", 1,
                NumberTweakCard.aimedCaret(2, 0, 2, 1));
        // dedans : la borne du texte neuf
        assertEquals("dedans il se borne", 1,
                NumberTweakCard.aimedCaret(1, 0, 2, 1));
        // hors de la plage : la borne du début
        assertEquals("avant la plage il se borne au début", 4,
                NumberTweakCard.aimedCaret(2, 4, 6, 3));
    }

    /**
     * Le littéral REPOSÉ (l'écran d'un cran) re-naît : la pastille
     * le suit sans clignoter, le cran s'y chaîne.
     */
    @Test
    public void theCardFollowsTheFreshLiteral() {
        card.bind(edits);
        card.open(numberIn("val x = 10", 10));
        settle();
        touchMiddleOf(NumberTweakCard.Zone.PLUS);
        card.onRelease();
        assertEquals("le premier cran se pose", "11", edits.placed.get(0));
        // l'hôte re-naît le littéral neuf (10 → 11 au même endroit)
        card.retarget(numberIn("val x = 11", 10));
        assertEquals("le littéral neuf se lit", 11.0,
                card.literal().value(), 0.0);
        touchMiddleOf(NumberTweakCard.Zone.PLUS);
        card.onRelease();
        assertEquals("le cran se chaîne sur le neuf", "12",
                edits.placed.get(1));
    }


    // ── L'INTERRUPTEUR BOOLÉEN (le « true/false → switch » du plan H) ──

    /** Le littéral booléen dans le texte donné. */
    private static LiteralTweak.Bool boolIn(String doc, int caret) {
        return LiteralTweak.boolAt(doc, caret, LiteralTweak.Mode.CODE);
    }

    /**
     * L'interrupteur naît du booléen : la carte vit, le littéral
     * numérique n'y vit PAS (la rangée est un interrupteur, pas des
     * crans).
     */
    @Test
    public void theBoolOpensTheSwitch() {
        card.openBool(boolIn("val x = true", 11));
        assertTrue("la carte vit", card.isShown());
        assertNull("aucun littéral numérique", card.literal());
        assertEquals("le booléen vit", 8, card.boolLiteral().start());
    }

    /**
     * La BASCULE du relâchement : l'écriture ORDINAIRE remplace le
     * mot par l'autre — SANS batch (une bascule = une unité),
     * sans répétition (l'appui tenu n'y vit pas).
     */
    @Test
    public void theReleaseTogglesInOneEdit() {
        card.bind(edits);
        card.openBool(boolIn("val x = true", 11));
        settle();
        assertTrue("le doigt prend la carte", touchMiddleOf(NumberTweakCard.Zone.VALUE));
        assertFalse("l'interrupteur n'est pas un bouton de cran",
                card.onStepButton());
        assertTrue("le relâchement joue", card.onRelease());
        assertEquals("la bascule écrit l'autre mot", 1, edits.placed.size());
        assertEquals("true devient false", "false", edits.placed.get(0));
        assertEquals("aucun batch ne s'ouvre", 0, edits.begun);
        // le second état bascule pareillement
        card.openBool(boolIn("val x = false", 12));
        settle();
        touchMiddleOf(NumberTweakCard.Zone.VALUE);
        card.onRelease();
        assertEquals("false devient true", "true", edits.placed.get(1));
    }

    /** L'interrupteur suit le mot REPOSÉ (la bascule vient d'écrire). */
    @Test
    public void theSwitchFollowsTheFreshBool() {
        card.openBool(boolIn("val x = true", 11));
        card.retargetBool(boolIn("val x = false", 12));
        assertEquals("le mot neuf se lit", false, card.boolLiteral().value());
    }

    /**
     * Les zones armées : le hors-carte se laisse au geste de
     * l'éditeur ; la zone du milieu n'est ni un bouton, ni un cran
     * de répétition.
     */
    @Test
    public void theZonesArmByTheirPlace() {
        card.open(numberIn("val x = 10", 10));
        settle();
        assertFalse("le hors-carte se laisse",
                card.onTouchArea(-100.0f, -100.0f));
        assertTrue("la poignée s'arme", touchMiddleOf(NumberTweakCard.Zone.VALUE));
        assertFalse("la poignée n'est pas un bouton de cran",
                card.onStepButton());
        card.onRelease();
        assertTrue("le bouton de hausse s'arme",
                touchMiddleOf(NumberTweakCard.Zone.PLUS));
        assertTrue("le bouton de cran vit", card.onStepButton());
        card.onRelease();
        assertFalse("le relâchement range l'arme",
                card.onStepButton());
    }
}
