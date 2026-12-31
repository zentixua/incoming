package ua.zentix.destruction.law;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * One level of the solver: nodes that move as rigid bodies (three shifts, three turns) joined by springs with six stiffnesses. A coarser level joins what lies in one cell of twice the size and
 * hangs together there; its springs are the sums of those between, so every level is the same law with fewer nodes.
 */
final class Grid {
    final int n, m;
    /** Ends of a spring; b = -1: the ground. */
    final int[] a, b;
    /** From each end's middle to the spring: 3 for a, 3 for b. */
    final float[] arm;
    /** Finest level: normal of the joint and its stiffness along, across, in twist and in bending. */
    float[] nx, ny, nz, kn, ks, kt, kb;
    /** Coarser ones: 6 x 6 of the spring, upper half. */
    float[] full;
    final double[] px, py, pz;
    final int[] cx, cy, cz;
    final int[] first, adj;
    final float[] inv;
    int[] into;
    Grid next;
    double[] z, f, r;
    private double[] chol;
    private static final int SMALL = 40;

    Grid(int n, double[] px, double[] py, double[] pz, int[] cx, int[] cy, int[] cz, int m, int[] a, int[] b, float[] arm) {
        this.n = n;
        this.m = m;
        this.a = a;
        this.b = b;
        this.arm = arm;
        this.px = px;
        this.py = py;
        this.pz = pz;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        first = new int[n + 1];
        for (int e = 0; e < m; e++) {
            first[a[e] + 1]++;
            if (b[e] >= 0) first[b[e] + 1]++;
        }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        adj = new int[first[n]];
        int[] at = Arrays.copyOf(first, n);
        for (int e = 0; e < m; e++) {
            adj[at[a[e]]++] = e;
            if (b[e] >= 0) adj[at[b[e]]++] = e;
        }
        inv = new float[21 * n];
    }

    static int at(int i, int j) {
        return i <= j ? i * 6 - i * (i - 1) / 2 + j - i : at(j, i);
    }

    /** Force and moment at the joint for a difference of movement there. */
    void spring(int e, double dx, double dy, double dz, double tx, double ty, double tz, double[] w) {
        if (full == null) {
            double x = nx[e], y = ny[e], z = nz[e], s = ks[e], k = (kn[e] - s) * (dx * x + dy * y + dz * z), c = kb[e], t = (kt[e] - c) * (tx * x + ty * y + tz * z);
            w[0] = s * dx + k * x;
            w[1] = s * dy + k * y;
            w[2] = s * dz + k * z;
            w[3] = c * tx + t * x;
            w[4] = c * ty + t * y;
            w[5] = c * tz + t * z;
            return;
        }
        int o = 21 * e;
        float[] k = full;
        w[0] = k[o] * dx + k[o + 1] * dy + k[o + 2] * dz + k[o + 3] * tx + k[o + 4] * ty + k[o + 5] * tz;
        w[1] = k[o + 1] * dx + k[o + 6] * dy + k[o + 7] * dz + k[o + 8] * tx + k[o + 9] * ty + k[o + 10] * tz;
        w[2] = k[o + 2] * dx + k[o + 7] * dy + k[o + 11] * dz + k[o + 12] * tx + k[o + 13] * ty + k[o + 14] * tz;
        w[3] = k[o + 3] * dx + k[o + 8] * dy + k[o + 12] * dz + k[o + 15] * tx + k[o + 16] * ty + k[o + 17] * tz;
        w[4] = k[o + 4] * dx + k[o + 9] * dy + k[o + 13] * dz + k[o + 16] * tx + k[o + 18] * ty + k[o + 19] * tz;
        w[5] = k[o + 5] * dx + k[o + 10] * dy + k[o + 14] * dz + k[o + 17] * tx + k[o + 19] * ty + k[o + 20] * tz;
    }

