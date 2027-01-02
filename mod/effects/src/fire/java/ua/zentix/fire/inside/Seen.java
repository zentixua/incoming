package ua.zentix.fire.inside;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntMaps;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;
import ua.zentix.fire.law.Looks;

/** What a client knows of burnt blocks: a number for each ({@link Looks}). Those who draw it read it from here; the server only sends. */
public final class Seen {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Seen>> SEEN = ATTACHMENTS.register("burnt_seen", () -> AttachmentType.builder(() -> new Seen()).build());

    /** How a block looks, and which block it was when that was said: another one put in its place is not burnt. */
    public record One(int looks, BlockState of) {}

    /** By chunk, by place. Changed on the main thread only, by whole new maps: the threads that build sections read them. */
    private volatile Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<One>> chunks = new Long2ObjectOpenHashMap<>();
    /** Of them those that burn, and how high: a town of char is not asked for its flames. Main thread. */
    private final Long2ObjectOpenHashMap<Long2IntOpenHashMap> flames = new Long2ObjectOpenHashMap<>();
    private static @Nullable LongConsumer listener;
    private static @Nullable Flame quenched;

    /** Of a chunk: places (x, z in four bits each, then y + 2048) and their looks, by turns. */
    private static final Running.News LOOKS = Running.news(Base.id("burnt"));

    static int place(int x, int y, int z) {
        return x & 15 | (z & 15) << 4 | y + 2048 << 8;
    }

    /** To everyone who has the chunk. */
    static void tell(ServerLevel level, ChunkPos chunk, IntArrayList places) {
        Running.tell(level, chunk, LOOKS, bytes(b -> places.forEach(b::writeVarInt)));
    }

    static void tell(ServerPlayer to, ChunkPos chunk, IntArrayList places) {
        Running.tell(to, chunk.toLong(), LOOKS, bytes(b -> places.forEach(b::writeVarInt)));
    }

