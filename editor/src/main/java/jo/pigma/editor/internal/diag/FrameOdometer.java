package jo.pigma.editor.internal.diag;

import java.util.function.Supplier;

import jo.pigma.editor.render.LinePlan;
import jo.pigma.editor.render.RenderCache;
import jo.pigma.editor.render.RenderCache.PlanBaker;

/**
 * L'odomètre des trames : la montre du budget par image et le cache
 * des plans de rendu qu'il tient et compte. La vue l'ouvre, l'y
 * ajoute du temps moteur, le clôt ; il retient la pire trame (durée,
 * part moteur, mémoire rendue), avance le compteur et remet la pire
 * à la demande. Les compteurs du cache (cuissons, reprises par
 * contenu, passages rapides) sont des lectures de trame : le panneau
 * du bac s'y nourrit.
 *
 * <p>L'odomètre ne connaît ni le canevas ni Android : il ne voit que
 * les durées rapportées et le cache qu'il sert. Le plan d'une ligne
 * s'y prend par la même porte — le cache vit dans l'odomètre parce
 * que ses compteurs mesurent ce que la trame a rendu.</p>
 */
public final class FrameOdometer {

    /** Le cache des plans, borné par partage de contenu. */
    private final RenderCache<LinePlan> plans;

    /** Durée de la dernière trame (budget par image, diagnostic). */
    private long lastFrameNanos;

    /** Part moteur de la dernière trame : le temps passé dans lineTokens. */
    private long lastFrameEngineNanos;

    /** Pire trame depuis la dernière remise à zéro (l'odomètre du budget). */
    private long worstFrameNanos;

    /** Part moteur de la pire trame (l'odomètre nomme le coupable). */
    private long worstFrameEngineNanos;

    /**
     * Mémoire rendue pendant la pire trame (octets, positif si un
     * ramasse-miettes y a couru) : la pause du collecteur se lit dans
     * la trame qu'elle a allongée.
     */
    private long worstFrameMemoryDelta;

    /**
     * L'ancre de mémoire libre : relue à une trame sur
     * {@link #MEMORY_ANCHOR_INTERVAL} (la trame ordinaire ne paie
     * plus la lecture, la pire s'y compare).
     */
    private long memoryAnchor;

    /** L'intervalle d'échantillonnage de l'ancre mémoire (puissance de deux). */
    private static final int MEMORY_ANCHOR_INTERVAL = 32;

    /** Le nombre de trames clôturées (diagnostic). */
    private long frameCount;

    /**
     * Un odomètre au cache des plans partagés par contenu.
     *
     * @param sharedCapacity nombre maximal de plans partagés par contenu
     */
    public FrameOdometer(int sharedCapacity) {
        plans = new RenderCache<>(sharedCapacity);
    }

    /**
     * Ouvre la trame : la part moteur repart à zéro, l'ancre de
     * mémoire se relit à l'intervalle (la trame ordinaire ne paie
     * plus aucune lecture d'environnement — le rapport a montré deux
     * lectures par image pour la pire trame, l'échantillon suffit au
     * relevé).
     */
    public void beginFrame() {
        lastFrameEngineNanos = 0L;
        if ((frameCount & (MEMORY_ANCHOR_INTERVAL - 1)) == 0) {
            memoryAnchor = Runtime.getRuntime().freeMemory();
        }
    }

    /**
     * Ajoute du temps moteur à la trame ouverte (lexing, jetons) : la
     * part moteur de la dernière trame se lit à la clôture.
     *
     * @param nanos la durée à ajouter, en nanosecondes
     */
    public void addEngineNanos(long nanos) {
        lastFrameEngineNanos += nanos;
    }

    /**
     * Clôt la trame : la durée devient la dernière, la pire se met à
     * jour — sa part moteur et sa mémoire rendue avec elle (un
     * ramasse-miettes qui y court laisse sa signature : un bond de
     * mémoire libre, comparée à l'ancre échantillonnée) — et le
     * compteur avance.
     *
     * @param frameNanos la durée de la trame entière, en nanosecondes
     */
    public void endFrame(long frameNanos) {
        lastFrameNanos = frameNanos;
        if (lastFrameNanos > worstFrameNanos) {
            worstFrameNanos = lastFrameNanos;
            worstFrameEngineNanos = lastFrameEngineNanos;
            worstFrameMemoryDelta =
                    Runtime.getRuntime().freeMemory() - memoryAnchor;
        }
        frameCount++;
    }

