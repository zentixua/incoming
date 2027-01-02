package ua.zentix.destruction.law;

import front.OneFront;
import swift.Sweep;

import java.util.*;

/** The front's fields by one thread as #1668 has them, and by several: the same to the last bit? kg, threads. */
final class Fields {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]);
        Ward w = new Ward(200, 24, 14, 1, 319);
        int reach = Math.min(284, Sweep.reach(1.8 * kg, true));
        OneFront.Land l = new OneFront.Land() { public Stuff at(int x, int y, int z) { return w.at(x, y, z); } public int top(int x, int z) { return w.top(x, z); } public int low() { return w.low(); } public int high() { return w.high(); } };
        for (int again = 0; again < 4; again++) {
            OneFront one = new OneFront(l, 0, 1, 0, 1.8 * kg, reach);
            StringBuilder p = new StringBuilder(), q = new StringBuilder();
            long z = System.nanoTime();
            one.field((x, y, v, r) -> p.append(x).append(' ').append(y).append(' ').append(v).append(' ').append(r).append(';'));
            double slow = (System.nanoTime() - z) / 1e6;
            StringBuilder say = new StringBuilder();
            Sweep f = null;
            for (int t = 1; t <= Integer.parseInt(a[1]); t++) try (Crew c = new Crew(t)) {
                f = new Sweep(w, 0, 1, 0, 1.8 * kg, reach);
                if (t > 1) f.threads = c;
                q.setLength(0);
                z = System.nanoTime();
                f.field((x, y, v, r) -> q.append(x).append(' ').append(y).append(' ').append(v).append(' ').append(r).append(';'));
                say.append(String.format(Locale.ROOT, ", %d threads %.0f ms", t, (System.nanoTime() - z) / 1e6));
            }
            int off = 0;
            for (int x = -200; x < 200; x += 3) for (int v = -200; v < 200; v += 3) for (int y = 0; y < 60; y += 7) for (int i = 0; i < 2; i++) if (one.share(x, y, v, i == 1) != f.share(x, y, v, i == 1)) off++;
            System.out.printf(Locale.ROOT, "as it is %.0f ms%s; shares that differ %d; what breaks is %s%n", slow, say, off, p.compareTo(q) == 0 ? "the same in the same order" : "NOT THE SAME");
        }
    }
}
