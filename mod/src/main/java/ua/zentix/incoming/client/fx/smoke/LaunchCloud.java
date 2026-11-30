package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.nuclear.model.DustModel;

/**
 * Launch cloud at launcher: engine products while jet strikes ground and the dust it raises form one warm
 * cloud ({@link Thermal}, same law as blast cloud): rises, drifts with wind and spreads like any client cloud
 * (drawn by baked effects-layer billows, {@code far/SmokePuffs}; those ticks' trail ribbon points carry only
 * nozzle-to-ground jet column, {@link #column}). Without Minecraft: caller supplies ground position, soil and air.
 * <p>
 * <b>When products form a cloud rather than trail.</b> A jet remains a jet while momentum carries it: at Morton
 * length L_M = M^¾/F^½ (M = ṁ·u/ρ — momentum flux, F = g·Q̇/(ρ·c_p·T) — buoyancy flux; Morton 1959, Fischer et al.,
 * “Mixing in Inland and Coastal Waters”, 1979, §9.1), buoyancy overtakes momentum. If it reaches ground sooner
 * (half-width 0.094 of length — Pope, “Turbulent Flows”, 2000, table 5.1), it spreads along ground as a wall jet,
 * and products remain by launcher as cloud; farther, trail ({@code TrailModel}). Rocket ground launch clouds
 * are described by Bjorklund et al., “User's Manual for REEDM”, NASA CR-3646 (December 1982), §2, p. 3:
 * hot exhaust forms a buoyant ground cloud during the first seconds around launch, distinct from the trail.
 * Our jet-length criterion is an estimate (est.), not a REEDM formation-height rule; launches can be angled.
 * <p>
 * <b>Heat</b> is engine heat released into air ({@link Motor#heatFlow}), like trail. The products leave the impact in the
 * wall jet and stop with the air it has slowed to the surface wind ({@link #build}: V = I/(ρ·U)): the thermal starts as that
 * warm air, low and wide, never hotter than the jet at the ground, ΔT = ΔT₀·{@value #DECAY}·d′/ℓ
 * (d′ = d·√(ρ_exit/ρ) — variable-density diameter). Su, Helmer and Brownell, “Quantitative planar imaging of
 * turbulent buoyant jet mixing”, J. Fluid Mech. 643 (2010), 59–95, p. 81, doi:10.1017/S0022112009991856,
 * reports Chen and Rodi's scalar-decay coefficient 5 for momentum-driven jets and experiments spanning 3.2–7.
 * Applying it to hot exhaust temperature at ground contact is an estimate (est.). Feed is shorter than rise
 * (fractions of seconds to seconds vs minutes): cloud is one thermal containing all heat since feed start.
 * <p>
 * <b>Dust</b> is an order-of-magnitude estimate (est.): {@value #DUST_PER_KG} kg dust per kg exhaust striking loose
 * soil (Apollo landings: tonnes of regolith per ~tonne fuel in final tens of seconds, Metzger et al., 2011),
 * × soil looseness (porosity, as for ground sound: stone and concrete 0). Half the dust rises with cloud, half
 * stays near ground — same estimate as blast cloud ({@link CloudModel#CLOUD_SHARE}); settles by {@link DustModel} bins.
 * <p>
 * <b>Life</b> is the strike cloud's law ({@link CloudModel#LIFE_SOIL}): visible to a·W^⅓, W the TNT mass whose cloud
 * carries the same buoyant heat ({@link CloudModel#HE_HEAT}: one {@link Thermal} for both), a from the lofted-dust share
 * of the extinction exactly as a strike off the ground ({@link CloudModel#LOFT_FULL}: products alone {@link CloudModel#LIFE_AIR},
 * a dusty launch {@link CloudModel#LIFE_SOIL}); reached by the same thinning ({@link CloudModel#thin}), the ground dust on
 * the skirt's clock ({@link CloudModel#SKIRT_LIFE}). Applying the strike's measured constant to a launch cloud is an
 * estimate (est.): launch footage gives lower bounds only (Grad salvo dust still dense at +13 s, a demonstration salvo's
 * smoke over the line through +30 s, a Tomahawk booster trail standing ≥ 25 s; launch-report §1). Without it the
 * optical-depth threshold alone held one Grad rocket's cloud 16 minutes and a cruise missile's an hour.
 * <p>
 * <b>Ground dust</b> is carried by wall jet ({@link WallJet}): an oblique jet (Grad, Shahed, missile on inclined
 * rail) carries more forward, along jet horizontal component (Hasson–Peck); vertical jet distributes equally
 * in all directions. Ground-dust billow is a Gaussian elongated by a segment along jet: its mean and along/
 * crosswise spread match dust in the puff by direction; air then spreads it (Briggs), wind carries it.
 */
