package solidb;

import static ua.zentix.base.api.Material.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** The mark T2 as docs/design/laws/mark-t2.md of claude/laws-lead has it: sweeps, the step, 1 % of the cause, steps back. Arguments: a word nobody chose (the commit), a pattern of scenes. */
final class Mark {
    interface Deed { void on(Site s, double cause); }
    record Scene(String name, String group, Supplier<Site> home, double[] causes, double gap, boolean strength, Deed deed) {}

    static List<Scene> scenes(String word) {
        Random r = new Random(new java.math.BigInteger(word.substring(0, 15), 16).longValue());
        Map<String, Supplier<Site>> homes = new java.util.LinkedHashMap<>();
        homes.put("wood", () -> Homes.house(BOARDS, BOARDS));
        homes.put("brick", () -> Homes.house(BRICK, CONCRETE));
        homes.put("tower", Homes::tower);
        homes.put("flats", Homes::lopsided);
        List<Scene> l = new ArrayList<>();
        homes.forEach((n, h) -> {
            Site s = h.get();
            int[] box = s.box();
            String[] where = {"middle below", "inner wall", "upstairs", "outside"};
            for (String w : where) {
                double u = r.nextDouble();
                double[] q = new double[20];
                for (int i = 0; i < 20; i++) q[i] = Math.pow(19, (i + u) / 20);
                int[] c = place(s, box, w, r);
                l.add(new Scene(n + ", " + w + " " + c[0] + " " + c[1] + " " + c[2], "blast", h, q, Math.log(19) / 20, false, (t, kg) -> t.blow(c[0] + .5, c[1] + .5, c[2] + .5, kg)));
            }
            double u = r.nextDouble();
            double[] k = new double[12], g = new double[12], m = new double[12];
            for (int i = 0; i < 12; i++) { k[i] = 2 * Math.pow(4, -(i + u) / 12); g[i] = .1 * Math.pow(6, (i + u) / 12); m[i] = i + 1; }
            int third = Math.max(3, ring(s, box).size() / 3);
            l.add(new Scene(n + ", a third of its foot, strength", "strength", h, k, Math.log(4) / 12, true, (t, x) -> mine(t, box, third)));
            l.add(new Scene(n + ", shaken", "shake", h, g, Math.log(6) / 12, false, (t, x) -> t.quake = x));
            int all = ring(s, box).size();
            l.add(new Scene(n + ", mined on", "mined", h, m, 1 / 12., false, (t, x) -> mine(t, box, (int) Math.round(all * x / 18))));
        });
        return l;
    }

    /** The outer wall's foot, going round. */
    static List<int[]> ring(Site s, int[] b) {
        List<int[]> l = new ArrayList<>();
        for (int x = b[0]; x <= b[3]; x++) l.add(new int[]{x, b[2]});
        for (int z = b[2] + 1; z <= b[5]; z++) l.add(new int[]{b[3], z});
        for (int x = b[3] - 1; x >= b[0]; x--) l.add(new int[]{x, b[5]});
        for (int z = b[5] - 1; z > b[2]; z--) l.add(new int[]{b[0], z});
        return l;
    }

    static void mine(Site t, int[] b, int n) {
        for (int[] p : ring(t, b).subList(0, n)) t.take(p[0], 0, p[1], p[0], 2, p[1]);
    }

    static int[] place(Site s, int[] b, String w, Random r) {
        for (int k = 0; k < 100000; k++) {
            int x = b[0] - 4 + r.nextInt(b[3] - b[0] + 9), z = b[2] - 4 + r.nextInt(b[5] - b[2] + 9), y = w.equals("upstairs") ? 4 + r.nextInt(Math.max(1, Math.min(12, b[4] - 5))) : r.nextInt(2);
            if (s.put.containsKey(Site.key(x, y, z))) continue;
            boolean in = x > b[0] && x < b[3] && z > b[2] && z < b[5];
            int out = Math.max(Math.max(b[0] - x, x - b[3]), Math.max(b[2] - z, z - b[5]));
            boolean wall = false;
            for (int[] d : Site.D) if (d[1] == 0) { int ax = x + d[0], az = z + d[2]; wall |= s.put.containsKey(Site.key(ax, y, az)); }
            if (w.equals("outside") ? out >= 2 && out <= 4 : in && (w.equals("upstairs") || wall == w.equals("inner wall"))) return new int[]{x, y, z};
        }
        throw new IllegalStateException(w);
    }

    /** Blocks lost by regions of 4 x 4 x 4, and all of them. */
    record Run(Map<Integer, Integer> by, int all, int stuck) {}

    static Run run(Scene c, Site s, double cause) {
        s.again();
        c.deed.on(s, cause);
        s.fall();
        Map<Integer, Integer> by = new HashMap<>();
        for (long k : s.places()) by.merge(((Site.kx(k) - s.low[0]) / 4) * 10000 + Site.ky(k) / 4 * 100 + (Site.kz(k) - s.low[2]) / 4, 1, Integer::sum);
        return new Run(by, s.lost(), s.s.stuck);
    }

