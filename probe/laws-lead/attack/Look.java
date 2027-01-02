package ua.zentix.destruction.law;

import java.util.*;

/** What falls untouched, and for one mined block the most that follows. Look [name]. */
final class Look {
    public static void main(String[] a) {
        for (var e : Site.all().entrySet()) {
            if (a.length > 0 && !e.getKey().equals(a[0])) continue;
            Site w = e.getValue();
            long z = System.nanoTime();
            Stand s = w.stand();
            double build = (System.nanoTime() - z) / 1e6;
            s.settle();
            int n = s.n, idle = s.lost();
            List<int[]> worst = new ArrayList<>();
            int step = Math.max(1, n / 700), tried = 0, over = 0;
            long sum = 0;
            for (int i = 0; i < n; i += step) {
                Stand q = w.stand();
                q.here[i] = false;
                q.settle();
                int l = q.lost() - 1;
                tried++; sum += l;
                if (l > n / 20 && l > 8) over++;
                worst.add(new int[]{l, q.x[i], q.y[i], q.z[i], q.byFoot});
            }
            worst.sort((p, q) -> q[0] - p[0]);
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < 4; k++) { int[] p = worst.get(k); b.append(String.format(" %d at %d %d %d %s", p[0], p[1], p[2], p[3], w.t.at(p[1], p[2], p[3]).name())); }
            System.out.printf(Locale.ROOT, "%-14s %5d blocks, built in %.0f ms, untouched falls %d; one mined: mean %.2f, over a twentieth at %d of %d; worst:%s%n", e.getKey(), n, build, idle, (double) sum / tried, over, tried, b);
        }
    }
}
