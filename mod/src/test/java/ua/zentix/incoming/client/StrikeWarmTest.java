package ua.zentix.incoming.client;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A strike's frame: what is made ready at world entry, and laws computed once where several parts ask, with the very same numbers. */
class StrikeWarmTest {
    @Test
    void packagesExistAndLeaveOthersAlone() {
        for (String p : StrikeWarm.PACKAGES)
            assertTrue(Files.isDirectory(Path.of("src/main/java/ua/zentix/incoming", p.replace('.', '/'))), p);
        for (String p : StrikeWarm.LIBRARY)
            assertTrue(Stream.of("base", "blast", "destruction", "fire", "scene").anyMatch(part -> Files.isDirectory(Path.of("effects/src", part, "java/ua/zentix", p.replace('.', '/')))), p);
        assertTrue(StrikeWarm.wanted("ua.zentix.blast.client.LandBlast"));
        assertTrue(StrikeWarm.wanted("ua.zentix.incoming.client.fx.smoke.Puffs$Puff"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.mixin.sable.Anything"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.compat.SubLevels"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.Incoming"));
    }

    @Tag("manual")
    @Test
    void lawsGiveNumbers() {
        assertTrue(Double.isFinite(StrikeWarm.laws()));
    }
}
