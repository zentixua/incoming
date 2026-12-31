import java.util.*;
import java.util.stream.IntStream;

/**
 * Trial for design-a.md, no part of the mod. The gas law of Gas.java ("sound") on chambers: a chamber is the connected air inside a cube of b blocks, two chambers
 * meet by the open area counted from the blocks, so a wall thinner than the cube still parts two rooms. b = 1 is Gas.java itself. Run: java Rooms.java cave|narrow|house|many
 */
public class Rooms {
    static final double G = 1.4, P0 = 101325, R0 = 1.225, TNT = 4.184e6;
    final int nx, ny, nz, b; final boolean[] solid; int[] of; int n; double[] vol; double[][] shut; // shut: closed area by side, 6 a chamber
    int[] first, to; byte[] side; double[] area; double[][] u, v; double[] p, c; boolean[] rim; double[] rimArea; byte[] rimSide;
    int mouthX = -1; double out, outSmoke; long steps;

    Rooms(int nx, int ny, int nz, int b, java.util.function.IntPredicate wall) { this.nx = nx; this.ny = ny; this.nz = nz; this.b = b; solid = new boolean[nx * ny * nz]; for (int i = 0; i < solid.length; i++) solid[i] = wall.test(i); chambers(); }
    int x(int i) { return i % nx; } int y(int i) { return i / nx % ny; } int z(int i) { return i / nx / ny; }
    int next(int i, int s) { int d = s >> 1, e = (s & 1) * 2 - 1, q = d == 0 ? x(i) : d == 1 ? y(i) : z(i), m = d == 0 ? nx : d == 1 ? ny : nz; return q + e < 0 || q + e >= m ? -1 : i + e * (d == 0 ? 1 : d == 1 ? nx : nx * ny); }
    boolean together(int i, int j) { return x(i) / b == x(j) / b && y(i) / b == y(j) / b && z(i) / b == z(j) / b; }
    void chambers() {
        of = new int[solid.length]; Arrays.fill(of, -1); int m = 0; ArrayDeque<Integer> go = new ArrayDeque<>();
        for (int i = 0; i < of.length; i++) if (!solid[i] && of[i] < 0) { of[i] = m; go.add(i); while (!go.isEmpty()) { int k = go.poll(); for (int s = 0; s < 6; s++) { int j = next(k, s); if (j >= 0 && !solid[j] && of[j] < 0 && together(k, j)) { of[j] = m; go.add(j); } } } m++; }
        // a sliver that leads nowhere goes to its one neighbour, or it would set the step of all; one that joins two chambers is a passage and stays
        double[] w = new double[m]; for (int o : of) if (o >= 0) w[o]++;
        int[] into = new int[m]; for (int i = 0; i < m; i++) into[i] = i;
        List<Map<Integer, Integer>> near = new ArrayList<>(); for (int i = 0; i < m; i++) near.add(new TreeMap<>());
        for (int i = 0; i < of.length; i++) if (of[i] >= 0) for (int s = 0; s < 6; s++) { int j = next(i, s); if (j >= 0 && of[j] >= 0 && of[j] != of[i]) near.get(of[i]).merge(of[j], 1, Integer::sum); }
        for (int i = 0; i < m; i++) if (w[i] < b * b * b / 4.0 && near.get(i).size() == 1) { int best = -1, most = 0; for (var e : near.get(i).entrySet()) if (e.getValue() > most && root(into, e.getKey()) != i) { most = e.getValue(); best = e.getKey(); } if (best >= 0) into[i] = best; }
        int[] name = new int[m]; Arrays.fill(name, -1); n = 0; for (int i = 0; i < m; i++) { int r = root(into, i); if (name[r] < 0) name[r] = n++; } for (int i = 0; i < of.length; i++) if (of[i] >= 0) of[i] = name[root(into, of[i])];
        vol = new double[n]; shut = new double[6][n]; rimArea = new double[n * 6]; List<Map<Integer, Double>> open = new ArrayList<>(); for (int i = 0; i < n; i++) open.add(new TreeMap<>());
        for (int i = 0; i < of.length; i++) if (of[i] >= 0) { int o = of[i]; vol[o]++; for (int s = 0; s < 6; s++) { int j = next(i, s); if (j < 0) rimArea[o * 6 + s]++; else if (of[j] < 0) shut[s][o]++; else if (of[j] != o) open.get(o).merge(of[j] * 6 + s, 1.0, Double::sum); } }
        int e = open.stream().mapToInt(Map::size).sum(); first = new int[n + 1]; to = new int[e]; side = new byte[e]; area = new double[e]; int k = 0; for (int i = 0; i < n; i++) { first[i] = k; for (var f : open.get(i).entrySet()) { to[k] = f.getKey() / 6; side[k] = (byte) (f.getKey() % 6); area[k++] = f.getValue(); } } first[n] = k;
        u = new double[6][n]; v = new double[6][n]; p = new double[n]; c = new double[n]; Arrays.fill(u[0], R0); Arrays.fill(u[4], P0 / (G - 1));
    }
    static int root(int[] into, int i) { for (int k = 0; into[i] != i && k < 64; k++) i = into[i]; return i; }
    /** Flux of k out of i to j (or to its own state beyond the rim) by side s. */
    void flux(int i, int j, int s, double[] f) { int d = s >> 1; double e = (s & 1) * 2 - 1, ul = e * u[1 + d][i] / u[0][i], ur = e * u[1 + d][j] / u[0][j], sl = Math.min(ul - c[i], ur - c[j]), sr = Math.max(ul + c[i], ur + c[j]);
        for (int k = 0; k < 6; k++) { double fl = ul * u[k][i] + (k == 1 + d ? e * p[i] : k == 4 ? p[i] * ul : 0), fr = ur * u[k][j] + (k == 1 + d ? e * p[j] : k == 4 ? p[j] * ur : 0); f[k] = sl >= 0 ? fl : sr <= 0 ? fr : (sr * fl - sl * fr + sl * sr * (u[k][j] - u[k][i])) / (sr - sl); } f[1 + d] -= e * p[i]; }
    double step(double most) { steps++; IntStream.range(0, n).parallel().forEach(i -> { p[i] = Math.max(1, (G - 1) * (u[4][i] - .5 * (u[1][i] * u[1][i] + u[2][i] * u[2][i] + u[3][i] * u[3][i]) / u[0][i])); c[i] = Math.sqrt(G * p[i] / u[0][i]); });
        double dt = Math.min(most, .8 * IntStream.range(0, n).parallel().mapToDouble(i -> { double a = 0; for (int k = first[i]; k < first[i + 1]; k++) { int d = side[k] >> 1, j = to[k]; a += area[k] * Math.max(Math.abs(u[1 + d][i]) / u[0][i] + c[i], Math.abs(u[1 + d][j]) / u[0][j] + c[j]); }
            for (int s = 0; s < 6; s++) a += (shut[s][i] + rimArea[i * 6 + s]) * (Math.abs(u[1 + (s >> 1)][i]) / u[0][i] + c[i]); return vol[i] / a; }).min().getAsDouble());
        IntStream.range(0, (n + 255) / 256).parallel().forEach(q -> { double[] f = new double[6]; for (int i = q * 256; i < Math.min(n, q * 256 + 256); i++) { for (int k = 0; k < 6; k++) v[k][i] = u[k][i]; double h = dt / vol[i];
            for (int k = first[i]; k < first[i + 1]; k++) { flux(i, to[k], side[k], f); for (int m = 0; m < 6; m++) v[m][i] -= h * area[k] * f[m]; }
            for (int s = 0; s < 6; s++) { double a = rimArea[i * 6 + s]; if (a > 0) { flux(i, i, s, f); for (int m = 0; m < 6; m++) v[m][i] -= h * a * f[m]; } double w = shut[s][i]; if (w > 0) { int d = s >> 1; double e = (s & 1) * 2 - 1, un = e * u[1 + d][i] / u[0][i]; v[1 + d][i] -= h * w * e * u[0][i] * un * (un + c[i]); } } } });
        double[][] t = u; u = v; v = t; return dt; }
    double inside(int k, int x1) { double[] w = new double[n]; for (int i = 0; i < of.length; i++) if (of[i] >= 0 && x(i) < x1) w[of[i]]++; double m = 0; for (int i = 0; i < n; i++) m += u[k][i] * w[i]; return m; }
    void put(int x, int y, int z, double reach, double joules, double kg) { List<Integer> in = new ArrayList<>(); for (int i = 0; i < of.length; i++) if (of[i] >= 0 && Math.hypot(Math.hypot(x(i) - x, y(i) - y), z(i) - z) <= reach) in.add(of[i]); for (int o : in) { u[4][o] += joules / in.size() / vol[o]; u[0][o] += kg / in.size() / vol[o]; u[5][o] += kg / in.size() / vol[o]; } }

