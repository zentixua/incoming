package ua.zentix.incoming.scenario;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.client.VoxyIngest;
import ua.zentix.incoming.net.C2S;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A player of tools/line.py: {@link SoakPlayer} whose client says it has Voxy and Sodium and takes the far chunks as Voxy would, for a machine whose card cannot run it
 * (OpenGL 4.6). What is measured is the line: the sections are read and counted, their queue is always short. The probe's pings are answered on the network thread, so
 * that their time is the line's and not the frame's.
 */
final class LinePlayer {
    private static final AtomicInteger SECTIONS = new AtomicInteger();

    LinePlayer() {
        try {
            var lookup = MethodHandles.lookup();
            stand("worldOf", lookup.findStatic(LinePlayer.class, "world", MethodType.methodType(Object.class, Level.class)));
            stand("rawIngest", lookup.findStatic(LinePlayer.class, "ingest", MethodType.methodType(boolean.class, Object.class, LevelChunkSection.class, int.class, int.class, int.class, DataLayer.class, DataLayer.class)));
            stand("instanceOf", MethodHandles.constant(Object.class, SECTIONS));
            stand("ingestService", MethodHandles.identity(Object.class));
            stand("taskCount", MethodHandles.dropArguments(MethodHandles.constant(int.class, 0), 0, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        new SoakPlayer();
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> e.getConnection().channel().pipeline().addBefore("packet_handler", "line_pong", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                if (msg instanceof ClientboundPingPacket p) ctx.channel().writeAndFlush(new ServerboundPongPacket(p.getId()));
                else super.channelRead(ctx, msg);
            }
        }));
        // with Sodium a client gets the ruins of its chunks ahead of the wave as well
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> PacketDistributor.sendToServer(new C2S.BuildsAhead()));
    }

    private static void stand(String field, Object with) {
        ObfuscationReflectionHelper.setPrivateValue(VoxyIngest.class, null, with, field);
    }

    private static Object world(Level level) {
        return level;
    }

    private static boolean ingest(Object world, LevelChunkSection blocks, int x, int y, int z, DataLayer block, DataLayer sky) {
        SECTIONS.incrementAndGet();
        return true;
    }
}
