package ua.zentix.incoming.client.fx.probe;

/**
 * Young cloud to puffs by resolvability ({@code docs/design/smoke-matter.md} section 7): the receiving layer resolves the
 * seeded puffs once their sigma is two of its cells at the cloud's distance; from then the young cloud fades and the puffs
 * appear over T = clamp(0.25 t_s, 2, 5) s. Drawn = (1 − h) young + h puffs; both carry the seed's extinction, so the drawn
 * extinction is conserved. Minecraft-free.
 */
public final class Handover {
    private Handover() {}

    /** Near clipmap levels: cell, m, and half extent, m. */
    public static final double[] CELL = {1, 2, 4}, REACH = {64, 128, 256};
    /** Froxel lateral size per metre of distance (160 columns over a 70 degree view). */
    public static final double FROXEL_PER_M = 2 * Math.tan(Math.toRadians(35)) / 160;

    /** Cell of the layer that receives matter at {@code distance} m. */
    public static double cell(double distance) {
        for (int k = 0; k < CELL.length; k++) if (distance < REACH[k] * 0.9) return CELL[k];
        return Math.max(CELL[CELL.length - 1], distance * FROXEL_PER_M);
    }

    /** Fade length, s. */
    public static double length(double seedAge) {
        return Math.clamp(0.25 * seedAge, 2, 5);
    }

    /**
     * Age at which the handover starts for a puff sigma {@code sigma(t)} growing at {@code grow} m/s from {@code sigmaAtSeed}
     * at seed age {@code seedAge}, seen at {@code distance}.
     */
    public static double start(double seedAge, double sigmaAtSeed, double grow, double distance) {
        double need = 2 * cell(distance);
        if (sigmaAtSeed >= need || grow <= 0) return seedAge;
        return seedAge + (need - sigmaAtSeed) / grow;
    }

    /** Puffs' drawn share at cloud age {@code age}. */
    public static double share(double age, double start, double length) {
        return ProbeMath.smoothstep((age - start) / length);
    }
}
