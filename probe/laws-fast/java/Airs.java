package ua.zentix.destruction.law;

import java.util.*;

/** What the air of a house asks when a charge goes off in it. kg. */
final class Airs {
    public static void main(String[] a) {
        Solid.strength = .4;
        for (int again = 0; again < 2; again++) for (int k = 0; k < 3; k++) {
            Town t = (Town) Home.OF[k][1];
            House h = new House(t, Trial.blocks(t), new int[]{4, 1, 5}, Double.parseDouble(a[0]), .8);
            h.run(12, 1);
            System.out.printf(Locale.ROOT, "%-8s air %.2f s, shaping %.2f, pressing %.2f, solid %.2f; calm at %.3f, pieces %d%n", Home.OF[k][0], h.nsAir / 1e9, h.nsMesh / 1e9, h.nsFace / 1e9, h.nsSolid / 1e9, h.calmAt, h.air.pieces());
        }
    }
}
