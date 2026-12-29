package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.map.TerrainTiles;

import java.lang.ref.WeakReference;
import java.nio.FloatBuffer;
import java.util.Arrays;

/**
 * Heights of the land for the shadows of a nuclear ball ({@code ball_shadow.glsl}): three maps on the card round one place of the world, one block a texel over
 * {@value #NEAR} blocks to each side, then {@value #MIDDLE_CELL} and {@value #FAR_CELL} blocks a texel to {@value #FAR}. A texel is the top of what stops light in its column (its own
 * part of a block counted; under water its bed), and each mip level the highest of its four: a ray that passes over a cell of any size skips it in one step.
 * <p>
 * The game's chunks where the client has them, past them the relief of the aiming map ({@link TerrainTiles}); unknown land casts nothing. The maps wrap by their size, so
 * walking reads only what is new, a tile of 16×16 texels at a time, nearest first within the time given; what {@link GroundChanges} says changed is read again.
 * They belong to the world and not to a view: every view of a frame reads the same ones.
 */
final class BallGround {
    private BallGround() {}

    static final int MAPS = 3, TILE = 16, MIDDLE_CELL = 4, FAR_CELL = 16;
    static final int[] CELL = {1, MIDDLE_CELL, FAR_CELL}, SIDE = {1024, 512, 512};
    /** Each map is read this far from its middle, blocks: two tiles short of its half, so that a tile is there before the ray is ({@code BALL_REACH}). */
    static final int NEAR = 480, MIDDLE = 896, FAR = 3584;
    /** Period of all the maps, blocks. */
    static final int PERIOD = 8192;
    static final float UNKNOWN = -10000;
    /** The relief beyond the chunks knows whole blocks only and stands this much lower here: a path or a slab must not shade its neighbours. */
    private static final float WHOLE = .5f;
    /** Water is looked through down to its bed this far. */
    private static final int DEEP = 24;

    private static final Land[] LANDS = {new Land(0), new Land(1), new Land(2)};
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static long changesRead;
    private static Vec3 middle = Vec3.ZERO;
    private static FloatBuffer batch;
    private static int pbo = -1;
    private static float highest = UNKNOWN;
    private static final long GATHERS = 100_000_000L;
    private static long gathered;
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    /** Floats of a tile with its mip levels: 16² + 8² + 4² + 2² + 1. */
    static final int TILE_FLOATS = 341, BATCH = 64;

    /** One map. */
    private static final class Land {
        final int map, cell, side, tiles;
        int texture = -1;
        /** Tile in each slot and its highest texel; tiles from the middle outward as (dx, dz), in tiles. */
        final long[] held;
        final float[] top;
        final java.util.BitSet stale;
        final short[] order;
        /** Middle tile, and how far along {@link #order} everything is read. */
        int tx = Integer.MIN_VALUE, tz, done;
        boolean raised;

        Land(int map) {
            this.map = map; cell = CELL[map]; side = SIDE[map]; tiles = side / TILE;
            held = new long[tiles * tiles]; top = new float[tiles * tiles]; stale = new java.util.BitSet(tiles * tiles);
            order = order(tiles / 2, map == 0 ? 0 : (map == 1 ? NEAR : MIDDLE) / (cell * TILE));
        }

        void forget() { Arrays.fill(held, Long.MIN_VALUE); Arrays.fill(top, UNKNOWN); stale.clear(); done = 0; tx = Integer.MIN_VALUE; raised = true; }
    }

    /** Tiles within {@code half} of the middle, nearest first; the ones inside {@code last}, where a finer map is read, come after all others. */
    static short[] order(int half, int last) {
        record T(int x, int z) {
            int far() { return Math.max(Math.abs(2 * x + 1), Math.abs(2 * z + 1)); }
        }
        java.util.List<T> all = new java.util.ArrayList<>();
        for (int x = -half; x < half; x++) for (int z = -half; z < half; z++) all.add(new T(x, z));
        all.sort(java.util.Comparator.comparing((T t) -> t.far() < 2 * last - 2).thenComparingInt(T::far).thenComparingInt(t -> t.x * t.x + t.z * t.z));
        short[] out = new short[2 * all.size()];
        for (int i = 0; i < all.size(); i++) { out[2 * i] = (short) all.get(i).x; out[2 * i + 1] = (short) all.get(i).z; }
        return out;
    }

