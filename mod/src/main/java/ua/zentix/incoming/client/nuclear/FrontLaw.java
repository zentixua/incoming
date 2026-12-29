package ua.zentix.incoming.client.nuclear;

/**
 * What a nuclear wave sounds like at the listener, by its pressure and the length of its push, without the game (unit-tested). One law for every yield and distance, no step in it:
 * three recordings of one blow ({@code tools/nuke_scene.py}) pass into each other: near (15 kt at 1 km), far (100 kt at 5.5 km) and, from very far, a dull push that rolls away.
 * Presentation, not physical: a real front is over in a second or two; here its body holds and goes slowly, as the wall of dust does.
 */
final class FrontLaw {
    /** Pressures the recordings stand for, psi. */
    static final double NEAR_PSI = 9.5, FAR_PSI = 1.5, DULL_PSI = 0.3;
    /** Positive phases they stand for, s. */
    static final double NEAR_PHASE = 0.9, FAR_PHASE = 2.2;
    /** The far blow stands this much under the near one. */
    static final double FAR = 0.95, DULL = 0.95;
    /** Loudness hardly grows any more over the pressure at which a blast is as loud as it gets: this power of it. */
    static final double SLOPE = 0.06;
    /** The files' tails stand so much higher than they are heard at those phases, dB, from and to these seconds ({@code nuke_scene.LIFT_*}): room for a longer push. */
    static final double LIFT_DB = 6, LIFT_FROM = 0.6, LIFT_TO = 3;
    /** From this phase on, s, the whole of it is heard. */
    static final double LONG_PHASE = 5;
    /** The ground shudders so long before the air, s, and not at all if the wave comes sooner than {@link #SHUDDER_LEAST}. */
    static final double SHUDDER = 1.2, SHUDDER_LEAST = 1.5;

    /** Lengths of the recordings, s. */
    static final double NEAR_S = 19, FAR_S = 15;

    private FrontLaw() {}

    /** Shares of the three recordings, 0..1 in volume. */
    record Parts(double near, double far, double dull) {}

    static Parts parts(double psi) {
        double p = Math.max(psi, 1e-6);
        double near = WaveShape.smooth(Math.log(p / FAR_PSI) / Math.log(NEAR_PSI / FAR_PSI)), dull = WaveShape.smooth(Math.log(FAR_PSI / p) / Math.log(FAR_PSI / DULL_PSI));
        // one is the other's blow again, sample by sample: volumes add, not powers
        return new Parts(near, FAR * (1 - near) * (1 - dull), FAR * DULL * dull);
    }

    /** Volume over what the pressure gives below its ceiling ({@code Outdoor.pressureVolume}): a nearer wave is still a little louder. */
    static double loud(double psi) { return Math.pow(Math.max(1e-6, Math.min(1, psi / NEAR_PSI)), SLOPE); }

    /** Volume {@code t} s behind the front for a positive phase of {@code phase} s: a greater burst pushes longer. {@code near}: {@link Parts#near}. */
    static double hold(double t, double phase, double near) {
        double stands = FAR_PHASE + (NEAR_PHASE - FAR_PHASE) * near;
        double off = Math.max(0, Math.min(1.5, Math.log(LONG_PHASE / Math.max(phase, 0.05)) / Math.log(LONG_PHASE / stands)));
        return Math.pow(10, -LIFT_DB * off * WaveShape.smooth((t - LIFT_FROM) / (LIFT_TO - LIFT_FROM)) / 20);
    }

    /** Volume of the ground before the front. */
    static double shudder(double psi) { return WaveShape.smooth(Math.log(Math.max(psi, 1e-6) / DULL_PSI) / Math.log(1 / DULL_PSI)); }

    /** Share of the thunder that comes back later: only a dull wave has none of its own near by. */
    static double back(double psi) { return 1 - WaveShape.smooth(Math.log(Math.max(psi, 1e-6) / 0.35) / Math.log(0.8 / 0.35)); }
}
