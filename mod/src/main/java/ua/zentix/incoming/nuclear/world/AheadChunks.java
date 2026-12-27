package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * While the missile flies, the chunks a player holds go to them a second time as the wave will leave them, a few a tick: the client
 * builds their picture at leisure and only shows it when the wave comes ({@code client/RuinsAhead}). Nothing depends on it: a chunk not
 * sent, or changed since, is drawn as it always was. Server thread; the copies are finished in the background.
 */
final class AheadChunks {
    private final int strike;

    AheadChunks(int strike) {
        this.strike = strike;
    }

    private static final int PER_TICK = 6, REFRESH = 20;

    private record Built(UUID player, S2C.RuinAhead packet) {}

    private final Map<UUID, LongOpenHashSet> sent = new HashMap<>();
    private final Map<UUID, LongArrayList> todo = new HashMap<>();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    private long next;

    void tick(ServerLevel level, Long2ObjectMap<RuinPlan> plans, long now) {
        for (Built b; (b = built.poll()) != null; ) {
            if (level.getServer().getPlayerList().getPlayer(b.player) instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, b.packet);
        }
        if (now >= next) {
            next = now + REFRESH;
            for (ServerPlayer p : level.players()) find(p, plans);
        }
        for (ServerPlayer p : level.players()) {
            LongArrayList queue = todo.get(p.getUUID());
            for (int i = 0; i < PER_TICK && queue != null && !queue.isEmpty(); i++) send(level, p, queue.popLong(), plans);
        }
    }

    /** Chunks the player holds whose ruins are planned and that would go whole; the nearest are taken first. */
    private void find(ServerPlayer p, Long2ObjectMap<RuinPlan> plans) {
        LongOpenHashSet had = sent.computeIfAbsent(p.getUUID(), u -> new LongOpenHashSet());
        List<ChunkPos> found = new ArrayList<>();
        p.getChunkTrackingView().forEach(c -> {
            RuinPlan plan = had.contains(c.toLong()) ? null : plans.get(c.toLong());
            if (plan != null && ChunkDelivery.whole(plan.changedBlocks())) found.add(c);
        });
        found.sort((a, b) -> Integer.compare(b.distanceSquared(p.chunkPosition()), a.distanceSquared(p.chunkPosition())));
        LongArrayList queue = new LongArrayList(found.size());
        for (ChunkPos c : found) queue.add(c.toLong());
        todo.put(p.getUUID(), queue);
    }

    private void send(ServerLevel level, ServerPlayer p, long key, Long2ObjectMap<RuinPlan> plans) {
        RuinPlan plan = plans.get(key);
        LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
        if (plan == null || chunk == null || !sent.get(p.getUUID()).add(key)) return;
        LevelChunkSection[] live = chunk.getSections(), copy = new LevelChunkSection[live.length];
        for (int i = 0; i < live.length; i++) copy[i] = RuinPlan.copyOf(live[i]);
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        boolean sky = level.dimensionType().hasSkyLight();
        var dimension = level.dimension().location();
        UUID to = p.getUUID();
        Util.backgroundExecutor().execute(() -> {
            // the biomes of the copy are the live chunk's own: only the blocks are changed
            if (plan.blocksToCopy(copy) < 0) return;
            ProtoChunk ruined = new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, copy, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), chunk.getHeightAccessorForGeneration(), biomes, null);
            built.add(new Built(to, new S2C.RuinAhead(strike, dimension, chunk.getPos().x, chunk.getPos().z, LodSections.ofCopy(ruined, sky))));
        });
    }
}
