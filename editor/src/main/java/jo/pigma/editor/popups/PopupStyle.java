package jo.pigma.editor.popups;

/**
 * Le style des cartes de popup, PORTÉ PAR L'HÔTE : l'application
 * porteuse peut tout y régler — le fond des cartes (la vue se
 * dessine dessous), les encres (texte, indication, secondaire,
 * accent), les teintes de diagnostic (erreur, avertissement) et
 * d'ampoule, la taille du texte principal et du texte secondaire, la
 * hauteur des rangées, les bornes de largeur des cartes, la forme (le
 * rayon des coins). Les valeurs par défaut portent LA FACTURE DE
 * CODEASSIST (le terrain du terrain : « même taille etc. ») : le
 * corps du texte à 13,5 sp, le secondaire à 12,5 sp, les cartes de
 * 240 à 340 dp, le fond OPAQUE (surfaceContainerHigh — le code y
 * transparaît JAMAIS, la leçon de la référence « opaque, comme la
 * palette de commandes ») — l'éditeur les applique à toutes ses
 * cartes ; l'hôte qui veut le sien le bâtit et le pose
 * ({@code setPopupStyle} de la vue).
 *
 * <p>La classe est IMMUAABLE : le bâtisseur pose tout, puis
 * {@link Builder#build()} rend le style figé — une carte ne le relit jamais
 * à moitié.</p>
 */
public final class PopupStyle {

    /** Le fond OPAQUE par défaut (la facture de la référence —
     * surfaceContainerHigh : « opaque, comme la palette de commandes », le
     * code y transparaît jamais). */
    private static final int DEFAULT_BACKGROUND = 0xFFF6F8FA;

    /** Le filet par défaut (la teinte outlineVariant de la référence). */
    private static final int DEFAULT_BORDER = 0xFFC8B5B5;

    /** Le corps du texte principal par défaut (sp) — le « code » de la référence. */
    private static final float DEFAULT_TEXT_SIZE = 13.5f;

    /** Le corps du texte secondaire par défaut (sp) — le « codeSmall » de la référence. */
    private static final float DEFAULT_SECONDARY_SIZE = 12.5f;

    /** La hauteur d'une rangée par défaut (dp). */
    private static final int DEFAULT_ROW_HEIGHT = 54;

    /** La hauteur d'un titre d'étage par défaut (dp). */
    private static final int DEFAULT_HEADER_HEIGHT = 32;

    /** La borne basse de largeur d'une carte par défaut (dp) — le compact de la référence. */
    private static final int DEFAULT_MIN_CARD_WIDTH = 240;

    /** La borne haute de largeur d'une carte par défaut (dp) — le compact de la référence. */
    private static final int DEFAULT_MAX_CARD_WIDTH = 340;

    /** Le rayon des coins d'une carte par défaut (dp) — le radius md de la référence. */
    private static final int DEFAULT_CORNER_RADIUS = 14;

    /** Le facteur de police par défaut (aucune mise à l'échelle). */
    private static final float DEFAULT_FONT_SCALE = 1.0f;

    private final int backgroundArgb;
    private final int borderArgb;
    private final int accentArgb;
    private final int textArgb;
    private final int hintArgb;
    private final int secondaryArgb;
    private final int errorArgb;
    private final int warningArgb;
    private final int lightbulbArgb;
    private final float textSizeSp;
    private final float secondarySizeSp;
    private final int rowHeightDp;
    private final int headerHeightDp;
    private final int minCardWidthDp;
    private final int maxCardWidthDp;
    private final int cornerRadiusDp;

    /**
     * Le facteur de police des popups (§4 du rapport) :
     * {@code scaledDensity / density} du système — les tailles en sp
     * y suivent l'échelle de police de l'utilisateur (le défaut :
     * les popups la ignoraient, leurs textes paraissaient petits
     * dès que l'échelle croissait). La vue le pose à son style ;
     * l'hôte peut le régler.
     */
    private final float fontScale;

