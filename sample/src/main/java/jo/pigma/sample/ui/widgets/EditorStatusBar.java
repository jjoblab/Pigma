package jo.pigma.sample.ui.widgets;

import android.app.Activity;
import android.widget.Button;
import android.widget.TextView;

import jo.pigma.core.TextBuffer;
import jo.pigma.core.TextPosition;
import jo.pigma.core.UndoStack;
import jo.pigma.editor.EditorView;

/**
 * LA BARRE D'ÉTAT DE L'ÉDITEUR (phase 1 de la refonte — la ligne et
 * l'annulation vivaient dans l'écran) : la ligne du bas (révision,
 * ligne:colonne, caractères) et les DEUX BOUTONS D'ANNULATION (le
 * tiroir les porte, la pile décide). Le plan les prévoit ici :
 * « Barres d'outils… indicateur de connexion LSP » — les colonnes
 * d'encodage, de fins de ligne et d'état LSP s'y poseront avec les
 * fichiers réels (phase 2) et l'indicateur cliquable avec les
 * serveurs (phase 3).
 */
public final class EditorStatusBar {

    private final TextView statusView;
    private final Button undoButton;
    private final Button redoButton;

    /**
     * Les colonnes du document courant (phase 2 : le langage,
     * l'encodage, la fin de ligne — et l'état du serveur de langage
     * quand il vit) : la dernière application demeure (le clic
     * d'annulation rafraîchit la position sans les perdre).
     */
    private String language;
    private String encoding;
    private String lineEnding;
    private String lspLabel;
    private boolean dirty;

    private EditorStatusBar(TextView statusView, Button undoButton,
            Button redoButton) {
        this.statusView = statusView;
        this.undoButton = undoButton;
        this.redoButton = redoButton;
    }

    /**
     * La barre se crée : la ligne de statut (posée par la mise en
     * page XML) s'y branche, les deux boutons d'annulation y
     * naissent (le tiroir les reçoit — leurs clics opèrent la vue,
     * le rafraîchissement suit le geste).
     *
     * @param activity   l'écran hôte (les boutons y naissent)
     * @param statusView la ligne de statut de la mise en page
     * @param editor     la vue d'éditeur (l'annulation l'opère)
     * @return la barre prête, jamais null
     */
    public static EditorStatusBar create(Activity activity, TextView statusView,
            EditorView editor) {
        Button undoButton = new Button(activity);
        Button redoButton = new Button(activity);
        undoButton.setText("Annuler");
        undoButton.setContentDescription("Annuler la dernière édition");
        redoButton.setText("Rétablir");
        redoButton.setContentDescription("Rétablir l'édition annulée");
        EditorStatusBar bar =
                new EditorStatusBar(statusView, undoButton, redoButton);
        undoButton.setOnClickListener(button -> {
            editor.undo();
            bar.refresh(editor);
        });
        redoButton.setOnClickListener(button -> {
            editor.redo();
            bar.refresh(editor);
        });
        return bar;
    }

    /** Le bouton Annuler (le tiroir le pose à sa rangée). */
    public Button undoButton() {
        return undoButton;
    }

    /** Le bouton Rétablir (le tiroir le pose à sa rangée). */
    public Button redoButton() {
        return redoButton;
    }

    /**
     * LE RAFRAÎCHISSEMENT : la ligne dit la révision du document, la
     * position du curseur, la longueur ; les deux boutons suivent la
     * pile d'annulation (on n'annule pas le vide).
     *
     * @param editor la vue d'éditeur dont l'état se lit
     */
    public void refresh(EditorView editor) {
        UndoStack stack = editor.getUndoStack();
        TextBuffer buffer = editor.getBuffer();
        int offset = Math.min(editor.getCaretOffset(), buffer.length());
        TextPosition position = buffer.positionOfOffset(offset);
        StringBuilder line = new StringBuilder("rév. ")
                .append(buffer.getRevision()).append(" · ligne ")
                .append(position.line() + 1)
                .append(", col. ").append(position.column() + 1)
                .append(" · ").append(buffer.length()).append(" car.");
        // LES COLONNES DU DOCUMENT (phase 2 — le plan : langage,
        // encodage, fins de ligne, état LSP) : elles se posent
        // quand le document les porte (le hors normes n'en porte
        // pas — les documents externes et les onglets, oui)
        if (language != null) {
            line.append(" · ").append(language);
        }
        if (encoding != null) {
            line.append(" · ").append(encoding);
        }
        if (lineEnding != null) {
            line.append(" · ")
                    .append("\r\n".equals(lineEnding) ? "CRLF" : "LF");
        }
        if (lspLabel != null) {
            line.append(" · ").append(lspLabel);
        }
        // LE POINT DE MODIFICATION (« modifié = point », dit le
        // plan) : le document courant porte un changement non
        // enregistré
        if (dirty) {
            line.append(" · ●");
        }
        statusView.setText(line.toString());
        undoButton.setEnabled(stack.canUndo());
        redoButton.setEnabled(stack.canRedo());
    }

    /**
     * Les colonnes du document courant se posent (le langage,
     * l'encodage, la fin de ligne, l'étiquette du serveur — null :
     * la colonne ne s'affiche pas). Elles demeurent jusqu'à la
     * prochaine application (l'annulation garde les siennes).
     *
     * @param language    le nom du langage courant (null : omis)
     * @param encoding    l'encodage du document (null : omis)
     * @param lineEnding  la fin de ligne (null : omis)
     * @param lspLabel    l'étiquette du serveur (null : omis)
     * @param dirty       le document courant porte un changement non
     *                    enregistré (le point « ● » s'affiche)
     */
    public void apply(String language, String encoding, String lineEnding,
            String lspLabel, boolean dirty) {
        this.language = language;
        this.encoding = encoding;
        this.lineEnding = lineEnding;
        this.lspLabel = lspLabel;
        this.dirty = dirty;
    }
}
