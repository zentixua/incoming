package ua.zentix.incoming.util;

import ua.zentix.world.Made;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Height map from chunk file ({@link TerrainSurvey#decode}): packaging as in {@code Heightmap} world −64..320 (9 bit on
 *  column, value - first air minus bottom of the world, column {@code x + 16 z}); You can only trust the final blocks
 *  in the format 1.18 and newer with the length of the height of the world.
 */
class TerrainSurveyTest {
    private static final int MIN_Y = -64, HEIGHT = 384;

    /** Chunk file, as {@code ChunkSerializer} writes it: status and height map {@code MOTION_BLOCKING}. */
    private static CompoundTag chunk(String status, int[] firstAir, int height) {
        SimpleBitStorage storage = new SimpleBitStorage(Mth.ceillog2(height + 1), 256);
        for (int i = 0; i < 256; i++) storage.set(i, firstAir[i] - MIN_Y);
        CompoundTag maps = new CompoundTag();
        maps.putLongArray(Heightmap.Types.MOTION_BLOCKING.getSerializationKey(), storage.getRaw());
        CompoundTag tag = new CompoundTag();
        tag.putString("Status", status);
        tag.put("Heightmaps", maps);
        return tag;
    }

    private static int[] hill() {
        int[] y = new int[256];
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) y[x + z * 16] = 64 + x * 3 + z - (x == 15 && z == 0 ? 128 : 0);
        return y;
    }

    @Test
    void fullChunkGivesItsHeights() {
        int[] y = hill();
        y[255] = 320; // top of the world: first air over the last block
        y[0] = MIN_Y; // empty column: air from the very bottom
        assertArrayEquals(y, TerrainSurvey.decode(chunk("minecraft:full", y, HEIGHT), Heightmap.Types.MOTION_BLOCKING, MIN_Y, HEIGHT));
    }

    @Test
    void belowZeroRetrogenKeepsAlreadyShiftedHeightmap() {
        int[] y = hill();
        CompoundTag tag = chunk("minecraft:empty", y, HEIGHT);
        CompoundTag retrogen = new CompoundTag();
        retrogen.putString("target_status", "minecraft:heightmaps");
        tag.put("below_zero_retrogen", retrogen);
        assertEquals(Made.FINAL, Made.of(tag));
        // 1.18 ChunkHeightAndBiomeFix has already shifted these values to the new world bottom.
        assertArrayEquals(y, TerrainSurvey.decode(tag, Heightmap.Types.MOTION_BLOCKING, MIN_Y, HEIGHT));
    }

    @Test
    void untrustedHeightsAreRejected() {
        int[] y = hill();
        // undergenerated: heightmap without decorations and buildings
        assertNull(TerrainSurvey.decode(chunk("minecraft:features", y, HEIGHT), Heightmap.Types.MOTION_BLOCKING, MIN_Y, HEIGHT));
        // another type of map is not recorded in the file
        assertNull(TerrainSurvey.decode(chunk("minecraft:full", y, HEIGHT), Heightmap.Types.WORLD_SURFACE, MIN_Y, HEIGHT));
        // length not according to the height of the world (the world was of a different height): packaging with a different number of bits
        assertNull(TerrainSurvey.decode(chunk("minecraft:full", y, 4064), Heightmap.Types.MOTION_BLOCKING, MIN_Y, HEIGHT));
        // format up to 1.18: heights from another bottom of the world
        CompoundTag old = chunk("minecraft:full", y, HEIGHT);
        CompoundTag level = new CompoundTag();
        level.putString("Status", "full");
        old.remove("Status");
        old.put("Level", level);
        assertNull(TerrainSurvey.decode(old, Heightmap.Types.MOTION_BLOCKING, MIN_Y, HEIGHT));
    }

    /**
     * Relief of the generator by nodes through {@link TerrainSurvey#GENERATOR_STEP}: column - the largest of the four nodes of its
     *  cell (an upper estimate for the slope between the nodes); nodes on the edge of a chunk are shared with a neighbor.
     */
    @Test
    void generatorCellTakesHighestOfFourNodes() {
        int step = TerrainSurvey.GENERATOR_STEP;
        // upward slope to +x per block per block and peak at node (8, 16)
        java.util.function.IntBinaryOperator node = (x, z) -> x == 8 && z == 16 ? 200 : 60 + x;
        TerrainSurvey.Heights y = new TerrainSurvey.Heights(TerrainSurvey.cells(0, 0, node), Terrain.Source.GENERATOR, 0);
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                int i = x / step * step, j = z / step * step;
                int expect = Math.max(Math.max(node.applyAsInt(i, j), node.applyAsInt(i + step, j)),
                        Math.max(node.applyAsInt(i, j + step), node.applyAsInt(i + step, j + step)));
                assertEquals(expect, y.applyAsInt(x, z), "column " + x + ", " + z);
            }
        // cells that touch the peak see its entirety
        assertEquals(200, y.applyAsInt(3, 12));
        assertEquals(200, y.applyAsInt(-4, 28));
        assertEquals(76, y.applyAsInt(12, 3));
        assertEquals(200, y.top());
    }

    private static final Heightmap.Types TYPE = Heightmap.Types.MOTION_BLOCKING;

    @Test
    void generatorQueueIsBoundedAndDemandPromotesAnExistingPrefetch() {
        TerrainSurvey.Orders jobs = new TerrainSurvey.Orders();
        TerrainSurvey.Order first = new TerrainSurvey.Order(TYPE, 1, false, 0);
        TerrainSurvey.Order needed = new TerrainSurvey.Order(TYPE, 2, false, 0);
        assertTrue(jobs.add(first));
        assertTrue(jobs.add(needed));
        for (int i = 2; i < TerrainSurvey.MAX_QUEUED; i++)
            assertTrue(jobs.add(new TerrainSurvey.Order(TYPE, i + 1, false, 0)));
        assertFalse(jobs.add(new TerrainSurvey.Order(TYPE, -1, true, 0)));
        jobs.promote(needed);
        assertEquals(TerrainSurvey.MAX_QUEUED, jobs.size());
        assertSame(needed, jobs.poll(), "the chunk you need now is bypassing the pre-order queue");
        assertSame(first, jobs.poll(), "inside priority - FIFO");
        jobs.remove(needed);
        jobs.remove(first);
        assertEquals(TerrainSurvey.MAX_QUEUED - 2, jobs.size());
    }

    @Test
    void totalPendingIncludesJobsAlreadyWaitingForGenerator() {
        TerrainSurvey survey = new TerrainSurvey();
        for (int i = 0; i < TerrainSurvey.MAX_QUEUED / 2; i++) assertNotNull(survey.order(TYPE, i, false, 0));
        assertNull(survey.order(TYPE, -1, false, 0), "pre-order leaves room for sensor issues");
        for (int i = TerrainSurvey.MAX_QUEUED / 2; i < TerrainSurvey.MAX_QUEUED; i++)
            assertNotNull(survey.order(TYPE, i, true, 0));
        assertNull(survey.order(TYPE, -1, true, 0));
        assertEquals(TerrainSurvey.MAX_QUEUED, survey.pendingCount());
        survey.invalidate(0);
        assertNotNull(survey.order(TYPE, -1, true, 0), "cancellation frees up space");
    }

    /** A preorder repeated needs no look into the game's tables: known, waiting (its lease goes on) or not taken while the queue is full. */
    @Test
    void repeatedPreorderIsSettledByTheSurveyItself() {
        TerrainSurvey survey = new TerrainSurvey();
        assertFalse(survey.settled(TYPE, 3, 4, 0));
        TerrainSurvey.Order waiting = survey.order(TYPE, ChunkPos.asLong(3, 4), false, 0);
        assertTrue(survey.settled(TYPE, 3, 4, 40));
        assertEquals(40, waiting.asked);
        survey.remember(TYPE, ChunkPos.asLong(5, 4), heights());
        assertTrue(survey.settled(TYPE, 5, 4, 40));
        assertFalse(survey.settled(TYPE, 6, 4, 40));
        for (int i = 1; i < TerrainSurvey.MAX_QUEUED / 2; i++) survey.order(TYPE, ChunkPos.asLong(i, -9), false, 0);
        assertTrue(survey.settled(TYPE, 6, 4, 40));
    }

    @Test
    void unloadInvalidatesEveryTypeAndLateAnswerCannotReplaceItsMap() {
        TerrainSurvey survey = new TerrainSurvey();
        TerrainSurvey.Order motion = survey.order(TYPE, 12, false, 0);
        TerrainSurvey.Order surface = survey.order(Heightmap.Types.WORLD_SURFACE, 12, true, 0);
        survey.invalidate(12); // the same before checking the completeness of the chunk / hasPrimedHeightmap
        assertEquals(0, survey.pendingCount());
        int[] fresh = hill();
        survey.remember(TYPE, 12, new TerrainSurvey.Heights(fresh, Terrain.Source.DISK, 100));
        survey.finish(motion, new int[256], Terrain.Source.GENERATOR, false);
        survey.finish(surface, new int[256], Terrain.Source.DISK, false);
        survey.publish(101, c -> false);
        TerrainSurvey.Heights held = survey.cached(TYPE, 12, 101);
        for (int i = 0; i < 256; i++) assertEquals(fresh[i], held.applyAsInt(i & 15, i >> 4));
        assertEquals(java.util.Arrays.stream(fresh).max().orElseThrow(), held.top());
        assertNull(survey.cached(Heightmap.Types.WORLD_SURFACE, 12, 101));
        assertEquals(0, survey.pendingCount());
    }

    @Test
    void generatorFailureStaysUnknownUntilRetryEvenWhenAskedEveryTick() {
        TerrainSurvey survey = new TerrainSurvey();
        TerrainSurvey.Order job = survey.order(TYPE, 5, true, 0);
        survey.finish(job, null, Terrain.Source.UNKNOWN, true);
        assertNull(survey.cached(TYPE, 5, 100), "the answer is not visible in the middle of the tick");
        survey.publish(100, c -> false);
        assertEquals(0, survey.pendingCount());
        for (int tick = 100; tick < 100 + TerrainSurvey.RETRY_TICKS; tick++) {
            TerrainSurvey.Heights h = survey.cached(TYPE, 5, tick);
            assertNotNull(h);
            assertFalse(h.known());
            assertEquals(Terrain.Source.UNKNOWN, h.source);
            h.used = tick; // at updates the last request; it does not renew retryAt
        }
        assertNull(survey.cached(TYPE, 5, 100 + TerrainSurvey.RETRY_TICKS));
        assertNotNull(survey.order(TYPE, 5, true, 0));
    }

    private static TerrainSurvey.Heights heights() {
        return new TerrainSurvey.Heights(hill(), Terrain.Source.DISK, 100);
    }

    /** Number of a chunk in a square of ground. */
    private static long chunk(int i) {
        return ChunkPos.asLong(i % 400, i / 400);
    }

    /** Fills it with chunks read from the disk until the one used longest ago, the first, makes room; how many it was given. */
    private static int fill(TerrainSurvey survey) {
        for (int i = 0; ; i++) {
            survey.remember(TYPE, chunk(i), heights());
            if (survey.cached(TYPE, chunk(0), 100) == null) return i + 1;
        }
    }

    @Test
    void unloadCacheIsBoundedWithoutWaitingForPeriodicCleanup() {
        TerrainSurvey survey = new TerrainSurvey();
        int given = fill(survey);
        assertTrue((long) given * heights().weight() <= TerrainSurvey.MAX_HELD + heights().weight(), "held " + given);
        assertTrue(given > 45_000, "room for " + given);
        assertNotNull(survey.cached(TYPE, chunk(given / 2), 100));
        assertNotNull(survey.cached(TYPE, chunk(given - 1), 100));
    }

    @Test
    void frequentlyReadHeightsSurviveUnrelatedChunkUnloads() {
        TerrainSurvey survey = new TerrainSurvey();
        int full = fill(survey);
        int later = 100 + TerrainSurvey.RENEW_TICKS;
        // the oldest now; what comes takes the place of those after it
        int oldest = 0;
        while (survey.cached(TYPE, chunk(oldest), 100) == null) oldest++;
        assertNotNull(survey.cached(TYPE, chunk(oldest), later));
        for (int i = full; i < full + 20; i++) survey.remember(TYPE, chunk(i), heights());
        assertNotNull(survey.cached(TYPE, chunk(oldest), later), "active flight does not lose already known terrain due to someone else's unloading");
        assertNull(survey.cached(TYPE, chunk(oldest + 1), later), "a map that has not been read for a long time is forced out");
    }

    /** An answer that comes for a chunk in memory is not kept: it would be read in place of the chunk's own heights, which change. */
    @Test
    void answerForALoadedChunkIsDropped() {
        TerrainSurvey survey = new TerrainSurvey();
        for (int c = 1; c <= 2; c++) survey.finish(survey.order(TYPE, c, true, 0), hill(), Terrain.Source.DISK, false);
        survey.publish(100, c -> c == 1);
        assertNull(survey.held(TYPE, 1, 0, 101));
        assertNotNull(survey.held(TYPE, 2, 0, 101));
        assertEquals(0, survey.pendingCount());
    }

    /** A raid from all sides goes on over the ground it has asked for: every chunk is made once, not again each time it is flown over. */
    @Test
    void groundOfAGreatRaidStaysKnown() {
        TerrainSurvey survey = new TerrainSurvey();
        int chunks = 130_000;
        for (int i = 0; i < chunks; i++) survey.remember(TYPE, chunk(i), new TerrainSurvey.Heights(new int[]{64, 65, 66, 67}, Terrain.Source.GENERATOR, 100));
        for (int i = 0; i < chunks; i++) assertNotNull(survey.held(TYPE, i % 400, i / 400, 101), "forgotten: " + i);
    }

    /** An order lives while flights ask for it: repeats inside the lease keep it, silence drops it at the next sweep. */
    @Test
    void ordersLiveWhileAskedAndExpireWithoutDemand() {
        TerrainSurvey survey = new TerrainSurvey();
        TerrainSurvey.Order kept = survey.order(TYPE, 1, false, 0);
        TerrainSurvey.Order dropped = survey.order(TYPE, 2, true, 0);
        int last = 0;
        for (int tick = TerrainSurvey.RENEW_TICKS; tick <= 10 * TerrainSurvey.RENEW_TICKS; tick += TerrainSurvey.RENEW_TICKS) {
            assertSame(kept, survey.order(TYPE, 1, false, tick), "a repeat ask renews the waiting order");
            survey.expire(tick);
            last = tick;
        }
        assertEquals(1, survey.pendingCount(), "only the order nobody asked again expired");
        assertSame(kept, survey.order(TYPE, 1, false, last));
        assertNotSame(dropped, survey.order(TYPE, 2, true, last), "an expired chunk asked again gets a new order");
        survey.expire(last + TerrainSurvey.LEASE_TICKS);
        assertEquals(2, survey.pendingCount(), "asked exactly a lease ago: still needed");
        survey.expire(last + TerrainSurvey.LEASE_TICKS + 1);
        assertEquals(0, survey.pendingCount(), "flights gone: nothing left to read or generate");
    }

    /** A raid's backlog of orders whose flights landed neither fills the queue nor delays a new sensor query. */
    @Test
    void staleBacklogNeitherBlocksNorDelaysNewQueries() {
        TerrainSurvey.Orders jobs = new TerrainSurvey.Orders();
        for (int i = 0; i < TerrainSurvey.MAX_QUEUED; i++) assertTrue(jobs.add(new TerrainSurvey.Order(TYPE, i, i % 2 == 0, 0)));
        TerrainSurvey.Order live = new TerrainSurvey.Order(TYPE, 100_000, true, 0);
        assertFalse(jobs.add(live), "the full queue refuses");
        TerrainSurvey.Order renewed = new TerrainSurvey.Order(TYPE, 1, false, 0);
        long now = 10 * TerrainSurvey.RENEW_TICKS;
        assertEquals(TerrainSurvey.MAX_QUEUED, jobs.expire(now - TerrainSurvey.LEASE_TICKS).size());
        assertEquals(0, jobs.size());
        live.asked = now;
        renewed.asked = now;
        assertTrue(jobs.add(renewed));
        assertTrue(jobs.add(live));
        assertSame(live, jobs.poll(), "the sensor query is served first");
        assertSame(renewed, jobs.poll());
    }

    /** Expiry keeps the first-ask order of the orders still asked for, in both queues. */
    @Test
    void expiryKeepsFirstAskOrderOfLiveOrders() {
        TerrainSurvey.Orders jobs = new TerrainSurvey.Orders();
        TerrainSurvey.Order a = new TerrainSurvey.Order(TYPE, 1, true, 50), b = new TerrainSurvey.Order(TYPE, 2, true, 0),
                c = new TerrainSurvey.Order(TYPE, 3, true, 60), d = new TerrainSurvey.Order(TYPE, 4, false, 0),
                e = new TerrainSurvey.Order(TYPE, 5, false, 70);
        for (TerrainSurvey.Order o : List.of(a, b, c, d, e)) assertTrue(jobs.add(o));
        assertEquals(List.of(b, d), jobs.expire(10));
        assertSame(a, jobs.poll());
        assertSame(c, jobs.poll());
        assertSame(e, jobs.poll());
        assertNull(jobs.poll());
    }

    /** The corridor ordered ahead is every chunk of the line with its eight neighbours, first met in the same order, and few of them twice. */
    @Test
    void corridorIsTheLineWithItsNeighbours() {
        SplittableRandom r = new SplittableRandom(3);
        for (int i = 0; i < 300; i++) {
            Vec3 from = new Vec3(r.nextDouble(-500, 500), 0, r.nextDouble(-500, 500));
            Vec3 to = i % 10 == 0 ? from : from.add(r.nextDouble(-1024, 1024), 0, i % 10 == 1 ? 0 : r.nextDouble(-1024, 1024));
            Set<ChunkPos> all = new LinkedHashSet<>();
            int[] steps = {0};
            GridWalk.walk(from.x, from.z, to.x, to.z, 16, (cx, cz) -> {
                steps[0]++;
                for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) all.add(new ChunkPos(x, z));
                return true;
            });
            List<ChunkPos> asked = new ArrayList<>();
            TerrainSurvey.corridor(from, to, (x, z) -> asked.add(new ChunkPos(x, z)));
            assertEquals(List.copyOf(all), List.copyOf(new LinkedHashSet<>(asked)), from + " to " + to);
            assertEquals(6 + 3 * steps[0], asked.size(), "nine at the first step, three at every other");
        }
    }
}
