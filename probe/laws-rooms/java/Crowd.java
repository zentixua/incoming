package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.atomic.*;
/**
 * Very many buildings, a charge in each, all let off at one moment that was known so many seconds before; and a player among them. Late is a block by what the clock shows when it is known to be lost, less the moment the law
 * says it goes. Args: buildings, share of flats among them (0 to 1), kg (0: 1 to 19), seconds known ahead, workers, metres between buildings; then the same again for a second run in the warm program.
 * The order of work changes only when: before the burst building by building from the player outwards; after it those within 64 m first, a little at a time to the one whose own clock is furthest behind, then the others outwards.
 */
final class Crowd {
    static final double NEAR = Double.parseDouble(System.getProperty("near", "64")), LITTLE = .02;
    record Kind(Town town, List<int[]> at, int[][] places) {}
    static final class One { Kind k; int[] c; double kg, far; Rooms r; boolean busy, done; boolean[] told; double ready = Double.NaN; }

    static Kind[] kinds() {
        Kind[] l = new Kind[4];
        for (int i = 0; i < 3; i++) { Town t = (Town) Home.OF[i][1]; l[i] = new Kind(t, Trial.blocks(t), Houses.PLACES); }
        Town f = Mark.flats();
        l[3] = new Kind(f, Trial.blocks(f), new int[][]{{20, 0, 2}, {4, 4, 2}, {9, 8, 8}, {14, 12, 3}, {21, 4, 7}, {8, 0, 3}});
        return l;
    }

    public static void main(String[] a) throws Exception {
        for (int i = 0; i < 2; i++) run(60, .2, 4, 0, 4, 24, false);
        for (int q = 0; q + 5 < a.length; q += 6) run(Integer.parseInt(a[q]), Double.parseDouble(a[q + 1]), Double.parseDouble(a[q + 2]), Double.parseDouble(a[q + 3]), Integer.parseInt(a[q + 4]), Double.parseDouble(a[q + 5]), true);
    }

    static void run(int n, double flats, double kg, double ahead, int workers, double pitch, boolean says) throws Exception {
        Kind[] kinds = kinds();
        Random r = new Random(5);
        List<One> all = new ArrayList<>();
        int side = (int) Math.ceil(Math.sqrt(n));
        for (int i = 0; i < n; i++) {
            One o = new One();
            o.k = r.nextDouble() < flats ? kinds[3] : kinds[r.nextInt(3)];
            o.c = o.k.places[r.nextInt(o.k.places.length)];
            o.kg = kg > 0 ? kg : Math.rint(10 * Math.pow(19, r.nextDouble())) / 10;
            o.far = Math.hypot((i % side - (side - 1) / 2.) * pitch, (i / side - (side - 1) / 2.) * pitch);
            all.add(o);
        }
        all.sort(Comparator.comparingDouble(o -> o.far));
        Rooms.Bare.forget();
        List<double[]> late = new ArrayList<>();
        long start = System.nanoTime();
        int[] left = {n}, first = {0};
        Object lock = new Object();
        Thread[] t = new Thread[workers];
        for (int w = 0; w < workers; w++) (t[w] = new Thread(() -> {
            while (true) {
                One o = null;
                double clock;
                synchronized (lock) {
                    if (left[0] == 0) return;
                    clock = (System.nanoTime() - start) / 1e9 - ahead;
                    while (first[0] < n && all.get(first[0]).done) first[0]++;
                    for (int i = first[0]; i < n; i++) {
                        One q = all.get(i);
                        if (q.done || q.busy) continue;
                        if (clock < 0 || q.far > NEAR) { if (o == null) o = q; break; }
                        if (o == null || at(q) < at(o)) o = q;
                    }
                    if (o == null) { if (left[0] > 0) { try { lock.wait(1); } catch (InterruptedException e) { return; } } continue; }
                    o.busy = true;
                }
                if (o.r == null) { o.r = Rooms.begin(o.k.town, o.k.at, o.c[0], o.c[1], o.c[2], o.kg); o.told = new boolean[o.r.s.n]; }
                boolean over = false;
                // before the burst, and far off, a building is worked through, but left when the burst comes and somebody near is waiting
                do over = o.r.on(o.r.now() + LITTLE); while (!over && (clock < 0 ? (System.nanoTime() - start) / 1e9 < ahead : o.far > NEAR));
                double at = (System.nanoTime() - start) / 1e9 - ahead;
                List<double[]> mine = new ArrayList<>();
                for (int i = 0; i < o.r.s.n; i++) if (o.r.broken[i] && !o.told[i]) { o.told[i] = true; mine.add(new double[]{Math.max(0, at - o.r.when[i]), o.far}); }
                if (over) { List<Rooms.Gone> g = o.r.answer(); at = (System.nanoTime() - start) / 1e9 - ahead; for (Rooms.Gone q : g) if (q.fell()) mine.add(new double[]{Math.max(0, at - q.when()), o.far}); o.r = null; o.told = null; }
                synchronized (lock) { late.addAll(mine); o.busy = false; if (over) { o.done = true; o.ready = at; left[0]--; } lock.notifyAll(); }
            }
        })).start();
        for (Thread q : t) q.join();
        if (!says) return;
        long ready = all.stream().filter(o -> o.ready <= 0).count(), close = all.stream().filter(o -> o.far <= NEAR).count();
        double end = all.stream().mapToDouble(o -> o.ready).max().orElse(0);
        System.out.printf(Locale.ROOT, "%d buildings every %.0f m (%.0f %% flats of %d blocks), %s in each, known %.0f s before, %d workers: ready at the burst %d (%.0f %%), the last building %.1f s after it; rate %.1f buildings a second%n", n, pitch, 100 * flats, kinds[3].at.size(), kg > 0 ? kg + " kg" : "1 to 19 kg", ahead, workers, ready, 100. * ready / n, Math.max(0, end), n / (end + ahead));
        System.out.printf(Locale.ROOT, "    within %.0f m of the player (%d buildings): %s%n    all: %s%n", NEAR, close, say(late, NEAR), say(late, 1e9));
    }
    static double at(One o) { return o.r == null ? 0 : o.r.now(); }
    static String say(List<double[]> l, double far) {
        double[] v = l.stream().filter(q -> q[1] <= far).mapToDouble(q -> q[0]).sorted().toArray();
        if (v.length == 0) return "nothing lost";
        return String.format(Locale.ROOT, "%d blocks lost, late by %.2f s in the middle, %.2f nine in ten, %.2f the last; over 2 s %.1f %%", v.length, v[v.length / 2], v[v.length * 9 / 10], v[v.length - 1], 100. * Arrays.stream(v).filter(q -> q > 2).count() / v.length);
    }
}
