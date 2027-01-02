package ua.zentix.destruction.law;
import front.OneFront;
import ua.zentix.base.api.Shock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
/**
 * From laws-hill-2 (#1752), with a strip it can be kept to ({@link #ASIDE}). A trial, not the law: the front of {@link OneFront} in shells by true distance. A cell takes from the four before it along the ray, as there; then all open cells of one shell trade with all their neighbours in it, whichever way those
 * lie, by one sum (implicit, conjugate gradients), so there is no side, no ring and no corner of a cube. What breaks is asked as there and lets on what {@link Break} says. Shares are kept squared. Cells of a block, as far as {@code reach}.
 */
final class Shells {
    static double PEAK = Double.parseDouble(System.getProperty("peak", "1")), PUSH = Double.parseDouble(System.getProperty("push", "3"));
    interface Solid { boolean at(int x, int y, int z); }
    /** Where the cells of a shell lie, who is before each and by how much, and who stands beside it in the shell: of no land and no charge, so worked once for all. */
    private record Shell(int n, int[] x, int[] y, int[] z, int[] from, float[] by, int[] first, int[] next, float[] pull) {}
    private static final Map<Integer, Shell> KEPT = new ConcurrentHashMap<>();
    private static final int OFF = 512;
    private static int shell(int x, int y, int z) { return (int) Math.round(Math.sqrt(x * x + y * y + z * z)); }
    private static Shell make(int m) {
        List<int[]> c = new ArrayList<>();
        for (int x = -m; x <= m; x++) for (int y = -m; y <= m; y++) for (int z = -m; z <= m; z++) if (shell(x, y, z) == m) c.add(new int[]{x, y, z, x * x + y * y + z * z});
        // nearer first: some take from cells of their own shell
        c.sort(Comparator.<int[]>comparingInt(p -> p[3]).thenComparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        int n = c.size(), t = 0;
        Map<Integer, Integer> no = new HashMap<>();
        for (int i = 0; i < n; i++) no.put(key(c.get(i)[0], c.get(i)[1], c.get(i)[2]), i);
        int[] x = new int[n], y = new int[n], z = new int[n], from = new int[4 * n], first = new int[n + 1], next = new int[18 * n];
        float[] by = new float[4 * n], pull = new float[18 * n];
        double[] weight = new double[n];
        for (int i = 0; i < n; i++) {
            int[] p = c.get(i);
            x[i] = p[0]; y[i] = p[1]; z[i] = p[2];
            int a = Math.abs(p[0]) >= Math.abs(p[1]) && Math.abs(p[0]) >= Math.abs(p[2]) ? 0 : Math.abs(p[1]) >= Math.abs(p[2]) ? 1 : 2, b = a == 0 ? 1 : 0, d = a == 2 ? 1 : 2, far = Math.abs(p[a]);
            double in = (far - 1.) / far, qb = p[b] * in, qd = p[d] * in;
            int ib = (int) Math.floor(qb), id = (int) Math.floor(qd);
            for (int k = 0; k < 4; k++) {
                int[] o = new int[3];
                o[a] = p[a] - Integer.signum(p[a]); o[b] = ib + (k & 1); o[d] = id + (k >> 1);
                by[4 * i + k] = (float) (((k & 1) == 0 ? 1 - qb + ib : qb - ib) * ((k & 2) == 0 ? 1 - qd + id : qd - id));
                from[4 * i + k] = key(o[0], o[1], o[2]);
            }
            double r = Math.sqrt(p[3]), across = 0;
            first[i] = t;
            for (int k = 0; k < 27; k++) {
                int e = k / 9 - 1, f = k / 3 % 3 - 1, g = k % 3 - 1;
                if (k == 13 || shell(p[0] + e, p[1] + f, p[2] + g) != m) continue;
                double on = (e * p[0] + f * p[1] + g * p[2]) / r;
                across += e * e + f * f + g * g - on * on;
                if (t == next.length) { next = Arrays.copyOf(next, 2 * t); pull = Arrays.copyOf(pull, 2 * t); }
                next[t++] = no.get(key(p[0] + e, p[1] + f, p[2] + g));
            }
            // as if all of it were open: a wall takes its share of the trade away and gives it to nobody
            weight[i] = across > 0 ? 4 / across : 0;
        }
        first[n] = t;
        for (int i = 0; i < n; i++) for (int k = first[i]; k < first[i + 1]; k++) pull[k] = (float) (.5 * (weight[i] + weight[next[k]]));
        return new Shell(n, x, y, z, from, by, first, Arrays.copyOf(next, t), Arrays.copyOf(pull, t));
    }
    private static int key(int x, int y, int z) { return ((x + OFF) << 20 | (y + OFF) << 10) + z + OFF; }

    /** Only so far aside of the way along x to {@code TO} a cell is worked; past that what comes goes on as it is. */
    static int ASIDE = 9999, TO = 0;
    private static boolean aside(int x, int z) { return x < -ASIDE || Math.abs(z) > ASIDE; }

    final int reach, lo, hi, w, h;
    private final OneFront.Land land;
    private final int ox, oy, oz;
    private final OneFront.Wave wave;
    /** Share of the open wave, squared: of the peak and of the push. Below 0: shut. */
    private final float[][] v = new float[2][];
    /** The peak's as it is while all stands: what is behind a wall when the blow on it is over. */
    private float[] behind;
    private final Stuff[] what;
    /** For trials: cells of the shells that were worked, rounds of the sum over them. */
    long cells, rounds;

    Shells(Solid s, OneFront.Wave wave, int reach, int lo, int hi) {
        this(new OneFront.Land() {
            private final Stuff rock = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);
            public Stuff at(int x, int y, int z) { return s.at(x, y, z) ? rock : Stuff.AIR; }
            public int top(int x, int z) { return hi; }
            public int low() { return lo; }
            public int high() { return hi; }
        }, 0, 0, 0, wave, reach, lo, hi, false);
    }
    /** @param lo lowest and @param hi highest layer that is worked, from the charge; over it all is open */
    Shells(OneFront.Land land, int ox, int oy, int oz, OneFront.Wave wave, int reach, int lo, int hi, boolean breaks) {
        this.land = land; this.ox = ox; this.oy = oy; this.oz = oz; this.wave = wave; this.reach = reach; this.lo = Math.max(lo, -reach); this.hi = Math.min(hi, reach); w = 2 * reach + 1; h = this.hi - this.lo + 1;
        int n = w * w * h;
        what = new Stuff[n];
        v[0] = new float[n]; v[1] = new float[n];
        for (int x = -reach, i = 0; x <= reach; x++) for (int z = -reach; z <= reach; z++) { int top = land.top(ox + x, oz + z) - oy; for (int y = this.lo; y <= this.hi; y++, i++) { Stuff q = y > top ? Stuff.AIR : land.at(ox + x, oy + y, oz + z); what[i] = q == Stuff.UNKNOWN ? Stuff.AIR : q; } }
        double p = wave.peak(reach), i = wave.impulse(reach);
        if (breaks && 2 * i / p > 3 / Shock.front(p)) { work(false, true); behind = v[0].clone(); for (int k = 0; k < n; k++) behind[k] = (float) Math.sqrt(Math.max(0, behind[k])); }
        work(breaks, false);
    }

