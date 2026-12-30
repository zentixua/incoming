package ua.zentix.incoming.work;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChunkDeliveryTest {
    /** What was owed to those who left waits for them, but not for every player who ever came by. */
    @Test
    void keepsWhatIsOwedToTheLastWhoLeft() {
        ChunkDelivery d = new ChunkDelivery();
        UUID[] who = new UUID[ChunkDelivery.AWAY_MOST + 10];
        for (int i = 0; i < who.length; i++) {
            who[i] = new UUID(0, i);
            d.left(who[i], new LongLinkedOpenHashSet(new long[]{i}));
            // the first one comes and goes all the time
            d.left(who[0], new LongLinkedOpenHashSet(new long[]{100 + i}));
        }
        assertTrue(d.keeps(who[0]), "one who has just left is forgotten");
        assertFalse(d.keeps(who[1]), "one who left first of all is still kept");
        int kept = 0;
        for (UUID u : who) if (d.keeps(u)) kept++;
        assertEquals(ChunkDelivery.AWAY_MOST, kept);
    }

    /** A chunk goes whole exactly where its deltas would cost the client more than the whole chunk. */
    @Test
    void wholeFromWhereDeltasCostMore() {
        int n = ChunkDelivery.WHOLE_FROM;
        assertTrue((long) n * ChunkDelivery.POSITION_NANOS >= ChunkDelivery.CHUNK_NANOS, n + " positions cost less than a chunk");
        assertTrue((long) (n - 1) * ChunkDelivery.POSITION_NANOS < ChunkDelivery.CHUNK_NANOS, (n - 1) + " positions already cost a chunk");
        assertFalse(ChunkDelivery.whole(n - 1));
        assertTrue(ChunkDelivery.whole(n));
        assertFalse(ChunkDelivery.whole(1), "a lone broken pane stays a delta");
    }

    /** A viewer gets as many whole chunks a tick as vanilla's 7 ms client chunk budget holds, and waits at most 1 s. */
    @Test
    void perTickFillsTheClientChunkBudget() {
        assertTrue(ChunkDelivery.PER_TICK * ChunkDelivery.CHUNK_NANOS <= ChunkDelivery.CLIENT_TICK_NANOS);
        assertTrue((ChunkDelivery.PER_TICK + 1) * ChunkDelivery.CHUNK_NANOS > ChunkDelivery.CLIENT_TICK_NANOS);
        assertEquals(12, ChunkDelivery.PER_TICK);
        assertEquals(20, ChunkDelivery.READY_LIMIT, "ruins in view: p99 1 s behind their wave");
        assertTrue(ChunkDelivery.READY_LIMIT < ChunkDelivery.HOLD_LIMIT, "a ready chunk must go while its light broadcast is still held");
        assertEquals(2 * ChunkDelivery.PER_TICK, ChunkDelivery.LATE_PER_TICK, "late chunks: twice the budget, 14 ms of client time");
    }

    /** Only what is well to the side or behind, and not near, waits for a look; yaw 0 looks along +z. */
    @Test
    void outOfSightIsBesideOrBehindAndFar() {
        assertFalse(ChunkDelivery.unseen(0, 200, 0, 0), "ahead");
        assertFalse(ChunkDelivery.unseen(170, 100, 0, 0), "60 degrees aside: at the edge of a wide view");
        assertTrue(ChunkDelivery.unseen(200, 0, 0, 0), "square aside");
        assertTrue(ChunkDelivery.unseen(0, -200, 0, 0), "behind");
        assertFalse(ChunkDelivery.unseen(200, 0, -90, 0), "yaw -90 looks along +x");
        assertFalse(ChunkDelivery.unseen(0, -40, 0, 0), "near");
        assertFalse(ChunkDelivery.unseen(0, -200, 0, 60), "a steep look sees all round");
        assertTrue(ChunkDelivery.UNSEEN_LIMIT + ChunkDelivery.READY_LIMIT < ChunkDelivery.HOLD_LIMIT, "it goes while its light broadcast is still held");
    }

    /** The GameTest seam restores the threshold it replaced. */
    @Test
    void seamRestores() {
        int was = ChunkDelivery.wholeFrom(Integer.MAX_VALUE);
        try {
            assertFalse(ChunkDelivery.whole(100_000));
        } finally {
            ChunkDelivery.wholeFrom(was);
        }
        assertTrue(ChunkDelivery.whole(ChunkDelivery.WHOLE_FROM));
    }
}
