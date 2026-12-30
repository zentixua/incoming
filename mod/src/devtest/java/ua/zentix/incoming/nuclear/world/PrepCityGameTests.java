package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;

import java.util.List;
import java.util.Optional;

/** What the ruins of a city cost while the missile flies: a dedicated server's tick loop ({@link RealTicks}), the game's own work budget. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PrepCityGameTests {
    private PrepCityGameTests() {}

    /**
     * Bench (log only, runs only alone): a city on disk, nobody near, and 15 kt on their way to it for 90 s. {@code PREPCITY}: how far the ruins are worked out,
     * their memory, and what it has cost the server thread so far (its processor time, the empty world's ticks included). {@code _bare}: a map from an editor, without heightmaps.
     */
    @GameTest(template = "range", batch = "nuke_prep_city", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void cityPlannedInFlight(GameTestHelper h) {
        inFlight(h, "nuke_prep_city", false);
    }

    @GameTest(template = "range", batch = "nuke_prep_city_bare", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void bareCityPlannedInFlight(GameTestHelper h) {
        inFlight(h, "nuke_prep_city_bare", true);
    }

    private static void inFlight(GameTestHelper h, String batch, boolean bare) {
        if (!System.getProperty("incoming.gametest.only", "").equals(batch)) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32))), mid = new ChunkPos(pad.x + 4000, pad.z);
        List<ChunkPos> todo = ChunkPos.rangeClosed(mid, 26).toList();
        var scale = IncomingConfig.SERVER.scalePreset;
        var was = scale.get();
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, () -> {
            ticks.remove();
            scale.set(was);
            level.getChunkSource().removeRegionTicket(TicketType.FORCED, mid, 2, mid);
            NuclearStrikes.resetForTest(level);
        });
        var thread = java.lang.management.ManagementFactory.getThreadMXBean();
        int[] written = {0};
        long[] from = {-1, 0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            if (from[0] < 0) {
                for (long until = System.nanoTime() + 40_000_000L; written[0] < todo.size() && System.nanoTime() < until; written[0]++) {
                    ChunkPos pos = todo.get(written[0]);
                    var tag = ChunkSerializer.write(level, RuinSettleScaleGameTests.building(level, pos, new ChunkPos(pos.x - mid.x, pos.z - mid.z), 20));
                    if (bare) tag.remove("Heightmaps");
                    ua.zentix.incoming.util.RegionFiles.write(level, pos, tag);
                }
                if (written[0] < todo.size()) return;
                if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                level.getChunkSource().addRegionTicket(TicketType.FORCED, mid, 2, mid);
                if (level.getChunkSource().getChunkNow(mid.x, mid.z) == null) return;
                scale.set(IncomingConfig.ScalePreset.GAME);
                var events = NuclearEvents.get(level);
                Vec3 at = new Vec3(mid.getMiddleBlockX(), 65, mid.getMiddleBlockZ());
                events.schedule(new NuclearEvents.ScheduledStrike(events.nextId(), at, 15, false, now, now + 1800, at, Optional.empty(), true));
                from[0] = now;
                from[1] = thread.getCurrentThreadCpuTime();
                return;
            }
            if ((now - from[0]) % 100 != 0) return;
            NuclearPrep prep = NuclearWorld.get(level).prep();
            Incoming.LOG.info("PREPCITY {} s: plans {}, retained {} MB, server thread {} ms", (now - from[0]) / 20, prep.plannedChunks(), prep.retainedBytes() >> 20, (thread.getCurrentThreadCpuTime() - from[1]) / 1_000_000);
            if (now - from[0] >= 1700 || !prep.idle() && !prep.preparing()) h.succeed();
        });
    }
}
