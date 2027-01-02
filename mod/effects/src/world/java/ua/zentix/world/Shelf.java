package ua.zentix.world;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import org.jetbrains.annotations.Nullable;

/**
 * The engine's files of one world: a record that is replaced whole or not at all, and a log that is only added to. What was added is on the disk only after {@link #sure}; both wait for the disk, so
 * neither is called in a tick. Any thread.
 */
final class Shelf implements AutoCloseable {
    private final Path folder;
    private final Names names;
    private final Deeds deeds;
    private FileChannel log;
    private boolean unsure;

    Shelf(Path folder, Names names, Deeds deeds) {
        this.folder = folder;
        this.names = names;
        this.deeds = deeds;
        try {
            Files.createDirectories(folder);
            log = open();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private FileChannel open() throws IOException {
        return FileChannel.open(folder.resolve("log"), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
    }

    @Nullable byte[] read(String file) {
        try {
            Path at = folder.resolve(file);
            return Files.exists(at) ? Files.readAllBytes(at) : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** After a cut at any moment the file is the old one or the new one. */
    synchronized void replace(String file, byte[] whole) {
        names.sure();
        deeds.sure();
        try {
            if (file.equals("log")) log.close();
            Path at = folder.resolve(file), beside = folder.resolve(file + ".new");
            try (FileChannel c = FileChannel.open(beside, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                write(c, whole);
                c.force(true);
            }
            Files.move(beside, at, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            folderSure();
            if (file.equals("log")) {
                log = open();
                unsure = false;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** That a file has another place is sure only with its folder; Windows cannot open one and needs no such call. */
    private void folderSure() {
        try (FileChannel c = FileChannel.open(folder, StandardOpenOption.READ)) {
            c.force(true);
        } catch (IOException e) {
            // Windows
        }
    }

    synchronized void add(byte[] line) {
        try {
            write(log, line);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        unsure = true;
    }

    private static void write(FileChannel to, byte[] all) throws IOException {
        for (ByteBuffer b = ByteBuffer.wrap(all); b.hasRemaining(); ) to.write(b);
    }

    /** Names and deeds are on the disk before the line that uses their numbers. */
    synchronized void sure() {
        if (!unsure) return;
        names.sure();
        deeds.sure();
        try {
            log.force(false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        unsure = false;
    }

    @Override
    public synchronized void close() {
        sure();
        try {
            log.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
