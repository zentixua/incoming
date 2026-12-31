import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import ua.zentix.base.api.Shock;

/**
 * What a processor carries of real air: the numbers of design-c.md. No Minecraft. From the root of the repository:
 *   javac -d /tmp/trial mod/effects/src/base/java/ua/zentix/base/api/Shock.java docs/design/laws/design-c/Trial.java
 *   java -Xmx6g -cp /tmp/trial Trial          (about 20 s; the part "fine" half a minute more)
 * Compressible Euler equations, finite volumes, MUSCL-Hancock with HLLC (Toro, "Riemann Solvers and Numerical Methods for Fluid Dynamics"),
 * one ideal gas of 1.4, one passive tracer (the charge's gas), sweeps by axis, blocks as mirrors. No gravity, no heat lost to walls.
 */
public final class Trial {
    static final double G = 1.4, P0 = Shock.P0, R0 = Shock.RHO0, TNT = 4.184e6;
    final int nx, ny, nz;
    final double h;
    final float[][] u = new float[6][];              // density, three momenta, energy, tracer
    final boolean[] wall;
    double time;
    long updates;
    boolean parallel;

    Trial(int nx, int ny, int nz, double h) {
        this.nx = nx; this.ny = ny; this.nz = nz; this.h = h;
        for (int k = 0; k < 6; k++) u[k] = new float[nx * ny * nz];
        wall = new boolean[nx * ny * nz];
        Arrays.fill(u[0], (float) R0);
        Arrays.fill(u[4], (float) (P0 / (G - 1)));
    }

    int at(int x, int y, int z) { return x + nx * (y + ny * z); }

    /** kg of TNT and its heat in a ball of radius r, never less than one cell. */
    void charge(int cx, int cy, int cz, double r, double kg) {
        List<Integer> in = new ArrayList<>();
        int m = (int) Math.ceil(r / h);
        for (int z = -m; z <= m; z++) for (int y = -m; y <= m; y++) for (int x = -m; x <= m; x++)
            if (Math.sqrt(x * x + y * y + z * z) * h <= r + 1e-9 || (x | y | z) == 0) in.add(at(cx + x, cy + y, cz + z));
        double v = in.size() * h * h * h;
        for (int i : in) { u[0][i] += (float) (kg / v); u[4][i] += (float) (kg * TNT / v); u[5][i] += (float) (kg / v); }
    }

    double p(int i) {
        double r = u[0][i], a = u[1][i], b = u[2][i], c = u[3][i];
        return (G - 1) * (u[4][i] - .5 * (a * a + b * b + c * c) / r);
    }

    void each(int n, IntConsumer f) { if (parallel) IntStream.range(0, n).parallel().forEach(f); else for (int i = 0; i < n; i++) f.accept(i); }

    double fastest() {
        double[] m = new double[nz];
        each(nz, z -> {
            for (int i = at(0, 0, z), e = i + nx * ny; i < e; i++) if (!wall[i]) {
                double v = Math.max(Math.abs(u[1][i]), Math.max(Math.abs(u[2][i]), Math.abs(u[3][i]))) / u[0][i];
                m[z] = Math.max(m[z], v + Math.sqrt(G * Math.max(1, p(i)) / u[0][i]));
            }
        });
        double s = 0;
        for (double x : m) s = Math.max(s, x);
        return s;
    }

    int turn;

    double step(double most) {
        double dt = Math.min(most, .45 * h / fastest());
        int[] order = (turn++ & 1) == 0 ? new int[] {0, 1, 2} : new int[] {2, 1, 0};
        for (int axis : order) sweep(axis, dt);
        time += dt;
        updates += (long) nx * ny * nz;
        return dt;
    }

    static final ThreadLocal<double[][]> LINES = ThreadLocal.withInitial(() -> new double[24][1024]);

    void sweep(int axis, double dt) {
        int n = axis == 0 ? nx : axis == 1 ? ny : nz, s = axis == 0 ? 1 : axis == 1 ? nx : nx * ny;
        int a = axis == 0 ? ny : nx, b = axis == 2 ? ny : nz, sa = axis == 0 ? nx : 1, sb = axis == 2 ? nx : nx * ny;
        each(b, j -> { for (int i = 0; i < a; i++) line(i * sa + j * sb, s, n, axis, dt / h); });
    }

