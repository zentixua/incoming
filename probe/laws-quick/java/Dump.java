package ua.zentix.destruction.law;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
/** The sixteen blast scenes of T2, 20 charges each, written down by block: once by the law before a change and once by the law after it, for {@link Apart}. Args: seed, step, file. */
final class Dump {
    public static void main(String[] a) throws Exception {
        long seed = Long.decode("0x" + a[0]);
        double fine = Double.parseDouble(a[1]);
        List<Mark.Scene> sc = Mark.scenes(seed);
        int n = Mark.N;
        Random r = new Random(seed + 1);
        double[][] kg = new double[sc.size()][n];
        for (double[] v : kg) { double u = r.nextDouble(); for (int i = 0; i < n; i++) v[i] = Math.pow(19, (i + u) / n); }
        long z = System.nanoTime();
        List<String> l = IntStream.range(0, sc.size() * n).parallel().mapToObj(i -> { Mark.Scene s = sc.get(i / n);
            return s.name() + "\t" + s.n() + "\t" + Joined.lost(s.town(), s.at(), null, s.charge(), kg[i / n][i % n], 0, fine).stream().map(p -> Town.key(p[0], p[1], p[2])).sorted().map(String::valueOf).collect(Collectors.joining(" ")); }).toList();
        Files.write(Path.of(a[2]), l);
        System.out.printf(Locale.ROOT, "%d runs in %.0f s%n", l.size(), (System.nanoTime() - z) / 1e9);
    }
}
