package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.blast.law.Thermal;
import ua.zentix.base.api.SiteAir;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Smoke a moving thing leaves behind it: burning debris, a falling spent booster, a flying clod's dust. Each puff is a warm billow in
 * one thermal ({@link Thermal}, the MTT law): it rises by its own heat, drifts with the wind, spreads and fades while the optical
 * depth across its centre exceeds {@link CloudModel#SEEN}. The puffs of a chain in birth order are the nodes of one trail, drawn as
 * a strip through them ({@link ThinSmoke}): its matter per metre of axis is each puff's mass over its share of the polyline, so the
 * trail holds the puffs' matter whole. These trails are thinner than the matter engine's cells.
 * <p>
 * Puff matter is soot (black, {@link CloudModel#SOOT_K}) or light smouldering aerosol: own mass extinction and
 * albedo, enters billow as dust with same extinction ({@link SmokeOptics#dustK}).
 * <p>
 * Thermals of same buoyancy and initial radius (within {@link #BIN}) share one calculation: rise integrates
 * over thousands of steps, while there are hundreds of puffs.
 */
public final class Puffs implements ThinSmoke.Source {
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
                        double life, double along, int chain) {}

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
    /** Per trail of this source ({@link #add(int, double, double, double, double, double, double, double, double, double, double, double)}): its newest puff's place along the trail, m, birth place and time. */
    private final java.util.Map<Integer, double[]> chains = new java.util.HashMap<>();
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

    private final SiteAir air;
    /** Where the thing that sheds this trail is drawn now, null: it sheds no more ({@link #from}). */
    private java.util.function.Supplier<double[]> thing = () -> null;
    /** A puff's matter comes in over this many seconds from its birth ({@link #rising}); 0: at once. */
    private double rise;
    private final float dustR, dustG, dustB;
    private final long seed;
    private final List<Puff> puffs = new ArrayList<>();
    /** No more new puffs (source exhausted or left world). */
    private boolean closed;
    /** Source time of last puff: no new ones beyond {@link #QUIET} exhausts source itself (debris fell or vanished). */
    private double lastFed = Double.NaN;
    /** Source time of the first draw: the quiet interval of a source never fed counts from it. */
    private double firstDrawn = Double.NaN;
    static final double QUIET = 1;
    private boolean gone;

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
        if (counted == generation) trailPuffs = Math.max(0, trailPuffs + delta);
    }

    /**
     * @param air    local air
     * @param albedo smouldering-aerosol screen colour (soot has its own black): albedo from {@link SmokeOptics#dustAlbedo}
     */
    public Puffs(SiteAir air, float albedoR, float albedoG, float albedoB, long seed) {
        this.air = air;
        this.dustR = SmokeOptics.dustAlbedo(albedoR);
        this.dustG = SmokeOptics.dustAlbedo(albedoG);
        this.dustB = SmokeOptics.dustAlbedo(albedoB);
        this.seed = seed;
    }

    /**
     * The smoke of each puff comes in over {@code seconds}: a trail then grows out of the thing that sheds it, thinning toward it. A puff
     * whole from its birth stands as a dense ball until the next one, and the trail behind it lengthens by whole bars.
     */
    public Puffs rising(double seconds) {
        rise = seconds;
        return this;
    }

    /**
     * Trail 0 reaches the thing that sheds it, wherever the frame draws it ({@code x, y, z}, or null: it sheds no more), thinning to nothing there. Without it the trail's
     * end stood still between two puffs and jumped with each. Its puffs come in ({@link #rising}).
     */
    public Puffs from(java.util.function.Supplier<double[]> thing) {
        this.thing = thing;
        return this;
    }

    /** Thermal from buoyancy of {@code heat}, J, with initial {@code kelvin} temperature and radius at least {@code r0}. */
    static Thermal thermal(SiteAir air, double heat, double kelvin, double r0) {
        long kb = Math.round(Math.log(Math.max(heat, 1)) / Math.log(BIN)), kr = Math.round(Math.log(Math.max(r0, 0.05)) / Math.log(BIN));
        long kt = Math.round(kelvin / 50);
        String key = kb + "/" + kr + "/" + kt + "/" + Math.round(air.n() * 1000) + "/" + Math.round(air.windX() * 2) + "/" + Math.round(air.windZ() * 2)
                + "/" + Math.round(air.shear() * 100) + "/" + air.spread() + "/" + air.site().key();
        return CACHE.computeIfAbsent(key, k -> new Thermal(Thermal.buoyancy(Math.pow(BIN, kb)), CloudModel.G * (1 - CloudModel.T_AIR / Math.max(kt * 50.0, CloudModel.T_AIR + 1)),
                Math.pow(BIN, kr), air));
    }

    /**
     * Puff at (x, y, z) at {@code seconds} on the clock of smoke: {@code heat}, J, gas at {@code kelvin} in sphere at least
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
        if (trailPuffs >= TRAIL_PUFFS) return;
        Thermal th = thermal(air, heat, kelvin, r0);
        double dust = aerosol * k / SmokeOptics.dustK(dustR, dustG, dustB);
        double life = life(th, soot, dust);
        if (life <= 0) return;
        double[] last = chains.get(chain);
        double along = last == null ? 0 : along(last, x, y, z, seconds);
        chains.put(chain, new double[]{along, x, y, z, seconds});
        puffs.add(new Puff(x, y, z, seconds, until, th, soot, dust, life, along, chain));
        counted(1);
    }

    /** Puff visible duration, s: while centre-crossing optical depth exceeds threshold ({@link CloudModel#SEEN}). */
    private double life(Thermal th, double soot, double dust) {
        double ext = CloudModel.SOOT_K * soot + SmokeOptics.dustK(dustR, dustG, dustB) * dust;
        if (tau(th, ext, 0) < CloudModel.SEEN) return 0;
        // from its first second on: the rise is followed only as far as it is asked for
        double lo = 0, hi = 1;
        while (tau(th, ext, hi) >= CloudModel.SEEN) {
            if (hi >= CloudModel.LIFE_MAX) return CloudModel.LIFE_MAX;
            lo = hi;
            hi = Math.min(2 * hi, CloudModel.LIFE_MAX);
        }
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
    public boolean draw(double now, ThinSmoke.Strips out) {
        if (gone) return false;
        // a source never fed (its thing stopped or vanished before its first puff) ends a quiet interval after it was first drawn
        if (Double.isNaN(lastFed) && Double.isNaN(firstDrawn)) firstDrawn = now;
        if (now - (Double.isNaN(lastFed) ? firstDrawn : lastFed) > QUIET) closed = true;
        int was = puffs.size();
        puffs.removeIf(p -> now - p.born >= p.life || !Double.isNaN(p.until) && now >= p.until);
        counted(puffs.size() - was);
        Puff head = head(now);
        if (head != null) puffs.add(head);
        strips(now, out);
        if (head != null) puffs.removeLast();
        return !puffs.isEmpty() || !closed;
    }

    @Override
    public boolean lines(double now, ThinSmoke.Lines out) {
        if (gone) return false;
        if (Double.isNaN(lastFed) && Double.isNaN(firstDrawn)) firstDrawn = now;
        if (now - (Double.isNaN(lastFed) ? firstDrawn : lastFed) > QUIET) closed = true;
        int was = puffs.size();
        puffs.removeIf(p -> now - p.born >= p.life || !Double.isNaN(p.until) && now >= p.until);
        counted(puffs.size() - was);
        Puff head = head(now);
        if (head != null) puffs.add(head);
        nodes(now);
        double k = SmokeOptics.dustK(dustR, dustG, dustB);
        float dr = ThinSmoke.gives(dustR), dg = ThinSmoke.gives(dustG), db = ThinSmoke.gives(dustB);
        for (int i = 0, n = puffs.size(); i < n; i++) {
            if (!keep[i]) continue;
            int j = ahead[i];
            if (j >= 0) {
                end(out, i, true, k, dr, dg, db, now);
                end(out, j, false, k, dr, dg, db, now);
                out.line();
            } else if (behind[i] < 0 && now - puffs.get(i).born >= rise) {
                // alone; the first of a trail still coming in is the beginning of a line, not a ball
                Puff p = puffs.get(i);
                int o = 7 * i;
                double soot = CloudModel.SOOT_K * at[o + 5], dust = k * at[o + 6], all = soot + dust, share = all > 0 ? soot / all : 0;
                ThinSmoke.ball(out, at[o], at[o + 1], at[o + 2], sigma(i), all, now - p.born, mix(dr, share), mix(dg, share), mix(db, share), p.x, p.y + CHAIN_FLOW * p.born, p.z);
            }
        }
        if (head != null) puffs.removeLast();
        return !puffs.isEmpty() || !closed;
    }

    /**
     * Node i as a line's end: its matter over its share of the axis, half of either line it bounds. Its place in the noise is where it was born, and on with the
     * gas that leaves the thing: a thing at rest sheds a column, not one spot.
     */
    private void end(ThinSmoke.Lines out, int i, boolean first, double k, float dr, float dg, float db, double now) {
        Puff p = puffs.get(i);
        int o = 7 * i;
        double soot = CloudModel.SOOT_K * at[o + 5], dust = k * at[o + 6], all = soot + dust, share = all > 0 ? soot / all : 0;
        out.end(first).at(at[o], at[o + 1], at[o + 2], sigma(i), all / Math.max(inner(i), 1e-3), now - p.born).born(p.x, p.y + CHAIN_FLOW * p.born, p.z)
                .gives(mix(dr, share), mix(dg, share), mix(db, share));
    }

    private static float mix(float dust, double soot) {
        return (float) (dust + (ThinSmoke.SOOT - dust) * soot);
    }

    /** The node of trail 0 at the thing itself, holding nothing yet ({@link #from}); null: none. */
    private Puff head(double now) {
        double[] at = closed ? null : thing.get(), last = chains.get(0);
        if (at == null || last == null || puffs.isEmpty()) return null;
        return new Puff(at[0], at[1], at[2], now, Double.NaN, puffs.getLast().thermal, 0, 0, 1, along(last, at[0], at[1], at[2], now), 0);
    }

    /** Place along its trail of a node at (x, y, z), born at {@code seconds}, after the newest one. */
    private static double along(double[] last, double x, double y, double z, double seconds) {
        return last[0] + Math.sqrt((x - last[1]) * (x - last[1]) + (y - last[2]) * (y - last[2]) + (z - last[3]) * (z - last[3]))
                + CHAIN_FLOW * Math.max(0, seconds - last[4]);
    }

    /** A puff still dense at the lifetime limit fades over the final tenth of its life (like a blast cloud). */
    private static double fade(Puff p, double t) {
        return p.life < CloudModel.LIFE_MAX ? 1 : Math.min(1, (p.life - t) / (0.1 * p.life));
    }

    /** A trail puff's matter share at age t: {@link #fade}, its last {@link #END_FADE} of life fading to nothing, and its coming in ({@link #rising}). */
    private double trailFade(Puff p, double t) {
        double x = Math.clamp((p.life - t) / (END_FADE * p.life), 0, 1);
        double in = rise > 0 ? Math.min(t / rise, 1) : 1;
        return fade(p, t) * x * x * (3 - 2 * x) * in * in * (3 - 2 * in);
    }

    /**
     * Each live puff's place now: x, y, z, σh, σv, soot, dust ({@link #strips}); the joined puff after it and before it in its trail
     * (−1: none, the run ends there).
     */
    private double[] at = new double[7 * 16];
    private int[] ahead = new int[16], behind = new int[16];
    /** Each trail's newest puff so far ({@link #strips}): chain ids and puff indices, open addressing without boxing. */
    private int[] tailChain = new int[32], tailPuff = new int[32];
    /** Each kept node's length of axis ({@link #share}) and, at a run's end, its centre depth ({@link #endTau}): both its pieces and its ends ask. */
    private double[] axis = new double[16], tau = new double[16];
    /** The nodes of the end being laid ({@link RibbonNoise#end}). */
    private final double[] endAt = new double[RibbonNoise.END_PIECES + 1], endShare = new double[RibbonNoise.END_PIECES + 1];
    /** A run end's direction ({@link #unit}). */
    private final double[] unit = new double[3];

    /**
     * Each trail as strip pieces between neighbouring puffs: each node its puff's centre and section, its matter
     * per metre of axis its mass over its share of the axis. A run of joined puffs ends beyond its end nodes as a tube ends, its
     * matter falling along it as across it ({@link #cap}; a straight cut across a dense strip read as a hard flat end); an end
     * node's share is half its piece and the matter its end holds, a lone puff's two ends (upright). The pieces are linear between
     * their ends, so each node holds half of each piece and end it bounds, and the trail its puffs' mass.
     */
    private void strips(double now, ThinSmoke.Strips out) {
        nodes(now);
        int n = puffs.size();
        lay(now, n, out);
    }

    /** Each live puff's place now, its neighbours in its trail and the nodes that are drawn. */
    private void nodes(double now) {
        int n = puffs.size();
        if (ahead.length < n) {
            at = new double[7 * 2 * n];
            ahead = new int[2 * n];
            behind = new int[2 * n];
            axis = new double[2 * n];
            tau = new double[2 * n];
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
    }

    private void lay(double now, int n, ThinSmoke.Strips out) {
        for (int i = 0; i < n; i++) if (keep[i]) axis[i] = share(i);
        for (int i = 0; i < n; i++) {
            if (!keep[i]) continue;
            Puff p = puffs.get(i);
            int j = ahead[i];
            double sg = sigma(i);
            double share = axis[i];
            if (behind[i] < 0 && j < 0) {
                // the first of a trail still coming in: its matter is the beginning of a piece, not a ball
                if (now - p.born < rise) continue;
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
                double lb = axis[j];
                out.strip(at[a], at[a + 1], at[a + 2], sg, soot, dust, at[b], at[b + 1], at[b + 2], sigma(j),
                        at[b + 5] / lb, at[b + 6] / lb, dustR, dustG, dustB, p.along, q.along, now - p.born, now - q.born);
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
    private void cap(ThinSmoke.Strips out, Puff p, int i, double ux, double uy, double uz, double sg, double soot, double dust, double now,
                     boolean back) {
        int o = 7 * i, n = RibbonNoise.END_PIECES;
        double age = now - p.born, sign = back ? -1 : 1;
        RibbonNoise.end(tau[i], endAt, endShare);
        for (int m = 1; m <= n; m++) {
            int ka = back ? n - m + 1 : m - 1, kb = back ? n - m : m;
            double xa = sign * endAt[ka] * sg, xb = sign * endAt[kb] * sg, fa = endShare[ka], fb = endShare[kb];
            out.strip(at[o] + xa * ux, at[o + 1] + xa * uy, at[o + 2] + xa * uz, sg, soot * fa, dust * fa, at[o] + xb * ux,
                    at[o + 1] + xb * uy, at[o + 2] + xb * uz, sg, soot * fb, dust * fb, dustR, dustG, dustB,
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
        double k = SmokeOptics.dustK(dustR, dustG, dustB);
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
     * end holds as drawn ({@link RibbonNoise#endMatter}, about √(π/2)σ; at least a millimetre). Leaves the end's depth in {@link #tau}.
     */
    private double share(int i) {
        int ends = (behind[i] < 0 ? 1 : 0) + (ahead[i] < 0 ? 1 : 0);
        return Math.max(inner(i) + (ends > 0 ? sigma(i) * RibbonNoise.endMatter(tau[i] = endTau(i)) * ends : 0), 1e-3);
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
