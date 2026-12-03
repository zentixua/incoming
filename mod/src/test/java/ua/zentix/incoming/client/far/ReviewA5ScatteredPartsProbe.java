package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.Puffs;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Review of A5 (probe, kept as the regression test): a scattered source must mark each of its parts ({@code Sink.part}), or the
 * matter rows draw the whole source as ONE capsule. {@code ScatteredMatterTest} calls {@code part()} by hand and never runs the
 * sources' own emission. The flash's smoke ({@code Puffs.spread()}) and the breach streaks ({@code BlastDust.emit}) never call it.
 */
class ReviewA5ScatteredPartsProbe {
    /** 40 flash-smoke puffs 30 m apart over a city: 40 capsules, one each. Fails with 1 part: a single 600 m blob. */
    @Test
    void flashSmokePuffsAreOneCapsuleEach() {
        Puffs smoke = new Puffs(CloudModel.Air.STANDARD, 0.71f, 0.68f, 0.65f, 1, s -> s).spread();
        for (int i = 0; i < 40; i++) smoke.add(30 * i - 600, 70, 15 * (i % 7), 0, 1e6, 600, 1, 0.5, 0, 0, Double.NaN);
        assertTrue(smoke.size() > 0, "puffs live");
        MatterRows.Capture c = MatterRows.sink(smoke, 4242);
        smoke.emit(0.05, c);
        assertTrue(c.n >= smoke.size(), "clumps captured: " + c.n);
        assertEquals(smoke.size(), c.parts, "each flash-smoke puff its own capsule (parts captured: " + c.parts + ")");
    }

    /** The breach streaks' emission marks a part per streak (source check: BlastDust needs a live detonation to run). */
    @Test
    void breachStreaksMarkTheirParts() throws Exception {
        String src = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/nuclear/BlastDust.java"));
        assertTrue(src.contains("out.part()"), "BlastDust.emit never calls out.part(): 256 streaks over a city become one capsule");
    }
}
