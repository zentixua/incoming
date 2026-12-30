package ua.zentix.incoming.util;

import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Slow-tick lines count only stop-the-world pauses, not concurrent cycles that run beside the game threads. */
class GcPausesTest {
    @Test
    void countsPauseBeansOnly() {
        for (String pause : new String[] {"G1 Young Generation", "G1 Old Generation", "ZGC Minor Pauses", "ZGC Major Pauses",
                "Shenandoah Pauses", "PS Scavenge", "PS MarkSweep", "Copy", "MarkSweepCompact"}) assertTrue(GcPauses.pauses(pause), pause);
        for (String cycle : new String[] {"G1 Concurrent GC", "ZGC Minor Cycles", "ZGC Major Cycles", "ZGC Cycles", "Shenandoah Cycles"})
            assertFalse(GcPauses.pauses(cycle), cycle);
        assertTrue(GcPauses.millis() >= 0);
    }

    /** 103.1 ms of a blackout unit held a pause of 99, a nuclear tick of 60 one of 58: nothing of ours to shorten. 91 ms with 19 are ours. */
    @Test
    void aPauseIsNoWarning() {
        assertEquals(Level.INFO, GcPauses.level(103_100_000, 99));
        assertEquals(Level.INFO, GcPauses.level(60_000_000, 58));
        assertEquals(Level.WARN, GcPauses.level(91_000_000, 19));
        assertEquals(Level.WARN, GcPauses.level(71_000_000, 0));
    }
}
