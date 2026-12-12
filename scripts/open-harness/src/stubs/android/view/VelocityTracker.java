package android.view;

/**
 * Pisteur de vélocité de démonstration : les mouvements s'y
 * ajoutent, la vitesse du dernier geste s'y lit (le doigt qui
 * lâche part en glissade d'inertie).
 */
public class VelocityTracker {

    /** Le dernier événement ajouté (null : aucun contact). */
    private MotionEvent last;

    /** La vitesse horizontale du dernier geste (px/s). */
    private float xVelocity;

    /** La vitesse verticale du dernier geste (px/s). */
    private float yVelocity;

    /** Un pisteur neuf (le pool du cadre). */
    public static VelocityTracker obtain() {
        return new VelocityTracker();
    }

    /**
     * Un mouvement s'ajoute (le doigt vit — le pisteur suit).
     *
     * @param event l'événement du contact
     */
    public void addMovement(MotionEvent event) {
        if (last != null && event != null) {
            float dt = Math.max(1L, event.getEventTime() - last.getEventTime());
            xVelocity = (event.getX() - last.getX()) / (dt / 1000.0f);
            yVelocity = (event.getY() - last.getY()) / (dt / 1000.0f);
        }
        last = event;
    }

    /**
     * La vélocité se calcule (les unités y disent le temps d'un
     * échantillon).
     *
     * @param units les unités (1000 : pixels par seconde)
     */
    public void computeCurrentVelocity(int units) {
        if (units != 1000) {
            xVelocity = xVelocity * units / 1000.0f;
            yVelocity = yVelocity * units / 1000.0f;
        }
    }

    /** La vitesse horizontale du dernier geste (px/s). */
    public float getXVelocity() {
        return xVelocity;
    }

    /** La vitesse verticale du dernier geste (px/s). */
    public float getYVelocity() {
        return yVelocity;
    }

    /** Le pisteur se rend au pool (le contact meurt). */
    public void recycle() {
        last = null;
    }
}
