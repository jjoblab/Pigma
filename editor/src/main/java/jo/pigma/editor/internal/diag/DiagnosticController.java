package jo.pigma.editor.internal.diag;

import java.util.ArrayList;
import java.util.List;

import jo.pigma.analysis.DiagnosticsDocument;
import jo.pigma.core.TextBuffer;
import jo.pigma.editor.EditorView.AssistantProvider;
import jo.pigma.editor.EditorView.DiagnosticProvider;
import jo.pigma.editor.EditorView.QuickActionProvider;
import jo.pigma.editor.EditorView.UsageProvider;
import jo.pigma.editor.popups.DiagnosticCard;
import jo.pigma.editor.popups.PopupStrings;
import jo.pigma.editor.popups.QuickActionCard;
import jo.pigma.editor.popups.UsageCard;
import jo.pigma.lsp.LspDiagnostic;

/**
 * LE CONTRÔLEUR DES DIAGNOSTICS : la fusion des avis d'une ligne
 * (ceux de l'hôte, ceux de l'analyse locale, l'étage des correctifs
 * du serveur et les rangées de l'assistant), les actions rapides
 * d'une ligne (l'éditeur, l'entourage, les extraits, l'hôte, le
 * serveur, l'assistant), les correctifs locaux d'un diagnostic, et
 * les usages locaux d'un symbole — le repli immédiat de la carte
 * des usages.
 *
 * <p>Le contrôleur ne détient AUCUN état : chaque appel lit l'état
 * de la vue au moment demandé (les diagnostics vivants, les
 * fournisseurs posés). Il parle à la vue uniquement par son hôte.</p>
 */
public final class DiagnosticController {

    /** La vue hôte (l'état et les gestes y vivent). */
    private final Host host;

    /**
     * Un contrôleur neuf.
     *
     * @param host la vue hôte
     */
    public DiagnosticController(Host host) {
        this.host = host;
    }

    /**
     * La SÉVÉRITÉ du marqueur d'une ligne (le glyphe de la gouttière) :
     * la pire y vit — l'erreur domine l'avertissement, l'information
     * la dernière. LE MARQUEUR NE PAIE JAMAIS LA CARTE : aucune
     * question ne part (le terrain du 2026-12-12 — « plusieurs
     * diagnostics publiés, l'application bugue » : le marqueur
     * appelait la pile COMPLÈTE à CHAQUE TRAME pour chaque ligne
     * visible, les correctifs du serveur s'y demandaient en boucle —
     * la réponse invalidait, la trame redemandait, la tempête tenait
     * l'atelier). Les sévérités se lisent là où elles vivent déjà :
     * les entrées de l'hôte, les âmes ondulées du serveur posées
     * dans la vue, l'analyse locale.
     *
     * @param line l'indice de la ligne
     * @return 0 rien, 1 l'erreur, 2 l'avertissement, 3 l'information
     */
    public int markerSeverityAt(int line) {
        boolean error = false;
        boolean warning = false;
        boolean info = false;
        DiagnosticProvider provider = host.diagnosticProvider();
        if (provider != null) {
            List<DiagnosticCard.Entry> hosted = provider.diagnosticsAt(line);
            if (hosted != null) {
                for (DiagnosticCard.Entry entry : hosted) {
                    if (entry.severity() == DiagnosticCard.SEVERITY_ERROR) {
                        error = true;
                    } else if (entry.severity()
                            == DiagnosticCard.SEVERITY_WARNING) {
                        warning = true;
                    } else {
                        info = true;
                    }
                }
            }
        }
        List<LspDiagnostic> served = host.serverDiagnostics();
        if (served != null) {
            for (LspDiagnostic diagnostic : served) {
                if (diagnostic.range() != null
                        && diagnostic.range().start() != null
                        && diagnostic.range().start().line() == line) {
                    if (diagnostic.severity() == 1) {
                        error = true;
                    } else if (diagnostic.severity() == 2) {
                        warning = true;
                    } else {
                        info = true;
                    }
                }
            }
        }
        DiagnosticsDocument diagnostics = host.diagnostics();
        TextBuffer buffer = host.buffer();
        if (diagnostics != null
                && host.analysisRevision() == buffer.getRevision()) {
            int lineStart = buffer.getLineStart(line);
            int lineEnd = buffer.getLineEnd(line);
            for (DiagnosticsDocument.Diagnostic local
                    : diagnostics.betweenLines(line, line)) {
                if (local.start() >= lineStart && local.start() < lineEnd) {
                    error = true;
                }
            }
        }
        return error ? 1 : warning ? 2 : info ? 3 : 0;
    }

