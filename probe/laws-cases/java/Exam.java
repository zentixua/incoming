package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.UnaryOperator;
import java.util.stream.*;

/** Today's law on {@link Real}: in and out of band. {@code again}: the second sitting. {@code v <id>} draws what is lost. */
final class Exam {
    record Result(boolean ok, String line, Set<Long> gone) {}

    /** The same building of other stuff: for who asks what a number of the table does. */
    static Town of(Town t, List<int[]> at, UnaryOperator<Stuff> as) {
        if (as == null) return t;
        Town n = new Town();
        for (int[] p : at) n.set(p[0], p[1], p[2], as.apply(t.at(p[0], p[1], p[2])));
        return n;
    }

    /** What is lost, without what was taken by hand. */
    static Set<Long> lost(Town t, List<int[]> at, Real.Event e) {
        Set<Long> gone = new HashSet<>(), taken = new HashSet<>();
        if (e instanceof Real.Gift g) {
            for (int[] p : Joined.lost(t, at, null, new int[]{g.x(), g.y(), g.z()}, g.kg(), 0, 1)) gone.add(Town.key(p[0], p[1], p[2]));
            return gone;
        }
        Stand s = Blown.stand(t, at);
        switch (e) {
            case Real.Take k -> {
                for (int i = 0; i < s.n; i++) for (int[] b : k.boxes()) if (s.here[i] && Real.in(b, new int[]{s.x[i], s.y[i], s.z[i]})) { s.here[i] = false; taken.add(Town.key(s.x[i], s.y[i], s.z[i])); }
                s.settle();
            }
            case Real.Wind w -> s.wind(.6 * w.speed() * w.speed(), w.way());
            case Real.Shake k -> s.shake(k.g(), k.way());
            case Real.Air a -> air(s, t, a);
            case Real.Gift g -> throw new IllegalStateException();
        }
        for (int i = 0; i < s.n; i++) if (!s.here[i]) { long k = Town.key(s.x[i], s.y[i], s.z[i]); if (!taken.contains(k)) gone.add(k); }
        return gone;
    }

    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** As the joined law gives its walls to the solid: each is asked by {@link Break}; one that goes has passed on what it bore. What presses up or down is asked of plates alone: the solid has no word for it. */
    private static void air(Stand s, Town t, Real.Air a) {
        Stand.Push px = new Stand.Push(s.n, true, true), pz = new Stand.Push(s.n, false, true);
        boolean[] broken = new boolean[s.n];
        for (int i = 0; i < s.n; i++) {
            double[] p = new double[6], share = new double[6];
            for (int k = 0; k < 6; k++) for (int b = 0; b < a.boxes().length; b++) {
                if (!Real.in(a.boxes()[b], new int[]{s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]})) continue;
                p[k] = a.pa()[b];
            }
            // what presses on both sides holds itself
            for (int k = 0; k < 6; k += 2) { double both = Math.min(p[k], p[k + 1]); p[k] -= both; p[k + 1] -= both; }
            for (int k = 0; k < 6; k++) if (p[k] > 0) {
                double im = p[k] * a.seconds() / 2;
                share[k] = 1;
                if (Break.breaks(Break.press(t, s.x[i], s.y[i], s.z[i], p[k], im, k ^ 1))) { broken[i] = true; share[k] = Blast.bore(t, s.x[i], s.y[i], s.z[i], p[k], im, k ^ 1); }
            }
            for (int k = 0; k < 6; k++) if (k / 2 != 1 && p[k] > 0) {
                Stand.Push to = k < 2 ? px : pz;
                long f = Math.round(p[k] * share[k]), im = Math.round(p[k] * a.seconds() / 2 * share[k]);
                to.force[i] += (k & 1) == 0 ? -f : f;
                to.blow[i] += (k & 1) == 0 ? -im : im;
            }
        }
        s.blow(broken, px, pz);
    }

    static Result judge(Real.Case c, UnaryOperator<Stuff> as) {
        List<int[]> at = Real.blocks(c.town());
        Set<Long> gone = lost(of(c.town(), at, as), at, c.event());
        StringBuilder s = new StringBuilder();
        boolean ok = true;
        for (Real.Band b : c.bands()) {
            List<int[]> of = at.stream().filter(p -> b.where().test(p) && b.what().test(c.town().at(p[0], p[1], p[2])) && !(c.event() instanceof Real.Take t && Arrays.stream(t.boxes()).anyMatch(q -> Real.in(q, p)))).toList();
            long n = of.stream().filter(p -> gone.contains(Town.key(p[0], p[1], p[2]))).count();
            double q = (double) n / of.size();
            boolean in = q >= b.low() - 1e-9 && q <= b.high() + 1e-9;
            ok &= in;
            s.append(String.format(Locale.ROOT, " | %s %d of %d = %.1f %% (%.1f to %.0f)%s", b.of(), n, of.size(), 100 * q, 100 * b.low(), 100 * b.high(), in ? "" : " <-"));
        }
        return new Result(ok, String.format(Locale.ROOT, "%s %-4s %s%s", ok ? "ok  " : "OUT ", c.id(), c.name(), s), gone);
    }

    /** The least wind in m/s, or shake in g, under which over half of it goes. */
    static double limit(Town t, boolean wind, UnaryOperator<Stuff> as) {
        List<int[]> at = Real.blocks(t);
        Town u = of(t, at, as);
        double lo = wind ? 2 : .002, hi = wind ? 2000 : 100;
        while (hi / lo > 1.01) { double m = Math.sqrt(lo * hi); if (2 * lost(u, at, wind ? new Real.Wind(m, 0) : new Real.Shake(m, 0)).size() > at.size()) hi = m; else lo = m; }
        return hi;
    }

    static Result judge(Real.Ratio r, UnaryOperator<Stuff> as) {
        double a = limit(r.thin(), r.wind(), as), b = limit(r.thick(), r.wind(), as), q = b / a;
        boolean ok = q >= r.low() && q <= r.high();
        return new Result(ok, String.format(Locale.ROOT, "%s %-4s %s | %.3g and %.3g %s, %.2f times (%.1f to %.1f)%s", ok ? "ok  " : "OUT ", r.id(), r.name(), a, b, r.wind() ? "m/s" : "g", q, r.low(), r.high(), ok ? "" : " <-"), Set.of());
    }

    static Map<String, Result> all(UnaryOperator<Stuff> as) { return all(as, Real.cases(), Real.ratios()); }

    static Map<String, Result> all(UnaryOperator<Stuff> as, List<Real.Case> l, List<Real.Ratio> q) {
        Map<String, Result> m = new LinkedHashMap<>();
        List<Result> a = l.parallelStream().map(c -> judge(c, as)).toList(), b = q.parallelStream().map(c -> judge(c, as)).toList();
        for (int i = 0; i < l.size(); i++) m.put(l.get(i).id(), a.get(i));
        for (int i = 0; i < q.size(); i++) m.put(q.get(i).id(), b.get(i));
        return m;
    }

    public static void main(String[] a) {
        if (a.length == 1) { report(Real.again(), Real.ratiosAgain()); return; }
        if (a.length > 1) { for (Real.Case c : Stream.concat(Real.cases().stream(), Real.again().stream()).toList()) if (c.id().equals(a[1])) { Result r = judge(c, null); System.out.println(r.line); Real.view(c.town(), Real.blocks(c.town()), r.gone); } return; }
        report(Real.cases(), Real.ratios());
    }

    private static void report(List<Real.Case> l, List<Real.Ratio> q) {
        // untouched, nothing falls: else a building is no fair question
        for (Real.Case c : l) { List<int[]> at = Real.blocks(c.town()); int n = lost(c.town(), at, new Real.Take()).size(); if (n > 0) System.out.println("UNTOUCHED " + c.id() + " loses " + n); }
        Map<String, Result> m = all(null, l, q);
        m.values().forEach(r -> System.out.println(r.line));
        System.out.println(m.values().stream().filter(Result::ok).count() + " of " + m.size() + " in their bands");
    }
}
