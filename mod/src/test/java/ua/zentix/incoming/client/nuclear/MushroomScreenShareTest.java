package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MushroomField#screen} is the share of the screen a mushroom's parts cover together: against a raster of the union of
 * the parts' silhouettes, at level, raised and steep views over a mushroom's life, and in the ranking of five on screen.
 */
class MushroomScreenShareTest {
    static final int W = 400, H = 250;

    static Matrix4f view(double yaw, double pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Matrix4f().perspective((float) Math.toRadians(70), 1.6f, 0.05f, 768f)
                .lookAlong((float) (-Math.sin(y) * Math.cos(p)), (float) -Math.sin(p), (float) (Math.cos(y) * Math.cos(p)), 0, 1, 0);
    }

    /** Union share of the screen of the parts' convex hulls (all corners in front of the eye), sampled W × H. */
    static double union(Matrix4f m, float[] parts, int n) {
        boolean[] hit = new boolean[W * H];
        double[] px = new double[16], py = new double[16];
        for (int b = 0; b < n; b++) {
            int o = MushroomField.PART * b;
            float r = parts[o + 6] / (float) Math.cos(Math.PI / 8);
            boolean front = true;
            for (int i = 0; i < 16; i++) {
                int ring = i / 8;
                double a = 2 * Math.PI * (i % 8 + 0.5) / 8;
                Vector4f v = new Vector4f((float) (parts[o + 2 + 2 * ring] + r * Math.cos(a)), ring == 0 ? parts[o] : parts[o + 1],
                        (float) (parts[o + 3 + 2 * ring] + r * Math.sin(a)), 1).mul(m);
                if (v.w < 0.05f) front = false;
                px[i] = v.x / v.w;
                py[i] = v.y / v.w;
            }
            if (!front) throw new IllegalStateException("raster needs parts in front");
            for (int j = 0; j < H; j++) for (int i = 0; i < W; i++) {
                if (hit[j * W + i]) continue;
                double x = -1 + (i + 0.5) * 2 / W, y = -1 + (j + 0.5) * 2 / H;
                if (inHull(px, py, x, y)) hit[j * W + i] = true;
            }
        }
        int c = 0;
        for (boolean h : hit) if (h) c++;
        return c / (double) (W * H);
    }

    /** Point in the convex hull of 16 points: no hull edge separates it (gift-wrap free test: inside all half-planes of pairs). */
    static boolean inHull(double[] px, double[] py, double x, double y) {
        // point is inside hull iff for every direction there is a point at least as far: test 64 directions
        for (int k = 0; k < 64; k++) {
            double a = 2 * Math.PI * k / 64, dx = Math.cos(a), dy = Math.sin(a), q = x * dx + y * dy, best = -1e30;
            for (int i = 0; i < px.length; i++) best = Math.max(best, px[i] * dx + py[i] * dy);
            if (q > best) return false;
        }
        return true;
    }

    @Test
    void shareIsTheUnionOnScreen() {
        StringBuilder out = new StringBuilder();
        double[][] views = {{0, 0, 4000, 700}, {0, 25, 3000, 1500}, {0, 60, 1500, 4000}};
        for (double[] v : views) for (double kt : new double[]{2, 5, 50}) for (double t : new double[]{20, 40, 60, 120, 240, 600}) {
            MushroomModel.Shape s = MushroomModel.shape(t, kt, 0, true, 1e9);
            if (s == null) continue;
            Detonation d = new Detonation(1, new Vec3(0, 64, 0), 64, kt, true, 0, 0, 5f, 20_000, 7, 1f, false, 0.35f);
            float[] parts = new float[MushroomField.PARTS * MushroomField.PART];
            // eye south of ground zero at distance v[2], height v[3], looking north (yaw 180 = −z) pitched down v[1]
            int n = MushroomField.body(d, s, null, new double[]{1, 0, 0, 0, 0}, 0, v[3], v[2], parts);
            Matrix4f m = view(180, v[1]);
            double sum = MushroomField.screen(m, parts, n), uni;
            try {
                uni = union(m, parts, n);
            } catch (IllegalStateException e) {
                continue;
            }
            String at = String.format(Locale.ROOT, "%.0f s %.0f kt pitch %.0f at %.0f: share %.4f, raster %.4f", t, kt, v[1], v[2], sum, uni);
            out.append(at).append('\n');
            assertEquals(1, sum / uni, 0.05, at);
        }
        System.out.println(out);
    }

    /** Five mushrooms in one view: the one left without a slot covers the least of the screen, up to the raster's error. */
    @Test
    void theLeastCoveringIsTheOneDropped() {
        java.util.Random rnd = new java.util.Random(1207);
        int trials = 0, wrong = 0;
        double worst = 1;
        String worstAt = "";
        for (int trial = 0; trial < 300; trial++) {
            double pitch = 5 + 40 * rnd.nextDouble(), eyeY = 200 + 2000 * rnd.nextDouble();
            Matrix4f m = view(180, pitch);
            double[] sum = new double[5], uni = new double[5];
            String desc = String.format(Locale.ROOT, "eye y %.0f pitch %.0f:", eyeY, pitch);
            boolean ok = true;
            for (int k = 0; k < 5 && ok; k++) {
                double kt = 2 + 3 * rnd.nextDouble(), t = 20 + 580 * rnd.nextDouble();
                double dist = 1500 + 6000 * rnd.nextDouble(), side = (rnd.nextDouble() - 0.5) * dist * 0.9;
                MushroomModel.Shape s = MushroomModel.shape(t, kt, 0, true, 1e9);
                if (s == null) { ok = false; break; }
                Detonation d = new Detonation(k, new Vec3(side, 64, -dist), 64, kt, true, 0, 0, 4f, 20_000, 7, 1f, false, 0.35f);
                float[] parts = new float[MushroomField.PARTS * MushroomField.PART];
                int n = MushroomField.body(d, s, null, new double[]{1, 0, 0, 0, 0}, 0, eyeY, 0, parts);
                sum[k] = MushroomField.screen(m, parts, n);
                try { uni[k] = union(m, parts, n); } catch (IllegalStateException e) { ok = false; }
                desc += String.format(Locale.ROOT, " [%.1f kt %.0f s at %.0f,%.0f: sum %.4f union %.4f]", kt, t, side, -dist, sum[k], uni[k]);
            }
            if (!ok) continue;
            int dropSum = 0, dropUni = 0;
            for (int k = 1; k < 5; k++) { if (sum[k] < sum[dropSum]) dropSum = k; if (uni[k] < uni[dropUni]) dropUni = k; }
            if (uni[dropSum] <= 0) continue;
            trials++;
            if (dropSum != dropUni) {
                wrong++;
                // the dropped one covers this much more than the least covering drawn one
                double r = uni[dropSum] / uni[dropUni];
                if (r > worst) { worst = r; worstAt = desc; }
            }
        }
        System.out.println(String.format(Locale.ROOT, "%d of %d five-mushroom views drop one not the least covering; worst %.3fx: %s",
                wrong, trials, worst, worstAt));
        assertTrue(trials >= 50, "views with five on screen: " + trials);
        assertTrue(worst < 1.05, "a dropped mushroom covers " + worst + "x the least drawn: " + worstAt);
    }
}
