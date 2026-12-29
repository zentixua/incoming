package ua.zentix.incoming.client.replay;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import me.cortex.voxy.client.VoxyClientInstance;
import me.cortex.voxy.common.config.section.SectionStorage;
import me.cortex.voxy.common.util.MemoryBuffer;
import me.cortex.voxy.common.world.SaveLoadSystem3;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import ua.zentix.incoming.Incoming;

import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The player's Voxy database as a replay sees it: read, never written. A replay opens the very database the player goes on playing with, so nothing it does to
 * the far land may reach it; what was written lies over it in a file of the replay's temporary world ({@link FarFile}).
 */
public final class FarCopy extends SectionStorage {
    /** Each dimension has a database, and one left idle is opened again. */
    private static final AtomicInteger COPIES = new AtomicInteger();
    private final SectionStorage own;
    private final Map<Long, FarFile.Piece> sections = new ConcurrentHashMap<>();
    private final Map<Integer, byte[]> names = new ConcurrentHashMap<>();

    private final FarFile file;

    FarCopy(SectionStorage own, FarFile file) {
        this.own = own;
        this.file = file;
    }

    /** What Voxy opened for {@code instance} ({@code mixin/voxy/VoxyClientInstanceMixin}): in a replay its copy, unless the replay has a database of its own in its temporary world. */
    public static Object over(Object storage, Object instance) {
        if (!Replay.active()) return storage;
        try {
            return copy((SectionStorage) storage, ((VoxyClientInstance) instance).getStorageBasePath());
        } catch (LinkageError | RuntimeException e) {
            // Voxy holds a lock here and would keep it
            Incoming.LOG.warn("Replay: Voxy differs from the one the mod knows ({}), far land stays as it is now", e.toString());
            return storage;
        }
    }

    private static SectionStorage copy(SectionStorage storage, Path base) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return storage;
        Path replay = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (base.toAbsolutePath().normalize().startsWith(replay)) return storage;
        Incoming.LOG.info("Replay: Voxy's far land at {} is only read", base);
        return new FarCopy(storage, new FarFile(replay.resolve("incoming_far_copy_" + COPIES.incrementAndGet() + ".tmp")));
    }

    @Override
    public int loadSection(WorldSection into) {
        FarFile.Piece kept = sections.get(into.key);
        if (kept == null) return own.loadSection(into);
        ByteBuffer packed;
        try {
            packed = ByteBuffer.wrap(file.read(kept));
        } catch (UncheckedIOException e) {
            return -1; // Voxy waits for ever for a section whose reading threw
        }
        MemoryBuffer data = new MemoryBuffer(packed.getInt());
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            for (ByteBuffer to = data.asByteBuffer(); to.hasRemaining(); ) if (inflater.inflate(to) == 0) return -1;
            return SaveLoadSystem3.deserialize(into, data) ? 0 : -1;
        } catch (DataFormatException e) {
            return -1;
        } finally {
            inflater.end();
            data.free();
        }
    }

    @Override
    public void saveSection(WorldSection section) {
        ByteBuffer data = SaveLoadSystem3.serialize(section).asByteBuffer();
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            int length = data.remaining();
            ByteBuffer out = ByteBuffer.allocate(length + (length >> 8) + 64).putInt(length);
            deflater.setInput(data);
            deflater.finish();
            while (!deflater.finished()) deflater.deflate(out);
            byte[] bytes = Arrays.copyOf(out.array(), out.position());
            sections.put(section.key, file.put(bytes, sections.get(section.key)));
        } finally {
            deflater.end();
        }
    }

    @Override
    public void iteratePositions(int level, LongConsumer to) {
        own.iteratePositions(level, key -> {
            if (!sections.containsKey(key)) to.accept(key);
        });
        for (long key : sections.keySet()) if (level == -1 || WorldEngine.getLevel(key) == level) to.accept(key);
    }

    @Override
    public void putIdMapping(int id, ByteBuffer data) {
        byte[] bytes = new byte[data.remaining()];
        data.duplicate().get(bytes);
        names.put(id, bytes);
    }

    @Override
    public Int2ObjectOpenHashMap<byte[]> getIdMappingsData() {
        Int2ObjectOpenHashMap<byte[]> all = own.getIdMappingsData();
        all.putAll(names);
        return all;
    }

    @Override
    public void flush() {}

    @Override
    public void close() {
        Incoming.LOG.info("Replay: {} far sections ({} KB) forgotten, the database is as it was", sections.size(), file.bytes() >> 10);
        sections.clear();
        file.close();
        own.close();
    }
}
