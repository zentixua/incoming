package ua.zentix.incoming.client.fx.probe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ua.zentix.incoming.client.fx.smoke.CloudModel;

/**
 * The probe's only time-integrated smoke state ({@code docs/design/smoke-matter.md} sections 3-4): Gaussian puffs per
 * strike, stepped at a fixed {@value #STEP} s on the conventional air's motion age, from observer-independent inputs only
 * (the world wind law at game time, time, the strike's server-measured floor). Puffs of different strikes never interact,
 * so a strike's state is a pure function of its seed and time: a late join or a seek re-integrates it bit-identically.
 * Minecraft-free; not thread-safe (one owner: the probe's worker, or a test).
 */
public final class PuffLedger {
    /** Fixed step, s, and in ticks. */
    public static final double STEP = 0.25;
    public static final int STEP_TICKS = 5;
    /** Floats per puff in state rows and snapshots. */
    public static final int STRIDE = 16;
    /**
     * Row fields; GH and GV are the puff's sigma growth, m/s (a freed puff keeps its young cloud's rates); NOISE is its own
     * billow pattern's phase (0..1), fixed for its life; KIND the part of the young cloud it came from ({@link #CLOUD},
     * {@link #GROUND}, {@link #CAP}).
     */
    public static final int X = 0, Y = 1, Z = 2, SH = 3, SV = 4, SOOT = 5, FINE = 6, COARSE = 7, AGE = 8, RISE = 9, VY = 10, HEAVY = 11, GH = 12,
            GV = 13, NOISE = 14, KIND = 15;
    /**
     * Kinds: the cloud's body (stem, wave dust), ground dust (its thinning law is the ground's), the cap's layers (drawn
     * together with the young cloud's cap kernel, {@code ProbePass}). Puffs of different kinds never join.
     */
    public static final float CLOUD = 0, GROUND = 1, CAP = 2;
    /** A fire plume's puff ({@link ProbePlumes}): laid from the plume law at each build, never in a track; never joins the cap. */
    public static final float FIRE = 3;
    /**
     * A strike's cloud matter moved by its thermal's flow ({@link FlowField}, {@code one-flow.md}): cap and stem are where the
     * flow puts it; never joins the cap kernel, takes no stem fade.
     */
    public static final float FLOW = 4;
    /** Flow puffs per strike at most (the rest of {@link #BUDGET} holds its ground dust); nearest pairs merge past it. */
    static final int FLOW_MAX = 160;
    /** Flow sub-steps per ledger step while the cloud is younger than {@link #FLOW_FINE_AGE} s (the ball moves tens of metres a second). */
    static final int FLOW_SUB = 5;
    static final double FLOW_FINE_AGE = 2;
    /** New matter's puff sigma at the thermal (share of its radius) and its spread about the centre (share of the radius); est. */
    static final double FLOW_SIGMA = 0.3, FLOW_SPREAD = 0.4;
    /** A flow birth enters in pieces of at most 1/{@link #FLOW_PIECES} of the strike's matter, at most this many at once (est.). */
    static final int FLOW_PIECES = 48, FLOW_PIECES_MAX = 12;
    /** Turbulent growth of flow puffs, m/s, horizontal and vertical (est.: the field's strain carries the resolved growth). */
    static final double FLOW_DIFF_H = 0.15, FLOW_DIFF_V = 0.08;
    /** Wind profile exponent for the drift's share below and above the thermal's centre (neutral power law; est.). */
    static final double FLOW_WIND_P = 0.15;
    /**
     * Largest axis ratio of a flow puff; a stronger stretch is a filament no Gaussian draws (it drew a jet out of the cap).
     * Under the bricks' flat shape (twice as wide as tall): a cloud of both shapes searched both brick families per sample.
     */
    static final double FLOW_ANISO = 1.9;
    /**
     * Share of the dust a strike raises while its ball stands on the ground that stays low around it instead of entering the
     * ball (the target picture: most of the mass low, wide and rooted at the ground; est.), as puffs {@code LOW_WIDE} ball
     * radii wide spread over {@code LOW_RING} radii.
     */
    static final double LOW_SHARE = 0.5, LOW_WIDE = 0.5, LOW_RING = 1.6;
    /** Settling speeds per bin, m/s: soot, fine dust (10 um), coarse dust (100 um), Stokes. */
    static final double[] SETTLE = {0, 0.003, 0.30};
    /** Rise decay, s (est.). */
    static final double RISE_DECAY = 20;
    /**
     * Puff growth of a seed without a guide and of a freed clump the young cloud had not yet paired over its last interval,
     * m/s: sigma_h and sigma_v linear in time (Gifford 1982, intermediate range; est.), sigma_v cap, m.
     */
    public static final double GROW_H = 0.5, GROW_V = 0.15, SV_MAX = 400;
    /**
     * Split floor, m: a free puff splits while its sigma_h exceeds max({@link #SPLIT}, strike scale / {@link #SPLIT_SHARE})
     * (the puff-particle model, de Haan and Rotach 1998: an old cloud is a mass of puffs at its own scale, not one ellipse;
     * smoke-options section 4); the per-strike puff budget.
     */
    public static final double SPLIT = 4, SPLIT_SHARE = 8;
    public static final int BUDGET = 256;
    /**
     * Meander: each free puff drifts with a deterministic velocity of its own, a hash of (strike, puff, interval), linear
     * between interval ends (so its path is smooth); horizontal and vertical spread, m/s, and the interval, s (a Lagrangian
     * time scale; est.). The vertical part puts split children at different heights, where the wind's shear parts them.
     */
    public static final double MEANDER_U = 0.4, MEANDER_W = 0.15, MEANDER_T = 20;
    /** Merge: older than this, s, and centres closer than this share of the smaller sigma. */
    static final double MERGE_AGE = 60, MERGE_NEAR = 0.5;
    /**
     * A puff whose horizontal optical depth through its centre, e / (2 pi sigma_h sigma_v), is below this is gone: even a
     * hundred such puffs on one line stay under the 0.02 contrast threshold.
     */
    static final double GONE = 1e-4;
    /** Keyframe every this many steps (10 s); keyframes kept per strike. */
    static final int KEY = 40, KEYS = 64;

    /** World wind (m/s, x and z) at game time and world height: observer-independent. */
    public interface Air {
        void at(long gameTime, double y, double[] out);
    }

