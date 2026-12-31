package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.util.Locale;

/** How far the air of a great cloud's cap has taken on the eddies it is given ({@code eddies.glsl}): its motion less the mean round the axis, beside theirs; and how thick its smoke is, a cell of it. */
final class LabEddies {
    private static final int ROUND = 24;

    static void of(MatterEngine e, double t) {
        int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(4 * W * H * e.az * MatterEngine.PAD); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
        byte[] kept = Eddies.load(); double r0 = e.whole[3], high = e.rolls[3], rise = e.rolls[1], turn = e.turns[0], c = Math.cos(turn), s = Math.sin(turn), ab = 0, aa = 0, bb = 0; int n = 0; java.util.TreeMap<Float, Integer> cells = new java.util.TreeMap<>(); java.util.List<Double> thick = new java.util.ArrayList<>();
        float[] matter = new float[W * H * e.az * MatterEngine.PAD]; java.nio.FloatBuffer half = org.lwjgl.system.MemoryUtil.memAllocFloat(4 * matter.length);
        for (int k = 0; k < 2; k++) { GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, k == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, half); for (int i = 0; i < matter.length; i++) matter[i] += k == 0 ? half.get(4 * i) + half.get(4 * i + 1) + half.get(4 * i + 2) : half.get(4 * i) + half.get(4 * i + 1); }
        org.lwjgl.system.MemoryUtil.memFree(half);
        for (double y = -.3; y <= .9; y += .15) for (double r = .15; r <= .95; r += .1) {
            if (r * r + y * y > 1) continue; double[][] air = new double[ROUND][], given = new double[ROUND][];
            for (int i = 0; i < ROUND; i++) {
                double a = 2 * Math.PI * i / ROUND, x = r * Math.cos(a), z = r * Math.sin(a); float[] u = at(e, all, W, H, e.whole[0] + x * r0, e.whole[1] + y * high, e.whole[2] + z * r0); if (u == null) { air = null; break; }
                cells.merge(u[3], 1, Integer::sum); thick.add((double) (matter[(int) u[4]] * u[3])); air[i] = new double[]{(u[0] * Math.cos(a) + u[2] * Math.sin(a)) / rise * high / r0, u[1] / rise, (u[2] * Math.cos(a) - u[0] * Math.sin(a)) / rise * high / r0};
                double[] v = eddy(kept, c * x - s * z, y, s * x + c * z, e.risen[0] / .2); double vx = c * v[0] + s * v[2], vz = c * v[2] - s * v[0]; given[i] = new double[]{vx * Math.cos(a) + vz * Math.sin(a), v[1], vz * Math.cos(a) - vx * Math.sin(a)};
            }
            if (air == null) continue;
            for (int k = 0; k < 3; k++) { double p = 0, q = 0; for (int i = 0; i < ROUND; i++) { p += air[i][k] / ROUND; q += given[i][k] / ROUND; } for (int i = 0; i < ROUND; i++) { double f = air[i][k] - p, g = given[i][k] - q; ab += f * g; aa += f * f; bb += g * g; n++; } }
        }
        org.lwjgl.system.MemoryUtil.memFree(all);
        System.out.printf(Locale.ROOT, "EDDIES %.1f s: %.2f of the way, risen %.2f radii; the air's own unevenness %.2f of the rise a way, that of the eddies %.2f; it follows them by %.2f of their strength, alike by %.2f; cells %s, optical depth of one P10 %.2f P50 %.2f P90 %.2f%n", t, e.swirls[0], e.risen[0], Math.sqrt(aa / n), Math.sqrt(bb / n), ab / bb, ab / Math.sqrt(aa * bb), cells, of(thick, .1), of(thick, .5), of(thick, .9));
    }

    private static double of(java.util.List<Double> all, double share) { if (all.isEmpty()) return 0; all.sort(null); return all.get((int) (share * (all.size() - 1))); }

    private static double[] eddy(byte[] all, double x, double y, double z, double t) {
        double[] v = new double[3]; int f = (int) Math.floor(t), n = Eddies.SIDE; double[] p = {(x / 3.2 + .5) * n - .5, (y / 3.2 + .5) * n - .5, (z / 3.2 + .5) * n - .5};
        for (int k = 0; k < 16; k++) { double w = (k & 8) == 0 ? 1 - (t - f) : t - f; int[] at = new int[3]; for (int a = 0; a < 3; a++) { int i = (int) Math.floor(p[a]), o = k >> a & 1; w *= o == 0 ? 1 - (p[a] - i) : p[a] - i; at[a] = Math.clamp(i + o, 0, n - 1); }
            int i = 3 * ((((f + (k >> 3)) % Eddies.FRAMES * n + at[2]) * n + at[1]) * n + at[0]); for (int a = 0; a < 3; a++) v[a] += w * all[i + a] / 63.5; }
        return v;
    }

    /** The air of the cell there, its walls' speeds as they stand, and how wide it is; null: no brick. */
    private static float[] at(MatterEngine e, java.nio.FloatBuffer all, int W, int H, double x, double y, double z) {
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            double w = MatterGrid.ACROSS[l], h = MatterGrid.UP[l]; int cx = (int) Math.floor(x / w), cy = (int) Math.floor(y / h), cz = (int) Math.floor(z / w); Brick b = e.grid.get(l, cx >> 4, cy >> 4, cz >> 4); if (b == null) continue;
            int i = 4 * (b.slot % e.ax * MatterEngine.PAD + (cx & 15) + 1 + W * (b.slot / e.ax % e.ay * MatterEngine.PAD + (cy & 15) + 1 + H * (b.slot / (e.ax * e.ay) * MatterEngine.PAD + (cz & 15) + 1))); return new float[]{all.get(i), all.get(i + 1), all.get(i + 2), (float) w, i / 4};
        }
        return null;
    }
}
