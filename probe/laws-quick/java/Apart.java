package ua.zentix.destruction.law;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
/** How far the files of {@link Dump} are from the first of them, in per cent of the charge, by T2's own measure. Args: files. */
final class Apart {
    public static void main(String[] a) throws Exception {
        List<List<Set<Long>>> f = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String p : a) { List<Set<Long>> l = new ArrayList<>(); names.clear(); for (String s : Files.readAllLines(Path.of(p))) { String[] q = s.split("\t", -1); names.add(q[0] + "\t" + q[1]); l.add(q[2].isEmpty() ? Set.of() : Arrays.stream(q[2].split(" ")).map(Long::valueOf).collect(Collectors.toSet())); } f.add(l); }
        int n = Mark.N, S = names.size() / n, live = 0;
        double delta = Math.log(19) / n;
        double[] sum = new double[a.length], worst = new double[a.length];
        int[] blocks = new int[a.length], runs = new int[a.length];
        for (int s = 0; s < S; s++) {
            String[] name = names.get(s * n).split("\t");
            List<Set<Long>> was = f.get(0).subList(s * n, s * n + n);
            double k = Mark.K(was);
            boolean alive = k >= Math.max(40, Integer.parseInt(name[1]) / 20.);
            if (alive) live++;
            StringBuilder b = new StringBuilder(String.format("%-46s %s", name[0], alive ? "live" : "dead"));
            for (int j = 1; j < a.length; j++) {
                List<Set<Long>> is = f.get(j).subList(s * n, s * n + n);
                double d = 0, more = 0;
                for (int i = 0; i < n; i++) { d += Mark.D(was.get(i), is.get(i)); more += is.get(i).size() - was.get(i).size(); int q = Mark.apart(was.get(i), is.get(i)); blocks[j] += q; if (q > 0) runs[j]++; }
                double e = 100 * delta * d / Math.max(1, k);
                if (alive) { sum[j] += e; worst[j] = Math.max(worst[j], e); }
                b.append(String.format(Locale.ROOT, " | %5.2f %% (%+.1f blocks)", e, more / n));
            }
            System.out.println(b);
        }
        for (int j = 1; j < a.length; j++) System.out.printf(Locale.ROOT, "%s to %s: %.2f %% of the charge in the mean of %d live scenes, worst %.2f; %d of %d runs other, %d blocks%n", a[j], a[0], sum[j] / live, live, worst[j], runs[j], S * n, blocks[j]);
    }
}