    /**
     * A strike's seed: motion tick {@code born} of its first step, the game time at that tick and its floor (server-measured
     * surface). Either its puffs at {@code born} (rows {@link #STRIDE} floats each, fields as {@link #X}...) or, with a
     * {@link Guide}, puffs that are the young cloud's clumps until the guide's end (step {@code k} at cloud age
     * {@code guide.start + k STEP}) and free after it.
     */
    public record Seed(long id, long born, long gameAtBorn, double floor, double[] rows, Guide guide) {
        public Seed(long id, long born, long gameAtBorn, double floor, double[] rows) {
            this(id, born, gameAtBorn, floor, rows, null);
        }

        public int count() {
            return rows.length / STRIDE;
        }

        /** Step at which the guided puffs become free (0 without a guide). */
        public long freeStep() {
            return guide == null ? 0 : Math.round((guide.end - guide.start) / STEP);
        }

        /** Last step the guide's samples allow (Long.MAX_VALUE once complete or without a guide); −1 before its first sample. */
        long availableStep() {
            if (guide == null || guide.complete()) return Long.MAX_VALUE;
            if (guide.samples() == 0) return -1;
            return (long) Math.floor((guide.age(guide.samples() - 1) - guide.start) / STEP + 1e-9);
        }
    }

    private final Air air;
    private final Map<Long, Track> tracks = new LinkedHashMap<>();

    public PuffLedger(Air air) {
        this.air = air;
    }

    /** Adds (or replaces, on a resend) a strike's seed. */
    public void add(Seed seed) {
        tracks.put(seed.id(), new Track(seed));
    }

    public void remove(long id) {
        tracks.remove(id);
    }

    public void clear() {
        tracks.clear();
    }

    public int strikes() {
        return tracks.size();
    }

    /** Steps every strike to motion tick {@code tick} (forward by steps, backward from a keyframe or the seed). Returns steps done. */
    public long advanceTo(long tick) {
        long steps = 0;
        var it = tracks.values().iterator();
        while (it.hasNext()) {
            Track t = it.next();
            steps += t.advanceTo(tick, air);
            if (t.loaded && t.n > t.seed.freeStep() && t.count == 0) it.remove();
        }
        return steps;
    }

    /** Puffs alive now. */
    public int puffs() {
        int n = 0;
        for (Track t : tracks.values()) n += t.count;
        return n;
    }

    /** Id written by {@link #snapshot} for a strike whose puffs are not at the asked tick (a guided strike waiting for samples). */
    public static final long BEHIND = Long.MIN_VALUE;
    /** A strike this many ticks behind the snapshot's tick is {@link #BEHIND} (a step is 5; the guide runs a sample ahead). */
    static final long LAG = 10;

    /** Copy of strike {@code id}'s rows at its current step (tests, snapshots); null when unknown. */
    public double[] rows(long id) {
        Track t = tracks.get(id);
        return t == null ? null : Arrays.copyOf(t.rows, t.count * STRIDE);
    }

    /** Step reached by strike {@code id} (its rows are at {@code born + step * STEP_TICKS}), −1 when unknown. */
    public long step(long id) {
        Track t = tracks.get(id);
        return t == null ? -1 : t.n;
    }

    /** Total extinction cross-section of strike {@code id} per bin now (m^2). */
    public double[] extinction(long id) {
        Track t = tracks.get(id);
        double[] e = new double[3];
        if (t == null) return e;
        for (int i = 0; i < t.count; i++) for (int b = 0; b < 3; b++) e[b] += t.rows[i * STRIDE + SOOT + b];
        return e;
    }

    /**
     * Extinction density (1/m, all bins) at a point at motion tick {@code tick} from the kept keyframes and the current
     * state, linear in time between them (rooms' outdoor history, {@code BoxModel}); 0 before a strike's puffs exist or
     * older than its kept keyframes.
     */
    public double density(double x, double y, double z, long tick) {
        double sum = 0;
        for (Track t : tracks.values()) sum += t.density(x, y, z, tick);
        return sum;
    }

    /**
     * Writes every puff into {@code out} ({@link #STRIDE} floats each, {@link #HEAVY} replaced by the strike's index in
     * {@code ids}) and the strikes' ids ({@link #BEHIND} for one more than {@link #LAG} ticks behind {@code tick}: its puffs
     * are written, but the young cloud keeps its matter); returns the puff count. Grows nothing: callers size {@code out} by
     * {@link #puffs}.
     */
    public int snapshot(float[] out, long[] ids, long tick) {
        return snapshot(out, ids, null, tick);
    }

    /** {@link #snapshot} with each strike's lag behind {@code tick} (s: its puffs are at its last step) into {@code lag}. */
    public int snapshot(float[] out, long[] ids, double[] lag, long tick) {
        int n = 0, s = 0;
        for (Track t : tracks.values()) {
            boolean behind = !t.loaded || t.count > 0 && t.seed.born() + t.n * STEP_TICKS < tick - LAG;
            if (s < ids.length) ids[s] = behind ? BEHIND : t.seed.id();
            if (lag != null && s < lag.length) lag[s] = Math.clamp((tick - (t.seed.born() + t.n * STEP_TICKS)) / 20.0, 0, LAG / 20.0);
            if (!t.loaded) {
                s++;
                continue;
            }
            for (int i = 0; i < t.count && (n + 1) * STRIDE <= out.length; i++, n++) {
                for (int f = 0; f < STRIDE; f++) out[n * STRIDE + f] = (float) t.rows[i * STRIDE + f];
                out[n * STRIDE + HEAVY] = s;
            }
            s++;
        }
        return n;
    }

    /** One strike's puffs and its keyframes. */
    private static final class Track {
        final Seed seed;
        double[] rows;
        int count;
        /** Steps done since the seed. */
        long n;
        /** Keyframes by step (multiples of {@link #KEY}), oldest first. */
        final ArrayList<double[]> keys = new ArrayList<>();
        final ArrayList<Long> keySteps = new ArrayList<>();
        private final double[] wind = new double[2];
        private final double[] mu = new double[3];

