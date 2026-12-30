package ua.zentix.incoming.rig;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.SortedArraySet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.StrikeWorld;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * The server side of tools/soak.py, off without {@code -Dincoming.soak=true}: {@code /soak} answers with what the server holds now and how its
 * ticks went since the last {@code /soak}, one line of {@code key=value}; {@code /soak load <x> <z>} brings ground into memory without a stall. Chunks of a checkerboard west of x = -1000 are "claimed": they answer
 * {@link ExplosionEvent.Detonate} as a claim mod does (claims.md).
 */
@Mod(Incoming.MOD_ID)
public final class SoakProbe {
    private static final Field TICKETS = ObfuscationReflectionHelper.findField(DistanceManager.class, "tickets");
    private static final TicketType<ChunkPos> LOAD = TicketType.create("soak", Comparator.comparingLong(ChunkPos::toLong), 600);
    private long[] ticks = new long[1 << 16];
    private int count;
    private long from, playerTicks;
    /** Since the server's start: the mod's entities that came into a world, blocks the claims refused. */
    private final Map<String, Integer> came = new TreeMap<>();
    private final LongAdder sent = new LongAdder();

    public SoakProbe() {
        if (!Boolean.getBoolean("incoming.soak")) return;
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> from = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
            if (count == ticks.length) ticks = Arrays.copyOf(ticks, count * 2);
            ticks[count++] = System.nanoTime() - from;
            playerTicks += e.getServer().getPlayerCount();
        });
        // the head of the pipeline sees what goes to the wire: framed, compressed
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) p.connection.getConnection().channel().pipeline().addFirst("soak", new ChannelOutboundHandlerAdapter() {
                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof ByteBuf b) sent.add(b.readableBytes());
                    super.write(ctx, msg, promise);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            int asked = e.getAffectedBlocks().size();
            e.getAffectedBlocks().removeIf(p -> p.getX() < -1000 && ((p.getX() >> 5) + (p.getZ() >> 5) & 1) == 0);
            if (asked > e.getAffectedBlocks().size()) came.merge("claimed", asked - e.getAffectedBlocks().size(), Integer::sum);
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel) || e.loadedFromDisk()) return;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).toString();
            if (id.startsWith(Incoming.MOD_ID)) came.merge(id.substring(Incoming.MOD_ID.length() + 1), 1, Integer::sum);
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("soak").requires(s -> s.hasPermission(2)).executes(ctx -> {
            String line = sample(ctx.getSource().getServer());
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
            return 1;
        }).then(Commands.literal("areas").executes(ctx -> {
            ServerLevel l = ctx.getSource().getLevel();
            StringBuilder b = new StringBuilder(StrikeWorld.get(l).areas().describe());
            try {
                Field f = ua.zentix.incoming.strike.AreaLoader.class.getDeclaredField("requests");
                f.setAccessible(true);
                for (Object o : ((Map<?, ?>) f.get(StrikeWorld.get(l).areas())).keySet()) {
                    var a = (ua.zentix.incoming.strike.AreaLoader.Area) o;
                    for (int x = -a.distance(); x <= a.distance(); x++) for (int z = -a.distance(); z <= a.distance(); z++) {
                        if (ua.zentix.incoming.util.Terrain.ready(l, a.centre().x + x, a.centre().z + z)) continue;
                        var h = l.getChunkSource().chunkMap.getUpdatingChunkIfPresent(ChunkPos.asLong(a.centre().x + x, a.centre().z + z));
                        b.append(" UNREADY ").append(a.type()).append(' ').append(a.centre().x + x).append(',').append(a.centre().z + z).append(' ')
                                .append(h == null ? "no holder" : "level " + h.getTicketLevel() + " " + h.getLatestStatus() + " persisted " + h.getPersistedStatus() + " refs " + h.getGenerationRefCount());
                    }
                }
                for (String n : new String[]{"timelines", "pending"}) {
                    Field t = StrikeWorld.class.getDeclaredField(n);
                    t.setAccessible(true);
                    for (Object o : (Iterable<?>) t.get(StrikeWorld.get(l))) {
                        b.append(" TIMELINE ").append(o.getClass().getSimpleName());
                        for (Field g : o.getClass().getDeclaredFields()) {
                            if (g.getName().equals("after")) { g.setAccessible(true); b.append(" after=").append(g.get(o)); }
                            if (g.getName().equals("shot")) {
                                g.setAccessible(true);
                                Object shot = g.get(o);
                                for (String q : new String[]{"asked", "answer", "gone", "waited"}) { Field v = shot.getClass().getDeclaredField(q); v.setAccessible(true); b.append(' ').append(q).append('=').append(v.get(shot)); }
                            }
                        }
                    }
                }
                Object falls = Class.forName("ua.zentix.destruction.DestructionMod").getMethod("falls").invoke(null);
                Field all = falls.getClass().getDeclaredField("all");
                all.setAccessible(true);
                for (Object w : (Iterable<?>) all.get(falls)) {
                    b.append(" FALL");
                    for (String q : new String[]{"id", "centre", "ticks", "idle", "late", "opens", "settles", "laid"}) { Field v = w.getClass().getDeclaredField(q); v.setAccessible(true); b.append(' ').append(q).append('=').append(v.get(w)); }
                    var m = w.getClass().getDeclaredMethod("waits");
                    m.setAccessible(true);
                    b.append(' ').append(m.invoke(w));
                }
                b.append(" UNITS ").append(StrikeWorld.get(l).impacts().size());
            } catch (ReflectiveOperationException no) {
                b.append(no);
            }
            String line = b.substring(Math.max(0, b.length() - 3000));
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
            return 1;
        })).then(Commands.literal("load").then(Commands.argument("at", ColumnPosArgument.columnPos()).executes(ctx -> {
            // in the background, for half a minute: the game's own /forceload and /tp wait for the chunk on the server's thread
            ChunkPos at = ColumnPosArgument.getColumnPos(ctx, "at").toChunkPos();
            ctx.getSource().getLevel().getChunkSource().addRegionTicket(LOAD, at, 3, at);
            return 1;
        })))));
    }

    private String sample(MinecraftServer server) {
        long[] t = Arrays.copyOf(ticks, count);
        count = 0;
        long seen = playerTicks;
        playerTicks = 0;
        Arrays.sort(t);
        int n = t.length;
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "ticks=%d avg=%.2f p95=%.2f p99=%.2f worst=%.0f over50=%d", n, n == 0 ? 0 : Arrays.stream(t).sum() / 1e6 / n,
                n == 0 ? 0 : t[(int) (n * .95)] / 1e6, n == 0 ? 0 : t[(int) (n * .99)] / 1e6, n == 0 ? 0 : t[n - 1] / 1e6, Arrays.stream(t).filter(x -> x > 50_000_000).count()));
        int chunks = 0, holders = 0, entities = 0, all = 0;
        boolean idle = true;
        Map<String, Integer> tickets = new TreeMap<>(), types = new TreeMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            chunks += level.getChunkSource().getLoadedChunksCount();
            holders += level.getChunkSource().chunkMap.size();
            for (SortedArraySet<net.minecraft.server.level.Ticket<?>> set : tickets(level)) for (var ticket : set) {
                all++;
                tickets.merge(ticket.getType().toString(), 1, Integer::sum);
            }
            for (Entity e : level.getAllEntities()) {
                entities++;
                types.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().replace("minecraft:", ""), 1, Integer::sum);
            }
            idle &= StrikeWorld.get(level).idle();
        }
        return out + " chunks=" + chunks + " holders=" + holders + " tickets=" + all + " entities=" + entities + " idle=" + idle + " sent=" + sent.sumThenReset() + " playerTicks=" + seen + " ticketTypes=" + packed(tickets) + " types=" + packed(types) + " came=" + packed(came);
    }

    private static String packed(Map<String, Integer> m) {
        return m.toString().replace(" ", "");
    }

    @SuppressWarnings("unchecked")
    private static Iterable<SortedArraySet<net.minecraft.server.level.Ticket<?>>> tickets(ServerLevel level) {
        try {
            Field manager = ObfuscationReflectionHelper.findField(net.minecraft.server.level.ServerChunkCache.class, "distanceManager");
            return ((it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<SortedArraySet<net.minecraft.server.level.Ticket<?>>>) TICKETS.get(manager.get(level.getChunkSource()))).values();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
