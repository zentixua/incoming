package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.StemDust;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mushroom stem stands on the ground under it ({@code mushroom.glsl}: {@code mushStemSigma}), not on a plane under ground
 * zero's ground: the world's depth ends a ray at the real ground, so a stem cut at a fixed height leaves a player whose ground
 * lies under that height in clear air below the horizon and in the stem's dust above it, and in dust all round once the eye
 * rises through it (300 kt at 1.5 km, four minutes on: the stem's extinction 0.123 per block from its own base radius of 1671
 * blocks down to its cut 173 blocks under ground zero's ground, none below). The rays' own bounds and empty-space skip
 * ({@code mushLine}, {@code mushGap}) follow it: {@code tools/mushroom_stem_floor_gl.py}.
 */
class MushroomStemFloorTest {
    private static final String GLSL = read("mushroom.glsl"), PALL = read("fx_pall.glsl");

    private static String read(String include) {
        try (InputStream in = MushroomStemFloorTest.class.getResourceAsStream("/assets/incoming/shaders/include/" + include)) {
            assertNotNull(in, include);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theStemReachesTheGroundUnderIt() {
        GlslFunction density = GlslFunction.parse(GLSL, "mushStemSigma");
        int checked = 0;
        for (double kt : new double[] {1, 15, 300}) {
            for (double seconds : new double[] {60, 240, 600}) {
                MushroomModel.Shape s = MushroomModel.shape(seconds, kt, 0, true, 3000, StemDust.of(kt, 0, true, 20_000));
                if (s.stemTau() <= 0) continue;
                double r = MushroomModel.stemRadius(0, s.stemR(), MushroomModel.dustFlare(s)), bottom = s.capBottom();
                double above = density.call(Map.of("h", 10.0, "capBot", bottom, "tau", s.stemTau(), "radius", r));
                assertTrue(above > 0, kt + " kt, " + seconds + " s: the stem above ground zero's ground");
                // a valley under ground zero's ground: at the eye's height, both sides of where main cut it, and far under it
                for (double h : new double[] {-1, -0.02 * bottom + 1, -0.02 * bottom - 1, -0.1 * bottom, -2000}) {
                    double under = density.call(Map.of("h", h, "capBot", bottom, "tau", s.stemTau(), "radius", r));
                    assertEquals(above, under, 1e-9 * above, kt + " kt, " + seconds + " s: the stem's extinction " + -h + " blocks under ground zero's ground");
                }
                checked++;
            }
        }
        assertTrue(checked >= 6, "stems checked: " + checked);
    }

    /**
     * The near volume (the pall within 256 blocks: everything near the eye) takes the mushrooms on each cell's ray up to its own
     * far boundary. Called as with no world behind it (scene 1e9), {@code mushSetup} ends a downward ray at ground zero's ground,
     * and no cell under that height takes the stem: from ground lower than ground zero's, the stem over the horizon alone.
     */
    @Test
    void theNearVolumeTakesTheStemDownToTheWorld() {
        int from = PALL.indexOf("#ifdef PALL_FROXEL"), to = PALL.indexOf("#else", from);
        assertTrue(from >= 0 && to > from, "fx_pall.glsl: the near volume's cell pass");
        String cell = PALL.substring(from, to).replaceAll("\\s+", " ");
        assertTrue(cell.contains("mushSetup(dir, PallFroxel.z / axis)"), "the cell's mushrooms up to the volume's far boundary");
        assertTrue(!cell.contains("mushSetup(dir, 1e9)"), "a cell is no ray without a world behind it");
    }

    /**
     * With no floor of its own the stem is outdoor air, as the pall's haze and the smoke are ({@code pallOpen}: Minecraft's
     * sky light): a sealed bunker or a cave under the stem stays clear at any depth (a 12-block room 80 blocks under a 1 kt
     * ground zero would take optical depth 11 of stem dust, 15 kt at four minutes 122 blocks down 0.81), and near-volume cells
     * in the rock under the eye skip the mushroom's field (the eye inside the stem looking 45° down ran it in 6 times as many
     * cells). {@code mushStep} serves the rays and the near volume alike.
     */
    @Test
    void theStemIsOutdoorAir() {
        String step = body(PALL, "vec4 mushStep(");
        int open = step.indexOf("open = pallOpenHere(p)"), field = step.indexOf("mushAt(");
        assertTrue(open >= 0 && open < field, "mushStep reads the outdoor air before the mushroom's field");
        assertTrue(step.contains("if (open <= 0.0)"), "closed air skips the field");
        for (String part : new String[] {"sum += r * open", "heat += partHeat * open", "glow += partGlow * open", "film += partFilm * open"}) {
            assertTrue(step.contains(part), "mushStep: " + part);
        }
    }

    private static String body(String source, String head) {
        int at = source.indexOf(head);
        assertTrue(at >= 0, head);
        int depth = 0, i = source.indexOf('{', at);
        for (int j = i; j < source.length(); j++) {
            if (source.charAt(j) == '{') depth++;
            else if (source.charAt(j) == '}' && --depth == 0) return source.substring(i, j + 1);
        }
        throw new IllegalStateException(head);
    }
}
