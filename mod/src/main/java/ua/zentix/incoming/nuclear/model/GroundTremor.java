package ua.zentix.incoming.nuclear.model;

/**
 * How the ground moves where someone stands before the wave of a nuclear burst comes, and as it comes: two pushes, SI units, no Minecraft.
 * <ol>
 * <li>Through the ground straight from the burst: a short jolt after r/c. Only a burst that touches the ground gives it.</li>
 * <li>The wave presses on the ground as it runs. Once it is slower than the ground, that disturbance runs ahead of it ("outrunning", Glasstone and
 * Dolan §6.15: an undulation that the slap of the air ends), and grows until the front is overhead.</li>
 * </ol>
 * Strength and its fall with distance are those measured at a real surface burst, Jangle Sugar (1.2 kt, 1 m over Nevada alluvium): peak ground speed 37.7,
 * 24.5 and 12.6 mm/s and first displacement .319, .225 and .136 mm at 299, 457 and 711 m (Ford et al. 2019, LLNL-TR-787576, table 5), scaled by the cube
 * root of the yield; lines through the three. Past 670 m/kt^(1/3) they are drawn on (est.; 1 Mt at 11 km is 1100). Beside them Sauer's outrunning law
 * (Brode, RAND P-1951, table 3: v = 4·10⁵/(S·C_L·r²) ft/s, +60 −40 %) gives up to three times as much. {@link ua.zentix.destruction.law.GroundShock} is the law of charges
 * of up to tonnes at tens of metres; kilotons at kilometres lie far outside it.
 *
 * @param firstAt  the straight push comes, s after the burst
 * @param firstMps its peak ground speed, m/s
 * @param frontAt  the wave is overhead, s after the burst
 * @param frontMps peak ground speed of what the wave does, reached then, m/s
 * @param hz       how fast the ground swings, Hz
 * @param leadS    so long before the front its motion is at half, s
 * @param frontG   sharpest acceleration the ground reaches with the front, in weights
 */
public record GroundTremor(double firstAt, double firstMps, double frontAt, double frontMps, double hz, double leadS, double frontG) {
    /** Speed of the push along kilometres of ground, m/s (est.): the way goes through the weathered rock under the soil. */
    public static final double GROUND_SPEED = 2000;
    /** Sugar: ground speed, m/s, at {@link #AT} m/kt^(1/3), and the power of its fall. */
    private static final double MPS = .0126, FALL = 1.27, AT = 669;
    /** Sugar: first displacement, m/kt^(1/3), there, and the power of its fall. */
    private static final double SHIFT = 1.28e-4, SHIFT_FALL = .98;
    /** Angular frequency at 1 kt, 1/s: speed over displacement of Sauer's law, 6.67/∛W for W in Mt. */
    private static final double OMEGA = 66.7;
    /** Solid rock moves so much less than soil under the same push (est.: earthquakes shake soil about twice as fast as rock beside it). */
    private static final double ROCK = .5;
    /** The motion is over e times weaker after so many swings (est.: G&amp;D §6.15, "two or three cycles"). */
    private static final double SWINGS = 1;
    /** Behind the front the ground goes on longer: what the wave did farther on still comes back through it (est.). */
    private static final double AFTER = 2.5;

    /**
     * @param yieldKt  yield, kt
     * @param hobM     height of the burst over the ground, m
     * @param rangeM   from the burst, m
     * @param psi      pressure of the wave at the surface there
     * @param depthM   under the surface, m
     * @param rock     what stands there is rock, not soil
     * @param frontAt  arrival of the wave there, s: the game's own
     * @param frontMpsAir speed of the wave there, m/s: the game's own
     * @param timeScale seconds of the game for a second of life over the same way (map scale)
     */
    public static GroundTremor of(double yieldKt, double hobM, double rangeM, double psi, double depthM, boolean rock, double frontAt, double frontMpsAir, double timeScale) {
        double w = Math.cbrt(yieldKt), omega = OMEGA / w, ground = rock ? ROCK : 1;
        double first = SHIFT * omega * w * Math.pow(Math.max(rangeM / w, 1) / AT, -SHIFT_FALL) * coupling(yieldKt, hobM) * ground;
        // the wave's push goes by its pressure: a burst in the air does what one on the ground does where its wave is as strong
        double as = hobM <= 0 ? rangeM : HobBlast.rangeFor(psi, 0, yieldKt);
        double front = psi > 0 && as > 0 ? MPS * Math.pow(as / w / AT, -FALL) * ground * deeper(depthM, psi, yieldKt) : 0;
        // over the ground the push of a load reaches about a third of its wave ahead (est.)
        double lead = 2 * GROUND_SPEED / omega / Math.max(frontMpsAir, 1) * timeScale;
        // Sauer's acceleration, a = 2·10⁵/(C_L·r²) g, C_L ft/s: ¾ of the ground's speed, r in kft/∛Mt; its upper bound, four times as much, for a grain hops by the sharpest jerk
        double r = as / 304.8 / Math.cbrt(yieldKt / 1000), g = front > 0 ? 4 * 2e5 / (.75 * GROUND_SPEED / .3048 * r * r) * ground * deeper(depthM, psi, yieldKt) : 0;
        // near the burst the wave is the faster one: nothing comes before it
        return new GroundTremor(Math.min(rangeM / GROUND_SPEED * timeScale, frontAt), first, frontAt, front, omega / (2 * Math.PI), lead, g);
    }

