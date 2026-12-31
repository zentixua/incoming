import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import ua.zentix.base.api.Shock;

/**
 * What a processor carries of real air: the numbers of design-c.md. No Minecraft. From the root of the repository:
 *   javac -d /tmp/trial mod/effects/src/base/java/ua/zentix/base/api/Shock.java docs/design/laws/design-c/Trial.java
 *   java -Xmx6g -cp /tmp/trial Trial          (about 20 s; the part "fine" a minute more)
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

    /** A room of 13 x 6 x 13 m in rock, a tunnel of 3 x 3 x 12, the open air before it; {@code f} cells a metre. */
    static Trial cave(boolean parallel, int f) {
        Trial t = new Trial(33 * f, 20 * f, 56 * f, 1. / f);
        t.parallel = parallel;
        for (int z = 0; z < t.nz; z++) for (int y = 0; y < t.ny; y++) for (int x = 0; x < t.nx; x++) t.wall[t.at(x, y, z)] = rock(x / f, y / f, z / f);
        t.charge(16 * f + f / 2, 6 * f + f / 2, 13 * f + f / 2, .5, 19.2);
        return t;
    }

    static boolean rock(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x > 32 || y > 19 || z > 55) return true;
        if (z >= 32) return y < 4;
        return !(z >= 7 && z < 20 && y >= 4 && y < 10 && x >= 10 && x < 23 || z >= 20 && y >= 4 && y < 7 && x >= 15 && x < 18);
    }

    static final double[] MARKS = {.05, .1, .25, .5, 1, 2};

    /** The cave by the solver: means over the cave and over the mouth's section. */
    static void caves(int f, double until) {
        Trial t = cave(true, f);
        int end = t.at(0, 0, 32 * f);
        double all = 0;
        for (int i = 0; i < end; i++) if (!t.wall[i]) all += t.u[5][i];
        System.out.printf(Locale.ROOT, "cave by the solver, cells of %.1f m: over the air's pressure kPa / charge's gas out %% / wind in the mouth m/s%n", t.h);
        long from = System.nanoTime();
        for (double mark : MARKS) {
            if (mark > until) break;
            while (t.time < mark) t.step(mark - t.time + 1e-9);
            double q = 0, left = 0, in = 0, wind = 0;
            for (int i = 0; i < end; i++) if (!t.wall[i]) { q += t.p(i) - P0; left += t.u[5][i]; in++; }
            for (int y = 4 * f; y < 7 * f; y++) for (int x = 15 * f; x < 18 * f; x++) { int i = t.at(x, y, 32 * f - 1); wind += t.u[3][i] / t.u[0][i] / (9 * f * f); }
            System.out.printf(Locale.ROOT, "  %.2f s: %.0f / %.0f / %.0f   (%.0f ms spent)%n", mark, q / in / 1000, 100 * (1 - left / all), wind, ms(from));
        }
    }

    interface Rock { boolean at(int x, int y, int z); }

    /**
     * Air as a net: a body is what hangs together inside a cube of {@code b} blocks, an opening the faces between two. The air in an opening has weight, loses
     * the pressure of its speed only where its way widens or narrows, and carries what the body it leaves holds. Pressure and flow are solved together, so a
     * step may be longer than sound needs. A body of under an eighth of a cube joins the neighbour it opens to most widely, if {@code joins}.
     */
    static final class Net {
        final int nx, ny, nz;
        final int[] of;
        int count, ways;
        double[] V, M, E, Q, P;
        double[][] mid = new double[3][], from = new double[3][], to = new double[3][];
        int[] a, z;
        double[] area, length, loss, flow, H, c;
        boolean[] open;
        int turns;

        Net(int nx, int ny, int nz, int b, int ox, int oy, int oz, boolean joins, Rock rock) {
            this.nx = nx; this.ny = ny; this.nz = nz;
            int n = nx * ny * nz;
            of = new int[n];
            int[] queue = new int[b * b * b];
            for (int i = 0, k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int l = 0; l < nx; l++, i++) of[i] = rock.at(l, j, k) ? -2 : -1;
            for (int s = 0; s < n; s++) if (of[s] == -1) {
                int head = 0, tail = 0;
                queue[tail++] = s; of[s] = count;
                while (head < tail) {
                    int i = queue[head++], x = i % nx, y = i / nx % ny, w = i / nx / ny;
                    for (int k = 0; k < 6; k++) {
                        int X = x + (k == 0 ? 1 : k == 1 ? -1 : 0), Y = y + (k == 2 ? 1 : k == 3 ? -1 : 0), W = w + (k == 4 ? 1 : k == 5 ? -1 : 0);
                        if (X < 0 || Y < 0 || W < 0 || X >= nx || Y >= ny || W >= nz) continue;
                        if ((X + ox) / b != (x + ox) / b || (Y + oy) / b != (y + oy) / b || (W + oz) / b != (w + oz) / b) continue;
                        int j = X + nx * (Y + ny * W);
                        if (of[j] == -1) { of[j] = count; queue[tail++] = j; }
                    }
                }
                count++;
            }
            Map<Long, double[]> faces = faces();
            if (joins) {
                int[] size = new int[count], best = new int[count], into = new int[count];
                double[] most = new double[count];
                for (int i : of) if (i >= 0) size[i]++;
                for (int i = 0; i < count; i++) into[i] = i;
                for (Map.Entry<Long, double[]> e : faces.entrySet()) {
                    int p = (int) (e.getKey() / (1L << 30) / 3), q = (int) (e.getKey() % (1L << 30));
                    double w = e.getValue()[0];
                    if (w > most[p]) { most[p] = w; best[p] = q; }
                    if (w > most[q]) { most[q] = w; best[q] = p; }
                }
                for (int i = 0; i < count; i++) if (size[i] < b * b * b / 8 && most[i] > 0 && size[best[i]] >= b * b * b / 8) into[i] = best[i];
                int[] name = new int[count];
                Arrays.fill(name, -1);
                int fresh = 0;
                for (int i = 0; i < n; i++) if (of[i] >= 0) { int j = into[of[i]]; if (name[j] < 0) name[j] = fresh++; of[i] = name[j]; }
                count = fresh;
                faces = faces();
            }
            V = new double[count]; M = new double[count]; E = new double[count]; Q = new double[count]; P = new double[count]; open = new boolean[count];
            for (int k = 0; k < 3; k++) { mid[k] = new double[count]; from[k] = new double[count]; to[k] = new double[count]; Arrays.fill(from[k], 1e9); }
            for (int i = 0; i < n; i++) if (of[i] >= 0) {
                int o = of[i];
                V[o]++;
                for (int k = 0; k < 3; k++) { int x = k == 0 ? i % nx : k == 1 ? i / nx % ny : i / nx / ny; mid[k][o] += x; from[k][o] = Math.min(from[k][o], x); to[k][o] = Math.max(to[k][o], x + 1); }
            }
            for (int i = 0; i < count; i++) { for (int k = 0; k < 3; k++) mid[k][i] /= V[i]; M[i] = R0 * V[i]; P[i] = P0; E[i] = P0 / (G - 1) * V[i]; }
            ways = faces.size();
            a = new int[ways]; z = new int[ways]; area = new double[ways]; length = new double[ways]; loss = new double[ways]; flow = new double[ways]; H = new double[ways]; c = new double[ways];
            int w = 0;
            for (Map.Entry<Long, double[]> e : faces.entrySet()) {
                int k = (int) (e.getKey() / (1L << 30) % 3), p = a[w] = (int) (e.getKey() / (1L << 30) / 3), q = z[w] = (int) (e.getKey() % (1L << 30));
                double A = area[w] = e.getValue()[0];
                length[w] = Math.max(1, Math.abs(mid[k][p] - mid[k][q]));
                double narrow = Math.max(0, 1 - A * (to[k][p] - from[k][p]) / V[p]), wide = Math.max(0, 1 - A * (to[k][q] - from[k][q]) / V[q]);
                loss[w++] = .5 * (.5 * narrow + wide * wide + .5 * wide + narrow * narrow);      // the mean of both ways through
            }
        }

        /** Faces between bodies, by pair and axis. */
        Map<Long, double[]> faces() {
            Map<Long, double[]> all = new LinkedHashMap<>();
            for (int i = 0; i < of.length; i++) if (of[i] >= 0) for (int k = 0; k < 3; k++) {
                int at = k == 0 ? i % nx : k == 1 ? i / nx % ny : i / nx / ny, m = k == 0 ? nx : k == 1 ? ny : nz, j = i + (k == 0 ? 1 : k == 1 ? nx : nx * ny);
                if (at == m - 1 || of[j] < 0 || of[j] == of[i]) continue;
                all.computeIfAbsent((of[i] * 3L + k) * (1L << 30) + of[j], x -> new double[1])[0]++;
            }
            return all;
        }

        void step(double dt) {
            double[] r = new double[count], d = new double[count], q = new double[count], x = P.clone();
            for (int w = 0; w < ways; w++) {
                int p = a[w], o = z[w], up = flow[w] != 0 ? flow[w] > 0 ? p : o : P[p] >= P[o] ? p : o;
                double rho = M[up] / V[up], slow = 1 / (1 + dt * loss[w] * Math.abs(flow[w]) / (2 * rho * area[w] * length[w]));
                H[w] = (E[up] + P[up] * V[up]) / M[up];
                flow[w] *= slow;
                double g = dt * area[w] / length[w] * slow;
                c[w] = g * dt * H[w];
                double push = dt * H[w] * flow[w] + c[w] * (P[p] - P[o]);
                r[p] -= push; r[o] += push;
                H[w] = g;
            }
            double rr = 0;
            for (int i = 0; i < count; i++) { if (open[i]) r[i] = 0; d[i] = r[i]; rr += r[i] * r[i]; }
            double first = rr;
            for (turns = 0; turns < 300 && rr > 1e-8 * first && rr > 0; turns++) {
                for (int i = 0; i < count; i++) q[i] = V[i] / (G - 1) * d[i];
                for (int w = 0; w < ways; w++) { double f = c[w] * (d[a[w]] - d[z[w]]); q[a[w]] += f; q[z[w]] -= f; }
                double dq = 0, next = 0;
                for (int i = 0; i < count; i++) { if (open[i]) q[i] = 0; dq += d[i] * q[i]; }
                double s = rr / dq;
                for (int i = 0; i < count; i++) { x[i] += s * d[i]; r[i] -= s * q[i]; next += r[i] * r[i]; }
                for (int i = 0; i < count; i++) d[i] = r[i] + next / rr * d[i];
                rr = next;
            }
            double[] out = q;
            Arrays.fill(out, 0);
            for (int w = 0; w < ways; w++) { flow[w] += H[w] * (x[a[w]] - x[z[w]]); out[flow[w] > 0 ? a[w] : z[w]] += Math.abs(flow[w]) * dt; }
            double[] m = new double[count], e = new double[count], g = new double[count];
            for (int w = 0; w < ways; w++) {
                int up = flow[w] > 0 ? a[w] : z[w], down = flow[w] > 0 ? z[w] : a[w];
                double part = Math.abs(flow[w]) * dt / Math.max(M[up], out[up] / .9);       // a body never gives more than nine tenths
                double fm = part * M[up], fg = part * Q[up], fe = part * (E[up] + P[up] * V[up]);
                m[up] -= fm; m[down] += fm; g[up] -= fg; g[down] += fg; e[up] -= fe; e[down] += fe;
            }
            for (int i = 0; i < count; i++) {
                if (open[i]) continue;
                M[i] += m[i]; Q[i] += g[i]; E[i] = Math.max(.02 * P0 / (G - 1) * V[i], E[i] + e[i]);
                P[i] = (G - 1) * E[i] / V[i];
            }
        }
    }

    static void caveNet(int b, double dt, int ox, int oy, int oz, boolean joins) {
        Net t = new Net(33, 20, 56, b, ox, oy, oz, joins, Trial::rock);
        int mouth = 33 * 20 * 32;
        boolean[] in = new boolean[t.count];
        double vol = 0;
        for (int i = 0; i < t.of.length; i++) if (t.of[i] >= 0) {
            int x = i % 33, y = i / 33 % 20, z = i / 33 / 20;
            if (z >= 32 && (x == 0 || x == 32 || y == 19 || z == 55)) t.open[t.of[i]] = true;
        }
        for (int i = 0; i < t.count; i++) if (t.mid[2][i] < 31.5) { in[i] = true; vol += t.V[i]; }
        int home = t.of[16 + 33 * (6 + 20 * 13)];
        t.M[home] += 19.2; t.Q[home] += 19.2; t.E[home] += 19.2 * TNT; t.P[home] = (G - 1) * t.E[home] / t.V[home];
        StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "  cubes %d, step %.0f ms, shifted %d %d %d%s, %d bodies:", b, dt * 1000, ox, oy, oz, joins ? "" : ", slivers left", t.count));
        double time = 0;
        for (double mark : MARKS) {
            while (time < mark - 1e-6) { t.step(dt); time += dt; }
            double over = 0, left = 0, wind = 0;
            for (int i = 0; i < t.count; i++) if (in[i]) { over += (t.P[i] - P0) * t.V[i] / vol; left += t.Q[i]; }
            for (int w = 0; w < t.ways; w++) if (in[t.a[w]] != in[t.z[w]]) { int up = t.flow[w] > 0 ? t.a[w] : t.z[w]; wind += (in[t.a[w]] ? 1 : -1) * t.flow[w] * t.V[up] / t.M[up] / 9; }
            line.append(String.format(Locale.ROOT, "  %.0f/%.0f/%.0f", over / 1000, 100 * (1 - left / 19.2), wind));
        }
        System.out.println(line);
    }

    /** The same net over a town: towers of 24 storeys with rooms, doors, windows and stairs, 64 charges among them. */
    static void town() {
        int n = 320, up = 104;
        Rock rock = (x, y, z) -> {
            int p = x % 24, q = z % 24, s = y % 4;
            if (y == 0) return true;
            if (p > 16 || q > 16 || y > 97) return false;
            if (s == 0) return !(p > 1 && p < 4 && q > 1 && q < 4);
            boolean wall = p == 0 || q == 0 || p == 16 || q == 16 || p == 8 || q == 8;
            return wall && !(s < 3 && (p % 8 == 4 || q % 8 == 4));
        };
        long from = System.nanoTime();
        Net t = new Net(n, up, n, 8, 0, 0, 0, true, rock);
        double made = ms(from);
        for (int i = 0; i < 64; i++) { int c = t.of[36 + 24 * (i % 8) + n * (2 + 8 * (i % 5) + up * (36 + 24 * (i / 8)))]; if (c >= 0) { t.M[c] += 19.2; t.E[c] += 19.2 * TNT; t.P[c] = (G - 1) * t.E[c] / t.V[c]; } }
        double most = 0, sum = 0;
        for (int i = 0; i < 100; i++) { from = System.nanoTime(); t.step(.01); double c = ms(from); if (i >= 50) { sum += c; most = Math.max(most, c); } }
        System.out.printf(Locale.ROOT, "town 320 x 104 x 320: %d bodies, %d openings, made in %.0f ms; a step %.1f ms, at most %.1f, %d turns, 1 thread%n", t.count, t.ways, made, sum / 50, most, t.turns);
    }

    static void threads() {
        int[] sums = new int[2];
        double[] took = new double[2], mass = new double[2];
        for (int k = 0; k < 2; k++) {
            Trial t = cave(k == 1, 1);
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

    /** Parts by name: free, cave, threads, small (nets, town, flood), and fine (smaller cells, a minute). None: all but fine. */
    public static void main(String[] args) {
        Set<String> parts = new HashSet<>(args.length == 0 ? List.of("free", "cave", "threads", "small") : List.of(args));
        if (parts.contains("free")) {
            free(1, 19.2, 14, .5); free(1, 19.2, 14, .5); free(.5, 19.2, 14, .5);
        }
        if (parts.contains("fine")) { free(.25, 19.2, 14, .5); caves(2, .5); }
        if (parts.contains("cave")) caves(1, 2);
        if (parts.contains("threads")) threads();
        if (parts.contains("small")) {
            System.out.println("cave as a net, the same three numbers at .05, .1, .25, .5, 1, 2 s");
            for (double dt : new double[] {.001, .01, .025, .05}) caveNet(8, dt, 0, 0, 0, true);
            caveNet(4, .01, 0, 0, 0, true);
            for (int[] o : new int[][] {{4, 0, 4}, {2, 0, 6}, {5, 3, 3}, {1, 6, 7}, {7, 2, 1}}) { caveNet(8, .01, o[0], o[1], o[2], true); caveNet(8, .01, o[0], o[1], o[2], false); }
            town(); flood();
        }
    }
}
