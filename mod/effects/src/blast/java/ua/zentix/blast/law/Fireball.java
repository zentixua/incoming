package ua.zentix.blast.law;

import ua.zentix.base.api.BlackBody;
import ua.zentix.base.api.SiteAir;

/**
 * The fire of a charge and of the fuel it bursts, from laws alone: its ball, light and hot gas follow charge, fuel and air. Metres, seconds, kilograms.
 * One for every explosion, whoever draws it.
 * <p>
 * <b>Heat.</b> The cloud rises from heat left in the gas: {@link #HE_HEAT} per kg TNT for explosives; for fuel,
 * heat of combustion minus the fireball's radiated share ({@link #RADIANT}). Buoyancy of total heat Q is
 * B = g·Q / (ρ·c_p·T) (m⁴/s²).
 * <p>
 * <b>Rise</b> is a Morton–Taylor–Turner thermal (Proc. R. Soc. A 234, 1956; equations in Bhamidipati &amp; Woods,
 * JFM 2023, eqs. 2.1–2.3): a sphere of radius R rises at W, entraining air through its surface at αW
 * (α = {@value #ALPHA}, MTT experiments), accelerates from buoyancy g', and loses it in stable air (Brunt–Väisälä frequency N):
 * d(R³)/dt = 3α·R²W, d(R³W)/dt = R³g', d(R³g')/dt = −N²·R³W. A point source's maximum height is
 * (8F/(α³N²))^¼ with F = R³g' (B = 4π/3·F), reached in π/N seconds; radius is α·height. The gas then stays at this height, carried by the wind of its
 * height. The fireball sets height and radius in the first seconds: the initial volume is where
 * heat Q maintains the ball temperature ({@link #FUEL_BALL_K} or the end of the explosive ball).
 * <p>
 * <b>Fireballs.</b> Fuel ball: CCPS (1994), “Guidelines for Evaluating the Characteristics of Vapor Cloud
 * Explosions, Flash Fires and BLEVEs”: D = 5.8·M^⅓ m, burns for 0.45·M^⅓ s (M &lt; 30 t; M is ball fuel excluding the crater share,
 * {@link FuelBall#POOL_SHARE}), center rises to 0.75·D; emits
 * 200–350 kW/m²: a {@value #FUEL_BALL_K} K black body (midpoint). Detonation-product ball: radius 1.7·W^⅓ m, shines for
 * 0.2·W^0.35 s (est.: its source is not found), 3000 K → 1500 K (detonation products:
 * 3000–5000 K, Ciccarelli et al. review in Shock Waves 2021; end value is est.). After burning, the ball does not go dark;
 * it cools by entraining air: the same MTT thermal ({@link #cooling}), starting from the ball at burn end (its radius and
 * temperature). Gas temperature T = T_a/(1 − g'/g) falls as the ball grows; it shines while hotter than the Draper point
 * ({@value #DRAPER_K} K). Spectrum follows Planck, but emissivity comes from the {@link Radiation} budget: visible
 * energy for HE, total radiated energy for fuel, including cooling. Size and timing stay unchanged. Additional
 * radiative gas cooling is not modeled; temperature and temporal profile shape remain approximations.
 */
public class Fireball {
    public static final double G = 9.80665, RHO = 1.225, CP = 1005, T_AIR = 288.15;
    /** Ambient air around the cloud, K. */
    public static final double T_AIR_K = T_AIR;
    /** Thermal entrainment (MTT 1956). */
    public static final double ALPHA = 0.285;
    /**
     * ISO 2533 standard-atmosphere stability up to 11 km: N² = g/T·(dT/dz + g/c_p), lapse rate −6.5 K/km gives N ≈ 0.0105 s⁻¹.
     */
    public static final double N_STANDARD = Math.sqrt(G / T_AIR * (-0.0065 + G / CP));
    /**
     * Explosive heat in cloud gas, J per kg TNT, from cloud measurements: stabilized chemical-explosion cloud top
     * 92.6·W^0.25 m (W in kg TNT, “average atmosphere”; Church H. W., “Cloud Rise from High-Explosives Detonations”,
     * Sandia SC-RR-68-903, 1969). For an MTT thermal in standard atmosphere this top is (1 + α)·maximum height. This gives
     * 1.3 MJ/kg, 0.31 of TNT's 4.184 MJ/kg energy; blast wave and radiation carry the rest. The MTT law itself yields
     * height ∝ W^¼, as in Church.
     */
    public static final double HE_HEAT;
    /** Fuel-fireball heat share lost to radiation: 0.25–0.4 (CCPS), midpoint, est. */
    public static final double RADIANT = 0.3;
    /** Fuel-ball black body, K: 275 kW/m² (midpoint of CCPS 200–350) = σT⁴. */
    public static final double FUEL_BALL_K = Math.pow(FuelBall.SURFACE_POWER / 5.670374e-8, 0.25);
    /** Explosive ball: start and end of life, K (⚠ est.: no visible-temperature measurements by age). */
    /** Radius of the ball of a charge's own products, m for the cube root of a kilogram. */
    public static final double BALL = 1.7;

