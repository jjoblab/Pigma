package jo.pigma.sample.diagnostics;

import android.app.Activity;
import android.graphics.Typeface;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

import jo.pigma.sample.CrashJournal;

/**
 * LES BOÎTES DE PLANTAGE (phase 1 de la refonte — les dialogues
 * vivaient dans l'écran) : l'ANNONCE AUTOMATIQUE à la réouverture
 * (un dialogue par plantage du journal, la pile au complet et sa
 * section) et la CONSULTATION MANUELLE (le tiroir y mène — le
 * journal se relise à la demande et s'efface d'un clic). Le journal
 * lui-même ([CrashJournal]) demeure, séparé de l'écran — le plan
 * l'exige ainsi.
 */
public final class CrashDialogs {

    private CrashDialogs() {
    }

    /**
     * Les plantages non consommés s'affichent : une boîte de
     * dialogue par plantage du journal (la pile complète, la
     * section où il est arrivé). L'utilisateur copie le texte au
     * bouton « Copier les logs » (le presse-papiers le porte, le
     * diagnostic part avec lui) ou l'efface ; les plantages
     * affichés sont consommés — la prochaine ouverture ne les
     * remontre pas.
     *
     * @param activity l'écran hôte (les dialogues y naissent)
     * @param storage le répertoire du stockage interne
     */
    public static void announcePending(Activity activity, File storage) {
        List<String> crashes = CrashJournal.pendingCrashes(storage);
        if (crashes.isEmpty()) {
            return;
        }
        for (int i = 0; i < crashes.size(); i++) {
            String crash = crashes.get(i);
            String body = crash + "\n(section : "
                    + sectionOfCrash(crash) + ")";
            android.app.AlertDialog.Builder dialog =
                    new android.app.AlertDialog.Builder(activity);
            dialog.setTitle("Plantage " + (i + 1) + " sur "
                    + crashes.size() + " — copiez-le, il dit la cause");
            // le message du dialogue : le plantage au complet, la
            // sélection y reste possible (copier au long-pression)
            TextView crashView = new TextView(activity);
            crashView.setTypeface(Typeface.MONOSPACE);
            crashView.setTextSize(11.0f);
            crashView.setText(body);
            crashView.setPadding(dp(activity, 12), dp(activity, 8),
                    dp(activity, 12), dp(activity, 8));
            dialog.setView(crashView);
            // COPIER LES LOGS : le plantage au complet part au
            // presse-papiers d'un bouton — l'utilisateur colle la
            // pile à l'analyse sans sélectionner à la main
            dialog.setPositiveButton("Copier les logs", (which, whichButton) -> {
                copyText(activity, body);
                CrashJournal.clear(storage);
            });
            dialog.setNeutralButton("Garder", (which, whichButton) -> {
            });
            dialog.show();
        }
    }

    /**
     * Le journal des crashs se consulte (le tiroir y mène) : les
     * plantages capturés s'y relisent à la demande (la pile au
     * complet, la section où chacun est arrivé) et s'effacent d'un
     * clic — la consultation manuelle complète l'annonce
     * automatique à la réouverture.
     *
     * @param activity l'écran hôte (les dialogues y naissent)
     * @param storage  le répertoire du stockage interne
     */
    public static void showJournal(Activity activity, File storage) {
        List<String> crashes = CrashJournal.pendingCrashes(storage);
        CrashJournal.setSection("journal des crashs");
        if (crashes.isEmpty()) {
            Toast.makeText(activity, "aucun plantage au journal — "
                    + "la section courante est « "
                    + CrashJournal.currentSection() + " »",
                    Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder body = new StringBuilder();
        for (String crash : crashes) {
            body.append(crash.trim()).append("\n\n");
        }
        android.app.AlertDialog.Builder dialog =
                new android.app.AlertDialog.Builder(activity);
        dialog.setTitle(crashes.size() + " plantage(s) capturé(s)");
        TextView crashView = new TextView(activity);
        crashView.setTypeface(Typeface.MONOSPACE);
        crashView.setTextSize(11.0f);
        crashView.setText(body.toString().trim());
        crashView.setPadding(dp(activity, 12), dp(activity, 8),
                dp(activity, 12), dp(activity, 8));
        dialog.setView(crashView);
        dialog.setPositiveButton("Copier les logs", (which, whichButton) ->
                copyText(activity, body.toString().trim()));
        dialog.setNeutralButton("Effacer", (which, whichButton) -> {
            CrashJournal.clear(storage);
            Toast.makeText(activity, "journal effacé", Toast.LENGTH_SHORT)
                    .show();
        });
        dialog.show();
    }

    /**
     * La copie au presse-papiers : le texte y part (le bouton
     * « Copier les logs » des plantages s'en sert), un toast le
     * confirme à l'écran.
     *
     * @param activity l'écran hôte (le presse-papiers y vit)
     * @param text     le texte à copier, jamais null
     */
    private static void copyText(Activity activity, String text) {
        android.content.ClipData clip =
                android.content.ClipData.newPlainText("pigma-crash", text);
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager)
                        activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
        }
        Toast.makeText(activity, "logs du plantage copiés (" + text.length()
                + " caractères) — collez-les à l'analyse",
                Toast.LENGTH_LONG).show();
    }

    /**
     * La section d'un plantage écrit : la ligne « section : … » du
     * journal s'y lit (le champ va avec la pile).
     *
     * @param crash l'entrée du journal
     * @return la section citée, « ? » si absente
     */
    private static String sectionOfCrash(String crash) {
        for (String line : crash.split("\n")) {
            if (line.startsWith("section : ")) {
                return line.substring("section : ".length());
            }
        }
        return "?";
    }

    /** Les dip deviennent des pixels de l'écran. */
    private static int dp(Activity activity, int value) {
        return (int) (value
                * activity.getResources().getDisplayMetrics().density);
    }
}
