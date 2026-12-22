package ua.zentix.incoming.client.matter;

import com.mojang.blaze3d.platform.GlUtil;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.layer.GpuWatch;
import ua.zentix.incoming.compat.FlashbackReplay;

/**
 * What the matter may cost the graphics card: the setting gives the bricks and the size of a cell seen from the eye, and a card that
 * falls behind gets larger cells until it keeps up. The flow, its laws and its amounts stay the same, only the cells grow.
 */
final class MatterCost {
    /** Of a setting: bricks, how few of them in use let the cells be finer ({@link MatterEngine.Law#few}), the largest angle of a cell, rad, and GPU time of a frame it aims to stay in, ms. */
    record Level(int bricks, int few, float angle, double budget) {
        static Level now() {
            return switch (IncomingConfig.CLIENT.effectsQuality.get()) {
                case OFF, LOW -> new Level(320, 64, .018f, 4);
                case MEDIUM -> new Level(448, 102, .011f, 7);
                case HIGH -> new Level(640, 205, .008f, 12);
            };
        }
    }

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
    double coarser = 1, last;

    MatterCost() { GL15.glGenQueries(queries); }

    /** The angle of a cell in force. */
    float angle(Level level) { return (float) (level.angle() * (FlashbackReplay.exporting() && watch.state() == GpuWatch.State.WATCHING ? 1 : coarser)); }

    /** {@code own}: the player's view, which ends a frame; a camera feed's time belongs to the frame it is drawn for. */
    void begin(boolean own) { read(); begun = !waiting[next]; if (begun) { this.own[next] = own; busy[next] = System.nanoTime(); GL33.glQueryCounter(queries[2 * next], GL33.GL_TIMESTAMP); } }

    /** {@code unseen}: it was a frame of a joiner's past, many steps in one. Its time says nothing of what the matter costs once it is
     * shown, and larger cells would change the height of the clouds; only a stall is watched for. */
    void end(boolean unseen) { if (!begun) return; begun = false; this.unseen[next] = unseen; GL33.glQueryCounter(queries[2 * next + 1], GL33.GL_TIMESTAMP); busy[next] = System.nanoTime() - busy[next]; waiting[next] = true; next = (next + 1) % RING; }

    /** The card stalled for so long that the matter is off for the session. */
    boolean off() { return watch.state() == GpuWatch.State.OFF; }

    /** What stalled the card, for the log. */
    String why() { return "a frame took " + Math.round(watch.cause()) + " ms on the graphics card (" + watch.renderer() + "), near the driver's 2 s reset"; }

    private void read() {
        for (int i = 0; i < RING; i++) {
            if (!waiting[i] || GL15.glGetQueryObjecti(queries[2 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            waiting[i] = false; last = (GL33.glGetQueryObjectui64(queries[2 * i + 1], GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjectui64(queries[2 * i], GL15.GL_QUERY_RESULT)) / 1e6;
            double made = busy[i] / 1e6;
            if (watch.sample(card(last, made)) != null) Incoming.LOG.warn("[matter] a frame took the graphics card {} ms: {}", Math.round(last), watch.state());
            // a video export is not real time: its frames keep the setting's cells
            if (!watch.watched() || FlashbackReplay.exporting() || unseen[i] || made > MADE) continue;
            sum += last;
            if (own[i] && ++frames == WINDOW) { coarser = watch.state() == GpuWatch.State.FLOOR ? MOST : next(coarser, sum / WINDOW, Level.now().budget()); frames = 0; sum = 0; }
        }
    }

    /** A frame in which the render thread took longer, ms, made the engine or its programs: it says nothing of what the matter costs. */
    static final double MADE = 50;

    /** What of {@code ms} between the stamps was the card's own stall, when the render thread took {@code made} ms of them (as {@code PallPass.SUBMIT}). */
    static double card(double ms, double made) { return Math.max(ms - made, 0); }

    /** Cells after a window of frames of {@code ms} against {@code budget}: larger at once, smaller again slowly and only with room to spare. */
    static double next(double coarser, double ms, double budget) {
        return Math.clamp(ms > budget ? coarser * Math.min(Math.sqrt(ms / budget), 1.4) : ms < .6 * budget ? coarser * .96 : coarser, 1, MOST);
    }

    void close() { GL15.glDeleteQueries(queries); }
}
