package android.view.inputmethod;

/**
 * Texte extrait de démonstration (le clavier en paysage y lit le
 * document — borné, jamais entier).
 */
public class ExtractedText {

    /** Le texte extrait (la fenêtre du document). */
    public CharSequence text;

    /** Le début de la fenêtre partielle (0 : depuis l'origine). */
    public int partialStartOffset;

    /** La fin de la fenêtre partielle. */
    public int partialEndOffset;

    /** L'origine du texte dans le document (la fenêtre y se situe). */
    public int startOffset;

    /** Le début de la sélection (dans le document). */
    public int selectionStart;

    /** La fin de la sélection (dans le document). */
    public int selectionEnd;

    /** Les drapeaux de l'extrait (0 : aucun). */
    public int flags;
}
