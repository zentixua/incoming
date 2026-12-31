package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * One answer at rest before a fall is followed in time: a load that comes at once moves a thing at most about twice as far as the same load at rest, so where no joint bears over half of what it can, nothing gives.
 * How many hurt buildings does that settle, is it ever wrong, and what does it save.
 */
final class Sift {
    public static void main(String[] a) {
        Timed.levels = true;
        Object[][] all = {{"five storeys", Trial.storeys(0)}, {"bridge", Buildings.bridge()}, {"tower", Buildings.tower()}, {"cottage", Buildings.cottage()}};
        for (double strength : new double[]{.3, .6, 1}) {
            Solid.strength = strength;
            List<double[]> r = IntStream.range(0, 48).parallel().mapToObj(k -> {
                Town t = (Town) all[k % 4][1];
                List<int[]> at = Trial.blocks(t);
                Random by = new Random(k);
                // a blow from one side: so many of the blocks near one place are gone
                int[] c = at.get(by.nextInt(at.size()));
                double r1 = 1 + by.nextDouble() * 5;
                List<int[]> take = at.stream().filter(b -> Math.pow(b[0] - c[0], 2) + Math.pow(b[1] - c[1], 2) + Math.pow(b[2] - c[2], 2) < r1 * r1).toList();
                Timed d;
                Solid s;
                synchronized (Sift.class) { d = new Timed(t, at, 1 / 60.0, 1e-4); s = new Solid(t, at, 1); }
                System.arraycopy(d.s.q, 0, s.q, 0, s.q.length);
                for (int j = 0; j < 3; j++) System.arraycopy(d.s.proven[j], 0, s.proven[j], 0, s.faces);
                long g = System.nanoTime();
                for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
                List<Integer> loose = new ArrayList<>();
                s.release(loose);
                s.solve(1e-4);
                double worst = s.worst();
                // the far end of the swing: as far past the new rest as that is from the old
                double[] now = s.q.clone();
                for (int j = 0; j < now.length; j++) if (s.here[j / 6]) s.q[j] = 2 * now[j] - d.s.q[j];
                double swing = Math.max(worst, s.worst());
                double quick = (System.nanoTime() - g) / 1e6;
                for (int[] b : take) d.s.take(d.s.at(b[0], b[1], b[2]));
                g = System.nanoTime();
                d.run(1e-4, .4, 6);
                return new double[]{worst, loose.size(), d.fell.size(), quick, (System.nanoTime() - g) / 1e6, at.size(), swing};
            }).toList();
            for (double limit : new double[]{.5, .7, 1}) {
                long still = r.stream().filter(v -> v[0] <= limit).count(), wrong = r.stream().filter(v -> v[0] <= limit && v[2] != v[1]).count();
                System.out.printf(Locale.ROOT, "strength %.1f, 48 hurt buildings: at rest no joint over %.1f of its strength in %d; of these the fall in time differs in %d%n", strength, limit, still, wrong);
            }
            long far = r.stream().filter(v -> v[6] <= 1).count(), wrong = r.stream().filter(v -> v[6] <= 1 && v[2] != v[1]).count();
            System.out.printf(Locale.ROOT, "   no joint over its strength at rest nor at the far end of the swing in %d; of these the fall in time differs in %d%n", far, wrong);
            System.out.printf(Locale.ROOT, "   answer at rest %.1f ms mean, %.1f worst; fall in time %.0f ms mean, %.0f worst; fell further than what was cut off: %d%n", r.stream().mapToDouble(v -> v[3]).average().getAsDouble(), r.stream().mapToDouble(v -> v[3]).max().getAsDouble(),
                r.stream().mapToDouble(v -> v[4]).average().getAsDouble(), r.stream().mapToDouble(v -> v[4]).max().getAsDouble(), r.stream().filter(v -> v[2] != v[1]).count());
        }
    }
}
