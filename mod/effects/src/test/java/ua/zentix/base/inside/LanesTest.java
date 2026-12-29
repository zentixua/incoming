package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LanesTest {
    /** Three towers fell at once on twelve cores that were mostly idle, and two threads for all laws let them fall in slow motion. */
    @Test
    void lawsGetMoreThreadsWhereThereAreMoreCores() {
        assertEquals(1, Lanes.threads(1));
        assertEquals(1, Lanes.threads(2));
        assertEquals(2, Lanes.threads(4));
        assertEquals(4, Lanes.threads(12));
        for (int cores = 3; cores < 64; cores++) assertTrue(Lanes.threads(cores) >= Lanes.threads(cores - 1) && Lanes.threads(cores) <= cores / 2 && Lanes.threads(cores) <= 8, cores + " cores");
    }
}