    /**
     * Les diagnostics d'une ligne : ceux de l'hôte, ceux de
     * l'analyse locale (avec leurs correctifs), puis l'étage des
     * correctifs du serveur sur le premier, puis les rangées de
     * l'assistant.
     *
     * @param line l'indice de la ligne
     * @return les diagnostics, jamais null
     */
    public List<DiagnosticCard.Entry> diagnosticsOfLine(int line) {
        List<DiagnosticCard.Entry> found = new ArrayList<>();
        int firstStart = -1;
        int firstEnd = -1;
        DiagnosticProvider provider = host.diagnosticProvider();
        if (provider != null) {
            List<DiagnosticCard.Entry> hosted = provider.diagnosticsAt(line);
            if (hosted != null) {
                found.addAll(hosted);
            }
        }
        DiagnosticsDocument diagnostics = host.diagnostics();
        TextBuffer buffer = host.buffer();
        if (diagnostics != null
                && host.analysisRevision() == buffer.getRevision()) {
            int lineStart = buffer.getLineStart(line);
            int lineEnd = buffer.getLineEnd(line);
            for (DiagnosticsDocument.Diagnostic local
                    : diagnostics.betweenLines(line, line)) {
                if (local.start() >= lineStart && local.start() < lineEnd) {
                    if (firstStart < 0) {
                        firstStart = local.start();
                        firstEnd = local.end();
                    }
                    found.add(new DiagnosticCard.Entry(
                            DiagnosticCard.SEVERITY_ERROR, local.message(),
                            localFixesOf(local, lineStart, lineEnd)));
                }
            }
        }
        String fixPrefix = host.popupStrings().fixTitle("");
        if (!found.isEmpty() && host.serverQuickActionProvider() != null) {
            List<QuickActionCard.Entry> served =
                    host.serverQuickActionProvider().quickActionsAt(line, 0);
            if (served != null && !served.isEmpty()) {
                List<DiagnosticCard.Fix> fixes = new ArrayList<>();
                for (QuickActionCard.Entry action : served) {
                    if (action.label() != null
                            && action.label().startsWith(fixPrefix)) {
                        fixes.add(new DiagnosticCard.Fix(
                                action.label().substring(fixPrefix.length()),
                                action.action()));
                    }
                }
                if (!fixes.isEmpty()) {
                    found.set(0, new DiagnosticCard.Entry(
                            found.get(0).severity(),
                            found.get(0).message(), fixes));
                }
            }
        }
        AssistantProvider assistant = host.assistantProvider();
        if (!found.isEmpty() && assistant != null) {
            List<DiagnosticCard.Fix> hosted = assistant.diagnosticFixesAt(
                    line, found.get(0).message() == null
                            ? "" : found.get(0).message(),
                    firstStart, firstEnd);
            if (hosted != null && !hosted.isEmpty()) {
                List<DiagnosticCard.Fix> fixes = new ArrayList<>(
                        found.get(0).fixes());
                fixes.addAll(hosted);
                found.set(0, new DiagnosticCard.Entry(
                        found.get(0).severity(),
                        found.get(0).message(), fixes));
            }
        }
        return found;
    }

    /**
     * Les correctifs LOCAUX d'un diagnostic de l'analyse : le
     * fermant orphelin se supprime, l'ouvrant non fermé se referme.
     *
     * @param local     le diagnostic local (sa plage et son message)
     * @param lineStart le début de la ligne du diagnostic
     * @param lineEnd   la fin de la ligne du diagnostic
     * @return les correctifs, jamais null (vide : aucun ne se propose)
     */
    public List<DiagnosticCard.Fix> localFixesOf(
            DiagnosticsDocument.Diagnostic local, int lineStart, int lineEnd) {
        List<DiagnosticCard.Fix> fixes = new ArrayList<>();
        String message = local.message();
        if (message.startsWith("fermant orphelin")) {
            int open = message.lastIndexOf('\u00AB');
            int close = message.lastIndexOf('\u00BB');
            if (open >= 0 && close > open) {
                String sign = message.substring(open + 1, close).trim();
                if (sign.length() == 1) {
                    fixes.add(new DiagnosticCard.Fix(
                            host.popupStrings().fixTitle(
                                    "Supprimer \u00AB " + sign + " \u00BB"),
                            () -> {
                                host.applyEdit(local.start(), local.end(), "");
                                host.releaseAnalysisThrottle();
                            }));
                }
            }
        } else if (message.startsWith("ouvrant non fermé")) {
            char opener = safeCharAt(local.start());
            char closer = switch (opener) {
                case '{' -> '}';
                case '(' -> ')';
                case '[' -> ']';
                default -> 0;
            };
            if (closer != 0) {
                int insertAt = Math.min(local.end(), host.buffer().length());
                fixes.add(new DiagnosticCard.Fix(
                        host.popupStrings().fixTitle(
                                "Insérer \u00AB " + closer + " \u00BB"),
                        () -> {
                            host.applyEdit(insertAt, insertAt,
                                    String.valueOf(closer));
                            host.releaseAnalysisThrottle();
                        }));
            }
        }
        return fixes;
    }

