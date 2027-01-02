package ua.zentix.destruction.law;

import java.util.*;

/** The same charges asked of the law itself at their own moments ({@link Many}): what has to go, and what that costs. */
public final class HeapLaw {
    /** By block: s after the first charge. {@code charges}: x, y, z, kg, s. */
    public static Map<List<Integer>, Double> ask(Cells world, List<int[]> blocks, List<double[]> charges) {
        List<Many.Charge> l = charges.stream().map(c -> new Many.Charge((int) c[0], (int) c[1], (int) c[2], c[3], c[4])).toList();
        for (var t : Many.TIME) t.reset();
        long z = System.nanoTime();
        Map<List<Integer>, Double> m = new HashMap<>();
        for (Blown.Gone g : new Many(world, Blown.stand(world, Many.once(blocks)), l, Double.parseDouble(System.getProperty("finer", "1"))).work().answer()) m.put(List.of(g.x(), g.y(), g.z()), g.when());
        System.out.printf(Locale.ROOT, "the law itself: %d charges, %d blocks go, %.2f s of one thread: bare ground %.2f, air %.2f, fronts %.2f, faces %.2f, setting up %.2f, rests %.2f%n", l.size(), m.size(), (System.nanoTime() - z) / 1e9,
            Many.TIME[0].sum() / 1e9, Many.TIME[1].sum() / 1e9, Many.TIME[2].sum() / 1e9, Many.TIME[3].sum() / 1e9, Many.TIME[4].sum() / 1e9, Many.TIME[5].sum() / 1e9);
        return m;
    }
}
