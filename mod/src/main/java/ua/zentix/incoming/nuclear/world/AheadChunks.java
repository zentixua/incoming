package ua.zentix.incoming.nuclear.world;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.grid.ChunkLights;
import ua.zentix.destruction.api.Distances;
import ua.zentix.incoming.grid.PowerGrid;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.ChunkLine;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.work.ChunkDelivery;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongFunction;

/**
 * The chunks a player holds go to them a second time as a wave will leave them, before it is there, a few a tick: the client builds their
 * picture at leisure and only shows it when the wave comes ({@code client/RuinsAhead}). While the missile flies what falls the most to the
 * eye goes first; after the burst, foreseen or not, those the wave reaches first. Nothing depends on it: a chunk not sent, or changed since, is drawn as
 * it always was. Server thread; the copies are finished in the background.
 */
public final class AheadChunks {
    /** Chunks copied a tick. */
    private static final int PER_TICK = 6;
    /** Ticks between two looks for newly planned chunks, in flight and after the burst. */
    private static final int REFRESH = 20, REFRESH_BURST = 4;
    /** A chunk whose wave is nearer than this, ticks, is left to the wave: its picture would not be ready. */
    private static final int LATE = 10;
    /** A client that begins anew more often than this, ticks, gets its chunks again only then: they are taken from the same few a tick as everybody's. */
    static final int ANEW = 200;
    /** Chunks whose burnt land is told a tick, to a player: some dozens of blocks each. */
    private static final int BURNT_PER_TICK = 8;
    /** Of these, while the wave's own work has filled the tick. */
    private static final int PER_TICK_BUSY = 2;
    /** Which beginning the client is at: it starts from nothing each time ({@link C2S.BuildsAhead}); null: it does not build ahead. */
    private static final AttributeKey<Integer> BUILDS = AttributeKey.valueOf(Incoming.MOD_ID + ":builds_ahead");

    /** Every beginning of every client has its number: one counted on the connection would be the same again after a new login. Only ever differs, so it may outlive a world. */
    private static final AtomicInteger BEGINNINGS = new AtomicInteger();

    private record Built(List<UUID> players, S2C.RuinAhead packet, int high) {}

    /** What one client was sent since its {@code start}, which came after another one at tick {@code since} ({@link #FIRST}: the first of this strike). The plans are the server's to keep, not ours. */
    record Sent(int start, long since, Long2ObjectOpenHashMap<WeakReference<RuinPlan>> chunks) {
        static final long FIRST = Long.MIN_VALUE;

        /** The memory for a client that says {@code start} now: a new one where it began anew, but not sooner than {@link #ANEW} after the last time. */
        static Sent of(@Nullable Sent had, int start, long now) {
            if (had == null) return new Sent(start, FIRST, new Long2ObjectOpenHashMap<>());
            if (had.start == start || had.since != FIRST && now - had.since < ANEW) return had;
            return new Sent(start, now, new Long2ObjectOpenHashMap<>());
        }

        boolean has(long chunk, RuinPlan plan) {
            WeakReference<RuinPlan> had = chunks.get(chunk);
            return had != null && had.get() == plan;
        }
    }

    private final int strike;
    private final AheadRest rest;
    /** By player: the chunks they were sent, with the ruins those had. */
    private final Map<UUID, Sent> sent = new HashMap<>();
    /** By player: chunks to send, the first at the end. */
    private final Map<UUID, LongArrayList> todo = new HashMap<>();
    /** The same of the land the flash will burn ({@link S2C.BurnAhead}): it is told in flight only, and before the ruins of the same chunk. */
    private final Map<UUID, Sent> burntSent = new HashMap<>();
    private final Map<UUID, LongArrayList> burntTodo = new HashMap<>();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    /** Sent to a player who then left them behind: Voxy may keep their ruins there. */
    private final LongOpenHashSet left = new LongOpenHashSet();
    private long next;
    private boolean burst;

    /** @param strike its number, {@link S2C.RuinAhead#sudden} for a burst without a flight */
    AheadChunks(int strike) {
        this(strike, new AheadRest());
    }

    AheadChunks(int strike, AheadRest rest) {
        this.strike = strike;
        this.rest = rest;
    }

    /** The client reported that it builds ahead, from nothing: it entered the world, another dimension, or made its renderer anew. */
    public static void builds(C2S.BuildsAhead packet, IPayloadContext context) {
        begins(context.connection().channel());
    }

    static void begins(Channel channel) {
        channel.attr(BUILDS).set(BEGINNINGS.incrementAndGet());
    }

    @Nullable
    static Integer builds(ServerPlayer p) {
        return beginning(p.connection.getConnection().channel());
    }

    @Nullable
    static Integer beginning(@Nullable Channel channel) {
        return channel == null ? null : channel.attr(BUILDS).get();
    }

