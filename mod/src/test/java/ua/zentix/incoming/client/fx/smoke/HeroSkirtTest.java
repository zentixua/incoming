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

    /** The base the rule gives for these clumps: the lowest surface under a tenth of their dust, the burst's ground at most (hob 0). */
    private static double base(List<double[]> clumps) {
        List<double[]> by = new ArrayList<>(clumps);
        by.sort((a, b) -> Double.compare(a[1] - 0.8 * a[4], b[1] - 0.8 * b[4]));
        double w = 0, below = 0;
        for (double[] b : by) w += b[5];
        for (double[] b : by) {
            below += b[5];
            if (below >= HeroShape.LOW_SHARE * w) return Math.min(b[1] - 0.8 * b[4], 0);
        }
        return 0;
    }

    /**
     * Shahed-136 on a 1 m ledge over a street 15 m down, and on a 3 m tower top 100 m up: the skirt sinks with the dust that
     * falls, stands on the ground once it has landed, and is drawn up to its highest clump.
     */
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
                double base = out[5 * 4 + 1], height = out[6 * 4], high = -Double.MAX_VALUE;
                for (double[] b : clumps) high = Math.max(high, b[1]);
                assertEquals(base(clumps), base, 1e-3 * c[1], where + ", " + t + " s: base under a tenth of the dust");
                assertTrue(base + height >= high - 1e-3, where + ", " + t + " s: drawn up to its highest clump " + high + " (top " + (base + height) + ")");
                if (base <= -0.9 * c[1]) landed = true;
            }
            assertTrue(landed, where + ": the skirt stands on the ground once its dust has landed");
        }
    }

    /** Low dust clumps of both parts at t: [0] skirt, [1] wave layer; each x, y, z, σh, σv, dust. */
    private static List<List<double[]>> low(CloudModel m, double t) {
        List<List<double[]>> out = List.of(new ArrayList<>(), new ArrayList<>());
        m.blobs(t, new CloudModel.Blobs() {
            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {}

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                if (dust > 0) out.get(0).add(new double[]{x, y, z, sh, sv, dust});
            }

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                if (dust > 0) out.get(1).add(new double[]{x, y, z, sh, sv, dust});
            }
        });
        return out;
    }

    /**
     * Relief is not layer thickness (review of #873: the lowest clump's surface as base turned a meadow's wave layer with one
     * 48 m cell in a 6 m ditch, 2 % of its dust, into a dome 14 m tall at 0.07 of its density). On that meadow both parts stay
     * on it (base within 0.5 m) at no less than 0.7 of the density they have there by the burst's own ground; on a roof of
     * radius 14 m over a street 10 m down, the dust that fell takes both parts down to the street.
     */
    @Test
    void reliefIsNotLayerThickness() {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        h[0][4] = -6;
        double ang = Math.PI / GroundDust.SECTORS, cx = 48 * Math.cos(ang), cz = 48 * Math.sin(ang);
        GroundDust.Ground ditch = new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h,
                (x, z) -> Math.hypot(x - cx, z - cz) < 5 ? -6 : 0);
        int[] texel = {5, 13};
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR, false, 0, ditch);
            for (double t : new double[]{1, 3, 10, 30}) {
                if (t >= m.life) break;
                List<List<double[]>> parts = low(m, t);
                float[] out = write(m, t);
                for (int p = 0; p < 2; p++) {
                    if (parts.get(p).isEmpty()) continue;
                    double e = 0, h2 = 0;
                    for (double[] b : parts.get(p)) {
                        double over = Math.max(b[1], 0);
                        e += b[5];
                        h2 += b[5] * (over * over + b[4] * b[4]);
                    }
                    double own = Math.max(0.5, Math.sqrt(h2 / e / HeroShape.SKIRT_Y2)), drawn = out[(texel[p] + 1) * 4];
                    String what = w + ", " + t + " s, " + (p == 0 ? "skirt" : "wave layer");
                    assertTrue(out[texel[p] * 4 + 1] >= -0.5, what + ": base " + out[texel[p] * 4 + 1] + " m, on the meadow");
                    assertTrue(own / drawn >= 0.7, what + ": density " + own / drawn + " of the meadow's (height " + drawn + " for " + own + ")");
                }
            }
            CloudModel roof = new CloudModel(BlastSource.of(w, false), AIR, false, 0, tower(14, 10));
            float[] out = write(roof, 30);
            for (int p = 0; p < 2; p++)
                assertTrue(out[texel[p] * 4 + 1] <= -9.5, w + ", 30 s, roof over a street: " + (p == 0 ? "skirt" : "wave layer") + " base "
                        + out[texel[p] * 4 + 1] + " m, on the street");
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

    /**
     * Bank strikes with the river between or beyond the surroundings' cells (wind toward it, 4 m/s): a low part whose dust
     * rests on the river ends at its surface (texel 12.z skirt, 12.w ground dust; the box with it), never under it: the
     * composite lays matter behind a water surface as seen through it, a brown mass in the river (review of #873, the cells'
     * water missed a 14 m river between the 24 m and 48 m cells and one past 48 m: dust 12-40 m under the surface).
     */
    @Test
    void lowDustRestingOnARiverEndsAtItsSurface() {
        CloudModel.Air wind = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);
        for (double[] river : new double[][]{{28, 42, -1.5}, {50, 1e9, -2}}) {
            GroundDust.Ground g = new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0),
                    GroundDust.Ground.filled(0), (x, z) -> x > river[0] && x < river[1] ? river[2] : 0,
                    (x, z) -> x > river[0] && x < river[1] ? 1 : 0);
            CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), wind, false, 0, g);
            int onRiver = 0;
            for (double t : new double[]{2, 5, 10, 20, 30, 45, 60}) {
                if (t >= m.life) break;
                float[] out = write(m, t);
                for (int k = 0; k < 2; k++) {
                    int c = (k == 0 ? 5 : 13) * 4;
                    if (!(out[c + 5] > 0) || Math.abs(out[c + 1] - river[2]) > HeroShape.WATER_TOL) continue;
                    onRiver++;
                    String what = "river from " + river[0] + " m, " + t + " s, " + (k == 0 ? "skirt" : "ground dust");
                    assertEquals(out[c + 1], out[12 * 4 + 2 + k], 1e-4, what + ": ends at the river it rests on");
                }
                float[] column = out.clone();
                column[6 * 4 + 1] = column[14 * 4 + 1] = 0;
                HeroShape.bounds(column, 0);
                assertTrue(out[10 * 4 + 1] >= Math.min(column[10 * 4 + 1], river[2]) - 1e-3,
                        "river from " + river[0] + " m, " + t + " s: box bottom " + out[10 * 4 + 1] + " under the river at " + river[2]);
            }
            assertTrue(onRiver > 0, "river from " + river[0] + " m: no low part rests on it, the case is not exercised");
        }
    }

    /**
     * Water the dust does not rest on never cuts: a hilltop burst whose ground falls 0.3 m/m beyond 12 m, with a farm channel
     * 6 m out 0.1 m below the top, draws its low parts as the same hill without the channel (the burst's cells' water took the
     * whole mirror off once the dust had drained below it: a flat floor in the air over the flanks). Dry level ground keeps
     * the mirror whole.
     */
    @Test
    void waterTheDustDoesNotRestOnNeverCuts() {
        CloudModel.Air wind = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (double[] row : h) for (int b = 0; b < row.length; b++) row[b] = GroundDust.BANDS[b] <= 12 ? 0 : -0.3 * (GroundDust.BANDS[b] - 12);
        GroundDust.Relief hill = (x, z) -> {
            double r = Math.hypot(x, z);
            return r <= 12 ? 0 : -0.3 * (r - 12);
        };
        double[][] land = GroundDust.Ground.filled(1);
        land[3][1] = 0;
        double[][] channel = h.clone();
        channel[3] = h[3].clone();
        channel[3][1] = -0.1;
        GroundDust.Relief wet = (x, z) -> Math.abs(Math.hypot(x, z) - 6) < 0.5 ? 1 : 0;
        CloudModel a = new CloudModel(BlastSource.of(WeaponType.DRONE, false), wind, false, 0,
                new GroundDust.Ground(land, GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), channel, hill, wet));
        CloudModel b = new CloudModel(BlastSource.of(WeaponType.DRONE, false), wind, false, 0,
                new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h, hill));
        for (double t : new double[]{2, 20, 60}) {
            if (t >= a.life) break;
            float[] wa = write(a, t), dry = write(b, t);
            assertEquals(dry[10 * 4 + 1], wa[10 * 4 + 1], 1e-3 * Math.abs(dry[10 * 4 + 1]) + 1e-3, t + " s: box bottom with the channel");
        }
        GroundDust.Ground level = new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0),
                GroundDust.Ground.filled(0), (x, z) -> 0, (x, z) -> 0);
        float[] out = write(new CloudModel(BlastSource.of(WeaponType.DRONE, false), AIR, false, 0, level), 5);
        assertEquals(HeroShape.NO_WATER, out[12 * 4 + 2], 1e-3, "no water under the skirt");
        assertEquals(HeroShape.NO_WATER, out[12 * 4 + 3], 1e-3, "no water under the ground dust");
        assertTrue(out[10 * 4 + 1] <= out[5 * 4 + 1] - out[6 * 4] + 1e-3, "the mirror keeps its depth on dry ground");
    }
}
