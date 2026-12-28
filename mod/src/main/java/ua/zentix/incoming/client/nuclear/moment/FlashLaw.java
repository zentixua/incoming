package ua.zentix.incoming.client.nuclear.moment;

import java.util.Arrays;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/**
 * How loud the sounds of a flash's scene are (presentation, not physical), without Minecraft. When they come and go is {@link SceneClock}'s; here is what one weight of it does to
 * the world's sound, how the blow makes way for the wave, and the roar by the burning cloud's size in the sky, its rise and heat. The recordings hold the levels against each other
 * ({@code tools/build_sounds.py}, section scene); 1 here is as loud as they are.
 */
public final class FlashLaw {
    private FlashLaw() {}

    // ---------------------------------------------------------------- what the world is heard with

    /** Whole deafness from the flash, dB: of everything, and of the highs besides. A cry near by still comes through, dull and far. */
    static final double DEEP = 18, DEEP_HIGHS = 42;
    /** Whole hush before the wave, dB: the same two. The world stays, muffled and far: gone altogether it would sound switched off. */
    static final double HUSHED = 7, HUSHED_HIGHS = 24;

    /** Volume left of the world, exactly 1 without either. As hearing returns the mids come first, the highs after them. */
    public static float gain(double cutOff, double hush) { return left(DEEP * Math.pow(cutOff, 1.4) + HUSHED * hush); }

    /** Highs left of it besides. */
    public static float highs(double cutOff, double hush) { return left(DEEP_HIGHS * Math.pow(cutOff, .8) + HUSHED_HIGHS * hush); }

    private static float left(double db) { return db <= 0 ? 1 : (float) Math.pow(10, -db / 20); }

    // ---------------------------------------------------------------- the ring

    /** Tone of the recording, Hz ({@code nuke.tinnitus}, which drifts by itself), and where it slides down from. */
    static final double RECORDED = 4750, RING_FROM = 5300;

    /** The ring {@code t} s after the flash, 0..1: it comes up as the blow dies. */
    public static double ring(double t) { return .3 * smooth(.3, .9, t) + .7 * smooth(.8, 2.4, t); }

    /** Playing speed of its recording. */
    public static float ringPitch(double t) { return (float) (1 + (RING_FROM / RECORDED - 1) * Math.exp(-Math.max(0, t - .4) / .65)); }

    /** The hum left to stopped ears {@code t} s after the flash, 0..1: out of the blow's own lows. */
    public static double hum(double t) { return smooth(.4, 2, t); }

    // ---------------------------------------------------------------- the blow at the flash

    /** Strength of a flash's blow, 0..1. {@code power}: of the scene; {@code felt}: of this flash's own light; {@code alone}: no flash's scene goes on already. */
    public static double blow(double power, double felt, boolean alone) {
        return alone ? power : SceneClock.EXPECTED * smooth(SceneClock.FELT, SceneClock.WHOLE, felt);
    }

    /**
     * Share of the blow when the real wave comes {@code wave} s after the flash. Both would be one blow near the burst: under half a second
     * only the wave strikes, at a second the flash is the lesser blow before it, from five seconds on they are two events.
     */
    public static double before(double wave) {
        if (!(wave < 5)) return 1;
        return smooth(.2, .6, wave) * Math.pow(10, -5 * (1 - smooth(1, 5, wave)) / 20);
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
    static final double FILLS = 0.45, FAR = 0.06;

    /** By how large the cloud stands in the sky: half width {@code r}, height over the ground {@code top}, {@code dist} away (all blocks). */
    public static double looms(double r, double top, double dist) {
        double angle = 2 * Math.atan(Math.max(r, top / 2) / Math.max(dist, 1));
        return Math.min(1, angle / FILLS) * smooth(FAR, 2.5 * FAR, angle);
    }

    /** By how fast the cloud still rises and how hot it is {@code t} s after the burst, 0..1. */
    public static double burns(double t, double hobM, double yieldKt, boolean surface) {
        if (t <= 0) return 0;
        double from = 10, rolled = MushroomModel.rollUpSeconds(yieldKt, surface);
        double rise = CloudModel.riseSpeed(Math.max(from, t), hobM, yieldKt, surface) / CloudModel.riseSpeed(from, hobM, yieldKt, surface);
        double heat = Math.pow(Math.max(1, t / (2 * rolled)), -0.27);
        return Math.pow(rise * heat, 0.35);
    }

    /** Volume of the roar at its weight {@code w} of a flash of {@code power}: out of the deafness it begins low and grows through the ball's first sight. */
    public static double swell(double w, double power) { return w <= 0 || power <= 0 ? 0 : power * Math.pow(Math.min(1, w / power), 2.6); }

    /** The fire's own unrest {@code t} s after the flash, dB: never still, never in step; the first swell is the clock's alone. */
    public static double unrest(double t, long seed) {
        double a = (seed & 0xFF) / 40.0, b = (seed >>> 8 & 0xFF) / 40.0;
        return smooth(6, 10, t) * (1.3 * Math.sin(2 * Math.PI * t / 9.7 + a) + 1.1 * Math.sin(2 * Math.PI * t / 4.3 + b) - .6);
    }

    /** All clouds together, 0..1: powers add, the ceiling is one near cloud's. */
    public static double roar(double power, double unrestDb) {
        return Math.min(1, 0.76 * Math.sqrt(Math.max(0, power)) * Math.pow(10, unrestDb / 20));
    }

    public static double smooth(double from, double to, double x) { return SceneClock.smooth(from, to, x); }
}
