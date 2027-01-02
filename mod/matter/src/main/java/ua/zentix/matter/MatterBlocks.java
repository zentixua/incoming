package ua.zentix.matter;

import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;

/** What the world's blocks let through, asked by the engine for one brick at a time. */
public interface MatterBlocks {
    /** Height of the first surface under open sky, and what it is. */
    float height(float x, float z);
    Dust kind(float x, float z);
    /** Whether that kind is known, and not the ground taken where neither the blocks nor a map say anything. */
    default boolean known(float x, float z) { return true; }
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
        int n = 0; double from = above(x, y, z);
        for (int i = -1; i <= 1; i++) for (int j = 0; j <= 1; j++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && j == 0 && k == 0) continue;
            double s = HALL / Math.sqrt(i * i + j * j + k * k);
            if (way(x, from, z, x + s * i, from + s * j, z + s * k) != Double.POSITIVE_INFINITY) n++;
        }
        return n;
    }

    /** Height from which a burst at the place looks round: it may lie in the floor. */
    default double above(double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z); double from = y + .5;
        // a nook one block high: its own ceiling is over the place, and from inside the rock no way is seen to end
        if (full(bx, (int) Math.floor(from), bz) && !full(bx, (int) Math.floor(y), bz)) return y;
        while (from < y + DEEP && full(bx, (int) Math.floor(from), bz)) from++;
        return from;
    }

    /** Ways of {@link #WAYS} that end at a wall where a charge under a roof stands in a cave, a hall or a tunnel, not under an eave or a narrow bridge (est.). */
    int UNDER = 9;

    /** So far round a burst its roof is looked for, m: it may have fallen in through a hole. */
    int ROOF = 4;

    /**
     * Where a burst at the place, with so many {@link #walls} round it, has ground or a roof over it: the nearest place under them, x, y, z. Null: it stands in the open, as in a street, a yard or a pit, for over
     * most of the air round it there is the sky.
     */
    default double @org.jetbrains.annotations.Nullable [] covered(double x, double y, double z, int walls) {
        double from = above(x, y, z), least = Double.POSITIVE_INFINITY; int open = 0, shut = 0; boolean deep = false; double[] at = null;
        for (int i = -ROOF; i <= ROOF; i++) for (int k = -ROOF; k <= ROOF; k++) {
            double px = x + i, pz = z + k; if (full((int) Math.floor(px), (int) Math.floor(from), (int) Math.floor(pz)) || way(x, from, z, px, from, pz) != Double.POSITIVE_INFINITY) continue;
            double over = height((float) px, (float) pz) - from; if (over <= 1.5) { open++; continue; }
            shut++; deep |= over > HALL; if (i * i + k * k < least) { least = i * i + k * k; at = new double[]{px, from, pz}; }
        }
        return shut > open && (walls >= UNDER || deep) ? at : null;
    }

    /** How high over the ground a blast's wind may come to a place, m: it follows the ground over a step or a fence (est.). */
    double[] LOW = {.5, 2.5};

    /** Whether the wave of a burst at a comes over open air to the ground at b. */
    default boolean blown(double ax, double ay, double az, double bx, double by, double bz) { for (double h : LOW) if (way(ax, ay, az, bx, by + h, bz) == Double.POSITIVE_INFINITY) return true; return false; }

    /** Offsets beside a way at which it is looked along again, m, and the width each stands for. */
    double[] BESIDE = {0, 1, -1, 2, -2, 4, -4, 8, -8}, WIDE = {1, 1, 1, 1.5, 1.5, 3, 3, 4, 4};

    /** Ways looked along for {@link #room}. */
    int LOOKS = 96;
    /** Golden angle, so that the ways lie evenly. */
    double TURN = Math.PI * (3 - Math.sqrt(5));

    /**
     * How much air sees the place within {@code reach} m, m³, for that is what takes all that is given there ({@code source.glsl}): counted no further than {@code enough}. The field's is half a ball, a nook's in the rock its
     * few blocks however large the cave behind its corner.
     */
    default double room(double x, double y, double z, double reach, double enough) {
        double from = above(x, y, z), sum = 0;
        for (int i = 0; i < LOOKS && sum < enough; i++) {
            // the ways up first: in the open they are soon enough
            double up = 1 - 2 * (i + .5) / LOOKS, flat = Math.sqrt(1 - up * up), d = Math.min(way(x, from, z, x + reach * flat * Math.cos(i * TURN), from + reach * up, z + reach * flat * Math.sin(i * TURN)), reach);
            sum += 4 * Math.PI / LOOKS * d * d * d / 3;
        }
        return sum;
    }

    /**
     * How wide the way out is from the place, m²: over the {@link #WAYS} together, the cross-section of the air that goes {@code far} m on in each. A door is 2, the sky over a
     * courtyard hundreds, a closed room 0. Counted no farther than {@code enough}.
     */
    default double opening(double x, double y, double z, double enough, double far) {
        double from = above(x, y, z), sum = 0;
        for (int j = 1; j >= 0; j--) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && j == 0 && k == 0) continue;
            double len = Math.sqrt(i * i + j * j + k * k), dx = i / len, dy = j / len, dz = k / len, flat = Math.hypot(dx, dz);
            // across the way: level, and square to both
            double ux = flat > 0 ? -dz / flat : 1, uz = flat > 0 ? dx / flat : 0, vx = -dy * uz, vy = dx * -uz + dz * ux, vz = dy * ux;
            // to the side asked anew: a kept answer (open) is one for some blocks round. One opening: a line beside the way that goes on from one that does, or a door in the next wall would show the field behind it
            boolean[][] goes = new boolean[BESIDE.length][BESIDE.length];
            for (int a = 0; a < BESIDE.length; a++) for (int b = 0; b < BESIDE.length; b++) {
                if (a + b > 0 && !(a > 0 && goes[Math.max(a - 2, 0)][b]) && !(b > 0 && goes[a][Math.max(b - 2, 0)])) continue;
                double p = BESIDE[a], q = BESIDE[b], sx = x + p * ux + q * vx, sy = from + q * vy, sz = z + p * uz + q * vz;
                if (a + b > 0 && way(x, from, z, sx, sy, sz) != Double.POSITIVE_INFINITY || !out(sx, sy, sz, dx, dy, dz, far)) continue;
                goes[a][b] = true; if ((sum += WIDE[a] * WIDE[b]) >= enough) return sum;
            }
        }
        return sum;
    }

    /** Whether a way from a place is out: it goes on for {@code far} m, or comes under the open sky within {@link #HALL}, as through a gate with a hill behind it. */
    private boolean out(double x, double y, double z, double dx, double dy, double dz, double far) {
        double ex = x + HALL * dx, ey = y + HALL * dy, ez = z + HALL * dz; if (!open(x, y, z, ex, ey, ez)) return false;
        return far <= HALL || height((float) ex, (float) ez) <= ey + .5 || open(x, y, z, x + far * dx, y + far * dy, z + far * dz);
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

    /** Whether {@link #reread} has named the brick since blocks in it changed last. One not read yet is a guess and has missed nothing. */
    default boolean heard(int level, int bx, int by, int bz) { return true; }

    /** The engine keeps the brick no longer. */
    default void release(int level, int bx, int by, int bz) {}

    interface Place { void brick(int level, int bx, int by, int bz); }
}
