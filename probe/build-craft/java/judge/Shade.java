import java.io.*;
import java.util.*;

/** The judge of a front's shade: a hull in the open, a charge beside it, by the full equations of a gas (Euler); and the same charge with no hull. What is kept is the share of the open wave's peak and push at each face of the hull and at places behind it, in the hull's axes. Args: charge 0 to 2, cell m, file. */
public final class Shade {
    static final double[][] CHARGES = {{-3.5, 2.5, 2.5}, {5, 9, 2.5}, {12.5, 8, 9}};
    static boolean hull(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x > 8 || y > 4 || z > 4) return false;
        if (x > 0 && y > 0 && z > 0 && x < 8 && y < 4 && z < 4) return false;
        return !(x == 0 && (y == 1 || y == 2) && z == 2);
    }
    /** Places asked: side (6, 7: behind it), then where. */
    static List<double[]> places(double[] c) {
        List<double[]> l = new ArrayList<>();
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int k = 0; k < 6; k++) for (int x = 0; x < 9; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) {
            int a = x + d[k][0], b = y + d[k][1], e = z + d[k][2];
            if (hull(x, y, z) && (a < 0 || b < 0 || e < 0 || a > 8 || b > 4 || e > 4)) l.add(new double[]{k, a + .5, b + .5, e + .5});
        }
        double[] w = {c[0] - 4.5, c[1] - 2.5, c[2] - 2.5};
        double n = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
        // where a hangar's wall may be: a square of 7 blocks across the line from the charge through the middle, 6 and 8 blocks past it
        double[] u = Math.abs(w[1]) < .9 * n ? new double[]{w[2], 0, -w[0]} : new double[]{1, 0, 0}, v = {w[1] * u[2] - w[2] * u[1], w[2] * u[0] - w[0] * u[2], w[0] * u[1] - w[1] * u[0]};
        double nu = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]), nv = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        for (int s = 6; s < 8; s++) for (int i = -3; i < 4; i++) for (int j = -3; j < 4; j++) { double k = 2 * s - 6; l.add(new double[]{s, 4.5 - w[0] / n * k + i * u[0] / nu + j * v[0] / nv, 2.5 - w[1] / n * k + i * u[1] / nu + j * v[1] / nv, 2.5 - w[2] / n * k + i * u[2] / nu + j * v[2] / nv}); }
        return l;
    }
    /** Peak and push by place: the mean over the block round it. */
    static double[][] run(World w, double dx, double[] c, List<double[]> at, double till) {
        int[] lo = {-11, -11, -11}, hi = {20, 16, 16};
        for (int k = 0; k < 3; k++) { lo[k] = (int) Math.min(lo[k], Math.floor(c[k]) - 5); hi[k] = (int) Math.max(hi[k], Math.ceil(c[k]) + 5); }
        Euler e = new Euler(w, dx, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]);
        e.give(c[0], c[1], c[2], .6, Parts.DETONATION, 1, 1);
        int q = (int) Math.round(1 / dx), n = at.size();
        int[][] cells = new int[n][];
        for (int i = 0; i < n; i++) {
            int[] t = new int[q * q * q]; int m = 0;
            for (int j = 0; j < t.length; j++) { int g = e.at((int) Math.floor((at.get(i)[1] - .5 - lo[0]) / dx + 1e-6) + j % q, (int) Math.floor((at.get(i)[2] - .5 - lo[1]) / dx + 1e-6) + j / q % q, (int) Math.floor((at.get(i)[3] - .5 - lo[2]) / dx + 1e-6) + j / q / q); if (!e.solid[g]) t[m++] = g; }
            cells[i] = Arrays.copyOf(t, m);
        }
        double[][] out = new double[n][2];
        double[] sum = new double[n];
        while (e.time < till) {
            double dt = Math.min(till - e.time + 1e-9, e.longest(.45));
            e.step(dt);
            for (int i = 0; i < n; i++) { double p = 0; for (int g : cells[i]) p += e.p(g) - Flow.P0; p /= cells[i].length; out[i][0] = Math.max(out[i][0], p); sum[i] += p * dt; out[i][1] = Math.max(out[i][1], sum[i]); }
        }
        return out;
    }
    public static void main(String[] a) throws IOException {
        int k = Integer.parseInt(a[0]); double dx = Double.parseDouble(a[1]);
        double[] c = CHARGES[k];
        List<double[]> at = places(c);
        double[][] with = run(Shade::hull, dx, c, at, .075), open = run((x, y, z) -> false, dx, c, at, .075);
        try (PrintWriter p = new PrintWriter(a[2])) { for (int i = 0; i < at.size(); i++) p.printf(Locale.ROOT, "%.0f %.3f %.3f %.3f %.4f %.4f %.0f %.2f%n", at.get(i)[0], at.get(i)[1], at.get(i)[2], at.get(i)[3], with[i][0] / open[i][0], with[i][1] / open[i][1], open[i][0], open[i][1]); }
    }
}
