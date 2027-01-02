package ua.zentix.base.inside;

import io.netty.buffer.Unpooled;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Running;

/** Running events of each world, who has been told of them, and what a client knows. */
public final class Events {
    private static final Logger LOG = LogUtils.getLogger();
    /** How often the server looks for players who have come near, ticks. */
    private static final int LOOK = 10;
    /** A player told of an event keeps it this much beyond its reach: one who walks along the edge must not get it again and again. */
    private static final double LEAVES = 1.25;
    /** A page larger than this goes in several packets, bytes. */
    private static final int LARGE = 1 << 20;

    private static final Map<ResourceLocation, Running.Type<?>> TYPES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Running.Watcher<?>> WATCHERS = new ConcurrentHashMap<>();
    private static final AtomicInteger NUMBER = new AtomicInteger();

    private static final Map<ResourceLocation, Running.News> NEWS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Running.Ear> EARS = new ConcurrentHashMap<>();

    /** Lives with its world, not saved. */
    private static final class Held {
        final List<Event<?>> running = new ArrayList<>();
        /** What each player is told at the end of this tick. */
        final Map<UUID, List<Item>> pages = new HashMap<>();
    }

    private static final class Known {
        final Int2ObjectOpenHashMap<Shown<?>> events = new Int2ObjectOpenHashMap<>();
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Held>> HELD = ATTACHMENTS.register("running", () -> AttachmentType.builder(() -> new Held()).build());
    private static final Supplier<AttachmentType<Known>> KNOWN = ATTACHMENTS.register("running_seen", () -> AttachmentType.builder(() -> new Known()).build());