    /** What the spring does to its ends moved so: how b goes from a at the joint, times its stiffness. */
    void joint(int e, double[] q, double[] w) {
        int i = 6 * a[e], j = 6 * b[e], o = 6 * e;
        double rx = arm[o], ry = arm[o + 1], rz = arm[o + 2];
        double ax = q[i + 3], ay = q[i + 4], az = q[i + 5];
        double dx = -(q[i] + ay * rz - az * ry), dy = -(q[i + 1] + az * rx - ax * rz), dz = -(q[i + 2] + ax * ry - ay * rx), tx = -ax, ty = -ay, tz = -az;
        if (j >= 0) {
            rx = arm[o + 3];
            ry = arm[o + 4];
            rz = arm[o + 5];
            ax = q[j + 3];
            ay = q[j + 4];
            az = q[j + 5];
            dx += q[j] + ay * rz - az * ry;
            dy += q[j + 1] + az * rx - ax * rz;
            dz += q[j + 2] + ax * ry - ay * rx;
            tx += ax;
            ty += ay;
            tz += az;
        }
        spring(e, dx, dy, dz, tx, ty, tz, w);
    }

    /** out = K q. */
    void times(double[] q, double[] out) {
        Arrays.fill(out, 0, 6 * n, 0);
        double[] w = new double[6];
        for (int e = 0; e < m; e++) {
            joint(e, q, w);
            push(e, a[e], 0, w, -1, out);
            if (b[e] >= 0) push(e, b[e], 3, w, 1, out);
        }
    }

    private void push(int e, int node, int side, double[] w, double s, double[] out) {
        int i = 6 * node, o = 6 * e + side;
        double rx = arm[o], ry = arm[o + 1], rz = arm[o + 2];
        out[i] += s * w[0];
        out[i + 1] += s * w[1];
        out[i + 2] += s * w[2];
        out[i + 3] += s * (w[3] + ry * w[2] - rz * w[1]);
        out[i + 4] += s * (w[4] + rz * w[0] - rx * w[2]);
        out[i + 5] += s * (w[5] + rx * w[1] - ry * w[0]);
    }

    /** Stiffness against the node's own movement, inverted. */
    void diagonal(int i) {
        double[] d = new double[36], w = new double[6], q = new double[6];
        for (int c = first[i]; c < first[i + 1]; c++) {
            int e = adj[c], o = 6 * e + (a[e] == i ? 0 : 3);
            double rx = arm[o], ry = arm[o + 1], rz = arm[o + 2];
            for (int k = 0; k < 6; k++) {
                Arrays.fill(q, 0);
                q[k] = 1;
                spring(e, q[0] + q[4] * rz - q[5] * ry, q[1] + q[5] * rx - q[3] * rz, q[2] + q[3] * ry - q[4] * rx, q[3], q[4], q[5], w);
                d[6 * k] += w[0];
                d[6 * k + 1] += w[1];
                d[6 * k + 2] += w[2];
                d[6 * k + 3] += w[3] + ry * w[2] - rz * w[1];
                d[6 * k + 4] += w[4] + rz * w[0] - rx * w[2];
                d[6 * k + 5] += w[5] + rx * w[1] - ry * w[0];
            }
        }
        double[] v = invert(d);
        for (int k = 0; k < 6; k++) for (int l = k; l < 6; l++) inv[21 * i + at(k, l)] = v == null ? 0 : (float) v[6 * k + l];
    }

    private static double[] invert(double[] d) {
        double tr = 0;
        for (int k = 0; k < 6; k++) tr += d[7 * k];
        if (tr <= 0) return null;
        double[] l = new double[36], v = new double[36];
        for (int i = 0; i < 6; i++) for (int j = 0; j <= i; j++) {
            double s = d[6 * i + j] + (i == j ? tr * 1e-9 : 0);
            for (int k = 0; k < j; k++) s -= l[6 * i + k] * l[6 * j + k];
            if (i == j) {
                if (s <= 0) return null;
                l[7 * i] = Math.sqrt(s);
            } else l[6 * i + j] = s / l[7 * j];
        }
        for (int c = 0; c < 6; c++) {
            double[] y = new double[6];
            for (int i = 0; i < 6; i++) {
                double s = i == c ? 1 : 0;
                for (int k = 0; k < i; k++) s -= l[6 * i + k] * y[k];
                y[i] = s / l[7 * i];
            }
            for (int i = 5; i >= 0; i--) {
                for (int k = i + 1; k < 6; k++) y[i] -= l[6 * k + i] * y[k];
                y[i] /= l[7 * i];
            }
            for (int i = 0; i < 6; i++) v[6 * i + c] = y[i];
        }
        return v;
    }

