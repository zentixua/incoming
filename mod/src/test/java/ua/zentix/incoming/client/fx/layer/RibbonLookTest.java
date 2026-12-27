package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ribbon's look, never flat glowing white with streaky, brush-stroke noise on thick SAM and booster trails:
 * a thick trail has a sunlit side and a shaded side and a core in its own shade, a thin one is lit through; its lumps are as long
 * as they are wide at any trail width, never streaks.
 */
class RibbonLookTest {
    private static final Path FX = Path.of("src/main/resources/assets/incoming/shaders/core/fx.fsh");

    /** Two-stream parameter of white smoke (alumina, ω' 0.98) and of soot (ω' 0.25) ({@code FarSprites.shadeCode}). */
    private static final double WHITE = Math.sqrt(0.02 / (1 - 0.98 * RibbonNoise.SUN_G)), SOOT = Math.sqrt(0.75 / (1 - 0.25 * RibbonNoise.SUN_G));

    /** The light on the matter shown, against a white wall's, at the clear day's direct share 0.8 ({@code FxLayer.DAY_DIRECT}). */
    private static double light(double y, double tau, double sp, double sv, double s) {
        return 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, sp, sv, 1, s, 1, 0);
    }

    @Test
    void aThickTrailHasALitAndAShadedSide() {
        // the sun across the tube, in the strip's plane: +y faces it
        double tau = 6, lit = light(1.5, tau, 1, 0, WHITE), shaded = light(-1.5, tau, 1, 0, WHITE), core = light(0, tau, 1, 0, WHITE);
        assertTrue(lit > 0.85, "the sunlit side gets the sun: " + lit);
        assertTrue(shaded < 0.75 * lit, "the far side lies in the tube's shade: " + shaded);
        // white smoke passes the sun's light on scattered: its far side is grey, never near black
        assertTrue(shaded > 0.4, "white smoke's far side grey: " + shaded);
        assertTrue(core < lit && core > shaded, "the core between: " + core);
        // soot passes little: its far side dark
        assertTrue(light(-1.5, tau, 1, 0, SOOT) < 0.3, "soot's far side dark: " + light(-1.5, tau, 1, 0, SOOT));
        // the sun behind the eye lights the face toward it; behind the trail, the face toward the eye is in shade
        double front = light(0, tau, 0, -1, WHITE), back = light(0, tau, 0, 1, WHITE);
        assertTrue(front > 0.85 && back < 0.75 * front, "front-lit " + front + ", back-lit " + back);
        // a thin trail is lit through on both sides
        assertTrue(light(-1.5, 0.05, 1, 0, WHITE) > 0.98 && light(0, 0.05, 1, 0, SOOT) > 0.97, "thin: lit through");
        // the shade is continuous across the trail: no step between neighbouring places a tenth of σ apart
        for (double y = -4; y < 4; y += 0.1)
            assertTrue(Math.abs(light(y + 0.1, tau, 1, 0, WHITE) - light(y, tau, 1, 0, WHITE)) < 0.06, "smooth across at y " + y);
    }

    /**
     * Where the sun runs along the trail (a near-vertical column under the noon sun) the shade has no lit side to pick: the sun's
     * vanishing part across the tube may point either way, and the matter shown gets the same light from both, changing smoothly as
     * the sun turns off the axis. A lit side picked by that part's sign drew hard white ovals in a launch column's grey.
     */
    @Test
    void theSunAlongTheTrailLightsBothSidesAlike() {
        double tau = 4;
        for (double y = -2; y <= 2; y += 0.25)
            for (double a = 0; a < Math.PI; a += Math.PI / 8) {
                double sp = Math.cos(a), sv = Math.sin(a);
                assertEquals(along(y, tau, sp, sv, 0), along(y, tau, -sp, -sv, 0), 1e-3, "either side, y " + y);
                // the sun turning through the axis: its part across the tube shrinks to nothing and grows the other way
                double was = along(y, tau, sp, sv, 0.1);
                for (double t = 0.095; t > -0.1; t -= 0.005) {
                    double now = t >= 0 ? along(y, tau, sp, sv, t) : along(y, tau, -sp, -sv, -t);
                    assertTrue(Math.abs(now - was) < 0.03, "smooth through the axis, y " + y + ", at " + t + ": " + was + " → " + now);
                    was = now;
                }
            }
        // along the trail a thick one takes the mean light of its sides with the sun 6° off the axis: a near-vertical column under the
        // noon sun keeps its grey, neither its lit side's nor its shaded side's
        for (double t : new double[]{1, 2, 4, 8})
            for (double y = -1.5; y <= 1.5; y += 0.75) {
                double mean = 0;
                for (int k = 0; k < 24; k++) mean += along(y, t, Math.cos(k * Math.PI / 12), Math.sin(k * Math.PI / 12), 0.1) / 24;
                assertEquals(mean, along(y, t, 0, 1, 0), 0.04, "along the trail, τ₀ " + t + ", y " + y);
            }
    }

    /**
     * A beam along the trail crosses many clumps: the one sample half a cell sunward does not clear it. On the sunward flank of a
     * lump with clear air beside it (clump 0 sunward, the lump's rise over it −2) a thick column under the noon sun stays in part of
     * its shade, as a lump of it lit across does not.
     */
    @Test
    void aBeamAlongTheTrailIsNotClearedByOneClump() {
        double tau = 4;
        for (double y = -1.5; y <= 1.5; y += 0.5) {
            double along = 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, 0, 1, 0, WHITE, 0, -2);
            double across = 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, 0, 1, 1, WHITE, 0, -2);
            assertTrue(along < 0.9, "along the trail, y " + y + ": " + along);
            assertTrue(across > 0.99, "across, the flank lit: " + across);
        }
    }

    /**
     * A thick near-vertical column under the noon sun (the sun 0–14° off its axis, its part across the tube any way round) draws no
     * bright spots: over its clumps (0.8–1.2 of the mean) and their relief (rise ±0.5), as a launch column's skin holds them (τ₀
     * 4–32, |y| ≤ 1.5), no spot is lit more than 0.25 of full light above the column around it (the mean clump, no relief). One
     * thin lump emptying the beam lit spots 0.56 above it, the flat white ovals of a column 10° off the noon sun.
     */
    @Test
    void aColumnUnderTheNoonSunHasNoBrightSpots() {
        double worst = 0;
        String at = "";
        for (int deg = 0; deg <= 14; deg++)
            for (int a = 0; a < 16; a++)
                for (double tau : new double[]{4, 8, 16, 32})
                    for (double y = -1.5; y <= 1.5; y += 0.25) {
                        double f = Math.sin(Math.toRadians(deg)), sp = Math.cos(a * Math.PI / 8), sv = Math.sin(a * Math.PI / 8);
                        double column = 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, sp, sv, f, WHITE, 1, 0);
                        for (double lump : new double[]{0.8, 1, 1.2})
                            for (double rise : new double[]{-0.5, -0.25, 0.25, 0.5}) {
                                double spot = 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, sp, sv, f, WHITE, lump, rise) - column;
                                if (spot > worst) {
                                    worst = spot;
                                    at = String.format(Locale.ROOT, "%d° tau %.0f y %.2f lump %.1f rise %.2f", deg, tau, y, lump, rise);
                                }
                            }
                    }
        assertTrue(worst <= 0.25, "bright spot in the noon column: " + worst + " above the column at " + at);
    }

    /**
     * The light follows the sun without a step as it turns from the trail's axis to straight across: 10⁴ steps of f, none moving it
     * by 0.005 (a law switched at an angle jumps there; the steepest ramp, at 20° where the clumps' averaging begins, moves 0.003).
     */
    @Tag("manual")
    @Test
    void theLightHasNoStepAtAnySunAngle() {
        for (double s : new double[]{WHITE, 0.914})
            for (double tau : new double[]{1, 8, 32})
                for (double y = -1.5; y <= 1.5; y += 1)
                    for (double rise : new double[]{-2, -0.5, 0.5})
                        for (double lump : new double[]{0.3, 1, 2}) {
                            double was = RibbonNoise.sunShare(y, tau, 0.6, -0.8, 0, s, lump, rise);
                            for (int i = 1; i <= 10000; i++) {
                                double now = RibbonNoise.sunShare(y, tau, 0.6, -0.8, i / 10000.0, s, lump, rise);
                                assertTrue(Math.abs(now - was) < 0.005, String.format(Locale.ROOT,
                                        "step %.4f at f %.4f (s %.3f tau %.0f y %.1f rise %.1f lump %.1f)", now - was, i / 10000.0, s, tau, y, rise, lump));
                                was = now;
                            }
                        }
    }

    private static double along(double y, double tau, double sp, double sv, double f) {
        return 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, sp, sv, f, WHITE, 1, 0);
    }

    @Test
    void theShaderShadesAsItsTwin() throws IOException {
        GlslFunction sun = GlslFunction.parse(Files.readString(FX).replaceAll("//[^\n]*", ""), "ribbonSun");
        Random r = new Random(5);
        for (int i = 0; i < 400; i++) {
            double y = r.nextDouble() * 8 - 4, tau = Math.exp(r.nextDouble() * 10 - 6), a = r.nextDouble() * 2 * Math.PI, f = i % 5 == 0 ? 1e-3 * r.nextDouble() : 0.05 + 0.95 * r.nextDouble();
            double sp = Math.cos(a), sv = Math.sin(a), s = i % 7 == 0 ? 0 : r.nextDouble();
            double lump = 0.2 + 1.6 * r.nextDouble(), rise = r.nextDouble() * 2 - 1;
            double got = sun.call(Map.of("y", y, "tau", tau, "sp", sp, "sv", sv, "f", f, "s", s, "lump", lump, "rise", rise));
            assertEquals(RibbonNoise.sunShare(y, tau, sp, sv, f, s, lump, rise), got, 1e-6, "y " + y + " tau " + tau + " s " + s);
        }
    }

    /**
     * A thick trail's lumps are lit on their sunward flanks and shaded on their far sides (a real trail's base is billowed, not a
     * smooth soft tube): along the core of a dense SAM-like trail 40 m wide (τ₀ 6), sun across it, the light the matter
     * gets varies by lump, by at least a tenth of its mean (a smooth tube: 0; the law gives 0.124), and the relief is the lumps' own size, not streaks.
     */
    @Test
    void lumpsAreLitOnTheirSunwardFlanks() {
        double w = 40, sigma = w / (2 * Math.sqrt(2 * Math.log(2))), scale = RibbonNoise.scale(w), tau = 6, y = 0;
        double sum = 0, sq = 0, alongChange = 0, acrossChange = 0;
        int n = 4000;
        Random r = new Random(9);
        for (int i = 0; i < n; i++) {
            double along = r.nextDouble() * 5000, t = r.nextDouble() * 300, lag = 0.25 * w;
            int seed = r.nextInt(256);
            double l = lit(y, along, scale, t, seed, tau), la = relief(y, along + lag, scale, t, seed, tau), lc = relief(y + lag / sigma, along, scale, t, seed, tau);
            sum += l;
            sq += l * l;
            l = relief(y, along, scale, t, seed, tau);
            alongChange += (l - la) * (l - la);
            acrossChange += (l - lc) * (l - lc);
        }
        double mean = sum / n, sd = Math.sqrt(sq / n - mean * mean);
        assertTrue(sd > 0.1 * mean, "the lumps' relief: light " + mean + " ± " + sd);
        // light across isotropic lumps: a directional derivative of isotropic noise changes ∫kx⁴/∫kx²ky² = 3 times faster across
        // than along at small lags; lumps three times longer than wide would give ~27
        double ratio = acrossChange / alongChange;
        assertTrue(ratio > 1.5 && ratio < 4.5, "lit relief of round lumps, not streaks: across/along " + ratio);
    }

    /** The light on the matter shown at y σ, sun across the strip in its plane, with the lumps' relief ({@link RibbonNoise#sunLump}). */
    private static double lit(double y, double along, double scale, double t, int seed, double tau) {
        double[] lump = RibbonNoise.sunLump(y, along, scale, 0, t, seed, 1, 0, 0, 0);
        return 0.2 + 0.8 * RibbonNoise.sunShare(y, tau, 1, 0, 1, WHITE, lump[0], lump[1]);
    }

    /**
     * The relief's own variation (the light minus the smooth tube's at the place) changes alike a quarter of the trail's width
     * along and across: lumps, not streaks.
     */
    private static double relief(double y, double along, double scale, double t, int seed, double tau) {
        return lit(y, along, scale, t, seed, tau) - (0.2 + 0.8 * RibbonNoise.sunShare(y, tau, 1, 0, 1, WHITE, 1, 0));
    }

    /** Mean square difference of the clump factor between places {@code lag} m apart, along or across, on a trail w m wide. */
    private static double structure(double w, double lag, boolean across) {
        double sigma = w / (2 * Math.sqrt(2 * Math.log(2))), scale = RibbonNoise.scale(w), sum = 0;
        Random r = new Random(3);
        int n = 20_000;
        for (int i = 0; i < n; i++) {
            double y = (r.nextDouble() * 2 - 1) * sigma, along = r.nextDouble() * 5000, t = r.nextDouble() * 300;
            int seed = r.nextInt(256);
            double a = RibbonNoise.lumps(y / sigma, along, scale, 0.5, t, seed);
            double b = across ? RibbonNoise.lumps((y + lag) / sigma, along, scale, 0.5, t, seed) : RibbonNoise.lumps(y / sigma, along + lag, scale, 0.5, t, seed);
            sum += (a - b) * (a - b);
        }
        return sum / n;
    }

    @Test
    void lumpsAreAsLongAsTheyAreWide() {
        // a trail 4, 16 and 40 m wide (a Grad, a booster, a SAM trail): its clump factor changes alike a quarter of its width along
        // and across (with one noise length along and cells fixed per σ across, a 40 m trail changed 2.6 times faster along: streaks)
        for (double w : new double[]{4, 16, 40}) {
            double along = structure(w, 0.25 * w, false), across = structure(w, 0.25 * w, true), ratio = across / along;
            assertTrue(ratio > 0.6 && ratio < 1.6, "trail " + w + " m: across/along change " + ratio);
        }
    }
}
