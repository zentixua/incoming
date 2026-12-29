package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.base.api.SiteAir;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.blast.law.Fireball;
import ua.zentix.incoming.nuclear.model.FuelPool;

/**
 * The fire of a strike: the library's ball of its charge and fuel ({@link Fireball}), with what a strike adds to it: crater fuel, the fog of its wave
 * ({@link Condensation}), and the constants the engine's sources share. {@code FarBlasts} draws it, {@code MatterGame} lights the matter with it; its smoke
 * and dust are the matter engine's ({@code matter.source.Burst}).
 * <p>
 * <b>Crater fuel.</b> Fuel not sprayed into the ball remains in the crater, soaking the ground and burning out there:
 * share {@link #POOL_SHARE}, shared server law {@link FuelPool} (area is the crater circle, thin-layer burning):
 * ~2.5 min at ~2 MW for Shahed, ~16 min at ~3 MW for missile. The server decides where it burns: Minecraft fire on blocks where
 * fuel landed and drained (recordings before the fires library); above it, its flame ({@link FirePlume}) while
 * it burns ({@code FireSmoke.pool}).
 * <p>
 * Detonations above {@link #CRATER_HOB} product-ball radii (airbursts) form no crater. Church supplies only the stabilized cloud's size
 * and height ({@link #HE_HEAT}).
 */
public final class CloudModel extends Fireball {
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
     * No crater above this fireball-radius share, as for nuclear explosions
     * ({@code CraterModel.formsCrater}: Glasstone and Dolan, 0.1 ball radius); HE uses the detonation-product ball
     * ({@link #heBall}). ⚠ Our sources give no HE experimental threshold: Kinney and Graham (1985) only state that a charge above
     * ground may form no crater.
     */
    public static final double CRATER_HOB = 0.1;
    /**
     * Impact fuel share remaining in the crater to burn out (shared with server, {@link FuelBall#POOL_SHARE}): the ball
     * burns the rest ({@link FuelBall#ballKg}), determining its size, cloud-rise heat and soot; crater heat and soot
     * leave in a fire plume ({@code FireSmoke.pool}).
     */
    public static final double POOL_SHARE = FuelBall.POOL_SHARE;
    /** Maximum cloud lifetime, s (beyond this it is haze over the area). */
    public static final double LIFE_MAX = 3600;

    public final BlastSource source;
    /** What the charge hit: family and matter ({@link BlastTarget}). */
    public final BlastTarget target;
    /** A charge's burst on water (spray column, {@code matter.source.Burst#inWater}). */
    public final boolean quenched;
    /**
     * A quenched burst without a fuel ball: the column takes the detonation products, so their gas is as cold as the air once the ball
     * is dark ({@link #gasKelvin}). A fuel ball takes them in and rises as over land.
     */
    public final boolean capless;
    /**
     * Crater fuel ({@link FuelPool}; server decides where it burns: fire on blocks, recordings before the fires library):
     * law, mass, kg; radius, m; burn duration, s; heat release, W (0 means no fuel).
     */
    public final FuelPool pool;
    public final double poolRadius, poolSeconds, poolWatts;
    /** Gas this little over the air, K, bends light by a millionth of a radian over its edge: nothing of it is seen. */
    private static final double WARM = 1;
    /** How long anything of it is seen, s: ball, shimmer of its gas, condensation. */
    public final double life;

    public CloudModel(BlastSource source, SiteAir air) {
        this(source, air, false);
    }

    /** {@code onWater}: water explosion, no soil crater (water becomes spray, {@code matter.source.Burst#inWater}). */
    public CloudModel(BlastSource source, SiteAir air, boolean onWater) {
        this(source, air, onWater, 0);
    }

    /** Explosion at {@code hobM} above bare loose soil or water (0 is surface impact; a SAM burst uses its height above the terrain). */
    public CloudModel(BlastSource source, SiteAir air, boolean onWater, double hobM) {
        this(source, air, BlastTarget.of(onWater ? ua.zentix.incoming.warhead.GroundMaterial.WATER : ua.zentix.incoming.warhead.GroundMaterial.DIRT,
                source.chargeKg(), hobM), hobM);
    }

    /** Whether a {@code tntKg} kg charge at {@code hobM} above ground digs a crater ({@link #CRATER_HOB}). */
    public static boolean digs(double tntKg, double hobM) {
        return tntKg > 0 && hobM <= CRATER_HOB * 1.7 * Math.cbrt(tntKg);
    }

    /** Explosion at {@code target}, height {@code hobM} above it: a crater only if the charge digs one ({@link #CRATER_HOB}). */
    public CloudModel(BlastSource source, SiteAir air, BlastTarget target, double hobM) {
        // the ball burns fuel excluding the crater share; its heat and soot belong to the crater fire plume
        super(source.chargeKg(), FuelBall.ballKg(source.fuelKg()), source.fuel().heatJPerKg, hobM, air);
        boolean onWater = target.family() == BlastTarget.Family.WATER;
        quenched = onWater && source.chargeKg() > 0 && !source.underground();
        this.source = source;
        this.target = target;
        capless = quenched && fuel <= 0;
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
    public static CloudModel buried(BlastSource source, SiteAir air, boolean onWater) {
        return new CloudModel(source, air, onWater ? BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.WATER, source.chargeKg(), 0) : BlastTarget.SOIL, 0);
    }

    /** An event without fire of its own ({@code source} has charge 0: a collapse, a bomb's entry): it supplies place and sound. */
    public static CloudModel cold(BlastSource source, SiteAir air) {
        return new CloudModel(source, air, BlastTarget.SOIL, 0);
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

    /** The same as lines. */
    public void fog(double t, double x, double y, double z, ThinSmoke.Lines out) {
        condensationModel().lines(t, x, y, z, ballX(t), ballHeight(t), ballZ(t), ballRadius(t), out);
    }

    private Condensation condensationModel() {
        if (condensation == null) condensation = new Condensation(source.chargeKg(), source.surface(), air.humidity());
        return condensation;
    }

    private Condensation condensation;
}