    void line(int base, int s, int n, int axis, double k) {
        double[][] w = LINES.get();                  // 0-5 values, 6-11 left ends, 12-17 right ends, 18-23 flows
        int m1 = 1 + axis, m2 = 1 + (axis + 1) % 3, m3 = 1 + (axis + 2) % 3;
        for (int i = 0, c = base; i < n; i++, c += s) {
            double r = u[0][c], v = u[m1][c] / r, y = u[m2][c] / r, z = u[m3][c] / r;
            w[0][i] = r; w[1][i] = v; w[2][i] = y; w[3][i] = z; w[4][i] = Math.max(1, (G - 1) * (u[4][c] - .5 * r * (v * v + y * y + z * z))); w[5][i] = u[5][c] / r;
        }
        for (int i = 0, c = base; i < n; i++, c += s) {
            boolean flat = i == 0 || i == n - 1 || wall[c] || wall[c - s] || wall[c + s];
            double r = w[0][i], v = w[1][i], q = w[4][i], dr = flat ? 0 : slope(w[0], i), dv = flat ? 0 : slope(w[1], i), dp = flat ? 0 : slope(w[4], i);
            double hr = .5 * k * (v * dr + r * dv), hv = .5 * k * (v * dv + dp / r), hp = .5 * k * (v * dp + G * q * dv);
            if (r - hr - .5 * Math.abs(dr) < .01 * r || q - hp - .5 * Math.abs(dp) < .01 * q) { dr = dv = dp = hr = hv = hp = 0; }
            w[6][i] = r - .5 * dr - hr; w[12][i] = r + .5 * dr - hr;
            w[7][i] = v - .5 * dv - hv; w[13][i] = v + .5 * dv - hv;
            w[10][i] = q - .5 * dp - hp; w[16][i] = q + .5 * dp - hp;
            for (int e = 2; e < 6; e = e == 2 ? 3 : e == 3 ? 5 : 6) {
                double d = flat ? 0 : slope(w[e], i), t = .5 * k * v * d;
                w[6 + e][i] = w[e][i] - .5 * d - t; w[12 + e][i] = w[e][i] + .5 * d - t;
            }
        }
        for (int f = 0; f <= n; f++) {
            int l = f - 1, r = f, c = base + f * s;
            boolean wl = f > 0 && wall[c - s], wr = f < n && wall[c];
            if (wl && wr) { for (int e = 18; e < 24; e++) w[e][f] = 0; continue; }
            if (f == 0) l = 0; if (f == n) r = n - 1;
            if (wr) hllc(w, f, l, 12, l, 12, false, true); else if (wl) hllc(w, f, r, 6, r, 6, true, false);
            else hllc(w, f, l, f == 0 ? 6 : 12, r, f == n ? 12 : 6, false, false);
        }
        for (int i = 0, c = base; i < n; i++, c += s) if (!wall[c]) {
            double r = u[0][c] - k * (w[18][i + 1] - w[18][i]);
            u[0][c] = (float) Math.max(1e-3, r);
            u[m1][c] -= (float) (k * (w[19][i + 1] - w[19][i]));
            u[m2][c] -= (float) (k * (w[20][i + 1] - w[20][i]));
            u[m3][c] -= (float) (k * (w[21][i + 1] - w[21][i]));
            u[4][c] -= (float) (k * (w[22][i + 1] - w[22][i]));
            u[5][c] -= (float) (k * (w[23][i + 1] - w[23][i]));
        }
    }

    static double slope(double[] a, int i) {
        double l = a[i] - a[i - 1], r = a[i + 1] - a[i];
        return l * r <= 0 ? 0 : Math.abs(l) < Math.abs(r) ? l : r;
    }

