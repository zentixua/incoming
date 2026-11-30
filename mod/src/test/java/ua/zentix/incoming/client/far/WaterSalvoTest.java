package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.strike.WeaponType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Grad salvo on water near camera (3.7.0 final pass, {@code grad-day} scene: at 6 s spray strip with straight
 * vertical edges, at 12 s uniform gray screen, at 20 s rectangular “sheets”). Twelve water bursts in
 * 15 m circle one second apart, eye 30 m away and 14 m above water, looking 6 m above center; wind 6 m/s. Same
 * game layer sink lays spray ({@link SmokePuffs#sink}), custom sink writes quads.
 * <ul>
 * <li>Spray clump not elongated: upright spray-frame quad aspect at most {@value #ROUND} (stretched frame made
 * jet a flat strip with straight sides).</li>
 * <li>Eye outside columns: no veil without a budget (column wider than law covered camera, veil filled screen). At the
 * budget (raw floor 18.3 screens at 6 s) the fit moves the least visible spray into the veil: over half on at most
 * {@value #BUDGET_VEIL} of the frame (0.30 at 6 s, 0.19 at 12 s); sources' puffs are not merged to fit it.</li>
 * <li>Nine seconds after last burst (water landed, mist in thin layer near water), spray covers less than
 * {@value #FOG_COVER} of frame at least halfway.</li>
 * </ul>
 */
class WaterSalvoTest {
    /** Maximum upright spray-clump aspect ratio. */
    static final double ROUND = 1.25;
    /** Largest frame share the fit's veil covers more than halfway at the budget. */
    static final double BUDGET_VEIL = 0.32;
    /** Maximum frame share covered more than halfway by spray nine seconds after last burst. */
    static final double FOG_COVER = 0.1;

    /** Water-burst spray source, like {@code FarBlasts.Event} (without explosion cloud itself). */
    record Spray(WaterBlast water, double x, double y, double z, double born, long seed) implements SmokeGrid.Source {
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            double t = seconds - born;
            if (t < 0) return true;
            return water.blobs(t, out, x, y, z);
        }

        @Override
        public double puffGrowth(double seconds) {
            return 1;
        }

        @Override
        public long seed() {
            return seed;
        }

        @Override
        public boolean drawsGlow() {
            return true;
        }

        @Override
        public boolean sprayClubs() {
            return true;
        }

        @Override
        public boolean sprayClubs(double seconds) {
            return water.aloft(seconds - born) > 0;
        }
    }

    /** Frame quads on screen (tangents): center, half-sizes, opacity, frame, is spray, is flat; veil. */
    static final class Screen implements SmokePuffs.Out {
        final FarView view;
        final List<double[]> quads = new ArrayList<>();
        /** Veil at frame eye (grid copy), null if absent. */
        SmokePuffs.Veil veil;
        /** The plan's floor before concealment and after the fit (screens). */
        double raw, floor;

        Screen(FarView view) {
            this.view = view;
        }

        void add(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float a, boolean flat) {
            if (a < 0.002f) return;
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            double depth = dx * f.x + dy * f.y + dz * f.z;
            if (depth <= 0.3) return;
            int frame = -1, spray = 0, mirror = 0;
            for (int i = 0; i < FxAtlas.PUFF6_FRAMES; i++) {
                for (int m = 0; m < 2; m++) {
                    if (FxAtlas.puff6(i, m == 1).equals(sprite)) {
                        frame = i;
                        spray = 0;
                        mirror = m;
                    }
                    if (FxAtlas.spray6(i, m == 1).equals(sprite)) {
                        frame = i;
                        spray = 1;
                        mirror = m;
                    }
                }
            }
            quads.add(new double[]{-(dx * l.x + dy * l.y + dz * l.z) / depth, (dx * up.x + dy * up.y + dz * up.z) / depth, halfA / depth, halfB / depth,
                    Math.min(1, a), frame, spray, mirror, flat ? 1 : 0, halfA, halfB});
        }

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a) {
            add(dx, dy, dz, halfA, halfB, sprite, a, false);
        }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix, float shade,
                              float r, float g, float b, float a) {
            // flat quad: screen height is disc projection
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            add(dx, dy, dz, halfA, halfB * Math.abs(dy) / d, sprite, a, true);
        }

        @Override
        public void veil(SmokePuffs.Veil veil, int light) {
            this.veil = veil.copy();
        }

        /** Veil transmittance at screen point (u right, v up, tangents); 1 if no veil. */
        double through(double u, double v) {
            return veil == null ? 1 : veil.through(-u, v);
        }

        /** Frame share (48 × 27 grid) where the veil alone covers more than half. */
        double veilShare() {
            int n = 0;
            for (int j = 0; j < 27; j++) {
                for (int i = 0; i < 48; i++) {
                    double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / 48, v = -SmokeFillTest.H + (j + 0.5) * 2 * SmokeFillTest.H / 27;
                    if (through(u, v) < 0.5) n++;
                }
            }
            return n / (48.0 * 27);
        }

        /** Maximum veil opacity over frame. */
        double veiled() {
            double most = 0;
            for (int j = 0; j < 27; j++) {
                for (int i = 0; i < 48; i++) {
                    double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / 48, v = -SmokeFillTest.H + (j + 0.5) * 2 * SmokeFillTest.H / 27;
                    most = Math.max(most, 1 - through(u, v));
                }
            }
            return most;
        }

        @Override
        public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz, double halfB,
                              float alphaB, int lightB, float r, float g, float b, float[] joint) {
            return false;
        }

        /** Frame share (160 × 90 grid) where combined quads cover more than half: atlas-frame alpha as on sheet. */
        double covered(float[][][] alpha) {
            int w = 160, h = 90, n = 0;
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++) {
                    double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / w, v = SmokeFillTest.H - (j + 0.5) * 2 * SmokeFillTest.H / h, clear = 1;
                    for (double[] q : quads) {
                        if (q[5] < 0) continue;
                        double s = (u - q[0]) / q[2], t = (v - q[1]) / q[3];
                        if (Math.abs(s) >= 1 || Math.abs(t) >= 1) continue;
                        if (q[7] > 0.5) s = -s;
                        int tx = (int) Math.min(127, (s + 1) / 2 * 128), ty = (int) Math.min(127, (1 - t) / 2 * 128);
                        clear *= 1 - q[4] * alpha[(int) q[6]][(int) q[5]][ty * 128 + tx];
                    }
                    if (through(u, v) * clear < 0.5) n++;
                }
            }
            return (double) n / (w * h);
        }
    }

    /** Smoke and spray clump frame alpha: [is spray][frame][128 × 128 pixel]. */
    static float[][][] alpha() throws IOException {
        float[][][] out = new float[2][FxAtlas.PUFF6_FRAMES][];
        for (int k = 0; k < 2; k++) {
            for (int f = 0; f < FxAtlas.PUFF6_FRAMES; f++) {
                String p = String.format(Locale.ROOT, "/assets/incoming/textures/fx/particle/%s_%02d.png", k == 1 ? "spray6a" : "puff6a", f);
                try (InputStream in = WaterSalvoTest.class.getResourceAsStream(p)) {
                    assertNotNull(in, p);
                    BufferedImage im = ImageIO.read(in);
                    float[] a = new float[128 * 128];
                    for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) a[y * 128 + x] = ((im.getRGB(x, y) >>> 24) & 255) / 255f;
                    out[k][f] = a;
                }
            }
        }
        return out;
    }

    /** Salvo: twelve Grad bursts in 4 m deep water, 15 m circle around (0, 0, 0), one second apart. */
    static List<Spray> salvo() {
        CloudModel.Air air = new CloudModel.Air(0.012, 0, -6, 0.14, 2, 1);
        Random rnd = new Random(7);
        List<Spray> out = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            double a = 2 * Math.PI * rnd.nextDouble(), r = 15 * Math.sqrt(rnd.nextDouble());
            out.add(new Spray(new WaterBlast(WeaponType.ROCKET.spec().charge(), 0.5, 4, air), r * Math.cos(a), 0, r * Math.sin(a), i, i + 1));
        }
        return out;
    }

    static Screen frame(List<Spray> salvo, double now) {
        return frame(salvo, now, SmokePuffs.FILL_BUDGET);
    }

    static Screen frame(List<Spray> salvo, double now, double budget) {
        FarView v = SmokeFillTest.view(new Vec3(0, 14, 30), new Vector3f(0, -8, -30));
        Screen s = new Screen(v);
        // two frames: tube cluster share from previous frame
        double was = SmokePuffs.budget;
        SmokePuffs.budget = budget;
        SmokePuffs.resetBudget();
        try {
            for (int k = 0; k < 2; k++) {
                s.quads.clear();
                s.veil = null;
                for (Spray b : salvo) b.emit(now, SmokePuffs.sink(v, s, b, now));
                SmokePuffs.flush();
            }
            s.raw = SmokePuffs.lastRaw();
            s.floor = SmokePuffs.lastFloor();
        } finally {
            SmokePuffs.budget = was;
            SmokePuffs.resetBudget();
        }
        return s;
    }

    /**
     * Segment clumps wait for merging and budget like point clumps, but never merge with each other: segment spacing follows smaller σ;
     * in flat dust row (σh 6 m, σv 1 m, 40 m along x, launch dust, {@code LaunchCloud}), neighbors closer than σh would
     * merge into one plan-view round Gaussian. Same clumps as points (not segment) do merge.
     */
    @Test
    void segmentClubsDoNotMergeWithEachOther() {
        for (boolean segment : new boolean[]{true, false}) {
            int n = SmokePuffs.SEGMENT_CLUBS;
            double[] held = new double[n * SmokePuffs.FIELDS];
            for (int k = 0; k < n; k++) {
                int o = k * SmokePuffs.FIELDS;
                held[o] = -20 + 40.0 * (k + 0.5) / n;
                held[o + 1] = 1;
                held[o + 3] = 6;
                held[o + 4] = 1;
                held[o + 6] = 5.0 / n;
                held[o + 8] = 0.6;
                held[o + 9] = 0.55;
                held[o + 10] = 0.45;
                // number: segment clumps share one segment (number / SEGMENT_CLUBS), point clumps each have own
                held[o + 11] = segment ? 3 * n + k : (3 + k) * n;
                held[o + 13] = 1;
                held[o + 14] = segment ? 1 : 0;
            }
            boolean[] gone = new boolean[n];
            SmokePuffs.merge(held, 0, n, gone, CloudModel.SOOT_K, SmokeGrid.DROP_K);
            int left = 0;
            for (boolean g : gone) if (!g) left++;
            if (segment) assertTrue(left == n, "segment clumps merged: remaining " + left + " of " + n);
            else assertTrue(left < n / 2, "nearby points did not merge: remaining " + left);
        }
    }

    @Test
    void salvoIntoWaterIsNotAWall() throws IOException {
        List<Spray> salvo = salvo();
        float[][][] alpha = alpha();
        for (double now : new double[]{3, 6, 12, 20}) {
            Screen s = frame(salvo, now);
            double worst = 0;
            for (double[] q : s.quads) {
                if (q[6] < 0.5 || q[8] > 0.5) continue;
                worst = Math.max(worst, Math.max(q[9] / q[10], q[10] / q[9]));
            }
            double cover = s.covered(alpha);
            double veil = s.veiled();
            String got = String.format(Locale.ROOT, "%.0f s: %d quads, floor %.2f (raw %.2f), most elongated spray clump %.2f, veil up to %.3f (over half on %.2f of frame), more than half covered %.2f of frame",
                    now, s.quads.size(), s.floor, s.raw, worst, veil, s.veilShare(), cover);
            System.out.println("SALVO " + got);
            assertTrue(worst <= ROUND, got);
            double free = frame(salvo, now, Double.POSITIVE_INFINITY).veiled();
            assertTrue(free < 0.02, got + "; without a budget veil up to " + free);
            assertTrue(s.veilShare() <= BUDGET_VEIL, got);
            if (now >= 20) assertTrue(cover <= FOG_COVER, got);
        }
    }
}
