package jo.pigma.editor.popups;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * L'échelle de police de l'hôte (PopupStyle.fontScale — le réglage
 * « taille des popups » d'un hôte comme JoIDE) : le rapport du terrain
 * disait SEULE la bulle d'info l'écouter — les autres cartes servaient
 * leurs tailles figées. La preuve tient aux rangées : la carte de
 * complétion ET la carte de diagnostics suivent l'échelle posée.
 */
public class PopupFontScaleTest {

    /** La carte éprouvée à la densité unité. */
    private static final PopupStyle GRAND = PopupStyle.builder()
            .fontScale(1.5f)
            .build();

    /**
     * La carte de complétion suit l'échelle : la rangée qui tient le
     * candidat grandi grandit pareil (la carte ne peut pas servir un
     * texte 1,5 fois plus gros dans une rangée figée).
     */
    @Test
    public void theCompletionRowsFollowTheHostFontScale() {
        CompletionCard card = new CompletionCard(1.0f);
        float plain = card.rowHeight();
        card.setStyle(GRAND);
        assertEquals("la rangée de complétion suit l'échelle de police",
                plain * 1.5f, card.rowHeight(), 0.01f);
    }

    /**
     * La carte de diagnostics suit l'échelle : la rangée du message
     * grandi pareil (la bulle d'info n'est plus la SEULE à écouter).
     */
    @Test
    public void theDiagnosticRowsFollowTheHostFontScale() {
        DiagnosticCard card = new DiagnosticCard(1.0f);
        float plain = card.rowHeight();
        card.setStyle(GRAND);
        assertEquals("la rangée de diagnostics suit l'échelle de police",
                plain * 1.5f, card.rowHeight(), 0.01f);
    }

    /**
     * L'échelle unité ne change RIEN : le style par défaut du harnais
     * (1,0) rend les mêmes rangées qu'avant le correctif — le réglage
     * éteint ne déplace pas les cartes.
     */
    @Test
    public void theUnitScaleKeepsTheDefaultRows() {
        CompletionCard card = new CompletionCard(1.0f);
        float plain = card.rowHeight();
        card.setStyle(PopupStyle.defaults());
        assertEquals("l'échelle unité garde les rangées par défaut",
                plain, card.rowHeight(), 0.01f);
    }
}
