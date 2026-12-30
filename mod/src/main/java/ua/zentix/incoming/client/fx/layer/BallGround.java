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
import java.nio.ShortBuffer;
import java.util.Arrays;

/**
 * Heights of the land for the shadows of a nuclear ball ({@code ball_shadow.glsl}): three maps on the card round one place of the world, one block a texel over
 * {@value #NEAR} blocks to each side, then {@value #MIDDLE_CELL} and {@value #FAR_CELL} blocks a texel to {@value #FAR}. A texel is the top of what stops light in its column (its own
 * part of a block counted; under water its bed), and each mip level the highest of its four: a ray that passes over a cell of any size skips it in one step.
 * <p>
 * The game's chunks where the client has them, past them the relief of the aiming map ({@link TerrainTiles}); unknown land casts nothing. The maps wrap by their size, so
 * walking reads only what is new, a tile of 16×16 texels at a time, nearest first within the time given; what {@link GroundChanges} says changed is read again.
 * They belong to the world and not to a view: every view of a frame reads the same ones. Heights are kept and sent as the card holds them, in 16 bits.
 */
final class BallGround {
    private BallGround() {}

    static final int TILE = 16, MIDDLE_CELL = 4, FAR_CELL = 16;
    static final int[] CELL = {1, MIDDLE_CELL, FAR_CELL}, SIDE = {1024, 512, 512};
    /** Each map is read this far from its middle, blocks: two tiles short of its half, so that a tile is there before the ray is ({@code BALL_REACH}). */
    static final int NEAR = 480, MIDDLE = 896, FAR = 3584;
    /** Period of all the maps, blocks. */
    static final int PERIOD = 8192;
    static final float UNKNOWN = -10000;
    /** {@link #UNKNOWN} as the card holds it. */
    private static final short NOTHING = Float.floatToFloat16(UNKNOWN);
    /** The relief beyond the chunks knows whole blocks only and stands this much lower here: a path or a slab must not shade its neighbours. */
    private static final float WHOLE = .5f;
    /** Water is looked through down to its bed this far. */
    private static final int DEEP = 24;

    private static final Land[] LANDS = {new Land(0), new Land(1), new Land(2)};
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static long changesRead;
    private static Vec3 middle = Vec3.ZERO;
    /** One tile as it is read, the same in the card's numbers, and what goes to the card at once. */
    private static final FloatBuffer TILE_READ = FloatBuffer.allocate(341);
    private static final short[] TILE_KEPT = new short[341];
    private static ShortBuffer batch;
    private static int pbo = -1;
    private static float highest = UNKNOWN;
    private static final long GATHERS = 100_000_000L;
    private static long gathered;
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    /** Floats of a tile with its mip levels: 16² + 8² + 4² + 2² + 1. */
    static final int TILE_FLOATS = 341, BATCH = 256;
    /** The card gets what was read no oftener than so, ns: each piece sent costs it as much as thousands of heights, so few and large ones go. */
    private static final long SENDS = 50_000_000L;
    private static long sent;

    /** One map. */
    private static final class Land {
        final int map, cell, side, tiles;
        int texture = -1;
        /** Tile in each slot and its highest texel; tiles from the middle outward as (dx, dz), in tiles. */
        final long[] held;
        final float[] top;
        final java.util.BitSet stale;
        /** Of a stale tile, the texels to read again: from x, from z, to x, to z. A chunk is one texel of the coarsest map, and the other 255 of its tile took as long as all the near ones. */
        final byte[] part;
        /** The map as it is here, level after level, and the tiles of it the card does not have yet; its levels coarser than a tile too. */
        final short[][] image;
        final java.util.BitSet unsent;
        boolean coarse;
        final short[] order;
        /** Middle tile, and how far along {@link #order} everything is read. */
        int tx = Integer.MIN_VALUE, tz, done;
        boolean raised;

        Land(int map) {
            this.map = map; cell = CELL[map]; side = SIDE[map]; tiles = side / TILE;
            held = new long[tiles * tiles]; top = new float[tiles * tiles]; stale = new java.util.BitSet(tiles * tiles); part = new byte[4 * tiles * tiles];
            unsent = new java.util.BitSet(tiles * tiles);
            int levels = 1;
            for (int s = side; s > 1; s /= 2) levels++;
            image = new short[levels][];
            order = order(tiles / 2, map == 0 ? 0 : (map == 1 ? NEAR : MIDDLE) / (cell * TILE));
        }

