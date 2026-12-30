package ua.zentix.incoming.client;

import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * What background jobs have made for the render thread. A job still at work when all is dropped, for its world was left, adds nothing: nobody comes for it any more, and it would hold that world with
 * all its chunks until the next strike.
 */
final class Finished<T> {
    private final ConcurrentLinkedQueue<T> queue = new ConcurrentLinkedQueue<>();
    private volatile int dropped;

    /** For {@link #add}, asked as the job begins. Render thread. */
    int begin() {
        return dropped;
    }

    /** Any thread. */
    void add(int begun, T made) {
        queue.add(made);
        // dropped before it was in, or while it was put in
        if (begun != dropped) queue.remove(made);
    }

    @Nullable
    T poll() {
        return queue.poll();
    }

    void drop() {
        dropped++;
        queue.clear();
    }

    boolean isEmpty() {
        return queue.isEmpty();
    }
}
