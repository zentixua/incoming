package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * A blow from outside: may an answer at rest say "it stands" here too. A push that comes at once and only dies away moves a thing at most about twice as far as the same push at rest, and back as far to the other side. So: the most
 * that front and gas would press on each face, all at once, at rest; both far ends of that swing; if no joint is past what it bears at either, nothing goes. Against the fall in time, for charges by chance round three buildings.
 */
final class Blow {
    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        int many = Integer.parseInt(a[1]);
        Object[][] all = {{"cottage", Buildings.cottage(), 5}, {"five storeys", Trial.storeys(2), 7}, {"tower", Buildings.tower(), 3}};
        List<double[]> r = IntStream.range(0, many).parallel().mapToObj(k -> {
            Town t = (Town) all[k % 3][1];
            List<int[]> at = Trial.blocks(t);
            Random by = new Random(k + 5);
            double turn = by.nextDouble() * 2 * Math.PI, far = 25 + by.nextDouble() * 33, kg = Math.pow(10, by.nextDouble() * 2.5 - 2);
            int m = (Integer) all[k % 3][2];
            int[] c = {m + (int) (far * Math.cos(turn)), by.nextInt(4), m + (int) (far * Math.sin(turn))};
            if (t.at(c[0], c[1], c[2]).solid()) return null;
            House h;
            synchronized (House.class) { h = new House(t, at, c, kg, .8); }
            long z = System.nanoTime();
            Solid s;
            synchronized (House.class) { s = new Solid(t, Quick.sorted(at), 1); }
            System.arraycopy(h.d.s.q, 0, s.q, 0, s.q.length);
            for (int j = 0; j < 3; j++) System.arraycopy(h.d.s.proven[j], 0, s.proven[j], 0, s.faces);
            double most = 0;
            for (int i = 0; i < h.n; i++) for (int f = 0; f < 6; f++) for (int x = 0; x < 3; x++) { s.f[6 * i + x] -= h.peak[6 * i + f] * House.D[f][x]; most = Math.max(most, h.peak[6 * i + f]); }
            s.solve(1e-4);
            double[] now = s.q.clone();
            double worst = 0;
            for (int e : new int[]{2, 1, -1, -2}) { for (int j = 0; j < now.length; j++) s.q[j] = h.d.s.q[j] + e * (now[j] - h.d.s.q[j]); worst = Math.max(worst, s.worst()); }
            double quick = (System.nanoTime() - z) / 1e6;
            int first = h.byFront;
            z = System.nanoTime();
            h.run(12, 1);
            return new double[]{worst, h.d.fell.size(), first, quick, (System.nanoTime() - z) / 1e6, most};
        }).filter(Objects::nonNull).toList();
        long clear = r.stream().filter(v -> v[0] <= 1 && v[2] == 0).count(), wrong = r.stream().filter(v -> v[0] <= 1 && v[2] == 0 && v[1] > 0).count(), stood = r.stream().filter(v -> v[1] == 0).count();
        System.out.printf(Locale.ROOT, "strength %.1f, %d blows from outside: %d buildings lost nothing; the answer at rest clears %d, of these wrong %d; most pressure on one it cleared %.0f Pa; %.0f ms against %.0f ms in time%n", Solid.strength, r.size(), stood, clear, wrong, r.stream().filter(v -> v[0] <= 1 && v[2] == 0).mapToDouble(v -> v[5]).max().orElse(0),
            r.stream().mapToDouble(v -> v[3]).average().orElse(0), r.stream().mapToDouble(v -> v[4]).average().orElse(0));
    }
}
