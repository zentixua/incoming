package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A frame of the layer's smoke ribbons as the tests measure it: each strip by its own four vertices and its noise-free
 * Gaussian profile across, the end discs by the halo, and the frame's veil ({@link SmokeRibbons.Veil}).
 */
final class RibbonFrame {
    static final double H = Math.tan(Math.toRadians(35)), W = H * 16 / 9, PIXEL = 2 * H / 1080,
            EDGE = Math.atan(0.5 * PIXEL * Math.hypot(1920, 1080));

    private RibbonFrame() {}

    static class Screen implements SmokeRibbons.Out {
        final FarView view;
        /**
         * Frame polygons: 4 eye-relative vertices (12 numbers) and opacity, flat clumps and ribbon strips; a strip also has its ends'
         * mean opacities [13], [14] and the centre depths [15], [16] and shares [17], [18] of its ends.
         */
        final List<double[]> polygons = new ArrayList<>();
        /** Camera-facing ribbon quads (end disc, eye-in-tube veil): center, tangent half-sizes, opacity. */
        final List<double[]> faces = new ArrayList<>();
        private final FarSprites.RibbonShape shape = new FarSprites.RibbonShape();
        /** Frame veil (screen grid); null if absent. */
        SmokeRibbons.Veil veil;

        Screen(FarView view) {
            this.view = view;
        }

        @Override
        public void veil(SmokeRibbons.Veil veil, int light) {
            this.veil = veil.copy();
        }

        @Override
        public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
            // ribbon as FarSprites.ribbon: end disc, strip with own four vertices (the matter around the eye is the frame veil)
            FarSprites.RibbonShape q = shape;
            Vector3f f = view.forward();
            boolean strip = q.set(view.far(), f.x, f.y, f.z, a, b, joint);
            if (q.capAlpha > 0) face(q.mx, q.my, q.mz, q.halfW * FarSprites.GLOW, q.capAlpha);
            if (strip) {
                // [12] the strip's mean opacity, [13], [14] the ends' (linear between along the strip): the Gaussian across of the
                // shader's ribbon, noise-free, averaged over the quad's width, as a uniform strip of the same matter across
                double oa = Math.min(1, q.keepA) * across(q.tauA), ob = Math.min(1, q.keepB) * across(q.tauB);
                // the corners as laid: a side inside a mitred turn keeps its share of the half-width
                float am = q.ha * q.uaM, ap = q.ha * q.uaP, bp = q.hb * q.ubP, bm = q.hb * q.ubM;
                polygons.add(new double[]{q.x0 - q.px * am, q.y0 - q.py * am, q.z0 - q.pz * am, q.x0 + q.px * ap, q.y0 + q.py * ap,
                        q.z0 + q.pz * ap, q.x1 + q.nx * bp, q.y1 + q.ny * bp, q.z1 + q.nz * bp, q.x1 - q.nx * bm, q.y1 - q.ny * bm,
                        q.z1 - q.nz * bm, 0.5 * (oa + ob), oa, ob, q.tauA, q.tauB, Math.min(1, q.keepA), Math.min(1, q.keepB)});
                joint[0] = q.nx;
                joint[1] = q.ny;
                joint[2] = q.nz;
            } else if (q.cap) joint[0] = Float.NaN;
            return strip;
        }

        /** Mean opacity across a ribbon strip of centre depth tau ({@code RibbonNoise} without its noise), over the quad's width. */
        static double across(double tau) {
            double k = ua.zentix.incoming.client.fx.layer.RibbonNoise.edge(tau), sum = 0;
            int n = 64;
            for (int i = 0; i < n; i++) {
                double u = (i + 0.5) / n;
                sum += 1 - Math.exp(-tau * ua.zentix.incoming.client.fx.layer.RibbonNoise.profile(u * k, u));
            }
            return sum / n;
        }

        /** New frame: reset polygons, discs and veil. */
        void clear() {
            polygons.clear();
            faces.clear();
            veil = null;
        }

        /** Add camera-facing quad centered at eye-relative (x, y, z), half-size half, to frame. */
        private void face(double x, double y, double z, double half, double a) {
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            double depth = x * f.x + y * f.y + z * f.z;
            if (depth <= 0) return;
            faces.add(new double[]{(x * l.x + y * l.y + z * l.z) / depth, (x * up.x + y * up.y + z * up.z) / depth, half / depth, half / depth, Math.min(1, a)});
        }

        /** Screen area covered by geometry, including overlap: each ribbon piece once. */
        double fill() {
            double sum = 0;
            for (double[] q : faces) {
                double x0 = Math.max(-W, q[0] - q[2]), x1 = Math.min(W, q[0] + q[2]), y0 = Math.max(-H, q[1] - q[3]), y1 = Math.min(H, q[1] + q[3]);
                if (x1 > x0 && y1 > y0) sum += (x1 - x0) * (y1 - y0) / (4 * W * H);
            }
            for (double[] p : polygons) if (p.length >= 15) sum += SmokeRibbons.polygonFill(view, java.util.Arrays.copyOf(p, 12));
            return sum;
        }

        /** Screen point (u, v) transmittance: strips, discs and veil. */
        double transmittance(double u, double v) {
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            return transmittanceRay(f.x + u * l.x + v * up.x, f.y + u * l.y + v * up.y, f.z + u * l.z + v * up.z);
        }

