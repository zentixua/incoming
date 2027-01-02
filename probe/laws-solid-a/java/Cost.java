package ua.zentix.destruction.law;
import java.util.*;
/** What one charge costs, alone on a thread: house 0 to 2, place, kg ... */
final class Cost {
    public static void main(String[] a) {
        int h = Integer.parseInt(a[0]);
        Town t = Scenes.home(h);
        List<int[]> at = Look.blocks(t);
        for (int warm = 0; warm < 2; warm++) for (int p = 0; p < 12; p++) for (int k = 1; k < a.length; k++) {
            long z = System.nanoTime();
            Charge c = new Charge(t, at, Judge.AT[p], Double.parseDouble(a[k]), Bear.STEP);
            long made = System.nanoTime() - z;
            c.run(12, 1);
            int cracked = 0; for (int e = 0; e < c.d.m; e++) if (c.d.on[e] && !c.d.whole[e]) cracked++;
            if (warm == 1) System.out.printf(Locale.ROOT, "%s kg at %s: lost %d; made %.0f ms, solid %.0f, rest %.0f; %.2f s of play, %d steps in %d parts, %d joints, %d cracked at the end%n", a[k], Arrays.toString(Judge.AT[p]), c.d.fell.size(), made / 1e6, c.nsSolid / 1e6, (c.nsAll - c.nsSolid) / 1e6, c.end, c.d.steps, c.d.parted, c.d.m, cracked);
        }
    }
}