    /** How long that ball burns, s. */
    public static double burns(double kg) {
        return 0.2 * Math.pow(kg, 0.35);
    }

    public static final double HE_BALL_HOT = 3000, HE_BALL_END = 1500;
    /** Cloud stays visible while transverse center optical depth exceeds this (contrast threshold 0.02). */
    public static final double SEEN = 0.02;
    /** Draper point: colder gas does not glow, K. */
    public static final double DRAPER_K = 798;
    /**
     * Gas hotter than this fully shines as fire body: a 1200 K black body is about one hundredth of the fuel ball's brightness
     * (by Wien at 555 nm); beyond this the cooling ball is more smoke than fire, K.
     */
    public static final double GLOW_FULL_K = 1200;
    static {
        // point source in standard atmosphere: top (1 + α)·(8F/(α³N²))^¼ = 92.6·W^¼ gives F per kg TNT
        double top = 92.6 / (1 + ALPHA);
        double f = Math.pow(top, 4) * ALPHA * ALPHA * ALPHA * N_STANDARD * N_STANDARD / 8;
        HE_HEAT = 4 * Math.PI / 3 * f * RHO * CP * T_AIR / G;
    }

    /** Kilograms of TNT and of the fuel in the ball, joules a kilogram of that fuel gives. */
    public final double kg, fuel, joules;
    public final SiteAir air;
    /** Burst height above ground below the explosion point, m (0 is surface impact). */
    public final double hob;

    /** Total-heat buoyancy, m⁴/s²; F = 3B/(4π). */
    public final double buoyancy;
    /** Fuel ball: diameter, m, and burn duration, s (0 means no fuel). */
    public final double fuelBall, fuelBallSeconds;
    /** Explosive ball: radius, m, and glow duration, s. */
    public final double heBall, heBallSeconds;
    /** End of ball burning (fuel and detonation products), s. */
    public final double burnSeconds;
    /** End of ball glow, s: cooled to Draper point; afterward the cloud is a thermal. */
    public final double fireSeconds;
    /** Energy-budget radiation: HE pulse and fuel emissivity, without eye adaptation. */
    final Radiation radiation;
    /** Ball cooling after burning: MTT thermal from the ball at burn end ({@link #burnSeconds}). */
    public final Thermal cooling;
    /** Ball radius at burn end, m, and its center height then. */
    final double burnRadius, burnHeight;
    /** Cloud rise ({@link Thermal}). */
    public final Thermal thermal;
    /** Maximum rise speed, m/s. */
    final double maxRise;
    /** Maximum center height and time reached, s; radius there. */
    public final double topZ, topSeconds, topR;

    /** Least radius of the gas at the start, m. */
    private static final double SIZE_MIN = 0.5;

    /**
     * @param kg     of TNT; 0: none
     * @param fuel   kilograms burning in the ball ({@link FuelBall#ballKg}); 0: none
     * @param joules a kilogram of it gives
     * @param hob    over the ground under it, m; 0: on it
     */
    public Fireball(double kg, double fuel, double joules, double hob, SiteAir air) {
        this.kg = kg;
        this.fuel = Math.max(0, fuel);
        this.joules = joules;
        this.air = air;
        this.hob = Math.max(0, hob);
        double heat = kg * HE_HEAT + this.fuel * joules * (1 - RADIANT);
        buoyancy = G * heat / (RHO * CP * T_AIR);
        fuelBall = FuelBall.diameter(this.fuel);
        fuelBallSeconds = FuelBall.seconds(this.fuel);
        heBall = BALL * Math.cbrt(kg);
        heBallSeconds = burns(kg);
        burnSeconds = Math.max(fuelBallSeconds, heBallSeconds);
        // initial volume: heat maintains ball temperature (ideal gas at equal pressure gives g' = g·(1 − T_a/T))
        double ballK = this.fuel > 0 ? FUEL_BALL_K : HE_BALL_END;
        // thermal heights are relative to explosion point: a burst 100 m above a street is not in street shelter
        thermal = new Thermal(buoyancy, G * (1 - T_AIR / ballK), SIZE_MIN, air.lifted(this.hob));
        maxRise = thermal.maxRise();
        topZ = thermal.topZ();
        topR = thermal.topR();
        topSeconds = thermal.topSeconds();
        // cooling: ball at burn end is a thermal with the same heat, its radius and temperature
        boolean fuelLast = this.fuel > 0 && fuelBallSeconds >= heBallSeconds;
        burnRadius = fuelLast ? 0.5 * fuelBall : heBall;
        // the same center as the burning ball at the last burning instant ({@link #ballHeight})
        burnHeight = onGround(burnRadius) + lift(burnSeconds);
        cooling = new Thermal(buoyancy, G * (1 - T_AIR / (fuelLast ? FUEL_BALL_K : HE_BALL_END)), Math.max(burnRadius, SIZE_MIN), air.lifted(this.hob));
        fireSeconds = glowEnd();
        radiation = Radiation.of(this);
    }

