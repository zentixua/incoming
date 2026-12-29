package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.WorkClock;
import ua.zentix.destruction.api.Distances;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What {@link AheadChunks} is for the chunks a player holds, for those they do not and a far renderer shows (Voxy): the blocks on the disk, or of
 * the world where it holds the chunk for others or for the strike itself, with the ruins planned for them, sent while the missile flies. How far is decided by what can be seen, not by blocks: what falls the most to
 * the eye goes first, what no eye would notice not at all. Server thread, the copies are made in the background.
 */
final class FarAhead {
    /** Height lost over distance below which nobody sees it: two pixels on a large screen with a little zoom. The client, which knows its screen, cuts less. */
    private static final double SEEN = 1 / 1200.;
    /** Chunks read at once; chosen at a look, the rest wait for a better place among what is planned by then; ticks between looks. */
    private static final int READS = 12, CHOSEN = 256, REFRESH = 20;
    /** Of chunks the world holds, copied a tick, while the tick has room: that part is the server thread's own. */
    private static final int COPIES = 4;
    /** A chunk that loses less height than this looks the same from afar. */
    private static final int LOWERED = 3;
    /** Chunks without a plan looked at a time, about. */
    private static final int SAMPLE = 1000;

    private final int strike;
    private final AheadRest rest;
    private final LongOpenHashSet asked = new LongOpenHashSet();
    private final LongArrayList todo = new LongArrayList();
    private final AtomicInteger reading = new AtomicInteger();
    private DiskShots.Format format;
    private long next;
    /** Of the chunks asked for: heights they lose, and how many. */
    private double askedHigh;
    private int askedPlans;

    FarAhead(int strike, AheadRest rest) {
        this.strike = strike;
        this.rest = rest;
    }

    /** {@code order}: the chunks of the zone as they are planned, from {@code from} on without a plan yet. */
    void tick(ServerLevel level, Detonation d, long when, Long2ObjectMap<RuinPlan> plans, long[] order, int from, long now, WorkClock clock) {
        List<ServerPlayer> eyes = level.players().stream().filter(p -> AheadChunks.builds(p) != null && VoxyLods.shows(p)).toList();
        if (eyes.isEmpty()) return;
        if (now >= next && todo.isEmpty()) {
            next = now + REFRESH;
            choose(level, plans, eyes, order, from);
        }
        if (todo.isEmpty()) return;
        if (format == null) format = DiskShots.Format.of(level);
        DiskShots.Format f = format;
        boolean sky = level.dimensionType().hasSkyLight();
        var dimension = level.dimension().location();
        var of = AheadChunks.of(strike, d, when);
        int copies = 0;
        // a slow line sets the pace: what waits in it would hold up the game's own packets
        while (!todo.isEmpty() && reading.get() < READS && eyes.stream().allMatch(FarAhead::free) && (copies == 0 || copies < COPIES && clock.canStart())) {
            long key = todo.popLong();
            RuinPlan plan = plans.get(key);
            if (plan == null || had(key)) continue;
            ChunkPos at = new ChunkPos(key);
            LevelChunk held = standing(level, key);
            asked.add(key);
            rest.left.remove(key);
            askedHigh += AheadRest.high(plan);
            askedPlans++;
            if (held != null) copies++;
            AheadChunks.Copy live = held == null ? null : AheadChunks.Copy.of(level, held, plan, false);
            reading.incrementAndGet();
            CompletableFuture<byte[]> made = live != null ? CompletableFuture.supplyAsync(live::ruined, Util.backgroundExecutor()) : DiskShots.readSections(f, at).thenApply(s -> {
                FarLods.Built b = FarLods.build(f, s, plan, false, false);
                return b.copy() == null || !b.ruined() ? null : LodSections.ofCopy(b.copy(), sky);
            });
            made.thenAccept(blocks -> {
                if (blocks == null) return;
                var packet = new S2C.RuinAhead(of, -1, true, dimension, at.x, at.z, blocks, S2C.RuinAhead.Coming.NONE);
                level.getServer().execute(() -> {
                    for (ServerPlayer p : level.players())
                        if (AheadChunks.builds(p) != null && VoxyLods.shows(p) && !holds(p, key) && plan.lowered() >= SEEN * away(p, key)) {
                            PacketDistributor.sendToPlayer(p, rest.tell(p, packet, AheadRest.high(plan)));
                            VoxyLods.gave(p, key, blocks);
                        }
                });
            }).whenComplete((v, e) -> {
                reading.decrementAndGet();
                if (e != null) Incoming.LOG.warn("Ruins ahead: far chunk {} not prepared", at, e);
            });
        }
    }

