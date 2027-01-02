package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import ua.zentix.base.inside.CreateHooks;
import ua.zentix.destruction.client.SodiumHooks;

/** A hook into another mod is applied when all it names is there, and not at all when one name is gone. The other mod is the Sodium the libraries are built against. */
class HooksTest {
    private static final String MANAGER = "net/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager";

    @Nullable
    private static ClassNode read(String name) {
        try (var in = HooksTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return null;
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, 0);
            return c;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private interface Change {
        void of(ClassNode c);
    }

    private static List<String> missing(String in, Change change) {
        return Hooks.missing(SodiumHooks.OF, SodiumHooks.MIXINS, name -> {
            ClassNode c = read(name);
            if (c != null && name.equals(in)) change.of(c);
            return c;
        });
    }

    @Test
    void theOneWeBuildAgainstFits() {
        assertEquals(List.of(), missing("", c -> {}));
    }

    @Test
    void aClassThatIsGoneIsMissed() {
        List<String> missing = Hooks.missing(SodiumHooks.OF, SodiumHooks.MIXINS, name -> name.endsWith("/ChunkUpdateTypes") ? null : read(name));
        assertEquals(List.of("no net/caffeinemc/mods/sodium/client/render/chunk/ChunkUpdateTypes"), missing);
    }

    @Test
    void aFieldAMethodOrAPlaceThatIsGoneIsMissed() {
        assertTrue(missing(MANAGER, c -> c.fields.removeIf(f -> f.name.equals("sectionByPosition"))).toString().contains("sectionByPosition"));
        assertTrue(missing(MANAGER, c -> c.methods.removeIf(m -> m.name.equals("isSectionVisible"))).toString().contains("isSectionVisible"));
        assertTrue(missing(MANAGER, c -> c.methods.removeIf(m -> m.name.equals("destroy"))).toString().contains("destroy"));
        assertTrue(missing("net/caffeinemc/mods/sodium/client/render/chunk/RenderSection", c -> c.methods.removeIf(m -> m.name.equals("getLastUploadFrame"))).toString().contains("getLastUploadFrame"));
    }

    @Test
    void theCreateWeBuildAgainstFits() {
        assertEquals(List.of(), Hooks.missing(CreateHooks.OF, CreateHooks.MIXINS, HooksTest::read));
    }
}
