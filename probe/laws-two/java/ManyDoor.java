package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** {@link Many} behind the judge's door; and as a program: one charge, by this and by the frozen law, block for block and moment for moment. Args: seed of T2's places. */
public final class ManyDoor implements Twenty.Law {
    @Override public Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (charge == null || take != null) return Door.lost(t, at, take, charge, kg, g, fine);
        return new Many(t, Blown.stand(t, at), List.of(new Many.Charge(charge[0], charge[1], charge[2], kg, 0)), fine).work().answer().stream().map(q -> new int[]{q.x(), q.y(), q.z()}).toList();
    }
    public static void main(String[] a) {
        List<Mark.Scene> sc = new ArrayList<>(Mark.scenes(Long.decode("0x" + a[0])));
        for (Object[] h : Home.OF) { Town t = (Town) h[1]; List<int[]> at = Trial.blocks(t); for (int[] c : new int[][]{{4, 1, 5}, {12, 5, 6}, {6, 0, -3}}) sc.add(new Mark.Scene("home, " + h[0] + " " + Arrays.toString(c), t, at, at.size(), c, null)); }
        double[] kg = {1, 2.3, 4, 8, 19};
        int[] off = new int[3];
        IntStream.range(0, sc.size() * kg.length).parallel().forEach(i -> {
            Mark.Scene s = sc.get(i / kg.length); double w = kg[i % kg.length]; int[] c = s.charge();
            List<Blown.Gone> x = Blown.burst(s.town(), s.at(), c[0], c[1], c[2], w), y = Many.burst(s.town(), s.at(), List.of(new Many.Charge(c[0], c[1], c[2], w, 0)));
            Set<List<Integer>> p = keys(x), q = keys(y);
            boolean same = new HashSet<>(x).equals(new HashSet<>(y));
            synchronized (off) { off[0]++; if (!p.equals(q)) { off[1]++; System.out.println(s.name() + " " + w + " kg: " + p.size() + " and " + q.size()); } if (!same) off[2]++; }
        });
        System.out.println("one charge, this and the frozen law: " + off[0] + " runs, other blocks in " + off[1] + ", other moments in " + off[2]);
    }
    static Set<List<Integer>> keys(List<Blown.Gone> l) { return l.stream().map(g -> List.of(g.x(), g.y(), g.z())).collect(Collectors.toSet()); }
}
