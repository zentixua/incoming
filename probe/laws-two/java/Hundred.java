package ua.zentix.destruction.law;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * M9: a hundred charges of 1 to 19 kg over a village of sixty houses, at one moment; the player in its middle. Late is a block by what the clock shows when it is known to be lost, less the moment the law says it goes. What is near
 * is worked first, a little at a time, the one whose own clock is furthest behind. Args: houses, charges, metres between, workers, runs to warm up, runs to count. Six charges in ten lie in rooms, the others between the houses.
 */
final class Hundred {
    static final double NEAR = 64, LITTLE = .02;
    record Place(Town town, List<int[]> blocks, List<Many.Charge> charges, double mx, double mz) {}
    static Place village(int houses, int charges, int pitch, long seed) {
        Random r = new Random(seed);
        Town t = new Town(); List<int[]> at = new ArrayList<>(); List<Many.Charge> c = new ArrayList<>();
        int side = (int) Math.ceil(Math.sqrt(houses));
        for (int i = 0; i < houses; i++) { Town h = (Town) Home.OF[r.nextInt(3)][1]; int x = i % side * pitch, z = i / side * pitch; for (int[] p : Houses2.of(h)) { t.set(p[0] + x, p[1], p[2] + z, h.at(p[0], p[1], p[2])); at.add(new int[]{p[0] + x, p[1], p[2] + z}); } }
        while (c.size() < charges) {
            int i = r.nextInt(houses); boolean in = c.size() % 10 < 6;
            int[] p = in ? new int[]{1 + r.nextInt(15), 5 * r.nextInt(2), 1 + r.nextInt(9)} : new int[]{r.nextInt(pitch), 0, 11 + r.nextInt(Math.max(1, pitch - 11))};
            int x = i % side * pitch + p[0], z = i / side * pitch + p[2];
            if (!t.at(x, p[1], z).solid()) c.add(new Many.Charge(x, p[1], z, Math.rint(10 * Math.pow(19, r.nextDouble())) / 10, 0));
        }
        return new Place(t, at, c, (side - 1) * pitch / 2. + 8, (side - 1) * pitch / 2. + 5);
    }
    static final class Houses2 { static final Map<Town, List<int[]>> OF = new IdentityHashMap<>(); static synchronized List<int[]> of(Town t) { return OF.computeIfAbsent(t, Trial::blocks); } }

