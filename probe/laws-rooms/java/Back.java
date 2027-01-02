package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** One scene of T2 at its charges, and what the largest step back leaves standing that went before. Args: seed, scene's number, first and last charge. */
final class Back {
    public static void main(String[] a) {
        long seed = Long.decode("0x" + a[0]);
        List<Mark.Scene> sc = Mark.scenes(seed);
        Random r = new Random(seed + 1);
        int s = Integer.parseInt(a[1]), from = Integer.parseInt(a[2]), to = Integer.parseInt(a[3]);
        double u = 0; for (int i = 0; i <= s; i++) u = r.nextDouble();
        double v = u; Mark.Scene q = sc.get(s);
        System.out.println(q.name() + " " + Arrays.toString(q.charge()));
        List<String> l = IntStream.rangeClosed(from, to).parallel().mapToObj(i -> {
            double kg = Math.pow(19, (i + v) / 20);
            List<Blown.Gone> g = Blown.burst(q.town(), q.at(), q.charge()[0], q.charge()[1], q.charge()[2], kg);
            Map<Integer, long[]> by = new TreeMap<>();
            for (Blown.Gone p : g) by.computeIfAbsent(p.y(), k -> new long[2])[p.fell() ? 1 : 0]++;
            return String.format(Locale.ROOT, "%.3f kg: %d, pushed %d; by height pushed/fell %s", kg, g.size(), g.stream().filter(p -> !p.fell()).count(), by.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()[0] + "/" + e.getValue()[1]).collect(Collectors.joining(" ")));
        }).toList();
        l.forEach(System.out::println);
    }
}
