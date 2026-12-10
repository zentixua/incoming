package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pall's coarse billows show only while a pixel resolves them (fx_pall.glsl coarseAt), at the noise's own feature sizes.
 * The noise volume has no mipmaps: a ray kilometres out whose pixel covers many billow edges took one at random, another each
 * frame as the ray jitter moved, and the far pall shimmered at its edges and over water.
 */
class PallFarBillowsTest {
    private static final int N = VolumeNoise.SIZE;
    private static final byte[] VOLUME = VolumeNoise.generate(N, 0x9A11L);
    /** The noise's own sizes in the shader, tile shares: billows R, edges G (sampled 3.1 times finer). */
    private static final double BILLOWS = 12.0 / 64.0, EDGES = 3.0 / (64.0 * 3.1);

    private static String source() throws IOException {
        return Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"));
    }

    private static double voxel(int i, int j, int k, int c) {
        return (VOLUME[VolumeNoise.CHANNELS * ((Math.floorMod(k, N) * N + Math.floorMod(j, N)) * N + Math.floorMod(i, N)) + c] & 255) / 255.0;
    }

    /** Trilinear, wrapping, at tile position (x, y, z), as the GPU samples it. */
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

    /** coarseAt in Java with the shader's own resolved-share law; resolve false: the field without it. */
    private static double coarse(GlslFunction law, double tile, double footprint, double x, double y, double z, boolean resolve) {
        double billows = resolve ? law.call(Map.of("footprint", footprint, "size", tile * BILLOWS)) : 1;
        if (billows <= 0) return 1;
        double edges = resolve ? law.call(Map.of("footprint", footprint, "size", tile * EDGES)) : 1;
        double r = channel(x, y, z, 0), g = channel(x * 3.1 + 0.37, y * 3.1, z * 3.1 + 0.71, 1);
        return 1 + (VolumeNoise.shape(r, 0.5 + (g - 0.5) * edges, 0) - 1) * billows;
    }

    /** Lag in voxels at which channel c's autocorrelation along x first falls below 0.1. */
    private static int decorrelates(int c) {
        double mean = 0, var = 0;
        int n = N * N * N;
        for (int i = 0; i < n; i++) mean += voxel(i % N, i / N % N, i / (N * N), c);
        mean /= n;
        for (int i = 0; i < n; i++) var += Math.pow(voxel(i % N, i / N % N, i / (N * N), c) - mean, 2);
        for (int lag = 1; lag < N / 2; lag++) {
            double cov = 0;
            for (int i = 0; i < n; i++) {
                int x = i % N, y = i / N % N, z = i / (N * N);
                cov += (voxel(x, y, z, c) - mean) * (voxel(x + lag, y, z, c) - mean);
            }
            if (cov / var < 0.1) return lag;
        }
        return N / 2;
    }

    @Test
    void theShaderFadesEachScaleAtTheNoisesOwnSize() throws IOException {
        String glsl = source();
        assertTrue(glsl.contains("float billows = pallResolved(footprint, tile * (12.0 / 64.0));"), "billows fade by their size");
        assertTrue(glsl.contains("float edges = pallResolved(footprint, tile * (3.0 / (64.0 * 3.1)));"), "edges fade by their size");
        // across the pixel, never the step: a third of the floor rung's step flattened every billow of the pall
        assertTrue(glsl.contains("float footprint = length(p) * gPixel;"), "the pixel's width at the point");
        assertTrue(glsl.contains("carpetCoarse(S, uvA, uvB, phaseBlend, 0.0, footprint)"), "the march passes the pixel's width");
        assertTrue(glsl.indexOf("float gPixel") < glsl.indexOf("float footprint = length(p) * gPixel;"), "declared before use");
        assertEquals(BILLOWS * N, decorrelates(0), 1, "billows: the noise's R decorrelation length");
        assertEquals(EDGES * N * 3.1, decorrelates(1), 1, "edges: the noise's G decorrelation length");
        GlslFunction law = GlslFunction.parse(glsl.replaceAll("//[^\\n]*", ""), "pallResolved");
        assertEquals(1, law.call(Map.of("footprint", 2.5, "size", 10.0)), 1e-12, "resolved to a quarter of the length");
        assertEquals(0, law.call(Map.of("footprint", 5.0, "size", 10.0)), 1e-12, "gone from half of it");
    }

    /**
     * Frame to frame a far pall pixel moves its ray by up to its own width (jitter, interleave). At 15 kt (tile 256 blocks),
     * over footprints of 4 to 64 blocks (1.5 to 25 km at a 1080p half frame), the unfiltered field changed by up to 0.86 of its
     * mean a frame (0.52 at 24 blocks, 9 km); with the law at most 0.25 (15 blocks), none from 24,
     * and near (a half-block pixel) the billows stay as they were.
     */
    @Test
    void aFarPixelHoldsStillWhileANearOneKeepsItsBillows() throws IOException {
        GlslFunction law = GlslFunction.parse(source().replaceAll("//[^\\n]*", ""), "pallResolved");
        double tile = 256;
        Random random = new Random(7);
        int n = 3000;
        double worstBefore = 0, worstAfter = 0;
        for (double footprint = 4; footprint <= 64; footprint *= 1.25) {
            double before = 0, after = 0, w = footprint / tile;
            for (int i = 0; i < n; i++) {
                double x = random.nextDouble(), y = random.nextDouble(), z = random.nextDouble();
                double fx = x + (random.nextDouble() - 0.5) * w, fz = z + (random.nextDouble() - 0.5) * w;
                before += Math.abs(coarse(law, tile, footprint, x, y, z, false) - coarse(law, tile, footprint, fx, y, fz, false));
                after += Math.abs(coarse(law, tile, footprint, x, y, z, true) - coarse(law, tile, footprint, fx, y, fz, true));
            }
            worstBefore = Math.max(worstBefore, before / n);
            worstAfter = Math.max(worstAfter, after / n);
            System.out.printf(java.util.Locale.ROOT, "FARBILLOWS footprint %.1f: %.3f -> %.3f%n", footprint, before / n, after / n);
        }
        assertTrue(worstBefore > 0.4, "without the law a far pixel flickers: " + worstBefore);
        assertTrue(worstAfter < 0.5 * worstBefore, "with it no footprint flickers half as much: " + worstAfter);
        double near = 0, nearRaw = 0;
        for (int i = 0; i < n; i++) {
            double x = random.nextDouble(), y = random.nextDouble(), z = random.nextDouble();
            near += Math.abs(coarse(law, tile, 0.5, x, y, z, true) - 1);
            nearRaw += Math.abs(coarse(law, tile, 0.5, x, y, z, false) - 1);
        }
        assertEquals(nearRaw / n, near / n, 1e-12, "near billows unchanged");
    }
}
