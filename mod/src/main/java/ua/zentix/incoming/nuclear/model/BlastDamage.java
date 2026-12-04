package ua.zentix.incoming.nuclear.model;

import java.util.concurrent.ConcurrentHashMap;

/**
 * What a conventional charge's blast breaks: an equal-damage curve in pressure–impulse coordinates using Jarrett's law,
 * and explosion gas pressure in an enclosed room. Charge in kg TNT, pressure in kPa, impulse in Pa·s; surface explosion
 * ({@link BlastModel#surfaceOverpressureKpa}, {@link BlastModel#chemicalImpulse}).
 *
 * <p><b>Jarrett</b> (D. E. Jarrett, “Derivation of the British explosives safety distances”, Annals of the New York Academy
 * of Sciences 152, 1968): bomb damage-level radius for brick houses R = K·∛W / (1 + (3175/W)²)^⅙ (W — kg TNT, R — m;
 * K: A — nearly complete demolition 3.8, B — demolition of 50–75 % of exterior walls 5.6, Cb — uninhabitable 9.6,
 * Ca — moderate 28, D — windows and roof tiles 56). For a large charge, pressure causes damage: R = K·∛W, and K is the
 * scaled range where blast pressure falls to the threshold. For a small charge, impulse dominates: the blast is shorter
 * than the wall's response time, and radius grows as W^⅔.
 *
 * <p><b>Block curve.</b> The block pressure threshold P_c is the nuclear blast threshold ({@code BlockResponse}): the
 * scaled range where a large surface charge's pressure equals P_c (12 psi masonry — 3.6) is Jarrett's A, the radius where a
 * house is nearly completely demolished, so nearly every wall block there breaks. A block is one piece of wall: its
 * median breaking level is where half the walls go, Jarrett's B (50–75 % of external walls). Wall blocks therefore
 * break at K = that range × B/A (masonry 5.3, 5 psi wood 8.2); with the ±15 % threshold spread ({@code BlockResponse})
 * nearly all of them go at A and none beyond Cb. Glazing ({@link #GLAZING_KPA}) is the first thing a wave breaks
 * (Jarrett's windows level D is a separate datum, and glass is not a wall): it keeps its own range, and no wall block
 * breaks farther, so the weakest soft blocks share the glass range. Trees (leaves, logs) are not walls either and keep
 * the pressure range. Blast points (P, I) at Jarrett's radius for that K, for charges from 1 kg to 10⁷ kg, form the equal-damage
 * curve: a block breaks if its (P, I) point lies above and right of the curve. The hyperbola (P − P_c)(I − I_c) = k does
 * not reproduce this relation: for 3–2400 kg charges its error against Jarrett is 30–60 %, so the curve is tabulated from
 * the formula itself. Approximations: Jarrett was derived for brick houses and 50–1000 kg bombs; the same 3175 kg
 * transition is used for all blocks; the curve is not extended below 1 kg (requires at least the 1 kg impulse — estimate).
 * The nuke does not use the curve: its ruins break blocks by pressure alone at P_c ({@code BlockResponse}, DESIGN-nuke
 * §3.3). The two laws meet on a wall facing the burst: the B-level pressure (masonry 5.4 psi, concrete 10) is the
 * incident pressure whose normal reflection (the nuke's facing-wall load) is P_c within 6 %; a wall the wave runs
 * along takes the nuke's P_c incident.
 *
 * <p><b>Indoor gases</b> (UFC 3-340-02, 2008, fig. 2-152; power fit — estimate, ±30 % in the graph's middle):
 * P_qs ≈ 2.25·(W/V)^0.72 MPa, V — free volume, m³. Pressure lasts until gases escape through openings: decay time
 * τ = V / (C_d·A·c), C_d 0.6, c — 340 m/s (estimate: gas escaping an opening at sound speed); gas impulse is P_qs·τ.
 * Without openings τ is infinite — walls bear pressure alone. The fit covers the chart's range; below about 0.03 kg/m³
 * its 0.72 power would give more pressure than the gases hold: there P_qs is the energy bound (γ − 1)·Q·W/V, air γ 1.4
 * and Q the TNT heat of combustion, 15 MJ/kg (detonation 4.6 MJ/kg plus afterburning in the room's air; Cooper,
 * <i>Explosives Engineering</i>, 1996): the most any charge can raise a room's pressure.
 */
