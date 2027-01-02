package ua.zentix.destruction.law;
import java.util.*;
/** The metre grid alone, all of a house's box awake: million cells worked a second by one thread. */
final class Loops {
    public static void main(String[] a) {
        Town t = (Town) Home.OF[1][1];
        Gas.Land l = (x, y, z) -> y < 0 || t.at(x, y, z).solid();
        StringBuilder s = new StringBuilder();
        for (int turn = 0; turn < Integer.getInteger("turns", 8); turn++) {
            Air n = new Air(l, -4, -1, -4, 21, 14, 15); n.from(4.5, 1.5, 5.5); n.give(n.at(4, 1, 5), 4 * Blown.HEAT, 4); n.tau = 1e-4;
            for (int i = 0; i < 60; i++) n.on(1e-3);
            long was = n.steps, z = System.nanoTime();
            for (int i = 0; i < 400; i++) n.on(1e-3);
            double p = System.nanoTime() - z;
            s.append(String.format(Locale.ROOT, " %.0f", 1e3 * n.nx * n.nz * ((int) Spent.get(n, "last") - (int) Spent.get(n, "first")) * (n.steps - was) / p));
        }
        System.out.println(System.getProperty("java.version") + ", million cells a second:" + s);
    }
}