    /** Coarser levels under this one; {@code size}: of a cell of the next, in cells of this. */
    void deepen(int size, boolean half) {
        for (int i = 0; i < n; i++) diagonal(i);
        next = null;
        if (n <= SMALL) {
            dense();
            return;
        }
        next = coarser(size, half ? .5 : 1);
        next.deepen(2, half);
    }

    /** Of the last {@link #coarser}: the coarse spring each spring went into, -1 for none, and how much softer that is for its length. */
    int[] of;
    double[] eased;
    /** Springs from here on are straight bars, as stiff as they are whatever joins them. */
    int bars = Integer.MAX_VALUE, barsTo;

    /** What hangs together in one cell of {@code size} is one node; {@code soft}: springs in a row are softer, so many times, or 0: by the distance between the nodes. */
    Grid coarser(int size, double soft) {
        into = new int[n];
        Arrays.fill(into, -1);
        int c = 0;
        int[] q = new int[n];
        for (int i = 0; i < n; i++) if (into[i] < 0) {
            into[i] = c;
            q[0] = i;
            int t = 1;
            for (int k = 0; k < t; k++) for (int o = first[q[k]]; o < first[q[k] + 1]; o++) {
                int e = adj[o];
                if (b[e] < 0) continue;
                int j = a[e] == q[k] ? b[e] : a[e];
                if (into[j] >= 0 || cx[j] / size != cx[i] / size || cy[j] / size != cy[i] / size || cz[j] / size != cz[i] / size) continue;
                into[j] = c;
                q[t++] = j;
            }
            c++;
        }
        double[] x = new double[c], y = new double[c], z = new double[c], many = new double[c];
        int[] gx = new int[c], gy = new int[c], gz = new int[c];
        for (int i = 0; i < n; i++) {
            int k = into[i];
            x[k] += px[i];
            y[k] += py[i];
            z[k] += pz[i];
            many[k]++;
            gx[k] = cx[i] / size;
            gy[k] = cy[i] / size;
            gz[k] = cz[i] / size;
        }
        for (int k = 0; k < c; k++) {
            x[k] /= many[k];
            y[k] /= many[k];
            z[k] /= many[k];
        }
        Map<Long, Integer> known = new HashMap<>();
        of = new int[m];
        int l = 0;
        for (int e = 0; e < m; e++) {
            int i = into[a[e]], j = b[e] < 0 ? c : into[b[e]];
            of[e] = -1;
            if (i == j) continue;
            Integer was = known.putIfAbsent((long) Math.min(i, j) << 32 | Math.max(i, j), l);
            of[e] = was != null ? was : l++;
        }
        int[] na = new int[l], nb = new int[l];
        double[] mx = new double[l], my = new double[l], mz = new double[l], w = new double[l];
        for (int e = 0; e < m; e++) if (of[e] >= 0) {
            int k = of[e], i = into[a[e]], j = b[e] < 0 ? c : into[b[e]];
            na[k] = Math.min(i, j);
            nb[k] = Math.max(i, j) == c ? -1 : Math.max(i, j);
            mx[k] += px[a[e]] + arm[6 * e];
            my[k] += py[a[e]] + arm[6 * e + 1];
            mz[k] += pz[a[e]] + arm[6 * e + 2];
            w[k]++;
        }
        float[] na3 = new float[6 * l];
        for (int k = 0; k < l; k++) {
            mx[k] /= w[k];
            my[k] /= w[k];
            mz[k] /= w[k];
            na3[6 * k] = (float) (mx[k] - x[na[k]]);
            na3[6 * k + 1] = (float) (my[k] - y[na[k]]);
            na3[6 * k + 2] = (float) (mz[k] - z[na[k]]);
            if (nb[k] >= 0) {
                na3[6 * k + 3] = (float) (mx[k] - x[nb[k]]);
                na3[6 * k + 4] = (float) (my[k] - y[nb[k]]);
                na3[6 * k + 5] = (float) (mz[k] - z[nb[k]]);
            }
        }
        eased = new double[l];
        for (int k = 0; k < l; k++) {
            int o = 6 * k;
            double near = Math.sqrt(na3[o] * na3[o] + na3[o + 1] * na3[o + 1] + na3[o + 2] * na3[o + 2]), far = nb[k] < 0 ? .5 : Math.sqrt(na3[o + 3] * na3[o + 3] + na3[o + 4] * na3[o + 4] + na3[o + 5] * na3[o + 5]);
            eased[k] = soft > 0 ? soft : 1 / Math.max(1, near + far);
        }
        if (soft == 0) for (int e = bars; e < m && e < barsTo; e++) if (of[e] >= 0) eased[of[e]] = 1;
        double[] sum = new double[21 * l], q6 = new double[6], f6 = new double[6];
        for (int e = 0; e < m; e++) if (of[e] >= 0) {
            int k = of[e];
            // from the coarse joint to the fine one
            double rx = px[a[e]] + arm[6 * e] - mx[k], ry = py[a[e]] + arm[6 * e + 1] - my[k], rz = pz[a[e]] + arm[6 * e + 2] - mz[k];
            for (int g = 0; g < 6; g++) {
                Arrays.fill(q6, 0);
                q6[g] = 1;
                spring(e, q6[0] + q6[4] * rz - q6[5] * ry, q6[1] + q6[5] * rx - q6[3] * rz, q6[2] + q6[3] * ry - q6[4] * rx, q6[3], q6[4], q6[5], f6);
                double[] at = {f6[0], f6[1], f6[2], f6[3] + ry * f6[2] - rz * f6[1], f6[4] + rz * f6[0] - rx * f6[2], f6[5] + rx * f6[1] - ry * f6[0]};
                for (int h = g; h < 6; h++) sum[21 * k + at(g, h)] += eased[k] * at[h];
            }
        }
        Grid g = new Grid(c, x, y, z, gx, gy, gz, l, na, nb, na3);
        g.full = new float[21 * l];
        for (int k = 0; k < sum.length; k++) g.full[k] = (float) sum[k];
        return g;
    }