public final class BlastDamage {
    /** Jarrett's impulse-to-pressure transition, kg TNT. */
    public static final double JARRETT_W = 3175;
    /** Jarrett levels: K, m/kg^⅓. */
    public static final double JARRETT_A = 3.8, JARRETT_B = 5.6, JARRETT_CB = 9.6, JARRETT_CA = 28, JARRETT_D = 56;
    /** Charge grid of the curve: 1 kg to 10⁷ kg, 20 nodes per decade. */
    private static final int PER_DECADE = 20, NODES = 7 * PER_DECADE + 1;
    /** “Infinitely large” charge — used to derive threshold K. */
    private static final double HUGE = 1e12;
    /** Glazing threshold, kPa (0.8 psi, {@code BlockResponse.FRAGILE_PSI}): the farthest any block breaks (class javadoc). */
    public static final double GLAZING_KPA = BlastModel.kpa(0.8);
    /** Opening discharge coefficient and gas speed through it, m/s (est.). */
    private static final double VENT_CD = 0.6, VENT_SPEED = 340;

    private static final ConcurrentHashMap<Double, Curve> WALL_CURVES = new ConcurrentHashMap<>(), TREE_CURVES = new ConcurrentHashMap<>();

    private BlastDamage() {}

    /** Jarrett damage-level radius, m. */
    public static double jarrett(double k, double tntKg) {
        if (tntKg <= 0) return 0;
        double x = JARRETT_W / tntKg;
        return k * Math.cbrt(tntKg) / Math.pow(1 + x * x, 1 / 6.0);
    }

    /** Scaled range, m/kg^⅓, where a large surface charge's pressure falls to {@code pcKpa}. */
    public static double scaledRange(double pcKpa) {
        return BlastModel.rangeForSurfaceOverpressure(pcKpa, HUGE) / Math.cbrt(HUGE);
    }

    /**
     * Jarrett K, m/kg^⅓, at which half the blocks of threshold {@code pcKpa} break: wall blocks at Jarrett's B level
     * ({@link #scaledRange} × B/A), never beyond the glazing range; trees ({@code wall} false) at the pressure range.
     */
    public static double blockRange(double pcKpa, boolean wall) {
        double k = scaledRange(pcKpa);
        return wall ? Math.min(k * JARRETT_B / JARRETT_A, scaledRange(GLAZING_KPA)) : k;
    }

    /** Radius where charge {@code tntKg} breaks a wall block of threshold {@code pcKpa} in an open field, m (Jarrett). */
    public static double breakRange(double pcKpa, double tntKg) {
        return jarrett(blockRange(pcKpa, true), tntKg);
    }

    /**
     * Impulse, Pa·s, at which a blast of pressure {@code pKpa} breaks a wall block ({@code wall}) or a tree block of
     * threshold {@code pcKpa}; infinity — pressure below the curve's endless-load level (the B-level pressure for walls,
     * P_c for glazing and trees): will not break it however long it lasts.
     */
    public static double impulseToBreak(double pKpa, double pcKpa, boolean wall) {
        Curve c = wall ? WALL_CURVES.computeIfAbsent(pcKpa, pc -> new Curve(pc, true)) : TREE_CURVES.computeIfAbsent(pcKpa, pc -> new Curve(pc, false));
        if (pKpa <= c.floor) return Double.POSITIVE_INFINITY;
        double[] p = c.p, i = c.i;
        if (pKpa >= p[0]) return i[0];
        int last = p.length - 1;
        if (pKpa <= p[last]) return i[last] * (p[last] - c.floor) / (pKpa - c.floor);
        int lo = 0, hi = last;
        while (hi - lo > 1) {
            int m = (lo + hi) >>> 1;
            if (p[m] >= pKpa) lo = m;
            else hi = m;
        }
        double u = (Math.log(p[lo]) - Math.log(pKpa)) / (Math.log(p[lo]) - Math.log(p[hi]));
        return Math.exp(Math.log(i[lo]) + u * (Math.log(i[hi]) - Math.log(i[lo])));
    }

