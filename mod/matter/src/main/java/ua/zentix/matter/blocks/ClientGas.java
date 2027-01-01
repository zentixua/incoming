package ua.zentix.matter.blocks;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.source.Dust;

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
        if (bricks == null || e.getLevel() != level) return;
        bricks.chunkArrived(e.getChunk().getPos().x, e.getChunk().getPos().z);
        arrived(e.getChunk());
    };
    private static final Consumer<LevelEvent.Unload> UNLOAD = e -> {
        if (e.getLevel() == level) close();
    };
    private static final Consumer<TagsUpdatedEvent> TAGS = e -> {
        if (bricks == null || e.getUpdateCause() != TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) return;
        bricks.reread();
        forget();
    };

    private ClientGas() {}

    private static volatile Land land = new Land() {};

    /** What the engine is told of the world beyond the loaded chunks; set once, by the one {@code Matter}. */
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

    /** First air over the ground of the loaded chunks, as asked so far, kept until a block of the column changes: bricks of all levels and the waves ask for the same columns, step after step. */
    private static Long2ObjectOpenHashMap<int[]> tops = new Long2ObjectOpenHashMap<>();

    private static Reference2ObjectOpenHashMap<BlockState, Dust> kinds = new Reference2ObjectOpenHashMap<>();
    private static Reference2ObjectOpenHashMap<BlockState, Boolean> solids = new Reference2ObjectOpenHashMap<>();

    /** Chunks whose surfaces are kept, a kilobyte each: more than a client holds at 32 chunks of view, fewer than a long flight goes over. */
    private static final int MOST = 6000;

    /** Those of a loaded chunk, x fastest; {@link #UNREAD} until {@link #top} is asked. Good for this frame. */
    public static int[] tops(int chunkX, int chunkZ) {
        if (tops.size() > MOST) tops = new Long2ObjectOpenHashMap<>();
        return tops.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), k -> {
            int[] n = new int[256];
            java.util.Arrays.fill(n, UNREAD);
            return n;
        });
    }

    /** First air over the ground at a block of a loaded chunk, whose {@link #tops} are {@code of}. */
    public static int top(LevelChunk chunk, int[] of, int x, int z) {
        int i = (z & 15) << 4 | x & 15;
        if (of[i] != UNREAD) return of[i];
        read++;
        return of[i] = land.top(chunk, x, z) + 1;
    }

    private static long read, again, kept;

    /** For a log: heights of loaded ground asked of the blocks since the game began, and of chunks that came again those kept and those to be asked once more. */
    public static String asked() { return read + " heights read so far, of chunks sent again " + kept + " kept and " + again + " dropped"; }

    /** A chunk sent again has as a rule the ground it had: only what is another there is asked anew. */
    private static void arrived(ChunkAccess chunk) {
        int[] of = tops.get(chunk.getPos().toLong());
        if (of == null) return;
        boolean[] other = chunk instanceof LevelChunk c ? land.surface(c) : null;
        for (int i = 0; i < 256; i++) if (of[i] != UNREAD) {
            if (other != null && !other[i]) { kept++; continue; }
            of[i] = UNREAD;
            again++;
        }
    }

    /** The kind of ground a block is, found once for each: a wave asks for thousands of places at once, and a look at a block's tags takes long. */
    public static Dust kind(BlockState of) {
        Dust d = kinds.get(of);
        if (d == null) kinds.put(of, d = land.kind(of));
        return d;
    }

    /** {@link BlockGas#solid}, found once for each block. */
    public static boolean solid(BlockState of) {
        Boolean is = solids.get(of);
        if (is == null) solids.put(of, is = BlockGas.solid(of));
        return is;
    }

    /** The level or its block tags are others. */
    private static void forget() {
        tops = new Long2ObjectOpenHashMap<>();
        kinds = new Reference2ObjectOpenHashMap<>();
        solids = new Reference2ObjectOpenHashMap<>();
    }

    /** A height not asked for yet. */
    public static final int UNREAD = Integer.MIN_VALUE;

    /** Heights of a chunk column the client does not hold, for {@link #ground}: none read yet; the last two what its places share, borrowed from a chunk held, and whether it is no chunk's but the last event's ground ({@link #datum}). */
    public static int[] unread() {
        int[] known = new int[18];
        java.util.Arrays.fill(known, UNREAD);
        return known;
    }

    /** Ground (first air) at a block of such a column, one height for 4 × 4 blocks; read once and kept in {@code known} ({@link #unread}). */
    public static int ground(ClientLevel of, int x, int z, int[] known) {
        int i = (z & 15) >> 2 << 2 | (x & 15) >> 2;
        return known[i] != UNREAD ? known[i] : (known[i] = ClientBlocks.ground(of, x >> 4, z >> 4, i, known));
    }

    /**
     * The ground an event of level {@code of} says it has, for places nothing else is known of; NaN: it knows none, and what stood stands. It outlives {@link #close}: the event comes before
     * its blocks are opened, and without its ground a far launch stood in the air 130 m over the sea level of a flat world and lost all it gave the ground.
     */
    public static void datum(@Nullable ClientLevel of, double y) {
        if (!Double.isNaN(y)) { if (datum != (int) Math.round(y)) datums++; datum = (int) Math.round(y); told = new java.lang.ref.WeakReference<>(of); }
    }

    private static int datum, datums;
    /** Grows with each other ground told of: what stood on the one before is asked anew. */
    public static int datums() { return datums; }
    /** The level it was told of. */
    private static java.lang.ref.WeakReference<ClientLevel> told = new java.lang.ref.WeakReference<>(null);

    /** Ground where neither the chunks nor the map say anything: the last event's there, else the sea's. */
    static int datum(ClientLevel of) { return told.get() == of ? datum : land.sea(of); }

    public static void close() {
        if (bricks == null) return;
        NeoForge.EVENT_BUS.unregister(CHUNK);
        NeoForge.EVENT_BUS.unregister(UNLOAD);
        NeoForge.EVENT_BUS.unregister(TAGS);
        worker.shutdownNow();
        worker = null;
        bricks = null;
        level = null;
        forget();
    }

    /** A block of a client level was set ({@code BlockChangeMixin}): server updates and the player's own predicted ones. */
    public static void blockChanged(ClientLevel in, BlockPos pos) {
        if (bricks == null || in != level) return;
        bricks.blockChanged(pos.getX(), pos.getY(), pos.getZ());
        int[] of = tops.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        if (of != null) of[(pos.getZ() & 15) << 4 | pos.getX() & 15] = UNREAD;
    }

    /** The same for many blocks of one section, set past the level: {@code columns} of it, z then x, a bit each. */
    public static void sectionChanged(ClientLevel in, int x, int y, int z, long[] columns) {
        if (bricks == null || in != level) return;
        bricks.blockChanged(x << 4, y << 4, z << 4);
        int[] of = tops.get(ChunkPos.asLong(x, z));
        if (of != null) for (int i = 0; i < 256; i++) if ((columns[i >> 6] >>> i & 1) != 0) of[i] = UNREAD;
    }
}
