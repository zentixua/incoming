package ua.zentix.incoming.client.nuclear.moment;

import java.util.Arrays;
import java.util.List;

/**
 * How loud the sounds of a flash's scene are (presentation, not physical), without Minecraft. When they come and go is {@link SceneClock}'s; here is what one weight of it does to
 * the world's sound, when hearing returns, how the track makes way for the wave, and the roar by the cloud's size in the sky. The recordings hold the levels against each other
 * ({@code tools/nuke_scene.py}).
 */
public final class FlashLaw {
    private FlashLaw() {}

    // ---------------------------------------------------------------- what the world is heard with

    /** Whole deafness from the flash, dB: of everything, and of the highs besides. A cry near by still comes through, dull and far. */
    static final double DEEP = 18, DEEP_HIGHS = 42;

    /** Volume left of the world, exactly 1 without it. As hearing returns the mids come first, the highs after them. */
    public static float gain(double cutOff) { return left(DEEP * Math.pow(cutOff, 1.4)); }

    /** Highs left of it besides. */
    public static float highs(double cutOff) { return left(DEEP_HIGHS * Math.pow(cutOff, .8)); }

    // ---------------------------------------------------------------- whose the track is

    /** The flash the eyes are at, of {@code all}, the oldest first: of the event that goes on now ({@link #scene}) the strongest, if no wave is waited for the strongest of all. Null: none. */
    public static Seen lead(List<Seen> all) {
        Seen now = scene(all), best = null;
        for (Seen s : all) if ((now == null || !s.met && Math.abs(s.age - now.age) <= SceneClock.ONE) && (best == null || s.felt > best.felt)) best = s;
        return best;
    }

    /** One flash whose wave may still come: its detonation, s since it, the light that met the eye. */
    public record Seen(int id, double age, double felt, boolean met) {}

    /**
     * The flash the track is of now, of {@code all}, the oldest first: the youngest that is an event of its own ({@link SceneClock#ONE}) and not much weaker
     * than the one before it. Null: none waits for its wave.
     */
    public static Seen scene(List<Seen> all) {
        Seen now = null;
        for (Seen s : all) {
            if (s.met || s.felt < SceneClock.FELT) continue;
            if (now == null || now.age - s.age > SceneClock.ONE && s.felt >= .5 * now.felt) now = s;
        }
        return now;
    }

    // ---------------------------------------------------------------- the track and the wave

    /** The breath the track draws before a wave that finds it still sounding: from and to these seconds before it; and its depth, dB, before a near wave and a far one. */
    static final double BREATH_FROM = .6, BREATH_TO = .12, BREATH_NEAR = 20, BREATH_FAR = 13;

    /** Volume of the track {@code until} s before a wave that comes {@code wave} s after its flash. It alone draws back: the world has no part in it. */
    public static double breath(double until, double wave) {
        if (!(until < BREATH_FROM)) return 1;
        return Math.pow(10, -(BREATH_NEAR + (BREATH_FAR - BREATH_NEAR) * smooth(4, 10, wave)) * (1 - smooth(BREATH_TO, BREATH_FROM, until)) / 20);
    }

    /** The recording of returning hearing begins so long before the ball is first seen, s: at the sight the roar is there. */
    static final double COMES = 1.15;
    /** But not before the blow is over and the ears have been stopped for a moment, s; and not for a wave closer than {@link #WORTH} after it. */
    static final double BLOWN = 2.6, WORTH = 1;
    /** A return missed by more than this, s, is left out: a show joined in its middle. A hitch of the game is shorter. */
    public static final double LATE = 4;
    /** Up to here, s, the recording of one flash serves the next one too: later its roar already falls. */
    public static final double ROARS = 12;

    /** When hearing begins to come back, s after the flash whose ball is seen at {@code reveal} and whose wave comes at {@code wave}; infinite: the wave is there first. */
    public static double returns(double reveal, double wave) {
        double at = Math.max(BLOWN, reveal - COMES * Math.min(1, reveal / 4));
        return wave - at < WORTH || Double.isNaN(at) ? Double.POSITIVE_INFINITY : at;
    }

    private static float left(double db) { return db <= 0 ? 1 : (float) Math.pow(10, -db / 20); }

    // ---------------------------------------------------------------- the ring

    /** Tone of the recording, Hz ({@code nuke.tinnitus}, which drifts by itself), and where it slides down from. */
    static final double RECORDED = 4750, RING_FROM = 5300;

    /** The ring {@code t} s after the flash, 0..1: it comes up as the blow dies. */
    public static double ring(double t) { return .3 * smooth(.3, .9, t) + .7 * smooth(.8, 2.4, t); }

    /** The melting of the ring ({@code nuke_scene.melt}) begins this long before hearing returns, s: a few whispers first. */
    static final double WHISPERS = .35;
    /** The ring is as loud as it gets from so many seconds between the return and the wave, and so much louder than one that has no time to melt, dB. */
    static final double LEISURE = 6, LOUDER = 8.5;

    /** Seconds the ring has been melting {@code t} s after the flash whose hearing returns at {@code returns}; below 0 not yet. */
    private static double melting(double t, double returns) { return t - returns; }

    /** How much of the melting there is time for, 0..1: none if the wave is there first, more with every second it leaves. */
    public static double leisure(double returns, double wave) {
        return Double.isInfinite(returns) ? 0 : smooth(WORTH, LEISURE, wave - returns);
    }

