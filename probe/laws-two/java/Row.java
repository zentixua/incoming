package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** A row of brick houses with a charge on each roof, as build-weapons has it: what the event costs one thread. Args: kg, s between, link, numbers of houses. */
final class Row {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]), every = Double.parseDouble(a[1]), link = Double.parseDouble(a[2]);
        for (int q = 3; q < a.length; q++) {
            int m = Integer.parseInt(a[q]);
            Town t = new Town(); List<Many.Charge> l = new ArrayList<>();
            for (int h = 0; h < m; h++) { int x = 16 * h; for (int f = 0; f < 2; f++) t.box(x, 4 * f, 0, x + 10, 4 * f + 3, 8, Stuffs.BRICK).box(x, 4 * f + 3, 0, x + 10, 4 * f + 3, 8, Stuffs.BOARDS).box(x + 1, 4 * f, 1, x + 9, 4 * f + 2, 7, Stuff.AIR).box(x + 2, 4 * f + 1, 0, x + 2, 4 * f + 1, 0, Stuff.AIR); l.add(new Many.Charge(x + 5, 8, 4, kg, h * every)); }
            List<int[]> at = Trial.blocks(t, -10, 0, -10, 16 * m + 10, 12, 20);
            Set<Long> one = null; double s = 0;
            for (int k = 0; k < 2; k++) {
                Many.BIG = k == 0 && Boolean.getBoolean("against");
                if (k == 0 && !Many.BIG && m > 2) continue;
                for (var w : Many.TIME) w.reset();
                long z = System.nanoTime();
                Village v = new Village(t, at, l, link, 1);
                for (double w : v.moments) { v.comes(w); double to = v.after(w); v.many.forEach(e -> e.on(to)); }
                Set<Long> g = Mark.keys(v.answer().stream().map(p -> new int[]{p.x(), p.y(), p.z()}).toList());
                s = (System.nanoTime() - z) / 1e9;
                System.out.printf(Locale.ROOT, "%d houses, %.0f kg every %.2f s, link %.0f%s: %d events, %d of %d lost%s, %.1f s (bare ground, air, fronts, faces, a charge coming, the solid: %s)%n", m, kg, every, link, Many.BIG ? ", all the air at every charge" : "", v.many.size(), g.size(), at.size(), one == null ? "" : ", " + Mark.apart(one, g) + " others", s, Arrays.stream(Many.TIME).map(w -> String.format(Locale.ROOT, "%.1f", w.sum() / 1e9)).collect(Collectors.joining(", ")));
                if (Many.BIG) one = g;
            }
        }
    }
}
