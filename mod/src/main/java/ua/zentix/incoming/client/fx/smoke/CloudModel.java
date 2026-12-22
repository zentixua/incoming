package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.util.LocalWind;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.incoming.nuclear.model.BlackBody;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FuelFireball;
import ua.zentix.incoming.nuclear.model.FuelPool;

/**
 * The fire of a conventional explosion from laws, without Minecraft: its ball, light, hot gas and the fog of its wave follow charge, fuel
 * and air. Metres, seconds, kilograms; a block is a metre. Its smoke and dust are the matter engine's ({@code matter.source.Burst}); here
 * are the ball that burns and cools ({@code FarBlasts} draws it, {@code MatterGame} lights the matter with it), the gas whose
 * shimmer {@code HeatPass} shows, the condensation ({@link Condensation}) and the constants the engine's sources share.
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
 * {@link #POOL_SHARE}), center rises to 0.75·D; emits
 * 200–350 kW/m²: a {@value #FUEL_BALL_K} K black body (midpoint). Detonation-product ball: radius 1.7·W^⅓ m, shines for
 * 0.2·W^0.35 s (as in {@code FarBlasts}; original source not found, est.), 3000 K → 1500 K (detonation products:
 * 3000–5000 K, Ciccarelli et al. review in Shock Waves 2021; end value is est.). After burning, the ball does not go dark;
 * it cools by entraining air: the same MTT thermal ({@link #cooling}), starting from the ball at burn end (its radius and
 * temperature). Gas temperature T = T_a/(1 − g'/g) falls as the ball grows; it shines while hotter than the Draper point
 * ({@value #DRAPER_K} K). Spectrum follows Planck, but emissivity comes from the {@link FireballRadiation} budget: visible
 * energy for HE, total radiated energy for fuel, including cooling. Size and timing stay unchanged. Additional
 * radiative gas cooling is not modeled; temperature and temporal profile shape remain approximations.
 * <p>
 * <b>Crater fuel.</b> Fuel not sprayed into the ball remains in the crater, soaking the ground and burning out there:
 * share {@link #POOL_SHARE}, shared server law {@link FuelPool} (area is the crater circle, thin-layer burning):
 * ~2.5 min at ~2 MW for Shahed, ~16 min at ~3 MW for missile. The server decides where it burns: Minecraft fire on blocks where
 * fuel landed and drained ({@code warhead/FuelFires}); above it, its flame ({@link FirePlume}) while
 * it burns ({@code FireSmoke.pool}).
 * <p>
 * Detonations above {@link #CRATER_HOB} product-ball radii (airbursts) form no crater. Church supplies only the stabilized cloud's size
 * and height ({@link #HE_HEAT}).
 */
public final class CloudModel {
    static final double G = 9.80665, RHO = 1.225, CP = 1005, T_AIR = 288.15;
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
    public static final double FUEL_BALL_K = Math.pow(FuelFireball.SURFACE_POWER / 5.670374e-8, 0.25);
    /** Explosive ball: start and end of life, K (⚠ est.: no visible-temperature measurements by age). */
    public static final double HE_BALL_HOT = 3000, HE_BALL_END = 1500;
    /**
     * Soot: mass extinction (before delta-Eddington), m²/kg; albedo and asymmetry. Albedo 0.375: black smoke of single
     * large hydrocarbon fires near the source, 0.35–0.4 at 538 nm (aircraft in the Kuwait oil-fire plumes, Weiss &amp; Hobbs
     * 1992); the aged composite plume was 0.52–0.6, laboratory fresh black carbon 0.2–0.3 (Bond &amp; Bergstrom 2006).
     * The same albedo for detonation soot and engine soot is an estimate (⚠ est.). Extinction 10 m²/g (⚠ est.): with
     * this albedo, absorption 6.25 m²/g, near the 7.5 m²/g of fresh black carbon at 550 nm (Bond &amp; Bergstrom 2006).
     */
    public static final double SOOT_K = 1e4, SOOT_W = 0.375, SOOT_G = 0.5;

