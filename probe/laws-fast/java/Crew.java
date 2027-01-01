package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.concurrent.atomic.*;
import java.util.function.IntConsumer;

/** So many threads for the parts of one front, the caller's among them. A shell is some tenths of a millisecond, so between two parts nobody goes to sleep; the crew is let go as soon as the front is worked. */
final class Crew implements Sweep.Threads, AutoCloseable {
    private final int threads;
    private final AtomicLong next = new AtomicLong();
    private final AtomicInteger busy = new AtomicInteger();
    private volatile IntConsumer part;
    private volatile int many, turn;
    private volatile boolean over;
    private volatile Throwable fault;

    Crew(int threads) {
        this.threads = threads;
        for (int k = 1; k < threads; k++) { Thread t = new Thread(this::work, "front " + k); t.setDaemon(true); t.start(); }
    }

    private void work() {
        int seen = 0;
        while (!over) {
            if (turn == seen) { Thread.onSpinWait(); continue; }
            seen = turn;
            parts();
            busy.decrementAndGet();
        }
    }

    private void parts() {
        int n = many;
        IntConsumer p = part;
        try { for (long k; (k = next.getAndIncrement()) < n; ) p.accept((int) k); } catch (Throwable t) { fault = t; }
    }

    public void run(int n, IntConsumer p) {
        part = p;
        many = n;
        next.set(0);
        busy.set(threads - 1);
        turn++;
        parts();
        while (busy.get() > 0) Thread.onSpinWait();
        if (fault != null) throw new IllegalStateException(fault);
    }

    public void close() { over = true; }
}
