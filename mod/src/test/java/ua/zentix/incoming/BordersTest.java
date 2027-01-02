package ua.zentix.incoming;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Borders between the libraries, the mods and the two sides of the game (docs/design/modules.md) that the class paths cannot hold. Read from the
 * sources: ArchUnit does the classes in three seconds and knows no words. What crosses a border today stands beside its rule by name, and
 * a line that is no longer true fails too: the list only shrinks.
 */
class BordersTest {
    private static final List<String> PARTS = List.of("base", "world", "scene", "destruction", "fire", "blast");

    private static Path part(String name) {
        return Path.of("effects/src", name);
    }

    @Test
    void aLibraryKnowsNoWeaponAndNoModThatUsesIt() throws IOException {
        TreeSet<String> found = new TreeSet<>();
        for (Path root : Stream.concat(Stream.of(Path.of("matter/src/main"), Path.of("laws/src/main"), part("main")), PARTS.stream().map(BordersTest::part)).toList())
            // "incoming" the ordinary word too: "arriving" says the same and needs no judgement
            found.addAll(finds(root, f -> true, "(?i)incoming|shahed|lancet|missile|icbm|warhead|nuke|nuclear|weapon|strike|rocket"));
        assertEquals(Set.of("matter/FarTops.java: missile", "destruction/run/Collapse.java: strike"), found, "words");
    }

    @Test
    void theInsideOfAPartIsItsOwn() throws IOException {
        TreeSet<String> found = new TreeSet<>();
        for (Path root : Stream.concat(Stream.of("src/main", "explosions/src/main", "fires/src/main").map(Path::of), PARTS.stream().map(BordersTest::part)).toList())
            found.addAll(finds(root, f -> f.endsWith(".java"), "\\bua\\.zentix\\.(?:" + String.join("|", PARTS) + ")\\.(?:inside|run|game|jolt)\\.(?:\\w+|\\*)"));
        // a part's own
        found.removeIf(line -> line.contains(": ua.zentix." + line.substring(0, line.indexOf('/')) + "."));
        assertEquals(Set.of("blast/run/Matter.java: ua.zentix.destruction.game.Materials", "blast/run/Sections.java: ua.zentix.destruction.game.Materials",
                "incoming/nuclear/world/Blast.java: ua.zentix.destruction.game.Materials", "incoming/warhead/Warheads.java: ua.zentix.destruction.game.Materials",
                "explosions/PointBlank.java: ua.zentix.blast.run.Takeover", "explosions/WorldExplosions.java: ua.zentix.blast.run.Takeover",
                "explosions/mixin/BigCannonsMixin.java: ua.zentix.blast.run.Takeover"), found, "insides");
    }

    @Test
    void onlySceneMakesTheVolumeEngine() throws IOException {
        TreeSet<String> found = new TreeSet<>();
        for (String part : PARTS) if (!part.equals("scene")) found.addAll(finds(part(part), f -> true, "\\bnew Matter\\("));
        assertEquals(Set.of(), found, "give scene the source instead");
    }

    /** A server has none of the client's classes: naming one there stops it at the first use. */
    @Test
    void onlyTheClientHalfNamesTheClient() throws IOException {
        TreeSet<String> found = new TreeSet<>();
        Predicate<String> server = f -> f.endsWith(".java") && !f.contains("/client/");
        for (String part : PARTS) if (!part.equals("scene")) found.addAll(finds(part(part), server, "\\b(?:ua\\.zentix\\.(?:scene|matter)|net\\.minecraft\\.client|com\\.mojang\\.blaze3d)\\.(?:\\w+|\\*)"));
        // mixins of the client's list (incoming*.mixins.json) that no package `client` holds
        Predicate<String> ours = server.and(f -> !f.matches(".*/mixin/(?:sodium|voxy|xaero)/.*|.*/mixin/level/ClientBlockChangeMixin\\.java"));
        found.addAll(finds(Path.of("src/main"), ours, "\\b(?:ua\\.zentix\\.(?:scene|matter|\\w+\\.client)|net\\.minecraft\\.client|com\\.mojang\\.blaze3d)\\.(?:\\w+|\\*)"));
        assertEquals(Set.of(), found, "a package `client` may use it");
    }

    private static final Set<String> TEXT = Set.of("java", "json", "toml", "cfg", "mcmeta", "glsl", "csh", "vsh", "fsh", "properties");

    /** "file: what was found", each once; {@code of} says by its path which file is read. */
    private static Set<String> finds(Path root, Predicate<String> of, String what) throws IOException {
        assertTrue(Files.isDirectory(root), root + ": moved?");
        Pattern pattern = Pattern.compile(what);
        TreeSet<String> out = new TreeSet<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(Files::isRegularFile).toList()) {
                String name = f.toString().replace('\\', '/');
                if (!TEXT.contains(name.substring(name.lastIndexOf('.') + 1)) || !of.test(name)) continue;
                Matcher m = pattern.matcher(Files.readString(f));
                while (m.find()) out.add(name.replaceFirst(".*/java/ua/zentix/", "") + ": " + m.group());
            }
        }
        return out;
    }
}
