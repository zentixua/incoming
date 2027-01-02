package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.gametest.RuinBackgroundGameTests;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.util.RegionFiles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Ruins a strike in flight works out from chunks on disk ({@link NuclearPrep}): what is read, kept, tried again, and in which order. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PrepFarGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_prep_far", Comparator.comparingLong(ChunkPos::toLong));
    private static final int REACH = RuinPlanner.REACH;

    private PrepFarGameTests() {}

    /** Zone of single saved chunks in ground never generated: no window is whole, and no snapshot stays once every window is passed. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_edge", skyAccess = true, manualOnly = true)
    public static void worldEdgeKeepsNoSnapshots(GameTestHelper h) {
        Flight f = new Flight(h, 13000, 4);
        ChunkPos t = f.target;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) if (Math.max(Math.abs(dx), Math.abs(dz)) > 4 && (dx + dz) % 2 == 0) f.save(new ChunkPos(t.x + dx, t.z + dz));
        f.run(() -> {
            if (!f.finished()) return;
            int kept = 0;
            for (long k : ((Long2ObjectMap<?>) field(f.ruins, "shots")).keySet()) {
                if (level(h).getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)) != null) continue;
                kept++;
            }
            Incoming.LOG.info("PREPFAR edge: snapshots taken from disk {}, kept {}, unread {}", field(f.prep, "diskShots"), kept, f.unread().size());
            h.assertTrue(f.unread().size() > 20, "no edge of the world in the zone: unread " + f.unread().size());
            h.assertTrue(kept == 0, kept + " snapshots kept that no plan will read");
            h.succeed();
        });
    }

    /** Settlement trims snapshots each tick while the threads are busy: the window whose turn has come stays. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_trim", skyAccess = true, manualOnly = true)
    public static void awaitedWindowOutlivesTrimming(GameTestHelper h) {
        Flight f = new Flight(h, 15000, 8);
        int[] seen = {0};
        f.run(() -> {
            if (f.ruins.tasks() == 0) f.ruins.jamForTest(2 * RuinWorkers.capacity());
            if (f.next() >= f.order().length) return;
            long c = f.order()[f.next()];
            for (ChunkPos k : square(new ChunkPos(c), REACH)) if (!f.ruins.shotAvailable(level(h), k.toLong())) return;
            WorkClock clock = WorkClock.counting(1);
            clock.start(1_000_000);
            f.ruins.trimShots(Long.MAX_VALUE, clock);
            int lost = 0;
            for (ChunkPos k : square(new ChunkPos(c), REACH)) if (!f.ruins.shotAvailable(level(h), k.toLong())) lost++;
            h.assertTrue(lost == 0, lost + " snapshots of the awaited window trimmed: it would be read again and again");
            if (++seen[0] >= 5) h.succeed();
        });
    }

    /** A chunk first looked at before it was whole on disk, then saved: the windows round it get plans, and it is not read before that. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_saved", skyAccess = true, manualOnly = true)
    public static void savedChunkGivesItsWindowsPlans(GameTestHelper h) {
        late(h, 17000, false);
    }

    /** The same chunk loaded into the world instead. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_loaded", skyAccess = true, manualOnly = true)
    public static void loadedChunkGivesItsWindowsPlans(GameTestHelper h) {
        late(h, 19000, true);
    }

    private static void late(GameTestHelper h, int away, boolean load) {
        Flight f = new Flight(h, away, 10);
        ServerLevel level = level(h);
        ChunkPos late = new ChunkPos(f.target.x + 7, f.target.z);
        LevelChunk chunk = level.getChunk(late.x, late.z);
        CompoundTag whole = ChunkSerializer.write(level, chunk), part = whole.copy();
        part.putString("Status", "minecraft:features");
        f.beforeLaunch = () -> RegionFiles.write(level, late, part);
        int[] stage = {0}, quiet = {0};
        f.run(() -> {
            if (stage[0] == 0) {
                if (!f.finished()) return;
                h.assertTrue(f.unread().contains(late.toLong()), "the unfinished chunk was read");
                h.assertTrue(((LongSet) field(f.prep, "reading")).isEmpty(), "the chunk is read again with nothing new on disk");
                if (++quiet[0] < 50) return;
                if (load) level.getChunkSource().addRegionTicket(HELD, late, 0, late);
                else {
                    NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, level, whole));
                    RegionFiles.write(level, late, whole);
                }
                stage[0] = 1;
            }
            for (ChunkPos c : square(late, 1)) if (f.inZone(c) && !f.plans().containsKey(c.toLong())) return;
            f.log(load ? "loaded" : "saved");
            h.assertTrue((int) field(f.prep, "farSkipped") >= 0, "skipped chunks counted below nothing");
            h.succeed();
        });
    }

    /** In memory only between two looks of the near preparation, when the disk cursor passed: planned from disk afterwards. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_brief", skyAccess = true, manualOnly = true)
    public static void brieflyLoadedChunksArePlanned(GameTestHelper h) {
        // so far out that the launch's square at the target keeps none of it: it leaves memory whole
        Flight f = new Flight(h, 21000, 4);
        f.scale = 0.9;
        ChunkPos patch = new ChunkPos(f.target.x + 21, f.target.z);
        for (ChunkPos c : square(patch, 3)) {
            f.save(c);
            f.held.add(c);
        }
        int[] stage = {0};
        f.onPrep = p -> {
            if (((long[]) field(p, "order")).length > 0) throw new IllegalStateException("the first look is over");
            set(p, "nextRefresh", Long.MAX_VALUE);
        };
        f.run(() -> {
            if (stage[0] == 0) {
                h.assertTrue(f.order().length == 0 || f.inZone(patch), "the patch is outside the zone");
                if (f.next() == 0 || f.next() < f.order().length && f.distance(f.order()[f.next()]) < f.distance(patch.toLong()) + 24) return;
                f.release();
                stage[0] = 1;
            }
            if (!f.gone()) return;
            for (ChunkPos c : square(patch, 1)) if (!f.plans().containsKey(c.toLong())) return;
            f.log("brief");
            h.succeed();
        });
    }

    /** Chunks the near preparation gave up are nearer than the rest of the zone and are planned before it. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_order", skyAccess = true, manualOnly = true)
    public static void givenUpChunksGoInWaveOrder(GameTestHelper h) {
        Flight f = new Flight(h, 23000, 10);
        f.hold(8);
        int[] stage = {0};
        List<Long> done = new ArrayList<>();
        f.run(() -> {
            if (stage[0] == 0) {
                if (f.ruins.tasks() == 0) f.ruins.jamForTest(2 * RuinWorkers.capacity());
                if (f.order().length == 0 || f.next() == 0) return;
                f.release();
                stage[0] = 1;
            } else if (stage[0] == 1) {
                if (!f.gone()) return;
                // one plan at a time
                f.ruins.cancelTasks();
                f.ruins.jamForTest(2 * RuinWorkers.capacity() - 1);
                stage[0] = 2;
            } else {
                for (long c : f.plans().keySet()) if (!done.contains(c)) done.add(c);
                int near = 0, far = 0;
                for (long c : done) {
                    double at = f.distance(c);
                    if (new ChunkPos(c).getChessboardDistance(f.target) > 4 && at < 90) near++;
                    if (at > 110) far++;
                }
                if (near < 20) return;
                Incoming.LOG.info("PREPFAR order: {} given-up chunks planned, {} chunks farther out before them, cursor {} of {}", near, far, f.next(), f.order().length);
                h.assertTrue(far <= 5, far + " farther chunks were planned before the given-up ones");
                h.succeed();
            }
        });
    }

    /** Chunks the world unloads during a flight, out of the strike's reach: the preparation does and remembers nothing for them. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_elsewhere", skyAccess = true, manualOnly = true)
    public static void unloadsElsewhereCostNothing(GameTestHelper h) {
        Flight f = new Flight(h, 27000, 4);
        f.run(() -> {
            if (f.order().length == 0) return;
            NuclearPrep prep = NuclearWorld.get(level(h)).prep();
            LongSet given = (LongSet) field(f.ruins, "planned");
            double reach = ((Detonation) field(f.prep, "geometry")).ruinRadius();
            ChunkPos near = f.target;
            while (f.inZone(near)) near = new ChunkPos(near.x + 1, near.z);
            // past the ring marked at the start, still in reach
            near = new ChunkPos(near.x + 3 * REACH, near.z);
            h.assertTrue(f.distance(near.toLong()) < reach - 32 && !given.contains(near.toLong()), "setup: no unmarked chunk in reach past the heavy zone");
            prep.forget(near.toLong(), NuclearWorld.get(level(h)).scars());
            h.assertTrue(given.contains(near.toLong()), "a chunk in reach past the heavy zone is still expected to have a plan");
            int before = given.size();
            for (int i = 0; i < 1000; i++) prep.forget(ChunkPos.asLong(near.x + (int) (reach / 16) + 100 + i, near.z), NuclearWorld.get(level(h)).scars());
            h.assertTrue(given.size() == before, "remembered " + (given.size() - before) + " of 1000 chunks out of the strike's reach");
            h.succeed();
        });
    }

    /** Chunks given up in flight and ruined after all: the plan of one drops no snapshot that a neighbour's window waits with. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_given_up", skyAccess = true, manualOnly = true)
    public static void givenUpChunksKeepTheirWindows(GameTestHelper h) {
        ServerLevel level = level(h);
        // the windows are read in wall time
        StrikeGameTests.gameSpeed(h);
        ChunkPos t = PrepUnloadGameTests.site(h, 29000);
        for (ChunkPos c : square(t, 4 + REACH)) RegionFiles.write(level, c, ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, c, 64)));
        RuinContext ctx = new RuinContext(level, new Detonation(NuclearEvents.get(level).nextId(), new Vec3(t.getMiddleBlockX() + 100, 65, t.getMiddleBlockZ()), 65, 7, true,
                level.getGameTime() - 10000, 0, 0, 20000, 42, 0.1f, false, 1, 0, false));
        for (ChunkPos c : square(t, 4 + 2 * REACH)) ctx.noPlan(c.toLong());
        List<ChunkPos> todo = new ArrayList<>(square(t, 4)), open = new ArrayList<>();
        int all = todo.size();
        int[] again = {0}, plans = {0};
        LongOpenHashSet whole = new LongOpenHashSet();
        h.onEachTick(() -> {
            while (open.size() < 8 && !todo.isEmpty()) open.add(todo.removeFirst());
            for (ChunkPos c : open) {
                int missing = ctx.requestWindow(level, c);
                if (missing == 0) whole.add(c.toLong());
                else if (whole.remove(c.toLong())) again[0]++;
            }
            // one plan a tick, once all windows open are whole
            if (whole.size() == open.size() && !open.isEmpty()) {
                ChunkPos c = open.removeFirst();
                whole.remove(c.toLong());
                ctx.planned(c);
                plans[0]++;
            }
            if (plans[0] < all) return;
            Incoming.LOG.info("PREPFAR given up: {} plans, {} chunks read from disk for them, windows read again {}", all, ctx.windowReads, again[0]);
            h.assertTrue(again[0] == 0, again[0] + " whole windows lost their snapshots to a neighbour's plan and were read again");
            h.succeed();
        });
    }

    /**
     * A chunk's background plan fails: its ruins will be built on the spot after the wave, and until then the snapshots of its window
     * wait for nothing. When the plan was one from disk, the near preparation tries the chunk once more, and that fails too.
     */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "nuke_prep_far_failed", skyAccess = true, manualOnly = true)
    public static void failedPlansKeepNoSnapshots(GameTestHelper h) {
        Flight f = new Flight(h, 25000, 10);
        long[] chunk = {ChunkPos.INVALID_CHUNK_POS};
        int[] failures = {0}, wanted = {2};
        f.run(() -> {
            LongArrayList near = (LongArrayList) field(f.prep, "submitted"), all = new LongArrayList((LongArrayList) field(f.prep, "farRunning"));
            if (failures[0] > 0) all.clear();
            all.addAll(near);
            for (long c : all) {
                // the square the launch keeps at the target: seen by both preparations
                if (failures[0] >= wanted[0] || !f.ruins.running(c) || (failures[0] == 0 ? new ChunkPos(c).getChessboardDistance(f.target) > 2 : c != chunk[0])) continue;
                if (near.contains(c)) wanted[0] = failures[0] + 1;
                f.ruins.failForTest(c);
                chunk[0] = c;
                failures[0]++;
                break;
            }
            // every other chunk has its plan: nothing else reads the window
            if (!f.finished() || !near.isEmpty() || !((java.util.Collection<?>) field(f.prep, "left")).isEmpty() || f.plans().size() < f.order().length - 1) return;
            h.assertTrue(failures[0] > 0, "no plan failed");
            h.assertTrue(f.ruins.failed(chunk[0]) && !f.plans().containsKey(chunk[0]), "the plan did not fail");
            int kept = 0;
            for (ChunkPos k : square(new ChunkPos(chunk[0]), REACH)) if (f.ruins.hasShot(k.toLong())) kept++;
            f.log("failed " + failures[0] + " times");
            h.assertTrue(kept == 0, kept + " snapshots wait for a plan that failed");
            if (failures[0] == wanted[0]) h.succeed();
        });
    }

    private static ServerLevel level(GameTestHelper h) {
        return h.getLevel();
    }

    private static List<ChunkPos> square(ChunkPos c, int r) {
        return ChunkPos.rangeClosed(c, r).toList();
    }

    private interface Step {
        void run() throws ReflectiveOperationException;
    }

    private interface OnPrep {
        void accept(Object prep) throws ReflectiveOperationException;
    }

    /** A 1 kt strike in flight at a target far from everything, whose saved ground is a square round it. */
    private static final class Flight {
        final GameTestHelper h;
        final ServerLevel level;
        final ChunkPos target;
        final List<ChunkPos> saved = new ArrayList<>(), held = new ArrayList<>();
        Runnable beforeLaunch = () -> {};
        OnPrep onPrep = p -> {};
        Object prep;
        RuinContext ruins;
        int id;
        boolean unloading;

        Flight(GameTestHelper h, int away, int saved) {
            this.h = h;
            level = h.getLevel();
            target = PrepUnloadGameTests.site(h, away);
            for (ChunkPos c : square(target, saved)) save(c);
        }

        void save(ChunkPos c) {
            level.getChunk(c.x, c.z);
            saved.add(c);
        }

        double scale = 0.25;

        /** Keeps the saved square of radius {@code r} in memory from before the launch until {@link #release}. */
        void hold(int r) {
            for (ChunkPos c : saved) if (c.getChessboardDistance(target) <= r) held.add(c);
        }

        /** The released chunks are no longer loaded, but for the square the launch keeps at the target; it takes ticks with time to spare. */
        boolean gone() {
            unloading = false;
            for (ChunkPos c : held) unloading |= c.getChessboardDistance(target) > 4 && level.getChunkSource().getChunkNow(c.x, c.z) != null;
            return !unloading;
        }

        void release() {
            for (ChunkPos c : held) level.getChunkSource().removeRegionTicket(HELD, c, 0, c);
        }

        void run(Step step) {
            var chunks = level.getChunkSource();
            Vec3 at = new Vec3(target.getMiddleBlockX() + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, target.getMiddleBlockX(), target.getMiddleBlockZ()), target.getMiddleBlockZ() + 0.5);
            double scale = IncomingConfig.SERVER.nukeEffectsScale.get();
            StrikeGameTests.afterTest(h, () -> {
                IncomingConfig.SERVER.nukeEffectsScale.set(scale);
                release();
                chunks.removeRegionTicket(HELD, new ChunkPos(target.x + 7, target.z), 0, new ChunkPos(target.x + 7, target.z));
                NuclearStrikes.resetForTest(level);
            });
            NuclearEvents events = NuclearEvents.get(level);
            int[] stage = {0}, ticks = {0};
            long[] tickAt = {0};
            h.onEachTick(() -> {
                try {
                    if (!unloading && stage[0] == 2 && ++ticks[0] == 600) h.fail("stands at stage " + stage[0] + (prep == null ? "" : ": submitted " + next() + " of " + order().length + ", plans " + plans().size()));
                    if (stage[0] == 0) {
                        // chunks leave memory only in a tick's spare time
                        for (ChunkPos c : saved) if (chunks.chunkMap.getVisibleChunkIfPresent(c.toLong()) != null || chunks.chunkMap.pendingUnloads.containsKey(c.toLong())) return;
                        beforeLaunch.run();
                        for (ChunkPos c : held) chunks.addRegionTicket(HELD, c, 0, c);
                        stage[0] = 1;
                    } else if (stage[0] == 1) {
                        for (ChunkPos c : held) if (chunks.getChunkNow(c.x, c.z) == null) return;
                        IncomingConfig.SERVER.nukeEffectsScale.set(this.scale);
                        long now = level.getGameTime();
                        id = events.nextId();
                        events.schedule(new NuclearEvents.ScheduledStrike(id, at, 1, false, now, now + 11_000, at, Optional.empty(), true));
                        stage[0] = 2;
                    } else {
                        // reads and plans run in wall time
                        if (unloading) java.util.concurrent.locks.LockSupport.parkNanos(3_000_000L);
                        else RuinBackgroundGameTests.gamePace(tickAt);
                        if (prep == null) {
                            for (Object p : (List<?>) field(NuclearWorld.get(level).prep(), "preps")) if ((int) field(p, "strike") == id) prep = p;
                            if (prep == null) return;
                            onPrep.accept(prep);
                        }
                        ruins = (RuinContext) field(prep, "ruins");
                        if (ruins != null) step.run();
                    }
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
        }

        long[] order() throws ReflectiveOperationException {
            return (long[]) field(prep, "order");
        }

        int next() throws ReflectiveOperationException {
            return (int) field(prep, "nextFar");
        }

        RetainedPlans plans() throws ReflectiveOperationException {
            return (RetainedPlans) field(prep, "plans");
        }

        LongSet unread() throws ReflectiveOperationException {
            Object unread = field(prep, "unreadable");
            return unread instanceof LongOpenHashSet set ? set : ((it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<?>) unread).keySet();
        }

        double distance(long chunk) throws ReflectiveOperationException {
            return NuclearPrep.horizontal(new ChunkPos(chunk), (ua.zentix.incoming.nuclear.Detonation) field(prep, "geometry"));
        }

        boolean inZone(ChunkPos c) throws ReflectiveOperationException {
            return distance(c.toLong()) <= (double) field(prep, "zoneRadius");
        }

        /** Every zone chunk has had its turn and nothing is read or planned any more. */
        boolean finished() throws ReflectiveOperationException {
            return order().length > 0 && next() >= order().length && ((LongSet) field(prep, "reading")).isEmpty() && ((List<?>) field(prep, "farRunning")).isEmpty();
        }

        void log(String name) throws ReflectiveOperationException {
            Incoming.LOG.info("PREPFAR {}: zone {} chunks, plans {}, from disk {}, skipped {}, unread {}", name, order().length, plans().size(), field(prep, "farPlans"),
                    field(prep, "farSkipped"), unread().size());
        }
    }

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        var field = value.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(value);
    }

    private static void set(Object value, String name, Object to) throws ReflectiveOperationException {
        var field = value.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(value, to);
    }
}
