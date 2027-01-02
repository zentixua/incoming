package ua.zentix.destruction.game;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * Blocks that bent and held. They are saved with their chunk, wear the game's own cracks for players near by, and the next blast finds
 * them the weaker for it.
 */
public final class Cracks {
    /** Strain below it is not seen and not kept. */
    public static final float SEEN = (float) ua.zentix.laws.seam.Struck.SEEN;

    private record Crack(float strain, BlockState of) {}

    private record Saved(long at, float strain, BlockState of) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Saved::at), Codec.floatRange(0, 1).fieldOf("strain").forGetter(Saved::strain),
                BlockState.CODEC.fieldOf("of").forGetter(Saved::of)).apply(i, Saved::new));
    }

    /** Of one chunk, by {@link BlockPos#asLong}. */
    private static final class Here {
        static final Codec<Here> CODEC = Saved.CODEC.listOf().promotePartial(why -> {}).xmap(l -> {
            Here h = new Here();
            for (Saved s : l) h.all.put(s.at, new Crack(s.strain, s.of));
            return h;
        }, h -> {
            List<Saved> l = new ArrayList<>();
            h.all.forEach((at, c) -> l.add(new Saved(at, c.strain, c.of)));
            return l;
        });
        final Long2ObjectOpenHashMap<Crack> all = new Long2ObjectOpenHashMap<>();
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Here>> HERE = ATTACHMENTS.register("cracks", () -> AttachmentType.builder(() -> new Here()).serialize(Here.CODEC, h -> !h.all.isEmpty()).build());

    public static void register(IEventBus mod) {
        ATTACHMENTS.register(mod);
    }

    private static LevelChunk chunk(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x, z);
    }

    /** The block has bent this far by now ({@link ua.zentix.destruction.law.Break#strain}). */
    public static void set(ServerLevel level, BlockPos at, float strain) {
        LevelChunk c = strain < SEEN ? null : chunk(level, at.getX() >> 4, at.getZ() >> 4);
        if (c == null) return;
        BlockState s = c.getBlockState(at);
        Stuff.Form form = Materials.of(s).form();
        if (form != Stuff.Form.PLATE && form != Stuff.Form.PANE) return;
        Here here = c.getData(HERE);
        Crack old = here.all.get(at.asLong());
        if (old != null && old.of == s && old.strain >= strain) return;
        here.all.put(at.asLong(), new Crack(Math.min(1, strain), s));
        told(level, at, stage(strain));
        c.setUnsaved(true);
    }

    /** Somebody put a block there: it is a new one. */
    public static void forget(ServerLevel level, BlockPos at) {
        LevelChunk c = chunk(level, at.getX() >> 4, at.getZ() >> 4);
        if (c == null || !c.hasData(HERE) || c.getData(HERE).all.remove(at.asLong()) == null) return;
        c.setUnsaved(true);
        told(level, at, 0);
    }

    /** The cells with the cracks of the box as they are now, for the laws on any thread; the same cells if there are none. */
    public static Cells with(ServerLevel level, BoundingBox box, Cells cells) {
        Long2FloatOpenHashMap found = in(level, box);
        if (found.isEmpty()) return cells;
        return new Cells() {
            @Override
            public Stuff at(int x, int y, int z) {
                return cells.at(x, y, z);
            }

            @Override
            public boolean loosened(int x, int y, int z) {
                return cells.loosened(x, y, z);
            }

            @Override
            public double strain(int x, int y, int z) {
                return found.get(BlockPos.asLong(x, y, z));
            }
        };
    }

    /** What is cracked in the box, by {@link BlockPos#asLong}, and how far it has bent. Server thread. */
    public static Long2FloatOpenHashMap in(ServerLevel level, BoundingBox box) {
        Long2FloatOpenHashMap found = new Long2FloatOpenHashMap();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
            LevelChunk c = chunk(level, x, z);
            if (c == null || !c.hasData(HERE)) continue;
            for (var e : c.getData(HERE).all.long2ObjectEntrySet()) {
                BlockPos p = BlockPos.of(e.getLongKey());
                if (box.isInside(p) && c.getBlockState(p) == e.getValue().of) found.put(e.getLongKey(), e.getValue().strain);
            }
        }
        return found;
    }

    /** What players who have a chunk are to hear by the end of this tick: its places, and stages, 0 for none. */
    private final Map<ServerLevel, Map<Long, Long2IntLinkedOpenHashMap>> news = new HashMap<>();

    private static void told(ServerLevel level, BlockPos at, int stage) {
        Cracks c = DestructionMod.cracks();
        if (c != null) c.news.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(ChunkPos.asLong(at), k -> new Long2IntLinkedOpenHashMap()).put(at.asLong(), stage);
    }

    /** As the game counts them, 1 to 10. */
    private static int stage(float strain) {
        return 1 + Math.min(9, (int) (strain * 10));
    }

    /** Tells of what has cracked or is cracked no more since the last tick. */
    public void tick() {
        news.forEach((level, chunks) -> chunks.forEach((chunk, all) -> Running.tell(level, new ChunkPos(chunk), NEWS, bytes(all))));
        news.clear();
    }

    /** A player has been sent this chunk. */
    public static void sent(ChunkWatchEvent.Sent e) {
        LevelChunk c = e.getChunk();
        if (!c.hasData(HERE)) return;
        Long2IntLinkedOpenHashMap all = new Long2IntLinkedOpenHashMap();
        c.getData(HERE).all.forEach((at, crack) -> {
            if (c.getBlockState(BlockPos.of(at)) == crack.of) all.put((long) at, stage(crack.strain));
        });
        if (!all.isEmpty()) Running.tell(e.getPlayer(), e.getPos().toLong(), NEWS, bytes(all));
    }

    /** A block that has become another has no crack, whoever changed it. Called for every change of a world. */
    public static void became(ServerLevel level, BlockPos at, BlockState was, BlockState is) {
        if (was != is) forget(level, at);
    }

    /** Of a chunk: places and stages by turns, 0: whole again. */
    public static final Running.News NEWS = Running.news(Base.id("cracks"));

    private static byte[] bytes(Long2IntLinkedOpenHashMap all) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        all.forEach((at, stage) -> b.writeVarInt(BlockPos.getX(at) & 15 | (BlockPos.getZ(at) & 15) << 4 | stage << 8 | BlockPos.getY(at) + 2048 << 12));
        byte[] to = new byte[b.readableBytes()];
        b.readBytes(to);
        return to;
    }

    /** The same read again, on any thread: {@link BlockPos#asLong} and stage. */
    public static Long2IntLinkedOpenHashMap read(long chunk, byte[] what) {
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(what));
        Long2IntLinkedOpenHashMap all = new Long2IntLinkedOpenHashMap();
        while (in.isReadable()) {
            int v = in.readVarInt();
            all.put(BlockPos.asLong((ChunkPos.getX(chunk) << 4) + (v & 15), (v >>> 12) - 2048, (ChunkPos.getZ(chunk) << 4) + (v >> 4 & 15)), v >> 8 & 15);
        }
        return all;
    }
}
