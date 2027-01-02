package ua.zentix.destruction.client;

import java.util.function.LongSupplier;

/**
 * Seconds of the game as the player lives them, however few frames he has; it stands while the game is paused. Waits and ways back are differences of it: a sum of frame steps,
 * which a long frame has cut, makes a second ten on a slow machine. Render thread.
 */
final class Clock {
    private final LongSupplier nanos;
    private long last;
    private double time;
    private boolean paused;

    Clock(LongSupplier nanos) {
        this.nanos = nanos;
        last = nanos.getAsLong();
    }

    /** A frame begins; seconds since the last one, 0 in a pause. */
    float frame(boolean paused) {
        long now = nanos.getAsLong();
        double by = paused ? 0 : Math.max(0, (now - last) / 1e9);
        last = now;
        this.paused = paused;
        time += by;
        return (float) by;
    }

    /** When this frame began: one answer for all that is drawn in it. */
    double time() {
        return time;
    }

    /** This moment: what begins between two frames is not as old as the frame before it was long. */
    double now() {
        return paused ? time : time + Math.max(0, (nanos.getAsLong() - last) / 1e9);
    }
}
