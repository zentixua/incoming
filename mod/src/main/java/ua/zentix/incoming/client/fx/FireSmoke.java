package ua.zentix.incoming.client.fx;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.client.far.FarSprites;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.grid.SubstationBlock;

import java.util.Locale;

/**
 * Smoke from the mod's strike ignitions is drawn in the volume ray as one plume row per source ({@link PlumeShape}, {@link #rows}):
 * crater fuel ({@link #pool}, {@link #fuel}) and oil from failed substations ({@link #substation}). Minecraft block fire
 * is outside this system: it smokes like any game fire (vanilla or the mod managing combustion); this mod draws only
 * its own sources, rather than decorating world fire. Each source has a
 * Briggs plume ({@link FirePlume}) following world wind and air stability ({@link ClientAir}), held at knots along its path
 * ({@link #knots}) and evaluated as the Gaussian plume in the ray; flame lights from below as a sphere in free grid-light slots ({@link #lights}). Airborne smoke retains source
 * strength at emission: a position x downwind comes from the source as it was x/u seconds ago (source history every
 * {@link #PERIOD} ticks; current wind applies to the whole plume). Thus the plume grows from the source at wind speed; when
 * the source weakens or goes out, smoke near it thins, while emitted smoke retains its strength and travels downwind.
 * <p>
 * Nearby sources form one fire ({@link #merge}): salvo craters and a nearby substation burn as one column, rather than several
 * weak ones (plume rise follows total heat, ∝ F^⅓ along the path and F^⅗ at final rise; half the heat gives 20–35 % less rise).
 * Each source carries its own soot but rises in the whole fire's plume. Nuclear-detonation fires are outside this system:
 * their smoke belongs to the firestorm ({@code FireStorm}).
 */
public final class FireSmoke {
    /** Sources are reassessed every this many ticks. */
    static final int PERIOD = 20;
    /**
     * Maximum downwind plume path drawn, m: a drawing bound, not physical. The plume's own end is its Koschmieder visibility
     * ({@link FirePlume#visible}); a plume still above that threshold here is cut short (the length plumes have always been drawn
     * with).
     */
    public static final double REACH = 768;

    /** Every plume still in the air: burning sources and the smoke of put-out ones drifting off ({@link #ended}). */
    private static final java.util.List<FireSmoke> PLUMES = new java.util.ArrayList<>();
    /** Burning oil of failed substations by block position ({@link #substation}). */
    private static final Long2ObjectOpenHashMap<FireSmoke> OIL_FIRES = new Long2ObjectOpenHashMap<>();
    /** Explosion crater fuel ({@link #pool}); server sources also keyed by crater ID (state changes, {@link #fuel}). */
    private static final java.util.List<FireSmoke> POOLS = new java.util.ArrayList<>();
    private static final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<FireSmoke> POOL_IDS = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
    /** Burning-crater fuel-fire cells: their fire belongs to crater fuel ({@link FireWatch} does not count it). */
    static final FuelCells FUEL = new FuelCells();

    /**
     * Burning material: heat release and source area per unit source strength (one Minecraft-fire unit is one fire block), soot
     * per joule.
     */
    public record Fuel(double watts, double area, double sootPerJoule) {
        /** Plume of a source of strength {@code units} in {@code wind} and a stability class. */
        FirePlume plume(double units, double wind, double stability) {
            return plume(units, units, wind, stability);
        }

        /**
         * Plume of a source of strength {@code units} in a fire of strength {@code fire} (same fuel units, {@link #merge}):
         * the whole fire's plume rises and spreads; soot remains the source's own.
         */
        FirePlume plume(double units, double fire, double wind, double stability) {
            double all = Math.max(fire, units);
            return new FirePlume(all * watts, Math.sqrt(all * area / Math.PI), all > 0 ? sootPerJoule * units / all : sootPerJoule, wind, stability);
        }
    }

