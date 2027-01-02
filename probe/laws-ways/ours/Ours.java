package front;

import java.util.*;
import java.nio.file.*;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/**
 * The engine's front at the judge's places. The judge's front is lower everywhere, in the open too, for its cells smear it; so what is compared is not its pressure but how far
 * in the open the same judge has as much, and what the open curve has there. Ours <file of the judge> <scene> ...: gauge, judge so read, ours, ours / judge, as it was.
 */
public final class Ours {
    public static void main(String[] a) throws Exception {
        Locale.setDefault(Locale.ROOT);
        Map<String, double[]> judge = new HashMap<>();
        for (String l : Files.readAllLines(Path.of(a[0]))) { String[] w = l.split(" "); if (w.length == 6) judge.computeIfAbsent(w[0], k -> new double[16])[Integer.parseInt(w[2])] = Double.parseDouble(w[3]); }
        int in = 0, all = 0;
        for (int q = 1; q < a.length; q++) {
            Scenes.Case c = Scenes.of(a[q]);
            int ox = (int) Math.floor(c.at()[0]), oy = (int) Math.floor(c.at()[1]), oz = (int) Math.floor(c.at()[2]);
            Stuff firm = Stuff.of(Material.FIRM, 1);
            boolean street = (a[q].startsWith("street") || a[q].startsWith("low"));
            OneFront.Wave wave = OneFront.Wave.tnt(c.kg() * (street ? 2 : 1));
            OneFront f = new OneFront(new OneFront.Land() {
                public Stuff at(int x, int y, int z) { return c.solid().at(x, y, z) ? firm : Stuff.AIR; }
                public int top(int x, int z) { return c.box()[4]; }
                public int low() { return c.box()[1]; }
                public int high() { return c.box()[4]; }
            }, ox, oy, oz, wave, 60);
            f.field((x, y, z, r) -> {});
            double[] free = judge.get(street ? "ground" : c.kg() == 8 ? "free8" : c.kg() == 19 ? "free19" : "free");
            double[] way = street ? new double[]{2, 4, 6, 8, 12, 16, 24, 32} : new double[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < c.gauges().length; i++) {
                double[] g = c.gauges()[i];
                int x = (int) Math.floor(g[0]), y = (int) Math.floor(g[1]), z = (int) Math.floor(g[2]);
                double r = Math.max(.5, Math.sqrt((x - ox) * (x - ox) + (y - oy) * (y - oy) + (z - oz) * (z - oz)));
                double p = wave.peak(r) * f.share(x, y, z, false), was = wave.peak(r) * f.open(x, y, z, false), j = judge.get(a[q])[i];
                int k = 0;
                while (k < way.length - 2 && free[k + 1] > j) k++;
                double at = way[k] * Math.pow(way[k + 1] / way[k], Math.log(free[k] / j) / Math.log(free[k] / free[k + 1])), pj = wave.peak(at);
                // nearer than the judge's first place in the open it says nothing
                if (at < way[0]) { s.append("  -"); continue; }
                all++; if (p / pj < 1.5 && pj / p < 1.5) in++;
                s.append(String.format("  %.0f/%.0f=%.2f (%.2f)", p / 1e3, pj / 1e3, p / pj, was / pj));
            }
            System.out.println(a[q] + s);
        }
        System.out.printf("within 1.5 times: %d of %d%n", in, all);
    }
}