public final class LaunchCloud implements SmokeGrid.Source {
    /** Round-jet half-width per length (Pope 2000, table 5.1). */
    public static final double SPREAD = 0.094;
    /** Axial temperature-excess decay: ΔT/ΔT₀ = DECAY·d′/x (est.); scalar-jet evidence and limits above. */
    static final double DECAY = 5;
    /** Dust per kg exhaust striking loose soil, kg (est.) (order of magnitude). */
    public static final double DUST_PER_KG = 1;
    /** Round-jet axial speed decay: u/u₀ = B·d′/x, B = 5.8 (Pope 2000, table 5.1; Hussein et al. 1994). */
    static final double JET_DECAY = 5.8;

    private final CloudModel.Air air;
    private final double groundY;
    private final float dustR, dustG, dustB;
    private final double loose;
    /** Grid clock at feed start, s. */
    private final double born;
    /** Fed: heat, J; product soot and droplets, dust, kg; jet impact position (heat-weighted), m; axial ΔT and radius there. */
    private double heat, soot, water, dust, sumX, sumZ, sumT, sumR;
    /**
     * Jet impulse delivered to ground during feed, N·s: total and world components (x, down, z); also Σ dI·τ
     * (τ — feed instant since cloud start, s): ∫₀ᵗ I dt = I·t − Σ dI·τ for the puff ({@link WallJet#reach}).
     */
    private double impulse, pushX, pushDown, pushZ, pushMoment;
    /** Wall jet from build ({@link #build}): “forward” (horizontal unit vector), equal-share azimuths and flow share per radian at each. */
    private double aheadX = 1, aheadZ;
    private double[] fanAzimuth = new double[0], fanShare = new double[0];
    private Thermal thermal;
    private double life;
    /** Thinning ends ({@link CloudModel#thin}) of the cloud and its ground dust, s, and their depths; ∞ — the own threshold ends it. */
    private double end = Double.POSITIVE_INFINITY, groundEnd = Double.POSITIVE_INFINITY, depth, groundDepth, cloudLife, groundLife;
    /** Clump identities ({@link SmokeGrid.Sink#slot}): the rising cloud and the wall-jet dust keep their puffs frame to frame. */
    static final int SLOT_CLOUD = 0, SLOT_GROUND = 1;
    /**
     * Shape of the ground dust at an age: centre x, z, height, half-segment along x, z, σ across, σ up, dust kg; then the wall
     * jet's own offset x, z from the impact, without the wind ({@link #ground}).
     */
    private final double[] shape = new double[10];
    private final double[] matter = new double[2];
    private boolean gone;
    /** Heat used at last thermal build and feed start, for rebuild ({@link #REBUILD}). */
    private double builtHeat;
    /** Grid clock at last feed, s: while feeding, thermal rebuilds only by {@link #REBUILD}. */
    private double lastFeed;

    /**
     * Rebuild thermal when heat grows by this factor since last build: height ∝ Q^¼, rise error ≤ 6 % (build
     * takes thousands of RK4 steps; ICBM feed lasts hundreds of ticks); after feed, use all heat ({@link #emit}).
     */
    static final double REBUILD = 1.25;

    /**
     * @param groundY ground height at launcher
     * @param loose   soil looseness 0..1 (porosity)
     * @param dustR   soil screen colour (dust albedo from {@link SmokeGrid#dustAlbedo})
     * @param seconds current grid clock
     */
    public LaunchCloud(CloudModel.Air air, double groundY, double loose, float dustR, float dustG, float dustB, double seconds) {
        this.air = air;
        this.groundY = groundY;
        this.loose = Math.max(0, Math.min(1, loose));
        this.dustR = SmokeGrid.dustAlbedo(dustR);
        this.dustG = SmokeGrid.dustAlbedo(dustG);
        this.dustB = SmokeGrid.dustAlbedo(dustB);
        this.born = seconds;
    }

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