    static void hllc(double[][] w, int f, int l, int lo, int r, int ro, boolean ml, boolean mr) {
        double rl = w[lo][l], ul = ml ? -w[lo + 1][l] : w[lo + 1][l], pl = w[lo + 4][l], rr = w[ro][r], ur = mr ? -w[ro + 1][r] : w[ro + 1][r], pr = w[ro + 4][r];
        double cl = Math.sqrt(G * pl / rl), cr = Math.sqrt(G * pr / rr), sl = Math.min(ul - cl, ur - cr), sr = Math.max(ul + cl, ur + cr);
        double sm = (pr - pl + rl * ul * (sl - ul) - rr * ur * (sr - ur)) / (rl * (sl - ul) - rr * (sr - ur));
        boolean left = sm >= 0;
        int i = left ? l : r, o = left ? lo : ro;
        double d = left ? rl : rr, v = left ? ul : ur, q = left ? pl : pr, y = w[o + 2][i], z = w[o + 3][i], c = w[o + 5][i], S = left ? sl : sr;
        double E = q / (G - 1) + .5 * d * (v * v + y * y + z * z), m = d * v, fm = m * v + q, fe = (E + q) * v;
        if (left ? sl < 0 : sr > 0) {
            double ds = d * (S - v) / (S - sm), es = ds * (E / d + (sm - v) * (sm + q / (d * (S - v))));
            fm += S * (ds * sm - m); fe += S * (es - E); m += S * (ds - d);
        }
        w[18][f] = m; w[19][f] = fm; w[20][f] = m * y; w[21][f] = m * z; w[22][f] = fe; w[23][f] = m * c;
    }

    double sum(int k) { double t = 0; for (int i = 0; i < wall.length; i++) if (!wall[i]) t += u[k][i]; return t * h * h * h; }

    static double ms(long from) { return (System.nanoTime() - from) / 1e6; }

    /** Free air: peak and impulse against Kinney and Graham, along an axis. */
    static void free(double h, double kg, double reach, double ball) {
        int m = (int) Math.round(reach / h), n = 2 * m + 1;
        Trial t = new Trial(n, n, n, h);
        t.parallel = true;
        t.charge(m, m, m, ball, kg);
        double scale = Math.cbrt(kg / 19.2);
        double[] rs = {3 * scale, 5 * scale, 8 * scale}, peak = new double[3], imp = new double[3];
        boolean[] done = new boolean[3];
        long from = System.nanoTime();
        int steps = 0;
        while (t.time < .035 * scale) {
            double dt = t.step(1);
            steps++;
            for (int k = 0; k < 3; k++) {
                double over = t.p(t.at(m + (int) Math.round(rs[k] / h), m, m)) - P0;
                peak[k] = Math.max(peak[k], over);
                if (over < 0 && peak[k] > 2000) done[k] = true;
                if (!done[k] && over > 0) imp[k] += over * dt;
            }
        }
        System.out.printf(Locale.ROOT, "free air %.0f kg, cell %.2f m, %d^3 cells, %d steps, %.0f ms on 4 threads:", kg, h, n, steps, ms(from));
        for (int k = 0; k < 3; k++) System.out.printf(Locale.ROOT, "  %.0f m: peak %.2f, impulse %.2f of the measured", rs[k], peak[k] / Shock.peak(rs[k], kg), imp[k] / Shock.impulse(rs[k], kg));
        System.out.println();
    }

    /** A room of 13 x 6 x 13 in rock, a tunnel of 3 x 3 x 12, the open air before it. */
    static Trial cave(boolean parallel) {
        Trial t = new Trial(33, 20, 56, 1);
        t.parallel = parallel;
        for (int z = 0; z < 32; z++) for (int y = 0; y < 20; y++) for (int x = 0; x < 33; x++) {
            boolean room = z >= 7 && z < 20 && y >= 4 && y < 10 && x >= 10 && x < 23, way = z >= 20 && y >= 4 && y < 7 && x >= 15 && x < 18;
            t.wall[t.at(x, y, z)] = !room && !way;
        }
        for (int z = 32; z < 56; z++) for (int y = 0; y < 4; y++) for (int x = 0; x < 33; x++) t.wall[t.at(x, y, z)] = true;
        t.charge(16, 6, 13, .5, 19.2);
        return t;
    }

