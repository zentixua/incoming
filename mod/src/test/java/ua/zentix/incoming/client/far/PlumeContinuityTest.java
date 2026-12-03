package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A smoke trail laid by a source's strip pieces is one continuous line at any range (22.10 complaint: fuel-pool smoke from 1–3 km
 * was a chain of separate clumps; fire plumes are now plume rows, their axis held by {@code FirePlumeRowTest}). The
 * effects-layer sink renders it ({@link SmokeRibbons#sink}: ribbons, as a projectile's trail); a custom sink writes the ribbons,
 * from which screen-axis opacity is composed. A gap is a valley: axial opacity below half the smaller of the
 * maxima on both sides within four cross-section σ (at least 8 pixels), with eye-visible difference (above Koschmieder
 * contrast threshold, {@link Sight#THRESHOLD}): bead after bead. Continuous plume thins smoothly along axis.
 */
class PlumeContinuityTest {
    /** Pixel angle: 70° over 1080 rows. */
    private static final double PIXEL = Math.toRadians(70) / 1080;
    /** Screen width of a column, px, from which its axis is held to the law ({@link #along}). */
    private static final double RESOLVED = 4.8;
    /** Frame ribbons (ends, drawn σ, centre depths, shares). */
    private static final class Record implements SmokeRibbons.Out {
        final List<double[]> ribbons = new ArrayList<>();
        /** Frame veil: what the plan leaves out of quads (frame exceeds fill budget) enters it, same ray optical depth. */
        SmokeRibbons.Veil veil;

        @Override
        public void veil(SmokeRibbons.Veil veil, int light) {
            this.veil = veil.copy();
        }

        @Override
        public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
            if (a.alpha() < 0.002f && b.alpha() < 0.002f) return false;
            ribbons.add(new double[]{a.x, a.y, a.z, a.sigma, a.tau, a.share, b.x, b.y, b.z, b.sigma, b.tau, b.share});
            joint[0] = 0;
            return true;
        }
    }

    /** Sink source: seed and clump growth; glowing gas as smoke, no spray. */
    private static final SmokeGrid.Source SOURCE = new SmokeGrid.Source() {
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            return true;
        }

        @Override
        public long seed() {
            return 12345;
        }
    };

    /** View from eye toward mid: 70° over 1080 rows, clear air. */
    private static FarView view(Vec3 eye, double[] mid) {
        Vector3f fwd = new Vector3f((float) (mid[0] - eye.x), (float) (mid[1] - eye.y), (float) (mid[2] - eye.z)).normalize();
        Vector3f left = new Vector3f(0, 1, 0).cross(fwd, new Vector3f()).normalize(), up = fwd.cross(left, new Vector3f()).normalize();
        return new FarView(eye, fwd, left, up, 0, 1000, PIXEL, Math.toRadians(35), 1, 1, new Vector3f(1, 1, 1), 32000, 192, 192, 0,
                Sight.Air.at(0, 20000));
    }

    /**
     * Tube-axis opacity (axis pieces: ends and σ in world) from quads out rendered in view: true means no
     * frame gaps.
     */
    private static boolean along(String name, List<double[]> axis, FarView view, Record out) throws IOException {
        // ribbons wait for the frame plan: frame ended
        SmokeRibbons.resetBudget();
        SmokeRibbons.flush();
        Vec3 eye = view.camera();
        Vector3f fwd = view.forward(), left = view.left(), up = view.up();
        double edge = view.edge();
        // screen-axis opacity: quarter-pixel or σ/8 step
        List<double[]> samples = new ArrayList<>();
        double total = 0;
        for (double[] s : axis) total += Math.sqrt(sq(s[4] - s[0]) + sq(s[5] - s[1]) + sq(s[6] - s[2]));
        for (double path = 0; path < total; ) {
            double[] p = at(axis, path);
            double px = p[0] - eye.x, py = p[1] - eye.y, pz = p[2] - eye.z, d = Math.sqrt(px * px + py * py + pz * pz);
            double depth = px * fwd.x + py * fwd.y + pz * fwd.z;
            double sigma = p[3];
            path += Math.max(0.05, Math.min(0.25 * PIXEL * d, sigma / 8));
            if (depth <= 0 || Math.acos(Math.min(1, depth / d)) > 0.8 * edge) continue;
            double su = (px * left.x + py * left.y + pz * left.z) / depth, sv = (px * up.x + py * up.y + pz * up.z) / depth;
            double clear = out.veil == null ? 1 : out.veil.through(su, sv);
            for (double[] rb : out.ribbons) clear *= 1 - ribbonAt(rb, su, sv, fwd, left, up);
            // axis law is 1 − e^(−τ), τ = e/(√(2π)σ), with haze; only where the column is resolved on screen (narrower, the pixel
            // floor spreads its matter over more sky than its width) and above the fade before the visibility threshold (the marked
            // presentation band of FarSprites.Ribbons.end)
            double tau = p[4] / (Math.sqrt(2 * Math.PI) * sigma);
            double law = ua.zentix.incoming.client.fx.plume.TrailModel.width(tau, sigma) >= RESOLVED * PIXEL * d
                    && tau >= FarSprites.Ribbons.FADE_FROM * Sight.THRESHOLD ? (1 - Math.exp(-tau)) * view.air(d, py) : Double.NaN;
            samples.add(new double[]{path, 1 - clear, Math.max(4 * sigma, 8 * PIXEL * d), law});
        }
        assertTrue(samples.size() > 20, name + ": plume in frame");
        boolean ok = true;
        int gaps = 0;
        for (double[] s : samples) {
            // valley: twice the opacity on both sides within window, eye-visible difference (contrast above Koschmieder threshold);
            // plume beginning at source and fading end are not gaps
            double before = 0, after = 0;
            for (double[] o : samples) {
                double dx = o[0] - s[0];
                if (dx < 0 && dx >= -0.5 * s[2]) before = Math.max(before, o[1]);
                if (dx > 0 && dx <= 0.5 * s[2]) after = Math.max(after, o[1]);
            }
            double top = Math.min(before, after);
            if (s[1] < 0.5 * top && top - s[1] > Sight.THRESHOLD) {
                if (gaps++ < 3) System.out.printf(Locale.ROOT, "%s: gap at %.0f m travel: %.3f versus %.3f nearby%n", name, s[0], s[1], top);
                ok = false;
            }
        }
        // mean axial opacity follows law (clump takes its tube share; ⚠ frame clump disc is 0.71–0.80 half-size,
        // ±25% by frame, closer averaged over axis)
        double drawn = 0, law = 0;
        for (double[] s : samples) {
            if (Double.isNaN(s[3])) continue;
            drawn += s[1];
            law += s[3];
        }
        double ratio = law > 0 ? drawn / law : 1;
        if (law > 0 && (ratio < 0.75 || ratio > 1.33)) {
            System.out.printf(Locale.ROOT, "%s: axis %.2f of law%n", name, ratio);
            ok = false;
        }
        System.out.printf(Locale.ROOT, "%s: %d ribbons, %d axis points, %d gaps, axis %.2f of law%n", name, out.ribbons.size(), samples.size(), gaps,
                ratio);
        return ok;
    }

    /**
     * Ribbon opacity at screen point (su, sv): the noise-free strip of {@code RibbonNoise} (the Gaussian tube seen across, depth
     * τ₀·e^(−y²/2σ²)), σ, τ₀ and share linear along the piece.
     */
    private static double ribbonAt(double[] rb, double su, double sv, Vector3f fwd, Vector3f left, Vector3f up) {
        double ad = rb[0] * fwd.x + rb[1] * fwd.y + rb[2] * fwd.z, bd = rb[6] * fwd.x + rb[7] * fwd.y + rb[8] * fwd.z;
        if (ad <= 0 || bd <= 0) return 0;
        double au = (rb[0] * left.x + rb[1] * left.y + rb[2] * left.z) / ad, av = (rb[0] * up.x + rb[1] * up.y + rb[2] * up.z) / ad;
        double bu = (rb[6] * left.x + rb[7] * left.y + rb[8] * left.z) / bd, bv = (rb[6] * up.x + rb[7] * up.y + rb[8] * up.z) / bd;
        double tu = bu - au, tv = bv - av, len2 = tu * tu + tv * tv;
        // the strip is a quad between its ends: no cap past them (the next piece takes over at the joint)
        double t = len2 > 0 ? ((su - au) * tu + (sv - av) * tv) / len2 : 0;
        if (t < 0 || t >= 1) return 0;
        double off = Math.hypot(su - au - t * tu, sv - av - t * tv);
        double sigma = (rb[3] / ad) * (1 - t) + (rb[9] / bd) * t, tau = rb[4] * (1 - t) + rb[10] * t, share = rb[5] * (1 - t) + rb[11] * t;
        double k = ua.zentix.incoming.client.fx.layer.RibbonNoise.edge(tau), u = off / Math.max(k * sigma, 1e-12);
        if (u >= 1) return 0;
        return share * (1 - Math.exp(-tau * ua.zentix.incoming.client.fx.layer.RibbonNoise.profile(u * k, u)));
    }

    /**
     * A trail is one line from any distance: a 160 m tube widening from σ 0.5 to 10 m with extinction 0.3, 3 and 30 per metre
     * (centre depth across from ~0.01 to ~24) through the sink's strip pieces of 4 m, seen across from 50 m to 3 km: no gap along
     * its axis at the pieces' joints, the end-on blend or the pixel floor, and its axis opacity the law's where resolved.
     */
    @Test
    void trailIsOneLineFromAnyDistance() throws IOException {
        float albedo = 0.8f;
        double k = SmokeGrid.dustK(albedo, albedo, albedo);
        boolean ok = true;
        for (double e : new double[]{0.3, 3, 30}) {
            List<double[]> axis = new ArrayList<>();
            for (double x = -80; x < 80; x += 4) {
                double sa = 0.5 + 9.5 * (x + 80) / 160, sb = 0.5 + 9.5 * (x + 84) / 160;
                axis.add(new double[]{x, 40, 0, sa, x + 4, 40, 0, sb, e, e});
            }
            for (double range : new double[]{50, 300, 1000, 1670, 3000}) {
                FarView view = view(new Vec3(0, 2, -range), at(axis, 0.5 * pathLength(axis)));
                Record out = new Record();
                SmokeGrid.Sink sink = SmokeRibbons.sink(view, out, GLOWING);
                double path = 0;
                for (double[] s : axis) {
                    sink.strip(s[0], s[1], s[2], s[3], s[3], 0, s[8] / k, s[4], s[5], s[6], s[7], s[7], 0, s[9] / k, albedo, albedo, albedo,
                            CloudModel.T_AIR_K, 0, path, path + 4, 5, 5);
                    path += 4;
                }
                ok &= along("trail, e " + e + ", " + range + " m", axis, view, out);
            }
        }
        assertTrue(ok, "trail has gaps or its axis leaves the law; details above");
    }

    /** Axis point at path distance along pieces: x, y, z, σ and extinction per axis meter. */
    private static double[] at(List<double[]> axis, double path) {
        for (double[] s : axis) {
            double len = Math.sqrt(sq(s[4] - s[0]) + sq(s[5] - s[1]) + sq(s[6] - s[2]));
            if (path <= len || s == axis.get(axis.size() - 1)) {
                double t = len > 0 ? Math.min(1, path / len) : 0;
                return new double[]{s[0] + (s[4] - s[0]) * t, s[1] + (s[5] - s[1]) * t, s[2] + (s[6] - s[2]) * t, s[3] + (s[7] - s[3]) * t,
                        s[8] + (s[9] - s[8]) * t};
            }
            path -= len;
        }
        throw new IllegalStateException();
    }

    private static double sq(double v) {
        return v * v;
    }


    /** Explosion cloud draws own fire body: hot matter appears as smoke by cooling share. */
    private static final SmokeGrid.Source GLOWING = new SmokeGrid.Source() {
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            return true;
        }

        @Override
        public boolean drawsGlow() {
            return true;
        }

        @Override
        public long seed() {
            return 4321;
        }
    };

    private static double pathLength(List<double[]> axis) {
        double total = 0;
        for (double[] s : axis) total += Math.sqrt(sq(s[4] - s[0]) + sq(s[5] - s[1]) + sq(s[6] - s[2]));
        return total;
    }
}
