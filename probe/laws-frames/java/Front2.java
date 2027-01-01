package ua.zentix.destruction.law;

import java.util.*;

/** F9: a hull alone in the open, a charge beside it: what its sides and the place behind it get of the front when that is worked in the hull's axes, in the world's, and four times finer in both. */
final class Front2 {
    public static void main(String[] a) {
        double[][] charges = {{-4, 2.5, 2.5}, {4.5, 9, 2.5}, {12, 8, 9}};
        for (int c = 0; c < charges.length; c++) for (double tilt : new double[]{15, 30, 45}) for (double[] axis : new double[][]{{0, 0, 1}, {.3, .5, 1}}) {
            Town t = Gas2.hull();
            Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, new double[]{0, 0, 0}).turn(tilt, axis[0], axis[1], axis[2]);
            Town air = new Town(); air.ground = Stuff.AIR;
            Land hull = new Land("hull", t, Gas2.HULL, p, true), sky = new Land("sky", air, new int[]{-16, -16, -16, 15, 15, 15}, Stance.still(), false);
            double[] w = new double[3];
            // in the middle of a block of the hull's grid, as in the world's
            p.world(charges[c][0] + .5, charges[c][1], charges[c][2], w);
            Space s = new Space(hull, sky);
            Stuff[] keep = null;
            Meets own = new Meets(s, p, w, 1, 4, 16), other = new Meets(s, Stance.still(), w, 1, 4, 16), ownRough = new Meets(s, p, w, 1, 1, 16), rough = new Meets(s, Stance.still(), w, 1, 1, 16);
            double[][][] sum = new double[4][7][3];
            double[] x = new double[3];
            Meets[] of = {own, other, ownRough, rough};
            int zero = 0, lit = 0;
            for (int i = 0; i < hull.holds.length; i++) if (hull.wall(i)) for (int d = 0; d < 6; d++) {
                int nx = hull.x(i) + Grids.D[d][0], ny = hull.y(i) + Grids.D[d][1], nz = hull.z(i) + Grids.D[d][2], e = hull.cell(nx, ny, nz);
                if (e >= 0) continue;
                p.world(nx + .5, ny + .5, nz + .5, x);
                add(of, sum, d, x, w);
                if (own.share(x[0], x[1], x[2], false) > .2) { lit++; if (rough.share(x[0], x[1], x[2], false) < .02) zero++; }
            }
            // in the shade: two blocks behind, on the line from the charge through the hull's middle
            double l = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
            for (double k = 5; k < 9; k += .5) add(of, sum, 6, new double[]{-w[0] / l * k, -w[1] / l * k, -w[2] / l * k}, w);
            StringBuilder b = new StringBuilder();
            double[] worst = new double[6], lits = new double[6];
            for (int g = 0; g < 7; g++) for (int k = 0; k < 2; k++) {
                double top = 0; for (int j = 0; j < 7; j++) top = Math.max(top, sum[0][j][k] / Math.max(1, sum[0][j][2]));
                double ref = sum[0][g][k] / sum[0][g][2];
                // a side that looks at the charge, or one in the shade
                boolean faces = g < 6 && ref > .5 * top;
                for (int j = 1; j < 4; j++) { double v = Math.abs(sum[j][g][k] / sum[j][g][2] - ref) / Math.max(ref, .1 * top); worst[2 * (j - 1) + k] = Math.max(worst[2 * (j - 1) + k], v); if (faces) lits[2 * (j - 1) + k] = Math.max(lits[2 * (j - 1) + k], v); }
                if (Boolean.getBoolean("all")) b.append(String.format(Locale.ROOT, "   %s %s: %.3g  %.3g  %.3g  %.3g%n", g < 6 ? "side " + g : "shade", k == 0 ? "Pa" : "Pa s", ref, sum[1][g][k] / sum[1][g][2], sum[2][g][k] / sum[2][g][2], sum[3][g][k] / sum[3][g][2]));
            }
            System.out.printf(Locale.ROOT, "charge %d, %2.0f deg about %s: worst side against the fine front in the hull's axes, peak and push: fine, world's axes %.0f and %.0f %%; blocks, hull's axes %.0f and %.0f %%; blocks, world's axes %.0f and %.0f %%; of the sides that face it %.0f %.0f, %.0f %.0f, %.0f %.0f %%; faces lit that the last calls dark %d of %d%n%s", c, tilt, axis[0] == 0 ? "z" : "a slant", 100 * worst[0], 100 * worst[1], 100 * worst[2], 100 * worst[3], 100 * worst[4], 100 * worst[5], 100 * lits[0], 100 * lits[1], 100 * lits[2], 100 * lits[3], 100 * lits[4], 100 * lits[5], zero, lit, b);
        }
    }
    static void add(Meets[] of, double[][][] sum, int g, double[] x, double[] w) {
        double r = Math.sqrt((x[0] - w[0]) * (x[0] - w[0]) + (x[1] - w[1]) * (x[1] - w[1]) + (x[2] - w[2]) * (x[2] - w[2]));
        for (int j = 0; j < of.length; j++) { sum[j][g][0] += of[j].peak(r) * of[j].share(x[0], x[1], x[2], false); sum[j][g][1] += of[j].impulse(r) * of[j].share(x[0], x[1], x[2], true); sum[j][g][2]++; }
    }
}
