package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.DustGround;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sixth review round, second scope: the blast's surroundings ({@code S2C.Blast.around}). Where the client has neither chunks nor map
 * tiles, the relief the dust runs over is the nearest measured column ({@link DustGround#nearest}): one column's height stands for a
 * whole sector (45°) and band (the log midpoints: 4.2-8.5 m, 8.5-17, 17-34, past 34 m). These probes put the same ground under the
 * same blast twice, once with the true relief (what a client with the chunks reads) and once with the measured columns alone, and
 * compare the layer's billows as {@code GroundDustTest.postsDoNotHoldTheLayer} does (2 m along, {@code DROP} up).
 */
class DustGroundRev6ProbeTest {
    static final double Y = 64;
    static final double PX = 0.5, PZ = 0.5;

    /** The cells a server reads over {@code truth} (absolute top height of the column at block x, z; hard where above Y). */
    static short[] cells(Truth truth) {
        short[] c = new short[DustGround.SECTORS * DustGround.BANDS.length];
        net.minecraft.world.phys.Vec3 pos = new net.minecraft.world.phys.Vec3(PX, Y, PZ);
        for (int k = 0; k < DustGround.SECTORS; k++)
            for (int b = 0; b < DustGround.BANDS.length; b++) {
                int x = DustGround.x(pos, k, b), z = DustGround.z(pos, k, b);
                int top = truth.at(x, z);
                c[k * DustGround.BANDS.length + b] = DustGround.pack(top, top > Y ? DustGround.HARD : DustGround.LOOSE);
            }
        return c;
    }

    interface Truth {
        int at(int x, int z);
    }

    static double[] compare(Truth truth, CloudModel.Air air) {
        short[] cells = cells(truth);
        double[] tiles = new double[cells.length];
        java.util.Arrays.fill(tiles, Double.NaN);
        GroundDust.Relief seen = (dx, dz) -> truth.at((int) Math.floor(PX + dx), (int) Math.floor(PZ + dz));
        GroundDust.Relief none = (dx, dz) -> Double.NaN;
        BlastSource s = BlastSource.of(WeaponType.MISSILE, false);
        GroundDust a = new CloudModel(s, air, false, 0, GroundDust.Ground.read(cells, tiles, Y, seen, null)).ground();
        GroundDust b = new CloudModel(s, air, false, 0, GroundDust.Ground.read(cells, tiles, Y, none, cells)).ground();
        GroundDust c = new CloudModel(s, air, false, 0, GroundDust.Ground.read(cells, tiles, Y, none, null)).ground();
        double worstAlong = 0, worstUp = 0, oldAlong = 0, oldUp = 0;
        for (double t = 0.3; t <= 60; t += 0.5) {
            List<double[]> la = layer(a, t), lb = layer(b, t), lc = layer(c, t);
            for (int i = 0; i < Math.min(la.size(), lb.size()); i++) {
                worstAlong = Math.max(worstAlong, Math.hypot(la.get(i)[0] - lb.get(i)[0], la.get(i)[2] - lb.get(i)[2]));
                worstUp = Math.max(worstUp, Math.abs((la.get(i)[1] - 0.8 * la.get(i)[4]) - (lb.get(i)[1] - 0.8 * lb.get(i)[4])));
            }
            for (int i = 0; i < Math.min(la.size(), lc.size()); i++) {
                oldAlong = Math.max(oldAlong, Math.hypot(la.get(i)[0] - lc.get(i)[0], la.get(i)[2] - lc.get(i)[2]));
                oldUp = Math.max(oldUp, Math.abs((la.get(i)[1] - 0.8 * la.get(i)[4]) - (lc.get(i)[1] - 0.8 * lc.get(i)[4])));
            }
        }
        return new double[]{worstAlong, worstUp, oldAlong, oldUp};
    }

    private static List<double[]> layer(GroundDust g, double t) {
        List<double[]> out = new ArrayList<>();
        g.probe(t, (x, y, z, sh, sv, d, m, src) -> out.add(new double[]{x, y, z, sh, sv, d, m, src}));
        return out;
    }

    /**
     * A field with one post (a fence post, a lamp) standing on a sampled column, 6 m away at 22.5°: the client with its chunks lets the
     * layer pass the post; the measured columns alone raise the whole sector band (45°, 4.2-8.5 m) to the post's top.
     */
    @Test
    void aPostOnASampledColumnIsNotAWall() {
        net.minecraft.world.phys.Vec3 pos = new net.minecraft.world.phys.Vec3(PX, Y, PZ);
        int px = DustGround.x(pos, 0, 1), pz = DustGround.z(pos, 0, 1);
        Truth post = (x, z) -> x == px && z == pz ? (int) Y + 3 : (int) Y;
        CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);
        double[] r = compare(post, air);
        System.out.printf(Locale.ROOT, "post on a sampled column, wind 4 m/s toward it: billows off the chunk-read layer by %.1f m along, %.1f m up"
                + " (unknown relief, the old fallback: %.1f m, %.1f m)%n", r[0], r[1], r[2], r[3]);
        assertTrue(r[0] <= 2 && r[1] <= GroundDust.DROP, "a post holds the measured layer");
    }

    /**
     * A town street beyond the client's view: houses 10 m wide and 8 m high in rows along x, streets 8 m wide; the blast in the middle
     * of a street. The measured columns alone against the relief the client reads with its chunks.
     */
    @Test
    void aStreetHitBeyondViewKeepsItsStreets() {
        Truth town = (x, z) -> Math.floorMod(z + 4, 18) >= 8 && Math.floorMod(x, 14) < 10 ? (int) Y + 8 : (int) Y;
        for (double wind : new double[]{1, 4}) {
            CloudModel.Air air = new CloudModel.Air(CloudModel.N_STANDARD, wind, 0, 0.1, (int) Stability.D, 0.5);
            double[] r = compare(town, air);
            System.out.printf(Locale.ROOT, "street hit, wind %.0f m/s along the street: billows off the chunk-read layer by %.1f m along, %.1f m up"
                    + " (unknown relief, the old fallback: %.1f m, %.1f m)%n", wind, r[0], r[1], r[2], r[3]);
        }
    }
}
