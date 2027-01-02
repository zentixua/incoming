package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CoresTest {
    /** Three towers fell at once on twelve cores that were mostly idle, and two threads for all laws let them fall in slow motion. */
    @Test
    void lawsGetMoreThreadsWhereThereAreMoreCores() {
        assertEquals(1, Cores.laws(1));
        assertEquals(1, Cores.laws(2));
        assertEquals(2, Cores.laws(4));
        assertEquals(4, Cores.laws(12));
        for (int cores = 3; cores < 64; cores++) assertTrue(Cores.laws(cores) >= Cores.laws(cores - 1) && Cores.laws(cores) <= cores / 2 && Cores.laws(cores) <= 8, cores + " cores");
    }

    /** The server's thread and the one that draws keep their cores whatever we do beside them, from six cores on. */
    @Test
    void theGameKeepsItsCores() {
        assertEquals(2, Cores.most(4, true));
        assertEquals(2, Cores.most(4, false));
        assertEquals(5, Cores.most(8, true));
        assertEquals(9, Cores.most(12, true));
        assertEquals(13, Cores.most(16, true));
        for (int cores = 6; cores < 64; cores++) assertTrue(cores - Cores.most(cores, true) >= 3 && cores - Cores.most(cores, false) >= 2, cores + " cores");
    }

    /** A raid is worked by all that is spare, and what falls meanwhile still finds two threads free. */
    @Test
    void burstsTakeWhatIsSpareButLeaveTheFallsTheirs() {
        assertEquals(2, Cores.bursts(4, false));
        assertEquals(2, Cores.bursts(4, true));
        assertEquals(8, Cores.bursts(12, false));
        assertEquals(7, Cores.bursts(12, true));
        for (boolean client : new boolean[]{false, true}) for (int cores = 12; cores < 64; cores++) assertEquals(2, Cores.most(cores, client) - Cores.bursts(cores, client), cores + " cores");
    }

    /** A tower fell on one thread of eight cores while the others stood idle. The tick keeps a core, a game that draws two, and one more is nobody's: with helpers on it too the tick waited for a core. */
    @Test
    void aFallGetsHelpWhereCoresAreIdle() {
        for (boolean client : new boolean[]{false, true}) for (int cores = 1; cores < 64; cores++) {
            boolean helps = Cores.help(cores, client) > 0 && 1 + Cores.help(cores, client) <= Cores.room(cores, client);
            assertEquals(cores > (client ? 4 : 3), helps, cores + " cores");
        }
        assertEquals(2, Cores.room(4, false));
        assertEquals(1, Cores.help(4, false));
        assertEquals(4, Cores.help(8, false));
        assertEquals(0, Cores.help(4, true));
        assertEquals(3, Cores.help(8, true));
    }

    @Test
    void poolsTogetherTakeNoMoreThanThereIs() throws InterruptedException {
        var places = new Cores.Places(3);
        List<ThreadPoolExecutor> pools = new ArrayList<>();
        for (int i = 0; i < 3; i++) pools.add(Cores.pool(places, "test", 3, i == 0 ? Cores.Order.NOW : Cores.Order.LATER, new LinkedBlockingQueue<>()));
        AtomicInteger at = new AtomicInteger(), top = new AtomicInteger(), done = new AtomicInteger();
        for (int i = 0; i < 300; i++) pools.get(i % 3).execute(() -> {
            top.accumulateAndGet(at.incrementAndGet(), Math::max);
            Thread.yield();
            at.decrementAndGet();
            done.incrementAndGet();
        });
        for (var p : pools) {
            p.shutdown();
            assertTrue(p.awaitTermination(20, TimeUnit.SECONDS));
        }
        assertEquals(300, done.get());
        assertTrue(top.get() <= 3, top + " at once");
    }

    /** One place: what a player waits for goes before all that asked earlier. */
    @Test
    void whatIsWaitedForGoesFirst() throws InterruptedException {
        var places = new Cores.Places(1);
        var later = Cores.pool(places, "later", 2, Cores.Order.LATER, new LinkedBlockingQueue<>());
        var now = Cores.pool(places, "now", 2, Cores.Order.NOW, new LinkedBlockingQueue<>());
        var began = new CountDownLatch(1);
        var free = new CountDownLatch(1);
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        later.execute(() -> {
            began.countDown();
            try {
                free.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(began.await(10, TimeUnit.SECONDS));
        later.execute(() -> ran.add("later"));
        now.execute(() -> ran.add("now"));
        now.execute(() -> ran.add("now"));
        for (int i = 0; i < 1000 && places.waiting() < 3; i++) Thread.sleep(5);
        free.countDown();
        for (var p : List.of(now, later)) {
            p.shutdown();
            assertTrue(p.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(List.of("now", "now", "later"), ran);
    }

    /** Work without an end that a player waits for leaves the other one thread. */
    @Test
    void theOtherWorkGoesOnBesideIt() throws InterruptedException {
        var places = new Cores.Places(2);
        var now = Cores.pool(places, "now", 2, Cores.Order.NOW, new LinkedBlockingQueue<>());
        var later = Cores.pool(places, "later", 2, Cores.Order.LATER, new LinkedBlockingQueue<>());
        var done = new CountDownLatch(50);
        var stop = new AtomicBoolean();
        Runnable[] again = new Runnable[1];
        again[0] = () -> {
            Thread.yield();
            if (!stop.get()) now.execute(again[0]);
        };
        for (int i = 0; i < 4; i++) now.execute(again[0]);
        for (int i = 0; i < 50; i++) later.execute(done::countDown);
        assertTrue(done.await(10, TimeUnit.SECONDS));
        stop.set(true);
        for (var p : List.of(now, later)) {
            p.shutdown();
            assertTrue(p.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    /** A pool that closes does not wait for places others hold. */
    @Test
    void aClosingPoolLeaves() throws InterruptedException {
        var places = new Cores.Places(1);
        places.take(Cores.Order.NOW);
        var pool = Cores.pool(places, "closing", 1, Cores.Order.LATER, new LinkedBlockingQueue<>());
        var stopped = new CountDownLatch(1);
        pool.execute(() -> {
            if (Thread.currentThread().isInterrupted()) stopped.countDown();
        });
        for (int i = 0; i < 1000 && places.waiting() < 1; i++) Thread.sleep(5);
        pool.shutdownNow();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(0, stopped.getCount());
        places.give(Cores.Order.NOW);
    }
}
