package ua.zentix.destruction.law;

import java.util.*;

/** Where the time of one house goes when a great charge stands outside: kg, distance. And when its blocks are lost. */
final class Split {
    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        for (int k = 1; k + 1 < a.length; k += 2) for (Object[] o : Home.OF) {
            double kg = Double.parseDouble(a[k]);
            int far = Integer.parseInt(a[k + 1]);
            Town t = (Town) o[1];
            List<int[]> at = Trial.blocks(t);
            long z = System.nanoTime();
            new Quick(t, at, .8);
            double rest = (System.nanoTime() - z) / 1e9;
            z = System.nanoTime();
            House h = new House(t, at, new int[]{-far, 1, 5}, kg, .8);
            double made = (System.nanoTime() - z) / 1e9;
            z = System.nanoTime();
            h.run(12, 1);
            double ran = (System.nanoTime() - z) / 1e9, most = 0;
            for (double p : h.peak) most = Math.max(most, p);
            System.out.printf(Locale.ROOT, "%-7s %6.0f kg at %3d m: %3d of %d lost; rest state %.2f s, with front and air %.2f, run %.2f s (air %.2f solid %.2f) for %.2f s of play, last loss %.3f s, front came by %.3f; %d steps of %.3f ms, %.0f us each; peak %.0f kPa, calm at %.3f%n", o[0], kg, far, h.d.fell.size(), at.size(), rest, made, ran, h.nsAir / 1e9, h.nsSolid / 1e9, h.end, h.d.last, h.last, h.d.steps, h.d.dt * 1e3, h.nsSolid / 1e3 / h.d.steps, most / 1e3, h.calmAt);
        }
    }
}
