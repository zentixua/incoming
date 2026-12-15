package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The world bricks ({@link Bricks}, smoke-options section 2): levels by the puff's own size, ancestors to the top, each
 * brick's list, and a CPU mirror of {@code splat.csh} (gather, restriction from children) holding every puff's extinction at
 * every level of the pyramid.
 */
class BricksTest {
    static float[] puffs(double[]... rows) {
        float[] p = new float[rows.length * PuffLedger.STRIDE];
        for (int i = 0; i < rows.length; i++) {
            double[] r = rows[i];
            int o = i * PuffLedger.STRIDE;
            p[o + PuffLedger.X] = (float) r[0];
            p[o + PuffLedger.Y] = (float) r[1];
            p[o + PuffLedger.Z] = (float) r[2];
            p[o + PuffLedger.SH] = (float) r[3];
            p[o + PuffLedger.SV] = (float) r[4];
            p[o + PuffLedger.FINE] = (float) r[5];
        }
        return p;
    }

    @Test
    void levelFollowsTheMattersOwnSize() {
        assertEquals(0, Bricks.levelOf(0.6, 0.6, 0));
        assertEquals(2, Bricks.levelOf(4, 4, 0));
        assertEquals(3, Bricks.levelOf(8, 9, 0));
        // a flat ground ring: horizontal cell 8 sigma_v (vertical cell a sixteenth of it, half its sigma_v)
        assertEquals(4 | 16, Bricks.levelOf(40, 1.2, 0));
        // twice as wide as tall stays cubic (a flat column would take more vertical cells than it saves)
        assertEquals(2, Bricks.levelOf(8, 4, 0));
        assertEquals(Bricks.TOP, Bricks.levelOf(1e5, 1e5, 0));
    }

    @Test
    void everyBrickHasItsAncestorsToTheTop() {
        Bricks.Set s = Bricks.build(puffs(new double[] {100, 70, -40, 1.5, 1.5, 10}, new double[] {130, 90, -20, 12, 10, 50}), 2);
        Map<String, Integer> at = new HashMap<>();
        int[] b = s.bricks();
        for (int i = 0; i < s.count(); i++) at.put(b[i * 8] + "," + b[i * 8 + 1] + "," + b[i * 8 + 2] + "," + b[i * 8 + 3], i);
        for (int i = 0; i < s.count(); i++) {
            int l = b[i * 8 + 3] & 15;
            if (l == Bricks.TOP) continue;
            String parent = Math.floorDiv(b[i * 8], 2) + "," + Math.floorDiv(b[i * 8 + 1], 2) + "," + Math.floorDiv(b[i * 8 + 2], 2) + "," + (b[i * 8 + 3] + 1);
            assertTrue(at.containsKey(parent), "parent of " + i);
        }
        // slots ordered by level
        for (int i = 1; i < s.count(); i++) assertTrue((b[i * 8 + 3] & 15) >= (b[(i - 1) * 8 + 3] & 15));
    }

    /**
     * Each brick's finest level under it (drift .w, the march's leaf test): a brick with none finer is a leaf, and the march
     * answers every place in it without a new search, so a finer brick anywhere inside must lower it.
     */
    @Test
    void finestLevelUnderEachBrickMarksItsLeaves() {
        Bricks.Set s = Bricks.build(puffs(new double[] {100, 70, -40, 0.6, 0.6, 10}, new double[] {130, 90, -20, 12, 10, 50},
                new double[] {-60, 20, 15, 3, 3, 20}), 3);
        int[] b = s.bricks();
        int[] finest = new int[s.count()];
        Map<String, Integer> at = new HashMap<>();
        for (int i = 0; i < s.count(); i++) {
            at.put(b[i * 8] + "," + b[i * 8 + 1] + "," + b[i * 8 + 2] + "," + b[i * 8 + 3], i);
            finest[i] = b[i * 8 + 3] & 15;
        }
        for (int i = 0; i < s.count(); i++) {
            int x = b[i * 8], y = b[i * 8 + 1], z = b[i * 8 + 2], ls = b[i * 8 + 3], l = ls & 15;
            for (int k = l + 1; k <= Bricks.TOP; k++) {
                x = Math.floorDiv(x, 2);
                y = Math.floorDiv(y, 2);
                z = Math.floorDiv(z, 2);
                int a = at.get(x + "," + y + "," + z + "," + (k | (ls & 16)));
                finest[a] = Math.min(finest[a], l);
            }
        }
        boolean leaf = false, inner = false;
        for (int i = 0; i < s.count(); i++) {
            assertEquals(finest[i], s.drift()[i * Bricks.BF + 3], 0f, "brick " + i);
            if (finest[i] == (b[i * 8 + 3] & 15)) leaf = true;
            else inner = true;
        }
        assertTrue(leaf && inner);
    }