    /**
     * Les durées d'inactivité de la carte de complétion (C3 du
     * prompt complétion) : l'origine de la carte porte sa durée —
     * la FRAPPE vit huit secondes, le TOUCHER trois et demie (le
     * temps de lire), la DEMANDE quinze. L'hôte qui veut d'autres
     * échéances les pose au bâtisseur.
     */
    private final long completionIdleMs;

    /** La durée d'inactivité de la carte née du TOUCHER (ms). */
    private final long completionTapIdleMs;

    /** La durée d'inactivité de la carte née de la DEMANDE (ms). */
    private final long completionManualIdleMs;

    private PopupStyle(Builder builder) {
        backgroundArgb = builder.backgroundArgb;
        borderArgb = builder.borderArgb;
        accentArgb = builder.accentArgb;
        textArgb = builder.textArgb;
        hintArgb = builder.hintArgb;
        secondaryArgb = builder.secondaryArgb;
        errorArgb = builder.errorArgb;
        warningArgb = builder.warningArgb;
        lightbulbArgb = builder.lightbulbArgb;
        textSizeSp = builder.textSizeSp;
        secondarySizeSp = builder.secondarySizeSp;
        rowHeightDp = builder.rowHeightDp;
        headerHeightDp = builder.headerHeightDp;
        minCardWidthDp = builder.minCardWidthDp;
        maxCardWidthDp = builder.maxCardWidthDp;
        cornerRadiusDp = builder.cornerRadiusDp;
        fontScale = builder.fontScale;
        completionIdleMs = builder.completionIdleMs;
        completionTapIdleMs = builder.completionTapIdleMs;
        completionManualIdleMs = builder.completionManualIdleMs;
    }

    /**
     * Le style par défaut : le grand format, le fond translucide —
     * celui que l'éditeur pose sans consigne de l'hôte.
     *
     * @return le style par défaut, jamais null
     */
    public static PopupStyle defaults() {
        return builder().build();
    }

    /**
     * Un bâtisseur neuf : tout y part des valeurs par défaut, l'hôte
     * n'y change que ce qu'il veut.
     *
     * @return le bâtisseur du style
     */
    public static Builder builder() {
        return new Builder();
    }

    /** Le fond translucide des cartes (ARGB — l'alpha porte la translucence). */
    public int backgroundArgb() {
        return backgroundArgb;
    }

    /** Le filet des cartes (ARGB). */
    public int borderArgb() {
        return borderArgb;
    }

    /** L'encre d'accent : la sélection courante, les titres d'étages (ARGB). */
    public int accentArgb() {
        return accentArgb;
    }

    /** L'encre du texte principal (ARGB). */
    public int textArgb() {
        return textArgb;
    }

    /** L'encre des indications, les textes atténués (ARGB). */
    public int hintArgb() {
        return hintArgb;
    }

    /** L'encre secondaire : les compteurs, les pieds de carte (ARGB). */
    public int secondaryArgb() {
        return secondaryArgb;
    }

    /** La teinte d'une erreur (le rond rouge de la gouttière et de la carte). */
    public int errorArgb() {
        return errorArgb;
    }

    /** La teinte d'un avertissement (le triangle ambre). */
    public int warningArgb() {
        return warningArgb;
    }

    /** La teinte de l'ampoule jaune (les actions rapides de la ligne). */
    public int lightbulbArgb() {
        return lightbulbArgb;
    }

    /** Le corps du texte principal (sp). */
    public float textSizeSp() {
        return textSizeSp;
    }

    /** Le corps du texte secondaire (sp). */
    public float secondarySizeSp() {
        return secondarySizeSp;
    }

    /** La hauteur d'une rangée (dp). */
    public int rowHeightDp() {
        return rowHeightDp;
    }

    /**
     * La durée d'inactivité de la carte de complétion née de la
     * FRAPPE (ms) — huit secondes au défaut.
     *
     * @return la durée en millisecondes
     */
    public long completionIdleMs() {
        return completionIdleMs;
    }

    /**
     * La durée d'inactivité de la carte de complétion née du
     * TOUCHER (ms) — trois et demie secondes au défaut.
     *
     * @return la durée en millisecondes
     */
    public long completionTapIdleMs() {
        return completionTapIdleMs;
    }

