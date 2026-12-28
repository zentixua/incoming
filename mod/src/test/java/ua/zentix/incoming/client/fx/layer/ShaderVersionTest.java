package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The game runs on OpenGL 3.2, and what it loads of ours must too: a shader of a later version fails there, and every fireball and spark with it. */
class ShaderVersionTest {
    @Test
    void shadersOfTheGameAskForNoMoreThanItDoes() throws IOException {
        int seen = 0;
        for (Path root : List.of(Path.of("src/main/resources/assets/incoming/shaders"), Path.of("effects/src/scene/resources/assets/zentix_effects/shaders"))) {
            assertTrue(Files.isDirectory(root), root.toAbsolutePath().toString());
            List<Path> all;
            try (Stream<Path> files = Files.walk(root)) {
                all = files.filter(f -> f.toString().endsWith(".vsh") || f.toString().endsWith(".fsh")).toList();
            }
            for (Path f : all) {
                String text = Files.readString(f);
                assertEquals("#version 150", text.lines().filter(l -> l.startsWith("#version")).findFirst().orElse("none"), f.toString());
                assertTrue(text.lines().noneMatch(l -> l.strip().startsWith("layout(location")), f + ": numbered outputs are of OpenGL 3.3");
                seen++;
            }
        }
        assertTrue(seen > 20, "found " + seen);
    }
}