        /** Whether rows hold a state (a guided strike before its first sample holds none). */
        boolean loaded;
        /** The strike's split floor, m ({@link #SPLIT}, its freed puffs' width / {@link #SPLIT_SHARE}); set when freed. */
        double split = SPLIT;
        private final double[][] guided = new double[1][];
        /** Flow puffs ({@link #FLOW}) and the guided step they stand at (-1: none yet). */
        private final double[] flow = new double[(FLOW_MAX + 8) * STRIDE];
        private int flowCount;
        private long flowN = -1;
        private int flowBorn;
        /** Ground dust the column has drawn into the flow (per bin, extinction) and the share of the guided ground dust left. */
        private final double[] drawn = new double[3], remain = {1, 1, 1};
        private final double[][] groundRows = {new double[0]};
        private final double[] th = new double[FlowField.FIELDS], vel = new double[3], vel2 = new double[3], want = new double[3],
                have = new double[3];

        Track(Seed seed) {
            this.seed = seed;
            restart();
        }

        private void restart() {
            n = 0;
            loaded = false;
            if (seed.guide() == null) {
                rows = Arrays.copyOf(seed.rows(), Math.max(seed.rows().length, BUDGET * STRIDE));
                count = seed.count();
                split = Math.max(SPLIT, width(rows, count) / SPLIT_SHARE);
                loaded = true;
            } else if (seed.availableStep() >= 0) load(0);
        }

        /** Rows of guided step {@code k} (at most the free step: there the puffs are freed: age 0, the clumps' own rise). */
        private void load(long k) {
            Guide g = seed.guide();
            guided[0] = rows != null ? rows : new double[BUDGET * STRIDE];
            count = g.at(g.start + k * STEP, guided);
            rows = guided[0];
            if (g.flows()) {
                advanceFlow(k);
                for (int i = 0; i < count; i++)
                    if (rows[i * STRIDE + KIND] == GROUND)
                        for (int b = 0; b < 3; b++) rows[i * STRIDE + SOOT + b] *= remain[b];
                if (rows.length < (count + flowCount) * STRIDE) rows = Arrays.copyOf(rows, (count + flowCount) * STRIDE);
                System.arraycopy(flow, 0, rows, count * STRIDE, flowCount * STRIDE);
                count += flowCount;
                guided[0] = rows;
            }
            if (rows.length < BUDGET * STRIDE) rows = Arrays.copyOf(rows, BUDGET * STRIDE);
            n = k;
            loaded = true;
            if (k == seed.freeStep()) reduce();
        }

        long advanceTo(long tick, Air air) {
            long want = Math.floorDiv(tick - seed.born(), STEP_TICKS);
            if (want < 0) want = 0;
            long free = seed.freeStep(), avail = seed.availableStep();
            // a guided strike moves no farther than its samples (the client thread adds them)
            if (want > avail) want = avail;
            if (want < 0) return 0;
            if (!loaded) restart();
            if (!loaded) return 0;
            if (want < n) {
                if (want <= free && seed.guide() != null) load(want);
                else {
                    // backward: the latest keyframe at or before want, else the seed
                    int k = keySteps.size() - 1;
                    while (k >= 0 && keySteps.get(k) > want) k--;
                    if (k >= 0 && keySteps.get(k) >= free) {
                        double[] key = keys.get(k);
                        rows = Arrays.copyOf(key, Math.max(key.length, BUDGET * STRIDE));
                        count = key.length / STRIDE;
                        n = keySteps.get(k);
                    } else if (seed.guide() != null) load(free);
                    else restart();
                }
                while (!keySteps.isEmpty() && keySteps.getLast() > n) {
                    keySteps.removeLast();
                    keys.removeLast();
                }
            }
            long done = 0;
            while (n < want && (count > 0 || n < free)) {
                if (n + 1 <= free) load(n + 1);
                else {
                    step(air);
                    n++;
                }
                done++;
                if (n % KEY == 0) {
                    keys.add(Arrays.copyOf(rows, count * STRIDE));
                    keySteps.add(n);
                    if (keys.size() > KEYS) {
                        keys.removeFirst();
                        keySteps.removeFirst();
                    }
                }
            }
            if (count == 0 && n >= free) n = Math.max(n, want);
            return done;
        }

        /**
         * Freed guided puffs beyond the budget merge, nearest pair of one bin family and kind (ground or cloud) first, by
         * extinction-weighted moments
         * (conserved): the young cloud's clumps are many and small; the free ledger keeps {@link #BUDGET} per strike.
         */
        private void reduce() {
            for (int i = 0; i < count; i++) rows[i * STRIDE + AGE] = 0;
            split = Math.max(SPLIT, width(rows, count) / SPLIT_SHARE);
            // rounds of disjoint nearest pairs (distance over the summed sigmas): O(n^2) a round, a few rounds
            while (count > BUDGET) {
                int[] near = new int[count];
                double[] dist = new double[count];
                for (int i = 0; i < count; i++) {
                    near[i] = -1;
                    dist[i] = Double.POSITIVE_INFINITY;
                    int a = i * STRIDE;
                    for (int j = 0; j < count; j++) {
                        int b = j * STRIDE;
                        if (j == i || rows[a + HEAVY] != rows[b + HEAVY] || rows[a + KIND] != rows[b + KIND]) continue;
                        double d = (sq(rows[a + X] - rows[b + X]) + sq(rows[a + Y] - rows[b + Y]) + sq(rows[a + Z] - rows[b + Z])) / sq(rows[a + SH] + rows[b + SH]);
                        if (d < dist[i]) {
                            dist[i] = d;
                            near[i] = j;
                        }
                    }
                }
                Integer[] order = new Integer[count];
                for (int i = 0; i < count; i++) order[i] = i;
                Arrays.sort(order, (p, q) -> Double.compare(dist[p], dist[q]));
                boolean[] used = new boolean[count];
                int want = count - BUDGET, merged = 0;
                int[] gone = new int[count];
                for (int idx = 0; idx < count && merged < want; idx++) {
                    int i = order[idx], j = near[i];
                    if (j < 0 || used[i] || used[j]) continue;
                    used[i] = used[j] = true;
                    gone[merged++] = Math.max(i, j);
                    joinInto(Math.min(i, j), Math.max(i, j));
                }
                if (merged == 0) break;
                // drop the joined rows, highest index first (order kept)
                Arrays.sort(gone, 0, merged);
                for (int g = merged - 1; g >= 0; g--) {
                    int j = gone[g];
                    System.arraycopy(rows, (j + 1) * STRIDE, rows, j * STRIDE, (count - j - 1) * STRIDE);
                    count--;
                }
            }
        }

