package ua.zentix.destruction.law;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

/**
 * One fall's work on several threads. The work is cut into parts by its own size, never by how many threads there are, and what the parts find is put together in their order: a fall is the same to the
 * last bit on any machine. Whoever asks works along and takes every part no helper has begun, so helpers that are busy elsewhere only make it slower: nobody waits for a thread.
 */
public final class Split {
    /** A part of the work: from, up to and without, and its number. */
    public interface Part {
        void run(int from, int to, int part);
    }

    private static final Executor NOBODY = r -> {};
    private static volatile Executor threads = NOBODY;
    private static volatile int help, room;
    /** Falls at work on their laws in this moment. */
    private static final AtomicInteger falls = new AtomicInteger();

    private Split() {}

    /** @param help threads besides a fall's own; {@code room}: how many the falls at work and their helpers may be together, or each works alone */
    public static void with(Executor threads, int help, int room) {
        Split.threads = threads;
        Split.help = help;
        Split.room = room;
    }

    public static int help() {
        return help;
    }

    /** A fall begins a step, or has ended it. */
    public static void enter() {
        falls.incrementAndGet();
    }

    public static void leave() {
        falls.decrementAndGet();
    }

    /** There are threads to spare: as many as {@link #help} and the falls at work now. */
    public static boolean may() {
        return help > 0 && falls.get() + help <= room;
    }

    public static int parts(int n, int size) {
        return (n + size - 1) / size;
    }

    /** All of {@code n} in parts of {@code size}. An error of one part is thrown when all that had begun have ended. */
    public static void each(int n, int size, Part work) {
        int parts = parts(n, size);
        if (parts > 1 && may()) {
            Job job = new Job(n, size, parts, work);
            try {
                for (int k = Math.min(help, parts - 1); k > 0; k--) threads.execute(job);
            } catch (RejectedExecutionException e) {
                // the game is on its way out: alone, then
            }
            job.run();
            job.await();
        } else for (int k = 0; k < parts; k++) work.run(k * size, Math.min(n, (k + 1) * size), k);
    }

    /** Things that know nothing of each other. */
    public static void all(Runnable... things) {
        each(things.length, 1, (from, to, k) -> things[k].run());
    }

    private static final class Job implements Runnable {
        private final int n, size, parts;
        private final Part work;
        private final Thread asks = Thread.currentThread();
        private final AtomicInteger next = new AtomicInteger(), done = new AtomicInteger();
        private volatile Throwable error;

        Job(int n, int size, int parts, Part work) {
            this.n = n;
            this.size = size;
            this.parts = parts;
            this.work = work;
        }

        @Override
        public void run() {
            for (int k; (k = next.getAndIncrement()) < parts; ) {
                try {
                    if (error == null) work.run(k * size, Math.min(n, (k + 1) * size), k);
                } catch (Throwable e) {
                    error = e;
                }
                if (done.incrementAndGet() == parts) LockSupport.unpark(asks);
            }
        }

        private void await() {
            // what is left is as long as a part: worth a short look before the thread is put to sleep
            for (int k = 0; k < 2000 && done.get() < parts; k++) Thread.onSpinWait();
            while (done.get() < parts) LockSupport.park(this);
            if (error instanceof RuntimeException e) throw e;
            if (error instanceof Error e) throw e;
        }
    }
}