    /**
     * Transformer oil of a failed substation, spilled and burning as a pool: NFPA 92 (2015), table B.5.1,
     * hydrocarbon transformer-oil row, gives 0.039 kg/(m²·s) large-pool asymptotic burning rate and 46.4 MJ/kg.
     * The table's note c calls the rate uncertain (two data points). Using it without the pool-diameter
     * correction and rounding the heat to 46 MJ/kg are estimates (est.); soot yield 0.06 kg/kg is also an
     * estimate, not a verified transformer-oil measurement. Pool ~{@value #OIL_AREA} m² (est.: a substation
     * transformer holds hundreds of liters, with containment around it). Heat 3.6 MW, Heskestad flame ~4.5 m; enough oil for hours
     * of burning, so the source burns while the substation is out.
     */
    public static final double OIL_AREA = 2;
    public static final Fuel OIL = new Fuel(0.039 * OIL_AREA * 46e6, OIL_AREA, 0.06 / 46e6);
    /** Sources' world: on change (portal), old plumes disappear immediately. */
    private static ClientLevel world;
    private static int clock;
    private static final double[] BB = new double[4];
    private static final Vector4f COLUMN = new Vector4f();
    private static final double[] WEIGHT = new double[4];

    /** Source history record count (one per second): enough for smoke to reach the grid edge even at 1 m/s wind. */
    static final int HISTORY = 1024;

    /** Burning material. */
    final Fuel fuel;
    /** Crater fuel burning share by source age (null for non-crater sources). */
    @org.jetbrains.annotations.Nullable
    java.util.function.DoubleUnaryOperator burning;
    /** Crater fuel (cells, law, position); null for other sources. */
    @org.jetbrains.annotations.Nullable
    private FuelBurn burn;
    /**
     * Source position, strength (fire blocks or fuel sources), whole fire strength (in its fuel units,
     * {@link #merge}), burning start/end (grid clock, s; end is NaN while burning).
     */
    double x, y, z, blocks, fire;
    final double start;
    double end = Double.NaN;
    /** World changed: source leaves the grid. */
    boolean gone;
    /**
     * Current source plume in current wind/air (rise follows whole fire heat, {@link #merge}), and plume of its own
     * heat alone (hot gas and flame above source); wind direction.
     */
    FirePlume plume, own;
    double wx, wz;
    /** Visible downwind reach of the strongest historical source's plume, m; own source flame height, m. */
    double visible, flame;
    /** How far downwind of the source its burning cells reach, m (0 for a source without cells: substation oil). */
    double downwind;
    /**
     * Height of the flame the world draws on a burning cell, m: Minecraft fire is a block tall. A crater's fuel burns as that fire
     * on its cells ({@code warhead/FuelFires}); substation oil has no cells: its flame is the law's
     * ({@link #far} draws it beyond 0.8 of the render distance), so its smoke leaves the law's tip.
     */
    static final double CELL_FLAME = 1;
    /** Source/fire history; strongest fire in that history. */
    private final ua.zentix.incoming.client.fx.smoke.History history = new ua.zentix.incoming.client.fx.smoke.History(HISTORY),
            fires = new ua.zentix.incoming.client.fx.smoke.History(HISTORY);
    private double strongest;

    private FireSmoke(Fuel fuel, double x, double y, double z, double blocks, double seconds) {
        this.fuel = fuel;
        this.x = x;
        this.y = y;
        this.z = z;
        this.blocks = blocks;
        this.fire = blocks;
        this.start = seconds;
    }

    /** History record: at seconds, blocks blocks burned in a fire of strength fire. */
    private void record(double seconds, double blocks, double fire) {
        history.record(seconds, blocks);
        fires.record(seconds, Math.max(fire, blocks));
        strongest = Math.max(strongest, Math.max(fire, blocks));
    }

    /** Fire blocks at seconds (0 before start and after end). */
    double blocksAt(double seconds) {
        if (seconds < start || !Double.isNaN(end) && seconds >= end) return 0;
        return history.at(seconds);
    }

    /** Source's fire strength at seconds (in its fuel units). */
    double fireAt(double seconds) {
        return fires.at(seconds);
    }

    /**
     * Source wind, m/s: world wind at local height above ground, corrected for buildings and hill ({@link ClientAir#speed});
     * in buildings, no lower than roofs: a fire plume rises above them in seconds and bends in rooftop wind, not street wind
     * (⚠ Briggs rise uses one wind for the whole path).
     */
    private double wind() {
        var site = ClientAir.site(x, z);
        return ClientAir.speed(x, Math.max(y, y - site.above(y, ClientAir.now().sea()) + site.canopy()), z);
    }

