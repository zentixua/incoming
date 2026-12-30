package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CoresTest {
    /** Three towers fell at once on twelve cores that were mostly idle, and two threads for all laws let them fall in slow motion. */
    @Test
    void lawsGetMoreThreadsWhereThereAreMoreCores() {
        assertEquals(1, Cores.laws(1, true));
        assertEquals(1, Cores.laws(2, true));
        assertEquals(2, Cores.laws(4, true));
        assertEquals(4, Cores.laws(12, true));
        assertEquals(1, Cores.laws(2, false));
        assertEquals(2, Cores.laws(4, false));
        assertEquals(5, Cores.laws(8, false));
        for (int cores = 3; cores < 64; cores++) {
            assertTrue(Cores.laws(cores, true) >= Cores.laws(cores - 1, true) && Cores.laws(cores, true) <= cores / 2 && Cores.laws(cores, true) <= 8, cores + " cores");
            assertTrue(Cores.laws(cores, false) >= Cores.laws(cores, true) && Cores.laws(cores, false) <= Cores.room(cores, false), cores + " cores");
        }
    }

    /** A tower fell on one thread of eight cores while the others stood idle. The tick keeps a core, a game that draws two; on two cores nothing helps. */
    @Test
    void aFallGetsHelpWhereCoresAreIdle() {
        for (boolean draws : new boolean[]{false, true}) for (int cores = 1; cores < 64; cores++) {
            boolean helps = Cores.help(cores, draws) > 0 && 1 + Cores.help(cores, draws) <= Cores.room(cores, draws);
            assertEquals(cores > (draws ? 3 : 2), helps, cores + " cores");
        }
        assertEquals(2, Cores.help(4, false));
        assertEquals(4, Cores.help(8, false));
        assertEquals(1, Cores.help(4, true));
        assertEquals(3, Cores.help(8, true));
    }
}
