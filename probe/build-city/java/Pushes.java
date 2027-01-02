package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;

/** M5: one peak, a longer and longer push; and a short one beside the law as TNT has it ({@link Blown}, charges so far off that no gas is worked). */
final class Pushes {
    public static void main(String[] a) {
        City.Kind[] kinds = City.kinds();
        double[] last = {.01, .02, .04, .08, .15, .3, .6, 1, 2, 3};
        for (double kpa : new double[]{14, 35, 70}) for (int i : new int[]{0, 2, 3, 5, 7, 9}) {
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%2.0f kPa %-24s", kpa, kinds[i].name()));
            int most = 0;
            double back = 0;
            for (double t : last) {
                Sweep.Wave w = new Sweep.Wave() { public double peak(double r) { return 1000 * kpa * 1000 / r; } public double impulse(double r) { return peak(r) * t / 2; } };
                City c = new City(64);
                City.House h = c.put(kinds[i], -8, -18);
                City.Front f = new City.Front(c, -1000, 1, 0, w, 1100);
                f.sweep.field(f::note);
                Blow b = Blow.of(f, w, -1000, 1, 0, h, c.from(h));
                int n = b.lost.length, all = h.at()[0].length;
                back = Math.max(back, 100. * (most - n) / all);
                most = Math.max(most, n);
                s.append(String.format(Locale.ROOT, " %5.1f", 100. * n / all));
            }
            System.out.println(s + String.format(Locale.ROOT, " %% at %s s; falls back by %.1f at most", Arrays.toString(last), back));
        }
        System.out.println("TNT: blocks lost here, by Blown, the same in both");
        for (int i : new int[]{3, 5, 7, 9}) for (double[] q : new double[][]{{100, 45}, {500, 75}}) for (double near : new double[]{1, .7}) {
            City c = new City(64);
            City.House h = c.put(kinds[i], -8, -5);
            int d = (int) (q[1] * near);
            Sweep.Wave w = Sweep.Wave.tnt(1.8 * q[0]);
            City.Front f = new City.Front(c, -d, 1, 0, w, d + 60);
            f.sweep.field(f::note);
            Blow b = Blow.of(f, w, -d, 1, 0, h, c.from(h));
            List<int[]> at = new ArrayList<>();
            for (int k = 0; k < h.at()[0].length; k++) at.add(new int[]{h.at()[0][k], h.at()[1][k], h.at()[2][k]});
            Set<Integer> own = new HashSet<>(), theirs = new HashSet<>();
            for (int v : b.lost) own.add(v);
            for (Blown.Gone g : Blown.burst(c.from(h), at, -d - h.x(), 1, -h.z(), 1.8 * q[0])) theirs.add(g.x() << 16 | g.y() << 8 | g.z());
            int o = own.size(), t = theirs.size();
            own.retainAll(theirs);
            System.out.printf(Locale.ROOT, "%5.0f kg at %3d m (%.1f kPa, %.0f ms) %-20s %4d %4d %4d%n", q[0], d, w.peak(d) / 1000, 2000 * w.impulse(d) / w.peak(d), h.kind().name(), o, t, own.size());
        }
    }
}
