package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Volume CPU cost: one volume shape rebuild ({@link HeroShape#write}: the model's emission and its moments)
 * by weapon and age, and a 150-strike raid's rebuilds at once. Prints the times and holds a rebuild under 1 ms. Wall time:
 * runs only on demand ({@code VOL_COST=1}), never on CI's shared runners (a stalled runner failed the bound on #856).
 */
class VolCostProbe {
    @Test
    void shapeRebuildCost() {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("VOL_COST") != null, "wall-time probe: VOL_COST=1");
        float[] w = {0.8f, 0.75f, 0.7f}, out = new float[HeroShape.TEXELS * 4];
        WeaponType[] weapons = {WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE};
        CloudModel[] raid = new CloudModel[150];
        for (int i = 0; i < raid.length; i++)
            raid[i] = new CloudModel(BlastSource.of(weapons[i % 3], false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
        // warm up the JIT
        for (int r = 0; r < 20; r++) for (CloudModel m : raid) HeroShape.write(m, 1 + r, w, w, w, 1, true, HeroShape.SKIRT_FINE, out, 0);
        double worst = 0;
        for (double t : new double[]{1, 2, 5, 10, 20, 40, 60, 120, 240}) {
            long[] by = new long[3];
            int[] n = new int[3];
            long from = System.nanoTime();
            for (int rep = 0; rep < 5; rep++) {
                for (int i = 0; i < raid.length; i++) {
                    long a = System.nanoTime();
                    HeroShape.write(raid[i], t, w, w, w, 1, true, HeroShape.SKIRT_FINE, out, 0);
                    by[i % 3] += System.nanoTime() - a;
                    n[i % 3]++;
                }
            }
            double all = (System.nanoTime() - from) * 1e-6 / 5;
            for (int k = 0; k < 3; k++) worst = Math.max(worst, by[k] * 1e-6 / n[k]);
            System.out.printf(Locale.ROOT, "vol cost t=%5.0f s: Shahed-136 %.3f ms, Grad %.3f ms, missile %.3f ms per rebuild; 150 clouds %.2f ms%n", t,
                    by[0] * 1e-6 / n[0], by[1] * 1e-6 / n[1], by[2] * 1e-6 / n[2], all);
        }
        // the per-frame selection's model reads for every cloud (FarBlasts.heroes): size, place, glow
        for (double t : new double[]{5, 30, 90}) {
            long from = System.nanoTime();
            double sink = 0;
            for (int rep = 0; rep < 20; rep++)
                for (CloudModel m : raid) sink += HeroShape.capRadius(m, t) + m.driftX(t) + m.driftZ(t) + m.height(t) + m.kelvin(t) + m.capMatterShare(t);
            System.out.printf(Locale.ROOT, "vol select t=%3.0f s: 150 clouds %.3f ms (%s)%n", t, (System.nanoTime() - from) * 1e-6 / 20, sink > 0);
        }
        assertTrue(worst < 1.0, "rebuild " + worst + " ms");
    }
}
