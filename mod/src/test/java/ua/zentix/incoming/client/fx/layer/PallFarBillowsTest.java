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
 * The pall's coarse billows show only while a ray resolves them (fx_pall.glsl coarseAt), as the fine ones do. The noise
 * volume has no mipmaps: a ray kilometers out whose pixel covers many billow edges took one at random, another each frame as
 * the ray jitter moved, and the far pall shimmered at its edges and over water.
 */
class PallFarBillowsTest {
    private static final int N = 32;
    private static final byte[] VOLUME = VolumeNoise.generate(N, 0x9A11L);

    private static String source() throws IOException {
        return Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"));
    }

    private static double channel(double x, double y, double z, int c) {
        int i = Math.floorMod((int) Math.floor(x * N), N), j = Math.floorMod((int) Math.floor(y * N), N),
                k = Math.floorMod((int) Math.floor(z * N), N);
        return (VOLUME[VolumeNoise.CHANNELS * ((k * N + j) * N + i) + c] & 255) / 255.0;
    }

    /** coarseAt in Java, with the shader's own resolved-share law; resolve false: the field without it. */
    private static double coarse(GlslFunction resolved, double tile, double footprint, double x, double y, double z, boolean resolve) {
        double billows = resolve ? resolved.call(Map.of("footprint", footprint, "size", tile * 60 / 256)) : 1;
        if (billows <= 0) return 1;
        double edges = resolve ? resolved.call(Map.of("footprint", footprint, "size", tile * 20 / 256)) : 1;
        double r = channel(x, y, z, 0), g = channel(x * 3.1 + 0.37, y * 3.1, z * 3.1 + 0.71, 1);
        return 1 + (VolumeNoise.shape(r, 0.5 + (g - 0.5) * edges, 0) - 1) * billows;
    }

    @Test
    void theShaderUsesTheLawForBothCoarseScales() throws IOException {
        String glsl = source();
        assertTrue(glsl.contains("float billows = pallResolved(footprint, tile * (60.0 / 256.0));"), "billows fade by their size");
        assertTrue(glsl.contains("float edges = pallResolved(footprint, tile * (20.0 / 256.0));"), "edges fade by their size");
        // across the pixel, never the step: a third of the floor rung's step flattened every billow of the pall
        assertTrue(glsl.contains("float footprint = length(p) * gPixel;"), "the pixel's width at the point");
        assertTrue(glsl.contains("carpetCoarse(S, uvA, uvB, phaseBlend, 0.0, footprint)"), "the march passes the pixel's width");
        assertTrue(glsl.indexOf("float gPixel") < glsl.indexOf("float footprint = length(p) * gPixel;"), "declared before use");
        GlslFunction law = GlslFunction.parse(glsl.replaceAll("//[^\\n]*", ""), "pallResolved");
        assertEquals(1, law.call(Map.of("footprint", 5.0, "size", 10.0)), 1e-12, "resolved to half the size");
        assertEquals(0, law.call(Map.of("footprint", 10.0, "size", 10.0)), 1e-12, "gone at the size");
    }

    /**
     * Frame to frame, a far pall pixel moves its ray by up to its own width (jitter, interleave). At 15 kt (tile 256 blocks)
     * and a pixel 60 blocks wide (12 km out, quarter frame), that pixel's density changed by about its own mean: shimmer;
     * with the law it holds still. Near (a 4-block pixel) the billows stay as they were.
     */
    @Test
    void aFarPixelHoldsStillWhileANearOneKeepsItsBillows() throws IOException {
        GlslFunction law = GlslFunction.parse(source().replaceAll("//[^\\n]*", ""), "pallResolved");
        double tile = 256;
        Random random = new Random(7);
        double farBefore = 0, farAfter = 0, near = 0, nearRaw = 0;
        int n = 4000;
        for (int i = 0; i < n; i++) {
            double x = random.nextDouble(), y = random.nextDouble(), z = random.nextDouble();
            double far = 60 / tile, close = 4 / tile;
            double fx = x + (random.nextDouble() - 0.5) * far, fz = z + (random.nextDouble() - 0.5) * far;
            double cx = x + (random.nextDouble() - 0.5) * close, cz = z + (random.nextDouble() - 0.5) * close;
            farBefore += Math.abs(coarse(law, tile, 60, x, y, z, false) - coarse(law, tile, 60, fx, y, fz, false));
            farAfter += Math.abs(coarse(law, tile, 60, x, y, z, true) - coarse(law, tile, 60, fx, y, fz, true));
            near += Math.abs(coarse(law, tile, 4, x, y, z, true) - 1);
            nearRaw += Math.abs(coarse(law, tile, 4, x, y, z, false) - 1);
        }
        assertTrue(farBefore / n > 0.3, "without the law a far pixel flickers: " + farBefore / n);
        assertEquals(0, farAfter / n, 1e-12, "a far pixel holds still");
        assertEquals(nearRaw / n, near / n, 1e-12, "near billows unchanged");
    }
}
