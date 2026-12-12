package android.app;

import android.content.ApplicationInfo;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;

import java.io.File;

/**
 * Activité de démonstration : le contenu se pose et s'attache, la
 * création se déclenche explicitement — le harnais tient le rôle du
 * cadre applicatif (l'information d'application, le répertoire de
 * cache, l'application qui porte le graphe y vivent aussi : le serveur
 * hors processus du sample s'y branche).
 */
public class Activity extends Context {

    private View root;

    /** L'information d'application (le répertoire natif s'y lit). */
    private final ApplicationInfo applicationInfo = new ApplicationInfo();

    /** L'application du harnais (l'App du sample y vit — le graphe y pioche). */
    private Application application;

    /** Le gonfleur de mise en page (le binding du harnais y construit son arbre). */
    private final LayoutInflater layoutInflater =
            new LayoutInflater(this);

    /** L'activité finit-elle ? (le harnais ne la finit jamais.) */
    private boolean finishing;

    /** Le code de retour dit le succès du cadre (le dossier choisi). */
    public static final int RESULT_OK = -1;

    /**
     * La création (les activités concrètes la surchargent).
     *
     * @param savedInstanceState l'état sauvegardé (null ici)
     */
    protected void onCreate(Bundle savedInstanceState) {
    }

    /**
     * La destruction (les activités concrètes la surchargent — le
     * détachement des écouteurs y vit).
     */
    protected void onDestroy() {
    }

    /**
     * La touche s'enfonce (les activités concrètes la surchargent —
     * les raccourcis y vivent).
     *
     * @param keyCode le code de la touche
     * @param event   l'événement porteur
     * @return vrai quand la touche s'y consomme
     */
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        return false;
    }

    /**
     * Le résultat d'une activité partie (les activités concrètes la
     * surchargent — le dossier choisi y revient).
     *
     * @param requestCode la demande partie
     * @param resultCode   le code du cadre (RESULT_OK : le choix tient)
     * @param data         l'intent du résultat (l'uri du dossier)
     */
    protected void onActivityResult(int requestCode, int resultCode,
            Intent data) {
    }

    /**
     * Une activité démarre (sans effet au harnais — l'écran des
     * réglages y part sans y revenir).
     *
     * @param intent l'intent de l'écran
     */
    public void startActivity(Intent intent) {
    }

    /**
     * Une activité part pour un résultat (sans effet au harnais —
     * le dossier SAF s'y choisit sur l'appareil, pas au bac).
     *
     * @param intent     l'intent du choix
     * @param requestCode la demande (le harnais y répondra)
     */
    public void startActivityForResult(Intent intent, int requestCode) {
    }

    /**
     * L'application de l'activité (null avant la pose — le harnais
     * la pose AVANT la création).
     *
     * @return l'application, ou null
     */
    public Application getApplication() {
        return application;
    }

    /**
     * L'application se pose AVANT la création (le harnais tient le
     * rôle du cadre : l'App y construit son graphe avant l'écran).
     *
     * @param app l'application du sample
     */
    public void harnessApplication(Application app) {
        application = app;
    }

    /**
     * Le gonfleur de mise en page (le binding s'y gonfle — l'arbre
     * du harnais s'y construit).
     *
     * @return le gonfleur, jamais null
     */
    public LayoutInflater getLayoutInflater() {
        return layoutInflater;
    }

    /** L'activité finit-elle ? (le harnais ne la finit jamais.) */
    public boolean isFinishing() {
        return finishing;
    }

    /**
     * Pose le contenu : la racine s'attache (les attachements
     * descendent récursivement).
     *
     * @param view la racine du contenu
     */
    public void setContentView(View view) {
        root = view;
        view.harnessAttach();
    }

    /**
     * Exécute la suite sur le fil de l'interface (ici : tout de
     * suite, le fil appelant est le nôtre).
     *
     * @param action la suite
     */
    public void runOnUiThread(Runnable action) {
        action.run();
    }

    /**
     * L'information d'application : le répertoire natif y pointe sur
     * un répertoire du harnais (le serveur Lua embarqué s'y cherche).
     *
     * @return l'information, jamais null
     */
    public ApplicationInfo getApplicationInfo() {
        return applicationInfo;
    }

    /** Le répertoire du stockage interne (l'accès du harnais). */
    public File harnessFilesDir() {
        return getFilesDir();
    }

    /** La racine du contenu posé (null si aucune). */
    public View harnessRootView() {
        return root;
    }

    /** Déclenche la création (l'état sauvegardé est nul). */
    public void harnessCreate() {
        onCreate(null);
    }

    /** Déclenche la destruction (l'écoute s'y détache). */
    public void harnessDestroy() {
        onDestroy();
    }

    /**
     * La sauvegarde d'état (l'écran la surcharge, le harnais y
     * passe un paquet neuf).
     *
     * @param outState le paquet à remplir, jamais null
     */
    protected void onSaveInstanceState(android.os.Bundle outState) {
    }

    /**
     * La restauration d'état (l'écran la surcharge).
     *
     * @param savedInstanceState l'état sauvé, null à la création pure
     */
    protected void onRestoreInstanceState(android.os.Bundle savedInstanceState) {
    }
}
