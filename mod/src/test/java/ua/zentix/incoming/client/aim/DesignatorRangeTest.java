package ua.zentix.incoming.client.aim;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.command.CommandFixture;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The binoculars lock as far as the world's {@code aim_range} lets the server accept the order: a fixed 400 made every larger setting do nothing. */
class DesignatorRangeTest {
    @BeforeAll
    static void bootstrap() {
        CommandFixture.bootstrap();
    }

    @BeforeEach
    void load() throws ReflectiveOperationException {
        CommandFixture.loadConfig();
    }

    @AfterEach
    void unload() {
        CommandFixture.unloadConfig();
    }

    @Test
    void sightFollowsTheWorldsSetting() {
        assertEquals(400, Designator.range());
        for (int blocks : new int[]{32, 1024}) {
            IncomingConfig.SERVER.aimRange.set(blocks);
            assertEquals(blocks, Designator.range());
        }
    }
}
