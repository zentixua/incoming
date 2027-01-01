package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/**
 * The mark T2 of docs/design/laws/mark-t2.md, run on any law. Args: law class, seed (from the frozen commit), parts: blast fine turns same mined shake, or nothing for all. Against the text: places move by up to 64 blocks, for a
 * {@link Town} of the trials is no larger; the strength is not swept, for the door to the laws has none, instead the nested lengths of mined wall are run at three steps; the shake is the regular one of the door.
 */
final class Mark {
    record Scene(String name, Town town, List<int[]> at, int n, int[] charge, int[] row) {}
    static final int N = Integer.getInteger("charges", 20);
    static Twenty.Law law;

    static Town flats() {
        Town t = new Town();
        for (int s = 0; s < 4; s++) { int y = 4 * s; Twenty.storey(t, 0, y, 0, 25, 11, Stuffs.BRICK, Stuffs.CONCRETE, Stuffs.CONCRETE); for (int x = 6; x < 24; x += 6) t.box(x, y, 1, x, y + 2, 9, Stuffs.BRICK); t.box(1, y, 5, 23, y + 2, 5, Stuffs.BRICK); for (int x = 3; x < 24; x += 6) t.box(x, y, 5, x, y + 1, 5, Stuff.AIR); }
        return t.box(0, 12, 6, 6, 15, 10, Stuff.AIR).box(0, 11, 6, 6, 11, 10, Stuffs.CONCRETE).box(6, 12, 6, 6, 14, 10, Stuffs.BRICK);
    }

