package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The smoke ribbon's noise moves matter without adding it, tears an old trail into clumps, and the shaders use the same numbers. */
class RibbonNoiseTest {
    private static final int N = 60_000;

    /** Standardized noise (n − ½)/σ_n at random places; with {@code plane} every sample on a lattice plane across. */
    private static double[] samples(boolean plane) {
        Random r = new Random(7);
        double[] n = new double[N];
        for (int i = 0; i < N; i++) {
            double x = plane ? Math.floor(r.nextDouble() * 200 - 100) : r.nextDouble() * 200 - 100, y = r.nextDouble() * 4000, z = r.nextDouble() * 300;
            n[i] = (RibbonNoise.fbm(x, y, z) - 0.5) / RibbonNoise.fbmSpread(x, y, z);
        }
        return n;
    }

    private static double[] samples() {
        return samples(false);
    }

    @Test
    void standardizedNoiseHasUnitSpreadEverywhere() {
        for (boolean plane : new boolean[]{false, true}) {
            double mean = 0, sq = 0;
            for (double v : samples(plane)) {
                mean += v;
                sq += v * v;
            }
            mean /= N;
            double sd = Math.sqrt(sq / N - mean * mean);
            assertEquals(0, mean, 0.02, "mean, lattice plane " + plane);
            assertEquals(1, sd, 0.03, "the local spread is the noise's own, lattice plane " + plane);
        }
    }