        void forget() { Arrays.fill(held, Long.MIN_VALUE); Arrays.fill(top, UNKNOWN); stale.clear(); unsent.clear(); coarse = false; done = 0; tx = Integer.MIN_VALUE; raised = true; }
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
            packed();
            for (Land l : LANDS) blank(l);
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
        if (!GroundChanges.heightsSince(changesRead, BallGround::changed)) changed(-(1 << 30), -(1 << 30), 1 << 30, 1 << 30);
        changesRead = head;
        long start = System.nanoTime();
        int n = 0;
        boolean jumped = false;
        packed();
        for (Land l : LANDS) {
            int tx = Math.floorDiv(Mth.floor(eye.x), l.cell * TILE), tz = Math.floorDiv(Mth.floor(eye.z), l.cell * TILE);
            if (tx != l.tx || tz != l.tz) {
                int way = l.tx == Integer.MIN_VALUE ? 0 : Math.max(Math.abs(tx - l.tx), Math.abs(tz - l.tz));
                // nothing of it is in reach any more
                if (way >= l.tiles) blank(l);
                l.tx = tx; l.tz = tz; l.done = 0;
                // farther than the two spare tiles at once: what stands in the slots there is other land
                if (way > 2) { jumped = true; if (way < l.tiles) moved(l); }
            }
            for (; l.done < l.held.length; l.done++) {
                int x = tx + l.order[2 * l.done], z = tz + l.order[2 * l.done + 1], slot = slot(l, x, z);
                long key = key(x, z);
                if (l.held[slot] == key && !l.stale.get(slot)) continue;
                if (n > 0 && System.nanoTime() - start > nanos) break;
                if (l.held[slot] == key) again(l, slot); else whole(l, slot);
                float top = read(level, l, slot, x, z);
                keep(l, slot, top);
                l.held[slot] = key; l.stale.clear(slot);
                n++;
            }
            if (l.raised) raise(l);
        }
        if (jumped || start - sent >= SENDS) { sent = start; for (Land l : LANDS) send(l); }
    }

    /** The tile just read into its slot of the map; one whose heights are the same, as where the flash has but burnt the grass, is not sent again. */
    private static void keep(Land l, int slot, float top) {
        if (top != l.top[slot]) { l.top[slot] = top; l.raised = true; }
        short[] tile = TILE_KEPT;
        for (int i = 0; i < tile.length; i++) tile[i] = Float.floatToFloat16(TILE_READ.get(i));
        int x = slot % l.tiles * TILE, z = slot / l.tiles * TILE;
        boolean same = true;
        for (int j = 0; j < TILE && same; j++) same = Arrays.equals(l.image[0], (z + j) * l.side + x, (z + j) * l.side + x + TILE, tile, j * TILE, (j + 1) * TILE);
        if (same) return;
        int at = 0;
        for (int m = 0, n = TILE; n > 0; m++, n /= 2) {
            int w = l.side >> m;
            for (int j = 0; j < n; j++) System.arraycopy(tile, at + j * n, l.image[m], ((z >> m) + j) * w + (x >> m), n);
            at += n * n;
        }
        l.unsent.set(slot);
    }

    /** After a jump: slots of land now out of reach are emptied, here and on the card, which does it alone: sent, a whole map took the frame 5 ms and more. */
    private static void moved(Land l) {
        java.util.BitSet gone = new java.util.BitSet(l.held.length);
        for (int k = 0; k < l.held.length; k++) {
            int x = l.tx + l.order[2 * k], z = l.tz + l.order[2 * k + 1], slot = slot(l, x, z);
            if (l.held[slot] == key(x, z) || l.held[slot] == Long.MIN_VALUE) continue;
            l.held[slot] = Long.MIN_VALUE; l.top[slot] = UNKNOWN;
            gone.set(slot);
        }
        if (gone.isEmpty()) return;
        l.raised = true; l.stale.andNot(gone); l.unsent.andNot(gone);
        int[] pieces = pieces(gone, l.tiles, l.held.length);
        for (int m = 0, s = TILE; s > 0; m++, s /= 2) {
            for (int k = 0; k < pieces.length; k += 4) for (int j = 0, from = (pieces[k + 1] * s) * (l.side >> m) + pieces[k] * s; j < pieces[k + 3] * s; j++, from += l.side >> m)
                Arrays.fill(l.image[m], from, from + pieces[k + 2] * s, NOTHING);
            CardClear.rectangles(l.texture, m, UNKNOWN, pieces, s);
        }
    }

