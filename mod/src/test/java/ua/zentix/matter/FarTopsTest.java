package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

/** What the smoke knows of the far land at a flash it still knows a frame later. */
class FarTopsTest {
    private static final long MS = 1_000_000;

    private static FarTops known(int lent) {
        FarTops far = new FarTops();
        for (int x = 0; x < 50; x++) for (int z = 0; z < 50; z++) {
            far.add(ChunkPos.asLong(x, z));
            if (x * 50 + z < lent) far.lent(ChunkPos.asLong(x, z));
        }
        return far;
    }

    /** Long after the last change a flash changes 40 chunks: these alone are asked again, at once and later. */
    @Test
    void aFlashDropsOnlyWhatItNames() {
        FarTops far = known(0);
        long now = 60_000 * MS;
        far.frame(now);
        for (int x = 0; x < 40; x++) far.changed(x << 4, 0, (x << 4) + 15, 15, now);
        far.frame(now);
        assertEquals(2500 - 40, far.size());
        assertNull(far.get(ChunkPos.asLong(3, 0)));
        assertNotNull(far.get(ChunkPos.asLong(3, 1)));
        far.frame(now + 10_000 * MS);
        assertEquals(2500 - 40, far.size(), "nothing is borrowed");
    }

    /** A height borrowed from a chunk held changes with it, though the change names that chunk: two seconds later it is asked anew, and only it. */
    @Test
    void whatIsBorrowedIsAskedAnewLater() {
        FarTops far = known(100);
        long now = 60_000 * MS;
        far.changed(-160, -160, -145, -145, now);
        far.frame(now + 1_900 * MS);
        assertEquals(2500, far.size(), "not in the frames of the flash");
        far.changed(-160, -160, -145, -145, now + 1_950 * MS);
        far.frame(now + 2_001 * MS);
        assertEquals(2400, far.size(), "changes that go on do not put it off");
        far.frame(now + 9_000 * MS);
        assertEquals(2400, far.size());
        FarTops all = known(2500);
        all.changed(-160, -160, -145, -145, now);
        all.frame(now + 2_001 * MS);
        assertEquals(0, all.size());
    }

    /** Heights borrowed from a chunk held have nothing to do with the ground an event tells: a burst keeps the land made ready for it. */
    @Test
    void anotherEventsGroundTakesOnlyWhatStoodOnTheLast() {
        FarTops far = known(2500);
        far.datum();
        assertEquals(2500, far.size());
        for (int z = 0; z < 7; z++) far.dated(ChunkPos.asLong(4, z));
        far.datum();
        assertEquals(2493, far.size());
        far.datum();
        assertEquals(2493, far.size());
    }

    /** More land than is known: all of it goes, without a look at every chunk. */
    @Test
    void aChangeOfEverythingDropsAll() {
        FarTops far = known(10);
        far.changed(Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2, 0);
        assertEquals(0, far.size());
    }
}
