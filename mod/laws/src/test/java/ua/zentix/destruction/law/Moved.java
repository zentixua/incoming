package ua.zentix.destruction.law;

import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.*;

import java.util.*;
import java.util.stream.IntStream;

/** What the laws say of the twenty buildings, through the seam, one line a scene: how much is lost and which. For tools/laws_take.sh, which compares two such lists. */
final class Moved {
    private static final Solvers BY = Doors.with(new PlainFacts());

    /** A building of the trials as the seam has it: in one order, of even strength, counted from its lowest corner. */
    record Seen(Building b, int ox, int oy, int oz) {
        static Seen of(Town t, List<int[]> at) {
            List<int[]> l = new ArrayList<>(at);
            l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
            int ox = l.stream().mapToInt(p -> p[0]).min().orElse(0), oy = l.getFirst()[1], oz = l.stream().mapToInt(p -> p[2]).min().orElse(0);
            Map<Stuff, Stuff> even = new IdentityHashMap<>();
            for (int[] p : l) { Stuff s = t.at(p[0], p[1], p[2]); even.put(s, s.even()); }
            even.put(t.ground, t.ground.even());
            return new Seen(new Building((x, y, z) -> { Stuff s = t.at(x + ox, y + oy, z + oz); return even.getOrDefault(s, s); }, l.stream().mapToInt(p -> p[0] - ox).toArray(), l.stream().mapToInt(p -> p[1] - oy).toArray(), l.stream().mapToInt(p -> p[2] - oz).toArray()), ox, oy, oz);
        }
        int[] back(int i) { return new int[]{b.x()[i] + ox, b.y()[i] + oy, b.z()[i] + oz}; }
    }

    static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (g > 0) throw new UnsupportedOperationException("no shakes through the seam yet");
        Seen s = Seen.of(t, at);
        int n = s.b.size();
        List<Struck.Came> came = new ArrayList<>();
        if (take != null) IntStream.range(0, n).filter(i -> Twenty.in(take, s.back(i))).forEach(i -> came.add(new Struck.Taken(0, i)));
        if (charge != null) came.add(new Struck.Burst(0, charge[0] - s.ox, charge[1] - s.oy, charge[2] - s.oz, kg * 4.6e6, 0, kg, Doors.tnt(kg), null));
        Struck.Work w = BY.struck().begin(s.b, new boolean[n], came);
        w.on(100);
        return w.gone().stream().map(q -> s.back(q.block())).toList();
    }

    public static void main(String[] a) {
        Map<String, String> ruin = new java.util.concurrent.ConcurrentHashMap<>();
        Twenty.judge((t, at, take, charge, kg, g, fine) -> {
            Collection<int[]> l = lost(t, at, take, charge, kg, g, fine);
            ruin.put(at.size() + " " + Arrays.toString(take) + Arrays.toString(charge) + kg, Integer.toHexString(l.stream().map(Arrays::toString).sorted().toList().hashCode()));
            return l;
        }, line -> System.out.println(line.replaceAll("  \\[.* s\\]", "")));
        ruin.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> System.out.println("ruin of " + e.getKey() + ": " + e.getValue()));
    }
}
