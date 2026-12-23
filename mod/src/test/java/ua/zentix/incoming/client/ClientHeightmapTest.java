package ua.zentix.incoming.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The server sends a client only two heightmaps; a chunk answers the bottom of the world for any other, without an error. */
class ClientHeightmapTest {
    @Test
    void theClientReadsNoHeightmapItIsNotSent() throws IOException {
        for (String dir : List.of("src/main/java/ua/zentix/incoming/client", "matter/src/main/java")) try (var files = Files.walk(Path.of(dir))) {
            List<Path> bad = files.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                try { return Files.readString(p).matches("(?s).*getHeight\\(Heightmap\\.Types\\.(MOTION_BLOCKING_NO_LEAVES|OCEAN_FLOOR).*"); }
                catch (IOException e) { throw new java.io.UncheckedIOException(e); }
            }).toList();
            assertEquals(List.of(), bad);
        }
    }
}
