package ua.zentix.matter;

import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;

/** What the world's blocks let through, asked by the engine for one brick at a time. */
public interface MatterBlocks {
    /** Height of the first surface under open sky, and what it is. */
    float height(float x, float z);
    Dust kind(float x, float z);
    /** The blocks there are at hand: they may be asked closely. */
    default boolean near(float x, float z) { return true; }

    /** The block at these engine coordinates is a full cube no gas passes; false where the blocks are not known. */
    boolean full(int x, int y, int z);

    /**
     * Way from a to b to the first full block, m, once the way has been in the open: a burst may lie in the face of what it hit.
     * Infinite where nothing stands between them.
     */
    default double way(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(len > 0)) return Double.POSITIVE_INFINITY;
        dx /= len; dy /= len; dz /= len;
        int x = (int) Math.floor(ax), y = (int) Math.floor(ay), z = (int) Math.floor(az);
        double tx = next(ax, dx), ty = next(ay, dy), tz = next(az, dz), t = 0;
        for (boolean open = false; ; ) {
            boolean full = full(x, y, z);
            if (full && open) return t;
            open |= !full;
            t = Math.min(tx, Math.min(ty, tz));
            if (t >= len) return Double.POSITIVE_INFINITY;
            if (t == tx) { x += dx > 0 ? 1 : -1; tx += Math.abs(1 / dx); }
            else if (t == ty) { y += dy > 0 ? 1 : -1; ty += Math.abs(1 / dy); }
            else { z += dz > 0 ? 1 : -1; tz += Math.abs(1 / dz); }
        }
    }

    /** Way along one axis to the next block's face. */
    private static double next(double a, double d) { return d == 0 ? Double.POSITIVE_INFINITY : ((d > 0 ? Math.floor(a) + 1 : Math.floor(a)) - a) / d; }

    /** Farthest wall that still shuts a burst in, m (est.): a hall, not a street. Deepest a burst lies in the floor it hit, m. */
    double HALL = 24, DEEP = 3;
    /** Ways looked along from a burst, and how many of them end at a wall in a building with doors and windows (est.). */
    int WAYS = 17, INSIDE = 14;

    /**
     * How many of {@link #WAYS} from the place, the sides, up and the corners between, end at a full block: {@link #INSIDE} is a building, whose
     * burst raises no dust in the street; all of them a closed room.
     */
    default int walls(double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), n = 0; double from = y + .5;
        while (from < y + DEEP && full(bx, (int) Math.floor(from), bz)) from++;
        for (int i = -1; i <= 1; i++) for (int j = 0; j <= 1; j++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && j == 0 && k == 0) continue;
            double s = HALL / Math.sqrt(i * i + j * j + k * k);
            if (way(x, from, z, x + s * i, from + s * j, z + s * k) != Double.POSITIVE_INFINITY) n++;
        }
        return n;
    }

    /** Nothing full stands between a and b; may be as old as half a second. */
    default boolean open(double ax, double ay, double az, double bx, double by, double bz) { return way(ax, ay, az, bx, by, bz) == Double.POSITIVE_INFINITY; }

    /** Way round a beam, an eave or the wall above a hole, m (est.). */
    double[] ROUND = {2, 4};

    /** From a to the height of b above it the air is open, straight or a step aside: a cloud goes round what does not roof it. */
    default boolean rises(double ax, double ay, double az, double bx, double by, double bz) {
        if (way(ax, ay, az, bx, by, bz) == Double.POSITIVE_INFINITY) return true;
        for (double r : ROUND) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && k == 0) continue;
            double s = r / Math.sqrt(i * i + k * k), x = ax + s * i, z = az + s * k;
            if (way(ax, ay, az, x, ay, z) == Double.POSITIVE_INFINITY && !full((int) Math.floor(x), (int) Math.floor(ay), (int) Math.floor(z))
                    && way(x, ay, z, x + bx - ax, by, z + bz - az) == Double.POSITIVE_INFINITY) return true;
        }
        return false;
    }

    /** Every cell of the brick is closed: the engine keeps no brick there. */
    boolean solid(int level, int bx, int by, int bz);

    /**
     * Writes 18³ RGBA8 texels, x fastest: the brick's cells with an apron of one. RGB is the open share of the low x, y and z face,
     * A the share of the cell that is air: an even byte where that air is apart from the next coarser cell's (a shut room inside a
     * cell of the street), whose matter is then not its own. A brick whose blocks are not read yet gets an estimate, and {@link #reread} names it later.
     * @return whether the blocks were read; false: an estimate, in which a room under a roof is solid
     */
    boolean fill(int level, int bx, int by, int bz, ByteBuffer out);

    /** Byte of an air share for a cell not known to be apart. */
    static byte air(float share) { int v = Math.round(share * 255); return (byte) (v <= 0 ? 0 : v == 254 ? 253 : v | 1); }

    /** Prepares {@link #fill} of a brick piece by piece until {@code enough} says so; false: there is more to do. */
    default boolean ready(int level, int bx, int by, int bz, java.util.function.BooleanSupplier enough) { return true; }

    /** Names the bricks filled before that would now be filled otherwise: read since, or their blocks changed. Each once; those left when {@code enough} says so come the next time. */
    default void reread(Place to, java.util.function.BooleanSupplier enough) {}

    /** What {@link #fill} last gave for the brick is what its blocks are now: no change of them waits to be read. */
    default boolean current(int level, int bx, int by, int bz) { return true; }

    /** The engine keeps the brick no longer. */
    default void release(int level, int bx, int by, int bz) {}

    interface Place { void brick(int level, int bx, int by, int bz); }
}
