package ua.zentix.lab;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.inside.EventsCheck;

/** What a test changes for all others is its own only while it runs: put back however it ends. */
final class Own {
    private static final List<BlockWriter.Log> LOGS = new ArrayList<>();
    private static final List<BiConsumer<ServerLevel, List<BlockPos>>> WATCHERS = new ArrayList<>();
    private static boolean logs, watches;

    private Own() {}

    static void after(GameTestHelper t, Runnable cleanup) {
        t.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { cleanup.run(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { cleanup.run(); }
            @Override public void testAddedForRerun(GameTestInfo old, GameTestInfo rerun, GameTestRunner runner) {}
        });
    }

    static <E extends Event> void listen(GameTestHelper t, Class<E> event, Consumer<E> by) {
        NeoForge.EVENT_BUS.addListener(event, by);
        after(t, () -> NeoForge.EVENT_BUS.unregister(by));
    }

    /** The writer takes logs for good, at setup: one of ours stands there for all tests. */
    static void log(GameTestHelper t, BlockWriter.Log log) {
        if (!logs) BlockWriter.log((level, at, was, now, held, cause) -> List.copyOf(LOGS).forEach(l -> l.changed(level, at, was, now, held, cause)));
        logs = true;
        LOGS.add(log);
        after(t, () -> LOGS.remove(log));
    }

    /** Ticks as a server has them, 50 ms: a test server hurries, and what works beside the ticks would seem that much later than it is. */
    static void paced(GameTestHelper t) {
        long[] next = {System.nanoTime()};
        t.onEachTick(() -> {
            next[0] = Math.clamp(next[0] + 50_000_000, System.nanoTime() - 50_000_000, System.nanoTime() + 50_000_000);
            java.util.concurrent.locks.LockSupport.parkNanos(next[0] - System.nanoTime());
        });
    }

    /** As {@link #log}. */
    static void watch(GameTestHelper t, BiConsumer<ServerLevel, List<BlockPos>> told) {
        if (!watches) BlockWriter.watch((level, places) -> List.copyOf(WATCHERS).forEach(w -> w.accept(level, places)));
        watches = true;
        WATCHERS.add(told);
        after(t, () -> WATCHERS.remove(told));
    }

    /** By chunk of the tests' one world, how many tests hold it: places of two may share some, and the game counts none. */
    private static final Map<Long, Integer> HELD = new HashMap<>();

    /** Keeps the chunks of a square loaded and ticking until the test is over. */
    static void hold(GameTestHelper t, int x0, int z0, int x1, int z1) {
        force(t.getLevel(), x0, z0, x1, z1, true);
        after(t, () -> force(t.getLevel(), x0, z0, x1, z1, false));
    }

    private static void force(ServerLevel level, int x0, int z0, int x1, int z1, boolean on) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int holds = HELD.merge(ChunkPos.asLong(x, z), on ? 1 : -1, Integer::sum);
            if (holds == (on ? 1 : 0)) level.setChunkForced(x, z, on);
        }
    }

    /** Somebody the server takes for a player, in the middle of the test; what our running events tell him is written down in words. He leaves with the test. */
    static ServerPlayer listener(GameTestHelper t, String name, List<String> heard) {
        ServerPlayer p = listener(t, name, packet -> {
            if (packet instanceof ClientboundCustomPayloadPacket own) {
                String said = EventsCheck.says(own.payload());
                if (!said.isEmpty()) heard.add(said);
            }
        });
        heard.clear();
        return p;
    }

    /** The same with every packet he is sent. */
    static ServerPlayer listener(GameTestHelper t, String name, Consumer<Object> hears) {
        ServerLevel l = t.getLevel();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer p = new ServerPlayer(l.getServer(), l, cookie.gameProfile(), cookie.clientInformation());
        Connection line = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext c, Object packet, ChannelPromise done) {
                hears.accept(packet);
                ReferenceCountUtil.release(packet);
                done.setSuccess();
            }
        }, line);
        NetworkRegistry.configureMockConnection(line);
        l.getServer().getPlayerList().placeNewPlayer(line, p, cookie);
        p.setGameMode(GameType.SPECTATOR);
        BlockPos at = t.absolutePos(new BlockPos(2, 2, 2));
        p.teleportTo(at.getX(), at.getY(), at.getZ());
        after(t, () -> l.getServer().getPlayerList().remove(p));
        return p;
    }

    /** Without Sable a test of craft has nothing to look at: it passes, and the log says that it saw nothing. */
    static boolean noCraft(GameTestHelper t) {
        if (ModList.get().isLoaded("sable")) return false;
        Base.LOG.warn("PASSED OVER, not run: {} needs Sable (-PwithSable)", t.testInfo.getTestName());
        t.succeed();
        return true;
    }
}
