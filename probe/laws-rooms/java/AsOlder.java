package ua.zentix.destruction.law;
import java.util.*;
/** The one call of both forms, side by side: blocks, and the moments of what falls. */
final class AsOlder {
    public static void main(String[] a) {
        for (Object[] h : Home.OF) for (double kg : new double[]{1, 4, 19}) {
            Town t = (Town) h[1];
            List<Rooms.Gone> n = Rooms.burst(t, Trial.blocks(t), 4, 1, 5, kg);
            List<Blown.Gone> o = Blown.burst(t, Trial.blocks(t), 4, 1, 5, kg);
            System.out.printf(Locale.ROOT, "%-8s %2.0f kg: new %d gone, %d fell, half by %.3f s, last %.3f; older %d, %d, %.3f, %.3f%n", h[0], kg, n.size(), n.stream().filter(Rooms.Gone::fell).count(), n.get(n.size() / 2).when(), n.getLast().when(), o.size(), o.stream().filter(Blown.Gone::fell).count(), o.get(o.size() / 2).when(), o.getLast().when());
        }
    }
}
