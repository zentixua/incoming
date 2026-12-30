package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhysicsTest {
    /** With another copy of the library on the class path ({@code test/com/github/stephengold/joltjni/Jolt}), as beside a mod that carries it. */
    @Test
    void runsHereAndLivesApart() throws ReflectiveOperationException {
        assertTrue(Physics.load(Path.of(System.getProperty("jolt"))), () -> "no physics: " + Physics.why());
        Motion m = Physics.make((x, y, z) -> y < 0, 10, 16);
        ClassLoader game = Physics.class.getClassLoader(), apart = m.getClass().getClassLoader();
        assertNotSame(game, apart);
        String name = "com.github.stephengold.joltjni.Jolt";
        assertSame(game, Class.forName(name, false, game).getClassLoader());
        assertSame(apart, Class.forName(name, false, apart).getClassLoader());
        Piece p = new Piece(1, 0, new int[]{0}, new int[1], new int[1], new int[1], 0, 0, 0, 1000, 1, 0);
        p.at.set(.5f, 3, .5f);
        m.add(p);
        for (int i = 0; i < 180; i++) {
            m.near(p.at.x, p.at.y, p.at.z, 2);
            m.step(1 / 60f);
            m.read(List.of(p), k -> {});
        }
        assertEquals(.42, p.at.y, .05);
        m.close();
    }

    /** The name of the folder and the texts say the version that is really there. */
    @Test
    void namesTheVersionItCarries() throws IOException {
        assertEquals(System.getProperty("jolt.version"), Physics.VERSION);
        try (InputStream in = Physics.class.getResourceAsStream("/META-INF/jolt/README.txt")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("jolt-jni " + Physics.VERSION));
        }
    }

    /** A file cut short or changed since is written anew, a right one is left alone. */
    @Test
    void theLibraryOnDiskIsTheOneInTheJar(@TempDir Path folder) throws IOException {
        Path lib = Physics.library(folder);
        byte[] whole = Files.readAllBytes(lib);
        byte[] other = whole.clone();
        other[other.length / 2] ^= 1;
        Files.write(lib, other);
        assertArrayEquals(whole, Files.readAllBytes(Physics.library(folder)));
        var written = Files.getLastModifiedTime(lib);
        assertEquals(lib, Physics.library(folder));
        assertEquals(written, Files.getLastModifiedTime(lib));
        try (var files = Files.list(lib.getParent())) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void everyMachineHasItsFile() {
        String[][] machines = {{"Linux", "amd64"}, {"Linux", "aarch64"}, {"Windows 11", "amd64"}, {"Mac OS X", "x86_64"}, {"Mac OS X", "aarch64"}};
        for (String[] m : machines) assertNotNull(Physics.class.getResource("/META-INF/jolt/" + Physics.machine(m[0], m[1])), m[0] + " " + m[1]);
        assertNull(Physics.machine("FreeBSD", "amd64"));
        assertNull(Physics.machine("Linux", "riscv64"));
    }
}
