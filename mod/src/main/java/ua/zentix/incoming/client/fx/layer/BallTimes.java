package ua.zentix.incoming.client.fx.layer;

import java.util.Locale;

/**
 * What the nuclear balls' light on the world costs, by its passes on the card and its work on the processor, second by second: for {@code tools/dev_client.sh probe}, which starts and reads it. Nothing is
 * measured otherwise.
 */
public final class BallTimes {
    private BallTimes() {}

    /** What {@code tools/dev_client.sh variants} leaves out or does otherwise, to find what a part really costs: the shipped way; then all four rays of a texel every frame, as it was before, and on top of it each of the others. OPEN is the shipped way with all air outdoors; EVERY_PIXEL with the light worked out for each pixel of the frame, not at half resolution ({@link BallHalf}); NO_METER with the last answer of the light meter kept ({@link BallMeter}); EACH and RESTED, for pictures, are as at 60 frames a second however slow these come: a ray of every texel every frame, and with squares resting; CARRIED with all of them resting always: what is left is what no fewer rays save. */
    public enum Way { SHIPPED, AT_ONCE, NO_RAYS, ONE_STEP, NO_MEAN, BODIES_KEPT, NO_FILTER, NO_READING, OFF, OPEN, EVERY_PIXEL, NO_METER, EACH, RESTED, CARRIED }

    /** Set by the dev client alone. */
    public static volatile Way way = Way.SHIPPED;

    static final int LAND = 0, SOLIDS = 1, BODIES = 2, CALLS = 3, AIR = 4;
    private static final String[] CARD = {"ball", "rays", "filter", "half", "copy", "meter", "composite", "hand"}, WORK = {"land", "blocks", "bodies", "calls", "air"};
    /** On the card: the ball itself, the shadows' rays, their filter, the light at half resolution, the frame's copy, the light meter, the light laid over the frame, the hand. A piece ends when the card has done all asked before it: one
     * beside which the card waits for the processor, or finishes what was asked earlier, holds that too. */
    static final GpuTimer BALL = new GpuTimer(), RAYS = new GpuTimer(), SOFT = new GpuTimer(), HALF = new GpuTimer(), COPY = new GpuTimer(), METER = new GpuTimer(), FRAME = new GpuTimer(), HAND = new GpuTimer();
    private static final GpuTimer WHOLE = new GpuTimer();
    private static int whole = -1;
    private static final GpuTimer[] ALL = {BALL, RAYS, SOFT, HALF, COPY, METER, FRAME, HAND};
    private static final long[] SUM = new long[WORK.length], MAX = new long[WORK.length];
    private static final StringBuilder LINES = new StringBuilder();
    private static boolean on;
    /** Counted from {@link #clear} to {@link #means}, not by seconds. */
    private static boolean held;
    private static long zero;
    private static int second, frames;
    private static long frame, worst;

    static boolean on() { return on; }

    /** The whole frame on the card, from its first call to its last. */
    public static void whole(boolean begins) {
        if (!on) return;
        if (begins) whole = WHOLE.begin();
        else { WHOLE.end(whole); whole = -1; }
    }

    /** Forgets what was counted so far. */
    public static void clear() { held = true; for (GpuTimer t : ALL) t.second(); WHOLE.second(); roll(); }

    /** The parts of {@link #means} after the whole frame. */
    public static String[] names() {
        String[] out = java.util.Arrays.copyOf(CARD, CARD.length + WORK.length);
        System.arraycopy(WORK, 0, out, CARD.length, WORK.length);
        return out;
    }

    /** Means since {@link #clear}, ms: the whole frame on the card, its named passes, the named work of the processor. */
    public static double[] means() {
        double[] out = new double[1 + ALL.length + SUM.length];
        WHOLE.second(); out[0] = WHOLE.lastMean;
        for (int i = 0; i < ALL.length; i++) { ALL[i].second(); out[1 + i] = ALL[i].lastMean; }
        for (int i = 0; i < SUM.length; i++) out[1 + ALL.length + i] = SUM[i] / 1e6 / Math.max(frames, 1);
        roll();
        return out;
    }

    /** Counts from {@code nanos} ({@link System#nanoTime}) on, by whole seconds. */
    public static void start(long nanos) {
        on = true; held = false; zero = nanos; second = (int) ((System.nanoTime() - nanos) / 1_000_000_000L); LINES.setLength(0);
        roll();
    }

    /** The table; measuring ends. */
    public static String stop() {
        on = false;
        if (LINES.isEmpty()) return "";
        StringBuilder s = new StringBuilder("the balls' light: card, ms a frame (longest); processor, ms a frame (longest), and the longest frame's sum\n second");
        for (String c : CARD) s.append(String.format(Locale.ROOT, " %15s", c));
        s.append("  |");
        for (String w : WORK) s.append(String.format(Locale.ROOT, " %13s", w));
        return s.append("    sum\n").append(LINES).toString();
    }

    /** A frame of the player begins. */
    static void frame() {
        if (!on) return;
        worst = Math.max(worst, frame);
        frame = 0;
        int now = (int) ((System.nanoTime() - zero) / 1_000_000_000L);
        if (now != second && !held) {
            for (GpuTimer t : ALL) t.second();
            LINES.append(String.format(Locale.ROOT, " %3d-%-3d", second, second + 1));
            for (GpuTimer t : ALL) LINES.append(String.format(Locale.ROOT, "  %5.2f (%5.2f)", t.lastMean, t.lastMax));
            LINES.append("  |");
            for (int i = 0; i < SUM.length; i++) LINES.append(String.format(Locale.ROOT, " %5.2f (%4.1f)", SUM[i] / 1e6 / Math.max(frames, 1), MAX[i] / 1e6));
            LINES.append(String.format(Locale.ROOT, " %5.1f%n", worst / 1e6));
            second = now;
            roll();
        }
        frames++;
    }

    private static void roll() {
        java.util.Arrays.fill(SUM, 0); java.util.Arrays.fill(MAX, 0);
        frames = 0; frame = worst = 0;
    }

    static long now() { return on ? System.nanoTime() : 0; }

    /** Work {@code part} took since {@code from} ({@link #now}). */
    static void took(int part, long from) {
        if (!on || from == 0) return;
        long n = System.nanoTime() - from;
        SUM[part] += n; MAX[part] = Math.max(MAX[part], n); frame += n;
    }
}
