package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a fire among dense smoke keeps of its light ({@code keptBefore}: engine's {@code front.glsl}, the layer's {@code matter_front.glsl}, the library's {@code fireball.fsh}).
 * The volume it is read from has a texel for 16 pixels; a ray that ended in one says 0, the next one still .03.
 */
class MatterFrontGlslTest {
    private static final List<Path> READERS = List.of(Path.of("matter/src/main/resources/assets/matter/shaders/front.glsl"),
            Path.of("src/main/resources/assets/incoming/shaders/include/matter_front.glsl"), Path.of("effects/src/blast/resources/assets/zentix_effects/shaders/core/fireball.fsh"));

    /** Share kept with {@code v} seen up to the fire, {@code w} up to the world, {@code p} in the finished picture. */
    private static double kept(Path file, double v, double w, double p) throws IOException {
        return GlslFunction.parse(Files.readString(file).replaceAll("//[^\n]*", ""), "keptBefore").call(Map.of("v", v, "w", w, "p", p));
    }

    @Test
    void denseSmokeLeavesNoSquaresInAFire() throws IOException {
        for (Path f : READERS) for (double v : new double[]{.05, .2, .5}) {
            // from the middle of a texel whose ray ended to the next, a pixel at a time
            double last = kept(f, v, 0, 0);
            for (int i = 1; i <= 16; i++) {
                double now = kept(f, v, .034 * i / 16, 0);
                assertTrue(Math.abs(now - last) < .03, f + ": " + v + " at pixel " + i + ": " + last + " " + now);
                last = now;
            }
        }
    }

    @Test
    void theFireKeepsWhatTheSmokeBeforeItLeaves() throws IOException {
        for (Path f : READERS) {
            for (double v : new double[]{.1, .2, .5, .9}) assertEquals(v, kept(f, v, 0, 0), .005, f + ": opaque behind");
            assertEquals(.3, kept(f, .3, .3, .3), 1e-3, "all of it stands before");
            assertEquals(1, kept(f, 1, .3, .3), 1e-3, "none does");
            assertEquals(0, kept(f, 0, 0, 0), 1e-6, "nothing shines through what hides all");
            assertEquals(1, kept(f, 1, 1, 1), 1e-6, "clear air");
        }
    }

    /** Past the volume's last slice all smoke stood before the fire: a mushroom's dark column over its ball, seen from ten kilometres. */
    @Test
    void theVolumeReachesABurstSeenFromTenKilometres() throws IOException {
        Path engine = Path.of("matter/src/main");
        int slices = number(engine.resolve("java/ua/zentix/matter/MatterPicture.java"), "FRONT_SLICES = (\\d+)");
        double end = Math.pow(2, (slices - 1) * 12 / 31.) - 1, slice = Math.pow(2, 12 / 31.);
        assertTrue(end > 10_000 * slice, "last slice at " + end + " m: a face is read a slice before itself, and the world behind it");
        for (Path f : READERS) assertEquals(slices, number(f, "\\* 31\\.0? / 12\\.0? \\+ 0?\\.5\\) / (\\d+)\\."), f + " reads by as many slices");
        String march = Files.readString(engine.resolve("resources/assets/matter/shaders/march.csh"));
        assertEquals(2, march.split("slice < " + slices + "\\b", -1).length - 1, "march.csh fills them all");
        // how far rays go for it, and where the world behind a fire is read
        for (var at : Map.of(engine.resolve("resources/assets/matter/shaders/march.csh"), "end = (\\d+)\\.; j", Path.of("src/main/resources/assets/incoming/shaders/include/fx_pixel.glsl"), "min\\(world, (\\d+)\\.0\\)",
                READERS.get(2), "w = front\\(on, (\\d+)\\.0\\)").entrySet()) assertEquals(end, number(at.getKey(), at.getValue()), 100, at.getKey() + " goes to the last slice");
    }

    private static int number(Path file, String what) throws IOException {
        var m = java.util.regex.Pattern.compile(what).matcher(Files.readString(file)); assertTrue(m.find(), file + " holds no " + what); return Integer.parseInt(m.group(1));
    }
}
