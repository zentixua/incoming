package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlUtil;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * What the matter may cost the graphics card: the setting gives the bricks and the size of a cell seen from the eye, and a card that
 * falls behind gets larger cells until it keeps up. The flow, its laws and its amounts stay the same, only the cells grow.
 */
final class MatterCost {
    /** Coarsest a slow card makes the cells, times; how it is weighed: over this many measured frames. */
    static final double MOST = 4;
    private static final int WINDOW = 30, RING = 8;

    private final GpuWatch watch = new GpuWatch(GlUtil.getRenderer());
    private final int[] queries = new int[2 * RING];
    private final boolean[] waiting = new boolean[RING], own = new boolean[RING], unseen = new boolean[RING];
    /** Render thread's time between a pair of stamps, ns: while a driver compiles the engine's programs (seconds on a cold cache) the card idles. */
    private final long[] busy = new long[RING];
    private boolean begun;
    private int next, frames;
    private double sum;
    double coarser = CELLS > 0 ? CELLS : 1, last;
    /** Checks: cells this many times the setting's whatever they cost, {@code -Dmatter.cells=1}: what a frame costs with fine ones, and how they look. */
    private static final double CELLS = Double.parseDouble(System.getProperty("matter.cells", "0"));

    private final Surroundings around;

    MatterCost(Surroundings around) { this.around = around; GL15.glGenQueries(queries); }

    /** The angle of a cell in force. */
    float angle() { return (float) (around.settings().angle() * (!around.live() && watch.state() == GpuWatch.State.WATCHING ? 1 : coarser)); }

    /** {@code own}: the player's view, which ends a frame; a camera feed's time belongs to the frame it is drawn for. */
    void begin(boolean own) { read(); begun = !waiting[next]; if (begun) { this.own[next] = own; busy[next] = System.nanoTime(); GL33.glQueryCounter(queries[2 * next], GL33.GL_TIMESTAMP); } }

    /** {@code unseen}: it was a frame of a joiner's past, many steps in one. Its time says nothing of what the matter costs once it is
     * shown, and larger cells would change the height of the clouds; only a stall is watched for. */
    void end(boolean unseen) { if (!begun) return; begun = false; this.unseen[next] = unseen; GL33.glQueryCounter(queries[2 * next + 1], GL33.GL_TIMESTAMP); busy[next] = System.nanoTime() - busy[next]; waiting[next] = true; next = (next + 1) % RING; }

    /** The card stalled for so long that the matter is off for the session. */
    boolean off() { return watch.state() == GpuWatch.State.OFF; }

    /** What stalled the card, for the log. */
    String why() { return "a frame took " + Math.round(watch.cause()) + " ms on the graphics card (" + watch.renderer() + "), near the driver's 2 s reset"; }

    /** Checks: frames of the pass the card has not finished. */
    int queued() { int n = 0; for (int i = 0; i < RING; i++) if (waiting[i] && GL15.glGetQueryObjecti(queries[2 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) n++; return n; }

    private void read() {
        for (int i = 0; i < RING; i++) {
            if (!waiting[i] || GL15.glGetQueryObjecti(queries[2 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            waiting[i] = false; last = (GL33.glGetQueryObjectui64(queries[2 * i + 1], GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjectui64(queries[2 * i], GL15.GL_QUERY_RESULT)) / 1e6;
            double made = busy[i] / 1e6;
            if (watch.sample(card(last, made)) != null) Matter.LOG.warn("[matter] a frame took the graphics card {} ms: {}", Math.round(last), watch.state());
            // a video export is not real time: its frames keep the setting's cells
            if (!watch.watched() || !around.live() || unseen[i] || made > MADE) continue;
            sum += last;
            if (own[i] && ++frames == WINDOW) { coarser = CELLS > 0 ? CELLS : watch.state() == GpuWatch.State.FLOOR ? MOST : next(coarser, sum / WINDOW, around.settings().budget()); frames = 0; sum = 0; }
        }
    }

    /** A frame in which the render thread took longer, ms, made the engine or its programs: it says nothing of what the matter costs. */
    static final double MADE = 50;

    /** What of {@code ms} between the stamps was the card's own stall, when the render thread took {@code made} ms of them. */
    static double card(double ms, double made) { return Math.max(ms - made, 0); }

    /** Cells after a window of frames of {@code ms} against {@code budget}: larger at once, smaller again slowly and only with room to spare. */
    static double next(double coarser, double ms, double budget) {
        return Math.clamp(ms > budget ? coarser * Math.min(Math.sqrt(ms / budget), 1.4) : ms < .6 * budget ? coarser * .96 : coarser, 1, MOST);
    }

    void close() { GL15.glDeleteQueries(queries); }
}
