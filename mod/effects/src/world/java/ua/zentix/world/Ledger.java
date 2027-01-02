package ua.zentix.world;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

/**
 * A file that is only added to, entry by entry. What a cut of the power left half written at its end is taken off at the next start: nothing that is sure can have named it, for whoever names an entry makes
 * it {@link #sure} first. Any thread.
 */
final class Ledger implements AutoCloseable {
    private final Path at;
    private FileChannel file;
    private final List<CompoundTag> found = new ArrayList<>();
    private boolean unsure;
    private final Object forces = new Object();

    Ledger(Path at) {
        this.at = at;
        try {
            Files.createDirectories(at.getParent());
            byte[] all = Files.exists(at) ? Files.readAllBytes(at) : new byte[0];
            int whole = 0;
            while (whole + 8 <= all.length) {
                ByteBuffer head = ByteBuffer.wrap(all, whole, 8);
                int length = head.getInt(), sum = head.getInt();
                if (length <= 0 || length > all.length - whole - 8 || sum(all, whole + 8, length) != sum) break;
                found.add(NbtIo.read(new DataInputStream(new ByteArrayInputStream(all, whole + 8, length))));
                whole += 8 + length;
            }
            file = FileChannel.open(at, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (whole < all.length) file.truncate(whole);
            file.position(whole);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int sum(byte[] b, int from, int length) {
        CRC32 c = new CRC32();
        c.update(b, from, length);
        return (int) c.getValue();
    }

    /** What was there at the start, in order; asked once. */
    List<CompoundTag> found() {
        List<CompoundTag> all = List.copyOf(found);
        found.clear();
        return all;
    }

    synchronized void add(CompoundTag entry) {
        var out = new ByteArrayOutputStream();
        try {
            NbtIo.write(entry, new DataOutputStream(out));
            byte[] b = out.toByteArray();
            ByteBuffer whole = ByteBuffer.allocate(8 + b.length).putInt(b.length).putInt(sum(b, 0, b.length)).put(b).flip();
            while (whole.hasRemaining()) file.write(whole);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        unsure = true;
    }

    /** All that was added is on the disk when this returns: it waits for it, so never in a tick. Whoever adds meanwhile does not wait. */
    void sure() {
        synchronized (forces) {
            synchronized (this) {
                if (!unsure) return;
                unsure = false;
            }
            try {
                file.force(false);
            } catch (IOException e) {
                synchronized (this) {
                    unsure = true;
                }
                throw new UncheckedIOException(e);
            }
        }
    }

    /** These alone are left. After a cut at any moment the file is the old one or the new one. */
    void replace(List<CompoundTag> all) {
        Path beside = at.resolveSibling(at.getFileName() + ".new");
        synchronized (forces) {
            synchronized (this) {
                try {
                    Files.deleteIfExists(beside);
                    file.close();
                    file = FileChannel.open(beside, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    all.forEach(this::add);
                    file.force(true);
                    file.close();
                    Files.move(beside, at, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    file = FileChannel.open(at, StandardOpenOption.WRITE);
                    file.position(file.size());
                    unsure = false;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
    }

    @Override
    public void close() {
        sure();
        try {
            file.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
