package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearWarhead;

import java.util.Comparator;

/**
 * Ruins of a city keeping up with the wave. {@link #cityFallsWithTheWave} (log only, runs only alone:
 * {@code -PgametestOnly=nuke_city_lag}): 15 kt on the ground at the edge of a city of
 * towers, set off by command with nothing prepared, seen from 45 chunks away at a view of 32 chunks, as in the clip of
 * Newisle of 25.12.2026. A dedicated server's tick loop ({@link RealTicks}), the game's own work budget. {@code CITYLAG}
 * lines: every second, the chunks in view the front has passed and those of them still whole.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinLagGameTests {
    private RuinLagGameTests() {}

    private static final int VIEW = 32, LIMIT = 600;

    @GameTest(template = "range", batch = "nuke_city_lag", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void cityFallsWithTheWave(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_city_lag")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos eye = new ChunkPos(pad.x + 4000, pad.z);
        java.util.List<ChunkPos> todo = new java.util.ArrayList<>(), view = new java.util.ArrayList<>();
        for (int x = -VIEW - 3; x <= VIEW + 3; x++) for (int z = -VIEW - 3; z <= VIEW + 3; z++) todo.add(new ChunkPos(eye.x + x, eye.z + z));
        for (int x = -VIEW; x <= VIEW; x++) for (int z = -VIEW; z <= VIEW; z++) if (x * x + z * z <= VIEW * VIEW) view.add(new ChunkPos(eye.x + x, eye.z + z));
        it.unimi.dsi.fastutil.longs.LongOpenHashSet seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (ChunkPos c : view) seen.add(c.toLong());
        ChunkPos gz = new ChunkPos(eye.x + 30, eye.z - 34);
        var scale = ua.zentix.incoming.IncomingConfig.SERVER.scalePreset;
        var was = scale.get();
        RealTicks ticks = RealTicks.install();
        ScarQueue.seenForTest(seen::contains);
        StrikeGameTests.afterTest(h, () -> {
            ticks.remove();
            scale.set(was);
            ScarQueue.seenForTest(null);
            level.getChunkSource().removeRegionTicket(TicketType.FORCED, eye, VIEW + 2, eye);
            ua.zentix.incoming.nuclear.NuclearStrikes.resetForTest(level);
        });
        int[] written = {0}, stage = {0};
        long[] at = {0, 0, 0};
        Detonation[] det = {null};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            switch (stage[0]) {
                case 0 -> {
                    long until = System.nanoTime() + 40_000_000L;
                    while (written[0] < todo.size() && System.nanoTime() < until) {
                        ChunkPos pos = todo.get(written[0]++);
                        boolean city = pos.x >= eye.x - 2 && pos.z <= eye.z + 3;
                        LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, city ? 20 : 0);
                        ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
                    }
                    if (written[0] < todo.size()) return;
                    if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                    level.getChunkSource().addRegionTicket(TicketType.FORCED, eye, VIEW + 2, eye);
                    stage[0] = 1;
                    at[0] = now;
                }
                case 1 -> {
                    if (now % 20 != 0) return;
                    long in = todo.stream().filter(c -> Math.max(Math.abs(c.x - eye.x), Math.abs(c.z - eye.z)) <= VIEW + 1
                            && level.getChunkSource().getChunkNow(c.x, c.z) != null).count();
                    int all = (2 * VIEW + 3) * (2 * VIEW + 3);
                    if (now % 200 == 0) Incoming.LOG.info("CITYLAG loaded {} of {}", in, all);
                    if (in < all || now - at[0] < 400) return;
                    scale.set(ua.zentix.incoming.IncomingConfig.ScalePreset.GAME);
                    det[0] = NuclearWarhead.detonate(level, new Vec3(gz.getMiddleBlockX(), 65, gz.getMiddleBlockZ()), 15, false, null, 1f);
                    at[1] = now;
                    view.sort(Comparator.comparingLong(c -> ScarQueue.due(det[0], c)));
                    Incoming.LOG.info("CITYLAG burst: {} chunks in view, the front passes the nearest at tick {}, the farthest at {}", view.size(),
                            ScarQueue.due(det[0], view.get(0)) - now, ScarQueue.due(det[0], view.get(view.size() - 1)) - now);
                    stage[0] = 2;
                }
                default -> {
                    if ((now - at[1]) % 10 != 0) return;
                    int passed = 0, whole = 0;
                    long worst = 0;
                    for (ChunkPos c : view) {
                        long due = ScarQueue.due(det[0], c);
                        if (due > now) break;
                        passed++;
                        if (NuclearWorld.get(level).scars().ruined(det[0].id(), c.toLong())) continue;
                        LevelChunk chunk = level.getChunkSource().getChunkNow(c.x, c.z);
                        if (chunk != null && chunk.getExistingData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR).orElse(0) == det[0].id()) continue;
                        whole++;
                        worst = Math.max(worst, now - due);
                    }
                    Incoming.LOG.info("CITYLAG {} s: front passed {}, still whole {}, waiting up to {} ticks; tick {} ms", String.format(java.util.Locale.ROOT, "%.1f", (now - at[1]) / 20.0),
                            passed, whole, worst, String.format(java.util.Locale.ROOT, "%.0f", level.getServer().getAverageTickTimeNanos() / 1e6));
                    if (passed == view.size() && whole == 0 || now - at[1] > LIMIT) {
                        RuinCost.log(det[0].id());
                        h.succeed();
                    }
                }
            }
        });
    }

    /**
     * Ruins written into a chunk do not spoil its neighbors' work: the fracture a neighbor shares with it stays valid (it
     * was solved anew for every plan, nine times the work of a city), and the neighbor's plan is the one made over the
     * untouched city.
     */
    @GameTest(template = "range", batch = "nuke_ruins_keep_neighbours", timeoutTicks = 200, skyAccess = true, manualOnly = true)
    public static void ruinsKeepNeighboursFractures(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos mid = new ChunkPos(pad.x + 4000, pad.z + 200);
        int r = RuinPlanner.REACH + 1;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            ChunkPos pos = new ChunkPos(mid.x + x, mid.z + z);
            LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, new ChunkPos(x, z), 20);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
        }
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) level.getChunk(mid.x + x, mid.z + z);
        Detonation d = new Detonation(977, new Vec3(mid.getMiddleBlockX() + 28 * 16, 65, mid.getMiddleBlockZ()), 65, 15, true, level.getGameTime(), 0, 0, 20000, 42, 1f, false, 0.35f, 0, false);
        LevelChunk chunk = level.getChunk(mid.x, mid.z), next = level.getChunk(mid.x + 1, mid.z);
        RuinPlan untouched = RuinPlanner.planFresh(level, d, next, false);
        RuinContext ctx = new RuinContext(level, d);
        RuinPlan plan = RuinPlanner.plan(level, ctx, chunk);
        h.assertTrue(plan.changedBlocks() > 0, "the wave broke nothing: there is nothing to check");
        int[] top = tops(chunk);
        h.assertTrue(plan.apply(level, chunk, d, new ColumnScar.Budget(false)), "the new plan is outdated");
        int[] left = tops(chunk);
        int fell = 0;
        for (int i = 0; i < top.length; i++) fell = Math.max(fell, top[i] - left[i]);
        h.assertTrue(fell > 0 && plan.lowered() == fell, "the plan tells a fall of " + plan.lowered() + ", its tallest thing fell by " + fell);
        RuinContext.Grid g = ctx.grid(level, next.getPos(), false);
        for (int x = -1; x <= 0; x++) for (int z = -1; z <= 1; z++) {
            h.assertTrue(g.hasBlast(x, z), "the fracture " + x + ", " + z + " from the neighbor has to be solved again after the chunk's ruins");
        }
        String diff = untouched.differs(RuinPlanner.plan(level, ctx, next));
        h.assertTrue(diff == null, "the neighbor's plan changed with the chunk's ruins: " + diff);
        h.succeed();
    }

    /**
     * Bench (log only, runs only alone: {@code -PgametestOnly=nuke_city_cost}): one thread's cost of the ruins of dense
     * towers, ms a chunk, at three distances, with a digest of what they are: a faster solver must keep the digest.
     */
    @GameTest(template = "range", batch = "nuke_city_cost", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void cityRuinCost(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_city_cost")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos mid = new ChunkPos(60_000, 60_000); // one place: what breaks varies with it
        int r = 6, all = (2 * r + 1) * (2 * r + 1);
        for (int x = -r - 3; x <= r + 3; x++) for (int z = -r - 3; z <= r + 3; z++) {
            ChunkPos pos = new ChunkPos(mid.x + x, mid.z + z);
            // the same towers in every run: the site's own place in the world moves
            LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, new ChunkPos(x, z), 20);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
        }
        if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
        for (int pass = 0; pass < 3; pass++) for (int away : new int[]{16, 28, 45}) {
            Detonation d = new Detonation(900 + away, new Vec3(mid.getMiddleBlockX() + away * 16, 65, mid.getMiddleBlockZ() - 40), 65, 15, true, level.getGameTime(), 0, 0, 20000, 42, 1f, false, 0.35f, 0, false);
            RuinContext ctx = new RuinContext(level, d);
            long digest = 0, t = 0, removed = 0, changed = 0;
            int n = 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                LevelChunk chunk = level.getChunk(mid.x + x, mid.z + z);
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) level.getChunk(mid.x + x + a, mid.z + z + b);
                RuinContext.Grid g = ctx.grid(level, chunk.getPos(), false);
                long t0 = System.nanoTime();
                Collapse c = Collapse.solve(g);
                t += System.nanoTime() - t0;
                n++;
                removed += c.blast().removed().length;
                changed += c.changes.size();
                for (int k : c.blast().removed()) digest = digest * 31 + k;
                long sum = 0;
                for (var e : c.changes.long2ObjectEntrySet()) {
                    sum += it.unimi.dsi.fastutil.HashCommon.mix((long) (BlockPos.getX(e.getLongKey()) & 15 | (BlockPos.getZ(e.getLongKey()) & 15) << 4 | BlockPos.getY(e.getLongKey()) << 8) * 31
                            + net.minecraft.world.level.block.Block.getId(e.getValue()));
                }
                digest = digest * 31 + sum;
            }
            Incoming.LOG.info("CITYCOST pass {} {} psi: {} ms a chunk ({} chunks), broken {}, changed {}, digest {}", pass, Math.round(d.psi(Vec3.atCenterOf(new BlockPos(mid.getMiddleBlockX(), 66, mid.getMiddleBlockZ())))),
                    String.format(java.util.Locale.ROOT, "%.1f", t / 1e6 / n), n, removed, changed, Long.toHexString(digest));
        }
        h.succeed();
    }

    private static int[] tops(LevelChunk chunk) {
        int[] top = new int[256];
        for (int i = 0; i < 256; i++) top[i] = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, i & 15, i >> 4);
        return top;
    }
}
