package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.WorkClock;
import ua.zentix.destruction.api.Distances;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.net.ChunkLine;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongPredicate;

/**
 * What {@link AheadChunks} is for the chunks a player holds, for those they do not and a far renderer shows (Voxy): the blocks on the disk, or of
 * the world where it holds the chunk for others or for the strike itself, with the ruins planned for them, sent while the missile flies, and after the burst those its wave has still to reach:
 * all of them where nobody saw it coming. How far is decided by what can be seen, not by blocks: what falls the most to
 * the eye goes first, what no eye would notice not at all. Server thread, the copies are made in the background.
 */
final class FarAhead {
    /** Height lost over distance below which nobody sees it: two pixels on a large screen with a little zoom. The client, which knows its screen, cuts less. */
    private static final double SEEN = 1 / 1200.;
    /** Chunks read at once; chosen at a look, the rest wait for a better place among what is planned by then. */
    private static final int READS = 12, CHOSEN = 256;
    /** Of chunks the world holds, copied a tick, while the tick has room: that part is the server thread's own. */
    private static final int COPIES = 4;
    /** A chunk that loses less height than this looks the same from afar. */
    private static final int LOWERED = 3;
    /** Chunks without a plan looked at a time, about. */
    private static final int SAMPLE = 1000;

    private final int strike;
    private final AheadRest rest;
    private final LongOpenHashSet asked = new LongOpenHashSet();
    /** Another burst has done more there: its ruins are in the far picture. */
    private final LongOpenHashSet lesser = new LongOpenHashSet();
    private final Missed missed = new Missed();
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

    /** {@code when}: the tick of the burst, foreseen or past; {@code order}: the chunks of the zone as they are planned, from {@code from} on without a plan yet. */
    void tick(ServerLevel level, Detonation d, long when, boolean burst, Long2ObjectMap<RuinPlan> plans, long[] order, int from, long now, WorkClock clock) {
        List<ServerPlayer> eyes = level.players().stream().filter(p -> AheadChunks.builds(p) != null && VoxyLods.shows(p)).toList();
        if (eyes.isEmpty()) return;
        if (now >= next && todo.isEmpty()) {
            // the wave does not wait; a look goes through all plans, so a large zone is looked at less often
            next = now + (burst ? Math.min(AheadChunks.REFRESH, AheadChunks.REFRESH_BURST + plans.size() / 4096) : AheadChunks.REFRESH);
            choose(plans, eyes, order, from, chunk -> !burst || ScarQueue.due(d, new ChunkPos(chunk)) - now > AheadChunks.LATE);
        }
        if (todo.isEmpty()) return;
        if (format == null) format = DiskShots.Format.of(level);
        DiskShots.Format f = format;
        boolean sky = level.dimensionType().hasSkyLight();
        var dimension = level.dimension().location();
        var of = AheadChunks.of(strike, d, when);
        int copies = 0;
        // a line sets the pace of its player: what waits in it would hold up the game's own packets
        while (!todo.isEmpty() && reading.get() < READS && eyes.stream().anyMatch(FarAhead::free) && (copies == 0 || copies < COPIES && clock.canStart())) {
            long key = todo.popLong();
            RuinPlan plan = plans.get(key);
            long due = burst ? ScarQueue.due(d, new ChunkPos(key)) : -1;
            if (plan == null || had(key, eyes) || burst && due - now <= AheadChunks.LATE) continue;
            // what another burst left of it is less than what this one would
            RuinPlan before = NuclearWorld.get(level).prep().arrivedPlan(level, NuclearEvents.get(level), key, now);
            if (before != null && before != RuinPlan.EMPTY && before.lowered() >= plan.lowered()) {
                lesser.add(key);
                continue;
            }
            // the others have it already
            boolean again = asked.contains(key) && !rest.left.contains(key);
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
                var packet = new S2C.RuinAhead(of, burst ? (int) (due - now) : -1, true, dimension, at.x, at.z, blocks, S2C.RuinAhead.Coming.NONE);
                level.getServer().execute(() -> {
                    for (ServerPlayer p : level.players())
                        if (missed.gets(p.getUUID(), key, again, AheadChunks.builds(p) != null && VoxyLods.shows(p) && !holds(p, key) && plan.lowered() >= SEEN * away(p, key), free(p))) {
                            ChunkLine.carry(p, rest.tell(p, packet, AheadRest.high(plan)));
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
        lesser.clear();
        missed.clear();
        todo.clear();
    }

    /** It went to everybody who needs it, but for those whose line is still full; one that a player held since then and left behind, where only its near ruins came, goes once more. */
    private boolean had(long chunk, List<ServerPlayer> eyes) {
        if (lesser.contains(chunk)) return true;
        if (!asked.contains(chunk)) return false;
        if (rest.left.contains(chunk)) return false;
        for (ServerPlayer p : eyes) if (missed.waits(p.getUUID(), chunk) && free(p)) return false;
        return true;
    }

    /** By player: chunks that went to the others while their line was full. */
    static final class Missed {
        private final Map<UUID, LongOpenHashSet> of = new HashMap<>();

        boolean waits(UUID player, long chunk) {
            LongOpenHashSet owed = of.get(player);
            return owed != null && owed.contains(chunk);
        }

        /** Whether the player is sent the chunk now: not {@code again} what they have, nor into a full line, that is made up for later. */
        boolean gets(UUID player, long chunk, boolean again, boolean needs, boolean free) {
            if (again && !waits(player, chunk)) return false;
            if (needs && !free) {
                of.computeIfAbsent(player, k -> new LongOpenHashSet()).add(chunk);
                return false;
            }
            LongOpenHashSet owed = of.get(player);
            if (owed != null) owed.remove(chunk);
            return needs;
        }

        void clear() {
            of.clear();
        }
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
    private void choose(Long2ObjectMap<RuinPlan> plans, List<ServerPlayer> eyes, long[] order, int from, LongPredicate ahead) {
        record Seen(long chunk, double angle) {}
        List<Seen> found = new ArrayList<>();
        int[][] still = new int[eyes.size()][Distances.CLASSES];
        double high = askedHigh;
        int planned = askedPlans;
        for (Long2ObjectMap.Entry<RuinPlan> e : plans.long2ObjectEntrySet()) {
            long key = e.getLongKey();
            if (had(key, eyes) || !ahead.test(key)) continue;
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
        return channel == null || channel.isWritable() && ChunkLine.free(p);
    }
}
