package ua.zentix.incoming.client.aim;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.nio.FloatBuffer;
import java.util.Arrays;

/**
 * Tops of what is firm round the place aimed at, a cell a column: for {@link SpreadZone}, which lies on it and is seen through all that only stands
 * over it. Crowns are left out by the source; what is narrower than three blocks (poles, wires, trunks, fences) by an opening of the heights, the
 * usual way to part a thin thing from a wide one without asking what it is made of, so far land goes by the same rule. Knows nothing of the game.
 */
final class SpreadGround {
    /** A column nobody knows: what is seen there is taken as firm. */
    static final int UNKNOWN = Short.MIN_VALUE;
    /** Side of a cell of the coarse map, blocks: the ray passes over whole cells ({@code spread_zone.fsh}). */
    static final int COARSE = 8;
    /** Round the zone, blocks: a crown before it hides its ground from as far as this. */
    static final int ROUND = 64;
    /** Most chunks from the middle one to the map's edge. */
    static final int MOST = 32;
    /** A block higher than its neighbours is the land's own step, not a thing on it. */
    private static final int STEP = 1;
    /** A chunk is read again after this many ticks. */
    private static final int FRESH = 20;
    /** Chunks kept: more than the widest map holds. */
    private static final int KEPT = 3 * (2 * MOST + 1) * (2 * MOST + 1) / 2;

    /**
     * The tops of one chunk's columns into {@code out}, x fastest: first air over what is firm, or {@link #UNKNOWN}. Only with
     * {@link Answer#READ} does that say something of the land.
     */
    @FunctionalInterface
    interface Source {
        Answer read(int chunkX, int chunkZ, short[] out);
    }

    /** Far land is read off the thread. {@code WAITED}: the answer is on its way, asked for again at the next tick; {@code BEYOND}: so far round the zone nobody has asked for it. */
    enum Answer { READ, WAITED, BEYOND }

    private static final class Tile {
        final short[] top = new short[256], firm = new short[256];
        long read;
        /** {@link #firm} is of an older {@link #top}, its own or a neighbour's. */
        boolean stale;
        Answer answer = Answer.WAITED;
    }

    private final Long2ObjectOpenHashMap<Tile> tiles = new Long2ObjectOpenHashMap<>();
    private final short[] fresh = new short[256];
    private final int[] pad = new int[20 * 20], low = new int[20 * 20], work = new int[20 * 20];
    private int cx, cz, reach = -1;
    private int again;
    private boolean changed, complete;

    /** Chunk where the map starts, and its side in blocks. */
    int fromX() {
        return cx - reach;
    }

    int fromZ() {
        return cz - reach;
    }

    int side() {
        return (2 * reach + 1) * 16;
    }

    /**
     * Reads on, the nearest to the middle first, for no longer than {@code nanos}.
     *
     * @return the map is another than at the last call
     */
    boolean read(double x, double z, double radius, long now, long nanos, Source source) {
        int nx = (int) Math.floor(x / 16), nz = (int) Math.floor(z / 16), r = Math.min(MOST, (int) Math.ceil((radius + ROUND) / 16));
        changed = nx != cx || nz != cz || r != reach;
        cx = nx;
        cz = nz;
        reach = r;
        if (tiles.size() > KEPT) tiles.keySet().removeIf((long k) -> Math.max(Math.abs(ChunkPos.getX(k) - cx), Math.abs(ChunkPos.getZ(k) - cz)) > reach + 1);
        long start = System.nanoTime();
        complete = false;
        for (int ring = 0; ring <= reach; ring++)
            for (int dz = -ring; dz <= ring; dz++)
                for (int dx = -ring; dx <= ring; dx += Math.abs(dz) == ring ? 1 : Math.max(1, 2 * ring)) {
                    long key = ChunkPos.asLong(cx + dx, cz + dz);
                    if (tiles.containsKey(key)) continue;
                    Tile t = new Tile();
                    tiles.put(key, t);
                    tile(t, cx + dx, cz + dz, now, source);
                    if (System.nanoTime() - start >= nanos) return changed;
                }
        complete = true;
        // what is old, for a quarter of the time: on from where the last call stopped, or the far ones would never have their turn
        // or for all of it while some of the land is still on its way
        long most = complete() ? nanos / 4 : nanos;
        int wide = 2 * reach + 1;
        for (int n = 0; n < wide * wide; n++) {
            again = (again + 1) % (wide * wide);
            int tx = cx - reach + again % wide, tz = cz - reach + again / wide;
            Tile t = tiles.get(ChunkPos.asLong(tx, tz));
            if (Math.abs(now - t.read) <= (t.answer == Answer.READ ? FRESH : t.answer == Answer.BEYOND ? FRESH / 5 : 0)) continue;
            tile(t, tx, tz, now, source);
            if (System.nanoTime() - start >= most) break;
        }
        return changed;
    }