    private static byte[] bytes(Consumer<FriendlyByteBuf> writes) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        writes.accept(b);
        byte[] all = new byte[b.readableBytes()];
        b.readBytes(all);
        return all;
    }

    /** Burning blocks that stand together where the player's chunks do not reach. */
    public record Far(float x, float y, float z, float blocks, float radius) {}

    /** All of them, now: what is not in the list burns no more, or the player sees its blocks. */
    private static final Running.News FARS = Running.news(Base.id("far_fires"));

    static void tell(ServerPlayer to, List<Far> all) {
        Running.tell(to, 0, FARS, bytes(b -> b.writeCollection(all, (o, x) -> {
            for (float v : new float[] {x.x, x.y, x.z, x.blocks, x.radius}) o.writeFloat(v);
        })));
    }

    private List<Far> far = List.of();
    private long toldFar;
    /** While any burn they are told anew every {@link Field#FAR_EVERY} ticks. */
    private static final int FAR_KEPT = 3 * Field.FAR_EVERY;

    /** Client: fires beyond the chunks it has. */
    public static List<Far> far(Level level) {
        if (!level.hasData(SEEN)) return List.of();
        Seen seen = level.getData(SEEN);
        // a recording that jumps past their end never hears of it
        if (Math.abs(level.getGameTime() - seen.toldFar) > FAR_KEPT) seen.far = List.of();
        return seen.far;
    }

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        Running.hear(LOOKS, (chunk, what) -> {
            FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(what));
            IntArrayList places = new IntArrayList(what.length / 2);
            while (in.isReadable()) places.add(in.readVarInt());
            return level -> take(level, new ChunkPos(chunk), places);
        });
        Running.hear(FARS, (none, what) -> {
            List<Far> all = new FriendlyByteBuf(Unpooled.wrappedBuffer(what)).readList(from -> new Far(from.readFloat(), from.readFloat(), from.readFloat(), from.readFloat(), from.readFloat()));
            return level -> {
                Seen seen = level.getData(SEEN);
                seen.far = all;
                seen.toldFar = level.getGameTime();
            };
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (!(e.getLevel() instanceof Level level) || !level.isClientSide() || !level.hasData(SEEN)) return;
            Seen seen = level.getData(SEEN);
            long at = e.getChunk().getPos().toLong();
            if (!seen.chunks.containsKey(at)) return;
            var all = seen.chunks.clone();
            all.remove(at);
            seen.chunks = all;
            seen.flames.remove(at);
        });
    }

    private static void take(Level level, ChunkPos chunk, IntArrayList places) {
        Seen seen = level.getData(SEEN);
        var all = seen.chunks.clone();
        var was = all.get(chunk.toLong());
        var now = was == null ? new Long2ObjectOpenHashMap<One>() : was.clone();
        var tell = listener;
        var burn = seen.flames.getOrDefault(chunk.toLong(), new Long2IntOpenHashMap());
        for (int i = 0; i + 1 < places.size(); i += 2) {
            int p = places.getInt(i), looks = places.getInt(i + 1);
            BlockPos at = new BlockPos(chunk.getBlockX(p & 15), (p >> 8) - 2048, chunk.getBlockZ(p >> 4 & 15));
            BlockState state = level.getBlockState(at);
            One one = looks == 0 ? null : new One(looks, state), old = one == null ? now.remove(at.asLong()) : now.put(at.asLong(), one);
            int high = Looks.flames(looks);
            int before = burn.get(at.asLong());
            if (before > 0 && high == 0 && Looks.wet(looks) && quenched != null) quenched.at(at.asLong(), before);
            if (high > 0) burn.put(at.asLong(), high);
            else burn.remove(at.asLong());
            // a third of the news and more is only of flames, water or fuel: the block itself looks as it did
            if (tell != null && Looks.skin(looks(one, state)) != Looks.skin(looks(old, state))) tell.accept(at.asLong());
        }
        if (burn.isEmpty()) seen.flames.remove(chunk.toLong());
        else seen.flames.put(chunk.toLong(), burn);
        if (now.isEmpty()) all.remove(chunk.toLong());
        else all.put(chunk.toLong(), now);
        seen.chunks = all;
    }

    /** Called with every place whose block looks another way, whatever its flames do; one listener, set at client setup. */
    public static void listen(LongConsumer to) {
        listener = to;
    }

    /** Called with every flame that water put out and how high it was; one listener, set at client setup. */
    public static void quenched(Flame to) {
        quenched = to;
    }

    /** Any thread. 0: as it always was. */
    public static int looks(Level level, BlockPos at, BlockState state) {
        Seen seen = level.getExistingDataOrNull(SEEN);
        if (seen == null) return 0;
        var chunk = seen.chunks.get(ChunkPos.asLong(at));
        One one = chunk == null ? null : chunk.get(at.asLong());
        return looks(one, state);
    }

    private static int looks(@Nullable One one, BlockState state) {
        return one == null || !one.of.is(state.getBlock()) ? 0 : one.looks;
    }

    /** A place that burns and how high its flames are, 1..3. */
    @FunctionalInterface
    public interface Flame {
        void at(long place, int flames);
    }

    /** A chunk and how many of its blocks burn. */
    @FunctionalInterface
    public interface Burning {
        void at(long chunk, int blocks);
    }

    /** Client: the chunks where something burns. */
    public static void burning(Level level, Burning to) {
        if (level.hasData(SEEN)) for (var chunk : level.getData(SEEN).flames.long2ObjectEntrySet()) to.at(chunk.getLongKey(), chunk.getValue().size());
    }

    /** Client: what burns in a chunk and how high, to read and not to keep; null: nothing. */
    public static @Nullable Long2IntOpenHashMap flames(Level level, long chunk) {
        return level.hasData(SEEN) ? level.getData(SEEN).flames.get(chunk) : null;
    }

    /** Client: all that burns in a chunk. */
    public static void flames(Level level, long chunk, Flame to) {
        Long2IntOpenHashMap burn = flames(level, chunk);
        // forEach would box every number of a town
        if (burn != null) for (var e : Long2IntMaps.fastIterable(burn)) to.at(e.getLongKey(), e.getIntValue());
    }

    /** Client: all that burns. */
    public static void flames(Level level, Flame to) {
        burning(level, (chunk, blocks) -> flames(level, chunk, to));
    }
}
