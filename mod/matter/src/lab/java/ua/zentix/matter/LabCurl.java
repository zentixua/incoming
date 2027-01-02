package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How long a curl of a given size lives in the engine's air. The curl is Hill's vortex, a ring that fills a ball and carries itself along unchanged for ever in air without friction, so all it loses is the solver's doing.
 */
final class LabCurl {
    private LabCurl() {}

    /** {@code cells=6} its radius in cells, {@code speed=10} m/s, {@code level=3}, {@code dt=.05}, {@code wind=0} m/s that carries it over the cells, {@code turns=12} till when, a turn being the time it goes by its radius. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        int level = (int) f(set, "level", 3); float h = MatterGrid.ACROSS[level], r = (float) f(set, "cells", 6) * h, v = (float) f(set, "speed", 10), dt = (float) f(set, "dt", .05), y = 5000, wind = (float) f(set, "wind", 0);
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.game = true; w.hills = (x, z) -> 0; MatterLab lab = new MatterLab(w, (int) f(set, "slots", 448), out); MatterEngine e = lab.engine;
        e.law.finest = level; e.law.few = 1 << 20; e.law.angle = .02f; e.law.calmClean = e.law.calmMatter = 1e9f; e.law.windX = wind / (float) Math.pow(10, .15); e.law.windHeight = 10; e.law.windZ = 0; for (double[] a : e.gusts.a) Arrays.fill(a, 0);
        e.eye(0, y, h / .03f);
        double big = 2.5 * r, soot = 2e-2 * 4 / 3. * Math.PI * big * big * big;
        e.step(dt, List.of(new Release(0, y, 0, Shape.ball(0, 0, 0, (float) big), new Amounts(soot, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false))); e.work(1);
        add(e, 0, y, 0, r, v, false); double[] first = null; double turn = r / v, next = 0, began = e.time(); double[] half = {-1, -1, -1}; long t0 = System.nanoTime(); int steps = 0;
        while (true) {
            double t = e.time() - began; if (t >= next) {
                double[] is = of(e, level); if (t > 0 && first == null) first = is; if (first != null) { for (int i = 0; i < 3; i++) if (half[i] < 0 && is[i] < .5 * first[i]) half[i] = t;
                    System.out.printf(Locale.ROOT, "CURL %.2f s, %.2f turns: energy %.3f enstrophy %.3f fastest %.3f, at %.1f up %.1f radii; missing %.4f; bricks %s, %.1f s%n", t, t / turn, is[0] / first[0], is[1] / first[1], is[2] / first[2], is[3] / r, (is[4] - y) / r, e.missing(1), Arrays.toString(e.bricksByLevel()), (System.nanoTime() - t0) / 1e9); next += Math.max(turn / 2, dt); } else if (t == 0) next = dt / 2;
                if (t > f(set, "turns", 12) * turn) break;
            }
            e.step(dt, List.of()); e.work(1); steps++;
        }
        System.out.printf(Locale.ROOT, "CURL of %.1f cells' radius, %.3f cells a step: half its energy after %s, half its enstrophy after %s, half its speed after %s; %d steps%n", r / h, v * dt / h, told(half[0], turn), told(half[1], turn), told(half[2], turn), steps); e.close(); return true;
    }

    private static String told(double t, double turn) { return t < 0 ? "the end" : String.format(Locale.ROOT, "%.1f s (%.1f turns)", t, t / turn); }
    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }

    /** The curl's air at a point {@code x y z} away from its middle, over its speed, in the air it stands in. */
    private static double hill(double x, double y, double z, int a) {
        double r = x * x + y * y + z * z; if (r < 1) return a == 1 ? 1 + 1.5 * (1 - 2 * (x * x + z * z) - y * y) : 1.5 * y * (a == 0 ? x : z);
        double s = Math.sqrt(r), n = .5 / (r * s); return a == 1 ? n * (3 * y * y / r - 1) : n * 3 * y * (a == 0 ? x : z) / r;
    }

    /** Adds such a curl of radius {@code r}, m, that goes up by {@code v} m/s ({@code flat}: along x) to the air of every brick. */
    static void add(MatterEngine e, double x, double y, double z, double r, double v, boolean flat) {
        int P = MatterEngine.PAD, W = e.ax * P, H = e.ay * P; FloatBuffer u = read(e.u);
        for (Brick b : e.grid.at) if (b != null) {
            double w = MatterGrid.ACROSS[b.level], up = MatterGrid.UP[b.level]; int[] o = {b.slot % e.ax * P, b.slot / e.ax % e.ay * P, b.slot / (e.ax * e.ay) * P};
            for (int k = -1; k < 17; k++) for (int j = -1; j < 17; j++) for (int i = -1; i < 17; i++) {
                int at = 4 * (((o[2] + k + 1) * H + o[1] + j + 1) * W + o[0] + i + 1); double[] p = {((b.x * 16 + i + .5) * w - x) / r, ((b.y * 16 + j + .5) * up - y) / r, ((b.z * 16 + k + .5) * w - z) / r};
                for (int a = 0; a < 3; a++) { double[] q = p.clone(); q[a] -= .5 * (a == 1 ? up : w) / r; double more = flat ? hill(q[1], q[0], q[2], a == 0 ? 1 : a == 1 ? 0 : 2) : hill(q[0], q[1], q[2], a); u.put(at + a, (float) (u.get(at + a) + v * more)); }
            }
        }
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, W, H, e.az * P, GL11C.GL_RGBA, GL11C.GL_FLOAT, u); if (e.maps != null) e.maps.anew();
    }

    static FloatBuffer read(int t) {
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t); int n = 4; for (int q : new int[]{GL11C.GL_TEXTURE_WIDTH, GL11C.GL_TEXTURE_HEIGHT, GL12C.GL_TEXTURE_DEPTH}) n *= GL11C.glGetTexLevelParameteri(GL12C.GL_TEXTURE_3D, 0, q);
        FloatBuffer to = BufferUtils.createFloatBuffer(n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, to); return to;
    }

    /** Energy, enstrophy and the fastest air of the cells of one level less the wind, and where the middle of the enstrophy is. */
    private static double[] of(MatterEngine e, int level) {
        int P = MatterEngine.PAD, W = e.ax * P, H = e.ay * P; FloatBuffer u = read(e.u); double h = MatterGrid.ACROSS[level], energy = 0, whirls = 0, fast = 0, mx = 0, my = 0, wind = e.law.windX * Math.pow(10, .15); int dx = 4, dy = 4 * W, dz = 4 * W * H;
        for (Brick b : e.grid.at) if (b != null && b.level == level) for (int k = 0; k < 16; k++) for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) {
            int c = 4 * (((b.slot / (e.ax * e.ay) * P + k + 1) * H + b.slot / e.ax % e.ay * P + j + 1) * W + b.slot % e.ax * P + i + 1);
            double x = u.get(c) - wind, y = u.get(c + 1), z = u.get(c + 2), q = x * x + y * y + z * z; energy += q; fast = Math.max(fast, q);
            double wx = (u.get(c + 2) - u.get(c - dy + 2)) - (u.get(c + 1) - u.get(c - dz + 1)), wy = (u.get(c) - u.get(c - dz)) - (u.get(c + 2) - u.get(c - dx + 2)), wz = (u.get(c + 1) - u.get(c - dx + 1)) - (u.get(c) - u.get(c - dy)), s = wx * wx + wy * wy + wz * wz;
            whirls += s; mx += s * (b.x * 16 + i) * h; my += s * (b.y * 16 + j) * h;
        }
        return new double[]{energy, whirls, Math.sqrt(fast), mx / whirls, my / whirls};
    }
}
