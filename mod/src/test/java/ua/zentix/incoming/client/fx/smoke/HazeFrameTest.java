package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

/**
 * Smooth haze CPU side ({@link HazeFrame}), measurement (c) of the review brief: snapshot, merge and tile-binning cost for raids
 * of 100, 400 and 1000 strikes (Shahed-136, cruise missile, Grad in turn, over a 600 m circle, born over the 3 minutes before the
 * frame) at 3 and 6 min, eye 420 m from the raid's middle at 2 m, 2560 × 1600, 70° vertical field. Real model clumps
 * ({@link CloudModel#blobs}) of every settled cloud (past its thermal's top), as {@code FarBlasts} emits them.
 */
class HazeFrameTest {
    static final int W = 2560, H = 1600;

    /** The clumps of one model at age t at (x, y, z), as {@code FarBlasts.Event.emit} hands them to a sink (dust albedo by colour). */
    static void emit(CloudModel model, double t, double x, double y, double z, SmokeGrid.Sink out) {
        float dr = SmokeGrid.dustAlbedo(0.70f), dg = SmokeGrid.dustAlbedo(0.62f), db = SmokeGrid.dustAlbedo(0.50f);
        model.blobs(t, new CloudModel.Blobs() {
            @Override
            public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                out.blob(x + bx, y + by, z + bz, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise);
            }

            @Override
            public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb, double massB,
                             double kelvin, double rise) {
                out.tube(x + ax, y + ay, z + az, sa, sa, 0, massA, x + bx, y + by, z + bz, sb, sb, 0, massB, dr, dg, db, kelvin, rise, sa);
            }
        });
    }

    record Raid(HazeFrame.Snapshot[] snaps, int n, double nanosSnapshots, int staged) {}

    static Raid raid(int strikes, double at, CloudModel[] models) {
        Random r = new Random(strikes * 31L + (long) at);
        HazeFrame.Snapshot[] snaps = new HazeFrame.Snapshot[strikes];
        HazeFrame.Collect in = new HazeFrame.Collect();
        int n = 0, staged = 0;
        long nanos = 0;
        double el = Math.toRadians(40);
        for (int i = 0; i < strikes; i++) {
            CloudModel m = models[i % models.length];
            double age = at - 180 * r.nextDouble(), rad = 300 * Math.sqrt(r.nextDouble()), ang = r.nextDouble() * 2 * Math.PI;
            if (age < m.topSeconds || age >= m.life) continue;
            in.clear();
            long t0 = System.nanoTime();
            emit(m, age, rad * Math.cos(ang), 64, rad * Math.sin(ang), in);
            HazeFrame.Snapshot s = new HazeFrame.Snapshot();
            HazeFrame.source(in, Math.cos(el), Math.sin(el), 0, at, s);
            nanos += System.nanoTime() - t0;
            staged += in.n;
            snaps[n++] = s;
        }
        return new Raid(snaps, n, nanos, staged);
    }

    @Test
    void binningCostAndTileLoad() throws IOException {
        CloudModel[] models = {new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD),
                new CloudModel(BlastSource.of(WeaponType.MISSILE, false), CloudModel.Air.STANDARD),
                new CloudModel(BlastSource.of(WeaponType.ROCKET, false), CloudModel.Air.STANDARD)};
        // eye 420 m south of the middle, 2 m above the 64 m ground, looking north and 3° up
        Matrix4f view = new Matrix4f().lookAt(0, 0, 0, 0, (float) Math.tan(Math.toRadians(3)), 1, 0, 1, 0);
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), (float) W / H, 0.05f, 4096f).mul(view);
        float[] m = new float[16];
        vp.get(m);
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "thermal top (settled from): Shahed %.0f s, missile %.0f s, Grad %.0f s%n",
                models[0].topSeconds, models[1].topSeconds, models[2].topSeconds));
        for (boolean collapse : new boolean[] {true, false}) {
        HazeFrame.COLLAPSE = collapse;
        out.append(collapse ? "one Gaussian per part of a settled cloud (cap, stem, ground layer):\n" : "merge within sigma only:\n");
        out.append("(c) smooth haze CPU per frame (median of 15 after 5 warm-ups; snapshots are refreshed within the 1 ms budget, "
                + "their cost is per cloud refreshed: model emit + snapshot):\n");
        out.append("strikes | at min | settled clouds | staged clumps | snapshot ms/cloud | merged clumps | merge ms | bin ms | mean list | "
                + "tiles full (of 16000) | depth dropped\n");
        for (double at : new double[] {180, 360}) {
            for (int strikes : new int[] {100, 400, 1000}) {
                Raid raid = raid(strikes, at, models);
                HazeFrame f = new HazeFrame();
                long[] merge = new long[15], bin = new long[15];
                for (int k = 0; k < 20; k++) {
                    f.frame(raid.snaps, raid.n, 0, 66, -420);
                    f.bin(m, W, H);
                    if (k >= 5) {
                        merge[k - 5] = f.nanosMerge;
                        bin[k - 5] = f.nanosBin;
                    }
                }
                Arrays.sort(merge);
                Arrays.sort(bin);
                double lists = 0;
                for (int t = 0; t < f.tilesX * f.tilesY; t++) lists += f.listCount(t);
                out.append(String.format(Locale.ROOT, "%d | %.0f | %d | %d | %.3f | %d | %.2f | %.2f | %.2f | %d | %.4f\n", strikes, at / 60, raid.n,
                        raid.staged, raid.n > 0 ? raid.nanosSnapshots / 1e6 / raid.n : 0, f.clumps(), merge[7] / 1e6, bin[7] / 1e6,
                        lists / (f.tilesX * f.tilesY), f.overfull, f.binned > 0 ? f.dropped / f.binned : 0));
            }
        }
        }
        HazeFrame.COLLAPSE = true;
        HazeRayTest.report("haze-binning.txt", out.toString());
        assertTrue(out.length() > 0);
    }

    @Test
    void mergeKeepsMassAndMoments() {
        // two clumps 0.4 σ apart merge into one of the same mass, centre and second moments
        HazeFrame.Collect in = new HazeFrame.Collect();
        in.segment(0, 9, 0, 0, 0, 0, 20, 5, 0, 1, 0, 0.8f, 0.8f, 0.8f, 288, 0);
        in.segment(8, 11, 0, 0, 0, 0, 20, 5, 0, 3, 0, 0.8f, 0.8f, 0.8f, 288, 0);
        double total = in.c[5] + in.c[HazeFrame.F + 5];
        int n = HazeFrame.merge(in.c, in.n);
        assertEquals(1, n);
        assertEquals(total, in.c[5], 1e-9);
        assertEquals(6, in.c[0], 1e-9);
        assertEquals(10.5, in.c[1], 1e-9);
        // horizontal variance: σ² + spread of centres (x only, halved over two axes): 400 + (0.25·36 + 0.75·4)/2
        assertEquals(400 + (0.25 * 36 + 0.75 * 4) / 2, in.c[3], 1e-9);
        assertEquals(25 + 0.25 * 2.25 + 0.75 * 0.25, in.c[4], 1e-9);
    }

    /**
     * Input for {@code tools/haze_gl.py} (the shipped {@code fx_pall} on llvmpipe against this mirror): the 100-strike raid at
     * 6 min binned for a 640 × 400 frame, and per ray pixel (half resolution, as the pass addresses them) the Java light and
     * transmittance ({@link HazeRay#shade}, light by {@link HazeRay#lit} at the program's default sun and sky), world 5000 m
     * along the view axis behind every pixel.
     */
    @Test
    void dumpForTheShader() throws IOException {
        CloudModel[] models = {new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD),
                new CloudModel(BlastSource.of(WeaponType.MISSILE, false), CloudModel.Air.STANDARD),
                new CloudModel(BlastSource.of(WeaponType.ROCKET, false), CloudModel.Air.STANDARD)};
        int w = 640, h = 400, factor = 2, rw = w / factor, rh = h / factor;
        double up = Math.tan(Math.toRadians(3));
        Matrix4f view = new Matrix4f().lookAt(0, 0, 0, 0, (float) up, 1, 0, 1, 0);
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), (float) w / h, 0.05f, 4096f).mul(view);
        Matrix4f inv = new Matrix4f(vp).invert();
        float[] m = new float[16];
        vp.get(m);
        Raid raid = raid(100, 360, models);
        HazeFrame f = new HazeFrame();
        f.frame(raid.snaps, raid.n, 0, 66, -420);
        f.bin(m, w, h);
        double fl = Math.sqrt(1 + up * up);
        double[] forward = {0, up / fl, 1 / fl};
        float[] expected = new float[rw * rh * 4];
        float[] c = new float[f.count * HazeRay.STRIDE], j = new float[f.count * 3];
        int[] list = new int[HazeFrame.PER_TILE];
        double[] out = new double[4], lit = new double[3], d = new double[3];
        for (int py = 0; py < rh; py++) {
            for (int px = 0; px < rw; px++) {
                int fx = (int) ((px + 0.5) * factor), fy = (int) ((py + 0.5) * factor);
                float nx = (fx + 0.5f) / w * 2 - 1, ny = (fy + 0.5f) / h * 2 - 1;
                org.joml.Vector4f far = inv.transform(new org.joml.Vector4f(nx, ny, 1, 1));
                double dx = far.x / far.w, dy = far.y / far.w, dz = far.z / far.w, dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
                d[0] = dx / dl;
                d[1] = dy / dl;
                d[2] = dz / dl;
                double axis = Math.max(d[0] * forward[0] + d[1] * forward[1] + d[2] * forward[2], 1e-3);
                int tile = (fy / f.tileSize) * f.tilesX + fx / f.tileSize, base = f.tileRow * HazeFrame.WIDTH * 4 + tile * HazeFrame.PER_TILE, n = 0;
                for (int q = 0; q < HazeFrame.PER_TILE; q++) {
                    float id = f.texels[base + q];
                    if (id < -0.5f) continue;
                    int k = (int) id, tx = k * HazeFrame.CLUMP_TEXELS * 4;
                    for (int a = 0; a < 3; a++) c[n * 6 + a] = f.texels[tx + a];
                    c[n * 6 + 3] = f.texels[tx + 3];
                    c[n * 6 + 4] = f.texels[tx + 4];
                    c[n * 6 + 5] = f.texels[tx + 5];
                    double[] alb = {f.texels[tx + 8], f.texels[tx + 9], f.texels[tx + 10]};
                    HazeRay.lit(alb, f.texels[tx + 6], f.texels[tx + 12], f.texels[tx + 13], f.texels[tx + 14], f.texels[tx + 15], d,
                            new double[] {0, 1, 0}, true, new double[] {1, 1, 1}, new double[] {0.5, 0.6, 0.8}, lit);
                    for (int a = 0; a < 3; a++) j[n * 3 + a] = (float) (alb[a] * lit[a]);
                    list[n] = n;
                    n++;
                }
                HazeRay.shade(c, j, list, n, 0, 0, 0, d[0], d[1], d[2], 0, 5000 / axis, out);
                int at = (py * rw + px) * 4;
                for (int a = 0; a < 4; a++) expected[at + a] = (float) out[a];
            }
        }
        java.nio.file.Path dir = java.nio.file.Path.of("build/reports/haze-gl");
        java.nio.file.Files.createDirectories(dir);
        int rows = f.tileRow + (f.tilesX * f.tilesY * 4 + HazeFrame.WIDTH - 1) / HazeFrame.WIDTH;
        write(dir.resolve("texels.f32"), f.texels, rows * HazeFrame.WIDTH * 4);
        write(dir.resolve("expected.f32"), expected, expected.length);
        float[] im = new float[16];
        inv.get(im);
        StringBuilder meta = new StringBuilder("{");
        meta.append(String.format(Locale.ROOT, "\"w\": %d, \"h\": %d, \"factor\": %d, \"rows\": %d, \"count\": %d, \"tilesX\": %d, \"tileSize\": %d, "
                + "\"tileRow\": %d, \"scene\": 5000, \"forward\": [%f, %f, %f], \"inverse\": %s}", w, h, factor, rows, f.count, f.tilesX, f.tileSize,
                f.tileRow, forward[0], forward[1], forward[2], Arrays.toString(im)));
        java.nio.file.Files.writeString(dir.resolve("meta.json"), meta.toString());
        assertTrue(f.count > 0);
    }

    static void write(java.nio.file.Path file, float[] v, int n) throws IOException {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(n * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < n; i++) b.putFloat(v[i]);
        java.nio.file.Files.write(file, b.array());
    }
}