    /** Plume from current wind at source height and stability. */
    private void air() {
        var world = ClientAir.now().wind();
        double u = wind();
        wx = world.speed() > 1e-6 ? world.x() : 1;
        wz = world.speed() > 1e-6 ? world.z() : 0;
        plume = fuel.plume(blocks, fire, u, ClientAir.now().stability());
        // each source has its own flame and hot gas (fire light/shimmer sum sources, rather than sources ×
        // the whole fire's flame)
        own = fuel.plume(blocks, u, ClientAir.now().stability());
        flame = own.flameHeight();
        downwind = burn != null ? burn.reach(wx, wz) : 0;
        visible = fuel.plume(strongest, u, ClientAir.now().stability()).visible(REACH);
    }

    /**
     * Sources whose plumes merge form one fire: a wind-bent plume has radius ~0.6 of its rise (entrainment
     * β = 0.6, Briggs, “Plume Rise Predictions”, 1975); two plumes join when their summed radii at final rise
     * exceed source separation: d ≤ 0.6·(Δh₁ + Δh₂) (⚠ touching-plume merge (est.)). A fire is a connected group (by
     * chains); each source's strength within it is total group heat in its fuel units.
     */
    static void merge(java.util.List<FireSmoke> all) {
        int n = all.size();
        if (n == 0) return;
        double[] x = new double[n], z = new double[n], watts = new double[n], rise = new double[n];
        double stability = ClientAir.now().stability();
        for (int i = 0; i < n; i++) {
            FireSmoke f = all.get(i);
            x[i] = f.x;
            z[i] = f.z;
            watts[i] = f.blocks * f.fuel.watts;
            rise[i] = f.fuel.plume(f.blocks, f.wind(), stability).finalRise;
        }
        double[] fire = fires(x, z, watts, rise);
        for (int i = 0; i < n; i++) all.get(i).fire = fire[i] / all.get(i).fuel.watts;
    }

