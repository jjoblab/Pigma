package android.graphics;

/**
 * Matrice de démonstration : la transformation se pose et se
 * translate — l'ancre du clavier flottant la porte (la matrice
 * écran de la vue à l'ancre).
 */
public class Matrix {

    /** La translation horizontale cumulée. */
    private float translateX;

    /** La translation verticale cumulée. */
    private float translateY;

    /** La copie d'une autre matrice se pose (la vue porte la sienne). */
    public void set(Matrix src) {
        if (src != null) {
            translateX = src.translateX;
            translateY = src.translateY;
        }
    }

    /**
     * La translation se cumule (la position écran de la vue s'y
     * ajoute — l'ancre part au repère du cadre).
     *
     * @param dx la translation horizontale
     * @param dy la translation verticale
     */
    public void postTranslate(float dx, float dy) {
        translateX += dx;
        translateY += dy;
    }

    /** La matrice se remet à l'identité. */
    public void reset() {
        translateX = 0.0f;
        translateY = 0.0f;
    }
}
