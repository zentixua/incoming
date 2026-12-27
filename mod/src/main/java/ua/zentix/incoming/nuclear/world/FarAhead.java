package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.net.S2C;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What {@link AheadChunks} is for the chunks a player holds, for those nobody does and a far renderer shows (Voxy): the blocks on the disk
 * with the ruins planned for them, sent while the missile flies. How far is decided by what can be seen, not by blocks: what falls the most to
 * the eye goes first, what no eye would notice not at all. Server thread, the copies are made in the background.
 */
final class FarAhead {
    /** Height lost over distance below which nobody sees it: two pixels on a large screen with a little zoom. The client, which knows its screen, cuts less. */
    private static final double SEEN = 1 / 1200.;
    /** Chunks read at once; chosen at a look, the rest wait for a better place among what is planned by then; ticks between looks. */
    private static final int READS = 12, CHOSEN = 256, REFRESH = 20;
    /** A chunk that loses less height than this looks the same from afar. */
    private static final int LOWERED = 3;

    private final int strike;
    private final LongOpenHashSet asked = new LongOpenHashSet();
    private final LongArrayList todo = new LongArrayList();
    private final AtomicInteger reading = new AtomicInteger();
    private DiskShots.Format format;
    private long next;

    FarAhead(int strike) {
        this.strike = strike;
    }

    void tick(ServerLevel level, Long2ObjectMap<RuinPlan> plans, long now) {
        List<ServerPlayer> eyes = level.players().stream().filter(p -> AheadChunks.builds(p) != null && VoxyLods.shows(p)).toList();
        if (eyes.isEmpty()) return;
        if (now >= next && todo.isEmpty()) {
            next = now + REFRESH;
            choose(level, plans, eyes);
        }
        if (todo.isEmpty()) return;
        if (format == null) format = DiskShots.Format.of(level);
        DiskShots.Format f = format;
        boolean sky = level.dimensionType().hasSkyLight();
        var dimension = level.dimension().location();
        // a slow line sets the pace: what waits in it would hold up the game's own packets
        while (!todo.isEmpty() && reading.get() < READS && eyes.stream().allMatch(FarAhead::free)) {
            long key = todo.popLong();
            RuinPlan plan = plans.get(key);
            if (plan == null || !asked.add(key)) continue;
            reading.incrementAndGet();
            ChunkPos at = new ChunkPos(key);
            DiskShots.readSections(f, at).thenAccept(s -> {
                FarLods.Built b = FarLods.build(f, s, plan, false, false);
                if (b.copy() == null || !b.ruined()) return;
                var packet = new S2C.RuinAhead(strike, -1, dimension, at.x, at.z, LodSections.ofCopy(b.copy(), sky));
                level.getServer().execute(() -> {
                    for (ServerPlayer p : level.players())
                        if (AheadChunks.builds(p) != null && VoxyLods.shows(p) && plan.lowered() >= SEEN * away(p, key)) PacketDistributor.sendToPlayer(p, packet);
                });
            }).whenComplete((v, e) -> {
                reading.decrementAndGet();
                if (e != null) Incoming.LOG.warn("Ruins ahead: far chunk {} not prepared", at, e);
            });
        }
    }

    /** The planned chunks that fall the most to an eye, the first of them at the end. */
    private void choose(ServerLevel level, Long2ObjectMap<RuinPlan> plans, List<ServerPlayer> eyes) {
        record Seen(long chunk, double angle) {}
        List<Seen> found = new ArrayList<>();
        for (Long2ObjectMap.Entry<RuinPlan> e : plans.long2ObjectEntrySet()) {
            long key = e.getLongKey();
            int lowered = e.getValue().lowered();
            if (lowered < LOWERED || asked.contains(key) || FarLods.inWorld(level, key)) continue;
            double angle = 0;
            for (ServerPlayer p : eyes) angle = Math.max(angle, lowered / away(p, key));
            if (angle >= SEEN) found.add(new Seen(key, angle));
        }
        found.sort(Comparator.comparingDouble(Seen::angle));
        for (Seen s : found.subList(Math.max(0, found.size() - CHOSEN), found.size())) todo.add(s.chunk);
    }

    private static double away(ServerPlayer p, long chunk) {
        return Math.max(1, Math.hypot(p.getX() - (ChunkPos.getX(chunk) * 16 + 8), p.getZ() - (ChunkPos.getZ(chunk) * 16 + 8)));
    }

    private static boolean free(ServerPlayer p) {
        var channel = p.connection.getConnection().channel();
        return channel == null || channel.isWritable();
    }
}
