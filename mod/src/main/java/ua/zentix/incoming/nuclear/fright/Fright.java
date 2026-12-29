package ua.zentix.incoming.nuclear.fright;

import net.minecraft.util.Mth;

import java.util.UUID;

/**
 * How one mob meets a nuclear flash, in seconds since it: it throws its arms before its face ({@link #start}), holds them there
 * ({@link #hold}), lowers them over {@link #sink}, and some stay and stare at the ball ({@link #stare}) before they run
 * ({@link #run}). Everything follows from the mob's own number and the detonation's, so the server that stops the mob and every
 * client that draws it agree without a word, and a pause, {@code /tick freeze} or a replay shows the same moment.
 * <p>
 * presentation: the times are chosen by eye after footage of people under a flash (they cover, lower the arm slowly, look, and
 * only then run); nothing here is measured physiology.
 *
 * @param start when it flinches
 * @param hold  how long the arms stay up
 * @param stare how long it then stands and looks at the ball; 0: it runs while the arms still sink
 * @param side  which side it turns aside to, −1 or 1
 * @param turn  how far from the ball it turns, rad: more than square, so that a crowd turns its backs to one light and not its faces to each other
 * @param bow   how far the head goes down, rad
 * @param voice 0…1, for what is drawn by lot (who gasps, whose voice)
 */
public record Fright(double start, double hold, double stare, int side, double turn, double bow, double voice) {
    /** Earliest and latest start; the brief's bound for a mob near a player is 0.6 s. */
    public static final double FIRST = 0.1, LAST = 0.55;
    static final double HOLD_MIN = 1.2, HOLD_MAX = 3;
    /** The arms go up in this time and sink in this one; one who stares lowers them slowly, looking. */
    public static final double RAISE = 0.2, SINK = 1, SINK_STARING = 2;
    /** One in the open throws its arms up so long before the wave is there, s. */
    public static final double SEES = 0.35;
    /** Share of those who stand and stare: they do not understand yet, and that says more than ten who run at once. */
    static final double STARERS = 0.3;
    static final double STARE_MIN = 1.5, STARE_MAX = 3.5;
    /** Without a stare it starts to run this long after the arms begin to sink. */
    static final double GO_MIN = 0.15, GO_MAX = 0.6;

    public static Fright of(UUID body, int detonation) {
        long s = body.getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ body.getMostSignificantBits() ^ detonation * 0xC2B2AE3D27D4EB4FL;
        double[] u = new double[8];
        for (int i = 0; i < u.length; i++) {
            // splitmix64
            s += 0x9E3779B97F4A7C15L;
            long z = s;
            z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
            z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
            u[i] = ((z ^ z >>> 31) >>> 11) * 0x1.0p-53;
        }
        double stare = u[2] < STARERS ? Mth.lerp(u[3], STARE_MIN, STARE_MAX) : 0;
        return new Fright(Mth.lerp(u[0], FIRST, LAST), Mth.lerp(u[1], HOLD_MIN, HOLD_MAX), stare, u[4] < 0.5 ? -1 : 1,
                Math.toRadians(Mth.lerp(u[5], 105, 155)), Math.toRadians(Mth.lerp(u[6], 14, 32)), u[7]);
    }

    /** The same, begun no earlier than {@code at}: the server came to this mob only then. */
    public Fright from(double at) {
        return at <= start ? this : new Fright(at, hold, stare, side, turn, bow, voice);
    }

    /** When it leaves its place. */
    public double run() {
        return start + hold + (stare > 0 ? sink() + stare : Mth.lerp(voice, GO_MIN, GO_MAX));
    }

    /** When it could leave its place if it does not stare: the arms begin to sink. */
    double soon() {
        return start + hold + GO_MIN;
    }

    /** When the arms are down. */
    public double end() {
        return start + hold + sink();
    }

    /** How long the arms take to sink. */
    double sink() {
        return stare > 0 ? SINK_STARING : SINK;
    }

    /** From when one who stares lets another pull it along: it has looked long enough. */
    double yields() {
        return Math.min(run(), end() + STARE_MIN);
    }

    /** How far the arms are up at {@code t}, 0…1: quickly up, slowly down, still at both ends. */
    public double raised(double t) {
        if (t <= start || t >= end()) return 0;
        if (t < start + RAISE) {
            double x = (t - start) / RAISE;
            // out fast, into place softly
            return 1 - (1 - x) * (1 - x) * (1 - x);
        }
        double x = (t - start - hold) / sink();
        return x <= 0 ? 1 : 1 - x * x * (3 - 2 * x);
    }

    /** The start itself at {@code t}, 0…1: the whole body gives way at once and comes back in part of a second, sharper than the arms. */
    public double flinch(double t) {
        double x = (t - start) / 0.55;
        return x <= 0 || x >= 1 ? 0 : Math.sin(Math.PI * Math.sqrt(x)) * (1 - 0.4 * x);
    }

    /**
     * How far the arms are up against the wave, 0…1: over the head as it comes, down again when it has passed.
     *
     * @param t s since the wave came to it; one in the open sees it come and begins {@link #SEES} before
     */
    public double brace(double t, boolean open) {
        double x = t + (open ? SEES : 0), hold = 1.4 + 1.8 * lot(4);
        if (x <= 0 || x >= RAISE + hold + 1.5) return 0;
        if (x < RAISE) return 1 - (1 - x / RAISE) * (1 - x / RAISE);
        double y = Math.max(0, x - RAISE - hold) / 1.5;
        return 1 - y * y * (3 - 2 * y);
    }

    /** One more lot of this mob, 0…1, for the look of its pose. */
    public double lot(int which) {
        double x = voice * 7919 + which * 0.6180339887498949;
        return x - Math.floor(x);
    }

    /** A startled jerk of an animal's head at {@code t}, 0…1: up at once, back over two thirds of a second. */
    public double jerk(double t) {
        double x = t - start;
        if (x <= 0 || x >= 0.8) return 0;
        return x < 0.1 ? x / 0.1 : (1 - (x - 0.1) / 0.7) * (1 - (x - 0.1) / 0.7);
    }
}
