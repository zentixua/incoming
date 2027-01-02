package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** What is left of the tower after a charge in its foot, course by course, and how far it stands off its place. Charge x y z, then kg ... */
final class Left {
    public static void main(String[] a) {
        Town t = Buildings.tower(); List<int[]> l = Look.blocks(t);
        int[] c = {Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2])};
        IntStream.range(3, a.length).parallel().mapToObj(k -> { double kg = Double.parseDouble(a[k]);
            StringBuilder s = new StringBuilder();
            for (double f : new double[]{1, .5}) {
            Bear d = new Charge(t, l, c, kg, Bear.STEP * f).run(120, 1).d;
            int[] n = new int[38]; double[] off = new double[38];
            for (int i = 0; i < d.n; i++) if (d.here[i]) { n[d.y[i]]++; off[d.y[i]] = Math.max(off[d.y[i]], Math.sqrt(d.q[6 * i] * d.q[6 * i] + d.q[6 * i + 1] * d.q[6 * i + 1] + d.q[6 * i + 2] * d.q[6 * i + 2])); }
            s.append(String.format(Locale.ROOT, "%.2f kg step x%.1f: %d lost, %.1f s; left by course (off, m):", kg, f, d.fell.size(), d.time));
            for (int y = 0; y < 38; y++) s.append(String.format(Locale.ROOT, " %d%s", n[y], off[y] > .3 ? String.format(Locale.ROOT, "(%.1f)", off[y]) : ""));
            s.append("\n"); }
            return s.toString(); }).toList().forEach(System.out::print);
    }
}
