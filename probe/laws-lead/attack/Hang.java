package ua.zentix.destruction.law;

import java.util.*;

/**
 * Absurd survivors by a sum by hand: after a random loss, each part beyond a plane that has no foot of its own hangs on the blocks that cross the plane; its weight times its lever against all they could bear at the very most (each
 * face wholly pulled or pressed, by the law's own pull). Over 2.4 and over 2.4 times what it was as found: it could not hang. Hang tries.
 */
final class Hang {
    static double[] worst(Stand s, boolean alongX, Map<String, Double> had, Map<String, Double> now) {
        int n = s.n, lo = 999, hi = -999;
        for (int i = 0; i < n; i++) { int v = alongX ? s.x[i] : s.z[i]; lo = Math.min(lo, v); hi = Math.max(hi, v); }
        double[] best = {0, 0, 0, 0};
        for (int c = lo; c < hi; c++) for (int side = 0; side < 2; side++) {
            boolean[] seen = new boolean[n];
            for (int i = 0; i < n; i++) {
                if (!s.here[i] || seen[i] || (alongX ? s.x[i] : s.z[i]) > c != (side == 0)) continue;
                ArrayDeque<Integer> q = new ArrayDeque<>(List.of(i));
                seen[i] = true;
                boolean foot = false;
                double moment = 0, kg = 0, t = 0, ty = 0; List<double[]> bonds = new ArrayList<>();
                int count = 0; boolean slight = false;
                while (!q.isEmpty()) {
                    int j = q.poll(), v = alongX ? s.x[j] : s.z[j];
                    count++;
                    Stuff f = s.stuff[j];
                    foot |= s.at(s.x[j], s.y[j] - 1, s.z[j]) < 0 && s.y[j] == 0;
                    kg += f.mass(); moment += f.mass() * 9.81 * Math.abs(v - c - .5);
                    for (int k = 0; k < 18; k++) {
                        int[] o = D[k];
                        int m = s.at(s.x[j] + o[0], s.y[j] + o[1], s.z[j] + o[2]);
                        if (m < 0 || !s.here[m]) continue;
                        int u = alongX ? s.x[m] : s.z[m];
                        if (u > c == (side == 0)) { if (!seen[m]) { seen[m] = true; q.add(m); } }
                        else { double pull = Math.min(pull(f) * f.thickness(), pull(s.stuff[m]) * s.stuff[m].thickness()); bonds.add(new double[]{(s.y[j] + s.y[m]) / 2., pull}); t += pull; ty += pull * (s.y[j] + s.y[m]) / 2.; }
                    }
                }
                if (foot || bonds.isEmpty() || t == 0) continue;
                double mid = ty / t, bears = 0;
                for (double[] b : bonds) bears += b[1] * Math.max(.25, Math.abs(b[0] - mid));
                // what presses may press more than it pulls: twice at most, by taking the lever from the lowest
                bears *= 2;
                double ratio = moment / bears;
                String key = alongX + " " + c + " " + side;
                now.merge(key, ratio, Math::max);
                double was = had == null ? 0 : had.getOrDefault(key, 0.);
                if (ratio > 2.4 && ratio > 2.4 * was && ratio > best[0]) best = new double[]{ratio, kg, count, c};
            }
        }
        return best;
    }
    static double pull(Stuff s) { return s.bend() * (s.turn() > 0 ? 1 : .1); }
    static final int[][] D = new int[18][];
    static { int k = 0; for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) { int l = Math.abs(x) + Math.abs(y) + Math.abs(z); if (l == 1 || l == 2) D[k++] = new int[]{x, y, z}; } }

    public static void main(String[] a) {
        int tries = Integer.parseInt(a[0]), bad = 0, n = 0;
        List<String> say = new ArrayList<>();
        List<Map.Entry<String, Site>> of = new ArrayList<>(Site.all().entrySet());
        of.removeIf(e -> e.getKey().contains("sky") || e.getKey().contains("island") || e.getKey().equals("cellar"));
        Map<String, Map<String, Double>> was = new HashMap<>();
        for (var e : of) { Map<String, Double> h = new HashMap<>(); Stand s = e.getValue().stand(); worst(s, true, null, h); worst(s, false, null, h); was.put(e.getKey(), h); }
        long from = System.nanoTime();
        for (int k = 0; k < tries && System.nanoTime() - from < 85e9; k++) {
            Random r = new Random(k * 57L + 3);
            var e = of.get(r.nextInt(of.size()));
            List<int[]> l = e.getValue().list();
            int[] p = l.get(r.nextInt(l.size()));
            int low = r.nextBoolean() ? 0 : p[1] - r.nextInt(3);
            int[] b = {p[0] - r.nextInt(12), low, p[2] - r.nextInt(12), p[0] + r.nextInt(12), low + r.nextInt(4), p[2] + r.nextInt(12)};
            Stand s = e.getValue().stand();
            Mono.cut(s, b);
            n++;
            double[] x = worst(s, true, was.get(e.getKey()), new HashMap<>()), z = worst(s, false, was.get(e.getKey()), new HashMap<>());
            double[] w = x[0] > z[0] ? x : z;
            if (w[0] > 0) { bad++; say.add(String.format(Locale.ROOT, "%08.1f times %s less %s: %.0f blocks, %.1f t hang beyond %s %.0f.5; %d of %d left", w[0], e.getKey(), Arrays.toString(b), w[2], w[1] / 1000, w == x ? "x" : "z", w[3], s.n - s.lost(), s.n)); }
        }
        say.sort(Comparator.reverseOrder());
        Set<String> seen = new HashSet<>();
        for (String q : say) if (seen.add(q.split(" ")[2]) || seen.size() < 3) System.out.println("  " + q);
        System.out.printf("%d holes, %d leave a part that could not hang by more than 2.4 times%n", n, bad);
    }
}