    /** Condensation drops, 5 µm: 3·2/(2·1000·5·10⁻⁶), m²/kg; asymmetry. */
    public static final double DROP_K = 600, DROP_G = 0.85;
    /**
     * Free detonation carbon remaining as soot after the ball's afterburning: open detonations turn a median 98.55 % of their
     * carbon into CO and CO₂ (22 detonations, small bulk charges to 900 kg field shots of TNT, Comp B and others; Mitchell,
     * Suggs, "Emission factors for the disposal of energetic materials by open burning and open detonation", EPA/600/R-98/103,
     * 1998, table 5.3), and TNT's free carbon is half its carbon (Kistiakowsky–Wilson; 52 % recovered as soot detonated in
     * vacuum, same report, table 1-1): 1.45/50 of the free carbon survives at the median, the rest of the carbon not turned into
     * CO and CO₂ counted as soot (an upper bound there; the 900 kg field shots' 96 ± 2 % give 0.04–0.12). A Grad or Lancet cap
     * is then a fifth soot by extinction, a grey-brown dust cloud as in footage.
     */
    public static final double SOOT_SURVIVES = 0.03;
    /** Soil density, kg/m³ (crater: {@link CraterModel#chargeVolume}). */
    public static final double SOIL_DENSITY = 1600;
    /** Loose crater-soil share becoming airborne dust finer than ~50 µm, est. (cohesive material: {@code BlastTarget.Matter#fines}). */
    public static final double DUST_LOFTED = 0.02;
    /**
     * Partition of the fine dust the charge itself lofts (destroyed-material fines and surface dust under the fireball) among
     * the buoyant cap, the stem between cap and ground, and the non-buoyant ground skirt (the ring the products push out along the ground): COMBIC
     * (Hoock et al., ARL-TR-1831, AD-A383001, app. B-2.1, table B-9, dry cohesive soil: small-particle “fireball” 0.00253
     * and stem 0.00734 of the apparent crater mass; the skirt is 1.875 times their sum) gives cap 0.089, stem 0.259 and
     * skirt 0.652; other COMBIC soils give a cap share within 0.023 of it (dry-to-moist sandy 0.067, wet cohesive 0.066, wet sand 0.063). WES TR EL-85-12
     * (AD-A169267, §63, §77) measured it: the upper buoyant part is black burn products with little dust, the dust lies
     * low (14.5–18.4 m for 6.8–11.3 kg C-4 where the visible top is 30 m). Dust of the wave beyond the fireball is not part of this
     * partition ({@code matter.source.GroundWave}).
     */
    public static final double CAP_SHARE = 0.00253 / ((0.00253 + 0.00734) * 2.875),
            STEM_SHARE = 0.00734 / ((0.00253 + 0.00734) * 2.875), SKIRT_SHARE = 1.875 / 2.875;

    /**
     * Nuclear-explosion energy share in blast: ~0.5 (Glasstone, Dolan, “The Effects of Nuclear Weapons”, 1977, §1.24:
     * about half blast, a third light, the rest radiation); HE TNT equivalent is the blast itself. Ground pressure from
     * W kg TNT matches a ground nuclear W/0.5 kg: Brode ({@code HobBlast}) versus Kinney–Graham
     * ({@code BlastModel}) gives yield ratios 1.4–2.4 over 1–50 psi for 6–1000 kg (CloudModelTest).
     */
    public static final double NUCLEAR_BLAST_SHARE = 0.5;
    /**
     * No crater above this fireball-radius share, as for nuclear explosions
     * ({@code CraterModel.formsCrater}: Glasstone and Dolan, 0.1 ball radius); HE uses the detonation-product ball
     * ({@link #heBall}). ⚠ Our sources give no HE experimental threshold: Kinney and Graham (1985) only state that a charge above
     * ground may form no crater.
     */
    public static final double CRATER_HOB = 0.1;
    /** Cloud stays visible while transverse center optical depth exceeds this (contrast threshold 0.02). */
    public static final double SEEN = 0.02;
    /** Draper point: colder gas does not glow, K. */
    public static final double DRAPER_K = 798;
    /**
     * Gas hotter than this fully shines as fire body: a 1200 K black body is about one hundredth of the fuel ball's brightness
     * (by Wien at 555 nm); beyond this the cooling ball is more smoke than fire, K.
     */
    public static final double GLOW_FULL_K = 1200;
    /**
     * Impact fuel share remaining in the crater to burn out (shared with server, {@link FuelFireball#POOL_SHARE}): the ball
     * burns the rest ({@link FuelFireball#ballKg}), determining its size, cloud-rise heat and soot; crater heat and soot
     * leave in a fire plume ({@code FireSmoke.pool}).
     */
    public static final double POOL_SHARE = FuelFireball.POOL_SHARE;
    /** Maximum cloud lifetime, s (beyond this it is haze over the area). */
    public static final double LIFE_MAX = 3600;

