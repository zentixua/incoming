package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review probe (PR #908): the column fix under the noon sun keeps the look of trails the sun crosses. With the sun straight across a
 * trail (f = 1) the clumps' relief on the sunlit half keeps its contrast, and with the sun 30° or more off the axis the clumps keep
 * theirs (past {@link RibbonNoise#SUN_ALONG}, 20°, their spread and relief are whole). The reference is the law without the beam's
 * finite path and the clumps' averaging.
 */
class SunlitReliefProbeTest {
    private static final double WHITE = Math.sqrt(0.02 / (1 - 0.98 * RibbonNoise.SUN_G)), SOOT = Math.sqrt(0.75 / (1 - 0.25 * RibbonNoise.SUN_G));

    /** The law without the beam's finite path: an endless tube, f capped at 0.2, one clump sample for the whole beam. */
    private static double mainShare(double y, double tau, double sp, double sv, double f, double s, double lump, double rise) {
        double ty = Math.max(tau * Math.exp(-0.5 * y * y), 0.001);
        double x = Math.log(2 / (1 + Math.exp(-ty))) / ty, z = Math.log(x / (1 - x)) / 1.702;
        double q = y * sp + z * sv, b2 = Math.max(y * y + z * z - q * q, 0);
        double depth = Math.max(0, RibbonNoise.SUN_DEPTH * (tau * Math.exp(-0.5 * b2) / (1 + Math.exp(1.702 * q)) / Math.max(f, 0.2) * lump
                + RibbonNoise.RELIEF * ty * Math.exp(-0.5 * z * z) * rise));
        double r = (1 - s) / (1 + s), k = 2 * s * (1 - RibbonNoise.SUN_G) / (1 - s * s * RibbonNoise.SUN_G), e = Math.exp(-k * depth);
        if (s < 1e-3) return 1 / (1 + (1 - RibbonNoise.SUN_G) * depth);
        return (1 - r * r) * e / (1 - r * r * e * e);
    }

    @Test
    void sunlitHalfKeepsItsReliefWithTheSunAcross() {
        StringBuilder bad = new StringBuilder();
        for (double s : new double[]{WHITE, SOOT})
            for (double tau : new double[]{1, 4, 8})
                for (double y = 0; y <= 1.5; y += 0.5) {
                    // the sun straight across, from the strip's +y side: y > 0 is the sunlit half
                    double was = 0.8 * (mainShare(y, tau, 1, 0, 1, s, 1, -0.5) - mainShare(y, tau, 1, 0, 1, s, 1, 0.5));
                    double now = 0.8 * (RibbonNoise.sunShare(y, tau, 1, 0, 1, s, 1, -0.5) - RibbonNoise.sunShare(y, tau, 1, 0, 1, s, 1, 0.5));
                    if (now < 0.75 * was)
                        bad.append(String.format(Locale.ROOT, "%n s %.3f tau %.0f y %.1f: relief contrast %.3f -> %.3f", s, tau, y, was, now));
                }
        assertTrue(bad.isEmpty(), "sunlit relief lost:" + bad);
    }

    /**
     * The clumps' contrast (a thin lump against a thick one, relief too) on both halves, the sun 30–90° off the axis (nearer it the
     * beam's finite path, {@link RibbonNoise#SUN_PATH}, lightens the shaded half).
     */
    @Test
    void clumpsKeepTheirContrastAwayFromTheAxis() {
        StringBuilder bad = new StringBuilder();
        for (double deg : new double[]{30, 45, 60, 90})
            for (double s : new double[]{WHITE, SOOT})
                for (double tau : new double[]{1, 4, 8})
                    for (double y = -1.5; y <= 1.5; y += 0.5) {
                        double f = Math.sin(Math.toRadians(deg)), sp = 1, sv = 0;
                        double was = 0.8 * (mainShare(y, tau, sp, sv, f, s, 0.5, -0.5) - mainShare(y, tau, sp, sv, f, s, 1.5, 0.5));
                        double now = 0.8 * (RibbonNoise.sunShare(y, tau, sp, sv, f, s, 0.5, -0.5) - RibbonNoise.sunShare(y, tau, sp, sv, f, s, 1.5, 0.5));
                        if (Math.abs(now - was) > 0.1 * Math.abs(was) + 0.005)
                            bad.append(String.format(Locale.ROOT, "%n %.0f° s %.3f tau %.0f y %.1f: clump contrast %.3f -> %.3f", deg, s, tau, y, was, now));
                    }
        assertTrue(bad.isEmpty(), "clump contrast changed:" + bad);
    }
}
