package ua.zentix.incoming.client.nuclear.drama;

import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/**
 * How loud the dramatic mode's sounds are (presentation, not physical): each from the cause it is tied to. The strike from the light at the
 * eye, the roar from the burning cloud's size in the sky, its rise and heat, the rush from the front's way to the ear. The recordings hold the
 * levels against each other ({@code tools/build_sounds.py}, section drama); 1 here is as loud as they are.
 */
public final class DramaLaw {
    private DramaLaw() {}

    // ---------------------------------------------------------------- the strike at the flash

    /** Light at the eye, cal/cm²: from a burn on bare skin the strike is whole, at the lower one the flash is only a glow on the horizon. */
    static final double BURNS = 2, GLOW = 0.02;

    /** Strike and dullness by the light {@code q} that reaches the eye, cal/cm², 0..1. */
    public static double strike(double q) {
        if (!(q > GLOW)) return 0;
        return Math.pow(Math.min(1, Math.log(q / GLOW) / Math.log(BURNS / GLOW)), 1.3);
    }

    /** Highs left of the strike behind walls, by the share of the light that comes in: outside in sight 1. */
    public static double strikeHighs(double in) {
        return 0.08 + 0.92 * Math.sqrt(Math.clamp(in, 0, 1));
    }

    /** Volume left of it there. */
    public static double strikeWalls(double in) {
        return 0.4 + 0.6 * Math.sqrt(Math.clamp(in, 0, 1));
    }

    /**
     * Share of the strike when the real wave comes {@code wave} s after the flash. Both would be one blow near the burst: under half a second
     * only the wave strikes, at a second the flash is the lesser blow before it, from five seconds on they are two events and both whole.
     */
    public static double before(double wave) {
        if (!(wave < 5)) return 1;
        return DramaRow.smooth(0.2, 0.6, wave) * Math.pow(10, -5 * (1 - DramaRow.smooth(1, 5, wave)) / 20);
    }

    /** Whether the strike still sounds when the wave comes, and must make way for it. */
    public static boolean yields(double wave) {
        return wave < 6;
    }

    /** Loudness of the strike's recording {@code t} s after its start, an upper bound, amplitude. */
    static double fall(double t) {
        return t < 0 ? 0 : t < 1.2 ? 1 : Math.exp(-(t - 1.2) / 1.9);
    }

    /** The strikes together, or the pushes of the waves: a burst in the same moment is no second blow, and those apart never sum above one. */
    public static final class Strikes {
        /** Flashes nearer in time than this, s, are one strike. */
        static final double APART = 2;
        private final double[] at = new double[4], volume = new double[4];
        private double now;
        private int next;

        public void tick() {
            now += 0.05;
        }

        /** Volume for a strike of {@code v} now; 0: none. */
        public double admit(double v) {
            double sum = 0, near = 0;
            for (int i = 0; i < at.length; i++) {
                if (volume[i] <= 0) continue;
                sum += Math.pow(volume[i] * fall(now - at[i]), 2);
                if (now - at[i] < APART) near = Math.max(near, volume[i]);
            }
            // only a far stronger one is heard over a strike that has just begun
            if (near > 0 && v < 2 * near) return 0;
            double out = Math.min(v, Math.sqrt(Math.max(0, 1 - sum)));
            if (out < 0.03) return 0;
            at[next] = now;
            volume[next] = out;
            next = (next + 1) % at.length;
            return out;
        }

        public void clear() {
            java.util.Arrays.fill(volume, 0);
        }
    }

    // ---------------------------------------------------------------- the burning cloud

    /** Angle, rad, at which the cloud fills the view and is as loud as it gets, and below which it is a far cloud in silence. */
    static final double FILLS = 0.9, FAR = 0.06;