    /** Whether the blast (pressure {@code pKpa}, impulse {@code iPas}) breaks a wall block of threshold {@code pcKpa}. */
    public static boolean breaks(double pKpa, double iPas, double pcKpa) {
        return breaks(pKpa, iPas, pcKpa, true);
    }

    /** Whether the blast breaks a wall block ({@code wall}) or a tree block of threshold {@code pcKpa}. */
    public static boolean breaks(double pKpa, double iPas, double pcKpa, boolean wall) {
        return iPas >= impulseToBreak(pKpa, pcKpa, wall);
    }

    /**
     * Share of the blast passing through a broken block: the blast loses the impulse spent breaking it (on the curve at
     * this pressure); the rest passes through. A block exactly at threshold absorbs it entirely; one deep in the zone barely
     * impedes it. Estimate: no diffraction or reflection from debris.
     */
    public static double passes(double pKpa, double iPas, double pcKpa, boolean wall) {
        double need = impulseToBreak(pKpa, pcKpa, wall);
        return need >= iPas ? 0 : 1 - need / iPas;
    }

    /** Air's heat capacity ratio and TNT's heat of combustion, J/kg, for the gas energy bound (class javadoc). */
    private static final double AIR_GAMMA = 1.4, TNT_COMBUSTION = 15e6;

    /**
     * Explosion gas pressure for {@code tntKg} in enclosed volume {@code volumeM3}, kPa: the UFC 3-340-02 fit (estimate),
     * at most the gases' energy bound (class javadoc).
     */
    public static double quasiStaticKpa(double tntKg, double volumeM3) {
        if (tntKg <= 0 || volumeM3 <= 0) return 0;
        double density = tntKg / volumeM3;
        return Math.min(2250 * Math.pow(density, 0.72), (AIR_GAMMA - 1) * TNT_COMBUSTION * density / 1000);
    }

    /** Gas pressure duration in volume {@code volumeM3} with openings {@code ventM2}, s (infinity — no openings). */
    public static double ventSeconds(double volumeM3, double ventM2) {
        return ventM2 <= 0 ? Double.POSITIVE_INFINITY : volumeM3 / (VENT_CD * ventM2 * VENT_SPEED);
    }

    /**
     * Whether gases build a quasi-static pressure in {@code volumeM3} with {@code openM2} of openings standing when the
     * charge goes off: they do when venting takes longer than one sound crossing of the space (V^1/3 / c, est.: the least
     * time the reflections need to even the pressure out). A space open along a whole side (under an eave, a porch, a
     * bridge: A/V^2/3 above 1/C_d, about 1.7) vents first and holds none.
     */
    public static boolean holdsGas(double volumeM3, double openM2) {
        return ventSeconds(volumeM3, openM2) > Math.cbrt(volumeM3) / VENT_SPEED;
    }

    /** Equal-damage curve for threshold P_c: pressure decreases, impulse increases with charge. */
    private static final class Curve {
        final double[] p = new double[NODES], i = new double[NODES];
        /** Pressure below which no impulse breaks the block: the curve's level for an endless load, kPa. */
        final double floor;

        Curve(double pcKpa, boolean wall) {
            double k = blockRange(pcKpa, wall);
            floor = BlastModel.surfaceOverpressureKpa(k * Math.cbrt(HUGE), HUGE);
            for (int j = 0; j < NODES; j++) {
                double w = Math.pow(10, (double) j / PER_DECADE);
                double r = jarrett(k, w);
                p[j] = BlastModel.surfaceOverpressureKpa(r, w);
                i[j] = BlastModel.chemicalImpulse(r, w, true);
            }
        }
    }
}
