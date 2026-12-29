package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
