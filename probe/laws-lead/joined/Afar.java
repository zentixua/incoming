package ua.zentix.destruction.law;
import java.util.*;
/** A house and a charge far off: lost by the front alone, with the gas in the air, by the wave, by the wave at half the step; and seconds of each. Then the same house turned and mirrored by the wave. Args: none. */
final class Afar {
    static Set<List<Integer>> lost(Blown b) { b.on(Double.MAX_VALUE); Set<List<Integer>> l = new HashSet<>(); for (Blown.Gone g : b.answer()) l.add(List.of(g.x(), g.y(), g.z())); return l; }
    public static void main(String[] a) {
        for (int kind = 0; kind < 2; kind++) for (double[] q : new double[][]{{19, 12}, {19, 16}, {64, 20}, {180, 45}, {900, 52}, {900, 75}, {900, 120}}) {
            Town t = Yard.house(kind); List<int[]> blocks = Trial.blocks(t); int[] c = {-(int) q[1], 1, 5};
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%d %5.0f kg at %3.0f m, of %d: ", kind, q[0], q[1], blocks.size()));
            for (int way = 0; way < 4; way++) {
                Stand st = Blown.stand(t, blocks); long at = System.nanoTime();
                Blown b = way == 0 ? new Blown(t, st, c, q[0], 1, false, null, true) : way == 1 ? new Blown(t, st, c, q[0], 1, false) : Blown.begin(t, st, c, q[0], way == 2 ? 1 : .5);
                s.append(String.format(Locale.ROOT, "%s %4d (%.2f s)  ", new String[]{"front", "gas", "wave", "half step"}[way], lost(b).size(), (System.nanoTime() - at) / 1e9));
            }
            System.out.println(s);
        }
    }
}