    static {
        // point source in standard atmosphere: top (1 + α)·(8F/(α³N²))^¼ = 92.6·W^¼ gives F per kg TNT
        double top = 92.6 / (1 + ALPHA);
        double f = Math.pow(top, 4) * ALPHA * ALPHA * ALPHA * N_STANDARD * N_STANDARD / 8;
        HE_HEAT = 4 * Math.PI / 3 * f * RHO * CP * T_AIR / G;
    }

    /**
     * Air at the explosion site.
     *
     * @param n       Brunt–Väisälä frequency, 1/s
     * @param windX   x wind 10 m above open field, m/s (world wind; local near-ground wind uses {@link #wind})
     * @param windZ   and z wind
     * @param shear   wind-profile exponent u(z) = u₁₀·(z/10)^p (0.1 daytime, 0.14 neutral, 0.3 night)
     * @param spread  Pasquill stability class (0 is A … 5 is F)
     * @param humidity humidity 0..1 (condensation cloud)
     * @param site    local near-ground wind: buildings, canopy, hill ({@link LocalWind}; field: {@link LocalWind#OPEN})
     */
    public record Air(double n, double windX, double windZ, double shear, int spread, double humidity, LocalWind site, double lift) {
        /** In open field. */
        public Air(double n, double windX, double windZ, double shear, int spread, double humidity) {
            this(n, windX, windZ, shear, spread, humidity, LocalWind.OPEN);
        }

        /** With local near-ground wind {@code site}; heights above the explosion surface. */
        public Air(double n, double windX, double windZ, double shear, int spread, double humidity, LocalWind site) {
            this(n, windX, windZ, shear, spread, humidity, site, 0);
        }

        /**
         * For callers measuring height from a point {@code dz} m above the explosion surface (airburst thermal measures from the
         * burst point): site correction at its actual height above the surface, profile unchanged.
         */
        public Air lifted(double dz) {
            return new Air(n, windX, windZ, shear, spread, humidity, site, lift + dz);
        }

        /** Windless standard atmosphere for checks. */
        public static final Air STANDARD = of(ua.zentix.incoming.util.Air.CALM, 0.5);

        /**
         * Air at the explosion site from world air ({@link ua.zentix.incoming.util.Air}, shared by flight, sound and smoke): stability
         * N, wind-profile exponent and spread class from its stability class ({@link Stability}), wind at 10 m
         * above ground, humidity from it (saturated in rain; the same at water, {@code FarBlasts.humidity}).
         *
         * @param humidity humidity at the explosion site, 0..1
         */
        public static Air of(ua.zentix.incoming.util.Air air, double humidity) {
            return of(air, humidity, LocalWind.OPEN);
        }

        /** Same with local near-ground wind {@code site}. */
        public static Air of(ua.zentix.incoming.util.Air air, double humidity, LocalWind site) {
            double c = air.stability(), u = air.wind().at(10, Stability.alpha(c));
            return new Air(air.brunt(), u * air.wind().x(), u * air.wind().z(), Stability.alpha(c), (int) Math.round(c), humidity, site);
        }

        /** Wind at height z (m) above the explosion surface: share of wind at 10 m over field (with site correction). */
        public double wind(double z) {
            return Math.pow(Math.max(z, 1) / 10, shear) * site.factor(z + lift);
        }
    }