    private void dense() {
        int s = 6 * n;
        chol = new double[s * s];
        double[] q = new double[s], o = new double[s];
        double tr = 0;
        for (int c = 0; c < s; c++) {
            Arrays.fill(q, 0);
            q[c] = 1;
            times(q, o);
            for (int i = 0; i < s; i++) chol[s * i + c] = o[i];
            tr = Math.max(tr, o[c]);
        }
        for (int i = 0; i < s; i++) for (int j = 0; j <= i; j++) {
            double v = chol[s * i + j] + (i == j ? tr * 1e-10 : 0);
            for (int k = 0; k < j; k++) v -= chol[s * i + k] * chol[s * j + k];
            chol[s * i + j] = i == j ? Math.sqrt(Math.max(v, tr * 1e-12)) : v / chol[s * j + j];
        }
    }

    /** z = about K^-1 f: one sweep, the coarser levels, one sweep back. */
    void cycle(double[] f, double[] z) {
        int s = 6 * n;
        if (next == null) {
            for (int i = 0; i < s; i++) {
                double v = f[i];
                for (int k = 0; k < i; k++) v -= chol[s * i + k] * z[k];
                z[i] = v / chol[s * i + i];
            }
            for (int i = s - 1; i >= 0; i--) {
                double v = z[i] /= chol[s * i + i];
                for (int k = 0; k < i; k++) z[k] -= chol[s * i + k] * v;
            }
            return;
        }
        if (r == null) r = new double[s];
        if (next.f == null) {
            next.f = new double[6 * next.n];
            next.z = new double[6 * next.n];
        }
        Arrays.fill(z, 0, s, 0);
        double[] w = new double[6], o = new double[6];
        for (int i = 0; i < n; i++) sweep(i, f, z, w, o);
        times(z, r);
        double[] cf = next.f, cz = next.z;
        Arrays.fill(cf, 0);
        for (int i = 0; i < n; i++) {
            int k = into[i], c = 6 * k, q = 6 * i;
            double rx = px[i] - next.px[k], ry = py[i] - next.py[k], rz = pz[i] - next.pz[k], x = f[q] - r[q], y = f[q + 1] - r[q + 1], v = f[q + 2] - r[q + 2];
            cf[c] += x;
            cf[c + 1] += y;
            cf[c + 2] += v;
            cf[c + 3] += f[q + 3] - r[q + 3] + ry * v - rz * y;
            cf[c + 4] += f[q + 4] - r[q + 4] + rz * x - rx * v;
            cf[c + 5] += f[q + 5] - r[q + 5] + rx * y - ry * x;
        }
        next.cycle(cf, cz);
        for (int i = 0; i < n; i++) {
            if (inv[21 * i] == 0) continue;
            int k = into[i], c = 6 * k, q = 6 * i;
            double rx = px[i] - next.px[k], ry = py[i] - next.py[k], rz = pz[i] - next.pz[k], x = cz[c + 3], y = cz[c + 4], v = cz[c + 5];
            z[q] += cz[c] + y * rz - v * ry;
            z[q + 1] += cz[c + 1] + v * rx - x * rz;
            z[q + 2] += cz[c + 2] + x * ry - y * rx;
            z[q + 3] += x;
            z[q + 4] += y;
            z[q + 5] += v;
        }
        for (int i = n - 1; i >= 0; i--) sweep(i, f, z, w, o);
    }

