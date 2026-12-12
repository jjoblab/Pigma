package android.app;

import android.content.Context;

/**
 * Application de démonstration : la création s'y déclenche
 * explicitement (le harnais tient le rôle du cadre — l'App du
 * sample y construit son graphe avant l'écran).
 */
public class Application extends Context {

    /** La création (l'application concrète la surcharge). */
    public void onCreate() {
    }

    /** Déclenche la création (le harnais tient le rôle du cadre). */
    public void harnessCreate() {
        onCreate();
    }
}
