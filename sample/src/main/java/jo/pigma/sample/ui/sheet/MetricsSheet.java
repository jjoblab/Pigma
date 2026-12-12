package jo.pigma.sample.ui.sheet;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jo.pigma.editor.EditorView;
import jo.pigma.editor.lsp.LspEditor;
import jo.pigma.sample.ui.main.MainViewModel;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;

/**
 * LA FEUILLE DES MESURES (phase 1b de la refonte — le panneau vivait
 * dans l'écran) : les mesures du moteur (première coloration, coût de
 * demande, coût de frappe, lignes lexées, trame), le JOURNAL DU
 * SCÉNARIO (une ligne par événement, borné), le bouton de copie —
 * le relevé appareil de {@code docs/perf.md} se colle depuis ici.
 *
 * <p>Le veilleur y vit aussi : tant que le fil de fond remplit, la
 * feuille suit les lignes lexées qui montent ; la fin du remplissage
 * s'inscrit au journal avec sa montre. L'écran ne garde que la
 * disposition (le comportement de feuille du cadre) — le contenu et
 * ses machines sont ici.</p>
 */
public final class MetricsSheet {

    /**
     * L'HÔTE de la feuille : ce que l'écran seul sait (l'éditeur, la
     * façade LSP et son étiquette, l'état de l'écran, la manière de
     * convertir des dip en pixels).
     */
    public interface Host {

        /** L'éditeur dont les mesures se lisent. */
        EditorView editor();

        /** La façade du serveur de langage (sa ligne de mesures). */
        LspEditor lsp();

        /** L'étiquette du serveur branché (null : aucun). */
        String lspLabel();

        /** L'état de l'écran (le scénario y nomme le journal). */
        MainViewModel model();

        /** Les dip deviennent des pixels de l'écran. */
        int dp(int value);
    }

    /** Délai entre deux rafraîchissements du panneau pendant le remplissage. */
    private static final long DIAGNOSTIC_WATCH_MS = 200L;

    /** Lignes du journal au-delà desquelles les plus anciennes tombent. */
    private static final int LOG_LIMIT = 24;

    private final Activity activity;
    private final Host host;

    /** Les mesures du moteur, lisibles de plain-pied. */
    private final TextView diagnosticsView;

    /** Le bouton de copie du relevé (le presse-papiers l'emporte). */
    private final Button copyButton;

    /** Le journal du scénario : une ligne par événement. */
    private final List<String> scenarioLog = new ArrayList<>();

    /** Le remplissage avance-t-il ? (le veilleur le suit). */
    private boolean filling;

    /**
     * Le veilleur de la feuille : tant que le fil de fond avance, il
     * rafraîchit les mesures (lignes lexées qui montent) ; la fin du
     * remplissage s'inscrit au journal avec sa montre.
     */
    private final Runnable diagnosticsWatcher = new Runnable() {
        @Override
        public void run() {
            updateDiagnostics();
            EditorView editor = host.editor();
            if (editor.getSyntaxDocument().remainingLines() > 0) {
                filling = true;
                editor.postDelayed(this, DIAGNOSTIC_WATCH_MS);
            } else if (filling) {
                filling = false;
                logScenario(String.format(Locale.ROOT,
                        "remplissage fini - %s (fond %d ms, %d tranche(s))",
                        host.model().currentScenario(),
                        editor.backgroundFillNanos() / 1_000_000L,
                        editor.backgroundFillSlices()));
            }
        }
    };

    /**
     * La feuille se construit : la vue de mesures (le texte à chasse
     * fixe, lisible serré) et le bouton de copie.
     *
     * @param activity l'écran hôte (les vues y naissent)
     * @param host     ce que l'écran seul sait
     */
    public MetricsSheet(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        diagnosticsView = new TextView(activity);
        diagnosticsView.setTypeface(Typeface.MONOSPACE);
        diagnosticsView.setTextSize(11.0f);
        copyButton = new Button(activity);
        copyButton.setText("Copier les mesures");
        copyButton.setContentDescription(
                "Copier les mesures de performance dans le presse-papiers");
        copyButton.setOnClickListener(this::onCopyClicked);
    }

