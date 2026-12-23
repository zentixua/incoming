package ua.zentix.matter.blocks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Gas cells of the client's world for the matter engine: {@link #open} for a level, then ask and read through
 * {@link GasBricks}, {@link #read} every frame. Closed with the level, or by {@link #close}; until opened it costs nothing. Game thread.
 */
public final class ClientGas {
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

    private ClientGas() {}

    private static volatile Land land = new Land() {};

    /** What the engine is told of the world beyond the loaded chunks; set once, before the first world. */
    public static void land(Land of) { land = of; }

    public static Land land() { return land; }

    /** The bricks of {@code of}; the previous level's are dropped. */
    public static GasBricks open(ClientLevel of) {
        if (bricks != null && level == of) return bricks;
        close();
        level = of;
        // whoever still holds closed bricks may go on calling them: their work is dropped
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "Matter-blocks");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        }, new ThreadPoolExecutor.DiscardPolicy());
        bricks = new GasBricks(new ClientBlocks(of), worker, System::nanoTime);
        grounds = land.changes();
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, CHUNK);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, UNLOAD);
        NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.class, TAGS);
        return bricks;
    }

    /** One frame ({@link GasBricks#read}), distant ground that became known since the last one included. */
    public static void read(double eyeX, double eyeY, double eyeZ, long budgetNanos) {
        if (bricks == null) return;
        if (grounds != land.changes()) {
            if (!land.since(grounds, bricks::groundChanged))
                bricks.groundChanged(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
            grounds = land.changes();
        }
        bricks.read(eyeX, eyeY, eyeZ, budgetNanos);
    }

    /** A height not asked for yet. */
    public static final int UNREAD = Integer.MIN_VALUE;

    /** Heights of a chunk column the client does not hold, for {@link #ground}: none read yet. */
    public static int[] unread() {
        int[] known = new int[17];
        java.util.Arrays.fill(known, UNREAD);
        return known;
    }

    /** Ground (first air) at a block of such a column, one height for 4 × 4 blocks; read once and kept in {@code known} ({@link #unread}). */
    public static int ground(ClientLevel of, int x, int z, int[] known) {
        int i = (z & 15) >> 2 << 2 | (x & 15) >> 2;
        return known[i] != UNREAD ? known[i] : (known[i] = ClientBlocks.ground(of, x >> 4, z >> 4, i, known));
    }

    /** The ground an event says it has, for places nothing else is known of. */
    public static void datum(double y) {
        ClientBlocks.datum = (int) Math.round(y);
    }

    public static void close() {
        ClientBlocks.datum = Integer.MIN_VALUE;
        if (bricks == null) return;
        NeoForge.EVENT_BUS.unregister(CHUNK);
        NeoForge.EVENT_BUS.unregister(UNLOAD);
        NeoForge.EVENT_BUS.unregister(TAGS);
        worker.shutdownNow();
        worker = null;
        bricks = null;
        level = null;
    }

    /** A block of a client level was set; the user of the engine must tell of every one: server updates and the player's own predicted ones. */
    public static void blockChanged(ClientLevel in, BlockPos pos) {
        if (bricks != null && in == level) bricks.blockChanged(pos.getX(), pos.getY(), pos.getZ());
    }
}
