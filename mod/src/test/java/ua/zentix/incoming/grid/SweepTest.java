package ua.zentix.incoming.grid;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Outage cascade build: bounded work units, exactly the chunks of covered districts, each with its district's due time, the earliest first. */
class SweepTest {
    @Test
    void buildsEveryCoveredChunkInBoundedUnits() {
        Outage o = new Outage(1, 1234.5, -987.25, 2000, 70, 50, Outage.NEVER, 0, -1, 600, 1500);
        for (boolean restore : new boolean[]{false, true}) {
            BlackoutWorld.Sweep s = new BlackoutWorld.Sweep(o, restore);
            while (!s.built()) assertTrue(s.buildRow() <= BlackoutWorld.Sweep.SEGMENT);
            Long2LongOpenHashMap got = new Long2LongOpenHashMap();
            got.defaultReturnValue(-1);
            long before = Long.MIN_VALUE;
            while (!s.done()) {
                long due = s.next();
                assertTrue(due >= before && due <= s.last, "out of order: " + due + " after " + before);
                before = due;
                LongArrayList chunks = new LongArrayList();
                Districts.chunks(s.take(), chunks);
                for (long c : chunks) assertEquals(-1, got.put(c, due), "chunk twice");
            }
            assertEquals(s.last, before);
            int expected = 0;
            for (int x = 1234 / 16 - 140; x <= 1234 / 16 + 140; x++) {
                for (int z = -987 / 16 - 140; z <= -987 / 16 + 140; z++) {
                    long d = Districts.of(x, z);
                    long due = !o.covers(d) ? Outage.NEVER : restore ? o.lightAt(d) : o.darkAt(d);
                    if (due == Outage.NEVER) continue;
                    expected++;
                    assertEquals(due, got.get(ChunkPos.asLong(x, z)), "chunk " + x + " " + z + " restore " + restore);
                }
            }
            assertEquals(expected, got.size());
            assertTrue(expected > 0);
        }
    }

    /** A restoration resumed after a restart issues only the districts due after those issued before it. */
    @Test
    void resumedRestorationSkipsIssuedDistricts() {
        Outage o = new Outage(1, 0, 0, 1000, 0, 50, 5000, 400, -1);
        BlackoutWorld.Sweep whole = new BlackoutWorld.Sweep(o, true), resumed = new BlackoutWorld.Sweep(o, true, 5200);
        while (!whole.built()) whole.buildRow();
        while (!resumed.built()) resumed.buildRow();
        while (whole.next() <= 5200) whole.take();
        assertEquals(5200, whole.issuedThrough(5200));
        while (!whole.done()) assertEquals(whole.take(), resumed.take());
        assertTrue(resumed.done());
    }

    /**
     * What the repairs of the largest nuclear strike hold for weeks of game time: a long a district, not a number a chunk
     * (13 MB of them and as much again in lists by time: 19 MB in a heap dump after 1 Mt).
     */
    @Test
    void largestRepairIsSmall() throws ReflectiveOperationException {
        Outage o = new Outage(1, 0, 0, Blackouts.NUKE_MAX_RADIUS, 0, 50, Outage.NEVER, 0, -1, 4000, 9000);
        BlackoutWorld.Sweep s = new BlackoutWorld.Sweep(o, true);
        while (!s.built()) s.buildRow();
        Field waiting = BlackoutWorld.Sweep.class.getDeclaredField("waiting"), heap = LongHeapPriorityQueue.class.getDeclaredField("heap");
        waiting.setAccessible(true);
        heap.setAccessible(true);
        long bytes = 8L * ((long[]) heap.get(waiting.get(s))).length;
        int districts = 0;
        while (!s.done()) {
            s.take();
            districts++;
        }
        assertTrue(districts > 100_000 && bytes < 1_500_000, districts + " districts, " + bytes + " bytes");
    }
}
