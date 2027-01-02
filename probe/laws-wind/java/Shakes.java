package ua.zentix.destruction.law;

import java.util.*;

/** Shakes on whole houses: ./run.sh Shakes table | story. */
final class Shakes {
    static List<Winds.House> houses() {
        List<Winds.House> l = new ArrayList<>(Winds.more());
        l.add(new Winds.House("judges' brick, concrete floors", Cases.brick(), null)); l.add(new Winds.House("stone 6 x 5 of the table", Real.stone(6, 5), null)); l.add(new Winds.House("stone 9 x 8", Real.stone(9, 8), null));
        l.add(new Winds.House("Meadows", Real.meadows(), null)); l.add(new Winds.House("five storeys, posts", Cases.posts(), null)); l.add(new Winds.House("five storeys, infill", Trial.storeys(2), null)); l.add(new Winds.House("shed, no braces", Cases.shed(false), null)); l.add(new Winds.House("shed, braced", Cases.shed(true), null));
        l.add(new Winds.House("chimney 5 x 5, 28 high", Twenty.chimney(), null)); l.add(new Winds.House("stone tower 38 high", Buildings.tower(), null));
        return l;
    }
    /** Least g that takes this share. */
    static double least(Town t, double share, int way, double beat, double seconds) {
        double lo = .01, hi = 20;
        while (hi / lo > 1.02) { double m = Math.sqrt(lo * hi); Stand s = Winds.of(t); s.shake(m, way, beat, seconds); if (s.lost() >= Math.max(1, share * s.n)) hi = m; else lo = m; }
        return hi;
    }
    public static void main(String[] a) {
        if (a[0].equals("table")) {
            System.out.println("g at which a twentieth goes / half; the weaker way; it stays; 1 a second for 10 s; 2 for 10 s; 2 for 40 s; 10 for 10 s");
            houses().parallelStream().map(h -> {
                StringBuilder o = new StringBuilder(String.format("%-32s", h.name()));
                for (double[] q : new double[][]{{1e-4, 1e4}, {1, 10}, {2, 10}, {2, 40}, {10, 10}}) o.append(String.format(Locale.ROOT, " %5.2f / %-5.2f", Math.min(least(h.town(), .05, 0, q[0], q[1]), least(h.town(), .05, 4, q[0], q[1])), Math.min(least(h.town(), .5, 0, q[0], q[1]), least(h.town(), .5, 4, q[0], q[1]))));
                return o.toString();
            }).toList().forEach(System.out::println);
        } else for (Winds.House h : houses()) for (int way : new int[]{0, 4}) {
            Stand s = Winds.of(h.town());
            StringBuilder o = new StringBuilder();
            s.told = (g, went) -> { int c = 0; for (boolean b : went) if (b) c++; o.append(String.format(Locale.ROOT, " %.2f g: %d%% then %d;", g, 100 * s.lost() / s.n, c)); };
            s.shake(3, way, 2, 10);
            System.out.println(h.name() + (way == 0 ? " x" : " z") + o);
        }
    }
}
