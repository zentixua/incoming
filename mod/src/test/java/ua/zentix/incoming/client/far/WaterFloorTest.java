package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Grad rocket into a pond seen from 30 m away and 14 m up (sandbox {@code raid 12 15 1 rocket water}, 2-8 s): the spray's matter
 * rows reached under the water by their Gaussians' reach, and the composite, which splits a volume at a see-through surface by its
 * bounds' length in front (hero_list.glsl {@code heroBoxesTo}), laid that share of the spray behind the water: a pale box of
 * tinted spray whose top edge was the pond's far shore. A burst's matter lies over the water ({@link SmokeGrid.Source#floor}).
 */
class WaterFloorTest {
    static final double WATER_Y = 62;
    static final double[] EYE = {0, WATER_Y + 14, 30};

    static SmokeGrid.Source onWater(double floor) {
        return new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public double floor() { return floor; }
        };
    }

    /** The strike's two rows at age t with bounds ending at floor: per row its bounds (eye-relative min, max). */
    static float[][] rows(double t, double floor) {
        CloudModel m = WaterSmudgeTest.model(WeaponType.ROCKET);
        WaterBlast w = WaterSmudgeTest.water(WeaponType.ROCKET, m);
        MatterRows.Capture e = WaterSmudgeTest.emit(m, w, t, 0, WATER_Y, 0, 7);
        MatterRows.Capture c = new MatterRows.Capture(onWater(floor));
        c.begin();
        for (int i = 0; i < e.n; i++) {
            double[] q = e.c;
            int o = i * 12;
            // the captured capsule again, through the sink's own path (σ as sh = sv; colour sums back to albedo)
            double s = q[o + 6], ext = q[o + 7];
            c.segment(q[o], q[o + 1], q[o + 2], q[o + 3], q[o + 4], q[o + 5], s, s, 0, 0, ext / SmokeGrid.DROP_K, 1, 1, 1, 300, 0);
        }
        double[] bins = new double[10 * 12];
        MatterRows.bin(c, 10, bins, 0);
        float[][] out = new float[2][];
        for (int r = 0; r < 2; r++) {
            float[] row = new float[HeroShape.TEXELS * 4];
            MatterRows.writeRow(row, 0, bins, r * 5, 5, new Vec3(EYE[0], EYE[1], EYE[2]), c.source.floor());
            out[r] = new float[] {row[40], row[41], row[42], row[44], row[45], row[46], row[31]};
        }
        return out;
    }

    /**
     * Largest share of the rows' bounds behind the water surface on rays from the eye that meet the water inside them: the share
     * heroBoxesTo gives the composite to lay behind the surface.
     */
    static double behind(float[][] rows) {
        double worst = 0;
        for (double x = -30; x <= 30; x += 0.5)
            for (double z = -30; z <= 25; z += 0.5) {
                double dx = x - EYE[0], dy = WATER_Y - EYE[1], dz = z - EYE[2];
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double[] d = {dx / len, dy / len, dz / len};
                double front = 0, all = 0;
                for (float[] b : rows) {
                    if (!(b[6] > 0)) continue;
                    double a = 0, e = Double.MAX_VALUE;
                    for (int k = 0; k < 3; k++) {
                        double t0 = b[k] / d[k], t1 = b[k + 3] / d[k];
                        a = Math.max(a, Math.min(t0, t1));
                        e = Math.min(e, Math.max(t0, t1));
                    }
                    if (e <= a) continue;
                    all += e - a;
                    front += Math.max(Math.min(e, len) - a, 0);
                }
                if (all > 0) worst = Math.max(worst, 1 - front / all);
            }
        return worst;
    }

    @Test
    void sprayLiesOverTheWater() {
        StringBuilder log = new StringBuilder();
        for (double t : new double[] {1, 2, 3, 4, 6, 8, 13}) {
            float[][] cut = rows(t, WATER_Y), open = rows(t, Double.NEGATIVE_INFINITY);
            double was = behind(open), now = behind(cut);
            log.append(String.format(Locale.ROOT, "%.0f s: behind the water %.2f -> %.4f; ", t, was, now));
            for (float[] b : cut) if (b[6] > 0) assertTrue(b[1] + EYE[1] >= WATER_Y - 1e-3, "row bounds under the water at " + t + " s");
            assertTrue(now < 1e-3, log.toString());
        }
        System.out.println("WaterFloorTest " + log);
    }
}
