package ua.zentix.incoming;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * Each JVM of the tests unpacks LWJGL's libraries into a folder of its own. By itself LWJGL unpacks them into one folder of the user: on a fresh machine, as CI's is, the four that start together write
 * one file over another's, and who has it mapped dies with SIGBUS in the system's loader (four at once on an empty folder: some 100 in 75 s). Before any test, found by the launcher as a service.
 */
public final class OwnNatives implements LauncherSessionListener {
    private static final String PATH = "org.lwjgl.system.SharedLibraryExtractPath";

    @Override
    public void launcherSessionOpened(LauncherSession session) {
        if (System.getProperty(PATH) != null) return;
        try {
            Path own = Files.createTempDirectory("lwjgl-tests");
            System.setProperty(PATH, own.toString());
            Runtime.getRuntime().addShutdownHook(new Thread(() -> delete(own)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void delete(Path folder) {
        try (var all = Files.walk(folder)) {
            all.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            // it lies in the system's folder for temporary files
        }
    }
}