    /**
     * Gas share at temperature kelvin glowing as fire body (0 is smoke): smooth from Draper point to {@link #GLOW_FULL_K}.
     * Fireball body fades into smoke as smoke appears from the ball by the same share, without a seam.
     */
    public static double glowShare(double kelvin) {
        double u = Math.max(0, Math.min(1, (kelvin - DRAPER_K) / (GLOW_FULL_K - DRAPER_K)));
        return u * u * (3 - 2 * u);
    }

    /**
     * Thick cloud smoke light on screen at noon, white wall is 1: soot reflects R∞ ~0.03, dust ~0.3 (two streams,
     * R∞ = (1 − s)/(1 + s), s² = (1 − ω')/(1 − ω'g')); ⚠ est.: geometric mean 0.1. Cooling-ball glow is seen against it.
     */
    public static final double SMOKE_SEEN = 0.1;

    /**
     * Gas share at temperature kelvin visible as fire body when smoke is lit by sky strength sky (white wall at noon is 1;
     * day 1, night ~8·10⁻⁴, as the eye sees the sky): gas glow B(T) and sky light scattered by its
     * smoke ({@link #SMOKE_SEEN}·sky) add in a pixel. Fire is invisible below the contrast threshold ({@link #SEEN},
     * 0.02, Blackwell 1946) against smoke light; smoke is invisible below the same threshold against fire light; between, smooth
     * in log ratio (half at equality), capped by {@link #glowShare(double)} (whether gas glows at all).
     * Exactly 0 and 1 at the ends, not 1 − ε: a large ball carries tons of dust, even 0.04% is opaque (a dark lump over
     * the ball in daytime's first second). Eye adaptation is excluded: both get the same screen multiplier (with
     * adaptation to the ball at the eye, nearby cold gas would become a black lump at night). A 1260 K ball in daytime (3 s after
     * 1.3 t explosion, brightness ~0.009 white wall) is already smoke, still fire at night; temperature alone kept it fully
     * orange in daytime until 3.7 s. ⚠ Fire light on the smoke itself is excluded.
     */
    public static double glowShare(double kelvin, double sky) {
        double g = glowShare(kelvin);
        if (g <= 0) return 0;
        double b = glowLuminance(kelvin), smoke = SMOKE_SEEN * Math.max(sky, 0);
        if (smoke <= 0) return g;
        double edge = -Math.log(SEEN), u = Math.max(0, Math.min(1, (Math.log(b / smoke) + edge) / (2 * edge)));
        return g * u * u * (3 - 2 * u);
    }

    /**
     * Black-body luminance ({@link BlackBody#luminance}) from a log table in 10 K steps from Draper point (colder is
     * 0): fire share is computed for each frame clump; by Wien, brightness between nodes is exponential.
     */
    static double glowLuminance(double kelvin) {
        if (kelvin <= DRAPER_K) return 0;
        double i = Math.min(GLOW_LOG.length - 1.001, (kelvin - DRAPER_K) / 10);
        int k = (int) i;
        return Math.exp(GLOW_LOG[k] + (GLOW_LOG[k + 1] - GLOW_LOG[k]) * (i - k));
    }

    private static final double[] GLOW_LOG = new double[421];

    static {
        for (int i = 0; i < GLOW_LOG.length; i++) GLOW_LOG[i] = Math.log(BlackBody.luminance(DRAPER_K + 10.0 * i));
    }