    private double[] u = new double[0], r, d, q;
    private int[] at = new int[0], act = at;
    private int act_;
    private void work(boolean breaks, boolean peakOnly) {
        for (int i = 0; i < what.length; i++) v[0][i] = v[1][i] = what[i].solid() ? -1 : 0;
        v[0][at(0, 0, 0)] = v[1][at(0, 0, 0)] = 1;
        for (int m = 1; m <= reach; m++) {
            Shell s = KEPT.computeIfAbsent(m, Shells::make);
            if (at.length < s.n) { at = new int[s.n]; u = new double[s.n]; r = new double[s.n]; d = new double[s.n]; q = new double[s.n]; }
            for (int i = 0; i < s.n; i++) { int y = s.y[i]; at[i] = y < lo || y > hi || aside(s.x[i], s.z[i]) ? -1 : at(s.x[i], y, s.z[i]); }
            double len = 2 * wave.impulse(m) / wave.peak(m) * Shock.SOUND;
            for (int k = 0; k < (peakOnly ? 1 : 2); k++) {
                float[] f = v[k];
                double least = 2, most = -1;
                for (int i = 0; i < s.n; i++) if (at[i] >= 0 && f[at[i]] >= 0) { u[i] = before(s, i, f); f[at[i]] = (float) u[i]; least = Math.min(least, u[i]); most = Math.max(most, u[i]); } else u[i] = -1;
                // where all is lit alike there is nothing to trade
                if (most - least <= 1e-4) continue;
                for (int i = 0; i < s.n; i++) if (at[i] >= 0) cells++;
                if (act.length < s.n) act = new int[s.n];
                act_ = 0;
                for (int i = 0; i < s.n; i++) if (u[i] > -1) act[act_++] = i;
                trade(s, (k == 0 ? PEAK : PUSH) * len);
                for (int i = 0; i < s.n; i++) if (u[i] > -1) f[at[i]] = (float) Math.max(0, u[i]);
            }
            if (!breaks) { if (breaksNothing) for (int i = 0; i < s.n; i++) if (at[i] >= 0 && v[0][at[i]] >= 0 && what[at[i]] != Stuff.AIR) { float on = (float) (1 - what[at[i]].cover()); v[0][at[i]] *= on * on; v[1][at[i]] *= on * on; } continue; }
            int many = 0;
            for (int i = 0; i < s.n; i++) if (at[i] >= 0 && what[at[i]] != Stuff.AIR) many = strike(s, i, m, many);
            for (int i = 0; i < many; i++) { v[0][goes[i]] = lets[2 * i]; v[1][goes[i]] = lets[2 * i + 1]; }
        }
    }
    /** What stands lets by what it does not cover, while nothing is asked. */
    private static final boolean breaksNothing = true;
    private int[] goes = new int[64];
    private float[] lets = new float[128];
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** One block, met by the whole wave at the face that has most of it; what goes, or is no wall at all, lets on its share. */
    private int strike(Shell s, int i, int m, int many) {
        int o = at[i], x = s.x[i], y = s.y[i], z = s.z[i], side = 0;
        float p = v[0][o], l = v[1][o];
        if (p < 0) {
            p = 0;
            for (int k = 0; k < 6; k++) {
                int a = x + D[k][0], b = y + D[k][1], c = z + D[k][2];
                if (!in(a, b, c) || shell(a, b, c) > m) continue;
                float e = v[0][at(a, b, c)];
                if (e > p) { p = e; l = v[1][at(a, b, c)]; side = k; }
            }
        }
        if (p <= 4e-6f) return many;
        long ans = ask(x, y, z, (float) Math.sqrt(p), (float) Math.sqrt(l), side);
        if (what[o].solid() && !Break.breaks(ans)) return many;
        double a = Break.peakShare(ans), b = Break.impulseShare(ans);
        if (many == goes.length) { goes = Arrays.copyOf(goes, 2 * many); lets = Arrays.copyOf(lets, 4 * many); }
        goes[many] = o; lets[2 * many] = (float) (p * a * a); lets[2 * many + 1] = (float) (l * b * b);
        return many + 1;
    }
    /** As {@link OneFront} asks it: the blow until it clears, then the push of what is before it less what is behind. */
    private long ask(int x, int y, int z, float p, float l, int side) {
        double far = Math.max(.5, Math.sqrt((double) x * x + (double) y * y + (double) z * z)), near = Math.max(.5, far - .5), pa = wave.peak(near) * p, im = wave.impulse(near) * l, wx = x / far, wy = y / far, wz = z / far, phase = 2 * im / pa;
        int bx = ox + x, by = oy + y, bz = oz + z;
        if (behind == null) return Break.ask(land, bx, by, bz, pa, im, wx, wy, wz);
        double hold1 = Shock.dynamic(pa), turned = Math.max(0, -(D[side][0] * wx + D[side][1] * wy + D[side][2] * wz)), back = Math.min(1, back(x, y, z, side) / Math.max(1e-3, p)), hold = pa * (1 - back) + hold1 * (back * 1.3 + (1 - back) * turned);
        double face = Shock.reflected(pa), clears = 3 * rise(bx, by, bz) / Shock.front(pa), blow = (Math.max(0, face - hold) * Math.min(phase, clears) / 2 + Math.min(face, hold) * Math.min(phase / 2, Math.max(phase < clears ? phase / 2 : 0, .1))) * pa / face;
        long ans = Break.ask(land, bx, by, bz, pa, Math.min(im, blow), wx, wy, wz);
        if (!Break.breaks(ans) && phase > clears) { long held = Break.ask(land, bx, by, bz, hold, hold * phase / 2, 0, 0, 0); if (Break.breaks(held)) return held; }
        return ans;
    }
    private float back(int x, int y, int z, int side) {
        for (int k = 1; k <= Break.DEEP; k++) { int a = x - k * D[side][0], b = y - k * D[side][1], c = z - k * D[side][2]; if (!in(a, b, c)) return 0; if (!what[at(a, b, c)].solid()) return behind[at(a, b, c)]; }
        return 0;
    }
    private double rise(int x, int y, int z) {
        int t = land.top(x, z), low = y;
        for (int k = 0; k < 4; k++) { int g = land.top(x + (k == 0 ? 6 : k == 1 ? -6 : 0), z + (k == 2 ? 6 : k == 3 ? -6 : 0)); if (g >= land.low()) low = Math.min(low, g); }
        return Math.min(10, Math.max(1, t - low));
    }

