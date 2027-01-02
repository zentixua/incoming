package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.scene.light.Sight;
import ua.zentix.base.api.BlackBody;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.Yield;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The laws of a fireball in the shader ({@code shaders/include/nuke.glsl}) are the same as in Java ({@link NukeExposure}, {@link NukeBall}): one changed alone breaks this test. */
class NukeGlslTest {
    private static final String GLSL = read("include/nuke.glsl");

    private static String read(String path) {
        try (InputStream in = NukeGlslTest.class.getResourceAsStream("/assets/incoming/shaders/" + path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** presentation of fireball ({@code nukeBallGain}, {@code nukeFilm}, {@code nukeFilmWhite}) - the same as {@link NukeExposure}. */
    @Test
    void ballExposureMatchesJava() {
        GlslFunction gain = GlslFunction.parse(GLSL, "nukeBallGain"), film = GlslFunction.parse(GLSL, "nukeFilm");
        GlslFunction white = GlslFunction.parse(GLSL, "nukeFilmWhite");
        for (double adapt : new double[]{1, 1200}) {
            for (double key = 0; key < 1e8; key = key * 1.3 + 0.001) {
                assertEquals(NukeExposure.gain(key, adapt), gain.call(Map.of("key", key, "adapt", adapt)), 1e-9, "key " + key);
            }
        }
        GlslFunction blinds = GlslFunction.parse(GLSL, "nukeBallBlinds");
        for (double l = 0; l < 1e6; l = l * 1.3 + 0.1) assertEquals(NukeExposure.blinds(l), blinds.call(Map.of("l", l)), 1e-9, "l " + l);
        for (double x = -0.5; x < 30; x += 0.01) {
            assertEquals(NukeExposure.film(x), film.call(Map.of("x", x)), 1e-12, "x " + x);
            assertEquals(NukeExposure.white(x), white.call(Map.of("top", x)), 1e-12, "x " + x);
        }
    }

    /**
     * 15 kt in the air, viewer at 4 km, clear (complaint 18.10: in the first seconds the “second sun” gives sharp shadows across the entire
     *  map). According to physics, the ball in the second maximum is a disk at ~6° at a height of ~9°, the light on the edge of it is ~250 times brighter than noon
     * (Glasstone and Dolan: P_max = 4·W^0,56 kt/s - the same), through 2 s - ~2,6 times. The face turned away from the ball sees
     *  the ground illuminated by it, the side and top also see the sky around the ball, scattered by air: at the second maximum they are
     *  times brighter than midday (on the screen they are white, like the face to the ball), and not in daylight alone 200 times darker
     * face to ball; through 2 s - the face to the ball is brighter than the side by a factor of 5–6.
     */
    @Test
    void ballLightsWhatFacesAway() {
        GlslFunction f = GlslFunction.parse(GLSL, "nukeBallFace");
        double kt = 15, hob = Yield.optimalBurstHeight(kt), range = 4000, sd = Sight.KOSCHMIEDER * Math.hypot(range, hob) / ThermalModel.VISIBILITY_CLEAR;
        for (double t : new double[]{FireballModel.secondMaximumSeconds(kt), 2}) {
            MushroomModel.Shape s = MushroomModel.shape(t, kt, hob, false);
            double d = Math.hypot(range, s.capY()), vy = s.capY() / d, flat = Math.sqrt(1 - vy * vy);
            double e = BlackBody.luminance(MushroomModel.edgeTemperature(t, kt, false)) * s.capR() * s.capR() / (d * d);
            double toward = e * face(f, flat, vy, 0, sd), away = e * face(f, -flat, vy, 0, sd);
            double side = e * face(f, 0, vy, 0, sd), top = e * face(f, vy, vy, 1, sd);
            String at = String.format(Locale.ROOT, "%.2f s: to the ball %.1f, away %.2f, sideways %.2f, top %.2f noon", t, toward, away, side, top);
            if (t < 1) {
                assertTrue(toward > 150 && toward < 300, at);
                assertTrue(away > 3 && side > 20 && top > 20, at);
            } else {
                assertTrue(toward > 1.5 && toward < 4, at);
                assertTrue(toward / side > 3 && toward / side < 7, at);
            }
        }
    }

    private static double face(GlslFunction f, double nv, double vy, double ny, double sd) {
        return f.call(Map.of("nv", nv, "vy", vy, "ny", ny, "sd", sd, "albedo", 0.2, "through", 1.0, "diffuse", 0.0));
    }

    /**
     * Light of the ball on the world ({@code fx_nuke}): decline from the middle - like {@link MushroomModel#light}; the world pixel under
     *  is like {@link NukeBall#relit}. Without the light of the ball, the pixel is the same (the shadow is the same fraction on the screen); the light falls according to the
     *  color of the block: a dark block brightens less, and a pixel darker than the open sky (cave, house) is the same number of times less;
     *  the color of a block is no whiter than white.
     */
    @Test
    void ballLightMatchesJava() {
        GlslFunction falloff = GlslFunction.parse(GLSL, "nukeBallFalloff");
        MushroomModel.Shape s = MushroomModel.shape(3, 15, 0, true);
        double lum = ua.zentix.base.api.BlackBody.luminance(ua.zentix.incoming.nuclear.model.FlashLight.temperature(3, 15, true, s.capR()));
        for (double d : new double[]{0, 100, s.capR(), 500, 2000, 9000}) {
            double r = s.capR();
            assertEquals(MushroomModel.light(s, 15, true, d) / lum, falloff.call(Map.of("d2", d * d, "r2", r * r)), 1e-9, "d = " + d);
        }
        GlslFunction relit = GlslFunction.parse(read("include/pall.glsl") + read("include/scene.glsl"), "relit");
        for (double world : new double[]{0, 0.05, 0.3, 0.8, 1}) {
            for (double kept : new double[]{0.4, 1}) {
                for (double open : new double[]{0.3, 1}) {
                    for (double added : new double[]{0, 0.01, 2, 300}) {
                        Map<String, Double> args = Map.of("world", world, "kept", kept, "open", open, "added", added);
                        assertEquals(NukeBall.relit(world, kept, open, added), relit.call(args), 1e-9, args.toString());
                    }
                }
            }
        }
        // without the ball light - the same pixel with the same shadow
        assertEquals(0.3 * 0.7, PallLight.display(NukeBall.relit(0.3, 0.7, 0.31, 0)), 1e-9);
        // light - according to the color of the block: the dark one brightens less than the light one, the pixel in the house is twice as dark as the sky - half as much
        double open = 0.31, light = 0.5;
        double bright = NukeBall.relit(0.3, 1, open, light) - PallLight.linear(0.3);
        double dark = NukeBall.relit(0.1, 1, open, light) - PallLight.linear(0.1);
        assertTrue(dark < bright, dark + " ≥ " + bright);
        double inside = NukeBall.relit(PallLight.display(PallLight.linear(0.3) / 2), 1, open, light) - PallLight.linear(0.3) / 2;
        assertEquals(bright / 2, inside, 1e-9);
        // the torch has a pixel brighter than the open sky - the block color is no whiter than white
        assertEquals(PallLight.linear(0.9) + light, NukeBall.relit(0.9, 1, open, light), 1e-9);
    }

    /**
     * The face's mean cosine to a ball that is a wide disc ({@code nukeBallCosine}): the plain cosine to a ball clear over the face's horizon, and for one half under it the light of the
     * half that shows (by adding up the disc).
     */
    @Test
    void aLowBallLightsTheGroundByItsUpperHalf() {
        GlslFunction f = GlslFunction.parse(GLSL, "nukeBallCosine");
        for (double wide : new double[]{0.05, 0.15, 0.3}) {
            for (double nv : new double[]{-wide, -wide / 2, 0, wide / 2, wide, 2 * wide, 0.9}) {
                double sum = 0, n = 0;
                for (double a = -0.995; a < 1; a += 0.01) for (double b = -0.995; b < 1; b += 0.01) if (a * a + b * b < 1) { sum += Math.max(nv + wide * b, 0); n++; }
                assertEquals(sum / n, f.call(Map.of("nv", nv, "wide", wide)), 0.05 * wide, "nv " + nv + ", wide " + wide);
            }
        }
    }

    /**
     * What the task of the ball's shadows asks of the frame by day, 15 kt on the ground, 1 to 2 km, 0.7 to 1.5 s: a wall facing the ball against one turned away and against its own kind in
     * shadow, and open ground against shaded ground, at the frame's one exposure with the daylight in it: at least 4 to 1, and the shade is not black.
     */
    @Test
    void litAndShadedPartsStandApartByDay() {
        GlslFunction face = GlslFunction.parse(GLSL, "nukeBallFace"), cosine = GlslFunction.parse(GLSL, "nukeBallCosine"), bounce = GlslFunction.parse(GLSL, "nukeBallBounce"), rough = GlslFunction.parse(GLSL, "nukeBallRough"), near = GlslFunction.parse(GLSL, "nukeBallNear");
        double kt = 15;
        double[] rgb = new double[4];
        for (double range : new double[]{1000, 1500, 2000}) for (double t : new double[]{0.7, 1, 1.5}) {
            MushroomModel.Shape s = MushroomModel.shape(t, kt, 0, true);
            ua.zentix.incoming.nuclear.model.FlashLight.world(s, kt, true, rgb);
            double d = Math.hypot(range, s.capY()), vy = s.capY() / d, flat = range / d, sd = Sight.KOSCHMIEDER * d / ThermalModel.VISIBILITY_CLEAR, e = rgb[3] * s.capR() * s.capR() / (d * d), wide = s.capR() / d;
            // the frame's exposure as the eye has followed the flash (NukeLight): daylight and the ball's light in one measure
            double r = Sight.exposure(1, e) / Sight.exposure(1, 0), day = NukeLight.daylightGain(r, 1, 0, 1), ball = Sight.exposure(1, e) * NukeLight.ballGain(r, 1, 0, 1);
            double[] lit = new double[2], shade = new double[2];
            for (int k = 0; k < 2; k++) {
                double nv = k == 0 ? flat : vy, ny = k, c = cosine.call(Map.of("nv", nv, "wide", wide)), direct = Math.exp(-sd);
                double rest = face(face, nv, vy, ny, sd) - direct * Math.max(nv, 0) + bounce.call(Map.of("sd", sd));
                shade[k] = day + ball * e * (rest - near.call(Map.of("nv", nv, "sd", sd)));
                lit[k] = day + ball * e * (rest + direct * (c + rough.call(Map.of("c", c, "ny", ny))));
            }
            double away = day + ball * e * (face(face, -flat, vy, 0, sd) + bounce.call(Map.of("sd", sd)));
            String at = String.format(Locale.ROOT, "%.0f m, %.1f s: wall %.2f, shaded %.3f, turned away %.3f; ground %.2f, shaded %.3f", range, t, lit[0], shade[0], away, lit[1], shade[1]);
            System.out.println(at);
            assertTrue(Math.min(lit[0], 1) / away >= 4 && lit[0] / shade[0] >= 4, at);
            assertTrue(Math.min(lit[1], 1) / shade[1] >= 3.5, at);
            assertTrue(away > 0.02 && shade[1] > 0.02, at);
        }
    }

    /** The ball surface pattern map in the shader ({@code nukeOctU}, {@code nukeOctV}) is the same as in Java ({@link NukeBallSurface}). */
    @Test
    void ballSurfaceMapMatchesJava() {
        GlslFunction u = GlslFunction.parse(GLSL, "nukeOctU"), v = GlslFunction.parse(GLSL, "nukeOctV");
        java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < 2000; i++) {
            double x = rnd.nextGaussian(), y = rnd.nextGaussian(), z = rnd.nextGaussian();
            Map<String, Double> a = Map.of("x", x, "y", y, "z", z);
            assertEquals(NukeBallSurface.octU(x, y, z), u.call(a), 1e-9);
            assertEquals(NukeBallSurface.octV(x, y, z), v.call(a), 1e-9);
        }
    }

    /**
     * The surface pattern appears in the shader ({@code nukeBallContrast}) as it is opened by the front ({@link
     * FireballModel#unmasked}): the place of the frame before the tear is the share of the open one - 1 ({@link NukeBall#ballSurface}).
     */
    @Test
    void ballSurfaceContrastMatchesTheBreakaway() {
        GlslFunction f = GlslFunction.parse(GLSL, "nukeBallContrast");
        double[] out = new double[2];
        for (double t = 0.0005; t < 0.5; t *= 1.1) {
            NukeBall.ballSurface(t, 600, 15, false, new float[]{0, 1, 2}, out);
            assertEquals(FireballModel.unmasked(t, 15), f.call(Map.of("f", out[0])), 1e-9, "t = " + t);
        }
    }

    /**
     * Pattern of the surface of the ball: to the minimum brightness - it is not there (place −1), to the break - the first frame, then the frames go forward with
     *  ascent; share of the pattern - while the ball is a ball (1 - share of the ring), without a read file - 0 (ball as before).
     */
    @Test
    void ballSurfaceFollowsTheBreakawayAndTheRollUp() {
        double[] out = new double[2];
        double y = 15;
        float[] rises;
        try (var in = NukeGlslTest.class.getResourceAsStream("/assets/incoming/textures/fx/nukeball.png"); var shape = NukeGlslTest.class.getResourceAsStream("/assets/incoming/textures/fx/nukeball.json")) {
            rises = NukeBallSurface.parse(in, shape).rises();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        NukeBall.ballSurface(0.5 * FireballModel.firstMinimumSeconds(y), 600, y, false, rises, out);
        assertEquals(-1, out[0], 0);
        assertEquals(1, out[1], 1e-12);
        NukeBall.ballSurface(FireballModel.breakawaySeconds(y), 600, y, false, rises, out);
        assertEquals(0, out[0], 1e-9);
        double last = -1;
        for (double t = 0.001; t < 40; t *= 1.1) {
            NukeBall.ballSurface(t, 600, y, false, rises, out);
            assertTrue(out[0] >= last, "frame not backward: " + t);
            last = out[0];
            assertEquals(1, out[1], 0);
            NukeBall.ballSurface(t, 600, y, false, (float[]) null, out);
            assertEquals(0, out[1], 0);
        }
        // frame - the path of ascent in radii: by the end of the folding at 15 kt - 4,1 radius from the 5 file, it does not go further than the last
        NukeBall.ballSurface(MushroomModel.rollUpSeconds(y, false), 600, y, false, rises, out);
        assertEquals(NukeBallSurface.frame(rises, FireballModel.surfaceRise(MushroomModel.rollUpSeconds(y, false), 600, y, false)), out[0], 1e-9);
        assertTrue(out[0] > 0.6 * (rises.length - 1) && out[0] < rises.length - 1, "frame to the end of folding: " + out[0]);
    }

    /** A ball darker than what stands round it is the smoke's to show: it leaves the picture without a step and never comes back. */
    @Test
    void theBallGivesWayAsItDarkens() {
        double last = 1;
        assertEquals(1, NukeBall.bright(100), 0);
        for (double l = 100; l > 0.01; l *= 0.98) {
            double b = NukeBall.bright(l);
            assertTrue(b <= last && last - b < 0.03, "luminance " + l);
            last = b;
        }
        assertEquals(0, last, 0);
    }

    /** The ball is gone while the smoke that burns in its place is still all but white: no step, never back, whole in the first second. */
    @Test
    void theBallIsGoneWhileItsSmokeIsStillWhite() {
        for (double kt : new double[]{.1, 1, 15, 100, 1000}) {
            double seconds = MushroomModel.rollUpSeconds(kt, false), last = 1; var cap = Mushroom.cap(kt, 0, false, 1, 1, 0, 0);
            for (double t = 0; t < seconds; t += .002 * seconds) { double left = NukeBall.stands(t, kt, false); assertTrue(left <= last && last - left < .05); last = left; if (left > 0) assertTrue(Mushroom.hot(t, kt, false, 1, 1, cap)[4] > 3500, kt + " kt, " + t + " s"); }
            assertEquals(0, last, 0);
        }
    }
}
