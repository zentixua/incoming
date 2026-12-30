package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Which far chunk goes next into the far picture ({@link FarLods}): the land somebody looks at and sees over the hills, then what those hills hide, then what lies aside and behind; in each
 * the nearest to an eye. By distance from the burst alone, the hills a player looked at after 20 kt waited their turn for three quarters of an hour among 400,000 chunks.
 * <p>
 * Kept by squares of 8×8 chunks: some thousands of them, looked over in turn as players move and turn. How high the land of a square is nobody knows before one of its chunks is read, so
 * each square in view first gives one chunk. The heights order the work and decide nothing else: a hill between two samples costs a delay.
 */
final class FarOrder {
    /** Side of a square, as a power of two, chunks; DH writes 4×4 of them at once and Voxy meshes by such squares too ({@code VoxyLods.TILE}). */
    static final int SIDE = 3;
    static final long NONE = Long.MIN_VALUE;
    /** Squares looked over anew in a tick, for one player and for all together: those of a 20 kt burst within a second for one player, within some twenty for forty. */
    private static final int LOOKED = 256, LOOKED_BY_ALL = 512;
    /** Heights remembered at most: ten such bursts. */
    private static final int HEIGHTS = 1 << 16;
    /** What a square is to the players, before its distance in chunks. */
    private static final int UNKNOWN = 0, SEEN = 10_000, HIDDEN = 20_000, ASIDE = 30_000;

    /**
     * A player for whom the far picture is made, in blocks; {@code lookX, lookZ} is the way he looks (length 1), {@code round}: he may be looking any way.
     */
    record Eye(double x, double y, double z, double lookX, double lookZ, boolean round, @Nullable float[] near) {
        /** How steep one looks over the near land towards (dx, dz), blocks up a block; no less than straight down where it is not known. */
        double over(double dx, double dz) {
            return near == null ? Double.NEGATIVE_INFINITY : near[(int) Math.floor((Math.atan2(dz, dx) / (2 * Math.PI) + 1) * near.length) % near.length];
        }
    }

    /** Ways the near land is looked over ({@link #near}): a square 4 km away is two degrees wide. */
    static final int WAYS = 180;
    /** Beyond it the squares' own heights tell more, blocks. */
    static final int NEAR_REACH = 160;
    /** Nearer than this one tree or post would hide the world, blocks. */
    private static final int BEGINS = 16;

    /** Surface at a place, blocks; {@link Integer#MIN_VALUE}: not known. */
    interface Surface {
        int at(int x, int z);
    }

    /**
     * The near land's edge on all sides, for {@link Eye}: who stands on a flat hill sees over its rim only what lies far below, and no sample of a square 128 blocks wide tells that.
     *
     * @param reach how far the land is known, blocks
     */
    static float[] near(double x, double y, double z, int reach, Surface land) {
        float[] over = new float[WAYS];
        for (int i = 0; i < WAYS; i++) {
            double a = (i + .5) * 2 * Math.PI / WAYS, dx = Math.cos(a), dz = Math.sin(a), most = Double.NEGATIVE_INFINITY;
            for (int at = BEGINS; at <= reach; at += at < 64 ? 8 : 16) {
                int h = land.at((int) Math.floor(x + dx * at), (int) Math.floor(z + dz * at));
                if (h == Integer.MIN_VALUE) break;
                most = Math.max(most, (h - y) / at);
            }
            over[i] = (float) most;
        }
        return over;
    }

    private static final class Square {
        final int x, z;
        /** Its waiting chunks, a bit each. */
        long waiting;
        double rank;
        /** One chunk was taken to learn the height. */
        boolean asked;

