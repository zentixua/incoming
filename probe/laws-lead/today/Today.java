package ua.zentix.destruction.law;

import java.util.*;

/** Today's law behind the same door: what holds is the mod's own {@link Frame}; what a charge breaks is road C's stand-in for front and gas (its walls by the mod's own {@link Break}), so that the two differ in the solid alone. */
public final class Today {
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (g > 0) throw new UnsupportedOperationException("no shaking in it");
        int[][] c = Run.columns(at);
        Stand s = new Stand(t, c[0], c[1], c[2]);
        boolean[] gone = new boolean[s.n], taken = new boolean[s.n];
        if (take != null) for (int i = 0; i < s.n; i++) if (s.x[i] >= take[0] && s.y[i] >= take[1] && s.z[i] >= take[2] && s.x[i] <= take[3] && s.y[i] <= take[4] && s.z[i] <= take[5]) gone[i] = taken[i] = true;
        if (charge != null) gone = new Blast(s, t, kg, charge[0], charge[1], charge[2]).broken;
        int n = 0;
        for (boolean b : gone) if (b) n++;
        int[] x = new int[n], y = new int[n], z = new int[n];
        n = 0;
        Set<Long> lost = new HashSet<>();
        for (int i = 0; i < s.n; i++) if (gone[i]) { x[n] = s.x[i]; y[n] = s.y[i]; z[n++] = s.z[i]; if (!taken[i]) lost.add(Town.key(s.x[i], s.y[i], s.z[i])); }
        if (n > 0) {
            Frame f = Frame.around(t, x, y, z, n, 48, true);
            for (int i = 0; i < n; i++) f.remove(x[i], y[i], z[i]);
            for (int k = 0; k < 4000; k++) {
                boolean on = f.step(.05);
                for (Frame.Loose l : f.loose) for (int i : l.nodes()) lost.add(Town.key(f.x[i], f.y[i], f.z[i]));
                for (int i : f.crushed) lost.add(Town.key(f.x[i], f.y[i], f.z[i]));
                f.loose.clear();
                f.crushed.clear();
                if (!on) break;
            }
        }
        return lost.stream().map(k -> new int[]{(int) (k >> 40) - 4096, (int) (k >> 20 & 0xFFFFF) - 4096, (int) (k & 0xFFFFF) - 4096}).toList();
    }
}
