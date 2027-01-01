package ua.zentix.destruction.law;

import java.util.*;

/** {@link Rooms} behind the judge's door, beside the older form in {@link Joined}. */
public final class RoomsDoor {
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (charge == null || take != null) return Door.lost(t, at, take, charge, kg, g, fine);
        Stand s = Blown.stand(t, at);
        Rooms j = new Rooms(t, s, charge, kg, fine);
        s.blow(j.broken, j.px, j.pz);
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new int[]{s.x[i], s.y[i], s.z[i]});
        return l;
    }
    /** The three houses, old and new beside each other. */
    public static void main(String[] a) {
        for (int turn = 0; turn < 3; turn++) for (Object[] h : Home.OF) for (double kg : new double[]{1, 4, 19}) {
            Town t = (Town) h[1];
            Stand s = Blown.stand(t, Trial.blocks(t));
            long z = System.nanoTime();
            Rooms j = new Rooms(t, s, new int[]{4, 1, 5}, kg, 1);
            s.blow(j.broken, j.px, j.pz);
            double one = (System.nanoTime() - z) / 1e9;
            if (turn == 2) System.out.printf(Locale.ROOT, "%-8s %4.0f kg: lost %d of %d, older form %d; %.2f s of play in %.3f s; heat given %.3f MJ, thrown %.3f, what is missing %.1e of it; %d steps, %d taken again%n", h[0], kg, s.lost(), s.n, Joined.lost(t, Trial.blocks(t), null, new int[]{4, 1, 5}, kg, 0, 1).size(), j.end, one, j.given / 1e6, j.paid / 1e6, (j.given - j.paid - j.after) / j.given, j.steps, j.rounds);
        }
    }
}
