package jo.pigma.editor.internal.popups;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import jo.pigma.editor.popups.PopupStrings;
import jo.pigma.editor.popups.PopupStyle;

/**
 * LE COORDONNATEUR DES POPUPS : le style et les chaînes des cartes
 * y passent en UNE BOUCLE sur le registre — l'ordre du registre
 * est l'ordre d'application (le même que l'écriture séquentielle
 * d'avant : les cartes vivantes d'abord, les paresseuses ensuite).
 *
 * <p>Les cartes paresseuses (créées à la première demande) s'y
 * enregistrent à leur naissance : le coordinateur leur applique le
 * style et les chaînes DÉJÀ POSÉS (une carte née après le style
 * reçoit le style courant, comme l'écriture séquentielle
 * l'appliquait à chaque pose).</p>
 */
public final class PopupCoordinator {

    /** Les écouteurs de style, dans l'ordre d'application. */
    private final List<Consumer<PopupStyle>> styleSinks;

    /** Les écouteurs de chaînes, dans l'ordre d'application. */
    private final List<Consumer<PopupStrings>> stringSinks;

    /** Le style courant (appliqué à l'enregistrement tardif). */
    private PopupStyle currentStyle;

    /** Les chaînes courantes (appliquées à l'enregistrement tardif). */
    private PopupStrings currentStrings;

    /** Un coordinateur neuf, sans carte enregistrée. */
    public PopupCoordinator() {
        styleSinks = new ArrayList<>();
        stringSinks = new ArrayList<>();
    }

    /**
     * Enregistre une carte VIVANTE (toujours construite) : le style
     * et les chaînes lui passent à chaque pose.
     *
     * @param style   comment la carte prend le style
     * @param strings comment la carte prend les chaînes (null : la
     *                carte n'en prend pas)
     */
    public void register(Consumer<PopupStyle> style,
            Consumer<PopupStrings> strings) {
        styleSinks.add(style);
        if (strings != null) {
            stringSinks.add(strings);
        }
    }

    /**
     * Enregistre une carte PARESSEUSE (créée à la première demande)
     * : le style et les chaînes DÉJÀ POSÉS lui passent aussitôt,
     * puis à chaque pose suivante.
     *
     * @param style   comment la carte prend le style
     * @param strings comment la carte prend les chaînes (null : la
     *                carte n'en prend pas)
     */
    public void registerLazy(Consumer<PopupStyle> style,
            Consumer<PopupStrings> strings) {
        if (currentStyle != null) {
            style.accept(currentStyle);
        }
        if (strings != null && currentStrings != null) {
            strings.accept(currentStrings);
        }
        register(style, strings);
    }

    /**
     * Pose le style sur toutes les cartes enregistrées, dans
     * l'ordre du registre.
     *
     * @param style le style à poser
     */
    public void applyStyle(PopupStyle style) {
        currentStyle = style;
        for (Consumer<PopupStyle> sink : styleSinks) {
            sink.accept(style);
        }
    }

    /**
     * Pose les chaînes sur toutes les cartes enregistrées, dans
     * l'ordre du registre.
     *
     * @param strings les chaînes à poser
     */
    public void applyStrings(PopupStrings strings) {
        currentStrings = strings;
        for (Consumer<PopupStrings> sink : stringSinks) {
            sink.accept(strings);
        }
    }
}
