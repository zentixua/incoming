package ua.zentix.incoming.rig;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.socket.nio.NioSocketChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.UnconfiguredPipelineHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerConnectionListener;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.defense.SamBlockEntity;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModItems;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

/**
 * The server side of tools/server_bench.py, off without {@code -Dincoming.bench=true}: what a scene is made of. {@code /bench player} puts in somebody the server takes for a player: his
 * line is a real one, over the loopback, encoded and compressed on the network's own threads, and he answers what a client answers; what he is sent is read and thrown away. So the
 * server is measured alone, without clients beside it that eat its cores. Cities are written by {@code /line city} ({@link LineProbe}).
 */
@Mod(Incoming.MOD_ID)
public final class BenchProbe {
    /** Of {@code /line city}: its streets' level. */
    private static final int GROUND = 60;
    private static final int KEEP = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** What is still to be done, one a tick. */
    private final Queue<Runnable> later = new ArrayDeque<>();
    private ServerSocket sink;

    public BenchProbe() {
        if (!Boolean.getBoolean("incoming.bench")) return;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            Runnable next = later.poll();
            if (next != null) next.run();
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("bench").requires(s -> s.hasPermission(2))
                .then(Commands.literal("player").then(Commands.argument("name", StringArgumentType.word()).then(Commands.argument("at", BlockPosArgument.blockPos()).executes(c -> done(c, () ->
                        join(c.getSource().getLevel(), StringArgumentType.getString(c, "name"), BlockPosArgument.getBlockPos(c, "at")))))))
                .then(Commands.literal("sam").then(column().executes(c -> done(c, () -> sam(c.getSource().getLevel(), at(c))))))
                .then(Commands.literal("tower").then(column().executes(c -> done(c, () -> tower(c.getSource().getLevel(), at(c))))))
                .then(Commands.literal("tnt").then(column().then(number("blocks").executes(c -> done(c, () -> tnt(c.getSource().getLevel(), at(c), IntegerArgumentType.getInteger(c, "blocks")))))))
                .then(Commands.literal("fell").then(column().then(number("chunks").executes(c -> done(c, () -> houses(c.getSource().getLevel(), at(c), IntegerArgumentType.getInteger(c, "chunks"), BenchProbe::fell))))))
                .then(Commands.literal("burn").then(column().then(number("chunks").executes(c -> done(c, () -> houses(c.getSource().getLevel(), at(c), IntegerArgumentType.getInteger(c, "chunks"), BenchProbe::burn))))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> column() {
        return Commands.argument("at", ColumnPosArgument.columnPos());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> number(String name) {
        return Commands.argument(name, IntegerArgumentType.integer(1));
    }

    private static BlockPos at(CommandContext<CommandSourceStack> c) {
        var p = ColumnPosArgument.getColumnPos(c, "at");
        return new BlockPos(p.x(), GROUND, p.z());
    }

    private static int done(CommandContext<CommandSourceStack> c, Runnable what) {
        what.run();
        c.getSource().sendSuccess(() -> Component.literal("done"), false);
        return 1;
    }

    // --- players

    private void join(ServerLevel level, String name, BlockPos at) {
        MinecraftServer server = level.getServer();
        Connection line = new Connection(PacketFlow.SERVERBOUND);
        Channel channel = new Bootstrap().group(ServerConnectionListener.SERVER_EVENT_GROUP.get()).channel(NioSocketChannel.class).handler(new ChannelInitializer<>() {
            @Override
            protected void initChannel(Channel ch) {
                Connection.configureSerialization(ch.pipeline(), PacketFlow.SERVERBOUND, false, null);
                // the greeting and the login are behind him
                ch.pipeline().replace("decoder", "inbound_config", new UnconfiguredPipelineHandler.Inbound());
                line.configurePacketHandler(ch.pipeline());
                ch.pipeline().addBefore("packet_handler", "bench_client", new Client());
            }
        }).connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port())).syncUninterruptibly().channel();
        // the channel is registered, but the connection learns of it on the network's thread
        channel.eventLoop().submit(() -> {}).syncUninterruptibly();
        NetworkRegistry.configureMockConnection(line);
        line.setupCompression(server.getCompressionThreshold(), false);
        line.setupOutboundProtocol(GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(server.registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE)));
        GameProfile who = new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
        ClientInformation sees = new ClientInformation("en_us", 10, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false);
        ServerPlayer p = new ServerPlayer(server, level, who, sees);
        server.getPlayerList().placeNewPlayer(line, p, new CommonListenerCookie(who, 0, sees, false, net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE));
        p.setGameMode(GameType.CREATIVE);
        p.teleportTo(level, at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        server.getConnection().getConnections().add(line);
    }

    private int port() {
        if (sink != null) return sink.getLocalPort();
        try {
            sink = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Thread.ofPlatform().daemon().name("Bench sink").start(() -> {
            while (true) try {
                Socket s = sink.accept();
                Thread.ofPlatform().daemon().name("Bench sink").start(() -> swallow(s));
            } catch (IOException e) {
                return;
            }
        });
        return sink.getLocalPort();
    }

    private static void swallow(Socket s) {
        byte[] into = new byte[1 << 18];
        try (InputStream in = s.getInputStream()) {
            while (in.read(into) >= 0) { /* thrown away */ }
        } catch (IOException e) {
            // the server has let him go
        }
    }

    /** What a client says back at once: he is alive, his line is empty, he has the chunks. */
    private static final class Client extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            super.write(ctx, msg, promise);
            List<Packet<?>> answers = switch (msg) {
                case ClientboundKeepAlivePacket k -> List.of(new ServerboundKeepAlivePacket(k.getId()));
                case ClientboundPingPacket k -> List.of(new ServerboundPongPacket(k.getId()));
                case ClientboundChunkBatchFinishedPacket k -> List.of(new ServerboundChunkBatchReceivedPacket(20));
                // without his own word of where he stands the ground stays loaded where he entered the world
                case ClientboundPlayerPositionPacket k when k.getRelativeArguments().isEmpty() ->
                        List.of(new ServerboundAcceptTeleportationPacket(k.getId()), new ServerboundMovePlayerPacket.PosRot(k.getX(), k.getY(), k.getZ(), k.getYRot(), k.getXRot(), false));
                case ClientboundCustomPayloadPacket c when c.payload() instanceof S2C.ChunksSent s -> List.of(new ServerboundCustomPayloadPacket(new C2S.ChunksReceived(s.id())));
                default -> List.of();
            };
            if (!answers.isEmpty()) ctx.channel().eventLoop().execute(() -> answers.forEach(ctx::fireChannelRead));
        }
    }

    // --- what is struck, and what strikes back

    /** Nobody's friend, on the highest block, full. */
    private static void sam(ServerLevel level, BlockPos column) {
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        level.setBlockAndUpdate(at, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(Incoming.id("sam")).defaultBlockState());
        SamBlockEntity sam = (SamBlockEntity) level.getBlockEntity(at);
        sam.setOwner(UUIDUtil.createOfflinePlayerUUID("Alpha"));
        for (int i = 0; i < SamBlockEntity.SLOTS; i++) sam.load(new ItemStack(ModItems.INTERCEPTOR.get(), 16));
    }

    /** Thirty storeys of concrete and glass, 19 by 19, on ground cleared for it. */
    private static void tower(ServerLevel level, BlockPos o) {
        int r = 9, storeys = 30;
        for (int x = -r - 6; x <= r + 6; x++) for (int z = -r - 6; z <= r + 6; z++) for (int y = 1; y <= 90; y++) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), KEEP);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            boolean out = Math.abs(x) == r || Math.abs(z) == r, post = (x + r) % 6 == 0 && (z + r) % 6 == 0, across = (x + r) % 6 == 0 && z != 0;
            for (int s = 0; s < storeys; s++) {
                for (int y = 1; y <= 3; y++)
                    if (out || post || across) level.setBlock(o.offset(x, 4 * s + y, z), (out && !post && y == 2 ? Blocks.GLASS : Blocks.GRAY_CONCRETE).defaultBlockState(), KEEP);
                level.setBlock(o.offset(x, 4 * s + 4, z), Blocks.SMOOTH_STONE.defaultBlockState(), KEEP);
            }
        }
    }

    /** A heap on the ground floor, lit; more than a thousand fill the tower's lower rooms and the ground cleared round it, layer by layer: many heaps, one lighting the next. */
    private static void tnt(ServerLevel level, BlockPos o, int blocks) {
        if (blocks <= 1000) for (int i = 0; i < blocks; i++) level.setBlock(o.offset(i % 13 - 6, 1 + i / 169, i / 13 % 13 - 6), Blocks.TNT.defaultBlockState(), KEEP);
        else for (int y = 1, left = blocks; left > 0 && y <= 90; y++) for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15 && left > 0; z++) {
            BlockPos p = o.offset(x, y, z);
            if (!level.getBlockState(p).isAir()) continue;
            level.setBlock(p, Blocks.TNT.defaultBlockState(), KEEP);
            left--;
        }
        PrimedTnt lit = new PrimedTnt(level, o.getX() + .5, o.getY() + 1, o.getZ() + .5, null);
        lit.setFuse(1);
        level.addFreshEntity(lit);
    }

    private interface House {
        void at(ServerLevel level, BlockPos corner);
    }

    /** Every second house of the city within so many chunks, one a tick. */
    private void houses(ServerLevel level, BlockPos middle, int radius, House what) {
        ChunkPos c = new ChunkPos(middle);
        for (int x = c.x - radius; x <= c.x + radius; x++) for (int z = c.z - radius; z <= c.z + radius; z++) {
            if (Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 || (x + z & 1) != 0) continue;
            BlockPos corner = new BlockPos(x << 4, GROUND, z << 4);
            later.add(() -> what.at(level, corner));
        }
    }

    /** Its ground floor blown out along one side. */
    private static void fell(ServerLevel level, BlockPos corner) {
        for (int z = 2; z < 15; z += 5) level.explode(null, corner.getX() + 3.5, GROUND + 1.5, corner.getZ() + z + .5, 10, Level.ExplosionInteraction.TNT);
    }

    /** A dozen flames on its lower floors. */
    private static void burn(ServerLevel level, BlockPos corner) {
        for (int i = 0; i < 12; i++) {
            BlockPos p = corner.offset(3 + i * 5 % 11, 1 + 4 * (i % 3), 3 + i * 7 % 11);
            if (level.getBlockState(p).isAir()) level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
        }
    }
}
