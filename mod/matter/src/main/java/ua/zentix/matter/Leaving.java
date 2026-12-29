package ua.zentix.matter;

/**
 * How matter leaves the air (docs/design/matter-engine.md, "The account"): it settles, is laid down, and what can no longer be seen passes into the world's own haze. What leaves in a time is a function of that time and of what the cell
 * holds, never of a cloud's age, and two steps take what one of their sum takes, so a step may be of any length. {@code leaving.glsl} has the same for the card, with these numbers.
 */
public final class Leaving {
    private Leaving() {}

    /**
     * Fine dust is grains of 3, 15 and 40 µm; by what they hide .71, .21 and .08 of it, falling at .00073, .018 and .118 m/s (Stokes with slip and drag, by the density of quartz). Fresh it falls at their mean, {@link #FALL}. The large go first, so
     * what is left is thinner and falls slower: by the power {@link #POWER} of its density under {@link #DENSE}, 1/m, down to {@link #FINEST}, the smallest grains' speed. One number a cell tells the density and none the sizes, as in the one-moment
     * schemes of weather models (Kessler 1969). Beside separate sizes in layers of 15 to 300 m that thin as clouds do, what has settled within an hour is less than .08 of all off ({@code LeavingTest}).
     */
    public static final double FALL = .0137, FINEST = .00073, DENSE = .05, POWER = .3;
    /** Speeds, m/s, at which the moving air lays fine dust and soot down on what it passes, beside their fall (est.). */
    public static final double DUST_LAID = .002, SOOT_LAID = .001;

    /** Speed, m/s, at which fine dust of {@code density}, 1/m, falls. */
    public static double fall(double density) { return FINEST + (FALL - FINEST) * Math.pow(Math.clamp(density / DENSE, 0, 1), POWER); }

    /**
     * What is left of fine dust of {@code density} in the cell over the ground, {@code high} m high, after {@code dt} s: dρ/dt = −(a·min(1, ρ/{@link #DENSE})^p + c)·ρ, whole over the time (Bernoulli's equation).
     */
    public static double left(double density, double high, double dt) {
        if (density <= 0) return 0;
        double a = (FALL - FINEST) / high, c = (FINEST + DUST_LAID) / high, x = density / DENSE, t = dt;
        if (x > 1) { double until = Math.log(x) / (a + c); if (t <= until) return density * Math.exp(-(a + c) * t); t -= until; x = 1; }
        return DENSE * Math.pow((Math.pow(x, -POWER) + a / c) * Math.exp(POWER * c * t) - a / c, -1 / POWER);
    }

    /** Contrast against what is behind that nobody sees, and that everybody does: Koschmieder's .02 and the .05 of the meteorological optical range (WMO Guide to Instruments, No. 8, part I, ch. 9; Middleton's mean of 1000 looks was .03). */
    public static final double UNSEEN = .02, SEEN = .05;
    /** Time, s, in which matter that is not seen passes into the haze: long enough that an eye coming nearer never sees it go (est., not physical). */
    public static final double PASSES = 60;
    /** The rate has so many steps, so that a brick's is seldom told anew. */
    static final int STEPS = 8;

    /** Share of the full rate, in {@link #STEPS}, at which matter goes whose rays have at most {@code contrast}. */
    static int pace(double contrast) { double x = Math.clamp((SEEN - contrast) / (SEEN - UNSEEN), 0, 1); return (int) Math.round(STEPS * x * x * (3 - 2 * x)); }

    /** What is left after {@code dt} s at such a pace. */
    static double left(int pace, double dt) { return Math.exp(-dt / PASSES * pace / STEPS); }
}
