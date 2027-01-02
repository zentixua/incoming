package ua.zentix.destruction.law;
import java.util.*;
/** The air alone: nanoseconds a block and step, in the box of a house with 4 kg in it, older and new form. */
final class Kernel {
    public static void main(String[] a) {
        Town t = (Town) Home.OF[1][1];
        Gas.Land l = (x, y, z) -> y < 0 || t.at(x, y, z).solid();
        int x0 = -3, x1 = 20, y1 = 13, z1 = 14;
        for (int turn = 0; turn < 4; turn++) {
            Air n = new Air(l, x0, -1, x0, x1, y1, z1); n.from(4.5, 1.5, 5.5); n.give(n.at(4, 1, 5), 4 * Rooms.HEAT, 4); n.tau = 1e-4;
            Gas o = new Gas(l, x0, -1, x0, x1, y1, z1); o.from(4.5, 1.5, 5.5); o.give(o.at(4, 1, 5), 4 * Rooms.HEAT, 4);
            long z = System.nanoTime(); for (int i = 0; i < 500; i++) n.on(1e-3); double p = System.nanoTime() - z;
            z = System.nanoTime(); for (int i = 0; i < 300; i++) o.on(1e-3); double q = System.nanoTime() - z;
            System.out.printf(Locale.ROOT, "%d blocks; new: %d steps for 0.5 s, %.1f ns a block and step, %.0f ms; older: %d steps for 0.3 s, %.1f ns, %.0f ms%n", n.all, n.steps, p / n.all / n.steps, p / 1e6, o.steps, q / n.all / o.steps, q / 1e6);
        }
    }
}
