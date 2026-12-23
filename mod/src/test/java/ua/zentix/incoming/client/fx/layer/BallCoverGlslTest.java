package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fireball melting into the engine's smoke ({@code fx.fsh}, {@code ballCover}): its own soot goes before its fire. */
class BallCoverGlslTest {
    private static double cover(double a, double light, double share) throws IOException {
        String text = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/core/fx.fsh")).replaceAll("//[^\n]*", "");
        return share * GlslFunction.parse(text, "ballCover").call(Map.of("a", a, "light", light, "share", share));
    }

    @Test
    void sootGoesBeforeFire() throws IOException {
        assertEquals(1, cover(1, 0.1, 1), 1e-9);            // the burning ball is whole
        // a third of the way out dark soot is a faint film; what glows keeps its cover
        assertTrue(cover(1, 0.05, 1 / 3.) < 0.13);
        assertEquals(1 / 3., cover(1, 1, 1 / 3.), 1e-9);
        assertTrue(cover(0.4, 0.6, 0.5) <= 0.2 + 1e-9);     // never more than the frame has
    }
}
