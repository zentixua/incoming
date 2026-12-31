package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SplitTest {
    private final ExecutorService threads = Executors.newFixedThreadPool(3);

    @AfterEach
    void alone() {
        Split.with(r -> {}, 0, 0);
        threads.shutdownNow();
    }

    private static int[] parts() {
        int[] who = new int[1000];
        Split.each(who.length, 64, (from, to, part) -> {
            for (int i = from; i < to; i++) who[i] += part + 1;
        });
        return who;
    }

    @Test
    void everyPartIsDoneOnceAndIsTheSameForAnyNumberOfThreads() {
        int[] alone = parts();
        for (int i = 0; i < alone.length; i++) assertEquals(i / 64 + 1, alone[i]);
        Split.with(threads, 3, 64);
        for (int k = 0; k < 200; k++) assertArrayEquals(alone, parts());
    }

    /** The game's threads may all be busy making chunks: a fall does its work itself then, and does not wait for them. */
    @Test
    void helpersThatNeverComeAreNotWaitedFor() {
        List<Runnable> never = new ArrayList<>();
        Split.with(never::add, 3, 64);
        assertTimeoutPreemptively(Duration.ofSeconds(20), SplitTest::parts);
        assertEquals(3, never.size());
        // one that comes when all is done finds nothing to do
        never.forEach(Runnable::run);
    }

    /** Many short things one after another, each done before the next begins; the same alone, and with helpers that never come. */
    @Test
    void aCrewDoesOneThingAfterAnother() {
        for (int way = 0; way < 3; way++) {
            Split.with(way == 1 ? r -> {} : threads, way == 0 ? 0 : 3, 64);
            int[] at = new int[7];
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                try (Split.Crew crew = new Split.Crew(at.length)) {
                    for (int k = 0; k < 2000; k++) {
                        int now = k;
                        crew.each(at.length, (from, to, part) -> {
                            assertEquals(now, at[part]);
                            at[part]++;
                        });
                    }
                }
            });
            for (int n : at) assertEquals(2000, n);
        }
        assertThrows(IllegalStateException.class, () -> {
            try (Split.Crew crew = new Split.Crew(7)) {
                crew.each(7, (from, to, part) -> {
                    if (part == 3) throw new IllegalStateException("for a test");
                });
            }
        });
        // closed, it lets its helpers go
        threads.shutdown();
        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(20), () -> threads.awaitTermination(10, TimeUnit.SECONDS)));
    }

    /** A crew with nothing to do holds no core, and comes when there is something again. */
    @Test
    void aCrewWithNothingToDoSleeps() {
        List<Thread> helpers = new ArrayList<>();
        Split.with(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            helpers.add(t);
            t.start();
        }, 2, 64);
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            try (Split.Crew crew = new Split.Crew(5)) {
                for (int k = 0; k < 20; k++) {
                    for (Thread t : helpers) while (t.getState() != Thread.State.WAITING) LockSupport.parkNanos(100_000);
                    AtomicInteger done = new AtomicInteger();
                    // nobody can do all of it alone: each part waits for the two beside it
                    crew.each(3, (from, to, part) -> {
                        done.incrementAndGet();
                        while (done.get() < 3) Thread.onSpinWait();
                    });
                }
            }
            for (Thread t : helpers) t.join();
        });
    }

    /** With room for a single helper the next load gets one though that of the last has not gone yet; one who never began keeps his place, for the threads are busy. */
    @Test
    void whoIsDoneMakesRoomForTheNext() {
        List<Runnable> asked = new ArrayList<>();
        Split.with(asked::add, 1, 2);
        Split.enter();
        try {
            Split.Crew first = new Split.Crew(5);
            assertTrue(new Split.Crew(5).alone);
            Thread helper = new Thread(asked.getFirst());
            helper.setDaemon(true);
            helper.start();
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                while (helper.getState() != Thread.State.WAITING) LockSupport.parkNanos(100_000);
            });
            first.close();
            Split.Crew second = new Split.Crew(5);
            assertFalse(second.alone);
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> helper.join());
            // gone for good, the first gives no place back twice
            assertTrue(new Split.Crew(5).alone);
            second.close();
            assertTrue(new Split.Crew(5).alone);
            asked.get(1).run();
            assertTrue(Split.lend());
            assertFalse(Split.lend());
            Split.back();
        } finally {
            Split.leave();
        }
    }

    /** An error comes out where the work was asked for, and only when no part of it runs any more. */
    @Test
    void anErrorIsThrownWhenAllHaveEnded() {
        Split.with(threads, 3, 64);
        for (int k = 0; k < 50; k++) {
            AtomicInteger at = new AtomicInteger();
            assertThrows(IllegalStateException.class, () -> Split.each(50, 1, (from, to, part) -> {
                at.incrementAndGet();
                try {
                    if (part == 7) throw new IllegalStateException("for a test");
                    // one that is still at work when the error is known
                    if (part == 8) LockSupport.parkNanos(2_000_000);
                } finally {
                    at.decrementAndGet();
                }
            }));
            assertEquals(0, at.get());
        }
    }

    /** Falls at work and all their helpers together are no more than there is room for: the rest of the threads is the game's, for the world. */
    @Test
    void helpersOfAllFallsShareOneRoom() {
        List<Runnable> asked = new ArrayList<>();
        Split.with(asked::add, 2, 4);
        Split.enter();
        Split.enter();
        try {
            // one fall has its crew and does other things in parts beside it
            Split.Crew crew = new Split.Crew(5);
            assertEquals(2, asked.size());
            parts();
            assertEquals(2, asked.size());
            Split.Crew other = new Split.Crew(5);
            assertTrue(other.alone);
            // nor are threads of another pool lent meanwhile
            assertFalse(Split.lend());
            crew.close();
            asked.forEach(Runnable::run);
            assertTrue(Split.lend());
            parts();
            assertEquals(2, asked.size());
            Split.back();
            parts();
            assertEquals(4, asked.size());
        } finally {
            Split.leave();
            Split.leave();
        }
    }
}
