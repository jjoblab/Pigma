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
        statusView.setText("rév. " + buffer.getRevision() + " · ligne "
                + (position.line() + 1)
                + ", col. " + (position.column() + 1) + " · " + buffer.length() + " car.");
        undoButton.setEnabled(stack.canUndo());
        redoButton.setEnabled(stack.canRedo());
    }
}