    static Site site(Scene c, double fine, double cause) {
        Site s = c.home.get();
        s.fine = fine;
        if (c.strength) s.own = cause * Site.strength;
        return s.found();
    }

    static Run[] sweep(Scene c, double fine, double by) {
        Run[] r = new Run[c.causes.length];
        Site s = c.strength ? null : site(c, fine, 1);
        for (int i = 0; i < r.length; i++) {
            double x = c.causes[i] * by;
            r[i] = run(c, c.strength ? site(c, fine, x) : s, x);
        }
        return r;
    }

    static int d(Run a, Run b) {
        TreeSet<Integer> k = new TreeSet<>(a.by.keySet());
        k.addAll(b.by.keySet());
        int s = 0;
        for (int q : k) { int e = Math.abs(a.by.getOrDefault(q, 0) - b.by.getOrDefault(q, 0)); if (e >= 3) s += e; }
        return s;
    }

    public static void main(String[] a) {
        Site.strength = Double.parseDouble(System.getProperty("strength", "1"));
        System.out.println("strength " + Site.strength + ", drawn from " + a[0]);
        System.out.println("K: what the sweep moves; e: by half the step, by a quarter against half, % of the cause; T: 1 % of the cause; B: greatest step back of it; P: greatest gap; old: half the step, % of the lost blocks, mean and worst");
        List<String> rows = scenes(a[0]).parallelStream().filter(c -> a.length < 2 || java.util.regex.Pattern.compile(a[1]).matcher(c.name).find()).map(c -> {
            long t0 = System.nanoTime();
            Run[] one = sweep(c, 1, 1), half = sweep(c, .5, 1), fourth = sweep(c, .25, 1);
            boolean sharp = !c.group.equals("mined");
            Run[] more = sharp ? sweep(c, 1, 1.01) : one, less = sharp ? sweep(c, 1, .99) : one;
            int n = one.length, back = 0, at = 0, stuck = 0;
            TreeSet<Integer> keys = new TreeSet<>();
            for (Run r : one) { keys.addAll(r.by.keySet()); stuck += r.stuck; }
            double K = 0, e1 = 0, e2 = 0, T = 0, P = 0, old = 0, worst = 0;
            for (int q : keys) { int hi = 0, lo = 1 << 30; for (Run r : one) { int v = r.by.getOrDefault(q, 0); hi = Math.max(hi, v); lo = Math.min(lo, v); } K += hi - lo; }
            for (int i = 0; i < n; i++) {
                e1 += d(one[i], half[i]);
                e2 += d(half[i], fourth[i]);
                T += (d(one[i], more[i]) + d(one[i], less[i])) / 2.;
                if (i > 0) P = Math.max(P, d(one[i], one[i - 1]));
                double o = one[i].all == 0 ? 0 : 100. * Math.abs(one[i].all - half[i].all) / one[i].all;
                old += o / n;
                worst = Math.max(worst, o);
                for (int j = i + 1; j < n; j++) if (one[i].all - one[j].all > back) { back = one[i].all - one[j].all; at = one[i].all; }
            }
            int size = c.home.get().put.size();
            boolean live = K >= Math.max(40, size / 20.);
            StringBuilder b = new StringBuilder();
            for (Run r : one) b.append(r.all).append(' ');
            String row = String.format(Locale.ROOT, "%-9s %-42s %s K %5.0f  e %5.2f %5.2f  T %5.2f  B %4d of %4d  P %.2f  old %5.1f %5.1f  stuck %d  %4.0f s | %s", c.group, c.name, live ? "live" : "dead", K, K == 0 ? 0 : 100 * c.gap * e1 / K, K == 0 ? 0 : 100 * c.gap * e2 / K, K == 0 ? 0 : c.gap * T / (.01 * K), back, at, K == 0 ? 0 : P / K, old, worst, stuck, (System.nanoTime() - t0) / 1e9, b);
            System.out.println(row);
            return row;
        }).toList();
        for (String g : new String[]{"blast", "strength", "shake"}) {
            double[][] v = rows.stream().filter(x -> x.startsWith(g) && x.contains(" live ")).map(x -> { String[] p = x.substring(x.indexOf(" e ")).trim().split("\\s+"); return new double[]{Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[4])}; }).toArray(double[][]::new);
            if (v.length > 0) System.out.println(String.format(Locale.ROOT, "%s, %d live: e(1, 1/2) %.2f %%, e(1/2, 1/4) %.2f %%, T %.2f", g, v.length, mean(v, 0), mean(v, 1), mean(v, 2)));
        }
    }

    static double mean(double[][] v, int c) { return IntStream.range(0, v.length).mapToDouble(i -> v[i][c]).average().orElse(0); }
}
