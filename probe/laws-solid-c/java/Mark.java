package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.DoubleFunction;
import java.util.stream.*;

/**
 * The mark T2 as `mark-t2.md` of laws-lead has it: T, B, P over sweeps of charge, strength, shaking and mined rows. Its e is nought for the solid, which has no step; places and the shift u are drawn from the
 * number given (a commit's hash). Buildings are this road's own, so this is a rehearsal and not the trial.
 */
final class Mark {
    record Row(String name, double k, double t, double b, int bigN, double p, boolean live, double old) {}

    static long region(long key, int[] low) {
        int x = (int) (key >> 40) - 4096 - low[0], y = (int) (key >> 20 & 0xFFFFF) - 4096 - low[1], z = (int) (key & 0xFFFFF) - 4096 - low[2];
        return Town.key(x / 4, y / 4, z / 4);
    }

    static Map<Long, Integer> by(Set<Long> l, int[] low) {
        Map<Long, Integer> m = new HashMap<>();
        for (long k : l) m.merge(region(k, low), 1, Integer::sum);
        return m;
    }

    static int apart(Map<Long, Integer> a, Map<Long, Integer> b) {
        int d = 0;
        Set<Long> all = new HashSet<>(a.keySet());
        all.addAll(b.keySet());
        for (long r : all) {
            int q = Math.abs(a.getOrDefault(r, 0) - b.getOrDefault(r, 0));
            if (q >= 3) d += q;
        }
        return d;
    }

    static Row row(String name, int[][] at, double[] cause, double gap, boolean fine, DoubleFunction<Set<Long>> of) {
        int[] low = new int[3];
        for (int k = 0; k < 3; k++) low[k] = Arrays.stream(at[k]).min().orElse(0);
        List<Set<Long>> sets = Arrays.stream(cause).mapToObj(of).toList();
        List<Map<Long, Integer>> l = sets.stream().map(s -> by(s, low)).toList();
        Set<Long> regions = new HashSet<>();
        l.forEach(m -> regions.addAll(m.keySet()));
        double k = 0;
        for (long r : regions) k += l.stream().mapToInt(m -> m.getOrDefault(r, 0)).max().orElse(0) - l.stream().mapToInt(m -> m.getOrDefault(r, 0)).min().orElse(0);
        double rough = 0, old = 0, back = 0, jump = 0;
        int top = 0, big = 1;
        for (int i = 0; i < cause.length; i++) {
            if (fine) for (double f : new double[]{1.01, .99}) {
                Set<Long> s = of.apply(cause[i] * f);
                rough += .5 * apart(l.get(i), by(s, low));
                Set<Long> u = new HashSet<>(s);
                u.addAll(sets.get(i));
                long both = s.stream().filter(sets.get(i)::contains).count();
                old = Math.max(old, 100. * (u.size() - both) / Math.max(1, sets.get(i).size()));
            }
            int n = sets.get(i).size();
            if (top - n > back) { back = top - n; big = top; }
            top = Math.max(top, n);
            if (i > 0) jump = Math.max(jump, apart(l.get(i), l.get(i - 1)) / Math.max(1, k));
        }
        return new Row(name, k, k > 0 ? gap * rough / (.01 * k) : 0, back, big, jump, k >= Math.max(40, at[0].length / 20.), old);
    }

    static Cells strong(Town t, double by) {
        Map<Stuff, Stuff> of = new java.util.concurrent.ConcurrentHashMap<>();
        return (x, y, z) -> of.computeIfAbsent(t.at(x, y, z), s -> s.form() == Stuff.Form.VOID ? s : new Stuff(s.name(), s.form(), s.density(), s.thickness(), s.bend() * by, s.turn(), s.opens(), s.cover(), s.cut(), s.natural(), s.rubble(),
                new Stuff.Hold(s.hold().weight(), s.hold().shear() * by, s.hold().pull() * by, s.hold().crush() * by, s.hold().stiffUp(), s.hold().stiffSide())));
    }

