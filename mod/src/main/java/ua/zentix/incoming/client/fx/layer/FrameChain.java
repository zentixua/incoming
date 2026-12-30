package ua.zentix.incoming.client.fx.layer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL32;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A frame cut into pieces that follow each other without a gap, from its first call to its last, each by the card's clock and by the processor's: their sum is the frame, so nothing in it can cost without a
 * name. For {@code tools/ball_gap.sh} and {@code tools/client_bench.sh}, which start and read it; nothing is measured otherwise.
 * <p>
 * A piece's time on the card ends when the card has done all that was asked before its mark. Where the card waits for work, its piece is as long as the processor's: {@link #behind} tells which of the two leads.
 */
public final class FrameChain {
    private FrameChain() {}

    private static final int RING = 8, MARKS = 128;
    private static final int[][] QUERY = new int[RING][];
    private static final long[][] CPU = new long[RING][MARKS];
    private static final String[][] NAME = new String[RING][MARKS];
    private static final int[] COUNT = new int[RING];
    /** Other sums beside the clocks (calls of the driver, bytes): {@link Counter} writes how much there was up to a mark. */
    private static final long[][][] SUMS = new long[RING][MARKS][];
    private static Counter counter = into -> {};
    private static int counted;

    /** Writes sums that only grow. */
    public interface Counter { void at(long[] into); }
    private static final boolean[] ISSUED = new boolean[RING];
    private static boolean on;
    private static int ring, slot = -1;
    /** The card's clock less the processor's, ns. */
    private static long offset;

    /** What a frame gave: when it began, by the processor's clock, its pieces' names and their times on the card and the processor, ns, how far the card was behind at its end, ns, and what each piece added to the sums of the {@link Counter}. */
    public record Frame(long at, String[] names, long[] card, long[] work, long behind, long[][] more) {}

    private static java.util.function.Consumer<Frame> to = f -> {};

    public static void start(java.util.function.Consumer<Frame> frames) { start(frames, 0, into -> {}); }

    /** The same with {@code sums} more numbers a mark. */
    public static void start(java.util.function.Consumer<Frame> frames, int sums, Counter by) {
        counter = by; counted = sums;
        for (long[][] marks : SUMS) for (int i = 0; i < MARKS; i++) marks[i] = new long[sums];
        for (int i = 0; i < RING; i++) if (QUERY[i] == null) { QUERY[i] = new int[MARKS]; GL15.glGenQueries(QUERY[i]); }
        Arrays.fill(ISSUED, false);
        slot = -1; to = frames;
        offset = GL32.glGetInteger64(GL33.GL_TIMESTAMP) - System.nanoTime();
        on = true;
    }

    public static void stop() { on = false; slot = -1; to = f -> {}; }

    /** The frame's first call. */
    public static void begin() {
        if (!on) return;
        read();
        // the card is eight frames behind: this one goes unmeasured rather than waited for
        if (ISSUED[ring]) return;
        slot = ring; COUNT[slot] = 0;
        mark("");
    }

    /** What was asked since the last mark is {@code name}'s. */
    public static void mark(String name) {
        if (slot < 0 || COUNT[slot] == MARKS) return;
        int i = COUNT[slot]++;
        NAME[slot][i] = name; CPU[slot][i] = System.nanoTime(); counter.at(SUMS[slot][i]);
        GL33.glQueryCounter(QUERY[slot][i], GL33.GL_TIMESTAMP);
    }

    /** The frame's last call. */
    public static void end() {
        if (slot < 0) return;
        mark("rest");
        ISSUED[slot] = true; ring = (slot + 1) % RING; slot = -1;
    }

    private static void read() {
        for (int k = 0; k < RING; k++) {
            int i = (ring + k) % RING, n = COUNT[i];
            if (!ISSUED[i]) continue;
            if (GL15.glGetQueryObjecti(QUERY[i][n - 1], GL15.GL_QUERY_RESULT_AVAILABLE) == GL11.GL_FALSE) return;
            long[] card = new long[n];
            for (int m = 0; m < n; m++) card[m] = GL33.glGetQueryObjecti64(QUERY[i][m], GL15.GL_QUERY_RESULT);
            long behind = card[n - 1] - offset - CPU[i][n - 1];
            long[] on = new long[n - 1], work = new long[n - 1];
            long[][] more = new long[n - 1][counted];
            for (int m = 1; m < n; m++) for (int c = 0; c < counted; c++) more[m - 1][c] = SUMS[i][m][c] - SUMS[i][m - 1][c];
            for (int m = 1; m < n; m++) { on[m - 1] = Math.max(0, card[m] - card[m - 1]); work[m - 1] = CPU[i][m] - CPU[i][m - 1]; }
            ISSUED[i] = false;
            to.accept(new Frame(CPU[i][0], Arrays.copyOfRange(NAME[i], 1, n), on, work, behind, more));
        }
    }

    /** Sums of pieces by name, in the frame's order: card and processor, ns. */
    public static void sum(Map<String, long[]> into, Frame f) {
        for (int i = 0; i < f.names.length; i++) { long[] s = into.computeIfAbsent(f.names[i], n -> new long[2]); s[0] += f.card[i]; s[1] += f.work[i]; }
    }

    public static Map<String, long[]> sums() { return new LinkedHashMap<>(); }
}
