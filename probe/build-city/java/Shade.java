package ua.zentix.destruction.law;

import java.util.*;

/**
 * What a house owes to its neighbours, and to land nobody has read: the houses within 130 m of one place worked with the whole city there, with only what lies within 160 m of the place, and each alone on bare ground.
 * In each row: blocks gone, and of the blocks gone in either how many differ.
 */
final class Shade {
    public static void main(String[] a) {
        City whole = City.drawn(600, 20, 1);
        for (double[] q : new double[][]{{15, 3}, {15, 5}, {15, 8}, {1000, 3}, {1000, 5}, {1000, 8}}) for (int pz : new int[]{0, 420}) {
            Nuke w = new Nuke(q[0], 0);
            int ox = -(int) Math.round(Nuke.range(q[1], 0, q[0])), reach = 700 - ox;
            List<City.House> near = whole.houses.stream().filter(h -> h.near(0, pz) < 130).toList();
            City part = new City(600);
            for (City.House h : whole.houses) if (h.near(0, pz) < 160) part.put(h.kind(), h.x(), h.z());
            City.Front f = front(whole, w, ox, reach), g = front(part, w, ox, reach);
            int[] n = new int[5];
            near.parallelStream().forEach(h -> {
                City one = new City(64);
                // the same place from the burst, the city's corner moved
                City.House k = one.put(h.kind(), -8, -18);
                int dx = h.x() + 8, dz = h.z() + 18;
                City.Front e = front(one, w, ox - dx, 0, -dz, reach);
                int[] x = Blow.of(f, w, ox, 1, 0, h, whole.from(h)).lost, y = Blow.of(g, w, ox, 1, 0, h, part.from(h)).lost, z = Blow.of(e, w, ox - dx, 1, -dz, k, one.from(k)).lost;
                synchronized (n) { n[0] += x.length; n[1] += y.length; n[2] += z.length; n[3] += apart(x, y); n[4] += apart(x, z); }
            });
            System.out.printf(Locale.ROOT, "%4.0f kt %.0f psi, %-9s %3d houses: whole city %6d | only 160 m known %6d, %5.1f %% other | each alone %6d, %5.1f %% other%n", q[0], q[1], pz == 0 ? "flats" : "low houses", near.size(), n[0], n[1], 100. * n[3] / Math.max(1, n[0]), n[2], 100. * n[4] / Math.max(1, n[0]));
        }
    }
    private static City.Front front(City c, Nuke w, int ox, int reach) { return front(c, w, ox, 0, 0, reach); }
    private static City.Front front(City c, Nuke w, int ox, int o, int oz, int reach) { City.Front f = new City.Front(c, ox, 1, oz, w, reach); f.sweep.field(f::note); return f; }
    private static int apart(int[] x, int[] y) { Set<Integer> s = new HashSet<>(); for (int v : x) s.add(v); int both = 0; for (int v : y) if (s.contains(v)) both++; return x.length + y.length - 2 * both; }
}
