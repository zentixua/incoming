package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** One door for whoever compares the roads. Safe from several threads: each call makes its own building. */
public final class Door {
    private Door() {}

    /**
     * @param t      the blocks; solid and not among {@code at}: ground
     * @param at     the building's blocks, x y z each
     * @param take   a box x0 y0 z0 x1 y1 z1 mined away, or null
     * @param charge the block of a charge of {@code kg} TNT, or null
     * @param g      share of g the ground shakes with along x, there and back, or 0; taken as a push that stays as long as it likes, so neither how often nor how long it shakes counts
     * @param fine   changes nothing: the law has no number that buys only accuracy
     * @return the blocks lost besides those taken
     */
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        int[][] c = Run.columns(at);
        Stand s = new Stand(t, c[0], c[1], c[2]);
        boolean[] taken = new boolean[s.n];
        if (take != null) {
            for (int i = 0; i < s.n; i++) if (s.x[i] >= take[0] && s.y[i] >= take[1] && s.z[i] >= take[2] && s.x[i] <= take[3] && s.y[i] <= take[4] && s.z[i] <= take[5]) {
                taken[i] = true;
                s.here[i] = false;
            }
            s.settle();
        }
        if (charge != null) {
            // the charge acts on what the taking has left
            Blast b = new Blast(s, (x, y, z) -> { int i = s.at(x, y, z); return i >= 0 && !s.here[i] ? Stuff.AIR : t.at(x, y, z); }, kg, charge[0], charge[1], charge[2]);
            for (int i = 0; i < s.n; i++) if (!s.here[i]) b.broken[i] = false;
            s.blow(b.broken, b.px, b.pz);
        }
        if (g > 0) s.shake(g, 0);
        List<int[]> lost = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i] && !taken[i]) lost.add(new int[]{s.x[i], s.y[i], s.z[i]});
        return lost;
    }

    /** Building of {@link Charges}, charge x y z kg: prints what is lost. */
    public static void main(String[] a) {
        Town t = Charges.OF.get(a[0]);
        List<int[]> at = new ArrayList<>();
        int[][] c = Run.blocks(t);
        for (int i = 0; i < c[0].length; i++) at.add(new int[]{c[0][i], c[1][i], c[2][i]});
        long from = System.nanoTime();
        Collection<int[]> l = lost(t, at, null, Arrays.stream(a, 1, 4).mapToInt(Integer::parseInt).toArray(), Double.parseDouble(a[4]), 0, 1);
        System.out.printf("%d of %d lost, %.1f ms cold%n", l.size(), at.size(), (System.nanoTime() - from) / 1e6);
    }
}
