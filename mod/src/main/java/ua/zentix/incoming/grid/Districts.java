package ua.zentix.incoming.grid;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.ChunkPos;

/**
 * Grid districts: irregular areas of about 80 blocks, made of whole chunks. Centers use a grid of cells of {@link #CELL}
 * chunks, each shifted within its cell by a random amount (from cell coordinates, always the same); a chunk belongs to
 * the district with the nearest center (Voronoi cells). Distant district boundaries therefore do not form a square grid.
 * Everything is derived from coordinates: nothing stored, server and checks get the same result.
 */
public final class Districts {
    /** Center grid spacing, chunks (5 chunks = 80 blocks). */
    public static final int CELL = 5;
    /** Maximum center offset from cell center as a fraction of the cell: districts vary in size without degenerating. */
    private static final double JITTER = 0.8;
    /** Farthest a chunk lies from its district's centre, cells: a cell's corner from the centre of that very cell. */
    private static final double REACH = Math.sqrt(2) * (0.5 + JITTER / 2);

    private Districts() {}

    /** A chunk's district: key of its center's cell (as {@code ChunkPos.asLong} for cells). */
    public static long of(int chunkX, int chunkZ) {
        double px = chunkX * 16 + 8, pz = chunkZ * 16 + 8;
        int cx = Math.floorDiv(chunkX, CELL), cz = Math.floorDiv(chunkZ, CELL);
        long best = 0;
        double bestD = Double.MAX_VALUE;
        // own center may be farther than 1.27 cells (cell corner, shifted center), and a center two cells away closer: scan 5×5
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int x = cx + dx, z = cz + dz;
                double sx = seedX(x, z) - px, sz = seedZ(x, z) - pz;
                double d = sx * sx + sz * sz;
                if (d < bestD) {
                    bestD = d;
                    best = key(x, z);
                }
            }
        }
        return best;
    }

    /**
     * Adds the chunks of {@code district} ({@code ChunkPos.asLong}) to {@code out}: exactly those {@link #of} gives it,
     * equally near centres included (the earlier cell takes the chunk). A chunk is at most {@link #REACH} from its centre,
     * so only centres within twice that can take it away; their seeds are computed once, not 25 for each chunk.
     */
    static void chunks(long district, LongArrayList out) {
        int cx = cellX(district), cz = cellZ(district), n = 0;
        double sx = seedX(cx, cz), sz = seedZ(cx, cz), reach = REACH * CELL * 16;
        double[] ox = new double[48], oz = new double[48];
        boolean[] first = new boolean[48];
        // nearest cells first: they take most chunks away
        for (int ring = 1; ring <= 3; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    double x = seedX(cx + dx, cz + dz), z = seedZ(cx + dx, cz + dz);
                    if ((x - sx) * (x - sx) + (z - sz) * (z - sz) > 4 * reach * reach) continue;
                    ox[n] = x;
                    oz[n] = z;
                    first[n++] = dx < 0 || dx == 0 && dz < 0;
                }
            }
        }
        int x0 = (int) Math.floor((sx - reach) / 16), x1 = (int) Math.floor((sx + reach) / 16);
        int z0 = (int) Math.floor((sz - reach) / 16), z1 = (int) Math.floor((sz + reach) / 16);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                double px = x * 16 + 8, pz = z * 16 + 8, mine = (sx - px) * (sx - px) + (sz - pz) * (sz - pz);
                boolean taken = mine > reach * reach;
                for (int i = 0; !taken && i < n; i++) {
                    double d = (ox[i] - px) * (ox[i] - px) + (oz[i] - pz) * (oz[i] - pz);
                    taken = d < mine || d == mine && first[i];
                }
                if (!taken) out.add(ChunkPos.asLong(x, z));
            }
        }
    }

    public static long key(int cellX, int cellZ) {
        return (long) cellX & 0xFFFFFFFFL | ((long) cellZ & 0xFFFFFFFFL) << 32;
    }

    public static int cellX(long district) {
        return (int) district;
    }

    public static int cellZ(long district) {
        return (int) (district >>> 32);
    }

    /** District center, blocks. */
    public static double seedX(long district) {
        return seedX(cellX(district), cellZ(district));
    }

    public static double seedZ(long district) {
        return seedZ(cellX(district), cellZ(district));
    }

    private static double seedX(int cellX, int cellZ) {
        return (cellX + 0.5 + JITTER * (unit(cellX, cellZ, 1) - 0.5)) * CELL * 16;
    }

    private static double seedZ(int cellX, int cellZ) {
        return (cellZ + 0.5 + JITTER * (unit(cellX, cellZ, 2) - 0.5)) * CELL * 16;
    }

    /** District random number in [0, 1): identical for the same cell and {@code salt}. */
    public static double unit(long district, int salt) {
        return unit(cellX(district), cellZ(district), salt);
    }

    private static double unit(int x, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }
}
