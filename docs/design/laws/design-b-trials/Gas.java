import java.util.*;

/**
 * Trial for design-b: one gas law on open air joined into larger cells. Run: {@code java Gas.java}.
 *
 * A cell is what is connected inside a cube of S blocks, so a wall one block thick always parts two cells, whatever S is. Every cell keeps mass, momentum,
 * energy and the share of new gas; what passes between two cells goes through the open block faces they share (HLL flux, first order). S = 1 is the
 * ordinary solver on blocks and serves as the reference; it is no truth, only the finest we could ever pay for.
 */
public class Gas {
    static final double G = 1.4, P0 = 101325, R0 = 1.225;
    static final int N = 96, H = 48;

    /** Solid rock with a hall and three winding tunnels: to the side x = 0, to the side x = N, and up. Openings are numbered 1..3. */
    static boolean[] cave(long seed) {
        boolean[] open = new boolean[N * N * H];
        ball(open, 48, 20, 48, 7);
        Random r = new Random(seed);
        double[][] go = {{-1, 0, 0}, {1, 0, 0}, {0, 1, 0}};
        for (double[] g : go) {
            double x = 48, y = 20, z = 48, a = 0, b = 0;
            double wide = 1.6 + r.nextDouble() * 1.8;
            while (x > -3 && x < N + 3 && y < H + 3) {
                ball(open, x, y, z, wide);
                a = .85 * a + (r.nextDouble() - .5) * .8;
                b = .85 * b + (r.nextDouble() - .5) * .8;
                x += g[0] + (g[0] == 0 ? a : 0);
                y += g[1] * .7 + (g[1] == 0 ? .4 * a : 0);
                z += b;
                if (g[1] == 0) y = Math.max(5, Math.min(H - 8, y));
                z = Math.max(6, Math.min(N - 6, z));
                if (g[1] != 0) x = Math.max(6, Math.min(N - 6, x));
            }
        }
        return open;
    }

    static void ball(boolean[] o, double cx, double cy, double cz, double r) {
        for (int x = (int) Math.max(0, cx - r - 1); x < Math.min(N, cx + r + 2); x++)
            for (int y = (int) Math.max(0, cy - r - 1); y < Math.min(H, cy + r + 2); y++)
                for (int z = (int) Math.max(0, cz - r - 1); z < Math.min(N, cz + r + 2); z++)
                    if ((x + .5 - cx) * (x + .5 - cx) + (y + .5 - cy) * (y + .5 - cy) + (z + .5 - cz) * (z + .5 - cz) <= r * r) o[at(x, y, z)] = true;
    }

    static int at(int x, int y, int z) {
        return (y * N + z) * N + x;
    }

    /** The air of a cave in cells of S blocks. */
    static class Net {
        int n, e;
        int[] of = new int[N * N * H];
        double[] vol, open;
        int[] a, b, axis;
        double[] area;
        double[][] u, d;
        double[][] rest;
        double[] out = new double[4];
        double time;
        /** Volume that left each cell since the last look, m³. */
        double[] swell;
        long steps, cellSteps;

        Net(boolean[] o, int s) {
            Arrays.fill(of, -1);
            int[] stack = new int[s * s * s + 8];
            List<Double> v = new ArrayList<>();
            for (int by = 0; by < H; by += s) for (int bz = 0; bz < N; bz += s) for (int bx = 0; bx < N; bx += s)
                for (int y = by; y < by + s; y++) for (int z = bz; z < bz + s; z++) for (int x = bx; x < bx + s; x++) {
                    int i = at(x, y, z);
                    if (!o[i] || of[i] >= 0) continue;
                    int top = 0, count = 0;
                    stack[top++] = i;
                    of[i] = n;
                    while (top > 0) {
                        int c = stack[--top], cx = c % N, cz = c / N % N, cy = c / N / N;
                        count++;
                        if (cx > bx) top = take(o, c - 1, stack, top);
                        if (cx < bx + s - 1) top = take(o, c + 1, stack, top);
                        if (cz > bz) top = take(o, c - N, stack, top);
                        if (cz < bz + s - 1) top = take(o, c + N, stack, top);
                        if (cy > by) top = take(o, c - N * N, stack, top);
                        if (cy < by + s - 1) top = take(o, c + N * N, stack, top);
                    }
                    n++;
                    v.add((double) count);
                }
            vol = v.stream().mapToDouble(q -> q).toArray();
            // faces shared by two cells, or by a cell and the open world (cells n + 1 .. n + 3)
            HashMap<Long, int[]> f = new HashMap<>();
            for (int y = 0; y < H; y++) for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) {
                int i = of[at(x, y, z)];
                if (i < 0) continue;
                if (x == 0) add(f, n + 1, i, 0);
                if (x == N - 1) add(f, i, n + 2, 0);
                if (y == H - 1) add(f, i, n + 3, 1);
                if (x < N - 1) join(f, i, of[at(x + 1, y, z)], 0);
                if (y < H - 1) join(f, i, of[at(x, y + 1, z)], 1);
                if (z < N - 1) join(f, i, of[at(x, y, z + 1)], 2);
            }
            e = f.size();
            a = new int[e]; b = new int[e]; axis = new int[e]; area = new double[e];
            int k = 0;
            for (Map.Entry<Long, int[]> q : f.entrySet()) {
                a[k] = (int) (q.getKey() >> 32); b[k] = (int) (q.getKey() >> 2 & 0x3fffffff); axis[k] = (int) (q.getKey() & 3);
                area[k++] = q.getValue()[0];
            }
            u = new double[6][n + 4]; d = new double[6][n + 4];
            open = new double[n + 4];
            swell = new double[n + 4];
            rest = new double[3][n + 4];
            for (int i = 0; i < n + 4; i++) { u[0][i] = R0; u[4][i] = P0 / (G - 1); }
            for (int i = 0; i < e; i++) {
                open[a[i]] += area[i]; open[b[i]] += area[i];
                rest[axis[i]][a[i]] += area[i]; rest[axis[i]][b[i]] -= area[i];
            }
        }

