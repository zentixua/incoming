package ua.zentix.incoming.client.fx.probe;

/**
 * Young cloud to puffs by resolvability ({@code docs/design/smoke-matter.md} section 7): the receiving layer resolves the
 * puffs once the cap's sigma is two of its cells at the cloud's distance; from that age t_s the young cloud fades and the
 * puffs appear over T = clamp(0.25 t_s, 2, 5) s. Drawn = (1 − h) young + h puffs; while guided the puffs are the young
 * cloud's own clumps with the extinction it draws, so the drawn extinction is conserved. Minecraft-free.
 */
public final class Handover {
    private Handover() {}

    /** Near clipmap levels: cell, m, and half extent, m. */
    public static final double[] CELL = {1, 2, 4}, REACH = {64, 128, 256};
    /** Froxel lateral size per metre of distance (320 columns over a 70 degree view). */
    public static final double FROXEL_PER_M = 2 * Math.tan(Math.toRadians(35)) / 320;

    /**
     * Cell of the layer that receives matter at {@code distance} m: the clipmap level holding it, else the froxel's lateral
     * size (what sets the drawn width; its exponential depth slices smear along the ray, which keeps the column's tau).
     */
    public static double cell(double distance) {
        for (int k = 0; k < CELL.length; k++) if (distance < REACH[k] * 0.9) return CELL[k];
        return distance * FROXEL_PER_M;
    }

    /** Fade length, s, for a handover starting at cloud age {@code start}. */
    public static double length(double start) {
        return Math.clamp(0.25 * start, 2, 5);
    }

    /**
     * Age at which the handover starts for a cap whose sigma is {@code sigma[i]} at cloud age {@code ages[i]} (ascending),
     * growing at the last interval's rate after the last, seen at {@code distance}: the first age it reaches two cells, linear
     * between entries; the first age when already resolved; infinity with no entries.
     */
    public static double start(double[] ages, double[] sigma, int count, double distance) {
        if (count == 0) return Double.POSITIVE_INFINITY;
        double need = 2 * cell(distance);
        if (sigma[0] >= need) return ages[0];
        for (int i = 1; i < count; i++) {
            if (sigma[i] >= need) return ages[i - 1] + (ages[i] - ages[i - 1]) * (need - sigma[i - 1]) / (sigma[i] - sigma[i - 1]);
        }
        double grow = count > 1 ? (sigma[count - 1] - sigma[count - 2]) / (ages[count - 1] - ages[count - 2]) : 0;
        return grow > 0 ? ages[count - 1] + (need - sigma[count - 1]) / grow : Double.POSITIVE_INFINITY;
    }

    /** Puffs' drawn share at cloud age {@code age}. */
    public static double share(double age, double start, double length) {
        return ProbeMath.smoothstep((age - start) / length);
    }
}
