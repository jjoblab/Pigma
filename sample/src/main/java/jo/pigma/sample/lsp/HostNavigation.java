package jo.pigma.sample.lsp;

import android.app.Activity;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jo.pigma.lsp.LspTextEdit;
import jo.pigma.sample.data.DocumentStore;
import jo.pigma.sample.domain.LanguageRegistry;
import jo.pigma.sample.domain.OpenDocuments;
import jo.pigma.sample.data.ProjectRepository;
import jo.pigma.sample.ui.editor.EditorHost;

/**
 * LA NAVIGATION DE L'HÔTE (phase 3 de la refonte — le plan §4.4) :
 * l'éditeur ne tient qu'un document, l'hôte en tient douze —
 * l'aller-à la définition ou les références du serveur peuvent
 * viser UN AUTRE FICHIER : l'écouteur y reçoit les places
 * d'ailleurs (l'onglet du document cible s'ouvre, le curseur y
 * saute). LES REMPLACEMENTS DES AUTRES DOCUMENTS (le renommage, un
 * correctif par commande — {@code workspace/applyEdit}) y arrivent
 * aussi : l'hôte, qui tient les fichiers, les pose.
 *
 * <p>La confirmation listant les fichiers touchés et « l'annuler
 * tout » d'un bloc (l'instantané des fichiers avant écriture)
 * arrivent à la phase suivante ; ici, les remplacements se posent
 * et le journal dit quoi.</p>
 */
public final class HostNavigation
        implements jo.pigma.editor.lsp.LspEditor.NavigationListener {

    private final Activity activity;
    private final EditorHost host;
    private final LanguageRegistry languages;
    private final ProjectRepository repository;
    private final OpenDocuments openDocuments;

    /**
     * La navigation se construit sur son hôte (l'ouverture et le
     * saut y vivent) et le dépôt des projets (les fichiers y
     * s'écrivent).
     *
     * @param activity      l'écran (les toasts y parlent)
     * @param host          l'hôte de l'éditeur (ouvrir, sauter)
     * @param languages     le registre (l'URI dit le document)
     * @param repository    le dépôt de projets (les fichiers réels)
     * @param openDocuments les documents ouverts (le côté fichier)
     */
    public HostNavigation(Activity activity, EditorHost host,
            LanguageRegistry languages, ProjectRepository repository,
            OpenDocuments openDocuments) {
        this.activity = activity;
        this.host = host;
        this.languages = languages;
        this.repository = repository;
        this.openDocuments = openDocuments;
    }

    /**
     * LES PLACES D'AILLEURS : l'onglet du document cible s'ouvre (le
     * projet d'exemple y vit — l'URI du protocole y dit le document)
     * et le curseur saute à la première place.
     *
     * @param uri    le document d'ailleurs
     * @param places les places visées dans CE document, jamais null
     */
    @Override
    public void onExternalPlaces(String uri,
            List<jo.pigma.lsp.LspLocation> places) {
        String name = languages.tabNameOfUri(uri);
        if (name == null) {
            Toast.makeText(activity,
                    "le document d'ailleurs ne fait pas du projet : "
                            + uri, Toast.LENGTH_LONG).show();
            return;
        }
        host.openDemoDocument(name);
        if (!places.isEmpty()) {
            host.jumpTo(places.get(0).range());
        }
    }

    /**
     * LES REMPLACEMENTS DES AUTRES DOCUMENTS : chaque document visé
     * (l'URI y dit le document du projet) se pose — les
     * remplacements s'appliquent à son texte (les plages du
     * protocole sur le texte à fins simples), l'écriture part au
     * service (atomique, l'encodage et les fins de ligne
     * d'origine — jamais le fil d'interface). Le journal de l'écran
     * des serveurs dit les fichiers touchés.
     *
     * @param edits les remplacements par URI (le document courant
     *              n'y figure pas), jamais null
     * @return vrai quand l'hôte a tout posé
     */
    @Override
    public boolean onExternalEdits(Map<String, List<LspTextEdit>> edits) {
        // LA PHASE 4 PORTE LA CONFIRMATION : les instantanés se
        // prennent avant écriture, les documents touchés se
        // listent, l'annulation d'un bloc y vit
        int matching = 0;
        for (String uri : edits.keySet()) {
            if (languages.tabNameOfUri(uri) != null) {
                matching++;
            }
        }
        if (matching == 0) {
            return false;
        }
        EditConfirmation.confirm(activity, host, languages, edits);
        return true;
    }

}