    static List<Scene> scenes(long seed) {
        Town[] t = {Twenty.village(Stuffs.BOARDS, Stuffs.BOARDS), Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE), Buildings.tower(), flats()};
        String[] names = {"wooden house", "brick house", "stone tower", "flats"}, where = {"ground floor", "at an inner wall", "upper floor", "outside"};
        int[][] size = {{13, 9, 4}, {13, 9, 4}, {7, 7, 7}, {25, 11, 4}};
        Random r = new Random(seed);
        List<Scene> l = new ArrayList<>();
        for (int b = 0; b < 4; b++) {
            List<int[]> at = Trial.blocks(t[b]);
            int w = size[b][0], d = size[b][1], h = size[b][2];
            for (int k = 0; k < 4; k++) {
                int[] c;
                do { int floor = k == 2 ? h * (1 + r.nextInt(b == 3 ? 3 : 1)) : 0;
                    c = k == 3 ? new int[]{1 + r.nextInt(w - 2), 0, -2 - r.nextInt(3)} : new int[]{1 + r.nextInt(w - 2), floor, 1 + r.nextInt(d - 2)};
                    if (k == 0) c[0] = Math.max(2, Math.min(w - 3, c[0]));
                } while (t[b].at(c[0], c[1], c[2]).solid() || k == 1 && b != 2 && !(t[b].at(c[0] + 1, c[1], c[2]).solid() || t[b].at(c[0], c[1], c[2] + 1).solid()));
                l.add(new Scene(names[b] + ", " + where[k] + " " + Arrays.toString(c), t[b], at, at.size(), c, new int[]{w, d}));
            }
        }
        return l;
    }

    static Set<Long> keys(Collection<int[]> l) { Set<Long> s = new HashSet<>(); for (int[] p : l) s.add(Town.key(p[0], p[1], p[2])); return s; }
    static int[] back(long k) { return new int[]{(int) (k >> 40) - 4096, (int) (k >> 20 & 0xFFFFF) - 4096, (int) (k & 0xFFFFF) - 4096}; }

    /** Blocks lost by region. */
    static Map<Long, Integer> regions(Set<Long> lost) { Map<Long, Integer> m = new HashMap<>(); for (long k : lost) { int[] p = back(k); m.merge(Town.key(Math.floorDiv(p[0], 4), Math.floorDiv(p[1], 4), Math.floorDiv(p[2], 4)), 1, Integer::sum); } return m; }
    static double D(Set<Long> a, Set<Long> b) { Map<Long, Integer> x = regions(a), y = regions(b); Set<Long> all = new HashSet<>(x.keySet()); all.addAll(y.keySet()); double s = 0; for (long r : all) { int d = Math.abs(x.getOrDefault(r, 0) - y.getOrDefault(r, 0)); if (d >= 3) s += d; } return s; }
    static double K(List<Set<Long>> runs) { Map<Long, int[]> m = new HashMap<>(); int i = 0; for (Set<Long> s : runs) { Map<Long, Integer> r = regions(s); for (long k : r.keySet()) m.computeIfAbsent(k, q -> new int[]{Integer.MAX_VALUE, 0}); } for (Set<Long> s : runs) { Map<Long, Integer> r = regions(s); m.forEach((k, v) -> { int n = r.getOrDefault(k, 0); v[0] = Math.min(v[0], n); v[1] = Math.max(v[1], n); }); } return m.values().stream().mapToInt(v -> v[1] - v[0]).sum(); }
    static int apart(Set<Long> a, Set<Long> b) { int n = 0; for (long k : a) if (!b.contains(k)) n++; for (long k : b) if (!a.contains(k)) n++; return n; }

    static Set<Long> run(Scene s, int[] take, int[] charge, double kg, double g, double fine) { return keys(law.lost(s.town, s.at, take, charge, kg, g, fine)); }

    static <T> List<T> all(List<Supplier<T>> jobs) { return jobs.parallelStream().map(Supplier::get).toList(); }

    /** The same building and charge, turned k quarters and mirrored; the answer carried back. */
    static Set<Long> turned(Scene s, double kg, int k, boolean mirror) {
        IntFunction<UnaryOperator<int[]>> f = q -> p -> { int x = p[0], z = p[2]; if (mirror) x = 24 - x; for (int i = 0; i < q; i++) { int w = x; x = 24 - z; z = w; } return new int[]{x, p[1], z}; };
        UnaryOperator<int[]> to = f.apply(k);
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        Map<Long, Long> home = new HashMap<>();
        for (int[] p : s.at) { int[] q = to.apply(p); t.set(q[0], q[1], q[2], s.town.at(p[0], p[1], p[2])); at.add(q); home.put(Town.key(q[0], q[1], q[2]), Town.key(p[0], p[1], p[2])); }
        return keys(law.lost(t, at, null, to.apply(s.charge), kg, 0, 1)).stream().map(home::get).collect(Collectors.toSet());
    }
    static Set<Long> moved(Scene s, double kg, int mx, int mz, boolean shuffle) {
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        for (int[] p : s.at) { t.set(p[0] + mx, p[1], p[2] + mz, s.town.at(p[0], p[1], p[2])); at.add(new int[]{p[0] + mx, p[1], p[2] + mz}); }
        if (shuffle) Collections.shuffle(at, new Random(mx * 31L + mz + 7));
        return keys(law.lost(t, at, null, new int[]{s.charge[0] + mx, s.charge[1], s.charge[2] + mz}, kg, 0, 1).stream().map(p -> new int[]{p[0] - mx, p[1], p[2] - mz}).toList());
    }

    static void sweep(String title, List<Scene> sc, double[][] x, double delta, int kind, boolean steps, boolean rough, boolean rest) {
        int n = x[0].length, S = sc.size();
        double[] fine = steps ? new double[]{1, .5, .25} : new double[]{1};
        List<Supplier<Set<Long>>> jobs = new ArrayList<>();
        BiFunction<Integer, double[], Set<Long>> one = (s, q) -> kind == 0 ? run(sc.get(s), null, sc.get(s).charge, q[0], 0, q[1]) : kind == 1 ? run(sc.get(s), new int[]{1, 0, 0, (int) q[0], 2, sc.get(s).row[1] - 1}, null, 0, 0, q[1]) : run(sc.get(s), null, null, 0, q[0], q[1]);
        for (int s = 0; s < S; s++) for (double h : fine) for (int i = 0; i < n; i++) { int a = s, b = i; jobs.add(() -> one.apply(a, new double[]{x[a][b], h})); }
        if (rough) for (int s = 0; s < S; s++) for (double k : new double[]{1.01, .99}) for (int i = 0; i < n; i++) { int a = s, b = i; jobs.add(() -> one.apply(a, new double[]{x[a][b] * k, 1})); }
        long z = System.nanoTime();
        List<Set<Long>> r = all(jobs);
        System.out.printf(Locale.ROOT, "%n%s: %d runs in %.0f s%n", title, jobs.size(), (System.nanoTime() - z) / 1e9);
        double[] e1 = new double[S], e2 = new double[S], T = new double[S], P = new double[S];
        int live = 0, backs = 0, worse = 0;
        Map<String, List<Double>> by = new TreeMap<>();
        List<Double> ps = new ArrayList<>();
        for (int s = 0; s < S; s++) {
            List<Set<Long>> a = r.subList(s * fine.length * n, s * fine.length * n + n), b = steps ? r.subList((s * 3 + 1) * n, (s * 3 + 2) * n) : a, c = steps ? r.subList((s * 3 + 2) * n, (s * 3 + 3) * n) : a;
            double k = K(a), old = 0;
            boolean alive = k >= Math.max(40, sc.get(s).n / 20.);
            int o = S * fine.length * n + s * 2 * n;
            for (int i = 0; i < n; i++) { e1[s] += D(a.get(i), b.get(i)); e2[s] += D(b.get(i), c.get(i)); old += apart(a.get(i), b.get(i)) / (double) Math.max(1, a.get(i).size()); if (rough) T[s] += .5 * (D(a.get(i), r.get(o + i)) + D(a.get(i), r.get(o + n + i))); if (i > 0) P[s] = Math.max(P[s], D(a.get(i), a.get(i - 1)) / Math.max(1, k)); }
            e1[s] *= 100 * delta / Math.max(1, k); e2[s] *= 100 * delta / Math.max(1, k); T[s] *= delta / Math.max(1, .01 * k);
            int B = 0, over = 0, far = 0;
            for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) { int ni = a.get(i).size(), d = ni - a.get(j).size(); B = Math.max(B, d); if (d > Math.max(20, .1 * ni)) over = 1; if (d > Math.max(20, .25 * ni)) far = 1; }
            backs += over; worse += far;
            if (alive) { live++; by.computeIfAbsent(sc.get(s).name.split(",")[0], q -> new ArrayList<>()).add(e1[s]); ps.add(P[s]); } else e1[s] = e2[s] = T[s] = Double.NaN;
            System.out.printf(Locale.ROOT, "  %-46s %s step %5.1f %% and %5.1f %%, T %4.1f, back %d, gap %.2f, old mark %.0f %% | %s%n", sc.get(s).name, alive ? "live" : "dead", e1[s], e2[s], T[s], B, P[s], 100 * old / n, a.stream().map(q -> "" + q.size()).collect(Collectors.joining(" ")));
        }
        ps.sort(null);
        double m1 = mean(e1), m2 = mean(e2), t = mean(T);
        String b = by.entrySet().stream().map(q -> String.format(Locale.ROOT, "%s %.1f", q.getKey(), q.getValue().stream().mapToDouble(v -> v).average().orElse(0))).collect(Collectors.joining(", "));
        System.out.printf(Locale.ROOT, "  LIVE %d of %d; STEP half %.1f %% (3), quarter %.1f %% (2), by building: %s (6); ROUGHNESS %.1f (3); steps back over a tenth in %d, over a quarter in %d; median gap %.2f%n", live, S, m1, m2, b, t, backs, worse, ps.isEmpty() ? 0 : ps.get(ps.size() / 2));
    }
    static double mean(double[] v) { return Arrays.stream(v).filter(q -> !Double.isNaN(q)).average().orElse(Double.NaN); }

    public static void main(String[] a) throws Exception {
        law = (Twenty.Law) Class.forName("ua.zentix.destruction.law." + a[0]).getDeclaredConstructor().newInstance();
        long seed = Long.decode("0x" + a[1]);
        Set<String> part = new HashSet<>(Arrays.asList(a).subList(2, a.length));
        if (part.contains("twenty")) { Twenty.judge(law, System.out::println); if (part.size() == 1) return; }
        List<Scene> sc = scenes(seed);
        Random r = new Random(seed + 1);
        boolean every = part.isEmpty();
        double[][] x = new double[sc.size()][N];
        for (double[] v : x) { double u = r.nextDouble(); for (int i = 0; i < N; i++) v[i] = Math.pow(19, (i + u) / N); }
        if (every || part.contains("blast")) sweep("Blast, 1 to 19 kg", sc, x, Math.log(19) / N, 0, part.contains("fine") || every, every || part.contains("rough"), true);
        List<Scene> four = List.of(sc.get(0), sc.get(4), sc.get(8), sc.get(12));
        if (every || part.contains("mined")) { double[][] y = new double[4][12]; for (int s = 0; s < 4; s++) for (int i = 0; i < 12; i++) y[s][i] = 1 + Math.round(i * (four.get(s).row[0] - 2) / 11.); sweep("Mined, all walls of the ground floor from its left end wall on", four, y, 1 / 12., 1, true, false, false); }
        if (every || part.contains("shake")) { double[][] y = new double[4][12]; for (double[] v : y) { double u = r.nextDouble(); for (int i = 0; i < 12; i++) v[i] = .1 * Math.pow(30, (i + u) / 12); } try { sweep("Shaken, 0.1 to 3 g", four, y, Math.log(30) / 12, 2, true, true, false); } catch (UnsupportedOperationException e) { System.out.println("\nShaken: cannot be said"); } }
        if (every || part.contains("turns") || part.contains("same")) {
            // at the charge beside the largest jump
            List<Supplier<String>> jobs = new ArrayList<>();
            int[] bad = new int[2];
            for (int s = 0; s < sc.size(); s++) { Scene q = sc.get(s); double[] v = x[s]; double pick = v[r.nextInt(N)]; jobs.add(() -> {
                List<Set<Long>> base = Arrays.stream(v).mapToObj(k -> run(q, null, q.charge, k, 0, 1)).toList();
                int j = 0; double most = -1; for (int i = 0; i + 1 < N; i++) { double d = D(base.get(i), base.get(i + 1)); if (d > most) { most = d; j = i; } }
                int off = 0, runs = 0, wrong = 0, diff = 0;
                for (double kg : new double[]{v[j], v[j + 1], pick}) { Set<Long> was = run(q, null, q.charge, kg, 0, 1); for (int k = 0; k < 4; k++) for (boolean m : new boolean[]{false, true}) if (k > 0 || m) { Set<Long> now = turned(q, kg, k, m); int d = apart(was, now); runs++; off = Math.max(off, d); if (d > Math.max(2, .01 * Math.max(was.size(), now.size()))) wrong++; } }
                int[][] to = {{0, 0, 1}, {1, 0, 0}, {16, 16, 0}, {64, 0, 1}, {8_000_000, 16, 1}};
                for (double kg : new double[]{v[j], v[j + 1]}) { Set<Long> was = run(q, null, q.charge, kg, 0, 1); for (int[] m : to) if (apart(was, moved(q, kg, m[0], m[1], m[2] == 1)) > 0) diff++; }
                synchronized (bad) { bad[0] += wrong; bad[1] += diff; }
                return String.format(Locale.ROOT, "  %-46s at %.2f and %.2f kg: turned and mirrored %d of %d out of the mark, at most %d blocks; shuffled and moved %d of 10 differ", q.name, v[j], v[j + 1], wrong, runs, off, diff); }); }
            System.out.println("\nTurned, mirrored; shuffled, moved");
            all(jobs).forEach(System.out::println);
            System.out.println("  OUT OF THE MARK: turns " + bad[0] + ", order and place " + bad[1]);
        }
    }
}
