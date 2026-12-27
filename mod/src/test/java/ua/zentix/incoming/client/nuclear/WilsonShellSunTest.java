package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.nuclear.Detonation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Wilson shell takes the sun at its crossing's altitude, as the mushroom and dust beside it. */
class WilsonShellSunTest {
    @Test
    void wilsonShellUsesTheBeamAtItsCrossingHeight() throws IOException {
        Detonation burst = new Detonation(1, new Vec3(0, 63, 0), 63, 1000, true, 0, 0, 0,
                20_000, 7, 1f, false, 1f);
        BlastWall wall = new BlastWall(burst, true);
        float[] slot = new float[BlastWall.SLOT];
        assertTrue(wall.slot(6, slot));
        assertTrue(slot[18] > 0, "A humid 1 Mt ground burst has a Wilson shell at six seconds");

        double height = 0.85 * slot[16];
        double sun = Math.sin(Math.toRadians(3));
        double[] ground = new double[3];
        double[] crossing = new double[3];
        Sight.sunThroughAir(sun, 0, ground);
        Sight.sunThroughAir(sun, height, crossing);
        String fixture = String.format(Locale.ROOT,
                "horizontal ray at %.0f m, sun 3 degrees: sea-level RGB %s; crossing RGB %s",
                height, Arrays.toString(ground), Arrays.toString(crossing));
        assertTrue(crossing[1] > 4 * ground[1], fixture);

        String frame = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/nuclear/NukePall.java"));
        assertTrue(frame.contains("high = Math.max(high, y + 0.85 * WALL[16])") && frame.contains("SKY.sunAt(SKY.eyeUp + high, BEAM)"),
                fixture + "; the shell takes the beam of the eye's height");
    }
}
