package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** One charge at many places in and round the two-storey house (some of them the third judge's), at the step, a half and a quarter: does the ruin settle. Strength, kg. */
final class Places {
    static final int[][] AT = {{4, 1, 5}, {12, 1, 5}, {4, 6, 5}, {12, 6, 5}, {2, 1, 2}, {14, 1, 8}, {7, 1, 5}, {1, 1, 9}, {14, 1, 2}, {6, 7, 8}, {10, 2, 4}, {-1, 1, 5}};

    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        double kg = Double.parseDouble(a[1]);
        for (Object[] o : Home.OF) {
            Town t = (Town) o[1];
            List<int[]> at = Trial.blocks(t);
            List<Set<List<Integer>>> r = IntStream.range(0, 3 * AT.length).parallel().mapToObj(k -> House.of(t, at, AT[k / 3], kg, 1 / Math.pow(2, k % 3), null)).toList();
            double lost = 0, half = 0, quarter = 0; int far = 0, close = 0;
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < AT.length; k++) {
                var x = r.get(3 * k); var y = r.get(3 * k + 1); var z = r.get(3 * k + 2);
                int p = Lawful.off(x, y), q = Lawful.off(y, z);
                boolean left = AT[k][0] < 8;
                int f = (int) x.stream().filter(b -> left ? b.get(0) > 8 : b.get(0) < 8).count();
                lost += x.size(); half += p; quarter += q; far = Math.max(far, f);
                if (p <= .03 * x.size() + 1) close++;
                s.append(String.format("  %d/%d/%d far %d", x.size(), y.size(), z.size(), f));
            }
            System.out.printf(Locale.ROOT, "%s, strength %.2f, gives x%.0f, %.1f kg at %d places: lost %.0f in the mean, at most %d in the other half; half the step changes %.1f %% of what is lost (%.1f %% of the house), a quarter against a half %.1f %%; within 3 %% or one block at %d%n  %s%n",
                o[0], Solid.strength, Solid.tough, kg, AT.length, lost / AT.length, far, 100 * half / lost, 100 * half / AT.length / at.size(), 100 * quarter / lost, close, s);
        }
    }
}
