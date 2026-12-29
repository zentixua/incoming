package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The events of our mods in a Java recording. */
class TraceTest {
    @TempDir
    Path dir;

    @Test
    void aRecordingTakesTheEventUp() throws Exception {
        Path file = dir.resolve("a.jfr");
        try (Recording r = new Recording()) {
            // as whoever just starts a recording has it: nothing of ours is asked for by name
            r.start();
            assertTrue(Trace.on());
            Trace.write("wave.came", new Vec3(1, 2, 3), 4.5, 6, "kPa, m: %.1f s", 7.25);
            Trace.write("fire.burning", null, 1, 2, "seats, 100 % of them");
            r.stop();
            r.dump(file);
        }
        List<RecordedEvent> all = RecordingFile.readAllEvents(file).stream().filter(e -> e.getEventType().getCategoryNames().contains("Zentix")).toList();
        assertEquals(2, all.size());
        RecordedEvent e = all.getFirst();
        assertEquals("wave.came", e.getString("what"));
        assertEquals(List.of(1.0, 2.0, 3.0, 4.5, 6.0), List.of(e.getDouble("x"), e.getDouble("y"), e.getDouble("z"), e.getDouble("a"), e.getDouble("b")));
        assertEquals("kPa, m: 7.3 s", e.getString("text"));
        assertTrue(Double.isNaN(all.get(1).getDouble("x")));
        assertEquals("seats, 100 % of them", all.get(1).getString("text"));
    }

    @Test
    void withNobodyRecordingNothingIsMade() {
        assertFalse(Trace.on());
        Vec3 at = new Vec3(1, 2, 3);
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        // the first asking loads classes
        ask(at);
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < 10_000; i++) ask(at);
        long made = threads.getCurrentThreadAllocatedBytes() - before;
        // the counter and the JVM take some bytes of their own; one object for each asking would be 160 KB at least
        assertTrue(made < 2_000, made + " bytes");
    }

    private static void ask(Vec3 at) {
        if (Trace.on()) Trace.write("wave.came", at, 4.5, 6, "kPa, m: %.1f s", at.x);
    }
}
