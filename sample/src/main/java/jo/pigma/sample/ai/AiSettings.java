package jo.pigma.sample.ai;

import jo.pigma.sample.data.Prefs;

/**
 * LES RÉGLAGES DE L'ASSISTANT IA (phase 5 de la refonte — le plan
 * §3 : « AiSettings — clé et point d'accès : stockage chiffré,
 * jamais journalisé »). La démo n'appelle JAMAIS de fournisseur
 * sans accord : l'assistant vit DÉSACTIVÉ par défaut (« activable
 * dans les préférences », dit le plan §4.7 — la preuve du
 * « désactivé par défaut » demeure), la clé de l'utilisateur se
 * pose aux réglages.
 *
 * <p>Le stockage demeure les préférences partagées de l'application
 * avec {@code allowBackup=false} (le manifeste) — la clé ne part
 * jamais dans une sauvegarde ; le stockage CHIFFRÉ (EncryptedSharedPreferences
 * ou Keystore) demande la dépendance security-crypto : la porte
 * reste ouverte, la démo n'en paie pas le poids aujourd'hui (la
 * note de phase le documente).</p>
 */
public final class AiSettings {

    private final Prefs prefs;

    /**
     * Les réglages se lisent sur les préférences de l'application.
     *
     * @param prefs les préférences typistes, jamais null
     */
    public AiSettings(Prefs prefs) {
        this.prefs = prefs;
    }

    /**
     * L'assistant est-il ACTIVÉ ? (faux par défaut — jamais un
     * fournisseur sans accord).
     *
     * @return l'accord de l'utilisateur
     */
    public boolean enabled() {
        return prefs.aiEnabled();
    }

    /**
     * L'accord se règle (les réglages y mènent).
     *
     * @param enabled l'accord de l'utilisateur
     */
    public void setEnabled(boolean enabled) {
        prefs.setAiEnabled(enabled);
    }

    /**
     * La clé du fournisseur (l'utilisateur la pose aux réglages —
     * elle ne se journalise JAMAIS, aucun toast ni journal ne la
     * porte).
     *
     * @return la clé, la chaîne vide par défaut
     */
    public String key() {
        return prefs.aiKey();
    }

    /**
     * La clé se pose (les réglages y mènent — jamais journalisée).
     *
     * @param key la clé du fournisseur
     */
    public void setKey(String key) {
        prefs.setAiKey(key);
    }

    /**
     * Le fournisseur prêt ? (l'accord ET la clé — l'un sans l'autre
     * ne fait pas un fournisseur ; la DÉMONSTRATION du faux moteur
     * vit en debug sans clé, jamais un fournisseur pour autant).
     *
     * @return l'accord et la clé sont posés
     */
    public boolean ready() {
        return enabled() && !key().isEmpty();
    }
}
