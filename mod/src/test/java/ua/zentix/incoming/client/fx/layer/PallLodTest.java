package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pall's noise level of detail (fx_pall.glsl coarseAt, pallKept, pallThin): one ray sample stands for a footprint (the
 * pixel across, the step along). Unfiltered, a far sample showed one billow edge of the many it covers, another each frame
 * as the step jitter moved: the far pall shimmered (27 % of far pixels changing per frame) and looked ragged. Fading the
 * billows to their mean density instead stopped the shimmer but made the far pall a dense wall: mean density loses the
 * transmittance the gaps between billows let through. Here a far step's mean transmittance, integrated finely over its
 * footprint, is the truth both have to meet.
 */
class PallLodTest {
    private static final int N = VolumeNoise.SIZE;
    private static final byte[] VOLUME = VolumeNoise.generate(N, 0x9A11L);

    private static String source() throws IOException {
        return Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"));
    }

    private static double constant(String src, String name) {
        Matcher m = Pattern.compile("const float " + name + " = ([0-9.]+);").matcher(src);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }

    private static double voxel(int i, int j, int k, int c) {
        return ((VOLUME[VolumeNoise.CHANNELS * ((Math.floorMod(k, N) * N + Math.floorMod(j, N)) * N + Math.floorMod(i, N)) + c] & 255) + 0.5) / 256.0;
    }

