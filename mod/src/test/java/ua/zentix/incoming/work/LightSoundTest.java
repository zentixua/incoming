package ua.zentix.incoming.work;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An old world is still recovered: what an earlier version wrote of its strikes and outages tells it from a new one. */
class LightSoundTest {
    @Test
    void anOldWorldIsKnownByItsStrikesAndOutages(@TempDir Path world) throws IOException {
        assertTrue(BlockLighting.sound(world.resolve("data")), "a world just made");
        Path data = Files.createDirectory(world.resolve("data"));
        Files.createFile(data.resolve("raids.dat"));
        assertTrue(BlockLighting.sound(data), "a world without the mod");
        for (String name : new String[] {"incoming_nuclear.dat", "incoming_grid.dat", "airstrike_nuclear.dat", "airstrike_grid.dat"}) {
            Path old = Files.createFile(data.resolve(name));
            assertFalse(BlockLighting.sound(data), name);
            Files.delete(old);
        }
    }
}