    /**
     * Cloud soot share at age t already in the cloud thermal rather than cooling ball: 0 at burn end, 1 when the ball
     * cools to Draper point ({@link #fireSeconds}), smooth between (~0.8 s at 50 kg with a tank, ~1.4 s at 1.3 t).
     * ⚠ Joining two approximations: cloud MTT thermal starts at explosion, cooling ball at burn end, and their centers
     * diverge by then (~17 m at 1.3 t); while the ball glows, actual soot is in it.
     */
    public double handoff(double t) {
        if (t <= burnSeconds) return 0;
        if (t >= fireSeconds || fireSeconds <= burnSeconds) return 1;
        double u = (t - burnSeconds) / (fireSeconds - burnSeconds);
        return u * u * (3 - 2 * u);
    }

    /** Cooling-ball temperature at age t ≥ {@link #burnSeconds}, K. */
    double coolKelvin(double t) {
        return cooling.kelvin(t - burnSeconds);
    }

    /** When cooling ball drops below Draper point, s (step is a tick). */
    private double glowEnd() {
        double t = burnSeconds;
        while (t < burnSeconds + 120 && coolKelvin(t) > DRAPER_K) t += 0.05;
        return t;
    }

    /** Cloud center height above explosion point at age t, m. */
    public double height(double t) {
        return thermal.height(t);
    }

    /** Thermal radius (MTT top-hat) at age t, m; unchanged after apex. */
    public double radius(double t) {
        return thermal.radius(t);
    }

    /** Rise speed, m/s. */
    public double rise(double t) {
        return thermal.rise(t);
    }

    /** Center wind drift over t, m (x and z). */
    public double driftX(double t) {
        return thermal.driftX(t);
    }

    public double driftZ(double t) {
        return thermal.driftZ(t);
    }

    /**
     * Cloud gas temperature at age t, K: in fire stage, ball (explosive ball cools from {@link #HE_BALL_HOT}
     * to {@link #HE_BALL_END}, fuel ball holds {@link #FUEL_BALL_K}); then cooling ball ({@link #cooling}), then
     * thermal: T = T_a / (1 − g'/g).
     */
    public double kelvin(double t) {
        double gas = thermal.kelvin(t);
        if (t < fuelBallSeconds) return Math.max(gas, FUEL_BALL_K);
        if (t < heBallSeconds) return Math.max(gas, heBallKelvin(t));
        if (t < fireSeconds) return Math.max(gas, coolKelvin(t));
        return gas;
    }

    /** Detonation-product ball temperature at age t, K. */
    public double heBallKelvin(double t) {
        double u = Math.min(1, t / Math.max(heBallSeconds, 1e-6));
        return HE_BALL_HOT + (HE_BALL_END - HE_BALL_HOT) * u;
    }

    /**
     * Glowing-ball radius (larger of the two) at age t, m: balls during burning, then cooling ball (grows by
     * entrainment); 0 when cooled to Draper point.
     */
    public double ballRadius(double t) {
        // cooling ball is a thermal from the volume maintaining ball temperature with its heat (with the charge's heat it is a few percent
        // larger than the CCPS ball): transition from ball radius at burn end over cooling, without size jump ({@link #handoff})
        if (t >= burnSeconds) return t < fireSeconds ? cooling.radius(t - burnSeconds) + (burnRadius - cooling.radius(0)) * (1 - handoff(t)) : 0;
        return Math.max(fuelBallRadius(t), heBallRadius(t));
    }

    /**
     * Hottest glowing-ball temperature, K: detonation-product ball while it shines, then fuel ball; 0 means
     * balls are dark.
     */
    public double ballKelvin(double t) {
        if (t < heBallSeconds) return heBallKelvin(t);
        if (t < fuelBallSeconds) return FUEL_BALL_K;
        return t < fireSeconds ? coolKelvin(t) : 0;
    }

    /** Detonation-product ball radius at age t, m (0 when dark): almost full in first percent of life, like ball frames. */
    public double heBallRadius(double t) {
        return t < heBallSeconds ? heBall * (0.3 + 0.7 * (1 - Math.exp(-t / (0.05 * heBallSeconds)))) : 0;
    }

    /** Fuel-ball radius at age t, m (0 when dark): {@link FuelBall#radius}, same ball causes server burns. */
    public double fuelBallRadius(double t) {
        return FuelBall.radius(fuelBall, fuelBallSeconds, t);
    }

    /** One body's light for {@link #ballLight} (called every frame on render thread, no new arrays). */
    private final double[] light = new double[4];

