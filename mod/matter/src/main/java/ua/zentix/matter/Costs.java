package ua.zentix.matter;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/**
 * What each work of a step takes on this card, so that the frames of a step share its time and not a list: how the works compare depends on the card, the bricks and
 * their levels. The card stamps every work; an answer is read when it is there, nothing waits for one.
 */
final class Costs {
    /** The works of a step in their order: matter with its first direction, the two other directions, what the causes give, the picture's motion, velocity, pressure, averages. */
    static final int MATTER = 0, SECOND = 1, THIRD = 2, GIVE = 3, CARRY = 4, VELOCITY = 5, PRESSURE = 6, AVERAGE = 7;
    /** Not a pass of the solver, but it comes in the step's frames too: the light of a solution in the frame it is first shown, the new bricks and the sources in the first. */
    static final int LIGHT = 8, SOURCES = 9;
    /** The grains by the eye, only while a throwing front is near ({@link Grains}): nothing waits for its first sample. */
    static final int GRAINS = 10, KINDS = 11;
    /** How they compare before the card has answered for each (est.). */
    private static final double[] GUESS = {.14, .11, .11, .1, .16, .15, .17, .06, .2, .05, .03};
    /** A sample moves the value by this share of it, up or down: so it finds the middle one, and another program's turn on the card, however long, counts as one sample. The first ones move it
     * more: a program compiled meanwhile may be a hundred times the usual. */
    static final double PACE = .05;
    private static final int RING = 64;

    private final double[] ms = new double[KINDS];
    private final int[] queries = new int[2 * RING], kinds = new int[RING];
    private int next, oldest, open = -1;
    private final int[] samples = new int[KINDS]; private int missing = KINDS - 1;

    /** Makes the stamps; needs the graphics context. */
    void open() { GL15C.glGenQueries(queries); }

    /** How the works compare before any was measured. */
    static double guess(int kind) { return GUESS[kind]; }

    /** Share of a work, in units that all of {@link #KINDS} have in common. */
    double of(int kind) {
        if (missing > 0) return GUESS[kind]; if (samples[kind] > 0) return ms[kind];
        double guessed = 0, took = 0; for (int k = 0; k < KINDS; k++) if (samples[k] > 0) { guessed += GUESS[k]; took += ms[k]; }
        return GUESS[kind] * took / guessed;       // a guess among measured ones is told in this card's ms
    }

    /** A work took {@code sample} ms. */
    void sample(int kind, double sample) {
        sample = Math.max(sample, 1e-4);
        int n = samples[kind]++; double pace = Math.max(PACE, 1. / (n + 1));
        if (n == 0) { ms[kind] = sample; if (kind != GRAINS) missing--; } else ms[kind] *= sample > ms[kind] ? 1 + pace : 1 - pace;
    }

    private double worked;
    /** What the works begun since the last call usually take, ms; NaN: not all are measured yet. */
    double worked() { double w = missing > 0 ? Double.NaN : worked; worked = 0; return w; }

    /** The lab's: hears of every work in place of the card's stamps, whose time a card done in software does not have; null: the stamps. */
    java.util.function.IntConsumer reckons;

    /** The work begins; with no stamp free it goes unmeasured. */
    void begin(int kind) {
        if (reckons != null) { reckons.accept(kind); return; }
        read(); worked += ms[kind]; if (next - oldest == RING) { open = -1; return; }
        open = next % RING; kinds[open] = kind; GL33C.glQueryCounter(queries[2 * open], GL33C.GL_TIMESTAMP);
    }

    void end() { if (open < 0) return; GL33C.glQueryCounter(queries[2 * open + 1], GL33C.GL_TIMESTAMP); open = -1; next++; }

    private void read() {
        for (; oldest < next; oldest++) {
            int i = oldest % RING; if (GL15C.glGetQueryObjecti(queries[2 * i + 1], GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) return;
            sample(kinds[i], (GL33C.glGetQueryObjectui64(queries[2 * i + 1], GL15C.GL_QUERY_RESULT) - GL33C.glGetQueryObjectui64(queries[2 * i], GL15C.GL_QUERY_RESULT)) / 1e6);
        }
    }

    /** For the log: ms of each work, or that they are still guessed. */
    @Override public String toString() {
        if (missing > 0) return "not measured";
        StringBuilder b = new StringBuilder(); for (double v : ms) b.append(b.isEmpty() ? "" : "/").append(String.format(java.util.Locale.ROOT, "%.2f", v)); return b.toString();
    }

    void close() { GL15C.glDeleteQueries(queries); }
}
