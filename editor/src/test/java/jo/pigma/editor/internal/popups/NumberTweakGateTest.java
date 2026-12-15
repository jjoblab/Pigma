package jo.pigma.editor.internal.popups;

import jo.pigma.editor.input.LiteralTweak;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * LA PORTE DE LA PASTILLE DU NOMBRE : les règles pures de sa
 * naissance — la sélection vivante, la composition du clavier, la
 * complétion et l'aide aux paramètres parlent d'abord ; le mode du
 * regard suit le langage (le balisage édite ses valeurs citées, le
 * code écarte ses chaînes).
 */
public class NumberTweakGateTest {

    /** Le littéral d'un nombre dans le texte donné. */
    private static LiteralTweak.Number numberIn(String doc, int caret) {
        return LiteralTweak.numberAt(doc, caret, LiteralTweak.Mode.CODE);
    }

    /**
     * La naissance : les quatre portes se ferment (sélection,
     * composition, complétion, signature) ou le littéral manque.
     */
    @Test
    public void theRevealNeedsEveryDoorOpen() {
        LiteralTweak.Number literal = numberIn("val x = 10", 10);
        assertTrue("toutes portes ouvertes : la pastille naît",
                NumberTweakGate.reveals(false, false, false, false, literal));
        assertFalse("la sélection vivante la tait",
                NumberTweakGate.reveals(true, false, false, false, literal));
        assertFalse("la composition du clavier la tait",
                NumberTweakGate.reveals(false, true, false, false, literal));
        assertFalse("la complétion parle d'abord",
                NumberTweakGate.reveals(false, false, true, false, literal));
        assertFalse("l'aide aux paramètres parle d'abord",
                NumberTweakGate.reveals(false, false, false, true, literal));
        assertFalse("sans littéral rien ne naît",
                NumberTweakGate.reveals(false, false, false, false, null));
    }

    /**
     * Le mode du regard : le balisage (XML, HTML) édite ses valeurs
     * citées, le reste du code écarte ses chaînes.
     */
    @Test
    public void theModeFollowsTheLanguage() {
        assertEquals("le XML édite ses valeurs citées",
                LiteralTweak.Mode.MARKUP, NumberTweakGate.modeOf("XML"));
        assertEquals("le HTML édite ses valeurs citées",
                LiteralTweak.Mode.MARKUP, NumberTweakGate.modeOf("HTML"));
        assertEquals("le Kotlin vit en code",
                LiteralTweak.Mode.CODE, NumberTweakGate.modeOf("Kotlin"));
        assertEquals("le Java vit en code",
                LiteralTweak.Mode.CODE, NumberTweakGate.modeOf("Java"));
        assertEquals("le langage inconnu vit en code",
                LiteralTweak.Mode.CODE, NumberTweakGate.modeOf(null));
        // la preuve par l'exemple : un nombre CITÉ du balisage
        // s'ajuste, le même nombre dans une chaîne du code ne
        // s'ajuste pas
        LiteralTweak.Number quoted = LiteralTweak.numberAt(
                "<Button android:layout_margin=\"16dp\" />", 31,
                NumberTweakGate.modeOf("XML"));
        assertTrue("la valeur citée du balisage s'ajuste", quoted != null);
        LiteralTweak.Number inString = LiteralTweak.numberAt(
                "val greeting = \"16dp\"", 20,
                NumberTweakGate.modeOf("Kotlin"));
        assertNull("le nombre d'une chaîne du code ne s'ajuste pas",
                inString);
    }
}