    /**
     * La durée d'inactivité de la carte de complétion née de la
     * DEMANDE explicite (ms) — quinze secondes au défaut.
     *
     * @return la durée en millisecondes
     */
    public long completionManualIdleMs() {
        return completionManualIdleMs;
    }

    /** La hauteur d'un titre d'étage (dp). */
    public int headerHeightDp() {
        return headerHeightDp;
    }

    /** La borne basse de largeur d'une carte (dp). */
    public int minCardWidthDp() {
        return minCardWidthDp;
    }

    /** La borne haute de largeur d'une carte (dp). */
    public int maxCardWidthDp() {
        return maxCardWidthDp;
    }

    /** Le rayon des coins d'une carte (dp) — la forme de la carte. */
    public int cornerRadiusDp() {
        return cornerRadiusDp;
    }

    /** Le facteur de police des popups (1 : aucune mise à l'échelle). */
    public float fontScale() {
        return fontScale;
    }

    /**
     * Le bâtisseur du style : chaque poseur y remplace UNE valeur,
     * {@link #build()} fige le tout.
     */
    public static final class Builder {

        private int backgroundArgb = DEFAULT_BACKGROUND;
        private int borderArgb = DEFAULT_BORDER;
        private int accentArgb = 0xFF1A73E8;
        private int textArgb = 0xFF202124;
        private int hintArgb = 0xFF80868B;
        private int secondaryArgb = 0xFF5F6368;
        private int errorArgb = 0xFFD93025;
        private int warningArgb = 0xFFF9AB00;
        private int lightbulbArgb = 0xFFF5C518;
        private float textSizeSp = DEFAULT_TEXT_SIZE;
        private float secondarySizeSp = DEFAULT_SECONDARY_SIZE;
        private int rowHeightDp = DEFAULT_ROW_HEIGHT;
        private int headerHeightDp = DEFAULT_HEADER_HEIGHT;
        private int minCardWidthDp = DEFAULT_MIN_CARD_WIDTH;
        private int maxCardWidthDp = DEFAULT_MAX_CARD_WIDTH;
        private int cornerRadiusDp = DEFAULT_CORNER_RADIUS;
        private float fontScale = DEFAULT_FONT_SCALE;

        /** La durée d'inactivité de la carte de FRAPPE (ms). */
        private long completionIdleMs = 8000L;

        /** La durée d'inactivité de la carte de TOUCHER (ms). */
        private long completionTapIdleMs = 3500L;

        /** La durée d'inactivité de la carte de DEMANDE (ms). */
        private long completionManualIdleMs = 15000L;

        /** Un bâtisseur aux valeurs par défaut. */
        public Builder() {
        }

        /**
         * Pose le fond des cartes (l'alpha porte la translucence).
         *
         * @param color le fond, en ARGB
         * @return le bâtisseur
         */
        public Builder backgroundArgb(int color) {
            backgroundArgb = color;
            return this;
        }

        /**
         * Pose le filet des cartes.
         *
         * @param color le filet, en ARGB
         * @return le bâtisseur
         */
        public Builder borderArgb(int color) {
            borderArgb = color;
            return this;
        }

        /**
         * Pose l'encre d'accent.
         *
         * @param color l'accent, en ARGB
         * @return le bâtisseur
         */
        public Builder accentArgb(int color) {
            accentArgb = color;
            return this;
        }

        /**
         * Pose l'encre du texte principal.
         *
         * @param color l'encre, en ARGB
         * @return le bâtisseur
         */
        public Builder textArgb(int color) {
            textArgb = color;
            return this;
        }

        /**
         * Pose l'encre des indications.
         *
         * @param color l'encre, en ARGB
         * @return le bâtisseur
         */
        public Builder hintArgb(int color) {
            hintArgb = color;
            return this;
        }

        /**
         * Pose l'encre secondaire.
         *
         * @param color l'encre, en ARGB
         * @return le bâtisseur
         */
        public Builder secondaryArgb(int color) {
            secondaryArgb = color;
            return this;
        }

