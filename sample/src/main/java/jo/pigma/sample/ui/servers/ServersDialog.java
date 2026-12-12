package jo.pigma.sample.ui.servers;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import jo.pigma.sample.CrashJournal;
import jo.pigma.sample.lsp.ServerCatalog;
import jo.pigma.sample.ui.editor.EditorHost;

/**
 * L'ÉCRAN DES SERVEURS (phase 3 de la refonte, extrait de la coque à
 * la phase 6 — le plan §4.3) : le CATALOGUE des serveurs connus
 * (démo en processus, EmmyLua réel, externe configurable), le
 * JOURNAL DE TRAFIC (repliable dans la fenêtre défilante), le
 * BRANCHEMENT (le bouton de la démo) et LA COMMANDE du serveur
 * externe. La coque ne tient que le routage du tiroir.
 */
public final class ServersDialog {

    private ServersDialog() {
    }

    /**
     * L'ÉCRAN S'OUVRE : le catalogue se lit (le nom, l'espèce, la
     * description de chaque serveur), le journal de trafic suit, le
     * branchement de la démo et la commande du serveur externe y
     * mènent.
     *
     * @param activity l'écran hôte (la fenêtre y vit)
     * @param host     l'hôte de l'éditeur (l'état de la liaison, le
     *                 journal, les branchements)
     */
    public static void show(Activity activity, EditorHost host) {
        CrashJournal.setSection("écran des serveurs");
        StringBuilder content = new StringBuilder();
        for (ServerCatalog.Server server : ServerCatalog.known()) {
            content.append(server.name()).append(" (")
                    .append(server.kind()).append(")\n")
                    .append(server.description()).append("\n\n");
        }
        content.append("── le journal de trafic ──\n");
        for (String line : host.journal().snapshot()) {
            content.append(line).append('\n');
        }
        TextView body = new TextView(activity);
        body.setText(content);
        body.setPadding(dp(activity, 20), dp(activity, 12),
                dp(activity, 20), dp(activity, 12));
        ScrollView scroller = new ScrollView(activity);
        scroller.addView(body);
        new AlertDialog.Builder(activity)
                .setTitle(host.lspLabel() == null
                        ? "Serveurs de langage — aucun branché"
                        : "Serveurs de langage — " + host.lspLabel())
                .setView(scroller)
                .setPositiveButton("Serveur de démo",
                        (dialog, which) -> host.connectDemoServer())
                .setNeutralButton("Serveur externe…",
                        (dialog, which) -> askExternalCommand(activity, host))
                .setNegativeButton("Fermer", (dialog, which) -> { })
                .show();
    }

    /**
     * LA COMMANDE DU SERVEUR EXTERNE se demande (une commande et ses
     * arguments — p. ex. via Termux).
     */
    private static void askExternalCommand(Activity activity, EditorHost host) {
        EditText field = new EditText(activity);
        field.setHint("commande et arguments "
                + "(p. ex. termux-exec lua-language-server)");
        new AlertDialog.Builder(activity)
                .setTitle("Serveur externe")
                .setView(field)
                .setPositiveButton("Lancer", (dialog, which) ->
                        host.connectExternalServer(field.getText().toString()))
                .setNegativeButton("Annuler", (dialog, which) -> { })
                .show();
    }

    private static int dp(Activity activity, int value) {
        return (int) (value * activity.getResources()
                .getDisplayMetrics().density);
    }
}