    /**
     * @param d     where and how strong; its time only counts after the {@code burst}
     * @param when  the tick of the burst, foreseen or past
     * @param plans a chunk's ruins where they are ready
     */
    void tick(ServerLevel level, Detonation d, long when, boolean burst, LongFunction<RuinPlan> plans, long now, WorkClock clock) {
        for (Built b; (b = built.poll()) != null; ) {
            for (UUID to : b.players) if (level.getServer().getPlayerList().getPlayer(to) instanceof ServerPlayer p && p.level() == level) ChunkLine.carry(p, rest.tell(p, b.packet, b.high));
        }
        if (now >= next || burst != this.burst) {
            if (burst && !this.burst) rest.burst();
            this.burst = burst;
            next = now + (burst ? REFRESH_BURST : REFRESH);
            todo.clear();
            burntTodo.clear();
            for (ServerPlayer p : level.players()) {
                if (!burst) burns(p, plans, now);
                find(p, d, plans, now);
            }
        }
        if (!burst) for (var of : burntTodo.entrySet()) {
            if (level.getPlayerByUUID(of.getKey()) instanceof ServerPlayer p) burns(level, p, of.getValue(), d, plans, clock);
        }
        // the players' first ones in turn: the copies cost the tick the same for one player and for many
        int left = PER_TICK;
        for (boolean any = true; any; ) {
            any = false;
            for (Map.Entry<UUID, LongArrayList> of : todo.entrySet()) {
                LongArrayList queue = of.getValue();
                if (left <= 0 || left <= PER_TICK - PER_TICK_BUSY && !clock.canStart()) return;
                if (queue.isEmpty() || !(level.getPlayerByUUID(of.getKey()) instanceof ServerPlayer p) || !ChunkLine.free(p)) continue;
                any = true;
                if (send(level, queue.popLong(), d, when, plans, now)) left--;
            }
        }
    }

    /** Chunks the player holds that the flash will burn, by the plans there are; the nearest at the end. */
    private void burns(ServerPlayer p, LongFunction<RuinPlan> plans, long now) {
        Integer start = builds(p);
        if (start == null) return;
        Sent had = Sent.of(burntSent.get(p.getUUID()), start, now);
        burntSent.put(p.getUUID(), had);
        had.chunks.keySet().removeIf(c -> !holds(p, c));
        List<ChunkPos> found = new ArrayList<>();
        p.getChunkTrackingView().forEach(c -> {
            if (p.connection.chunkSender.isPending(c.toLong())) return;
            RuinPlan plan = plans.apply(c.toLong());
            if (plan != null && plan.layer != null && plan.layer != RuinPlan.EMPTY && !had.has(c.toLong(), plan.layer)) found.add(c);
        });
        found.sort(Comparator.comparingDouble(c -> -FarAhead.away(p, c.toLong())));
        LongArrayList queue = new LongArrayList(found.size());
        for (ChunkPos c : found) queue.add(c.toLong());
        burntTodo.put(p.getUUID(), queue);
    }

