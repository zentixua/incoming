package ua.zentix.incoming.warhead;

import ua.zentix.destruction.law.Crater;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Opening;
import ua.zentix.incoming.nuclear.model.CraterModel;

/**
 * Underground charge explosion, without Minecraft, shared by server (cavity, crushing, collapse, crater) and
 * client (cloud, sound). Scaled depth λ = d/W^⅓ (m/kg^⅓), radii proportional to W^⅓ (TM 5-855-1; Westine); W kg
 * TNT. Confined-blast laws are only roughly known: each value below explicitly an estimate with range.
 *
 * @param tnt charge, kg TNT
 * @param depth charge depth below overlying top, m
 */
public record BuriedBlast(double tnt, double depth) {
    /** Crushing zone in cavity radii (review says “several radii”, estimate). */
    static final double CRUSH = 3;
    /**
     * How far the stones of a cavity's roof fall, in cavity radii (estimate from underground nuclear test chimneys,
     * 4–6 radii): how loud and how late the collapse is. How deep it is still felt at the top: {@link #subsides}.
     */
    static final double CHIMNEY = 5;

    /** Overburden density, kg/m³ (estimate: soil 1600–2000, rock 2600–2700). */
    static final double ROCK_DENSITY = 2400;

    /**
     * Roof collapse energy above cavity {@code volume} m³, kg TNT: cavity-volume rock falls chimney height
     * ({@link #CHIMNEY} cavity radii), m·g·h.
     */
    public static double collapseTnt(double volume) {
        double r = Math.cbrt(3 * volume / (4 * Math.PI));
        return volume * ROCK_DENSITY * 9.80665 * CHIMNEY * r / BunkerImpact.TNT_J;
    }

    /** W^⅓, kg^⅓. */
    public double cube() {
        return Math.cbrt(tnt);
    }

    /** Scaled depth λ, m/kg^⅓. */
    public double scaledDepth() {
        return depth / cube();
    }

    /** Explosion ejects ground outward (λ < {@link Crater#HELD}): ejecta crater/cloud like surface burst. */
    public boolean breaches() {
        return scaledDepth() < Crater.HELD;
    }

    /** Radius of the hollow it presses in the rock it has gone down to, m. */
    public double cavity() {
        return Opening.hollow(tnt, Cut.ROCK);
    }

    /** Crushing-zone radius, m. */
    public double crush() {
        return CRUSH * cavity();
    }

    /** Tunnel/cave roof collapse reach, m. */
    public double fracture() {
        return Opening.shaken(tnt);
    }

    /** Chimney height above cavity center, m. */
    public double chimney() {
        return CHIMNEY * cavity();
    }

    /** The ground over the charge sinks: the blast did not break out, but the hollow in this material is not filled before the top ({@link Opening#sinks}). */
    public boolean subsides(Cut in) {
        return !breaches() && depth <= Opening.sinks(tnt, in);
    }

    /** Volume of the hollow the charge presses in this material, m³. */
    public double hollow(Cut in) {
        return 4.0 / 3 * Math.PI * Math.pow(Opening.hollow(tnt, in), 3);
    }

    /** The crater it throws out of the ground, as wide as nothing if it is held in. */
    public Crater crater(CraterModel.Soil soil) {
        return soil.crater(tnt, depth);
    }

    /**
     * Charge energy fraction entering air as wave ({@code hole} is bore cross-section, m²; 0 absent). Deep burst
     * vents only bore gases: bore share of cavity wall, hole / (4π·R²) (estimate: 2.4 t, 0.8 m bore gives 0.35%).
     * Breakout gives 1 − λ (full charge at surface, bore share at boundary; estimate).
     */
    public double airShare(double hole) {
        double r = cavity(), through = Math.min(1, hole / (4 * Math.PI * r * r));
        return breaches() ? Math.max(through, 1 - Math.max(0, scaledDepth()) / Crater.HELD) : through;
    }

    /** Charge heard/seen above ground, kg TNT: {@link #airShare} of charge. */
    public double airCharge(double hole) {
        return tnt * airShare(hole);
    }
}
