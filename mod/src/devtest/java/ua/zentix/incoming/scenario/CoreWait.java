package ua.zentix.incoming.scenario;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * How long a thread stood ready without a core, by the system's own count (Linux, {@code /proc/thread-self/schedstat}), and how long the machine's limit of processor time held the whole game still
 * ({@code cpu.stat} of its control group: a rented machine has one). 0 where the system does not tell. Everything of ours is late in such a frame and nothing in it is to blame.
 */
final class CoreWait implements AutoCloseable {
    private final ByteBuffer bytes = ByteBuffer.allocateDirect(128);
    private FileChannel file;

    /** Of the thread that makes it: only that one may ask. */
    CoreWait() {
        try {
            file = FileChannel.open(Path.of("/proc/thread-self/schedstat"), StandardOpenOption.READ);
        } catch (IOException | RuntimeException e) {
            file = null;
        }
    }

    /** All of it so far, ns: the second number of three. */
    long nanos() {
        if (file == null) return 0;
        try {
            bytes.clear();
            int n = file.read(bytes, 0), i = 0;
            while (i < n && bytes.get(i) != ' ') i++;
            long v = 0;
            for (i++; i < n && bytes.get(i) >= '0' && bytes.get(i) <= '9'; i++) v = v * 10 + bytes.get(i) - '0';
            return v;
        } catch (IOException e) {
            return 0;
        }
    }

    /** All threads' together, ns; 0: no limit, or nobody tells. */
    static long held() {
        for (String s : new String[]{"/sys/fs/cgroup/cpu.stat", "/sys/fs/cgroup/cpu/cpu.stat"}) try {
            for (String l : Files.readString(Path.of(s), StandardCharsets.US_ASCII).split("\n")) {
                if (l.startsWith("throttled_usec ")) return Long.parseLong(l.substring(15).strip()) * 1000;
                if (l.startsWith("throttled_time ")) return Long.parseLong(l.substring(15).strip());
            }
        } catch (IOException | RuntimeException e) {
            // not this kind of a system
        }
        return 0;
    }

    @Override
    public void close() {
        try {
            if (file != null) file.close();
        } catch (IOException e) {
            // nothing was written
        }
    }
}