    /**
     * Surface light of glowing ball of radius {@link #ballRadius} at age t into {@code out} (r, g, b, luminance Y; white
     * wall at noon is 1): detonation-product and fuel balls together, each a gray body at its temperature with
     * area share (r/R)² (same flux as two balls) and emissivity from {@link #radiation}.
     */
    public void ballLight(double t, double[] out) {
        java.util.Arrays.fill(out, 0, 4, 0);
        double big = ballRadius(t);
        if (big <= 0) return;
        if (t >= burnSeconds) {
            BlackBody.light(coolKelvin(t), out);
            for (int i = 0; i < 4; i++) out[i] *= radiation.cooling();
            return;
        }
        double[] c = light;
        double he = heBallRadius(t), fuel = fuelBallRadius(t);
        if (he > 0) {
            BlackBody.light(heBallKelvin(t), c);
            double emissivity = radiation.he(t, he, heBallKelvin(t));
            for (int i = 0; i < 4; i++) out[i] += c[i] * emissivity * he * he / (big * big);
        }
        if (fuel > 0) {
            BlackBody.light(FUEL_BALL_K, c);
            for (int i = 0; i < 4; i++) out[i] += c[i] * radiation.fuel() * fuel * fuel / (big * big);
        }
    }

    /**
     * Source light at age t, without exposure or sky-light dependence. Smooth fading at Draper point
     * ({@link #glowShare(double)}) is presentation, only reducing the budget. Day/night body-to-smoke transition
     * ({@link #glowShare(double, double)}) is separate screen presentation, not a source-flux change.
     */
    public void emittedLight(double t, double[] out) {
        ballLight(t, out);
        double g = glowShare(ballKelvin(t));
        for (int i = 0; i < 4; i++) out[i] *= g;
    }

    /**
     * Center of ball of radius r growing from explosion point, above it, m: {@link FuelBall#onGround}: in the air it is no hemisphere.
     */
    double onGround(double r) {
        return FuelBall.onGround(r, hob);
    }

    /**
     * Burning fuel-ball rise by age t, m: {@link FuelBall#lift} (to 0.75·D at burn end). Detonation-product ball
     * inside fuel ball rises with it; without fuel, 0: product rise is the cooling ball ({@link #cooling}).
     */
    double lift(double t) {
        return FuelBall.lift(fuelBall, fuelBallSeconds, t, hob);
    }

    /**
     * Glowing-body center height, m: while balls burn, larger ball center ({@link #onGround} at its radius and shared
     * rise: smaller follows the same law, so swapping larger ball causes no center jump); during cooling, cooling-ball
     * thermal. Ball image, smoke/world light, and heat share it.
     */
    public double ballHeight(double t) {
        if (t >= burnSeconds) return burnHeight + cooling.height(t - burnSeconds) - cooling.height(0);
        return onGround(Math.max(fuelBallRadius(t), heBallRadius(t))) + lift(t);
    }

    /**
     * Glowing-body wind drift by age t, m (x and z): same as its smoke ({@link #driftX}); ball image,
     * light and heat travel with the clumps it cools into. With 450 kg, a tank and 5 m/s of wind that is
     * 21 m when it goes dark, more than its radius.
     */
    public double ballX(double t) {
        return driftX(t);
    }

    public double ballZ(double t) {
        return driftZ(t);
    }

    /**
     * Post-apex Briggs spread (open country, class {@code Air.spread}), horizontal and vertical σ,
     * m, over travel x = u·t, but no shorter than travel in 1 m/s wind: calm air mixes too.
     */
    static double spreadH(int cls, double x) {
        double[] a = {0.22, 0.16, 0.11, 0.08, 0.06, 0.04};
        return a[cls] * x / Math.sqrt(1 + 0.0001 * x);
    }

    static double spreadV(int cls, double x) {
        return switch (cls) {
            case 0 -> 0.20 * x;
            case 1 -> 0.12 * x;
            case 2 -> 0.08 * x / Math.sqrt(1 + 0.0002 * x);
            case 3 -> 0.06 * x / Math.sqrt(1 + 0.0015 * x);
            case 4 -> 0.03 * x / (1 + 0.0003 * x);
            default -> 0.016 * x / (1 + 0.0003 * x);
        };
    }

    /** Pictures of the baked fire ({@code fireball_NN}): the first {@value #BURNING} burn, equal in time, the rest cool by temperature. */
    public static final int PICTURES = 48, BURNING = 32;

    /** The picture that shows it at age t, with its fraction towards the next. */
    public double picture(double t) {
        return t < burnSeconds ? t / burnSeconds * (BURNING - 1)
                : BURNING - 1 + (PICTURES - BURNING) * Math.clamp((HE_BALL_END - ballKelvin(t)) / (HE_BALL_END - DRAPER_K), 0, 1);
    }
}
