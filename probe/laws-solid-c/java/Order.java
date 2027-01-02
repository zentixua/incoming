package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * Reach and rubble have one end however it is come to. Random blocks are taken from random buildings; then (1) all at once, (2) a few of those that must go at a time, by chance, must leave the
 * same; and (3) who loses more blocks keeps no block that the other loses. The same for the whole law with its foot, for which that is not promised: counted.
 */
final class Order {
    public static void main(String[] a) {
        int tries = Integer.parseInt(a[0]);
        long[] sum = new long[7];
        List<Map.Entry<String, Town>> of = Charges.OF.entrySet().stream().filter(e -> !e.getKey().equals("panels")).toList();
        IntStream.range(0, tries).parallel().forEach(k -> {
            Random r = new Random(k * 7919L + 3);
            Town t = of.get(r.nextInt(of.size())).getValue();
            int[][] at = Run.blocks(t);
            int n = at[0].length, c = at[0].length;
            // a hole, a row, or blocks here and there
            List<Integer> take = new ArrayList<>();
            int i = r.nextInt(n), rx = r.nextInt(5), ry = r.nextInt(4), rz = r.nextInt(5);
            for (int j = 0; j < c; j++) if (Math.abs(at[0][j] - at[0][i]) <= rx && Math.abs(at[1][j] - at[1][i]) <= ry && Math.abs(at[2][j] - at[2][i]) <= rz || r.nextInt(200) == 0) take.add(j);
            List<Integer> more = new ArrayList<>(take);
            for (int j = 0; j < c; j++) if (r.nextInt(25) == 0) more.add(j);
            for (boolean foot : new boolean[]{false, true}) {
                boolean[] one = end(t, at, take, foot, null), many = end(t, at, take, foot, r), worse = end(t, at, more, foot, null);
                int off = 0, back = 0, gone = 0;
                for (int j = 0; j < n; j++) {
                    if (one[j] != many[j]) off++;
                    if (worse[j] && !one[j]) back++;
                    if (!one[j]) gone++;
                }
                synchronized (sum) {
                    if (!foot) { sum[0]++; sum[1] += gone; }
                    if (off > 0) sum[foot ? 4 : 2]++;
                    if (back > 0) sum[foot ? 5 : 3]++;
                    if (foot) sum[6] += back;
                }
            }
        });
        System.out.printf("%d holes, %d blocks lost: reach and rubble: another end by another order %d, kept by who lost more %d; with the foot %d and %d (%d blocks)%n", sum[0], sum[1], sum[2], sum[3], sum[4], sum[5], sum[6]);
    }

    private static boolean[] end(Town t, int[][] at, List<Integer> take, boolean foot, Random r) {
        Stand s = new Stand(t, at[0], at[1], at[2]);
        for (int i : take) s.here[i] = false;
        s.chance = r;
        s.settle(foot);
        return s.here;
    }
}
