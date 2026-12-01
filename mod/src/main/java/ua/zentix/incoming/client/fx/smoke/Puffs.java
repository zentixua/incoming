package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

/**
 * Smoke in brief puffs — client cloud source (drawn by baked effects-layer billows, {@code far/SmokePuffs}): each
 * puff is a warm billow in one thermal ({@link Thermal}, same MTT law as blast and launch clouds): rises by
 * its own heat, drifts with wind, spreads and fades while optical depth across centre exceeds
 * {@link CloudModel#SEEN}. Draws smoke from things burning or smouldering too briefly and small for a Briggs
 * plume: flying burning debris (a puff for each path segment), wisps from surfaces ignited by nuclear flash.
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
     * Place along a chain per second between puffs, m, besides their distance at birth: the noise coordinate of a source that
     * stands still (burning debris on the ground puffs at one place; presentation, est.: gas leaves a flame tip at ~2 m/s).
     */
    static final double CHAIN_FLOW = 2;
    /** Shares of a puff's life where its strip starts to break up and where it is half-empty clumps ({@code RibbonNoise.sparse}, est.). */
    static final double SPARSE_FROM = 0.2, SPARSE_TO = 0.8;
    /** Technique "ribbon": the chain's pieces are noisy strips ({@link #ribbon}). */
    private boolean ribbon;
    /** The newest puff's place along the chain, m, and its birth place and time. */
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
    /** Flipbook technique: the puffs are drawn as one chain of tube pieces ({@link #chain()}). */
    private boolean chain;
    private double[] at = new double[0];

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

    /**
     * Technique "ribbon": the {@link #chain} drawn as noisy strips ({@link SmokeGrid.Sink#strip}), each end with its puff's place
     * along the chain, age and sparseness.
     */
    public Puffs ribbon() {
        chain = true;
        ribbon = true;
        return this;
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
                : lastAlong + Math.sqrt((x - lastX) * (x - lastX) + (y - lastY) * (y - lastY) + (z - lastZ) * (z - lastZ)) + CHAIN_FLOW * Math.max(0, seconds - lastBorn);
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
        if (chain) {
            emitChain(now, out);
            return !puffs.isEmpty() || !closed;
        }
        for (Puff p : puffs) {
            double t = Math.max(0, now - p.born);
            Thermal th = p.thermal;
            // puff still dense at lifetime limit fades over final tenth of life (like blast cloud)
            double fade = p.life < CloudModel.LIFE_MAX ? 1 : Math.min(1, (p.life - t) / (0.1 * p.life));
            out.blob(p.x + th.driftX(t), p.y + th.height(t), p.z + th.driftZ(t), th.sigmaH(t), th.sigmaV(t), p.soot * fade, p.dust * fade, 0,
                    dustR, dustG, dustB, th.kelvin(t), th.rise(t));
        }
        return !puffs.isEmpty() || !closed;
    }

    /**
     * Draw the puffs as a chain ({@code far/FlipbookTubes}, the flipbook technique): the trail of a flying burning piece is one
     * smoke tube through its puffs in the order of birth, not a row of billows. Each puff's matter lies along its share of the
     * chain (half the gaps to its neighbours, at least its σ), so the matter is the puffs'; a gap wider than three σ of both
     * ends breaks the chain, and a puff alone is a vertical piece ±σ.
     */
    public Puffs chain() {
        chain = true;
        return this;
    }

    /** Chain pieces never scroll: the trail is laid in the world. */
    @Override
    public boolean flows() {
        return !chain;
    }

    private void emitChain(double now, SmokeGrid.Sink out) {
        int n = puffs.size();
        if (at.length < 7 * n) at = new double[7 * n + 28];
        for (int i = 0; i < n; i++) {
            Puff p = puffs.get(i);
            double t = Math.max(0, now - p.born);
            Thermal th = p.thermal;
            double fade = p.life < CloudModel.LIFE_MAX ? 1 : Math.min(1, (p.life - t) / (0.1 * p.life));
            int o = 7 * i;
            at[o] = p.x + th.driftX(t);
            at[o + 1] = p.y + th.height(t);
            at[o + 2] = p.z + th.driftZ(t);
            at[o + 3] = Math.sqrt(th.sigmaH(t) * th.sigmaV(t));
            at[o + 4] = p.soot * fade;
            at[o + 5] = p.dust * fade;
        }
        // each puff's share of the chain's length
        for (int i = 0; i < n; i++) {
            int o = 7 * i;
            double gaps = 0;
            if (i > 0 && joined(i - 1, i)) gaps += gap(i - 1, i);
            if (i + 1 < n && joined(i, i + 1)) gaps += gap(i, i + 1);
            at[o + 6] = Math.max(gaps / 2, at[o + 3]);
        }
        for (int i = 0; i < n; i++) {
            int o = 7 * i;
            boolean next = i + 1 < n && joined(i, i + 1), prev = i > 0 && joined(i - 1, i);
            out.slot(i);
            if (next) {
                int q = o + 7;
                if (ribbon) {
                    Puff p = puffs.get(i), r = puffs.get(i + 1);
                    out.strip(at[o], at[o + 1], at[o + 2], at[o + 3], at[o + 3], at[o + 4] / at[o + 6], at[o + 5] / at[o + 6], at[q], at[q + 1], at[q + 2],
                            at[q + 3], at[q + 3], at[q + 4] / at[q + 6], at[q + 5] / at[q + 6], dustR, dustG, dustB, CloudModel.T_AIR, 0, at[o + 3],
                            p.along, r.along, now - p.born, now - r.born, sparse(p, now), sparse(r, now));
                } else
                    out.tube(at[o], at[o + 1], at[o + 2], at[o + 3], at[o + 3], at[o + 4] / at[o + 6], at[o + 5] / at[o + 6], at[q], at[q + 1], at[q + 2],
                            at[q + 3], at[q + 3], at[q + 4] / at[q + 6], at[q + 5] / at[q + 6], dustR, dustG, dustB, CloudModel.T_AIR, 0, at[o + 3]);
            } else if (!prev) {
                double sg = at[o + 3], len = 2 * sg;
                if (ribbon) {
                    Puff p = puffs.get(i);
                    out.strip(at[o], at[o + 1] - sg, at[o + 2], sg, sg, at[o + 4] / len, at[o + 5] / len, at[o], at[o + 1] + sg, at[o + 2], sg, sg,
                            at[o + 4] / len, at[o + 5] / len, dustR, dustG, dustB, CloudModel.T_AIR, 0, sg, p.along - sg, p.along + sg, now - p.born,
                            now - p.born, sparse(p, now), sparse(p, now));
                } else
                    out.tube(at[o], at[o + 1] - sg, at[o + 2], sg, sg, at[o + 4] / len, at[o + 5] / len, at[o], at[o + 1] + sg, at[o + 2], sg, sg,
                            at[o + 4] / len, at[o + 5] / len, dustR, dustG, dustB, CloudModel.T_AIR, 0, sg);
            }
        }
    }

    /** How far a puff's strip has broken up ({@code RibbonNoise.sparse}). */
    private static double sparse(Puff p, double now) {
        return ua.zentix.incoming.client.fx.layer.RibbonNoise.sparse(Math.max(0, now - p.born) / p.life, SPARSE_FROM, SPARSE_TO);
    }

    private double gap(int i, int j) {
        int a = 7 * i, b = 7 * j;
        double dx = at[b] - at[a], dy = at[b + 1] - at[a + 1], dz = at[b + 2] - at[a + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private boolean joined(int i, int j) {
        // a strip joins a fast piece's puffs (tens of m/s: metres apart at one a tenth of a second) and breaks only where the
        // piece left tracking and came back elsewhere ({@link #RIBBON_GAP}); lone puffs would read as beads along it
        return gap(i, j) <= Math.max(3 * (at[7 * i + 3] + at[7 * j + 3]), ribbon ? RIBBON_GAP : 0);
    }

    /**
     * Technique "ribbon": puffs of one chain this far apart, m, still form one strip (est.: the fastest debris, ~60 m/s, over two
     * fire steps of {@code Exhaust.PUFF_S}).
     */
    static final double RIBBON_GAP = 12;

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