    private void burns(ServerLevel level, ServerPlayer p, LongArrayList queue, Detonation d, LongFunction<RuinPlan> plans, WorkClock clock) {
        for (int n = 0; n < BURNT_PER_TICK && !queue.isEmpty() && ChunkLine.free(p) && (n < PER_TICK_BUSY || clock.canStart()); n++) {
            long key = queue.popLong();
            RuinPlan plan = plans.apply(key);
            LevelChunk chunk = plan == null || plan.layer == null ? null : level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk == null || !holds(p, key)) continue;
            burntSent.get(p.getUUID()).chunks.put(key, new WeakReference<>(plan.layer));
            S2C.FlashBurnt land = plan.layer.foreseen(level, chunk, d);
            // protected land will not burn; asked again at the burst, which writes down the answer
            if (land != null && !NuclearClaims.refused(level, d, key, plan.layer.writes(chunk))) ChunkLine.carry(p, new S2C.BurnAhead(strike, level.dimension().location(), land));
        }
    }

    /** Chunks the player holds whose ruins are planned and that would go whole. */
    private void find(ServerPlayer p, Detonation d, LongFunction<RuinPlan> plans, long now) {
        Integer start = builds(p);
        if (start == null) return;
        Sent had = Sent.of(sent.get(p.getUUID()), start, now);
        sent.put(p.getUUID(), had);
        // the client forgets what it no longer holds
        had.chunks.keySet().removeIf(c -> {
            boolean gone = !holds(p, c);
            if (gone) {
                left.add(c);
                rest.left.add(c);
            }
            return gone;
        });
        Sent has = had;
        List<ChunkPos> found = new ArrayList<>();
        int[] still = new int[Distances.CLASSES];
        p.getChunkTrackingView().forEach(c -> {
            // the chunk itself is still to go: its ruins would come to nobody
            if (burst && ScarQueue.due(d, c) - now <= LATE || p.connection.chunkSender.isPending(c.toLong())) return;
            RuinPlan plan = plans.apply(c.toLong());
            // planned anew: what was sent is no longer what will come
            if (plan != null && !has.has(c.toLong(), plan) && ChunkDelivery.whole(plan.changedBlocks())) {
                found.add(c);
                AheadRest.add(still, FarAhead.away(p, c.toLong()), AheadRest.high(plan));
            }
        });
        rest.near(p.getUUID(), still);
        if (burst) found.sort((a, b) -> Long.compare(ScarQueue.due(d, b), ScarQueue.due(d, a)));
        else {
            // a tower far off before a wood close by: the client cuts what comes first the finest
            Map<ChunkPos, Double> angle = new HashMap<>();
            for (ChunkPos c : found) angle.put(c, (1 + plans.apply(c.toLong()).lowered()) / FarAhead.away(p, c.toLong()));
            found.sort(Comparator.comparingDouble(angle::get));
        }
        LongArrayList queue = new LongArrayList(found.size());
        for (ChunkPos c : found) queue.add(c.toLong());
        todo.put(p.getUUID(), queue);
    }

    /** To all who hold the chunk and lack it; whose line is full finds it anew later. False: nothing to copy. */
    private boolean send(ServerLevel level, long key, Detonation d, long when, LongFunction<RuinPlan> plans, long now) {
        ChunkPos pos = new ChunkPos(key);
        long due = burst ? ScarQueue.due(d, pos) : -1;
        RuinPlan plan = burst && due - now <= LATE ? null : plans.apply(key);
        LevelChunk chunk = plan == null ? null : level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) return false;
        List<UUID> to = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            Sent had = sent.get(p.getUUID());
            if (had == null || had.has(key, plan) || !ChunkLine.free(p) || !p.getChunkTrackingView().contains(pos) || p.connection.chunkSender.isPending(key)) continue;
            had.chunks.put(key, new WeakReference<>(plan));
            to.add(p.getUUID());
        }
        Copy copy = to.isEmpty() ? null : Copy.of(level, chunk, plan, dark(level, d, pos, due));
        if (copy == null) return false;
        var dimension = level.dimension().location();
        int ticks = burst ? (int) (due - now) : -1;
        var of = of(strike, d, when);
        int high = AheadRest.high(plan);
        Util.backgroundExecutor().execute(() -> {
            byte[] sections = copy.ruined();
            if (sections != null) built.add(new Built(to, new S2C.RuinAhead(of, ticks, false, dimension, pos.x, pos.z, sections, S2C.RuinAhead.Coming.NONE), high));
        });
        return true;
    }

    /** The strike will not come as planned: of what a player no longer holds the far picture gets the land as it stands. */
    void undo(ServerLevel level) {
        for (var e : sent.entrySet()) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            for (long chunk : e.getValue().chunks.keySet()) if (p == null || p.level() != level || !holds(p, chunk)) left.add(chunk);
        }
        for (long chunk : left) DhUpdates.mark(level, new ChunkPos(chunk), level.getGameTime());
        left.clear();
        sent.clear();
        burntSent.clear();
    }

    private static boolean holds(ServerPlayer p, long chunk) {
        return p.getChunkTrackingView().contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
    }

    static S2C.RuinAhead.Of of(int strike, Detonation d, long when) {
        return new S2C.RuinAhead.Of(strike, d.burst(), Mth.floor(d.groundY()), when);
    }

    /** Whether the lamps of the chunk are out when its ruins come: the strike's blackout runs ahead of its wave. */
    private boolean dark(ServerLevel level, Detonation d, ChunkPos pos, long due) {
        if (burst) return PowerGrid.get(level).dark(pos.x, pos.z, Blackouts.at(level, due));
        return Math.hypot(pos.getMiddleBlockX() - d.burst().x, pos.getMiddleBlockZ() - d.burst().z) <= Blackouts.nukeRadius(d, StrikeRules.live().grid());
    }

    /** What the ruins of one chunk are made from, taken on the server thread. */
    record Copy(LevelChunk chunk, LevelChunkSection[] sections, RuinPlan plan, @Nullable RuinPlan flash, boolean lit, boolean dark, boolean sky) {
        /** Null: lamps of its own supply burn here through the blackout; the chunk waits for its wave. */
        @Nullable
        static Copy of(ServerLevel level, LevelChunk chunk, RuinPlan plan, boolean dark) {
            if (dark && PowerGrid.get(level).keepsLit(chunk.getPos().x, chunk.getPos().z, Blackouts.now(level)) != null) return null;
            LevelChunkSection[] live = chunk.getSections(), copy = new LevelChunkSection[live.length];
            var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
            for (int i = 0; i < live.length; i++) copy[i] = RuinPlan.copyWhole(live[i], biomes);
            return new Copy(chunk, copy, plan, plan.flashOf(chunk), RuinPlan.lit(chunk), dark, level.dimensionType().hasSkyLight());
        }

        /** The blocks as the wave leaves them; false where the chunk is not what its ruins were planned for. Any thread, once. */
        boolean foresee() {
            if (!plan.foresee(sections, flash, lit, biomes(), chunk.getMinSection())) return false;
            if (dark) ChunkLights.darken(sections, ChunkLights.litLamps(sections));
            return true;
        }

        private Registry<Biome> biomes() {
            return chunk.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        }

        /** The same with its light, as bytes. */
        @Nullable
        byte[] ruined() {
            if (!foresee()) return null;
            return LodSections.ofCopy(new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                    chunk.getHeightAccessorForGeneration(), biomes(), null), sky);
        }
    }
}
