package ua.zentix.destruction.law;

/**
 * The bowl a charge digs in ground, m: a paraboloid, the only place that says how large. Server, picture and sound ask it alike.
 * <p>
 * Across 0.65·∛W m and a quarter of that deep for a charge lying on dry soil (Ambrosini, Luccioni, Danesi, "Craters produced by explosions on the soil surface", Mecánica Computacional XXII, 2003: 250 kg on the ground dig 3.8 m, 0.60·∛W, worked
 * out 0.61; some 200 bursts of Kinney and Graham 0.8·∛W, a third to either side; "depth usually about a quarter of diameter"). A buried one digs more and then less, R₀·(1+2λ)·(1-λ²) with λ = depth/∛W, and throws nothing out from
 * λ = {@link #HELD} on (TM 5-855-1: about 1; the form is an est. after burst-depth curves).
 */
public record Crater(double radius, double depth) {
    /** Radius, m for the cube root of a kilogram. */
    private static final double WIDE = .325;
    /**
     * Not physical: how much larger than the law's a charge on natural ground digs, in length. By the law a block of TNT digs one block where the game digs a pit; at 2 the pit is some three wide and one deep. Decided by the owner.
     */
    public static final double GAME = 2;
    /** Not physical: how high over bare ground a charge still digs, m for the cube root of its kilograms; in life a crater is gone at a third of it. */
    private static final double OVER = 1;
    /** How near the ground a charge lies on it, m. */
    public static final double LIES = .3;
    /** Share of the soil of a crater that is strewn as bits instead of lying about as whole blocks, half of them back in the pit (est.). */
    public static final double SCATTERED = .6;
    /** From this depth on, m for the cube root of a kilogram, the ground holds the charge in. */
    public static final double HELD = 1;

    /**
     * @param deep m under the ground's top; over it counts as on it
     * @param size against dry soil: {@link Cut#crater} and what the ground holds of water
     */
    public static Crater of(double kg, double deep, double size) {
        double w = Math.cbrt(Math.max(0, kg)), l = w > 0 ? Math.max(0, deep) / w / HELD : 1, r = l >= 1 ? 0 : WIDE * w * (1 + 2 * l) * (1 - l * l) * size;
        return new Crater(r, r / 2);
    }

    /** Size of the crater of a charge {@code high} m over the ground in that of one that lies on it. */
    public static double raised(double kg, double high) {
        return high <= LIES ? 1 : Math.max(0, 1 - high / (OVER * Math.cbrt(kg)));
    }

    /** What is thrown out of it, m³. */
    public double volume() {
        return Math.PI / 2 * radius * radius * depth;
    }

    /** How deep it is so far from its middle, m. */
    public double bowl(double r) {
        double u = r / radius;
        return r < radius ? depth * (1 - u * u) : 0;
    }

    /** Whether a charge so far over the ground's top (negative: under it) reaches it at all: the ground lies within the bowl's depth and a block of it. */
    public boolean digs(double height) {
        return depth > 0 && Math.abs(height) <= depth + 1;
    }
}
