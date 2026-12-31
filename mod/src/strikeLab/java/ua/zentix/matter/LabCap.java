package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.util.Locale;

/**
 * The lobes of a great cloud's cap in its matter, without the drawn detail: how far out its skin stands by the way from the cap's middle, a place every {@link #STEP} degrees from {@link #LOW} to {@link #HIGH} over its waist.
 * Told by size: a lobe is as wide as half a wave round the cap, and {@code relief} is how much of the radius the skin goes out and in by waves of so many round it.
 */
record LabCap(double t, double radius, double[] relief, int lobes, double uneven) {
    private static final int STEP = 4, LOW = -10, HIGH = 62, ROUND = 360 / STEP, ROWS = (HIGH - LOW) / STEP + 1;
    /** Waves round the waist that part the bands: great lobes, middling, small. */
    private static final int[] BANDS = {3, 8, 14, 24};
    /** A lobe stands out over the creases round it by this share of the radius at least. */
    private static final double STANDS = .04;

    /** Relief by lobes a sixteenth to a third of the way round, of the radius: what is seen as lobes from afar. */
    double great() { return Math.hypot(relief[0], relief[1]); }

    static LabCap of(MatterEngine e, double t) {
        int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; float[] sum = new float[W * H * e.az * MatterEngine.PAD]; java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(4 * sum.length);
        for (int half = 0; half < 2; half++) { GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all); for (int i = 0; i < sum.length; i++) sum[i] += half == 0 ? all.get(4 * i) + all.get(4 * i + 1) + all.get(4 * i + 2) : all.get(4 * i); }
        org.lwjgl.system.MemoryUtil.memFree(all);
        double x0 = e.whole[0], y0 = e.whole[1], z0 = e.whole[2], r0 = e.whole[3], high = e.rolls[3]; double[][] out = new double[ROWS][ROUND];
        for (int j = 0; j < ROWS; j++) for (int i = 0; i < ROUND; i++) {
            double up = Math.toRadians(LOW + j * STEP), a = Math.toRadians(i * STEP), dx = Math.cos(up) * Math.cos(a), dy = Math.sin(up), dz = Math.cos(up) * Math.sin(a), way = r0 / 64, deep = 0, s = 2 * r0;
            while (s > .2 * r0 && deep < 1) { deep += at(e, sum, W, H, x0 + dx * s, y0 + dy * s * high / r0, z0 + dz * s) * way; s -= way; } out[j][i] = s;
        }
        double[] by = new double[BANDS.length - 1]; double mean = 0, many = 0; double[][] smooth = new double[ROWS][ROUND];
        for (int j = 0; j < ROWS; j++) {
            double cos = Math.cos(Math.toRadians(LOW + j * STEP)), row = 0; for (double v : out[j]) row += v / ROUND; mean += row * cos; many += cos;
            for (int m = 1; m <= ROUND / 2 - 1; m++) {
                double c = 0, s = 0; for (int i = 0; i < ROUND; i++) { double a = 2 * Math.PI * m * i / ROUND; c += out[j][i] / row * Math.cos(a); s += out[j][i] / row * Math.sin(a); } c *= 2. / ROUND; s *= 2. / ROUND;
                double round = m / cos; for (int k = 0; k < by.length; k++) if (round >= BANDS[k] && round < BANDS[k + 1]) by[k] += cos * (c * c + s * s) / 2;
                if (round >= BANDS[0] && round < BANDS[2]) for (int i = 0; i < ROUND; i++) { double a = 2 * Math.PI * m * i / ROUND; smooth[j][i] += c * Math.cos(a) + s * Math.sin(a); }
            }
        }
        for (int k = 0; k < by.length; k++) by[k] = Math.sqrt(by[k] / many);
        java.util.List<Double> tall = new java.util.ArrayList<>();
        for (int j = 1; j < ROWS - 1; j++) for (int i = 0; i < ROUND; i++) {
            double v = smooth[j][i], low = v; boolean most = v > STANDS / 2; for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { int q = j + a; if (q < 0 || q >= ROWS) continue; double o = smooth[q][Math.floorMod(i + b, ROUND)]; low = Math.min(low, o); if (Math.abs(a) < 3 && Math.abs(b) < 3 && o > v) most = false; }
            if (most && v - low > STANDS) tall.add(v - low);
        }
        double a = tall.stream().mapToDouble(v -> v).average().orElse(0), s = Math.sqrt(tall.stream().mapToDouble(v -> (v - a) * (v - a)).average().orElse(0));
        LabCap c = new LabCap(t, mean / many, by, tall.size(), a > 0 ? s / a : 0); System.out.println(c); return c;
    }

    private static double at(MatterEngine e, float[] sum, int W, int H, double x, double y, double z) {
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            double w = MatterGrid.ACROSS[l], h = MatterGrid.UP[l]; int cx = (int) Math.floor(x / w), cy = (int) Math.floor(y / h), cz = (int) Math.floor(z / w); Brick b = e.grid.get(l, cx >> 4, cy >> 4, cz >> 4); if (b == null) continue;
            // between the middles of the cells evenly; a brick's apron holds what is beside it
            double fx = x / w - 16 * b.x + .5, fy = y / h - 16 * b.y + .5, fz = z / w - 16 * b.z + .5, v = 0; int ix = (int) fx, iy = (int) fy, iz = (int) fz; fx -= ix; fy -= iy; fz -= iz;
            for (int k = 0; k < 8; k++) v += ((k & 1) == 0 ? 1 - fx : fx) * ((k & 2) == 0 ? 1 - fy : fy) * ((k & 4) == 0 ? 1 - fz : fz)
                    * sum[b.slot % e.ax * MatterEngine.PAD + ix + (k & 1) + W * (b.slot / e.ax % e.ay * MatterEngine.PAD + iy + (k >> 1 & 1) + H * (b.slot / (e.ax * e.ay) * MatterEngine.PAD + iz + (k >> 2)))]; return v;
        }
        return 0;
    }

    /**
     * The air of the cap at so many of its radii from the middle: how fast it goes off its own mean round the axis, m/s across, along and up (what turns by itself there), and the shear that cells of each size see, 1/s.
     */
    static void air(MatterEngine e, double t) {
        int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; float[] u = new float[4 * W * H * e.az * MatterEngine.PAD]; java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(u.length); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all); all.get(0, u); org.lwjgl.system.MemoryUtil.memFree(all);
        double x0 = e.whole[0], y0 = e.whole[1], z0 = e.whole[2], r0 = e.whole[3], high = e.rolls[3]; StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "AIR %.1f s, rises %.0f m/s:", t, e.rolls[1]));
        for (double out : new double[]{.6, .9, 1.1}) {
            double[] off = new double[3], shear = new double[MatterGrid.LEVELS]; int[] many = new int[MatterGrid.LEVELS]; int n = 0;
            for (int up = LOW; up <= HIGH; up += 12) {
                double[][] v = new double[ROUND][]; double[] mean = new double[3]; double a = Math.toRadians(up);
                for (int i = 0; i < ROUND; i++) {
                    double b = Math.toRadians(i * STEP), c = Math.cos(b), d = Math.sin(b), x = x0 + out * r0 * Math.cos(a) * c, y = y0 + out * high * Math.sin(a), z = z0 + out * r0 * Math.cos(a) * d; double[] w = speed(e, u, W, H, 0, x, y, z);
                    v[i] = new double[]{w[0] * c + w[2] * d, w[2] * c - w[0] * d, w[1]}; for (int k = 0; k < 3; k++) mean[k] += v[i][k] / ROUND;
                    for (int l = 3; l < MatterGrid.LEVELS; l++) { double g = shear(e, u, W, H, l, x, y, z); if (g >= 0) { shear[l] += g; many[l]++; } }
                }
                for (double[] w : v) { for (int k = 0; k < 3; k++) off[k] += (w[k] - mean[k]) * (w[k] - mean[k]); n++; }
            }
            s.append(String.format(Locale.ROOT, " | at %.1f off its mean %.1f %.1f %.1f, shear", out, Math.sqrt(off[0] / n), Math.sqrt(off[1] / n), Math.sqrt(off[2] / n)));
            for (int l = 3; l < MatterGrid.LEVELS; l++) if (many[l] > 0) s.append(String.format(Locale.ROOT, " %.0f m %.3f", MatterGrid.ACROSS[l], shear[l] / many[l]));
        }
        System.out.println(s);
    }

    /** The air's speed in the finest cells there are from level {@code from} on; exact at the cells' faces. */
    private static double[] speed(MatterEngine e, float[] u, int W, int H, int from, double x, double y, double z) {
        for (int l = from; l < MatterGrid.LEVELS; l++) {
            double w = MatterGrid.ACROSS[l], h = MatterGrid.UP[l]; Brick b = e.grid.get(l, (int) Math.floor(x / w) >> 4, (int) Math.floor(y / h) >> 4, (int) Math.floor(z / w) >> 4); if (b == null) { if (from > 0) return null; continue; }
            double[] r = new double[3]; for (int a = 0; a < 3; a++) {
                double fx = x / w - 16 * b.x + (a == 0 ? 1 : .5), fy = y / h - 16 * b.y + (a == 1 ? 1 : .5), fz = z / w - 16 * b.z + (a == 2 ? 1 : .5); int ix = Math.min((int) fx, 16), iy = Math.min((int) fy, 16), iz = Math.min((int) fz, 16); fx -= ix; fy -= iy; fz -= iz;
                for (int k = 0; k < 8; k++) r[a] += ((k & 1) == 0 ? 1 - fx : fx) * ((k & 2) == 0 ? 1 - fy : fy) * ((k & 4) == 0 ? 1 - fz : fz)
                        * u[4 * (b.slot % e.ax * MatterEngine.PAD + ix + (k & 1) + W * (b.slot / e.ax % e.ay * MatterEngine.PAD + iy + (k >> 1 & 1) + H * (b.slot / (e.ax * e.ay) * MatterEngine.PAD + iz + (k >> 2)))) + a];
            } return r;
        }
        return new double[3];
    }

    private static double shear(MatterEngine e, float[] u, int W, int H, int l, double x, double y, double z) {
        double[][] g = new double[3][3]; for (int i = 0; i < 3; i++) { double h = i == 1 ? MatterGrid.UP[l] : MatterGrid.ACROSS[l], dx = i == 0 ? h : 0, dy = i == 1 ? h : 0, dz = i == 2 ? h : 0; double[] a = speed(e, u, W, H, l, x + dx, y + dy, z + dz), b = speed(e, u, W, H, l, x - dx, y - dy, z - dz); if (a == null || b == null) return -1; for (int k = 0; k < 3; k++) g[i][k] = (a[k] - b[k]) / (2 * h); }
        double third = (g[0][0] + g[1][1] + g[2][2]) / 3, all = 0; for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) { double s = .5 * (g[i][k] + g[k][i]) - (i == k ? third : 0); all += 2 * s * s; } return Math.sqrt(all);
    }

    @Override public String toString() { return String.format(Locale.ROOT, "CAP %.1f s: radius %.0f m, relief %.3f great, %.3f middling, %.3f small of it; %d lobes, uneven by %.2f", t, radius, relief[0], relief[1], relief[2], lobes, uneven); }
}
