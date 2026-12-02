package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

/**
 * Smoke in brief puffs — client cloud source: each puff is a warm billow in one thermal ({@link Thermal}, same MTT law as
 * blast and launch clouds): rises by its own heat, drifts with wind, spreads and fades while optical depth across centre
 * exceeds {@link CloudModel#SEEN}. Draws smoke from things burning or smouldering too briefly and small for a Briggs plume:
 * wisps from surfaces ignited by the nuclear flash (each puff a clump of matter, {@link SmokeGrid.Sink#blob}), and the smoke
 * a moving thing leaves behind it — burning debris, a falling spent booster, a flying clod's dust ({@link #trail}: the puffs
 * in birth order are the nodes of one trail, drawn as a strip through them, {@link SmokeGrid.Sink#strip}).
 * <p>
 * Puff matter is soot (black, {@link CloudModel#SOOT_K}) or light smouldering aerosol: own mass extinction and
 * albedo, enters billow as dust with same extinction ({@link SmokeGrid#dustK}).
 * <p>
 * Thermals of same buoyancy and initial radius (within {@link #BIN}) share one calculation: rise integrates
 * over thousands of steps, while there are hundreds of puffs.
 */
public final class Puffs implements SmokeGrid.Source {
    /** Thermals sharing calculation match buoyancy and radius within this factor (height error ∝ B^¼ — up to 4 %). */
    static final double BIN = Math.sqrt(2);
    /**
     * Thermal cache: air rounded to increments not affecting rise (N — 0.001 s⁻¹, wind — 0.5 m/s), buoyancy and
     * radius to {@link #BIN}; last {@value #CACHED} calculations. Each source has its own air object
     * ({@code FarBlasts.air} by time of day), each calculation thousands of steps: object identity would reset
     * cache on every puff.
     */
    static final int CACHED = 64;
    private static final Map<String, Thermal> CACHE = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Thermal> e) {
            return size() > CACHED;
        }
    };

    private record Puff(double x, double y, double z, double born, double until, Thermal thermal, double soot, double dust,
                        double life, double along) {}

    /**
     * Gas leaving a smouldering or burning thing, m/s: the place along a trail's matter moves by it between puffs besides their
     * distance at birth, so a source standing still (a piece burning on the ground) still lays its smoke as a column, not one
     * spot (est.: flame-tip gas a few m/s).
     */
    static final double CHAIN_FLOW = 2;
    /**
     * Puffs of one trail farther apart than this, m, start a new strip (a source that left tracking and came back elsewhere;
     * est.: the fastest debris, ~60 m/s, over two emission steps of {@code Exhaust.PUFF_S}). Closer ones are one strip at any
     * spacing: lone puffs would read as beads.
     */
    static final double CHAIN_GAP = 12;
    /** The puffs are one trail's nodes ({@link #trail}). */
    private boolean trail;
    /** The newest puff's place along the trail, m, and its birth place and time. */
    private double lastAlong, lastX = Double.NaN, lastY, lastZ, lastBorn;

    private final CloudModel.Air air;
    private final float dustR, dustG, dustB;
    private final long seed;
    private final DoubleUnaryOperator clock;
    private final boolean closeWhenQuiet;
    private final List<Puff> puffs = new ArrayList<>();
    /** No more new puffs (source exhausted or left world). */
    private boolean closed;
    /** Source time of last puff: no new ones beyond {@link #QUIET} exhausts source itself (debris fell or vanished). */
    private double lastFed = Double.NaN;
    static final double QUIET = 1;
    private boolean gone;
    /** Drawn as matter rows ({@link SmokeGrid.Source#matterRows}); the flash's smoke over a nuclear city keeps its puffs. */
    private boolean rows = true;

    /**
     * The puffs are the nodes of one trail of smoke left by a moving thing, drawn as a strip through them in birth order
     * ({@link SmokeGrid.Sink#strip}): its matter per metre of axis is each puff's mass over its share of the polyline, so the
     * trail holds the puffs' matter whole.
     */
    public Puffs trail() {
        trail = true;
        return this;
    }

    /** Keeps this source's puffs while the volume is on (the nuclear flash's smoke, {@link SmokeGrid.Source#matterRows}). */
    public Puffs puffsOnly() {
        rows = false;
        return this;
    }

    @Override
    public boolean matterRows() {
        return rows;
    }

    /**
     * @param air    local air
     * @param albedo smouldering-aerosol screen colour (soot has its own black): albedo from {@link SmokeGrid#dustAlbedo}
     */
    public Puffs(CloudModel.Air air, float albedoR, float albedoG, float albedoB, long seed) {
        this(air, albedoR, albedoG, albedoB, seed, DoubleUnaryOperator.identity(), true);
    }

    /**
     * Source that explicitly calls {@link #close()} when it finishes feeding puffs.
     * @param clock converts grid seconds to source seconds for puff growth and expiry
     */
    public Puffs(CloudModel.Air air, float albedoR, float albedoG, float albedoB, long seed, DoubleUnaryOperator clock) {
        this(air, albedoR, albedoG, albedoB, seed, clock, false);
    }

    private Puffs(CloudModel.Air air, float albedoR, float albedoG, float albedoB, long seed,
                  DoubleUnaryOperator clock, boolean closeWhenQuiet) {
        this.air = air;
        this.dustR = SmokeGrid.dustAlbedo(albedoR);
        this.dustG = SmokeGrid.dustAlbedo(albedoG);
        this.dustB = SmokeGrid.dustAlbedo(albedoB);
        this.seed = seed;
        this.clock = clock;
        this.closeWhenQuiet = closeWhenQuiet;
    }

    /** Thermal from buoyancy of {@code heat}, J, with initial {@code kelvin} temperature and radius at least {@code r0}. */
    static Thermal thermal(CloudModel.Air air, double heat, double kelvin, double r0) {
        long kb = Math.round(Math.log(Math.max(heat, 1)) / Math.log(BIN)), kr = Math.round(Math.log(Math.max(r0, 0.05)) / Math.log(BIN));
        long kt = Math.round(kelvin / 50);
        String key = kb + "/" + kr + "/" + kt + "/" + Math.round(air.n() * 1000) + "/" + Math.round(air.windX() * 2) + "/" + Math.round(air.windZ() * 2)
                + "/" + Math.round(air.shear() * 100) + "/" + air.spread() + "/" + air.site().key();
        return CACHE.computeIfAbsent(key, k -> new Thermal(Thermal.buoyancy(Math.pow(BIN, kb)), CloudModel.G * (1 - CloudModel.T_AIR / Math.max(kt * 50.0, CloudModel.T_AIR + 1)),
                Math.pow(BIN, kr), air));
    }

    /**
     * Puff at (x, y, z) at {@code seconds} on the source clock: {@code heat}, J, gas at {@code kelvin} in sphere at least
     * {@code r0} m; {@code soot}, kg; smouldering {@code aerosol}, kg, with extinction {@code k} m²/kg; visible
     * until at most {@code until} on the same clock (nuclear wave sweeps away wisps), NaN — no deadline.
     */
    public void add(double x, double y, double z, double seconds, double heat, double kelvin, double r0, double soot, double aerosol, double k,
                    double until) {
        if (closed || gone) return;
        lastFed = seconds;
        Thermal th = thermal(air, heat, kelvin, r0);
        double dust = aerosol * k / SmokeGrid.dustK(dustR, dustG, dustB);
        double life = life(th, soot, dust);
        if (life <= 0) return;
        double along = Double.isNaN(lastX) ? 0
                : lastAlong + Math.sqrt((x - lastX) * (x - lastX) + (y - lastY) * (y - lastY) + (z - lastZ) * (z - lastZ))
                + CHAIN_FLOW * Math.max(0, seconds - lastBorn);
        lastAlong = along;
        lastX = x;
        lastY = y;
        lastZ = z;
        lastBorn = seconds;
        puffs.add(new Puff(x, y, z, seconds, until, th, soot, dust, life, along));
    }

    /** Puff visible duration, s: while centre-crossing optical depth exceeds threshold ({@link CloudModel#SEEN}). */
    private double life(Thermal th, double soot, double dust) {
        double ext = CloudModel.SOOT_K * soot + SmokeGrid.dustK(dustR, dustG, dustB) * dust;
        if (tau(th, ext, 0) < CloudModel.SEEN) return 0;
        double lo = 0, hi = CloudModel.LIFE_MAX;
        if (tau(th, ext, hi) >= CloudModel.SEEN) return hi;
        for (int i = 0; i < 30; i++) {
            double mid = 0.5 * (lo + hi);
            if (tau(th, ext, mid) >= CloudModel.SEEN) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    private static double tau(Thermal th, double ext, double t) {
        return ext / (2 * Math.PI * th.sigmaH(t) * th.sigmaV(t));
    }

    /** No new puffs: source leaves after existing puffs fade. */
    public void close() {
        closed = true;
    }

    /** World change, rewind: smoke vanishes immediately. */
    public void end() {
        gone = true;
        puffs.clear();
    }

    /** Live puffs. */
    public int size() {
        return puffs.size();
    }

    @Override
    public boolean emit(double seconds, SmokeGrid.Sink out) {
        if (gone) return false;
        double now = clock.applyAsDouble(seconds);
        if (closeWhenQuiet && now - lastFed > QUIET) closed = true;
        puffs.removeIf(p -> now - p.born >= p.life || !Double.isNaN(p.until) && now >= p.until);
        if (trail) {
            strips(now, out);
            return !puffs.isEmpty() || !closed;
        }
        for (Puff p : puffs) {
            double t = Math.max(0, now - p.born);
            Thermal th = p.thermal;
            double fade = fade(p, t);
            out.blob(p.x + th.driftX(t), p.y + th.height(t), p.z + th.driftZ(t), th.sigmaH(t), th.sigmaV(t), p.soot * fade, p.dust * fade, 0,
                    dustR, dustG, dustB, th.kelvin(t), th.rise(t));
        }
        return !puffs.isEmpty() || !closed;
    }

    /** A puff still dense at the lifetime limit fades over the final tenth of its life (like a blast cloud). */
    private static double fade(Puff p, double t) {
        return p.life < CloudModel.LIFE_MAX ? 1 : Math.min(1, (p.life - t) / (0.1 * p.life));
    }

    /** Each live puff's place now: x, y, z, σh, σv, soot, dust ({@link #strips}). */
    private double[] at = new double[7 * 16];

    /**
     * The trail as strip pieces between neighbouring puffs ({@link #trail}): each end its puff's centre and section, its matter
     * per metre of axis its mass over half the distance to each neighbour (a strip's end at its only neighbour: that distance); a
     * puff with no neighbour within {@link #CHAIN_GAP} is a short upright strip two σ long holding its mass.
     */
    private void strips(double now, SmokeGrid.Sink out) {
        int n = puffs.size();
        if (at.length < 7 * n) at = new double[7 * Math.max(n, 2 * at.length / 7)];
        for (int i = 0; i < n; i++) {
            Puff p = puffs.get(i);
            double t = Math.max(0, now - p.born), fade = fade(p, t);
            Thermal th = p.thermal;
            int o = 7 * i;
            at[o] = p.x + th.driftX(t);
            at[o + 1] = p.y + th.height(t);
            at[o + 2] = p.z + th.driftZ(t);
            at[o + 3] = th.sigmaH(t);
            at[o + 4] = th.sigmaV(t);
            at[o + 5] = p.soot * fade;
            at[o + 6] = p.dust * fade;
        }
        for (int i = 0; i < n; i++) {
            boolean prev = i > 0 && joined(i - 1, i), next = i + 1 < n && joined(i, i + 1);
            out.slot(i);
            if (next) {
                Puff p = puffs.get(i), q = puffs.get(i + 1);
                int a = 7 * i, b = 7 * (i + 1);
                double la = share(i, prev, next), lb = share(i + 1, true, i + 2 < n && joined(i + 1, i + 2));
                out.strip(at[a], at[a + 1], at[a + 2], at[a + 3], at[a + 4], at[a + 5] / la, at[a + 6] / la, at[b], at[b + 1], at[b + 2],
                        at[b + 3], at[b + 4], at[b + 5] / lb, at[b + 6] / lb, dustR, dustG, dustB, CloudModel.T_AIR_K, 0, p.along, q.along,
                        now - p.born, now - q.born);
            } else if (!prev) {
                Puff p = puffs.get(i);
                int a = 7 * i;
                double sg = Math.sqrt(at[a + 3] * at[a + 4]), len = 2 * sg;
                out.strip(at[a], at[a + 1] - sg, at[a + 2], at[a + 3], at[a + 4], at[a + 5] / len, at[a + 6] / len, at[a], at[a + 1] + sg, at[a + 2],
                        at[a + 3], at[a + 4], at[a + 5] / len, at[a + 6] / len, dustR, dustG, dustB, CloudModel.T_AIR_K, 0, p.along - sg, p.along + sg,
                        now - p.born, now - p.born);
            }
        }
    }

    /**
     * Length of the trail's axis puff i stands for, m: half the distance to each joined neighbour (at least a millimetre). The
     * pieces' matter is linear between their ends, so each end holds half of each piece it bounds, and the trail its puffs' mass.
     */
    private double share(int i, boolean prev, boolean next) {
        double s = (prev ? gap(i - 1, i) : 0) + (next ? gap(i, i + 1) : 0);
        return Math.max(0.5 * s, 1e-3);
    }

    private double gap(int i, int j) {
        int a = 7 * i, b = 7 * j;
        double dx = at[b] - at[a], dy = at[b + 1] - at[a + 1], dz = at[b + 2] - at[a + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Puffs i and j are one strip: closer than {@link #CHAIN_GAP} or their own spread. */
    private boolean joined(int i, int j) {
        return gap(i, j) <= Math.max(3 * (Math.sqrt(at[7 * i + 3] * at[7 * i + 4]) + Math.sqrt(at[7 * j + 3] * at[7 * j + 4])), CHAIN_GAP);
    }

    @Override
    public boolean ended() {
        return gone || closed && puffs.isEmpty();
    }

    @Override
    public long seed() {
        return seed;
    }

    /** Billow frame from youngest puff's growth (old billows already large, their frame barely changes). */
    @Override
    public double puffGrowth(double seconds) {
        if (puffs.isEmpty()) return 2;
        Puff p = puffs.getLast();
        Thermal th = p.thermal;
        return th.sigmaH(Math.max(0, clock.applyAsDouble(seconds) - p.born)) / Math.max(th.sigmaH(0), 1e-6);
    }
}