    /** What is left of the ring as hearing returns, 0..1, and over 1 where it has time to melt: it comes forward as all else is still, sinks into the roar and is gone 6.6 s later. A wave that comes before finds it as it is, and it goes on through it. */
    public static double ringLeft(double t, double returns, double wave) {
        if (Double.isInfinite(returns)) return 1;
        double m = melting(t, returns), faded = m < 4.15 ? 1 * smooth(-.45, 4.15, m) : 1 + 4.5 * (m - 4.15) / 2;
        return Math.pow(10, (LOUDER * leisure(returns, wave) * smooth(2.6, 3.6, t) - faded) / 20) * (1 - smooth(4.15, 6.65, m));
    }

    /** Pitch of the ring while it melts, of its own: it sinks a little, and rises back as it dies. */
    public static double ringBends(double t, double returns) {
        if (Double.isInfinite(returns)) return 1;
        double m = melting(t, returns);
        return 1 + .0042 * smooth(-1.25, -.45, m) - .0116 * smooth(-.45, .55, m) - .0099 * smooth(.55, 1.75, m) + .0114 * smooth(1.75, 4.15, m);
    }

    /** Volume of the stillness under the ring just before it melts: it holds back, so that the roar can open out of it. */
    public static double holds(double t, double returns, double wave) {
        if (Double.isInfinite(returns)) return 1;
        return Math.pow(10, -8 * leisure(returns, wave) * smooth(Math.max(2.4, returns - 1.65), Math.max(2.9, returns - .25), t) / 20);
    }

    /** When the melting begins, s after the flash; infinite: there is no time for it. */
    public static double melts(double returns) { return returns - WHISPERS; }

    /** Playing speed of its recording. */
    public static float ringPitch(double t) { return (float) (1 + (RING_FROM / RECORDED - 1) * Math.exp(-Math.max(0, t - .4) / .65)); }

    /** The loop of stopped ears {@code t} s after the flash, 0..1: it takes over from the blow's recording, which has their first seconds in it (a hitch of the game at the flash leaves no gap); together they are one power. */
    public static double hum(double t) { return Math.sqrt(smooth(3.6, 4.6, t)); }

    // ---------------------------------------------------------------- the blow at the flash

    /** Strength of a flash's blow, 0..1. {@code ears}: of the scene; {@code light}: this flash's own, as it struck them; {@code gap}: s since the flash whose scene goes on already, infinite: none. */
    public static double blow(double ears, double light, double gap) {
        return Double.isInfinite(gap) ? ears : SceneClock.fresh(gap) * SceneClock.felt(light);
    }

    /**
     * Share of the blow when the real wave comes {@code wave} s after the flash. Both would be one blow near the burst: under half a second
     * only the wave strikes, at a second the flash is the lesser blow before it, from two and a half on they are two events.
     */
    public static double before(double wave) {
        if (!(wave < 2.5)) return 1;
        return smooth(.2, .6, wave) * Math.pow(10, -5 * (1 - smooth(1, 2.5, wave)) / 20);
    }

    /** Whether the blow still sounds when the wave comes, and must make way for it. */
    public static boolean yields(double wave) { return wave < 6; }

    /** Loudness of the blow's recording {@code t} s after its start, an upper bound, amplitude. */
    static double fall(double t) { return t < 0 ? 0 : t < 1.2 ? 1 : Math.exp(-(t - 1.2) / 1.9); }

    /** The blows together: a flash in the same moment is no second blow, and those apart never sum above one. */
    public static final class Blows {
        /** Flashes nearer in time than this, s, are one blow. */
        static final double APART = 2;
        private final double[] at = new double[4], volume = new double[4];
        private double now;
        private int next;

        public void tick() { now += 0.05; }

        /** Volume for a blow of {@code v} now; 0: none. */
        public double admit(double v) {
            double sum = 0, near = 0;
            for (int i = 0; i < at.length; i++) {
                if (volume[i] <= 0) continue;
                sum += Math.pow(volume[i] * fall(now - at[i]), 2);
                if (now - at[i] < APART) near = Math.max(near, volume[i]);
            }
            // only a far stronger one is heard over a blow that has just begun
            if (near > 0 && v < 2 * near) return 0;
            double out = Math.min(v, Math.sqrt(Math.max(0, 1 - sum)));
            if (out < 0.03) return 0;
            at[next] = now;
            volume[next] = out;
            next = (next + 1) % at.length;
            return out;
        }

        public void clear() { Arrays.fill(volume, 0); }
    }

    // ---------------------------------------------------------------- the burning cloud

    /** Angle, rad, at which the cloud fills the view and is as loud as it gets, and below which it is a far cloud in silence. */
    static final double FILLS = 0.3, FAR = 0.06;

    /** By how large the cloud stands in the sky: half width {@code r}, height over the ground {@code top}, {@code dist} away (all blocks). */
    public static double looms(double r, double top, double dist) {
        double angle = 2 * Math.atan(Math.max(r, top / 2) / Math.max(dist, 1));
        return Math.min(1, angle / FILLS) * smooth(FAR, 2.5 * FAR, angle);
    }

    public static double smooth(double from, double to, double x) { return SceneClock.smooth(from, to, x); }
}