    @Test
    void everyBrickIsFoundWithinTheGpusProbeLimit() {
        // a raid's worth of small puffs on a regular grid (correlated keys, the weak hash's worst case)
        int n = 600;
        double[][] rows = new double[n][];
        for (int i = 0; i < n; i++) rows[i] = new double[] {(i % 25) * 16.0, 64 + (i / 25 % 4) * 8.0, (i / 100) * 16.0, 1.2, 1.2, 1};
        Bricks.Set s = Bricks.build(puffs(rows), n);
        int[] k = s.keys(), b = s.bricks();
        int cap = s.capacity();
        for (int i = 0; i < s.count(); i++) {
            int h = Bricks.hash(b[i * 8], b[i * 8 + 1], b[i * 8 + 2], b[i * 8 + 3]) & (cap - 1), run = 0;
            while (!(k[h * 4] == b[i * 8] && k[h * 4 + 1] == b[i * 8 + 1] && k[h * 4 + 2] == b[i * 8 + 2] && k[h * 4 + 3] == b[i * 8 + 3])) {
                h = (h + 1) & (cap - 1);
                run++;
            }
            assertTrue(run < Bricks.PROBE_LIMIT, "brick " + i + " found after " + run + " probes");
        }
    }

    @Test
    void splatHoldsEveryPuffsExtinctionAtEveryLevel() {
        double[][] rows = {{100, 70, -40, 1.5, 1.5, 10}, {103, 72, -38, 3, 2.5, 20}, {130, 90, -20, 12, 10, 50}, {90, 66, -30, 30, 2, 40}};
        Bricks.Set s = Bricks.build(puffs(rows), rows.length);
        float[][] atlas = splat(s, puffs(rows));
        double total = 0;
        for (double[] r : rows) total += r[5];
        // per level, the mass of the bricks' interiors of each shape adds to the matter of that shape (puffs 0-2 cubic, 3 flat)
        double cubic = rows[0][5] + rows[1][5] + rows[2][5], flat = rows[3][5];
        for (int l = 0; l <= Bricks.TOP; l++) {
            double[] m = new double[2];
            boolean[] any = new boolean[2];
            for (int i = 0; i < s.count(); i++) {
                int ls = s.bricks()[i * 8 + 3];
                if ((ls & 15) != l) continue;
                int shape = ls >> 4;
                any[shape] = true;
                double c = Bricks.cell(l), vol = c * c * c / (shape == 1 ? Bricks.FLAT : 1);
                for (int z = 1; z <= 8; z++)
                    for (int y = 1; y <= 8; y++)
                        for (int x = 1; x <= 8; x++) m[shape] += atlas[i][((z * 10 + y) * 10 + x)] * vol;
            }
            // a level from the coarsest puff's own up holds all of its shape
            if (l >= 4 && any[0]) assertEquals(cubic, m[0], cubic * 0.01, "cubic level " + l);
            if (l >= 3 && any[1]) assertEquals(flat, m[1], flat * 0.01, "flat level " + l);
        }
        assertTrue(total > 0);
    }

