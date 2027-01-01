package ua.zentix.destruction.law;

import java.lang.reflect.*;
import java.util.*;

/** Which question takes what, round by round, and how far the "as found" proof came. */
final class Why2 {
    static String steps(Stand s) {
        try {
            Method sag = m("sag"), rub = m("rubble"), jo = m("joints"), tip = m("tip", float[].class, double.class, Stand.Push[].class);
            StringBuilder b = new StringBuilder();
            while (true) {
                int x = (int) sag.invoke(s), y = (int) rub.invoke(s);
                if (x + y > 0) { b.append(" reach ").append(x).append(" rubble ").append(y); continue; }
                int j = (int) jo.invoke(s);
                if (j > 0) { b.append(" joints ").append(j); continue; }
                int t = (int) tip.invoke(s, null, 0., new Stand.Push[]{null});
                if (t == 0) return b.length() == 0 ? " nothing" : b.toString();
                b.append(" foot ").append(t);
            }
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    static Method m(String n, Class<?>... c) throws NoSuchMethodException { Method m = Stand.class.getDeclaredMethod(n, c); m.setAccessible(true); return m; }
    /** Whether as found it is proven 2.4 times over, and the greatest spare. */
    static String proven(Stand s) {
        try {
            boolean[] in = (boolean[]) m("stuck", double.class).invoke(s, 2.4), one = (boolean[]) m("stuck", double.class).invoke(s, 1.);
            Field f = Stand.class.getDeclaredField("spare"); f.setAccessible(true);
            double most = 0; int bad = 0; for (double v : (double[]) f.get(s)) { if (!(v < 1e300)) bad++; most = Math.max(most, v); }
            int c = 0, d = 0; if (in != null) for (boolean q : in) if (q) c++; if (one != null) for (boolean q : one) if (q) d++;
            return String.format(Locale.ROOT, "unproven at 2.4: %d, at 1: %d, greatest spare %.3g, NaN or endless %d", c, d, most, bad);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    static Site snake(int turns, int len, Stuff q) { Site s = new Site().set(0, 0, 0, q); for (int z = 0; z < turns; z++) if (z % 2 == 0) s.box(0, 1, z, len, 1, z, q); else s.set(z % 4 == 1 ? len : 0, 1, z, q); return s; }
    static Site maze(int k0, int w, Stuff q) { Site s = new Site(); for (int k = 0; k < k0; k++) { s.box(0, 2 * k + 1, 0, w, 2 * k + 1, w, q); int p = k % 2 == 0 ? 0 : w; s.set(p, 2 * k, p, q); } return s; }
    public static void main(String[] a) {
        for (var e : List.of(Map.entry("mail walk on one foot: snake of stone, 9 rows of 20", snake(9, 20, Site.S)), Map.entry("21 rows of 30", snake(21, 30, Site.S)), Map.entry("41 rows of 30", snake(41, 30, Site.S)), Map.entry("75 rows of 60", snake(75, 60, Site.S)),
                Map.entry("maze tower 4 x 10x10", maze(4, 9, Site.S)), Map.entry("maze tower 8 x 10x10", maze(8, 9, Site.S)), Map.entry("maze tower 20 x 10x10", maze(20, 9, Site.S)), Map.entry("maze tower 8 x 20x20", maze(8, 19, Site.S)), Map.entry("maze tower 20 x 20x20 brick", maze(20, 19, Site.K)), Map.entry("maze 12 x 30x30", maze(12, 29, Site.S)),
                Map.entry("obsidian under a ceiling", new Site().box(0, 0, 0, 8, 4, 8, Site.K).box(1, 0, 1, 7, 4, 7, Site.O).box(0, 5, 0, 8, 5, 8, Site.B).set(4, 4, 4, Stuffs.FIRM)))) {
            Stand s = e.getValue().stand();
            System.out.printf("%-54s %5d: %s; untouched:%s%n", e.getKey(), s.n, proven(s), steps(s));
        }
        Site w = Site.all().get("archbridge");
        for (int[] b : new int[][]{{1, 8, -1, 1, 11, 2}, {20, 8, 0, 23, 10, 2}, {1, 6, -2, 3, 13, 3}, {1, 9, 0, 1, 9, 2}, {2, 9, 0, 2, 9, 2}, {12, 9, 0, 12, 9, 2}, {6, 9, 0, 6, 9, 2}, {1, 9, 1, 1, 9, 1}}) {
            Stand s = w.stand();
            for (int i = 0; i < s.n; i++) if (s.x[i] >= b[0] && s.y[i] >= b[1] && s.z[i] >= b[2] && s.x[i] <= b[3] && s.y[i] <= b[4] && s.z[i] <= b[5]) s.here[i] = false;
            int c = s.lost();
            System.out.printf("arch bridge less %s (%d):%s%n", Arrays.toString(b), c, steps(s));
        }
        for (int y = 9; y >= 0; y--) { StringBuilder l = new StringBuilder(); for (int x = 0; x <= 24; x++) l.append(w.t.at(x, y, 1).solid() ? '#' : '.'); System.out.println(l); }
    }
}
