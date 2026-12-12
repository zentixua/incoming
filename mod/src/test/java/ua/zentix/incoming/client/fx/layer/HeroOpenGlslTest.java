package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Strike smoke and dust are outdoor air ({@code hero.glsl} {@code heroOpen}): none inside opaque blocks (skylight 0), none in
 * a room beyond a few blocks of its doorway, the whole of it under open sky and under a leaf canopy. The density, the crowd chord and the billows
 * all take the share, so smoke beside a house neither stands in its walls nor fills its rooms.
 */
class HeroOpenGlslTest {
    private static final Path HERO = Path.of("src/main/resources/assets/incoming/shaders/include/hero.glsl");

    private static String source() throws IOException {
        return Files.readString(HERO).replaceAll("//[^\n]*", "");
    }

    private static double share(GlslFunction f, int skylight) {
        return f.call(Map.of("sky", skylight / 15.0, "HERO_OPEN_REACH", 3.0));
    }

    @Test
    void skylightGivesTheOutdoorShare() throws IOException {
        String glsl = source();
        assertTrue(glsl.contains("const float HERO_OPEN_REACH = 3.0;"), "the doorway reach the test assumes");
        GlslFunction share = GlslFunction.parse(glsl, "heroOpenShare");
        // open sky and the block under it: whole
        assertEquals(1, share(share, 15), 1e-9);
        assertEquals(1, share(share, 14), 1e-9);
        // a doorway's first blocks inside: thinning
        assertEquals(2 / 3.0, share(share, 13), 1e-6);
        assertEquals(1 / 3.0, share(share, 12), 1e-6);
        // deeper in a room and inside opaque blocks: none
        for (int s = 11; s >= 0; s--) assertEquals(0, share(share, s), 1e-9, "skylight " + s);
    }

    @Test
    void aForestFloorIsOpenAirARoomIsNot() throws IOException {
        GlslFunction share = GlslFunction.parse(source(), "heroOpenShare");
        // the window's B channel (OpenAir.dustOpen) as the shader reads it: above the column's dust surface, which leaves let
        // through, the whole at any skylight (a closed canopy leaves the floor 11 or less); under a roof the doorway falloff
        for (int s = 0; s <= 15; s++) assertEquals(1, share(share, OpenAir.dustOpen(true, s) / 17), 1e-9, "forest floor, skylight " + s);
        assertEquals(1, share(share, OpenAir.dustOpen(false, 14) / 17), 1e-9);
        assertEquals(2 / 3.0, share(share, OpenAir.dustOpen(false, 13) / 17), 1e-6);
        for (int s = 11; s >= 0; s--) assertEquals(0, share(share, OpenAir.dustOpen(false, s) / 17), 1e-9, "room, skylight " + s);
        // the shader reads that channel, its own voxel and the blend
        assertEquals(2, source().split("PALL_OPEN_SIZE, 0\\.0\\)\\.b;", -1).length - 1, "heroOpen reads the B channel twice");
    }

    @Test
    void everyDensityTakesTheShare() throws IOException {
        String glsl = source();
        // the seen envelope (the carve's and the grid cells' samples), the billowed samples and the crowd's chord: no path the
        // eye sees keeps matter indoors
        assertTrue(glsl.contains("return heroSmoothSum(p) * heroOpen(p);"), "heroSmoothSeen");
        assertEquals(1, glsl.split("sq = heroSmoothSeen\\(dir \\* tq\\);", -1).length - 1, "the grid's envelope samples");
        // the carve's envelope keeps its parts (the low share apart) and the billowed sum its low part, all in outdoor air
        assertTrue(glsl.contains("vec3 s3 = heroSmooth(dir * tq) * heroOpen(dir * tq);"), "the carve's envelope samples");
        assertTrue(glsl.contains("sum += (sq.x + sq.y + sq.z + sg) * open;"), "the carve's billowed samples");
        assertTrue(glsl.contains("low += (sq.z + sg) * open;"), "the carve's billowed low part");
        assertTrue(glsl.contains("float open = heroOpen(p);"), "heroSig");
        assertTrue(glsl.contains("float open = heroOpen(dir * gChAt);"), "heroCrowd");
        // a voxel's own skylight keeps the full share at a ground face beside an opaque block
        assertTrue(glsl.contains("return max(heroOpenShare(own), heroOpenShare(lin));"), "heroOpen");
    }
}