    /** The chunk where the world has it, also one a player has just left: some rings round a view stay in memory, whole, for as long as the view does, and the disk may not know them yet. */
    static @Nullable LevelChunk standing(ServerLevel level, long chunk) {
        return Terrain.inMemory(level, chunk);
    }

    /** The strike will not come as planned: the far picture gets the land as it stands. */
    void undo(ServerLevel level) {
        for (long chunk : asked) DhUpdates.mark(level, new ChunkPos(chunk), level.getGameTime());
        asked.clear();
        todo.clear();
    }

    /** It went to everybody who needs it; one that a player held since then and left behind, where only its near ruins came, goes once more. */
    private boolean had(long chunk) {
        return asked.contains(chunk) && !rest.left.contains(chunk);
    }

    /** Players may already see this chunk ruined from afar. */
    boolean sent(long chunk) {
        return asked.contains(chunk);
    }

    /** Theirs come by {@link AheadChunks}. */
    private static boolean holds(ServerPlayer p, long chunk) {
        return p.getChunkTrackingView().contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
    }

    /** The planned chunks that fall the most to an eye, the first of them at the end. */
    private void choose(ServerLevel level, Long2ObjectMap<RuinPlan> plans, List<ServerPlayer> eyes, long[] order, int from) {
        record Seen(long chunk, double angle) {}
        List<Seen> found = new ArrayList<>();
        int[][] still = new int[eyes.size()][Distances.CLASSES];
        double high = askedHigh;
        int planned = askedPlans;
        for (Long2ObjectMap.Entry<RuinPlan> e : plans.long2ObjectEntrySet()) {
            long key = e.getLongKey();
            if (had(key)) continue;
            int lowered = e.getValue().lowered();
            high += lowered + 1;
            planned++;
            if (lowered < LOWERED) continue;
            double angle = 0;
            for (int i = 0; i < eyes.size(); i++) {
                ServerPlayer p = eyes.get(i);
                if (holds(p, key)) continue;
                double away = away(p, key);
                angle = Math.max(angle, lowered / away);
                if (lowered >= SEEN * away) AheadRest.add(still[i], away, lowered + 1);
            }
            if (angle >= SEEN) found.add(new Seen(key, angle));
        }
        // what is not planned yet is taken for a city like the one planned already, by a sample of it
        double mean = planned == 0 ? 0 : high / planned;
        int step = Math.max(1, (order.length - from) / SAMPLE);
        for (int i = from; mean > LOWERED && i < order.length; i += step) for (int k = 0; k < eyes.size(); k++) {
            double away = away(eyes.get(k), order[i]);
            if (!holds(eyes.get(k), order[i]) && mean >= SEEN * away) AheadRest.add(still[k], away, (int) Math.round(mean * step));
        }
        for (int i = 0; i < eyes.size(); i++) rest.far(eyes.get(i).getUUID(), still[i]);
        found.sort(Comparator.comparingDouble(Seen::angle));
        for (Seen s : found.subList(Math.max(0, found.size() - CHOSEN), found.size())) todo.add(s.chunk);
    }

    static double away(ServerPlayer p, long chunk) {
        return Math.max(1, Math.hypot(p.getX() - (ChunkPos.getX(chunk) * 16 + 8), p.getZ() - (ChunkPos.getZ(chunk) * 16 + 8)));
    }

    private static boolean free(ServerPlayer p) {
        var channel = p.connection.getConnection().channel();
        return channel == null || channel.isWritable();
    }
}