    static void run(String name, Rooms g, int edge, int mx, int my, int mz, double end) { double t = 0, wind = 0, push = 0, m0 = g.inside(0, edge), s0 = g.inside(5, edge); int o = g.of[mx + g.nx * (my + g.ny * mz)], k = 0; double[] marks = {.1, .25, .5, 1, 2}; StringBuilder b = new StringBuilder(); long t0 = System.nanoTime();
        while (t < end) { double dt = g.step(.05); t += dt; double w = g.u[1][o] / g.u[0][o]; wind = Math.max(wind, w); push += dt * Math.abs(w) * w * g.u[0][o] / 2;
            if (k < 5 && t >= marks[k]) b.append(String.format(Locale.ROOT, "  %.2fs %.0f/%.1f", marks[k++], m0 - g.inside(0, edge), s0 - g.inside(5, edge))); }
        System.out.printf(Locale.ROOT, "%s b=%d: %d chambers, %d steps, %.0f ms; wind in the passage to %.0f m/s, its push %.0f Pa s; kg gas/smoke out:%s%n", name, g.b, g.n, g.steps, (System.nanoTime() - t0) / 1e6, wind, push, b); }
    static Rooms cave(int b, int high, int wide) { int X = 56, Y = 24; Rooms g = new Rooms(X, Y, 24, b, i -> { int x = i % X, y = i / X % Y, z = i / X / Y; return x < 34 && !(x >= 4 && x < 16 && y >= 4 && y < 10 && z >= 6 && z < 18) && !(x >= 16 && y >= 4 && y < 4 + high && z >= 10 && z < 10 + wide); }); g.put(9, 6, 12, 1.5, 19.2 * TNT, 19.2); return g; }
    /** Two rooms with a wall one block thick between them, not on a cube's edge; the only door is in the far room. */
    static Rooms house(int b, boolean door) { int X = 48, Y = 16; Rooms g = new Rooms(X, Y, 24, b, i -> { int x = i % X, y = i / X % Y, z = i / X / Y; if (y == 0) return true; if (x < 3 || x > 19 || z < 5 || z > 15 || y > 5) return false; if (x == 19 && door && y < 3 && (z == 10 || z == 9)) return false;
            if (x == 11 && z > 5 && z < 15 && y < 5) return !(y < 3 && z == 7); return x == 3 || x == 19 || z == 5 || z == 15 || y == 5; }); g.put(7, 2, 10, 1.5, 1.2 * TNT, 1.2); return g; }
    /** Thirty caves at once on two threads, a thread a cave: how long two seconds of the game take. */
    static void many(int b) { long t0 = System.nanoTime(); List<Rooms> all = new ArrayList<>(); for (int i = 0; i < 30; i++) all.add(cave(b, 3, 3)); long t1 = System.nanoTime();
        try (var pool = new java.util.concurrent.ForkJoinPool(2)) { pool.submit(() -> all.parallelStream().forEach(g -> { double t = 0; while (t < 2) t += g.step(.05); })).join(); }
        System.out.printf(Locale.ROOT, "30 caves b=%d on 2 threads: 2 s of the game in %.1f s, chambers made in %.2f s%n", b, (System.nanoTime() - t1) / 1e9, (t1 - t0) / 1e9); }
    public static void main(String[] a) { String w = a.length == 0 ? "cave" : a[0];
        if (w.equals("cave")) for (int b : new int[] {1, 2, 3, 4, 8}) run("cave", cave(b, 3, 3), 34, 25, 5, 11, 2);
        if (w.equals("narrow")) for (int b : new int[] {1, 2, 4, 8}) run("cave, passage 1 x 2", cave(b, 2, 1), 34, 25, 4, 10, 2);
        if (w.equals("many")) for (int b : new int[] {4, 4, 2}) many(b);
        if (w.equals("house")) for (int b : new int[] {1, 2, 4, 8}) run("house", house(b, true), 20, 19, 1, 10, 2);
        if (w.equals("house")) for (int b : new int[] {1, 2, 4, 8}) run("house without a door", house(b, false), 20, 20, 1, 10, .5); }
}