        /** The same world ray under different camera rotations. */
        double transmittanceRay(double rx, double ry, double rz) {
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            double depth = rx * f.x + ry * f.y + rz * f.z;
            double u = (rx * l.x + ry * l.y + rz * l.z) / depth, v = (rx * up.x + ry * up.y + rz * up.z) / depth;
            return surroundings(u, v, rx, ry, rz);
        }

        private double surroundings(double u, double v, double rx, double ry, double rz) {
            double clear = veil == null ? 1 : veil.through(u, v);
            // camera-facing glow quads (a trail's end disc) by the layer's halo profile across them ({@code fx.fsh} glowAlpha), not
            // as hard squares: a square's edge flipped rays as the view turned
            for (double[] q : faces) {
                double r = Math.hypot((u - q[0]) / q[2], (v - q[1]) / q[3]);
                if (r < 1) clear *= 1 - q[4] * glowAlpha(r);
            }
            for (double[] p : polygons) {
                // ribbon strips by their noise-free profile across
                if (p[12] <= 0 || p.length < 19) continue;
                clear *= 1 - stripAt(p, rx, ry, rz);
            }
            return clear;
        }

        /**
         * Opacity of ribbon strip p on the world ray (rx, ry, rz) from the eye: the Gaussian tube seen across ({@code RibbonNoise}
         * without its noise), the place across (−1 at vertices 0 and 3, 1 at 1 and 2) and along (end a at vertices 0 and 1) from the
         * hit in the quad's two triangles (0, 1, 2) and (0, 2, 3), as the layer draws it; centre depth and share linear along it.
         */
        double stripAt(double[] p, double rx, double ry, double rz) {
            double[] hit = triangle(p, 0, 1, 2, rx, ry, rz);
            double across, along;
            if (hit != null) {
                across = -hit[0] + hit[1] + hit[2];
                along = hit[2];
            } else {
                hit = triangle(p, 0, 2, 3, rx, ry, rz);
                if (hit == null) return 0;
                across = -hit[0] + hit[1] - hit[2];
                along = hit[1] + hit[2];
            }
            double w = Math.abs(across);
            if (w >= 1) return 0;
            double tau = p[15] + (p[16] - p[15]) * along, keep = p[17] + (p[18] - p[17]) * along;
            double k = ua.zentix.incoming.client.fx.layer.RibbonNoise.edge(tau);
            return keep * (1 - Math.exp(-tau * ua.zentix.incoming.client.fx.layer.RibbonNoise.profile(w * k, w)));
        }

        /** The halo across a glow quad at r of its half-size ({@code fx.fsh} {@code glowAlpha}). */
        static double glowAlpha(double r) {
            double e = Math.clamp((1 - r) / 0.25, 0, 1);
            return Math.exp(-(r / 0.42) * (r / 0.42)) * e * e * (3 - 2 * e) / 0.997147;
        }

        /** Barycentric weights of vertices a, b, c of polygon p where the ray from the eye crosses their triangle; null — it misses. */
        private static double[] triangle(double[] p, int a, int b, int c, double rx, double ry, double rz) {
            double ax = p[3 * a], ay = p[3 * a + 1], az = p[3 * a + 2];
            double e1x = p[3 * b] - ax, e1y = p[3 * b + 1] - ay, e1z = p[3 * b + 2] - az;
            double e2x = p[3 * c] - ax, e2y = p[3 * c + 1] - ay, e2z = p[3 * c + 2] - az;
            double hx = ry * e2z - rz * e2y, hy = rz * e2x - rx * e2z, hz = rx * e2y - ry * e2x, det = e1x * hx + e1y * hy + e1z * hz;
            if (Math.abs(det) < 1e-18) return null;
            double sx = -ax, sy = -ay, sz = -az, f = 1 / det;
            double u = f * (sx * hx + sy * hy + sz * hz);
            if (u < 0 || u > 1) return null;
            double qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x;
            double v = f * (rx * qx + ry * qy + rz * qz);
            if (v < 0 || u + v > 1) return null;
            if (!(f * (e2x * qx + e2y * qy + e2z * qz) > 0)) return null;
            return new double[]{1 - u - v, u, v};
        }
    }

    static FarView view(Vec3 eye, Vector3f fwd) {
        fwd.normalize();
        Vector3f left = new Vector3f(0, 1, 0).cross(fwd, new Vector3f()).normalize(), up = fwd.cross(left, new Vector3f()).normalize();
        return new FarView(eye, fwd, left, up, 0, 1000, PIXEL, EDGE, 1, 1, new Vector3f(1, 1, 1), 32000, 192, 192, 0,
                Sight.Air.at(0, 20000));
    }

    /** Maximum regional mean transmittance difference between two frames over 18 regions (8 × 9 nodes of 48×27 grid). */
    static double worstBlock(Screen a, Screen b) {
        return worstBlock(a, blocks(b));
    }

    /** Same against regional means {@code ref}. */
    static double worstBlock(Screen a, double[] ref) {
        double[] ba = blocks(a);
        double worst = 0;
        for (int k = 0; k < 18; k++) worst = Math.max(worst, Math.abs(ba[k] - ref[k]));
        return worst;
    }

    /** Mean frame transmittance over 18 regions. */
    static double[] blocks(Screen a) {
        double[] ba = new double[18];
        for (int i = 0; i < 48; i++) {
            for (int j = 0; j < 27; j++) {
                double u = -W + (i + 0.5) * 2 * W / 48, v = -H + (j + 0.5) * 2 * H / 27;
                ba[i / 8 * 3 + j / 9] += a.transmittance(u, v) / 72;
            }
        }
        return ba;
    }
}
