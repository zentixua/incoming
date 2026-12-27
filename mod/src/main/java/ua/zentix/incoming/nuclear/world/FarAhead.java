package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * What {@link AheadChunks} is for the chunks a player holds, for those nobody does and a far renderer shows (Voxy): the blocks on the disk
 * with the ruins planned for them, sent while the missile flies. What falls the most to the eye goes first. Server thread, the copies are
 * made in the background.
 */
final class FarAhead {
    /** How far from a player the far picture is prepared, blocks. */
    private static final double FAR = Double.parseDouble(System.getProperty("incoming.falls.far", "1500"));
    private static final int READS = 12, REFRESH = 20;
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
        if (now >= next && todo.isEmpty() && level.players().stream().anyMatch(p -> AheadChunks.builds(p) != null)) {
            next = now + REFRESH;
            for (Long2ObjectMap.Entry<RuinPlan> e : plans.long2ObjectEntrySet()) {
                long key = e.getLongKey();
                if (e.getValue().lowered() >= LOWERED && !asked.contains(key) && !FarLods.inWorld(level, key) && FarLods.nearest(level, key) <= FAR) todo.add(key);
            }
            todo.sort((a, b) -> Double.compare(plans.get(a).lowered() / FarLods.nearest(level, a), plans.get(b).lowered() / FarLods.nearest(level, b)));
        }
        if (todo.isEmpty()) return;
        if (format == null) format = DiskShots.Format.of(level);
        DiskShots.Format f = format;
        boolean sky = level.dimensionType().hasSkyLight();
        var dimension = level.dimension().location();
        while (!todo.isEmpty() && reading.get() < READS) {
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
                        if (AheadChunks.builds(p) != null && p.position().distanceTo(new Vec3(at.getMiddleBlockX(), p.getY(), at.getMiddleBlockZ())) < FAR) PacketDistributor.sendToPlayer(p, packet);
                });
            }).whenComplete((v, e) -> {
                reading.decrementAndGet();
                if (e != null) Incoming.LOG.warn("Ruins ahead: far chunk {} not prepared", at, e);
            });
        }
    }
}