        /** The flow puffs at guided step {@code k}: stepped on from where they stand, or from the blast after a seek back. */
        private void advanceFlow(long k) {
            Guide g = seed.guide();
            if (flowN < 0 || flowN > k) {
                flowCount = 0;
                flowBorn = 0;
                flowN = 0;
                Arrays.fill(drawn, 0);
                Arrays.fill(remain, 1);
                feed(g.start, 0);
            }
            while (flowN < k) {
                double t0 = g.start + flowN * STEP;
                int sub = t0 < FLOW_FINE_AGE ? FLOW_SUB : 1;
                for (int j = 0; j < sub; j++) flowMove(t0 + j * STEP / sub, STEP / sub);
                flowN++;
                feed(g.start + flowN * STEP, STEP);
            }
        }

        /** Moves every flow puff by the field over {@code h} s from cloud age {@code t} (midpoint rule), with strain and settling. */
        private void flowMove(double t, double h) {
            Guide g = seed.guide();
            double floorRel = seed.floor() - g.y0;
            for (int i = 0, n0 = flowCount; i < n0; i++) {
                int o = i * STRIDE;
                double x = flow[o + X] - g.x0, y = flow[o + Y] - g.y0, z = flow[o + Z] - g.z0;
                boolean heavy = flow[o + HEAVY] > 0.5;
                g.thermal(t, th);
                flowVelocity(x, y, z, floorRel, heavy, vel);
                double mx = x + 0.5 * h * vel[0], my = y + 0.5 * h * vel[1], mz = z + 0.5 * h * vel[2];
                g.thermal(t + 0.5 * h, th);
                flowVelocity(mx, my, mz, floorRel, heavy, vel2);
                // strain at the midpoint: a puff stretches and squeezes with the flow (its axes stay horizontal and vertical)
                double d = Math.max(0.25, 0.5 * Math.min(flow[o + SH], flow[o + SV]));
                FlowField.velocity(mx + d, my, mz, th, floorRel, vel);
                double ex = vel[0];
                FlowField.velocity(mx - d, my, mz, th, floorRel, vel);
                ex = (ex - vel[0]) / (2 * d);
                FlowField.velocity(mx, my, mz + d, th, floorRel, vel);
                double ez = vel[2];
                FlowField.velocity(mx, my, mz - d, th, floorRel, vel);
                ez = (ez - vel[2]) / (2 * d);
                FlowField.velocity(mx, my + d, mz, th, floorRel, vel);
                double ey = vel[1];
                FlowField.velocity(mx, my - d, mz, th, floorRel, vel);
                ey = (ey - vel[1]) / (2 * d);
                flow[o + X] = g.x0 + x + h * vel2[0];
                flow[o + Y] = Math.max(seed.floor(), g.y0 + y + h * vel2[1]);
                flow[o + Z] = g.z0 + z + h * vel2[2];
                flow[o + VY] = vel2[1];
                // the thermal's self-similar growth widens every puff with it (matter spaced at a share of the radius stays
                // joined); the rest of the strain changes only its shape, its volume kept
                double ta = Math.max(th[FlowField.A], 0.5);
                double rr = Math.sqrt(sq(mx - th[FlowField.CX]) + sq(my - th[FlowField.CY]) + sq(mz - th[FlowField.CZ])) / ta;
                // only matter in the thermal grows with it (the stem under it keeps its own width)
                double tr = (ex + ey + ez) / 3, grow = th[FlowField.ADOT] / ta * h * Math.clamp(1.5 - rr, 0, 1);
                double sh = Math.max(0.5, flow[o + SH] * Math.exp(Math.clamp((0.5 * (ex + ez) - tr) * h, -0.5, 0.5) + Math.max(grow, 0))
                        + FLOW_DIFF_H * h);
                double sv = Math.max(0.5, flow[o + SV] * Math.exp(Math.clamp((ey - tr) * h, -0.5, 0.5) + Math.max(grow, 0)) + FLOW_DIFF_V * h);
                // a Gaussian cannot draw a filament: stretched up past FLOW_ANISO outside the thermal (the stem; inside it the
                // young ball's strain split the whole budget away in three seconds) the puff splits in two along the stretch
                // (halves at +-0.6 sigma_v, each 0.8 sigma_v tall: matter and second moments kept), so a column forms from
                // a chain of puffs; otherwise (or at the budget) the stretch keeps its volume and a rounder shape
                if (sv > FLOW_ANISO * sh && rr > 1 && flowCount < FLOW_MAX) {
                    int q = flowCount * STRIDE;
                    System.arraycopy(flow, o, flow, q, STRIDE);
                    double off = 0.6 * sv;
                    sv *= 0.8;
                    for (int b = 0; b < 3; b++) {
                        flow[o + SOOT + b] *= 0.5;
                        flow[q + SOOT + b] = flow[o + SOOT + b];
                    }
                    flow[q + Y] = Math.max(seed.floor(), flow[o + Y] + off);
                    flow[o + Y] = Math.max(seed.floor(), flow[o + Y] - off);
                    flow[q + SH] = sh;
                    flow[q + SV] = sv;
                    flow[q + RISE] = Math.max(th[FlowField.U], 0.01);
                    flow[q + AGE] = flow[o + AGE] + h;
                    flow[q + NOISE] = phase(flowBorn++, seed.guide().x0, seed.guide().z0);
                    flowCount++;
                }
                double m = Math.cbrt(sh * sh * sv);
                if (sv > FLOW_ANISO * sh) {
                    sh = m / Math.cbrt(FLOW_ANISO);
                    sv = FLOW_ANISO * sh;
                } else if (sh > FLOW_ANISO * sv) {
                    sv = m / Math.cbrt(FLOW_ANISO * FLOW_ANISO);
                    sh = FLOW_ANISO * sv;
                }
                flow[o + SH] = sh;
                flow[o + SV] = sv;
                flow[o + RISE] = Math.max(th[FlowField.U], 0.01);
                flow[o + AGE] += h;
            }
        }