    /** Brings the maps round {@code eye}, {@code nanos} of reading at most and a tile at least. */
    static void update(ClientLevel level, Vec3 eye, long nanos) {
        if (level != world.get() || LANDS[0].texture < 0) {
            for (Land l : LANDS) { l.forget(); if (l.texture >= 0) blank(l); }
            world = new WeakReference<>(level); changesRead = GroundChanges.head();
        }
        middle = eye;
        // all is read: what the wave breaks is gathered for a moment, not uploaded a few tiles every frame
        long now = System.nanoTime();
        boolean whole = true;
        for (Land l : LANDS) whole &= l.done == l.held.length && l.tx == Math.floorDiv(Mth.floor(eye.x), l.cell * TILE) && l.tz == Math.floorDiv(Mth.floor(eye.z), l.cell * TILE);
        if (whole && now - gathered < GATHERS) return;
        gathered = now;
        long head = GroundChanges.head();
        if (!GroundChanges.since(changesRead, BallGround::changed)) for (Land l : LANDS) { l.stale.set(0, l.held.length); l.done = 0; }
        changesRead = head;
        long start = System.nanoTime();
        int n = 0;
        packed();
        for (Land l : LANDS) {
            if (l.texture < 0) blank(l);
            int tx = Math.floorDiv(Mth.floor(eye.x), l.cell * TILE), tz = Math.floorDiv(Mth.floor(eye.z), l.cell * TILE);
            if (tx != l.tx || tz != l.tz) {
                boolean jump = l.tx != Integer.MIN_VALUE && Math.max(Math.abs(tx - l.tx), Math.abs(tz - l.tz)) > 2;
                l.tx = tx; l.tz = tz; l.done = 0;
                // farther than the two spare tiles at once: what stands in the slots there is other land
                if (jump) moved(l);
            }
            int in = 0;
            for (; l.done < l.held.length; l.done++) {
                int x = tx + l.order[2 * l.done], z = tz + l.order[2 * l.done + 1], slot = slot(l, x, z);
                long key = key(x, z);
                if (l.held[slot] == key && !l.stale.get(slot)) continue;
                if (n > 0 && System.nanoTime() - start > nanos) break;
                if (in == BATCH) { flush(l, in); in = 0; }
                float top = read(level, l, x, z, in * TILE_FLOATS);
                if (top != l.top[slot]) { l.top[slot] = top; l.raised = true; }
                l.held[slot] = key; l.stale.clear(slot);
                SLOTS[in++] = slot; n++;
            }
            flush(l, in);
            if (l.raised) raise(l);
        }
    }

    /** After a jump: slots of land now out of reach are emptied. */
    private static void moved(Land l) {
        int in = 0;
        for (int k = 0; k < l.held.length; k++) {
            int x = l.tx + l.order[2 * k], z = l.tz + l.order[2 * k + 1], slot = slot(l, x, z);
            if (l.held[slot] == key(x, z) || l.held[slot] == Long.MIN_VALUE) continue;
            for (int i = 0; i < TILE_FLOATS; i++) batch.put(in * TILE_FLOATS + i, UNKNOWN);
            l.held[slot] = Long.MIN_VALUE; l.top[slot] = UNKNOWN; l.raised = true;
            SLOTS[in++] = slot;
            if (in == BATCH) { flush(l, in); in = 0; }
        }
        flush(l, in);
    }

    private static final int[] SLOTS = new int[BATCH];

    private static void changed(int x0, int z0, int x1, int z1) {
        for (Land l : LANDS) {
            int s = l.cell * TILE;
            for (int x = Math.floorDiv(x0, s); x <= Math.floorDiv(x1, s); x++) for (int z = Math.floorDiv(z0, s); z <= Math.floorDiv(z1, s); z++) {
                int slot = slot(l, x, z);
                if (l.held[slot] != key(x, z)) continue;
                l.stale.set(slot); l.done = 0;
            }
        }
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

    private static int slot(Land l, int x, int z) { return Math.floorMod(z, l.tiles) * l.tiles + Math.floorMod(x, l.tiles); }

    /** A tile with its mip levels into the batch at {@code at}; returns its highest texel. */
    private static float read(ClientLevel level, Land l, int tx, int tz, int at) {
        int x0 = tx * l.cell * TILE, z0 = tz * l.cell * TILE;
        LevelChunk chunk = null;
        int cx = Integer.MIN_VALUE, cz = 0;
        for (int j = 0; j < TILE; j++) for (int i = 0; i < TILE; i++) {
            int x = x0 + i * l.cell + l.cell / 2, z = z0 + j * l.cell + l.cell / 2;
            if (x >> 4 != cx || z >> 4 != cz) chunk = level.getChunkSource().getChunkNow(cx = x >> 4, cz = z >> 4);
            batch.put(at + j * TILE + i, chunk != null ? top(chunk, x, z) : relief(x, z));
        }
        return mips(batch, at);
    }

    /** The highest of each four texels, level after level, behind the tile at {@code at}; returns the last. */
    static float mips(FloatBuffer b, int at) {
        int from = at;
        for (int n = TILE; n > 1; n /= 2) {
            int to = from + n * n;
            for (int j = 0; j < n / 2; j++) for (int i = 0; i < n / 2; i++) {
                int k = from + 2 * j * n + 2 * i;
                b.put(to + j * n / 2 + i, Math.max(Math.max(b.get(k), b.get(k + 1)), Math.max(b.get(k + n), b.get(k + n + 1))));
            }
            from = to;
        }
        return b.get(from);
    }

    private static float top(LevelChunk chunk, int x, int z) {
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15), low = chunk.getMinBuildHeight();
        if (y < low) return UNKNOWN;
        BlockState s = chunk.getBlockState(AT.set(x, y, z));
        for (int k = 0; k < DEEP && !s.getFluidState().isEmpty() && SolidShapes.code(s) == 0 && y > low; k++) s = chunk.getBlockState(AT.setY(--y));
        float part = SolidShapes.top(s);
        // glass and the like stop motion, not light: near, the blocks themselves say so, and only the skipping of empty cells must not miss what stands under them
        return y + (part > 0 ? part : 1);
    }

