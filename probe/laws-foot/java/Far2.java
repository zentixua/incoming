package ua.zentix.destruction.law;

import java.util.*;

/** A far charge before each kind of house, by the law of bursts as the game has it: ./run.sh Far2 kind kg metres. -Dmoved=true on a law printed by trace.py: the feet. */
final class Far2 {
    public static void main(String[] a) {
        City.Kind k = City.kinds()[Integer.parseInt(a[0])];
        double kg = Double.parseDouble(a[1]);
        int d = Integer.parseInt(a[2]);
        City c = new City(64);
        City.House h = c.put(k, -8, -5);
        List<int[]> at = new ArrayList<>();
        for (int i = 0; i < h.at()[0].length; i++) at.add(new int[]{h.at()[0][i], h.at()[1][i], h.at()[2][i]});
        Stand s = Blown.stand(c.from(h), at);
        Blown b = new Blown(c.from(h), s, new int[]{-d - h.x(), 1, -h.z()}, 1.8 * kg, 1);
        int out = 0;
        for (boolean q : b.broken) if (q) out++;
        long all = 0, gone = 0;
        for (int i = 0; i < s.n; i++) { all += b.px.blow[i]; if (b.broken[i]) gone += b.px.blow[i]; }
        s.blow(b.broken, b.px, b.pz);
        System.out.printf(Locale.ROOT, "%s, %.0f kg at %d m: broken %d, lost %d of %d; along x %d N s handed on, %d of it by walls that broke; over at %.2f s%n", k.name(), kg, d, out, s.lost(), s.n, all, gone, b.end);
    }
}