        /** Field plus the thermal's drift (a share by height: the power law about its centre) minus settling, in {@code out}. */
        private void flowVelocity(double x, double y, double z, double floorRel, boolean heavy, double[] out) {
            FlowField.velocity(x, y, z, th, floorRel, out);
            double hc = Math.max(th[FlowField.CY] - floorRel, 1), hy = Math.max(y - floorRel, 1);
            double share = Math.min(Math.pow(hy / hc, FLOW_WIND_P), 1.3);
            out[0] += th[FlowField.VX] * share;
            out[2] += th[FlowField.VZ] * share;
            out[1] -= heavy ? SETTLE[2] : 0;
        }

        /**
         * The flow puffs' matter at cloud {@code age} equals the cloud's own ({@link Guide#matter}): what it gained enters as new
         * puffs (soot at the thermal; dust at the thermal while it stands on the floor, at the foot of the column it draws up
         * once it has lifted off), what it lost (its thinning law) leaves every puff by the same share.
         */
        private void feed(double age, double dt) {
            Guide g = seed.guide();
            g.matter(age, want);
            g.thermal(age, th);
            double floorRel = seed.floor() - g.y0, a = Math.max(th[FlowField.A], 0.5);
            boolean lifted = th[FlowField.CY] - a > floorRel + 2;
            double foot = Math.max(FlowField.FOOT * a / Math.sqrt(5), 0.5);
            if (dt > 0 && lifted) {
                draw(age, dt, floorRel, a);
            }
            for (int b = 0; b < 3; b++) want[b] += drawn[b];
            have[0] = have[1] = have[2] = 0;
            for (int i = 0; i < flowCount; i++)
                for (int b = 0; b < 3; b++) have[b] += flow[i * STRIDE + SOOT + b];
            for (int b = 0; b < 3; b++) {
                double gain = want[b] - have[b];
                if (gain > 1e-3 * Math.max(want[b], 1e-9) && gain > 0) {
                    if (b > 0) {
                        // dust is raised from the ground: the ball takes in what it raises inside itself; the rest stays a
                        // low, wide cloud around its foot (the target's low dust mass), which the column's inflow then
                        // draws in and up as the stem. Once the ball has lifted off, the dust enters at the column's foot
                        double low = lifted ? 0 : LOW_SHARE * gain;
                        if (low > 0) {
                            double lh = LOW_WIDE * a, lv = lh / FLOW_ANISO;
                            born(g, th[FlowField.CX], floorRel + lv, th[FlowField.CZ], lh, lv, LOW_RING * a, false, b, low);
                        }
                        // under the ball the raised dust mixes over the ball's own scale (as small as the column's foot it
                        // drew fine grains the march stepped through at 96 samples a ray)
                        double sig = lifted ? foot : FLOW_SIGMA * a;
                        born(g, th[FlowField.CX], floorRel + sig, th[FlowField.CZ], sig, sig, lifted ? foot : FLOW_SPREAD * a, false, b, gain - low);
                    } else born(g, th[FlowField.CX], th[FlowField.CY], th[FlowField.CZ], FLOW_SIGMA * a, FLOW_SIGMA * a, FLOW_SPREAD * a, true, b, gain);
                } else if (gain < 0 && have[b] > 0) {
                    double f = Math.max(want[b], 0) / have[b];
                    for (int i = 0; i < flowCount; i++) flow[i * STRIDE + SOOT + b] *= f;
                    drawn[b] *= f;
                }
            }
        }

        /** A new flow puff of {@code amount} in bin {@code b} about (cx, cy, cz) relative to the blast, spread by {@code spread}. */
        private void born(Guide g, double cx, double cy, double cz, double sh, double sv, double spread, boolean vertical, int b, double amount) {
            // a large gain enters as several puffs over its spread: a small strike raises its dust in one step, and as one
            // puff it drew a hard dense egg on the ground
            double unit = (want[0] + want[1] + want[2]) / FLOW_PIECES;
            int n = unit > 0 ? (int) Math.clamp(Math.ceil(amount / unit), 1, FLOW_PIECES_MAX) : 1;
            for (int i = 0; i < n; i++) bornOne(g, cx, cy, cz, sh, sv, spread, vertical, b, amount / n);
        }

        private void bornOne(Guide g, double cx, double cy, double cz, double sh, double sv, double spread, boolean vertical, int b, double amount) {
            int k = flowBorn++;
            double ux = gauss(seed.id(), k, 0), uy = gauss(seed.id(), k, 1), uz = gauss(seed.id(), k, 2);
            double px = cx + spread * Math.clamp(ux, -1.5, 1.5), py = cy + (vertical ? spread * Math.clamp(uy, -1.5, 1.5) : 0),
                    pz = cz + spread * Math.clamp(uz, -1.5, 1.5);
            double[] r = row(g.x0 + px, Math.max(seed.floor(), g.y0 + py), g.z0 + pz, sh, sv, b == 0 ? amount : 0, b == 1 ? amount : 0,
                    b == 2 ? amount : 0, Math.max(th[FlowField.U], 0.01), b == 2);
            r[KIND] = FLOW;
            r[NOISE] = phase(k, g.x0, g.z0);
            System.arraycopy(r, 0, flow, flowCount * STRIDE, STRIDE);
            flowCount++;
            if (flowCount > FLOW_MAX) flowMerge();
        }

