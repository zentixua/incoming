package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
        RuinPlan untouched = RuinPlans.planFresh(level, d, next, false);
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

    /**
     * Runs only alone ({@code -PgametestOnly=nuke_mixed_digest}): the plans of land with a little of everything, over whole, absent and already ruined
     * neighbours, as one digest for each distance. A change of the solvers that is to change nothing keeps them.
     */
    @GameTest(template = "range", batch = "nuke_mixed_digest", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void mixedLandDigest(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_mixed_digest")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ChunkPos mid = new ChunkPos(70_000, 70_000);
        int r = 2, seen = r + 2 * RuinPlanner.REACH;
        for (int x = -seen; x <= seen; x++) for (int z = -seen; z <= seen; z++) mixed(level.getChunk(mid.x + x, mid.z + z), x, z);
        for (int away : new int[]{4, 20, 60}) {
            Detonation d = new Detonation(700 + away, new Vec3(mid.getMiddleBlockX() + away * 16, 65, mid.getMiddleBlockZ() - 40), 65, 15, true, level.getGameTime(), 0, 0, 20000, 42, 1f, false, 0.35f, 0, false);
            long[] digest = new long[3];
            for (int way = 0; way < 3; way++) {
                RuinContext ctx = new RuinContext(level, d);
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    RuinContext.Grid g = ctx.grid(level, new ChunkPos(mid.x + x, mid.z + z), false);
                    // an absent neighbour is mass; a ruined one is read through its plan's old blocks
                    if (way == 1) for (int k = 0; k < g.shots().length; k += 7) if (k != g.shots().length / 2) g.shots()[k] = null;
                    if (way == 2) for (int k : new int[]{6, 8, 11, 17}) {
                        ChunkPos at = new ChunkPos(mid.x + x + k % 5 - 2, mid.z + z + k / 5 - 2);
                        RuinContext.Grid of = ctx.grid(level, at, false);
                        RuinPlan own = RuinPlanner.finish(of, Collapse.solve(of));
                        g.shots()[k] = ChunkShot.take(ruined(level, own, level.getChunk(at.x, at.z)), new RuinContext.Applied(own.oldBlocks(), new short[256]), null);
                    }
                    RuinPlan plan = RuinPlanner.finish(g, Collapse.solve(g));
                    digest[way] = digest[way] * 31 + plan.fireCount() * 7L + plan.fluidTickCount() * 13L + plan.outsideCount();
                    for (var section : plan.testAppliedCopy(level, level.getChunk(mid.x + x, mid.z + z))) {
                        for (int c = 0; c < 4096; c++) digest[way] = digest[way] * 31 + net.minecraft.world.level.block.Block.getId(section.getBlockState(c & 15, c >> 8, c >> 4 & 15));
                    }
                }
            }
            Incoming.LOG.info("MIXED {} psi: whole {}, neighbours absent {}, ruined {}", Math.round(d.psi(Vec3.atCenterOf(new BlockPos(mid.getMiddleBlockX(), 66, mid.getMiddleBlockZ())))),
                    Long.toHexString(digest[0]), Long.toHexString(digest[1]), Long.toHexString(digest[2]));
            h.assertTrue(digest[0] == digest[2], "a ruined neighbour's old blocks give another plan than the neighbour whole");
        }
        h.succeed();
    }

    /** The chunk as this plan leaves it, beside the world's own. */
    private static LevelChunk ruined(ServerLevel level, RuinPlan plan, LevelChunk chunk) {
        LevelChunk out = new LevelChunk(level, chunk.getPos(), net.minecraft.world.level.chunk.UpgradeData.EMPTY, new net.minecraft.world.ticks.LevelChunkTicks<>(),
                new net.minecraft.world.ticks.LevelChunkTicks<>(), 0, plan.testAppliedCopy(level, chunk), null, null);
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(out, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        out.getSkyLightSources().fillFrom(out);
        return out;
    }

    /** Hills, pools, trees, piers, halls and things that hang on others, drawn from the place. */
    private static void mixed(LevelChunk chunk, int cx, int cz) {
        BlockState[] walls = java.util.stream.Stream.of(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, Blocks.LIGHT_GRAY_CONCRETE, Blocks.TERRACOTTA, Blocks.OBSIDIAN, Blocks.SAND,
                Blocks.OAK_LOG, Blocks.STONE, Blocks.IRON_BLOCK).map(net.minecraft.world.level.block.Block::defaultBlockState).toArray(BlockState[]::new);
        BlockState[] things = java.util.stream.Stream.of(Blocks.CHEST, Blocks.TORCH, Blocks.WHITE_CARPET, Blocks.OAK_FENCE, Blocks.GLASS_PANE, Blocks.REDSTONE_LAMP, Blocks.HAY_BLOCK, Blocks.LADDER,
                Blocks.OAK_DOOR, Blocks.WALL_TORCH, Blocks.OAK_STAIRS, Blocks.WHITE_WOOL).map(net.minecraft.world.level.block.Block::defaultBlockState).toArray(BlockState[]::new);
        java.util.Random at = new java.util.Random(cx * 341873128712L + cz * 132897987541L);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int wx = cx * 16 + x, wz = cz * 16 + z, top = 64 + (int) (6 * Math.sin(wx / 19.0) + 6 * Math.cos(wz / 23.0));
            for (int y = chunk.getMinBuildHeight(); y < top; y++) put(chunk, x, y, z, y < -60 ? Blocks.BEDROCK.defaultBlockState() : y < top - 4 ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
            put(chunk, x, top, z, Blocks.GRASS_BLOCK.defaultBlockState());
            for (int y = top + 1; y <= 60; y++) put(chunk, x, y, z, Blocks.WATER.defaultBlockState());
            if (at.nextInt(3) == 0 && top >= 60) put(chunk, x, top + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
        }
        for (int n = 0; n < 4; n++) {
            int x0 = at.nextInt(12), z0 = at.nextInt(12), high = 3 + at.nextInt(40), side = 2 + at.nextInt(8), kind = at.nextInt(4);
            BlockState wall = walls[at.nextInt(walls.length)], roof = walls[at.nextInt(walls.length)];
            for (int y = 60; y < 60 + high; y++) for (int x = x0; x < Math.min(16, x0 + side); x++) for (int z = z0; z < Math.min(16, z0 + side); z++) {
                boolean edge = x == x0 || z == z0 || x == x0 + side - 1 || z == z0 + side - 1, floor = y % 5 == 0 || y == 59 + high;
                BlockState st = switch (kind) {
                    case 0 -> floor ? roof : edge ? wall : at.nextInt(9) == 0 ? things[at.nextInt(things.length)] : Blocks.AIR.defaultBlockState();
                    case 1 -> y == 59 + high ? roof : (x - x0) % 5 == 0 && (z - z0) % 5 == 0 ? wall : null;
                    case 2 -> x == x0 + side / 2 && z == z0 + side / 2 ? Blocks.SPRUCE_LOG.defaultBlockState() : y > 60 + high / 2 && at.nextInt(4) > 0 ? Blocks.SPRUCE_LEAVES.defaultBlockState() : null;
                    default -> floor || edge ? wall : y < 60 + high / 2 ? Blocks.WATER.defaultBlockState() : null;
                };
                if (st != null) put(chunk, x, y, z, st);
            }
        }
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        chunk.getSkyLightSources().fillFrom(chunk);
    }

    /** {@link ChunkShot#ground} of the middle chunk of nine: land, caves and halls under it, roofs on walls, platforms. */
    @GameTest(template = "range", batch = "nuke_ruins_ground", timeoutTicks = 200, skyAccess = true, manualOnly = true)
    public static void groundOfEveryKindOfLand(GameTestHelper h) {
        java.util.function.IntBinaryOperator ring = (x, z) -> Math.max(Math.abs(x - 23), Math.abs(z - 23));
        ground(h, "flat land", 64, (x, y, z) -> y <= 64);
        ground(h, "a hall of 29 under it", 64, (x, y, z) -> y <= 64 && !(y > 50 && y < 57 && ring.applyAsInt(x, z) <= 14));
        ground(h, "a ditch over that hall", 63, (x, y, z) -> y <= (x == 23 ? 63 : 64) && !(y > 50 && y < 57 && ring.applyAsInt(x, z) <= 14));
        ground(h, "a hill with one low corner", 60, (x, y, z) -> y <= 60 + (x + z) / 4);
        ground(h, "a platform over land", 40, (x, y, z) -> y <= 40 || y > 60 && y <= 71);
        ground(h, "a platform over the void", 71, (x, y, z) -> y > 60 && y <= 71);
        // storeys five high, a wall every eight blocks; the core's top is a block lower than the roof
        ground(h, "a roof over storeys, its lowest spot a solid core", 64, (x, y, z) -> y <= 64 || y <= 104 && (y % 5 == 4 || x % 8 == 0) && !(y == 104 && ring.applyAsInt(x, z) <= 1)
                || y <= 103 && ring.applyAsInt(x, z) <= 1);
        h.succeed();
    }

    private interface Solid {
        boolean at(int x, int y, int z);
    }

    private static void ground(GameTestHelper h, String land, int expected, Solid solid) {
        ServerLevel level = h.getLevel();
        ChunkShot[] around = new ChunkShot[9];
        for (int k = 0; k < 9; k++) {
            LevelChunk chunk = new LevelChunk(level, new ChunkPos(80_000 + k % 3, 80_000 + k / 3));
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = level.getMinBuildHeight(); y < 110; y++) {
                if (solid.at(k % 3 * 16 + x, y, k / 3 * 16 + z)) put(chunk, x, y, z, Blocks.STONE.defaultBlockState());
            }
            net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
            chunk.getSkyLightSources().fillFrom(chunk);
            around[k] = ChunkShot.take(chunk, null, null);
        }
        int found = ChunkShot.ground(around);
        h.assertTrue(found == expected, land + ": ground " + found + " for " + expected);
    }

    private static void put(LevelChunk chunk, int x, int y, int z, BlockState st) {
        chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, st, false);
    }

    private static int[] tops(LevelChunk chunk) {
        int[] top = new int[256];
        for (int i = 0; i < 256; i++) top[i] = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, i & 15, i >> 4);
        return top;
    }
}
