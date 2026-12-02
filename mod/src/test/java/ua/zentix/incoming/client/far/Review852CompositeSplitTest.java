package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Review of PR #852, rounds 2 and 3: the rays hold the conventional volumes and the nuclear field composited together, and the
 * composite split them at a surface (the dust wave's entry, a pane) first with one share on the whole ray (round 2: a mushroom
 * behind the entry laid in front at 0.86 for a volume's 0.30), then with the volumes' transmittance guessed from the ray over a
 * noiseless field (round 3, Review852Round3CompositeProbe: a billow lobe behind the entry laid in front at 0.70 for 0, a cloud
 * in front of a ray cut past the dust's seen depth drawn behind it, 0.00 for 0.30). The ray pass now writes the volumes' own
 * transmittance (fx_pall heroColor, the history's right half), the field's is the ray's over it, and each takes its own share
 * (fx_pall_composite fieldOnRay, frontOpacity, frontLight, read from the shader itself).
 */
class Review852CompositeSplitTest {
    static final String SRC;
    static {
        try {
            SRC = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/core/fx_pall_composite.fsh")).replaceAll("//[^\n]*", "");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static double call(String name, double rayT, double fieldFrontT, double volumeT, double boxes) {
        return GlslFunction.parse(SRC, name).call(Map.of("rayT", rayT, "fieldFrontT", fieldFrontT, "volumeT", volumeT, "boxes", boxes));
    }

    /** Round 2: a volume (0.3) wholly in front of the entry, a mushroom (0.8) wholly behind it. */
    @Test
    void mushroomBehindTheDustStaysBehind() {
        double volume = 0.3, mushroom = 0.8, rayT = (1 - volume) * (1 - mushroom);
        assertEquals(volume, call("frontOpacity", rayT, 1, 1 - volume, 1), 1e-6, "only the volume in front");
        assertEquals(volume / (volume + mushroom), call("frontLight", rayT, 1, 1 - volume, 1), 1e-6, "the volume's light in front");
        assertEquals(mushroom, call("frontOpacity", rayT, 1 - mushroom, 1 - volume, 0), 1e-6, "the mushroom in front, the volume behind");
        assertEquals(1 - rayT, call("frontOpacity", rayT, 1 - mushroom, 1 - volume, 1), 1e-6, "both in front");
    }

    /** Round 3 (a): a billow lobe outside the noiseless envelope behind the entry, a volume's box in front but no volume matter. */
    @Test
    void billowLobeBehindTheDustStaysBehind() {
        assertEquals(0, call("frontOpacity", 0.3, 1, 1, 1), 1e-6, "the lobe stays behind the dust");
        assertEquals(0, call("frontLight", 0.3, 1, 1, 1), 1e-6, "none of its light in front");
    }

    /** Round 3 (b): a 0.3 cloud in front of the entry, the mushroom behind it cut where the ray stopped gathering. */
    @Test
    void volumeInFrontOfACutRayStaysInFront() {
        assertEquals(0.3, call("frontOpacity", 0.7 * 0.25, 1, 0.7, 1), 1e-6, "the cloud in front of the dust");
    }

    /** Without volumes (volumeT 1) the field is the whole ray: main's split, front opacity 1 − max(field in front, ray). */
    @Test
    void fieldAloneSplitsAsBefore() {
        for (double rayT : new double[]{0, 0.05, 0.3, 0.9})
            for (double front : new double[]{0.02, 0.4, 0.95, 1}) {
                double tau = Math.max(front, rayT);
                assertEquals(1 - tau, call("frontOpacity", rayT, front, 1, 0), 1e-6, "opacity, ray " + rayT + " front " + front);
                assertEquals((1 - tau) / (1 - rayT), call("frontLight", rayT, front, 1, 0), 1e-6, "light, ray " + rayT + " front " + front);
            }
    }

    /** Opaque volumes leave nothing to tell the field: no field matter there, the volumes' share alone. */
    @Test
    void opaqueVolumesTellNoField() {
        assertEquals(1, call("fieldOnRay", 0, 0, 0, 0), 1e-6);
        assertEquals(0.5, call("frontOpacity", 0, 1, 0, 0.5), 1e-6, "half the opaque volumes' boxes in front");
    }
}
