package ua.zentix.destruction.law;

import java.util.*;

/** More loss, more charge: must not destroy clearly less. Mono hole|charge|joined tries. */
final class Mono {
    public static void main(String[] a) {
        long from = System.nanoTime();
        int tries = Integer.parseInt(a[1]), n = 0, back = 0, part = 0;
        List<String> say = new ArrayList<>();
        List<Map.Entry<String, Site>> of = new ArrayList<>(Site.all().entrySet());
        if (a[0].equals("joined")) of.removeIf(e -> e.getValue().at.size() > 600 || e.getKey().contains("sky") || e.getKey().contains("island"));
        double sumBack = 0; long kept = 0;
        for (int k = 0; k < tries && System.nanoTime() - from < 88e9; k++) {
            Random r = new Random(k * 101L + 13);
            var e = of.get(r.nextInt(of.size()));
            Site w = e.getValue();
            List<int[]> l = w.list();
            int[] p = l.get(r.nextInt(l.size()));
            if (a[0].equals("hole")) {
                int[] s = {p[0] - r.nextInt(3), p[1] - r.nextInt(3), p[2] - r.nextInt(3), p[0] + r.nextInt(3), p[1] + r.nextInt(3), p[2] + r.nextInt(3)}, b = s.clone();
                for (int q = 0; q < 3; q++) { b[q] -= r.nextInt(3); b[q + 3] += r.nextInt(3); }
                Stand x = w.stand(), y = w.stand();
                cut(x, s); cut(y, b);
                int again = 0;
                for (int i = 0; i < x.n; i++) if (!x.here[i] && y.here[i]) again++;
                n++;
                if (again > 0) part++;
                kept += again;
                int d = x.lost() - y.lost();
                if (d > Math.max(5, .02 * x.n)) { back++; sumBack += (double) d / x.n; say.add(String.format("%06.2f %% %s: %s loses %d, larger %s loses %d of %d", 100. * d / x.n, e.getKey(), Arrays.toString(s), x.lost(), Arrays.toString(b), y.lost(), x.n)); }
                continue;
            }
            int[] c = null;
            for (int q = 0; q < 50 && c == null; q++) { int[] v = {p[0] + r.nextInt(5) - 2, Math.max(0, p[1] + r.nextInt(3) - 1), p[2] + r.nextInt(5) - 2}; if (w.t.at(v[0], v[1], v[2]).form() == Stuff.Form.VOID) c = v; }
            if (c == null) continue;
            int most = 0; double at = 0; boolean bad = false; String line = "";
            double d = 0;
            for (double kg : a[0].equals("joined") ? new double[]{1, 2, 4, 8} : new double[]{1, 1.5, 2, 3, 4, 6, 9, 13, 19}) {
                int lost = (a[0].equals("joined") ? Joined.lost(w.t, l, null, c, kg, 0, 1) : Door.lost(w.t, l, null, c, kg, 0, 1)).size();
                line += " " + lost;
                if (most - lost > Math.max(5, .02 * l.size())) { bad = true; d = Math.max(d, (double) (most - lost) / l.size()); }
                most = Math.max(most, lost);
            }
            n++;
            if (bad) { back++; sumBack += d; say.add(String.format("%06.2f %% %s at %s:%s of %d", 100 * d, e.getKey(), Arrays.toString(c), line, l.size())); }
        }
        say.sort(Comparator.reverseOrder());
        for (int k = 0; k < Math.min(10, say.size()); k++) System.out.println("  " + say.get(k));
        System.out.printf("%s: %d tries, clearly less (over 2 %% and 5 blocks) at %d, mean there %.0f %%; some block kept by more loss at %d (%d blocks)%n", a[0], n, back, back == 0 ? 0 : 100 * sumBack / back, part, kept);
    }
    static void cut(Stand s, int[] b) { for (int i = 0; i < s.n; i++) if (s.x[i] >= b[0] && s.y[i] >= b[1] && s.z[i] >= b[2] && s.x[i] <= b[3] && s.y[i] <= b[4] && s.z[i] <= b[5]) s.here[i] = false; s.settle(); }
}
