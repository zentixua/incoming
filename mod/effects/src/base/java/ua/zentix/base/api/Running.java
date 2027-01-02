package ua.zentix.base.api;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.inside.Events;

/**
 * The one list of events that go on. The server starts one with a state that tells all a client needs to show it from the start; whoever is near, comes
 * near or joins later gets it with its age. What moves or changes every tick, in an event or on a piece of land, is {@link News}: all of it, whoever's, goes to a
 * player in one packet a tick, in the order it was told. So a part has no packets of its own and no code for late joiners. Not saved: a part saves its
 * events and starts them again.
 */
public final class Running {
    private Running() {}

    /** @param codec of a state; states are immutable values: a change is a new one */
    public record Type<S>(ResourceLocation id, StreamCodec<RegistryFriendlyByteBuf, S> codec) {}

    /** Registers a type on both sides, once, at setup. */
    public static <S> Type<S> type(ResourceLocation id, StreamCodec<RegistryFriendlyByteBuf, S> codec) {
        return Events.type(new Type<>(id, codec));
    }

    /**
     * Starts an event; players hear of it by the end of this tick. Server thread.
     *
     * @param reach players within this, on the ground plan, are told, m
     */
    public static <S> Event<S> start(ServerLevel level, Type<S> type, Cause cause, Vec3 at, double reach, S state) {
        return Events.start(level, type, cause, at, Hearers.within(at, reach), state);
    }

    /** The same for an event whose listeners follow from more than how near they are. */
    public static <S> Event<S> start(ServerLevel level, Type<S> type, Cause cause, Vec3 at, Hearers hearers, S state) {
        return Events.start(level, type, cause, at, hearers, state);
    }

    /** Who is told of an event: asked for every player of its world when it begins and, while it goes on, twice a second. */
    @FunctionalInterface
    public interface Hearers {
        /** @param told whether the player knows it already: one who walks along the edge must not get it again and again */
        boolean tells(ServerPlayer player, boolean told);

        /** A player told of an event keeps it this much beyond its reach. */
        double LEAVES = 1.25;

        /** All within {@code reach} of a place on the ground plan, m. */
        static Hearers within(Vec3 at, double reach) {
            return (p, told) -> {
                double dx = p.getX() - at.x, dz = p.getZ() - at.z, far = told ? reach * LEAVES : reach;
                return dx * dx + dz * dz <= far * far;
            };
        }
    }

    /** The server's hold of an event. */
    public interface Event<S> {
        /** What {@link Shown#id} says on the clients. */
        int id();
        Cause cause();
        Vec3 at();
        S state();
        /** Tells everyone near by the end of this tick. */
        void state(S now);
        /**
         * For what moves every tick, such as pieces in the air: everyone who knows the event is told by the end of this tick, always after its
         * {@link Watcher#began}. It is not kept: with {@link #newcomers} a late joiner gets where things stand.
         */
        void tell(News news, byte[] what);
        /** The state a player who comes up is given, asked then; {@link #state} without it. Null: not to be told right now, asked again on the next tick. */
        void newcomers(Supplier<@Nullable S> now);
        void end();
        boolean live();
    }

    /** News of one kind, in bytes only its part reads. Registered once, on both sides, at setup. */
    public record News(ResourceLocation id) {}

    /** Reads news of a kind on the client. */
    public interface Ear {
        /**
         * On the thread that reads the packets: what takes long and needs nothing of what was told before is done here.
         *
         * @param of the event's number ({@link Event#id}) or the chunk's ({@link ChunkPos#toLong}), or what the part has told it by
         * @return what is then done on the client's main thread with the world the player is in, in the order the news was told
         */
        Consumer<Level> heard(long of, byte[] what);
    }

    public static News news(ResourceLocation id) {
        return Events.news(new News(id));
    }

    /** News of a piece of land, to everyone who has the chunk; who gets it later is told all there is by the part, with {@link #tell}. Server thread. */
    public static void tell(ServerLevel level, ChunkPos chunk, News news, byte[] what) {
        level.getChunkSource().chunkMap.getPlayers(chunk, false).forEach(p -> tell(p, chunk.toLong(), news, what));
    }

    /** To one player, by the end of this tick and after the chunks he was sent in it. Server thread. */
    public static void tell(ServerPlayer player, long of, News news, byte[] what) {
        Events.tell(player, of, news, what);
    }

    /** Client setup: who reads news of this kind; one for each. */
    public static void hear(News news, Ear ear) {
        Events.hear(news, ear);
    }

    /** Who shows events of a type on the client; registered once, at client setup. Called on the client's main thread. */
    public static <S> void watch(Type<S> type, Watcher<S> watcher) {
        Events.watch(type, watcher);
    }

    /**
     * Client: who hands on what the server tells of these events and of what goes on in them ({@link #hear}): at once or later, in its order, and whether it is news. Not news: a recording run to
     * another place tells what lies before that place, over a world that is there already. One at most, at client setup; without one everything is news, at once.
     */
    public static void through(Consumer<BooleanConsumer> line) {
        Events.through(line);
    }

    /** Client: news of an event ({@link Event#tell}) goes the way the events go. */
    public static void hear(BooleanConsumer told) {
        Events.hear(told);
    }

    /** Client: none of the events shown goes on, for the world is told anew from another moment: what runs there comes again. */
    public static void anew(Level level) {
        Events.anew(level);
    }

    public interface Watcher<S> {
        void began(Shown<S> event);
        default void changed(Shown<S> event, S before) {}
        /** Over, out of reach, or its world is left. */
        void ended(Shown<S> event);
    }

    /** An event as the client knows it. */
    public interface Shown<S> {
        int id();
        Cause cause();
        Vec3 at();
        S state();
        /** Game time it began at, ticks: older than now for a late joiner. */
        long born();
    }
}