    /**
     * Built for an eye, a puff keeps no bricks finer than the march reads at its nearest point ({@link Bricks#viewLevel}): a
     * far strike costs a few bricks, every level the march can read there holds the same matter as the full build, and a
     * near eye changes nothing.
     */
    @Test
    void farMatterKeepsOnlyTheLevelsTheMarchReads() {
        // a young strike's small clumps (a wide flat ring sits on a coarse level of its own and gains nothing)
        double[][] rows = {{100, 70, -40, 0.6, 0.6, 10}, {103, 72, -38, 1.5, 1.5, 20}, {110, 80, -30, 4, 3, 50}, {96, 68, -44, 0.8, 0.7, 5}};
        float[] p = puffs(rows);
        Bricks.Set full = Bricks.build(p, rows.length);
        // 2 km at the march's half-resolution footprint of a 70 degree view on 1600 rows (1.5 mrad): a 3 m footprint
        Bricks.View far = new Bricks.View(2100, 70, -40, 0.0015);
        Bricks.Set seen = Bricks.build(p, rows.length, far);
        assertTrue(seen.count() < full.count(), seen.count() + " bricks of " + full.count());
        int from = Bricks.TOP;
        for (double[] r : rows) from = Math.min(from, Bricks.viewLevel(far, r[0], r[1], r[2], Bricks.REACH * Math.max(r[3], r[4])));
        assertTrue(from >= 1, "level " + from);
        double[] a = levelMass(full, splat(full, p)), b = levelMass(seen, splat(seen, p));
        for (int l = from; l <= Bricks.TOP; l++) assertEquals(a[l], b[l], Math.max(a[l], 1e-9) * 1e-4, "level " + l);
        for (int i = 0; i < seen.count(); i++) assertTrue((seen.bricks()[i * 8 + 3] & 15) >= from, "brick " + i);
        Bricks.Set near = Bricks.build(p, rows.length, new Bricks.View(100, 70, -40, 0.0015));
        assertEquals(full.count(), near.count());
        assertArrayEquals(full.bricks(), near.bricks());
    }

    /**
     * Over the atlas a raid's far matter goes coarse first: a near puff keeps its own level while thousands of far ones
     * coarsen (a global bias made a raid's near smoke as coarse as its far smoke), and starting the search from the last
     * build's bias finds the same set.
     */
    @Test
    void overTheAtlasFarMatterCoarsensFirst() {
        int n = 4001;
        double[][] rows = new double[n][];
        rows[0] = new double[] {110, 70, -40, 1, 1, 10};
        for (int i = 1; i < n; i++) rows[i] = new double[] {1000 + (i % 40) * 20.0, 70 + (i / 40 % 4) * 10.0, -500 + (i / 160) * 40.0, 1, 1, 1};
        float[] p = puffs(rows);
        Bricks.View eye = new Bricks.View(100, 70, -40, 0.0015);
        Bricks.Set s = Bricks.build(p, n, eye);
        assertTrue(s.bias() > 0, "over the atlas");
        assertTrue(s.count() <= Bricks.MAX);
        assertEquals(Bricks.levelOf(1, 1, 0), s.level()[0], "near puff");
        for (int i = 1; i < n; i++) assertTrue((s.level()[i] & 15) > (Bricks.levelOf(1, 1, 0) & 15), "far puff " + i);
        for (int from : new int[] {0, s.bias() - 1, s.bias() + 1, Bricks.TOP}) {
            Bricks.Set again = Bricks.build(p, n, eye, from);
            assertEquals(s.bias(), again.bias(), "from " + from);
            assertArrayEquals(s.bricks(), again.bricks(), "from " + from);
        }
    }

    static double[] levelMass(Bricks.Set s, float[][] atlas) {
        double[] m = new double[Bricks.TOP + 1];
        for (int i = 0; i < s.count(); i++) {
            int ls = s.bricks()[i * 8 + 3], l = ls & 15;
            double c = Bricks.cell(l), vol = c * c * c / ((ls >> 4) == 1 ? Bricks.FLAT : 1);
            for (int z = 1; z <= 8; z++)
                for (int y = 1; y <= 8; y++)
                    for (int x = 1; x <= 8; x++) m[l] += atlas[i][((z * 10 + y) * 10 + x)] * vol;
        }
        return m;
    }

