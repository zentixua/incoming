package ua.zentix.destruction.law;

import java.util.*;

/** A dense town, a tower among 24 houses on one cellar: the whole of it at one look, and looks that end so many blocks from the event, where the rest is taken to hold. Same blocks? How long, how much memory? */
final class City {
    public static void main(String[] a) {
        Town t = Buildings.dense(Integer.parseInt(a[0]));
        List<int[]> l = new ArrayList<>();
        for (int x = -6; x < 165; x++) for (int z = -6; z < 165; z++) for (int y = -6; y < 4 * Integer.parseInt(a[0]) + 2; y++) {
            Stuff s = t.at(x, y, z);
            if (s.form() != Stuff.Form.VOID && !s.natural()) l.add(new int[]{x, y, z});
        }
        // tower at 64..94; a house at 32..; take a corner of the tower's foot, a row of a house, a wide hole in the street
        int[][][] events = {{{64, 0, 64, 74, 2, 74}}, {{32, 0, 32, 44, 2, 32}}, {{56, -5, 56, 66, -1, 66}}, {{64, 0, 64, 94, 2, 84}}};
        // today's law on the same, its own look
        for (int[][] e : events) for (int k = 0; k < 2; k++) {
            int[] q = e[0];
            List<int[]> gone = l.stream().filter(p -> p[0] >= q[0] && p[1] >= q[1] && p[2] >= q[2] && p[0] <= q[3] && p[1] <= q[4] && p[2] <= q[5]).toList();
            int[][] g = Run.columns(gone);
            long f0 = System.nanoTime();
            Frame f = Frame.around(t, g[0], g[1], g[2], g[0].length, 48, true);
            double look = (System.nanoTime() - f0) / 1e6;
            for (int i = 0; i < g[0].length; i++) f.remove(g[0][i], g[1][i], g[2][i]);
            int fell = 0, steps = 0;
            while (steps < 400 && System.nanoTime() - f0 < 12e9 && f.step(.05)) { steps++; for (Frame.Loose o : f.loose) fell += o.nodes().length; fell += f.crushed.size(); f.loose.clear(); f.crushed.clear(); }
            if (k == 1) System.out.printf(Locale.ROOT, "%s Frame: %d blocks looked at, falls %d, %.0f ms (%.0f to look), %d steps%n", Arrays.toString(q), f.n, fell, (System.nanoTime() - f0) / 1e6, look, steps);
        }
        for (int[][] e : events) for (int k = 0; k < 2; k++) {
            Set<Long> whole = null;
            for (int reach : a.length > 1 ? new int[]{1000, 48, 32, 16} : new int[]{1000, 32, 16}) {
                int[] b = e[0];
                List<int[]> in = reach == 1000 ? l : l.stream().filter(p -> p[0] >= b[0] - reach && p[0] <= b[3] + reach && p[2] >= b[2] - reach && p[2] <= b[5] + reach).toList();
                int[][] at = Run.columns(in);
                long m = Against.bytes(), from = System.nanoTime();
                Stand s = new Stand(t, at[0], at[1], at[2]);
                long mid = System.nanoTime();
                for (int i = 0; i < s.n; i++) if (at[0][i] >= b[0] && at[1][i] >= b[1] && at[2][i] >= b[2] && at[0][i] <= b[3] && at[1][i] <= b[4] && at[2][i] <= b[5]) s.here[i] = false;
                s.settle();
                double ms = (System.nanoTime() - from) / 1e6;
                long mem = Against.bytes() - m;
                Set<Long> lost = new HashSet<>();
                for (int i = 0; i < s.n; i++) if (!s.here[i]) lost.add(Town.key(at[0][i], at[1][i], at[2][i]));
                if (whole == null) whole = lost;
                Set<Long> w = whole;
                long off = lost.stream().filter(q -> !w.contains(q)).count() + w.stream().filter(q -> !lost.contains(q)).count();
                if (k == 1) System.out.printf(Locale.ROOT, "%s look %4d: %7d blocks, lost %6d, off the whole by %d; %.0f ms (%.0f as found), %d MB in all, %d times round%n", Arrays.toString(b), reach, s.n, lost.size(), off, ms, (mid - from) / 1e6, mem >> 20, s.rounds);
            }
        }
    }
}
