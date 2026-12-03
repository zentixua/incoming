package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.Puffs;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of PR #852, finding 1: with the volume on, the nuclear sources (BlastDust breach streaks, FrontDust, the flash's smoke)
 * went to the matter rows, whose ten capsules in emission order smeared 256 streaks over a city into 304–660 m blobs (clear air
 * 300 m inside the breach ring at τ 0.14). They keep their puffs ({@link SmokeGrid.Source#matterRows}); conventional sources go
 * to the rows. The routing itself: {@code SmokePuffs.collect}.
 */
class Review852RoutingTest {
    static boolean rows(String className) throws Exception {
        Class<?> c = Class.forName(className);
        SmokeGrid.Source s = (SmokeGrid.Source) Mockito.mock(c, Mockito.CALLS_REAL_METHODS);
        return s.matterRows();
    }

    @Test
    void nuclearSourcesKeepTheirPuffs() throws Exception {
        assertFalse(rows("ua.zentix.incoming.client.nuclear.BlastDust"), "breach streaks");
        assertFalse(rows("ua.zentix.incoming.client.fx.FrontDust"), "front dust");
        assertFalse(new Puffs(CloudModel.Air.STANDARD, 0.7f, 0.7f, 0.7f, 1, s -> s).puffsOnly().matterRows(), "the flash's smoke (FlashAftermath)");
    }

    @Test
    void conventionalSourcesGoToTheRows() throws Exception {
        assertTrue(new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.2f, 0.2f, 1).matterRows(), "burning debris smoke");
        assertTrue(rows("ua.zentix.incoming.client.fx.smoke.LaunchCloud"), "launch clouds");
        assertTrue(rows("ua.zentix.incoming.client.far.FarBlasts$Event"), "blast clouds, curtain, water");
    }

    @Test
    void collectRoutesByTheSourcesFlag() throws Exception {
        String src = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/far/SmokePuffs.java"));
        assertTrue(src.contains("matter && s.matterRows() ? MatterRows.sink(s, frame, view, out)"), "SmokePuffs.collect sends only matterRows() sources to the rows");
        String flash = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/nuclear/FlashAftermath.java"));
        assertTrue(flash.contains(".puffsOnly()"), "FlashAftermath's smoke keeps its puffs");
    }
}
