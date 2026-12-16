package jo.pigma.editor.popups;

import java.util.List;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * La carte de complétion aux candidats ENTIERS (JVM, sans canevas) :
 * l'entrée porte l'obsolescence, la documentation et le remplacement
 * propre du serveur — la documentation se pose DANS l'entrée (elle y
 * survit au re-filtre), le candidat nu garde sa pose d'avant, la
 * plage du remplacement se normalise (la plage inversée se laisse).
 * Le défaut du rapport des popups : le candidat arrivait réduit à
 * son libellé.
 */
public class CompletionCardTest {

    /** La carte éprouvée, à la densité unité. */
    private final CompletionCard card = new CompletionCard(1.0f);

    /**
     * L'entrée ENTIÈRE : l'obsolescence, la documentation balisée et
     * le remplacement propre du serveur y vivrent ; la documentation
     * se pose DANS l'entrée et y survit à la re-filtration.
     */
    @Test
    public void theEntireEntryCarriesTheServerFields() {
        CompletionCard.Entry entry = new CompletionCard.Entry("premiere",
                "la fonction première", CompletionCard.KIND_FUNCTION, true,
                "La **première** fonction.", true, "premiere", 12, 21);
        assertTrue("l'obsolescence se porte", entry.deprecated());
        assertEquals("la documentation se porte", "La **première** fonction.",
                entry.documentation());
        assertTrue("le genre du balisage se porte", entry.markdownDoc());
        assertEquals("le texte d'insertion se porte", "premiere",
                entry.insertText());
        assertEquals("la plage du remplacement se porte", 12, entry.insertStart());
        assertEquals("la fin de la plage se porte", 21, entry.insertEnd());
        // la plage INVERSÉE se laisse (le serveur peut dériver — le
        // préfixe tapé reste la règle)
        CompletionCard.Entry inverted = new CompletionCard.Entry("a", "", 0,
                false, "", false, "", 21, 12);
        assertEquals("la plage inversée se laisse", -1, inverted.insertStart());
        assertEquals("la plage inversée se laisse (fin)", -1, inverted.insertEnd());
        // le candidat NU garde sa pose d'avant (libellé seul, préfixe remplacé)
        CompletionCard.Entry bare = new CompletionCard.Entry("prime", "",
                CompletionCard.KIND_UNKNOWN);
        assertFalse("le candidat nu n'est pas obsolète", bare.deprecated());
        assertEquals("le candidat nu ne porte pas de documentation", "",
                bare.documentation());
        assertEquals("le candidat nu ne porte pas de texte propre", "",
                bare.insertText());
        assertEquals("le candidat nu remplace le mot tapé", -1, bare.insertStart());
    }

