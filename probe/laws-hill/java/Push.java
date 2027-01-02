package ua.zentix.destruction.law;
import air.Truth;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
/** H1: push on the walls of a house that cannot break, by the law and by the equations. Args: kg; cell of the equations, m; file the equations' answers are kept in; then words a scene's name must have one of. -Dbare= which bare ground. */
final class Push {
    static final double[] UNTIL = {.005, .01, .02, .05, .1};
    static final String[] SIDES = {"uphill wall", "downhill wall", "side wall", "far side wall", "roof"};
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    record Gauge(String name, int[][] faces) {}
    /** The middle of each wall, from without and from within. */
    static List<Gauge> gauges(Hills.Scene s) {
        int y = s.house().stream().mapToInt(p -> p[1]).max().orElse(0) - 2, n = s.house().size();
        List<Gauge> l = new ArrayList<>();
        for (int k = 0; k < 5; k++) for (int in = 0; in < 2; in++) {
            List<int[]> f = new ArrayList<>();
            for (int a = -1; a <= 1; a++) for (int b = 0; b <= 1; b++) {
                // the wall's block, then the open one beside it; the way from that to the wall
                int[] w = k == 0 ? new int[]{8, y + b, 3 + a} : k == 1 ? new int[]{0, y + b, 3 + 2 * a} : k == 2 ? new int[]{4 + a, y + b, 0} : k == 3 ? new int[]{4 + a, y + b, 6} : new int[]{4 + a, y + 2, 3 + b};
                int o = k == 0 ? 0 : k == 1 ? 1 : k == 2 ? 5 : k == 3 ? 4 : 2;
                if (in == 1) o ^= 1;
                int[] p = {w[0] + D[o][0], w[1] + D[o][1], w[2] + D[o][2], o ^ 1};
                if (s.t().at(w[0], w[1], w[2]).solid() && !s.t().at(p[0], p[1], p[2]).solid()) f.add(p);
            }
            if (!f.isEmpty()) l.add(new Gauge(SIDES[k] + (in == 1 ? " within" : ""), f.toArray(int[][]::new)));
        }
        return l;
    }
    static double[][] law(Hills.Scene s, List<Gauge> g) {
        Stand st = Blown.stand(s.t(), s.house());
        double[][] out = new double[g.size()][UNTIL.length + 1];
        Map<Integer, int[]> of = new HashMap<>();
        for (int k = 0; k < g.size(); k++) for (int[] f : g.get(k).faces) { int i = st.at(f[0] + D[f[3]][0], f[1] + D[f[3]][1], f[2] + D[f[3]][2]); of.put(6 * i + (f[3] ^ 1), new int[]{k, g.get(k).faces.length}); }
        Blown.TAP.set((now, h, o, p, gas) -> { int[] k = of.get(o); if (k == null) return; for (int u = 0; u < UNTIL.length; u++) out[k[0]][u] += p / k[1] * Math.max(0, Math.min(h, UNTIL[u] - now)); });
        try { new Blown(s.t(), st, s.c(), s.kg(), 1); } finally { Blown.TAP.remove(); }
        return out;
    }
    static double[][] truth(Hills.Scene s, List<Gauge> g, double dx, Map<String, String> kept, Path file) throws Exception {
        String key = s.name() + ", " + s.kg() + " kg, " + dx;
        if (!kept.containsKey(key)) {
            int[] b = {99, 99, 99, -99, -99, -99};
            List<int[]> all = new ArrayList<>(s.house());
            all.add(s.c());
            for (int[] p : all) for (int k = 0; k < 3; k++) { b[k] = Math.min(b[k], p[k] - 6); b[k + 3] = Math.max(b[k + 3], p[k] + 7); }
            double[][] r = Truth.push((x, y, z) -> { Stuff q = s.t().at(x, y, z); return q.solid() || q.density() > 500; }, dx, b, new double[]{s.c()[0] + .5, s.c()[1] + .5, s.c()[2] + .5}, s.kg(), g.stream().map(Gauge::faces).toArray(int[][][]::new), UNTIL, true);
            String v = Arrays.stream(r).map(q -> Arrays.stream(q).mapToObj(w -> String.format(Locale.ROOT, "%.1f", w)).collect(Collectors.joining(" "))).collect(Collectors.joining(" | "));
            kept.put(key, v);
            Files.writeString(file, key + " = " + v + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        return Arrays.stream(kept.get(key).split(" \\| ")).map(q -> Arrays.stream(q.trim().split(" ")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new);
    }
    public static void main(String[] a) throws Exception {
        double kg = Double.parseDouble(a[0]), dx = Double.parseDouble(a[1]);
        Path file = Path.of(a[2]);
        Map<String, String> kept = new HashMap<>();
        if (Files.exists(file)) for (String l : Files.readAllLines(file)) { int i = l.indexOf(" = "); kept.put(l.substring(0, i), l.substring(i + 3)); }
        // walls that hold everything: the gas is asked all the same
        Blown.SURE = 0;
        boolean only = Boolean.getBoolean("truth"), say = !Boolean.getBoolean("short");
        List<Hills.Scene> sc = Hills.rigids(kg).stream().filter(s -> a.length < 4 || Arrays.stream(a, 3, a.length).anyMatch(w -> s.name().contains(w))).toList();
        List<double[][]> law = only ? null : sc.parallelStream().map(s -> law(s, gauges(s))).toList();
        Map<String, int[]> by = new LinkedHashMap<>();
        double[] off = new double[2];
        int[] how = new int[4];
        for (int i = 0; i < sc.size(); i++) {
            Hills.Scene s = sc.get(i);
            List<Gauge> g = gauges(s);
            double[][] e = truth(s, g, dx, kept, file);
            if (only) { System.out.println(s.name()); continue; }
            if (say) System.out.println(s.name() + ", charge " + Arrays.toString(s.c()));
            for (int k = 0; k < g.size(); k++) {
                StringBuilder b = new StringBuilder(String.format("   %-24s", g.get(k).name));
                for (int u = 0; u < UNTIL.length; u++) {
                    double l = law.get(i)[k][u], t = e[k][u];
                    boolean ok = Math.abs(l - t) < 30 || l / t < 1.5 && t / l < 1.5 && l * t > 0;
                    off[0] += Math.abs(l - t); off[1]++;
                    if (!ok && Math.max(l, t) >= 30) how[l < 30 ? 3 : t < 30 ? 0 : l > t ? 1 : 2]++;
                    int[] n = by.computeIfAbsent(s.land(), q -> new int[6]);
                    n[1]++; if (ok) n[0]++;
                    if (l < 30 && t < 30) { n[3]++; n[2]++; } else { n[3]++; n[5]++; if (ok) { n[2]++; n[4]++; } }
                    b.append(String.format(Locale.ROOT, " %6.0f/%-6.0f%s", l, t, ok ? " " : "!"));
                }
                if (say) System.out.println(b);
            }
        }
        if (only) return;
        int[] all = new int[6];
        System.out.printf(Locale.ROOT, "pushes that are none %d, more than 1.5 times too strong %d, too weak %d, missed %d; what it is out by, in the mean %.0f Pa s%n", how[0], how[1], how[2], how[3], off[0] / off[1]);
        System.out.println("                     all readings; what presses (suction on both sides counts as right); of those with a push over 30 Pa s in either");
        by.put("ALL", all);
        by.forEach((n, v) -> { if (v != all) for (int q = 0; q < 6; q++) all[q] += v[q]; System.out.printf("%-20s %4d of %4d = %3.0f %%   %3.0f %%   %3d of %3d = %3.0f %%%n", n, v[0], v[1], 100. * v[0] / v[1], 100. * v[2] / v[3], v[4], v[5], 100. * v[4] / v[5]); });
    }
}
