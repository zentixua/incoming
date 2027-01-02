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
        // land that is not flat, a cellar, a charge in the soil, in water and by it, in a wall
        Town home = (Town) Home.OF[1][1];
        int k0 = 0;
        for (Town t : new Town[]{new Town(), new Town(), new Town(), new Town()}) {
            int k = k0++;
            List<int[]> at = new ArrayList<>();
            for (int x = -24; x < 40; x++) for (int z = -24; z < 34; z++) { int top = k == 0 ? 4 + Math.max(-4, Math.min(8, x / 3)) : 4; if (x > -2 && x < 18 && z > -2 && z < 12) top = 4; for (int y = 0; y < top; y++) t.set(x, y, z, Stuffs.SOIL); }
            if (k == 1) t.box(2, 1, 2, 8, 3, 7, Stuff.AIR);
            if (k == 2) t.box(-20, 1, -20, -4, 3, 30, new Stuff("water", Stuff.Form.VOID, 1000, 0, 0, 0, 0, 0, Stuff.AIR.cut(), false, 0, Stuff.Hold.NONE));
            if (k == 3) t.box(-3, 0, -24, 40, 3, -3, Stuff.AIR);
            for (int[] p : Trial.blocks(home)) { t.set(p[0], p[1] + 4, p[2], home.at(p[0], p[1], p[2])); at.add(new int[]{p[0], p[1] + 4, p[2]}); }
            for (int[] c : new int[][]{{4, 5, 5}, {-5, 3, 5}, {-5, 2, 5}, {6, 4, -4}, {0, 5, 4}, {5, 2, 4}}) sc.add(new Mark.Scene("land " + k + " " + Arrays.toString(c), t, at, at.size(), c, null));
        }
        double[] kg = {1, 2.3, 4, 8, 19};
        int[] off = new int[3];
        IntStream.range(0, sc.size() * kg.length).parallel().forEach(i -> {
            Mark.Scene s = sc.get(i / kg.length); double w = kg[i % kg.length]; int[] c = s.charge();
            List<Blown.Gone> x = WAVE ? Blown.burst(s.town(), s.at(), c[0], c[1], c[2], w) : gas(s, c, w), y = Many.burst(s.town(), s.at(), List.of(new Many.Charge(c[0], c[1], c[2], w, 0)));
            Set<List<Integer>> p = keys(x), q = keys(y);
            boolean same = new HashSet<>(x).equals(new HashSet<>(y));
            synchronized (off) { off[0]++; if (!p.equals(q)) { off[1]++; System.out.println(s.name() + " " + w + " kg: " + p.size() + " and " + q.size()); } if (!same) off[2]++; }
        });
        System.out.println("one charge, this and the frozen law: " + off[0] + " runs, other blocks in " + off[1] + ", other moments in " + off[2]);
    }
    /** As the seam has it, a charge past its gas by the wave alone ({@link Blown#begin}), which is not asked of {@link Many}: so the two differ there by a few panes. -Dwave=false: both by gas and front. */
    private static final boolean WAVE = !"false".equals(System.getProperty("wave"));
    private static List<Blown.Gone> gas(Mark.Scene s, int[] c, double kg) { Blown b = new Blown(s.town(), Blown.stand(s.town(), s.at()), c, kg, 1, false); b.on(Double.MAX_VALUE); return b.answer(); }
    static Set<List<Integer>> keys(List<Blown.Gone> l) { return l.stream().map(g -> List.of(g.x(), g.y(), g.z())).collect(Collectors.toSet()); }
}
