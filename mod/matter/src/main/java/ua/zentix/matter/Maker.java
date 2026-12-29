package ua.zentix.matter;

import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;

import java.util.function.BooleanSupplier;

/**
 * A thread that makes programs in a context of its own, which shares them with the game's: what the driver holds is this thread, never a frame. The context comes with a window nobody sees, for GLFW has no other.
 */
final class Maker implements Runnable {
    private static final int[] SAME = {GLFW.GLFW_CLIENT_API, GLFW.GLFW_CONTEXT_CREATION_API, GLFW.GLFW_CONTEXT_VERSION_MAJOR, GLFW.GLFW_CONTEXT_VERSION_MINOR, GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_FORWARD_COMPAT,
            GLFW.GLFW_CONTEXT_NO_ERROR, GLFW.GLFW_CONTEXT_ROBUSTNESS};       // contexts that differ in these share nothing
    /** Between two turns, ms; how long the end of the game waits for a call under way. */
    private static final long PAUSE = 5, LAST = 10_000;

    private final long window; private final BooleanSupplier turn; private final Thread thread;
    private volatile boolean stop, over; private boolean done; private @Nullable Throwable refused;

    private Maker(long window, BooleanSupplier turn) { this.window = window; this.turn = turn; thread = new Thread(this, "matter programs"); thread.setDaemon(true); thread.setPriority(Thread.NORM_PRIORITY - 1); }

    /** Begins with {@code turn} after {@code turn}, until one says that all is done. On the game's thread, its context current; null: there can be no second context here. */
    static @Nullable Maker begin(BooleanSupplier turn) {
        long game = Minecraft.getInstance().getWindow().getWindow(); GLFW.glfwDefaultWindowHints();
        for (int a : SAME) GLFW.glfwWindowHint(a, GLFW.glfwGetWindowAttrib(game, a));
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE); GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        long w = GLFW.glfwCreateWindow(16, 16, "", 0, game); GLFW.glfwDefaultWindowHints();
        if (w == 0) { Matter.LOG.warn("[matter] no second context for the programs: they are made in the client's ticks"); return null; }
        Maker m = new Maker(w, turn); m.thread.start(); return m;
    }

    @Override public void run() {
        try {
            try { GLFW.glfwMakeContextCurrent(window); GL.createCapabilities(); } catch (IllegalStateException x) { Matter.LOG.warn("[matter] the second context is of no use: the programs are made in the client's ticks", x); return; }
            while (!stop && !(done = turn.getAsBoolean())) Thread.sleep(PAUSE);
            GL11C.glFinish();       // from here on the game's context has them whole
        } catch (Throwable x) { refused = x; done = false; } finally { try { GL.setCapabilities(null); GLFW.glfwMakeContextCurrent(0); } finally { over = true; } }
    }

    /** It has ended: {@link #done}, {@link #refused}, or neither where it could not begin. */
    boolean over() { return over; }
    boolean done() { return over && done; }
    @Nullable Throwable refused() { return over ? refused : null; }

    /** Waits until all is done: for frames that may not go on without it, as a film's. */
    void await() { try { thread.join(); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } }

    /** Ends it, done or not, and lets its window go. The game's thread. */
    void close() {
        stop = true; try { thread.join(LAST); } catch (InterruptedException x) { Thread.currentThread().interrupt(); }
        if (!thread.isAlive()) GLFW.glfwDestroyWindow(window);
    }
}
