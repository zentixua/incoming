package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Tag;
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

    /** Every column a great burst at {@code ox} asks for: its wide bricks and the land round it. */
    private static java.util.Set<Long> burst(int ox) {
        java.util.Set<Long> out = new java.util.HashSet<>();
        for (int l = MatterGrid.LEVELS - 1; l >= 5; l--) {
            int r = l >= 8 ? 1 : 4, bx = (int) Math.floor(ox / (MatterGrid.ACROSS[l] * 16));
            for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) GameBlocks.Columns.each(l, bx + i, j, (x, z) -> out.add(ChunkPos.asLong(x >> 4, z >> 4)));
        }
        for (int x = -64; x <= 64; x++) for (int z = -64; z <= 64; z++) out.add(ChunkPos.asLong((ox >> 4) + x, z));
        return out;
    }

    /**
     * Over land that is known nothing was ever let go: each burst of a war left some 13 MB for the rest of the session. A burst that still asks loses nothing, or all its ground were read anew in one
     * frame, nor does one in flight, whose land was asked for once.
     */
    @Tag("regression")
    @Test
    void aWarKeepsTheLandOfItsLastBurstsAlone() {
        FarTops far = new FarTops();
        java.util.Set<Long> living = burst(0);
        assertTrue(living.size() < FarTops.TURN, "one burst's land alone is never let go: " + living.size());
        long now = -5_000_000_000_000L;
        far.frame(now);
        for (long c : living) far.add(c);
        for (int k = 1; k <= 6; k++) {
            java.util.Set<Long> other = burst(20_000 * k);
            for (long c : other) if (far.get(c) == null) far.add(c);
            far.frame(now += 90_000 * MS);
            assertEquals(0, other.stream().filter(c -> far.get(c) == null).count(), "made ready for a missile in flight");
            assertEquals(0, living.stream().filter(c -> far.get(c) == null).count(), "of the burst that still asks");
            int drops = far.drops(), had = far.size();
            far.frame(now += 90_000 * MS);
            assertTrue(far.size() >= had || far.drops() > drops, "who asked ahead hears that land was let go");
            assertTrue(far.size() < 5 * living.size(), "kept " + far.size() + " after " + k);
        }
        assertTrue(far.drops() >= 5, "each turn is told: " + far.drops());
        java.util.Set<Long> first = burst(20_000);
        assertTrue(first.stream().filter(c -> far.get(c) == null).count() > first.size() / 2, "nobody asks for that land any more, but for what the others share");
        far.changed(0, 0, 15, 15, now);
        assertNull(far.get(ChunkPos.asLong(0, 0)), "of both turns");
    }

    /** What is asked ahead of a burst are the very places its wide bricks ask for as they come: a metre off, and all of it is read in the frames of the flash. */
    @Test
    void placesAskedAheadAreThoseOfTheBricks() {
        for (int l = 5; l < 8; l++) {
            java.util.Set<Long> ahead = new java.util.HashSet<>(), asked = new java.util.HashSet<>();
            GameBlocks.Columns.each(l, -3, 2, (x, z) -> ahead.add(ChunkPos.asLong(x, z)));
            new GameBlocks.Columns(l, -3, 2, (x, z) -> { asked.add(ChunkPos.asLong(x, z)); return 0; }).go(() -> false);
            assertEquals(asked, ahead, "level " + l);
        }
    }

    /** All the land a great burst asks for lies in small stores: none is an array the collector begins a cycle for, or takes long to double in one frame. */
    @Test
    void noStoreOfALargeLandIsLarge() {
        FarTops.Land land = new FarTops.Land();
        int side = 512, most = 0, all = 0;
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) land.put(net.minecraft.world.level.ChunkPos.asLong((x - 256) * 4, (z - 256) * 4), new int[0]);
        for (var store : land.stores) { most = Math.max(most, store.size()); all += store.size(); }
        assertEquals(side * side, all);
        assertEquals(all, land.size());
        assertTrue(most < 6000, "columns in one store: " + most);
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) land.remove(net.minecraft.world.level.ChunkPos.asLong((x - 256) * 4, (z - 256) * 4));
        assertEquals(0, land.size());
    }
}
