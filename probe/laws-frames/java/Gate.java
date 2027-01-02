package ua.zentix.destruction.law;

import java.util.*;

/** How much of a craft's open face the openings to another land make, by how it lies: 25 m² of gate should be 25 whatever the turn. */
final class Gate {
    public static void main(String[] a) {
        Random r = new Random(5);
        double least = 1e9, most = 0, sum = 0;
        int n = 300;
        for (int i = 0; i < n; i++) {
            Stance p = new Stance(new double[]{7.5, 4, 5.5}, new double[]{r.nextDouble(), r.nextDouble(), r.nextDouble()}).turn(360 * r.nextDouble(), r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
            Town sky = new Town(); sky.ground = Stuff.AIR;
            Land h = new Land("hangar", Whole.hangar(true), new int[]{0, -1, 0, 14, 7, 10}, p, true), s = new Land("sky", sky, new int[]{-13, -13, -13, 13, 13, 13}, Stance.still(), false);
            Grids g = new Grids(new Space(h, s), 101325, 1.225, new double[3]);
            double area = 0;
            for (int l = 0; l < g.air.k; l++) if (g.crosses(l)) area += g.air.area[l];
            least = Math.min(least, area); most = Math.max(most, area); sum += area;
        }
        System.out.printf(Locale.ROOT, "a gate of 25 m2, %d turns: openings of %.2f m2 in the mean, %.2f to %.2f%n", n, sum / n, least, most);
    }
}
