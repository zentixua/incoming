package ua.zentix.incoming.client.far;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;

import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.BufferedOutputStream;
import java.util.Locale;

/** Review probe (#907): the frame's trails rasterised (SamTrailScreenTest's raster) for a pixel comparison against main. */
class ReviewTrailCostProbeTest {
    static final String OUT = System.getProperty("probe.out", System.getenv().getOrDefault("PROBE_OUT", System.getProperty("java.io.tmpdir")));

    @Test
    void salvoFrames() throws Exception {
        try (StandSalvo s = new StandSalvo()) {
            for (long t = 0; t <= s.window; t++) s.sample(t);
            long[] ns = new long[2];
            double t0 = s.window;
            for (int k = 0; k < 4; k++) {
                double t = t0 + 10 * k;
                s.sample((long) Math.floor(t));
                s.frame(t, ns);
                dump(s.raid.quads, s.raid.view, 1280, 800, "salvo" + k);
            }
        }
    }

    @Test
    void samRaidFrames() throws Exception {
        try (TrailRaid r = new TrailRaid()) {
            long horizon = TrailRaid.LAUNCH + 600;
            for (long t = 0; t <= horizon; t++) r.sample(t);
            Vector3f[] dirs = {new Vector3f(0.6f, 0.15f, 0.8f), new Vector3f(-0.5f, 0.3f, 0.8f), new Vector3f(0.9f, 0.4f, -0.3f), new Vector3f(-0.7f, 0.2f, -0.7f)};
            for (int k = 0; k < dirs.length; k++) {
                r.look(TrailRaid.EYE, dirs[k]);
                r.frame(horizon);
                dump(r.quads, r.view, 960, 540, "sam" + k);
            }
        }
    }

    static void dump(FxQuads buffer, FarView view, int W, int H, String name) throws Exception {
        var field = FxQuads.class.getDeclaredField("stage");
        field.setAccessible(true);
        long data = field.getLong(buffer);
        int quads = buffer.size();
        double[] alpha = new double[W * H];
        double px = view.pixel() * (H == 800 ? 1600.0 / H : 1080.0 / H);
        for (int q = 0; q < quads; q++) {
            double[][] v = new double[4][12];
            long start = data + q * 4L * FxQuads.VERTEX;
            boolean front = true;
            for (int k = 0; k < 4; k++) {
                long p = start + k * (long) FxQuads.VERTEX;
                double x = MemoryUtil.memGetFloat(p), y = MemoryUtil.memGetFloat(p + 4), z = MemoryUtil.memGetFloat(p + 8);
                double d = x * view.forward().x + y * view.forward().y + z * view.forward().z;
                if (d <= 0) { front = false; break; }
                v[k][0] = W / 2.0 - (x * view.left().x + y * view.left().y + z * view.left().z) / (d * px);
                v[k][1] = H / 2.0 - (x * view.up().x + y * view.up().y + z * view.up().z) / (d * px);
                v[k][2] = MemoryUtil.memGetFloat(p + 12);
                v[k][3] = MemoryUtil.memGetFloat(p + 16);
                v[k][4] = (MemoryUtil.memGetByte(p + 23) & 255) / 255.0;
                v[k][5] = 1 / d;
                double tau = RibbonNoise.tau(MemoryUtil.memGetByte(p + 35) & 255);
                int look = MemoryUtil.memGetInt(p + 36);
                v[k][6] = tau;
                v[k][7] = RibbonNoise.edge(tau);
                v[k][8] = MemoryUtil.memGetByte(p + 34) / 127.0;
                v[k][9] = (look & 255) / 255.0;
                v[k][10] = ((look >>> 8) & 0xFFFF) / 20.0;
                v[k][11] = look >>> 24;
            }
            if (!front) continue;
            int kind = MemoryUtil.memGetByte(start + 33);
            double minX = W, minY = H, maxX = 0, maxY = 0;
            for (double[] a : v) {
                minX = Math.min(minX, a[0]); maxX = Math.max(maxX, a[0]);
                minY = Math.min(minY, a[1]); maxY = Math.max(maxY, a[1]);
            }
            FxAtlas.Sprite tile = FxAtlas.glow();
            for (int y = Math.max(0, (int) minY); y <= Math.min(H - 1, (int) maxY + 1); y++) {
                for (int x = Math.max(0, (int) minX); x <= Math.min(W - 1, (int) maxX + 1); x++) {
                    double[] at = interpolate(v[0], v[1], v[2], x + .5, y + .5);
                    if (at == null) at = interpolate(v[0], v[2], v[3], x + .5, y + .5);
                    if (at == null) continue;
                    double u = (at[0] - tile.u0()) / (tile.u1() - tile.u0());
                    double vv = (at[1] - tile.v0()) / (tile.v1() - tile.v0());
                    double tex;
                    if (kind == FxQuads.RIBBON) tex = RibbonNoise.alpha(at[0], at[4], at[3], at[1], at[5], at[6], at[7], (int) Math.round(at[8]));
                    else if (kind > 0) {
                        double r = Math.hypot((u * 2 - 1) * 64 / 63.0, (vv * 2 - 1) * 64 / 63.0);
                        double edge = Math.clamp((1 - r) / .25, 0, 1);
                        tex = Math.exp(-Math.pow(r / .42, 2)) * edge * edge * (3 - 2 * edge) / .997147;
                    } else tex = 1;
                    if (tex < .002) continue;
                    double a = at[2] * tex;
                    int i = y * W + x;
                    alpha[i] = 1 - (1 - alpha[i]) * (1 - a);
                }
            }
        }
        double sum = 0;
        int vis = 0;
        for (double a : alpha) { sum += a; if (a >= 0.02) vis++; }
        System.out.printf(Locale.ROOT, "PROBE %s quads %d alphaSum %.2f visible %d%n", name, quads, sum, vis);
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(OUT + "/" + name + ".bin")))) {
            o.writeInt(W);
            o.writeInt(H);
            for (double a : alpha) o.writeFloat((float) a);
        }
    }

    private static double[] interpolate(double[] a, double[] b, double[] c, double x, double y) {
        double den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1]);
        if (Math.abs(den) < 1e-12) return null;
        double u = ((b[1] - c[1]) * (x - c[0]) + (c[0] - b[0]) * (y - c[1])) / den;
        double v = ((c[1] - a[1]) * (x - c[0]) + (a[0] - c[0]) * (y - c[1])) / den, w = 1 - u - v;
        if (Math.min(u, Math.min(v, w)) < -1e-8) return null;
        double d = u * a[5] + v * b[5] + w * c[5];
        double[] out = new double[a.length - 3];
        for (int i = 2; i < a.length; i++) {
            if (i == 5) continue;
            out[i < 5 ? i - 2 : i - 3] = (u * a[i] * a[5] + v * b[i] * b[5] + w * c[i] * c[5]) / d;
        }
        return out;
    }
}
