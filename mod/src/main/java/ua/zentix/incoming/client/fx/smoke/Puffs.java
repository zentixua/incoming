package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.layer.RibbonNoise;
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
                        double life, double along, int chain, int id) {}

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
    /** The puffs are trails' nodes ({@link #trail}). */
    private boolean trail;
    /** Per trail of this source ({@link #add(int, double, double, double, double, double, double, double, double, double, double, double)}): its newest puff's place along the trail, m, birth place and time. */
    private final java.util.Map<Integer, double[]> chains = new java.util.HashMap<>();
    /** The next puff's identity (its pieces' {@link SmokeGrid.Sink#slot}: stable while older puffs leave). */
    private int nextId;
    /**
     * presentation: a trail puff's matter fades out over this last share of its life (the expiry of a node of a dense strip
     * otherwise cut its end by a visible step, up to opacity 0.95 at the top of a smoking piece lying still).
     */
    static final double END_FADE = 0.3;
    /**
     * Live puffs of every trail source together, most (as the particle group {@code FxBudget.DEBRIS} that held their smoke
     * tails): each live pair is a ribbon piece the frame holds and plans, so a raid's burning drops, clods and boosters would
     * otherwise lay tens of thousands (34 000 pieces, 35 ms of client thread at 100 strikes). A full count refuses new puffs,
     * as a full particle group does.
     */
    static final int TRAIL_PUFFS = 2560;
    private static int trailPuffs, generation;
    /** The trail count's generation this source counts in ({@link #forgetTrails}). */
    private final int counted = generation;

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
    /** Source time of the first draw: the quiet interval of a source never fed counts from it. */
    private double firstDrawn = Double.NaN;
    static final double QUIET = 1;
    private boolean gone;
    /** Each puff is its own capsule of the matter rows ({@link SmokeGrid.Source#scattered}): the flash's wisps over a nuclear city. */
    private boolean scattered;

    /**
     * The puffs are the nodes of one trail of smoke left by a moving thing, drawn as a strip through them in birth order
     * ({@link SmokeGrid.Sink#strip}): its matter per metre of axis is each puff's mass over its share of the polyline, so the
     * trail holds the puffs' matter whole.
     */
    public Puffs trail() {
        trail = true;
        return this;
    }

    /** Live puffs of all trail sources ({@link #TRAIL_PUFFS}). */
    public static int trailPuffs() {
        return trailPuffs;
    }

    /** World change, replay seek: every trail source is gone, its puffs no longer count. */
    public static void forgetTrails() {
        trailPuffs = 0;
        generation++;
    }

    /** A world change or replay seek has cleared the grid since this source was made ({@link #forgetTrails}): it is drawn no more. */
    public boolean forgotten() {
        return counted != generation;
    }

    private void counted(int delta) {
        if (trail && counted == generation) trailPuffs = Math.max(0, trailPuffs + delta);
    }

    /** The puffs lie far apart, each its own capsule ({@link SmokeGrid.Source#scattered}): the nuclear flash's smoke over a city. */
    public Puffs spread() {
        scattered = true;
        return this;
    }

    @Override
    public boolean scattered() {
        return scattered;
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
        add(0, x, y, z, seconds, heat, kelvin, r0, soot, aerosol, k, until);
    }

    /** {@link #add} as the next node of trail {@code chain} of this source (a strike's burning drops: one trail each). */
    public void add(int chain, double x, double y, double z, double seconds, double heat, double kelvin, double r0, double soot, double aerosol,
                    double k, double until) {
        if (closed || gone) return;
        lastFed = seconds;
        if (trail && trailPuffs >= TRAIL_PUFFS) return;
        Thermal th = thermal(air, heat, kelvin, r0);
        double dust = aerosol * k / SmokeGrid.dustK(dustR, dustG, dustB);
        double life = life(th, soot, dust);
        if (life <= 0) return;
        double[] last = chains.get(chain);
        double along = last == null ? 0
                : last[0] + Math.sqrt((x - last[1]) * (x - last[1]) + (y - last[2]) * (y - last[2]) + (z - last[3]) * (z - last[3]))
                + CHAIN_FLOW * Math.max(0, seconds - last[4]);
        chains.put(chain, new double[]{along, x, y, z, seconds});
        puffs.add(new Puff(x, y, z, seconds, until, th, soot, dust, life, along, chain, nextId++));
        counted(1);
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
        counted(-puffs.size());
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
        if (closeWhenQuiet) {
            // a source never fed (its thing stopped or vanished before its first puff) ends a quiet interval after it was first drawn
            if (Double.isNaN(lastFed) && Double.isNaN(firstDrawn)) firstDrawn = now;
            if (now - (Double.isNaN(lastFed) ? firstDrawn : lastFed) > QUIET) closed = true;
        }
        int was = puffs.size();
        puffs.removeIf(p -> now - p.born >= p.life || !Double.isNaN(p.until) && now >= p.until);
        counted(puffs.size() - was);
        if (trail) {
            strips(now, out);
            return !puffs.isEmpty() || !closed;
        }
        for (Puff p : puffs) {
            double t = Math.max(0, now - p.born);
            Thermal th = p.thermal;
            double fade = fade(p, t);
            // its own identity: the replay's rates and a scattered source's parts follow each puff, not the emission order
            if (scattered) out.part();
            out.slot(p.id());
            out.blob(p.x + th.driftX(t), p.y + th.height(t), p.z + th.driftZ(t), th.sigmaH(t), th.sigmaV(t), p.soot * fade, p.dust * fade, 0,
                    dustR, dustG, dustB, th.kelvin(t), th.rise(t));
        }
        return !puffs.isEmpty() || !closed;
    }

    /** A puff still dense at the lifetime limit fades over the final tenth of its life (like a blast cloud). */
    private static double fade(Puff p, double t) {
        return p.life < CloudModel.LIFE_MAX ? 1 : Math.min(1, (p.life - t) / (0.1 * p.life));
    }

    /** A trail puff's matter share at age t: {@link #fade}, and its last {@link #END_FADE} of life fading to nothing. */
    private static double trailFade(Puff p, double t) {
        double x = Math.clamp((p.life - t) / (END_FADE * p.life), 0, 1);
        return fade(p, t) * x * x * (3 - 2 * x);
    }

    /**
     * Each live puff's place now: x, y, z, σh, σv, soot, dust ({@link #strips}); the joined puff after it and before it in its trail
     * (−1: none, the run ends there).
     */
    private double[] at = new double[7 * 16];
    private int[] ahead = new int[16], behind = new int[16];
    /** Each trail's newest puff so far ({@link #strips}): chain ids and puff indices, open addressing without boxing. */
    private int[] tailChain = new int[32], tailPuff = new int[32];
    /** A run end's direction ({@link #unit}). */
    private final double[] unit = new double[3];

    /**
     * Each trail as strip pieces between neighbouring puffs ({@link #trail}): each node its puff's centre and section, its matter
     * per metre of axis its mass over its share of the axis. A run of joined puffs ends beyond its end nodes as a tube ends, its
     * matter falling along it as across it ({@link #cap}; a straight cut across a dense strip read as a hard flat end); an end
     * node's share is half its piece and the matter its end holds, a lone puff's two ends (upright). The pieces are linear between
     * their ends, so each node holds half of each piece and end it bounds, and the trail its puffs' mass.
     */
    private void strips(double now, SmokeGrid.Sink out) {
        int n = puffs.size();
        if (ahead.length < n) {
            at = new double[7 * 2 * n];
            ahead = new int[2 * n];
            behind = new int[2 * n];
        }
        int slots = Integer.highestOneBit(Math.max(4 * n, 16));
        if (tailChain.length < slots) {
            tailChain = new int[slots];
            tailPuff = new int[slots];
        }
        java.util.Arrays.fill(tailPuff, 0, slots, -1);
        for (int i = n - 1; i >= 0; i--) {
            Puff p = puffs.get(i);
            double t = Math.max(0, now - p.born), fade = trailFade(p, t);
            Thermal th = p.thermal;
            int o = 7 * i;
            at[o] = p.x + th.driftX(t);
            at[o + 1] = p.y + th.height(t);
            at[o + 2] = p.z + th.driftZ(t);
            at[o + 3] = th.sigmaH(t);
            at[o + 4] = th.sigmaV(t);
            at[o + 5] = p.soot * fade;
            at[o + 6] = p.dust * fade;
            int h = (p.chain * 0x9E3779B9 >>> 8) & (slots - 1);
            while (tailPuff[h] >= 0 && tailChain[h] != p.chain) h = (h + 1) & (slots - 1);
            ahead[i] = tailPuff[h];
            tailChain[h] = p.chain;
            tailPuff[h] = i;
            behind[i] = -1;
        }
        for (int i = 0; i < n; i++) {
            if (ahead[i] < 0) continue;
            if (joined(i, ahead[i])) behind[ahead[i]] = i;
            else ahead[i] = -1;
        }
        keepNodes(n);
        for (int i = 0; i < n; i++) {
            if (!keep[i]) continue;
            Puff p = puffs.get(i);
            int j = ahead[i];
            // each node lays at most two ends of END_PIECES pieces and one piece on: its own identities, never the next node's
            out.slot((2 * RibbonNoise.END_PIECES + 1) * p.id());
            double sg = sigma(i);
            double share = share(i);
            if (behind[i] < 0 && j < 0) {
                // a lone puff: two upright ends through its centre
                double l = at[7 * i + 5] / share, d = at[7 * i + 6] / share;
                cap(out, p, i, 0, 1, 0, sg, l, d, now, true);
                cap(out, p, i, 0, 1, 0, sg, l, d, now, false);
                continue;
            }
            double soot = at[7 * i + 5] / share, dust = at[7 * i + 6] / share;
            if (behind[i] < 0) {
                // the run's old end: a cap back along its first piece
                double[] u = unit(i, j);
                cap(out, p, i, u[0], u[1], u[2], sg, soot, dust, now, true);
            }
            if (j >= 0) {
                Puff q = puffs.get(j);
                int a = 7 * i, b = 7 * j;
                double lb = share(j);
                out.strip(at[a], at[a + 1], at[a + 2], at[a + 3], at[a + 4], soot, dust, at[b], at[b + 1], at[b + 2], at[b + 3], at[b + 4],
                        at[b + 5] / lb, at[b + 6] / lb, dustR, dustG, dustB, CloudModel.T_AIR_K, 0, p.along, q.along, now - p.born, now - q.born);
            } else {
                // the run's new end: a cap on along its last piece
                double[] u = unit(behind[i], i);
                cap(out, p, i, u[0], u[1], u[2], sg, soot, dust, now, false);
            }
        }
    }

    /** Nodes a run keeps ({@link #keepNodes}), and each node's run's last kept node before it. */
    private boolean[] keep = new boolean[16];
    private int[] kept = new int[16];

    /**
     * The nodes each run draws: its ends and every puff whose place along the trail crosses a line of a fixed grid of the trail's
     * visible width there ({@link #PIECE_WIDTHS} σ, to the power of two below: the grid never slides, and halves its pieces only as
     * the trail doubles). A piece shorter than its own width is a sliver across the trail, and the slivers of puffs piled metres
     * apart (a burning piece lying still, a slow fall) fanned out from one point. A dropped puff's matter goes to the next kept node
     * of its run, so the trail keeps all its puffs' mass; {@link #ahead} and {@link #behind} then link kept nodes.
     */
    private void keepNodes(int n) {
        if (keep.length < n) {
            keep = new boolean[ahead.length];
            kept = new int[ahead.length];
        }
        for (int i = 0; i < n; i++) {
            int b = behind[i];
            boolean crosses = false;
            if (b >= 0) {
                double step = Math.scalb(1.0, Math.getExponent(Math.max(PIECE_WIDTHS * sigma(i), 1e-3)));
                // and as far in space from the run's last kept node: stalled thermals pile up within centimetres while their place
                // along the matter runs on (a burning piece lying still)
                int last = keep[b] ? b : kept[b];
                crosses = Math.floor(puffs.get(i).along() / step) != Math.floor(puffs.get(b).along() / step)
                        && gap(last, i) >= 0.5 * PIECE_WIDTHS * sigma(i);
            }
            keep[i] = b < 0 || ahead[i] < 0 || crosses;
            kept[i] = b < 0 ? i : keep[b] ? b : kept[b];
        }
        // matter of dropped puffs onto the next kept node; kept links backward (birth order: a run's earlier puff has the lower index)
        for (int i = 0; i < n; i++) {
            int b = behind[i];
            if (b < 0 || keep[b]) continue;
            at[7 * i + 5] += at[7 * b + 5];
            at[7 * i + 6] += at[7 * b + 6];
            behind[i] = behind[b];
        }
        for (int i = n - 1; i >= 0; i--) {
            int a = ahead[i];
            if (a >= 0 && !keep[a]) ahead[i] = ahead[a];
        }
    }

    /** A drawn piece is at least about this many σ of its trail long ({@link #keepNodes}, as {@code FarFlightView.PIECE_WIDTHS}). */
    static final double PIECE_WIDTHS = 4;

    /**
     * A run's end from node i along its direction (ux, uy, uz), as a tube's end ({@link RibbonNoise#END_PIECES}: its matter falls
     * along it as across it, out to the strip's edge): {@code back} — before the node (outer end first), else after it.
     */
    private void cap(SmokeGrid.Sink out, Puff p, int i, double ux, double uy, double uz, double sg, double soot, double dust, double now,
                     boolean back) {
        int o = 7 * i, n = RibbonNoise.END_PIECES;
        double tau = endTau(i), age = now - p.born, sign = back ? -1 : 1;
        for (int m = 1; m <= n; m++) {
            int ka = back ? n - m + 1 : m - 1, kb = back ? n - m : m;
            double xa = sign * RibbonNoise.endAt(ka, tau) * sg, xb = sign * RibbonNoise.endAt(kb, tau) * sg;
            double fa = RibbonNoise.endShare(ka, tau), fb = RibbonNoise.endShare(kb, tau);
            out.strip(at[o] + xa * ux, at[o + 1] + xa * uy, at[o + 2] + xa * uz, at[o + 3], at[o + 4], soot * fa, dust * fa, at[o] + xb * ux,
                    at[o + 1] + xb * uy, at[o + 2] + xb * uz, at[o + 3], at[o + 4], soot * fb, dust * fb, dustR, dustG, dustB, CloudModel.T_AIR_K, 0,
                    p.along + xa, p.along + xb, age, age);
        }
    }

    /**
     * Centre depth across of a run's end node i, from its matter over the share of axis it stands for with its ends as drawn
     * ({@link RibbonNoise#endMatter}, which itself follows the depth: two steps from the Gaussian's √(π/2)σ settle it within 0.1 %):
     * sets the length and profile of its ends ({@link #cap}) at the depth {@link #share} gives the node, so each end node lies where
     * the drawn depth falls to its {@code RibbonNoise} depth.
     */
    private double endTau(int i) {
        int o = 7 * i, ends = (behind[i] < 0 ? 1 : 0) + (ahead[i] < 0 ? 1 : 0);
        double k = SmokeGrid.dustK(dustR, dustG, dustB);
        double perShare = (CloudModel.SOOT_K * at[o + 5] + k * at[o + 6]) / Math.sqrt(2 * Math.PI * at[o + 3] * at[o + 4]);
        double tau = perShare / Math.max(inner(i) + sigma(i) * HALF_PI_ROOT * ends, 1e-3);
        if (ends == 0) return tau;
        for (int n = 0; n < 2; n++) tau = perShare / Math.max(inner(i) + sigma(i) * RibbonNoise.endMatter(tau) * ends, 1e-3);
        return tau;
    }

    private static final double HALF_PI_ROOT = Math.sqrt(Math.PI / 2);

    private double sigma(int i) {
        return Math.sqrt(at[7 * i + 3] * at[7 * i + 4]);
    }

    /** Unit direction from puff i to puff j (upright if they coincide). */
    private double[] unit(int i, int j) {
        double dx = at[7 * j] - at[7 * i], dy = at[7 * j + 1] - at[7 * i + 1], dz = at[7 * j + 2] - at[7 * i + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > 1e-9) {
            unit[0] = dx / d; unit[1] = dy / d; unit[2] = dz / d;
        } else {
            unit[0] = 0; unit[1] = 1; unit[2] = 0;
        }
        return unit;
    }

    /**
     * Length of the trail's axis puff i stands for, m: half the distance to each joined neighbour and, at a run's end, the matter its
     * end holds as drawn ({@link RibbonNoise#endMatter}, about √(π/2)σ; at least a millimetre).
     */
    private double share(int i) {
        int ends = (behind[i] < 0 ? 1 : 0) + (ahead[i] < 0 ? 1 : 0);
        return Math.max(inner(i) + (ends > 0 ? sigma(i) * RibbonNoise.endMatter(endTau(i)) * ends : 0), 1e-3);
    }

    /** Half the distance to each joined neighbour of node i, m. */
    private double inner(int i) {
        int b = behind[i], a = ahead[i];
        return 0.5 * ((b >= 0 ? gap(b, i) : 0) + (a >= 0 ? gap(i, a) : 0));
    }

    private double gap(int i, int j) {
        int a = 7 * i, b = 7 * j;
        double dx = at[b] - at[a], dy = at[b + 1] - at[a + 1], dz = at[b + 2] - at[a + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Puffs i and j are one strip: closer than {@link #CHAIN_GAP} or their own spread. */
    private boolean joined(int i, int j) {
        return gap(i, j) <= Math.max(3 * (sigma(i) + sigma(j)), CHAIN_GAP);
    }

    @Override
    public boolean ended() {
        return gone || closed && puffs.isEmpty();
    }

    @Override
    public long seed() {
        return seed;
    }
}
