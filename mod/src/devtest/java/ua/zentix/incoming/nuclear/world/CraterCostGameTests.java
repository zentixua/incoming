package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.Locale;

/**
 * What a crater costs the server thread. Bench, log only, runs only alone ({@code -PgametestOnly=nuke_crater_cost}): a burst on the ground in a city with a lake,
 * chests and gravel; the time and the garbage of the whole dig, the longest step, and digests of the blocks, the heightmaps and the light it leaves. A faster
 * dig must keep the digests.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CraterCostGameTests {
    private CraterCostGameTests() {}

    @GameTest(template = "range", batch = "nuke_crater_cost", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void craterCost(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_crater_cost")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        double[] yields = {15, 15, 15, 340};
        int[] at = {0};
        CraterJob[] job = {null};
        long[] sum = new long[5]; // 0: ns, 1: steps, 2: longest ns, 3: bytes, 4: tick the dig ended
        RandomSource[] random = {null};
        StrikeGameTests.afterTest(h, () -> ua.zentix.incoming.nuclear.NuclearStrikes.resetForTest(level));
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        h.onEachTick(() -> {
            if (at[0] == yields.length) {
                h.succeed();
                return;
            }
            // far apart: one crater's light and tickets do not reach the next
            ChunkPos mid = new ChunkPos(70_000 + at[0] * 200, 60_000);
            if (job[0] == null) {
                Detonation d = new Detonation(800 + at[0], new Vec3(mid.getMiddleBlockX() + 0.5, 65, mid.getMiddleBlockZ() + 0.5), 65, yields[at[0]], true, level.getGameTime(), 0, 0,
                        20000, 42, 1f, false, 0.35f, 0, false);
                job[0] = new CraterJob(d, 0);
                random[0] = RandomSource.create(7);
                int r = job[0].reachChunks() + 2;
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    ChunkPos pos = new ChunkPos(mid.x + x, mid.z + z);
                    LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, new ChunkPos(x, z), 20);
                    if (x == 1 && z == 1) lake(chunk);
                    ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
                }
                if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) level.getChunk(mid.x + x, mid.z + z);
                for (int k = 0; k < 4; k++) level.setBlockAndUpdate(new BlockPos(mid.getMinBlockX() + 16 + 3 * k, 66, mid.getMinBlockZ() - 5), (k % 2 == 0 ? Blocks.CHEST : Blocks.REDSTONE_WIRE).defaultBlockState());
                java.util.Arrays.fill(sum, 0);
                return;
            }
            CraterJob j = job[0];
            if (sum[4] == 0) {
                long until = System.nanoTime() + 200_000_000L;
                CraterJob.Step s;
                do {
                    long b = threads.getCurrentThreadAllocatedBytes(), t = System.nanoTime();
                    s = j.step(level, random[0]);
                    t = System.nanoTime() - t;
                    sum[3] += threads.getCurrentThreadAllocatedBytes() - b;
                    sum[0] += t;
                    if (s == CraterJob.Step.PROGRESS) sum[1]++;
                    sum[2] = Math.max(sum[2], t);
                } while (s == CraterJob.Step.PROGRESS && System.nanoTime() < until);
                if (s == CraterJob.Step.DONE) sum[4] = level.getGameTime();
                return;
            }
            // the light engine finishes and the water flows
            if (level.getGameTime() - sum[4] < 400 || level.getChunkSource().getLightEngine().hasLightWork()) return;
            int r = j.reachChunks();
            long blocks = 0, heights = 0, light = 0;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                LevelChunk chunk = level.getChunk(mid.x + x, mid.z + z);
                LevelChunkSection[] sections = chunk.getSections();
                for (LevelChunkSection s : sections) for (int k = 0; k < 4096; k++) blocks = blocks * 31 + Block.getId(s.getBlockState(k & 15, k >> 8, k >> 4 & 15));
                for (var type : RuinPlan.HEIGHTMAP_TYPES) for (int k = 0; k < 256; k++) heights = heights * 31 + chunk.getHeight(type, k & 15, k >> 4);
                for (int k = 0; k < 256; k++) heights = heights * 31 + chunk.getSkyLightSources().getLowestSourceY(k & 15, k >> 4);
                for (int y = 20; y < 130; y++) for (int k = 0; k < 256; k++) {
                    m.set(chunk.getPos().getMinBlockX() + (k & 15), y, chunk.getPos().getMinBlockZ() + (k >> 4));
                    light = light * 31 + level.getBrightness(LightLayer.SKY, m) * 16 + level.getBrightness(LightLayer.BLOCK, m);
                }
            }
            Incoming.LOG.info("CRATERCOST {} kt: {} ms in {} steps, longest {} ms, garbage {} MB; {} chunks across; blocks {}, heights {}, light {}", yields[at[0]],
                    String.format(Locale.ROOT, "%.0f", sum[0] / 1e6), sum[1], String.format(Locale.ROOT, "%.1f", sum[2] / 1e6), sum[3] >> 20, 2 * r + 1,
                    Long.toHexString(blocks), Long.toHexString(heights), Long.toHexString(light));
            job[0] = null;
            at[0]++;
        });
    }

    /** A pond, gravel beside it. */
    private static void lake(LevelChunk chunk) {
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 58; y <= 64; y++) {
            chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, (x < 12 ? Blocks.WATER : Blocks.GRAVEL).defaultBlockState(), false);
        }
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
    }
}