    @Test
    void clumpsKeepTheMatterAndATornTrailIsHalfEmpty() {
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
            assertEquals(1, mean, 0.05, "the strip carries the law's mean depth at break-up " + s);
            if (s == 0) assertTrue(share < 0.01, "an intact trail has no gaps: " + share);
            if (s == 1) assertTrue(share > 0.4 && share < 0.6, "a fully torn trail is half clumps, half clear air: " + share);
        }
    }

    @Tag("manual")
    @Test
    void depthAcrossTheStripIsTheLawsMatter() {
        // ∫τ dy across the strip, averaged along it and over its ages (the noise boils), against the tube's E/σ = √(2π)·τ₀ (in σ
        // units): the fade of the last quarter, the axis wobble and the clumps' clipping move a few per cent at most. Over sixteen
        // trails, each its own seed and stretch of the lattice: one trail's few hundred cells along scatter its own mean by ±5-10 %
        double[] ages = {12.5, 13.6, 14.9, 16.3, 17.4};
        int[] seeds = {77, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        for (double tau : new double[]{0.05, 0.65, 3}) for (double s : new double[]{0, 0.5, 1}) {
            double k = RibbonNoise.edge(tau), sum = 0;
            int along = 600, across = 120;
            for (int seed : seeds) for (double age : ages) for (int i = 0; i < along; i++) {
                double a = i * 0.37 * 2.5 + seed * 4111.7, row = 0;
                for (int j = 0; j < across; j++) {
                    double u = -1 + (j + 0.5) * 2.0 / across;
                    row += RibbonNoise.depth(u, k, tau, a, 0.3, s, age, seed) * (2.0 * k / across);
                }
                sum += row;
            }
            double mean = sum / (along * ages.length * seeds.length), law = Math.sqrt(2 * Math.PI) * tau;
            assertEquals(law, mean, 0.05 * law, "depth across at τ₀ " + tau + ", break-up " + s);
        }
    }

    @Test
    void depthCodeRoundTrips() {
        for (double tau = 0.003; tau < 150; tau *= 1.37) {
            double back = RibbonNoise.tau(RibbonNoise.code(tau));
            assertEquals(tau, back, 0.024 * tau, "code of τ " + tau);
        }
        assertEquals(0, RibbonNoise.code(0));
        assertEquals(0, RibbonNoise.tau(0));
    }

    @Test
    void noiseIsContinuousAlongTheTrailAndInAge() {
        double worst = 0;
        Random r = new Random(3);
        for (int i = 0; i < 10_000; i++) {
            double x = r.nextDouble() * 2 - 1, y = r.nextDouble() * 1000, z = r.nextDouble() * 100;
            worst = Math.max(worst, Math.abs(RibbonNoise.fbm(x, y, z) - RibbonNoise.fbm(x, y, z + 0.01)));
        }
        assertTrue(worst < 0.03, "one frame of age (0.01 noise cells) changes the noise by " + worst);
    }

    @Test
    void scaleCrossFadesFineToCoarse() {
        // 4, 16, 64, 256 m by the width: level 0 to 3, as a share of the top
        assertEquals(0, RibbonNoise.scale(1));
        assertEquals(1 / 3.0, RibbonNoise.scale(16), 1e-9);
        assertEquals(0.5, RibbonNoise.scale(32), 1e-9);
        assertEquals(1, RibbonNoise.scale(1000));
    }

    @Test
    void shadersUseTheSameNumbers() throws IOException {
        String fsh = read("fx.fsh"), vsh = read("fx.vsh");
        assertEquals(RibbonNoise.LENGTH, constant(fsh, "RIBBON_LENGTH"));
        assertEquals(RibbonNoise.STEP, constant(fsh, "RIBBON_STEP"));
        assertEquals(RibbonNoise.LEVELS, constant(fsh, "RIBBON_LEVELS"));
        assertEquals(RibbonNoise.SUN_DEPTH, constant(fsh, "RIBBON_SUN_DEPTH"));
        assertEquals(RibbonNoise.SUN_G, constant(fsh, "RIBBON_SUN_G"), 1e-6);
        assertEquals(RibbonNoise.RELIEF, constant(fsh, "RIBBON_RELIEF"), 1e-6);
        assertEquals(RibbonNoise.BOIL, constant(fsh, "RIBBON_BOIL"));
        assertEquals(RibbonNoise.ACROSS, constant(fsh, "RIBBON_ACROSS"), 1e-6);
        assertEquals(RibbonNoise.WOBBLE, constant(fsh, "RIBBON_WOBBLE"));
        assertEquals(RibbonNoise.CONTRAST, constant(fsh, "RIBBON_CONTRAST"));
        assertEquals(RibbonNoise.CONTRAST_AGE, constant(fsh, "RIBBON_CONTRAST_AGE"));
        assertEquals(RibbonNoise.LEAST, constant(fsh, "RIBBON_LEAST"));
        assertEquals(RibbonNoise.LEAST_AGE, constant(fsh, "RIBBON_LEAST_AGE"));
        assertEquals(RibbonNoise.SHIFT, constant(fsh, "RIBBON_SHIFT"));
        assertEquals(FxQuads.RIBBON / 127.0, constant(fsh, "RIBBON_MODE"), 1e-9);
        assertEquals(FxQuads.RIBBON / 127.0, constant(vsh, "RIBBON_MODE"), 1e-9);
        assertEquals(RibbonNoise.TAU_MIN, constant(vsh, "RIBBON_TAU_MIN"));
        assertEquals(Math.log(RibbonNoise.TAU_MAX / RibbonNoise.TAU_MIN) / 254, constant(vsh, "RIBBON_TAU_STEP"), 1e-6);
        assertEquals(RibbonNoise.EDGE_TAU, constant(vsh, "RIBBON_EDGE_TAU"));
        assertEquals(RibbonNoise.EDGE_MIN, constant(vsh, "RIBBON_EDGE_MIN"));
        assertEquals(RibbonNoise.EDGE_MAX, constant(vsh, "RIBBON_EDGE_MAX"));
        for (String hex : new String[]{"0x8da6b343", "0xd8163841", "0xcb1ab31f", "0x7feb352d", "0x846ca68b"})
            assertTrue(fsh.contains(hex + "u"), "shader hash uses " + hex);
    }

    private static String read(String name) throws IOException {
        try (InputStream in = RibbonNoiseTest.class.getResourceAsStream("/assets/incoming/shaders/core/" + name)) {
            assertNotNull(in, name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static double constant(String src, String name) {
        Matcher m = Pattern.compile("\\b" + name + " = ([0-9.]+)(?: / ([0-9.]+))?").matcher(src);
        assertTrue(m.find(), name);
        double v = Double.parseDouble(m.group(1));
        return m.group(2) != null ? v / Double.parseDouble(m.group(2)) : v;
    }

    /** A whole trail has no clear hole however low the noise falls; a torn one does. */
    @Test
    void aWholeTrailHasNoHole() {
        assertTrue(1 - Math.exp(-11 * RibbonNoise.clump(-4, 0)) > 0.9);
        assertEquals(0, RibbonNoise.clump(-4, 0.5));
    }
}
