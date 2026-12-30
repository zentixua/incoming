package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.blast.law.Thermal;
import ua.zentix.incoming.client.fx.plume.Motor;

/**
 * A motor's jet over the ground: what of its products the ground takes, and what stays in the air as trail. Without Minecraft.
 * <p>
 * A jet remains a jet while momentum carries it: at Morton length L_M = M^¾/F^½ (M = ṁ·u/ρ — momentum flux, F = g·Q̇/(ρ·c_p·T) — buoyancy
 * flux; Morton 1959, Fischer et al., “Mixing in Inland and Coastal Waters”, 1979, §9.1), buoyancy overtakes momentum. If it reaches
 * ground sooner (half-width 0.094 of length — Pope, “Turbulent Flows”, 2000, table 5.1), it spreads along the ground, and the products
 * stay by the launcher as the matter engine's cloud ({@code matter.source.Jets}); farther, they are trail ({@code TrailModel}). Rocket
 * ground clouds are described by Bjorklund et al., “User's Manual for REEDM”, NASA CR-3646 (December 1982), §2, p. 3: hot exhaust forms a
 * buoyant ground cloud during the first seconds around launch, distinct from the trail. The jet-length criterion is an estimate
 * (est.), not a REEDM formation-height rule; launches can be angled.
 * <p>
 * Dust is an order-of-magnitude estimate (est.): {@value #DUST_PER_KG} kg per kg exhaust striking loose soil (Apollo landings: tonnes of
 * regolith per ~tonne fuel in final tens of seconds, Metzger et al., 2011).
 */
public final class LaunchJet {
    /** Round-jet half-width per length (Pope 2000, table 5.1). */
    public static final double SPREAD = 0.094;
    /** Dust per kg exhaust striking loose soil, kg (est.) (order of magnitude). */
    public static final double DUST_PER_KG = 1;
    /** Round-jet axial speed decay: u/u₀ = B·d′/x, B = 5.8 (Pope 2000, table 5.1; Hussein et al. 1994). */
    static final double JET_DECAY = 5.8;

    private LaunchJet() {}

    /** Morton length of engine motor jet at ground, m. */
    public static double mortonLength(Motor motor) {
        double m = motor.exhaust() * motor.velocity() / CloudModel.RHO;
        double f = Thermal.buoyancy(motor.heatFlow());
        return f <= 0 ? Double.POSITIVE_INFINITY : Math.pow(m, 0.75) / Math.sqrt(f);
    }

    /**
     * Where jet from nozzle height metres above ground, pointing with vertical component jetY (−1 — vertically
     * down), touches ground with its half-width: axial path, m; infinity — no contact.
     */
    public static double reach(double height, double jetY) {
        double down = -jetY + SPREAD * Math.sqrt(Math.max(0, 1 - jetY * jetY));
        if (down <= 1e-6) return Double.POSITIVE_INFINITY;
        return Math.max(0, height) / down;
    }

    /**
     * Share of the jet's products the ground takes, the rest laid as trail: a jet is jet-like below its Morton
     * length and plume-like beyond five of them (Papanicolaou and List, J. Fluid Mech. 195 (1988) 341–391), so the share falls
     * smoothly over a factor {@value #TRANSITION} of reach/L_M, centred on L_M (est.: the cloud holds about what a step at L_M,
     * ground struck or not, gives it). A step at L_M leaves a hole in the trail where the jet leaves the ground: the last cloud
     * point carries the jet column only (0.031 of the trail's matter) and the next one the whole trail.
     */
    public static double groundShare(Motor motor, double height, double jetY) {
        double l = reach(height, jetY);
        if (!(l < Double.POSITIVE_INFINITY)) return 0;
        if (l <= 0) return 1;
        double x = Math.clamp(Math.log(l / mortonLength(motor)) / Math.log(TRANSITION) + 0.5, 0, 1);
        return 1 - x * x * (3 - 2 * x);
    }

    /** Width of the jet-to-plume transition in reach over Morton length ({@link #groundShare}). */
    static final double TRANSITION = 5;

    /**
     * Matter of a trail point laid while the ground takes share {@code ground} of the products, of the trail's: what the ground does
     * not take, and of what it takes the jet column carrying it there ({@link #column}).
     */
    public static double pointMatter(double ground, double column) {
        return 1 - ground + ground * column;
    }

    /**
     * Share of the smoke the ground takes that gets there, the rest is laid on the way in the jet: with {@link #pointMatter} once. {@code laid}: smoke a trail lays in a second
     * against what the motor gives, for one that burns longer than its flight at the game's speed lays less of it.
     */
    public static double lands(double column, double laid) {
        return 1 - column * Math.clamp(laid, 0, 1);
    }

    /**
     * Dust in a second of the column left in the air, kg: the jet draws in the cloud it raises round itself, so what hangs of it has as much dust to its smoke as the ground cloud has, and what the ground no longer strikes has none (est.; of a motor whose thrust still rises or falls less, by its flow, while its trail is laid at the full one); the ground's part
     * gives that much less ({@link #lands} with {@code laid} of the matter engine's share alone). With all of it at the ground the column's foot was clean smoke in the shade, a grey-blue veil in a brown cloud.
     * {@code ground}: {@link #groundShare}.
     */
    public static double columnDust(Motor motor, double ground, double column, double laid) {
        return DUST_PER_KG * motor.exhaust() * ground * (1 - lands(column, laid));
    }

    /** Variable-density diameter d′ = d·√(ρ_exit/ρ) of all nozzles together, m (Chen, Rodi 1980; Thring, Newby 1953). */
    static double diameter(Motor motor) {
        return 2 * motor.exitRadius() * Math.sqrt(motor.nozzles() * motor.exitDensity() / CloudModel.RHO);
    }

    /**
     * Trail-matter fraction in the jet column x metres behind nozzle while jet strikes ground. These ticks'
     * products go into ground cloud, but not instantaneously: jet carries them from nozzle to ground, forming
     * visible rocket-to-cloud launch column (without it, rear launch frame was empty under missile while jet
     * reached ground — empty up to ~38 m altitude for missile booster). Matter follows axial jet speed
     * u(x) = u₀·B·d′/x (no faster than exit), ṁ/u(x) per column metre; projectile-laid trail carries ṁ·inverse
     * (inverse — seconds per metre of projectile path, {@code TrailModel.inverseSpeed}). Fraction is
     * 1/(u(x)·inverse), at most 1. Jet speed relative to air, without projectile velocity (during launch small
     * compared with hundreds of m/s jet).
     *
     * @param x           axial path from nozzle, m (path projectile travelled since it was at this point)
     * @param inverseSpeed seconds per trail metre when point was laid
     */
    public static double column(Motor motor, double x, double inverseSpeed) {
        double u = motor.velocity() * Math.min(1, JET_DECAY * diameter(motor) / Math.max(x, 1e-6));
        return Math.min(1, 1 / Math.max(u * inverseSpeed, 1e-12));
    }

}
