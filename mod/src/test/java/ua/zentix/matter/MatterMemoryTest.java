package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterMemoryTest {
    private static final long FULL = 2560L * 1600;

    /** A card with room to spare, or one that does not tell, gives what the settings ask. */
    @Test void plenty() {
        assertEquals(640, MatterMemory.fit(640, 2_000_000_000, FULL)); assertEquals(640, MatterMemory.fit(640, -1, FULL)); assertEquals(128, MatterMemory.fit(128, 0, FULL));
    }

    /** Graphics that share the computer's memory have none or little of their own to tell of: that is no full card. */
    @Test void graphicsWithoutMemoryOfTheirOwn() {
        assertEquals(-1, MatterMemory.told(0, 0)); assertEquals(-1, MatterMemory.told(300_000, 512_000)); assertEquals(-1, MatterMemory.told(0, Integer.MAX_VALUE));
        assertEquals(1_024_000_000, MatterMemory.told(1_000_000, 8_188_000));
    }

    /** Where the world has taken the card the matter takes what is left, in whole layers of a volume, and never too little to show a strike. */
    @Test void full() {
        int some = MatterMemory.fit(640, 800_000_000, FULL); assertEquals(0, some % 64); assertTrue(some > MatterMemory.LEAST && some < 640, "" + some);
        assertEquals(MatterMemory.LEAST, MatterMemory.fit(640, 100_000_000, FULL)); assertEquals(320, MatterMemory.fit(320, 800_000_000, FULL));
    }
}
