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
                if (t >= m.life()) break;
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
                if (t >= m.life()) break;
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
                if (t >= m.life()) break;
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

    /** A town whose streets lie 2 m below its yards, and from x = 80 m a meadow 6 m below it (the 08.12 screens). */
    private static double town(double x, double z) {
        if (x >= 80) return -6;
        return Math.floorMod((long) Math.floor(z), 24) < 6 ? -2 : 0;
    }

    private static GroundDust.Ground ground(GroundDust.Relief relief) {
        double[][] h = new double[GroundDust.SECTORS][GroundDust.BANDS.length];
        for (int k = 0; k < GroundDust.SECTORS; k++)
            for (int b = 0; b < GroundDust.BANDS.length; b++) {
                double phi = 2 * Math.PI * (k + 0.5) / GroundDust.SECTORS, r = GroundDust.BANDS[b];
                h[k][b] = relief.at(r * Math.cos(phi), r * Math.sin(phi));
            }
        return new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0), h, relief);
    }

    /** Whether the ground at x, z is level 6 m around it (wider than the narrow streets and river). */
    private static boolean wide(GroundDust.Relief relief, double x, double z) {
        double v = relief.at(x, z);
        return relief.at(x + 6, z) == v && relief.at(x - 6, z) == v && relief.at(x, z + 6) == v && relief.at(x, z - 6) == v;
    }

    /**
     * The low dust lies on the ground under it wherever it is ({@link LowGround}, {@code hero.glsl} heroGround): over a town and
     * the meadow 6 m below it, a hill's flank falling 0.3 m/m and a bank beside a river 1.5 m below it, a cruise missile, a
     * Shahed-136 and a bunker-buster 10 m down, the wind 1, 2 and 4 m/s carrying it over the lower ground, from 10 s to 2 min:
     * in every column with dust its matter begins on the ground (within 0.5 m: it fills down to the lowest surface around a node),
     * stands no taller over the ground it stands on than its part's own height (over level ground, that ground), nothing is drawn
     * under the grid's floor, and that floor is at or below every surface at least its lattice step wide (the 6 m streets and river while the step is 6 m or less, to a
     * dust 480 m across; the wider ground beside them always). One flat shape
     * with one floor hung over the meadow with its bottom 3.9 m up and its top a level plane (cruise missile, 1 m/s, 10 s).
     */
    @Test
    void lowDustLiesOnTheGroundUnderIt() {
        GroundDust.Relief hill = (x, z) -> Math.hypot(x, z) <= 12 ? 0 : -0.3 * (Math.hypot(x, z) - 12);
        GroundDust.Relief river = (x, z) -> x > 15 && x < 21 ? -1.5 : 0;
        GroundDust.Relief[] reliefs = {HeroSkirtTest::town, hill, river};
        String[] names = {"town over a meadow", "hill", "river bank"};
        int columns = 0;
        for (int r = 0; r < reliefs.length; r++)
            for (double wind : new double[]{1, 2, 4})
                for (WeaponType w : new WeaponType[]{WeaponType.MISSILE, WeaponType.DRONE, WeaponType.BUNKER}) {
                    GroundDust.Relief relief = reliefs[r];
                    CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, wind, 0, 0.1, (int) Stability.D, 0.5);
                    CloudModel m;
                    if (w == WeaponType.BUNKER) {
                        ua.zentix.incoming.warhead.BuriedBlast law = new ua.zentix.incoming.warhead.BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
                        m = CloudModel.buried(BlastSource.buried(-10, 0), air, law, false, ground(relief))
                                .ejecta(law, ua.zentix.incoming.warhead.GroundMaterial.DIRT);
                    } else m = new CloudModel(BlastSource.of(w, false), air, false, 0, ground(relief));
                    for (double t : new double[]{10, 30, 60, 120}) {
                        if (t >= m.life()) break;
                        float[] out = new float[HeroShape.TEXELS * 4];
                        if (!HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
                        double reach = 0, tallest = 0;
                        for (int c : new int[]{20, 52}) {
                            if (!(out[c + 5] > 0)) continue;
                            reach = Math.max(reach, Math.max(Math.abs(out[c]), Math.abs(out[c + 2])) + out[c + 3]);
                            tallest = Math.max(tallest, out[c + 4]);
                        }
                        if (reach == 0) continue;
                        LowGround grid = new LowGround();
                        grid.build((bx, bz) -> relief.at(bx + 0.5, bz + 0.5), -reach, -reach, reach, reach, 0, 0);
                        String what = names[r] + ", " + w + ", wind " + wind + ", " + t + " s";
                        // the grid reads surfaces a lattice step wide or wider: the 6 m streets and river below that step
                        boolean read = LowGround.step(grid.half()) <= 6;
                        for (double x = -reach; x <= reach; x += reach / 24)
                            for (double z = -reach; z <= reach; z += reach / 6) {
                                double g = grid.at(x, z), f = grid.floorAt(x, z), surface = relief.at(x, z), bottom = Double.NaN, top = Double.NaN;
                                if (read) assertTrue(f <= surface + 1e-6, what + ", x " + x + ", z " + z + ": the grid's floor " + f + " over the surface " + surface);
                                for (double y = f - 2; y < Math.max(g, surface) + tallest + 8; y += 0.1) {
                                    if (!(HeroShape.lowSmooth(out, 0, x, y, z, g, f) > 0)) continue;
                                    if (Double.isNaN(bottom)) bottom = y;
                                    top = y;
                                }
                                if (Double.isNaN(bottom)) continue;
                                columns++;
                                assertTrue(bottom >= f - 1e-9, what + ", x " + x + ": dust drawn under the floor");
                                if (wide(relief, x, z) && Math.abs(g - surface) < 0.05) assertTrue(top - surface <= tallest + 0.1, what + ", x " + x
                                        + ": over level ground the dust stands " + (top - surface) + " m, its part " + tallest + " m tall");
                                if (read || wide(relief, x, z)) assertTrue(bottom <= surface + 0.5, what + ", x " + x + ": the dust begins " + (bottom - surface) + " m over the ground");
                                assertTrue(top - g <= tallest + 0.1, what + ", x " + x + ": the dust stands " + (top - g) + " m over its stand, its part " + tallest + " m tall");
                            }
                    }
                }
        assertTrue(columns > 5000, "columns with dust checked: " + columns);
    }
}