        /**
         * The column's updraft draws the guided ground dust around its foot into the flow over {@code dt} s: its volume flux
         * (the updraft's Gaussian over the foot, {@link FlowField}) times the ground dust's mean density over the region its
         * inflow feeds from ({@code FEED_REACH} foot radii out, three up, as {@link FlowField} draws it in). What it draws
         * leaves the ground dust, so matter is kept; it then rises as the stem.
         */
        private void draw(double age, double dt, double floorRel, double a) {
            Guide g = seed.guide();
            double sig = Math.max(FlowField.FOOT * a / Math.sqrt(5), 0.5);
            double q = FlowField.STEM_INFLOW * Math.max(th[FlowField.U], 0) * 2 * Math.PI * sig * sig;
            double reach = FlowField.FEED_REACH * sig, top = 3 * sig, disc = reach * reach / 2;
            double px = g.x0 + th[FlowField.CX], pz = g.z0 + th[FlowField.CZ], floor = seed.floor();
            double vol = Math.PI * reach * reach * top;
            int n = g.at(age, groundRows);
            double[] r = groundRows[0];
            for (int b = 0; b < 3; b++) {
                double in = 0, total = 0;
                for (int i = 0; i < n; i++) {
                    int o = i * STRIDE;
                    if (r[o + KIND] != GROUND || r[o + SOOT + b] <= 0) continue;
                    double sh2 = sq(r[o + SH]), sv = r[o + SV], y = r[o + Y];
                    total += r[o + SOOT + b];
                    // share of the puff over the feed disc (a Gaussian disc of the same small-puff limit) and under its top
                    double fr = disc / (sh2 + disc) * Math.exp(-0.5 * (sq(px - r[o + X]) + sq(pz - r[o + Z])) / (sh2 + disc));
                    double above = 1 - ProbeMath.erf((floor - y) / (Math.sqrt(2) * sv)), under = ProbeMath.erf((floor + top - y) / (Math.sqrt(2) * sv))
                            - ProbeMath.erf((floor - y) / (Math.sqrt(2) * sv));
                    in += r[o + SOOT + b] * fr * (above > 1e-9 ? Math.clamp(under / above, 0, 1) : 0);
                }
                if (total <= 0) continue;
                double dm = Math.min(q * in / vol * remain[b] * dt, 0.2 * total * remain[b]);
                remain[b] -= dm / total;
                drawn[b] += dm;
            }
        }

        /** Whether flow puff at offset {@code o} lies in the current thermal ({@link #th}). */
        private boolean inThermal(int o) {
            Guide g = seed.guide();
            double a = Math.max(th[FlowField.A], 0.5);
            return sq(flow[o + X] - g.x0 - th[FlowField.CX]) + sq(flow[o + Y] - g.y0 - th[FlowField.CY]) + sq(flow[o + Z] - g.z0 - th[FlowField.CZ])
                    < a * a;
        }

        /** The nearest pair of flow puffs of one settling class joins (extinction-weighted moments, matter kept). */
        private void flowMerge() {
            int bi = -1, bj = -1;
            double best = Double.POSITIVE_INFINITY;
            for (int i = 0; i < flowCount; i++) {
                int a = i * STRIDE;
                for (int j = i + 1; j < flowCount; j++) {
                    int b = j * STRIDE;
                    if (flow[a + HEAVY] != flow[b + HEAVY]) continue;
                    // apart by each axis's own sigmas (a vertical split's halves stay apart by their tall axis); pairs outside
                    // the thermal (stem, low dust) count four times as far: merged there, the low dust rose as one ball
                    double d = (sq(flow[a + X] - flow[b + X]) + sq(flow[a + Z] - flow[b + Z])) / sq(flow[a + SH] + flow[b + SH])
                            + sq(flow[a + Y] - flow[b + Y]) / sq(flow[a + SV] + flow[b + SV]);
                    if (!inThermal(a) || !inThermal(b)) d *= 4;
                    if (d < best) {
                        best = d;
                        bi = i;
                        bj = j;
                    }
                }
            }
            if (bi < 0) return;
            double[] keep = rows;
            int keepCount = count;
            rows = flow;
            count = flowCount;
            join(bi, bj);
            flowCount = count;
            rows = keep;
            count = keepCount;
        }

