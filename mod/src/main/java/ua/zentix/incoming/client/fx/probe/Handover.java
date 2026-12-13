package ua.zentix.incoming.client.fx.probe;

/**
 * Young cloud to puffs by resolvability ({@code docs/design/smoke-matter.md} section 7): the receiving layer resolves the
 * puffs once the cap's sigma is {@link #need} at the cloud's distance (its billows in the clipmap, its width in the
 * froxels); from that age t_s the young cloud fades and the
 * puffs appear over T = clamp(0.25 t_s, 2, 5) s. Drawn = (1 − h) young + h puffs; while guided the puffs are the young
 * cloud's own clumps with the extinction it draws, so the drawn extinction is conserved. Minecraft-free.
 */
public final class Handover {
    private Handover() {}

    /** Near clipmap levels: cell, m, and half extent, m. */
    public static final double[] CELL = {1, 2, 4}, REACH = {64, 128, 256};
    /** Froxel rows over the view's height (512 columns over its width: square cells at 16:9; the frame takes the larger). */
    public static final int FROXEL_ROWS = 288;
    /** Froxel lateral size per metre of distance before the renderer's first frame: a 70 degree vertical field of view. */
    public static final double FROXEL_PER_M = froxelPerM(70);

    /**
     * Cells a sigma needs to be drawn at most 5 % wider (half the far gate's 10 %): a layer widens a Gaussian by its cell
     * average (variance w^2 / 12) and the linear filter it is read with (w^2 / 6), so sigma' = sigma sqrt(1 + (w / sigma)^2 / 4)
     * and 1.05 needs sigma >= 1.56 w.
     */
    public static final double RESOLVED = 1.56;
    /**
     * Cells a sigma needs in the clipmap: its puffs' billows are drawn in full from three cells per sigma (fill.fsh), and a
     * clipmap cell is many pixels wide at its distance (2 m at 90 m: 13 px of 720), so a cap handed over sooner drew a
     * smooth blurred ball where the young cloud drew billows. A froxel is about two pixels: there 1.56 suffices.
     */
    public static final double BILLOWS = 3.0;

    /** Froxel lateral size per metre of distance for a vertical field of view of {@code fovDegrees}. */
    public static double froxelPerM(double fovDegrees) {
        return 2 * Math.tan(Math.toRadians(fovDegrees / 2)) / FROXEL_ROWS;
    }

    /**
     * Cell of the layer that receives matter at {@code distance} m: the clipmap level holding it, else the froxel's lateral
     * size, {@code froxelPerM} per metre (the frame's field of view and zoom; its exponential depth slices smear along the
     * ray, which keeps the column's tau).
     */
    public static double cell(double distance, double froxelPerM) {
        for (int k = 0; k < CELL.length; k++) if (distance < REACH[k] * 0.9) return CELL[k];
        return distance * froxelPerM;
    }

    /** Sigma the receiving layer at {@code distance} m needs: {@link #BILLOWS} clipmap cells, else {@link #RESOLVED} froxels. */
    public static double need(double distance, double froxelPerM) {
        for (int k = 0; k < CELL.length; k++) if (distance < REACH[k] * 0.9) return BILLOWS * CELL[k];
        return RESOLVED * distance * froxelPerM;
    }

    /** Fade length, s, for a handover starting at cloud age {@code start}. */
    public static double length(double start) {
        return Math.clamp(0.25 * start, 2, 5);
    }

    /**
     * Age at which the handover starts for a cap whose sigma is {@code sigma[i]} at cloud age {@code ages[i]} (ascending),
     * growing at the last interval's rate after the last, seen at {@code distance}: the first age it reaches the receiving
     * layer's {@link #need}, linear
     * between entries; the first age when already resolved; infinity with no entries.
     */
    public static double start(double[] ages, double[] sigma, int count, double distance, double froxelPerM) {
        if (count == 0) return Double.POSITIVE_INFINITY;
        double need = need(distance, froxelPerM);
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
