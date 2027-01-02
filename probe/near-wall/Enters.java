package ua.zentix.destruction.law;

import java.util.*;

/** How hard the air presses in the room behind the window by time: gas over the plain and with the front, mean and most over its walls. */
final class Enters {
    static void run(String name, int x, int y, int z, double kg, Set<Long> cut) {
        Nearer f = Nearer.flats(25, 13, 6, true);
        Cells c = f.cells(cut);
        List<int[]> l = new ArrayList<>(f.blocks);
        l.removeIf(p -> cut.contains(Nearer.key(p[0], p[1], p[2])));
        double[] marks = {.0005, .001, .002, .004, .008, .015, .03, .06, .1, .2, .4};
        double[][] sum = new double[marks.length][5];
        Blown[] b = new Blown[1];
        Blown.TAP.set((now, h, o, p, gas) -> {
            int i = o / 6, k = o % 6;
            int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            int a = b[0].s.x[i] + D[k][0], e = b[0].s.y[i] + D[k][1], d = b[0].s.z[i] + D[k][2];
            if (a < 9 || a > 15 || e < 8 || e > 10 || d < 1 || d > 11) return;
            int m = 0; while (m < marks.length - 1 && now >= marks[m]) m++;
            sum[m][0] += h; sum[m][1] += p * h; sum[m][2] += gas * h; sum[m][3] = Math.max(sum[m][3], p); sum[m][4] = Math.max(sum[m][4], gas);
        });
        b[0] = Blown.begin(c, l, x, y, z, kg);
        Blown.TAP.remove();
        b[0].on(Double.MAX_VALUE);
        int n = b[0].answer().size();
        StringBuilder s = new StringBuilder(name + ": " + n + " gone; kPa in the room, all and gas\n");
        for (int m = 0; m < marks.length; m++) s.append(String.format(Locale.ROOT, "   to %5.1f ms  mean %8.1f %8.1f  most %8.1f %8.1f%n", marks[m] * 1e3, sum[m][1] / sum[m][0] / 1e3, sum[m][2] / sum[m][0] / 1e3, sum[m][3] / 1e3, sum[m][4] / 1e3));
        System.out.print(s);
    }
    public static void main(String[] a) {
        run("50 kg on the pane, cut", 10, 9, -1, 50, Set.of(Nearer.key(10, 9, 0)));
        run("50 kg before the pane", 10, 9, -1, 50, Set.of());
        run("50 kg three off", 10, 9, -3, 50, Set.of());
        run("8 kg in the room behind it", 10, 9, 1, 8, Set.of());
        run("50 kg in the window", 10, 9, 0, 50, Set.of(Nearer.key(10, 9, 0)));
    }
}
