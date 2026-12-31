package ua.zentix.fire.inside;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.SoulFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Moment;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;

/**
 * {@code /clearfire}: every fire of a server put out over some ticks. What burns by our laws is the {@link Field}'s; here is the game's own fire in a world's
 * chunks, and what lies in the save: a chunk written before the last putting out loses its fires when it comes. The game's fire on what burns for ever
 * (netherrack, soul sand) stays: it is a hearth like a campfire, or the Nether's own, and goes on to nothing by itself.
 */
public final class PutOut {
    public static final String COMMAND = "clearfire";
    public static final Moment FIRES = new Moment("fires_put_out", COMMAND, s -> {
        int burn = all(s.getServer(), s.getPlayer(), t -> s.sendSuccess(() -> Component.translatable("zentix_effects.fire.cleared", t.blocks, t.fuel, t.game), true));
        // whoever reads a command's answer as it returns (a command block, a game master's bridge) hears at least this
        s.sendSuccess(() -> Component.translatable("zentix_effects.fire.clearing", burn), false);
    });

    /** What one command has put out, in all worlds. */
    public static final class Tally {
        private final MinecraftServer server;
        private final Consumer<Tally> then;
        private int parts;
        int blocks, fuel, game;

        private Tally(MinecraftServer server, int parts, Consumer<Tally> then) {
            this.server = server;
            this.parts = parts;
            this.then = then;
        }

        /** One of its parts is done: the fires of a world, or the search of its chunks. */
        void part() {
            if (--parts > 0) return;
            // a chunk saved on the way may hold a fire that was still to go
            FIRES.ended(server);
            then.accept(this);
        }
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<PutOut>> WORK = ATTACHMENTS.register("putting_out", () -> AttachmentType.builder(h -> new PutOut((ServerLevel) h)).build());
    /** Of a chunk with fire in it that was read: the game time it was written at. Until it is given to its world. */
    private static final Supplier<AttachmentType<Long>> WRITTEN = ATTACHMENTS.register("fire_written", () -> AttachmentType.builder(() -> 0L).build());
    /** Of a chunk whose own fire is put out and still stands there, for the chunks round it are not ready. */
    private static final Supplier<AttachmentType<Boolean>> LEFT = ATTACHMENTS.register("fire_left", () -> AttachmentType.builder(() -> true).serialize(Codec.BOOL).build());
    /** Chunks looked through in one unit of work: most are done by their palettes. */
    private static final int CHUNKS = 4;

    private final ServerLevel level;
    private final List<Tally> asked = new ArrayList<>();
    private final LongArrayFIFOQueue search = new LongArrayFIFOQueue();
    /** Chunks whose fires go as soon as they can be changed; those of them still to be looked at in this tick. */
    private final LongOpenHashSet waiting = new LongOpenHashSet();
    private final LongArrayFIFOQueue turn = new LongArrayFIFOQueue();
    private long looked;
    /** The last command, for a block log; of a chunk from before a restart nobody knows who asked. */
    private Cause cause = cause(null);

    private PutOut(ServerLevel level) {
        this.level = level;
    }

    public static void register(IEventBus bus) {
        FIRES.register(bus);
        ATTACHMENTS.register(bus);
        WorkBudget.lane(Base.id("fires_put_out"), 100, .25, PutOut::work);
        NeoForge.EVENT_BUS.addListener((ChunkDataEvent.Load e) -> {
            LevelChunk c = e.getChunk() instanceof ImposterProtoChunk i ? i.getWrapped() : e.getChunk() instanceof LevelChunk l ? l : null;
            if (c != null && (c.hasData(Burnt.TYPE) || burns(c))) quietly(c, () -> c.setData(WRITTEN, e.getData().getLong("LastUpdate")));
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel l && l.hasData(WORK)) l.getData(WORK).waiting.remove(e.getChunk().getPos().toLong());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> finish(e.getServer()));
    }

    /** Puts all of it out; {@code then} is told when that is done. @param by who asked for it @return how many places burn by our laws now */
    public static int all(MinecraftServer server, @Nullable ServerPlayer by, Consumer<Tally> then) {
        FIRES.done(server);
        List<ServerLevel> levels = new ArrayList<>();
        server.getAllLevels().forEach(levels::add);
        Tally t = new Tally(server, 2 * levels.size(), then);
        int burn = 0;
        for (ServerLevel l : levels) {
            burn += Field.of(l).burning();
            Field.of(l).out(t);
            l.getData(WORK).ask(t, by == null ? null : by.getUUID());
        }
        return burn;
    }

    private static Cause cause(@Nullable UUID player) {
        return new Cause(UUID.randomUUID(), Base.id(COMMAND), player, null, WorldRules.ALL);
    }

    private void ask(Tally t, @Nullable UUID player) {
        cause = cause(player);
        asked.add(t);
        search.clear();
        ChunkMap map = level.getChunkSource().chunkMap;
        for (ChunkHolder h : map.getChunks()) search.enqueue(h.getPos().toLong());
        // on their way out, and a ticket may bring them back as they are
        for (long c : map.pendingUnloads.keySet()) search.enqueue(c);
    }

    // ---- the game's own fire ----

    private static boolean goes(BlockState s) {
        return s.is(BlockTags.FIRE) && !(s.getBlock() instanceof SoulFireBlock);
    }

    /** Whether the chunk may have some: asked of the palettes only. */
    private static boolean burns(LevelChunk c) {
        for (LevelChunkSection s : c.getSections()) if (!s.hasOnlyAir() && s.maybeHas(PutOut::goes)) return true;
        return false;
    }