    /** By how large the cloud stands in the sky: half width {@code r}, height over the ground {@code top}, {@code dist} away (all blocks). */
    public static double looms(double r, double top, double dist) {
        double angle = 2 * Math.atan(Math.max(r, top / 2) / Math.max(dist, 1));
        return Math.min(1, angle / FILLS) * DramaRow.smooth(FAR, 2.5 * FAR, angle);
    }

    /** The roar is over by then, s of the cloud: twelve times the rolling up of the ball, within bounds of patience. */
    static double over(double yieldKt, boolean surface) {
        return Math.clamp(12 * MushroomModel.rollUpSeconds(yieldKt, surface), 80, 180);
    }

    /** By how fast the cloud still rises and how hot it is {@code t} s after the burst, 0..1. */
    public static double burns(double t, double hobM, double yieldKt, boolean surface) {
        double end = over(yieldKt, surface);
        if (t <= 0 || t >= end) return 0;
        double from = 10, rolled = MushroomModel.rollUpSeconds(yieldKt, surface);
        double rise = CloudModel.riseSpeed(Math.max(from, t), hobM, yieldKt, surface) / CloudModel.riseSpeed(from, hobM, yieldKt, surface);
        double heat = Math.pow(Math.max(1, t / (2 * rolled)), -0.27);
        return Math.pow(rise * heat, 0.35) * (1 - DramaRow.smooth(0.55 * end, end, t));
    }

    /** The fire's own unrest {@code t} s into the roar, dB: never still, never in step, with two great swells. */
    public static double unrest(double t, long seed) {
        double a = (seed & 0xFF) / 40.0, b = (seed >>> 8 & 0xFF) / 40.0;
        double swells = 2.6 * Math.exp(-Math.pow((t - 17) / 2.2, 2)) + 3 * Math.exp(-Math.pow((t - 32) / 2.6, 2));
        return 1.1 * Math.sin(2 * Math.PI * t / 11.7 + a) + 0.8 * Math.sin(2 * Math.PI * t / 6.1 + b) + swells - 1;
    }

    /** All clouds together, 0..1: powers add, the ceiling is one near cloud's. */
    public static double roar(double power, double unrestDb) {
        return Math.min(1, 0.76 * Math.sqrt(Math.max(0, power)) * Math.pow(10, unrestDb / 20));
    }

    // ---------------------------------------------------------------- the wave passing

    /** Strength of the passing air by the wind behind the front, m/s: from a strong wind whole, a breath is not heard. */
    public static double wind(double speed) {
        return speed < 1 ? 0 : Math.min(1, Math.pow(speed / 18, 0.6)) * DramaRow.smooth(1, 2.5, speed);
    }

    /** What the rush is at a moment: volume and share of highs. */
    public record Air(double volume, double highs) {
        static final Air NONE = new Air(0, 0);
    }

    /**
     * Air torn past {@code t} s after the front crossed the ear (before: negative): it comes up in half a second as the nearest point of the front nears,
     * stands while the front passes, loses its highs in a third of a second when the wave closes over, and goes. Then, once the wave's
     * push has died ({@code turn} s), the air is drawn back to the cloud: climbs for two seconds and is gone in one.
     */
    public static Air rush(double t, double turn) {
        if (t < -1.3 || t > turn + 3.2) return Air.NONE;
        double back = t - turn;
        if (back > 0) {
            double up = DramaRow.smooth(0, 2, back);
            return new Air(0.62 * Math.pow(up, 1.4) * (1 - DramaRow.smooth(2.1, 3.1, back)), 0.1 + 0.9 * up * up);
        }
        double up = DramaRow.smooth(-1.3, -0.15, t);
        return new Air(Math.pow(up, 1.6) * (1 - DramaRow.smooth(0.45, 2.2, t)), (0.12 + 0.88 * up * up) * (1 - 0.88 * DramaRow.smooth(0.1, 0.45, t)));
    }

    /** When the air turns back after the front, s: with the wave's under-pressure, not before its push is over. */
    public static double turn(double phase) {
        return Math.clamp(2 * phase, 5.5, 12);
    }
}
