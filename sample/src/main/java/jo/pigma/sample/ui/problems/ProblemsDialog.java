package jo.pigma.sample.ui.problems;

import android.app.Activity;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.lsp.LspDiagnostic;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.ui.editor.EditorHost;

/**
 * L'ÉCRAN DES PROBLÈMES (phase 4 de la refonte — le plan §4.5 :
 * « feuille ou onglet listant les diagnostics de tous les fichiers
 * ouverts (navigation vers l'erreur) »). Le serveur branché y dit
 * ses diagnostics du document courant (le document de la liaison —
 * la démonstration en processus ne voit qu'un document à la fois ;
 * le registre partagé du Duo les étendra) : chaque ligne porte le
 * document, la ligne, le message — le tap y SAUTE (le document
 * s'ouvre, le curseur va à l'erreur).
 */
public final class ProblemsDialog {

    private ProblemsDialog() {
    }

    /**
     * LES PROBLÈMES SE LISTENT : les diagnostics du document
     * branché (le message, la ligne) — le tap ouvre le document et
     * y saute à l'erreur ; aucun problème se dit aussi (le calme
     * se lit, pas un panneau vide).
     *
     * @param activity  l'écran (la fenêtre y vit)
     * @param host      l'hôte de l'éditeur (la façade y vit)
     * @param languages le registre (le nom lisible du document)
     */
    public static void show(Activity activity, EditorHost host,
            LanguageRegistry languages) {
        LspEditor lsp = host.lsp();
        if (!lsp.isConnected() || lsp.diagnostics().isEmpty()) {
            Toast.makeText(activity,
                    "aucun problème au document branché",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String name = host.model().currentTab();
        String fileName = name == null
                ? "?" : languages.fileNameOf(name);
        List<LspDiagnostic> diagnostics = new ArrayList<>(lsp.diagnostics());
        String[] rows = new String[diagnostics.size()];
        for (int at = 0; at < diagnostics.size(); at++) {
            LspDiagnostic diagnostic = diagnostics.get(at);
            rows[at] = fileName + " — ligne "
                    + (diagnostic.range().start().line() + 1)
                    + " : " + diagnostic.message();
        }
        new android.app.AlertDialog.Builder(activity)
                .setTitle(diagnostics.size() + " problème(s)")
                .setItems(rows, (dialog, which) -> {
                    host.openDemoDocument(name);
                    host.jumpTo(diagnostics.get(which).range());
                })
                .setNegativeButton("Fermer", (dialog, which) -> { })
                .show();
    }
}