    /** Engine jet strikes ground before becoming a plume: products form launch cloud rather than trail. */
    public static boolean impinges(Motor motor, double height, double jetY) {
        return reach(height, jetY) <= mortonLength(motor);
    }

    /**
     * Another dt seconds of engine motor with nozzle at (x, y, z), jet unit direction (jx, jy, jz): strikes
     * ground before Morton length — products and dust enter cloud, true; otherwise false (trail).
     */
    public boolean feed(Motor motor, double dt, double x, double y, double z, double jx, double jy, double jz) {
        return feed(motor, dt, SmokeGrid.seconds(0), x, y, z, jx, jy, jz);
    }

    /**
     * Same; seconds is this feed instant on grid clock, same time base as cloud start (packet path includes its
     * lag, like {@code born}): drives puff impulse history.
     */
    public boolean feed(Motor motor, double dt, double seconds, double x, double y, double z, double jx, double jy, double jz) {
        double l = reach(y - groundY, jy);
        if (!(l <= mortonLength(motor)) || dt <= 0) return false;
        double q = motor.heatFlow() * dt;
        if (motor.smoke() != null) {
            Matter.of(motor.smoke(), motor.smokeFlow() * dt, matter);
            soot += matter[0];
            water += matter[1];
        }
        dust += DUST_PER_KG * loose * motor.exhaust() * dt;
        double d = diameter(motor);
        double hot = motor.exitTemperature() - CloudModel.T_AIR;
        double dT = Math.max(1, hot * Math.min(1, DECAY * d / Math.max(l, 1e-6)));
        heat += q;
        double push = motor.exhaust() * motor.velocity() * dt;
        impulse += push;
        pushMoment += push * Math.max(0, seconds - born);
        pushX += push * jx;
        pushDown -= push * jy;
        pushZ += push * jz;
        sumX += q * (x + jx * l);
        sumZ += q * (z + jz * l);
        sumT += q * dT;
        sumR += q * (SPREAD * l + motor.exitRadius());
        lastFeed = SmokeGrid.seconds(0);
        if (thermal == null || heat >= REBUILD * builtHeat) build();
        return true;
    }

    /** Surface wind that stops the wall jet, m/s: at least 1 m/s of eddies in calm air, as the ground dust's spread path. */
    private double stopWind() {
        return Math.max(1, Math.hypot(air.windX(), air.windZ()) * air.wind(2));
    }

