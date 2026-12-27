package ua.zentix.incoming.nuclear.world;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.grid.ChunkLights;
import ua.zentix.incoming.grid.PowerGrid;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongFunction;

/**
 * The chunks a player holds go to them a second time as a wave will leave them, before it is there, a few a tick: the client builds their
 * picture at leisure and only shows it when the wave comes ({@code client/RuinsAhead}). While the missile flies the nearest to the player go
 * first; after the burst, foreseen or not, those the wave reaches first. Nothing depends on it: a chunk not sent, or changed since, is drawn as
 * it always was. Server thread; the copies are finished in the background.
 */
public final class AheadChunks {
    /** Chunks a player is sent a tick. */
    private static final int PER_TICK = 6;
    /** Ticks between two looks for newly planned chunks, in flight and after the burst. */
    private static final int REFRESH = 20, REFRESH_BURST = 4;
    /** A chunk whose wave is nearer than this, ticks, is left to the wave: its picture would not be ready. */
    private static final int LATE = 10;
    /** The player's client builds ahead ({@link C2S.BuildsAhead}). */
    private static final AttributeKey<Boolean> BUILDS = AttributeKey.valueOf(Incoming.MOD_ID + ":builds_ahead");

    private record Built(UUID player, S2C.RuinAhead packet) {}

    private final int strike;
    /** By player: the chunks they were sent, with the ruins those had. */
    private final Map<UUID, Long2ObjectOpenHashMap<RuinPlan>> sent = new HashMap<>();
    /** By player: chunks to send, the first at the end. */
    private final Map<UUID, LongArrayList> todo = new HashMap<>();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    private long next;
    private boolean burst;

    /** @param strike its number, -1 for a burst without a flight */
    AheadChunks(int strike) {
        this.strike = strike;
    }

    /** The client reported on world entry that it builds ahead. */
    public static void builds(C2S.BuildsAhead packet, IPayloadContext context) {
        context.connection().channel().attr(BUILDS).set(true);
    }

    private static boolean builds(ServerPlayer p) {
        Channel channel = p.connection.getConnection().channel();
        return channel != null && Boolean.TRUE.equals(channel.attr(BUILDS).get());
    }

    /**
     * @param d     where and how strong; its time only counts after the {@code burst}
     * @param plans a chunk's ruins where they are ready
     */
    void tick(ServerLevel level, Detonation d, boolean burst, LongFunction<RuinPlan> plans, long now) {
        for (Built b; (b = built.poll()) != null; ) {
            if (level.getServer().getPlayerList().getPlayer(b.player) instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, b.packet);
        }
        if (now >= next || burst != this.burst) {
            this.burst = burst;
            next = now + (burst ? REFRESH_BURST : REFRESH);
            for (ServerPlayer p : level.players()) if (builds(p)) find(p, d, plans, now);
        }
        for (ServerPlayer p : level.players()) {
            LongArrayList queue = todo.get(p.getUUID());
            for (int i = 0; i < PER_TICK && queue != null && !queue.isEmpty(); i++) send(level, p, queue.popLong(), d, plans, now);
        }
    }

    /** Chunks the player holds whose ruins are planned and that would go whole. */
    private void find(ServerPlayer p, Detonation d, LongFunction<RuinPlan> plans, long now) {
        Long2ObjectOpenHashMap<RuinPlan> had = sent.computeIfAbsent(p.getUUID(), u -> new Long2ObjectOpenHashMap<>());
        // the client forgets what it no longer holds
        had.keySet().removeIf(c -> !p.getChunkTrackingView().contains(ChunkPos.getX(c), ChunkPos.getZ(c)));
        List<ChunkPos> found = new ArrayList<>();
        p.getChunkTrackingView().forEach(c -> {
            // the chunk itself is still to go: its ruins would come to nobody
            if (burst && ScarQueue.due(d, c) - now <= LATE || p.connection.chunkSender.isPending(c.toLong())) return;
            RuinPlan plan = plans.apply(c.toLong());
            // planned anew: what was sent is no longer what will come
            if (plan != null && plan != had.get(c.toLong()) && ChunkDelivery.whole(plan.changedBlocks())) found.add(c);
        });
        if (burst) found.sort((a, b) -> Long.compare(ScarQueue.due(d, b), ScarQueue.due(d, a)));
        else found.sort((a, b) -> Integer.compare(b.distanceSquared(p.chunkPosition()), a.distanceSquared(p.chunkPosition())));
        LongArrayList queue = new LongArrayList(found.size());
        for (ChunkPos c : found) queue.add(c.toLong());
        todo.put(p.getUUID(), queue);
    }

    private void send(ServerLevel level, ServerPlayer p, long key, Detonation d, LongFunction<RuinPlan> plans, long now) {
        ChunkPos pos = new ChunkPos(key);
        long due = burst ? ScarQueue.due(d, pos) : -1;
        if (burst && due - now <= LATE) return;
        RuinPlan plan = plans.apply(key);
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (plan == null || chunk == null || sent.get(p.getUUID()).put(key, plan) == plan) return;
        Copy copy = Copy.of(level, chunk, plan, dark(level, d, pos, due));
        if (copy == null) return;
        var dimension = level.dimension().location();
        UUID to = p.getUUID();
        int ticks = burst ? (int) (due - now) : -1;
        Util.backgroundExecutor().execute(() -> {
            byte[] sections = copy.ruined();
            if (sections != null) built.add(new Built(to, new S2C.RuinAhead(strike, ticks, dimension, pos.x, pos.z, sections)));
        });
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
            for (int i = 0; i < live.length; i++) copy[i] = RuinPlan.copyOf(live[i]);
            return new Copy(chunk, copy, plan, plan.flashOf(chunk), RuinPlan.lit(chunk), dark, level.dimensionType().hasSkyLight());
        }

        /** The blocks as the wave leaves them; false where the chunk is not what its ruins were planned for. Any thread, once. */
        boolean foresee() {
            if (!plan.foresee(sections, flash, lit)) return false;
            if (dark) ChunkLights.darken(sections, ChunkLights.litLamps(sections));
            return true;
        }

        /** The same with its light, as bytes; the biomes stay the live chunk's own. */
        @Nullable
        private byte[] ruined() {
            if (!foresee()) return null;
            var biomes = chunk.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
            return LodSections.ofCopy(new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                    chunk.getHeightAccessorForGeneration(), biomes, null), sky);
        }
    }
}
