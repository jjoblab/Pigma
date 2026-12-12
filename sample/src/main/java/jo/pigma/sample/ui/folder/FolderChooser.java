package jo.pigma.sample.ui.folder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.util.List;

import jo.pigma.sample.CrashJournal;
import jo.pigma.sample.data.Prefs;
import jo.pigma.sample.data.ProjectRepository;
import jo.pigma.sample.ui.editor.EditorHost;

/**
 * LE CHOIX DE DOSSIER SAF (phase 2 de la refonte, extrait de la
 * coque à la phase 6 — le plan §4.1 : « Ouvrir un dossier ») : le
 * retour du cadre s'y reçoit (les derniers projets se retiennent),
 * les documents du dossier s'y listent, le tap ouvre le document
 * (la lecture part au service d'écriture, le document prend la vue
 * à son retour). La coque ne tient que le routage du tiroir et le
 * résultat du cadre.
 */
public final class FolderChooser {

    /** La requête d'ouverture de dossier (le résultat du cadre). */
    public static final int REQUEST_OPEN_FOLDER = 4102;

    private FolderChooser() {
    }

    /**
     * L'INTENT du choix part au cadre (le tiroir y mène).
     *
     * @return l'intent à lancer (ACTION_OPEN_DOCUMENT_TREE)
     */
    public static Intent openFolderIntent() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    }

    /**
     * LE RÉSULTAT DU CADRE arrive : le dossier se retient (les
     * derniers projets), les documents se listent au service
     * d'écriture (jamais le fil d'interface).
     *
     * @param activity l'écran hôte (le résultat du cadre y revient)
     * @param host     l'hôte de l'éditeur (la lecture du dossier)
     * @param prefs    les préférences (les derniers projets)
     * @param data     l'intent du résultat (null : refus)
     * @return vrai quand le dossier se prend
     */
    public static boolean onFolderResult(Activity activity, EditorHost host,
            Prefs prefs, Intent data) {
        if (data == null || data.getData() == null) {
            return false;
        }
        Uri folder = data.getData();
        prefs.addRecentFolder(folder);
        CrashJournal.setSection("SAF : " + folder.getLastPathSegment());
        host.openSafFolder(folder,
                entries -> showEntries(activity, host, entries));
        return true;
    }

    /**
     * Les documents du dossier choisi s'affichent : le tap ouvre le
     * document (la lecture part au service, le document prend la
     * vue à son retour).
     */
    private static void showEntries(Activity activity, EditorHost host,
            List<ProjectRepository.FolderEntry> entries) {
        if (entries.isEmpty()) {
            Toast.makeText(activity,
                    "le dossier ne porte aucun document",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[entries.size()];
        for (int at = 0; at < entries.size(); at++) {
            names[at] = entries.get(at).name();
        }
        new AlertDialog.Builder(activity)
                .setTitle("Documents du dossier")
                .setItems(names, (dialog, which) -> host
                        .openExternalDocument(names[which],
                                entries.get(which).documentUri()))
                .show();
    }
}
