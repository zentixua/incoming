package ua.zentix.incoming.compat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import ua.zentix.base.api.Hooks;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Our hooks into Sodium: all of them where all they name is there, else none and the game goes on. */
class OtherModsTest {
    private static ClassNode read(String name) {
        try (var in = OtherModsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return null;
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, 0);
            return c;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> missing(Hooks.Classes classes) {
        return Hooks.missing("net/caffeinemc/", OtherMods.SODIUM, classes);
    }

    @Test
    void everyHookIntoSodiumIsLookedAt() throws IOException {
        Set<String> config = new TreeSet<>();
        for (var m : JsonParser.parseString(Files.readString(Path.of("src/main/resources/incoming.mixins.json"))).getAsJsonObject().getAsJsonArray("client"))
            if (m.getAsString().startsWith("sodium.")) config.add("ua.zentix.incoming.mixin." + m.getAsString());
        assertEquals(config, new TreeSet<>(OtherMods.SODIUM));
    }

    @Test
    void theSodiumWeBuildAgainstFits() {
        assertEquals(List.of(), missing(OtherModsTest::read));
    }

    /** Sodium 0.6 uploads in another way: one of the hooks had no place there, and that ended the game. */
    @Test
    void aPlaceThatIsGoneIsMissed() {
        List<String> missing = missing(name -> {
            ClassNode c = read(name);
            if (c != null && name.endsWith("/RenderRegionManager")) c.methods.stream().filter(m -> m.name.equals("uploadResults")).forEach(m -> m.instructions.clear());
            return c;
        });
        assertTrue(missing.toString().contains("RenderRegionManager.uploadResults"), missing::toString);
    }

    /** What the helpers of the hooks call counts too: the error would come out in the middle of Sodium's work. */
    @Test
    void whatOurHelpersCallIsLookedAt() {
        List<String> missing = missing(name -> name.endsWith("/BuiltSectionMeshParts") ? null : read(name));
        assertTrue(missing.contains("no net/caffeinemc/mods/sodium/client/render/chunk/data/BuiltSectionMeshParts"), missing::toString);
    }
}
