package ua.zentix.incoming.client.fx.particle;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke particles of conventional strikes and launches (debris tails, ignition smoke, camera dust, dust rings) take the
 * quiet-smoke look ({@code SoftLook}); fire, sparks, flashes, the fireball and ash do not, and the nuclear effects keep
 * their own look.
 */
class QuietParticlesTest {
    @Test
    void smokeAndDustAreQuietFireIsNot() {
        assertTrue(Fx.smoke().soft, "smoke");
        assertTrue(Fx.ring().soft, "dust ring");
        assertTrue(Fx.smoke().trail(Fx.smoke(), 0.8f, 0.7f).trail.soft, "a debris tail is smoke");
        assertFalse(Fx.fire().soft, "fire");
        assertFalse(Fx.spark().soft, "spark");
        assertFalse(Fx.flash().soft, "flash");
        assertFalse(Fx.flake(false).soft, "ash");
        assertFalse(Fx.smoke().soft(false).soft, "opted out");
    }

    @Test
    void nuclearSmokeKeepsItsLook() throws IOException {
        for (String f : new String[]{"NukeWater", "NukeDust"}) {
            String src = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/nuclear/" + f + ".java"));
            assertFalse(src.replace("Fx.smoke().soft(false)", "").contains("Fx.smoke()"), f + ": every smoke particle opts out");
        }
    }
}