    /**
     * La documentation se pose DANS l'entrée : elle survit au
     * re-filtre QUI NE CHANGE PAS LA LISTE (mêmes candidats — la
     * documentation reste la sienne) ; un nom disparu de la carte
     * se laisse.
     */
    @Test
    public void theDocumentationSettlesInTheEntry() {
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                CompletionCard.KIND_UNKNOWN)), "pre");
        assertTrue("la documentation se pose sur le candidat vivant",
                card.setDocumentation("premiere", "La documentation résolue.",
                        true));
        assertEquals("la documentation vit dans l'entrée",
                "La documentation résolue.",
                card.entries().get(0).documentation());
        assertTrue("le genre du balisage vit dans l'entrée",
                card.entries().get(0).markdownDoc());
        assertFalse("un nom disparu se laisse",
                card.setDocumentation("autre", "rien", false));
        // le re-filtre QUI CHANGE la liste repart SANS documentation
        // (l'entrée neuve la porte vide — la vue y redemande : la
        // résolution la rend) ; le re-filtre SANS changement la garde
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                CompletionCard.KIND_UNKNOWN), new CompletionCard.Entry(
                        "prems", "", CompletionCard.KIND_UNKNOWN)), "prem");
        assertEquals("la liste changée repart sans documentation", "",
                card.entries().get(0).documentation());
    }

    /**
     * Le candidat choisi SURVIT au re-filtre ET porte sa
     * documentation à travers — la carte appelle set() sans
     * documentation, la documentation posée avant ne revient PAS
     * (l'entrée neuve remplace l'ancienne : la documentation arrive
     * APRÈS, la résolution la porte).
     */
    @Test
    public void theChosenCandidateSurvivesTheRefilter() {
        card.set(List.of(new CompletionCard.Entry("premier", "", 0),
                new CompletionCard.Entry("second", "", 0)), "pre");
        card.onArrow(1);
        card.onArrow(1);
        assertEquals("le candidat choisi vit", 1, card.highlighted());
        card.set(List.of(new CompletionCard.Entry("premier", "", 0),
                new CompletionCard.Entry("second", "", 0)), "prem");
        assertEquals("le candidat choisi survit", 1, card.highlighted());
        card.setDocumentation("second", "La doc du second.", false);
        assertEquals("la documentation du CHOISI se montre", "La doc du second.",
                card.entries().get(card.highlighted()).documentation());
    }

    /**
     * LE ⓘ DU CANDIDAT DOCUMENTÉ : le tap sur
     * l'emplacement d'info SÉLECTIONNE la rangée (le choix explicite
     * s'y arme — l'Entrée peut valider) et n'INSÈRE PAS le candidat
     * (le relâchement d'une rangée nue insère, celui du ⓘ documente).
     */
    @Test
    public void theInfoSlotSelectsAndDocuments() {
        // la rangée NUE d'abord : le relâchement n'arme PAS le choix
        // (l'insertion vit, pas la documentation)
        card.set(List.of(
                new CompletionCard.Entry("premiere", "",
                        CompletionCard.KIND_WORD),
                new CompletionCard.Entry("seconde", "", CompletionCard.KIND_WORD)),
                "pre");
        PopupMetrics metrics = new PopupMetrics(78.0f, 16.0f, 16.0f, 16.0f,
                1080.0f, 1920.0f, 60.0f, 20.0f, 1.0f, 120.0f, 500.0f);
        card.draw(new android.graphics.Canvas(), metrics);
        assertTrue("le tap sur la rangée nue se consomme",
                card.onTouchArea(card.poseX() + 40.0f, card.rowCenterY(0)));
        assertTrue("le relâchement de la rangée nue se joue", card.onRelease());
        assertFalse("la rangée nue n'arme pas le choix", card.chosen());
        // LE ⓘ du candidat documenté : le tap sur l'emplacement
        // d'info SÉLECTIONNE la rangée (le choix explicite s'y arme —
        // l'Entrée peut valider) et n'INSÈRE PAS le candidat
        card.set(List.of(
                new CompletionCard.Entry("premiere", "", "Int",
                        CompletionCard.KIND_FIELD, false, "La doc.", false,
                        "", -1, -1),
                new CompletionCard.Entry("seconde", "", CompletionCard.KIND_WORD)),
                "pre");
        card.draw(new android.graphics.Canvas(), metrics);
        float rowY = card.rowCenterY(0);
        // l'emplacement d'info : le bord droit de la rangée
        float infoX = card.poseX() + card.width() - 20.0f;
        assertTrue("le tap sur l'emplacement d'info se consomme",
                card.onTouchArea(infoX, rowY));
        assertEquals("la rangée du ⓘ se sélectionne", 0, card.highlighted());
        assertTrue("le relâchement du ⓘ se joue", card.onRelease());
        assertTrue("le ⓘ arme le CHOIX explicite (l'Entrée peut valider)",
                card.chosen());
    }

    /**
     * LA BASCULE LISTE ↔ DOCUMENTATION (le petit écran de
     * la référence) : la place manquante à droite y REMPLACE la liste
     * par la documentation du candidat courant (plein cadre) ; le tap
     * joue le « ‹ Retour » — la liste renaît, l'écart ne survit pas à
     * un autre candidat.
     */
    @Test
    public void theDocumentationFlipsOnSmallScreens() {
        card.set(List.of(new CompletionCard.Entry("premiere", "", "",
                CompletionCard.KIND_WORD, false, "La doc du candidat.", false,
                "", -1, -1)), "pre");
        // PETIT ÉCRAN : la place manque à droite (moins de 150 dp au
        // bord droit de la carte)
        PopupMetrics narrow = new PopupMetrics(78.0f, 16.0f, 16.0f, 16.0f,
                300.0f, 640.0f, 60.0f, 20.0f, 1.0f, 120.0f, 500.0f);
        card.draw(new android.graphics.Canvas(), narrow);
        assertTrue("la documentation remplace la liste (petit écran)",
                card.docFlipped());
        // le tap joue le retour — la documentation s'écarte
        assertTrue("le tap se consomme (le retour prime)",
                card.onTouchArea(card.poseX() + 40.0f, card.poseY() + 40.0f));
        assertTrue("le relâchement joue le retour", card.onRelease());
        assertEquals("l'écart se pose sur le candidat", "premiere",
                card.docDismissedFor());
        card.draw(new android.graphics.Canvas(), narrow);
        assertFalse("la liste renaît (l'écart tient)", card.docFlipped());
        // GRAND ÉCRAN : la place vit à droite — la documentation y
        // reste à CÔTÉ, jamais plein cadre
        PopupMetrics wide = new PopupMetrics(78.0f, 16.0f, 16.0f, 16.0f,
                1080.0f, 1920.0f, 60.0f, 20.0f, 1.0f, 120.0f, 500.0f);
        card.set(List.of(new CompletionCard.Entry("premiere", "", "",
                CompletionCard.KIND_WORD, false, "La doc du candidat.", false,
                "", -1, -1)), "pre");
        card.draw(new android.graphics.Canvas(), wide);
        assertFalse("la documentation vit à côté (grand écran)",
                card.docFlipped());
    }

    /**
     * LE CARACTÈRE DE VALIDATION (les commitCharacters du protocole)
     * : sa frappe POSE le candidat RETENU ; le candidat sans le
     * caractère ne se pose pas (la frappe ordinaire demeure) ; la
     * carte rangée n'en pose jamais.
     */
    @Test
    public void theCommitCharacterPosesTheRetainedCandidate() {
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                "la fonction", CompletionCard.KIND_FUNCTION, false, "", false,
                "", -1, -1, "(.")), "pre");
        assertTrue("le caractère de validation pose le candidat",
                card.onCommitChar('('));
        // le caractère ABSENT ne pose rien (la frappe ordinaire demeure)
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                "la fonction", CompletionCard.KIND_FUNCTION, false, "", false,
                "", -1, -1, "(.")), "pre");
        assertFalse("le caractère absent ne pose rien",
                card.onCommitChar('x'));
        // la carte RANGÉE n'en pose jamais
        card.set(java.util.List.of(), "");
        assertFalse("la carte rangée n'en pose jamais",
                card.onCommitChar('('));
    }

    /**
     * LA MAIN ARMÉE SURVIT À LA LISTE REMPLACÉE : le doigt armé au DOWN
     * peut voir la liste se REMPLACER avant son relâchement (la réponse
     * du serveur y remplace la carte, sa consommation aussi) — le
     * relâchement ne crashe plus (le terrain : « Index 0 out of bounds
     * for length 0 » au relâchement, la liste devenue VIDE sous le
     * doigt) ; la main ne pose plus ce qui n'existe plus, elle RETROUVE
     * le candidat qui survit (par son nom — le miroir du candidat
     * courant retenu).
     */
    @Test
    public void theArmedHandSurvivesTheReplacedList() {
        PopupMetrics metrics = new PopupMetrics(78.0f, 16.0f, 16.0f, 16.0f,
                1080.0f, 1920.0f, 60.0f, 20.0f, 1.0f, 120.0f, 500.0f);
        // LA LISTE SE VIDE entre l'appui et le relâchement (le crash du
        // terrain : la rangée armée 0, la liste de longueur 0)
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                CompletionCard.KIND_WORD)), "pre");
        card.draw(new android.graphics.Canvas(), metrics);
        assertTrue("le tap sur la rangée se consomme",
                card.onTouchArea(card.poseX() + 40.0f, card.rowCenterY(0)));
        card.set(List.of(), "");
        assertFalse("la main ne pose plus ce qui n'existe plus",
                card.onRelease());
        // LE CANDIDAT QUI SURVIT se retrouve et se pose (la réponse du
        // serveur remplace la liste — le nom armé y vit encore)
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                CompletionCard.KIND_WORD)), "pre");
        card.draw(new android.graphics.Canvas(), metrics);
        assertTrue("le tap sur la rangée se consomme",
                card.onTouchArea(card.poseX() + 40.0f, card.rowCenterY(0)));
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                        CompletionCard.KIND_WORD),
                new CompletionCard.Entry("premiere-bis", "",
                        CompletionCard.KIND_WORD)), "prem");
        assertTrue("la main retrouve le candidat vivant",
                card.onRelease());
        // LE CANDIDAT DISPARU désarme la main (l'UP ne joue rien)
        card.set(List.of(new CompletionCard.Entry("premiere", "",
                CompletionCard.KIND_WORD)), "pre");
        card.draw(new android.graphics.Canvas(), metrics);
        assertTrue("le tap sur la rangée se consomme",
                card.onTouchArea(card.poseX() + 40.0f, card.rowCenterY(0)));
        card.set(List.of(new CompletionCard.Entry("autre", "",
                CompletionCard.KIND_WORD)), "au");
        assertFalse("la main ne pose pas le candidat disparu",
                card.onRelease());
    }
}
