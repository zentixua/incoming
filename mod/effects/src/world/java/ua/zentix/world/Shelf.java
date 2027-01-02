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
import ua.zentix.laws.core.Journal;

/**
 * The engine's files of one world: a record that is replaced whole or not at all, and a log that is only added to. What was added is on the disk only after {@link #sure}; both wait for the disk, so
 * neither is called in a tick. Any thread.
 */
final class Shelf implements Journal.Disk, AutoCloseable {
    private final Path folder;
    private final Names names;
    private final Deeds deeds;
    private final Substances substances;
    private FileChannel log;
    private boolean unsure;

    Shelf(Path folder, Names names, Deeds deeds, Substances substances) {
        this.substances = substances;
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

    @Override
    public byte @Nullable [] read(String file) throws IOException {
        Path at = folder.resolve(file);
        return Files.exists(at) ? Files.readAllBytes(at) : null;
    }

    /** After a cut at any moment the file is the old one or the new one. */
    @Override
    public synchronized void replace(String file, byte[] whole) throws IOException {
        names.sure();
        deeds.sure();
        substances.sure();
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
    }

    boolean has(String file) {
        return Files.exists(folder.resolve(file));
    }

    @Override
    public synchronized void aside(String file, int version) throws IOException {
        if (file.equals("log")) log.close();
        Path at = folder.resolve(file);
        if (Files.exists(at)) Files.move(at, folder.resolve(file + ".of-" + version), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        folderSure();
        if (file.equals("log")) log = open();
    }

    /** That a file has another place is sure only with its folder; Windows cannot open one and needs no such call. */
    private void folderSure() {
        try (FileChannel c = FileChannel.open(folder, StandardOpenOption.READ)) {
            c.force(true);
        } catch (IOException e) {
            // Windows
        }
    }

    @Override
    public synchronized void add(byte[] line) throws IOException {
        // after a cut the disk may have the one and not the other, whichever was written first
        names.sure();
        deeds.sure();
        substances.sure();
        write(log, line);
        unsure = true;
    }

    private static void write(FileChannel to, byte[] all) throws IOException {
        for (ByteBuffer b = ByteBuffer.wrap(all); b.hasRemaining(); ) to.write(b);
    }

    /** Names and deeds are on the disk before the line that uses their numbers. */
    @Override
    public synchronized void sure() throws IOException {
        if (!unsure) return;
        names.sure();
        deeds.sure();
        substances.sure();
        log.force(false);
        unsure = false;
    }

    @Override
    public synchronized void close() throws IOException {
        sure();
        log.close();
    }
}
