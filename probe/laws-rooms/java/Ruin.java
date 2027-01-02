package ua.zentix.destruction.law;
import java.util.*;
/** The second charge in the ruin the first has left, at the same place, and a third: how long it takes beside the first, by the law's air and by the older. Arg: kg. */
final class Ruin {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]);
        for (int turn = 0; turn < 3; turn++) for (Object[] h : Home.OF) for (boolean older : new boolean[]{false, true}) {
            Town t = (Town) h[1];
            StringBuilder s = new StringBuilder();
            for (int k = 1; k <= 3; k++) {
                List<int[]> at = Trial.blocks(t);
                long z = System.nanoTime();
                List<Blown.Gone> g = older ? Older.burst(t, at, 4, 1, 5, kg) : Blown.burst(t, at, 4, 1, 5, kg);
                s.append(String.format(Locale.ROOT, "  %d of %d in %.2f s", g.size(), at.size(), (System.nanoTime() - z) / 1e9));
                Set<Long> gone = new HashSet<>();
                for (Blown.Gone q : g) gone.add(Town.key(q.x(), q.y(), q.z()));
                Town u = new Town();
                for (int[] p : at) if (!gone.contains(Town.key(p[0], p[1], p[2]))) u.set(p[0], p[1], p[2], t.at(p[0], p[1], p[2]));
                t = u;
            }
            if (turn == 2) System.out.println(h[0] + ", " + kg + " kg three times, " + (older ? "older air:" : "the law's air:") + s);
        }
    }
}
