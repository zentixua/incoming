package ua.zentix.incoming.client.far;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Where the client's knowledge of the ground changed: a client chunk arrived or its surface changed ({@link #look}), a distant-terrain source
 * (LSS, Voxy, DH) reported a changed chunk or data it first holds, a terrain-map tile got new terrain. Ground surveys that keep what they read
 * ({@code PallGround}, {@code FireStorm}) read each sample once and read it again only where this log says its ground changed or
 * first became known; without the log they reread every sample every few seconds for each live detonation.
 * <p>
 * One append-only ring of block rectangles with a running sequence: a reader keeps the sequence it has read up to and asks
 * {@link #since} for the rest. A reader that fell more than {@link #CAPACITY} entries behind (or any reader after {@link #all})
 * gets {@code false} and treats its whole area as changed. Changes are merged per chunk per client tick. Game thread only.
 */
public final class GroundChanges {
    /** Entries kept: a reader behind by more resurveys everything once. */
    static final int CAPACITY = 4096;
    private static final int[] X0 = new int[CAPACITY], Z0 = new int[CAPACITY], X1 = new int[CAPACITY], Z1 = new int[CAPACITY];
    /** Entries written so far; entry n sits at n % CAPACITY. */
    private static long head;
    /** Sequence just past the last {@link #all}: readers before it resurvey everything. */
    private static long wholeAt;
    /** Chunks already logged this tick (block changes come one block at a time). */
    private static final LongOpenHashSet THIS_TICK = new LongOpenHashSet(), TILES_THIS_TICK = new LongOpenHashSet();

    @FunctionalInterface
    public interface Sink {
        /** Ground in blocks [x0, x1] × [z0, z1] (inclusive) changed or first became known. */
        void changed(int x0, int z0, int x1, int z1);
    }

    private GroundChanges() {}

    /** The sequence a new reader starts from (it surveys everything once anyway). */
    public static long head() {
        return head;
    }

    /** A client tick begins: changes in the same chunk merge into one entry per tick. */
    public static void tick() {
        THIS_TICK.clear();
        TILES_THIS_TICK.clear();
    }

    /** Chunk (chunk coordinates) changed or arrived. */
    public static void chunk(int chunkX, int chunkZ) {
        if (!THIS_TICK.add(ChunkPos.asLong(chunkX, chunkZ))) return;
        area(chunkX << 4, chunkZ << 4, (chunkX << 4) + 15, (chunkZ << 4) + 15);
    }

    /** The {@code size}-block square (a terrain-map tile of level 0) holding chunk (chunkX, chunkZ) changed. */
    public static void tile(int chunkX, int chunkZ, int size) {
        int x0 = Math.floorDiv(chunkX << 4, size) * size, z0 = Math.floorDiv(chunkZ << 4, size) * size;
        if (!TILES_THIS_TICK.add(ChunkPos.asLong(x0 / size, z0 / size))) return;
        area(x0, z0, x0 + size - 1, z0 + size - 1);
    }

    /** Each client chunk's surface and column heights as last looked at, by chunk position. */
    private static final Long2LongOpenHashMap SEEN = new Long2LongOpenHashMap(), HEIGHTS = new Long2LongOpenHashMap();
    /** Time a tick's look takes at most, ns; the ticks a turn over the drawn chunks takes at least. */
    private static final long LOOK_NANOS = 250_000;
    private static final int TURN_TICKS = 40;
    /** Ticks a turn over the drawn chunks' heights takes. */
    private static final int HEIGHTS_TICKS = 4;
    private static int lookAt, heightsAt;

    /**
     * Looks at some of the client's chunks in turn, and logs those whose surface is not what it was: the game tells no event of a block the
     * server changed, and the surveys read the top of each column, so the tops are compared. The heights alone (a crater, a fallen building), which the game keeps ready, are compared
     * every {@value #HEIGHTS_TICKS} ticks; the blocks too in about {@value #TURN_TICKS} ticks (more at a large render distance: a quarter of a
     * millisecond a tick at most). Called only while a detonation is shown. A chunk seen for the first time counts as changed once (a change since its arrival would be missed).
     */
    public static void look(ClientLevel level, int centreX, int centreZ, int radius) {
        int side = 2 * radius + 1, n = (side * side + TURN_TICKS - 1) / TURN_TICKS;
        for (int k = (side * side + HEIGHTS_TICKS - 1) / HEIGHTS_TICKS; k > 0; k--) {
            heightsAt = (heightsAt + 1) % (side * side);
            int x = centreX - radius + heightsAt % side, z = centreZ - radius + heightsAt / side;
            LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk != null) seen(HEIGHTS, x, z, heights(chunk), false);
        }
        long until = System.nanoTime() + LOOK_NANOS;
        for (int k = 0; k < n && System.nanoTime() < until; k++) {
            lookAt = (lookAt + 1) % (side * side);
            int x = centreX - radius + lookAt % side, z = centreZ - radius + lookAt / side;
            LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk != null) seen(SEEN, x, z, surface(chunk), true);
        }
    }

    /** Chunk (x, z) shows {@code now}; {@code last} keeps what it showed. {@code first}: one never looked at counts as changed. */
    static void seen(Long2LongOpenHashMap last, int x, int z, long now, boolean first) {
        long key = ChunkPos.asLong(x, z);
        boolean known = last.containsKey(key);
        long before = last.put(key, now);
        if (known ? before != now : first) chunk(x, z);
    }

    /** The heights of a chunk's columns in one number. */
    static long heights(ChunkAccess chunk) {
        long h = 1;
        for (long v : chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData()) h = h * 31 + v;
        for (long v : chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING).getRawData()) h = h * 31 + v;
        return h;
    }

    /** The heights and blocks of a chunk's column tops, and of the tops that block motion below plants, in one number. */
    static long surface(ChunkAccess chunk) {
        long h = 1;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4, top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), solid = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            h = h * 31 + top;
            h = h * 31 + Block.BLOCK_STATE_REGISTRY.getId(chunk.getBlockState(at.set(x0 + x, top, z0 + z)));
            if (solid == top) continue;
            h = h * 31 + solid;
            h = h * 31 + Block.BLOCK_STATE_REGISTRY.getId(chunk.getBlockState(at.set(x0 + x, solid, z0 + z)));
        }
        return h;
    }

    /** Blocks [x0, x1] × [z0, z1] (inclusive) changed or first became known. */
    public static void area(int x0, int z0, int x1, int z1) {
        int i = (int) (head % CAPACITY);
        X0[i] = x0;
        Z0[i] = z0;
        X1[i] = x1;
        Z1[i] = z1;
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
        if (from < wholeAt || head - from > CAPACITY) return false;
        for (long n = from; n < head; n++) {
            int i = (int) (n % CAPACITY);
            sink.changed(X0[i], Z0[i], X1[i], Z1[i]);
        }
        return true;
    }

    /** World exit: nothing carries over (detonations of the old world are gone). */
    public static void reset() {
        SEEN.clear();
        HEIGHTS.clear();
        THIS_TICK.clear();
        TILES_THIS_TICK.clear();
        whole();
    }
}
