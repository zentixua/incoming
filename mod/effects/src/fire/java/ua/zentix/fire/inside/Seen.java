package ua.zentix.fire.inside;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntMaps;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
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

    /** Places in a chunk (x, z in four bits each, then y + 2048) and their looks, by turns. */
    record Change(ChunkPos chunk, IntArrayList places) implements CustomPacketPayload {
        static final Type<Change> TYPE = new Type<>(Base.id("burnt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.of((b, c) -> {
            b.writeChunkPos(c.chunk);
            b.writeVarInt(c.places.size());
            c.places.forEach(b::writeVarInt);
        }, b -> {
            ChunkPos at = b.readChunkPos();
            int n = b.readVarInt();
            IntArrayList l = new IntArrayList(Math.min(n, 4096));
            for (int i = 0; i < n; i++) l.add(b.readVarInt());
            return new Change(at, l);
        });

        static int place(int x, int y, int z) {
            return x & 15 | (z & 15) << 4 | y + 2048 << 8;
        }

        @Override
        public Type<Change> type() {
            return TYPE;
        }
    }

    /** Burning blocks that stand together where the player's chunks do not reach. */
    public record Far(float x, float y, float z, float blocks, float radius) {}

    /** All of them, now: what is not in the list burns no more, or the player sees its blocks. */
    record Fars(List<Far> all) implements CustomPacketPayload {
        static final Type<Fars> TYPE = new Type<>(Base.id("far_fires"));
        static final StreamCodec<RegistryFriendlyByteBuf, Fars> CODEC = StreamCodec.of((b, f) -> b.writeCollection(f.all, (to, x) -> {
            for (float v : new float[] {x.x, x.y, x.z, x.blocks, x.radius}) to.writeFloat(v);
        }), b -> new Fars(b.readList(from -> new Far(from.readFloat(), from.readFloat(), from.readFloat(), from.readFloat(), from.readFloat()))));

        @Override
        public Type<Fars> type() {
            return TYPE;
        }
    }

    private List<Far> far = List.of();

    /** Client: fires beyond the chunks it has. */
    public static List<Far> far(Level level) {
        return level.hasData(SEEN) ? level.getData(SEEN).far : List.of();
    }

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version())
                .playToClient(Change.TYPE, Change.CODEC, (c, context) -> take(context.player().level(), c))
                .playToClient(Fars.TYPE, Fars.CODEC, (f, context) -> context.player().level().getData(SEEN).far = f.all));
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

    private static void take(Level level, Change c) {
        Seen seen = level.getData(SEEN);
        var all = seen.chunks.clone();
        var was = all.get(c.chunk.toLong());
        var now = was == null ? new Long2ObjectOpenHashMap<One>() : was.clone();
        var tell = listener;
        var burn = seen.flames.getOrDefault(c.chunk.toLong(), new Long2IntOpenHashMap());
        for (int i = 0; i + 1 < c.places.size(); i += 2) {
            int p = c.places.getInt(i), looks = c.places.getInt(i + 1);
            BlockPos at = new BlockPos(c.chunk.getBlockX(p & 15), (p >> 8) - 2048, c.chunk.getBlockZ(p >> 4 & 15));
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
        if (burn.isEmpty()) seen.flames.remove(c.chunk.toLong());
        else seen.flames.put(c.chunk.toLong(), burn);
        if (now.isEmpty()) all.remove(c.chunk.toLong());
        else all.put(c.chunk.toLong(), now);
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
