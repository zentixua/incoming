package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
/**
 * R2 and R3 of the mark: how far the new form's ruin is from the older one's, in per cent of the charge, by T2's own measure and scenes. Args: seed, and "quarter" for the older form at a quarter of its step as well.
 * -Dcharges: charges a scene.
 */
final class SameRuin {
    public static void main(String[] a) {
        List<Mark.Scene> sc = Mark.scenes(Long.decode("0x" + a[0]));
        boolean quarter = a.length > 1;
        int n = Mark.N, S = sc.size(), F = quarter ? 4 : 3;
        Random r = new Random(Long.decode("0x" + a[0]) + 1);
        double[][] kg = new double[S][n];
        for (double[] v : kg) { double u = r.nextDouble(); for (int i = 0; i < n; i++) v[i] = Math.pow(19, (i + u) / n); }
        List<Supplier<Set<Long>>> jobs = new ArrayList<>();
        for (int s = 0; s < S; s++) for (int f = 0; f < F; f++) for (int i = 0; i < n; i++) {
            Mark.Scene q = sc.get(s);
            double w = kg[s][i];
            int g = f;
            jobs.add(() -> Mark.keys(g == 0 ? RoomsDoor.lost(q.town(), q.at(), null, q.charge(), w, 0, 1) : Joined.lost(q.town(), q.at(), null, q.charge(), w, 0, g == 1 ? 1 : g == 2 ? .5 : .25)));
        }
        List<Set<Long>> got = Mark.all(jobs);
        double delta = Math.log(19) / n;
        double[] sum = new double[4];
        int live = 0;
        for (int s = 0; s < S; s++) {
            List<List<Set<Long>>> by = new ArrayList<>();
            for (int f = 0; f < F; f++) by.add(got.subList((s * F + f) * n, (s * F + f + 1) * n));
            double k = Mark.K(by.get(1));
            boolean alive = k >= Math.max(40, sc.get(s).n() / 20.);
            double[] e = {e(by.get(0), by.get(1), delta, k), e(by.get(1), by.get(2), delta, k), quarter ? e(by.get(0), by.get(3), delta, k) : 0, quarter ? e(by.get(1), by.get(3), delta, k) : 0};
            if (alive) { live++; for (int i = 0; i < 4; i++) sum[i] += e[i]; }
            System.out.printf(Locale.ROOT, "%-46s %s new to older %5.1f %%, older to its half step %5.1f %%; to its quarter step: new %5.1f %%, older %5.1f %% | new %s | older %s%s%n", sc.get(s).name(), alive ? "live" : "dead", e[0], e[1], e[2], e[3], sizes(by.get(0)), sizes(by.get(1)), quarter ? " | quarter " + sizes(by.get(3)) : "");
        }
        System.out.printf(Locale.ROOT, "LIVE %d of %d. R2: new to older %.2f %%, line %.2f %%. R3, to the older form's quarter step: new %.2f %%, line %.2f %%%n", live, S, sum[0] / live, sum[1] / live, sum[2] / live, sum[3] / live);
    }
    static double e(List<Set<Long>> a, List<Set<Long>> b, double delta, double k) { double s = 0; for (int i = 0; i < a.size(); i++) s += Mark.D(a.get(i), b.get(i)); return 100 * delta * s / Math.max(1, k); }
    static String sizes(List<Set<Long>> l) { return l.stream().map(q -> "" + q.size()).collect(Collectors.joining(" ")); }
}
