import java.util.*;
import java.util.stream.IntStream;

/**
 * Trial for design-a.md, no part of the mod: one conservative law of gas on blocks, stepped two ways. Run: java Gas.java cave|sealed|radial|grid|size
 * SI units; ideal gas, first order in space. "sound" steps by the speed of sound (HLL). "wind" steps by the speed of the gas alone and solves
 * pressure implicitly, after Kwatra, Su, Gretarsson, Fedkiw 2009 (doi 10.1016/j.jcp.2009.02.027).
 */
public class Gas {
    static final double G = 1.4, P0 = 101325, R0 = 1.225, TNT = 4.184e6;
    final int nx, ny, nz, n; final double dx; final int[] step;
    double[][] u; double[][] v; final boolean[] wall; double[] p; final boolean mirror; // u: rho, mx, my, mz, E, smoke
    double out, outSmoke; long steps, rounds; int mouth = -1;

    Gas(int nx, int ny, int nz, double dx, boolean mirror) {
        this.nx = nx + 2; this.ny = ny + 2; this.nz = nz + 2; this.dx = dx; this.mirror = mirror; n = this.nx * this.ny * this.nz;
        step = new int[] {1, this.nx, this.nx * this.ny}; u = new double[6][n]; v = new double[6][n]; wall = new boolean[n]; p = new double[n];
        Arrays.fill(u[0], R0); Arrays.fill(u[4], P0 / (G - 1));
    }
    int at(int x, int y, int z) { return x + 1 + nx * (y + 1 + ny * (z + 1)); }
    void rows(java.util.function.IntConsumer f) { IntStream.range(1, nz - 1).parallel().forEach(z -> { for (int y = 1; y < ny - 1; y++) f.accept(nx * (y + ny * z)); }); }
    double press(double[][] a, int i) { double r = a[0][i]; return Math.max(1, (G - 1) * (a[4][i] - .5 * (a[1][i] * a[1][i] + a[2][i] * a[2][i] + a[3][i] * a[3][i]) / r)); }