    /**
     * How much of the straight push is left for a burst {@code hobM} over the ground: none where the fireball no longer touches it (180·W^0.4 ft, Glasstone and
     * Dolan §2.128); between, by the square (est.).
     */
    static double coupling(double yieldKt, double hobM) {
        double k = 1 - Math.max(0, hobM) / (180 * .3048 * Math.pow(yieldKt, .4));
        return k <= 0 ? 0 : k * k;
    }

    /** Share of the wave's push left at a depth: Newmark in Brode, RAND P-1951, p. 30: 1/(1 + d/L), L = 300·(100/p)^0.6·∛W ft (W in Mt). */
    static double deeper(double depthM, double psi, double yieldKt) {
        double l = 300 * .3048 * Math.pow(100 / Math.max(psi, .01), .6) * Math.cbrt(yieldKt / 1000);
        return 1 / (1 + Math.max(0, depthM) / l);
    }

    /** Ground speed of the straight push at {@code t} s after the burst, the height of its swings, m/s. */
    public double first(double t) {
        double s = t - firstAt;
        return s < 0 ? 0 : firstMps * Math.min(1, 4 * hz * s) * Math.exp(-s * hz / SWINGS);
    }

    /** The same of what the wave does to the ground: it begins with the straight push's arrival, grows until the front and dies away after it. */
    public double wave(double t) {
        if (t < firstAt) return 0;
        if (t >= frontAt) return frontMps * Math.exp(-(t - frontAt) * hz / AFTER);
        return frontMps * Math.min(1, 4 * hz * (t - firstAt)) / (1 + (frontAt - t) / leadS);
    }

    /** Weights from which a grain is rocked out of its seat, and at which it flies (est.: a round pebble rolls at a slope of .2). */
    private static final double SEAT = .2, FLIES = 1;

    /** How high loose grains hop at {@code t} s after the burst, 0..1: nothing but near the burst, where the ground's acceleration comes near its own weight. */
    public double hop(double t) {
        double g = frontMps > 0 ? frontG * wave(t) / frontMps : 0;
        return Math.sqrt(Math.clamp((g - SEAT) / (FLIES - SEAT), 0, 1));
    }

    /** The same tremor {@code k} times as strong, at the same times: what a style shows of it (presentation). */
    public GroundTremor shown(double k) {
        return new GroundTremor(firstAt, k * firstMps, frontAt, k * frontMps, hz, leadS, k * frontG);
    }

    /** Both together. */
    public double mps(double t) {
        return Math.hypot(first(t), wave(t));
    }

    /** Nothing moves any more after this, s after the burst. */
    public double end() {
        return frontAt + 5 * AFTER / hz;
    }

    /** Hardly felt below, m/s (.1 cm/s), and so many times it for the strongest: 10 cm/s, where plaster falls (USGS instrumental intensity, Wald et al. 1999). */
    private static final double FELT = .001, FELT_SPAN = 100;

    /** How strong a ground speed feels, 0 … 1: by its logarithm, as intensity goes, and steeper, for a weak one is hardly noticed (presentation). */
    public static double felt(double mps) {
        return mps <= FELT ? 0 : Math.pow(Math.min(1, Math.log(mps / FELT) / Math.log(FELT_SPAN)), 1.5);
    }
}