    boolean in(int x, int y, int z) { return Math.abs(x) <= reach && Math.abs(z) <= reach && y >= lo && y <= hi; }
    private int at(int x, int y, int z) { return ((x + reach) * w + z + reach) * h + y - lo; }
    private double before(Shell s, int i, float[] f) {
        double t = 0;
        for (int k = 4 * i; k < 4 * i + 4; k++) {
            float g = s.by[k];
            if (g <= 0) continue;
            int o = s.from[k], y = (o >> 10 & 1023) - OFF;
            if (y > hi || aside((o >> 20) - OFF, (o & 1023) - OFF)) t += g;
            else if (y >= lo) { float e = f[at((o >> 20) - OFF, y, (o & 1023) - OFF)]; if (e > 0) t += g * e; }
        }
        return t;
    }
    /** (1 + k L) u = what came, over the open cells. */
    private void trade(Shell s, double k) {
        int n = s.n;
        double rr = 0, all = 0;
        times(s, u, k, q);
        for (int a_ = 0, i; a_ < act_; a_++) if (u[i = act[a_]] > -1) { r[i] = d[i] = u[i] - q[i]; rr += r[i] * r[i]; all += u[i] * u[i]; } else { r[i] = 0; d[i] = -1; }
        for (int t = 0; t < 200 && rr > 1e-9 * all; t++) {
            times(s, d, k, q);
            double dq = 0;
            for (int a_ = 0, i; a_ < act_; a_++) if (u[i = act[a_]] > -1) dq += d[i] * q[i];
            double a = rr / dq, was = rr;
            rr = 0;
            for (int a_ = 0, i; a_ < act_; a_++) if (u[i = act[a_]] > -1) { u[i] = Math.max(-.999, u[i] + a * d[i]); r[i] -= a * q[i]; rr += r[i] * r[i]; }
            for (int a_ = 0, i; a_ < act_; a_++) if (u[i = act[a_]] > -1) d[i] = r[i] + rr / was * d[i];
            rounds++;
        }
    }
    private void times(Shell s, double[] x, double k, double[] to) {
        for (int a_ = 0; a_ < act_; a_++) { int i = act[a_]; if (u[i] <= -1) continue; double c = x[i], t = 0; for (int e = s.first[i]; e < s.first[i + 1]; e++) { int j = s.next[e]; if (u[j] > -1) t += s.pull[e] * (c - x[j]); } to[i] = c + k * t; }
    }
    float share(int x, int y, int z, boolean push) { return y > hi ? 1 : !in(x, y, z) ? 0 : (float) Math.sqrt(Math.max(0, Math.min(1, v[push ? 1 : 0][at(x, y, z)]))); }
}