        /** One fixed step of every puff: wind, rise, settling, growth, deposition, then split and merge. */
        private void step(Air air) {
            long game = seed.gameAtBorn() + n * STEP_TICKS;
            double floor = seed.floor(), dt = STEP;
            // the young cloud's thinning (its matter fades toward its visible end by the measured law): freed puffs keep it
            double[] law = seed.guide() == null ? null : seed.guide().thinning;
            double capThin = 1, groundThin = 1, cloudRise = Double.NaN;
            if (seed.guide() != null && seed.guide().heights != null) cloudRise = seed.guide().rise(seed.guide().start + n * STEP);
            if (law != null) {
                double t0 = seed.guide().start + n * STEP, t1 = t0 + dt;
                capThin = ratio(law, 0, t0, t1);
                groundThin = ratio(law, 3, t0, t1);
            }
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                air.at(game, rows[o + Y], wind);
                boolean heavy = rows[o + HEAVY] > 0.5;
                double vs = heavy ? SETTLE[2] : rows[o + FINE] > 0 ? SETTLE[1] : 0;
                // a freed cloud clump rises with its young cloud's thermal; ground dust and heavy puffs never did
                double rise = !Double.isNaN(cloudRise) ? (heavy || rows[o + KIND] == GROUND || rows[o + RISE] <= 0 ? 0 : cloudRise)
                        : rows[o + RISE] * Math.exp(-rows[o + AGE] / RISE_DECAY);
                meander(o, game, mu);
                double vy = rise - vs + mu[1];
                rows[o + X] += (wind[0] + mu[0]) * dt;
                rows[o + Z] += (wind[1] + mu[2]) * dt;
                rows[o + Y] = Math.max(floor, rows[o + Y] + vy * dt);
                rows[o + VY] = vy;
                rows[o + SH] += rows[o + GH] * dt;
                rows[o + SV] = Math.min(SV_MAX, rows[o + SV] + rows[o + GV] * dt);
                rows[o + AGE] += dt;
                // dry deposition with the ground image: flux v_s C(floor) = m v_s 2 g(h)
                double sv = rows[o + SV], h = rows[o + Y] - floor;
                double g = 2 * Math.exp(-h * h / (2 * sv * sv)) / (Math.sqrt(2 * Math.PI) * sv);
                double thin = rows[o + KIND] == GROUND ? groundThin : capThin;
                for (int b = 0; b < 3; b++) {
                    double v = b == 2 ? SETTLE[2] : SETTLE[b];
                    if (v > 0) rows[o + SOOT + b] *= Math.exp(-v * g * dt);
                    rows[o + SOOT + b] *= thin;
                }
            }
            // thin puffs leave (stable order)
            int w = 0;
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                double e = rows[o + SOOT] + rows[o + FINE] + rows[o + COARSE];
                if (e < GONE * 2 * Math.PI * rows[o + SH] * rows[o + SV]) continue;
                if (w != i) System.arraycopy(rows, o, rows, w * STRIDE, STRIDE);
                w++;
            }
            count = w;
            split();
            merge();
        }

        /**
         * Puff {@code o}'s meander velocity at game tick {@code game} into {@code out} (x, y, z, m/s): hashes of (strike,
         * puff phase, interval) at the interval's two ends, linear between; zero while it is the young cloud's (guided).
         */
        private void meander(int o, long game, double[] out) {
            double t = (game - seed.gameAtBorn()) / 20.0 / MEANDER_T;
            long k = (long) Math.floor(t);
            double f = t - k;
            long puff = Double.doubleToLongBits(rows[o + NOISE]) * 0x9E3779B97F4A7C15L ^ seed.id() * 0xC2B2AE3D27D4EB4FL;
            for (int a = 0; a < 3; a++) {
                double s = a == 1 ? MEANDER_W : MEANDER_U;
                out[a] = s * (gauss(puff, k, a) * (1 - f) + gauss(puff, k + 1, a) * f);
            }
        }

        /** A standard normal deviate (sum of four uniforms, rescaled) from a hash of (puff, interval, axis): pure. */
        private static double gauss(long puff, long k, int axis) {
            long h = puff ^ (k * 0xD6E8FEB86659FD93L) ^ (axis + 1) * 0x9E3779B97F4A7C15L;
            double sum = 0;
            for (int i = 0; i < 4; i++) {
                h ^= h >>> 33;
                h *= 0xFF51AFD7ED558CCDL;
                h ^= h >>> 33;
                h *= 0xC4CEB9FE1A85EC53L;
                h ^= h >>> 33;
                sum += (h >>> 11) * 0x1.0p-53;
            }
            return (sum - 2) * Math.sqrt(3);
        }

        /** Shown-matter ratio from cloud age t0 to t1 of the part at {@code at} in {@code law} ({@link Guide#thinning}). */
        private static double ratio(double[] law, int at, double t0, double t1) {
            double a = CloudModel.shown(t0, law[at], law[at + 1], law[at + 2]);
            return a > 0 ? CloudModel.shown(t1, law[at], law[at + 1], law[at + 2]) / a : 0;
        }

        /**
         * Grown puffs split into four (HYSPLIT): offsets +-sigma/2 in x and z, child sigma = sigma sqrt(3)/2; a puff too thin
         * to give children well above the gone depth stays whole and thins by growth.
         */
        private void split() {
            int base = count;
            for (int i = 0; i < base; i++) {
                int o = i * STRIDE;
                if (rows[o + SH] <= split || count + 3 > BUDGET) continue;
                double s = rows[o + SH], off = s / 2;
                // never split into children that would thin out at once: a child keeps ten times the gone depth
                double e = rows[o + SOOT] + rows[o + FINE] + rows[o + COARSE];
                if (e / 4 < 10 * GONE * 2 * Math.PI * s * Math.sqrt(3) / 2 * rows[o + SV]) continue;
                double[] parent = Arrays.copyOfRange(rows, o, o + STRIDE);
                parent[SH] = s * Math.sqrt(3) / 2;
                for (int b = 0; b < 3; b++) parent[SOOT + b] /= 4;
                for (int c = 0; c < 4; c++) {
                    int at = c == 0 ? o : count++ * STRIDE;
                    System.arraycopy(parent, 0, rows, at, STRIDE);
                    rows[at + X] += (c & 1) == 0 ? -off : off;
                    rows[at + NOISE] = frac(parent[NOISE] + 0.25 * c);
                    rows[at + Z] += (c & 2) == 0 ? -off : off;
                }
            }
        }

        /**
         * Old coincident puffs of one bin family and kind (ground or cloud) merge; moments conserved (a seed at its budget
         * stops splitting instead).
         */
        private void merge() {
            for (int i = 0; i < count; i++) {
                for (int j = i + 1; j < count; j++) {
                    int a = i * STRIDE, b = j * STRIDE;
                    if (rows[a + AGE] < MERGE_AGE || rows[b + AGE] < MERGE_AGE || rows[a + HEAVY] != rows[b + HEAVY]
                            || rows[a + KIND] != rows[b + KIND]) continue;
                    double dx = rows[a + X] - rows[b + X], dy = rows[a + Y] - rows[b + Y], dz = rows[a + Z] - rows[b + Z];
                    double near = MERGE_NEAR * Math.min(rows[a + SH], rows[b + SH]);
                    if (dx * dx + dy * dy + dz * dz < near * near) {
                        join(i, j);
                        j--;
                    }
                }
            }
        }

        /** Puff j joins puff i by extinction-weighted moments; j leaves (order kept). */
        private void join(int i, int j) {
            joinInto(i, j);
            int b = j * STRIDE;
            System.arraycopy(rows, b + STRIDE, rows, b, (count - j - 1) * STRIDE);
            count--;
        }

        /** Puff j's matter and moments into puff i; j stays (the caller removes it). */
        private void joinInto(int i, int j) {
            int a = i * STRIDE, b = j * STRIDE;
            double ma = rows[a + SOOT] + rows[a + FINE] + rows[a + COARSE], mb = rows[b + SOOT] + rows[b + FINE] + rows[b + COARSE];
            double wa = ma / (ma + mb), wb = 1 - wa;
            double[] c = new double[3];
            for (int k = 0; k < 3; k++) c[k] = wa * rows[a + k] + wb * rows[b + k];
            // second moments: sigma^2 of the mix = sum w (sigma^2 + offset^2)
            double sha = rows[a + SH], shb = rows[b + SH], sva = rows[a + SV], svb = rows[b + SV];
            double h2 = wa * (sha * sha + 0.5 * (sq(rows[a + X] - c[0]) + sq(rows[a + Z] - c[2])))
                    + wb * (shb * shb + 0.5 * (sq(rows[b + X] - c[0]) + sq(rows[b + Z] - c[2])));
            double v2 = wa * (sva * sva + sq(rows[a + Y] - c[1])) + wb * (svb * svb + sq(rows[b + Y] - c[1]));
            rows[a + X] = c[0];
            rows[a + Y] = c[1];
            rows[a + Z] = c[2];
            rows[a + SH] = Math.sqrt(h2);
            rows[a + SV] = Math.sqrt(v2);
            for (int k = 0; k < 3; k++) rows[a + SOOT + k] += rows[b + SOOT + k];
            rows[a + AGE] = wa * rows[a + AGE] + wb * rows[b + AGE];
            rows[a + RISE] = wa * rows[a + RISE] + wb * rows[b + RISE];
            rows[a + GH] = wa * rows[a + GH] + wb * rows[b + GH];
            rows[a + GV] = wa * rows[a + GV] + wb * rows[b + GV];
            // the merged puff shows the heavier one's billows
            if (wb > wa) rows[a + NOISE] = rows[b + NOISE];
        }

        /** Full width of a puff set, m: twice its extinction-weighted horizontal radius of gyration (spread included). */
        static double width(double[] r, int count) {
            double m = 0, x = 0, z = 0;
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                double e = r[o + SOOT] + r[o + FINE] + r[o + COARSE];
                m += e;
                x += e * r[o + X];
                z += e * r[o + Z];
            }
            if (m <= 0) return 0;
            x /= m;
            z /= m;
            double g = 0;
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                double e = r[o + SOOT] + r[o + FINE] + r[o + COARSE];
                g += e * (sq(r[o + X] - x) + sq(r[o + Z] - z) + 2 * sq(r[o + SH]));
            }
            return 2 * Math.sqrt(g / m);
        }

        private static double sq(double v) {
            return v * v;
        }

        double density(double x, double y, double z, long tick) {
            double s = (double) (tick - seed.born()) / STEP_TICKS;
            if (s < 0 || !loaded) return 0;
            if (s >= n) return sum(rows, count, x, y, z);
            // between keyframes (or the last keyframe and now): linear in time
            double prevStep = -1, nextStep = n;
            double[] prev = null, next = null;
            for (int k = 0; k < keySteps.size(); k++) {
                long ks = keySteps.get(k);
                if (ks <= s) {
                    prevStep = ks;
                    prev = keys.get(k);
                } else if (next == null) {
                    nextStep = ks;
                    next = keys.get(k);
                }
            }
            if (prev == null) {
                // before the first kept keyframe: from the seed, unless older keyframes were dropped
                if (!keySteps.isEmpty() && keySteps.getFirst() > KEY) return 0;
                if (seed.guide() != null) {
                    double[][] g = {new double[STRIDE * 16]};
                    int c = seed.guide().at(seed.guide().start, g);
                    prev = Arrays.copyOf(g[0], c * STRIDE);
                } else prev = seed.rows();
                prevStep = 0;
            }
            double a = sum(prev, prev.length / STRIDE, x, y, z);
            double b = next != null ? sum(next, next.length / STRIDE, x, y, z) : sum(rows, count, x, y, z);
            double u = nextStep > prevStep ? (s - prevStep) / (nextStep - prevStep) : 0;
            return a + (b - a) * u;
        }

        private static double sum(double[] r, int count, double x, double y, double z) {
            double d = 0;
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                d += ProbeMath.density(r[o + SOOT] + r[o + FINE] + r[o + COARSE], x, y, z, r[o + X], r[o + Y], r[o + Z], r[o + SH], r[o + SV]);
            }
            return d;
        }
    }

    /**
     * The seed of a conventional strike from its young cloud's numbers at apex age: a cap of seven puffs (centre and six
     * around, second moments equal to the cap's, extinction split into soot and fine dust) and a skirt of nine at the floor (fine and coarse
     * dust, the coarse as heavy puffs). Extinction is conserved: the cap's seven carry exactly {@code capSoot + capFine}.
     */
    public static Seed conventional(long id, long born, long gameAtBorn, double floor, double x, double y, double z, double sh, double sv,
                                    double rise, double capSoot, double capFine, double skirtFine, double skirtCoarse, double skirtRadius) {
        List<double[]> puffs = new ArrayList<>();
        // seven puffs whose second moments are the cap's: sigma_c^2 + (6/7) r^2 / 2 = sigma_h^2 per horizontal axis
        double csh = Math.max(1, sh * CAP_PUFF), csv = Math.max(1, sv), ring = sh * Math.sqrt(2 * 7.0 / 6 * (1 - CAP_PUFF * CAP_PUFF));
        for (int k = 0; k < 7; k++) {
            double a = k == 0 ? 0 : (k - 1) * Math.PI / 3, r = k == 0 ? 0 : ring;
            double w = 1.0 / 7;
            puffs.add(row(x + r * Math.cos(a), y, z + r * Math.sin(a), csh, csv, capSoot * w, capFine * w, 0, rise, false));
        }
        double ssh = Math.max(1, skirtRadius * 0.45), ssv = Math.max(0.75, skirtRadius * 0.15);
        for (int k = 0; k < 9; k++) {
            double a = k == 0 ? 0 : (k - 1) * Math.PI / 4, r = k == 0 ? 0 : skirtRadius;
            double w = 1.0 / 9;
            double px = x + r * Math.cos(a), pz = z + r * Math.sin(a), py = floor + ssv;
            if (skirtFine > 0) puffs.add(row(px, py, pz, ssh, ssv, 0, skirtFine * w, 0, 0, false));
            if (skirtCoarse > 0) puffs.add(row(px, py, pz, ssh, ssv, 0, 0, skirtCoarse * w, 0, true));
        }
        double[] rows = new double[puffs.size() * STRIDE];
        for (int i = 0; i < puffs.size(); i++) {
            System.arraycopy(puffs.get(i), 0, rows, i * STRIDE, STRIDE);
            rows[i * STRIDE + NOISE] = phase(i, x, z);
        }
        return new Seed(id, born, gameAtBorn, floor, rows);
    }

    /** Billow phase of puff {@code key} of a strike at (x, z): golden-ratio spread, the strike's place decorrelating strikes. */
    public static double phase(double key, double x, double z) {
        return frac(key * 0.6180339887 + x * 0.1370 + z * 0.3110);
    }

    static double frac(double v) {
        return v - Math.floor(v);
    }

    /** Cap puff sigma as a share of the cap's (the ring carries the rest of the second moment). */
    static final double CAP_PUFF = 0.6;

    static double[] row(double x, double y, double z, double sh, double sv, double soot, double fine, double coarse, double rise, boolean heavy) {
        double[] r = new double[STRIDE];
        r[X] = x;
        r[Y] = y;
        r[Z] = z;
        r[SH] = sh;
        r[SV] = sv;
        r[SOOT] = soot;
        r[FINE] = fine;
        r[COARSE] = coarse;
        r[RISE] = rise;
        r[HEAVY] = heavy ? 1 : 0;
        r[GH] = GROW_H;
        r[GV] = GROW_V;
        return r;
    }
}