    /**
     * Le CONTENU de la feuille (l'écran le pose dans le comportement
     * de feuille du cadre) : les mesures au-dessus, le bouton en bas
     * (la même rangée que l'écran d'avant — l'arbre des vues
     * demeure, les essais de caractérisation s'y lisent).
     *
     * @return la colonne de la feuille, jamais null
     */
    public LinearLayout buildContent() {
        LinearLayout sheetColumn = new LinearLayout(activity);
        sheetColumn.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams measuresParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        measuresParams.setMargins(host.dp(16), host.dp(12), host.dp(8), 0);
        sheetColumn.addView(diagnosticsView, measuresParams);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(copyButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        sheetColumn.addView(row);
        return sheetColumn;
    }

    /**
     * Lance le veilleur : une passe immédiate, puis une par intervalle
     * tant que le remplissage avance.
     */
    public void watchDiagnostics() {
        updateDiagnostics();
        // le remplissage vient-il de finir ? C'est le moment de lancer
        // l'analyse (l'index et les diagnostics partent par tranches
        // postées, la trame qui suit ne les paie pas) — le dernier tick
        // avant l'arrêt du veilleur s'en charge
        EditorView editor = host.editor();
        editor.analysisBridge().ensureAnalysis();
        editor.removeCallbacks(diagnosticsWatcher);
        if (editor.getSyntaxDocument().remainingLines() > 0) {
            editor.postDelayed(diagnosticsWatcher, DIAGNOSTIC_WATCH_MS);
        }
    }

    /** Les mesures du moteur se rafraîchissent à l'écran. */
    public void updateDiagnostics() {
        EditorView editor = host.editor();
        SyntaxDocument syntax = editor.getSyntaxDocument();
        StructureDocument structure = editor.getStructureDocument();
        int caretLine = editor.caretLine();
        int depth = caretLine == 0 ? 0 : structure.structureOf(caretLine - 1).depthOut();
        String text = String.format(
                "coloration : première %.1f ms · demande %.2f ms (%d l.) "
                        + "· dernière frappe %.2f ms (%d ligne(s) relue(s)) · %d/%d lignes lexées "
                        + "· %d jetons · trame %.2f ms (pire %.2f, moteur %.2f)"
                        + " · à la pire : moteur %.2f, Δ mémoire %+.1f Mo"
                        + " · fond %d ms (%d tr.)"
                        + " · structure : %d/%d lignes, profondeur %d, %d rompu(s)",
                syntax.firstLexNanos() / 1_000_000.0,
                syntax.lastRequestNanos() / 1_000_000.0,
                syntax.lastRequestLines(),
                syntax.lastEditNanos() / 1_000_000.0,
                syntax.lastRelexedLines(),
                syntax.lexedLineCount(),
                syntax.lineCount(),
                syntax.tokenCount(),
                editor.odometer().lastFrameNanos() / 1_000_000.0,
                editor.odometer().worstFrameNanos() / 1_000_000.0,
                editor.odometer().lastFrameEngineNanos() / 1_000_000.0,
                editor.odometer().worstFrameEngineNanos() / 1_000_000.0,
                editor.odometer().worstFrameMemoryDelta() / 1_048_576.0,
                editor.backgroundFillNanos() / 1_000_000L,
                editor.backgroundFillSlices(),
                structure.analyzedLineCount(),
                syntax.lineCount(),
                depth,
                structure.mismatchCount());
        if (syntax.inBigFileMode()) {
            text += " · mode gros fichier";
        }
        if (editor.hiddenLineCount() > 0) {
            text += String.format(" · replié : %d pli(s), %d ligne(s) cachée(s)",
                    editor.foldedCount(), editor.hiddenLineCount());
        }
        if (host.lsp().isConnected()) {
            text += " · LSP : " + host.lsp().diagnosticCount()
                    + " diagnostic(s) — " + host.lspLabel();
        }
        text += String.format(" · L3 : %d annotation(s) (fenêtre)"
                        + " · symboles : %d (%d mots) · diagnostics : %d",
                editor.analysisBridge().semanticVisibleCount(),
                editor.analysisBridge().symbolCount(),
                editor.analysisBridge().wordCount(),
                editor.analysisBridge().diagnosticCount());
        diagnosticsView.setText(text);
        if (!host.model().loggedFirstColoration() && syntax.firstLexNanos() > 0L) {
            host.model().setLoggedFirstColoration(true);
            logScenario("première coloration - " + host.model().currentScenario());
        }
    }

    /**
     * Le journal du scénario : une ligne par événement, les mesures du
     * moteur au moment où il arrive (première coloration, remplissage
     * fini, bascule de thème, copie).
     */
    public void logScenario(String event) {
        EditorView editor = host.editor();
        SyntaxDocument syntax = editor.getSyntaxDocument();
        String row = String.format(Locale.ROOT,
                "| %s | %.1f ms | %.2f ms (%d l.) | %.2f ms (%d l. relues) | "
                        + "%d/%d | %d | trame %.2f ms (moteur %.2f, pire %.2f"
                        + " ; à la pire : moteur %.2f, Δ mémoire %+.1f Mo) |",
                event,
                syntax.firstLexNanos() / 1_000_000.0,
                syntax.lastRequestNanos() / 1_000_000.0,
                syntax.lastRequestLines(),
                syntax.lastEditNanos() / 1_000_000.0,
                syntax.lastRelexedLines(),
                syntax.lexedLineCount(),
                syntax.lineCount(),
                syntax.tokenCount(),
                editor.odometer().lastFrameNanos() / 1_000_000.0,
                editor.odometer().lastFrameEngineNanos() / 1_000_000.0,
                editor.odometer().worstFrameNanos() / 1_000_000.0,
                editor.odometer().worstFrameEngineNanos() / 1_000_000.0,
                editor.odometer().worstFrameMemoryDelta() / 1_048_576.0);
        if (scenarioLog.size() >= LOG_LIMIT) {
            scenarioLog.remove(0);
        }
        scenarioLog.add(row);
    }

    private void onCopyClicked(View button) {
        logScenario("copie - " + host.model().currentScenario());
        String measures = buildCopyText();
        ClipboardManager clipboard =
                (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("mesures Pigma", measures));
        Toast.makeText(activity, "Mesures copiées (" + scenarioLog.size() + " lignes)",
                Toast.LENGTH_SHORT).show();
    }

    /**
     * Le texte à coller : en-tête, tableau des lignes du journal — la
     * colonne « premiere » ne doit pas bouger à une bascule de thème,
     * « demande » porte le saut lointain, « frappe » les relues.
     */
    private String buildCopyText() {
        StringBuilder text = new StringBuilder();
        text.append("Relevés appareil Pigma (à coller dans docs/perf.md ou à renvoyer tel quel)\n");
        text.append("appareil : à compléter (modèle, version d'Android)\n\n");
        text.append("| événement | première | demande | frappe | lignes lexées | jetons | trame |\n");
        text.append("| --- | --- | --- | --- | --- | --- | --- |\n");
        for (String row : scenarioLog) {
            text.append(row).append('\n');
        }
        return text.toString();
    }
}
