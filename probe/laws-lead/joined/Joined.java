package ua.zentix.destruction.law;

import java.util.*;

/** {@link Blown} behind the judge's door, and three houses. */
public final class Joined {
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (charge == null || take != null) return Door.lost(t, at, take, charge, kg, g, fine);
        int[][] b = Run.columns(at);
        Stand s = new Stand(t, b[0], b[1], b[2]);
        Blown j = new Blown(t, s, charge, kg, fine);
        s.blow(j.broken, j.px, j.pz);
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new int[]{s.x[i], s.y[i], s.z[i]});
        return l;
    }

    public static void main(String[] a) {
        for (Object[] h : Home.OF) for (double kg : new double[]{1, 4, 19}) {
            Town t = (Town) h[1];
            int[][] b = Run.columns(Trial.blocks(t));
            Stand s = new Stand(t, b[0], b[1], b[2]);
            long z = System.nanoTime();
            Blown j = new Blown(t, s, new int[]{4, 1, 5}, kg, 1);
            double one = (System.nanoTime() - z) / 1e9;
            int by = 0; for (boolean q : j.broken) if (q) by++;
            s.blow(j.broken, j.px, j.pz);
            System.out.printf(Locale.ROOT, "%-8s %4.0f kg: the front passes %d walls, lost to push %d, lost %d of %d, in the other half %d; %.2f s of play in %.2f s; heat given %.3f MJ, of it thrown %.3f; what is missing %.1e of it; %d steps, %d rounds and %d%n", h[0], kg, j.byFront, by, s.lost(), s.n, java.util.stream.IntStream.range(0, s.n).filter(i -> !s.here[i] && s.x[i] > 8).count(), j.end, one, j.given / 1e6, j.paid / 1e6, (j.given - j.paid - j.after) / j.given, j.steps, j.rounds, j.rounds2);
        }
    }
}
