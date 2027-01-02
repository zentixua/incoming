package ua.zentix.incoming.scenario;

import dev.vox.lss.api.LSSApi;
import dev.vox.lss.api.VoxelColumnData;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.fml.ModList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.VoxyIngest;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A player of tools/line.py: {@link SoakPlayer} whose client says it has Voxy and Sodium and takes the far chunks as Voxy would, for a machine whose card cannot run it
 * (OpenGL 4.6). What is measured is the line: the sections are read and counted, their queue is always short. The probe's pings are answered on the network thread, so
 * that their time is the line's and not the frame's.
 */
final class LinePlayer {
    private static final AtomicInteger SECTIONS = new AtomicInteger();

    /** This one has LOD Server Support alone (tools/line.py --plain). */
    private static final boolean PLAIN = Minecraft.getInstance().getUser().getName().equals(System.getProperty("incoming.line.plain"));

    LinePlayer() {
        if (!PLAIN) try {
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
        if (!PLAIN && ModList.get().isLoaded("lss")) LssColumns.subscribe();
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Line picture");
            t.setDaemon(true);
            return t;
        }).scheduleWithFixedDelay(LinePlayer::write, 1000, 100, TimeUnit.MILLISECONDS);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> e.getConnection().channel().pipeline().addBefore("packet_handler", "line_pong", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                if (msg instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof S2C.RuinAhead r && r.far()) ROWS.add(System.currentTimeMillis() + " " + r.x() + " " + r.z() + " ahead");
                if (msg instanceof ClientboundPingPacket p) ctx.channel().writeAndFlush(new ServerboundPongPacket(p.getId()));
                else super.channelRead(ctx, msg);
            }
        }));
        NeoForge.EVENT_BUS.addListener(LinePlayer::arrived);
        NeoForge.EVENT_BUS.addListener(this::told);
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
        if (world instanceof Level) SENT.add(ChunkPos.asLong(x, z));
        int[] tops = PICTURE.computeIfAbsent(ChunkPos.asLong(x, z), c -> new int[24]);
        int top = 0, grass = 0;
        if (!blocks.hasOnlyAir()) for (int h = 15; h >= 0 && top == 0; h--) for (int i = 0; i < 256; i++) if (!blocks.getBlockState(i & 15, h, i >> 4).isAir()) {
            top = h + 1;
            break;
        }
        for (int i = 0; i < 256 && top > 0; i++) {
            int h = top - 1;
            while (h >= 0 && blocks.getBlockState(i & 15, h, i >> 4).isAir()) h--;
            if (h >= 0 && blocks.getBlockState(i & 15, h, i >> 4).is(Blocks.GRASS_BLOCK)) grass++;
        }
        if (y + 4 >= 0 && y + 4 < tops.length) tops[y + 4] = grass << 8 | top;
        CHANGED.put(ChunkPos.asLong(x, z), System.currentTimeMillis());
        return true;
    }

    /** LOD Server Support writes its columns into Voxy itself: into the picture that stands for it. Loaded only beside LSS. */
    private static final class LssColumns {
        static void subscribe() {
            LSSApi.registerColumnConsumer((level, dimension, x, z, data) -> {
                int[] tops = PICTURE.computeIfAbsent(ChunkPos.asLong(x, z), c -> new int[24]);
                // what it does not send is air
                boolean[] sent = new boolean[tops.length];
                for (VoxelColumnData.SectionData s : data.sections()) {
                    if (s.section() == null || s.sectionY() + 4 < 0 || s.sectionY() + 4 >= tops.length) continue;
                    sent[s.sectionY() + 4] = true;
                    ingest(data, s.section(), x, s.sectionY(), z, null, null);
                }
                for (int i = 0; i < tops.length; i++) if (!sent[i]) tops[i] = 0;
                CHANGED.put(ChunkPos.asLong(x, z), System.currentTimeMillis());
            });
        }
    }

    /** The far picture by chunk: in each section how high its topmost block stands, 0 for air, and over it, from bit 8, how many of its columns are topped with living grass. As Voxy it takes what the client gets from the world and what the mod hands it, the last word wins. */
    private static final Map<Long, int[]> PICTURE = new ConcurrentHashMap<>();
    /** Chunks the mod handed over. */
    private static final Set<Long> SENT = ConcurrentHashMap.newKeySet();
    /** How high each chunk stood when first seen. */
    private static final Map<Long, Integer> FIRST = new ConcurrentHashMap<>();

    private static int top(int[] sections) {
        for (int i = sections.length - 1; i >= 0; i--) if (sections[i] > 0) return (i - 4) * 16 + (sections[i] & 255);
        return Integer.MIN_VALUE;
    }

    private static int grass(int[] sections) {
        for (int i = sections.length - 1; i >= 0; i--) if (sections[i] > 0) return sections[i] >> 8;
        return 0;
    }

    private static void arrived(ChunkEvent.Load e) {
        if (!(e.getChunk() instanceof LevelChunk chunk) || !chunk.getLevel().isClientSide) return;
        for (int i = 0; i < chunk.getSectionsCount(); i++) ingest(chunk, chunk.getSection(i), chunk.getPos().x, chunk.getMinSection() + i, chunk.getPos().z, null, null);
        FIRST.putIfAbsent(chunk.getPos().toLong(), top(PICTURE.get(chunk.getPos().toLong())));
    }

    /** Chunks told of and when, and what becomes of them as {@code picture.txt}: a row {@code time x z top grass} whenever the top of a chunk or its grass is another, {@code time x z ahead} for a far chunk sent
     * before its wave. A chunk comes section by section, so it is looked at once it
     * has rested. On a thread of its own: where cores are few the game's stands still for a minute while the line goes on. */
    private static final Map<Long, Long> CHANGED = new ConcurrentHashMap<>();
    private static final Queue<String> ROWS = new ConcurrentLinkedQueue<>();
    private static final Map<Long, Integer> TOLD = new HashMap<>();

    private static void write() {
        long now = System.currentTimeMillis();
        CHANGED.forEach((c, at) -> {
            if (now - at < 50 || !CHANGED.remove(c, at)) return;
            int top = top(PICTURE.get(c)), grass = grass(PICTURE.get(c));
            Integer was = TOLD.put(c, top << 9 | grass);
            if (was == null || was != (top << 9 | grass)) ROWS.add(at + " " + ChunkPos.getX(c) + " " + ChunkPos.getZ(c) + " " + top + " " + grass);
        });
        if (ROWS.isEmpty()) return;
        List<String> rows = new ArrayList<>();
        for (String r; (r = ROWS.poll()) != null; ) rows.add(r);
        try {
            Files.write(Path.of("picture.txt"), rows, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private int ticks;

    /** Of the houses the client has seen (13 blocks and more over the ground), how many stand in the far picture as they were, of those within 1200 blocks of the burst (tools/line.py bursts at multiples of 16384). */
    private void told(ClientTickEvent.Post e) {
        if (++ticks % 100 != 0 || Minecraft.getInstance().level == null) return;
        int seen = 0, whole = 0;
        for (var c : FIRST.entrySet()) {
            int x = ChunkPos.getX(c.getKey()) * 16, z = ChunkPos.getZ(c.getKey()) * 16;
            if (c.getValue() < 73 || x < 8192 || Math.hypot(Math.floorMod(x + 8192, 16384) - 8192, z) > 1200) continue;
            seen++;
            if (top(PICTURE.get(c.getKey())) >= c.getValue()) whole++;
        }
        Incoming.LOG.info("LINE far picture: houses seen {}, still whole {}", seen, whole);
        if (!TerrainTiles.farTerrain()) return;
        // the houses of the struck city on the map, whatever told it of them: how many chunks within 400 blocks of the burst are known, and how many stand high
        int known = 0, high = 0, middle = Math.floorDiv(Minecraft.getInstance().player.getBlockX() + 8192, 16384) * 1024;
        for (int cx = middle - 25; cx < middle + 25; cx++) for (int cz = -25; cz < 25; cz++) {
            if (Math.hypot(cx - middle, cz) > 25) continue;
            int top = Integer.MIN_VALUE;
            for (int i = 0; i < 256; i += 5) top = Math.max(top, TerrainTiles.height(cx << 4 | i & 15, cz << 4 | i >> 4).orElse(Integer.MIN_VALUE));
            if (top == Integer.MIN_VALUE) continue;
            known++;
            if (top >= 73) high++;
        }
        Incoming.LOG.info("LINE city on the map{}: chunks known {}, houses standing {}", PLAIN ? " without Voxy" : "", known, high);
        // the targeting map over the chunks the mod sent: its highest column of each against the far picture's
        int far = 0, over = 0;
        for (long c : SENT) {
            int x = ChunkPos.getX(c), z = ChunkPos.getZ(c), top = Integer.MIN_VALUE;
            if (Minecraft.getInstance().level.getChunkSource().hasChunk(x, z)) continue;
            for (int i = 0; i < 256; i++) top = Math.max(top, TerrainTiles.height(x << 4 | i & 15, z << 4 | i >> 4).orElse(Integer.MIN_VALUE));
            if (top == Integer.MIN_VALUE) continue;
            far++;
            if (top > top(PICTURE.get(c)) + 1) over++;
        }
        Incoming.LOG.info("LINE map: far chunks changed by the strike {}, higher on the map than in the far picture {}", far, over);
    }
}