    /**
     * Fire heat for each source, W: sources at (x, z), heat {@code watts}, final own-plume rise
     * {@code rise}, merge by chains when d ≤ 0.6·(Δh₁ + Δh₂) ({@link #merge}).
     */
    static double[] fires(double[] x, double[] z, double[] watts, double[] rise) {
        int n = x.length;
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (Math.hypot(x[i] - x[j], z[i] - z[j]) <= 0.6 * (rise[i] + rise[j])) parent[root(parent, i)] = root(parent, j);
            }
        }
        double[] sum = new double[n], out = new double[n];
        for (int i = 0; i < n; i++) sum[root(parent, i)] += watts[i];
        for (int i = 0; i < n; i++) out[i] = sum[root(parent, i)];
        return out;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) i = parent[i] = parent[parent[i]];
        return i;
    }

    /** Once per client tick: sources every {@link #PERIOD} ticks of a running level ({@code runs}); a new world clears them. */
    public static void tick(ClientLevel level, boolean runs) {
        if (level != world) {
            reset();
            world = level;
        }
        if (!runs || ++clock % PERIOD != 0) return;
        double now = SmokeGrid.seconds(0);
        for (var it = OIL_FIRES.long2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            FireSmoke f = e.getValue();
            BlockPos at = BlockPos.of(e.getLongKey());
            // client has the chunk: inspect block; restored power or removed substation means oil no longer burns
            if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null && !SubstationBlock.out(level.getBlockState(at))) {
                f.end = now;
                it.remove();
                continue;
            }
        }
        burnOut(now);
        // nearby sources form one fire; then record history and build its plume
        java.util.List<FireSmoke> burning = new java.util.ArrayList<>(OIL_FIRES.values());
        burning.addAll(POOLS);
        merge(burning);
        for (FireSmoke f : burning) {
            f.record(now, f.blocks, f.fire);
            f.air();
        }
    }

    /**
     * A jump nobody in this dimension saw ({@code CountedJump}, {@code by} real ticks), with the grid clock already moved:
     * the smoke emitted before it is that much older and far downwind. The crater fuel burns in place on its strike's clock,
     * which the jump moves too (inside its show S is M), so a fuel spent during the jump ends at once; an oil fire burns on
     * while its substation is out, its smoke near it the plume of its present strength.
     */
        public static void jump(long by) {
        burnOut(SmokeGrid.seconds(0));
    }

    /**
     * Crater fuel by its law's age on the grid clock at {@code now}: a spent source ends where its fuel ran out (by the law,
     * or now if put out earlier), so after a jump the smoke near it is what that end left (none), never the plume it had
     * before the jump.
     */
    private static void burnOut(double now) {
        for (var it = POOLS.iterator(); it.hasNext(); ) {
            FireSmoke f = it.next();
            double share = f.burning.applyAsDouble(now - f.start);
            f.blocks = share;
            if (share <= 0 && now > f.start) {
                f.end = f.burn == null ? now : Math.min(now, f.start + f.burn.law().seconds());
                it.remove();
                if (f.burn != null) POOL_IDS.remove(f.burn.id, f);
                columns();
            }
        }
    }

    /**
     * Substation failed ({@code GridEffects.failure}; late joiners learn from a nearby block random tick): transformer oil
     * ({@link #OIL}) burns above it while power is out.
     */
    public static void substation(ClientLevel level, BlockPos pos) {
        if (level != world) {
            reset();
            world = level;
        }
        long key = pos.asLong();
        if (OIL_FIRES.containsKey(key)) return;
        double now = SmokeGrid.seconds(0);
        FireSmoke f = new FireSmoke(OIL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, now);
        f.record(now, 1, 1);
        f.air();
        OIL_FIRES.put(key, f);
        PLUMES.add(f);
    }

    /**
     * Server crater state ({@code S2C.FuelFire}): new crater creates a smoke source ({@link #pool}); existing source moves to
     * where fuel now burns, using the share of cells not extinguished early ({@link FuelBurn#share}). Returns new fuel
     * (for sound), or null if the crater already existed.
     */
    @org.jetbrains.annotations.Nullable
    public static FuelBurn fuel(ClientLevel level, int id, ua.zentix.incoming.nuclear.model.FuelPool law, java.util.List<BlockPos> cells,
                                long smothered, double age) {
        if (level != world) {
            reset();
            world = level;
        }
        FireSmoke known = POOL_IDS.get(id);
        if (known != null && known.burn != null) {
            known.burn.update(cells, smothered);
            Vec3 c = known.burn.centre();
            known.x = c.x;
            known.y = c.y;
            known.z = c.z;
            columns();
            return null;
        }
        FuelBurn burn = new FuelBurn(id, law, cells.size(), cells, smothered);
        POOL_IDS.put(id, pool(level, burn, age));
        return burn;
    }

    /**
     * Crater fuel burns as Minecraft fire on cells (server, {@code warhead/FuelFires}) under {@code burn}, with the law's heat
     * and fuel soot, age-based {@link FuelBurn#share} ({@code age} s already since impact): a client source
     * above the burning cells' centroid; flame lights smoke and world. Cell fire is the blocks themselves; nuclear city fire
     * ({@link FireWatch}) excludes them ({@link FuelCells}).
     */
    static FireSmoke pool(ClientLevel level, FuelBurn burn, double age) {
        if (level != world) {
            reset();
            world = level;
        }
        Vec3 c = burn.centre();
        double now = SmokeGrid.seconds(0);
        var law = burn.law;
        Fuel fuel = new Fuel(law.watts(), law.area(), law.fuel().sootYield / law.fuel().heatJPerKg);
        FireSmoke f = new FireSmoke(fuel, c.x, c.y, c.z, 1, now - age);
        f.burning = burn::share;
        f.burn = burn;
        f.record(now, 1, 1);
        f.air();
        POOLS.add(f);
        columns();
        PLUMES.add(f);
        return f;
    }

    /** Rebuild fuel-cell index ({@link #FUEL}) from burning craters. */
    private static void columns() {
        FUEL.index(POOLS.stream().filter(f -> f.burn != null).map(f -> f.burn.live()).toList());
    }

    /** World change/replay seek: no sources (grid reset removes its sources). */
    public static void reset() {
        for (FireSmoke f : OIL_FIRES.values()) f.gone = true;
        for (FireSmoke f : POOLS) f.gone = true;
        PLUMES.clear();
        OIL_FIRES.clear();
        POOLS.clear();
        POOL_IDS.clear();
        FUEL.clear();
        world = null;
    }

    /** Noise size of this plume's billows, m (fixed for its life: a changing size would shift the drifting pattern), and phase. */
    private double noise = Double.NaN, phase, phaseAt = Double.NaN;
    /** This plume's knots ({@link #knots}) as last built: path length, grid clock, and whether any burned. */
    private final double[] rise = new double[PlumeShape.KNOTS], sy = new double[PlumeShape.KNOTS], sz = new double[PlumeShape.KNOTS],
            lambda = new double[PlumeShape.KNOTS];
    private double knotsFar, knotsAt = Double.NaN;
    private boolean knotsBurnt;
    /**
     * Knots are rebuilt every {@link #KNOTS_EVERY} s, at most {@link #KNOT_BUILDS} plumes a frame (a new plume at once): the plume
     * law's knots for every plume every frame were outside the preparation's budget; the smoke moves u·0.25 s ≈ 1 m between.
     */
    static final double KNOTS_EVERY = 0.25;
    static final int KNOT_BUILDS = 8;
    private static int knotBuilds;
    /** The grid clock of this frame's builds: the count restarts whenever it moves (both paths: rows with the volume on, emit off). */
    private static double knotFrame = Double.NaN;
    private static final java.util.ArrayList<FireSmoke> ORDER = new java.util.ArrayList<>();

    /**
     * This frame's plume rows into {@code table} at {@code row} (row numbers {@code from} on, at most {@code max}), eye-relative, at
     * grid clock {@code seconds}, the largest on screen first (its reach over its distance; behind the eye a tenth): the number
     * written. Plumes whose smoke has drifted off leave the list here.
     */
    public static int rows(Vec3 eye, Vec3 forward, double seconds, float[] table, int row, int from, int max) {
        PLUMES.removeIf(f -> f.gone || f.ended(seconds));
        ORDER.clear();
        ORDER.addAll(PLUMES);
        for (FireSmoke f : ORDER) f.score = f.score(eye, forward);
        ORDER.sort((a, b) -> Double.compare(b.score, a.score));
        int written = 0;
        for (FireSmoke f : ORDER) {
            if (written >= max) break;
            // a plume the smoke probe draws as matter (its puffs published) is not drawn twice
            if (ua.zentix.incoming.client.fx.probe.SmokeProbe.ON && !ua.zentix.incoming.client.fx.probe.SmokeProbe.keepPlume(f.seed())) continue;
            if (f.row(eye, seconds, table, row + (from + written) * ua.zentix.incoming.client.fx.smoke.HeroShape.TEXELS * 4)) written++;
        }
        ORDER.clear();
        return written;
    }

    private double score;

    /**
     * Every plume as its law holds it at grid clock {@code seconds}, for the smoke probe's matter ({@code ProbePlumes}): the
     * row's origin, wind, path window and knots, copied (the worker reads them off the client thread). Client thread.
     */
    public static java.util.List<ua.zentix.incoming.client.fx.probe.ProbePlumes.Plume> probePlumes(double seconds) {
        PLUMES.removeIf(f -> f.gone || f.ended(seconds));
        if (PLUMES.isEmpty()) return java.util.List.of();
        var out = new java.util.ArrayList<ua.zentix.incoming.client.fx.probe.ProbePlumes.Plume>(PLUMES.size());
        for (FireSmoke f : PLUMES) {
            double u = f.plume.wind;
            if (!f.knots(seconds)) continue;
            double to = Math.min(f.knotsFar, Math.min(f.visible, u * (seconds - f.start)));
            double from = Double.isNaN(f.end) ? 0 : u * (seconds - f.end);
            if (!(to > from)) continue;
            double[] o = f.burn != null ? origin(f.own, f.x, f.y, f.z, f.wx, f.wz, CELL_FLAME, f.downwind)
                    : origin(f.own, f.x, f.y, f.z, f.wx, f.wz, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
            out.add(new ua.zentix.incoming.client.fx.probe.ProbePlumes.Plume(f.seed(), o[0], o[1], o[2], f.wx, f.wz, f.knotsFar, from, to,
                    f.rise.clone(), f.sy.clone(), f.sz.clone(), f.lambda.clone()));
        }
        return out;
    }

    /** Screen priority: the plume's reach over its distance from the eye, a tenth when wholly behind the eye. */
    private double score(Vec3 eye, Vec3 forward) {
        double reach = Math.max(visible, 1), cx = x + 0.5 * wx * reach - eye.x, cy = y - eye.y, cz = z + 0.5 * wz * reach - eye.z;
        double d = Math.sqrt(cx * cx + cy * cy + cz * cz), p = reach / Math.max(d, 1);
        if (cx * forward.x + cy * forward.y + cz * forward.z < -reach) p *= 0.1;
        return p;
    }

    /** The knots at seconds, rebuilt when due and within this frame's builds (a new plume always). False: nothing burned. */
    private boolean knots(double seconds) {
        double u = plume.wind;
        double far = Math.min(visible, u * (seconds - start));
        // a new frame (its grid clock) restarts the builds on both paths: reset only by the rows (the volume on), the fallback froze
        // every plume after eight builds a session (front 6.1 m of 30 at 10 s, Review856FallbackFreezeTest)
        if (seconds != knotFrame) {
            knotFrame = seconds;
            knotBuilds = 0;
        }
        boolean fresh = Double.isNaN(knotsAt);
        if (fresh || seconds - knotsAt >= KNOTS_EVERY && knotBuilds < KNOT_BUILDS) {
            if (!fresh) knotBuilds++;
            if (!(far > 0)) return false;
            knotsBurnt = knots(fuel, u, plume.stability, far, plume.size, path -> blocksAt(seconds - path / u), path -> fireAt(seconds - path / u), rise, sy,
                    sz, lambda);
            knotsFar = far;
            knotsAt = seconds;
        }
        return knotsBurnt && knotsFar > 0;
    }

    /**
     * This plume at seconds as one row: from the source to the path its smoke has travelled since ignition, no farther than the
     * strongest source's visible plume (its knots' length); the near edge where a put-out source's last smoke now is.
     */
    private boolean row(Vec3 eye, double seconds, float[] table, int at) {
        double u = plume.wind;
        if (!knots(seconds)) return false;
        double to = Math.min(knotsFar, Math.min(visible, u * (seconds - start)));
        double from = Double.isNaN(end) ? 0 : u * (seconds - end);
        if (!(to > from)) return false;
        if (Double.isNaN(noise)) noise = noiseSize(plume);
        // the billows ride with the wind: the phase advances by the air's travel, never jumps when the wind changes
        if (!Double.isNaN(phaseAt)) phase = (phase + u * Math.max(seconds - phaseAt, 0) / (4 * noise)) % 1.0;
        phaseAt = seconds;
        // substation oil has no burning cells: its flame is the law's own ({@link #far} draws it), the smoke leaves the law's tip
        double[] o = burn != null ? origin(own, x, y, z, wx, wz, CELL_FLAME, downwind)
                : origin(own, x, y, z, wx, wz, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        return PlumeShape.write(o[0] - eye.x, o[1] - eye.y, o[2] - eye.z, wx, wz, knotsFar, rise, sy, sz, lambda, from, to, noise, phase, table, at);
    }

    /**
     * The plume row's origin for a source at x, y, z (its surface) with its own flame {@code own}, wind toward (wx, wz): the tip of
     * the flame the world draws there, where the smoke leaves it. The law's tip ({@link FirePlume#tipHeight},
     * {@link FirePlume#tipPath}: Heskestad, Thomas tilt), no higher than the drawn flame ({@code drawn}, m: {@link #CELL_FLAME} on
     * burning cells; infinite for a source without cells, whose drawn flame is the law's own) and no farther downwind than that flame leaning flat from the burning cells' edge
     * ({@code reach}, m, past the source). The law's tip alone stood the plume's foot 1.8-2 m over a calm crater whose block fire
     * is 1 m tall: smoke from clear air over the fire. The row's frame, knots and edges run from there.
     */
    static double[] origin(FirePlume own, double x, double y, double z, double wx, double wz, double drawn, double reach) {
        double d = Math.max(drawn, 0), along = Math.min(own.tipPath(), Math.max(reach, 0) + d), up = Math.min(own.tipHeight(), d);
        return new double[] {x + wx * along, y + up, z + wz * along};
    }

    /** The plume's own seed (its place and start). */
    public long seed() {
        return Double.doubleToLongBits(start) * 31 + Double.doubleToLongBits(x) * 17 + Double.doubleToLongBits(z);
    }

    /** Billow size of a plume, m: its spread where its rise ends (presentation: billows the size of the plume's own body). */
    static double noiseSize(FirePlume p) {
        return Math.max(4, Math.sqrt(p.sigmaY(p.finalX) * p.sigmaZ(p.finalX)));
    }

    /**
     * Knots of a plume of {@code fuel} in wind u (m/s) along its path to far ({@link PlumeShape#knotX}): each knot the plume of
     * the source as it was x/u seconds ago ({@code blocks}, {@code fire}: source and fire strength along the path), its rise,
     * σ_y, σ_z (no narrower than the source, sigma0) and extinction per metre of path λ = K_soot·ṁ/u. A knot where nothing burned
     * then takes the nearest burning knot's plume: the smoke's edges are the row's window ({@link PlumeShape}), never a ramp
     * between knots (zero there thinned the smoke ahead of a put-out source's edge and stepped as the edge passed a knot; a
     * pause inside the path is not drawn). False: nothing burned along the whole path.
     */
    public static boolean knots(Fuel fuel, double u, double stability, double far, double sigma0, java.util.function.DoubleUnaryOperator blocks,
                                java.util.function.DoubleUnaryOperator fire, double[] rise, double[] sy, double[] sz, double[] lambda) {
        int n = PlumeShape.KNOTS;
        FirePlume[] plume = new FirePlume[n];
        boolean[] burnt = new boolean[n];
        boolean any = false;
        for (int k = 0; k < n; k++) {
            double x = PlumeShape.knotX(k, far), b = blocks.applyAsDouble(x);
            if (b > 0) {
                plume[k] = fuel.plume(b, fire.applyAsDouble(x), u, stability);
                burnt[k] = any = true;
            }
        }
        if (!any) return false;
        for (int k = 0; k < n; k++) {
            if (plume[k] != null) continue;
            for (int j = 1; j < n && plume[k] == null; j++) {
                if (k - j >= 0 && burnt[k - j]) plume[k] = plume[k - j];
                else if (k + j < n && burnt[k + j]) plume[k] = plume[k + j];
            }
        }
        sigma0 = Math.max(sigma0, 0.25);
        for (int k = 0; k < n; k++) {
            double x = PlumeShape.knotX(k, far);
            FirePlume p = plume[k];
            rise[k] = p.rise(x);
            sy[k] = Math.max(p.sigmaY(x), sigma0);
            sz[k] = Math.max(p.sigmaZ(x), sigma0);
            lambda[k] = CloudModel.SOOT_K * p.sootPerMetre();
        }
        return true;
    }

    /** As {@link #ended(double)} now. */
    public boolean ended() {
        return ended(SmokeGrid.seconds(0));
    }

    /** The smoke of a put-out source has drifted past the farthest a plume reaches. */
    boolean ended(double seconds) {
        return gone || !Double.isNaN(end) && seconds - end > REACH / plume.wind;
    }

    /**
     * Flame lights smoke from below in free volume-light slots (explosion/nuclear balls take the others), most noticeable first
     * (brightness × R²/d²): a visible-flame sphere ({@link FirePlume#flameLight}) of half flame-height radius above source; linear light
     * × exposure, air in w.
     */
    public static void lights(Vec3 eye, double exposure, double air, Matrix4f centres, Matrix4f light) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        Vector4f column = COLUMN;
        double[] weight = WEIGHT;
        for (int i = 0; i < 4; i++) {
            centres.getColumn(i, column);
            weight[i] = column.w > 0 ? Double.MAX_VALUE : 0;
        }
        for (FireSmoke f : all()) {
            double r = 0.5 * f.flame;
            double dx = f.x - eye.x, dy = f.y + r - eye.y, dz = f.z - eye.z;
            double w = BB[3] * r * r / Math.max(dx * dx + dy * dy + dz * dz, r * r);
            int slot = 0;
            for (int i = 1; i < 4; i++) if (weight[i] < weight[slot]) slot = i;
            if (w <= weight[slot]) continue;
            weight[slot] = w;
            centres.setColumn(slot, column.set((float) dx, (float) dy, (float) dz, (float) r));
            light.setColumn(slot, column.set((float) (BB[0] * exposure), (float) (BB[1] * exposure), (float) (BB[2] * exposure), (float) air));
        }
    }

    /** All sources: substation oil and crater fuel. */
    private static Iterable<FireSmoke> all() {
        return () -> java.util.stream.Stream.concat(OIL_FIRES.values().stream(), POOLS.stream()).iterator();
    }

    /** On-screen source fire (share of white; presentation): surrounding flame light no brighter than it (like fuel pools, {@code FarBlasts}). */
    static final double FLAME_ON_SCREEN = 0.8;

    /**
     * Source flame lights surrounding particles, billows and ribbons ({@link FxLights}): a visible-flame sphere
     * ({@link FirePlume#flameLight}) of half flame-height radius above source, with frame eye adaptation. Without it, only the moon
     * would light smoke above a fire at night.
     */
    public static void lights(FarView view, FxLights lights) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        double m = Math.max(BB[0], Math.max(BB[1], BB[2]));
        Vec3 cam = view.camera();
        for (FireSmoke f : all()) {
            if (!Double.isNaN(f.end)) continue;
            double r = 0.5 * f.flame;
            lights.add(f.x - cam.x, f.y + r - cam.y, f.z - cam.z, r, BB[3] * view.exposure(), FLAME_ON_SCREEN,
                    (float) (BB[0] / m), (float) (BB[1] / m), (float) (BB[2] / m));
        }
    }

    /**
     * Fuel-source flame where the world no longer draws it: substation oil has no own fire blocks; Minecraft fire
     * on crater fuel cells fades in fog beyond 0.8 render distance and becomes subpixel, leaving only a gray point 300 m
     * from a 2–3 MW fire at night. Body is a disk of side-view flame area (Heskestad height × source diameter), beyond 0.8
     * render distance (nearer, fire blocks themselves supply flame); light/color match flame light on smoke
     * ({@link FirePlume#FLAME_LUMINANCE}, {@link FirePlume#FLAME_COLOR}, with frame eye adaptation); glare/veil at
     * any distance, like fireballs/plumes ({@link FarSprites#light}). The world draws distant wood fire itself.
     */
    public static void far(FarView view, FarSprites out) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        Vec3 cam = view.camera();
        int c = FirePlume.FLAME_COLOR;
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        for (FireSmoke f : (Iterable<FireSmoke>) () -> java.util.stream.Stream.concat(OIL_FIRES.values().stream(), POOLS.stream()).iterator()) {
            if (!Double.isNaN(f.end) || f.gone) continue;
            if (f.blocks <= 0 || f.flame <= 0) continue;
            // flame from side: Heskestad height (current source strength: fuel uses remaining burning share) × source diameter (oil:
            // all its sources), an equal-area disk at half height
            double area = f.burning == null ? f.blocks * f.fuel.area : f.fuel.area;
            double across = 2 * Math.sqrt(area / Math.PI), radius = Math.sqrt(f.flame * across / Math.PI);
            double dx = f.x - cam.x, dy = f.y + 0.5 * f.flame - cam.y, dz = f.z - cam.z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz), w = view.farShare(d), t = view.air(d, dy);
            // core beyond 0.8 render distance; glare/veil at any distance, like plume and ball
            out.light(dx, dy, dz, radius, FirePlume.FLAME_LUMINANCE * view.exposure() * t, t, view.pixel(), r, g, b, w, 1, FAR_LIGHT);
        }
    }

    private static final double[] FAR_LIGHT = new double[5];

    /**
     * Source light/hot gas on the frame world ({@code HeatPass}): hot gas over each burning source (Heskestad
     * column) and flame light from substation oil/crater fuel: Minecraft fire already lights the world with block light (level
     * 15 fades over ~14 blocks, while 2–3 MW fuel flame lights tens of meters around it at night: without own light the night
     * frame is darker than before, FV check); fuel flame light originates at the centroid of its cells on blocks.
     */
    public static void heat(Vec3 eye, ua.zentix.incoming.client.fx.layer.HeatPass.Frame f, double air) {
        if (OIL_FIRES.isEmpty() && POOLS.isEmpty()) return;
        FirePlume.flameLight(BB);
        for (FireSmoke fire : all()) {
            if (!Double.isNaN(fire.end) || fire.gone) continue;
            double dx = fire.x - eye.x, dy = fire.y - eye.y, dz = fire.z - eye.z;
            f.plume(dx, dy, dz, fire.own, 1);
            double r = 0.5 * fire.flame;
            f.light(dx, dy + r, dz, r, BB[0], BB[1], BB[2], air, r);
        }
    }

    /** For the {@code SCENARIO} line: oil/fuel source strength, flame, rise. */
    public static String describe() {
        FireSmoke first = OIL_FIRES.isEmpty() ? null : OIL_FIRES.values().iterator().next();
        String oil = first == null ? "" : String.format(Locale.ROOT, " oil %d (%.1f MW, flame %.1f, rise %.0f)", OIL_FIRES.size(),
                OIL.watts() / 1e6, first.flame, first.plume.finalRise);
        if (!POOLS.isEmpty()) {
            FireSmoke p = POOLS.get(POOLS.size() - 1);
            oil += String.format(Locale.ROOT, " pools %d (%.1f MW, fire %.1f MW, rise %.0f)", POOLS.size(), p.blocks * p.fuel.watts() / 1e6,
                    p.fire * p.fuel.watts() / 1e6, p.plume.finalRise);
        }
        return oil.isEmpty() ? "fires 0" : "fires" + oil;
    }
}
