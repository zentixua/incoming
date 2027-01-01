package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * Mark T2 as laws-lead fixed it (docs/design/laws/mark-t2.md there): sweeps of a cause, how far the step moves the limits (e), roughness (T), steps back (B), greatest gap (P), and the old mark beside them.
 * {@code blast <draw> [scene...]} with front and air, all steps refined together, {@code solid} the same with the air's step left as it is, {@code puff} with the stand-in, {@code still <draw>} without a blow. The draw names places and shift.
 */
final class Mark {
    static Town flats4() { Town f = Buildings.flats(), t = new Town(); for (int[] b : Look.blocks(f)) if (b[1] < 16) t.set(b[0], b[1], b[2], f.at(b[0], b[1], b[2])); return t; }
    static final String[] NAMES = {"wooden house", "brick house", "stone tower", "flats of four storeys"};
    static Town town(int b) { return b == 0 ? Scenes.home(0) : b == 1 ? Scenes.home(1) : b == 2 ? Buildings.tower() : flats4(); }

    static int[][] places(int b, Random by) {
        // middle of a ground room, at an inner wall, an upper floor, outside 2 to 4 m off; the block by chance
        int s = by.nextInt(2);
        return switch (b) {
            case 0, 1 -> new int[][]{{3 + s * 8 + by.nextInt(3), 1, 4 + by.nextInt(3)}, {7 + 2 * by.nextInt(2), 1, 2 + by.nextInt(7)}, {2 + by.nextInt(5) + s * 8, 6, 2 + by.nextInt(7)}, {-2 - by.nextInt(3), 1, 2 + by.nextInt(7)}};
            case 2 -> new int[][]{{2 + by.nextInt(3), 1, 2 + by.nextInt(3)}, {1, 1, 1 + by.nextInt(5)}, {2 + by.nextInt(3), 7 * (1 + by.nextInt(3)) + 1, 2 + by.nextInt(3)}, {-2 - by.nextInt(3), 1, by.nextInt(7)}};
            default -> new int[][]{{6 * by.nextInt(6) + 2 + by.nextInt(3), 1, 2 + by.nextInt(3)}, {6 * by.nextInt(6) + 1, 1, 1 + by.nextInt(5)}, {6 * by.nextInt(6) + 2 + by.nextInt(3), 5 + 4 * by.nextInt(2), 2 + by.nextInt(3)}, {5 + by.nextInt(26), 1, -2 - by.nextInt(3)}};
        };
    }

    /** D of two runs: by cubes of four, a cube that differs by fewer than three counts nothing. */
    static int apart(Map<Integer, Integer> p, Map<Integer, Integer> q) { Set<Integer> k = new HashSet<>(p.keySet()); k.addAll(q.keySet()); int d = 0; for (int i : k) { int o = Math.abs(p.getOrDefault(i, 0) - q.getOrDefault(i, 0)); if (o >= 3) d += o; } return d; }
    static Map<Integer, Integer> cubes(Set<Long> l, int x0, int z0) { Map<Integer, Integer> m = new HashMap<>(); for (long k : l) { int x = (int) (k >> 40) - 4096 - x0, y = (int) (k >> 20 & 0xFFFFF) - 4096, z = (int) (k & 0xFFFFF) - 4096 - z0; m.merge(((x >> 2) * 1000 + (y >> 2)) * 1000 + (z >> 2), 1, Integer::sum); } return m; }

    interface Run { Set<Long> at(double cause, double fine); }

