package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** One line of digits for everything a house was told and every push its faces had: the same line before and after a change means the same to the last bit. Args: charges. */
final class Same {
    public static void main(String[] a) {
        List<Mark.Scene> sc = Mark.scenes(0xabc1);
        int m = Integer.parseInt(a[0]);
        long z = System.nanoTime();
        System.out.println(IntStream.range(0, sc.size() * m).parallel().mapToObj(i -> { Mark.Scene s = sc.get(i / m); double kg = Math.pow(19, (i % m + .37) / m);
            Blown b = new Blown(s.town(), Blown.stand(s.town(), s.at()), s.charge(), kg, 1);
            int fell = 0; for (Blown.Gone g : Blown.burst(s.town(), s.at(), s.charge()[0], s.charge()[1], s.charge()[2], kg)) fell = 31 * fell + g.hashCode();
            return String.format("%s %.2f: %08x %08x %08x %08x %d", s.name(), kg, fell, Arrays.hashCode((double[]) Spent.get(b, "had")), Arrays.hashCode((double[]) Spent.get(b, "most")), Arrays.hashCode(b.when), b.steps); }).collect(Collectors.joining("\n")));
        System.err.printf(Locale.ROOT, "%.1f s%n", (System.nanoTime() - z) / 1e9);
    }
}
