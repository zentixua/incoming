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
 * Conventional explosion cloud from laws, without Minecraft: what rises, where, and how long it stays visible follow charge, fuel, ground
 * and air. Meters, seconds, kilograms; a block is a meter. Rendered as a cloud source ({@link SmokeGrid.Source}: the cloud
 * is Gaussian clumps {@link #blobs}, drawn as baked billows), the flash and distant view ({@code FarBlasts}).
 * <p>
 * <b>Heat.</b> The cloud rises from heat left in the gas: {@link #HE_HEAT} per kg TNT for explosives; for fuel,
 * heat of combustion minus the fireball's radiated share ({@link #RADIANT}). Buoyancy of total heat Q is
 * B = g·Q / (ρ·c_p·T) (m⁴/s²).
 * <p>
 * <b>Rise</b> is a Morton–Taylor–Turner thermal (Proc. R. Soc. A 234, 1956; equations in Bhamidipati &amp; Woods,
 * JFM 2023, eqs. 2.1–2.3): a sphere of radius R rises at W, entraining air through its surface at αW
 * (α = {@value #ALPHA}, MTT experiments), accelerates from buoyancy g', and loses it in stable air (Brunt–Väisälä frequency N):
 * d(R³)/dt = 3α·R²W, d(R³W)/dt = R³g', d(R³g')/dt = −N²·R³W. A point source's maximum height is
 * (8F/(α³N²))^¼ with F = R³g' (B = 4π/3·F), reached in π/N seconds; radius is α·height. The cloud then stays at this height. From the first
 * second, air turbulence spreads it (Pasquill–Gifford, Briggs open-country formulas over wind travel
 * x = u·t, in quadrature with the thermal radius), and wind grows with height: a stack of layers ({@link #LAYERS}), each with
 * its own wind, tilts and stretches downwind. The fireball sets height and radius in the first seconds: the initial volume is where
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
 * fuel landed and drained ({@code warhead/FuelFires}); above it, a Briggs plume ({@link FirePlume}) with fuel soot while
 * it burns ({@code FireSmoke.pool}).
 * <p>
 * <b>Matter.</b> Explosive soot is free carbon in detonation products ({@link BlastSource.Explosive#freeCarbon}), of
 * which afterburning leaves share {@link #SOOT_SURVIVES} (measured open detonations); fuel soot uses the {@link FuelPool.Fuel} yield.
 * Crater dust is material destroyed at the target ({@link BlastTarget}: a {@link CraterModel#chargeVolume} bowl for the material's soil,
 * diameter 0.65·W^⅓ m, depth one quarter, paraboloid, the same law the server digs with; rock and concrete use 0.7 diameter;
 * a slab over void uses a breach; × target material bulk density). The material's fines share becomes airborne
 * ({@link BlastTarget.Matter#fines}): loose material and planks use {@link #DUST_LOFTED} (2%, est.), cohesive material (rock, concrete,
 * masonry) uses {@code BlastTarget.FINES_CRUSHED} (PM10 from contact blasts on concrete, Costa 2025; ⚠ est.).
 * Color is the target material's ({@link BlastTarget.Matter}), rather than soil for every target. Fines split into three flows: the buoyant cap, the stem
 * between cap and ground, and the ground skirt that gas carries along surrounding surfaces ({@link #crushed},
 * {@link GroundDust#skirt}); split {@link #CAP_SHARE}, {@link #STEM_SHARE}, {@link #SKIRT_SHARE} (COMBIC). Detonations above
 * {@link #CRATER_HOB} product-ball radii (airbursts) form no crater and have no crater dust.
 * <p>
 * <b>Wave dust</b> is {@link GroundDust}: the nuke's law ({@code DustModel}: wind entrainment behind the front, Kuhl layer,
 * bins, stem inflow), from surrounding surfaces, each with its own burst height and material, using the nuclear
 * yield with the same surface pressure ({@link #equivalentKt}); the layer is heavier than air and drains and descends toward
 * the surface below it; an airburst has no dust when ground pressure is below the entrainment threshold. Church supplies only stabilized-cloud size and
 * height ({@link #HE_HEAT}).
 * <p>
 * <b>Optics.</b> Mass extinction: soot {@link #SOOT_K} m²/kg with albedo {@link #SOOT_W} and asymmetry
 * {@link #SOOT_G}; dust {@code DustModel.K_MIX} (geometric optics of nuclear dust grains; as coarse grains settle,
 * extinction follows the fine share, {@code DustModel.extinctionAloft}); condensation drops (5 µm): 3Q/(2ρr) =
 * 600 m²/kg. The cloud stays visible while its transverse optical depth exceeds {@link #SEEN} (Koschmieder contrast threshold), and
 * no longer than the measured visible life ({@link #LIFE_SOIL}), which it reaches by thinning ({@link #thin}).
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
    /**
     * presentation: share of a blast cap's soot extinction drawn in soot's colour; the rest is drawn in the cap dust's colour
     * at the same extinction ({@link #seenSoot}, {@link #sootAsDust}), so opacity, life and every law keep the whole soot. The
     * model's cap is near all soot by extinction (a cruise missile's 206 kg of JP-10 in the ball at the pool-fire yield: 8 kg
     * soot against 12 kg of cap dust, 97-99 % of the extinction from 2 s; a Shahed-136 likewise), which draws it black
     * (ω' 0.31). Strike footage (Artem's reels of missile and Shahed-136 hits, 12.12) shows a grey-brown cloud: with this share
     * the cap's ω' is ~0.6 over turf dust. Not physical: no measurement gives the soot of a fuel fireball dispersed by a charge
     * (the yield is a pool fire's, SFPE); the colour is held to footage, est.
     */
    public static final double CAP_SOOT_SEEN = 0.35;

    /** Soot of a cap clump drawn in soot's colour, kg ({@link #CAP_SOOT_SEEN}). */
    public static double seenSoot(double soot) {
        return soot * CAP_SOOT_SEEN;
    }

    /**
     * Dust, kg at {@code dustK} m²/kg, with the extinction of the cap soot not drawn in soot's colour ({@link #CAP_SOOT_SEEN}):
     * added to a cap clump's dust it keeps the clump's whole extinction.
     */
    public static double sootAsDust(double soot, double dustK) {
        return dustK > 0 ? soot * (1 - CAP_SOOT_SEEN) * SOOT_K / dustK : 0;
    }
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
     * Launch cloud ({@link LaunchCloud}): jet-entrained dust share rising with the cloud (the rest stays at ground),
     * est.: no measured partition for launches. Explosion ground dust is the wave layer ({@link GroundDust}).
     */
    public static final double CLOUD_SHARE = 0.5;
    /**
     * Partition of the fine dust the charge itself lofts (destroyed-material fines and surface dust under the fireball) among
     * the buoyant cap, the stem between cap and ground, and the non-buoyant ground skirt ({@link GroundDust#skirt}): COMBIC
     * (Hoock et al., ARL-TR-1831, AD-A383001, app. B-2.1, table B-9, dry cohesive soil: small-particle “fireball” 0.00253
     * and stem 0.00734 of the apparent crater mass; the skirt is 1.875 times their sum) gives cap 0.089, stem 0.259 and
     * skirt 0.652; other COMBIC soils give a cap share within 0.023 of it (dry-to-moist sandy 0.067, wet cohesive 0.066, wet sand 0.063). WES TR EL-85-12
     * (AD-A169267, §63, §77) measured it: the upper buoyant part is black burn products with little dust, the dust lies
     * low (14.5–18.4 m for 6.8–11.3 kg C-4 where the visible top is 30 m). Wave dust beyond the fireball is the layer
     * ({@link GroundDust}), not part of this partition.
     */
    public static final double CAP_SHARE = 0.00253 / ((0.00253 + 0.00734) * 2.875),
            STEM_SHARE = 0.00734 / ((0.00253 + 0.00734) * 2.875), SKIRT_SHARE = 1.875 / 2.875;
    /**
     * Stem σ in cap σh where the stem meets the cap: DIRT-I fixed cameras (AD-A076337, 3 × 120 lb TNT): stem width 3 m above
     * ground 47 m beside a cloud width of 51 m when the three clouds merged, widening to 111 m against 79–117 m at 60–70 s;
     * 0.9 is the first ratio. Three merged stems are as wide as the cloud, so it is the ratio under the cap.
     */
    static final double STEM_WIDTH = 0.9;
    /**
     * Stem σ in cap σh at its foot: a single bomb's column stands on the ground narrower than its cloud and widens upward
     * into it (Mk-82 drop 5, life-report §3 #2, shape-report §1: visible width at 0.1 of the height over the widest row 0.60
     * at +2 s, 0.45–0.48 at +6…+16 s); between foot and cap σ grows linearly with height, as a plume's width does
     * (Morton, Taylor &amp; Turner 1956). With σ 0.9 all the way up (the merged DIRT-I ratio) the column was 0.84–0.99 of the
     * cap's width at 0.15–0.4 of the height and read as one body with the cap at 500 m (shape-report round 3).
     */
    static final double STEM_FOOT = 0.45;

    /**
     * The stem axis's share of the cloud's drift at height h above the ground at age t (cloud centre {@code centre}): stem dust
     * rises from the ground at {@code MushroomModel.STEM_INFLOW} of the cloud's rise ({@link #stemTop}'s law), so the dust at
     * height h entered at t_e, height(t_e) = height(t) − h / STEM_INFLOW, and has drifted with the wind at its height for
     * t − t_e of the age; dust higher than any entering after the burst can reach is the fireball's trail, there since the
     * start. The foot stands on its source and the axis bends over with height, a plume from a continuous source. With each
     * height drifting for the whole age the foot of a Shahed-136's stem stood 52 m downwind of the crater at 10 s, 0.75 of the
     * cap's drift, off the skirt it stands on in footage (Mk-82, Odesa through 16–19 s; shape-report round 4).
     */
    double stemLean(double t, double h, double centre) {
        double drifted = air.wind(h) / air.wind(centre);
        if (!(t > 0)) return drifted;
        double want = height(t) - h / ua.zentix.incoming.nuclear.model.MushroomModel.STEM_INFLOW;
        if (want <= height(0)) return drifted;
        double lo = 0, hi = t;
        for (int i = 0; i < 12; i++) {
            double mid = 0.5 * (lo + hi);
            if (height(mid) < want) lo = mid;
            else hi = mid;
        }
        return drifted * (t - 0.5 * (lo + hi)) / t;
    }

    /** Stem σ at height h above the ground for cap σh {@code sh}: {@link #STEM_FOOT} at {@code h0}, {@link #STEM_WIDTH} at the cap's bottom. */
    static double stemSigma(double sh, double h, double h0, double bottom) {
        double f = bottom > h0 ? Math.max(0, Math.min(1, (h - h0) / (bottom - h0))) : 1;
        return Math.max((STEM_FOOT + (STEM_WIDTH - STEM_FOOT) * f) * sh, 1);
    }
    /**
     * Detonation soot in the stem once the cloud has cooled ({@link #handoff}): COMBIC (app. B-2.2) divides the carbon equally
     * between the buoyant cloud and the stem; Odesa FAB-500 (TNT) footage shows a black column standing on the ground through
     * +18.6 s (life-report §3 #4). Fuel soot burns in the fireball and stays in the cap. A burst without a crater keeps it in the cap.
     */
    static final double STEM_SOOT = 0.5;
    /**
     * Visible life of a strike cloud, s per kg^⅓ of TNT (life = a·W^⅓, end at contrast 0.05; review life2-report §5):
     * a ground burst into soil 75 (Church 1969, 63.5 kg tracked ≥ 5 min: a ≥ 75; Beirut/Gaza skyline end points 56–119), a
     * building or hard target 85 (Beirut 2 Mar 2026 building strike, 77–94 for both bursts' charge; ⚠ est. between E1 and
     * Gaza 56–68), an airburst that lofts no crater dust 7 (Stord, 55 kg C-4 on a crane leg, gone at 30 ± 6 s). The cloud's
     * own dispersion (Briggs spread, settling) still leaves the transverse optical depth at 0.4–1.3 after 10 minutes for
     * 50–450 kg, so its matter thins by {@link #thinning} to the threshold at this age: measured clouds end by thinning in
     * place, never by settling or a cut (life2 §0.5).
     */
    static final double LIFE_SOIL = 75, LIFE_BUILT = 85, LIFE_AIR = 7;
    /**
     * Share of a cloud's extinction carried by lofted ground dust (crater, under-ball, wave layer and skirt) at which a burst off
     * the ground lives as a ground burst ({@link #LIFE_SOIL}, {@link #LIFE_BUILT}); below it the life falls linearly to an
     * airburst's {@link #LIFE_AIR}. A contact burst keeps its target's class: a street or building hit lofts crushed fines under
     * much fuel soot (Beirut 77–94·W^⅓). ⚠ est.: below every contact strike's 0.70–0.86 (Lancet, Grad, Shahed-136, cruise missile), so their lives
     * stand; a SAM burst lofts 0.66–0.74 within 10 m of the ground, 0.24 at 20 m, 0.079 at 24 m, 0.0019 at 26 m (the wave
     * layer's saltation threshold, {@link GroundDust}) and 0.0004 at 45 m. A switch on any lofted gram stepped the cloud's life 10.7
     * times between bursts 118 and 127 m up (review1 S1).
     */
    static final double LOFT_FULL = 0.5;
    /**
     * Ground skirt and wave layer life in cloud lives: the low brown skirt at Gaza was gone at 300 s, the black cloud at
     * 430 s (0.7); DIRT-III (AD-A099742) beam 5 m high 140–150 m downwind, records of 100–250 s for 2–11 kg shells and charges (clearing within them read from its figures, est.).
     * ⚠ In the Beirut building strike the low dust sheet was the last part (E1): one ratio for every target is an estimate.
     */
    static final double SKIRT_LIFE = 0.7;
    /**
     * Thinning steepness: the measured contrast of ending clouds decays exponentially with an e-fold 0.18–0.24 of the end
     * age (Gaza 0.28 → 0.04 over 243–443 s, Beirut 1.4 → 0.05 over 285–725 s, life2 §3), so the matter share
     * exp(−L·u^n), u = (t − t₀)/(T − t₀), has slope n·L/(1 − t₀/T) = 1/0.2 per T at the end T where it can (n ≥ 1), with
     * L = ln(τ(T)/{@link #SEEN}) (fit to those two curves).
     */
    static final double THINNING = 5;
    /**
     * Thinning starts at this share of the visible end age: from the burst. The measured curves begin at 0.4–0.55 of it (Beirut
     * 285 of 725 s, Gaza 243 of 443 s); before, the clouds are opaque (τ above 10) and their contrast saturated, so footage
     * cannot tell a start at the burst from one at half the age. Starting at half kept the mid-life matter and cost the
     * 100-strike raid 2.7 screens of fill (12.4 → 15.1 of 16), merge level 1 and 4.9 puff regroupings a frame (SmokeJitterTest;
     * review1 M7, shape-report §R6): the start stays at the burst.
     */
    static final double THIN_FROM = 0;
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

    /** Clump sink: Gaussian matter clump (center relative to explosion point, m; horizontal and vertical σ, m). */
    public interface Blobs {
        /**
         * @param x       center relative to explosion point, m
         * @param sh      horizontal σ, m
         * @param sv      vertical σ, m
         * @param soot    soot, kg
         * @param dust    dust, kg
         * @param water   drops, kg
         * @param kelvin  gas temperature, K
         * @param rise    matter rise speed, m/s (clump noise follows it)
         */
        void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise);

        /** Identity of the following clumps ({@code SmokeGrid.Sink#slot}): {@link #SLOT_CAP}, {@link #SLOT_STEM}, ... */
        default void slot(int id) {}

        /**
         * Dust tube segment (cloud stem) between ends a and b relative to explosion point: cross-section σ, end dust per axis meter, kg/m.
         * A sink without tubes receives Gaussians of the same cross-section spaced by σ along the axis (same matter).
         */
        /**
         * Ground dust clump lifted by the wave from surrounding surfaces ({@link GroundDust}): surface matter, not target matter.
         * A sink without this distinction receives an ordinary clump without soot or rise.
         */
        default void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            blob(x, y, z, sh, sv, 0, dust, 0, kelvin, 0);
        }

        /**
         * Destroyed-material ground dust skirt clump ({@link #crushed}): target material color and frames. A sink without this distinction receives
         * an ordinary clump without soot or rise.
         */
        default void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            blob(x, y, z, sh, sv, 0, dust, 0, kelvin, 0);
        }

        /**
         * Stem tube piece with soot ({@link #STEM_SOOT}) and dust per axis meter at each end, kg/m. A sink without soot tubes receives
         * the dust as a {@link #tube} and the soot as Gaussians of the same cross-section spaced by σ along the axis (same matter).
         */
        default void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                          double sootB, double dustB, double kelvin, double rise) {
            tube(ax, ay, az, sa, dustA, bx, by, bz, sb, dustB, kelvin, rise);
            if (sootA + sootB <= 0) return;
            double tx = bx - ax, ty = by - ay, tz = bz - az, len = Math.sqrt(tx * tx + ty * ty + tz * tz);
            int n = (int) Math.max(1, Math.ceil(len / Math.max(Math.min(sa, sb), 1e-3)));
            for (int i = 0; i < n; i++) {
                double f = (i + 0.5) / n, s = sa + (sb - sa) * f;
                blob(ax + tx * f, ay + ty * f, az + tz * f, s, s, (sootA + (sootB - sootA) * f) * len / n, 0, 0, kelvin, rise);
            }
        }

        default void tube(double ax, double ay, double az, double sa, double dustA, double bx, double by, double bz, double sb, double dustB,
                          double kelvin, double rise) {
            double tx = bx - ax, ty = by - ay, tz = bz - az, len = Math.sqrt(tx * tx + ty * ty + tz * tz);
            int n = (int) Math.max(1, Math.ceil(len / Math.max(Math.min(sa, sb), 1e-3)));
            for (int i = 0; i < n; i++) {
                double f = (i + 0.5) / n, s = sa + (sb - sa) * f;
                blob(ax + tx * f, ay + ty * f, az + tz * f, s, s, 0, (dustA + (dustB - dustA) * f) * len / n, 0, kelvin, rise);
            }
        }
    }

    public final BlastSource source;
    public final Air air;
    /** What the charge hit: family and matter ({@link BlastTarget}). */
    public final BlastTarget target;
    /** Burst height above ground below the explosion point, m (0 is surface impact). */
    public final double hob;
    /**
     * Radius of the crater the burst digs at its base, m (0: none): the ground it digs is read again while the cloud is drawn, so
     * its low dust rests on the crater's floor once it is there ({@code HeroShape.sink}). A burst at or near the ground digs the
     * charge's bowl ({@link BlastTarget#crater}, the server's law); a bomb breaking out digs its ejecta crater
     * ({@link #ejecta}).
     */
    public double crater;
    /** Stem tube segments (bending with wind shear). */
    static final int STEM_PIECES = 6;
    /**
     * After the fire stage, the cloud is a vertical stack: Gaussian σv splits into {@value #LAYERS} Gaussians σ = {@link #SLICE}·σv
     * at heights {@link #LAYER_Q}·σv (same second moment, σv); each layer follows wind at its
     * height ({@link #shear}): top outruns bottom, tilting and stretching the cloud downwind (Saffman, QJRMS 88,
     * 1962: cloud dispersion in wind shear; also SCIPUFF and CALPUFF puffs). Previously the cloud was one Gaussian and
     * drifted as a whole (23.10 complaint: “like one rigid body”). ⚠ The rising thermal vortex partly resists shear;
     * this is absent here, so the cloud tilts slightly earlier than in reality.
     */
    static final int LAYERS = 3;
    /**
     * Clump identities of one cloud ({@link Blobs#slot}): cap (the burning balls, then the layers, the middle layer continuing
     * the first ball), stem pieces, ground dust, crushed dust. The groups after the model (curtain, condensation, water) start
     * at {@link #SLOTS}.
     */
    public static final int SLOT_CAP = 0, SLOT_STEM = 8, SLOT_GROUND = 16, SLOT_CRUSHED = SLOT_GROUND + GroundDust.SLOTS,
            SLOTS = SLOT_CRUSHED + GroundDust.SLOTS;
    static final double SLICE = 0.85;
    /** Output layer order: middle (heaviest, also the fire-stage ball clump) first. */
    private static final int[] LAYER_ORDER = {1, 0, 2};
    /**
     * Layer heights (in cloud σv) and mass shares: three-point Gauss–Hermite quadrature for centers with variance
     * 1 − {@link #SLICE}²: 0 and ±√(3·(1 − SLICE²)), shares 2/3 and 1/6. Including layer width, same second and fourth
     * moments as one σv Gaussian; no gaps in the vertical profile (edge layer is visible through the middle's edge).
     */
    static final double[] LAYER_Q = {-Math.sqrt(3 * (1 - SLICE * SLICE)), 0, Math.sqrt(3 * (1 - SLICE * SLICE))},
            LAYER_W = {1 / 6.0, 2 / 3.0, 1 / 6.0};
    /**
     * The ground dust and the lives it sets ({@link #dust(GroundDust.Ground, double)}): built with the cloud, or for a cloud built
     * {@link #later} on the client thread when its worker's build is adopted ({@link #settle}); null until then ({@link #ready}).
     */
    @org.jetbrains.annotations.Nullable
    private Dust built;

    /**
     * Ground dust and the lives it sets, set once: the wave layer and stem ({@code ground}), the destroyed material's skirt
     * ({@code crushed}, {@link GroundDust#skirt}, separate from dust deposited on surfaces), the visible-life ends of the cloud and
     * of its ground dust ({@code capEnd}, {@code groundEnd}, s, {@link #LIFE_SOIL}; infinite for heatless dust), the thinning
     * depth ln(τ/SEEN) at those ends ({@code capThin}, {@code groundThin}, {@link #THINNING}; 0 when the matter is already thinner
     * there), and the visible lives of the cap and stem, of the ground dust, and of the cloud ({@code capLife}, {@code groundLife},
     * {@code life}, s).
     */
    private record Dust(GroundDust ground, GroundDust crushed, double capEnd, double groundEnd, double capThin, double groundThin,
                        double capLife, double groundLife, double life) {}

    /** Ground wave dust and stem ({@link Dust}); only once {@link #ready}. */
    public GroundDust ground() {
        return java.util.Objects.requireNonNull(built, "ground dust not built yet").ground();
    }

    /** Destroyed-material skirt ({@link Dust}); only once {@link #ready}. */
    public GroundDust crushed() {
        return java.util.Objects.requireNonNull(built, "ground dust not built yet").crushed();
    }

    /** Visible-life end of the cloud, s ({@link Dust}); NaN until {@link #ready}. */
    double capEnd() {
        return built == null ? Double.NaN : built.capEnd();
    }

    /** Visible-life end of the ground dust, s ({@link Dust}); NaN until {@link #ready}. */
    double groundEnd() {
        return built == null ? Double.NaN : built.groundEnd();
    }

    /** Cloud visibility duration, s; NaN until {@link #ready}. */
    public double life() {
        return built == null ? Double.NaN : built.life();
    }

    /** Visible life of the cap and stem, s; NaN until {@link #ready}. */
    public double capLife() {
        return built == null ? Double.NaN : built.capLife();
    }

    /** Visible life of the ground dust (wave layer and skirt), s; NaN until {@link #ready}. */
    public double groundLife() {
        return built == null ? Double.NaN : built.groundLife();
    }

    /** Total-heat buoyancy, m⁴/s²; F = 3B/(4π). */
    public final double buoyancy;
    /** Soot and crater dust (in cloud), kg. */
    public final double soot, dust;
    /** A charge's burst on water (spray column, {@link WaterBlast}). */
    public final boolean quenched;
    /**
     * A quenched burst without a fuel ball: the column takes the detonation products ({@link #waterSoot}), no cap rises
     * ({@link #capLife} ends with the ball's glow). A fuel ball takes them in and rises as over land.
     */
    public final boolean capless;
    /** The detonation products' soot the column's water takes, kg (0 unless {@link #capless}). */
    public final double heldSoot;
    /** Crater dust in the stem ({@link #STEM_SHARE}), kg. */
    final double stemDust;
    /** Shares of the dust lifted under the fireball in the cap and the stem: {@link #CAP_SHARE}, {@link #STEM_SHARE} at contact, else 1, 0. */
    private final double ballShare, stemBall;
    /** Share of detonation soot in the cooled cloud's stem: {@link #STEM_SOOT} at contact, else 0. */
    private final double stemSootShare;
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
    public final double poolKg, poolRadius, poolSeconds, poolWatts;
    /** Cloud rise ({@link Thermal}). */
    public final Thermal thermal;
    /** Maximum rise speed, m/s. */
    final double maxRise;
    /** Maximum center height and time reached, s; radius there. */
    public final double topZ, topSeconds, topR;

    public CloudModel(BlastSource source, Air air) {
        this(source, air, false);
    }

    /** {@code onWater}: water explosion, no soil crater or dust (water becomes spray, {@link WaterBlast}). */
    public CloudModel(BlastSource source, Air air, boolean onWater) {
        this(source, air, onWater, 0);
    }

    /**
     * Explosion at {@code hobM} above ground (0 is surface impact; SAM burst uses height above terrain):
     * crater only if the charge digs one ({@link #CRATER_HOB}); wave dust follows ground pressure ({@link GroundDust}).
     */
    public CloudModel(BlastSource source, Air air, boolean onWater, double hobM) {
        this(source, air, onWater, hobM, GroundDust.Ground.BARE);
    }

    /**
     * Same above surrounding {@code ground} by sectors: bare loose soil, turf or hard surface, water ({@link GroundDust}).
     */
    public CloudModel(BlastSource source, Air air, boolean onWater, double hobM, GroundDust.Ground ground) {
        // without target information, bare loose soil (or water)
        this(source, air, BlastTarget.of(onWater ? ua.zentix.incoming.warhead.GroundMaterial.WATER : ua.zentix.incoming.warhead.GroundMaterial.DIRT,
                source.chargeKg(), hobM), hobM, ground);
    }

    /**
     * Explosion at {@code target}, height {@code hobM} above {@code ground}: crushed dust is the material's fines share
     * ({@link BlastTarget.Matter#fines}: loose uses {@link #DUST_LOFTED}; crushed rock and concrete use {@link BlastTarget#FINES_CRUSHED}, less) of destroyed mass
     * ({@link BlastTarget#mass}: material-soil crater law × bulk density; slab uses breach; same law
     * the server digs with), rather than a dry-soil bowl for every target (concrete, planks and slabs previously yielded 1600 kg/m³ dry
     * soil, front F physics.md).
     */
    public CloudModel(BlastSource source, Air air, BlastTarget target, double hobM, GroundDust.Ground ground) {
        this(source, air, target, target.dust(source.chargeKg()), 0.5, hobM, ground);
    }


    /** Whether a {@code tntKg} kg charge at {@code hobM} above ground digs a crater ({@link #CRATER_HOB}). */
    public static boolean digs(double tntKg, double hobM) {
        return tntKg > 0 && hobM <= CRATER_HOB * 1.7 * Math.cbrt(tntKg);
    }

    /** Nuclear yield, kt, with the same ground pressure as {@code tntKg} kg TNT ({@link #NUCLEAR_BLAST_SHARE}). */
    public static double equivalentKt(double tntKg) {
        return Math.max(0, tntKg) * 1e-6 / NUCLEAR_BLAST_SHARE;
    }

    /**
     * Explosion cloud {@code source} whose dust is not its charge crater: {@code dustKg} kg airborne soil, initial
     * cloud size at least {@code size} m (dust lifted without heat starts as a cloud of this size at ground).
     */
    public CloudModel(BlastSource source, Air air, double dustKg, double size) {
        this(source, air, BlastTarget.SOIL, dustKg, size, 0, GroundDust.Ground.BARE);
    }

    private CloudModel(BlastSource source, Air air, BlastTarget target, double dustKg, double size, double hobM, GroundDust.Ground surface) {
        this(source, air, target, dustKg, size, hobM);
        built = dust(surface, dustKg);
    }

    /** All but the ground dust and the lives it sets ({@link #dust}). */
    private CloudModel(BlastSource source, Air air, BlastTarget target, double dustKg, double size, double hobM) {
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
        // contact follows the target (server found packet support; absent that, same height-based digs check), not another height check:
        // coarse distant height would otherwise remove cold dust from a server-confirmed breach (front F review 2)
        boolean contact = contact(source, target);
        dust = contact ? dustKg * CAP_SHARE : dustKg;
        stemDust = contact ? dustKg * STEM_SHARE : 0;
        soot = source.chargeKg() * source.explosive().freeCarbon() * SOOT_SURVIVES + ballKg * source.fuel().sootYield;
        capless = quenched && ballKg <= 0;
        heldSoot = capless ? source.chargeKg() * source.explosive().freeCarbon() * SOOT_SURVIVES : 0;
        fuelBall = FuelFireball.diameter(ballKg);
        fuelBallSeconds = FuelFireball.seconds(ballKg);
        heBall = 1.7 * Math.cbrt(source.chargeKg());
        heBallSeconds = 0.2 * Math.pow(source.chargeKg(), 0.35);
        burnSeconds = Math.max(fuelBallSeconds, heBallSeconds);
        // initial volume: heat maintains ball temperature (ideal gas at equal pressure gives g' = g·(1 − T_a/T))
        double ballK = source.fuelKg() > 0 ? FUEL_BALL_K : HE_BALL_END;
        // thermal heights are relative to explosion point: a burst 100 m above a street is not in street shelter
        thermal = new Thermal(buoyancy, G * (1 - T_AIR / ballK), size, air.lifted(hob));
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
        cooling = new Thermal(buoyancy, G * (1 - T_AIR / (fuelLast ? FUEL_BALL_K : HE_BALL_END)), Math.max(burnRadius, size), air.lifted(hob));
        fireSeconds = glowEnd();
        radiation = FireballRadiation.of(this);
        // no soil crater on water: fuel spreads as a film; thinner than ~1 mm it cannot sustain burning, as water
        // removes heat (Buist et al., “In situ burning”, oil-spill review: extinction at 1–2 mm; ⚠ from memory)
        pool = onWater ? FuelPool.NONE : FuelPool.of(source.fuel(), source.fuelKg(), source.chargeKg());
        poolKg = pool.kg();
        poolRadius = pool.radius();
        poolSeconds = pool.seconds();
        poolWatts = pool.watts();
        // the partition is a crater burst's (COMBIC): a fireball off the ground keeps what it lifts beneath it
        ballShare = contact ? CAP_SHARE : 1;
        stemSootShare = contact ? STEM_SOOT : 0;
        stemBall = contact ? STEM_SHARE : 0;
        crater = source.underground() ? 0 : target.crater(source.chargeKg(), hob);
    }

    /** A charge in contact with what it hit: its crater dust divides into cap, stem and skirt ({@link #CAP_SHARE}). */
    private static boolean contact(BlastSource source, BlastTarget target) {
        return !source.underground() && source.chargeKg() > 0 && target.family() != BlastTarget.Family.AIR;
    }

    /**
     * The ground dust over {@code surface} and the lives it sets: the wave layer, the skirt of {@code dustKg} kg of crater dust,
     * the cap's and the ground dust's visible ends. Reads terrain only through the skirt's relief ({@link GroundDust#channel}).
     */
    private Dust dust(GroundDust.Ground surface, double dustKg) {
        boolean onWater = target.family() == BlastTarget.Family.WATER, contact = contact(source, target);
        // wave dust: no soil above water (spray is WaterBlast)
        GroundDust ground = new GroundDust(onWater ? 0 : source.chargeKg(), hob, heBall, surface, air);
        // skirt follows surrounding surfaces (heights relative to explosion point, as wave dust); at a server-found face, from
        // explosion point, not coarse distant ground height (unknown surface heights mean exactly at the face)
        double cold = contact ? dustKg + ground.underBall(LIFE_MAX) : 0;
        GroundDust crushed = GroundDust.skirt(onWater ? 0 : source.chargeKg(), skirtHob(), cold * SKIRT_SHARE, surface, air);
        // the lofted share and the cap's optical depth (loftedShare, lifeSeconds, tau) read the wave dust lifted under the ball and
        // drawn into the stem; the ends and lives are not known yet. The cloud is not drawn while it is built (here, or a twin)
        built = new Dust(ground, crushed, Double.NaN, Double.NaN, 0, 0, Double.NaN, Double.NaN, Double.NaN);
        double w = Math.cbrt(Math.max(0, source.chargeKg()));
        // a burst at a surface lives as its target's class; one off the ground by what it lofts: the ground dust's share of the
        // cloud's extinction, continuous from an airburst's products alone to a ground burst ({@link #LOFT_FULL})
        double soil = target.family() == BlastTarget.Family.HARD || target.family() == BlastTarget.Family.SLAB ? LIFE_BUILT : LIFE_SOIL;
        double a = contact ? soil : LIFE_AIR + (soil - LIFE_AIR) * Math.min(1, loftedShare() / LOFT_FULL);
        double capEnd = w > 0 ? a * w : Double.POSITIVE_INFINITY;
        double groundEnd = SKIRT_LIFE * capEnd;
        double own = lifeSeconds(), groundOwn = Math.min(LIFE_MAX, Math.max(ground.life, crushed.life));
        double capLife = own, groundLife = groundOwn, capThin = 0, groundThin = 0;
        if (capEnd < own) {
            capThin = Math.log(tau(capEnd) / SEEN);
            capLife = capEnd;
        }
        if (groundEnd < groundOwn) {
            double g = Math.max(ground.tau(groundEnd), crushed.tau(groundEnd));
            if (g > SEEN) {
                groundThin = Math.log(g / SEEN);
                groundLife = groundEnd;
            }
        }
        capLife = Math.min(capLife, LIFE_MAX);
        // capless: the cooling ball hands all its matter to the column's water by the end of its glow (waterSoot)
        if (capless) capLife = Math.min(capLife, Math.max(fireSeconds, burnSeconds));
        return new Dust(ground, crushed, capEnd, groundEnd, capThin, groundThin, capLife, groundLife, Math.max(capLife, groundLife));
    }

    /** The skirt's height above the surfaces it runs over, m: from the explosion point at a server-found face. */
    private double skirtHob() {
        return target.atFace() ? 0 : hob;
    }

    /**
     * Building a cloud's ground dust takes milliseconds of the client thread (8 ms per blast measured in a 150-strike raid;
     * a 40-rocket Grad salvo arrives within a few ticks): {@link #later} builds it on a worker. The worker builds the same
     * cloud from the same inputs (a twin: the cloud's own lazily advanced tables stay with the client thread, which draws
     * its flash meanwhile) and the client thread adopts the twin's ground dust and lives ({@link #settle}).
     */
    @org.jetbrains.annotations.Nullable
    private Build pending;
    /** The pending build's inputs: its surroundings with the live relief, the relief read for its skirt, the crater dust. */
    @org.jetbrains.annotations.Nullable
    private GroundDust.Ground pendingSurface;
    @org.jetbrains.annotations.Nullable
    private GroundDust.Snapshot pendingRelief;
    private double pendingDust;
    private static boolean failed;
    /**
     * Client-thread time of {@link #later} since the scenario log last read it ({@code FarBlasts.buildDescribe}), ns: the cloud
     * without its ground dust, the relief read ahead for its skirt.
     */
    public static final long[] clientNanos = new long[2];
    /** Clouds built {@link #later} whose ground dust the client thread built after all (a failed, cancelled or overdue build). */
    static int builtHere;
    /** Worker builds that ran ({@link Build}; skipped cancelled ones are not counted) and their time, ns. */
    public static final java.util.concurrent.atomic.LongAdder WORKER_BUILDS = new java.util.concurrent.atomic.LongAdder(),
            WORKER_NANOS = new java.util.concurrent.atomic.LongAdder();

    /**
     * A worker's build of the twin cloud. {@link #done} completes only when the task has ended, built, failed or skipped (cancelled
     * before it started), never while it runs: the relief snapshot it reads is released only after that ({@link #settle}).
     */
    private static final class Build implements Runnable {
        private final java.util.function.Supplier<CloudModel> build;
        private final java.util.concurrent.CompletableFuture<CloudModel> done = new java.util.concurrent.CompletableFuture<>();
        private volatile boolean cancelled;

        Build(java.util.function.Supplier<CloudModel> build) {
            this.build = build;
        }

        @Override
        public void run() {
            if (cancelled) {
                done.complete(null);
                return;
            }
            long from = System.nanoTime();
            try {
                done.complete(build.get());
            } catch (Throwable e) {
                done.completeExceptionally(e);
            } finally {
                WORKER_NANOS.add(System.nanoTime() - from);
                WORKER_BUILDS.increment();
            }
        }
    }

    /**
     * The cloud of {@link #CloudModel(BlastSource, Air, BlastTarget, double, GroundDust.Ground)}, its ground dust built on
     * {@code worker}: everything else (ball, flash, light, rise, fuel) is here at once; {@link #ready} once {@link #settle}
     * adopted the build. Terrain is read here, on the calling thread (the relief the skirt runs over, {@link GroundDust#sample}).
     */
    public static CloudModel later(BlastSource source, Air air, BlastTarget target, double hobM, GroundDust.Ground ground,
                                   java.util.concurrent.Executor worker) {
        return later(source, air, target, target.dust(source.chargeKg()), 0.5, hobM, ground, worker);
    }

    /** {@link #buried(BlastSource, Air, BuriedBlast, boolean, GroundDust.Ground)}, its ground dust built on {@code worker} ({@link #later}). */
    public static CloudModel buried(BlastSource source, Air air, BuriedBlast law, boolean onWater, GroundDust.Ground ground,
                                    java.util.concurrent.Executor worker) {
        return later(source, air, buriedTarget(source, onWater), buriedDust(law, onWater), 0.5, 0, ground, worker);
    }

    /**
     * This bomb cloud with its ejecta crater ({@link BuriedBlast#craterRadius}) in the soil of {@code mouth}, the ground at the
     * bore's mouth, as the server digs it ({@code Warheads.BunkerBlast.crater}); none in water.
     */
    public CloudModel ejecta(BuriedBlast law, ua.zentix.incoming.warhead.GroundMaterial mouth) {
        crater = mouth.isWater() ? 0 : law.craterRadius(mouth.soil());
        return this;
    }

    private static CloudModel later(BlastSource source, Air air, BlastTarget target, double dustKg, double size, double hobM,
                                    GroundDust.Ground surface, java.util.concurrent.Executor worker) {
        long t0 = System.nanoTime();
        CloudModel live = new CloudModel(source, air, target, dustKg, size, hobM);
        long t1 = System.nanoTime();
        // the skirt runs over this relief; built off the client thread, it reads the points it needs, read here
        boolean skirt = contact(source, target) && target.family() != BlastTarget.Family.WATER;
        GroundDust.Snapshot relief = GroundDust.sample(skirt ? source.chargeKg() : 0, live.skirtHob(), surface.relief());
        clientNanos[0] += t1 - t0;
        clientNanos[1] += System.nanoTime() - t1;
        GroundDust.Ground frozen = surface.with(relief);
        live.pendingSurface = surface;
        live.pendingRelief = relief;
        live.pendingDust = dustKg;
        Build build = new Build(() -> new CloudModel(source, air, target, dustKg, size, hobM, frozen));
        live.pending = build;
        try {
            worker.execute(build);
        } catch (java.util.concurrent.RejectedExecutionException e) {
            build.done.completeExceptionally(e);
        }
        return live;
    }

    /** Nobody draws this cloud any more: a build not started yet is skipped, one running finishes and is discarded. */
    public void cancel() {
        if (pending != null) pending.cancelled = true;
    }

    /** The ground dust and the lives it sets are here ({@link #later}: adopted by {@link #settle}). */
    public boolean ready() {
        return pending == null;
    }

    /**
     * On the client thread: adopts a finished build of a cloud built {@link #later} (its ground dust and lives). A failed or
     * skipped build is built here instead. Returns {@link #ready}: false while the worker's task has not ended.
     */
    public boolean settle() {
        Build b = pending;
        if (b == null) return true;
        if (!b.done.isDone()) return false;
        CloudModel twin = null;
        try {
            twin = b.done.join();
        } catch (java.util.concurrent.CompletionException e) {
            if (!failed) {
                failed = true;
                ua.zentix.incoming.Incoming.LOG.error("Blast cloud dust build failed; built on the client thread", e);
            }
        }
        // the task has ended: the built ground dust answers terrain from the live relief from now on (its emits run here)
        java.util.Objects.requireNonNull(pendingRelief).release();
        if (twin == null) {
            buildHere();
            return true;
        }
        built = twin.built;
        pending = null;
        pendingSurface = null;
        pendingRelief = null;
        return true;
    }

    /**
     * On the client thread: the ground dust built here now, its worker's build (queued or running) discarded: a cloud waiting
     * past its deadline ({@code FarBlasts.adopt}). The worker may still read its snapshot, so it is not released; the discarded
     * twin holds it.
     */
    public void settleHere() {
        if (pending == null) return;
        pending.cancelled = true;
        buildHere();
    }

    private void buildHere() {
        builtHere++;
        built = dust(java.util.Objects.requireNonNull(pendingSurface), pendingDust);
        pending = null;
        pendingSurface = null;
        pendingRelief = null;
    }

    /**
     * Cloud from a bomb breaching outward ({@code source} is its charge share reaching air): dust is ejecta-crater soil
     * ({@link BuriedBlast#craterVolume}; packet carries no soil type, use dry as for surface), share {@link #DUST_LOFTED} airborne.
     */
    public static CloudModel buried(BlastSource source, Air air, BuriedBlast law, boolean onWater) {
        return buried(source, air, law, onWater, GroundDust.Ground.BARE);
    }

    /** Same above surrounding {@code ground} ({@link GroundDust}). */
    public static CloudModel buried(BlastSource source, Air air, BuriedBlast law, boolean onWater, GroundDust.Ground ground) {
        return new CloudModel(source, air, buriedTarget(source, onWater), buriedDust(law, onWater), 0.5, 0, ground);
    }

    private static BlastTarget buriedTarget(BlastSource source, boolean onWater) {
        return onWater ? BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.WATER, source.chargeKg(), 0) : BlastTarget.SOIL;
    }

    private static double buriedDust(BuriedBlast law, boolean onWater) {
        return onWater ? 0 : law.craterVolume(CraterModel.Soil.DRY) * SOIL_DENSITY * DUST_LOFTED;
    }

    /**
     * Dust without heat ({@code source} has charge 0; event supplies sound and position): {@code volume} m³ soil torn by impact or
     * collapse, share {@link #DUST_LOFTED} airborne; ground cloud of {@code size} m spreads and drifts with wind.
     */
    public static CloudModel dust(BlastSource source, Air air, double volume, double size) {
        return new CloudModel(source, air, volume * SOIL_DENSITY * DUST_LOFTED, size);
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

    /** Shear table step, s. */
    private static final double SHEAR_DT = 0.5;
    /** Downwind offset of layer σv above center relative to center, m, in {@link #SHEAR_DT} steps, computed only up to the requested age. */
    private double[] shearTable;
    private int shearThrough;

    /**
     * How far a layer σv above cloud center outruns it downwind by age t, m: ∫ ½·(u(z + σv) − u(z − σv)) dt,
     * u is wind at height above ground (stability-class power profile, {@link Air#wind}), z is cloud center
     * (above ground including burst height). A layer at q·σv uses q·offset.
     */
    public double shear(double t) {
        if (t <= 0) return 0;
        // sized for the visible life; a cloud whose life is not known yet ({@link #later}) grows it as asked, to LIFE_MAX
        int cap = (int) Math.ceil(Math.min(Double.isNaN(life()) ? LIFE_MAX : life(), LIFE_MAX) / SHEAR_DT) + 2;
        double[] a = shearTable;
        if (a == null || a.length < cap && Math.floor(t / SHEAR_DT) + 2 > a.length) {
            a = a == null && !Double.isNaN(life()) ? new double[cap]
                    : java.util.Arrays.copyOf(a == null ? new double[0] : a, Math.min(cap, Math.max(64, 2 * (int) Math.ceil(t / SHEAR_DT) + 2)));
            shearTable = a;
        }
        double f = t / SHEAR_DT;
        int i = (int) Math.min(a.length - 2, Math.floor(f));
        double w = Math.hypot(air.windX(), air.windZ());
        for (int j = shearThrough + 1; j <= i + 1; j++) {
            double tm = (j - 0.5) * SHEAR_DT, z = height(tm) + hob, v = sigmaV(tm);
            a[j] = a[j - 1] + 0.5 * w * (air.wind(z + v) - air.wind(Math.max(z - v, 1))) * SHEAR_DT;
        }
        shearThrough = Math.max(shearThrough, i + 1);
        return a[i] + (a[i + 1] - a[i]) * Math.min(1, f - i);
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
     * Fuel-ball center height, m: grows from impact point, resting on ground at its current radius ({@link #onGround}), and
     * rises to 0.75·D at burn end (CCPS), {@link #lift}. Previously center was D/2 from the first instant, with the ball
     * still one meter: fire appeared in air above the crater, and at 0.1–0.2 s visible-ball center jumped 6 m for Shahed and
     * 14 m for missile (BLASTSEQ D01).
     */
    public double fuelBallHeight(double t) {
        double r = fuelBallRadius(t);
        return r <= 0 ? 0 : onGround(r) + lift(t);
    }

    /** Detonation-product ball center height above explosion point, m: resting at its radius ({@link #onGround}), rising with fuel ball. */
    public double heBallHeight(double t) {
        double r = heBallRadius(t);
        return r <= 0 ? 0 : onGround(r) + lift(t);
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
     * thermal. Ball image, smoke/world light, heat and ball smoke ({@link #blobs}) share it.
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
     * Crater fuel at age t: heat-release share 0..1 ({@link FuelPool#share}); 0 means no fuel or burnt out.
     */
    public double poolShare(double t) {
        return pool.share(t);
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

    /** Horizontal cloud σ at age t, m: thermal (sphere R gives σ = R/√5) and post-apex spread. */
    public double sigmaH(double t) {
        return thermal.sigmaH(t);
    }

    public double sigmaV(double t) {
        return thermal.sigmaV(t);
    }

    /**
     * Transverse cloud-center optical depth at age t: horizontal line through center of mass-m 3D Gaussian,
     * Σκ'·m / (2π·σh·σv) over cloud substances (ground cloud is separate, excluded).
     */
    public double tau(double t) {
        double ext = SOOT_K * soot + DustModel.K_MIX * capDust(t);
        return ext / (2 * Math.PI * sigmaH(t) * sigmaV(t));
    }

    /**
     * Cloud dust at age t (extinction in kg of {@code DustModel.K_MIX} mixture): crater dust and wave dust lifted under
     * the fireball that has not settled from the cloud (layer height is its center), plus stem dust reaching its bottom.
     */
    double capDust(double t) {
        return (dust + ballShare * ground().underBall(t)) * DustModel.extinctionAloft(t / Math.max(height(t), 1)) + ground().drawn(stemEntered(t));
    }

    /**
     * Cloud dust share at age t that is crushed target matter (rest is surrounding surface dust from under the ball and
     * stem): by extinction, as {@link #capDust}. Cloud dust color mixes their colors by this share.
     */
    public double capMatterShare(double t) {
        double all = capDust(t);
        return all > 0 ? dust * DustModel.extinctionAloft(t / Math.max(height(t), 1)) / all : 1;
    }

    /**
     * Latest stem-entry age of dust already reaching cloud bottom at age t, s: stem air rises by share
     * {@code MushroomModel.STEM_INFLOW} of cloud rise (as in nuke); travel of dust entering at t' is
     * share·(height(t) − height(t')); cloud bottom is center − 1.5σ.
     */
    double stemEntered(double t) {
        double bottom = height(t) - 1.5 * sigmaV(t), k = ua.zentix.incoming.nuclear.model.MushroomModel.STEM_INFLOW;
        if (bottom <= 0 || k * (height(t) - height(0)) < bottom) return 0;
        double lo = 0, hi = t;
        for (int i = 0; i < 30; i++) {
            double mid = 0.5 * (lo + hi);
            if (k * (height(t) - height(mid)) >= bottom) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /**
     * How high stem dust rises above ground layer by age t, m: earliest portion (entrainment began at
     * {@code GroundDust.drawnFrom}) rises by {@code MushroomModel.STEM_INFLOW} of cloud rise since then, same
     * path as {@link #stemEntered}. Previously stem stood full-height to the cloud from first entrainment (BLASTSEQ D09).
     */
    double stemTop(double t) {
        // crater and under-ball dust of the stem (COMBIC's stem subcloud, between skirt and cap from the start) is the
        // rising fireball's trail: the stem reaches the cloud's bottom at once
        if (stemDust > 0 || stemBall * ground().underBall(LIFE_MAX) > 0) return t > 0 ? Double.POSITIVE_INFINITY : 0;
        double from = ground().drawnFrom;
        if (!(t > from)) return 0;
        return ua.zentix.incoming.nuclear.model.MushroomModel.STEM_INFLOW * Math.max(0, height(t) - height(from));
    }

    /** Cloud visibility duration, s: while {@link #tau} exceeds {@link #SEEN}, no longer than {@link #LIFE_MAX}. */
    private double lifeSeconds() {
        double lo = 0, hi = LIFE_MAX;
        if (tau(hi) >= SEEN) return hi;
        if (tau(1) < SEEN) return Math.max(fireSeconds, 1);
        lo = 1;
        for (int i = 0; i < 40; i++) {
            double mid = 0.5 * (lo + hi);
            if (tau(mid) >= SEEN) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /**
     * Cloud matter share rendered at age t: a cloud thinning to visibility threshold is already invisible at end of life,
     * so 1; a cloud still dense at {@link #LIFE_MAX} fades smoothly over its final tenth (no jump).
     */
    double fade(double t) {
        return shown(t, built.capEnd(), built.capThin(), capLife());
    }

    /** Rendered share of the ground dust (wave layer and skirt) at age t: as {@link #fade}, to {@link #groundLife}. */
    double groundFade(double t) {
        return shown(t, built.groundEnd(), built.groundThin(), groundLife());
    }

    /**
     * Matter share shown at age t of a part thinning toward its visible end {@code end} with depth {@code depth} and life
     * {@code life} ({@link #fade}, {@link #groundFade}): pure, so the smoke matter probe's free puffs follow the same law.
     */
    public static double shown(double t, double end, double depth, double life) {
        if (t >= life) return 0;
        return thin(t, end, depth) * (life < LIFE_MAX ? 1 : Math.min(1, (life - t) / (0.1 * life)));
    }

    /** The thinning laws of cap and ground ({@link #shown}): cap end, depth, life, then ground end, depth, life; null until ready. */
    public double[] thinning() {
        return built == null ? null : new double[] {built.capEnd(), built.capThin(), capLife(), built.groundEnd(), built.groundThin(), groundLife()};
    }

    /** Matter share left by thinning toward the visible end {@code end} with depth {@code depth} ({@link #THINNING}). */
    static double thin(double t, double end, double depth) {
        double from = THIN_FROM * end;
        if (depth <= 0 || !(end < Double.POSITIVE_INFINITY) || t <= from) return 1;
        double n = Math.max(1, THINNING * (1 - THIN_FROM) / depth);
        return Math.exp(-depth * Math.pow((t - from) / (end - from), n));
    }

    /** Young condensation participates in culling too, without generating its shell cells. */
    public void condensationBounds(double t, SmokeBounds out) { condensationModel().bounds(t, out); }

    /** Conservative support at absolute age, without emitting dust or querying terrain. */
    public void bounds(double t, double floor, double ceiling, SmokeBounds out) {
        if (t < 0 || !(t < life())) return;
        double cx = driftX(t), cz = driftZ(t), cy = height(t), sh = sigmaH(t), sv = sigmaV(t);
        double he = heBallRadius(t), fuel = fuelBallRadius(t);
        if (he > 0) out.puff(cx, heBallHeight(t), cz, he / Math.sqrt(5), he / Math.sqrt(5));
        if (fuel > 0) out.puff(cx, fuelBallHeight(t), cz, fuel / Math.sqrt(5), fuel / Math.sqrt(5));
        if (he <= 0 && fuel <= 0) {
            double lean = shear(t), w = Math.hypot(air.windX(), air.windZ());
            double ux = w > 0 ? air.windX() / w : 0, uz = w > 0 ? air.windZ() / w : 0;
            double hand = handoff(t), ball = ballRadius(t) / Math.sqrt(5), by = ballHeight(t);
            for (double q : LAYER_Q) out.puff(cx + hand * ux * q * lean, by + hand * (cy + q * sv - by),
                    cz + hand * uz * q * lean, ball + hand * (sh - ball), ball + hand * (SLICE * sv - ball));
        }
        // The stem uses these very same seven cross-sections; no dust mass or terrain is needed for support.
        double bottom = cy - 1.5 * sv + hob, foot = Math.max(STEM_FOOT * sh, 1), h0 = Math.min(foot, 0.5 * bottom);
        double top = Math.min(bottom, h0 + stemTop(t));
        if (bottom > 2 && top > h0) for (int i = 0; i <= STEM_PIECES; i++) {
            double h = h0 + (top - h0) * i / STEM_PIECES, lean = stemLean(t, h, cy + hob), s = stemSigma(sh, h, h0, bottom);
            out.puff(cx * lean, h - hob, cz * lean, s, s);
        }
        ground().bounds(t, floor, ceiling, out);
        crushed().bounds(t, floor, ceiling, out);
    }

    /** Advance only terrain-dependent dust history; no cap, condensation, colour or puff preparation. */
    public void maintain(double t) {
        if (t <= 0 || !(t < life())) return;
        ground().maintain(t);
        crushed().maintain(t);
    }

    /**
     * Cloud clumps at age t (s), relative to explosion point (y upward from impact): fireball (hot, in fire
     * stage), cloud (thermal: soot, crater dust and stem dust reaching its bottom), stem from ground up to where
     * its dust has reached, no higher than cloud bottom (dust entrained from wave layer but not yet delivered to cloud), ground wave
     * dust layer ({@link GroundDust}).
     * Each clump carries mass; dust as extinction in kg of {@code DustModel.K_MIX} mixture.
     */
    public void blobs(double t, Blobs out) {
        if (t < 0 || !(t < life())) return;
        double fade = fade(t);
        if (fade <= 0) {
            lowDust(t, out);
            return;
        }
        double cx = driftX(t), cz = driftZ(t), cy = height(t), sh = sigmaH(t), sv = sigmaV(t);
        double k = kelvin(t), up = rise(t);
        // stem: dust entrained from ground layer but not yet delivered to cloud (arrived dust is in cloud); bottom up, no
        // higher than the earliest portion reached ({@link #stemTop})
        double entered = stemEntered(t), stem = Math.max(0, ground().drawn(t) - ground().drawn(entered))
                + (stemDust + stemBall * ground().underBall(t)) * DustModel.extinctionAloft(t / Math.max(height(t), 1));
        // cloud bottom above ground (airburst ground is hob below explosion point)
        double bottom = cy - 1.5 * sv + hob, ss = Math.max(STEM_WIDTH * sh, 1), h0 = Math.min(Math.max(STEM_FOOT * sh, 1), 0.5 * bottom),
                top = Math.min(bottom, h0 + stemTop(t));
        boolean stemShown = bottom > 2 && stem > 0 && top > h0;
        // the stem's soot lies above the skirt (heights above the ground, as h0 and top): the tube's axis starts a σ over the skirt's
        // top, so its Gaussian edge stays off the street (the street haze 40 m out, HazeAtTheEyeTest)
        double sootFloor = Math.max(h0, GroundDust.SKIRT_TOP * Math.cbrt(Math.max(source.chargeKg(), 0)) + ss);
        double cloudDust = capDust(t) + (stemShown ? 0 : stem), stemSoot = 0;
        // fire stage: balls shine at their radius and temperature; detonation-product ball (all explosive soot from
        // detonation), fuel ball (soot from fuel already burnt, {@link #sootBurnt}); cloud dust is in the larger ball
        double he = heBallRadius(t), fuel = fuelBallRadius(t);
        double heSoot = heSoot(), fuelSoot = sootBurnt(t) - heSoot;
        if (he > 0 || fuel > 0) {
            boolean heBig = he > fuel;
            if (he > 0) {
                double s = he / Math.sqrt(5);
                out.slot(SLOT_CAP);
                out.blob(cx, heBallHeight(t), cz, s, s, (fuel > 0 ? heSoot : heSoot + fuelSoot) * fade, heBig ? cloudDust * fade : 0, 0,
                        Math.max(k, heBallKelvin(t)), up);
            }
            if (fuel > 0) {
                double s = fuel / Math.sqrt(5);
                out.slot(SLOT_CAP + 1);
                out.blob(cx, fuelBallHeight(t), cz, s, s, (he > 0 ? fuelSoot : heSoot + fuelSoot) * fade, heBig ? 0 : cloudDust * fade, 0,
                        Math.max(k, FUEL_BALL_K), up);
            }
        } else {
            // height layers: each uses wind at its height (offset relative to center is downwind)
            double lean = shear(t), wx = air.windX(), wz = air.windZ(), w = Math.hypot(wx, wz);
            double ux = w > 0 ? wx / w : 0, uz = w > 0 ? wz / w : 0;
            // Cooling-ball soot remains in the ball (its center and size); cloud thermal accepts it over cooling:
            // one substance in two approximations (CloudModel.cooling while ball glows, thermal afterward). Instant swap at
            // burn end created a dark dome in one tick (review #426: missile edge +32%, bomb center 17 m higher).
            // Middle layer first: the ball clump keeps its number (its identity in the replay).
            double hand = handoff(t), ball = ballRadius(t) / Math.sqrt(5), by = ballHeight(t);
            // the stem takes its soot as the ball cools into the cloud (the same handoff: no step at burn end)
            // above the skirt (WES TR EL-85-12: black above, brown dust below), as that part grows to the trail's width (a stem
            // appearing under a low cloud takes no soot in one step)
            double grown = stemShown ? Math.max(0, Math.min(1, (top - sootFloor) / ss)) : 0;
            stemSoot = stemSootShare * heSoot() * hand * grown * grown * (3 - 2 * grown);
            for (int i = 0; i < LAYERS; i++) {
                int j = LAYER_ORDER[i];
                double q = LAYER_Q[j], m = LAYER_W[j] * fade;
                double sx = hand * ux * q * lean, sz = hand * uz * q * lean, y = by + hand * (cy + q * sv - by);
                out.slot(SLOT_CAP + i);
                // quenched: the products' soot leaves the ball for the column's water as it cools (waterSoot), the cap keeps the rest
                out.blob(cx + sx, y, cz + sz, ball + hand * (sh - ball), ball + hand * (SLICE * sv - ball), (soot - stemSoot - heldSoot * hand) * m,
                        cloudDust * m, 0, k, up);
            }
        }
        if (stemShown) {
            // stem is a dust tube up to risen-dust top, no higher than cloud bottom (σ from STEM_FOOT at the foot to STEM_WIDTH of cloud σh
            // under the cap, stemSigma), leaning with wind: drift at its height is
            // a share of cloud drift; dust uniform by height (per segment-axis meter reduced by ratio of axis length to
            // rise). Tube segments, not separate clumps every 2σ: those made beads (F5 frames)
            // stem bottom is its σ above ground: below is wave dust layer (own clumps), while power-profile wind drift falls to
            // zero only at ground itself; segment from impact to tilted stem base would form a strip along ground
            double perHeight = stem * fade / (top - h0), sootHeight = top > sootFloor ? stemSoot * fade / (top - sootFloor) : 0;
            double lean0 = stemLean(t, h0, cy + hob);
            double px = cx * lean0, py = h0 - hob, pz = cz * lean0;
            for (int i = 1; i <= STEM_PIECES; i++) {
                double f = (double) i / STEM_PIECES, h = h0 + f * (top - h0), lean = stemLean(t, h, cy + hob);
                double qx = cx * lean, qy = h - hob, qz = cz * lean;
                double dx = qx - px, dy = qy - py, dz = qz - pz, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                // soot over the piece's share above the skirt (per axis meter, the piece's mean)
                double lo = h - (top - h0) / STEM_PIECES, above = Math.max(0, h - Math.max(lo, sootFloor)) / Math.max((top - h0) / STEM_PIECES, 1e-9);
                double dust = len > 0 ? perHeight * dy / len : 0, sootM = len > 0 ? sootHeight * above * dy / len : 0, fm = f - 0.5 / STEM_PIECES;
                out.slot(SLOT_STEM + i - 1);
                out.stem(px, py, pz, stemSigma(sh, lo, h0, bottom), sootM, dust, qx, qy, qz, stemSigma(sh, h, h0, bottom), sootM, dust, inBall(t, 0.5 * (px + qx), 0.5 * (py + qy), 0.5 * (pz + qz),
                        T_AIR + (k - T_AIR) * fm * 0.5), up * fm);
                px = qx;
                py = qy;
                pz = qz;
            }
        }
        lowDust(t, out);
    }

    /**
     * The wave layer on surfaces it rose from and where it drained, and the skirt, with their slots and the ball's temperature
     * ({@link #inBall}) in both branches of {@link #blobs}: emitted without slots after the cap had gone, the low dust renumbered
     * from 0 in one frame (review1 M2: new offsets, sizes and frames, and the snapshot rates matched to the cap's last layers).
     */
    private void lowDust(double t, Blobs out) {
        // heights relative to explosion point
        double low = groundFade(t);
        if (low <= 0) return;
        ground().blobs(t, low, new GroundDust.Blobs() {
            @Override
            public void blob(double x, double y, double z, double gh, double gv, double d) {
                out.ground(x, y, z, gh, gv, d, inBall(t, x, y, z, T_AIR));
            }

            @Override
            public void slot(int id) {
                out.slot(SLOT_GROUND + id);
            }
        });
        crushed().blobs(t, low, new GroundDust.Blobs() {
            @Override
            public void blob(double x, double y, double z, double gh, double gv, double d) {
                out.crushed(x, y, z, gh, gv, d, inBall(t, x, y, z, T_AIR));
            }

            @Override
            public void slot(int id) {
                out.slot(SLOT_CRUSHED + id);
            }
        });
    }

    /** Share of the cloud's extinction carried by lofted ground dust: crater and under-ball dust, wave layer and skirt ({@link #LOFT_FULL}). */
    double loftedShare() {
        double lofted = DustModel.K_MIX * (dust + ground().underBall(LIFE_MAX) + ground().total + crushed().total), products = SOOT_K * soot;
        return lofted + products > 0 ? lofted / (lofted + products) : 0;
    }

    /**
     * Soot the column's water carries at age t, kg ({@link WaterBlast#blobs}): a capless burst's detonation products, handed
     * over from the cooling ball as the land cloud's thermal takes it ({@link #handoff}); 0 on land and under a fuel ball. The
     * soot is the open-air amount ({@link #SOOT_SURVIVES}): ⚠ est. that the afterburning which sets it ends in the ball's glow
     * ({@link #heBallSeconds}: 0.38 s for a Grad) before the column's water mixes into the products; the water bags of
     * suppressed detonations, in contact with the charge from the start, leave far more (Mitchell, Suggs 1998,
     * EPA/600/R-98/103, table 6.1), and part of a contact burst's products expands into the water at once (no measurement
     * splits the two). The column then holds them: its mm drops hold the ball's heat many times over (a Grad's 12.7 t of water
     * warm 0.16 K by its 8.3 MJ, {@code WaterSmudgeTest}; ⚠ est.: the heat's passage into the drops within the glow is not
     * measured), so no buoyant cap of the products rises, and they ride its jets and settle with its surge (⚠ est.: no
     * measurement follows a contact burst's products on water). A fuel ball takes the products in and rises with its heat as
     * over land. A pure soot cap over each Grad drew a salvo into a bay as one flat dark band (optical depth 40–200 through it
     * at 950 m).
     */
    public double waterSoot(double t) {
        if (heldSoot <= 0 || t <= 0) return 0;
        // pending ground dust ({@link #later}): its first frames are long before the cap's end
        return heldSoot * (ready() && t >= capLife() ? 1 : handoff(t));
    }

    /**
     * Temperature of the cloud's gas at age t, K ({@link #kelvin}): a capless burst's cools to the air's as the column takes
     * its matter ({@link #handoff}), so its shimmer ends with its glow, not in a step.
     */
    public double gasKelvin(double t) {
        double k = kelvin(t);
        return capless ? T_AIR + (k - T_AIR) * (1 - handoff(t)) : k;
    }

    /** Explosive soot, kg: free detonation carbon surviving ball afterburning ({@link #SOOT_SURVIVES}). */
    double heSoot() {
        return source.chargeKg() * source.explosive().freeCarbon() * SOOT_SURVIVES;
    }

    /**
     * Cloud soot already born by age t, kg: explosive soot from detonation (microseconds); fuel soot as
     * the ball burns fuel: burnt share equals elapsed burn share (CCPS ball burns its fuel throughout its
     * duration; ⚠ uniform flow is est., CCPS gives no burn history). Previously all future fuel soot was in the ball from the first
     * instant (BLASTSEQ D02): a one-meter ball in daytime was a dark spot twice its radius.
     */
    public double sootBurnt(double t) {
        double he = heSoot();
        if (fuelBallSeconds <= 0 || t >= fuelBallSeconds) return soot;
        return he + (soot - he) * Math.max(0, t) / fuelBallSeconds;
    }

    /**
     * Temperature of matter at (x, y, z) relative to explosion point with own temperature kelvin: inside glowing ball it is part of the ball
     * (its dust appears by the same share as ball fades); outside, its own temperature; smooth at surface (0.8–1.2 radii). In daytime, using own temperature made stem and ground dust inside
     * the ball a dark lump over it in the first second (F6 frames, bomb at 150 m).
     */
    private double inBall(double t, double x, double y, double z, double kelvin) {
        double ball = ballRadius(t), hot = ballKelvin(t);
        if (ball <= 0 || hot <= kelvin) return kelvin;
        double dx = x - ballX(t), dy = y - ballHeight(t), dz = z - ballZ(t), d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        // smooth at ball surface (0.8–1.2 radii): a piece leaving a growing ball does not abruptly turn opaque
        double u = Math.max(0, Math.min(1, (1.2 * ball - d) / (0.4 * ball)));
        return kelvin + (hot - kelvin) * u * u * (3 - 2 * u);
    }

    /** Wilson cloud: shock heating, expansion, saturation and latent heat, see {@link Condensation}. */
    public double condensation() {
        return condensationModel().reach;
    }

    public double condensationSeconds() {
        return condensationModel().life;
    }

    public void condensation(double t, Blobs out) {
        double ball = ballRadius(t), cx = ballX(t), cy = ballHeight(t), cz = ballZ(t);
        condensationModel().blobs(t, (x, y, z, sh, sv, soot, dust, water, kelvin, rise) -> {
            double dx = x - cx, dy = y - cy, dz = z - cz, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // The pressure history describes ambient air, not the hot products/fuel inside the fireball.
            // Smooth mixing across one cell prevents an opacity step at its moving boundary (shape estimate).
            double cold = Math.max(0, Math.min(1, (d - ball) / Math.max(sh, 1e-6)));
            out.blob(x, y, z, sh, sv, soot, dust, water * cold * cold * (3 - 2 * cold), kelvin, rise);
        });
    }

    private Condensation condensationModel() {
        if (condensation == null) condensation = new Condensation(source.chargeKg(), source.surface(), air.humidity());
        return condensation;
    }

    /** Densest wave-dust-layer clump optical depth at age t (horizontal through center). */
    public double groundTauForTest(double t) {
        return ground().tau(t);
    }

    private Condensation condensation;
}
