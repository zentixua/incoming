package ua.zentix.incoming.client.fx.smoke;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.warhead.EjectaLaw;

/**
 * Clods thrown from a loose-soil crater ({@code BlastEffects.ejecta}), without Minecraft: each piece's exit speed, position and angle.
 * Metres, seconds. The fine part of the ejecta is the matter engine's ({@code matter.source.Burst}).
 * <ul>
 * <li><b>Speed</b>: Housen, Schmidt, Holsapple, "Crater ejecta scaling laws", J. Geophys. Res. 88(B3), 1983: element
 * ejected at distance x from centre has v = C₂·√(g·R)·(x/R)^(−1/μ); dry porous soil μ ≈ {@value #MU} (same target class,
 * Housen, Holsapple, Icarus 211, 2011, physics.md [S07]); (est.) C₂ = {@value #C2} estimated from their sand plots;
 * (est.) no ejecta within {@value #FROM} R from centre (fast tail sensitive to cutoff, mass a few percent). Mass uniform by hemisphere volume at radius x: share u = (x/R)³.</li>
 * <li><b>Angle</b>: {@value #ANGLE_DEG}° ± {@value #SPREAD_DEG}° above horizontal, uniform (est.) (code estimate: sources lack
 * contact-charge angular distribution, physics.md), uniform azimuth; instantaneous ejection at explosion (excavation
 * lasts milliseconds to tens of milliseconds versus seconds of flight).</li>
 * </ul>
 */
public final class Ejecta {
    /** Housen et al. 1983 law for dry soil: μ and C₂ (est.), shared with the server's kept clods ({@link EjectaLaw}). */
    public static final double MU = EjectaLaw.MU, C2 = EjectaLaw.C2;
    /** No ejecta inside this fraction of crater radius from centre (est.). */
    public static final double FROM = EjectaLaw.FROM;
    /** Ejection angle above horizontal and spread to either side, degrees (est.). */
    public static final double ANGLE_DEG = EjectaLaw.ANGLE_DEG, SPREAD_DEG = EjectaLaw.SPREAD_DEG;

    /** Crater radius, m; speed at its rim, m/s. */
    public final double radius, vRim;
    /** Volume share at cutoff: (FROM)³. */
    final double uMin;

    /** @param radius crater radius, m */
    public Ejecta(double radius) {
        this.radius = Math.max(0, radius);
        vRim = EjectaLaw.rim(this.radius);
        uMin = FROM * FROM * FROM;
    }

    /** Piece receiver: ejection position (m, world) and velocity, m/s. */
    public interface Pieces {
        void piece(Vec3 at, Vec3 velocity);
    }

    /**
     * {@code n} pieces of this ejecta from face at {@code origin}, outward {@code up} (up for crater, opposite hole axis
     * for breached slab front): uniform volume share u, ejection position R·u^⅓ on face, speed
     * {@link #speed}, face-relative angle {@value #ANGLE_DEG}° ± {@value #SPREAD_DEG}°, uniform azimuth; piece starts
     * half a metre above face (outside its block). Particle handles gravity (world down).
     */
    public void pieces(Vec3 origin, Vec3 up, int n, java.util.function.DoubleSupplier random, Pieces out) {
        Vec3 u0 = up.normalize();
        Vec3[] across = across(u0);
        for (int i = 0; i < n; i++) {
            double u = uMin + (1 - uMin) * random.getAsDouble();
            double v = speed(u);
            double el = Math.toRadians(ANGLE_DEG + (random.getAsDouble() * 2 - 1) * SPREAD_DEG), az = random.getAsDouble() * Math.PI * 2;
            Vec3 side = across[0].scale(Math.cos(az)).add(across[1].scale(Math.sin(az)));
            out.piece(origin.add(side.scale(from(u))).add(u0.scale(0.5)), side.scale(Math.cos(el) * v).add(u0.scale(Math.sin(el) * v)));
        }
    }

    /** Two unit vectors perpendicular to unit {@code n} and each other. */
    public static Vec3[] across(Vec3 n) {
        Vec3 ref = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 a = n.cross(ref).normalize();
        return new Vec3[]{a, n.cross(a).normalize()};
    }

    /** Speed of volume-share u element (from crater centre), m/s: v = v_rim·u^(−1/(3μ)). */
    public double speed(double u) {
        return vRim * Math.pow(Math.max(u, uMin), -1 / (3 * MU));
    }

    /** Ejection position, m from centre: x = R·u^⅓. */
    public double from(double u) {
        return Math.cbrt(Math.max(u, 0)) * radius;
    }

}
