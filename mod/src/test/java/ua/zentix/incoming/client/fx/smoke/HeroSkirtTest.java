package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

/**
 * The drawn skirt ({@link HeroShape#write}, texels 5 and 6: base centre, radius, height) stands where the model's crushed
 * dust rests. A raid frame from camera 1a showed a flat grey disc around the TV tower's top: a Shahed-136 on the top, its
 * skirt dust fallen to the street 100 m below ({@code GroundDustTest.crushedMaterialAtAnEdgeStartsAtTheImpactBeforeFalling}),
 * drawn as a disc of that dust's width at the impact's height.
 */
class HeroSkirtTest {
    private static final float[] W = {0.6f, 0.55f, 0.5f};
    private static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);

    /** Impact on a top of radius {@code top} m, the ground {@code drop} m below everywhere else; bare soil. */
    private static GroundDust.Ground tower(double top, double drop) {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (double[] row : h) for (int b = 0; b < row.length; b++) row[b] = GroundDust.BANDS[b] < top ? 0 : -drop;
        return new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h,
                (x, z) -> Math.hypot(x, z) < top ? 0 : -drop);
    }

    /** Skirt clumps at t: x, y (centre, relative to the blast base), z, σh, σv, dust. */
    private static List<double[]> skirt(CloudModel m, double t) {
        List<double[]> out = new ArrayList<>();
        m.blobs(t, new CloudModel.Blobs() {
            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {}

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                if (dust > 0) out.add(new double[]{x, y, z, sh, sv, dust});
            }
        });
        return out;
    }

    private static float[] write(CloudModel m, double t) {
        float[] out = new float[HeroShape.TEXELS * 4];
        assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, out, 0), "drawn at " + t + " s");
        return out;
    }

    /** Shahed-136 on a 1 m ledge over a street 15 m down, and on a 3 m tower top 100 m up: the skirt stands on the ground it fell to. */
    @Test
    void fallenSkirtStandsOnTheStreetNotAtTheImpact() {
        for (double[] c : new double[][]{{1, 15}, {3, 100}}) {
            CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), AIR, false, 0, tower(c[0], c[1]));
            String where = "top " + c[0] + " m, drop " + c[1] + " m";
            boolean landed = false;
            for (double t : new double[]{2, 10, 30, 60, 120}) {
                if (t >= m.life) break;
                List<double[]> clumps = skirt(m, t);
                if (clumps.isEmpty()) continue;
                float[] out = write(m, t);
                double base = out[5 * 4 + 1], height = out[6 * 4];
                double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
                for (double[] b : clumps) {
                    low = Math.min(low, b[1] - 0.8 * b[4]);
                    high = Math.max(high, b[1]);
                }
                assertEquals(low, base, 1e-3, where + ", " + t + " s: the skirt's base is the lowest surface its dust rests on");
                assertTrue(base + height >= high - 1e-3, where + ", " + t + " s: drawn up to its highest clump " + high + " (top " + (base + height) + ")");
                if (low <= -c[1] + 1) {
                    landed = true;
                    assertTrue(base <= -c[1] + 1, where + ", " + t + " s: stands on the ground, base " + base);
                }
            }
            assertTrue(landed, where + ": the dust reaches the ground within its life");
        }
    }

    /** On level ground the skirt is what it was: base on the ground, height from its clumps' second moment over it. */
    @Test
    void levelGroundSkirtIsUnchanged() {
        GroundDust.Ground flat = new GroundDust.Ground(GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), GroundDust.Ground.filled(1),
                GroundDust.Ground.filled(0), (x, z) -> 0);
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR, false, 0, flat);
            for (double t : new double[]{1, 5, 20, 60}) {
                if (t >= m.life) break;
                List<double[]> clumps = skirt(m, t);
                if (clumps.isEmpty()) continue;
                double e = 0, h2 = 0;
                for (double[] b : clumps) {
                    e += b[5];
                    h2 += b[5] * (b[1] * b[1] + b[4] * b[4]);
                }
                float[] out = write(m, t);
                assertEquals(0, out[5 * 4 + 1], 1e-4, w + ", " + t + " s: base on the ground");
                assertEquals(Math.max(0.5, Math.sqrt(h2 / e / HeroShape.SKIRT_Y2)), out[6 * 4], 1e-3 * out[6 * 4], w + ", " + t + " s: height");
            }
        }
    }
}