    /** What the short cuts move: the village by T2's measure, as it is against what they leave out. */
    static void cuts(int pitch) {
        double k = 0, d1 = 0, d2 = 0, d3 = 0; int n = 0;
        StringBuilder b = new StringBuilder();
        for (int seed = 11; seed < 14; seed++) {
            Place p = village(16, 26, pitch, seed);
            Set<Long> x = of(p), z, w;
            double m = Many.MEET; Many.MEET = 2; z = of(p); Many.MEET = m;
            w = of(new Place(p.town, p.blocks, p.charges.stream().map(c -> new Many.Charge(c.x(), c.y(), c.z(), 1.03 * c.kg(), 0)).toList(), 0, 0));
            b.append(String.format("  %d lost; bare ground added up past 2 sizes: %d others (%.0f); 3 %% more of each charge: %d others (%.0f)%n", x.size(), Mark.apart(x, z), Mark.D(x, z), Mark.apart(x, w), Mark.D(x, w)));
        }
        System.out.print("16 houses, 26 charges every " + pitch + " m\n" + b);
    }
    static Set<Long> of(Place p) { return Mark.keys(Village.burst(p.town, p.blocks, p.charges, Village.LINK, 1).stream().map(o -> new int[]{o.x(), o.y(), o.z()}).toList()); }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("same")) {
            // the same village listed otherwise, by other numbers of workers, charges at once and over a second; and a charge told of late
            int off = 0, runs = 0, late = 0;
            for (int q = 0; q < 6; q++) {
                Random r = new Random(q);
                Place p = village(9, 15, 18 + 2 * (q % 3), 31 + q);
                boolean all = q % 2 == 0;
                p = new Place(p.town, p.blocks, p.charges.stream().map(c -> new Many.Charge(c.x(), c.y(), c.z(), c.kg(), all ? 0 : r.nextInt(8) * .15)).toList(), 0, 0);
                Set<Blown.Gone> x = new HashSet<>(Village.burst(p.town, p.blocks, p.charges, Village.LINK, 1));
                for (int w : new int[]{1, 3}) {
                    List<int[]> at = new ArrayList<>(p.blocks); Collections.shuffle(at, r);
                    List<Many.Charge> c = new ArrayList<>(p.charges); Collections.shuffle(c, r);
                    Place o = p;
                    ForkJoinPool pool = new ForkJoinPool(w);
                    if (!x.equals(new HashSet<>(pool.submit(() -> Village.burst(o.town, at, c, Village.LINK, 1)).get()))) off++;
                    runs++;
                    pool.shutdown();
                }
                // moved by 1000 and 77 blocks
                Town t = new Town(); List<int[]> at = new ArrayList<>();
                for (int[] b : p.blocks) { t.set(b[0] + 1000, b[1], b[2] + 77, p.town.at(b[0], b[1], b[2])); at.add(new int[]{b[0] + 1000, b[1], b[2] + 77}); }
                Set<Blown.Gone> y = Village.burst(t, at, p.charges.stream().map(c -> new Many.Charge(c.x() + 1000, c.y(), c.z() + 77, c.kg(), c.at())).toList(), Village.LINK, 1).stream().map(g -> new Blown.Gone(g.x() - 1000, g.y(), g.z() - 77, g.when(), g.fell())).collect(Collectors.toSet());
                if (!x.equals(y)) late++;
                System.out.println("  " + p.blocks.size() + " blocks, 15 charges " + (all ? "at once" : "over a second") + ": " + x.size() + " lost");
            }
            System.out.println("villages listed otherwise, by 1 and 3 workers: " + off + " of " + runs + " differ in any block or moment; moved: " + late + " of 6");
            return;
        }
        if (a[0].equals("cuts")) { cuts(24); cuts(20); return; }
        int houses = Integer.parseInt(a[0]), charges = Integer.parseInt(a[1]), pitch = Integer.parseInt(a[2]), workers = Integer.parseInt(a[3]), warm = Integer.parseInt(a[4]), runs = Integer.parseInt(a[5]);
        for (int q = 0; q < warm + runs; q++) {
            Place p = village(houses, charges, pitch, 5 + Math.max(0, q - warm));
            Blown.Bare.forget();
            long start = System.nanoTime();
            Village v = new Village(p.town, p.blocks, p.charges, Village.LINK, 1);
            double set = (System.nanoTime() - start) / 1e9;
            int n = v.many.size();
            double[] far = new double[n], ready = new double[n];
            for (int i = 0; i < n; i++) { int[] b = v.events.get(i).box(); far[i] = Math.hypot(Math.max(0, Math.max(b[0] - p.mx, p.mx - b[3])), Math.max(0, Math.max(b[2] - p.mz, p.mz - b[5]))); }
            boolean[] busy = new boolean[n], done = new boolean[n];
            List<List<double[]>> late = new ArrayList<>(); for (int i = 0; i < n; i++) late.add(new ArrayList<>());
            boolean[][] told = new boolean[n][]; for (int i = 0; i < n; i++) told[i] = new boolean[v.many.get(i).s.n];
            int[] left = {n}; Object lock = new Object();
            Thread[] t = new Thread[workers];
            for (int w = 0; w < workers; w++) (t[w] = new Thread(() -> {
                while (true) {
                    int o = -1;
                    synchronized (lock) {
                        if (left[0] == 0) return;
                        for (int i = 0; i < n; i++) if (!done[i] && !busy[i] && (o < 0 || rank(far[i], v.many.get(i)) < rank(far[o], v.many.get(o)))) o = i;
                        if (o < 0) { try { lock.wait(1); } catch (InterruptedException e) { return; } continue; }
                        busy[o] = true;
                    }
                    Many m = v.many.get(o);
                    boolean over;
                    do over = m.on(m.now() + LITTLE); while (!over && far[o] > NEAR);
                    double now = (System.nanoTime() - start) / 1e9;
                    for (int i = 0; i < told[o].length; i++) if (!told[o][i] && (m.out(i) || over && !m.s.here[i])) { told[o][i] = true; late.get(o).add(new double[]{Math.max(0, now - m.when[i])}); }
                    synchronized (lock) { busy[o] = false; if (over) { done[o] = true; ready[o] = now; left[0]--; } lock.notifyAll(); }
                }
            })).start();
            for (Thread w : t) w.join();
            // what flew from one event to another
            double all1 = (System.nanoTime() - start) / 1e9;
            while (v.pieces()) ;
            double all2 = (System.nanoTime() - start) / 1e9; int flown = 0;
            for (int o = 0; o < n; o++) for (int i = 0; i < told[o].length; i++) if (!told[o][i] && !v.many.get(o).s.here[i]) { told[o][i] = true; flown++; late.get(o).add(new double[]{Math.max(0, all2 - v.many.get(o).when[i])}); }
            if (q >= warm) System.out.printf(Locale.ROOT, "pieces from one event in another: %d blocks more, in %.2f s%n", flown, all2 - all1);
            if (q < warm) { for (var l : Many.TIME) l.reset(); continue; }
            AIRNS[0] = Many.TIME[1].sum();
            System.out.println("thread seconds: bare ground, air, fronts, faces, a charge coming, the solid: " + Arrays.stream(Many.TIME).map(l -> String.format(Locale.ROOT, "%.1f", l.sumThenReset() / 1e9)).collect(Collectors.joining(", ")) + String.format(Locale.ROOT, "; %.1f ns a block and step of the air", AIRNS[0] / v.many.stream().mapToDouble(m -> (double) m.cells * m.steps()).sum()) + "; steps of the events " + v.many.stream().mapToLong(m -> m.step).summaryStatistics() + "\n   blocks / charges with gas / all / air in thousands / steps / air steps / s of play: " + IntStream.range(0, n).mapToObj(i -> v.events.get(i).blocks().size() + "/" + v.events.get(i).gas().size() + "/" + v.events.get(i).all().size() + "/" + v.many.get(i).cells / 1000 + "/" + v.many.get(i).step + "/" + v.many.get(i).steps() + "/" + String.format("%.1f", v.many.get(i).end)).collect(Collectors.joining("  ")));
            int most = v.events.stream().mapToInt(e -> e.blocks().size()).max().orElse(0);
            System.out.printf(Locale.ROOT, "%d houses every %d m, %d charges, %d workers: %d events, the largest of %d blocks; set up in %.2f s, all known in %.1f s%n   within %.0f m (%d events): %s%n   all: %s%n", houses, pitch, charges, workers, n, most, set, Arrays.stream(ready).max().orElse(0), NEAR,
                IntStream.range(0, n).filter(i -> far[i] <= NEAR).count(), say(IntStream.range(0, n).filter(i -> far[i] <= NEAR).mapToObj(late::get)), say(late.stream()));
        }
    }
    static final double[] AIRNS = {0};
    static double rank(double far, Many m) { return far <= NEAR ? m.now() : 1e6 + far; }
    static String say(Stream<List<double[]>> l) { double[] d = l.flatMap(List::stream).mapToDouble(q -> q[0]).sorted().toArray(); return d.length == 0 ? "nothing lost" : String.format(Locale.ROOT, "%d blocks lost, late by %.2f s in the middle, %.2f nine in ten, %.2f the last; over 2 s %.1f %%", d.length, d[d.length / 2], d[d.length * 9 / 10], d[d.length - 1], 100. * Arrays.stream(d).filter(q -> q > 2).count() / d.length); }
}
