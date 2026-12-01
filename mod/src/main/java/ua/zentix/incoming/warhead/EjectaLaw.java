package ua.zentix.incoming.warhead;

import java.util.function.DoubleSupplier;

/**
 * Crater ejecta speed law, shared by the server's kept clods ({@link DebrisSpawner}) and the client's curtain and nearby clods
 * ({@code client.fx.smoke.Ejecta}): Housen, Schmidt, Holsapple, "Crater ejecta scaling laws", J. Geophys. Res. 88(B3), 1983 — an
 * element ejected at distance x from the centre leaves at v = C₂·√(g·R)·(x/R)^(−1/μ); dry porous soil μ ≈ {@value #MU} (Housen,
 * Holsapple, Icarus 211, 2011), C₂ = {@value #C2} (est., from their sand plots); nothing within {@value #FROM} R (est.); mass uniform
 * by hemisphere volume, share u = (x/R)³; {@value #ANGLE_DEG}° ± {@value #SPREAD_DEG}° above the face (est.), uniform azimuth.
 * Metres, seconds, without Minecraft.
 */
public final class EjectaLaw {
    public static final double MU = 0.41, C2 = 0.55;
    public static final double FROM = 0.2;
    public static final double ANGLE_DEG = 45, SPREAD_DEG = 10;
    public static final double G = 9.80665;

    private EjectaLaw() {}

    /** Exit speed at rim of a crater of radius {@code radius}, m/s. */
    public static double rim(double radius) {
        return C2 * Math.sqrt(G * Math.max(radius, 0));
    }

    /** Exit speed of the element at volume share {@code u}, m/s (no faster than at the inner cutoff). */
    public static double speed(double radius, double u) {
        return rim(radius) * Math.pow(Math.max(u, FROM * FROM * FROM), -1 / (3 * MU));
    }

    /**
     * One piece of the ejecta of a crater of radius {@code radius}: horizontal distance from the centre (m), horizontal and vertical
     * exit speed (m/s) and azimuth (rad) into {@code out} (four numbers).
     */
    public static void piece(double radius, DoubleSupplier random, double[] out) {
        double uMin = FROM * FROM * FROM, u = uMin + (1 - uMin) * random.getAsDouble();
        double v = speed(radius, u), el = Math.toRadians(ANGLE_DEG + (random.getAsDouble() * 2 - 1) * SPREAD_DEG);
        out[0] = Math.cbrt(u) * radius;
        out[1] = Math.cos(el) * v;
        out[2] = Math.sin(el) * v;
        out[3] = random.getAsDouble() * 2 * Math.PI;
    }
}