    public final BlastSource source;
    public final Air air;
    /** What the charge hit: family and matter ({@link BlastTarget}). */
    public final BlastTarget target;
    /** Burst height above ground below the explosion point, m (0 is surface impact). */
    public final double hob;

    /** Total-heat buoyancy, m⁴/s²; F = 3B/(4π). */
    public final double buoyancy;
    /** A charge's burst on water (spray column, {@code matter.source.WaterBurst}). */
    public final boolean quenched;
    /**
     * A quenched burst without a fuel ball: the column takes the detonation products, so their gas is as cold as the air once the ball
     * is dark ({@link #gasKelvin}). A fuel ball takes them in and rises as over land.
     */
    public final boolean capless;
    /** Fuel ball: diameter, m, and burn duration, s (0 means no fuel). */
    public final double fuelBall, fuelBallSeconds;
    /** Explosive ball: radius, m, and glow duration, s. */
    public final double heBall, heBallSeconds;
    /** End of ball burning (fuel and detonation products), s. */
    public final double burnSeconds;
    /** End of ball glow, s: cooled to Draper point; afterward the cloud is a thermal. */
    public final double fireSeconds;
    /** Energy-budget radiation: HE pulse and fuel emissivity, without eye adaptation. */
    final FireballRadiation radiation;
    /** Ball cooling after burning: MTT thermal from the ball at burn end ({@link #burnSeconds}). */
    public final Thermal cooling;
    /** Ball radius at burn end, m, and its center height then. */
    final double burnRadius, burnHeight;
    /**
     * Crater fuel ({@link FuelPool}; server decides where it burns: fire on blocks, {@code warhead/FuelFires}):
     * law, mass, kg; radius, m; burn duration, s; heat release, W (0 means no fuel).
     */
    public final FuelPool pool;
    public final double poolRadius, poolSeconds, poolWatts;
    /** Cloud rise ({@link Thermal}). */
    public final Thermal thermal;
    /** Maximum rise speed, m/s. */
    final double maxRise;
    /** Maximum center height and time reached, s; radius there. */
    public final double topZ, topSeconds, topR;

    /** Least radius of the gas at the start, m. */
    private static final double SIZE_MIN = 0.5;
    /** Gas this little over the air, K, bends light by a millionth of a radian over its edge: nothing of it is seen. */
    private static final double WARM = 1;
    /** How long anything of it is seen, s: ball, shimmer of its gas, condensation. */
    public final double life;

    public CloudModel(BlastSource source, Air air) {
        this(source, air, false);
    }

    /** {@code onWater}: water explosion, no soil crater (water becomes spray, {@code matter.source.WaterBurst}). */
    public CloudModel(BlastSource source, Air air, boolean onWater) {
        this(source, air, onWater, 0);
    }

    /** Explosion at {@code hobM} above bare loose soil or water (0 is surface impact; a SAM burst uses its height above the terrain). */
    public CloudModel(BlastSource source, Air air, boolean onWater, double hobM) {
        this(source, air, BlastTarget.of(onWater ? ua.zentix.incoming.warhead.GroundMaterial.WATER : ua.zentix.incoming.warhead.GroundMaterial.DIRT,
                source.chargeKg(), hobM), hobM);
    }

    /** Whether a {@code tntKg} kg charge at {@code hobM} above ground digs a crater ({@link #CRATER_HOB}). */
    public static boolean digs(double tntKg, double hobM) {
        return tntKg > 0 && hobM <= CRATER_HOB * 1.7 * Math.cbrt(tntKg);
    }

    /** Nuclear yield, kt, with the same ground pressure as {@code tntKg} kg TNT ({@link #NUCLEAR_BLAST_SHARE}). */
    public static double equivalentKt(double tntKg) {
        return Math.max(0, tntKg) * 1e-6 / NUCLEAR_BLAST_SHARE;
    }