        Square(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    /** Ground of a square, blocks: usual height of what stands in the way, highest point of what is looked at. */
    private record Ground(int usual, int top) {}

    /** In the order they are looked over: one that was goes to the end. */
    private final Long2ObjectLinkedOpenHashMap<Square> squares = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Ground> grounds = new Long2ObjectOpenHashMap<>();
    private List<Eye> eyes = List.of();
    @Nullable
    private Square current;
    /** {@link #current} was found in this tick. */
    private boolean chosen;
    private int size;

    private static long key(long chunk) {
        return ChunkPos.asLong(ChunkPos.getX(chunk) >> SIDE, ChunkPos.getZ(chunk) >> SIDE);
    }

    private static int bit(long chunk) {
        int mask = (1 << SIDE) - 1;
        return (ChunkPos.getZ(chunk) & mask) << SIDE | ChunkPos.getX(chunk) & mask;
    }

    void add(long chunk) {
        long key = key(chunk);
        Square s = squares.get(key);
        if (s == null) {
            s = new Square(ChunkPos.getX(key), ChunkPos.getZ(key));
            s.rank = rank(s);
            squares.put(key, s);
        }
        long bit = 1L << bit(chunk);
        if ((s.waiting & bit) == 0) size++;
        s.waiting |= bit;
    }

    /** Chunks that wait. */
    int size() {
        return size;
    }

    void clear() {
        empty();
        grounds.clear();
    }

    /** Nothing waits; how high the land is stays known. */
    void empty() {
        squares.clear();
        current = null;
        size = 0;
    }

    /** The players as they stand and look now; some of the squares are looked over. */
    void look(List<Eye> now) {
        eyes = now;
        chosen = false;
        for (int n = Math.min(Math.min(LOOKED, LOOKED_BY_ALL / Math.max(1, now.size())), squares.size()); n > 0; n--) {
            Square s = squares.removeFirst();
            s.rank = rank(s);
            squares.put(ChunkPos.asLong(s.x, s.z), s);
        }
    }

    /** Whether the height of the chunk's square is still unknown. */
    boolean unknown(long chunk) {
        return !grounds.containsKey(key(chunk));
    }

    /** What a chunk that was read told of the land: its usual and its highest surface. */
    void ground(long chunk, int usual, int top) {
        long key = key(chunk);
        Ground was = grounds.get(key);
        if (was != null && was.top >= top) return;
        if (grounds.size() >= HEIGHTS) grounds.clear();
        grounds.put(key, was == null ? new Ground(usual, top) : new Ground(was.usual, top));
        Square s = squares.get(key);
        if (s != null) s.rank = rank(s);
    }

    /** The next chunk, or {@link #NONE}. */
    long take() {
        Square s = next();
        if (s == null) return NONE;
        int bit;
        if (s.rank < SEEN) {
            // one that is asked for its height: near its middle, and the others wait for the answer
            bit = 0;
            double least = Double.MAX_VALUE;
            for (long left = s.waiting; left != 0; left &= left - 1) {
                int b = Long.numberOfTrailingZeros(left);
                double far = Math.hypot((b & (1 << SIDE) - 1) - 3.5, (b >> SIDE) - 3.5);
                if (far >= least) continue;
                least = far;
                bit = b;
            }
            s.asked = true;
            s.rank = rank(s);
            chosen = false;
        } else {
            bit = Long.numberOfTrailingZeros(s.waiting);
        }
        s.waiting &= ~(1L << bit);
        size--;
        if (s.waiting == 0) {
            squares.remove(ChunkPos.asLong(s.x, s.z));
            current = null;
        }
        return ChunkPos.asLong((s.x << SIDE) + (bit & (1 << SIDE) - 1), (s.z << SIDE) + (bit >> SIDE));
    }

    /** Whether the next chunk is of land somebody looks at and sees, as far as is known. */
    boolean seen() {
        Square s = next();
        return s != null && s.rank < HIDDEN;
    }

    /** A square in sight once begun is finished; another is held to for a tick, as all are gone through to find it. */
    @Nullable
    private Square next() {
        if (current != null && current.waiting != 0 && current.rank >= SEEN && (current.rank < HIDDEN || chosen)) return current;
        chosen = true;
        Square best = null;
        for (Square s : squares.values()) if (best == null || s.rank < best.rank) best = s;
        return current = best;
    }

    private double rank(Square s) {
        double x = ((s.x << SIDE) + 4) * 16, z = ((s.z << SIDE) + 4) * 16;
        Ground ground = grounds.get(ChunkPos.asLong(s.x, s.z));
        double best = Double.MAX_VALUE;
        for (Eye e : eyes) {
            double dx = x - e.x, dz = z - e.z, far = Math.hypot(dx, dz);
            double kind;
            double ahead = e.round || far < SIGHT_NEAR ? 1 : (dx * e.lookX + dz * e.lookZ) / far;
            if (ahead < ua.zentix.incoming.work.ChunkDelivery.ASIDE) kind = ASIDE;
            else if (ground == null) kind = s.asked ? HIDDEN : UNKNOWN;
            else {
                double low = lack(e, dx, dz, far, ground.top);
                kind = low > 0 ? HIDDEN + Math.min(low * PER_BLOCK, SEEN / 2) : SEEN;
            }
            best = Math.min(best, kind + (ahead < SCREEN ? EDGE : 0) + Math.min(EDGE - 1, far / 16));
        }
        // nobody for whom it is made is here now
        return best == Double.MAX_VALUE ? ASIDE + SEEN : best;
    }

    /** A hidden square comes later by so many chunks of distance for each block it lacks to show (est.). */
    private static final int PER_BLOCK = 20;
    /** Cosine of half the width of an ordinary screen, 120 degrees; what lies further aside is seen by a wide one, and comes after. */
    private static final double SCREEN = .5;
    private static final int EDGE = 2_000;
    /** Nearer than this a square lies partly on every side of the player, blocks. */
    private static final double SIGHT_NEAR = 16 << SIDE;

    /** By how many blocks a square's highest point is too low to show over the known land between it and the eye; none: it shows. */
    private double lack(Eye e, double dx, double dz, double far, int top) {
        double step = 16 << SIDE, slope = (top + 1 - e.y) / far, most = Math.max(0, e.over(dx, dz) - slope);
        for (double at = step; at < far - step; at += step / 2) {
            double h = height(e.x + dx * at / far, e.z + dz * at / far);
            if (h > Double.NEGATIVE_INFINITY) most = Math.max(most, (h - e.y) / at - slope);
        }
        return most * far;
    }

    /** Known land at a place, between the middles of the four squares round it; as low as can be where one of them is unknown. */
    private double height(double x, double z) {
        double step = 16 << SIDE, u = x / step - .5, v = z / step - .5;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        Ground a = grounds.get(ChunkPos.asLong(i, j)), b = grounds.get(ChunkPos.asLong(i + 1, j)), c = grounds.get(ChunkPos.asLong(i, j + 1)), d = grounds.get(ChunkPos.asLong(i + 1, j + 1));
        if (a == null || b == null || c == null || d == null) return Double.NEGATIVE_INFINITY;
        return net.minecraft.util.Mth.lerp2(u - i, v - j, a.usual, b.usual, c.usual, d.usual);
    }
}
