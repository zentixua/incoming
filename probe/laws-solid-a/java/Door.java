package ua.zentix.destruction.law;

import java.util.*;

/** The one door of the comparison: what is lost of a building. Safe from several threads while nobody changes the static numbers (Knobs does). Each call is a new building with a new proof: mine nested lengths as one box, never one call after another on the ruin. Build: {@code BUILT= ./run.sh Door}; classes in build/, class path as in run.sh. */
public final class Door {
    /**
     * @param take x0 y0 z0 x1 y1 z1 mined away, or null
     * @param charge block of a charge of {@code kg}, or null
     * @param g shaking twice a second along x for 5 s, of the weight, or 0
     * @param fine 1, .5, .25: all that buys only accuracy, of solid and air (the front of laws-one has its rays fixed)
     * @return blocks x y z lost besides those taken
     */
    public static Collection<int[]> lost(Town t, List<int[]> at, int[] take, int[] charge, double kg, double g, double fine) {
        if (charge != null && g != 0) throw new UnsupportedOperationException("a charge while the ground shakes: possible in the law, not in this trial's harness");
        Bear b;
        Set<Integer> mined = new HashSet<>();
        Charge c = null;
        if (charge != null && take != null) {
            // mined first and come to rest as the ruin it is, then the charge: in this trial the charge comes on the same moment
            c = new Charge(t, at, charge, kg, Bear.STEP * fine, take);
            b = c.d;
            for (int i : b.fell) mined.add(i);
        } else if (charge != null) { c = new Charge(t, at, charge, kg, Bear.STEP * fine); b = c.d; }
        else {
            b = new Bear(t, at, Bear.STEP * fine);
            if (take != null) { for (int i = 0; i < b.n; i++) if (in(b, i, take)) mined.add(i); b.mine(take); }
        }
        if (c != null) c.run(60, fine);
        else {
            if (g != 0) while (b.time < 5) { b.shakeX = g * Bear.G * StrictMath.sin(4 * Math.PI * b.time); b.turn(); }
            b.shakeX = 0;
            b.run(.5, 60);
        }
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < b.n; i++) if (!b.here[i] && !mined.contains(i)) l.add(new int[]{b.x[i], b.y[i], b.z[i]});
        return l;
    }
    static boolean in(Bear b, int i, int[] o) { return b.x[i] >= o[0] && b.x[i] <= o[3] && b.y[i] >= o[1] && b.y[i] <= o[4] && b.z[i] >= o[2] && b.z[i] <= o[5]; }

    public static void main(String[] a) {
        Town t = Scenes.home(0);
        List<int[]> at = Look.blocks(t);
        for (int k = 0; k < 2; k++) for (int w = 0; w < 4; w++) {
            long z = System.nanoTime();
            int n = (w == 0 ? lost(t, at, new int[]{0, 0, 0, 16, 3, 5}, null, 0, 0, 1) : w == 1 ? lost(t, at, null, new int[]{4, 1, 5}, 2, 0, 1) : w == 2 ? lost(t, at, null, null, 0, .8, 1) : lost(t, at, new int[]{0, 0, 0, 7, 3, 0}, new int[]{4, 1, 5}, 2, 0, 1)).size();
            System.out.println(new String[]{"mined", "2 kg", "shaken 0.8 g", "mined and 2 kg"}[w] + ": " + n + " of " + at.size() + " in " + (System.nanoTime() - z) / 1000000 + " ms");
        }
    }
}
