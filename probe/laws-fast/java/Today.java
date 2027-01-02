package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** The same burst with what the mod has today behind the same front and order of work: {@code Break} says which blocks the front takes, {@code Frame} what of the rest still holds (by {@code Fall}: settled, no picture). kg, player's x, z, threads. */
final class Today {
    public static void main(String[] a) throws Exception {
        double kg = Double.parseDouble(a[0]), px = Double.parseDouble(a[1]), pz = Double.parseDouble(a[2]);
        int threads = Integer.parseInt(a[3]);
        run(new Ward(110, 24, 14, 3, 319), 20000, 60, 0, threads, false);
        Ward w = new Ward(200, 24, 14, 1, 319);
        System.out.println(run(w, kg, px, pz, threads, false));
        System.out.println(run(w, kg, px, pz, threads, true));
    }

    static String run(Ward w, double kg, double px, double pz, int threads, boolean outwards) throws Exception {
        Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
        int reach = Math.min((int) (w.half * 1.42), Sweep.reach(1.8 * kg, true));
        long start = System.nanoTime();
        float[] arrives = Plot.arrivals(wave, reach + 64);
        Sweep f = new Sweep(w, 0, 1, 0, 1.8 * kg, reach);
        Map<Long, Float> gone = new HashMap<>();
        try (Crew c = new Crew(threads)) { f.threads = c; f.field((x, y, z, r) -> gone.merge(Town.key(x, y, z), r, Math::min)); }
        f.threads = null;
        double fields = (System.nanoTime() - start) / 1e9;
        Plot.Charge c = new Plot.Charge(0, 0, 1, 0, f, wave, arrives, gone);
        List<Ward.House> l = new ArrayList<>(w.houses);
        l.sort(Comparator.comparingDouble(h -> outwards ? Math.hypot(h.x() + 8, h.z() + 6) : far(h, px, pz)));
        AtomicInteger next = new AtomicInteger(), knocked = new AtomicInteger(), fallen = new AtomicInteger();
        AtomicLong boxes = new AtomicLong(), falls = new AtomicLong(), most = new AtomicLong();
        int[][] all = new int[w.houses.size()][];
        ConcurrentLinkedQueue<double[]> late = new ConcurrentLinkedQueue<>();
        Ahead.all(threads, () -> {
            for (int i; (i = next.getAndIncrement()) < l.size(); ) {
                Ward.House h = l.get(i);
                long z = System.nanoTime();
                Removals r = new Removals();
                float[] first = {Float.MAX_VALUE};
                if (c.close(h)) { for (int[] b : h.at()) { Float d = gone.get(Town.key(b[0] + h.x(), b[1], b[2] + h.z())); if (d != null) { r.add(b[0], b[1], b[2], 0, 0, 0, false, false); first[0] = Math.min(first[0], d); } } }
                else f.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, v, d) -> { if (h.town().at(x - h.x(), y, v - h.z()).form() != Stuff.Form.VOID && y >= 0) { r.add(x - h.x(), y, v - h.z(), 0, 0, 0, false, false); first[0] = Math.min(first[0], d); } });
                long y = System.nanoTime();
                boxes.addAndGet(y - z);
                int n = r.size;
                Fall fall = n == 0 ? null : Fall.after(h.town(), r, 48);
                long e = System.nanoTime() - y;
                falls.addAndGet(e);
                most.accumulateAndGet(e, Math::max);
                knocked.addAndGet(n);
                TreeSet<Integer> lost = new TreeSet<>();
                for (int k = 0; k < n; k++) lost.add(r.x[k] << 16 | r.y[k] << 8 | r.z[k]);
                if (fall != null) { fallen.addAndGet(fall.fell.size()); for (int[] b : fall.fell) lost.add(b[0] << 16 | b[1] << 8 | b[2]); }
                all[h.id()] = lost.stream().mapToInt(k -> k).toArray();
                if (!lost.isEmpty()) late.add(new double[]{(System.nanoTime() - start) / 1e9 - Plot.at(arrives, first[0]), far(h, px, pz)});
            }
        });
        double end = (System.nanoTime() - start) / 1e9;
        List<Double> near = new ArrayList<>(), far = new ArrayList<>();
        for (double[] d : late) (d[1] < 64 ? near : far).add(d[0]);
        Collections.sort(near); Collections.sort(far);
        long mark = 0;
        for (int[] x : all) mark = mark * 1000003 + Arrays.hashCode(x);
        return String.format(Locale.ROOT, "%.0f kg, %s first, %d threads: fields %.2f s; houses near the player answered %.2f s after the front came to them in the middle, %.2f at most; farther off %.2f, %.2f; all in %.1f s; threads: fronts in blocks %.1f s, falls %.1f s (one house %.0f ms in the mean, %.0f at most); %d blocks knocked out, %d fell; ruin %016x",
            kg, outwards ? "the place" : "the player", threads, fields, Burst.of(near, .5), Burst.of(near, 1), Burst.of(far, .5), Burst.of(far, 1), end, boxes.get() / 1e9, falls.get() / 1e9, falls.get() / 1e6 / l.size(), most.get() / 1e6, knocked.get(), fallen.get(), mark);
    }

    private static double far(Ward.House h, double px, double pz) { return Math.hypot(Math.max(0, Math.max(h.x() - px, px - h.x() - h.wide())), Math.max(0, Math.max(h.z() - pz, pz - h.z() - h.deep()))); }
}
