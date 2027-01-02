package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Far dust and the land beside it stand in one light of the ball. */
class DustLightTest {
    /** By night at 4.5 s of 15 kt the dust had an eightieth of the land's light, dark blue over orange land. And no step from the ball's light to the cloud's own as the fire goes out, to an eye that follows it. */
    @Test
    void farDustIsLitLikeTheLandAndWithoutAStep() {
        double away = 1500, night = 1 / 1200.;
        for (double kt : new double[]{1, 15, 100, 1000}) for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : 240 * Math.cbrt(kt);
            var cap = Mushroom.cap(kt, hob, surface, 1, 1, 0, 0);
            double[] light = new double[9], far = new double[9], world = new double[4];
            double before = Double.NaN, end = Math.max(14, 1.5 * MushroomModel.rollUpSeconds(kt, surface));
            for (double t = .5; t < end; t += 1 / 24.) {
                var s = MushroomModel.shape(t, kt, hob, surface);
                Mushroom.shine(s, kt, surface, cap.apply(t), 1, light);
                System.arraycopy(light, 0, far, 0, 9); Detonated.beyond(s, kt, surface, 1, far);
                FlashLight.world(s, kt, surface, world);
                double near = FlashLight.dilution(s.capR(), away), dust = (light[4] * (1 - light[7]) + far[4] * (1 - far[7])) * Math.pow(light[3] / away, 2), land = world[0] * near;
                String at = kt + " kt at " + t + " s: dust " + dust + ", land " + land;
                assertTrue(light[7] >= 0 && light[7] <= 1, at + ", kept in " + light[7]);
                assertTrue(dust >= .99 * land, at);
                double seen = Math.pow(dust / (night + world[3] * near), 1 / 2.2);
                assertTrue(Double.isNaN(before) || Math.abs(seen - before) < .06, at + ": on screen " + before + " to " + seen);
                before = seen;
            }
        }
    }

    /** The cloud's own smoke has nothing of that light: with one light for both the cap turned white at 4 s of 15 kt and went dark within a third of a second at 7. What the engine makes of the two numbers is read from its shader. */
    @Test
    void theCloudItselfIsLitByItsOwnFireAlone() throws IOException {
        double[] far = new double[9];
        for (double t = .5; t < 12; t += .5) {
            var s = MushroomModel.shape(t, 15, 0, true);
            Mushroom.shine(s, 15, true, Mushroom.cap(15, 0, true, 1, 1, 0, 0).apply(t), 1, far); Detonated.beyond(s, 15, true, 1, far);
            assertTrue(far[7] >= .5 && far[7] < 1, "a wall near the ball only while less than half is kept in: " + far[7]);
            assertTrue(far[8] == 2, "a core gone out: neither the ball it was nor the core shines");
        }
        String light = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/light.csh"));
        assertTrue(light.contains("wall = great_ * max(off, 1. - smoothstep(0., .5, kept))"));
        assertTrue(light.contains("near = core * min(2. - dies, 1.)") && light.contains("was = 1. - core;") && light.contains("through * was * was * was * was; beyond += ball[i].c.rgb * u * u * left * wall"));
    }

    /**
     * Smoke that hangs far from a nuclear ball has a lit side and a shaded one, by the engine's own numbers: a trail of a minute and a half, 150 m wide and .02 a metre thick, in light many times over white. Its shade was that of its last
     * 16 m and was held back under white together with the light, so both sides were alike and it hung as an even orange patch.
     */
    @Test
    void farSmokeHasAShadedSide() throws IOException {
        String light = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/light.csh"));
        double body = number(light, "BODY"), clear = number(light, "CLEAR"), key = number(light, "KEY"), round = number(light, "BY_DAY"), wide = 150, thick = .02;
        double through = Math.exp(-.42 * thick * (Math.min(body, wide) + clear * wide)), sky = Math.exp(-.42 * thick * wide / 2);
        double shaded = (key * through + round * sky) / (key + round), shown = Math.pow(shaded, 1 / 2.2);
        assertTrue(shown < .75, "its far side is " + shown + " as bright on the screen as the near one");
        assertTrue(light.contains("lit = (max(beyond.x, max(beyond.y, beyond.z)) + shut_) * gives; if (lit > BALLLIT)"), "held back by the light it stands in, not by what comes through");
        assertTrue(light.contains("mix(NARROW, 1., much) * depth(own, e / max(r, 1e-3), L, 4, much > 0. ? TOP + 1 : 2, min(mix(NEARBY, BODY, much),"), "its own body's shade");
        assertTrue(light.contains("float smoke = DARK == 1 && near_.w > 1e-6 ? min(carried_ / near_.w, 1.) : 0.;") && light.contains("much = smoke * off,"), "dust and empty places keep their law, and so does the burst's own cloud");
    }

    /** What hangs by itself is the soot and the drops the cells carry. Told by colour, drops in one cell with brown soil were none, and pale enough soil was drops. */
    @Test
    void smokeIsToldByWhatTheCellsCarry() throws IOException {
        String light = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/light.csh"));
        assertTrue(light.contains("carried_ += a1.x + textureLod(MIST,") && light.contains("carried_ = textureLod(HEAT, at, 0.).x + textureLod(MIST, at, 0.).x;"), "soot and drops");
        assertTrue(!light.substring(light.indexOf("float smoke = "), light.indexOf("// a node inside blocks")).contains("near_.g"), "never by colour");
    }

    /** Under a shader pack only white matter takes the pack's white: soot and soil keep their light, a fire's light is left, and so are great clouds and waves. */
    @Test
    void onlyPaleMatterTakesThePacksWhite() throws IOException {
        String march = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/march.csh"));
        var pale = java.util.regex.Pattern.compile("PALE = vec2\\((\\.\\d+), (\\.\\d+)\\)").matcher(march); assertTrue(pale.find());
        double from = Double.parseDouble(pale.group(1)), to = Double.parseDouble(pale.group(2));
        for (var g : java.util.List.of(ua.zentix.incoming.client.matter.source.Ground.SOIL, ua.zentix.incoming.client.matter.source.Ground.TURF)) assertTrue((g.dust.red() + g.dust.blue()) / 2 <= from, g + " keeps its light");
        assertTrue(.93 >= to, "drops have all of it (look.csh)");
        assertTrue(march.contains("* mix(vec3(1), WHITE, pale) + ms * gl;") && march.contains("pale *= (1. - vast_) * (1. - min(max(laid, wave_), 1.));"));
    }

    /** Thin smoke beside it is lit by the same law ({@code tools/tube_gl.py} draws it): a trail was bluish white before an orange evening where the thick smoke it came out of was orange. */
    @Test
    void thinSmokeTakesThePacksWhiteAsThickSmokeDoes() throws IOException {
        String march = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/march.csh")), tubes = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/core/fx.fsh"));
        var thick = java.util.regex.Pattern.compile("\\bPALE = vec2\\((\\.\\d+), (\\.\\d+)\\)").matcher(march); var thin = java.util.regex.Pattern.compile("TUBE_PALE = vec2\\(0(\\.\\d+), 0(\\.\\d+)\\)").matcher(tubes);
        assertTrue(thick.find() && thin.find()); assertEquals(thick.group(1), thin.group(1)); assertEquals(thick.group(2), thin.group(2));
        assertTrue(tubes.contains("mix(vec3(1.0), TubeWhite, smoothstep(TUBE_PALE.x, TUBE_PALE.y, tubeAlbedo.g))") && tubes.contains("tubeSky * white * ("));
        assertTrue(Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/fx/layer/TubePass.java")).contains("WorldLight.packWhite("), "told by the one law of the scene's light");
    }

    private static double number(String shader, String name) {
        var m = java.util.regex.Pattern.compile("\\b" + name + " = (\\d*\\.?\\d*)").matcher(shader); assertTrue(m.find(), name); return Double.parseDouble(m.group(1));
    }

    /** For a player who switched the flash off nothing the ball lights is white, and far dust is no darker than the land, by the engine's own law of a great ball's light, at every distance and brightness of the frame. */
    @Test
    void withTheFlashOffNoSmokeIsWhiteAndNoneBlack() {
        double[] own = new double[9], far = new double[9], world = new double[4];
        double most = .5;
        for (double by : new double[]{.01, 1, 1000}) for (double kt : new double[]{1, 15, 1000}) for (double t = .3; t < 14; t += .1) {
            var s = MushroomModel.shape(t, kt, 0, true);
            Mushroom.shine(s, kt, true, Mushroom.cap(kt, 0, true, 1, 1, 0, 0).apply(t), 1, own); Detonated.held(own, by, most);
            Detonated.wide(s, kt, true, 1, by, most, far); FlashLight.world(s, kt, true, world);
            assertTrue(far[7] == 0 && far[8] == 2, "a wall everywhere, and no core that shines");
            for (double r = s.capR(); r < 20 * s.capR(); r *= 1.03) {
                double off = MushroomModel.smooth(1.5, 3, r / own[3]), near = 1 - MushroomModel.smooth(0, .5, own[7]), u = Math.min(own[3] / r, 1), v = Math.min(far[3] / r, 1);
                String at = kt + " kt at " + t + " s, " + r + " m: ";
                // with what comes from the lit ground and air round it (ROUND_), of dust that gives back .7
                for (int c = 4; c < 7; c++) {
                    double falls = by * (own[c] * (1 - own[7]) * Math.max(off, near) * u * u + far[c] * v * v);
                    assertTrue(falls * 1.8 * .7 < .85, at + falls);
                }
                double land = by * Math.max(world[0], Math.max(world[1], world[2])) * FlashLight.dilution(s.capR(), r), held = land / Math.sqrt(1 + land * land / (most * most));
                double dust = by * Math.max(far[4], Math.max(far[5], far[6])) * v * v;
                assertTrue(dust >= .85 * held, at + "dust " + dust + ", land " + held);
            }
        }
    }
}
