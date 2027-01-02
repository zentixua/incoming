package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** One wall between two rooms, a charge on each side: what of the wall goes. -Dsides=1: what presses its far side holds it. */
final class Beside {
    static Town rooms(Stuff w) { Town t = new Town().box(0, 0, 0, 14, 4, 8, w).box(1, 0, 1, 6, 3, 7, Stuff.AIR).box(8, 0, 1, 13, 3, 7, Stuff.AIR); return t.box(3, 0, 0, 4, 1, 0, Stuff.AIR).box(10, 0, 0, 11, 1, 0, Stuff.AIR); }
    public static void main(String[] a) {
        for (Object[] w : new Object[][]{{"boards", Stuffs.BOARDS}, {"brick", Stuffs.BRICK}, {"stone", Stuffs.MASONRY}}) for (int k = 0; k < 3; k++) {
            Town t = rooms((Stuff) w[1]); List<int[]> at = Trial.blocks(t); int side = k;
            String s = Stream.of(new double[]{1, 0}, new double[]{1, 1}, new double[]{4, 0}, new double[]{4, 4}, new double[]{4, 1}, new double[]{8, 0}, new double[]{8, 8}).map(q -> {
                List<Many.Charge> c = new ArrayList<>(List.of(new Many.Charge(4, 1, 4, q[0], 0))); if (q[1] > 0) c.add(new Many.Charge(10, 1, 4, q[1], 0));
                Many m = new Many(t, Blown.stand(t, at), c, 1); m.sides2 = side; List<Blown.Gone> g = m.work().answer();
                return String.format("%.0f+%.0f: %d of it, %d in all", q[0], q[1], g.stream().filter(p -> p.x() == 7 && p.y() < 4 && p.z() > 0 && p.z() < 8 && !p.fell()).count(), g.size()); }).collect(Collectors.joining("; "));
            System.out.println(w[0] + ", far side " + (k == 0 ? "left out (the frozen law)" : k == 1 ? "where it presses" : "pressing or sucking") + " | the wall of 28: " + s);
        }
    }
}
