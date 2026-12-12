package android.view.inputmethod;

import android.view.View;

/**
 * Gestionnaire de méthode de saisie de démonstration : les demandes
 * d'affichage se comptent — le clavier ne se montre jamais.
 */
public class InputMethodManager {

    private int showCount;

    /**
     * Demande l'affichage du clavier pour la vue.
     *
     * @param view la vue qui demande
     * @param flags drapeaux (sans effet ici)
     * @return vrai si accepté
     */
    /**
     * Redemande une connexion NEUVE à l'éditeur (le changement de
     * document l'appelle : la composition de l'ancien texte ne
     * poursuivra pas le neuf — le harnais compte les appels).
     *
     * @param view l'éditeur
     */
    public void restartInput(View view) {
        restartCount++;
    }

    /** Le nombre de restartInput reçus (le harnais l'asserte). */
    private int restartCount;

    /** Le nombre de restartInput reçus. */
    public int harnessRestartCount() {
        return restartCount;
    }

    public boolean showSoftInput(View view, int flags) {
        showCount++;
        return true;
    }

    /** Le nombre de demandes d'affichage reçues. */
    public int harnessShowCount() {
        return showCount;
    }

    /**
     * La sélection se dit au clavier (le rapport de chaque mouvement
     * du curseur — la région candidates y voyage).
     *
     * @param view            l'éditeur
     * @param selStart        le début de la sélection
     * @param selEnd          la fin de la sélection
     * @param candidatesStart le début de la région de composition
     * @param candidatesEnd   la fin de la région de composition
     */
    public void updateSelection(View view, int selStart, int selEnd,
            int candidatesStart, int candidatesEnd) {
    }

    /**
     * L'ancre du curseur se dit au clavier flottant (le panneau y
     * accroche — la matrice, la sélection, le texte en composition,
     * le repère d'insertion).
     *
     * @param view            l'éditeur
     * @param cursorAnchorInfo l'ancre rendue au cadre
     */
    public void updateCursorAnchorInfo(View view,
            CursorAnchorInfo cursorAnchorInfo) {
    }
}
