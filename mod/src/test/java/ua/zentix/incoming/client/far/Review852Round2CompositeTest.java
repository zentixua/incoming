package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Review of PR #852, round 2: the pall composite applied one share to the whole ray (the volumes and the nuclear field
 * composited together), so a conventional volume's box in front of the dust wave's entry pulled the mushroom behind the dust
 * forward: opacity 0.86 laid in front for the volume's 0.3 (the reviewer's probe, Review852Round2CompositeProbe). The
 * composite now separates the two matters (fx_pall_composite frontOpacity, frontLight: the field's transmittance on the ray
 * from its noiseless depth, the volumes' the rest of the ray's) and gives each its own share. Read from the shader itself.
 */
class Review852Round2CompositeTest {
    static final String SRC;
    static {
        try {
            SRC = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/core/fx_pall_composite.fsh")).replaceAll("//[^\n]*", "");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static double call(String name, double rayT, double fieldFrontT, double fieldAllT, double boxes) {
        return GlslFunction.parse(SRC, name).call(Map.of("rayT", rayT, "fieldFrontT", fieldFrontT, "fieldAllT", fieldAllT, "boxes", boxes));
    }

    @Test
    void mushroomBehindTheDustStaysBehind() {
        double volume = 0.3, mushroom = 0.8, rayT = (1 - volume) * (1 - mushroom);
        // the volume's box wholly in front of the entry, the mushroom wholly behind it
        assertEquals(volume, call("frontOpacity", rayT, 1, 1 - mushroom, 1), 1e-6, "only the volume in front");
        assertEquals(volume / (volume + mushroom), call("frontLight", rayT, 1, 1 - mushroom, 1), 1e-6, "the volume's light in front");
        // the other way round: the mushroom in front, the volume behind
        assertEquals(mushroom, call("frontOpacity", rayT, 1 - mushroom, 1 - mushroom, 0), 1e-6, "only the mushroom in front");
        // both in front: the whole ray
        assertEquals(1 - rayT, call("frontOpacity", rayT, 1 - mushroom, 1 - mushroom, 1), 1e-6, "both in front");
        assertEquals(1, call("frontLight", rayT, 1 - mushroom, 1 - mushroom, 1), 1e-6, "all the light in front");
    }

    /** Without volumes the field is the whole ray (fieldAllT = rayT): main's split, front opacity 1 − max(field in front, ray). */
    @Test
    void fieldAloneSplitsAsBefore() {
        for (double rayT : new double[]{0, 0.05, 0.3, 0.9})
            for (double front : new double[]{0.02, 0.4, 0.95, 1}) {
                double tau = Math.max(front, rayT);
                assertEquals(1 - tau, call("frontOpacity", rayT, front, rayT, 0), 1e-6, "opacity, ray " + rayT + " front " + front);
                // an opaque ray (rayT 0, dust_wall_contract_gl crossing): 0/0 once gave a non-existent volume half the light
                assertEquals((1 - tau) / (1 - rayT), call("frontLight", rayT, front, rayT, 0), 1e-6, "light, ray " + rayT + " front " + front);
            }
    }
}
