package ua.zentix.base.inside;

import io.netty.buffer.ByteBuf;
import java.lang.ref.WeakReference;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Sea;

/** Tells clients the sea level of the level they are in: they have no generator. */
public final class SeaLevels {
    /** Ticks between repeats: a recording of the game started in the middle holds the value within this time. Five bytes a player each 30 s. */
    public static final int REPEAT = 600;

    /** The client's level the word belongs to; weak, so a closed world is not kept. */
    private static volatile Told told = new Told(new WeakReference<>(null), Sea.VANILLA);

    private record Told(WeakReference<Level> level, int y) {}

    private SeaLevels() {}

    public static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version()).playToClient(Word.TYPE, Word.CODEC, (p, c) -> tell(c.player().level(), p.y)));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % REPEAT == 0) e.getServer().getPlayerList().getPlayers().forEach(SeaLevels::send);
        });
    }

    public static int told(Level level) {
        Told t = told;
        return t.level.get() == level ? t.y : Sea.VANILLA;
    }

    /** Client's main thread. */
    public static void tell(Level level, int y) {
        told = new Told(new WeakReference<>(level), y);
    }

    private static void send(Player player) {
        // a server of another make than the game's own plays a recording: its viewers get the recorded word, its own level is not the recorded one
        if (player instanceof ServerPlayer p && p.server.getClass().getPackageName().startsWith("net.minecraft."))
            PacketDistributor.sendToPlayer(p, new Word(Sea.of(p.serverLevel())));
    }

    public record Word(int y) implements CustomPacketPayload {
        public static final Type<Word> TYPE = new Type<>(Base.id("sea"));
        static final StreamCodec<ByteBuf, Word> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Word::y, Word::new);

        @Override public Type<Word> type() { return TYPE; }
    }
}
