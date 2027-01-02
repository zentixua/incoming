package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
/**
 * Many houses of 854 blocks with a charge in each, on so many workers: the clock from the first call to the last answer. Args: houses, workers, kg of each or 0 for weights from 1 to 19 kg at other places, form (new, older),
 * runs to warm up, runs to count.
 */
final class Houses {
    interface Law { int lost(Town t, int[] c, double kg); }
    static int newer(Town t, int[] c, double kg) { return Blown.burst(t, BLOCKS.get(t), c[0], c[1], c[2], kg).size(); }
    static int older(Town t, int[] c, double kg) { return Older.burst(t, BLOCKS.get(t), c[0], c[1], c[2], kg).size(); }
    /** The blocks are the caller's to list; it is not the law's time. */
    static final Map<Town, List<int[]>> BLOCKS = new IdentityHashMap<>();
    static { for (Object[] h : Home.OF) BLOCKS.put((Town) h[1], Trial.blocks((Town) h[1])); }
    static final int[][] PLACES = {{4, 1, 5}, {12, 0, 3}, {2, 5, 7}, {10, 6, 2}, {6, 0, 8}, {14, 1, 5}, {3, 2, 2}, {12, 5, 6}, {5, 7, 4}, {9, 0, 9}};
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]), workers = Integer.parseInt(a[1]), warm = Integer.parseInt(a[4]), runs = Integer.parseInt(a[5]);
        double[] of = Arrays.stream(a[2].split(",")).mapToDouble(Double::parseDouble).toArray();
        Law law = a[3].equals("new") ? Houses::newer : Houses::older;
        for (double kg : of) {
            StringBuilder s = new StringBuilder();
            double worst = 0;
            int lost = 0;
            double[] each = null;
            for (int r = 0; r < warm + runs; r++) {
                Blown.Bare.forget();
                each = new double[n];
                int[] got = new int[n];
                double[] one = each;
                ExecutorService e = Executors.newFixedThreadPool(workers);
                long z = System.nanoTime();
                List<Future<?>> l = new ArrayList<>();
                for (int i = 0; i < n; i++) { int h = i; l.add(e.submit(() -> { long q = System.nanoTime(); got[h] = law.lost((Town) Home.OF[h % 3][1], kg == 0 ? PLACES[h % 10] : PLACES[0], kg == 0 ? Math.pow(19, h / (n - 1.)) : kg); one[h] = (System.nanoTime() - q) / 1e9; })); }
                for (Future<?> f : l) f.get();
                double t = (System.nanoTime() - z) / 1e9;
                e.shutdown();
                lost = Arrays.stream(got).sum();
                if (r == 0) s.append(String.format(Locale.ROOT, "first %.2f s; then", t));
                if (r >= warm) { s.append(String.format(Locale.ROOT, " %.2f", t)); worst = Math.max(worst, t); }
            }
            System.out.printf(Locale.ROOT, "%d houses, %s, %d workers, %s form: %s; worst %.2f s; a house %.3f s of a thread in the mean; lost %d%n", n, kg == 0 ? "20 weights and places" : kg + " kg", workers, a[3], s, worst, Arrays.stream(each).average().orElse(0), lost);
        }
    }
}
