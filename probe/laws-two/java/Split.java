package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Where the time of a village goes: thread seconds by part, the last moment anything went, and what is lost against a file of before. Args: houses, charges, metres between, seeds. -Dsave, -Dagainst: files. */
final class Split {
    public static void main(String[] a) throws Exception {
        int seeds = Integer.parseInt(a[3]);
        List<String> out = new ArrayList<>(), was = System.getProperty("against") == null ? null : java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getProperty("against")));
        Hundred.village(9, 15, 24, 99); warm(Hundred.village(9, 15, 24, 99)); warm(Hundred.village(9, 15, 24, 98));
        for (var l : Many.TIME) l.reset();
        double all = 0;
        for (int q = 0; q < seeds; q++) {
            Hundred.Place p = Hundred.village(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), 5 + q);
            Blown.Bare.forget();
            long z = System.nanoTime();
            Village v = new Village(p.town(), p.blocks(), p.charges(), Village.LINK, 1);
            for (double t : v.moments) v.comes(t);
            v.many.parallelStream().forEach(Many::work);
            while (v.pieces()) ;
            all += (System.nanoTime() - z) / 1e9;
            Set<Long> x = Mark.keys(v.answer().stream().map(g -> new int[]{g.x(), g.y(), g.z()}).toList());
            out.add(x.stream().sorted().map(String::valueOf).collect(Collectors.joining(" ")));
            double[] last = v.many.stream().mapToDouble(m -> IntStream.range(0, m.s.n).filter(i -> m.out(i)).mapToDouble(i -> m.when[i]).max().orElse(0)).sorted().toArray(), end = v.many.stream().mapToDouble(m -> m.end).sorted().toArray();
            System.out.printf(Locale.ROOT, "%d events, %d lost; the last block goes at %.2f s in the middle, %.2f at most; all calm at %.2f, %.2f; steps %d, of the air %d%n", v.many.size(), x.size(), last[last.length / 2], last[last.length - 1], end[end.length / 2], end[end.length - 1], v.many.stream().mapToLong(m -> m.step).sum(), v.many.stream().mapToLong(Many::steps).sum());
            if (was != null) { Set<Long> y = was.get(q).isBlank() ? Set.of() : Arrays.stream(was.get(q).split(" ")).map(Long::valueOf).collect(Collectors.toSet()); System.out.printf(Locale.ROOT, "   %d blocks others than before, %.0f by regions%n", Mark.apart(x, y), Mark.D(x, y)); }
        }
        System.out.printf(Locale.ROOT, "%.1f s on %d threads; thread seconds: bare ground, air, fronts, faces, a charge coming, the solid: %s%n", all, Runtime.getRuntime().availableProcessors(), Arrays.stream(Many.TIME).map(l -> String.format(Locale.ROOT, "%.1f", l.sum() / 1e9)).collect(Collectors.joining(", ")));
        if (System.getProperty("save") != null) java.nio.file.Files.write(java.nio.file.Path.of(System.getProperty("save")), out);
    }
    static void warm(Hundred.Place p) { Village.burst(p.town(), p.blocks(), p.charges(), Village.LINK, 1); }
}