    static double[] sheet(String name, int n, double[] cause, double delta, Run run, boolean down, int x0, int z0) {
        int m = cause.length;
        List<Set<Long>> r = IntStream.range(0, 5 * m).boxed().sorted(Comparator.comparing(j -> -(j % 5 == 2 ? 4 : j % 5 == 1 ? 2 : 1))).parallel().map(j -> Map.entry(j, run.at(cause[j / 5] * (j % 5 == 3 ? 1.01 : j % 5 == 4 ? .99 : 1), j % 5 == 1 ? .5 : j % 5 == 2 ? .25 : 1))).sorted(Map.Entry.comparingByKey()).map(Map.Entry::getValue).toList();
        List<Map<Integer, Integer>> c = r.stream().map(s -> cubes(s, x0, z0)).toList();
        Set<Integer> all = new HashSet<>();
        for (int i = 0; i < m; i++) all.addAll(c.get(5 * i).keySet());
        double k = 0, e1 = 0, e2 = 0, t = 0, old = 0, lost = 0, gap = 0;
        for (int q : all) { int hi = 0, lo = Integer.MAX_VALUE; for (int i = 0; i < m; i++) { int v = c.get(5 * i).getOrDefault(q, 0); hi = Math.max(hi, v); lo = Math.min(lo, v); } k += hi - lo; }
        int back = 0, from = 0; double share = 0;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < m; i++) {
            e1 += apart(c.get(5 * i), c.get(5 * i + 1)); e2 += apart(c.get(5 * i + 1), c.get(5 * i + 2));
            t += .5 * (apart(c.get(5 * i), c.get(5 * i + 3)) + apart(c.get(5 * i), c.get(5 * i + 4)));
            old += Judge.off(r.get(5 * i), r.get(5 * i + 1)); lost += r.get(5 * i).size();
            if (i + 1 < m) gap = Math.max(gap, apart(c.get(5 * i), c.get(5 * i + 5)));
            for (int j = i + 1; j < m; j++) { int a = r.get(5 * i).size(), b = r.get(5 * j).size(), d = down ? b - a : a - b, of = down ? b : a; if (d > back) { back = d; from = of; } if (d > 20) share = Math.max(share, (double) d / of); }
            s.append(' ').append(r.get(5 * i).size()).append('/').append(r.get(5 * i + 1).size()).append('/').append(r.get(5 * i + 2).size());
        }
        boolean live = k >= Math.max(40, n / 20.);
        double[] o = {live ? 1 : 0, 100 * delta * e1 / Math.max(1, k), 100 * delta * e2 / Math.max(1, k), delta * t / .01 / Math.max(1, k), share, gap / Math.max(1, k), lost == 0 ? 0 : 100 * old / lost, old, lost};
        System.out.printf(Locale.ROOT, "%-44s N %5d K %5.0f %s e(1,1/2) %5.2f %%  e(1/2,1/4) %5.2f %%  T %4.2f  B %4d of %4d (%2.0f %%)  P %.2f  old mark %.1f %%%n      %s%n", name, n, k, live ? "live" : "dead", o[1], o[2], o[3], back, from, 100 * share, o[5], o[6], s);
        return o;
    }

    public static void main(String[] a) {
        long draw = Long.parseUnsignedLong(a[1], 16);
        Set<Integer> pick = Arrays.stream(a, 2, a.length).map(Integer::parseInt).collect(Collectors.toSet());
        List<double[]> got = new ArrayList<>();
        int at = 0;
        long begun = System.nanoTime();
        if (!a[0].equals("still") && !a[0].equals("wide")) for (int b = 0; b < 4; b++) {
            Random by = new Random(draw + b);
            int[][] place = places(b, by);
            Town t = town(b);
            List<int[]> l = Look.blocks(t);
            for (int p = 0; p < 4; p++, at++) {
                double u = by.nextDouble();
                if (!pick.isEmpty() && !pick.contains(at)) continue;
                double[] q = IntStream.range(0, 20).mapToDouble(i -> Math.pow(19, (i + u) / 20)).toArray();
                int[] c = place[p];
                got.add(sheet(at + " " + NAMES[b] + ", charge at " + c[0] + " " + c[1] + " " + c[2], l.size(), q, Math.log(19) / 20, a[0].equals("puff") ? (kg, fine) -> new Puff(t, l, c, kg, Bear.STEP * fine).run(120).d.lost() : a[0].equals("solid") ? (kg, fine) -> new Charge(t, l, c, kg, Bear.STEP * fine).run(120, 1).d.lost() : (kg, fine) -> new Charge(t, l, c, kg, Bear.STEP * fine).run(120, fine).d.lost(), false, 0, 0));
            }
        } else for (int b = 0; b < 4; b++) {
            Random by = new Random(draw + 10 + b);
            Town t = town(b);
            List<int[]> l = Look.blocks(t);
            int[][] row = {{0, 0, 0, 16, 3, 2}, {0, 0, 0, 16, 3, 2}, {0, 0, 0, 6, 1, 2}, {0, 0, 0, 12, 2, 11}};
            int[] box = row[b];
            for (int kind = 0; kind < 2; kind++, at++) {
                int w = kind;
                double u = by.nextDouble();
                if (!pick.isEmpty() && !pick.contains(at)) continue;
                // `wide`: as far as the limit of these buildings lies, where the mark's own range only finds them standing
                boolean wide = a[0].equals("wide");
                double ratio = wide ? 12 : w == 0 ? 4 : 6, low = wide ? (w == 0 ? .04 : .4) : w == 0 ? .5 : .1;
                double[] q = IntStream.range(0, 12).mapToDouble(i -> low * Math.pow(ratio, (i + u) / 12)).toArray();
                got.add(sheet(at + " " + NAMES[b] + (w == 0 ? ", a third of its foot gone, strength" : ", shaken"), l.size(), q, Math.log(ratio) / 12, w == 0 ? (st, fine) -> { Bear d = new Bear(t, l, Bear.STEP * fine, st); d.mine(box); d.run(.5, 120); return d.lost(); }
                    : (g, fine) -> { Bear d = new Bear(t, l, Bear.STEP * fine); Quake.shake(d, g); return d.lost(); }, w == 0, 0, 0));
            }
        }
        double[] m = new double[9];
        int live = 0;
        for (double[] o : got) { if (o[0] > 0) { live++; for (int k = 1; k < 7; k++) m[k] += o[k]; } m[7] += o[7]; m[8] += o[8]; }
        double[] gaps = got.stream().filter(o -> o[0] > 0).mapToDouble(o -> o[5]).sorted().toArray();
        System.out.printf(Locale.ROOT, "%s, draw %s: live %d of %d; e(1,1/2) %.2f %% (3), e(1/2,1/4) %.2f %% (2), T %.2f (2, 3); steps back over 10 %%: %d, over 25 %%: %d; median gap %.2f (0.6); old mark, all runs: %.1f %% of the lost; %.0f s%n", a[0], a[1], live, got.size(), m[1] / live, m[2] / live, m[3] / live,
            got.stream().filter(o -> o[4] > .1).count(), got.stream().filter(o -> o[4] > .25).count(), gaps.length == 0 ? 0 : gaps[gaps.length / 2], 100 * m[7] / Math.max(1, m[8]), (System.nanoTime() - begun) / 1e9);
    }
}

/** A shaking of ten seconds, sideways: sums of sines between 1 and 6 a second under a hull that grows and dies (a made one, no record was at hand); peak in g. */
final class Quake {
    static double ground(double t) { double s = 0; for (int k = 0; k < 9; k++) s += StrictMath.sin(2 * Math.PI * (1 + .61 * k) * t + 2.4 * k * k) / (1 + .35 * k); return s / 2.35 * (t < 1.5 ? t / 1.5 : t < 5 ? 1 : Math.max(0, 1 - (t - 5) / 5)); }
    static void shake(Bear d, double g) { while (d.time < 10) { d.shakeX = g * Bear.G * ground(d.time); d.shakeZ = .6 * g * Bear.G * ground(d.time + 1.37); d.turn(); } d.shakeX = d.shakeZ = 0; d.run(.5, 120); }
}