    /** Every chunk of the map has been read, or nobody will read it. */
    boolean complete() {
        return complete && settled(cx - reach, cz - reach, cx + reach, cz + reach, true);
    }

    /** Every chunk under the circle has been read. */
    boolean known(double x, double z, double radius) {
        return settled((int) Math.floor((x - radius) / 16), (int) Math.floor((z - radius) / 16), (int) Math.floor((x + radius) / 16), (int) Math.floor((z + radius) / 16), false);
    }

    private boolean settled(int x0, int z0, int x1, int z1, boolean beyond) {
        for (int z = z0; z <= z1; z++)
            for (int x = x0; x <= x1; x++) {
                Tile t = tiles.get(ChunkPos.asLong(x, z));
                if (t == null || t.answer == Answer.WAITED || t.answer == Answer.BEYOND && !beyond) return false;
            }
        return true;
    }

    private void tile(Tile t, int x, int z, long now, Source source) {
        boolean first = t.read == 0 && !t.stale;
        t.read = now;
        t.answer = source.read(x, z, fresh);
        if (!first && Arrays.equals(fresh, t.top)) return;
        System.arraycopy(fresh, 0, t.top, 0, 256);
        changed = true;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                Tile n = tiles.get(ChunkPos.asLong(x + dx, z + dz));
                if (n != null) n.stale = true;
            }
    }

    /** The whole map: {@code fine} a cell a column, {@code coarse} the highest of {@link #COARSE}² of them, above everything where one is unknown. */
    void lay(FloatBuffer fine, FloatBuffer coarse) {
        int side = side(), wide = side / COARSE;
        for (int cellZ = 0; cellZ <= 2 * reach; cellZ++)
            for (int cellX = 0; cellX <= 2 * reach; cellX++) {
                short[] firm = firm(fromX() + cellX, fromZ() + cellZ);
                for (int bz = 0; bz < 16; bz += COARSE)
                    for (int bx = 0; bx < 16; bx += COARSE) {
                        int most = UNKNOWN;
                        boolean known = true;
                        for (int z = bz; z < bz + COARSE; z++)
                            for (int x = bx; x < bx + COARSE; x++) {
                                int h = firm == null ? UNKNOWN : firm[z * 16 + x];
                                known &= h != UNKNOWN;
                                most = Math.max(most, h);
                                fine.put((cellZ * 16 + z) * side + cellX * 16 + x, h);
                            }
                        coarse.put((cellZ * 16 + bz) / COARSE * wide + (cellX * 16 + bx) / COARSE, known ? most : Short.MAX_VALUE);
                    }
            }
    }

    /** What is firm at a column of the world. */
    int at(int x, int z) {
        short[] firm = firm(x >> 4, z >> 4);
        return firm == null ? UNKNOWN : firm[(z & 15) * 16 + (x & 15)];
    }

    private short @Nullable [] firm(int x, int z) {
        Tile t = tiles.get(ChunkPos.asLong(x, z));
        if (t == null) return null;
        if (t.stale) {
            t.stale = false;
            open(t, x, z);
        }
        return t.firm;
    }

    /** Opening with a square of three: the lowest of nine, then the highest of nine of those. What it takes away was nowhere three blocks wide. */
    private void open(Tile t, int x, int z) {
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                Tile n = dx == 0 && dz == 0 ? t : tiles.get(ChunkPos.asLong(x + dx, z + dz));
                int x0 = dx < 0 ? 14 : 0, x1 = dx > 0 ? 2 : 16, z0 = dz < 0 ? 14 : 0, z1 = dz > 0 ? 2 : 16;
                for (int i = z0; i < z1; i++) for (int k = x0; k < x1; k++) pad[(i + 2 + 16 * dz) * 20 + k + 2 + 16 * dx] = n == null ? UNKNOWN : n.top[i * 16 + k];
            }
        around(pad, low, 1, false);
        around(low, work, 2, true);
        for (int i = 0; i < 256; i++) {
            int top = t.top[i], opened = work[((i >> 4) + 2) * 20 + (i & 15) + 2];
            t.firm[i] = (short) (top == UNKNOWN || opened == UNKNOWN || top - opened <= STEP ? top : opened);
        }
    }

    /** The lowest or the highest known of nine; {@code edge}: rows of the square that have no full neighbourhood. */
    private static void around(int[] in, int[] out, int edge, boolean highest) {
        for (int z = edge; z < 20 - edge; z++)
            for (int x = edge; x < 20 - edge; x++) {
                int best = UNKNOWN;
                for (int dz = -20; dz <= 20; dz += 20)
                    for (int dx = -1; dx <= 1; dx++) {
                        int h = in[z * 20 + x + dz + dx];
                        if (h != UNKNOWN && (best == UNKNOWN || (highest ? h > best : h < best))) best = h;
                    }
                out[z * 20 + x] = best;
            }
    }

    void clear() {
        tiles.clear();
        reach = -1;
    }
}