        int take(boolean[] o, int i, int[] st, int top) {
            if (o[i] && of[i] < 0) { of[i] = n; st[top++] = i; }
            return top;
        }

        static void join(HashMap<Long, int[]> f, int i, int j, int ax) {
            if (j >= 0 && i != j) add(f, i, j, ax);
        }

        static void add(HashMap<Long, int[]> f, int i, int j, int ax) {
            f.computeIfAbsent((long) i << 32 | (long) j << 2 | ax, q -> new int[1])[0]++;
        }

        /** Energy (J) and new gas (kg) into the blocks within r of the middle of the hall. */
        void burst(double joules, double kg, double r) {
            int all = 0;
            for (int pass = 0; pass < 2; pass++)
                for (int y = 0; y < H; y++) for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) {
                    double q = Math.pow(x + .5 - 48, 2) + Math.pow(y + .5 - 20, 2) + Math.pow(z + .5 - 48, 2);
                    if (q > r * r) continue;
                    if (pass == 0) { all++; continue; }
                    int i = of[at(x, y, z)];
                    u[0][i] += kg / all / vol[i]; u[5][i] += kg / all / vol[i]; u[4][i] += joules / all / vol[i];
                }
        }

        double p(int i) {
            double r = u[0][i];
            return (G - 1) * (u[4][i] - .5 * (u[1][i] * u[1][i] + u[2][i] * u[2][i] + u[3][i] * u[3][i]) / r);
        }

        /** Bits of the new gas that go with the flow block by block and slide along walls: matter apart from pressure. */
        float[][] bit;
        int[] bitOut = new int[4];

        void bits(boolean[] o, int count, double r) {
            bit = new float[count][];
            Random q = new Random(7);
            for (int i = 0; i < count; ) {
                double x = 48 + (q.nextDouble() * 2 - 1) * r, y = 20 + (q.nextDouble() * 2 - 1) * r, z = 48 + (q.nextDouble() * 2 - 1) * r;
                if ((x - 48) * (x - 48) + (y - 20) * (y - 20) + (z - 48) * (z - 48) <= r * r) bit[i++] = new float[] {(float) x, (float) y, (float) z};
            }
        }

        void carry(boolean[] o, double dt) {
            int[] size = {N, H, N};
            for (int i = 0; i < bit.length; i++) {
                float[] p = bit[i];
                if (p == null) continue;
                int c = of[at((int) p[0], (int) p[1], (int) p[2])];
                for (int q = 0; q < 3 && p != null; q++) {
                    float was = p[q];
                    p[q] += (float) (Math.max(-.9 / dt, Math.min(.9 / dt, u[1 + q][c] / u[0][c])) * dt);
                    if (p[q] < 0 || p[q] >= size[q]) {
                        bitOut[q == 1 ? 3 : p[q] < 0 ? 1 : 2]++;
                        bit[i] = p = null;
                    } else if (!o[at((int) p[0], (int) p[1], (int) p[2])]) p[q] = was;
                }
            }
        }

        double step(double most) {
            double dt = most;
            for (int i = 0; i < n; i++) {
                double r = u[0][i], v = Math.sqrt(u[1][i] * u[1][i] + u[2][i] * u[2][i] + u[3][i] * u[3][i]) / r;
                dt = Math.min(dt, .7 * vol[i] / (open[i] * .5 + 1e-9) / (v + Math.sqrt(G * p(i) / r)));
            }
            for (double[] q : d) Arrays.fill(q, 0);
            for (int k = 0; k < e; k++) {
                int i = a[k], j = b[k], m = 1 + axis[k];
                double ri = u[0][i], rj = u[0][j], pi = p(i), pj = p(j), vi = u[m][i] / ri, vj = u[m][j] / rj;
                double ci = Math.sqrt(G * pi / ri), cj = Math.sqrt(G * pj / rj);
                double l = Math.min(0, Math.min(vi - ci, vj - cj)), h = Math.max(0, Math.max(vi + ci, vj + cj)), w = h - l, s = area[k] * dt;
                for (int q = 0; q < 6; q++) {
                    double fi = u[q][i] * vi, fj = u[q][j] * vj;
                    if (q == m) { fi += pi; fj += pj; }
                    if (q == 4) { fi += pi * vi; fj += pj * vj; }
                    double g = s * (h * fi - l * fj + h * l * (u[q][j] - u[q][i])) / w;
                    d[q][i] -= g; d[q][j] += g;
                    if (q == 0) { double v = g / (g > 0 ? ri : rj); swell[i] += v; swell[j] -= v; }
                    if (q == 5) { if (i > n) out[i - n] -= g; if (j > n) out[j - n] += g; }
                }
            }
            for (int i = 0; i < n; i++) {
                double pi = p(i);
                // the walls hold what the open faces do not: air at rest stays at rest
                for (int q = 0; q < 3; q++) d[1 + q][i] += dt * pi * rest[q][i];
                for (int q = 0; q < 6; q++) u[q][i] += d[q][i] / vol[i];
            }
            time += dt; steps++; cellSteps += n;
            return dt;
        }
    }

    /**
     * The flow block by block, from what the wide cells know: each cell's swelling is shared by its blocks, and the air goes the way of least resistance to
     * the openings (a potential, by conjugate gradients). Bits cross open faces only.
     */
    static class Flow {
        final int[] block, id = new int[N * N * H];
        final int[][] side;
        final double[] phi;
        final float[][] bit;
        final int[] out = new int[4];
        long nanos;
        int rounds;

        Flow(boolean[] o, float[][] from) {
            block = java.util.stream.IntStream.range(0, o.length).filter(i -> o[i]).toArray();
            Arrays.fill(id, -1);
            for (int i = 0; i < block.length; i++) id[block[i]] = i;
            side = new int[6][block.length];
            for (int i = 0; i < block.length; i++) {
                int c = block[i], x = c % N, z = c / N % N, y = c / N / N;
                side[0][i] = x == 0 ? -2 : id[c - 1]; side[1][i] = x == N - 1 ? -2 : id[c + 1];
                side[2][i] = y == 0 ? -1 : id[c - N * N]; side[3][i] = y == H - 1 ? -2 : id[c + N * N];
                side[4][i] = z == 0 ? -1 : id[c - N]; side[5][i] = z == N - 1 ? -1 : id[c + N];
            }
            phi = new double[block.length];
            bit = Arrays.stream(from).map(float[]::clone).toArray(float[][]::new);
        }

        void times(double[] p, double[] r) {
            for (int i = 0; i < p.length; i++) {
                double s = 0;
                for (int k = 0; k < 6; k++) { int j = side[k][i]; if (j >= 0) s += p[i] - p[j]; else if (j == -2) s += 2 * p[i]; }
                r[i] = s;
            }
        }

        void go(Net g, double dt) {
            long t0 = System.nanoTime();
            int n = block.length;
            double[] r = new double[n], q = new double[n], d = new double[n];
            times(phi, q);
            double rr = 0, bb = 0;
            for (int i = 0; i < n; i++) {
                int c = g.of[block[i]];
                double b = g.swell[c] / g.vol[c] / dt;
                r[i] = d[i] = b - q[i]; rr += r[i] * r[i]; bb += b * b;
            }
            for (int k = 0; k < 400 && rr > 1e-4 * bb; k++, rounds++) {
                times(d, q);
                double dq = 0, was = rr;
                for (int i = 0; i < n; i++) dq += d[i] * q[i];
                double a = rr / dq;
                rr = 0;
                for (int i = 0; i < n; i++) { phi[i] += a * d[i]; r[i] -= a * q[i]; rr += r[i] * r[i]; }
                for (int i = 0; i < n; i++) d[i] = r[i] + rr / was * d[i];
            }
            Arrays.fill(g.swell, 0);
            for (int b = 0; b < bit.length; b++) {
                double left = dt;
                float[] p = bit[b];
                while (p != null && left > 0) {
                    int c = id[at((int) p[0], (int) p[1], (int) p[2])];
                    double[] v = new double[3];
                    double top = 1e-9;
                    for (int k = 0; k < 3; k++) {
                        double f = p[k] - (int) p[k];
                        v[k] = -(1 - f) * out(2 * k, c) + f * out(2 * k + 1, c);
                        top = Math.max(top, Math.abs(v[k]));
                    }
                    double t = Math.min(left, .3 / top);
                    left -= t;
                    for (int k = 0; k < 3 && p != null; k++) {
                        float was = p[k];
                        p[k] += (float) (v[k] * t);
                        if (p[k] < 0 || p[k] >= (k == 1 ? H : N)) { out[k == 1 ? 3 : p[k] < 0 ? 1 : 2]++; bit[b] = p = null; }
                        else if (id[at((int) p[0], (int) p[1], (int) p[2])] < 0) p[k] = was;
                    }
                }
            }
            nanos += System.nanoTime() - t0;
        }

        double out(int k, int c) {
            int j = side[k][c];
            return j >= 0 ? phi[c] - phi[j] : j == -2 ? 2 * phi[c] : 0;
        }
    }

    public static void main(String[] x) {
        double seconds = 1.5;
        System.out.println("A burst in a hall with three tunnels: gas out of the openings in 1.5 s: by the cells themselves (mixed), by bits with each cell's one speed, and by bits with the flow rebuilt on blocks");
        new Net(cave(1), 8); // warm
        int seeds = x.length > 0 ? Integer.parseInt(x[0]) : 4;
        java.util.stream.IntStream.range(0, 2 * seeds).parallel().mapToObj(c -> one(c / 2 + 1, c % 2 == 0 ? 50 : 500, seconds)).forEachOrdered(System.out::print);
        System.out.println("The same 209 MJ given over a time: highest pressure on the hall's wall (blocks as they are, S = 1)");
        java.util.Arrays.stream(new double[] {0, .003, .01, .03, .1, .3}).parallel().mapToObj(Gas::slow).forEachOrdered(System.out::print);
    }

    static String slow(double over) {
        Net g = new Net(cave(1), 1);
        double given = 0, top = 0;
        int wall = g.of[at(48, 20, 54)];
        while (g.time < over + .1) {
            double now = over == 0 ? 1 : Math.min(1, (g.time + 1e-4) / over);
            if (now > given) g.burst(209e6 * (now - given), 50 * (now - given), 2.5);
            given = now;
            g.step(1e-3);
            top = Math.max(top, g.p(wall) - P0);
        }
        return String.format(Locale.ROOT, "over %.3f s: %.0f kPa%n", over, top / 1000);
    }

    static String one(int seed, double kg, double seconds) {
        StringBuilder say = new StringBuilder();
        boolean[] o = cave(seed);
        for (int s : new int[] {1, 2, 4, 8}) {
            long t0 = System.nanoTime();
            Net g = new Net(o, s);
            double build = (System.nanoTime() - t0) / 1e6;
            g.burst(4.184e6 * kg, kg, 2.5);
            g.bits(o, 2000, 2.5);
            Flow f = new Flow(o, g.bit);
            double look = 0, top = 0;
            int wall = g.of[at(48, 20, 54)];
            int hall = g.of[at(48, 25, 48)];
            double imp = 0, run = 0;
            StringBuilder way = new StringBuilder();
            double next = .25;
            while (g.time < seconds) {
                t0 = System.nanoTime();
                double dt = g.step(.01);
                run += (System.nanoTime() - t0) / 1e6;
                g.carry(o, dt);
                top = Math.max(top, g.p(wall) - P0);
                if (g.time - look >= .02) { f.go(g, g.time - look); look = g.time; }
                imp += dt * Math.max(0, g.p(hall) - P0);
                if (g.time >= next && next < 1) {
                    way.append(String.format(Locale.ROOT, " %4.0f", (g.p(hall) - P0) / 1000));
                    next += .25;
                }
            }
            double in = 0;
            for (int i = 0; i < g.n; i++) in += g.u[5][i] * g.vol[i];
            double all = g.out[1] + g.out[2] + g.out[3], b = 100. / g.bit.length;
            say.append(String.format(Locale.ROOT, "cave %d %3.0f MJ S=%d cells %5d | mixed out %4.1f%% | bits by the cell's speed %4.1f%% | bits by flow on blocks %4.1f%% (%4.1f %4.1f %4.1f), %4.0f ms | wall peak %4.0f kPa | account %7.0e | hall kPa at .25 .5 .75 s:%s, impulse %3.0f kPa*s | build %4.1f ms, run %5.0f ms, %.0f ns a cell-step%n",
                    seed, 4.184 * kg, s, g.n, 100 * all / kg, b * (g.bitOut[1] + g.bitOut[2] + g.bitOut[3]), b * (f.out[1] + f.out[2] + f.out[3]), b * f.out[1], b * f.out[2], b * f.out[3], f.nanos / 1e6, top / 1000, (in + all - kg) / kg, way, imp / 1000, build, run, run * 1e6 / g.cellSteps));
        }
        return say.toString();
    }
}
