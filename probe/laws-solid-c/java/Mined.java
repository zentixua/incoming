package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Every block of every building mined, one at a time: the most that falls, and how many blocks are such that more than 3 % of the building goes with them. And nested takes: who loses more keeps less. */
final class Mined {
    public static void main(String[] a) {
        Map<String, Town> of = new LinkedHashMap<>(Charges.OF);
        of.put("wall alone", Cases.wall(false));
        of.put("shed", Cases.shed(false));
        of.put("mast", Cases.mast(1, 20));
        of.put("island", Cases.island());
        if (a.length > 0) { of.clear(); of.put("flats", Buildings.flats()); }
        int every = a.length > 0 ? Integer.parseInt(a[0]) : 1;
        for (var o : of.entrySet()) {
            Town t = o.getValue();
            int[][] at = Run.blocks(t);
            int n = at[0].length, step = n > 1500 ? Math.max(every, 5) : every;
            int[][] r = IntStream.range(0, n / step).parallel().map(k -> k * step).mapToObj(i -> {
                Stand s = new Stand(t, at[0], at[1], at[2]);
                s.lose(at[0][i], at[1][i], at[2][i]);
                s.settle();
                return new int[]{i, s.lost() - 1, s.byFoot};
            }).toArray(int[][]::new);
            int[] most = Arrays.stream(r).max(Comparator.comparingInt(q -> q[1])).orElseThrow();
            long over = Arrays.stream(r).filter(q -> q[1] > .03 * n).count(), none = Arrays.stream(r).filter(q -> q[1] == 0).count();
            System.out.printf(Locale.ROOT, "%-18s %5d blocks, %d tried: nothing more falls at %.1f %%; most %d at %d %d %d (by the foot %d); over 3 %% at %d%n", o.getKey(), n, r.length, 100. * none / r.length, most[1], at[0][most[0]], at[1][most[0]], at[2][most[0]], most[2], over);
        }
    }
}
