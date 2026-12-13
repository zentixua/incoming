package ua.zentix.incoming.client.fx.probe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    public static final int STRIDE = 12;
    /** Row fields. */
    public static final int X = 0, Y = 1, Z = 2, SH = 3, SV = 4, SOOT = 5, FINE = 6, COARSE = 7, AGE = 8, RISE = 9, VY = 10, HEAVY = 11;
    /** Settling speeds per bin, m/s: soot, fine dust (10 um), coarse dust (100 um), Stokes. */
    static final double[] SETTLE = {0, 0.003, 0.30};
    /** Rise decay, s (est.). */
    static final double RISE_DECAY = 20;
    /** Puff growth, m/s: sigma_h and sigma_v linear in time (Gifford 1982, intermediate range; est.), sigma_v cap, m. */
    static final double GROW_H = 0.5, GROW_V = 0.15, SV_MAX = 400;
    /** Split size, m (what the near grid resolves), and the per-strike puff budget. */
    public static final double SPLIT = 24;
    public static final int BUDGET = 64;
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
     * A strike's seed: its puffs at motion tick {@code born} (the young cloud's apex), the game time at that tick and its
     * floor (server-measured surface). Rows {@link #STRIDE} floats each, fields as {@link #X}...
     */
    public record Seed(long id, long born, long gameAtBorn, double floor, double[] rows) {
        public int count() {
            return rows.length / STRIDE;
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
            if (t.n > 0 && t.count == 0) it.remove();
        }
        return steps;
    }

    /** Puffs alive now. */
    public int puffs() {
        int n = 0;
        for (Track t : tracks.values()) n += t.count;
        return n;
    }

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
     * {@code ids}) and the strikes' ids; returns the puff count. Grows nothing: callers size {@code out} by {@link #puffs}.
     */
    public int snapshot(float[] out, long[] ids) {
        int n = 0, s = 0;
        for (Track t : tracks.values()) {
            if (s < ids.length) ids[s] = t.seed.id();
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

        Track(Seed seed) {
            this.seed = seed;
            restart();
        }

        private void restart() {
            rows = Arrays.copyOf(seed.rows(), Math.max(seed.rows().length, BUDGET * STRIDE));
            count = seed.count();
            n = 0;
        }

        long advanceTo(long tick, Air air) {
            long want = Math.floorDiv(tick - seed.born(), STEP_TICKS);
            if (want < 0) want = 0;
            if (want < n) {
                // backward: the latest keyframe at or before want, else the seed
                int k = keySteps.size() - 1;
                while (k >= 0 && keySteps.get(k) > want) k--;
                if (k >= 0) {
                    double[] key = keys.get(k);
                    rows = Arrays.copyOf(key, Math.max(key.length, BUDGET * STRIDE));
                    count = key.length / STRIDE;
                    n = keySteps.get(k);
                } else restart();
                while (!keySteps.isEmpty() && keySteps.getLast() > n) {
                    keySteps.removeLast();
                    keys.removeLast();
                }
            }
            long done = 0;
            while (n < want && count > 0) {
                step(air);
                n++;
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
            if (count == 0) n = Math.max(n, want);
            return done;
        }

        /** One fixed step of every puff: wind, rise, settling, growth, deposition, then split and merge. */
        private void step(Air air) {
            long game = seed.gameAtBorn() + n * STEP_TICKS;
            double floor = seed.floor(), dt = STEP;
            for (int i = 0; i < count; i++) {
                int o = i * STRIDE;
                air.at(game, rows[o + Y], wind);
                boolean heavy = rows[o + HEAVY] > 0.5;
                double vs = heavy ? SETTLE[2] : rows[o + FINE] > 0 ? SETTLE[1] : 0;
                double rise = rows[o + RISE] * Math.exp(-rows[o + AGE] / RISE_DECAY);
                double vy = rise - vs;
                rows[o + X] += wind[0] * dt;
                rows[o + Z] += wind[1] * dt;
                rows[o + Y] = Math.max(floor, rows[o + Y] + vy * dt);
                rows[o + VY] = vy;
                rows[o + SH] += GROW_H * dt;
                rows[o + SV] = Math.min(SV_MAX, rows[o + SV] + GROW_V * dt);
                rows[o + AGE] += dt;
                // dry deposition with the ground image: flux v_s C(floor) = m v_s 2 g(h)
                double sv = rows[o + SV], h = rows[o + Y] - floor;
                double g = 2 * Math.exp(-h * h / (2 * sv * sv)) / (Math.sqrt(2 * Math.PI) * sv);
                for (int b = 0; b < 3; b++) {
                    double v = b == 2 ? SETTLE[2] : SETTLE[b];
                    if (v > 0) rows[o + SOOT + b] *= Math.exp(-v * g * dt);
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
         * Grown puffs split into four (HYSPLIT): offsets +-sigma/2 in x and z, child sigma = sigma sqrt(3)/2; a puff too thin
         * to give children well above the gone depth stays whole and thins by growth.
         */
        private void split() {
            int base = count;
            for (int i = 0; i < base; i++) {
                int o = i * STRIDE;
                if (rows[o + SH] <= SPLIT || count + 3 > BUDGET) continue;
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
                    rows[at + Z] += (c & 2) == 0 ? -off : off;
                }
            }
        }

        /** Old coincident puffs of one bin family merge; moments conserved (a seed at its budget stops splitting instead). */
        private void merge() {
            for (int i = 0; i < count; i++) {
                for (int j = i + 1; j < count; j++) {
                    int a = i * STRIDE, b = j * STRIDE;
                    if (rows[a + AGE] < MERGE_AGE || rows[b + AGE] < MERGE_AGE || rows[a + HEAVY] != rows[b + HEAVY]) continue;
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
            System.arraycopy(rows, b + STRIDE, rows, b, (count - j - 1) * STRIDE);
            count--;
        }

        private static double sq(double v) {
            return v * v;
        }

        double density(double x, double y, double z, long tick) {
            double s = (double) (tick - seed.born()) / STEP_TICKS;
            if (s < 0) return 0;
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
                prev = seed.rows();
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
        for (int i = 0; i < puffs.size(); i++) System.arraycopy(puffs.get(i), 0, rows, i * STRIDE, STRIDE);
        return new Seed(id, born, gameAtBorn, floor, rows);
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
        return r;
    }
}
