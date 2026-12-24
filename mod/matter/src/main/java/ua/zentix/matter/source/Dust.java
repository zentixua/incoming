package ua.zentix.matter.source;

/**
 * A kind of dust as light and the engine meet it, and of ground by the dust it gives. Two kinds of one colour are two kinds: a front may
 * lift much of one and none of the other.
 *
 * @param name  tells kinds apart
 * @param red   albedo in red as the engine takes it ({@link #of})
 * @param blue  in blue; its green is their mean ({@code look.csh})
 * @param white what a front lifts of it is white powder or spray, not dust
 * @param warms its ground takes up heat and gives it back to the air; water does not
 * @param damp  share of its dry colour that its thrown grains show
 * @param heavy its thrown grains weigh so many times what those of soil do that hide as much: by their size
 */
public record Dust(String name, float red, float blue, boolean white, boolean warms, double damp, double heavy) {
    /** Grains of soil. */
    public Dust(String name, float red, float blue, boolean white, boolean warms, double damp) { this(name, red, blue, white, warms, damp, 1); }

    /** Kinds for whoever has none of their own. */
    public static final Dust GREY = of("grey", 0.70, 0.70, 0.70), EARTH = of("earth", 0.60, 0.53, 0.45), SAND = of("sand", 0.85, 0.78, 0.58),
            SNOW = new Dust("snow", 0.95f, 0.97f, true, true, 0.6), WATER = new Dust("water", 0.95f, 0.97f, true, false, 1, 8);

    /** presentation: thrown soil is damp, darker than its dry dust. */
    public static final double DAMP = 0.6;

    /** Dry dust whose thick cloud shows on the screen in these display values, 0 to 1. */
    public static Dust of(String name, double r, double g, double b) {
        return of(name, r, g, b, false, true, DAMP);
    }

    public static Dust of(String name, double r, double g, double b, boolean white, boolean warms, double damp) {
        double top = Math.max(r, Math.max(g, b)), red = albedo(r, top), green = albedo(g, top), blue = albedo(b, top);
        // the engine carries two colours, green is their mean: blue shares the miss with it
        return new Dust(name, (float) red, (float) Math.clamp(0.5 * (blue + 2 * green - red), 0.02, 0.97), white, warms, damp);
    }

    /**
     * Albedo of a channel whose thick layer shows as {@code shown}, the brightest channel as {@code top} (display values).
     * Light meets many grains in a thick cloud, so a cloud is more colourful than its grains, and a screen's values are not light: under
     * white light the engine's thick level layer gives light by albedo to the power 1.4 to 2 ({@code march.csh}), the screen shows it to the power
     * 1 / 2.2, so albedos stand as display values to the power {@link #THICK}. The brightest channel's albedo is its display value
     * (presentation: clouds as bright as in footage).
     */
    public static double albedo(double shown, double top) {
        return top * Math.pow(shown / top, THICK);
    }

    /** Fits soil, sand, clay and wood to 0.03 of the solved albedo. */
    private static final double THICK = 1.4;
}
