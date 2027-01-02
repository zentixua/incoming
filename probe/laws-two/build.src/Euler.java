package air;
import java.util.stream.IntStream;

/**
 * The judge: the full equations of a gas on an even grid, shocks caught (MUSCL-Hancock, minmod, HLLC, one axis at a time; Toro 2009, ch. 14 and 16). It is not a
 * candidate for the game: a step is as long as sound needs for half a cell.
 */
public final class Euler {
    static final double G = Flow.G, G1 = G - 1;
    final int nx, ny, nz;
    final double dx, x0, y0, z0;
    final boolean[] solid;
    /** Density, momentum by axis, energy, smoke. */
    final double[][] q = new double[6][];
    double time;
    int steps;

    Euler(World w, double dx, int x0, int y0, int z0, int x1, int y1, int z1) {
        this.dx = dx;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        nx = (int) Math.round((x1 - x0) / dx);
        ny = (int) Math.round((y1 - y0) / dx);
        nz = (int) Math.round((z1 - z0) / dx);
        solid = new boolean[nx * ny * nz];
        for (int v = 0; v < 6; v++) q[v] = new double[solid.length];
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            int i = at(x, y, z);
            solid[i] = w.solid((int) Math.floor(cx(x)), (int) Math.floor(cy(y)), (int) Math.floor(cz(z)));
            q[0][i] = Flow.RHO0;
            q[4][i] = Flow.P0 / G1;
        }
    }

    int at(int x, int y, int z) {
        return x + nx * (y + ny * z);
    }

    double cx(int x) {
        return x0 + (x + .5) * dx;
    }

    double cy(int y) {
        return y0 + (y + .5) * dx;
    }

    double cz(int z) {
        return z0 + (z + .5) * dx;
    }

    interface In {
        boolean test(double x, double y, double z);
    }

    void give(double gx, double gy, double gz, double reach, double joules, double kg, double dark) {
        In in = (x, y, z) -> (x - gx) * (x - gx) + (y - gy) * (y - gy) + (z - gz) * (z - gz) <= reach * reach;
        double v = 0;
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) if (!solid[at(x, y, z)] && in.test(cx(x), cy(y), cz(z))) v += dx * dx * dx;
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            int i = at(x, y, z);
            if (solid[i] || !in.test(cx(x), cy(y), cz(z))) continue;
            q[0][i] += kg / v;
            q[4][i] += joules / v;
            q[5][i] += dark / v;
        }
    }

    double p(int i) {
        double r = q[0][i];
        return Math.max(1, G1 * (q[4][i] - .5 * (q[1][i] * q[1][i] + q[2][i] * q[2][i] + q[3][i] * q[3][i]) / r));
    }

    double longest(double cfl) {
        double most = IntStream.range(0, nz).parallel().mapToDouble(z -> {
            double m = 0;
            for (int i = at(0, 0, z), e = i + nx * ny; i < e; i++) if (!solid[i]) {
                double r = q[0][i], c = Math.sqrt(G * p(i) / r);
                m = Math.max(m, c + Math.max(Math.abs(q[1][i]), Math.max(Math.abs(q[2][i]), Math.abs(q[3][i]))) / r);
            }
            return m;
        }).max().orElse(1);
        return cfl * dx / most;
    }

    void step(double dt) {
        boolean odd = steps++ % 2 == 1;
        for (int k = 0; k < 3; k++) sweep(odd ? 2 - k : k, dt);
        time += dt;
    }

    private void sweep(int axis, double dt) {
        int n = axis == 0 ? nx : axis == 1 ? ny : nz, s = axis == 0 ? 1 : axis == 1 ? nx : nx * ny;
        int outer = axis == 2 ? ny : nz, inner = axis == 0 ? ny : nx;
        IntStream.range(0, outer).parallel().forEach(o -> {
            double[][] w = new double[6][n + 4], lo = new double[6][n + 4], hi = new double[6][n + 4];
            double[] f = new double[6], g = new double[6];
            for (int e = 0; e < inner; e++) {
                int i0 = axis == 0 ? at(0, e, o) : axis == 1 ? at(e, 0, o) : at(e, o, 0);
                for (int a = 0; a < n; ) {
                    if (solid[i0 + a * s]) {
                        a++;
                        continue;
                    }
                    int b = a;
                    while (b < n && !solid[i0 + b * s]) b++;
                    line(i0, s, a, b, n, axis, dt / dx, w, lo, hi, f, g);
                    a = b;
                }
            }
        });
    }

    /** One run of air from a to b; its ends are walls, or open where the box ends. */
    private void line(int i0, int s, int a, int b, int n, int axis, double k, double[][] w, double[][] lo, double[][] hi, double[] f, double[] g) {
        int m = b - a, un = 1 + axis, ut = 1 + (axis + 1) % 3, uv = 1 + (axis + 2) % 3;
        for (int c = 0; c < m; c++) {
            int i = i0 + (a + c) * s;
            double r = q[0][i];
            w[0][c + 2] = r;
            w[1][c + 2] = q[un][i] / r;
            w[2][c + 2] = q[ut][i] / r;
            w[3][c + 2] = q[uv][i] / r;
            w[4][c + 2] = p(i);
            w[5][c + 2] = q[5][i] / r;
        }
        for (int v = 0; v < 6; v++) for (int j = 0; j < 2; j++) {
            w[v][1 - j] = w[v][Math.min(2 + j, m + 1)] * (v == 1 && a > 0 ? -1 : 1);
            w[v][m + 2 + j] = w[v][Math.max(m + 1 - j, 2)] * (v == 1 && b < n ? -1 : 1);
        }
        for (int c = 1; c < m + 3; c++) {
            double[] d = f;
            for (int v = 0; v < 6; v++) {
                double l = w[v][c] - w[v][c - 1], h = w[v][c + 1] - w[v][c];
                d[v] = l * h <= 0 ? 0 : Math.abs(l) < Math.abs(h) ? l : h;
            }
            double r = w[0][c], u = w[1][c], p = w[4][c], h = .5 * k;
            double dr = -h * (u * d[0] + r * d[1]), du = -h * (u * d[1] + d[4] / r), dp = -h * (u * d[4] + G * p * d[1]);
            for (int v = 0; v < 6; v++) {
                double t = v == 0 ? dr : v == 1 ? du : v == 4 ? dp : -h * u * d[v];
                lo[v][c] = w[v][c] - .5 * d[v] + t;
                hi[v][c] = w[v][c] + .5 * d[v] + t;
            }
            if (lo[0][c] < .05 * r || hi[0][c] < .05 * r || lo[4][c] < .05 * p || hi[4][c] < .05 * p) for (int v = 0; v < 6; v++) lo[v][c] = hi[v][c] = w[v][c];
        }
        hllc(hi, 1, lo, 2, g);
        for (int c = 2; c < m + 2; c++) {
            System.arraycopy(g, 0, f, 0, 6);
            hllc(hi, c, lo, c + 1, g);
            int i = i0 + (a + c - 2) * s;
            q[0][i] += k * (f[0] - g[0]);
            q[un][i] += k * (f[1] - g[1]);
            q[ut][i] += k * (f[2] - g[2]);
            q[uv][i] += k * (f[3] - g[3]);
            q[4][i] += k * (f[4] - g[4]);
            q[5][i] += k * (f[5] - g[5]);
        }
    }

    private static void hllc(double[][] l, int i, double[][] h, int j, double[] f) {
        double rl = l[0][i], ul = l[1][i], pl = l[4][i], rr = h[0][j], ur = h[1][j], pr = h[4][j];
        double cl = Math.sqrt(G * pl / rl), cr = Math.sqrt(G * pr / rr), sl = Math.min(ul - cl, ur - cr), sr = Math.max(ul + cl, ur + cr);
        double sm = (pr - pl + rl * ul * (sl - ul) - rr * ur * (sr - ur)) / (rl * (sl - ul) - rr * (sr - ur));
        boolean left = sm >= 0;
        double r = left ? rl : rr, u = left ? ul : ur, p = left ? pl : pr, s = left ? sl : sr;
        double v = left ? l[2][i] : h[2][j], w = left ? l[3][i] : h[3][j], c = left ? l[5][i] : h[5][j];
        double e = p / G1 + .5 * r * (u * u + v * v + w * w);
        f[0] = r * u;
        f[1] = r * u * u + p;
        f[2] = r * u * v;
        f[3] = r * u * w;
        f[4] = u * (e + p);
        f[5] = r * u * c;
        if (left ? sl >= 0 : sr <= 0) return;
        double k = r * (s - u) / (s - sm);
        f[0] += s * (k - r);
        f[1] += s * (k * sm - r * u);
        f[2] += s * (k * v - r * v);
        f[3] += s * (k * w - r * w);
        f[4] += s * (k * (e / r + (sm - u) * (sm + p / (r * (s - u)))) - e);
        f[5] += s * (k * c - r * c);
    }

    /** Pressure above the world's, the mean over the air of a part, Pa. */
    double over(In in) {
        double s = 0;
        int n = 0;
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            int i = at(x, y, z);
            if (solid[i] || !in.test(cx(x), cy(y), cz(z))) continue;
            s += p(i);
            n++;
        }
        return s / n - Flow.P0;
    }

    double sum(int v, In in) {
        double s = 0;
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            int i = at(x, y, z);
            if (!solid[i] && in.test(cx(x), cy(y), cz(z))) s += q[v][i];
        }
        return s * dx * dx * dx;
    }
}