    /** Rim: open air, or a mirror on the three low sides. */
    void rim() {
        for (int z = 0; z < nz; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
            if (x > 0 && x < nx - 1 && y > 0 && y < ny - 1 && z > 0 && z < nz - 1) continue;
            int cx = Math.clamp(x, 1, nx - 2), cy = Math.clamp(y, 1, ny - 2), cz = Math.clamp(z, 1, nz - 2), i = x + nx * (y + ny * z), j = cx + nx * (cy + ny * cz);
            for (int k = 0; k < 6; k++) u[k][i] = u[k][j];
            wall[i] = mirror && (x == 0 || y == 0 || z == 0) || wall[j];
        }
    }
    double fastest(boolean sound) {
        return IntStream.range(1, nz - 1).parallel().mapToDouble(z -> { double m = 1e-3;
            for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) { int i = x + nx * (y + ny * z); if (wall[i]) continue;
                double r = u[0][i], c = sound ? Math.sqrt(G * press(u, i) / r) : 0;
                double push = 0; if (!sound) for (int d = 0; d < 3; d++) for (int e = -1; e <= 1; e += 2) { int j = i + e * step[d]; if (!wall[j] && !rimmed(j)) push = Math.max(push, Math.abs(press(u, j) - press(u, i)) / Math.min(r, u[0][j])); }
                m = Math.max(m, .5 * Math.sqrt(push) + (Math.abs(u[1][i]) + Math.abs(u[2][i]) + Math.abs(u[3][i])) / r + c * (sound ? 1.8 : 0)); } return m; }).max().getAsDouble();
    }
    /** Flux through the face between i and j along axis d. */
    void flux(int i, int j, int d, boolean sound, double[] f) {
        Arrays.fill(f, 0);
        if (wall[i] && wall[j]) return;
        if (wall[i] || wall[j]) { int a = wall[i] ? j : i; double s = wall[i] ? -1 : 1, un = u[1 + d][a] / u[0][a] * s;
            if (sound) f[1 + d] = p[a] + u[0][a] * un * (un + Math.sqrt(G * p[a] / u[0][a])); return; }
        double ul = u[1 + d][i] / u[0][i], ur = u[1 + d][j] / u[0][j];
        if (!sound) { double w = (ul + ur) / 2; int a = w > 0 ? i : j; for (int k = 0; k < 6; k++) f[k] = w * u[k][a]; return; }
        double cl = Math.sqrt(G * p[i] / u[0][i]), cr = Math.sqrt(G * p[j] / u[0][j]), sl = Math.min(ul - cl, ur - cr), sr = Math.max(ul + cl, ur + cr);
        for (int k = 0; k < 6; k++) {
            double fl = ul * u[k][i] + (k == 1 + d ? p[i] : k == 4 ? p[i] * ul : 0), fr = ur * u[k][j] + (k == 1 + d ? p[j] : k == 4 ? p[j] * ur : 0);
            f[k] = sl >= 0 ? fl : sr <= 0 ? fr : (sr * fl - sl * fr + sl * sr * (u[k][j] - u[k][i])) / (sr - sl);
        }
    }
    void step(double dt, boolean sound) {
        rim(); steps++;
        IntStream.range(0, n).parallel().forEach(i -> p[i] = press(u, i));
        rows(row -> { double[] a = new double[6], b = new double[6];
            for (int x = 1; x < nx - 1; x++) { int i = row + x; if (wall[i]) { for (int k = 0; k < 6; k++) v[k][i] = u[k][i]; continue; }
                for (int k = 0; k < 6; k++) v[k][i] = u[k][i];
                for (int d = 0; d < 3; d++) { flux(i - step[d], i, d, sound, a); flux(i, i + step[d], d, sound, b); for (int k = 0; k < 6; k++) v[k][i] += dt / dx * (a[k] - b[k]); } } });
        if (mouth >= 0) for (int z = 1; z < nz - 1; z++) for (int y = 1; y < ny - 1; y++) { int i = mouth + nx * (y + ny * z); if (wall[i]) continue;
            double[] f = new double[6]; flux(i, i + 1, 0, sound, f); out += f[0] * dt * dx * dx; outSmoke += f[5] * dt * dx * dx; }
        double[][] t = u; u = v; v = t;
        if (!sound) pressure(dt);
    }
    double[] q, r, s, As, diag, rhs;
    double face(double[] a, int i, int j, int d) { return (u[1 + d][i] + u[1 + d][j]) / (u[0][i] + u[0][j]); }
    void pressure(double dt) {
        rim(); if (q == null) { q = new double[n]; r = new double[n]; s = new double[n]; As = new double[n]; diag = new double[n]; rhs = new double[n]; }
        double l = dt * dt / dx / dx; double[] old = p;
        rows(row -> { for (int x = 1; x < nx - 1; x++) { int i = row + x; if (wall[i]) continue;
            double div = 0, adv = 0, di = 0;
            for (int d = 0; d < 3; d++) for (int e = -1; e <= 1; e += 2) { int j = i + e * step[d]; if (wall[j]) continue;
                double w = face(null, i, j, d); div += e * w / dx; di += l * 2 / (u[0][i] + u[0][j]); if (w * e < 0) adv += Math.abs(w) * (old[j] - old[i]) / dx * .5; }
            double pa = Math.max(1, old[i] + dt * adv), k = 1 / (G * pa); diag[i] = k + di; rhs[i] = k * pa - dt * div; As[i] = k; } });
        double[] k = As.clone(); System.arraycopy(old, 0, q, 0, n); // starts from the last pressure
        double rz = 0, rr0 = -1; apply(q, As, k, l);
        double[] z = new double[n];
        for (int i = 0; i < n; i++) if (inner(i)) { r[i] = rhs[i] - As[i]; z[i] = r[i] / diag[i]; s[i] = z[i]; rz += r[i] * z[i]; } else { r[i] = 0; s[i] = 0; }
        double goal = 1e-10 * Math.max(rz, 1e-12);
        for (int it = 0; it < 400 && rz > goal; it++) { rounds++; apply(s, As, k, l); double a = rz / dot(s, As);
            rows(row -> { for (int x = 1; x < nx - 1; x++) { int i = row + x; if (wall[i]) continue; q[i] += a * s[i]; r[i] -= a * As[i]; z[i] = r[i] / diag[i]; } });
            double nz2 = dot(r, z), b = nz2 / rz; rz = nz2; rows(row -> { for (int x = 1; x < nx - 1; x++) { int i = row + x; if (!wall[i]) s[i] = z[i] + b * s[i]; } }); }
        double[][] w = v;
        rows(row -> { for (int x = 1; x < nx - 1; x++) { int i = row + x; for (int c = 0; c < 6; c++) w[c][i] = u[c][i]; if (wall[i]) continue;
            for (int d = 0; d < 3; d++) for (int e = -1; e <= 1; e += 2) { int j = i + e * step[d]; double pf, uf = 0;
                if (wall[j]) pf = q[i]; else { double qj = rimmed(j) ? P0 : q[j], ri = u[0][i], rj = u[0][j]; pf = (qj * ri + q[i] * rj) / (ri + rj); uf = face(null, i, j, d) - e * dt * 2 / (ri + rj) * (qj - q[i]) / dx; }
                w[1 + d][i] -= e * dt / dx * pf; w[4][i] -= e * dt / dx * pf * uf; } } });
        v = u; u = w;
    }
    boolean rimmed(int i) { int x = i % nx, y = i / nx % ny, z = i / nx / ny; return x == 0 || y == 0 || z == 0 || x == nx - 1 || y == ny - 1 || z == nz - 1; }
    boolean inner(int i) { return !rimmed(i) && !wall[i]; }
    double dot(double[] a, double[] b) { return IntStream.range(1, nz - 1).parallel().mapToDouble(z -> { double m = 0; for (int y = 1; y < ny - 1; y++) for (int x = 1; x < nx - 1; x++) { int i = x + nx * (y + ny * z); if (!wall[i]) m += a[i] * b[i]; } return m; }).sum(); }
    void apply(double[] a, double[] to, double[] k, double l) { boolean first = a == q;
        rows(row -> { for (int x = 1; x < nx - 1; x++) { int i = row + x; if (wall[i]) continue; double m = k[i] * a[i];
            for (int d = 0; d < 3; d++) for (int e = -1; e <= 1; e += 2) { int j = i + e * step[d]; if (wall[j]) continue; double aj = rimmed(j) ? first ? P0 : 0 : a[j]; m += l * 2 / (u[0][i] + u[0][j]) * (a[i] - aj); }
            to[i] = m; } }); }

    double sum(int k) { double m = 0; for (int i = 0; i < n; i++) if (inner(i)) m += u[k][i]; return m * dx * dx * dx; }

    /** The law of the mod today, base.api.Shock: Kinney and Graham 1985. */
    static double peak(double z) { double a = z / 4.5, b = z / .048, c = z / .32, d = z / 1.35; return P0 * 808 * (1 + a * a) / Math.sqrt((1 + b * b) * (1 + c * c) * (1 + d * d)); }

    void put(int x, int y, int z, double reach, double joules, double kg) { List<Integer> in = new ArrayList<>();
        for (int k = 0; k < nz - 2; k++) for (int j = 0; j < ny - 2; j++) for (int i = 0; i < nx - 2; i++) if (Math.sqrt((i - x) * (i - x) + (j - y) * (j - y) + (k - z) * (k - z)) <= reach && !wall[at(i, j, k)]) in.add(at(i, j, k));
        double vol = in.size() * dx * dx * dx; for (int i : in) { u[4][i] += joules / vol; u[0][i] += kg / vol; u[5][i] += kg / vol; } }

    static void open(double kg, double cell, int size) { double w = Math.cbrt(kg); Gas g = new Gas(size, size, size, cell * w, true);
        g.put(0, 0, 0, 2, kg * TNT / 8, kg / 8); double[] top = new double[size]; double t = 0, end = 0; long t0 = System.nanoTime();
        while (t < .9 * size * cell * w / 400) { double dt = .4 * g.dx / g.fastest(true); g.step(dt, true); t += dt; for (int i = 0; i < size; i++) top[i] = Math.max(top[i], g.press(g.u, g.at(i, 0, 0)) - P0); }
        double ms = (System.nanoTime() - t0) / 1e6; StringBuilder b = new StringBuilder();
        for (double z : new double[] {2, 3, 5, 8}) { int i = (int) Math.round(z / cell - .5); if (i < size * .8) b.append(String.format(Locale.ROOT, "  Z%.0f %.2f", z, top[i] / peak((i + .5) * cell))); }
        System.out.printf(Locale.ROOT, "open %.3g kg, cell %.2f m (%.2f scaled), %d^3: %d steps, %.0f ms, %.0f M cell-steps/s; peak / Shock.peak:%s%n", kg, g.dx, cell, size, g.steps, ms, g.steps * Math.pow(size, 3) / ms / 1e3, b); }

    static void cave(boolean sound, double most) { Gas g = new Gas(56, 24, 24, 1, false);
        for (int z = 0; z < 24; z++) for (int y = 0; y < 24; y++) for (int x = 0; x < 34; x++) { boolean room = x >= 4 && x < 16 && y >= 4 && y < 10 && z >= 6 && z < 18, way = x >= 16 && y >= 4 && y < 7 && z >= 10 && z < 13; g.wall[g.at(x, y, z)] = !room && !way; }
        g.mouth = 34; g.put(9, 6, 12, 1.5, 19.2 * TNT, 19.2); double t = 0, m0 = g.sum(0), wind = 0; long t0 = System.nanoTime(); double[] marks = {.1, .25, .5, 1, 2}; int k = 0; StringBuilder b = new StringBuilder();
        while (t < 2) { double dt = Math.min(most, (sound ? .4 : .5) * g.dx / g.fastest(sound)); g.step(dt, sound); t += dt; int i = g.at(33, 5, 11); wind = Math.max(wind, g.u[1][i] / g.u[0][i]);
            if (k < 5 && t >= marks[k]) b.append(String.format(Locale.ROOT, "  %.2fs %.0f/%.2f", marks[k++], g.out, g.outSmoke)); }
        double ms = (System.nanoTime() - t0) / 1e6;
        System.out.printf(Locale.ROOT, "cave %s: %d steps, %d rounds, %.0f ms; strongest wind in the mouth %.0f m/s, room at %.2f kPa over at the end; kg of gas / of the charge's smoke gone out:%s%n", sound ? "sound" : "wind ", g.steps, g.rounds, ms, wind, (g.press(g.u, g.at(6, 6, 12)) - P0) / 1e3, b); }

    static void sealed(boolean sound) { Gas g = new Gas(16, 16, 16, 1, false); for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (x < 2 || y < 2 || z < 2 || x > 13 || y > 13 || z > 13) g.wall[g.at(x, y, z)] = true;
        g.put(6, 7, 8, 1.5, 19.2 * TNT, 19.2); double m = g.sum(0), e = g.sum(4); double t = 0; while (t < 1) { double dt = Math.min(.05, (sound ? .4 : .5) * g.dx / g.fastest(sound)); g.step(dt, sound); t += dt; }
        System.out.printf(Locale.ROOT, "sealed %s: mass drifts by %.1e, energy by %.1e of the whole%n", sound ? "sound" : "wind ", g.sum(0) / m - 1, g.sum(4) / e - 1); }

    /** The same first order law along one radius, 1 kg: does it come to Shock.peak as cells shrink, or is the law or the set-up wrong? */
    static void radial(double h) { int m = (int) (12 / h), hot = Math.max(1, (int) (.27 / h)); double[] r = new double[m + 1], q = new double[m + 1], e = new double[m + 1], pr = new double[m + 1], top = new double[m]; Arrays.fill(r, R0); Arrays.fill(e, P0 / (G - 1));
        double vh = 4 / 3. * Math.PI * Math.pow(hot * h, 3); for (int i = 0; i < hot; i++) { r[i] += 1 / vh; e[i] += TNT / vh; } double t = 0; double[] a = new double[m + 1], b = new double[m + 1], d = new double[m + 1]; long t0 = System.nanoTime();
        while (t < .025) { double f = 1; for (int i = 0; i < m; i++) { pr[i] = Math.max(1, (G - 1) * (e[i] - q[i] * q[i] / r[i] / 2)); f = Math.max(f, Math.abs(q[i]) / r[i] + Math.sqrt(G * pr[i] / r[i])); } double dt = .25 * h / f; r[m] = r[m - 1]; q[m] = q[m - 1]; e[m] = e[m - 1]; pr[m] = pr[m - 1];
            for (int i = 0; i < m; i++) { double ul = q[i] / r[i], ur = q[i + 1] / r[i + 1], cl = Math.sqrt(G * pr[i] / r[i]), cr = Math.sqrt(G * pr[i + 1] / r[i + 1]), sl = Math.min(0, Math.min(ul - cl, ur - cr)), sr = Math.max(0, Math.max(ul + cl, ur + cr)), w = sr - sl;
                a[i + 1] = (sr * q[i] - sl * q[i + 1] + sl * sr * (r[i + 1] - r[i])) / w; b[i + 1] = (sr * (q[i] * ul + pr[i]) - sl * (q[i + 1] * ur + pr[i + 1]) + sl * sr * (q[i + 1] - q[i])) / w; d[i + 1] = (sr * ul * (e[i] + pr[i]) - sl * ur * (e[i + 1] + pr[i + 1]) + sl * sr * (e[i + 1] - e[i])) / w; }
            a[0] = d[0] = 0; b[0] = pr[0];
            for (int i = 0; i < m; i++) { double x = i * h, y = x + h, v = (y * y * y - x * x * x) / 3, k = dt / v; r[i] += k * (x * x * a[i] - y * y * a[i + 1]); q[i] += k * (x * x * b[i] - y * y * b[i + 1] + pr[i] * (y * y - x * x)); e[i] += k * (x * x * d[i] - y * y * d[i + 1]);
                double over = Math.max(1, (G - 1) * (e[i] - q[i] * q[i] / r[i] / 2)) - P0; if (over > top[i]) top[i] = over; } t += dt; }
        StringBuilder o = new StringBuilder(); for (double z : new double[] {2, 3, 5}) { int i = (int) Math.round(z / h - .5); o.append(String.format("  Z%.0f %.2f", z, top[i] / peak((i + .5) * h))); }
        System.out.printf("radial, cell %.3f scaled, %.0f ms: peak / Shock.peak:%s%n", h, (System.nanoTime() - t0) / 1e6, o); }

    /** Which part: cave, sealed, grid, size; one a run, each under a minute. */
    public static void main(String[] a) { String what = a.length == 0 ? "cave" : a[0];
        if (what.equals("cave")) for (int i = 0; i < 2; i++) { cave(true, 1); cave(false, .05); cave(false, .01); }
        if (what.equals("sealed")) { sealed(true); sealed(false); }
        if (what.equals("radial")) for (double h : new double[] {.4, .2, .1, .02, .005}) radial(h);
        if (what.equals("grid")) for (double c : new double[] {.4, .2, .133}) open(19.2, c, (int) Math.round(12 / c));
        if (what.equals("size")) for (double kg : new double[] {19.2, 96e3, 15e6}) open(kg, .2, 60); }
}
