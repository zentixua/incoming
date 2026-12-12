package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Matter rows: a source's clumps binned into capsules keep its extinction, place and spread (moments), a bent plume's
 * capsules follow its axis, a capsule's peak holds its extinction, the volume parts take what the slot leaves, and a raid of
 * sources past the rows shares them instead of dropping any.
 */
class MatterRowsTest {
    static final float W = 0.6f;

    static SmokeGrid.Source source(double share) {
        return new SmokeGrid.Source() {
            @Override public boolean emit(double seconds, SmokeGrid.Sink out) { return true; }
            @Override public double heroShare() { return share; }
        };
    }

    /** A bent plume: 20 segments rising and bending downwind (x), σ growing with path, soot 0.002 kg per metre. */
    static MatterRows.Capture plume(MatterRows.Capture c) {
        c.begin();
        for (int i = 0; i < 20; i++) {
            double s0 = i * 6, s1 = (i + 1) * 6;
            double ax = s0, ay = 20 * Math.sqrt(s0 / 6 + 1), bx = s1, by = 20 * Math.sqrt(s1 / 6 + 1);
            double hx = 0.5 * (bx - ax), hy = 0.5 * (by - ay), len = 2 * Math.hypot(hx, hy), sigma = 1 + 0.05 * (s0 + s1);
            c.segment(ax + hx, ay + hy, 0, hx, hy, 0, sigma, sigma, 0.002 * len, 0, 0, W, W, W, 300, 1);
        }
        return c;
    }

    @Test
    void binsKeepTheMatterAndItsPlace() {
        MatterRows.Capture c = plume(new MatterRows.Capture(source(0)));
        double e = 0, mx = 0, my = 0;
        for (int i = 0; i < c.n; i++) { e += c.c[i * 12 + 7]; mx += c.c[i * 12 + 7] * c.c[i * 12]; my += c.c[i * 12 + 7] * c.c[i * 12 + 1]; }
        double[] bins = new double[10 * 12];
        MatterRows.bin(c, 10, bins, 0);
        double be = 0, bx = 0, by = 0;
        for (int b = 0; b < 10; b++) { be += bins[b * 12 + 7]; bx += bins[b * 12 + 7] * bins[b * 12]; by += bins[b * 12 + 7] * bins[b * 12 + 1]; }
        assertEquals(e, be, 1e-9 * e, "extinction");
        assertEquals(mx / e, bx / be, 1e-6, "centre x");
        assertEquals(my / e, by / be, 1e-6, "centre y");
        // each capsule lies on the plume's axis: its centre within its own σ of the axis at its x
        for (int b = 0; b < 10; b++) {
            double x = bins[b * 12], y = bins[b * 12 + 1], axisY = 20 * Math.sqrt(x / 6 + 1);
            assertTrue(Math.abs(y - axisY) < bins[b * 12 + 6] + 1, String.format(Locale.ROOT, "capsule %d at %.1f %.1f, axis %.1f", b, x, y, axisY));
            // the half-axis runs along the plume (mostly downwind here), not across it
            double ax = bins[b * 12 + 3], ay = bins[b * 12 + 4];
            assertTrue(Math.hypot(ax, ay) > 2, "capsule " + b + " half-axis " + Math.hypot(ax, ay));
        }
    }

    @Test
    void peakHoldsTheExtinction() {
        // integrate the shader's capsule density on a grid: ∫ peak·exp(−d²/2σ²) = extinction
        MatterRows.Capture c = new MatterRows.Capture(source(0));
        c.begin();
        c.segment(0, 0, 0, 4, 1, 0, 2, 2, 0.01, 0, 0, W, W, W, 300, 0);
        double[] bins = new double[12];
        MatterRows.bin(c, 1, bins, 0);
        float[] row = new float[HeroShape.TEXELS * 4];
        MatterRows.writeRow(row, 0, bins, 0, 1, Vec3.ZERO, c.source.floor());
        double sx = row[0], sy = row[1], sz = row[2], s = row[3], ax = row[4], ay = row[5], az = row[6], peak = row[7];
        double sum = 0, h = 0.25;
        for (double x = -16; x <= 16; x += h)
            for (double y = -12; y <= 12; y += h)
                for (double z = -10; z <= 10; z += h) {
                    double qx = x - sx, qy = y - sy, qz = z - sz, l2 = ax * ax + ay * ay + az * az;
                    double t = Math.clamp((qx * ax + qy * ay + qz * az) / l2, -1, 1);
                    double dx = qx - ax * t, dy = qy - ay * t, dz = qz - az * t;
                    sum += peak * Math.exp(-(dx * dx + dy * dy + dz * dz) / (2 * s * s)) * h * h * h;
                }
        assertEquals(bins[7], sum, 0.02 * bins[7], "integral of the capsule");
        assertEquals(1, row[43], 0, "kind 1");
    }

    @Test
    void volumePartsTakeWhatTheSlotLeaves() {
        MatterRows.Capture c = new MatterRows.Capture(source(0.75));
        c.begin();
        c.hero(true);
        c.blob(0, 0, 0, 2, 2, 0.01, 0, 0, W, W, W, 300, 0);
        c.hero(false);
        c.blob(10, 0, 0, 2, 2, 0.01, 0, 0, W, W, W, 300, 0);
        assertEquals(2, c.n);
        assertEquals(0.25, c.c[7] / c.c[12 + 7], 1e-9);
        MatterRows.Capture whole = new MatterRows.Capture(source(1));
        whole.begin();
        whole.hero(true);
        whole.blob(0, 0, 0, 2, 2, 0.01, 0, 0, W, W, W, 300, 0);
        assertEquals(0, whole.n, "a whole slot draws its parts");
    }

    @Test
    void sourcesPastTheRowsShareThem() {
        float[] table = new float[256 * HeroShape.TEXELS * 4];
        int sources = 300;
        for (int i = 0; i < sources; i++) {
            SmokeGrid.Sink s = MatterRows.sink(source(0), 7);
            s.blob(i * 30, 10, 400, 3, 3, 0.01, 0.0, 0, W, W, W, 300, 0);
        }
        int rows = MatterRows.write(Vec3.ZERO, table, 0, 0, 100);
        assertTrue(rows <= 100, "rows " + rows);
        // every source keeps matter: the full ones their two rows' bins (a one-clump source's ten pieces), the rest one each
        int full = (MatterRows.capsules - MatterRows.shared) / (MatterRows.ROWS_PER_SOURCE * MatterRows.PER_ROW);
        assertEquals(sources, full + MatterRows.shared, "every source keeps a capsule: " + MatterRows.describe());
        MatterRows.reset();
    }
}