    /** CPU mirror of splat.csh: dust extinction only. */
    static float[][] splat(Bricks.Set s, float[] p) {
        int n = s.count();
        float[][] atlas = new float[n][1000];
        int[] b = s.bricks();
        Map<String, Integer> at = new HashMap<>();
        for (int i = 0; i < n; i++) at.put(b[i * 8] + "," + b[i * 8 + 1] + "," + b[i * 8 + 2] + "," + b[i * 8 + 3], i);
        for (int i = 0; i < n; i++) {
            int ls = b[i * 8 + 3], l = ls & 15, shape = ls >> 4;
            double ch = Bricks.cell(l), cv = shape == 1 ? ch / Bricks.FLAT : ch;
            for (int tz = 0; tz < 10; tz++)
                for (int ty = 0; ty < 10; ty++)
                    for (int tx = 0; tx < 10; tx++) {
                        int gx = b[i * 8] * 8 + tx - 1, gy = b[i * 8 + 1] * 8 + ty - 1, gz = b[i * 8 + 2] * 8 + tz - 1;
                        double v = 0;
                        Integer child = l > 0 ? at.get((gx >> 2) + "," + (gy >> 2) + "," + (gz >> 2) + "," + ((l - 1) | shape << 4)) : null;
                        if (child != null) {
                            for (int c = 0; c < 8; c++) {
                                int fx = 2 * gx - (gx >> 2) * 8 + 1 + (c & 1), fy = 2 * gy - (gy >> 2) * 8 + 1 + (c >> 1 & 1), fz = 2 * gz - (gz >> 2) * 8 + 1 + (c >> 2 & 1);
                                v += atlas[child][(fz * 10 + fy) * 10 + fx];
                            }
                            v /= 8;
                        } else {
                            double x0 = gx * ch, y0 = gy * cv, z0 = gz * ch;
                            for (int k = 0; k < b[i * 8 + 5]; k++) {
                                int j = s.list()[b[i * 8 + 4] + k], o = j * PuffLedger.STRIDE;
                                double px = p[o] - s.ox(), py = p[o + 1] - s.oy(), pz = p[o + 2] - s.oz();
                                double sh = p[o + PuffLedger.SH], sv = p[o + PuffLedger.SV];
                                v += p[o + PuffLedger.FINE] * share(x0, x0 + ch, px, sh) * share(y0, y0 + cv, py, sv) * share(z0, z0 + ch, pz, sh) / (ch * cv * ch);
                            }
                        }
                        atlas[i][(tz * 10 + ty) * 10 + tx] = (float) v;
                    }
        }
        return atlas;
    }

    static double share(double a, double b, double c, double s) {
        return 0.5 * (ProbeMath.erf((b - c) / (Math.sqrt(2) * s)) - ProbeMath.erf((a - c) / (Math.sqrt(2) * s)));
    }

    /**
     * A strike's cap layers join into one cap instance (the young cloud's cap kernel draws its cap whole): the matter of
     * each kind is kept, its centre is the layers' extinction-weighted mean and its sigmas the layers' second moments; other
     * puffs and other strikes' caps are untouched.
     */
    @Test
    void capLayersJoinKeepingMatterAndMoments() {
        int n = 4;
        float[] p = new float[n * PuffLedger.STRIDE];
        // strike 0: two cap layers 20 m apart, one cloud clump; strike 1: one cap layer
        float[][] rows = {{0, 100, 0, 10, 5, 1, 2, 0, PuffLedger.CAP, 0}, {20, 100, 0, 10, 5, 1, 2, 0, PuffLedger.CAP, 0},
                {0, 50, 0, 4, 4, 1, 0, 0, PuffLedger.CLOUD, 0}, {500, 80, 0, 8, 4, 0, 3, 0, PuffLedger.CAP, 1}};
        for (int i = 0; i < n; i++) {
            int o = i * PuffLedger.STRIDE;
            p[o + PuffLedger.X] = rows[i][0];
            p[o + PuffLedger.Y] = rows[i][1];
            p[o + PuffLedger.Z] = rows[i][2];
            p[o + PuffLedger.SH] = rows[i][3];
            p[o + PuffLedger.SV] = rows[i][4];
            p[o + PuffLedger.SOOT] = rows[i][5];
            p[o + PuffLedger.FINE] = rows[i][6];
            p[o + PuffLedger.COARSE] = rows[i][7];
            p[o + PuffLedger.KIND] = rows[i][8];
            p[o + PuffLedger.HEAVY] = rows[i][9];
        }
        float[] j = Bricks.joinCaps(p, n);
        assertEquals(3 * PuffLedger.STRIDE, j.length);
        // the clump first, as it was
        assertEquals(PuffLedger.CLOUD, j[PuffLedger.KIND]);
        assertEquals(50, j[PuffLedger.Y]);
        int o = PuffLedger.STRIDE;
        assertEquals(PuffLedger.CAP, j[o + PuffLedger.KIND]);
        assertEquals(0, j[o + PuffLedger.HEAVY]);
        assertEquals(10, j[o + PuffLedger.X], 1e-4);
        assertEquals(2, j[o + PuffLedger.SOOT], 1e-5);
        assertEquals(4, j[o + PuffLedger.FINE], 1e-5);
        // sigma_h^2 = 10^2 + (spread in x: 10^2 + spread in z: 0) / 2
        assertEquals(Math.sqrt(100 + 50), j[o + PuffLedger.SH], 1e-3);
        assertEquals(5, j[o + PuffLedger.SV], 1e-4);
        o = 2 * PuffLedger.STRIDE;
        assertEquals(1, j[o + PuffLedger.HEAVY]);
        assertEquals(500, j[o + PuffLedger.X], 1e-3);
        assertEquals(3, j[o + PuffLedger.FINE], 1e-5);
        assertEquals(8, j[o + PuffLedger.SH], 1e-4);
    }

