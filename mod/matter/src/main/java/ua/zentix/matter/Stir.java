package ua.zentix.matter;

import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL20C;

/**
 * Eddies too small for the cells to keep, as a motion of the matter ({@code ride.csh}, {@code stir.csh}): born of the eddies the cells do hold, weaker by Kolmogorov's law the smaller they are, carried by the gas and turning at their own pace. The air does not know of them.
 * A trial: {@code -Dmatter.small=} its strength, 0 (the default) none of it.
 */
final class Stir {
    static final float STRONG = Float.parseFloat(System.getProperty("matter.small", "0"));
    /** So long a pattern goes with the gas before it is laid anew, s: about until the gas has drawn it out by itself. Nobody sees it, for it is a motion and not a picture. */
    private static final double LASTS = Double.parseDouble(System.getProperty("matter.small.lasts", "8"));
    private static final int SIDE = 64, CELLS = 8;
    private final MatterEngine e; private final MatterGl.Program ride = MatterGl.program("ride"), stir = MatterGl.program("stir");
    private final int[] way, next; private final int psi, churn; final int moved; private final double[] part = {0, .5}; private final float[][] laid = {{.1f, .2f, .3f}, {.6f, .5f, .9f}}; private final Random luck = new Random(3);

    Stir(MatterEngine e) {
        this.e = e; int p = MatterEngine.PAD, k = MatterPicture.NODES, f = MatterGl.RGBA16F; way = new int[2]; next = new int[2];
        for (int i = 0; i < 2; i++) { way[i] = MatterGl.volume(f, e.ax * k, e.ay * k, e.az * k, true); next[i] = MatterGl.volume(f, e.ax * k, e.ay * k, e.az * k, true); }
        psi = MatterGl.volume(f, e.ax * p, e.ay * p, e.az * p, true); moved = MatterGl.volume(f, e.ax * p, e.ay * p, e.az * p, true);
        churn = MatterGl.volume(f, SIDE, SIDE, SIDE, true); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, churn); for (int w : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, w, GL11C.GL_REPEAT);
        GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, SIDE, SIDE, SIDE, GL11C.GL_RGBA, GL11C.GL_FLOAT, churned());
        constants();
    }

    void constants() { e.pictured(ride); e.pictured(stir); }

    /** Gradient noise of three numbers, {@link #CELLS} cells across, whose curl by a fifth of the tile is 1 in the mean. */
    static FloatBuffer churned() {
        int n = SIDE; double[][] v = new double[3][n * n * n]; Random r = new Random(11);
        for (int c = 0; c < 3; c++) {
            double[][] g = new double[CELLS * CELLS * CELLS][3]; for (double[] q : g) { double l; do { l = 0; for (int i = 0; i < 3; i++) { q[i] = r.nextGaussian(); l += q[i] * q[i]; } } while (l < 1e-6); for (int i = 0; i < 3; i++) q[i] /= Math.sqrt(l); }
            for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                double[] p = {(x + .5) * CELLS / n, (y + .5) * CELLS / n, (z + .5) * CELLS / n}; double sum = 0;
                for (int k = 0; k < 8; k++) { double w = 1, dot = 0; int at = 0; int[] o = {k & 1, k >> 1 & 1, k >> 2}, by = {1, CELLS, CELLS * CELLS}; int[] i = new int[3]; for (int a = 0; a < 3; a++) i[a] = (int) Math.floor(p[a]) + o[a]; for (int a = 0; a < 3; a++) at += i[a] % CELLS * by[a];
                    for (int a = 0; a < 3; a++) { double d = p[a] - i[a], t = 1 - Math.abs(d); w *= t * t * t * (t * (6 * t - 15) + 10); dot += d * g[at][a]; } sum += w * dot; }
                v[c][x + n * (y + n * z)] = sum;
            }
        }
        double all = 0, h = 5. / n; for (int z = 0; z < n; z++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) for (int a = 0; a < 3; a++) { int b = (a + 1) % 3, c = (a + 2) % 3; double q = (at(v[c], x, y, z, b, n) - at(v[b], x, y, z, c, n)) / (2 * h); all += q * q; }
        double by = 1 / Math.sqrt(all / (n * n * n)); FloatBuffer to = BufferUtils.createFloatBuffer(4 * n * n * n); for (int i = 0; i < n * n * n; i++) to.put((float) (v[0][i] * by)).put((float) (v[1][i] * by)).put((float) (v[2][i] * by)).put(0); return to.flip();
    }
    /** What stands a place on along {@code a} less what stands a place back. */
    private static double at(double[] v, int x, int y, int z, int a, int n) { int[] p = {x, y, z}, q = {x, y, z}; p[a] = (p[a] + 1) % n; q[a] = (q[a] + n - 1) % n; return v[p[0] + n * (p[1] + n * p[2])] - v[q[0] + n * (q[1] + n * q[2])]; }

    private void bind(int[] into) { MatterGl.read(2, way[0]); MatterGl.read(3, way[1]); MatterGl.read(0, e.u); MatterGl.read(1, e.a); for (int i = 0; i < 2; i++) MatterGl.write(i, into[i], MatterGl.RGBA16F); }

    /** {@code n} new bricks of the bound list go on with what their parents carry. */
    void born(int n) { e.air(ride, 0); ride.i("BIRTH", 1); ride.i("OFS", 0); bind(way); MatterGl.run(n, 1, 1); MatterGl.barrier(); }

    /** The motion that carries this step's matter: {@link #moved}. */
    int step(float dt) {
        float[] anew = new float[2]; for (int k = 0; k < 2; k++) { part[k] += dt / LASTS; if (part[k] >= 1) { part[k] %= 1; anew[k] = 1; for (int i = 0; i < 3; i++) laid[k][i] = luck.nextFloat(); } }
        e.air(ride, dt); ride.i("BIRTH", 0); ride.f2("NEW", anew[0], anew[1]); ride.f("STRONG", STRONG); bind(next); e.over(ride, 1); for (int i = 0; i < 2; i++) { int t = way[i]; way[i] = next[i]; next[i] = t; }
        e.air(stir, dt); bind(new int[]{psi, moved}); MatterGl.read(4, churn); stir.f2("PART", (float) Math.sin(Math.PI * part[0]), (float) Math.sin(Math.PI * part[1]));
        GL20C.glUniform3fv(stir.at("LAID_"), new float[]{laid[0][0], laid[0][1], laid[0][2], laid[1][0], laid[1][1], laid[1][2]});
        stir.i("WHAT", 0); MatterGl.write(0, psi, MatterGl.RGBA16F); e.over(stir, 27); stir.i("WHAT", 1); MatterGl.read(5, psi); MatterGl.write(0, moved, MatterGl.RGBA16F); e.over(stir, 27); return moved;
    }

    /** What the eddies are by level, for the log: bricks, their speed in cells that hold matter, mean and most, m/s. */
    String told() {
        FloatBuffer d = LabRead.volume(way[0]), m = LabRead.volume(e.m); int p = MatterEngine.PAD, k = MatterPicture.NODES, w = e.ax * p, h = e.ay * p; StringBuilder s = new StringBuilder("SMALL");
        for (int l = 0; l < e.grid.deep; l++) {
            double sum = 0, all = 0, most = 0; for (Brick b : e.grid.levels.get(l)) for (int z = 1; z < 9; z++) for (int y = 1; y < 9; y++) for (int x = 1; x < 9; x++) {
                int sx = b.slot % e.ax, sy = b.slot / e.ax % e.ay, sz = b.slot / (e.ax * e.ay); float v = d.get(4 * (((sz * k + z) * e.ay * k + sy * k + y) * e.ax * k + sx * k + x) + 3), load = 0; int i = 4 * (((sz * p + 2 * z - 1) * h + sy * p + 2 * y - 1) * w + sx * p + 2 * x - 1); for (int c = 0; c < 3; c++) load += m.get(i + c);
                if (load * MatterGrid.ACROSS[l] < 1) continue; sum += v; all++; most = Math.max(most, v); }
            if (all > 0) s.append(String.format(java.util.Locale.ROOT, "  L%d %.0f: %.1f, %.1f", l, all, sum / all, most));
        }
        return s.toString();
    }

    void close() { MatterGl.free(way); MatterGl.free(next); MatterGl.free(psi, moved, churn); }

    /** A volume of the card, four numbers a place. */
    static final class LabRead {
        static FloatBuffer volume(int t) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t); int n = 4; for (int q : new int[]{GL11C.GL_TEXTURE_WIDTH, GL11C.GL_TEXTURE_HEIGHT, GL12C.GL_TEXTURE_DEPTH}) n *= GL11C.glGetTexLevelParameteri(GL12C.GL_TEXTURE_3D, 0, q);
            FloatBuffer to = BufferUtils.createFloatBuffer(n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, to); return to;
        }
    }
}