    private static void changed(int x0, int z0, int x1, int z1) {
        for (Land l : LANDS) {
            if (l.tx == Integer.MIN_VALUE) continue;
            // no more than the map can hold, land the eye has just left too, however wide the land that changed
            int s = l.cell * TILE, half = l.tiles;
            for (int x = Math.max(Math.floorDiv(x0, s), l.tx - half); x <= Math.min(Math.floorDiv(x1, s), l.tx + half - 1); x++)
                for (int z = Math.max(Math.floorDiv(z0, s), l.tz - half); z <= Math.min(Math.floorDiv(z1, s), l.tz + half - 1); z++) {
                    int slot = slot(l, x, z);
                    if (l.held[slot] != key(x, z)) continue;
                    if (widen(l.part, 4 * slot, !l.stale.get(slot), part(x0, x * s, l.cell, true), part(z0, z * s, l.cell, true), part(x1, x * s, l.cell, false), part(z1, z * s, l.cell, false))) {
                        l.stale.set(slot); l.done = 0;
                    }
                }
        }
    }

    /** The first ({@code from}) or last texel of a tile beginning at block {@code start} that is read at or past block {@code at}, or before and at it; a texel is read in its middle. */
    static int part(int at, int start, int cell, boolean from) {
        long in = (long) at - start - cell / 2;
        return (int) Mth.clamp(from ? Math.ceilDiv(in, (long) cell) : Math.floorDiv(in, (long) cell), from ? 0 : -1, from ? TILE : TILE - 1);
    }

    /** These texels too are to be read; {@code first}: no others were. False: none lies there. */
    static boolean widen(byte[] part, int at, boolean first, int x0, int z0, int x1, int z1) {
        if (x1 < x0 || z1 < z0) return false;
        part[at] = (byte) (first ? x0 : Math.min(part[at], x0)); part[at + 1] = (byte) (first ? z0 : Math.min(part[at + 1], z0));
        part[at + 2] = (byte) (first ? x1 : Math.max(part[at + 2], x1)); part[at + 3] = (byte) (first ? z1 : Math.max(part[at + 3], z1));
        return true;
    }

    private static void whole(Land l, int slot) { widen(l.part, 4 * slot, true, 0, 0, TILE - 1, TILE - 1); }

