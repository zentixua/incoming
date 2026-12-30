package ua.zentix.destruction.law;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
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

    /** Helpers asked for and not yet done, of all falls, and threads of others lent to one ({@link #lend}): a crew keeps its own for a whole load, and the game must have some of its threads for the world. */
    private static volatile AtomicInteger busy = new AtomicInteger();

    private Split() {}

    /** @param help threads besides a fall's own; {@code room}: how many the falls at work and all their helpers may be together */
    public static void with(Executor threads, int help, int room) {
        Split.threads = threads;
        Split.help = help;
        Split.room = room;
        busy = new AtomicInteger();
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

    /** Asks for so many helpers, or as many as there are to spare now; 0: none. */
    private static int ask(int wanted, Runnable work) {
        AtomicInteger of = busy;
        int asked = 0;
        for (int most = Math.min(wanted, help); asked < most; asked++) {
            if (falls.get() + of.incrementAndGet() > room) {
                of.decrementAndGet();
                break;
            }
            try {
                threads.execute(() -> {
                    try {
                        work.run();
                    } finally {
                        of.decrementAndGet();
                    }
                });
            } catch (RejectedExecutionException e) {
                // the game is on its way out: alone, then
                of.decrementAndGet();
                break;
            }
        }
        return asked;
    }

    /** Whether a fall may set {@link #help} threads of another pool to work now: they count as helpers until they are given {@link #back}. */
    public static boolean lend() {
        if (help == 0) return false;
        if (falls.get() + busy.addAndGet(help) <= room) return true;
        back();
        return false;
    }

    public static void back() {
        busy.addAndGet(-help);
    }

    public static int parts(int n, int size) {
        return (n + size - 1) / size;
    }

    /** All of {@code n} in parts of {@code size}. An error of one part is thrown when all that had begun have ended. */
    public static void each(int n, int size, Part work) {
        int parts = parts(n, size);
        if (parts > 1 && help > 0) {
            Job job = new Job(n, size, parts, work);
            ask(parts - 1, job);
            job.run();
            job.await();
        } else for (int k = 0; k < parts; k++) work.run(k * size, Math.min(n, (k + 1) * size), k);
    }

    /** Things that know nothing of each other. */
    public static void all(Runnable... things) {
        each(things.length, 1, (from, to, k) -> things[k].run());
    }

    /**
     * Helpers for many short things one after another, as the rounds of a load are: they stay awake between them, for to wake takes longer than one of those, but no longer than that takes, or they would
     * hold a core for nothing. To be closed. Without helpers it is the same, alone.
     */
    public static final class Crew implements Runnable, AutoCloseable {
        /** How long a helper looks for the next thing before it sleeps, ns: about what it takes to wake one (est.). */
        private static final long AWAKE = 50_000;
        private volatile Job now;
        /** Helpers that sleep, each in its place. */
        private final AtomicReferenceArray<Thread> asleep = new AtomicReferenceArray<>(help);
        private final AtomicInteger came = new AtomicInteger();
        private volatile boolean over;
        /** Nobody helps: whoever works may choose what is shorter for one thread and gives the same. */
        final boolean alone;

        /** {@code parts}: how many the longest of the things has. */
        public Crew(int parts) {
            boolean none = true;
            try {
                none = parts < 3 || ask(parts - 1, this) == 0;
            } finally {
                alone = none;
                over = none;
            }
        }

        public void each(int parts, Part work) {
            if (alone) {
                for (int k = 0; k < parts; k++) work.run(k, k + 1, k);
                return;
            }
            Job job = new Job(parts, 1, parts, work);
            now = job;
            wake();
            job.run();
            job.await();
        }

        @Override
        public void run() {
            if (over) return;
            int place = came.getAndIncrement();
            Job last = null;
            long since = System.nanoTime();
            while (!over) {
                Job job = now;
                if (job != null && job != last) {
                    job.run();
                    last = job;
                    since = System.nanoTime();
                } else if (System.nanoTime() - since < AWAKE) Thread.onSpinWait();
                else {
                    // first told, then looked once more: whoever has something to do looks the other way round
                    asleep.set(place, Thread.currentThread());
                    while (!over && now == last) LockSupport.park(this);
                    asleep.set(place, null);
                    since = System.nanoTime();
                }
            }
        }

        private void wake() {
            for (int i = 0; i < asleep.length(); i++) {
                Thread t = asleep.get(i);
                if (t != null) LockSupport.unpark(t);
            }
        }

        @Override
        public void close() {
            over = true;
            now = null;
            wake();
        }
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
