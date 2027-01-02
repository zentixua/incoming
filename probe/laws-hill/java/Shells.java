package ua.zentix.destruction.law;
import front.OneFront;
import java.util.*;
/**
 * A trial, not the law: the front of {@link OneFront} in shells by true distance. A cell takes from the four before it along the ray, as there; then all cells of one shell trade with all their neighbours in it, whichever way those lie, by
 * one sum (implicit, conjugate gradients), so there is no side, no ring and no corner of a cube. Solid land only: what breaks is not asked.
 */
final class Shells {
    static double PEAK = Double.parseDouble(System.getProperty("peak", ".7")), PUSH = Double.parseDouble(System.getProperty("push", "2"));
    interface Solid { boolean at(int x, int y, int z); }
    final int reach, lo, hi, w;
    final float[][] v = new float[2][];
    final boolean[] solid;
    Shells(Solid s, OneFront.Wave wave, int reach, int lo, int hi) {
        this.reach = reach; this.lo = lo; this.hi = hi; w = 2 * reach + 1;
        int n = w * w * (hi - lo + 1);
        solid = new boolean[n];
        for (float[] f = v[0] = new float[n]; v[1] == null; v[1] = new float[n]) ;
        List<int[]>[] shells = new List[reach + 1];
        for (int m = 0; m <= reach; m++) shells[m] = new ArrayList<>();
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) for (int y = lo; y <= hi; y++) {
            solid[at(x, y, z)] = s.at(x, y, z);
            int m = (int) Math.round(Math.sqrt(x * x + y * y + z * z));
            if (m <= reach && !solid[at(x, y, z)]) shells[m].add(new int[]{x, y, z});
        }
        int[] no = new int[n];
        Arrays.fill(no, -1);
        v[0][at(0, 0, 0)] = v[1][at(0, 0, 0)] = 1;
        for (int m = 1; m <= reach; m++) {
            List<int[]> c = shells[m];
            int k = c.size();
            // nearer first: some take from cells of their own shell
            c.sort(Comparator.<int[]>comparingInt(p -> p[0] * p[0] + p[1] * p[1] + p[2] * p[2]).thenComparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
            for (int i = 0; i < k; i++) no[at(c.get(i))] = i;
            double len = 2 * wave.impulse(m) / wave.peak(m) * ua.zentix.base.api.Shock.SOUND;
            int[][] by = new int[k][];
            double[] weight = new double[k];
            for (int i = 0; i < k; i++) {
                int[] p = c.get(i), l = new int[26];
                double r = Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]), across = 0;
                int t = 0;
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int d = -1; d <= 1; d++) {
                    if (a == 0 && b == 0 && d == 0) continue;
                    int x = p[0] + a, y = p[1] + b, z = p[2] + d;
                    if ((int) Math.round(Math.sqrt(x * x + y * y + z * z)) != m) continue;
                    double on = (a * p[0] + b * p[1] + d * p[2]) / r;
                    // as if all of it were open: a wall takes its share of the trade away and gives it to nobody
                    across += a * a + b * b + d * d - on * on;
                    if (in(x, y, z) && no[at(x, y, z)] >= 0) l[t++] = no[at(x, y, z)];
                }
                by[i] = Arrays.copyOf(l, t);
                weight[i] = across > 0 ? 4 / across : 0;
            }
            for (int q = 0; q < 2; q++) {
                double[] u = new double[k];
                for (int i = 0; i < k; i++) { u[i] = before(c.get(i), v[q], m); v[q][at(c.get(i))] = (float) u[i]; }
                trade(u, by, weight, (q == 0 ? PEAK : PUSH) * len);
                for (int i = 0; i < k; i++) v[q][at(c.get(i))] = (float) Math.max(0, u[i]);
            }
            for (int[] p : c) no[at(p)] = -1;
        }
    }
    boolean in(int x, int y, int z) { return Math.abs(x) <= reach && Math.abs(z) <= reach && y >= lo && y <= hi; }
    int at(int... p) { return ((p[0] + reach) * w + p[2] + reach) * (hi - lo + 1) + p[1] - lo; }
    private double before(int[] p, float[] f, int m) {
        int a = Math.abs(p[0]) >= Math.abs(p[1]) && Math.abs(p[0]) >= Math.abs(p[2]) ? 0 : Math.abs(p[1]) >= Math.abs(p[2]) ? 1 : 2, b = a == 0 ? 1 : 0, c = a == 2 ? 1 : 2, far = Math.abs(p[a]);
        double t = (far - 1.) / far, qb = p[b] * t, qc = p[c] * t, s = 0;
        int ib = (int) Math.floor(qb), ic = (int) Math.floor(qc);
        for (int k = 0; k < 4; k++) {
            double g = ((k & 1) == 0 ? 1 - qb + ib : qb - ib) * ((k & 2) == 0 ? 1 - qc + ic : qc - ic);
            int[] o = new int[3];
            o[a] = p[a] - Integer.signum(p[a]); o[b] = ib + (k & 1); o[c] = ic + (k >> 1);
            if (g > 0 && in(o[0], o[1], o[2]) && !solid[at(o)]) s += g * f[at(o)]; else if (g > 0 && o[1] > hi) s += g;
        }
        return s;
    }
    /** (1 + k L) u = what came. */
    private static void trade(double[] u, int[][] by, double[] w, double k) {
        int n = u.length;
        double[] r = new double[n], d = new double[n], q = new double[n], x = u.clone();
        double rr = 0, first = 0;
        times(x, by, w, k, q);
        for (int i = 0; i < n; i++) { r[i] = d[i] = u[i] - q[i]; rr += r[i] * r[i]; first += u[i] * u[i]; }
        for (int t = 0; t < 200 && rr > 1e-10 * first; t++) {
            times(d, by, w, k, q);
            double dq = 0; for (int i = 0; i < n; i++) dq += d[i] * q[i];
            double a = rr / dq, was = rr; rr = 0;
            for (int i = 0; i < n; i++) { x[i] += a * d[i]; r[i] -= a * q[i]; rr += r[i] * r[i]; }
            for (int i = 0; i < n; i++) d[i] = r[i] + rr / was * d[i];
        }
        System.arraycopy(x, 0, u, 0, n);
    }
    private static void times(double[] x, int[][] by, double[] w, double k, double[] to) { for (int i = 0; i < x.length; i++) { double s = x[i]; for (int j : by[i]) s += k * .5 * (w[i] + w[j]) * (x[i] - x[j]); to[i] = s; } }
    double share(int x, int y, int z, boolean push) { return Math.sqrt(Math.min(1, v[push ? 1 : 0][at(x, y, z)])); }
}
