package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** All that is lost on flat land, to the block: one line a run, to be compared between two laws (run.sh with OLD=1 and without). Args: houses | twenty | t2 | land. */
final class Flat {
    record Job(String name, Town t, List<int[]> at, int[] c, double kg) {}
    static String line(Job j) {
        long z = System.nanoTime();
        List<Blown.Gone> l = Blown.burst(j.t, j.at, j.c[0], j.c[1], j.c[2], j.kg);
        long h = 0;
        for (Blown.Gone g : l) h += Town.key(g.x(), g.y(), g.z()) * 0x9E3779B97F4A7C15L >>> 7;
        if (Boolean.getBoolean("time")) System.err.printf("%s %.2f s%n", j.name, (System.nanoTime() - z) / 1e9);
        return String.format(Locale.ROOT, "%-60s %4.1f kg: %d of %d, sum %x", j.name, j.kg, l.size(), j.at.size(), h);
    }
    public static void main(String[] a) {
        List<Job> l = new ArrayList<>();
        Set<String> w = Set.of(a);
        if (w.contains("houses")) for (Object[] h : Home.OF) for (double kg : new double[]{1, 4, 19}) l.add(new Job(h[0] + "", (Town) h[1], Trial.blocks((Town) h[1]), new int[]{4, 1, 5}, kg));
        if (w.contains("twenty")) for (Twenty.Case c : Twenty.cases()) if (c.cause().at() != null) l.add(new Job(c.building() + " " + c.name(), c.town(), Twenty.blocks(c.town()), c.cause().at(), c.cause().kg()));
        for (int lay : new int[]{0, 1, 7}) if (w.contains(lay == 0 ? "t2" : "land")) for (Mark.Scene q : Mark.scenes(0xa2de302L)) for (double kg : new double[]{2.3, 8, 19}) { Town u = Land.on(q.town(), q.at(), lay, false); l.add(new Job(q.name() + " on " + lay, u, Land.under(u, lay), new int[]{q.charge()[0], q.charge()[1] + lay, q.charge()[2]}, kg)); }
        l.parallelStream().map(Flat::line).toList().forEach(System.out::println);
    }
}
