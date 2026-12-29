package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlUtil;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * What the matter may cost the graphics card: the setting gives the bricks and the size of a cell seen from the eye, and a card that
 * falls behind gets larger cells until it keeps up. The flow, its laws and its amounts stay the same, only the cells grow.
 */
final class MatterCost {
    /** Coarsest a slow card makes the cells, times; how it is weighed: over this many measured frames ({@link #weighs}). */
    static final double MOST = 4;
    private static final int WINDOW = 30, RING = 8;

    /**
     * The frames weighed and their time, ms, at which they are enough all the same: thirty frames are a quarter of a second at 120 a second and one and a half at 20, so where the card needed relief most it came
last, and a great burst ran at 20 for its first four seconds, each slow frame putting off the cure. Eight of them were still two seconds where a megaton's took 230 ms each.
     */
    private static final int LEAST = 3;
    private static final double WAITS = 400;

    /** Whether {@code frames} measured ones that took {@code ms} together are enough to weigh the cells by. */
    static boolean weighs(int frames, double ms) { return frames >= WINDOW || frames >= LEAST && ms >= WAITS; }

    private final GpuWatch watch = new GpuWatch(GlUtil.getRenderer());
    private final int[] queries = new int[3 * RING];
    private final boolean[] waiting = new boolean[RING], own = new boolean[RING], unseen = new boolean[RING], parted = new boolean[RING];
    /** Render thread's time between a pair of stamps, ns: while a driver compiles the engine's programs (seconds on a cold cache) the card idles. */
    private final long[] busy = new long[RING];
    private boolean begun;
    private int next, frames;
    private double sum, steps, lengths;
    private long lastOwn;
    private final double[] length = new double[RING], works = new double[RING];
    double coarser = CELLS > 0 ? CELLS : 1, last;
    /** How much coarser than all other matter's the cells of what gives way are for its time on the card ({@link Matter.Event#aside}); its share of the bricks, and how much larger its cells can still get. */
    double aside = 1; double asides, spare = MOST;
    /** Of the last measured frame, ms, without what the card waited for the render thread. */
    double alone;
    /** Checks: cells this many times the setting's whatever they cost, {@code -Dmatter.cells=1}: what a frame costs with fine ones, and how they look. */
    private static final double CELLS = Double.parseDouble(System.getProperty("matter.cells", "0"));

    private final Surroundings around;
    /** What gives way has taken the larger cells on itself. */
    void hand() { if (CELLS <= 0) coarser = 1; }

    MatterCost(Surroundings around) { this.around = around; GL15.glGenQueries(queries); }

    /** The angle of a cell in force. */
    float angle() { return (float) (around.settings().angle() * (!around.live() && watch.state() == GpuWatch.State.WATCHING && CELLS <= 0 ? 1 : coarser)); }

    /** {@code own}: the player's view, which ends a frame; a camera feed's time belongs to the frame it is drawn for. */
    void begin(boolean own) { read(); begun = !waiting[next]; if (begun) { this.own[next] = own; length[next] = 0; if (own) { long now = System.nanoTime(); length[next] = Math.min((now - lastOwn) / 1e6, PAUSE); lastOwn = now; } parted[next] = false; busy[next] = System.nanoTime(); GL33.glQueryCounter(queries[3 * next], GL33.GL_TIMESTAMP); } }

    /**
     * The frame's share of a step and the light of a solution are done, what follows is the picture. {@code works}: what its works usually take on the card, ms; NaN: not known. Between the
     * stamps the card also waits for the thread that prepares the step, the longer the fewer frames there are, and that is no cost of the cells.
     */
    void picture(double works) { if (begun) { parted[next] = true; this.works[next] = works; GL33.glQueryCounter(queries[3 * next + 2], GL33.GL_TIMESTAMP); } }

    /** {@code unseen}: it was a frame of a joiner's past, many steps in one. Its time says nothing of what the matter costs once it is
     * shown, and larger cells would change the height of the clouds; only a stall is watched for. */
    void end(boolean unseen) { if (!begun) return; begun = false; this.unseen[next] = unseen; GL33.glQueryCounter(queries[3 * next + 1], GL33.GL_TIMESTAMP); busy[next] = System.nanoTime() - busy[next]; waiting[next] = true; next = (next + 1) % RING; }

    /** After a stall the matter begins again: in its coarsest cells until the card was calm for long. What was asked before is not listened to. */
    void back() { watch.back(); java.util.Arrays.fill(waiting, false); begun = false; frames = 0; sum = steps = lengths = 0; last = alone = 0; if (CELLS <= 0) coarser = MOST; aside = 1; }

    /** The card stalled for so long that the matter is off. */
    boolean off() { return watch.state() == GpuWatch.State.OFF; }

    /** What stalled the card, for the log. */
    String why() { return "a frame took " + Math.round(watch.cause()) + " ms on the graphics card (" + watch.renderer() + "), near the driver's 2 s reset"; }