    private Events() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version())
                .playToClient(Began.TYPE, Began.CODEC, (p, c) -> hear(c, l -> began(l, p)))
                .playToClient(Changed.TYPE, Changed.CODEC, (p, c) -> hear(c, l -> changed(l, p)))
                .playToClient(Ended.TYPE, Ended.CODEC, (p, c) -> hear(c, l -> ended(l, p.id)))
                .executesOn(HandlerThread.NETWORK).playToClient(Page.TYPE, Page.CODEC, Events::read));
        // after the lanes of this tick: what they started and changed goes out at once
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> e.getServer().getAllLevels().forEach(Events::tell));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) p.server.getAllLevels().forEach(l -> {
                held(l).forEach(v -> v.told.remove(p.getUUID()));
                if (l.hasData(HELD)) l.getData(HELD).pages.remove(p.getUUID());
            });
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof Level level && level.isClientSide()) anew(level);
        });
    }

    public static <S> Running.Type<S> type(Running.Type<S> type) {
        if (TYPES.putIfAbsent(type.id(), type) != null) throw new IllegalStateException("running event " + type.id() + " is registered already");
        return type;
    }

    public static <S> void watch(Running.Type<S> type, Running.Watcher<S> watcher) {
        if (WATCHERS.putIfAbsent(type.id(), watcher) != null) throw new IllegalStateException("running event " + type.id() + " has a watcher already");
    }

    // ---- server ----

    private static final class Event<S> implements Running.Event<S> {
        final int id = NUMBER.incrementAndGet();
        final ServerLevel level;
        final Running.Type<S> type;
        final Cause cause;
        final Vec3 at;
        final double reach;
        final long born;
        final Set<UUID> told = new HashSet<>();
        S state;
        @Nullable Supplier<@Nullable S> newcomers;
        boolean fresh = true, changed, over;

        Event(ServerLevel level, Running.Type<S> type, Cause cause, Vec3 at, double reach, long born, S state) {
            this.level = level;
            this.type = type;
            this.cause = cause;
            this.at = at;
            this.reach = reach;
            this.born = born;
            this.state = state;
        }

        @Override public int id() { return id; }
        @Override public Cause cause() { return cause; }
        @Override public Vec3 at() { return at; }
        @Override public S state() { return state; }
        @Override public void newcomers(Supplier<@Nullable S> now) { newcomers = now; }
        @Override public boolean live() { return !over; }
        @Override public void end() { over = true; }

        @Override
        public void tell(Running.News news, byte[] what) {
            for (ServerPlayer p : level.players()) if (told.contains(p.getUUID())) Events.tell(p, id, news, what);
        }

        @Override
        public void state(S now) {
            changed |= !now.equals(state);
            state = now;
        }
    }

    private static List<Event<?>> held(ServerLevel level) {
        return level.hasData(HELD) ? level.getData(HELD).running : List.of();
    }

    public static <S> Running.Event<S> start(ServerLevel level, Running.Type<S> type, Cause cause, Vec3 at, double reach, S state) {
        if (TYPES.get(type.id()) != type) throw new IllegalArgumentException("running event " + type.id() + " is not registered");
        var e = new Event<>(level, type, cause, at, reach, level.getGameTime(), state);
        level.getData(HELD).running.add(e);
        return e;
    }

    public static Running.News news(Running.News news) {
        if (NEWS.putIfAbsent(news.id(), news) != null) throw new IllegalStateException("news " + news.id() + " is registered already");
        return news;
    }

    public static void hear(Running.News news, Running.Ear ear) {
        if (EARS.putIfAbsent(news.id(), ear) != null) throw new IllegalStateException("news " + news.id() + " has an ear already");
    }

    public static void tell(ServerPlayer p, long of, Running.News news, byte[] what) {
        if (NEWS.get(news.id()) != news) throw new IllegalArgumentException("news " + news.id() + " is not registered");
        p.serverLevel().getData(HELD).pages.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(new Item(news.id(), of, what));
    }

    private static void tell(ServerLevel level) {
        if (!level.hasData(HELD)) return;
        List<Event<?>> all = held(level);
        Set<Event<?>> over = new LinkedHashSet<>();
        boolean look = level.getServer().getTickCount() % LOOK == 0;
        for (Event<?> e : all) {
            // its last news goes before its end
            if (e.over) over.add(e);
            else if (e.changed || e.fresh || look) tell(level, e);
        }
        pages(level);
        for (Event<?> e : over) tell(level, e);
        all.removeAll(over);
    }

    private static void pages(ServerLevel level) {
        var pages = level.getData(HELD).pages;
        // who has left the world since has left it all behind
        for (ServerPlayer p : level.players()) {
            List<Item> all = pages.get(p.getUUID());
            if (all == null) continue;
            int from = 0, bytes = 0;
            for (int i = 0; i < all.size(); i++) {
                int more = all.get(i).what.length + 32;
                if (i > from && bytes + more > LARGE) {
                    PacketDistributor.sendToPlayer(p, new Page(List.copyOf(all.subList(from, i))));
                    from = i;
                    bytes = 0;
                }
                bytes += more;
            }
            PacketDistributor.sendToPlayer(p, new Page(List.copyOf(all.subList(from, all.size()))));
        }
        pages.clear();
    }

    private static <S> void tell(ServerLevel level, Event<S> e) {
        Set<UUID> here = new HashSet<>();
        boolean later = false;
        for (ServerPlayer p : level.players()) {
            here.add(p.getUUID());
            boolean told = e.told.contains(p.getUUID());
            double dx = p.getX() - e.at.x, dz = p.getZ() - e.at.z, far = told ? e.reach * LEAVES : e.reach;
            boolean near = !e.over && dx * dx + dz * dz <= far * far;
            if (near && !told) {
                S now = e.newcomers == null ? e.state : e.newcomers.get();
                if (now == null) {
                    later = true;
                    continue;
                }
                PacketDistributor.sendToPlayer(p, new Began(e.id, e.type, e.cause, e.at, level.getGameTime() - e.born, now));
                e.told.add(p.getUUID());
            } else if (near && e.changed) PacketDistributor.sendToPlayer(p, new Changed(e.id, e.type, e.state));
            else if (!near && told) {
                PacketDistributor.sendToPlayer(p, new Ended(e.id));
                e.told.remove(p.getUUID());
            }
        }
        // who went to another world has lost it with the old one
        e.told.retainAll(here);
        e.fresh = later;
        e.changed = false;
    }

    // ---- client ----

    /** On the thread that reads the packets; then all of it at once on the main one, in the order it was told. */
    private static void read(Page page, IPayloadContext to) {
        List<Consumer<Level>> then = new ArrayList<>();
        for (Item i : page.items) {
            Running.Ear ear = EARS.get(i.news);
            if (ear != null) then.add(ear.heard(i.of, i.what));
        }
        to.enqueueWork(() -> {
            Level level = to.player().level();
            for (var one : then) try {
                one.accept(level);
            } catch (RuntimeException e) {
                // one part's fault is not the others'
                LOG.error("A page of news is not all shown", e);
            }
        });
    }

    private static Consumer<BooleanConsumer> line = told -> told.accept(true);

    public static void through(Consumer<BooleanConsumer> one) {
        line = one;
    }

    public static void hear(BooleanConsumer told) {
        line.accept(told);
    }

    /** What waited belongs to the world it was told of: that one may be left by then. */
    private static void hear(IPayloadContext to, Consumer<Level> told) {
        Level level = to.player().level();
        hear(news -> {
            if (to.player().level() == level) told.accept(level);
        });
    }

    public static void anew(Level level) {
        if (!level.hasData(KNOWN)) return;
        for (int id : level.getData(KNOWN).events.keySet().toIntArray()) ended(level, id);
    }

    private static final class Shown<S> implements Running.Shown<S> {
        private final int id;
        private final Running.Type<S> type;
        private final Cause cause;
        private final Vec3 at;
        private final long born;
        private S state;

        Shown(int id, Running.Type<S> type, Cause cause, Vec3 at, long born, S state) {
            this.id = id;
            this.type = type;
            this.cause = cause;
            this.at = at;
            this.born = born;
            this.state = state;
        }

        @Override public int id() { return id; }
        @Override public Cause cause() { return cause; }
        @Override public Vec3 at() { return at; }
        @Override public S state() { return state; }
        @Override public long born() { return born; }

        @SuppressWarnings("unchecked")
        @Nullable Running.Watcher<S> watcher() {
            return (Running.Watcher<S>) WATCHERS.get(type.id());
        }
    }

    @SuppressWarnings("unchecked")
    static void began(Level level, Began p) {
        if (p.of == null) return;
        var e = new Shown<>(p.id, (Running.Type<Object>) p.of, p.cause, p.at, level.getGameTime() - p.age, p.state);
        level.getData(KNOWN).events.put(p.id, e);
        var w = e.watcher();
        if (w != null) w.began(e);
    }

    @SuppressWarnings("unchecked")
    static void changed(Level level, Changed p) {
        var e = (Shown<Object>) level.getData(KNOWN).events.get(p.id);
        if (e == null) return;
        Object before = e.state;
        e.state = p.state;
        var w = e.watcher();
        if (w != null) w.changed(e, before);
    }

    static void ended(Level level, int id) {
        var e = level.getData(KNOWN).events.remove(id);
        if (e != null) over(e);
    }

    private static <S> void over(Shown<S> e) {
        var w = e.watcher();
        if (w != null) w.ended(e);
    }

    // ---- packets ----

    /** The state goes with its length: a client that does not know the type skips it and stays connected. */
    private static void write(RegistryFriendlyByteBuf out, Running.Type<?> type, Object state) {
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), out.registryAccess(), out.getConnectionType());
        try {
            states(type).encode(bytes, state);
            out.writeVarInt(bytes.readableBytes()).writeBytes(bytes);
        } finally {
            bytes.release();
        }
    }

    private static @Nullable Object read(RegistryFriendlyByteBuf in, @Nullable Running.Type<?> type) {
        var bytes = new RegistryFriendlyByteBuf(in.readSlice(in.readVarInt()), in.registryAccess(), in.getConnectionType());
        return type == null ? null : states(type).decode(bytes);
    }

    @SuppressWarnings("unchecked")
    private static StreamCodec<RegistryFriendlyByteBuf, Object> states(Running.Type<?> type) {
        return (StreamCodec<RegistryFriendlyByteBuf, Object>) (StreamCodec<RegistryFriendlyByteBuf, ?>) type.codec();
    }

    record Began(int id, @Nullable Running.Type<?> of, Cause cause, Vec3 at, long age, @Nullable Object state) implements CustomPacketPayload {
        static final Type<Began> TYPE = new Type<>(Base.id("began"));
        static final StreamCodec<RegistryFriendlyByteBuf, Began> CODEC = StreamCodec.of((out, p) -> {
            out.writeVarInt(p.id).writeResourceLocation(p.of.id());
            Cause.STREAM_CODEC.encode(out, p.cause);
            out.writeVec3(p.at);
            out.writeVarLong(p.age);
            write(out, p.of, p.state);
        }, in -> {
            int id = in.readVarInt();
            Running.Type<?> type = TYPES.get(in.readResourceLocation());
            return new Began(id, type, Cause.STREAM_CODEC.decode(in), in.readVec3(), in.readVarLong(), read(in, type));
        });

        @Override
        public Type<Began> type() {
            return TYPE;
        }
    }

    record Changed(int id, @Nullable Running.Type<?> of, @Nullable Object state) implements CustomPacketPayload {
        static final Type<Changed> TYPE = new Type<>(Base.id("changed"));
        static final StreamCodec<RegistryFriendlyByteBuf, Changed> CODEC = StreamCodec.of((out, p) -> {
            out.writeVarInt(p.id).writeResourceLocation(p.of.id());
            write(out, p.of, p.state);
        }, in -> {
            int id = in.readVarInt();
            Running.Type<?> type = TYPES.get(in.readResourceLocation());
            return new Changed(id, type, read(in, type));
        });

        @Override
        public Type<Changed> type() {
            return TYPE;
        }
    }

    /** One piece of news. */
    record Item(ResourceLocation news, long of, byte[] what) {}

    /** All the news of a tick. What follows each other of one kind has its name once. */
    record Page(List<Item> items) implements CustomPacketPayload {
        static final Type<Page> TYPE = new Type<>(Base.id("news"));
        static final StreamCodec<FriendlyByteBuf, Page> CODEC = StreamCodec.of((out, p) -> {
            for (int i = 0; i < p.items.size(); ) {
                int to = i;
                while (to < p.items.size() && p.items.get(to).news.equals(p.items.get(i).news)) to++;
                out.writeVarInt(to - i).writeUtf(name(p.items.get(i).news));
                for (; i < to; i++) out.writeVarLong(p.items.get(i).of).writeByteArray(p.items.get(i).what);
            }
        }, in -> {
            List<Item> all = new ArrayList<>();
            while (in.isReadable()) {
                int n = in.readVarInt();
                String name = in.readUtf();
                ResourceLocation news = name.indexOf(':') < 0 ? Base.id(name) : ResourceLocation.parse(name);
                for (int i = 0; i < n; i++) all.add(new Item(news, in.readVarLong(), in.readByteArray()));
            }
            return new Page(all);
        });

        /** Ours without the library's own, which is longer than most of what is told. */
        private static String name(ResourceLocation news) {
            return news.getNamespace().equals(Base.ID) ? news.getPath() : news.toString();
        }

        @Override
        public Type<Page> type() {
            return TYPE;
        }
    }

    record Ended(int id) implements CustomPacketPayload {
        static final Type<Ended> TYPE = new Type<>(Base.id("ended"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ended> CODEC = StreamCodec.of((out, p) -> out.writeVarInt(p.id), in -> new Ended(in.readVarInt()));

        @Override
        public Type<Ended> type() {
            return TYPE;
        }
    }
}
