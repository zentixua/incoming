package ua.zentix.incoming.client.fx.particle;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SharesTest {
    @Test
    void everyOneIsDoneOnce() {
        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            for (int n : new int[]{0, 1, Shares.PIECE, Shares.PIECE + 1, 5000}) {
                AtomicIntegerArray seen = new AtomicIntegerArray(n);
                Shares.run(n, 3, pool, seen::incrementAndGet);
                for (int i = 0; i < n; i++) assertEquals(1, seen.get(i), i + " of " + n);
            }
        }
    }

    /** Helpers that come when all is over touch nothing. */
    @Test
    void aBusyPoolHoldsNothingUp() {
        List<Runnable> waiting = new ArrayList<>(); int[] sum = new int[1];
        Shares.run(1000, 3, waiting::add, i -> sum[0]++);
        assertEquals(1000, sum[0]);
        waiting.forEach(Runnable::run);
        assertEquals(1000, sum[0]);
    }

    @Test
    void aFailureIsTheCallers() {
        assertThrows(IllegalStateException.class, () -> Shares.run(1000, 0, Runnable::run, i -> { if (i == 700) throw new IllegalArgumentException(); }));
    }
}
