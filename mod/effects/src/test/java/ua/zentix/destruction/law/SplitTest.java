package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    /** With no thread to spare beside the falls that are at work each does its own. */
    @Test
    void manyFallsAtOnceWorkAlone() {
        AtomicInteger asked = new AtomicInteger();
        Split.with(r -> asked.incrementAndGet(), 2, 3);
        Split.enter();
        try {
            parts();
            assertEquals(2, asked.get());
            Split.enter();
            try {
                parts();
                assertEquals(2, asked.get());
            } finally {
                Split.leave();
            }
        } finally {
            Split.leave();
        }
    }
}
