import java.util.*;

/**
 * A liquid by the air's own words: pieces, openings, and it goes from high to low pressure. A piece is the run of open blocks over one floor in one column; the opening to its neighbour is the height they share. The head of a
 * piece is its surface and the gas that presses on it; a piece filled to its ceiling presses on by a narrow slot over it (Preissmann 1961, as sewers are worked out), so nothing is solved and nothing is a special case.
 * Flow through an opening gathers by the difference of heads (virtual pipes: O'Brien and Hodgins 1995, Mei 2007), brings its own motion along and loses it where it widens (Borda and Carnot).
 */
final class Liquid {
    static final double G = 9.81, P0 = 101325, C = 40, SLOT = G / C / C, RUB = .03;
    final int n, m;
    final double rho, cling, dt;
    /** Floor and ceiling, m; m3 in it; gas over the world's, Pa. */
    final double[] low, top, v, gas;
    final int[] x, z, a, b;
    /** Through each opening from a to b, m/s and the height it has wetted, m; the opening behind a and the one beyond b, or -1. */
    final double[] u, d, sill, lintel;
    final int[][] of;
    final int[] back, on;
    double time;
    /** What still hangs on a floor, m. */
    interface Rock { boolean solid(int x, int y, int z); }

    Liquid(int nx, int ny, int nz, Rock r, double rho, double cling, double fine) {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) for (int y = 0; y < ny; y++) if (!r.solid(i, y, k)) { int t = y; while (t < ny && !r.solid(i, t, k)) t++; p.add(new double[]{i, k, y, t == ny ? 1e6 : t}); y = t; }
        n = p.size(); this.rho = rho; this.cling = cling / rho;
        low = new double[n]; top = new double[n]; v = new double[n]; gas = new double[n]; x = new int[n]; z = new int[n];
        Map<Long, List<Integer>> at = new HashMap<>();
        for (int i = 0; i < n; i++) { double[] q = p.get(i); x[i] = (int) q[0]; z[i] = (int) q[1]; low[i] = q[2]; top[i] = q[3]; at.computeIfAbsent(x[i] * 100000L + z[i], k -> new ArrayList<>()).add(i); }
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < n; i++) for (int s = 0; s < 2; s++) for (int j : at.getOrDefault((x[i] + 1 - s) * 100000L + z[i] + s, List.of())) if (Math.min(top[i], top[j]) > Math.max(low[i], low[j])) l.add(new int[]{i, j, s});
        m = l.size(); a = new int[m]; b = new int[m]; u = new double[m]; d = new double[m]; sill = new double[m]; lintel = new double[m]; back = new int[m]; on = new int[m]; of = new int[n][];
        List<List<Integer>> each = new ArrayList<>(); for (int i = 0; i < n; i++) each.add(new ArrayList<>());
        for (int e = 0; e < m; e++) { a[e] = l.get(e)[0]; b[e] = l.get(e)[1]; sill[e] = Math.max(low[a[e]], low[b[e]]); lintel[e] = Math.min(top[a[e]], top[b[e]]); each.get(a[e]).add(e); each.get(b[e]).add(e); }
        for (int i = 0; i < n; i++) of[i] = each.get(i).stream().mapToInt(q -> q).toArray();
        for (int e = 0; e < m; e++) { back[e] = on[e] = -1; for (int f : of[a[e]]) if (b[f] == a[e] && l.get(f)[2] == l.get(e)[2] && sill[f] < lintel[e]) back[e] = f; for (int f : of[b[e]]) if (a[f] == b[e] && l.get(f)[2] == l.get(e)[2] && sill[f] < lintel[e]) on[e] = f; }
        dt = .2 / C * fine;
    }
    int at(int px, int pz, double y) { for (int i = 0; i < n; i++) if (x[i] == px && z[i] == pz && y >= low[i] && y < top[i]) return i; return -1; }
    double level(int i) { double h = top[i] - low[i]; return v[i] <= h ? low[i] + v[i] : top[i] + (v[i] - h) / SLOT; }
    double head(int i) { return level(i) + gas[i] / rho / G; }

    void step() {
        double[] w = new double[m], give = new double[n], now = v.clone();
        for (int e = 0; e < m; e++) {
            int i = a[e], j = b[e];
            double hi = level(i), hj = level(j), gi = gas[i] / rho / G, gj = gas[j] / rho / G, si = Math.max(hi, sill[e]), sj = Math.max(hj, sill[e]);
            double q = G * (si + (hi > sill[e] ? gi : gas[j] / rho / G) - sj - (hj > sill[e] ? gj : gi)), c = u[e];
            double l = back[e] >= 0 && d[back[e]] > 0 ? u[back[e]] : 0, r = on[e] >= 0 && d[on[e]] > 0 ? u[on[e]] : 0;
            // along a stream speed turns into pressure and back (Bernoulli): what comes from behind against what goes on
            if (c >= 0 && l > 0) q += .5 * l * l; if (c <= 0 && r < 0) q -= .5 * r * r;
            int up = c > 0 || c == 0 && q > 0 ? i : j, to = up == i ? j : i;
            double deep = Math.min(Math.max(level(up), sill[e]), lintel[e]) - sill[e], full = Math.min(Math.max(level(to), sill[e]), lintel[e]) - sill[e];
            // an opening lower than the piece it leads out of costs half its motion again (a sharp edge)
            double wide = Math.max(1e-9, Math.min(v[up], top[up] - low[up])), lost = .5 + .25 * (1 - Math.min(1, Math.max(deep, 1e-9) / Math.max(wide, deep)));
            c += dt * q; c /= 1 + dt * (RUB / Math.max(.05, Math.min(1, deep)) + lost) * Math.abs(c);
            up = c > 0 ? i : j;
            deep = Math.min(Math.max(level(up), sill[e]), lintel[e]) - sill[e];
            if (deep <= cling) { c = 0; deep = 0; }
            w[e] = c; d[e] = deep; give[up] += Math.abs(c) * deep * dt;
        }
        for (int e = 0; e < m; e++) if (w[e] != 0) {
            int up = w[e] > 0 ? a[e] : b[e], to = w[e] > 0 ? b[e] : a[e];
            double q = Math.abs(w[e]) * d[e] * dt, has = Math.max(0, v[up] - cling);
            if (give[up] > has) { q *= has / give[up]; }
            now[up] -= q; now[to] += q;
        }
        System.arraycopy(now, 0, v, 0, n); System.arraycopy(w, 0, u, 0, m);
        time += dt;
    }
    double all() { double s = 0; for (double q : v) s += q; return s; }

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        for (double fine : new double[]{1, .5, .25}) { System.out.println("step x " + fine); dam(4, fine); dam(8, fine); vessels(fine); hole(fine); pressed(fine); wall(fine); turned(fine); film(fine); stairs(fine); }
    }
    static void dam(int h, double fine) {
        Liquid l = new Liquid(240, 20, 1, (x, y, z) -> false, 1000, 1, fine);
        for (int i = 0; i < l.n; i++) if (l.x[i] < 100) l.v[i] = h;
        double was = l.all(), m1 = 0, m2 = 0; int front = 100;
        while (l.time < 2) l.step();
        for (int i = 0; i < l.n; i++) if (l.x[i] >= 100) m1 += l.v[i];
        while (l.time < 3.5) l.step();
        for (int i = 0; i < l.n; i++) if (l.x[i] >= 100) { m2 += l.v[i]; if (l.v[i] > .03 * h) front = l.x[i]; }
        double c = Math.sqrt(G * h);
        System.out.printf("  dam %d m: past it go %.1f m2/s (Ritter %.1f), depth there %.2f m (%.2f), front at %d m after 3.5 s (measured fronts 1.4 to 1.7 c: %.0f to %.0f); amount off by %.0e%n", h, (m2 - m1) / 1.5, 8 / 27. * h * c, l.v[l.at(100, 0, 0)], 4 / 9. * h, front - 100, 1.4 * c * 3.5, 1.7 * c * 3.5, l.all() / was - 1);
    }
    static void vessels(double fine) {
        Liquid l = new Liquid(7, 16, 1, (x, y, z) -> !(x == 1 || x == 5 || y == 0 && x > 1 && x < 5), 1000, 1, fine);
        for (int i = 0; i < l.n; i++) l.v[i] = l.x[i] == 1 ? 11 : 1;
        double was = l.all(), low = 99, high = 0;
        while (l.time < 60) { l.step(); if (l.time > 50) { double q = l.v[l.at(5, 0, 0)]; low = Math.min(low, q); high = Math.max(high, q); } }
        System.out.printf("  two shafts joined below, 11 and 1 m: after 50 s the second stands between %.2f and %.2f (level: 6); amount off by %.0e%n", low, high, l.all() / was - 1);
    }
    static void hole(double fine) {
        Liquid l = new Liquid(30, 12, 9, (x, y, z) -> x == 8 && !(y == 0 && z == 4), 1000, 1, fine);
        for (int i = 0; i < l.n; i++) if (l.x[i] < 8) l.v[i] = 8;
        while (l.time < 1) l.step(); double m = part(l); while (l.time < 3) l.step();
        System.out.printf("  a hole of 1 m2 at the foot of a tank 8 m deep: %.1f m3/s (sqrt(2 g h) %.1f; through a sharp hole 0.6 of it, %.1f; through a short pipe 0.8, %.1f)%n", (m - part(l)) / 2, Math.sqrt(2 * G * 7), .6 * Math.sqrt(2 * G * 7), .8 * Math.sqrt(2 * G * 7));
    }
    private static double part(Liquid l) { double s = 0; for (int i = 0; i < l.n; i++) if (l.x[i] < 8) s += l.v[i]; return s; }
    static void pressed(double fine) {
        Liquid l = new Liquid(9, 20, 1, (x, y, z) -> !(x >= 1 && x <= 5 && y < 10 || x == 6 && y == 0 || x == 7), 1000, 1, fine);
        for (int i = 0; i < l.n; i++) l.v[i] = l.x[i] <= 5 ? 5 : l.x[i] == 6 ? 1 : 0;
        double p = P0 + 120e3, sum = 0, want = 0; int k = 0;
        while (l.time < 90) { double in = 0; for (int i = 0; i < l.n; i++) if (l.x[i] <= 5) in += l.v[i]; double over = p * 25 / (50 - in) - P0; for (int i = 0; i < l.n; i++) if (l.x[i] <= 5) l.gas[i] = over; l.step(); if (l.time > 60) { sum += l.v[l.at(7, 0, 0)] - in / 5; want += over / 1000 / G; k++; } }
        System.out.printf("  gas of 120 kPa over a shut tank drives it up a pipe: %.2f m over the tank's level, its pressure carries %.2f%n", sum / k, want / k);
    }
    static void wall(double fine) {
        Liquid l = new Liquid(60, 20, 1, (x, y, z) -> false, 1000, 1, fine);
        for (int i = 0; i < l.n; i++) if (l.x[i] < 30) l.v[i] = 6;
        double most = 0, still = 0; int k = 0, e = l.at(59, 0, 0);
        while (l.time < 90) { l.step(); double f = .5 * 1000 * G * l.v[e] * l.v[e]; most = Math.max(most, f); if (l.time > 70) { still += f; k++; } }
        System.out.printf("  a flood from 6 m deep meets a wall 30 m off: at most %.0f kN a metre by its depth there (6 m standing: 177), at rest %.0f (3 m: 44)%n", most / 1e3, still / k / 1e3);
    }
    static void turned(double fine) {
        Liquid p = new Liquid(21, 5, 13, (x, y, z) -> x == 9 && z < 8, 900, 1, fine), q = new Liquid(13, 5, 21, (x, y, z) -> z == 9 && x < 8, 900, 1, fine);
        for (int i = 0; i < p.n; i++) if (p.x[i] > 1 && p.x[i] < 6 && p.z[i] > 2 && p.z[i] < 8) p.v[i] = 4;
        for (int i = 0; i < q.n; i++) if (q.z[i] > 1 && q.z[i] < 6 && q.x[i] > 2 && q.x[i] < 8) q.v[i] = 4;
        while (p.time < 5) { p.step(); q.step(); }
        double most = 0; for (int i = 0; i < p.n; i++) most = Math.max(most, Math.abs(p.v[i] - q.v[q.at(p.z[i], p.x[i], 0)]));
        System.out.printf("  the same pool turned by a quarter: at most %.0e m apart%n", most);
    }
    static void film(double fine) {
        Liquid l = new Liquid(41, 2, 41, (x, y, z) -> false, 750, 1, fine); l.v[l.at(20, 20, 0)] = 200 / 750.;
        while (l.time < 30) l.step();
        int c = 0; double most = 0; for (double q : l.v) { if (q > 1e-9) c++; most = Math.max(most, q); }
        System.out.printf("  200 kg of fuel on a floor: %d m2 wet after 30 s, at most %.1f kg/m2%n", c, most * 750);
    }
    static void stairs(double fine) {
        Liquid l = new Liquid(14, 12, 3, (x, y, z) -> y < 8 - x, 1000, 1, fine);
        for (int i = 0; i < l.n; i++) if (l.x[i] == 0) l.v[i] = 1;
        while (l.time < 20) l.step();
        double down = 0; for (int i = 0; i < l.n; i++) if (l.x[i] >= 8) down += l.v[i];
        System.out.printf("  3 t at the top of eight steps: after 20 s %.1f t at the foot; amount %.3f t%n", down, l.all());
    }
}