    /**
     * Remet la pire trame à zéro : les pointes repartent au
     * changement de contexte (la vue le fait d'elle-même à chaque
     * langage) — son attribution (moteur, mémoire) repart avec elle.
     */
    public void resetWorstFrame() {
        worstFrameNanos = 0L;
        worstFrameEngineNanos = 0L;
        worstFrameMemoryDelta = 0L;
    }

    /**
     * Nombre de trames clôturées depuis la construction (diagnostic).
     *
     * @return le nombre de dessins
     */
    public long frameCount() {
        return frameCount;
    }

    /**
     * Durée de la dernière trame (budget par image).
     *
     * @return la durée en nanosecondes, 0 avant le premier dessin
     */
    public long lastFrameNanos() {
        return lastFrameNanos;
    }

    /**
     * Part moteur de la dernière trame : un moteur haut nomme le
     * moteur coupable, un moteur bas renvoie vers le rendu ou le
     * collecteur.
     *
     * @return la durée moteur en nanosecondes
     */
    public long lastFrameEngineNanos() {
        return lastFrameEngineNanos;
    }

    /**
     * Pire trame depuis la dernière remise à zéro : les pointes que
     * le tick du panneau peut manquer.
     *
     * @return la durée en nanosecondes, 0 avant le premier dessin
     */
    public long worstFrameNanos() {
        return worstFrameNanos;
    }

    /**
     * Part moteur de la pire trame.
     *
     * @return la durée moteur en nanosecondes, 0 si la pire n'a pas couru
     */
    public long worstFrameEngineNanos() {
        return worstFrameEngineNanos;
    }

    /**
     * Mémoire rendue pendant la pire trame (octets) : un bond positif
     * signe le passage du ramasse-miettes dans la trame allongée, un
     * creux négatif n'est que l'allocation du dessin.
     *
     * @return le delta en octets, 0 si la pire n'a pas couru
     */
    public long worstFrameMemoryDelta() {
        return worstFrameMemoryDelta;
    }

    /**
     * Le plan d'une ligne pour cette trame : chemin rapide par
     * identité d'entrée, reprise par contenu, cuisson au vide du
     * partage — le cache servi par l'odomètre.
     *
     * @param line    indice de la ligne, 0 ou plus
     * @param stamp   entrée de jetons de la ligne (identité de clé)
     * @param fusion  l'étiquette des couches de fusion de la ligne
     * @param content fournisseur paresseux du texte de la ligne
     * @param baker   cuisson au vide du partage
     * @return le plan de rendu, jamais {@code null}
     */
    public LinePlan frame(int line, Object stamp, String fusion,
            Supplier<CharSequence> content, PlanBaker<LinePlan> baker) {
        return plans.frame(line, stamp, fusion, content, baker);
    }

    /**
     * Invalide les plans (changement de thème, de langage ou de
     * mesures) : les tampons de lignes se vident, le partage aussi —
     * les plans recuisent à la demande, les jetons ne bougent pas.
     * Les compteurs demeurent : le relevé est cumulatif depuis la
     * construction.
     */
    public void invalidatePlans() {
        plans.invalidate();
    }

    /**
     * Cuissons de plans de rendu depuis la construction : après
     * quelques trames, le cache travaille et ce compte stagne.
     *
     * @return le nombre de cuissons
     */
    public long renderCacheBakes() {
        return plans.bakes();
    }

    /**
     * Reprises par contenu depuis la construction : les lignes
     * identiques partagent leur rendu.
     *
     * @return le nombre de reprises
     */
    public long renderCacheKeyHits() {
        return plans.keyHits();
    }

    /**
     * Passages par le chemin rapide (identité d'entrée, aucune lecture
     * de texte par trame) depuis la construction.
     *
     * @return le nombre de passages
     */
    public long renderCacheSlotHits() {
        return plans.slotHits();
    }
}
