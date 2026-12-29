package ua.zentix.incoming.client.replay;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * What a replay needs of far land for as long as it is open, on the disk and not in the game's memory: a megaton changes a hundred thousand chunks. It lies in the replay's own temporary
 * folder, which Flashback deletes with the replay, and after a crash at its next start. Any thread.
 */
final class FarFile implements AutoCloseable {
    /** A piece of the file; {@code room}: it may grow so long in its place. */
    record Piece(long at, int length, int room) {}

    private static final int ROOM = 256;
    private final Path path;
    @Nullable
    private FileChannel file;
    private long end;
    private boolean closed;

    /** Made when something is put into it. */
    FarFile(Path path) {
        this.path = path;
    }

    /** {@code before}: the piece these bytes take the place of. */
    Piece put(byte[] bytes, @Nullable Piece before) {
        Piece to = before != null && bytes.length <= before.room ? new Piece(before.at, bytes.length, before.room) : take(bytes.length);
        try {
            FileChannel f = open();
            for (ByteBuffer b = ByteBuffer.wrap(bytes); b.hasRemaining(); ) f.write(b, to.at + b.position());
            return to;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private synchronized Piece take(int length) {
        Piece p = new Piece(end, length, (length + ROOM - 1) / ROOM * ROOM);
        end += p.room;
        return p;
    }

    byte[] read(Piece p) {
        ByteBuffer b = ByteBuffer.allocate(p.length);
        try {
            FileChannel f = open();
            while (b.hasRemaining()) if (f.read(b, p.at + b.position()) < 0) throw new IOException("far land cut short");
            return b.array();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private synchronized FileChannel open() throws IOException {
        if (closed) throw new IOException("closed");
        if (file == null) {
            Files.createDirectories(path.getParent());
            file = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE);
        }
        return file;
    }

    synchronized long bytes() {
        return end;
    }

    @Override
    public synchronized void close() {
        closed = true;
        try {
            if (file != null) file.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
