package ua.zentix.incoming.client.fx.layer;

import java.util.Locale;

/**
 * What the nuclear balls' light on the world costs, by its passes on the card and its work on the processor, second by second: for {@code tools/dev_client.sh probe}, which starts and reads it. Nothing is
 * measured otherwise.
 */
public final class BallTimes {
    private BallTimes() {}

    static final int LAND = 0, SOLIDS = 1, BODIES = 2, CALLS = 3;
    private static final String[] CARD = {"ball", "rays", "filter", "composite", "hand"}, WORK = {"land", "blocks", "bodies", "calls"};
    /** On the card: the ball itself, the shadows' rays, their filter, the frame's copy with the whole composite, the hand. */
    static final GpuTimer BALL = new GpuTimer(), RAYS = new GpuTimer(), SOFT = new GpuTimer(), FRAME = new GpuTimer(), HAND = new GpuTimer();
    private static final GpuTimer[] ALL = {BALL, RAYS, SOFT, FRAME, HAND};
    private static final long[] SUM = new long[WORK.length], MAX = new long[WORK.length];
    private static final StringBuilder LINES = new StringBuilder();
    private static boolean on;
    private static long zero;
    private static int second, frames;
    private static long frame, worst;

    static boolean on() { return on; }

    /** Counts from {@code nanos} ({@link System#nanoTime}) on, by whole seconds. */
    public static void start(long nanos) {
        on = true; zero = nanos; second = (int) ((System.nanoTime() - nanos) / 1_000_000_000L); LINES.setLength(0);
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
        if (now != second) {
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
