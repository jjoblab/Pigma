package android.view.inputmethod;

/**
 * Demande d'extraction de démonstration : le plafond demandé y vit
 * (le clavier en paysage borne sa lecture du document).
 */
public class ExtractedTextRequest {

    /** Le plafond de caractères demandé (0 : aucun plafond dit). */
    public int hintMaxChars;

    /** Le plafond de lignes demandé (0 : aucun plafond dit). */
    public int hintMaxLines;
}