        /**
         * Pose la teinte d'erreur.
         *
         * @param color la teinte, en ARGB
         * @return le bâtisseur
         */
        public Builder errorArgb(int color) {
            errorArgb = color;
            return this;
        }

        /**
         * Pose la teinte d'avertissement.
         *
         * @param color la teinte, en ARGB
         * @return le bâtisseur
         */
        public Builder warningArgb(int color) {
            warningArgb = color;
            return this;
        }

        /**
         * Pose la teinte de l'ampoule.
         *
         * @param color la teinte, en ARGB
         * @return le bâtisseur
         */
        public Builder lightbulbArgb(int color) {
            lightbulbArgb = color;
            return this;
        }

        /**
         * Pose le corps du texte principal.
         *
         * @param size le corps, en sp
         * @return le bâtisseur
         */
        public Builder textSizeSp(float size) {
            textSizeSp = size;
            return this;
        }

        /**
         * Pose le corps du texte secondaire.
         *
         * @param size le corps, en sp
         * @return le bâtisseur
         */
        public Builder secondarySizeSp(float size) {
            secondarySizeSp = size;
            return this;
        }

        /**
         * Pose la hauteur des rangées.
         *
         * @param height la hauteur, en dp
         * @return le bâtisseur
         */
        public Builder rowHeightDp(int height) {
            rowHeightDp = height;
            return this;
        }

        /**
         * Pose la hauteur des titres d'étages.
         *
         * @param height la hauteur, en dp
         * @return le bâtisseur
         */
        public Builder headerHeightDp(int height) {
            headerHeightDp = height;
            return this;
        }

        /**
         * Pose la borne basse de largeur des cartes.
         *
         * @param width la largeur, en dp
         * @return le bâtisseur
         */
        public Builder minCardWidthDp(int width) {
            minCardWidthDp = width;
            return this;
        }

        /**
         * Pose la borne haute de largeur des cartes.
         *
         * @param width la largeur, en dp
         * @return le bâtisseur
         */
        public Builder maxCardWidthDp(int width) {
            maxCardWidthDp = width;
            return this;
        }

        /**
         * Pose le rayon des coins — la forme des cartes.
         *
         * @param radius le rayon, en dp
         * @return le bâtisseur
         */
        public Builder cornerRadiusDp(int radius) {
            cornerRadiusDp = radius;
            return this;
        }

        /**
         * Pose le facteur de police des popups (l'échelle de police
         * du système — la vue y pose {@code scaledDensity/density}).
         *
         * @param scale le facteur, positif
         * @return ce bâtisseur
         */
        public Builder fontScale(float scale) {
            fontScale = Math.max(0.5f, Math.min(3.0f, scale));
            return this;
        }

        /**
         * Pose la durée d'inactivité de la carte née de la FRAPPE
         * (ms) — huit secondes au défaut.
         *
         * @param millis la durée, au moins 500 ms
         * @return ce bâtisseur
         */
        public Builder completionIdleMs(long millis) {
            completionIdleMs = Math.max(500L, millis);
            return this;
        }

        /**
         * Pose la durée d'inactivité de la carte née du TOUCHER
         * (ms) — trois et demie secondes au défaut.
         *
         * @param millis la durée, au moins 500 ms
         * @return ce bâtisseur
         */
        public Builder completionTapIdleMs(long millis) {
            completionTapIdleMs = Math.max(500L, millis);
            return this;
        }

        /**
         * Pose la durée d'inactivité de la carte née de la DEMANDE
         * (ms) — quinze secondes au défaut.
         *
         * @param millis la durée, au moins 500 ms
         * @return ce bâtisseur
         */
        public Builder completionManualIdleMs(long millis) {
            completionManualIdleMs = Math.max(500L, millis);
            return this;
        }

        /**
         * Fige le style : les cartes ne le relisent jamais à moitié.
         *
         * @return le style posé
         */
        public PopupStyle build() {
            return new PopupStyle(this);
        }
    }
}