    @Test
    void withoutCapsOnlyTheCountedRowsAreDrawn() {
        // the worker's array has room for plume rows past the count: zero-sized puffs there splatted to NaN (a black box
        // where a plume stood once a strike drew no cap layers)
        float[] p = new float[5 * PuffLedger.STRIDE];
        for (int i = 0; i < 2; i++) {
            int o = i * PuffLedger.STRIDE;
            p[o + PuffLedger.SH] = 4;
            p[o + PuffLedger.SV] = 2;
            p[o + PuffLedger.FINE] = 10;
            p[o + PuffLedger.KIND] = PuffLedger.FLOW;
        }
        float[] j = Bricks.joinCaps(p, 2);
        assertEquals(2 * PuffLedger.STRIDE, j.length);
        for (int o = 0; o < j.length; o += PuffLedger.STRIDE) assertTrue(j[o + PuffLedger.SH] > 0);
    }

    /**
     * The march's brick search starting at the level the last search found (march.fsh famRead) answers what the climb from
     * the read level answers: the finest level at or over the read level holding a brick at the place.
     */
    @Test
    void searchFromTheCachedLevelFindsWhatTheClimbFinds() {
        java.util.Random rnd = new java.util.Random(5);
        int n = 80;
        double[][] rows = new double[n][];
        for (int i = 0; i < n; i++) {
            double sg = Math.exp(rnd.nextDouble() * Math.log(60)) + 0.5;
            rows[i] = new double[] {rnd.nextGaussian() * 80, 60 + rnd.nextDouble() * 150, rnd.nextGaussian() * 80, sg, sg * (0.6 + rnd.nextDouble()), 1};
        }
        Bricks.Set s = Bricks.build(puffs(rows), n);
        int[] b = s.bricks();
        java.util.Map<java.util.List<Integer>, Integer> at = new java.util.HashMap<>();
        for (int i = 0; i < s.count(); i++) at.put(java.util.List.of(b[i * Bricks.BI], b[i * Bricks.BI + 1], b[i * Bricks.BI + 2], b[i * Bricks.BI + 3]), i);
        float[] meta = s.drift();
        for (int t = 0; t < 20000; t++) {
            double x = rnd.nextGaussian() * 120 - s.ox(), y = 60 + rnd.nextDouble() * 220 - s.oy(), z = rnd.nextGaussian() * 120 - s.oz();
            int shape = rnd.nextInt(2), r = rnd.nextInt(5), cached = rnd.nextInt(Bricks.TOP + 2);
            int climb = Bricks.TOP + 1;
            for (int l = r; l <= Bricks.TOP; l++)
                if (find(at, x, y, z, l, shape) >= 0) {
                    climb = l;
                    break;
                }
            int l0 = cached > r && cached <= Bricks.TOP ? cached : r, k = Bricks.TOP + 1;
            int s0 = find(at, x, y, z, l0, shape);
            if (s0 >= 0) {
                k = l0;
                boolean leaf = meta[s0 * Bricks.BF + 3] > l0 - 0.5;
                for (int l = l0 - 1; l >= r && !leaf; l--) {
                    int q = find(at, x, y, z, l, shape);
                    if (q < 0) break;
                    k = l;
                    leaf = meta[q * Bricks.BF + 3] > l - 0.5;
                }
            } else {
                for (int l = l0 + 1; l <= Bricks.TOP; l++)
                    if (find(at, x, y, z, l, shape) >= 0) {
                        k = l;
                        break;
                    }
            }
            assertEquals(climb, k, "at " + x + " " + y + " " + z + " read " + r + " cached " + cached + " shape " + shape);
        }
    }

    private static int find(java.util.Map<java.util.List<Integer>, Integer> at, double x, double y, double z, int l, int shape) {
        double h = Bricks.cell(l) * Bricks.N, v = shape == 1 ? h / Bricks.FLAT : h;
        Integer i = at.get(java.util.List.of((int) Math.floor(x / h), (int) Math.floor(y / v), (int) Math.floor(z / h), l | shape << 4));
        return i == null ? -1 : i;
    }
}