    private static float relief(int x, int z) {
        var h = TerrainTiles.height(x, z);
        if (h.isEmpty()) return UNKNOWN;
        return h.getAsInt() - TerrainTiles.waterDepth(x, z).orElse(0) - WHOLE;
    }

    /** The batch's first {@code n} numbers into the buffer that uploads read from, bound. */
    private static void buffer(int n) {
        if (pbo < 0) pbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, pbo);
        batch.limit(n).position(0);
        // new storage each time: the card may still read the last one
        GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, batch, GL15.GL_STREAM_DRAW);
        batch.clear();
    }

    private static void flush(Land l, int n) {
        if (n == 0) return;
        buffer(n * TILE_FLOATS);
        GlStateManager._bindTexture(l.texture);
        for (int k = 0; k < n; k++) {
            int x = SLOTS[k] % l.tiles * TILE, z = SLOTS[k] / l.tiles * TILE;
            long at = 4L * k * TILE_FLOATS;
            for (int m = 0, s = TILE; s > 0; m++, s /= 2) {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, m, x >> m, z >> m, s, s, GL11.GL_RED, GL11.GL_FLOAT, at);
                at += 4L * s * s;
            }
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    /** Mip levels coarser than a tile, and the highest land of all. By a buffer, as the tiles: from the game's own memory the driver waits until the card has done with the frame before. */
    private static void raise(Land l) {
        l.raised = false;
        float[] from = l.top;
        int at = 0;
        for (int n = l.tiles / 2; n > 0; n /= 2) {
            float[] to = new float[n * n];
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
                int k = 2 * j * 2 * n + 2 * i;
                to[j * n + i] = Math.max(Math.max(from[k], from[k + 1]), Math.max(from[k + 2 * n], from[k + 2 * n + 1]));
            }
            batch.put(at, to); at += n * n;
            from = to;
        }
        buffer(at);
        GlStateManager._bindTexture(l.texture);
        long offset = 0;
        for (int n = l.tiles / 2, m = 5; n > 0; n /= 2, m++) { GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, m, 0, 0, n, n, GL11.GL_RED, GL11.GL_FLOAT, offset); offset += 4L * n * n; }
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        highest = UNKNOWN;
        for (Land any : LANDS) for (float t : any.top) highest = Math.max(highest, t);
    }

    private static void blank(Land l) {
        if (batch == null) batch = MemoryUtil.memAllocFloat(BATCH * TILE_FLOATS);
        boolean first = l.texture < 0;
        if (first) { l.texture = GlStateManager._genTexture(); l.forget(); }
        GlStateManager._bindTexture(l.texture);
        float[] none = new float[l.side * l.side];
        Arrays.fill(none, UNKNOWN);
        int m = 0;
        for (int s = l.side; s > 0; s /= 2) GL11.glTexImage2D(GL11.GL_TEXTURE_2D, m++, GL30.GL_R16F, s, s, 0, GL11.GL_RED, GL11.GL_FLOAT, none);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, m - 1);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
    }

    /** Images follow each other without gaps: the game leaves its own row length behind. */
    static void packed() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    static int texture(int map) { return LANDS[map].texture; }

    /** The highest land known, blocks. */
    static float highest() { return highest; }

    /** The place the maps stand round. */
    static Vec3 middle() { return middle; }

    /** Share of the land within {@code tiles} chunks of the middle that has been read, 0…1. */
    static float read(int tiles) {
        Land l = LANDS[0];
        int all = 4 * tiles * tiles, there = 0;
        for (int k = 0; k < all; k++) {
            int x = l.tx + l.order[2 * k], z = l.tz + l.order[2 * k + 1];
            if (l.held[slot(l, x, z)] == key(x, z)) there++;
        }
        return there / (float) all;
    }

    static String describe() {
        return String.format(java.util.Locale.ROOT, "land read %d of %d, %d of %d, %d of %d tiles, highest %.1f", LANDS[0].done, LANDS[0].held.length, LANDS[1].done, LANDS[1].held.length, LANDS[2].done, LANDS[2].held.length, highest);
    }
}
