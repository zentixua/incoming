package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PhysicsTest {
    @Test
    void runsHereAndLivesApart() {
        assertTrue(Physics.load(Path.of(System.getProperty("jolt"))), () -> "no physics: " + Physics.why());
        Motion m = Physics.make((x, y, z) -> y < 0, 10, 16);
        assertTrue(m.getClass().getClassLoader() != Physics.class.getClassLoader());
        Piece p = new Piece(1, 0, new int[]{0}, new int[1], new int[1], new int[1], 0, 0, 0, 1000, 1, 0);
        p.at.set(.5f, 3, .5f);
        m.add(p);
        for (int i = 0; i < 180; i++) {
            m.near(p.at.x, p.at.y, p.at.z, 2);
            m.step(1 / 60f);
            m.read(p);
        }
        assertEquals(.42, p.at.y, .05);
        m.close();
    }

    @Test
    void everyMachineHasItsFile() {
        String[][] machines = {{"Linux", "amd64"}, {"Linux", "aarch64"}, {"Windows 11", "amd64"}, {"Mac OS X", "x86_64"}, {"Mac OS X", "aarch64"}};
        for (String[] m : machines) assertNotNull(Physics.class.getResource("/META-INF/jolt/" + Physics.machine(m[0], m[1])), m[0] + " " + m[1]);
        assertNull(Physics.machine("FreeBSD", "amd64"));
        assertNull(Physics.machine("Linux", "riscv64"));
    }
}
