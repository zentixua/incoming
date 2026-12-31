package ua.zentix.incoming.gametest;

import ua.zentix.base.api.Craft;
import ua.zentix.base.api.UnitQueue;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.Mth;
import net.minecraft.util.SortedArraySet;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.blast.run.Blasts;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.Warheads;
import ua.zentix.incoming.work.WorkScheduler;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * Shared heavy-work budget ({@link WorkScheduler}): impacts in work units within a tick deadline, explosion batches
 * with the same result as vanilla, strike-job order, unready areas and blackout share. Time uses counting clocks
 * ({@link WorkClock#counting}: one work unit = 1 ms); no wall-clock measurements on CI.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorkGameTests {
    private static final long MS = 1_000_000L;
    /** Center of the "range" platform at grass level (11-layer floor). */
    private static final BlockPos CENTER = new BlockPos(32, 11, 32);

    private WorkGameTests() {}

    /** The test server's own schedule ({@link LawPace}): put ahead of the clock or behind it, it is right again at the next tick, though ticks as long as the game's never catch up by themselves. */
    @GameTest(template = "pad", batch = "test_clock", timeoutTicks = 100, manualOnly = true)
    public static void theTestServersScheduleKeepsToTheClock(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        int[] tick = {0};
        h.onEachTick(() -> {
            long ahead = server.getNextTickTime() - System.nanoTime();
            if (++tick[0] == 1) {
                LawPace.due(server, 10_000 * MS);
            } else if (tick[0] == 2) {
                h.assertTrue(ahead <= 100 * MS, "the schedule is " + ahead / MS + " ms ahead");
                LawPace.due(server, -1_000 * MS);
            } else if (ahead > 0) {
                h.succeed();
            } else {
                // only a stall of the machine comes here: some tick after it is in time
                LockSupport.parkNanos(50 * MS);
            }
        });
    }

    /**
     * District: 7×7 stone-brick houses, height 9, glass and glowstone inside, on a 14-block grid around the platform
     * center (x and z from 11 to 53). Debris does not settle as blocks during the test.
     */
    /** Ticks from an impact until its charge has gone off at the latest: it is asked for in the next, counted beside it, and breaks the world after. */
    private static final int LATE = 4;

    private static void buildTown(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        explosionOnly(h);
        BlockPos c = h.absolutePos(CENTER);
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                BlockPos base = c.offset(gx * 14 - 3, 0, gz * 14 - 3);
                for (int x = 0; x < 7; x++) for (int y = 0; y < 9; y++) for (int z = 0; z < 7; z++) {
                    boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 8;
                    BlockState s = !wall ? Blocks.AIR.defaultBlockState()
                            : y % 3 == 1 && (x == 3 || z == 3) && y != 8 ? Blocks.GLASS.defaultBlockState()
                            : Blocks.STONE_BRICKS.defaultBlockState();
                    level.setBlock(base.offset(x, y, z), s, 2);
                }
                level.setBlock(base.offset(3, 7, 3), Blocks.GLOWSTONE.defaultBlockState(), 2);
            }
        }
    }

    /**
     * The explosion's own removals, nothing settling into them afterwards: debris settles as blocks (coal block, basalt)
     * and the collapse's rubble (the houses' own stone bricks) falls into the blast's holes, both rightly, so a check that
     * every chosen position ends empty runs without them. The collapse has its own batch ({@code CollapseGameTests}).
     */
    private static void explosionOnly(GameTestHelper h) {
        boolean debris = IncomingConfig.SERVER.debrisStay.get(), collapse = IncomingConfig.SERVER.collapse.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        IncomingConfig.SERVER.collapse.set(false);
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.debrisStay.set(debris);
            IncomingConfig.SERVER.collapse.set(collapse);
        });
    }

    /** Explosions near the platform: each explosion's chosen removal positions (blocks, not air), in order. */
    private record Blast(Vec3 at, float radius, long gameTime, Set<BlockPos> blocks) {}

    private static List<Blast> recordBlasts(GameTestHelper h, double range) {
        ServerLevel level = h.getLevel();
        Vec3 c = Vec3.atCenterOf(h.absolutePos(CENTER));
        List<Blast> out = new ArrayList<>();
        Consumer<ExplosionEvent.Detonate> on = e -> {
            // radius 0: a fall's protection query (claim handlers keep positions), not a blast
            if (e.getLevel() != level || e.getExplosion().center().distanceTo(c) > range || e.getExplosion().radius() <= 0) return;
            Set<BlockPos> solid = new HashSet<>();
            for (BlockPos p : e.getAffectedBlocks()) if (!level.getBlockState(p).isAir()) solid.add(p.immutable());
            out.add(new Blast(e.getExplosion().center(), e.getExplosion().radius(), level.getGameTime(), solid));
        };
        NeoForge.EVENT_BUS.addListener(on);
        StrikeGameTests.afterTest(h, () -> NeoForge.EVENT_BUS.unregister(on));
        return out;
    }

    /** Explosion-area tickets ({@code BlastArea}: region and loading) in chunks of the area at {@code at}. */
    @SuppressWarnings("unchecked")
    private static int blastTickets(ServerLevel level, Vec3 at) {
        try {
            Field f = DistanceManager.class.getDeclaredField("tickets");
            f.setAccessible(true);
            Field key = Ticket.class.getDeclaredField("key");
            key.setAccessible(true);
            var map = (Long2ObjectMap<SortedArraySet<Ticket<?>>>) f.get(level.getChunkSource().chunkMap.getDistanceManager());
            ChunkPos c = new ChunkPos(BlockPos.containing(at));
            int n = 0;
            for (var entry : map.long2ObjectEntrySet()) {
                ChunkPos p = new ChunkPos(entry.getLongKey());
                if (Math.abs(p.x - c.x) > 4 || Math.abs(p.z - c.z) > 4) continue;
                for (Ticket<?> t : entry.getValue()) {
                    Object k = key.get(t);
                    String type = k instanceof AreaLoader.Area area ? area.type().toString() : t.getType().toString();
                    if (type.equals("incoming_blast")) n++;
                }
            }
            return n;
        } catch (ReflectiveOperationException ex) {
            throw new GameTestAssertException("cannot read tickets: " + ex);
        }
    }

    /** What a stopping server does, in its order: our strikes, then the blasts, then the falls. */
    private static void stop(ServerLevel level, BlockPos at) {
        StrikeWorld.get(level).finish(level);
        Blasts.ALL.finish();
        ua.zentix.destruction.api.Destruction.finish(level, at, 96);
    }

    private static boolean gone(BlockState s) {
        return s.isAir() || s.getBlock() instanceof BaseFireBlock;
    }

    /**
     * Removed by a surface-charge explosion: air, fire, or crater-rim soil placed at a removed position
     * ({@code Craters.dig}; platform is grass-covered dirt).
     */
    private static boolean goneOrRim(BlockState s) {
        if (gone(s)) return true;
        for (BlockState rim : GroundMaterial.DIRT.debris()) if (s.is(rim.getBlock())) return true;
        return false;
    }

    private static void useCounting(GameTestHelper h, WorkClock clock) {
        MinecraftServer server = h.getLevel().getServer();
        WorkScheduler.useImpactClock(server, clock);
        StrikeGameTests.afterTest(h, () -> WorkScheduler.useImpactClock(server, WorkScheduler.newImpactClock()));
    }

    /**
     * A salvo against the district (five Shaheds and a missile in one tick) with counting clocks: each tick uses
     * at most the total allowance plus one work unit; work spans multiple ticks; final result matches vanilla:
     * every block chosen by any explosion ({@code ExplosionEvent.Detonate}) is removed (or burning).
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_budget", skyAccess = true, manualOnly = true)
    public static void impactsStayWithinBudget(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        buildTown(h);
        WorkClock clock = WorkClock.counting(MS);
        useCounting(h, clock);
        List<Blast> blasts = recordBlasts(h, 48);
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            Warheads.detonate(level, WeaponType.DRONE, c.add(Math.cos(a) * 14, 0, Math.sin(a) * 14), null, null);
        }
        Warheads.detonate(level, WeaponType.MISSILE, c, null, null);
        long total = WorkScheduler.totalNanos();
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).impacts().isEmpty(), "impact queue: " + StrikeWorld.get(level).impacts().size());
            h.assertTrue(clock.maxTickNanos() <= total + MS, "tick " + clock.maxTickNanos() / MS + " ms with allowance " + total / MS);
            h.assertTrue(clock.ticksWorked() > 1, "all in one tick: budget does not split work (" + clock.units() + " work units)");
            // one charge detonation per strike: no secondary detonations or fireball explosion
            h.assertTrue(blasts.size() == 6, "explosions " + blasts.size());
            int blocks = 0;
            for (Blast b : blasts) {
                for (BlockPos p : b.blocks()) {
                    h.assertTrue(goneOrRim(level.getBlockState(p)), "explosion at " + b.at() + " did not remove " + p + ": " + level.getBlockState(p));
                }
                blocks += b.blocks().size();
            }
            // Shaheds burst inside houses (gases breach the room), missile in the center house
            h.assertTrue(blocks > 300, "blocks removed " + blocks);
            Incoming.LOG.info("WORKBENCH salvo: {} work units over {} ticks (up to {} per tick), explosions {}, blocks {}", clock.units(),
                    clock.ticksWorked(), clock.maxUnitsPerTick(), blasts.size(), blocks);
        });
    }

    /** A single impact with an empty queue: detonation (rays, damage, events) in the impact tick, without visual delay. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_same_tick", skyAccess = true, manualOnly = true)
    public static void impactWithEmptyQueueRunsSameTick(GameTestHelper h) {
        // the libraries count a strong charge beside the tick, in wall time a test's ticks do not wait for.
        // Not inside whenQueueEmpty: it runs from the test's list of ticks, and thousands of new entries there break the walk over it
        h.onEachTick(() -> Blasts.ALL.await(h.getLevel()));
        // the world queue is shared: strike work from previous batches may still be finishing; wait until empty
        whenQueueEmpty(h, 150, () -> {
            ServerLevel level = h.getLevel();
            // counting clocks: one work unit = 1 ms, allowance 30; detonation (start, 11 ray work units, Detonate) fits the tick
            useCounting(h, WorkClock.counting(MS));
            List<Blast> blasts = recordBlasts(h, 16);
            long t = level.getGameTime();
            Warheads.detonate(level, WeaponType.DRONE, Vec3.atBottomCenterOf(h.absolutePos(CENTER)), null, null);
            h.succeedWhen(() -> {
                h.assertFalse(blasts.isEmpty(), "no detonation");
                if (blasts.getFirst().gameTime() > t + LATE) h.fail("detonation at tick " + blasts.getFirst().gameTime() + ", impact at " + t);
            });
        });
    }

    /** Run {@code then} on the first tick when the world impact queue is empty (tick check runs before the scheduler). */
    private static void whenQueueEmpty(GameTestHelper h, int ticksLeft, Runnable then) {
        if (StrikeWorld.get(h.getLevel()).impacts().isEmpty()) {
            then.run();
            return;
        }
        if (ticksLeft <= 0) throw new GameTestAssertException("impact queue did not empty: " + StrikeWorld.get(h.getLevel()).impacts().size());
        h.runAfterDelay(1, () -> whenQueueEmpty(h, ticksLeft - 1, then));
    }

    /**
     * Order: two Shaheds in one tick; both detonate (rays, damage) during the impact tick, before block batches.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_order", skyAccess = true, manualOnly = true)
    public static void impactUnitsKeepOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        buildTown(h);
        WorkClock clock = WorkClock.counting(MS);
        useCounting(h, clock);
        List<Blast> blasts = recordBlasts(h, 48);
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        Vec3 first = c.add(-14, 0, 0), second = c.add(14, 0, 0);
        List<Vec3> starts = new ArrayList<>();
        List<Long> startTicks = new ArrayList<>();
        Consumer<ExplosionEvent.Start> onStart = e -> {
            if (e.getLevel() != level || e.getExplosion().center().distanceTo(c) > 48) return;
            starts.add(e.getExplosion().center());
            startTicks.add(level.getGameTime());
        };
        NeoForge.EVENT_BUS.addListener(onStart);
        StrikeGameTests.afterTest(h, () -> NeoForge.EVENT_BUS.unregister(onStart));
        long t = level.getGameTime();
        Warheads.detonate(level, WeaponType.DRONE, first, null, null);
        Warheads.detonate(level, WeaponType.DRONE, second, null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).impacts().isEmpty() && blasts.size() == 2, "explosions " + blasts.size());
            h.assertTrue(blasts.get(0).at().distanceTo(first) < 0.01, "first event is not the first detonation");
            h.assertTrue(starts.size() >= 2 && starts.get(0).distanceTo(first) < 0.01 && starts.get(1).distanceTo(second) < 0.01,
                    "first work units are not the Shahed detonations: " + starts);
            h.assertTrue(startTicks.get(0) <= t + 1 && startTicks.get(1).equals(startTicks.get(0)), "detonations did not start together right after the impact: " + startTicks + " (impact " + t + ")");
            h.assertTrue(clock.ticksWorked() > 1, "all in one tick: order not checked");
        });
    }

    /**
     * Server shutdown during queued work ({@code StrikeWorld.onServerStopping} → {@code UnitQueue.finish}): active
     * explosions finish immediately (blocks chosen by rays are removed), while a job in a distant unready area
     * releases it without reading it.
     */
    @GameTest(template = "range", timeoutTicks = 400, batch = "work_stop", skyAccess = true)
    public static void stopFinishesQueue(GameTestHelper h) {
        // the world queue is shared: strike work from previous batches may still be finishing; wait until empty
        whenQueueEmpty(h, 150, () -> stopFinishesQueueOnEmpty(h));
    }

    /**
     * Stop while a blast front is partly applied: the drain completes the started front (never released midway, since
     * impact work is not saved), every block its rays selected is removed.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_stop_front", skyAccess = true, manualOnly = true)
    public static void stopCompletesAStartedFront(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        whenQueueEmpty(h, 150, () -> {
            buildTown(h);
            useCounting(h, WorkClock.counting(MS));
            List<Blast> blasts = recordBlasts(h, 48);
            Warheads.detonate(level, WeaponType.MISSILE, Vec3.atBottomCenterOf(h.absolutePos(CENTER)), null, null);
            h.startSequence().thenWaitUntil(() -> {
                h.assertFalse(blasts.isEmpty(), "awaiting selection");
                var selected = blasts.getFirst().blocks();
                long removed = selected.stream().filter(p -> gone(level.getBlockState(p))).count();
                h.assertTrue(removed < selected.size(), "nothing is left of the front to finish");
            }).thenExecute(() -> {
                var selected = blasts.getFirst().blocks();
                var impacts = StrikeWorld.get(level).impacts();
                stop(level, h.absolutePos(CENTER));
                long intact = selected.stream().filter(p -> !goneOrRim(level.getBlockState(p))).count();
                h.assertTrue(impacts.isEmpty() && intact == 0, "stop left " + intact + " of " + selected.size() + " selected blocks of a started front");
                StrikeWorld.get(level).dropAll(level);
            }).thenSucceed();
        });
    }

    private static void stopFinishesQueueOnEmpty(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        buildTown(h);
        WorkClock clock = WorkClock.counting(MS);
        useCounting(h, clock);
        List<Blast> blasts = recordBlasts(h, 48);
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        Vec3 far = c.add(0, 0, 5200);
        h.assertFalse(Terrain.readyAround(level, far, 32), "distant area already loaded");
        Warheads.detonate(level, WeaponType.MISSILE, c, null, null);
        Warheads.detonate(level, WeaponType.DRONE, far, null, null);
        h.runAfterDelay(1, () -> {
            stop(level, h.absolutePos(CENTER));
            h.assertFalse(blasts.isEmpty(), "no detonation");
            h.assertTrue(StrikeWorld.get(level).impacts().isEmpty(), "queue not empty after shutdown");
            for (Blast b : blasts) {
                // crater rim (Craters.dig, also completed by shutdown) can occupy removed positions through random whole-block addition
                for (BlockPos p : b.blocks()) h.assertTrue(goneOrRim(level.getBlockState(p)), "not destroyed: " + p + " (" + level.getBlockState(p) + ") from explosion at " + b.at());
            }
            h.assertFalse(Terrain.readyAround(level, far, 32), "distant area loaded synchronously");
            // shutdown without actually stopping: strike timelines (secondary missiles, distant Shahed) must not affect other tests
            StrikeWorld.get(level).dropAll(level);
            h.succeed();
        });
    }

    /**
     * Connecting blocks: removing an inner batch changes outer neighbors' properties (fence, wall and pane lose
     * a neighbor, stairs change shape, leaves change distance), but they remain the same blocks, selected by rays
     * and therefore removed.
     */
    @GameTest(template = "range", timeoutTicks = 12000, batch = "work_connected", skyAccess = true, manualOnly = true)
    public static void portionTakesReshapedNeighbours(GameTestHelper h) {
        // the site is shared with earlier batches: their collapse rubble (queued or still falling) would land in this blast
        whenSettled(h, 150, () -> portionTakesReshapedNeighboursOnSettled(h));
    }

    /** {@link #whenQueueEmpty}, and no falling block over the site (rubble of an earlier batch's collapse still in the air). */
    private static void whenSettled(GameTestHelper h, int ticksLeft, Runnable then) {
        whenQueueEmpty(h, ticksLeft, () -> {
            var site = new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(80, 256, 80);
            if (h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, site).isEmpty()) then.run();
            else if (ticksLeft <= 0) throw new GameTestAssertException("falling blocks over the site did not land");
            else h.runAfterDelay(1, () -> whenSettled(h, ticksLeft - 1, then));
        });
    }

    private static void portionTakesReshapedNeighboursOnSettled(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        explosionOnly(h);
        BlockPos c = h.absolutePos(CENTER);
        BlockState[] rows = {Blocks.OAK_FENCE.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(),
                Blocks.COBBLESTONE_WALL.defaultBlockState(), Blocks.IRON_BARS.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState()};
        // rows through the center along x and z; neighbors connect (flag 3: shape updates)
        for (int i = -20; i <= 20; i++) {
            for (int y = 0; y < rows.length; y++) {
                level.setBlock(c.offset(i, y, 1), rows[y], 3);
                level.setBlock(c.offset(1, y, i), rows[y], 3);
            }
        }
        WorkClock clock = WorkClock.counting(MS);
        useCounting(h, clock);
        List<Blast> blasts = recordBlasts(h, 48);
        Warheads.detonate(level, WeaponType.MISSILE, Vec3.atBottomCenterOf(c), null, null);
        h.succeedWhen(() -> {
            h.assertTrue(!blasts.isEmpty() && StrikeWorld.get(level).idle(), "queue not empty");
            int connected = 0;
            for (Blast b : blasts) {
                for (BlockPos p : b.blocks()) {
                    BlockState now = level.getBlockState(p);
                    h.assertTrue(goneOrRim(now), "selected by rays but not removed: " + p + " " + now + " (explosion at " + b.at() + ")");
                }
            }
            for (BlockPos p : blasts.getFirst().blocks()) if (Math.abs(p.getX() - c.getX()) <= 1 || Math.abs(p.getZ() - c.getZ()) <= 1) connected++;
            // missile-charge wave breaks light and brittle rows over meters (masonry and bars closer); multiple batches
            h.assertTrue(connected > 24, "rays touched too few rows (" + connected + "): no outer batches");
        });
    }

    /**
     * Explosion near an assembled Sable craft: the hull goes with the wave that reaches the body behind it (a craft shades
     * nothing, blast.md), half a second later at most on a slow server, not after the whole world front ends.
     * The wave reaching the body is its blast-wind throw or its damage: whether a hit body loses health is the injury
     * law's per-body fate ({@code BlastBody.fate}, from the body's random UUID), and a lucky pig lost nothing (local repro).
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_craft", skyAccess = true, manualOnly = true)
    public static void craftBlocksGoRightAfterDamage(GameTestHelper h) {
        if (!ModList.get().isLoaded("sable")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        BlockPos base = CENTER.offset(3, 0, -2);
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) h.setBlock(base.offset(x, y, z), Blocks.OAK_PLANKS);
        BlockPos a = h.absolutePos(base), b = h.absolutePos(base.offset(2, 2, 4));
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withPermission(4)
                .withSuppressedOutput(), String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        // the craft stays where it was assembled: Sable makes the ground under a new craft solid beside the tick, and on a loaded machine the craft sinks
        // into it meanwhile, is thrown out or falls through, so the charge would meet it anywhere
        CraftLauncherGameTests.command(level, "sable paused true", true);
        StrikeGameTests.afterTest(h, () -> CraftLauncherGameTests.command(level, "sable paused false", true));
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        List<BlockPos> plot = new ArrayList<>();
        String[] stood = {""};
        long[] at = {-1}, damaged = {-1}, detonatedAt = {-1}, tickAt = {System.nanoTime()};
        var body = new net.minecraft.world.entity.animal.Pig(net.minecraft.world.entity.EntityType.PIG, level) {
            @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
                if (source.is(ua.zentix.incoming.registry.ModDamageTypes.STRIKE)) {
                    damaged[0] = level.getGameTime();
                }
                return super.hurt(source, amount);
            }

            @Override public void push(double x, double y, double z) {
                // the wave's throw (BlastBody.hit): reached the body even when its fate spared it any damage
                if (at[0] >= 0 && damaged[0] < 0) {
                    damaged[0] = level.getGameTime();
                }
                super.push(x, y, z);
            }
        };
        body.setPos(c.add(7, 1, 0));
        body.setNoAi(true);
        body.setNoGravity(true);
        level.addFreshEntity(body);
        Consumer<ExplosionEvent.Detonate> onBlast = e -> {
            if (e.getLevel() != level || e.getExplosion().center().distanceTo(c) > 1.001) return;
            // Keep the first (world) event as the reference, never reset it to the craft's own event.
            if (at[0] < 0) at[0] = level.getGameTime();
        };
        List<String> left = new ArrayList<>();
        boolean[] checked = {false};
        // per tick from the detonation until the body is reached: hull blocks standing, body seen from the blast
        List<String> trace = new ArrayList<>();
        Consumer<ServerTickEvent.Post> afterScheduler = e -> {
            if (detonatedAt[0] >= 0 && damaged[0] < 0 && trace.size() < 40) trace.add((level.getGameTime() - detonatedAt[0]) + ":"
                    + plot.stream().filter(p -> !level.getBlockState(p).isAir()).count() + "/"
                    + String.format(Locale.ROOT, "%.2f", net.minecraft.world.level.Explosion.getSeenPercent(c.add(0, 1 + 1e-5, 0), body)));
            if (damaged[0] < 0 || checked[0]) return;
            if (level.getGameTime() < damaged[0] + 10) return;
            checked[0] = true;
            for (BlockPos p : plot) if (!level.getBlockState(p).isAir()) left.add(p + " " + level.getBlockState(p));
        };
        NeoForge.EVENT_BUS.addListener(onBlast);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, afterScheduler);
        StrikeGameTests.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(onBlast);
            NeoForge.EVENT_BUS.unregister(afterScheduler);
        });
        int[] waited = {0};
        h.onEachTick(() -> {
            // at the pace of the game: the laws are counted beside the tick, and a test server makes hundreds of ticks a second
            RuinBackgroundGameTests.gamePace(tickAt);
            // Sable need not finish assembly in the same tick: explode once the platform beneath the craft is empty
            if (at[0] >= 0 || waited[0]++ != 5) return;
            h.assertTrue(level.getBlockState(a).isAir(), "craft not assembled: " + level.getBlockState(a));
            WorkScheduler.useImpactClock(level.getServer(), WorkClock.counting(MS));
            h.assertTrue(net.minecraft.world.level.Explosion.getSeenPercent(c.add(0, 1 + 1e-5, 0), body) == 0,
                    "craft does not initially shield the body");
            for (var sub : Craft.near(level, c, 10)) {
                var box = Craft.plotBox(sub);
                for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
                    if (!level.getBlockState(p).isAir()) plot.add(p.immutable());
            }
            h.assertTrue(plot.size() == 45, "hull blocks " + plot.size());
            stood[0] = "charge at " + c + ", craft " + Craft.near(level, c, 10).stream().map(s -> s.boundingBox().toMojang()).toList();
            detonatedAt[0] = level.getGameTime();
            Warheads.detonate(level, WeaponType.MISSILE, c, null, null);
        });
        StrikeGameTests.afterTest(h, () -> WorkScheduler.useImpactClock(level.getServer(), WorkScheduler.newImpactClock()));
        h.succeedWhen(() -> {
            // the state that names a failure: whether the blast ran, the hull went and the body could still be reached
            if (!checked[0] || damaged[0] < at[0]) h.fail("body behind hull did not receive this wave: detonated at "
                    + detonatedAt[0] + ", world blast " + (at[0] < 0 ? "none" : "at " + at[0]) + ", reached the body " + (damaged[0] < 0 ? "never" : "at " + damaged[0])
                    + ", now " + level.getGameTime() + ", strike idle " + StrikeWorld.get(level).idle() + ", craft blocks " + plot.size()
                    + ", still standing " + plot.stream().filter(p -> !level.getBlockState(p).isAir()).count() + ", body "
                    + (body.isAlive() ? "alive" : "dead") + " at " + body.position() + ", seen from the blast "
                    + net.minecraft.world.level.Explosion.getSeenPercent(c.add(0, 1 + 1e-5, 0), body) + ", per tick (hull standing/seen) " + trace);
            // a missile's charge three blocks from a hull of planks leaves little of it: some of the far row
            h.assertTrue(left.size() <= plot.size() / 3, left.size() + " craft blocks stand half a second after the wave (detonated at " + detonatedAt[0] + ", reached the body at " + damaged[0]
                    + ", " + stood[0] + ", per tick (hull standing/seen) " + trace + "): " + left);
        });
    }

    /**
     * The mod explosion removes POIs absent from world POI data (a map city pasted without {@code setBlock}), without
     * PoiSection "never registered" errors or stale records at removed positions. Villager workstations come in pairs
     * within a section: one placed through the world (recorded), the other directly into the section (unrecorded).
     * Vanilla logs the error only when the section already has POI data: on chunk load it scans a section without
     * data and registers everything; removal from a section without data is silent.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_poi_blast", skyAccess = true, manualOnly = true)
    public static void poiInBlastStaysConsistent(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = CENTER.above(2);
        BlockState[] poi = {Blocks.COMPOSTER.defaultBlockState(), Blocks.CARTOGRAPHY_TABLE.defaultBlockState(),
                Blocks.SMITHING_TABLE.defaultBlockState(), Blocks.LOOM.defaultBlockState(), Blocks.FLETCHING_TABLE.defaultBlockState()};
        List<BlockPos> registered = new ArrayList<>(), bare = new ArrayList<>();
        for (int i = 0; i < poi.length; i++) {
            BlockPos b = h.absolutePos(c.offset(i - 2, 0, 1)), r = (b.getY() & 15) < 15 ? b.above() : b.below();
            level.setBlock(r, poi[i], 3);
            LevelChunk chunk = level.getChunkAt(b);
            chunk.getSection(chunk.getSectionIndex(b.getY())).setBlockState(b.getX() & 15, b.getY() & 15, b.getZ() & 15, poi[i], false);
            registered.add(r);
            bare.add(b);
        }
        // both bed halves bypass POI data: the explosion-removed foot removes the head (the POI) through a shape update
        // outside the block-removal code (in a city, neighboring POI pairs on building floors). Removal order is random;
        // among six beds, at least one foot almost always goes before its head (1 − 1/64)
        List<BlockPos> heads = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            BlockPos foot = h.absolutePos(c.offset(i - 3, 0, -2)), head = foot.south();
            for (BlockPos p : List.of(foot, head)) {
                BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH)
                        .setValue(BedBlock.PART, p == head ? BedPart.HEAD : BedPart.FOOT);
                LevelChunk chunk = level.getChunkAt(p);
                chunk.getSection(chunk.getSectionIndex(p.getY())).setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, bed, false);
            }
            heads.add(head);
            bare.add(head);
        }
        int[] errors = {0};
        var logger = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getLogger(PoiSection.class.getName());
        var counter = new org.apache.logging.log4j.core.appender.AbstractAppender("incoming-poi-blast-errors", null, null, true,
                org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent e) {
                if (e.getLevel().isMoreSpecificThan(org.apache.logging.log4j.Level.ERROR)) errors[0]++;
            }
        };
        counter.start();
        logger.addAppender(counter);
        StrikeGameTests.afterTest(h, () -> {
            logger.removeAppender(counter);
            counter.stop();
        });
        h.runAfterDelay(2, () -> {
            // POI additions through the world run as a server task; by this tick they are recorded
            for (BlockPos p : registered) h.assertTrue(level.getPoiManager().getType(p).isPresent(), "setup: not recorded " + p.toShortString());
            for (BlockPos p : bare) h.assertTrue(level.getPoiManager().getType(p).isEmpty(), "setup: recorded " + p.toShortString());
            Charge probe = Charge.at(level, Vec3.atCenterOf(h.absolutePos(c)), 65);
            long[] doneAt = {-1};
            h.succeedWhen(() -> {
                h.assertTrue(probe.done(), "explosion running");
                if (doneAt[0] < 0) doneAt[0] = level.getGameTime();
                // POI-data removal runs as a server task after the block changes
                h.assertTrue(level.getGameTime() >= doneAt[0] + 2, "waiting for server tasks");
                h.assertTrue(errors[0] == 0, "PoiSection errors: " + errors[0]);
                for (BlockPos p : bare) h.assertTrue(gone(level.getBlockState(p)), "not destroyed: " + p.toShortString() + " " + level.getBlockState(p));
                for (BlockPos p : heads) h.assertTrue(gone(level.getBlockState(p.north())), "bed foot not removed: " + p.north().toShortString());
                for (BlockPos p : registered) h.assertTrue(gone(level.getBlockState(p)), "not destroyed: " + p.toShortString());
                for (BlockPos p : bare) h.assertTrue(level.getPoiManager().getType(p).isEmpty(), "POI record remains " + p.toShortString());
                for (BlockPos p : registered) h.assertTrue(level.getPoiManager().getType(p).isEmpty(), "POI record remains " + p.toShortString());
            });
        });
    }

    /**
     * What a charge breaks leaves few items, in heaps, whatever {@code tntExplosionDropDecay} says (off by default): with an item for every block
     * a salvo of 30 left thousands of them, two thirds of the server thread while ticking.
     * Eight walls of planks 8×15 with a ton of TNT among them; removed blocks are counted across the whole blast box, platform floor included.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_drop_decay", skyAccess = true, manualOnly = true)
    public static void blastDropsDecay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_TNT_EXPLOSION_DROP_DECAY);
        boolean was = rule.get();
        rule.set(false, level.getServer());
        StrikeGameTests.afterTest(h, () -> rule.set(was, level.getServer()));
        for (BlockPos p : BlockPos.betweenClosed(CENTER.offset(-7, 1, -7), CENTER.offset(7, 8, 7))) {
            if ((p.getX() - CENTER.getX() & 1) != 0) level.setBlock(h.absolutePos(p), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos lo = h.absolutePos(CENTER.offset(-24, -11, -24)), hi = h.absolutePos(CENTER.offset(24, 24, 24));
        int before = solid(level, lo, hi);
        Charge blast = Charge.at(level, Vec3.atCenterOf(h.absolutePos(CENTER.above(4))), 1000);
        boolean[] logged = {false};
        h.succeedWhen(() -> {
            h.assertTrue(blast.done(), "explosion running");
            int removed = before - solid(level, lo, hi), items = 0, heaps = 0;
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(Vec3.atLowerCornerOf(lo), Vec3.atLowerCornerOf(hi.offset(1, 1, 1))).inflate(8))) {
                items += e.getItem().getCount();
                heaps++;
            }
            if (!logged[0]) Incoming.LOG.info("BLASTDROPS a ton of TNT: {} blocks removed, {} items dropped in {} heaps", removed, items, heaps);
            logged[0] = true;
            h.assertTrue(removed >= 500, "explosion removed too few: " + removed);
            h.assertTrue(items > 0, "nothing dropped: decay is not drop cancellation");
            h.assertTrue(items * 3 <= removed && heaps * 10 <= removed, "dropped " + items + " items in " + heaps + " heaps for " + removed + " removed blocks");
        });
    }

    private static int solid(ServerLevel level, BlockPos lo, BlockPos hi) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) if (!level.getBlockState(p).isAir()) n++;
        return n;
    }

    /**
     * A job with an unready area waits without reading it (otherwise the chunk would load within the tick); later jobs
     * proceed. A distant detonation and one on the platform: the latter runs in the impact tick, the former when its area
     * finishes loading. As in {@link #impactWithEmptyQueueRunsSameTick}, empty previous-batch queue and counting clocks:
     * otherwise "in the impact tick" depends on machine speed (CI third batch after server start: up to 57 ms per ray work unit).
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_unready", skyAccess = true, manualOnly = true)
    public static void unitSkipsUnreadyChunk(GameTestHelper h) {
        whenQueueEmpty(h, 150, () -> {
            useCounting(h, WorkClock.counting(MS));
            ServerLevel level = h.getLevel();
            Vec3 near = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
            Vec3 far = near.add(0, 0, -5200);
            double area = 32;
            h.assertFalse(Terrain.readyAround(level, far, area), "distant area already loaded");
            int[] nearN = {0}, farN = {0};
            Consumer<ExplosionEvent.Detonate> count = e -> {
                if (e.getLevel() != level) return;
                if (e.getExplosion().center().distanceTo(near) < 24) nearN[0]++;
                if (e.getExplosion().center().distanceTo(far) < 24) farN[0]++;
            };
            boolean[] checked = {false};
            long t = level.getGameTime();
            Consumer<ServerTickEvent.Post> afterScheduler = e -> {
                Blasts.ALL.await(level);
                if (checked[0] || nearN[0] < 1 && level.getGameTime() <= t + LATE) return;
                checked[0] = true;
                // nearby job done, distant job waiting, area not loaded synchronously
                if (nearN[0] < 1) h.fail("platform detonation did not run right after the impact");
                if (farN[0] != 0) h.fail("distant detonation ran in an unready area");
                if (Terrain.readyAround(level, far, area)) h.fail("distant area loaded in the impact tick");
            };
            NeoForge.EVENT_BUS.addListener(count);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, afterScheduler);
            StrikeGameTests.afterTest(h, () -> {
                NeoForge.EVENT_BUS.unregister(count);
                NeoForge.EVENT_BUS.unregister(afterScheduler);
            });
            Warheads.detonate(level, WeaponType.DRONE, far, null, null);
            Warheads.detonate(level, WeaponType.DRONE, near, null, null);
            h.runAfterDelay(LATE + 2, () -> {
                for (int cx = Mth.floor(far.x - area) >> 4; cx <= Mth.floor(far.x + area) >> 4; cx++)
                    for (int cz = Mth.floor(far.z - area) >> 4; cz <= Mth.floor(far.z + area) >> 4; cz++) level.getChunk(cx, cz);
            });
            h.succeedWhen(() -> {
                h.assertTrue(checked[0], "scheduler tick did not run");
                h.assertTrue(farN[0] >= 1, "distant detonation still missing after area load");
                h.assertTrue(StrikeWorld.get(level).idle(), "impact queue not empty");
                // timeline and queued jobs held the area; released once all holders release it
                h.assertTrue(blastTickets(level, far) == 0, "distant area tickets remain: " + blastTickets(level, far));
            });
        });
    }

    /**
     * Blackout and salvo in the same ticks (counting clocks for both lanes): while blackout has work, impacts take
     * at most 2/3 of the total allowance plus one work unit, and blackout runs its own work units; the whole tick
     * uses at most the total allowance plus one work unit per lane.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "work_lanes", skyAccess = true, manualOnly = true)
    public static void lanesShareTick(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        buildTown(h);
        WorkClock impact = WorkClock.counting(MS), grid = WorkClock.counting(MS);
        useCounting(h, impact);
        Blackouts.useClock(server, grid);
        long total = WorkScheduler.totalNanos();
        boolean[] gridBusy = {false}, impacted = {false};
        int[] shared = {0}, gridWorked = {0}, more = {0};
        List<String> over = new ArrayList<>();
        Consumer<ServerTickEvent.Pre> before = e -> gridBusy[0] = Blackouts.pending(server);
        Consumer<ServerTickEvent.Post> after = e -> {
            long used = impact.usedThisTickNanos() + grid.usedThisTickNanos();
            if (impact.workedThisTick() && used > total + 2 * MS) over.add("tick " + used / MS + " ms");
            if (impact.workedThisTick()) impacted[0] = true;
            if (!gridBusy[0] || !impact.workedThisTick()) return;
            shared[0]++;
            if (grid.workedThisTick()) gridWorked[0]++;
            if (impact.usedThisTickNanos() > total * 2 / 3 + MS) over.add("impacts " + impact.usedThisTickNanos() / MS + " ms during blackout");
        };
        NeoForge.EVENT_BUS.addListener(before);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, after);
        StrikeGameTests.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(before);
            NeoForge.EVENT_BUS.unregister(after);
            Blackouts.useClock(server, Blackouts.newClock());
            Blackouts.restore(level, null, 0, 0);
        });
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(CENTER));
        h.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 5; i++) {
                        double a = i * Math.PI * 2 / 5;
                        Warheads.testDetonate(level, WeaponType.DRONE, c.add(Math.cos(a) * 14, 0, Math.sin(a) * 14), null, i);
                    }
                    Warheads.testDetonate(level, WeaponType.MISSILE, c, null, 5);
                })
                // the charges are counted off the server thread first, a different time on every machine: the lights go out into the work that follows
                .thenWaitUntil(() -> h.assertTrue(impacted[0], "impacts have no work"))
                .thenExecute(() -> Blackouts.blackout(level, c, 200, 2, -1))
                .thenWaitUntil(() -> {
                    boolean idle = StrikeWorld.get(level).idle();
                    // on some machines the salvo's work is over by then: another strike, until both have worked in one tick
                    if (idle && shared[0] == 0) {
                        if (!Blackouts.pending(server)) Blackouts.blackout(level, c, 200, 2, -1);
                        Warheads.testDetonate(level, WeaponType.DRONE, c.add(more[0] % 5 * 6 - 12, 0, 18), null, 6 + more[0]++);
                    }
                    h.assertTrue(idle && shared[0] > 0, "strikes unfinished, or salvo and blackout never ran in the same tick: " + more[0] + " more strikes");
                })
                .thenExecute(() -> {
                    h.assertTrue(over.isEmpty(), "over budget: " + over);
                    h.assertTrue(shared[0] > 0, "salvo and blackout never ran in the same tick");
                    h.assertTrue(gridWorked[0] > 0, "blackout ran no work unit in any shared tick (" + shared[0] + " ticks)");
                    Incoming.LOG.info("WORKBENCH lanes: {} shared ticks, blackout worked in {}", shared[0], gridWorked[0]);
                })
                .thenSucceed();
    }
}
