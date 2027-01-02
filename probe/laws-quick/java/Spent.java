package ua.zentix.destruction.law;
import java.lang.reflect.*;
import java.util.*;
/** Where the steps of the air go in one house: how many by the moment of play, when the last block went, how large the box is. */
final class Spent {
    static Object get(Object o, String f) { try { Field q = o.getClass().getDeclaredField(f); q.setAccessible(true); return q.get(o); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
    public static void main(String[] a) {
        for (int h = 0; h < 3; h++) for (double kg : new double[]{1, 4, 19}) for (int[] c : new int[][]{{4, 1, 5}, {12, 0, 3}, {2, 5, 7}}) {
            Town t = (Town) Home.OF[h][1];
            long z0 = System.nanoTime();
            Blown b = Blown.begin(t, Houses.BLOCKS.get(t), c[0], c[1], c[2], kg);
            long z1 = System.nanoTime();
            Air air = (Air) get(b, "air");
            StringBuilder s = new StringBuilder();
            double[] at = {.005, .01, .02, .04, .08, .12, .2, .3, .5, 1, 2, 4};
            boolean over = false;
            for (double w : at) { if (over) break; over = b.on(w); s.append(String.format(Locale.ROOT, " %.3f:%d", b.now(), air.steps)); }
            long z2 = System.nanoTime();
            long play = ((Integer) get(b, "step"));
            String rooms = air.rooms();
            int lost = b.answer().size();
            long z3 = System.nanoTime();
            System.out.printf(Locale.ROOT, "%-7s %2.0f kg %s: box %dx%dx%d=%d, swept %d; begin %.0f ms, on %.0f ms, answer %.0f ms; steps of play %d, air by moment%s; last went %.3f; lost %d; %s%n", Home.OF[h][0], kg, Arrays.toString(c), air.nx, air.ny, air.nz, air.nx * air.ny * air.nz, air.nx * air.nz * ((int) get(air, "last") - (int) get(air, "first")), (z1 - z0) / 1e6, (z2 - z1) / 1e6, (z3 - z2) / 1e6, play, s, b.lastWent, lost, rooms);
        }
    }
}
