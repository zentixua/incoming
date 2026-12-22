package ua.zentix.incoming.client.matter.blocks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.far.GroundChanges;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Gas cells of the client's world for the matter engine: {@link #open} for a level, then ask, update every frame and read
 * through {@link GasBricks}. Closed with the level, or by {@link #close}; until opened it costs nothing. Game thread.
 */
public final class MatterBlocks {
    @Nullable
    private static ClientLevel level;
    @Nullable
    private static GasBricks bricks;
    @Nullable
    private static ExecutorService worker;
    private static long grounds;
    /** Kept as fields: the bus removes a listener by identity. */
    private static final Consumer<ChunkEvent.Load> CHUNK = e -> {
        if (bricks != null && e.getLevel() == level) bricks.chunkArrived(e.getChunk().getPos().x, e.getChunk().getPos().z);
    };
    private static final Consumer<LevelEvent.Unload> UNLOAD = e -> {
        if (e.getLevel() == level) close();
    };
    private static final Consumer<TagsUpdatedEvent> TAGS = e -> {
        if (bricks != null && e.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) bricks.reread();
    };

    private MatterBlocks() {}

    /** The bricks of {@code of}; the previous level's are dropped. */
    public static GasBricks open(ClientLevel of) {
        if (bricks != null && level == of) return bricks;
        close();
        level = of;
        // whoever still holds closed bricks may go on calling them: their work is dropped
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "Incoming-matter-blocks");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        }, new ThreadPoolExecutor.DiscardPolicy());
        bricks = new GasBricks(new ClientBlocks(of), worker, System::nanoTime);
        grounds = GroundChanges.head();
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, CHUNK);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, UNLOAD);
        NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, TAGS);
        return bricks;
    }

    /** One frame ({@link GasBricks#update}), distant ground that became known since the last one included. */
    public static void update(double eyeX, double eyeY, double eyeZ, long budgetNanos, Consumer<GasBricks.Brick> changed) {
        if (bricks == null) return;
        if (grounds != GroundChanges.head()) {
            if (!GroundChanges.since(grounds, bricks::groundChanged))
                bricks.groundChanged(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
            grounds = GroundChanges.head();
        }
        bricks.update(eyeX, eyeY, eyeZ, budgetNanos, changed);
    }

    public static void close() {
        if (bricks == null) return;
        NeoForge.EVENT_BUS.unregister(CHUNK);
        NeoForge.EVENT_BUS.unregister(UNLOAD);
        NeoForge.EVENT_BUS.unregister(TAGS);
        worker.shutdownNow();
        worker = null;
        bricks = null;
        level = null;
    }

    /** A block of a client level was set ({@code ClientBlockChangeMixin}): server updates and the player's own predicted ones. */
    public static void blockChanged(ClientLevel in, BlockPos pos) {
        if (bricks != null && in == level) bricks.blockChanged(pos.getX(), pos.getY(), pos.getZ());
    }
}
