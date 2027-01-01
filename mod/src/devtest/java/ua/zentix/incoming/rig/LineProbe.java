package ua.zentix.incoming.rig;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.ChannelPromise;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.world.CityTops;
import ua.zentix.incoming.util.RegionFiles;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The server side of tools/line.py, off without {@code -Dincoming.line=true}: what goes to each player, a row a second in {@code line-<name>.jsonl} of
 * the server's folder: bytes on the wire (framed, compressed) by packet, the largest one, what waits in the connection, and how long a game packet sent now waits behind the rest
 * (a ping four times a second, answered on the client's network thread by {@code LinePlayer}). {@code /line city <x> <z> <chunks>} writes a dense city into the
 * region files, where nobody has been; {@code /line tops <x> <z> <chunks> <file>} tells how high it stands now ({@link CityTops}), {@code /line settled} whether all ruins are written.
 */
@Mod(Incoming.MOD_ID)
public final class LineProbe {
    private static final int GROUND = 60, PING = 0x1e000000;

    public LineProbe() {
        if (!Boolean.getBoolean("incoming.line")) return;
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            Channel channel = p.connection.getConnection().channel();
            Line line = new Line(p.getGameProfile().getName(), channel);
            channel.eventLoop().execute(() -> {
                channel.pipeline().addFirst("line_wire", line.wire());
                channel.pipeline().addBefore("packet_handler", "line_packets", line.packets());
                line.start();
            });
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("line").requires(s -> s.hasPermission(2))
                .then(Commands.literal("city").then(Commands.argument("at", ColumnPosArgument.columnPos()).then(Commands.argument("chunks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 256)).executes(ctx -> {
                    city(ctx.getSource().getLevel(), ColumnPosArgument.getColumnPos(ctx, "at").toChunkPos(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "chunks"));
                    ctx.getSource().sendSuccess(() -> Component.literal("city written"), false);
                    return 1;
                })))).then(Commands.literal("tops").then(Commands.argument("at", ColumnPosArgument.columnPos()).then(Commands.argument("chunks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 256)).then(Commands.argument("file", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx -> {
                    CityTops.write(ctx.getSource().getLevel(), ColumnPosArgument.getColumnPos(ctx, "at").toChunkPos(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "chunks"), Path.of(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "file")));
                    return 1;
                }))))).then(Commands.literal("settled").executes(ctx -> {
                    boolean settled = CityTops.settled(ctx.getSource().getLevel());
                    ctx.getSource().sendSuccess(() -> Component.literal("settled=" + settled), false);
                    return 1;
                }))));
    }

    /** One player's connection. Everything here is its event loop's. */
    private static final class Line {
        private final String name;
        private final Channel channel;
        private final Path file;
        private final Map<String, long[]> kinds = new TreeMap<>();
        private final long[] pinged = new long[1 << 12];
        private String now = "?";
        private long bytes, writes, largest, waiting, slowest, kept, keepAliveAt;
        private int ping, answered;
        private String largestKind = "";

        Line(String name, Channel channel) {
            this.name = name;
            this.channel = channel;
            this.file = Path.of("line-" + name + ".jsonl");
        }

        void start() {
            var beat = channel.eventLoop().scheduleAtFixedRate(this::beat, 50, 50, TimeUnit.MILLISECONDS);
            var row = channel.eventLoop().scheduleAtFixedRate(this::row, 1, 1, TimeUnit.SECONDS);
            channel.closeFuture().addListener(f -> {
                beat.cancel(false);
                row.cancel(false);
                write(String.format(Locale.ROOT, "{\"t\":%d,\"closed\":true}", System.currentTimeMillis()));
            });
        }

        private int beats;

        private void beat() {
            ChannelOutboundBuffer out = channel.unsafe().outboundBuffer();
            if (out != null) waiting = Math.max(waiting, out.totalPendingWriteBytes());
            if (++beats % 5 != 0) return;
            pinged[ping & pinged.length - 1] = System.nanoTime();
            now = "ping";
            channel.pipeline().context("line_packets").writeAndFlush(new ClientboundPingPacket(PING | ping++));
        }

        private void row() {
            // the oldest ping still under way counts with its age: a line that answers nothing is not a fast one
            long oldest = answered < ping ? System.nanoTime() - pinged[answered & pinged.length - 1] : 0;
            long alive = keepAliveAt == 0 ? kept : Math.max(kept, System.nanoTime() - keepAliveAt);
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "{\"t\":%d,\"bytes\":%d,\"packets\":%d,\"largest\":%d,\"largestKind\":\"%s\",\"queue\":%d,\"wait\":%d,\"keep\":%d,\"kinds\":{",
                    System.currentTimeMillis(), bytes, writes, largest, largestKind, waiting, Math.max(slowest, oldest) / 1_000_000, alive / 1_000_000));
            kinds.forEach((k, v) -> b.append(b.charAt(b.length() - 1) == '{' ? "" : ",").append('"').append(k).append("\":[").append(v[0]).append(',').append(v[1]).append(']'));
            write(b.append("}}").toString());
            kinds.clear();
            bytes = writes = largest = waiting = slowest = kept = 0;
            largestKind = "";
        }

        private void write(String line) {
            try {
                Files.writeString(file, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        /** At the wire: a packet is framed and compressed within its own write, so the last one named is whose bytes these are. */
        ChannelDuplexHandler wire() {
            return new ChannelDuplexHandler() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ByteBuf b) {
                        int n = b.readableBytes();
                        bytes += n;
                        writes++;
                        long[] k = kinds.computeIfAbsent(now, x -> new long[2]);
                        k[0]++;
                        k[1] += n;
                        if (n > largest) {
                            largest = n;
                            largestKind = now;
                        }
                    }
                    super.write(ctx, msg, promise);
                }
            };
        }

        ChannelDuplexHandler packets() {
            return new ChannelDuplexHandler() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ClientboundKeepAlivePacket) keepAliveAt = System.nanoTime();
                    now = msg instanceof ClientboundCustomPayloadPacket c ? c.payload().type().id().toString() : msg instanceof Packet<?> p ? p.type().id().getPath() : msg.getClass().getSimpleName();
                    super.write(ctx, msg, promise);
                }

                @Override
                public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                    if (msg instanceof ServerboundPongPacket p && (p.getId() & 0xff000000) == PING) {
                        int n = p.getId() & 0xffffff;
                        slowest = Math.max(slowest, System.nanoTime() - pinged[n & pinged.length - 1]);
                        answered = n + 1;
                        return;
                    }
                    if (msg instanceof ServerboundKeepAlivePacket) {
                        kept = Math.max(kept, System.nanoTime() - keepAliveAt);
                        keepAliveAt = 0;
                    }
                    super.channelRead(ctx, msg);
                }
            };
        }
    }

    // --- the city

    private static void city(ServerLevel level, ChunkPos at, int radius) {
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<CompletableFuture<?>> all = new ArrayList<>();
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
                ChunkPos pos = new ChunkPos(at.x + x, at.z + z);
                all.add(CompletableFuture.supplyAsync(() -> ChunkSerializer.write(level, chunk(level, pos)), pool).thenCompose(tag -> RegionFiles.write(level, pos, tag)));
                if (all.size() >= 512) {
                    CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).join();
                    all.clear();
                }
            }
            CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).join();
        }
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof IOWorker io) io.synchronize(true).join();
    }

    /** A house in each chunk but on the streets, every fourth row and column: three to twenty floors with rooms, windows and lamps. */
    private static LevelChunk chunk(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = new LevelChunk(level, pos);
        boolean street = Math.floorMod(pos.x, 4) == 0 || Math.floorMod(pos.z, 4) == 0;
        Random r = new Random(pos.toLong() * 7919);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = level.getMinBuildHeight(); y < GROUND - 3; y++) set(chunk, x, y, z, y == level.getMinBuildHeight() ? Blocks.BEDROCK.defaultBlockState() : r.nextInt(12) == 0 ? ROCK[r.nextInt(ROCK.length)] : Blocks.STONE.defaultBlockState());
            for (int y = GROUND - 3; y < GROUND; y++) set(chunk, x, y, z, Blocks.DIRT.defaultBlockState());
            set(chunk, x, GROUND, z, street ? Blocks.GRAY_CONCRETE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
        }
        if (!street) house(chunk, r);
        Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
        return chunk;
    }

    private static final BlockState[] WALLS = {Blocks.BRICKS.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState()};

    private static final BlockState[] ROCK = {Blocks.ANDESITE.defaultBlockState(), Blocks.DIORITE.defaultBlockState(), Blocks.GRANITE.defaultBlockState(), Blocks.COAL_ORE.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(), Blocks.TUFF.defaultBlockState()};

    /** As uneven as houses people build: what a chunk weighs on the wire is measured here, and a regular one packs to nothing. */
    private static void house(LevelChunk chunk, Random r) {
        int top = GROUND + 4 * (3 + r.nextInt(5) + (r.nextInt(3) == 0 ? r.nextInt(12) : 0));
        BlockState wall = WALLS[r.nextInt(WALLS.length)], floor = r.nextBoolean() ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
        for (int y = GROUND + 1; y <= top; y++) for (int x = 1; x < 15; x++) for (int z = 1; z < 15; z++) {
            boolean ex = x == 1 || x == 14, ez = z == 1 || z == 14;
            int h = (y - GROUND) % 4;
            BlockState s = null;
            if (h == 0) s = ex || ez ? wall : r.nextInt(5) == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : floor;
            else if (ex || ez) s = h != 1 && (ex ? z : x) % 4 >= 2 ? Blocks.GLASS.defaultBlockState() : r.nextInt(4) == 0 ? WALLS[r.nextInt(WALLS.length)] : wall;
            else if (z == 7 && x % 5 != 2 || x == 7 && z % 6 != 2) s = Blocks.WHITE_TERRACOTTA.defaultBlockState();
            else if (h == 3 && x % 6 == 4 && z % 6 == 4) s = Blocks.GLOWSTONE.defaultBlockState();
            else if (h == 1 && r.nextInt(5) == 0) s = switch (r.nextInt(4)) {
                case 0 -> Blocks.BOOKSHELF.defaultBlockState();
                case 1 -> Blocks.CRAFTING_TABLE.defaultBlockState();
                case 2 -> Blocks.WHITE_WOOL.defaultBlockState();
                default -> Blocks.OAK_STAIRS.defaultBlockState();
            };
            if (s != null) set(chunk, x, y, z, s);
        }
    }

    private static void set(LevelChunk chunk, int x, int y, int z, BlockState st) {
        chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, st, false);
    }
}
