package ua.zentix.destruction.law;

import java.util.*;

/** ms of a thread for one burst outside a house, from the front to the last wall, warm: 19 kg at 4 and 6 blocks, 1250 kg at 20 and 40. */
final class FrontTime {
    public static void main(String[] a) {
        for (int w = 0; w < 2; w++) for (int[] q : new int[][]{{19, 4}, {19, 7}, {100, 12}, {1250, 20}, {1250, 40}}) {
            long z = 0;
            for (int i = 0; i < 6; i++) { Town t = Yard.house(0); List<int[]> at = Trial.blocks(t); Stand s = Blown.stand(t, at); if (i == 2) z = System.nanoTime(); Blown b = Blown.begin(t, s, new int[]{6, 0, -q[1]}, q[0], 1); b.on(Double.MAX_VALUE); b.answer(); }
            if (w > 0) System.out.printf("%d kg at %d: %.0f ms%n", q[0], q[1], (System.nanoTime() - z) / 4e6);
        }
    }
}
