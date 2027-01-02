package ua.zentix.destruction.law;
import java.util.*;
/** Charges outside and far off: blocks lost by large cells and by the metre grid to the end. */
final class Away {
    public static void main(String[] a) {
        double hand = Blown.HAND;
        double[][] of = {{4, 5}, {19, 8}, {19, 15}, {100, 20}, {100, 35}, {285, 50}, {300, 50}, {315, 50}, {1000, 80}};
        int[][][] n = new int[2][3][of.length];
        for (int f = 0; f < 2; f++) { Blown.HAND = f == 0 ? hand : 1e9; int g = f; java.util.stream.IntStream.range(0, 3 * of.length).parallel().forEach(i -> { Town t = (Town) Home.OF[i / of.length][1]; double[] q = of[i % of.length]; n[g][i / of.length][i % of.length] = Joined.lost(t, Trial.blocks(t), null, new int[]{8, 0, (int) -q[1]}, q[0], 0, 1).size(); }); }
        for (int h = 0; h < 3; h++) System.out.println(Home.OF[h][0] + ": large cells " + Arrays.toString(n[0][h]) + ", metre grid " + Arrays.toString(n[1][h]));
    }
}
