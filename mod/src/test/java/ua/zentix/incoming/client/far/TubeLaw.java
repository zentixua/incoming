package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.smoke.SmokeOptics;

import java.util.ArrayList;
import java.util.List;

/**
 * A frame's tubes as they reach the layer, and the depth they lay along a ray by the law itself: each line's smoke summed point by point
 * ({@code tools/tube_gl.py} holds the shader to the same sum).
 */
final class TubeLaw implements SmokeTubes.Out {
    /** a, b: x, y, z from the eye, sigma, extinction; q: the square's corners. */
    record Piece(double[] a, double[] b, double[] q, float key) {
        double length() {
            return Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
        }

        /** m² of extinction. */
        double matter() {
            return .5 * (a[4] + b[4]) * length();
        }

        /** Depth along the unit ray (x, y, z) before {@code world} m of it. */
        double depth(double x, double y, double z, double world) {
            double l = length(), sum = 0;
            int n = Math.clamp((long) Math.ceil(l / (.25 * Math.min(a[3], b[3]))), 4, 4000);
            for (int i = 0; i < n; i++) {
                double t = (i + .5) / n, px = a[0] + t * (b[0] - a[0]), py = a[1] + t * (b[1] - a[1]), pz = a[2] + t * (b[2] - a[2]), s = a[3] + t * (b[3] - a[3]);
                double at = px * x + py * y + pz * z, r2 = Math.max(px * px + py * py + pz * pz - at * at, 0);
                if (r2 > 60 * s * s) continue;
                sum += (a[4] + t * (b[4] - a[4])) * l / n * Math.exp(-.5 * r2 / (s * s)) / (2 * Math.PI * s * s) * (phi((world - at) / s) - phi(-at / s));
            }
            return sum;
        }

        /** Whether the ray goes through the square: on one side of all its edges. */
        boolean covers(double x, double y, double z) {
            int sign = 0;
            for (int i = 0; i < 4; i++) {
                int p = 3 * i, n = 3 * ((i + 1) & 3);
                double d = x * (q[p + 1] * q[n + 2] - q[p + 2] * q[n + 1]) + y * (q[p + 2] * q[n] - q[p] * q[n + 2]) + z * (q[p] * q[n + 1] - q[p + 1] * q[n]);
                int s = d > 0 ? 1 : -1;
                if (sign != 0 && s != sign) return false;
                sign = s;
            }
            // and on the square's side of the eye
            double ux = q[3] - q[0], uy = q[4] - q[1], uz = q[5] - q[2], vx = q[9] - q[0], vy = q[10] - q[1], vz = q[11] - q[2];
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            return (x * nx + y * ny + z * nz) * (q[0] * nx + q[1] * ny + q[2] * nz) > 0;
        }
    }

    final List<Piece> pieces = new ArrayList<>();

    @Override
    public void tube(float key, int seed, SmokeTubes.Node a, SmokeTubes.Node b, double[] q) {
        pieces.add(new Piece(new double[]{a.x, a.y, a.z, a.sigma, a.extinction}, new double[]{b.x, b.y, b.z, b.sigma, b.extinction}, q.clone(), key));
    }

    @Override
    public void tubeDetail(int i, float share, float left) {
        this.left.put(i, left);
    }

    /** What the frame's limit left of a piece, where it took any. */
    final java.util.Map<Integer, Float> left = new java.util.HashMap<>();

    /** Depth along the ray as drawn: of the pieces whose squares it goes through. */
    double drawn(Vec3 way) {
        double sum = 0;
        for (Piece p : pieces) if (p.covers(way.x, way.y, way.z)) sum += p.depth(way.x, way.y, way.z, 1e7);
        return sum;
    }

    double matter() {
        return pieces.stream().mapToDouble(Piece::matter).sum();
    }

    static double phi(double x) {
        return .5 * (1 + SmokeOptics.erf(x * Math.sqrt(.5)));
    }
}
