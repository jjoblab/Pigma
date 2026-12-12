package android.content;

/**
 * Intent de démonstration : l'action s'y pose (le cadre du bac
 * n'exécute rien — le dossier SAF s'y demande sans y revenir).
 */
public class Intent {

    /** L'action du choix d'un dossier SAF (le cadre y répondrait). */
    public static final String ACTION_OPEN_DOCUMENT_TREE =
            "android.intent.action.OPEN_DOCUMENT_TREE";

    /** L'action portée (null : aucune). */
    private final String action;

    /** La cible portée (l'écran de réglages — null : aucune). */
    private final Class<?> target;

    /** Un intent d'action nue (le choix du dossier). */
    public Intent(String action) {
        this.action = action;
        this.target = null;
    }

    /**
     * Un intent d'écran (l'écran des réglages s'y part — sans effet
     * au bac).
     *
     * @param context le contexte porteur
     * @param target  la classe de l'écran
     */
    public Intent(Context context, Class<?> target) {
        this.action = null;
        this.target = target;
    }

    /** L'action portée (null : aucune). */
    public String getAction() {
        return action;
    }

    /**
     * L'uri du résultat (null : le bac n'en rend jamais — le dossier
     * s'y choisit sur l'appareil, pas au bac).
     *
     * @return null (aucun résultat au bac)
     */
    public android.net.Uri getData() {
        return null;
    }
}
