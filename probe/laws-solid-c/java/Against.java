package ua.zentix.destruction.law;

import java.lang.management.ManagementFactory;
import java.util.*;

/** The same blocks taken out of the same building: this law and today's {@link Frame}, what each lets go, how long it takes on one thread and how much memory it asks for. */
final class Against {
    static long bytes() { return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes(); }

    static String one(String name, Town t, int[][] at, boolean[] gone, int times) {
        int n = at[0].length, c = 0;
        for (boolean g : gone) if (g) c++;
        int[] sx = new int[c], sy = new int[c], sz = new int[c];
        c = 0;
        for (int i = 0; i < n; i++) if (gone[i]) { sx[c] = at[0][i]; sy[c] = at[1][i]; sz[c++] = at[2][i]; }
        double here = 1e9, there = 1e9, look = 1e9;
        long mine = 0, its = 0;
        int lost = 0, fell = 0, rounds = 0, steps = 0;
        for (int k = 0; k < times; k++) {
            long b = bytes(), from = System.nanoTime();
            Stand s = new Stand(t, at[0], at[1], at[2]);
            long mid = System.nanoTime();
            for (int i = 0; i < n; i++) if (gone[i]) s.here[i] = false;
            s.settle();
            here = Math.min(here, (System.nanoTime() - from) / 1e6);
            look = Math.min(look, (mid - from) / 1e6);
            mine = bytes() - b;
            lost = s.lost() - c;
            rounds = s.rounds;
            b = bytes();
            from = System.nanoTime();
            Frame f = Frame.around(t, sx, sy, sz, c, 48, true);
            for (int i = 0; i < c; i++) f.remove(sx[i], sy[i], sz[i]);
            fell = steps = 0;
            while (steps < 4000) {
                boolean on = f.step(.05);
                for (Frame.Loose l : f.loose) fell += l.nodes().length;
                fell += f.crushed.size();
                f.loose.clear();
                f.crushed.clear();
                if (!on) break;
                steps++;
            }
            there = Math.min(there, (System.nanoTime() - from) / 1e6);
            its = bytes() - b;
        }
        return String.format(Locale.ROOT, "%-52s %6d blocks, %4d taken | this: falls %5d, %6.1f ms (%.1f to look), %3d MB, %d times round | Frame: falls %5d, %7.1f ms, %4d MB, %d steps", name, n, c, lost, here, look, mine >> 20, rounds, fell, there, its >> 20, steps);
    }

    public static void main(String[] a) {
        for (Cases.Case c : Cases.LIST) {
            int[][] at = Run.blocks(c.town());
            boolean[] gone = new boolean[at[0].length];
            Stand s = new Stand(c.town(), at[0], at[1], at[2]);
            if (c.event() instanceof Cases.Take k) {
                for (int[] b : k.boxes()) for (int i = 0; i < gone.length; i++) gone[i] |= at[0][i] >= b[0] && at[1][i] >= b[1] && at[2][i] >= b[2] && at[0][i] <= b[3] && at[1][i] <= b[4] && at[2][i] <= b[5];
            } else if (c.event() instanceof Cases.Charge k) gone = new Blast(s, c.town(), k.kg(), k.x(), k.y(), k.z()).broken;
            else continue;
            boolean any = false;
            for (boolean g : gone) any |= g;
            if (any) System.out.println(one(c.id() + " " + c.name(), c.town(), at, gone, 12));
        }
    }
}