    /** Trilinear, wrapping, at tile position (x, y, z), as the GPU samples the RGB8 volume. */
    private static double channel(double x, double y, double z, int c) {
        double fx = x * N - 0.5, fy = y * N - 0.5, fz = z * N - 0.5;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fy), k = (int) Math.floor(fz);
        double u = fx - i, v = fy - j, w = fz - k, sum = 0;
        for (int d = 0; d < 8; d++) {
            int a = d & 1, b = (d >> 1) & 1, e = d >> 2;
            sum += (a == 1 ? u : 1 - u) * (b == 1 ? v : 1 - v) * (e == 1 ? w : 1 - w) * voxel(i + a, j + b, k + e, c);
        }
        return sum;
    }

    private static double billow(double x, double y, double z) {
        return channel(x, y, z, 0);
    }

    private static double edge(double x, double y, double z) {
        return channel(x * 3.1 + 0.37, y * 3.1, z * 3.1 + 0.71, 1);
    }

    /** The field itself (coarseAt with the whole deviation kept). */
    private static double shape(double x, double y, double z) {
        return VolumeNoise.shape(billow(x, y, z), edge(x, y, z), 0);
    }

    /** The shader's pallKept: kept variance share, (all, along the step alone: no pixel width). */
    private static double[] kept(double w, double a, double l) throws IOException {
        GlslFunction kept = GlslFunction.parse(source(), "pallKept");
        return new double[]{kept.call(Map.of("w", w, "a", a, "l", l)), kept.call(Map.of("w", 0.0, "a", a, "l", l))};
    }

    /** The shader's edge mean, by its numeric mean over a uniform edge channel. */
    @Test
    void edgeMeanIsTheShapesMeanOverItsEdges() throws IOException {
        GlslFunction mean = GlslFunction.parse(source(), "pallEdgeMean");
        for (double r = 0; r <= 1.0001; r += 0.05) {
            double sum = 0;
            int n = 4000;
            for (int i = 0; i < n; i++) sum += VolumeNoise.shape(r, (i + 0.5) / n, 0);
            assertEquals(sum / n, mean.call(Map.of("r", r, "fill", 0.0)), 1e-3, "r " + r);
        }
    }

    /** The shader's variances and integral lengths are the noise's own. */
    @Test
    void scalesAreTheNoisesOwn() throws IOException {
        String src = source();
        GlslFunction mean = GlslFunction.parse(src, "pallEdgeMean");
        Random random = new Random(3);
        int n = 60_000;
        double[] b = new double[n], e = new double[n];
        double sb = 0, sbb = 0, see = 0;
        for (int i = 0; i < n; i++) {
            double x = random.nextDouble(), y = random.nextDouble(), z = random.nextDouble(), r = billow(x, y, z);
            double m = mean.call(Map.of("r", r, "fill", 0.0)), s = VolumeNoise.shape(r, edge(x, y, z), 0);
            b[i] = m;
            e[i] = s - m;
            sb += m;
            sbb += m * m;
            see += e[i] * e[i];
        }
        double mb = sb / n, vb = sbb / n - mb * mb, ve = see / n;
        assertEquals(1, mb, 0.02, "the billows' mean density");
        assertEquals(vb, constant(src, "PALL_BILLOW_VAR"), 0.06 * vb, "billow variance");
        assertEquals(ve, constant(src, "PALL_EDGE_VAR"), 0.08 * ve, "edge variance");
        assertEquals(integralLength(true, mb, vb), constant(src, "PALL_BILLOW_L"), 0.15 * constant(src, "PALL_BILLOW_L"), "billow length");
        assertEquals(integralLength(false, mb, ve), constant(src, "PALL_EDGE_L"), 0.2 * constant(src, "PALL_EDGE_L"), "edge length");
    }

    /** Oblique ray direction (tile axes repeat the tile: a line along one never averages to the field's mean). */
    private static final double DX = 0.83, DY = Math.PI / 10, DZ = Math.sqrt(1 - DX * DX - DY * DY);

    /**
     * Integral length (tile shares) from the variance a box average of length {@code box} keeps along oblique lines, by
     * the shader's law kept = 1/(1 + box/l).
     */
    private static double integralLength(boolean billows, double mean, double variance) throws IOException {
        GlslFunction edgeMean = GlslFunction.parse(source(), "pallEdgeMean");
        double box = billows ? 1.0 : 0.1, s = 0, ss = 0;
        Random random = new Random(9);
        int lines = 1500, samples = 300;
        for (int p = 0; p < lines; p++) {
            double x0 = random.nextDouble(), y0 = random.nextDouble(), z0 = random.nextDouble(), sum = 0;
            for (int i = 0; i < samples; i++) {
                double t = (i + 0.5) / samples * box, x = x0 + t * DX, y = y0 + t * DY, z = z0 + t * DZ;
                double m = edgeMean.call(Map.of("r", billow(x, y, z), "fill", 0.0));
                sum += billows ? m - mean : shape(x, y, z) - m;
            }
            sum /= samples;
            s += sum;
            ss += sum * sum;
        }
        double kept = (ss / lines - (s / lines) * (s / lines)) / variance;
        return box * kept / (1 - kept);
    }

    /**
     * A far step of thick lifted dust (mean optical depth 2 over the step) on a 256-block tile: pixel 8 blocks wide (about
     * 6 km at half resolution), step 300 blocks. Truth: each pixel's transmittance averaged over 6×6 pencils across it, each
     * integrated every half block along the step. A pixel's estimate is a jittered sample (the frames' average) as the
     * shader takes it. Mean over pixels: the filtered sample meets the truth; the unfiltered one is too clear, mean density
     * too dense. Frame to frame, the filtered sample flickers several times less.
     */
    @Test
    void aFarStepKeepsItsMeanTransmittanceAndStopsShimmering() throws IOException {
        farStep(8, 300, 2);
        // a nearer, shorter step; a wide pixel and long step; thick dust over a very long step; thin dust
        farStep(8, 100, 2);
        farStep(30, 600, 2);
        farStep(8, 1000, 4);
        farStep(8, 300, 0.5);
    }

    private static void farStep(double w, double step, double depth) throws IOException {
        String src = source();
        GlslFunction edgeMean = GlslFunction.parse(src, "pallEdgeMean"), thin = GlslFunction.parse(src, "pallThin");
        double tile = 256, sigma = depth / step;
        double lb = tile * constant(src, "PALL_BILLOW_L"), le = tile * constant(src, "PALL_EDGE_L");
        double[] kb = kept(w, step, lb), ke = kept(w, step, le);
        double krb = Math.sqrt(kb[0]), kre = Math.sqrt(ke[0]);
        double lost = constant(src, "PALL_BILLOW_VAR") * (kb[1] - kb[0]) + constant(src, "PALL_EDGE_VAR") * (ke[1] - ke[0]);
        Random random = new Random(5);
        int pixels = 160, pencils = 6, jitters = 48;
        double truth = 0, raw = 0, lod = 0, dense = 0, rawFlicker = 0, lodFlicker = 0;
        for (int p = 0; p < pixels; p++) {
            double x0 = random.nextDouble() * tile, y0 = random.nextDouble() * tile, z0 = random.nextDouble() * tile, t = 0;
            // pencils across the pixel: offsets along two directions across the ray (x, y + z): (−DY, DX, 0)/|.|, (−DX·DZ, −DY·DZ, DX² + DY²)/|.|
            double ua = Math.hypot(DX, DY);
            for (int a = 0; a < pencils; a++) {
                for (int b = 0; b < pencils; b++) {
                    double oa = ((a + 0.5) / pencils - 0.5) * w, ob = ((b + 0.5) / pencils - 0.5) * w, tau = 0;
                    double px = x0 - DY / ua * oa - DX * DZ / ua * ob, py = y0 + DX / ua * oa - DY * DZ / ua * ob, pz = z0 + ua * ob;
                    for (double s = 0.25; s < step; s += 0.5) tau += sigma * 0.5 * shape((px + s * DX) / tile, (py + s * DY) / tile, (pz + s * DZ) / tile);
                    t += Math.exp(-tau);
                }
            }
            truth += t / (pencils * pencils);
            double r1 = 0, r2 = 0, l1 = 0, l2 = 0;
            for (int j = 0; j < jitters; j++) {
                double s0 = (j + random.nextDouble()) / jitters * step;
                double x = (x0 + s0 * DX) / tile, y = (y0 + s0 * DY) / tile, z = (z0 + s0 * DZ) / tile, r = billow(x, y, z);
                double m = edgeMean.call(Map.of("r", r, "fill", 0.0)), s = VolumeNoise.shape(r, edge(x, y, z), 0);
                double filtered = Math.max(1 + (m - 1) * krb + (s - m) * kre, 0);
                double mu = sigma * filtered * step;
                double tr = Math.exp(-sigma * s * step);
                double tl = Math.exp(-mu * thin.call(Map.of("mu", mu, "v", sigma * sigma * step * step * lost)));
                r1 += tr;
                r2 += tr * tr;
                l1 += tl;
                l2 += tl * tl;
            }
            r1 /= jitters;
            l1 /= jitters;
            raw += r1;
            lod += l1;
            rawFlicker += Math.sqrt(Math.max(r2 / jitters - r1 * r1, 0));
            lodFlicker += Math.sqrt(Math.max(l2 / jitters - l1 * l1, 0));
            dense += Math.exp(-depth);
        }
        truth /= pixels;
        raw /= pixels;
        lod /= pixels;
        dense /= pixels;
        String line = String.format(java.util.Locale.ROOT, "pixel %.0f, step %.0f, depth %.1f: truth %.4f, filtered %.4f, unfiltered %.4f, mean density %.4f; flicker %.4f against %.4f",
                w, step, depth, truth, lod, raw, dense, lodFlicker / pixels, rawFlicker / pixels);
        System.out.println("PallLodTest: " + line);
        assertEquals(truth, lod, 0.12 * truth, line);
        assertTrue(Math.abs(lod - truth) < 0.5 * Math.abs(raw - truth), line);
        if (depth >= 1) assertTrue(Math.abs(lod - truth) < 0.5 * Math.abs(dense - truth), line);
        assertTrue(lodFlicker < 0.5 * rawFlicker, line);
    }

    /** Near the camera (a 0.5-block pixel, no step) the footprint keeps the field as it was. */
    @Test
    void nearSamplesAreTheFieldItself() throws IOException {
        String src = source();
        double tile = 256;
        double[] kb = kept(0.5, 0.5, tile * constant(src, "PALL_BILLOW_L")), ke = kept(0.5, 0.5, tile * constant(src, "PALL_EDGE_L"));
        assertTrue(kb[0] > 0.96, "billows keep " + kb[0]);
        assertTrue(ke[0] > 0.6, "edges keep " + ke[0]);
        assertTrue(src.contains("gStep = ds;"), "the ray step tells its length");
    }
}