    double inside(int k) { double s = 0; for (int z = 0; z < 32; z++) for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) { int i = at(x, y, z); if (!wall[i]) s += u[k][i]; } return s; }

    static void caves() {
        Trial t = cave(true);
        double all = t.inside(5);
        int air = 0, in = 0;
        for (int i = 0; i < t.wall.length; i++) if (!t.wall[i]) { air++; if (i < t.at(0, 0, 32)) in++; }
        System.out.printf("cave: %d cells of air, %d of them inside%n", air, in);
        // The same by two bodies of air and one hole: the cheap law.
        double V = in, A = 9, C = .7, rho = R0 + 19.2 / V, p = P0 + (G - 1) * 19.2 * TNT / V, gas = 1;
        double[] marks = {.05, .1, .25, .5, 1, 2};
        double z = 0;
        long from = System.nanoTime();
        for (double mark : marks) {
            double fast = 0;
            while (t.time < mark) { t.step(mark - t.time + 1e-9); fast = t.u[3][t.at(16, 5, 31)] / t.u[0][t.at(16, 5, 31)]; }
            for (; z < mark; z += 1e-4) {
                double x = Math.max(P0 / p, .528);
                if (p <= P0) break;
                double q = C * A * p * Math.sqrt(2 * G / (G - 1) * rho / p * (Math.pow(x, 2 / G) - Math.pow(x, (G + 1) / G)));
                gas -= gas * q * 1e-4 / (rho * V);
                p -= G * p / rho * q * 1e-4 / V;
                rho -= q * 1e-4 / V;
            }
            double q = 0;
            for (int c = 0; c < t.at(0, 0, 32); c++) if (!t.wall[c]) q += t.p(c);
            System.out.printf(Locale.ROOT, "  %.2f s: over the air's pressure %.0f kPa (two bodies: %.0f), of the charge's gas out %.0f %% (%.0f %%), in the mouth %.0f m/s, %.0f ms spent%n",
                    mark, (q / in - P0) / 1000, Math.max(0, p - P0) / 1000, 100 * (1 - t.inside(5) / all), 100 * (1 - gas), fast, ms(from));
        }
    }

    static void threads() {
        int[] sums = new int[2];
        double[] took = new double[2], mass = new double[2];
        for (int k = 0; k < 2; k++) {
            Trial t = cave(k == 1);
            for (int i = 0; i < 60; i++) t.step(1);
            t.updates = 0;
            long from = System.nanoTime();
            for (int i = 0; i < 300; i++) t.step(1);
            took[k] = t.updates / ms(from) / 1000;
            for (float[] f : t.u) sums[k] = 31 * sums[k] + Arrays.hashCode(f);
        }
        System.out.printf(Locale.ROOT, "threads: 1 thread %.1f, 4 threads %.1f million cells a second (walls counted); the same to the last bit: %b%n", took[0], took[1], sums[0] == sums[1]);
        Trial b = new Trial(97, 97, 97, 1);
        b.charge(48, 48, 48, .5, 19.2);
        double m = b.sum(0), e = b.sum(4);
        for (int i = 0; i < 40; i++) b.step(1);
        long from = System.nanoTime();
        b.updates = 0;
        for (int i = 0; i < 20; i++) b.step(1);
        double one = b.updates / ms(from) / 1000;
        System.out.printf(Locale.ROOT, "open air 97^3: 1 thread %.1f million cells a second = %.0f thousand cells of 1 m as fast as they live (343 m/s, step .45); mass kept to %.1e, energy to %.1e%n",
                one, one * 1000 / (343 / .45), Math.abs(b.sum(0) / m - 1), Math.abs(b.sum(4) / e - 1));
    }

    /** What has no way to the ground: a flood over a city of hollow towers. */
    static void flood() {
        int n = 256, up = 128;
        BitSet solid = new BitSet(n * n * up);
        for (int y = 0; y < up; y++) for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
            int a = x % 24, b = z % 24;
            if (y == 0 || a < 16 && b < 16 && (a == 0 || b == 0 || a == 15 || b == 15 || y % 4 == 0)) solid.set(x + n * (z + n * y));
        }
        int[] queue = new int[solid.cardinality()];
        for (int round = 0; round < 6; round++) {
            long from = System.nanoTime();
            BitSet seen = new BitSet(n * n * up);
            int head = 0, tail = 0;
            for (int i = 0; i < n * n; i++) { seen.set(i); queue[tail++] = i; }
            int[] by = {1, -1, n, -n, n * n, -n * n};
            while (head < tail) {
                int i = queue[head++], x = i % n, z = i / n % n;
                for (int k = 0; k < 6; k++) {
                    if (k == 0 && x == n - 1 || k == 1 && x == 0 || k == 2 && z == n - 1 || k == 3 && z == 0) continue;
                    int j = i + by[k];
                    if (j >= 0 && j < n * n * up && solid.get(j) && !seen.get(j)) { seen.set(j); queue[tail++] = j; }
                }
            }
            if (round == 5) System.out.printf(Locale.ROOT, "way to the ground: %d solid blocks in %.0f ms, 1 thread%n", tail, ms(from));
        }
    }

    /**
     * The same cave as a net: a body of air is what hangs together inside a cube of {@code b} blocks, an opening is the faces between two of them.
     * Air in an opening has weight (length between the bodies), loses the pressure of its own speed at a sharp edge, and carries what the body it leaves holds.
     */
    static void caveNet(int b) {
        Trial t = cave(false);
        int n = t.wall.length, count = 0, nx = t.nx, ny = t.ny, nz = t.nz;
        int[] of = new int[n], queue = new int[n];
        Arrays.fill(of, -1);
        double[] V = new double[n], M = new double[n], E = new double[n], Q = new double[n], P = new double[n];
        double[][] mid = new double[3][n];
        for (int s = 0; s < n; s++) if (!t.wall[s] && of[s] < 0) {
            int head = 0, tail = 0;
            queue[tail++] = s; of[s] = count;
            while (head < tail) {
                int i = queue[head++], x = i % nx, y = i / nx % ny, z = i / nx / ny;
                V[count]++; M[count] += t.u[0][i]; E[count] += t.u[4][i]; Q[count] += t.u[5][i];
                mid[0][count] += x; mid[1][count] += y; mid[2][count] += z;
                for (int k = 0; k < 6; k++) {
                    int X = x + (k == 0 ? 1 : k == 1 ? -1 : 0), Y = y + (k == 2 ? 1 : k == 3 ? -1 : 0), Z = z + (k == 4 ? 1 : k == 5 ? -1 : 0);
                    if (X < 0 || Y < 0 || Z < 0 || X >= nx || Y >= ny || Z >= nz || X / b != x / b || Y / b != y / b || Z / b != z / b) continue;
                    int j = t.at(X, Y, Z);
                    if (!t.wall[j] && of[j] < 0) { of[j] = count; queue[tail++] = j; }
                }
            }
            for (double[] m : mid) m[count] /= V[count];
            count++;
        }
        Map<Long, double[]> ways = new LinkedHashMap<>();     // area, length, flow kg/s
        for (int i = 0; i < n; i++) if (of[i] >= 0) for (int k = 0; k < 3; k++) {
            int c = k == 0 ? i % nx : k == 1 ? i / nx % ny : i / nx / ny, m = k == 0 ? nx : k == 1 ? ny : nz, j = i + (k == 0 ? 1 : k == 1 ? nx : nx * ny);
            if (c == m - 1 || of[j] < 0 || of[j] == of[i]) continue;
            int p = of[i], q = of[j];
            ways.computeIfAbsent(p * 100000L + q, w -> new double[] {0, Math.sqrt(Math.pow(mid[0][p] - mid[0][q], 2) + Math.pow(mid[1][p] - mid[1][q], 2) + Math.pow(mid[2][p] - mid[2][q], 2)), 0})[0]++;
        }
        boolean[] open = new boolean[count], in = new boolean[count];
        double all = 0, vol = 0;
        for (int i = 0; i < n; i++) if (of[i] >= 0) {
            int x = i % nx, y = i / nx % ny, z = i / nx / ny;
            if (z >= 32 && (x == 0 || x == nx - 1 || y == ny - 1 || z == nz - 1)) open[of[i]] = true;
            if (z < 32) in[of[i]] = true;
        }
        for (int i = 0; i < count; i++) { if (in[i]) { all += Q[i]; vol += V[i]; } P[i] = (G - 1) * E[i] / V[i]; }
        int mouthA = of[t.at(16, 5, 31)];
        double dt = 5e-4, time = 0;
        System.out.printf("cave as a net, cubes of %d: %d bodies of air, %d openings%n", b, count, ways.size());
        for (double mark : new double[] {.05, .1, .25, .5, 1, 2}) {
            double wind = 0;
            while (time < mark) {
                wind = 0;
                for (Map.Entry<Long, double[]> e : ways.entrySet()) {
                    int p = (int) (e.getKey() / 100000), q = (int) (e.getKey() % 100000);
                    double[] w = e.getValue();
                    int up = w[2] >= 0 ? p : q;
                    double rho = M[up] / V[up], loss = Math.abs(w[2]) / (2 * rho * w[0] * w[1]);
                    w[2] = (w[2] + dt * w[0] / w[1] * (P[p] - P[q])) / (1 + dt * loss);
                    up = w[2] >= 0 ? p : q;
                    double go = Math.min(Math.abs(w[2]) * dt / M[up], .2) * Math.signum(w[2]);
                    if (p == mouthA && !in[q] || q == mouthA && !in[p]) wind += w[2] / (M[up] / V[up] * 9);
                    double m = go * M[up], g = go * Q[up], h = go * (E[up] + P[up] * V[up]);
                    M[p] -= m; M[q] += m; Q[p] -= g; Q[q] += g; E[p] -= h; E[q] += h;
                }
                for (int i = 0; i < count; i++) {
                    if (open[i]) { M[i] = R0 * V[i]; E[i] = P0 / (G - 1) * V[i]; }
                    P[i] = (G - 1) * E[i] / V[i];
                }
                time += dt;
            }
            double over = 0, left = 0;
            for (int i = 0; i < count; i++) if (in[i]) { over += (P[i] - P0) * V[i] / vol; left += Q[i]; }
            System.out.printf(Locale.ROOT, "  %.2f s: over the air's pressure %.0f kPa, of the charge's gas out %.0f %%, in the mouth %.0f m/s%n", mark, over / 1000, 100 * (1 - left / all), wind);
        }
    }

    /** One step of pressure over a net of air bodies joined by openings (conjugate gradients, 1e-4), as a server would do each tick. */
    static void net() {
        int nx = 40, ny = 13, nz = 40, n = nx * ny * nz;
        int[] by = {1, nx, nx * ny};
        float[][] open = new float[3][n];
        Random dice = new Random(1);
        for (int i = 0; i < n; i++) {
            int x = i % nx, y = i / nx % ny, z = i / nx / ny;
            for (int k = 0; k < 3; k++) if ((k == 0 ? x < nx - 1 : k == 1 ? y < ny - 1 : z < nz - 1) && dice.nextInt(3) > 0) open[k][i] = .1f + 2 * dice.nextFloat();
        }
        for (int round = 0; round < 8; round++) {
            double[] b = new double[n], x = new double[n], r, d, q = new double[n];
            for (int i = 0; i < 40; i++) b[(i * 7919) % n] = 1e4;
            r = b.clone(); d = b.clone();
            double rr = 0, first;
            for (double v : r) rr += v * v;
            first = rr;
            int turns = 0;
            long from = System.nanoTime();
            while (rr > first * 1e-8 && turns < 500) {
                for (int i = 0; i < n; i++) q[i] = .05 * d[i];
                for (int k = 0; k < 3; k++) for (int i = 0, s = by[k]; i + s < n; i++) { double f = open[k][i] * (d[i] - d[i + s]); q[i] += f; q[i + s] -= f; }
                double dq = 0, next = 0;
                for (int i = 0; i < n; i++) dq += d[i] * q[i];
                double a = rr / dq;
                for (int i = 0; i < n; i++) { x[i] += a * d[i]; r[i] -= a * q[i]; next += r[i] * r[i]; }
                for (int i = 0; i < n; i++) d[i] = r[i] + next / rr * d[i];
                rr = next; turns++;
            }
            if (round == 7) System.out.printf(Locale.ROOT, "net: %d bodies of air, %d turns, %.1f ms a step, 1 thread%n", n, turns, ms(from));
        }
    }

    /** Parts by name: free, cave, threads, small (flood and net), and fine (cells of .25 m, half a minute). None: all but fine. */
    public static void main(String[] args) {
        Set<String> parts = new HashSet<>(args.length == 0 ? List.of("free", "cave", "threads", "small") : List.of(args));
        if (parts.contains("free")) {
            free(1, 19.2, 14, .5); free(1, 19.2, 14, .5); free(.5, 19.2, 14, .5);
            free(17.1, 19.2 * 5000, 14 * 17.1, .5 * 17.1); free(100, 19.2e6, 1400, 50);
        }
        if (parts.contains("fine")) free(.25, 19.2, 14, .5);
        if (parts.contains("cave")) caves();
        if (parts.contains("threads")) threads();
        if (parts.contains("small")) { caveNet(8); caveNet(4); flood(); net(); }
    }
}