    /** Checks: frames of the pass the card has not finished. */
    int queued() { int n = 0; for (int i = 0; i < RING; i++) if (waiting[i] && GL15.glGetQueryObjecti(queries[3 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) n++; return n; }

    void read() {
        for (int i = 0; i < RING; i++) {
            if (!waiting[i] || GL15.glGetQueryObjecti(queries[3 * i + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            waiting[i] = false; long from = GL33.glGetQueryObjectui64(queries[3 * i], GL15.GL_QUERY_RESULT), to = GL33.glGetQueryObjectui64(queries[3 * i + 1], GL15.GL_QUERY_RESULT); last = (to - from) / 1e6;
            double step = parted[i] ? (GL33.glGetQueryObjectui64(queries[3 * i + 2], GL15.GL_QUERY_RESULT) - from) / 1e6 : last;
            double made = busy[i] / 1e6, own_ = parted[i] ? steps(step, works[i], made) : step, all = last - (step - own_); step = own_;
            double stall = alone = card(last, made);       // where no frame is drawn another game may have the card; a video export sees no detail come back in its midst
            if (!(unseen[i] && !own[i]) && (around.live() || stall >= GpuWatch.FLOOR_MS) && watch.sample(stall) != null) Matter.LOG.warn("[matter] {} ms of the graphics card in a frame: {}", Math.round(last), watch.state());
            // a video export is not real time: its frames keep the setting's cells
            if (!watch.watched() || !around.live() || unseen[i] || made > MADE) continue;
            sum += all; steps += step; lengths += length[i];
            if (own[i]) frames++; if (own[i] && weighs(frames, lengths)) { weigh(sum / frames, steps / frames, lengths / frames); frames = 0; sum = steps = lengths = 0; }
        }
    }

    /** A frame in which the render thread took longer, ms, made the engine or its programs: it says nothing of what the matter costs. */
    static final double MADE = 50;

    /**
     * What a frame's steps took of the card, {@code ms} between their stamps: without what it may have waited for the render thread, busy for {@code made} ms, but no less than its {@code works} usually take.
     * These alone would not do: they learn slowly, and dust that comes up ten times as dear would go unanswered for seconds.
     */
    static double steps(double ms, double works, double made) { return works < ms ? Math.max(works, ms - made) : ms; }

    /** What of {@code ms} between the stamps was the card's own stall, when the render thread took {@code made} ms of them. */
    static double card(double ms, double made) { return Math.max(ms - made, 0); }

    /** What the steps may always take of the budget, however dear the picture is. */
    private static final double STEPS = .6;
    /** Budgets the steps may take of a long frame, times. A house's at 30 frames a second take 7.2 ms of 33: a fifth of the card as at 120, but over the whole of a budget of 7. */
    private static final double SLOWEST = 1.5;
    /** Cells grow by no more than so many times at once, and where a frame takes over {@link #CRAWLS} ms by so many: there the next window is far off. */
    private static final double GROWS = 1.4, LEAPS = 2, CRAWLS = 66;
    /** The frame a budget is meant for, ms, and the longest that tells how fast the game runs: a longer one is a pause. */
    private static final double SIXTY = 1000 / 60., PAUSE = 100;

    /**
     * Cells after a window of frames of {@code ms}, of them {@code step} for the steps and the light, against {@code budget}: larger at once, smaller again slowly and only with room
     * to spare. Larger cells make the steps cheaper, for there are fewer bricks. The picture goes by the pixels: with cells four times as large its rays read a cloud an eighth to a
     * fifth less close by, about the same far off ({@code run.sh check count=1}). So the steps answer for what is theirs: held against the whole frame, a house's smoke had cells
     * four times too large for good and gained little by it. There are as many steps a second at any frame rate, so a {@code frame} (ms) of a slow game holds more of them: they count
     * as spread over frames at 60 a second, or a plain cloud had coarse cells for good at 30. One and a half budgets is the most they get of any frame ({@link #SLOWEST}): the card may be what makes the game slow.
     */
    static double next(double coarser, double ms, double step, double frame, double budget) {
        double may = Math.max(budget - (ms - step), STEPS * budget); step *= Math.max(Math.min(SIXTY / frame, 1), may / (SLOWEST * budget));
        return Math.clamp(step > may ? coarser * Math.min(Math.sqrt(step / may), frame > CRAWLS ? LEAPS : GROWS) : step < .85 * may ? coarser * .96 : coarser, 1, MOST);
    }

    private void weigh(double ms, double step, double frame) {
        if (CELLS > 0) return; if (watch.state() == GpuWatch.State.FLOOR) { coarser = MOST; return; }
        double[] to = next(coarser, aside, asides, spare, ms, step, frame, around.settings().budget()); coarser = to[0]; aside = to[1];
    }

    /**
     * The same where a share {@code asides} of the bricks is of matter that gives way: its cells, {@code aside} times coarser than the others' and {@code spare} times at most, grow first and
     * come back last. Forty rockets' trails took the card's time, and the smoke of their strikes, which had bricks enough, was twice as coarse for it. The steps' cost goes by the bricks:
     * where the others' part is over the budget by itself they do not wait for that, or a strike under one thin trail stood too dear for seconds.
     */
    static double[] next(double coarser, double aside, double asides, double spare, double ms, double step, double frame, double budget) {
        double own = next(aside, ms, step, frame, budget), all = next(coarser, ms, step, frame, budget), most = Math.clamp(spare, 1, MOST);
        if (asides <= 0) return new double[] {all, Math.max(aside * .96, 1)};
        if (all < coarser) return new double[] {all, aside};
        double theirs = next(coarser, ms - asides * step, (1 - asides) * step, frame, budget);
        return new double[] {theirs > coarser ? theirs : aside >= most ? all : coarser, Math.min(own, most)};
    }

    void close() { GL15.glDeleteQueries(queries); }
}
