package ua.zentix.destruction.law;
import java.util.*;
/** The tower with a third of its foot gone at a tenth of its strength, by step: what goes, when. */
final class Weak {
    public static void main(String[] a) {
        Town t = Buildings.tower(); List<int[]> l = Look.blocks(t);
        double strong = Double.parseDouble(a[0]);
        java.util.stream.IntStream.range(0, 4).parallel().mapToObj(k -> {
            Bear d = new Bear(t, l, Bear.STEP / (1 << k), strong);
            for (int i = 0; i < d.n; i++) if (Door.in(d, i, new int[]{0, 0, 0, 6, 1, 2})) d.take(i);
            StringBuilder s = new StringBuilder("step " + Bear.STEP / (1 << k) + ":");
            int was = 0;
            while (d.time < 60 && d.time - d.last < .5) { d.turn(); if (d.fell.size() != was) { int lo = 99, hi = 0; for (int i = was; i < d.fell.size(); i++) { lo = Math.min(lo, d.y[d.fell.get(i)]); hi = Math.max(hi, d.y[d.fell.get(i)]); } s.append(String.format(Locale.ROOT, " %.2fs +%d y%d-%d", d.time, d.fell.size() - was, lo, hi)); was = d.fell.size(); } }
            return s.append(" | ").append(was).append(" parts/step ").append(String.format(Locale.ROOT, "%.2f", (double) d.parted / d.steps)).toString();
        }).toList().forEach(System.out::println);
    }
}
