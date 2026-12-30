package ua.zentix.base.inside;

import org.junit.jupiter.api.Test;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class TickTimingTest {
    private static final long MS = 1_000_000L;

    @Test void optionalSavingIsNotMandatorySimulation() {
        long[] now = {0};
        TickTiming timing = new TickTiming(() -> now[0]);
        timing.begin();
        now[0] += 40 * MS;
        timing.push("chunk_unload");
        now[0] += 7 * MS;
        timing.push("nested");
        now[0] += 3 * MS;
        timing.pop();
        timing.pop();
        now[0] += 2 * MS;
        assertEquals(10 * MS, timing.optionalNanos());
        assertEquals(1, timing.chunkUnloadSections());
        assertFalse(timing.hasUnloadDebt());
        assertEquals(40 * MS, timing.mandatoryNanos(2 * MS));
    }

    @Test void unloadDebtStaysInReserveAndSuppliersStayLazy() {
        long[] now = {0};
        TickTiming timing = new TickTiming(() -> now[0]);
        int[] drops = {3};
        timing.level(waiting(drops, 0));
        timing.begin();
        timing.push(() -> { throw new AssertionError("evaluated section supplier"); });
        timing.push("chunk_unload");
        now[0] += 47 * MS;
        drops[0] = 2;
        timing.popPush("entities");
        now[0] += 3 * MS;
        timing.pop();
        timing.pop();
        assertEquals(0, timing.optionalNanos());
        assertEquals(50 * MS, timing.mandatoryNanos(0));
        assertEquals(1, timing.chunkUnloadSections());
        assertTrue(timing.hasUnloadDebt());
        timing.begin();
        assertEquals(0, timing.chunkUnloadSections());
        assertFalse(timing.hasUnloadDebt(), "debt is a per-tick observation, not sticky state");
    }

    private static TickTiming.Unloads waiting(int[] drops, int callbacks) {
        return new TickTiming.Unloads() {
            @Override public int drops() { return drops[0]; }
            @Override public boolean overdue() { return TickTiming.overdue(Collections.nCopies(callbacks, 0)); }
        };
    }

    /** A chunk_unload section that finds so much waiting and leaves so many chunks: whether vanilla did what it does without time as well. */
    private static boolean debt(int drops, int left, int callbacks) {
        int[] waits = {drops};
        TickTiming timing = new TickTiming(() -> 0);
        timing.level(waiting(waits, callbacks));
        timing.begin();
        timing.push("chunk_unload");
        waits[0] = left;
        timing.pop();
        return timing.hasUnloadDebt();
    }

    @Test void unloadDebtMatchesWorkVanillaDoesWithoutHasTime() {
        assertFalse(debt(0, 0, 0));
        assertFalse(debt(1, 1, 0), "generation-held holder is skipped");
        assertTrue(debt(2, 1, 0), "releasable holder or stale ID is removed");
        assertFalse(debt(1, 1, 2000), "callbacks wait for hasTime");
        assertTrue(debt(1, 1, 2001), "excess callbacks run even without hasTime");
    }

    @Test void lateMandatoryWorkAndAnOuterProfilerPopAreNotOptionalSaving() {
        long[] now = {0};
        TickTiming timing = new TickTiming(() -> now[0]);
        timing.begin();
        now[0] += 30 * MS;
        timing.push("chunk_unload");
        now[0] += 5 * MS;
        timing.pop();
        now[0] += 10 * MS; // another mod's Post handler, before the LOWEST measurement endpoint
        timing.pop(); // an outer profiler section began before this observer was installed
        timing.pop();
        assertEquals(5 * MS, timing.optionalNanos());
        assertEquals(40 * MS, timing.mandatoryNanos(0));
    }

    @Test void unknownCostAndRecentMandatorySpikeDoNotGrantThirtyMilliseconds() {
        TickReserve reserve = new TickReserve();
        assertEquals(0, reserve.earlyNanos(30 * MS, 0, 50 * MS));
        reserve.observe(40 * MS);
        assertEquals(10 * MS, reserve.earlyNanos(30 * MS, 0, 50 * MS));
        reserve.observe(49 * MS);
        for (int i = 0; i < 19; i++) {
            reserve.observe(40 * MS);
            assertEquals(MS, reserve.earlyNanos(30 * MS, 0, 50 * MS));
        }
        reserve.observe(43 * MS);
        assertEquals(7 * MS, reserve.earlyNanos(30 * MS, 0, 50 * MS));
        assertEquals(0, reserve.earlyNanos(30 * MS, 8 * MS, 50 * MS), "late schedule, not MSPT classification");
        assertEquals(0, new TickReserve().mandatoryNanos(), "new world carries no old measurement");
    }
}
