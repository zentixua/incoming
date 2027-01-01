package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.stream.*;

/** One charge in a house, by laws-one's House and by what is quick here (front, air, solid): do they lose the same, measured by what half the step does to House itself. Strength, kg. */
final class Indoors {
    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        double kg = Double.parseDouble(a[1]);
        Sweep.Wave wave = Sweep.Wave.tnt(kg);
        float[] arrives = Plot.arrivals(wave, 200);
        for (int q = 0; q < 3; q++) {
            if (a.length > 2 && Integer.parseInt(a[2]) != q) continue;
            Town t = (Town) Home.OF[q][1];
            List<int[]> at = Trial.blocks(t);
            Ward.House h = new Ward.House(q, 2000 + q, t, 0, 0, 17, 11, 10, at);
            Rest.know(h);
            // as House has it: walls do not open to the front, panes do
            Sweep.Land l = new Sweep.Land() {
                public Stuff at(int x, int y, int z) { Stuff s = t.at(x, y, z); return s == Stuffs.GLASS || !s.solid() || y < 0 ? s : Stuffs.FIRM; }
                public int top(int x, int z) { for (int y = 10; y >= 0; y--) if (t.at(x, y, z) != Stuff.AIR) return y; return -1; }
                public int low() { return -4; }
                public int high() { return 11; }
            };
            int[][] c = a.length > 3 ? new int[][]{Places.AT[Integer.parseInt(a[3])]} : Places.AT;
            List<Set<List<Integer>>> one = IntStream.range(0, 2 * c.length).parallel().mapToObj(k -> House.of(t, at, c[k / 2], kg, k % 2 == 0 ? 1 : .5, null)).toList();
            double[] ns = new double[2];
            List<Set<List<Integer>>> two = IntStream.range(0, c.length).parallel().mapToObj(k -> {
                Sweep f = new Sweep(l, c[k][0], c[k][1], c[k][2], wave, 60);
                Map<Long, Float> panes = new HashMap<>();
                f.field((x, y, z, r) -> panes.merge(Town.key(x, y, z), r, Math::min));
                Plot p = new Plot(h, List.of(new Plot.Charge(kg, c[k][0], c[k][1], c[k][2], f, wave, arrives, panes)), !Boolean.getBoolean("quick"));
                p.run();
                synchronized (ns) { ns[0] += p.nsAir / 1e9; ns[1] += (p.ns - p.nsAir) / 1e9; }
                Set<List<Integer>> s = new HashSet<>();
                for (int i = 0; i < p.many; i++) s.add(List.of(p.s.x[p.lost[i]], p.s.y[p.lost[i]], p.s.z[p.lost[i]]));
                return s;
            }).toList();
            int lost = 0, half = 0, mine = 0, off = 0;
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < c.length; k++) {
                var x = one.get(2 * k); var y = one.get(2 * k + 1); var z = two.get(k);
                lost += x.size(); mine += z.size(); half += Lawful.off(x, y); off += Lawful.off(x, z);
                s.append("  ").append(x.size()).append('/').append(y.size()).append('/').append(z.size());
            }
            System.out.printf(Locale.ROOT, "%s, %.0f kg at %d places: House loses %d, this %d; they differ by %.1f %% of the lost, House from itself at half the step by %.1f %%; a house here: air %.2f s, solid %.2f s%n  House / at half the step / this:%s%n", Home.OF[q][0], kg, c.length, lost, mine, 100. * off / lost, 100. * half / lost, ns[0] / c.length, ns[1] / c.length, s);
        }
    }
}