    /** Explosion at {@code target}, height {@code hobM} above it: a crater only if the charge digs one ({@link #CRATER_HOB}). */
    public CloudModel(BlastSource source, Air air, BlastTarget target, double hobM) {
        boolean onWater = target.family() == BlastTarget.Family.WATER;
        quenched = onWater && source.chargeKg() > 0 && !source.underground();
        this.source = source;
        this.air = air;
        this.target = target;
        this.hob = Math.max(0, hobM);
        // the ball burns fuel excluding the crater share; its heat and soot belong to the crater fire plume
        double ballKg = FuelFireball.ballKg(source.fuelKg());
        double fuelHeat = ballKg * source.fuel().heatJPerKg * (1 - RADIANT);
        double heat = source.chargeKg() * HE_HEAT + fuelHeat;
        buoyancy = G * heat / (RHO * CP * T_AIR);
        capless = quenched && ballKg <= 0;
        fuelBall = FuelFireball.diameter(ballKg);
        fuelBallSeconds = FuelFireball.seconds(ballKg);
        heBall = 1.7 * Math.cbrt(source.chargeKg());
        heBallSeconds = 0.2 * Math.pow(source.chargeKg(), 0.35);
        burnSeconds = Math.max(fuelBallSeconds, heBallSeconds);
        // initial volume: heat maintains ball temperature (ideal gas at equal pressure gives g' = g·(1 − T_a/T))
        double ballK = source.fuelKg() > 0 ? FUEL_BALL_K : HE_BALL_END;
        // thermal heights are relative to explosion point: a burst 100 m above a street is not in street shelter
        thermal = new Thermal(buoyancy, G * (1 - T_AIR / ballK), SIZE_MIN, air.lifted(hob));
        maxRise = thermal.maxRise;
        topZ = thermal.topZ;
        topR = thermal.topR;
        topSeconds = thermal.topSeconds;
        // cooling: ball at burn end is a thermal with the same heat, its radius and temperature
        boolean fuelLast = source.fuelKg() > 0 && fuelBallSeconds >= heBallSeconds;
        burnRadius = fuelLast ? 0.5 * fuelBall : heBall;
        // same center as the burning ball at the last burning instant ({@link #ballHeight}); previously an airburst had
        // 0.45 radius above explosion point versus center at that point, causing a jump at burn end
        burnHeight = onGround(burnRadius) + lift(burnSeconds);
        cooling = new Thermal(buoyancy, G * (1 - T_AIR / (fuelLast ? FUEL_BALL_K : HE_BALL_END)), Math.max(burnRadius, SIZE_MIN), air.lifted(hob));
        fireSeconds = glowEnd();
        radiation = FireballRadiation.of(this);
        // no soil crater on water: fuel spreads as a film; thinner than ~1 mm it cannot sustain burning, as water
        // removes heat (Buist et al., “In situ burning”, oil-spill review: extinction at 1–2 mm; ⚠ from memory)
        pool = onWater ? FuelPool.NONE : FuelPool.of(source.fuel(), source.fuelKg(), source.chargeKg());
        poolRadius = pool.radius();
        poolSeconds = pool.seconds();
        poolWatts = pool.watts();
        life = lifeSeconds();
    }

    /** Until its gas is {@link #WARM} K over the air, s: its shimmer is long below a pixel. */
    private double lifeSeconds() {
        double t = fireSeconds;
        while (t < LIFE_MAX && gasKelvin(t) - T_AIR > WARM) t += 0.5;
        return Math.max(t, condensationSeconds());
    }

