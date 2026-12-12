package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Strike smoke without the volume (its programs failed, the GPU watch turned it off, its first seconds before it is ready): the
 * sources' matter-row capsules are drawn as smoke ribbons ({@link MatterRows#ribbons}), holding the capsules' matter and seen
 * through their centre about as deep as the capsule; the ribbons hand back to the volume by a crossfade, and their count stays
 * bounded in a raid. Before, nothing drew a strike's cloud then.
 */
class VolumeFallbackTest {
    static final float W = 0.6f;

    @AfterEach
    void reset() {
        MatterRows.fallback = 0;
        MatterRows.reset();
        SmokeRibbons.reset();
    }

    /** Frame ribbons: eye-relative ends, σ, centre depth, share. */
    private static final class Record implements SmokeRibbons.Out {
        final List<double[]> ribbons = new ArrayList<>();

        @Override
        public void veil(SmokeRibbons.Veil veil, int light) {}

        @Override
        public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
            ribbons.add(new double[]{a.x, a.y, a.z, a.sigma, a.tau, a.share, b.x, b.y, b.z, b.sigma, b.tau, b.share});
            joint[0] = Float.NaN;
            return true;
        }
    }

    /** A young dust ball 120 m ahead (σ 6 m, centre depth about 1.4): point clumps around a centre, dust only. */
    private static SmokeGrid.Sink ball(long frame, double kg) {
        SmokeGrid.Sink s = MatterRows.sink(MatterRowsTest.source(0), frame);
        for (int i = 0; i < 24; i++) {
            double a = i * 2.4, r = 3 * Math.sqrt(i / 24.0);
            s.blob(r * Math.cos(a), 20 + 0.5 * r * Math.sin(a), 120 + r * Math.sin(a), 6, 6, 0, kg / 24, 0, W, W, W, 300, 0);
        }
        return s;
    }

    private static double matter(List<double[]> ribbons) {
        // a piece's matter: its centre depth across (linear between its ends) × √(2π)σ over its length
        double sum = 0;
        for (double[] r : ribbons) {
            double len = Math.sqrt(sq(r[6] - r[0]) + sq(r[7] - r[1]) + sq(r[8] - r[2]));
            sum += 0.5 * (r[4] * r[3] + r[10] * r[9]) * Math.sqrt(2 * Math.PI) * len;
        }
        return sum;
    }

    @Test
    void withoutTheVolumeACloudIsRibbonsHoldingItsMatter() {
        FarView view = LayerScreen.view(new Vec3(0, 20, 0), new Vector3f(0, 0, 1));
        long frame = 1;
        double kg = 4;
        ball(frame, kg);
        double law = SmokeGrid.dustK(W, W, W) * kg;
        MatterRows.fallback = 1;
        LayerScreen.Screen screen = new LayerScreen.Screen(view);
        Record record = new Record();
        MatterRows.ribbons(view, record, frame);
        SmokeRibbons.resetBudget();
        SmokeRibbons.flush();
        assertTrue(record.ribbons.size() > 0, "the cloud is drawn without the volume");
        double held = matter(record.ribbons);
        System.out.printf(Locale.ROOT, "fallback ribbons %d, matter %.3f of %.3f m²%n", record.ribbons.size(), held, law);
        assertEquals(law, held, 0.1 * law, "the ribbons hold the cloud's matter");
        // seen through its centre about as deep as the matter rows' law (the capsules' Gaussian depth across)
        ball(++frame, kg);
        MatterRows.ribbons(view, screen, frame);
        SmokeRibbons.resetBudget();
        SmokeRibbons.flush();
        double[] bins = new double[10 * 12];
        MatterRows.Capture one = MatterRows.sink(MatterRowsTest.source(0), 99);
        for (int i = 0; i < 24; i++) {
            double a = i * 2.4, r = 3 * Math.sqrt(i / 24.0);
            one.blob(r * Math.cos(a), 20 + 0.5 * r * Math.sin(a), 120 + r * Math.sin(a), 6, 6, 0, kg / 24, 0, W, W, W, 300, 0);
        }
        MatterRows.bin(one, 1, bins, 0);
        double sigma = bins[6], centreTau = law / (2 * Math.PI * sigma * sigma);
        double drawn = 1 - screen.transmittance(0, 0), expected = 1 - Math.exp(-centreTau);
        System.out.printf(Locale.ROOT, "centre opacity %.3f, capsule law %.3f (τ %.2f)%n", drawn, expected, centreTau);
        assertEquals(expected, drawn, 0.15, "seen through its centre as deep as its law");
    }

    @Test
    void withTheVolumeTheRibbonsDrawNothing() {
        FarView view = LayerScreen.view(new Vec3(0, 20, 0), new Vector3f(0, 0, 1));
        ball(3, 4);
        MatterRows.fallback = 0;
        Record record = new Record();
        MatterRows.ribbons(view, record, 3);
        SmokeRibbons.resetBudget();
        SmokeRibbons.flush();
        assertEquals(0, record.ribbons.size(), "the volume draws the matter rows");
        // a stale capture frame draws nothing either
        MatterRows.fallback = 1;
        MatterRows.ribbons(view, record, 4);
        SmokeRibbons.flush();
        assertEquals(0, record.ribbons.size(), "no sources sunk this frame");
    }

    /** The volume coming back fades the ribbons out while the rows take the rest; going off, the ribbons take all at once. */
    @Test
    void theVolumeComesBackAsACrossfade() {
        assertEquals(1, MatterRows.fallback(0, false, 0.01), 0, "off: the ribbons draw it all at once");
        double share = 1;
        int frames = 0;
        while (share > 0) {
            double next = MatterRows.fallback(share, true, 1 / 60.0);
            assertTrue(share - next <= 1 / 60.0 / MatterRows.FALLBACK_FADE + 1e-12, "no jump");
            share = next;
            frames++;
        }
        assertEquals(MatterRows.FALLBACK_FADE * 60, frames, 1, "fade over FALLBACK_FADE");
        // the rows draw the rest of each capsule's matter
        MatterRows.Capture c = new MatterRows.Capture(MatterRowsTest.source(0));
        c.begin();
        c.blob(0, 0, 0, 2, 2, 0.01, 0, 0, W, W, W, 300, 0);
        double[] bins = new double[12];
        MatterRows.bin(c, 1, bins, 0);
        float[] whole = new float[HeroShape.TEXELS * 4], rest = new float[HeroShape.TEXELS * 4];
        MatterRows.writeRow(whole, 0, bins, 0, 1, Vec3.ZERO, c.source.floor());
        MatterRows.writeRow(rest, 0, bins, 0, 1, Vec3.ZERO, c.source.floor(), 0.25);
        assertEquals(0.25 * whole[7], rest[7], 1e-6 * whole[7], "a quarter of the peak");
        assertEquals(whole[36], rest[36], 1e-6, "the same soot share");
    }

    /** A raid of the preparation's 128 sources: the fallback plans at most FALLBACK_ROWS rows, every source keeping a capsule. */
    @Test
    void aRaidStaysBounded() {
        long frame = 11;
        for (int i = 0; i < 128; i++) {
            SmokeGrid.Sink s = MatterRows.sink(MatterRowsTest.source(0), frame);
            s.blob(i * 30, 10, 400, 3, 3, 0.01, 0.0, 0, W, W, W, 300, 0);
        }
        int[] capsules = {0};
        int rows = MatterRows.plan(Vec3.ZERO, MatterRows.FALLBACK_ROWS, MatterRows.FALLBACK_PER_SOURCE, (index, bins, first, count, floor) -> capsules[0] += count);
        assertTrue(rows <= MatterRows.FALLBACK_ROWS, "rows " + rows);
        assertTrue(capsules[0] <= MatterRows.FALLBACK_ROWS * MatterRows.PER_ROW, "capsules " + capsules[0]);
        assertEquals(128, (MatterRows.capsules - MatterRows.shared) / (MatterRows.FALLBACK_PER_SOURCE * MatterRows.PER_ROW) + MatterRows.shared,
                "every source keeps a capsule");
    }

    private static double sq(double v) {
        return v * v;
    }
}
