package jo.pigma.editor.lsp;

import java.util.List;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemLabelDetails;
import org.junit.Test;

import jo.pigma.lsp.LspCompletionItem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/**
 * LA LIAISON HOMONYME du choix de complétion (le terrain du retour : «
 * l'import n'est pas ajouté [à la sélection de Modifier] » — les DEUX
 * `Modifier` vivent ensemble depuis le serveur, chacun avec son
 * paquet) : le PREMIER porteur du nom liait le choix à sa
 * place — le resolve rendait l'import de L'AUTRE paquet (ou rien au
 * second geste : déjà importé de la première pose — la boucle du
 * terrain). L'ORIGINE de la rangée (le FQN sous le nom) départage.
 */
public class CompletionBindingTest {

    /** Un candidat du protocole : libellé + description (le FQN sous le nom). */
    private static LspCompletionItem item(String label, String description) {
        CompletionItem raw = new CompletionItem();
        raw.setLabel(label);
        CompletionItemLabelDetails details = new CompletionItemLabelDetails();
        details.setDescription(description);
        raw.setLabelDetails(details);
        return LspCompletionItem.fromLsp(raw);
    }

    /** Le cache du terrain : l'homonyme java.lang.reflect DEVANT celui d'androidx (l'ordre d'arrivée du serveur). */
    private final List<LspCompletionItem> cache = List.of(
            item("Modifier", "java.lang.reflect.Modifier"),
            item("Modifier", "androidx.compose.ui.Modifier"),
            item("Text", "androidx.compose.material3.Text"));

    /** L'ORIGINE départage : la rangée androidx lie le candidat androidx, pas le premier venu. */
    @Test
    public void theOriginDecidesTheHomonym() {
        LspCompletionItem androidx = LspEditor.bindByNameAndOrigin(
                cache, "Modifier", "androidx.compose.ui.Modifier");
        assertSame("la rangée androidx lie SON candidat",
                cache.get(1), androidx);
        LspCompletionItem reflect = LspEditor.bindByNameAndOrigin(
                cache, "Modifier", "java.lang.reflect.Modifier");
        assertSame("la rangée java.lang.reflect lie SON candidat",
                cache.get(0), reflect);
    }

    /** Sans origine sur la rangée (un local, un mot-clé), le premier porteur du nom demeure. */
    @Test
    public void theBareRowKeepsTheFirstCarrier() {
        assertSame("la rangée nue garde la liaison d'avant",
                cache.get(0), LspEditor.bindByNameAndOrigin(cache, "Modifier", ""));
        assertNull("le nom inconnu ne lie rien",
                LspEditor.bindByNameAndOrigin(cache, "Column", ""));
    }

    /** L'ORIGINE se lit : la description du labelDetails d'abord, le détail QUALIFIÉ du serveur en repli. */
    @Test
    public void theOriginReadsTheDescriptionThenTheQualifiedDetail() {
        assertEquals("androidx.compose.material3.Text",
                LspEditor.originOf(cache.get(2)));
        CompletionItem before = new CompletionItem();
        before.setLabel("ArrayList");
        before.setDetail("java.util.ArrayList");
        assertEquals("le détail QUALIFIÉ du serveur d'avant demeure l'origine",
                "java.util.ArrayList", LspEditor.originOf(LspCompletionItem.fromLsp(before)));
        CompletionItem signature = new CompletionItem();
        signature.setLabel("filter");
        signature.setDetail("(predicate: (T) -> Boolean): List<T>");
        assertEquals("une signature n'est JAMAIS une origine",
                "", LspEditor.originOf(LspCompletionItem.fromLsp(signature)));
    }
}
