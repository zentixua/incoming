package ua.zentix.destruction.law;
import java.util.*;
/** Does what is hurt come to rest: top speed by second, for cuts by name. */
final class Quiet {
    public static void main(String[] a) {
        for (Twenty.Cut c : Twenty.cuts()) for (String w : a) if (c.name().startsWith(w + " ")) {
            Bear b = new Bear(c.t(), Look.blocks(c.t()));
            int[] o = c.box();
            for (int i = 0; i < b.n; i++) if (b.x[i] >= o[0] && b.x[i] <= o[3] && b.y[i] >= o[1] && b.y[i] <= o[4] && b.z[i] >= o[2] && b.z[i] <= o[5]) b.take(i);
            StringBuilder s = new StringBuilder(c.name() + ":");
            for (int k = 0; k < 15; k++) { for (int j = 0; j < 1 / b.dt; j++) b.turn(); double t = 0; int at = 0; for (int i = 0; i < 6 * b.n; i++) if (b.here[i / 6] && i % 6 < 3 && Math.abs(b.v[i]) > t) { t = Math.abs(b.v[i]); at = i; } s.append(String.format(Locale.ROOT, " %.1e@%d,%d,%d%s", t, b.x[at / 6], b.y[at / 6], b.z[at / 6], "xyz".charAt(at % 6))); }
            System.out.println(s);
        }
    }
}
