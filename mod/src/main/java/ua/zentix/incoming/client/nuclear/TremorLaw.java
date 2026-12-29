package ua.zentix.incoming.client.nuclear;

import ua.zentix.incoming.nuclear.model.GroundTremor;

/**
 * How loud the ground is before a nuclear wave and under it, without the game (unit-tested). When it moves and how strongly is {@link GroundTremor} alone; here is what of it is heard: the
 * swing itself (1 to 4 Hz) is under hearing, the rumble it carries goes with its speed.
 */
final class TremorLaw {
    /** Ground speed at which the recordings play at their full height, m/s. */
    static final double FULL = .055;
    /** The same for the two pushes: the straight one, and the one that comes down on a mine. */
    static final double PUSH_FULL = .028, OVER_FULL = .032;
    /** The ground gives back what a push left in it for so long, s; in the open the blow of the air is over it at once. */
    static final double RINGS = 1.3, COVERED = .15;
    /**
     * presentation: quiet, then the hit. In the open the rumble is at its height {@link #AHEAD} s before the front and then holds its breath with the rest of the track, from and to these
     * seconds before it: the body by so many dB, what lies under 50 Hz hardly, so that it is felt and not heard. No blow of the air comes into a mine: there it grows to the end.
     */
    static final double AHEAD = .9, BREATH_FROM = .85, BREATH_TO = .2, BREATH_BODY = 22, BREATH_LOW = 5;
    /** presentation: rock close all round, not only under the feet. */
    static final double CLOSE = 1.8;
    /** Crumbs a second from a ceiling that shakes as hard as it can, and how long after it one still comes loose, s. */
    static final double CRUMBS = 75, LOOSE = 2.2;

    /** A push missed by more than this, s, is left out: a show joined in its middle. */
    static final double LATE = .3;

    private TremorLaw() {}

    /** Whether a moment was passed in this step and not long ago. */
    static boolean passes(double last, double now, double moment) { return !(last >= moment) && now >= moment && now - moment < LATE; }

    /** Ground speed that is heard at {@code t} s after the burst, m/s; {@code open}: how much of the wave in the air comes to the place ({@link WaveInside}). */
    static double heard(GroundTremor g, double t, double open) {
        if (t < g.firstAt()) return 0;
        if (t >= g.frontAt()) return (1 - open) * g.mps(t);
        return Math.hypot(g.first(t), g.wave(Math.min(t + AHEAD * open, Math.max(t, Math.nextDown(g.frontAt())))));
    }

    /** What still rings of {@code left} after {@code seconds}; {@code covered} 0..1: under the blow of the air. */
    static double rings(double left, double seconds, double covered) {
        return left * Math.exp(-seconds / (RINGS + (COVERED - RINGS) * covered));
    }

    /** Volume of the rumble at a ground speed, 0..1. */
    static double volume(double mps, double open) { return Math.min(1, mps / FULL * (CLOSE + (1 - CLOSE) * open)); }

    /** From this height over the ground the body feels less of it, and from this one nothing, blocks: a jump is not cut out of it. */
    static final double NEAR_GROUND = 2.5, OFF_GROUND = 9;

    /** How much of the ground comes to a body {@code height} blocks over it. */
    static double touch(double height) { return 1 - WaveShape.smooth((height - NEAR_GROUND) / (OFF_GROUND - NEAR_GROUND)); }

    /** Volume of the straight push, 0..1: in a mine as above. */
    static double push(double mps) { return Math.min(1, mps / PUSH_FULL); }

    /** Volume of the wave overhead, 0..1: nothing in the open, where its blow is all that is heard; in a mine the loudest there is. */
    static double over(double mps, double open) { return (1 - open) * Math.min(1, mps / OVER_FULL * CLOSE); }

    /** What the breath before the front leaves, {@code until} s before it, of a part that sinks by {@code depth} dB. */
    static double breath(double until, double open, double depth) {
        // held until the blow of the air is over all of it
        return until < -4 * COVERED ? 1 : Math.pow(10, -depth * open * (1 - WaveShape.smooth((until - BREATH_TO) / (BREATH_FROM - BREATH_TO))) / 20);
    }
}
