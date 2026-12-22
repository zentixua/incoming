package ua.zentix.incoming.client.matter.source;

/**
 * How a release differs by direction: a weight by the direction from the shape's middle, smooth noise of a fixed integer hash, so every
 * client gets the same jets and billows from the same seed. The engine multiplies each cell's part by the weight and divides by the
 * weights' sum: totals do not change. presentation: a real charge's asymmetry (casing, ground, angle) is not known for each strike.
 */
public final class Unevenness {
    /** Lumps around a circle by octave (est.: strike footage shows about six to ten jets round a burst, each of smaller billows). */
    static final double COARSE = 1.6, FINE = 4, FINEST = 9;

    private Unevenness() {}

    /** Weight, 1 − uneven … 1 + 2·uneven, of the unit direction (x, y, z). */
    public static double weight(double uneven, long seed, double x, double y, double z) {
        if (uneven <= 0) return 1;
        double n = 0.35 * noise(seed, x * COARSE, y * COARSE, z * COARSE) + 0.35 * noise(seed + 1, x * FINE, y * FINE, z * FINE)
                + 0.3 * noise(seed + 2, x * FINEST, y * FINEST, z * FINEST);
        // smooth noise gathers round its middle: stretch it to the whole range, squared so that few directions stand out
        double s = Math.clamp((n - 0.25) / 0.5, 0, 1);
        return 1 + uneven * (3 * s * s - 1);
    }

    /** Patches of ground that give the wave more or less dust, and the streaks its wind draws them into, m (est.). */
    static final double PATCH = 9, STREAKS = 7;

    /**
     * Weight, {@code 1 − uneven … 1 + uneven}, of a wave's dust at (x, z) m from the point under the burst: mean 1 over the ground,
     * so a wave's total holds to a few per cent. presentation: loose soil lies in patches, the world's blocks do not say where.
     */
    public static double ground(double uneven, long seed, double x, double z) {
        double r = Math.max(Math.hypot(x, z), 1e-6), patch = noise(seed, x / PATCH, 0.5, z / PATCH), streak = noise(seed + 1, x / r * STREAKS, 0.5, z / r * STREAKS);
        return 1 + uneven * (patch + streak - 1);
    }

    /** Value noise 0…1, smooth between the lattice's points. */
    static double noise(long seed, double x, double y, double z) {
        double fx = Math.floor(x), fy = Math.floor(y), fz = Math.floor(z);
        double u = smooth(x - fx), v = smooth(y - fy), w = smooth(z - fz), sum = 0;
        for (int i = 0; i < 8; i++) {
            int a = i & 1, b = i >> 1 & 1, c = i >> 2;
            sum += (a == 0 ? 1 - u : u) * (b == 0 ? 1 - v : v) * (c == 0 ? 1 - w : w) * hash((int) seed, (int) fx + a, (int) fy + b, (int) fz + c);
        }
        return sum;
    }

    /** 0…1 from 32-bit integers only (a shader computes the same). */
    static double hash(int seed, int x, int y, int z) {
        int h = seed * 0x27d4eb2d ^ x * 0x9E3779B1 ^ y * 0x85EBCA77 ^ z * 0xC2B2AE3D;
        h = (h ^ h >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        h ^= h >>> 15;
        return (h >>> 8) * 0x1p-24;
    }

    private static double smooth(double f) {
        return f * f * (3 - 2 * f);
    }
}
