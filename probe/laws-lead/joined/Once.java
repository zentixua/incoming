package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** The one call, as a game would ask it: three houses, what goes when, and that it is the same as the judge's door gives. */
final class Once {
    public static void main(String[] a) {
        for (Object[] h : Home.OF) for (double kg : new double[]{1, 4, 19}) {
            Town t = (Town) h[1];
            List<int[]> at = Trial.blocks(t);
            List<Blown.Gone> g = Blown.burst(t, at, 4, 1, 5, kg);
            Set<List<Integer>> x = g.stream().map(q -> List.of(q.x(), q.y(), q.z())).collect(Collectors.toSet()), y = Joined.lost(t, at, null, new int[]{4, 1, 5}, kg, 0, 1).stream().map(q -> List.of(q[0], q[1], q[2])).collect(Collectors.toSet());
            System.out.printf(Locale.ROOT, "%-8s %2.0f kg: %d gone, %d of them fell; the first after %.3f s, half by %.3f, the last at %.3f; %s%n", h[0], kg, g.size(), g.stream().filter(Blown.Gone::fell).count(), g.getFirst().when(), g.get(g.size() / 2).when(), g.getLast().when(), x.equals(y) ? "as by the door" : "NOT AS BY THE DOOR");
        }
    }
}
