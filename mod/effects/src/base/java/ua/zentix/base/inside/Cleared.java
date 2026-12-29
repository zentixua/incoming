package ua.zentix.base.inside;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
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
import ua.zentix.base.api.CleanAir;

/** {@link CleanAir}: when the air was cleared last, saved with the world, and the word of it to players. */
public final class Cleared {
    public static final String COMMAND = "clearsmoke";
    private static final long NEVER = Long.MIN_VALUE;
    /** A client's game time is this far behind the server's at most, ticks; further ahead of it the word is of a replay's future. */
    private static final int BEHIND = 100;

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    /** Of the overworld, by the game time all worlds of a server share. */
    private static final Supplier<AttachmentType<Long>> AT = ATTACHMENTS.register("smoke_cleared", () -> AttachmentType.builder(() -> NEVER).serialize(Codec.LONG).build());

    private static volatile boolean asked;
    private static final List<Runnable> WATCHERS = new CopyOnWriteArrayList<>();

    /** The client's level the word belongs to; weak, so a closed world is not kept. */
    private static volatile Told told = new Told(new WeakReference<>(null), NEVER);

    record Told(WeakReference<Level> level, long at) {
        /** Seconds from {@code at} to {@code now}, game ticks. */
        static double ago(long now, long at) {
            return at == NEVER || at - now > BEHIND ? Double.POSITIVE_INFINITY : Math.max(0, now - at) / 20.;
        }
    }

    private Cleared() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version()).playToClient(Word.TYPE, Word.CODEC, (p, c) -> tell(c.player().level(), p)));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            if (asked) e.getDispatcher().register(Commands.literal(COMMAND).requires(Cleared::may).executes(c -> {
                clear(c.getSource().getServer());
                c.getSource().sendSuccess(() -> Component.translatable("zentix_effects.smoke.cleared"), true);
                return 1;
            }));
        });
    }

    public static void command() {
        asked = true;
    }

    /** Operators, the console, command blocks, and the host of an opened world, with cheats or without: it changes the picture only. */
    private static boolean may(CommandSourceStack s) {
        return s.hasPermission(2) || s.getEntity() instanceof ServerPlayer p && p.server.isSingleplayerOwner(p.getGameProfile());
    }

    public static void clear(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        server.overworld().setData(AT, now);
        PacketDistributor.sendToAllPlayers(new Word(now, true));
    }

    /** Game time it was done at last; {@link Long#MIN_VALUE}: never. */
    public static long at(MinecraftServer server) {
        return server.overworld().hasData(AT) ? server.overworld().getData(AT) : NEVER;
    }

    private static void send(Player player) {
        // a server of another make than the game's own plays a recording: its viewers get the recorded word
        if (player instanceof ServerPlayer p && p.server.getClass().getPackageName().startsWith("net.minecraft.") && at(p.server) != NEVER)
            PacketDistributor.sendToPlayer(p, new Word(at(p.server), false));
    }

    // ---- client ----

    public static void watch(Runnable cleared) {
        WATCHERS.add(cleared);
    }

    static void tell(Level level, Word word) {
        told = new Told(new WeakReference<>(level), word.at);
        if (word.now) WATCHERS.forEach(Runnable::run);
    }

    public static double ago(Level level) {
        Told t = told;
        return t.level.get() == level && level != null ? Told.ago(level.getGameTime(), t.at) : Double.POSITIVE_INFINITY;
    }

    /** @param now it happens now, or is told to who has come since */
    public record Word(long at, boolean now) implements CustomPacketPayload {
        public static final Type<Word> TYPE = new Type<>(Base.id("smoke_cleared"));
        static final StreamCodec<ByteBuf, Word> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Word::at, ByteBufCodecs.BOOL, Word::now, Word::new);

        @Override public Type<Word> type() { return TYPE; }
    }
}
