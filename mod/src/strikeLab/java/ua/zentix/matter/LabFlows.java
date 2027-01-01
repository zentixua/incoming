package ua.zentix.matter;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Whether the drawn lumps go on: from solution to solution each lump is followed back the way it says it went, and what stood there is compared with it. Another piece of the noise there is a lump that was exchanged in place, whatever did it.
 * Beside it by how much the gas slides through its lumps. By the amount of matter, a second.
 */
final class LabFlows {
    /** Bricks as they were: their numbers change hands. */
    private record Was(int level, int x, int y, int z, int slot) {}
    private final MatterEngine e; private FloatBuffer near, far; private java.util.Map<Long, Was> bricks = new java.util.HashMap<>(); private double time = Double.NaN;
    /** Of each solution: matter that has another piece, the slide of the rest in cells, both a second. */
    final List<double[]> all = new ArrayList<>();

    LabFlows(MatterEngine e) { this.e = e; }

    private static long key(int l, int x, int y, int z) { return ((long) l << 57) ^ ((long) (x & 0x7ffff) << 38) ^ ((long) (y & 0x7ffff) << 19) ^ (z & 0x7ffff); }
    private int node(int slot, int x, int y, int z) { return 4 * (((slot / (e.ax * e.ay) * 10 + z) * e.ay * 10 + slot / e.ax % e.ay * 10 + y) * e.ax * 10 + slot % e.ax * 10 + x); }
    private static double way(float v, float cell) { return (Math.round(v * 65535) - 32768) * cell / 2048.; }
    private static double place(float v, float cell) { return Math.round(v * 65535) * cell / 64.; }

    /** Another solution is there. */
    void look() {
        if (e.time == time) return; double dt = e.time - time; FloatBuffer n = LabMushroom.volume(e.picture.carried[0]), f = LabMushroom.volume(e.picture.carried[1]), u = LabMushroom.volume(e.u), go = LabMushroom.volume(e.picture.carried[2]), m = LabMushroom.volume(e.m), m2 = LabMushroom.volume(e.n);
        int P = MatterEngine.PAD; double load = 0, other = 0, slide = 0;
        if (!Double.isNaN(time)) for (Brick b : e.grid.at) if (b != null && b.kids == 0) {
            float across = MatterGrid.ACROSS[b.level], up = MatterGrid.UP[b.level]; float[] h = {across, up, across}; int[] at = {b.x, b.y, b.z};
            for (int k = 1; k < 9; k++) for (int j = 1; j < 9; j++) for (int i = 1; i < 9; i++) {
                int c = 4 * (((b.slot / (e.ax * e.ay) * P + 2 * k) * e.ay * P + b.slot / e.ax % e.ay * P + 2 * j) * e.ax * P + b.slot % e.ax * P + 2 * i); double w = m.get(c) + m.get(c + 1) + m.get(c + 2) + m2.get(c) + m2.get(c + 1); if (w * across < .01) continue;
                int[] q = {i, j, k}; int g = node(b.slot, i, j, k); double[] x = new double[3]; int[] low = new int[3], home = new int[3]; for (int a = 0; a < 3; a++) { x[a] = 2 * q[a] - 1 - go.get(g + a) * dt / h[a]; home[a] = (int) Math.floor(x[a] / 16); low[a] = (int) Math.floor((x[a] - 16 * home[a] + 1) / 2); }
                Was was = bricks.get(key(b.level, at[0] + home[0], at[1] + home[1], at[2] + home[2])); if (was == null) continue;
                double best = 1e9; double[] then = new double[3];
                for (int o = 0; o < 8; o++) {
                    int[] v = {low[0] + (o & 1), low[1] + (o >> 1 & 1), low[2] + (o >> 2)}; int t = node(was.slot, v[0], v[1], v[2]); if (near.get(t + 3) < .5) continue; double d = 0; double[] y = new double[3];
                    for (int a = 0; a < 3; a++) { double s = (x[a] - 16 * home[a] - 2 * v[a] + 1) * h[a] - way(near.get(t + a), across); d += s * s; y[a] = place(far.get(t + a), across) + (a == 1 ? s * (1 - far.get(t + 3)) : s); }
                    if (d < best) { best = d; then = y; }
                }
                int t = g; double off = 0, by = 0, round = 1024 * across; for (int a = 0; a < 3; a++) { double s = -way(n.get(t + a), across), d = place(f.get(t + a), across) + (a == 1 ? s * (1 - f.get(t + 3)) : s) - then[a]; d -= round * Math.rint(d / round); off += d * d; d = u.get(c + a) - go.get(g + a); by += d * d; }
                off = Math.sqrt(off) / across; w *= across * across * up; load += w; if (off > .5) other += w; slide += w * Math.sqrt(by) / across;
            }
        }
        if (load > 0) all.add(new double[]{other / load / dt, slide / load, e.time});
        near = n; far = f; bricks = new java.util.HashMap<>(); for (Brick b : e.grid.at) if (b != null) bricks.put(key(b.level, b.x, b.y, b.z), new Was(b.level, b.x, b.y, b.z, b.slot)); time = e.time;
    }

    /** The share of the matter that had its lumps exchanged a second, in the mean. */
    double told() {
        double other = 0, slide = 0, most = 0; for (double[] a : all) { other += a[0] / all.size(); slide += a[1] / all.size(); most = Math.max(most, a[0]); }
        System.out.printf(Locale.ROOT, "lumps: %.1f %% of the matter has another piece of the noise a second, at most %.1f; the gas slides through them by %.2f cells a second; %d solutions%n", 100 * other, 100 * most, slide, all.size()); return other;
    }
}
