package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Which number of the step moves the answer: six scenes of wood and stone, the sum of blocks lost at six charges, by the first step, its share of the time gone by, and the longest. Args: triples first,share,last. */
final class Steps {
    public static void main(String[] a) {
        Mark.law = Joined::lost;
        List<Mark.Scene> sc = Mark.scenes(0xabc1).stream().filter(s -> !s.name().contains("outside") && (s.name().startsWith("wooden") || s.name().startsWith("stone"))).toList();
        for (String c : a) {
            double[] v = Arrays.stream(c.split(",")).mapToDouble(Double::parseDouble).toArray();
            Joined.FIRST = v[0]; Joined.SHARE = v[1]; Joined.LAST = v[2];
            long z = System.nanoTime();
            int[][] n = new int[sc.size()][6];
            double f = 1 + 1e-9 * c.hashCode() / 4e9;
            IntStream.range(0, 36).parallel().forEach(i -> n[i / 6][i % 6] = Mark.run(sc.get(i / 6), null, sc.get(i / 6).charge(), Math.pow(19, (i % 6 + .3) / 6), 0, f).size());
            System.out.println(c + "  " + Arrays.stream(n).map(q -> Arrays.stream(q).sum() + " " + Arrays.toString(q)).collect(Collectors.joining("  ")) + String.format(Locale.ROOT, "  %.0f s", (System.nanoTime() - z) / 1e9));
        }
    }
}