    /**
     * Les usages LOCAUX d'un symbole : le document dit ses
     * occurrences du mot (une fenêtre du tampon, jamais tout le
     * document), chaque rangée porte son extrait et sa navigation.
     *
     * @param symbol le symbole cherché
     * @param caret  le décalage du curseur (la fenêtre s'y centre)
     * @return les usages, jamais null
     */
    public List<UsageCard.Usage> localUsages(String symbol, int caret) {
        List<UsageCard.Usage> found = new ArrayList<>();
        TextBuffer buffer = host.buffer();
        int from = Math.max(0, caret - 8192);
        int to = Math.min(buffer.length(), caret + 4096);
        for (int at = from; at < to && found.size() < 24; ) {
            char c = buffer.charAt(at);
            if (Character.isJavaIdentifierStart(c)) {
                int start = at;
                while (at < to && Character.isJavaIdentifierPart(buffer.charAt(at))) {
                    at++;
                }
                if (buffer.getText(start, at).toString().equals(symbol)) {
                    final int line = buffer.lineOfOffset(start);
                    final int column = start - buffer.getLineStart(line);
                    int lineStart = buffer.getLineStart(line);
                    String lineText = buffer.getText(lineStart,
                            buffer.getLineEnd(line)).toString();
                    final String excerpt = lineText.length() > 80
                            ? lineText.substring(0, 80) : lineText;
                    found.add(new UsageCard.Usage(line, column, "", excerpt,
                            () -> host.caretTo(buffer.getLineStart(
                                    Math.min(line, buffer.getLineCount() - 1))
                                    + column)));
                }
            } else {
                at++;
            }
        }
        return found;
    }

    /**
     * Le symbole au curseur est-il vide ? (la carte des usages ne
     * s'ouvre pas sans symbole — la garde vit chez l'appelant.)
     *
     * @param symbol le symbole lu au curseur
     * @return vrai quand aucun symbole ne vit au curseur
     */
    public boolean isEmptySymbol(String symbol) {
        return symbol == null || symbol.isEmpty();
    }

    /** Le caractère à un décalage (0 : hors bornes). */
    private char safeCharAt(int offset) {
        TextBuffer buffer = host.buffer();
        return offset >= 0 && offset < buffer.length()
                ? buffer.charAt(offset) : 0;
    }

    /** La vue hôte du contrôleur des diagnostics. */
    public interface Host {

        /** Le tampon du document. */
        TextBuffer buffer();

        /** Les diagnostics de l'analyse locale (null : aucun). */
        DiagnosticsDocument diagnostics();

        /** La révision de la dernière passe d'analyse. */
        int analysisRevision();

        /** Le fournisseur des diagnostics de l'hôte (null : aucun). */
        DiagnosticProvider diagnosticProvider();

        /** Le fournisseur des actions du serveur (null : aucun). */
        QuickActionProvider serverQuickActionProvider();

        /** Le fournisseur de l'assistant (null : aucun). */
        AssistantProvider assistantProvider();

        /** Les diagnostics du serveur posés dans la vue (jamais null). */
        List<LspDiagnostic> serverDiagnostics();

        /** Les chaînes localisées des popups. */
        PopupStrings popupStrings();

        /** Applique une édition (le correctif exécuté). */
        void applyEdit(int start, int end, String text);

        /** Relâche le frein de l'analyse (le correctif guérit sous les yeux). */
        void releaseAnalysisThrottle();

        /** Pose le curseur (la navigation d'une rangée d'usages). */
        void caretTo(int offset);
    }
}
