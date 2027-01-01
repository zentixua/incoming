package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The third judge's table: one charge at twelve places in and round the two-storey house, in wood, brick and stone; at the step, a half and a quarter of it. Arguments: kg ... */
final class Judge {
    static final int[][] AT = {{4, 1, 5}, {12, 1, 5}, {4, 6, 5}, {12, 6, 5}, {2, 1, 2}, {14, 1, 8}, {7, 1, 5}, {1, 1, 9}, {14, 1, 2}, {6, 7, 8}, {10, 2, 4}, {-1, 1, 5}};

    static final int QUARTER = Integer.getInteger("finer", 2);
    static int off(Set<Long> x, Set<Long> y) { int s = 0; for (long l : x) if (y.contains(l)) s++; return x.size() + y.size() - 2 * s; }
    static int px(long k) { return (int) (k >> 40) - 4096; }

    public static void main(String[] a) {
        for (String w : a) for (int h = 0; h < 3; h++) {
            if (System.getProperty("house", "012").indexOf('0' + h) < 0) continue;
            double kg = Double.parseDouble(w);
            Town t = Scenes.home(h);
            List<int[]> at = Look.blocks(t);
            long z = System.nanoTime();
            double[] ms = new double[2];
            List<Set<Long>> r = IntStream.range(0, QUARTER * AT.length).parallel().mapToObj(k -> { Charge c = new Charge(t, at, AT[k / QUARTER], kg, Bear.STEP / (1 << k % QUARTER)); c.run(12, 1); if (k % QUARTER == 0) synchronized (ms) { ms[0] += c.nsSolid / 1e6 / AT.length; ms[1] += c.nsAll / 1e6 / AT.length; } return c.d.lost(); }).toList();
            double lost = 0, half = 0, quarter = 0; int far = 0;
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < AT.length; k++) {
                Set<Long> x = r.get(QUARTER * k), y = r.get(QUARTER * k + 1), q = r.get(QUARTER * k + QUARTER - 1);
                boolean left = AT[k][0] < 8;
                int f = (int) x.stream().filter(b -> left ? px(b) > 8 : px(b) < 8).count();
                lost += x.size(); half += off(x, y); quarter += off(y, q); far = Math.max(far, f);
                s.append(String.format(" %d/%d/%d(%d)", x.size(), y.size(), q.size(), f));
            }
            System.out.printf(Locale.ROOT, "%-5s %4.1f kg: lost %.0f of %d in the mean, at most %d in the other half; half the step moves %.1f %% of the lost (%.2f %% of the house), a quarter %.1f %%; solid %.0f ms, all %.0f ms a house (4 at once)%n   %s%n",
                new String[]{"wood", "brick", "stone"}[h], kg, lost / AT.length, at.size(), far, 100 * half / Math.max(1, lost), 100 * half / AT.length / at.size(), 100 * quarter / Math.max(1, lost), ms[0], ms[1], s);
        }
    }
}
