package ua.zentix.incoming.client.fx.particle;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/**
 * Work on many like things shared between the calling thread and helpers, over before the call returns. The caller works too and takes whatever no helper has begun, so a pool that is
 * busy with chunks costs it nothing but the help; what it waits for at the end is at most one piece begun by each helper.
 */
final class Shares {
    /** Things in a piece: some tens of microseconds, much more than it costs to take one. */
    static final int PIECE = 128;

    private final int n;
    private final IntConsumer work;
    private final AtomicInteger taken = new AtomicInteger(), done = new AtomicInteger();
    private volatile Throwable failed;

    private Shares(int n, IntConsumer work) { this.n = n; this.work = work; }

    /** {@code work} for each of 0..n, by this thread and at most {@code helpers} tasks of {@code pool}; every one once, in no order. */
    static void run(int n, int helpers, Executor pool, IntConsumer work) {
        Shares s = new Shares(n, work); int pieces = (n + PIECE - 1) / PIECE;
        try { for (int i = Math.min(helpers, pieces - 1); i > 0; i--) pool.execute(s::take); } catch (RejectedExecutionException closing) { /* this thread does it all */ }
        s.take();
        while (s.done.get() < pieces) Thread.onSpinWait();
        if (s.failed != null) throw new IllegalStateException("a share of the work failed", s.failed);
    }

    private void take() {
        for (int p; (p = taken.getAndIncrement()) * PIECE < n; done.incrementAndGet()) {
            try { for (int i = p * PIECE, end = Math.min(n, i + PIECE); i < end; i++) work.accept(i); } catch (Throwable x) { failed = x; }
        }
    }
}
