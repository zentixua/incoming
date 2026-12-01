package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The noisy smoke ribbon keeps the law's mean opacity, breaks up with age, and the shader uses the same numbers. */
class RibbonNoiseTest {
    private static final int N = 60_000;

    private static double[] samples() {
        Random r = new Random(7);
        double[] n = new double[N];
        for (int i = 0; i < N; i++) n[i] = RibbonNoise.fbm(r.nextDouble() * 200 - 100, r.nextDouble() * 4000, r.nextDouble() * 300);
        return n;
    }

    @Test
    void sigmaIsTheNoisesOwn() {
        double[] n = samples();
        double mean = 0, sq = 0;
        for (double v : n) {
            mean += v;
            sq += v * v;
        }
        mean /= N;
        double sd = Math.sqrt(sq / N - mean * mean);
        assertEquals(0.5, mean, 0.01);
        assertEquals(RibbonNoise.SIGMA_N, sd, 0.03 * RibbonNoise.SIGMA_N, "SIGMA_N is the measured spread of fbm");
    }

    @Test
    void clumpsKeepTheMeanOpacityAndAnOldTrailIsHalfEmpty() {
        double[] n = samples();
        for (double s : new double[]{0, 0.25, 0.5, 0.75, 1}) {
            double sum = 0;
            int empty = 0;
            for (double v : n) {
                double g = RibbonNoise.clump(v, s);
                sum += g;
                if (g == 0) empty++;
            }
            double mean = sum / N, share = (double) empty / N;
            System.out.printf(java.util.Locale.ROOT, "ribbon sparse %.2f: mean clump %.4f, empty %.3f%n", s, mean, share);
            assertEquals(1, mean, 0.03, "the strip carries the law's mean opacity at sparseness " + s);
            if (s == 0) assertTrue(share < 0.01, "a young trail is whole");
            if (s == 1) assertTrue(share > 0.4 && share < 0.6, "an old trail is half-empty clumps");
        }
    }

    @Test
    void noiseIsContinuousAlongTheTrail() {
        // a small step along the matter or in age moves the noise little: no pattern jump frame to frame
        double worst = 0;
        Random r = new Random(3);
        for (int i = 0; i < 10_000; i++) {
            double x = r.nextDouble() * 2 - 1, y = r.nextDouble() * 1000, z = r.nextDouble() * 100;
            worst = Math.max(worst, Math.abs(RibbonNoise.fbm(x, y, z) - RibbonNoise.fbm(x, y, z + 0.01)));
        }
        assertTrue(worst < 0.03, "one frame of age (0.01 noise cells) changes the noise by " + worst);
    }

    @Test
    void scheduleAndScale() {
        assertEquals(0, RibbonNoise.sparse(0.05, 0.1, 0.6));
        assertEquals(1, RibbonNoise.sparse(0.7, 0.1, 0.6));
        assertEquals(0, RibbonNoise.scale(1));
        assertEquals(1, RibbonNoise.scale(40));
        assertEquals(0.5, RibbonNoise.scale(8), 1e-9);
    }

    @Test
    void shaderUsesTheSameNumbers() throws IOException {
        String fsh;
        try (InputStream in = RibbonNoiseTest.class.getResourceAsStream("/assets/incoming/shaders/core/fx.fsh")) {
            assertNotNull(in);
            fsh = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertEquals(RibbonNoise.FINE, constant(fsh, "RIBBON_FINE"));
        assertEquals(RibbonNoise.COARSE, constant(fsh, "RIBBON_COARSE"));
        assertEquals(RibbonNoise.BOIL, constant(fsh, "RIBBON_BOIL"));
        assertEquals(RibbonNoise.ACROSS, constant(fsh, "RIBBON_ACROSS"));
        assertEquals(RibbonNoise.WOBBLE, constant(fsh, "RIBBON_WOBBLE"));
        assertEquals(RibbonNoise.CONTRAST, constant(fsh, "RIBBON_CONTRAST"));
        assertEquals(RibbonNoise.CONTRAST_AGE, constant(fsh, "RIBBON_CONTRAST_AGE"));
        assertEquals(RibbonNoise.SHIFT, constant(fsh, "RIBBON_SHIFT"));
        assertEquals(RibbonNoise.SIGMA_N, constant(fsh, "RIBBON_SIGMA_N"));
        assertEquals(FxQuads.RIBBON / 127.0, constant(fsh, "RIBBON_MODE"), 1e-9);
        for (String hex : new String[]{"0x8da6b343", "0xd8163841", "0xcb1ab31f", "0x7feb352d", "0x846ca68b"})
            assertTrue(fsh.contains(hex + "u"), "shader hash uses " + hex);
    }

    private static double constant(String src, String name) {
        Matcher m = Pattern.compile("\\b" + name + " = ([0-9.]+)(?: / ([0-9.]+))?").matcher(src);
        assertTrue(m.find(), name);
        double v = Double.parseDouble(m.group(1));
        return m.group(2) != null ? v / Double.parseDouble(m.group(2)) : v;
    }
}
