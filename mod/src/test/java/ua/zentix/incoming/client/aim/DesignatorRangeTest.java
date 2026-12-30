package ua.zentix.incoming.client.aim;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.TestConfig;
import ua.zentix.incoming.Vanilla;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The binoculars lock as far as the world's {@code aim_range} lets the server accept the order: a fixed 400 made every larger setting do nothing. */
@ExtendWith({Vanilla.class, TestConfig.class})
class DesignatorRangeTest {
    @Test
    void sightFollowsTheWorldsSetting() {
        assertEquals(400, Designator.range());
        for (int blocks : new int[]{32, 1024}) {
            IncomingConfig.SERVER.aimRange.set(blocks);
            assertEquals(blocks, Designator.range());
        }
    }
}