    /** Air the wall jet has carried when it stops, m³: V = I/(ρ·U) ({@link #build}). */
    double stalled() {
        return Math.max(1e-9, impulse) / (CloudModel.RHO * stopWind());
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

    /**
     * Thermal from all heat fed. The products leave the impact in the wall jet ({@link WallJet}) with the jet's impulse and
     * mix with the air it pushes; the jet stops carrying them when that air has slowed to the surface wind U: by momentum the
     * stalled warm air is V = I/(ρ·U) (whatever the share by direction: per radian ρSr³/3 at r³ = 3i/(ρSU)). Frictionless
     * upper bound, as {@link WallJet#reach} (est.). The thermal starts as that air, its excess g' = B/V, never hotter than the
     * jet at contact. A thermal started at the jet's own width and contact temperature rose as a ball, 22 m at 10 s for one
     * Grad rocket, where launch footage shows the smoke lying along the ground at 1–2 launcher heights for tens of seconds
     * (launch-report §1).
     */
    private void build() {
        double t0 = CloudModel.T_AIR + sumT / heat, b = Thermal.buoyancy(heat);
        double g0 = Math.min(CloudModel.G * (1 - CloudModel.T_AIR / t0), b / stalled());
        thermal = new Thermal(b, g0, Math.max(0.5, sumR / heat), air);
        builtHeat = heat;
        fan();
        lives();
    }

    /**
     * Wall jet from total impulse fed: ground angle from summed jet impulses (vector), “forward” from its
     * horizontal component; equal-flow-share azimuths and impulse per radian at each ({@link WallJet}).
     */
    private void fan() {
        double flat = Math.hypot(pushX, pushZ), all = Math.hypot(flat, pushDown);
        if (impulse <= 0 || all <= 0) {
            fanAzimuth = new double[0];
            fanShare = new double[0];
            return;
        }
        if (flat > 1e-9 * all) {
            aheadX = pushX / flat;
            aheadZ = pushZ / flat;
        }
        double sinA = Math.max(0, pushDown) / all;
        fanAzimuth = WallJet.azimuths(sinA, WallJet.DIRECTIONS);
        // share per radian for each direction; impulse from instant (fanMoments)
        fanShare = new double[fanAzimuth.length];
        for (int k = 0; k < fanAzimuth.length; k++) fanShare[k] = WallJet.share(sinA, fanAzimuth[k]);
    }

    /**
     * Wall-jet dust after t seconds: centre from impact along “forward” and across, along/cross spread (σ²),
     * mean radius, m, from {@link WallJet#DIRECTIONS} equal-share directions, each with puff up to its front
     * (mass ∝ r′²: mean ¾ r, second moment ⅗ r²); r0 — jet radius at ground, wind — surface wind, m/s.
     */
    double[] fanMoments(double t, double r0, double wind) {
        int n = fanAzimuth.length;
        double[] out = new double[5];
        if (n == 0) {
            out[2] = out[3] = 0.6 * r0 * r0;
            out[4] = 0.75 * r0;
            return out;
        }
        double mx = 0, my = 0, xx = 0, yy = 0, mr = 0, integral = Math.max(0, impulse * t - pushMoment);
        for (int k = 0; k < n; k++) {
            double w = fanShare[k];
            double r = WallJet.reach(impulse * w, integral * w, r0, wind), c = Math.cos(fanAzimuth[k]), s = Math.sin(fanAzimuth[k]);
            mx += 0.75 * r * c;
            my += 0.75 * r * s;
            xx += 0.6 * r * r * c * c;
            yy += 0.6 * r * r * s * s;
            mr += 0.75 * r;
        }
        mx /= n;
        my /= n;
        out[0] = mx;
        out[1] = my;
        out[2] = Math.max(0, xx / n - mx * mx);
        out[3] = Math.max(0, yy / n - my * my);
        out[4] = mr / n;
        return out;
    }

    /** The cloud is emitted within the shared preparation budget and drawn from its last complete snapshot. */
    @Override
    public boolean budgeted() {
        return true;
    }

    /** Since feed start: a young cloud changes fastest and is refreshed first. */
    @Override
    public double age(double seconds) {
        return Math.max(0, seconds - born);
    }

    /** Billow seed from position and feed start (two nearby clouds have different billows). */
    @Override
    public long seed() {
        return Double.doubleToLongBits(born) * 31 + Double.doubleToLongBits(groundY);
    }

    /** Cloud growth factor since start (horizontal σ), for baked billow frame. */
    @Override
    public double puffGrowth(double seconds) {
        if (thermal == null) return 1;
        double t = Math.max(0, seconds - born);
        return thermal.sigmaH(t) / Math.max(thermal.sigmaH(0), 1e-6);
    }

    /** Cloud received something. */
    public boolean fed() {
        return thermal != null;
    }

    /** Cloud rise (null — nothing fed). */
    public Thermal thermal() {
        return thermal;
    }

    public double heat() {
        return heat;
    }

    /** Soot, droplets and dust, kg. */
    public double soot() {
        return soot;
    }

    public double water() {
        return water;
    }

    public double dust() {
        return dust;
    }

    /** Cloud visible duration, s (optical-depth threshold, like blast cloud). */
    public double life() {
        return life;
    }

    /** Optical depth across cloud centre at age t (raw extinction of products and lofted dust). */
    double tau(double t) {
        double ext = CloudModel.SOOT_K * soot + CloudModel.DROP_K * water
                + DustModel.K_MIX * CloudModel.CLOUD_SHARE * dust * DustModel.aloft(t, thermal.height(t));
        return ext / (2 * Math.PI * thermal.sigmaH(t) * thermal.sigmaV(t));
    }

    /** Optical depth of the ground dust at age t, seen across its long axis through its centre (raw, before thinning). */
    double groundTau(double t) {
        ground(t, 1);
        double along = Math.hypot(shape[3], shape[4]), sa = Math.sqrt(shape[5] * shape[5] + along * along / 3);
        return DustModel.K_MIX * shape[7] / (2 * Math.PI * sa * shape[6]);
    }

    /** Age at which {@code tau} (falling with age) drops below {@link CloudModel#SEEN}, searched up to {@code hi}, s. */
    private static double seen(java.util.function.DoubleUnaryOperator tau, double hi) {
        double lo = 0;
        if (tau.applyAsDouble(hi) >= CloudModel.SEEN) return hi;
        for (int i = 0; i < 30; i++) {
            double mid = 0.5 * (lo + hi);
            if (tau.applyAsDouble(mid) >= CloudModel.SEEN) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /**
     * TNT mass whose strike cloud carries the same buoyant heat, kg: the cloud's {@link Thermal} is the strike's, so its size
     * at an age is that of this charge's.
     */
    double tntEquivalent() {
        return heat / CloudModel.HE_HEAT;
    }

    /** Lofted dust's share of the cloud's extinction (products: soot, alumina and droplets), as {@code CloudModel.loftedShare}. */
    double loftedShare() {
        double lofted = DustModel.K_MIX * dust, products = CloudModel.SOOT_K * soot + CloudModel.DROP_K * water;
        return lofted + products > 0 ? lofted / (lofted + products) : 0;
    }

    /**
     * Visible lives of the cloud and its ground dust: the strike law's end a·W^⅓ where the matter is still seen there (class doc),
     * else the age its own depth falls below the threshold. The depth falls with age, so one evaluation at the end decides; a
     * search of the threshold over the whole {@link CloudModel#LIFE_MAX} at every rebuild doubled to tripled a salvo's tick
     * cost (LaunchCostProbe: 0.18–0.29 ms against 0.03–0.07 ms a tick).
     */
    private void lives() {
        double a = CloudModel.LIFE_AIR + (CloudModel.LIFE_SOIL - CloudModel.LIFE_AIR) * Math.min(1, loftedShare() / CloudModel.LOFT_FULL);
        double law = Math.min(a * Math.cbrt(tntEquivalent()), CloudModel.LIFE_MAX), atEnd = tau(law);
        end = Double.POSITIVE_INFINITY;
        if (atEnd >= CloudModel.SEEN) {
            depth = Math.log(atEnd / CloudModel.SEEN);
            end = cloudLife = law;
        } else cloudLife = seen(this::tau, law);
        double low = CloudModel.SKIRT_LIFE * law, g = dust > 0 ? groundTau(low) : 0;
        groundEnd = Double.POSITIVE_INFINITY;
        if (g >= CloudModel.SEEN) {
            groundDepth = Math.log(g / CloudModel.SEEN);
            groundEnd = groundLife = low;
        } else groundLife = dust > 0 ? seen(this::groundTau, low) : 0;
        life = Math.max(cloudLife, groundLife);
    }

    /** Drawn share of the cloud's matter at age t: thinning to its end, or the last tenth's fade of a cloud dense at {@link CloudModel#LIFE_MAX}. */
    double cloudShare(double t) {
        if (t >= cloudLife) return 0;
        return CloudModel.thin(t, end, depth) * (cloudLife < CloudModel.LIFE_MAX ? 1 : Math.min(1, (cloudLife - t) / (0.1 * cloudLife)));
    }

    /** Drawn share of the ground dust at age t, as {@link #cloudShare} on its own clock. */
    double groundShare(double t) {
        if (t >= groundLife) return 0;
        return CloudModel.thin(t, groundEnd, groundDepth) * (groundLife < CloudModel.LIFE_MAX ? 1 : Math.min(1, (groundLife - t) / (0.1 * groundLife)));
    }

    /** No more feed and cloud faded, or world changed ({@link #end}). */
    @Override
    public boolean ended() {
        return gone || thermal != null && SmokeGrid.seconds(0) - born >= life;
    }

    /** Grid time after which the final rebuild is due (the feed has ended: two ticks without it); +∞ — none pending. */
    double settleFrom() {
        return !gone && thermal != null && heat > builtHeat ? lastFeed + 0.1 : Double.POSITIVE_INFINITY;
    }

    /**
     * Client tick, beside the feed ({@code FarFlightView.tick}): of the clouds whose feed has ended, the one that ended
     * first rebuilds its thermal from all heat fed; one per tick. A rebuild integrates the whole rise (~1 ms) and cannot
     * yield: inside the budgeted {@link #emit} it overran the 2 ms preparation budget, and all clouds of a salvo at once
     * would stall a tick (8 clouds ~7 ms, 100 ~90 ms; review of #509). A waiting cloud keeps its complete last thermal,
     * built from at least 1/{@link #REBUILD} of the heat. Returns the rebuilt cloud, null — none was due.
     */
    public static LaunchCloud settle(Iterable<LaunchCloud> clouds, double seconds) {
        LaunchCloud due = null;
        for (LaunchCloud c : clouds) if (c.settleFrom() < seconds && (due == null || c.settleFrom() < due.settleFrom())) due = c;
        if (due != null) due.build();
        return due;
    }

    /** Cloud no longer drawn (world change, rewind). */
    public void end() {
        gone = true;
    }

    /**
     * Billows: cloud (products and dust share, thermal) and ground dust — wall jet spreads along ground, then
     * disperses by Briggs (like blast-cloud ground dust), settling by bins.
     */
    @Override
    public boolean emit(double seconds, SmokeGrid.Sink out) {
        if (gone) return false;
        if (thermal == null) return true;
        double t = Math.max(0, seconds - born);
        if (t >= life) return false;
        double fade = cloudShare(t);
        ground(t, groundShare(t));
        // the products travel out with the wall jet's air (its moments, without the wind's lean), then drift as the thermal
        double cx = sumX / heat + shape[8] + thermal.driftX(t), cz = sumZ / heat + shape[9] + thermal.driftZ(t), cy = groundY + thermal.height(t);
        double cloudDust = CloudModel.CLOUD_SHARE * dust * DustModel.aloft(t, thermal.height(t)) * fade;
        out.slot(SLOT_CLOUD);
        out.look(SmokeGrid.Look.SMOKE, 0);
        out.blob(cx, cy, cz, thermal.sigmaH(t), thermal.sigmaV(t), soot * fade, cloudDust, water * fade, dustR, dustG, dustB,
                thermal.kelvin(t), thermal.rise(t));
        // the jet's blown soil is the loose skirt's matter and draws with its frames (FarBlasts: a loose target's crushed dust),
        // which also keeps it from merging with the warm cloud over it: as one SMOKE look they merged and split frame to frame once
        // the cloud lay low (SmokeJitterTest.launchCloudsKeepTheirPlace: 0.69 identity pops a frame at 75 m)
        out.slot(SLOT_GROUND);
        out.look(SmokeGrid.Look.EJECTA, SmokeGrid.lifeFrame.applyAsDouble(SmokeGrid.Look.EJECTA, groundLife > 0 ? t / groundLife : 0));
        out.segment(shape[0], shape[2], shape[1], shape[3], 0, shape[4], shape[5], shape[6], 0, shape[7], 0, dustR, dustG, dustB, CloudModel.T_AIR, 0);
        return true;
    }

    /**
     * Ground dust at age t into {@link #shape}, its matter × share: the wall jet spreads it along the ground, then the air
     * disperses it (Briggs, like blast-cloud ground dust) and carries it; settling by bins.
     */
    private void ground(double t, double share) {
        double x = stopWind() * t;
        double s0 = thermal.r0 / Math.sqrt(5);
        double[] fan = fanMoments(t, sumR / heat, stopWind());
        // across: puff and Briggs spread; along: also segment stretching, Gaussian σ over segment ±A gives σ² + A²/3
        double bh2 = Math.pow(CloudModel.spreadH(air.spread(), x), 2), along = Math.sqrt(3 * Math.max(0, fan[2] - fan[3]));
        double bh = Math.max(s0, Math.sqrt(fan[3] + bh2));
        // wall-jet thickness at its dust centre is S·r at half speed (Gaussian: half-height 1.18σ)
        double bv = Math.max(s0, Math.hypot(CloudModel.spreadV(air.spread(), x), WallJet.SPREAD * fan[4] / 1.18));
        double lean = air.wind(2) * t;
        shape[0] = sumX / heat + aheadX * fan[0] - aheadZ * fan[1] + air.windX() * lean;
        shape[1] = sumZ / heat + aheadZ * fan[0] + aheadX * fan[1] + air.windZ() * lean;
        shape[2] = groundY + bv;
        shape[3] = aheadX * along;
        shape[4] = aheadZ * along;
        shape[5] = bh;
        shape[6] = bv;
        shape[7] = (1 - CloudModel.CLOUD_SHARE) * dust * DustModel.aloft(t, 2 * bv) * share;
        shape[8] = aheadX * fan[0] - aheadZ * fan[1];
        shape[9] = aheadZ * fan[0] + aheadX * fan[1];
    }
}