    /** The fire of a bomb breaching outward ({@code source} is its charge share reaching air). */
    public static CloudModel buried(BlastSource source, Air air, boolean onWater) {
        return new CloudModel(source, air, onWater ? BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.WATER, source.chargeKg(), 0) : BlastTarget.SOIL, 0);
    }

    /** An event without fire of its own ({@code source} has charge 0: a collapse, a bomb's entry): it supplies place and sound. */
    public static CloudModel cold(BlastSource source, Air air) {
        return new CloudModel(source, air, BlastTarget.SOIL, 0);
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
     * day 1, night ~8·10⁻⁴, {@code FarView.skyLuminance}): gas glow B(T) and sky light scattered by its
     * smoke ({@link #SMOKE_SEEN}·sky) add in a pixel. Fire is invisible below the contrast threshold ({@link #SEEN},
     * 0.02, Blackwell 1946) against smoke light; smoke is invisible below the same threshold against fire light; between, smooth
     * in log ratio (half at equality), capped by {@link #glowShare(double)} (whether gas glows at all).
     * Exactly 0 and 1 at the ends, not 1 − ε: a bomb-ball clump carries tons of dust, even 0.04% is opaque (dark lump over
     * the ball in daytime's first second, F6 frames). Eye adaptation is excluded: both get the same screen multiplier (with
     * adaptation to the ball at the eye, nearby cold gas would become a black lump at night). A 1260 K bomb ball in daytime (3 s after
     * 1.3 t explosion, brightness ~0.009 white wall) is already smoke, still fire at night; temperature alone kept it fully
     * orange in daytime until 3.7 s (RV2 look gate, bomb at 150 m). ⚠ Fire light on the smoke itself is excluded.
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
     * cools to Draper point ({@link #fireSeconds}), smooth between (~0.8 s Shahed, ~1.2 s missile, ~1.4 s bomb).
     * ⚠ Joining two approximations: cloud MTT thermal starts at explosion, cooling ball at burn end, and their centers
     * diverge by then (~17 m for bomb); while the ball glows, actual soot is in it.
     */
    double handoff(double t) {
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
        // cooling ball is a thermal from the volume maintaining ball temperature with its heat (with warhead heat, Shahed's is
        // 4% larger than CCPS ball): transition from ball radius at burn end over cooling, without size jump ({@link #handoff})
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

    /** Fuel-ball radius at age t, m (0 when dark): {@link FuelFireball#radius}, same ball causes server burns. */
    public double fuelBallRadius(double t) {
        return FuelFireball.radius(fuelBall, fuelBallSeconds, t);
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
     * Center of ball of radius r growing from explosion point, above it, m: {@link FuelFireball#onGround} (front F physics.md:
     * hemispherical placement at an airburst is unjustified).
     */
    double onGround(double r) {
        return FuelFireball.onGround(r, hob);
    }

    /**
     * Burning fuel-ball rise by age t, m: {@link FuelFireball#lift} (to 0.75·D at burn end). Detonation-product ball
     * inside fuel ball rises with it; without fuel, 0: product rise is the cooling ball ({@link #cooling}).
     */
    double lift(double t) {
        return FuelFireball.lift(fuelBall, fuelBallSeconds, t, hob);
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
     * light and heat travel with the clumps it cools into. Previously the ball stayed over impact while smoke drifted: for
     * missile at glow end with 5 m/s wind, 21 m, more than ball radius (BLASTSEQ D01).
     */
    public double ballX(double t) {
        return driftX(t);
    }

    public double ballZ(double t) {
        return driftZ(t);
    }

    /**
     * Post-apex Briggs spread (open country, class {@link Air#spread}), horizontal and vertical σ,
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

    /**
     * Temperature of the cloud's gas at age t, K ({@link #kelvin}): a capless burst's cools to the air's as the column takes
     * its matter ({@link #handoff}), so its shimmer ends with its glow, not in a step.
     */
    public double gasKelvin(double t) {
        double k = kelvin(t);
        return capless ? T_AIR + (k - T_AIR) * (1 - handoff(t)) : k;
    }

    /** Wilson cloud: shock heating, expansion, saturation and latent heat, see {@link Condensation}. */
    public double condensation() {
        return condensationModel().reach;
    }

    public double condensationSeconds() {
        return condensationModel().life;
    }

    /** The fog at age t round the explosion point at (x, y, z) ({@link Condensation#draw}): none inside the hot ball. */
    public void fog(double t, double x, double y, double z, ThinSmoke.Strips out) {
        condensationModel().draw(t, x, y, z, ballX(t), ballHeight(t), ballZ(t), ballRadius(t), out);
    }

    private Condensation condensationModel() {
        if (condensation == null) condensation = new Condensation(source.chargeKg(), source.surface(), air.humidity());
        return condensation;
    }

    private Condensation condensation;
}