    private boolean everlasting(BlockState under, BlockPos fire) {
        return under.isFireSource(level, fire.below(), Direction.UP);
    }

    /** Whether this fire is still to go: it stands in a chunk that waits, or all chunks are being looked through. */
    public static boolean goes(ServerLevel level, BlockPos at) {
        if (!level.hasData(WORK)) return false;
        PutOut w = level.getData(WORK);
        return (!w.asked.isEmpty() || w.waiting.contains(ChunkPos.asLong(at))) && goes(level.getBlockState(at)) && !w.everlasting(level.getBlockState(at.below()), at);
    }

    private List<BlockPos> fires(LevelChunk c) {
        List<BlockPos> all = new ArrayList<>();
        LevelChunkSection[] sections = c.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            if (s.hasOnlyAir() || !s.maybeHas(PutOut::goes)) continue;
            BlockPos corner = new BlockPos(c.getPos().getMinBlockX(), c.getSectionYFromSectionIndex(i) << 4, c.getPos().getMinBlockZ());
            for (int k = 0; k < 4096; k++) {
                if (!goes(s.getBlockState(k & 15, k >> 8, k >> 4 & 15))) continue;
                BlockPos at = corner.offset(k & 15, k >> 8, k >> 4 & 15);
                if (!everlasting(c.getBlockState(at.below()), at)) all.add(at);
            }
        }
        return all;
    }

    /** Null: the chunk is not in memory. */
    private @Nullable LevelChunk inMemory(long at) {
        // also a chunk of a craft, whose holder has no more than this answer
        LevelChunk now = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
        if (now != null) return now;
        ChunkMap map = level.getChunkSource().chunkMap;
        ChunkHolder h = map.getVisibleChunkIfPresent(at);
        if (h == null) h = map.pendingUnloads.get(at);
        return h != null && h.getChunkIfPresentUnchecked(ChunkStatus.FULL) instanceof LevelChunk c ? c : null;
    }

    /** Takes the fires of a chunk out, or remembers it until it can be changed. @return how many went */
    private int look(long at) {
        LevelChunk c = inMemory(at);
        if (c == null) {
            waiting.remove(at);
            return 0;
        }
        boolean ready = ready(c.getPos());
        // looked through before, and it still cannot be changed
        if (!ready && c.hasData(LEFT)) {
            waiting.add(at);
            return 0;
        }
        List<BlockPos> fires = burns(c) ? fires(c) : List.of();
        if (!fires.isEmpty() && !ready) {
            waiting.add(at);
            c.setData(LEFT, true);
            return 0;
        }
        // a craft's blocks are not the world's: no log is told of them
        boolean craft = Craft.inPlotGrid(level, c.getPos());
        BlockWriter.changing(level, () -> {
            for (BlockPos p : fires) {
                if (craft) level.removeBlock(p, false);
                else BlockWriter.logged(level, p, () -> cause, () -> level.removeBlock(p, false));
            }
        });
        waiting.remove(at);
        if (c.hasData(LEFT)) c.removeData(LEFT);
        return fires.size();
    }

    /** Neighbours answer a change: they must be in memory too. Round the blocks of a craft there are none, and Sable answers for them. */
    private boolean ready(ChunkPos p) {
        if (Craft.inPlotGrid(level, p)) return true;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (level.getChunkSource().getChunkNow(p.x + x, p.z + z) == null) return false;
        return true;
    }

    // ---- chunks that come from the save ----

    /** A chunk came into its world, its fires with it ({@link Field}): do they still burn? */
    static void came(ServerLevel level, LevelChunk c) {
        Long written = c.getExistingDataOrNull(WRITTEN);
        if (written == null) return;
        quietly(c, () -> c.removeData(WRITTEN));
        boolean out = written <= FIRES.at(level.getServer());
        if (out && c.hasData(Burnt.TYPE)) Field.of(level).out(c);
        if ((out || c.hasData(LEFT)) && burns(c)) level.getData(WORK).waiting.add(c.getPos().toLong());
    }

    /** A note of ours for the time it is in memory is no reason to write the chunk. */
    private static void quietly(LevelChunk c, Runnable note) {
        boolean unsaved = c.isUnsaved();
        note.run();
        c.setUnsaved(unsaved);
    }

    // ---- the clock ----

    private static boolean work(MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) if (l.hasData(WORK) && l.getData(WORK).unit()) return true;
        return false;
    }

    private boolean unit() {
        if (!asked.isEmpty()) {
            int n = 0;
            for (int i = 0; i < CHUNKS && !search.isEmpty(); i++) n += look(search.dequeueLong());
            for (Tally t : asked) t.game += n;
            if (!search.isEmpty()) return true;
            List<Tally> done = List.copyOf(asked);
            asked.clear();
            done.forEach(Tally::part);
            return false;
        }
        if (turn.isEmpty()) {
            long now = level.getGameTime();
            if (now == looked) return false;
            looked = now;
            waiting.forEach(turn::enqueue);
            if (turn.isEmpty()) return false;
        }
        look(turn.dequeueLong());
        return !turn.isEmpty();
    }

    /** What is asked is done before the world is saved for the last time. */
    private static void finish(MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) {
            while (l.hasData(WORK) && !l.getData(WORK).asked.isEmpty()) l.getData(WORK).unit();
            if (Field.there(l) != null) Field.of(l).finishOut();
        }
    }
}
