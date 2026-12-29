package ua.zentix.base.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import ua.zentix.base.Base;

/**
 * Something done to all worlds of a server at once by a command, such as taking the smoke away: when it was done last, saved with the world, and the word of
 * it to players, those who come later included. One for each such thing, made by the part it belongs to.
 */
public final class Moment {
    private static final long NEVER = Long.MIN_VALUE;
    /** A client's game time is this far behind the server's at most, ticks; further ahead of it the word is of a replay's future. */
    private static final int BEHIND = 100;

    /** @param now it happens now, or is told to who has come since */
    public record Word(Type<Word> type, long at, boolean now) implements CustomPacketPayload {}

    private final DeferredRegister<AttachmentType<?>> attachments = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    /** Of the overworld, by the game time all worlds of a server share. */
    private final Supplier<AttachmentType<Long>> at;
    private final CustomPacketPayload.Type<Word> type;
    private final StreamCodec<ByteBuf, Word> codec;
    private final String command;
    private final Consumer<CommandSourceStack> does;
    private volatile boolean asked;
    private final List<Runnable> watchers = new CopyOnWriteArrayList<>();
    /** The client's level the word belongs to; weak, so a closed world is not kept. */
    private volatile Told told = new Told(new WeakReference<>(null), NEVER);

    private record Told(WeakReference<Level> level, long at) {}

    /**
     * @param id   of the save and of the packet
     * @param does what the command does: it calls {@link #done} and answers
     */
    public Moment(String id, String command, Consumer<CommandSourceStack> does) {
        at = attachments.register(id, () -> AttachmentType.builder(() -> NEVER).serialize(Codec.LONG).build());
        type = new CustomPacketPayload.Type<>(Base.id(id));
        codec = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Word::at, ByteBufCodecs.BOOL, Word::now, this::word);
        this.command = command;
        this.does = does;
    }

    /** At mod construction. */
    public void register(IEventBus bus) {
        attachments.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version()).playToClient(type, codec, (w, c) -> tell(c.player().level(), w)));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            if (asked) e.getDispatcher().register(Commands.literal(command).requires(Moment::may).executes(c -> {
                does.accept(c.getSource());
                return 1;
            }));
        });
    }

    /** Gives the server the command. The library has none until a mod asks for it, in its constructor; however many ask, there is one. */
    public void command() {
        asked = true;
    }

    /** Operators, the console, command blocks, and the host of an opened world, with cheats or without. */
    private static boolean may(CommandSourceStack s) {
        return s.hasPermission(2) || s.getEntity() instanceof ServerPlayer p && p.server.isSingleplayerOwner(p.getGameProfile());
    }

    /** It is done now, and players are told. */
    public void done(MinecraftServer server) {
        ended(server);
        PacketDistributor.sendToAllPlayers(word(at(server), true));
    }

    /** What takes some ticks is at its end only now: the save names this as its time. */
    public void ended(MinecraftServer server) {
        server.overworld().setData(at, server.overworld().getGameTime());
    }

    /** Game time it was done at last; {@link Long#MIN_VALUE}: never. */
    public long at(MinecraftServer server) {
        return server.overworld().hasData(at) ? server.overworld().getData(at) : NEVER;
    }

    public Word word(long at, boolean now) {
        return new Word(type, at, now);
    }

    private void send(Player player) {
        // a server of another make than the game's own plays a recording: its viewers get the recorded word
        if (player instanceof ServerPlayer p && p.server.getClass().getPackageName().startsWith("net.minecraft.") && at(p.server) != NEVER)
            PacketDistributor.sendToPlayer(p, word(at(p.server), false));
    }

    // ---- client ----

    /** Client: called on the main thread when it is done, at setup. */
    public void watch(Runnable done) {
        watchers.add(done);
    }

    private void tell(Level level, Word word) {
        told = new Told(new WeakReference<>(level), word.at);
        if (word.now) watchers.forEach(Runnable::run);
    }

    /** Client: seconds since it was last done, by what the server told; infinite: never, or later than the moment a replay shows. */
    public double ago(Level level) {
        Told t = told;
        return t.level.get() == level && level != null ? ago(level.getGameTime(), t.at) : Double.POSITIVE_INFINITY;
    }

    /** Seconds from {@code at} to {@code now}, game ticks. */
    static double ago(long now, long at) {
        return at == NEVER || at - now > BEHIND ? Double.POSITIVE_INFINITY : Math.max(0, now - at) / 20.;
    }

    /** Whether it was done at that game time or later; on a client by what the server told. */
    public boolean since(Level level, long time) {
        if (level.getServer() != null) return at(level.getServer()) != NEVER && at(level.getServer()) >= time;
        return ago(level) < Double.POSITIVE_INFINITY && told.at >= time;
    }
}