    /** The tile as it was read last, for what is not read again. */
    private static void again(Land l, int slot) {
        int x = slot % l.tiles * TILE, z = slot / l.tiles * TILE;
        for (int j = 0; j < TILE; j++) for (int i = 0; i < TILE; i++) TILE_READ.put(j * TILE + i, Float.float16ToFloat(l.image[0][(z + j) * l.side + x + i]));
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

    private static int slot(Land l, int x, int z) { return Math.floorMod(z, l.tiles) * l.tiles + Math.floorMod(x, l.tiles); }

    /** Of a tile what is to be read ({@code part}), and its mip levels, into {@link #TILE_READ}; returns its highest texel. */
    private static float read(ClientLevel level, Land l, int slot, int tx, int tz) {
        int x0 = tx * l.cell * TILE, z0 = tz * l.cell * TILE;
        LevelChunk chunk = null;
        int cx = Integer.MIN_VALUE, cz = 0;
        for (int j = l.part[4 * slot + 1]; j <= l.part[4 * slot + 3]; j++) for (int i = l.part[4 * slot]; i <= l.part[4 * slot + 2]; i++) {
            int x = x0 + i * l.cell + l.cell / 2, z = z0 + j * l.cell + l.cell / 2;
            if (x >> 4 != cx || z >> 4 != cz) chunk = level.getChunkSource().getChunkNow(cx = x >> 4, cz = z >> 4);
            TILE_READ.put(j * TILE + i, held(chunk != null ? top(chunk, x, z) : relief(x, z)));
        }
        heights += (l.part[4 * slot + 2] - l.part[4 * slot] + 1) * (l.part[4 * slot + 3] - l.part[4 * slot + 1] + 1);
        return mips(TILE_READ, 0);
    }

    /** A height to the grain the card has it with. */
    private static float held(float height) { return Float.float16ToFloat(Float.floatToFloat16(height)); }

    /** Heights read so far, for the log. */
    private static long heights;

    /** For the log: how much of the land is there, and how many heights were read since the game began. */
    static String ready() {
        int done = 0, all = 0;
        for (Land l : LANDS) { done += l.done; all += l.held.length; }
        return 100 * done / all + " % of the land read, " + heights + " heights so far";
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

    /** Tiles as rectangles, x, z, width and height each, in tiles: runs along x, and equal runs under each other as one; at most {@code most} tiles in one. {@code tiles} is emptied. */
    static int[] pieces(java.util.BitSet tiles, int side, int most) {
        int[] out = new int[64];
        int n = 0;
        for (int first = tiles.nextSetBit(0); first >= 0; first = tiles.nextSetBit(first)) {
            int z = first / side, x = first % side, w = Math.min(Math.min(tiles.nextClearBit(first), (z + 1) * side) - first, most), h = 1;
            while (z + h < side && (h + 1) * w <= most && tiles.nextClearBit(first + h * side) >= first + h * side + w) h++;
            for (int j = 0; j < h; j++) tiles.clear(first + j * side, first + j * side + w);
            if (n + 4 > out.length) out = Arrays.copyOf(out, 2 * n);
            out[n++] = x; out[n++] = z; out[n++] = w; out[n++] = h;
        }
        return Arrays.copyOf(out, n);
    }

    /** What the card does not have of this map yet, in as few pieces as it lies in. */
    private static void send(Land l) {
        if (l.unsent.isEmpty() && !l.coarse) return;
        int[] all = pieces(l.unsent, l.tiles, BATCH);
        for (int from = 0, to; from < all.length; from = to) {
            int floats = 0;
            for (to = from; to < all.length && (floats + all[to + 2] * all[to + 3] * TILE_FLOATS) <= BATCH * TILE_FLOATS; to += 4) floats += all[to + 2] * all[to + 3] * TILE_FLOATS;
            int at = 0;
            for (int k = from; k < to; k += 4) for (int m = 0, s = TILE; s > 0; m++, s /= 2)
                for (int j = 0; j < all[k + 3] * s; j++, at += all[k + 2] * s) batch.put(at, l.image[m], (all[k + 1] * s + j) * (l.side >> m) + all[k] * s, all[k + 2] * s);
            buffer(at);
            GlStateManager._bindTexture(l.texture);
            long offset = 0;
            for (int k = from; k < to; k += 4) for (int m = 0, s = TILE; s > 0; m++, s /= 2) {
                int w = all[k + 2] * s, h = all[k + 3] * s;
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, m, all[k] * s, all[k + 1] * s, w, h, GL11.GL_RED, GL30.GL_HALF_FLOAT, offset);
                offset += 2L * w * h;
            }
        }
        if (l.coarse) {
            int at = 0;
            for (int m = 5; m < l.image.length; m++) { batch.put(at, l.image[m]); at += l.image[m].length; }
            buffer(at);
            GlStateManager._bindTexture(l.texture);
            long offset = 0;
            for (int m = 5, s = l.side >> 5; s > 0; m++, s /= 2) { GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, m, 0, 0, s, s, GL11.GL_RED, GL30.GL_HALF_FLOAT, offset); offset += 2L * s * s; }
            l.coarse = false;
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    /** Mip levels coarser than a tile, and the highest land of all. */
    private static void raise(Land l) {
        l.raised = false;
        float[] from = l.top;
        for (int n = l.tiles / 2, m = 5; n > 0; n /= 2, m++) {
            float[] to = new float[n * n];
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
                int k = 2 * j * 2 * n + 2 * i;
                float t = to[j * n + i] = Math.max(Math.max(from[k], from[k + 1]), Math.max(from[k + 2 * n], from[k + 2 * n + 1]));
                short kept = Float.floatToFloat16(t);
                if (kept != l.image[m][j * n + i]) { l.image[m][j * n + i] = kept; l.coarse = true; }
            }
            from = to;
        }
        highest = UNKNOWN;
        for (Land any : LANDS) for (float t : any.top) highest = Math.max(highest, t);
    }

    /** The map with nothing in it. */
    private static void blank(Land l) {
        l.forget();
        if (batch == null) batch = MemoryUtil.memAllocShort(BATCH * TILE_FLOATS);
        if (l.texture < 0) {
            l.texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(l.texture);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, l.image.length - 1);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            for (int m = 0, s = l.side; s > 0; s /= 2, m++) {
                l.image[m] = new short[s * s];
                GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, m, GL30.GL_R16F, s, s, 0, GL11.GL_RED, GL30.GL_HALF_FLOAT, null);
            }
        }
        for (int m = 0; m < l.image.length; m++) {
            Arrays.fill(l.image[m], NOTHING);
            CardClear.whole(l.texture, m, UNKNOWN);
        }
    }

    /** Images follow each other without gaps: the game leaves its own row length behind. */
    static void packed() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 2);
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