    private void sweep(int i, double[] f, double[] z, double[] w, double[] o) {
        int q = 6 * i, d = 21 * i;
        if (inv[d] == 0) {
            for (int k = 0; k < 6; k++) z[q + k] = 0;
            return;
        }
        double x = f[q], y = f[q + 1], v = f[q + 2], tx = f[q + 3], ty = f[q + 4], tz = f[q + 5];
        for (int c = first[i]; c < first[i + 1]; c++) {
            int e = adj[c];
            joint(e, z, w);
            boolean from = a[e] == i;
            double s = from ? 1 : -1;
            int g = 6 * e + (from ? 0 : 3);
            double rx = arm[g], ry = arm[g + 1], rz = arm[g + 2];
            x += s * w[0];
            y += s * w[1];
            v += s * w[2];
            tx += s * (w[3] + ry * w[2] - rz * w[1]);
            ty += s * (w[4] + rz * w[0] - rx * w[2]);
            tz += s * (w[5] + rx * w[1] - ry * w[0]);
        }
        float[] k = inv;
        z[q] += k[d] * x + k[d + 1] * y + k[d + 2] * v + k[d + 3] * tx + k[d + 4] * ty + k[d + 5] * tz;
        z[q + 1] += k[d + 1] * x + k[d + 6] * y + k[d + 7] * v + k[d + 8] * tx + k[d + 9] * ty + k[d + 10] * tz;
        z[q + 2] += k[d + 2] * x + k[d + 7] * y + k[d + 11] * v + k[d + 12] * tx + k[d + 13] * ty + k[d + 14] * tz;
        z[q + 3] += k[d + 3] * x + k[d + 8] * y + k[d + 12] * v + k[d + 15] * tx + k[d + 16] * ty + k[d + 17] * tz;
        z[q + 4] += k[d + 4] * x + k[d + 9] * y + k[d + 13] * v + k[d + 16] * tx + k[d + 18] * ty + k[d + 19] * tz;
        z[q + 5] += k[d + 5] * x + k[d + 10] * y + k[d + 14] * v + k[d + 17] * tx + k[d + 19] * ty + k[d + 20] * tz;
    }
}
