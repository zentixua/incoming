package ua.zentix.matter;

import java.util.Locale;

/**
 * Watchdog on the graphics card's time of a pass per frame. Windows resets a graphics driver whose work runs past two seconds (TDR), and the
 * game is left showing its last frame while sound plays on (#656: an RX 6600 XT). A pass answers ordinary overload by its own measure over
 * half-second windows; this answers a single frame that is already an order of magnitude past any budget, before it can reach the driver's limit:
 * <ul>
 *     <li>{@link #FLOOR_MS}: the pass drops to its coarsest for the rest of the session;</li>
 *     <li>{@link #OFF_MS}, half the driver's limit: the pass is turned off for the session (one chat line).</li>
 * </ul>
 * A software renderer (llvmpipe in the cloud) has no driver timeout and takes seconds per frame by design, so it is not watched. No world or
 * OpenGL: unit test.
 */
public final class GpuWatch {
    /** A frame of the pass that sends its detail to the floor, ms. */
    public static final double FLOOR_MS = 250;
    /** A frame of the pass that turns it off, ms (half of the 2 s Windows TDR limit). */
    public static final double OFF_MS = 1000;

    /** Watch state: everything allowed, detail held at its floor, pass off. */
    public enum State { WATCHING, FLOOR, OFF }

    private final String renderer;
    private final boolean watched;
    private State state = State.WATCHING;
    /** The frame that caused the last change, ms. */
    private double cause;

    /** Watch on the renderer named {@code renderer} (GL_RENDERER). */
    public GpuWatch(String renderer) {
        this.renderer = renderer == null ? "unknown renderer" : renderer;
        this.watched = !software(renderer);
    }

    /** GL_RENDERER this watch was made for (log lines). */
    public String renderer() {
        return renderer;
    }

    /** CPU rasterizers: Mesa llvmpipe/softpipe, SwiftShader, generic "software" renderers. */
    public static boolean software(String renderer) {
        String r = renderer == null ? "" : renderer.toLowerCase(Locale.ROOT);
        return r.contains("llvmpipe") || r.contains("softpipe") || r.contains("swiftshader") || r.contains("software");
    }

    /** One measured frame of {@code ms} GPU time; the new state when it changed, otherwise null. */
    public State sample(double ms) {
        if (!watched || state == State.OFF || !(ms >= FLOOR_MS)) return null;
        State next = ms >= OFF_MS ? State.OFF : State.FLOOR;
        if (next == state) return null;
        state = next;
        cause = ms;
        return state;
    }

    public State state() {
        return state;
    }

    public boolean watched() {
        return watched;
    }

    /** GPU time of the frame behind the last change, ms. */
    public double cause() {
        return cause;
    }
}
