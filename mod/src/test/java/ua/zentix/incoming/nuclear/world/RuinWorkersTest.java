package ua.zentix.incoming.nuclear.world;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.PriorityBlockingQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuinWorkersTest {
    @Test
    void expiredPoolThreadsDoNotPermanentlyBlockSettlementOnLargeCoreServers() {
        var live = new java.util.concurrent.atomic.AtomicInteger(46);
        var executor = new java.util.concurrent.ThreadPoolExecutor(46, 46, 30, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>()) {
            @Override public int getPoolSize() { return live.get(); }
        };
        try {
            org.junit.jupiter.api.Assertions.assertTrue(RuinWorkers.residentBufferBytes(executor, 384) > NuclearPrep.PLANS_CAP / 2);
            live.set(0); // allowCoreThreadTimeOut releases idle threads and their ThreadLocal solver buffers
            assertEquals(46, executor.getCorePoolSize());
            assertEquals(0, RuinWorkers.residentBufferBytes(executor, 384));
            live.set(8);
            org.junit.jupiter.api.Assertions.assertTrue(RuinWorkers.residentBufferBytes(executor, 384) < NuclearPrep.PLANS_CAP / 2);
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * Ruins pool queue: first the tasks of the chunks that the player sees, then the rest near the wave, then the distant ones; inside the
     *  stage - according to setting. The count of level tasks is also removed from the task abandoned before the start.
     */
    @Test
    void queueGoesByPriorityThenByOrder() {
        List<String> ran = new ArrayList<>();
        PriorityBlockingQueue<Runnable> queue = new PriorityBlockingQueue<>();
        String[][] tasks = {{"far 1", "FAR"}, {"near 1", "NEAR"}, {"far 2", "FAR"}, {"seen 1", "SEEN"}, {"near 2", "NEAR"}, {"seen 2", "SEEN"}};
        List<RuinWorkers.Task<Boolean>> made = new ArrayList<>();
        for (String[] t : tasks) {
            RuinWorkers.Task<Boolean> task = new RuinWorkers.Task<>(() -> ran.add(t[0]), RuinWorkers.Priority.valueOf(t[1]));
            made.add(task);
            queue.add(task);
        }
        assertEquals(2, RuinWorkers.inFlight(RuinWorkers.Priority.SEEN));
        assertEquals(4, RuinWorkers.inFlight(RuinWorkers.Priority.NEAR));
        assertEquals(6, RuinWorkers.inFlight());
        made.get(2).cancel(false);
        for (Runnable r; (r = queue.poll()) != null; ) r.run();
        assertEquals(List.of("seen 1", "seen 2", "near 1", "near 2", "far 1"), ran);
        assertEquals(0, RuinWorkers.inFlight());
    }

    /** A flash layer goes before every ruin plan and takes no ruin's place: a view of them waited behind the burst's own ruins, and the land burnt with the wave. */
    @Test
    void flashLayersGoFirstAndHoldUpNoRuins() {
        List<String> ran = new ArrayList<>();
        PriorityBlockingQueue<Runnable> queue = new PriorityBlockingQueue<>();
        for (String name : List.of("FAR", "SEEN", "FLASH", "NEAR")) queue.add(new RuinWorkers.Task<>(() -> ran.add(name), RuinWorkers.Priority.valueOf(name)));
        assertEquals(1, RuinWorkers.inFlight(RuinWorkers.Priority.FLASH));
        assertEquals(1, RuinWorkers.inFlight(RuinWorkers.Priority.SEEN));
        assertEquals(3, RuinWorkers.inFlight());
        for (Runnable r; (r = queue.poll()) != null; ) r.run();
        assertEquals(List.of("FLASH", "SEEN", "NEAR", "FAR"), ran);
        assertEquals(0, RuinWorkers.inFlight(RuinWorkers.Priority.FLASH));
    }

    /** The server does a task that no thread has taken; the pool's own turn at it then does nothing, and it is counted once. */
    @Test
    void aWaitingTaskIsDoneOnceByWhoHelps() {
        List<String> ran = new ArrayList<>();
        RuinWorkers.Task<Boolean> task = new RuinWorkers.Task<>(() -> ran.add("done"), RuinWorkers.Priority.FLASH);
        org.junit.jupiter.api.Assertions.assertTrue(RuinWorkers.help(task));
        org.junit.jupiter.api.Assertions.assertFalse(RuinWorkers.help(task));
        task.run();
        assertEquals(List.of("done"), ran);
        assertEquals(0, RuinWorkers.inFlight(RuinWorkers.Priority.FLASH));
    }

    @Test
    void cancelledQueuedTaskImmediatelyReleasesQueueAndCount() throws Exception {
        var counts = new java.util.concurrent.atomic.AtomicIntegerArray(RuinWorkers.Priority.values().length);
        var executor = new java.util.concurrent.ThreadPoolExecutor(1, 1, 1, java.util.concurrent.TimeUnit.SECONDS,
                new PriorityBlockingQueue<>());
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try {
            executor.execute(() -> {
                started.countDown();
                try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            org.junit.jupiter.api.Assertions.assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
            var queued = new RuinWorkers.Task<>(() -> { throw new AssertionError("cancelled task ran"); },
                    RuinWorkers.Priority.FAR, counts, executor);
            executor.execute(queued);
            assertEquals(1, counts.get(RuinWorkers.Priority.FAR.ordinal()));
            queued.cancel(false);
            org.junit.jupiter.api.Assertions.assertTrue(executor.getQueue().isEmpty());
            assertEquals(0, counts.get(RuinWorkers.Priority.FAR.ordinal()));
            // An executor/cancellation race may still call run; accounting must be exactly once.
            queued.run();
            assertEquals(0, counts.get(RuinWorkers.Priority.FAR.ordinal()));
        } finally {
            release.countDown();
            executor.shutdownNow();
            org.junit.jupiter.api.Assertions.assertTrue(executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test
    void cancelledRunningTaskKeepsReservationUntilWorkerActuallyExits() throws Exception {
        var counts = new java.util.concurrent.atomic.AtomicIntegerArray(RuinWorkers.Priority.values().length);
        var executor = new java.util.concurrent.ThreadPoolExecutor(1, 1, 1, java.util.concurrent.TimeUnit.SECONDS,
                new PriorityBlockingQueue<>());
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try {
            var running = new RuinWorkers.Task<>(() -> {
                started.countDown();
                release.await();
                return true;
            }, RuinWorkers.Priority.SEEN, counts, executor);
            executor.execute(running);
            org.junit.jupiter.api.Assertions.assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
            running.cancel(false);
            org.junit.jupiter.api.Assertions.assertTrue(running.isDone());
            assertEquals(1, counts.get(RuinWorkers.Priority.SEEN.ordinal()), "Future completion is not worker completion");
            release.countDown();
            executor.shutdown();
            org.junit.jupiter.api.Assertions.assertTrue(executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(0, counts.get(RuinWorkers.Priority.SEEN.ordinal()));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    /** Slow tick with the reserve idle (server thread slow by its own work) keeps the threads; without it lowers. */
    @Test
    void slowTickLowersThreadsOnlyWithoutIdleReserve() {
        double room = 50 - 15;
        // Zearth 07.11: 12 cores, 10 threads, tick up to 43 ms without mod lanes, 7 cores idle.
        assertEquals(8, RuinWorkers.decide(10, 10, 45, room, 0.5, 2));
        assertEquals(10, RuinWorkers.decide(10, 10, 45, room, 7, 2));
        // idle cores alone never add a thread on a slow tick
        assertEquals(2, RuinWorkers.decide(2, 10, 45, room, 7, 2));
        assertEquals(2, RuinWorkers.decide(2, 10, 33, room, 7, 2));
        assertEquals(2, RuinWorkers.decide(2, 10, 45, room, 2.5, 2));
        assertEquals(1, RuinWorkers.decide(1, 10, 45, room, 0, 2));
    }

    @Test
    void fastTickRaisesAndUnknownLoadKeepsTheTickRule() {
        double room = 50 - 15;
        assertEquals(5, RuinWorkers.decide(4, 10, 10, room, 0, 2));
        assertEquals(10, RuinWorkers.decide(10, 10, 10, room, 9, 2));
        assertEquals(3, RuinWorkers.decide(4, 10, 45, room, -1, 2));
        assertEquals(5, RuinWorkers.decide(4, 10, 10, room, -1, 2));
        assertEquals(4, RuinWorkers.decide(4, 10, 33, room, -1, 2));
    }

    /** Own deltas: what the JVM's share of cores leaves over its own CPU time; a short window is unknown. */
    @Test
    void idleCoresFromOwnDeltas() {
        // 12 cores, 1 s, 3 of them used
        assertEquals(9.0, RuinWorkers.idleCores(3_000_000_000L, 1_000_000_000L, 12), 1e-9);
        // container quota 4 cores: one left
        assertEquals(1.0, RuinWorkers.idleCores(3_000_000_000L, 1_000_000_000L, 4), 1e-9);
        assertEquals(0, RuinWorkers.idleCores(5_000_000_000L, 1_000_000_000L, 4), 1e-9);
        assertEquals(-1, RuinWorkers.idleCores(0, 5_000_000L, 12));
        assertEquals(-1, RuinWorkers.idleCores(0, 100_000_000L, 12));
    }

    @Test
    void otherProgramsTakeCoresToo() {
        assertEquals(1.5, RuinWorkers.besideOthers(9, 12, 10.5), 1e-9);
        // a load above the number of cores: none left
        assertEquals(0, RuinWorkers.besideOthers(9, 12, 20), 1e-9);
        // a quiet machine: our own share decides
        assertEquals(9, RuinWorkers.besideOthers(9, 12, 1), 1e-9);
        // the system tells no load, or our own share is unknown
        assertEquals(9, RuinWorkers.besideOthers(9, 12, -1), 1e-9);
        assertEquals(-1, RuinWorkers.besideOthers(-1, 12, 3), 1e-9);
    }
}
