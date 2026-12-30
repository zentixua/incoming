package ua.zentix.incoming.client.far;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.world.level.ChunkPos;

import java.util.List;

/**
 * Where the client's knowledge of the ground changed: a client chunk arrived or changed a block, a distant-terrain source
 * (LSS, Voxy, DH) reported a changed chunk or data it first holds, a terrain-map tile got new terrain. Ground surveys that keep what they read
 * ({@code PallGround}, {@code FireStorm}) read each sample once and read it again only where this log says its ground changed or
 * first became known; without the log they reread every sample every few seconds for each live detonation.
 * <p>
 * One append-only ring of block rectangles with a running sequence: a reader keeps the sequence it has read up to and asks
 * {@link #since} for the rest. A reader that fell more than {@link #CAPACITY} entries behind (or any reader after {@link #all})
 * gets {@code false} and treats its whole area as changed. Block changes are merged per chunk per client tick. Game thread only.
 */
public final class GroundChanges {
    /** Entries kept: a reader behind by more resurveys everything once. */
    static final int CAPACITY = 4096;
    /** The land there may be higher or lower than before: not where only what it is made of changed. */
    private static final boolean[] HEIGHTS = new boolean[CAPACITY];
    private static final int[] X0 = new int[CAPACITY], Z0 = new int[CAPACITY], X1 = new int[CAPACITY], Z1 = new int[CAPACITY];
    /** Entries written so far; entry n sits at n % CAPACITY. */
    private static long head;
    /** Sequence just past the last {@link #all}: readers before it resurvey everything. */
    private static long wholeAt;
    /** Chunks logged this tick, and their entry: block changes come one block at a time, and are one entry until a reader has passed it. */
    private static final Long2LongOpenHashMap THIS_TICK = new Long2LongOpenHashMap(), SAME_THIS_TICK = new Long2LongOpenHashMap(), TILES_THIS_TICK = new Long2LongOpenHashMap();
    /** Up to here some reader may have read. */
    private static long read;

    static {
        for (Long2LongOpenHashMap m : List.of(THIS_TICK, SAME_THIS_TICK, TILES_THIS_TICK)) m.defaultReturnValue(-1);
    }

    /** It has an entry nobody has read yet. Readers go by frames, several to a tick: what changes again after one of them has looked is told again, or that one would keep a house that is gone. */
    private static boolean told(Long2LongOpenHashMap logged, long key) {
        return logged.get(key) >= read;
    }

    @FunctionalInterface
    public interface Sink {
        /** Ground in blocks [x0, x1] × [z0, z1] (inclusive) changed or first became known. */
        void changed(int x0, int z0, int x1, int z1);
    }

    private GroundChanges() {}

    /** The sequence a new reader starts from (it surveys everything once anyway). */
    public static long head() {
        return read = head;
    }

    /** A client tick begins: block changes in the same chunk merge into one entry per tick. */
    public static void tick() {
        THIS_TICK.clear();
        SAME_THIS_TICK.clear();
        TILES_THIS_TICK.clear();
    }

    /** Chunk (chunk coordinates) changed or arrived. */
    public static void chunk(int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (told(THIS_TICK, key)) return;
        THIS_TICK.put(key, head);
        area(chunkX << 4, chunkZ << 4, (chunkX << 4) + 15, (chunkZ << 4) + 15);
    }

    /** Chunk sent again, its surface everywhere as it was: a lawn burnt by a flash. */
    public static void sameHeights(int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (told(THIS_TICK, key) || told(SAME_THIS_TICK, key)) return;
        SAME_THIS_TICK.put(key, head);
        area(chunkX << 4, chunkZ << 4, (chunkX << 4) + 15, (chunkZ << 4) + 15);
        HEIGHTS[(int) ((head - 1) % CAPACITY)] = false;
    }

    /** The {@code size}-block square (a terrain-map tile of level 0) holding chunk (chunkX, chunkZ) changed. */
    public static void tile(int chunkX, int chunkZ, int size) {
        int x0 = Math.floorDiv(chunkX << 4, size) * size, z0 = Math.floorDiv(chunkZ << 4, size) * size;
        long key = ChunkPos.asLong(x0 / size, z0 / size);
        if (told(TILES_THIS_TICK, key)) return;
        TILES_THIS_TICK.put(key, head);
        area(x0, z0, x0 + size - 1, z0 + size - 1);
    }

    /** A block changed in a client chunk. */
    public static void block(int x, int z) {
        chunk(x >> 4, z >> 4);
    }

    /** Blocks [x0, x1] × [z0, z1] (inclusive) changed or first became known. */
    public static void area(int x0, int z0, int x1, int z1) {
        int i = (int) (head % CAPACITY);
        X0[i] = x0;
        Z0[i] = z0;
        X1[i] = x1;
        Z1[i] = z1;
        HEIGHTS[i] = true;
        head++;
    }

    /** Everything may have changed (a source reloaded its store, world change): every reader resurveys once. */
    public static void all() {
        whole();
    }

    /** An empty entry marks the point: readers that stand before it resurvey, readers that stand at the head after it do not. */
    private static void whole() {
        area(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        wholeAt = head;
    }

    /**
     * Entries from {@code from} to the head into {@code sink}; false — the reader missed entries (too far behind, or {@link #all}
     * since): treat the whole area as changed. Either way the reader then stands at {@link #head}.
     */
    public static boolean since(long from, Sink sink) {
        return since(from, false, sink);
    }

    /** The same for a reader that keeps heights alone. */
    public static boolean heightsSince(long from, Sink sink) {
        return since(from, true, sink);
    }

    private static boolean since(long from, boolean heights, Sink sink) {
        read = head;
        if (from < wholeAt || head - from > CAPACITY) return false;
        for (long n = from; n < head; n++) {
            int i = (int) (n % CAPACITY);
            if (!heights || HEIGHTS[i]) sink.changed(X0[i], Z0[i], X1[i], Z1[i]);
        }
        return true;
    }

    /** World exit: nothing carries over (detonations of the old world are gone). */
    public static void reset() {
        THIS_TICK.clear();
        SAME_THIS_TICK.clear();
        TILES_THIS_TICK.clear();
        whole();
    }
}
