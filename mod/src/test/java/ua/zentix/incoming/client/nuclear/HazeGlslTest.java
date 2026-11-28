package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.HeatPass;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.util.Stability;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The jitter law in the shader ({@code fx_heat.fsh}: {@code haze*}) is the same as in Java ({@link HeatPass}). */
class HazeGlslTest {
    private static final String GLSL = read();

    private static String read() {
        try (InputStream in = HazeGlslTest.class.getResourceAsStream("/assets/incoming/shaders/core/fx_heat.fsh")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static double constant(String name) {
        Matcher m = Pattern.compile("const float " + name + " = ([\\d.eE+-]+);").matcher(GLSL);
        assertTrue(m.find(), name);
        return Double.parseDouble(m.group(1));
    }

    @Test
    void constantsAreTheJavaOnes() {
        assertEquals(CloudModel.T_AIR_K, constant("HAZE_T_AIR"), 1e-9);
        assertEquals(HeatPass.COOL, constant("HAZE_COOL"), 1e-9);
        assertEquals(HeatPass.KOLMOGOROV, constant("HAZE_KOLMOGOROV"), 1e-9);
        assertEquals(HeatPass.ACUITY, constant("HAZE_ACUITY"), 1e-12);
        assertEquals(HeatPass.PUPIL, constant("HAZE_PUPIL"), 1e-12);
        assertEquals(HeatPass.EYE_S, constant("HAZE_EYE_S"), 1e-12);
        assertEquals(HeatPass.SWIRL, constant("HAZE_SWIRL"), 1e-12);
        assertEquals(HeatPass.HAZE_CYCLE, constant("HAZE_CYCLE"), 1e-12);
        assertEquals(HeatPass.CONE_FLAT, constant("HAZE_CONE_FLAT"), 1e-15);
        assertEquals(HeatPass.EDDY, constant("HAZE_EDDY"), 1e-12);
        assertEquals(HeatPass.N0 * HeatPass.TURBULENCE, constant("HAZE_AMP"), 1e-12);
        assertEquals(FirePlume.BLOCK_WATTS * FirePlume.CONVECTIVE, constant("STORM_BLOCK_WATTS"), 1e-6);
        assertEquals(FirePlume.FLAME_K - CloudModel.T_AIR_K, constant("STORM_FLAME_EXCESS"), 1e-3);
    }

    /**
     * The firestorm's hot air in the shader ({@code storm*}) is the plume of a fire of f·spacing² blocks ({@link FirePlume}: Heskestad
     * excess and axis speed) at the ray's height, its radius as an ordinary fire's ({@code HeatPass.Frame.plume}: source radius or
     * 0.12 of the height), and its plumes cover their share of the ground.
     */
    @Test
    void firestormAirIsTheFirePlumeLaw() {
        assertEquals(HeatPass.PLUME_WIDTH, constant("STORM_WIDTH"), 1e-12);
        GlslFunction heat = GlslFunction.parse(GLSL, "stormHeat"), excess = GlslFunction.parse(GLSL, "stormExcess"),
                speed = GlslFunction.parse(GLSL, "stormSpeed"), radius = GlslFunction.parse(GLSL, "stormRadius"),
                cover = GlslFunction.parse(GLSL, "stormCover");
        for (double spacing : new double[]{8, 32}) {
            for (double f = 0.002; f < 4; f *= 2.3) {
                FirePlume p = new FirePlume(f * spacing * spacing, FirePlume.CALM, Stability.D);
                double root = heat.call(Map.of("f", f, "spacing", spacing));
                for (double z = 0.05; z < 400; z *= 1.8) {
                    Map<String, Double> at = Map.of("heat", root, "inv", Math.pow(Math.max(z, 0.1), -1.0 / 3));
                    String where = "share " + f + ", spacing " + spacing + ", " + z + " m";
                    assertEquals(p.excess(z), excess.call(at), 2e-5 * p.excess(z), where);
                    assertEquals(p.axisSpeed(z), speed.call(at), 2e-5 * p.axisSpeed(z), where);
                    double r = Math.max(2 * p.size, HeatPass.PLUME_WIDTH * z);
                    assertEquals(r, radius.call(Map.of("f", f, "spacing", spacing, "z", z)), 1e-9 * r, where);
                    assertEquals(Math.min(1, Math.PI * r * r / (spacing * spacing)), cover.call(Map.of("r", r, "spacing", spacing)), 1e-6, where);
                }
            }
        }
    }

    /**
     * Air over ground that does not burn stays still: the firestorm's shift comes only from the burning cells the fire map holds
     * under the ray, read along each step (a field column across the whole zone would put the eye inside hot air everywhere in
     * it), and their share is that of the burning cells, not the footprint's mean (mean(f²)/mean(f)). The whole pass on
     * llvmpipe: {@code tools/heat_shimmer_gl.py}.
     */
    @Test
    void firestormShimmerReadsTheBurningCellsUnderTheRay() {
        String storm = GLSL.substring(GLSL.indexOf("vec2 stormShift("), GLSL.indexOf("vec2 heatShift("));
        assertTrue(GLSL.contains("textureLod(Sampler3, uv, lod).rg") && GLSL.contains("textureLod(Sampler4, uv, lod).rg"), "both slots' maps");
        assertTrue(storm.contains("for (int q = 0; q < STORM_TAPS; q++)"), "reads along the step");
        assertTrue(storm.contains("if (read.x * s.w <= 1e-5 || read.y <= 0.0) continue;"), "no burning share — no hot air");
        assertTrue(storm.contains("float f = read.y / read.x * s.w, part = min(1.0, read.x * read.x / read.y);"), "burning cells' own share");
        assertTrue(storm.contains("len * part * stormCover(r, s.y)"), "path through plumes is the burning, covered part");
        assertTrue(GLSL.contains("return shift + stormShift(dir, dist, res, wa, wb);"), "the field adds to the columns' shift");
    }
}