    public static void main(String[] a) {
        long seed = Long.parseUnsignedLong(a[0], 16);
        Random r = new Random(seed);
        // the third of a wall: a row in the ground floor
        Object[][] of = {{"wood", Cases.wood(), new int[]{1, 0, 0, 6, 1, 0}}, {"brick", Cases.brick(), new int[]{1, 0, 0, 6, 1, 0}}, {"tower", Buildings.tower(), new int[]{0, 0, 0, 6, 2, 2}}, {"flats", Buildings.flats(), new int[]{1, 0, 0, 12, 2, 0}}};
        int[][][] places = {{{2, 1, 2, 6, 1, 8}, {7, 1, 2, 7, 1, 8}, {10, 6, 2, 15, 6, 8}, {-4, 1, 2, -3, 1, 8}}, {{2, 1, 2, 6, 1, 8}, {7, 1, 2, 7, 1, 8}, {10, 6, 2, 15, 6, 8}, {-4, 1, 2, -3, 1, 8}},
                {{2, 1, 2, 4, 1, 4}, {1, 1, 1, 1, 1, 5}, {2, 16, 2, 4, 16, 4}, {-4, 1, 1, -3, 1, 5}}, {{2, 1, 2, 4, 1, 4}, {7, 1, 1, 11, 1, 1}, {14, 17, 2, 16, 17, 4}, {8, 1, -4, 20, 1, -3}}};
        List<java.util.function.Supplier<Row>> jobs = new ArrayList<>();
        for (int b = 0; b < 4; b++) {
            Town t = (Town) of[b][1];
            int[][] at = Run.blocks(t);
            String n = (String) of[b][0];
            for (int p = 0; p < 4; p++) {
                int[] q = places[b][p];
                int x, y, z;
                do { x = q[0] + r.nextInt(q[3] - q[0] + 1); y = q[1]; z = q[2] + r.nextInt(q[5] - q[2] + 1); } while (t.at(x, y, z).solid());
                double u = r.nextDouble();
                int fx = x, fy = y, fz = z;
                jobs.add(() -> row("blast " + n + " at " + fx + " " + fy + " " + fz, at, IntStream.range(0, 20).mapToDouble(i -> Math.pow(19, (i + u) / 20)).toArray(), Math.log(19) / 20, true, kg -> Run.of(t, at, new Cases.Charge(kg, fx, fy, fz)).lost()));
            }
            int[] w = (int[]) of[b][2];
            double u = r.nextDouble(), v = r.nextDouble();
            jobs.add(() -> row("strength " + n, at, IntStream.range(0, 12).mapToDouble(i -> 2 / Math.pow(4, (i + u) / 12)).toArray(), Math.log(4) / 12, true, s -> Run.of(strong(t, s), at, new Cases.Take(w)).lost()));
            jobs.add(() -> row("shaking " + n, at, IntStream.range(0, 12).mapToDouble(i -> .1 * Math.pow(6, (i + v) / 12)).toArray(), Math.log(6) / 12, true, g -> Run.of(t, at, new Cases.Shake(g, 0)).lost()));
            // twelve nested lengths, round the building's foot
            List<int[]> foot = new ArrayList<>();
            for (int i = 0; i < at[0].length; i++) if (at[1][i] == 0 && t.at(at[0][i], 0, at[2][i]).solid()) foot.add(new int[]{at[0][i], at[2][i]});
            foot.sort(Comparator.<int[]>comparingInt(c -> c[1]).thenComparingInt(c -> c[0]));
            jobs.add(() -> row("mined on " + n, at, IntStream.rangeClosed(1, 12).mapToDouble(i -> i).toArray(), 1, false, k -> Run.of(t, at, new Cases.Take(foot.stream().limit(Math.round(foot.size() * k / 13)).map(c -> new int[]{c[0], 0, c[1], c[0], 2, c[1]}).toArray(int[][]::new))).lost()));
        }
        List<Row> rows = jobs.parallelStream().map(java.util.function.Supplier::get).toList();
        for (Row w : rows) System.out.printf(Locale.ROOT, "%-28s K %5.0f%s  T %.2f  step back %3.0f of %4d  greatest gap %.2f  old mark, +-1 %% of charge: %.0f %% of the lost%n", w.name, w.k, w.live ? "" : " not live", w.t, w.b, w.bigN, w.p, w.old);
        for (String g : new String[]{"blast", "strength", "shaking"}) {
            List<Row> l = rows.stream().filter(w -> w.live && w.name.startsWith(g)).toList();
            System.out.printf(Locale.ROOT, "%s: live %d, T %.2f in the mean%n", g, l.size(), l.stream().mapToDouble(Row::t).average().orElse(0));
        }
        System.out.printf(Locale.ROOT, "steps back over max(20, 10 %%): %d rows, over max(20, 25 %%): %d; median greatest gap of the live blasts %.2f%n", rows.stream().filter(w -> !w.name.startsWith("shaking") && w.b > Math.max(20, .1 * w.bigN)).count(), rows.stream().filter(w -> !w.name.startsWith("shaking") && w.b > Math.max(20, .25 * w.bigN)).count(),
                rows.stream().filter(w -> w.live && w.name.startsWith("blast")).mapToDouble(Row::p).sorted().skip(rows.stream().filter(w -> w.live && w.name.startsWith("blast")).count() / 2).findFirst().orElse(0));
    }
}
