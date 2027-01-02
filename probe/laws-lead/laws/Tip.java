package ua.zentix.destruction.law;
import java.util.*;
/** Does what has lost its foot tip, if one only waits for it? How far its top has moved, by time. */
final class Tip {
    public static void main(String[] a) {
        Solid.strength = .4;
        for (Twenty.Case c : Twenty.cases()) if (c.building() == 8 && c.cause().take()[5] == 2 || c.building() == 13) {
            List<int[]> at = Trial.blocks(c.town());
            Quick d = new Quick(c.town(), at, .8);
            for (int[] p : at) if (Twenty.in(c.cause().take(), p)) { int i = d.s.at(p[0], p[1], p[2]); if (i >= 0) d.s.take(i); }
            System.out.println(c.name());
            double look = 0;
            for (double t : new double[]{.25, .5, 1, 2, 3, 4, 6, 8}) {
                while (d.time < t) { if (d.time >= look) { d.s.release(d.fell); look += 1 / 240.; } d.step(); }
                double far = 0, v = 0; int on = 0, lies = 0;
                for (int i = 0; i < d.n; i++) if (d.s.here[i]) { far = Math.max(far, Quick.length(d.s.q[6 * i], d.s.q[6 * i + 1], d.s.q[6 * i + 2])); v = Math.max(v, Quick.length(d.v[6 * i], d.v[6 * i + 1], d.v[6 * i + 2])); }
                for (int e = 0; e < d.m; e++) if (d.parted[e]) lies++;
                System.out.printf(Locale.ROOT, "   %.2f s: moved at most %.3f m, %.3f m/s; fell %d; last gave at %.2f; parted %d%n", d.time, far, v, d.fell.size(), d.last, lies);
            }
        }
    }
}
