package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.stream.*;

/** Every house of a town by itself, to its end: what the solid asks, and when blocks are lost. kg, half the town, quick|light, every how many-th house. */
final class All {
    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(System.getProperty("strength", ".4"));
        double kg = Double.parseDouble(a[0]);
        int half = Integer.parseInt(a[1]), every = Integer.parseInt(a[3]);
        boolean swift = a[2].equals("light");
        Ward w = new Ward(half, 24, 14, 1, 319);
        Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
        int reach = Math.min((int) (half * 1.42), Sweep.reach(1.8 * kg, true));
        Sweep f = new Sweep(w, 0, 1, 0, 1.8 * kg, reach);
        Map<Long, Float> panes = new HashMap<>();
        f.field((x, y, z, s) -> panes.merge(Town.key(x, y, z), s, Math::min));
        float[] arrives = Plot.arrivals(wave, reach + 64);
        List<Ward.House> l = w.houses.stream().filter(h -> h.id() % every == 0).toList();
        long z0 = System.nanoTime();
        List<Plot> r = l.parallelStream().map(h -> { Plot p; synchronized (All.class) { p = new Plot(h, List.of(new Plot.Charge(0, 0, 1, 0, f, wave, arrives, panes)), swift); } p.run(); return p; }).toList();
        System.out.printf(Locale.ROOT, "%.0f kg, %d houses, %s, wall %.1f s%n", kg, l.size(), a[2], (System.nanoTime() - z0) / 1e9);
        double[] ring = {0, 32, 64, 96, 128, 192, 400};
        for (int k = 0; k + 1 < ring.length; k++) {
            double lo = ring[k], hi = ring[k + 1];
            List<Plot> q = r.stream().filter(p -> { double d = Math.hypot(p.house.x() + p.house.wide() / 2., p.house.z() + p.house.deep() / 2.); return d >= lo && d < hi; }).toList();
            if (q.isEmpty()) continue;
            List<Double> ages = new ArrayList<>();
            for (Plot p : q) for (int i = 0; i < p.many; i++) ages.add(p.when[i] - p.begins);
            Collections.sort(ages);
            double cpu = q.stream().mapToLong(p -> p.ns).sum() / 1e9, play = q.stream().mapToDouble(p -> p.t).sum();
            System.out.printf(Locale.ROOT, "  %3.0f to %3.0f m: %3d houses, peak %4.0f kPa, %4.1f %% lost; %.2f s of a thread a house for %.2f s of play; a block is lost %.3f s after the front in the middle, 90 %% by %.2f, last %.2f%n", lo, hi, q.size(), q.stream().mapToDouble(p -> Arrays.stream(p.peak).max().orElse(0)).average().orElse(0) / 1e3,
                100. * q.stream().mapToInt(p -> p.many).sum() / q.stream().mapToInt(p -> p.n).sum(), cpu / q.size(), play / q.size(), ages.isEmpty() ? 0 : ages.get(ages.size() / 2), ages.isEmpty() ? 0 : ages.get(ages.size() * 9 / 10), ages.isEmpty() ? 0 : ages.getLast());
        }
        long sum = 0;
        for (Plot p : r) { Set<Integer> s = new TreeSet<>(); for (int i = 0; i < p.many; i++) s.add(p.lost[i]); sum = sum * 31 + s.hashCode() * 7919L + p.house.id(); }
        System.out.printf("  lost in all %d, mark of the ruin %016x%n", r.stream().mapToInt(p -> p.many).sum(), sum);
    }
}
