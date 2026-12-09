package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A launch column's clumps in the sun (Artem's play report: rings or tyres up a cruise missile's launch column, a white oval at its
 * foot, beads on Grad trails). A lump's relief toward the light is the matter a lump half a cell sunward holds beside the matter
 * shown ({@link RibbonNoise#RELIEF}): the matter shown lies near half the view ray's opacity, so that is about one optical depth at
 * any thickness. As a share of the tube's centre depth it grew without bound: at τ₀ 40 a lump's ±0.3 rise lit the column from
 * 0.28 to all of the light, full-width bands of light and shade up its length.
 */
class ColumnReliefTest {
    private static final double WHITE = Math.sqrt(0.02 / (1 - 0.98 * RibbonNoise.SUN_G)), SOOT = Math.sqrt(0.75 / (1 - 0.25 * RibbonNoise.SUN_G));

    /** The light's swing between a lump rising 0.3 toward the light and one 0.3 away, as the layer shows it (0.2 sky + 0.8 sun). */
    private static double swing(double y, double tau, double sp, double sv, double s) {
        return 0.8 * (RibbonNoise.sunShare(y, tau, sp, sv, 1, s, 1, -0.3) - RibbonNoise.sunShare(y, tau, sp, sv, 1, s, 1, 0.3));
    }

    @Test
    void aThickColumnsReliefStaysTheThinOnes() {
        StringBuilder bad = new StringBuilder();
        for (double s : new double[]{WHITE, SOOT})
            for (double sv : new double[]{0, 0.6}) {
                double sp = Math.sqrt(1 - sv * sv), thin = 0;
                for (double y = 0; y <= 1.5; y += 0.5)
                    for (double tau : new double[]{1, 2, 4})
                        thin = Math.max(thin, swing(y, tau, sp, sv, s));
                for (double tau : new double[]{8, 15, 40, 100}) {
                    double thick = 0;
                    for (double y = 0; y <= 1.5; y += 0.5)
                        thick = Math.max(thick, swing(y, tau, sp, sv, s));
                    // bounded: a thick column's lumps swing the light no more than 1.5 times a τ₀ 1–4 trail's (the reported law: 4×)
                    if (thick > 1.5 * thin)
                        bad.append(String.format(Locale.ROOT, "%n s %.3f sv %.1f tau %.0f: swing %.3f, thin trails %.3f", s, sv, tau, thick, thin));
                    // and kept: the lumps still shade their far flanks
                    if (thick < 0.5 * thin)
                        bad.append(String.format(Locale.ROOT, "%n s %.3f sv %.1f tau %.0f: relief lost, %.3f against %.3f", s, sv, tau, thick, thin));
                }
            }
        assertTrue(bad.isEmpty(), "a thick column's relief:" + bad);
    }
}
