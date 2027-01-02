package ua.zentix.lab;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.WorldRules;
import ua.zentix.base.inside.EventsCheck;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.game.Cracks;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.run.Physics;

/** Falls in the running game: what goes, what stays, what is not lost. Each test has a place of its own, far from the others'. A batch of their own: houses are built in one tick, and the tests that count ticks would meet a late server. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class FallGameTests {
    /** Not far out: Sable reckons in floats, and a craft at 30 m/s stood still 4.5 million blocks away. */
    private static final int ORIGIN = 100_000;

    /** How often each place was asked for: a copy of a test ({@link Repeats}) stands on new ground. */
    private static final Map<Integer, Integer> TIMES = new HashMap<>();

    /** The ground of the test world is at -60; chunks are loaded by hand, the pad is only the test's address. */
    private static BlockPos place(GameTestHelper test, int number) {
        // not from the test's own address: tests stand in a row, and their places would meet
        int again = TIMES.merge(number, 1, Integer::sum) - 1;
        if (again > 0 && Repeats.TIMES == 1) throw new IllegalStateException("two tests stand on place " + number);
        BlockPos o = new BlockPos(ORIGIN + 200 * number, 0, 400 * again);
        Own.hold(test, (o.getX() >> 4) - 7, (o.getZ() >> 4) - 7, (o.getX() >> 4) + 9, (o.getZ() >> 4) + 9);
        for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) test.getLevel().getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
        return new BlockPos(o.getX(), test.getLevel().getMinBuildHeight() + 4, o.getZ());
    }

    private static int count(ServerLevel l, BlockPos o, int w, int h, int d) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(w + 20, h, d + 20))) if (!l.getBlockState(p).isAir()) n++;
        return n;
    }

    /** The craft's centre of mass now. {@link Craft#center} is a tick old: a push there goes past a small fast piece, spins it and throws it away. */
    private static Vec3 middle(SubLevelAccess c) {
        var p = c.logicalPose().position();
        return new Vec3(p.x(), p.y(), p.z());
    }

    /** What hangs on a block that a part of ours removes goes in the same tick, with its things, not when the game next looks for its hold; what still has one stays. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 100)
    public static void whatHangsGoesWithItsBlock(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 91);
        for (BlockPos p : List.of(o, o.east(4), o.east(8))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        BlockPos post = o.east(12);
        l.setBlock(post, Blocks.OAK_FENCE.defaultBlockState(), 2);
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(l, o.north(), Direction.NORTH);
        frame.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK));
        var picture = new net.minecraft.world.entity.decoration.Painting(l, o.east(4).north(), Direction.NORTH,
                l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PAINTING_VARIANT).getHolderOrThrow(net.minecraft.world.entity.decoration.PaintingVariants.KEBAB));
        var kept = new net.minecraft.world.entity.decoration.ItemFrame(l, o.east(8).north(), Direction.NORTH);
        var knot = new net.minecraft.world.entity.decoration.LeashFenceKnotEntity(l, post);
        var all = List.of(frame, picture, kept, knot);
        for (var e : all) {
            l.addFreshEntity(e);
            test.assertTrue(e.survives(), e + " does not hang");
        }
        test.startSequence().thenIdle(2).thenExecute(() -> {
            var portion = new BlockWriter.Portion();
            for (BlockPos p : List.of(o, o.east(4), post)) portion.add(p, l.getBlockState(p), Blocks.AIR.defaultBlockState());
            var done = BlockWriter.of(l, Cause.of(Base.id("lab_hung"), null, null, WorldRules.ALL)).set(portion);
            test.assertTrue(done.size() == 3, "written " + done);
        }).thenIdle(1).thenExecute(() -> {
            for (var e : List.of(frame, picture, knot)) test.assertTrue(e.isRemoved(), e + " hangs in the air");
            test.assertTrue(!kept.isRemoved(), "the frame on the standing block is gone");
            var things = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(o).inflate(16)).stream().map(i -> i.getItem().getItem()).toList();
            for (var i : List.of(net.minecraft.world.item.Items.CLOCK, net.minecraft.world.item.Items.ITEM_FRAME, net.minecraft.world.item.Items.PAINTING))
                test.assertTrue(things.stream().filter(t -> t == i).count() == 1, i + " in " + things);
            all.forEach(net.minecraft.world.entity.Entity::discard);
        }).thenSucceed();
    }

    /** A wave asks for its push only at pieces it goes over: not in another world at the same place, not where it has not come yet. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void aWaveStrikesTheFallsOfItsOwnWorld(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 94);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 14, 8))) {
            boolean wall = p.getX() == o.getX() || p.getX() == o.getX() + 8 || p.getZ() == o.getZ() || p.getZ() == o.getZ() + 8;
            if (wall || (p.getY() - o.getY()) % 4 == 3) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        }
        var event = Destruction.open(l, o, Cause.of(Base.id("lab_gust"), null, null, WorldRules.ALL));
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 1, 8))) if (!l.getBlockState(p).isAir()) event.remove(p, Vec3.ZERO, true);
        event.close();
        var falls = ua.zentix.destruction.DestructionMod.falls();
        var other = new java.util.concurrent.atomic.AtomicInteger();
        var early = new java.util.concurrent.atomic.AtomicInteger();
        var here = new java.util.concurrent.atomic.AtomicInteger();
        Vec3 from = Vec3.atCenterOf(o).subtract(150, 0, 0);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(falls.aloft(l, o) > 300, "nothing falls")).thenExecute(() -> {
            Destruction.gust(l.getServer().getLevel(net.minecraft.world.level.Level.NETHER), from, 0, 400, (x, y, z) -> other.incrementAndGet());
            Destruction.gust(l, from, 0, 100, (x, y, z) -> early.incrementAndGet());
            Destruction.gust(l, from, 100, 400, (x, y, z) -> 9000 + 0 * here.incrementAndGet());
        }).thenWaitUntil(() -> test.assertTrue(here.get() > 0, "the wave met nothing")).thenExecute(() -> {
            test.assertTrue(other.get() == 0, "struck from another world");
            test.assertTrue(early.get() == 0, "struck before the wave came");
        }).thenWaitUntil(() -> test.assertTrue(falls.aloft(l, o) == 0, "still in the air")).thenSucceed();
    }

    /** The server goes down in the middle of a fall: what was in the air is saved with the holes it left, every block once, and flies on when the world is read again. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void whatFallsIsNotLostInACrash(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 30);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 14, 8))) {
            boolean wall = p.getX() == o.getX() || p.getX() == o.getX() + 8 || p.getZ() == o.getZ() || p.getZ() == o.getZ() + 8;
            if (wall || (p.getY() - o.getY()) % 4 == 3) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        }
        var event = Destruction.open(l, o, Cause.of(Base.id("lab_crash"), null, null, WorldRules.ALL));
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 1, 8))) if (!l.getBlockState(p).isAir()) event.remove(p, Vec3.ZERO, false);
        event.close();
        var falls = ua.zentix.destruction.DestructionMod.falls();
        int[] n = new int[2];
        test.startSequence().thenWaitUntil(() -> {
            n[0] = falls.aloft(l, o);
            test.assertTrue(n[0] > 100, "nothing falls: " + n[0]);
        }).thenExecute(() -> {
            n[1] = falls.crash(l, o);
            test.assertTrue(n[1] == n[0], n[0] + " were in the air, saved " + n[1]);
        }).thenWaitUntil(() -> test.assertTrue(falls.aloft(l, o, 60) > 0, "nothing flies on")).thenExecute(() -> {
            int now = falls.aloft(l, o, 60);
            System.out.printf("LAB crash: %d in the air, %d again%n", n[1], now);
            test.assertTrue(now == n[1], "of " + n[1] + " in the air " + now + " fly on");
        }).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int now = hanging(l, o, 9, 20, 9);
            test.assertTrue(now == 0, now + " blocks hang");
        }).thenSucceed();
    }

    /** A tower that is in the air when its server is killed: its blocks were laid down below the places they stood in, a heap as high as half of the tower. It ends as the same tower whose server went on. */
    @GameTest(template = "pad", batch = "falls_cut", timeoutTicks = 20000)
    public static void aTowerInTheAirAtACrashEndsAsAHeap(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 90);
        var falls = ua.zentix.destruction.DestructionMod.falls();
        int[] high = new int[2], flew = new int[1];
        double[] was = new double[1];
        var s = test.startSequence();
        for (int k = 0; k < 2; k++) {
            boolean killed = k == 1;
            BlockPos at = o.offset(0, 0, 70 * k);
            s = s.thenExecute(() -> {
                for (BlockPos p : BlockPos.betweenClosed(at, at.offset(12, 79, 12))) {
                    boolean wall = p.getX() == at.getX() || p.getX() == at.getX() + 12 || p.getZ() == at.getZ() || p.getZ() == at.getZ() + 12;
                    if (wall || (p.getY() - at.getY()) % 4 == 3) l.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                }
                knock(l, at, at.offset(12, 2, 12), at);
            });
            if (killed) s = s.thenWaitUntil(() -> test.assertTrue(falls.aloft(l, at) > 3000, "in the air " + falls.aloft(l, at))).thenIdle(20).thenExecute(() -> {
                was[0] = falls.height(l, at, 120);
                flew[0] = falls.crash(l, at);
            }).thenWaitUntil(() -> test.assertTrue(falls.aloft(l, at, 120) > 0, "nothing flies on")).thenExecute(() -> {
                // from where they were, not from where they stood
                double now = falls.height(l, at, 120);
                test.assertTrue(Math.abs(now - was[0]) < .01, "in the air at " + was[0] + " on average, after the crash at " + now);
            }).thenIdle(60);
            else s = s.thenIdle(5);
            s = s.thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, at, 120), "still falling")).thenExecute(() -> {
                for (BlockPos p : BlockPos.betweenClosed(at.offset(-20, 0, -20), at.offset(32, 100, 32))) if (!l.getBlockState(p).isAir()) high[killed ? 1 : 0] = Math.max(high[killed ? 1 : 0], p.getY() - at.getY() + 1);
            });
        }
        s.thenExecute(() -> {
            System.out.println("FALL of a tower 80 high: the heap is " + high[0] + " high, " + high[1] + " with " + flew[0] + " blocks in the air at a crash");
            // a heap is as high as chance piles it, 5 to 20 here with a crash and without one: beside the other heap alone one tower in eight failed
            test.assertTrue(flew[0] > 3000 && high[1] < 30, "the heap is " + high[1] + " high, " + high[0] + " without the crash");
        }).thenSucceed();
    }

    /** The motion meets an error in the step that lets a house go: the house does not stay in the air, it comes down without motion and lies as rubble. */
    @GameTest(template = "pad", batch = "falls_cut", timeoutTicks = 20000)
    public static void aFallThatMeetsAnErrorStillComesDown(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 93);
        House.flats(l, o, 9, 9, 6);
        var e = Destruction.open(l, o, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 8))) if (!l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.ZERO, true);
        e.close();
        ua.zentix.destruction.DestructionMod.falls().spoil(l, o);
        test.startSequence().thenIdle(5).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int hang = hanging(l, o, 9, 26, 9), lie = count(l, o, 9, 26, 9);
            System.out.println("FALL without motion: " + hang + " hang, " + lie + " lie");
            test.assertTrue(hang == 0, hang + " blocks hang");
            test.assertTrue(lie > 100, "no rubble: " + lie);
        }).thenSucceed();
    }

    /** The server is killed after the blast has taken the foot and before the house has heard of it: what hangs then comes down once the world is read again. A batch of its own: {@link #aFallWithoutEndLetsTheServerStop} looks for threads that hang, and here one does. */
    @GameTest(template = "pad", batch = "falls_cut", timeoutTicks = 20000)
    public static void aFallCutByACrashGoesOn(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        // farther than rubble flies: what comes to lie on it would hang with it
        BlockPos o = place(test, 84), beside = o.offset(32, 9, 0);
        House.flats(l, o, 9, 9, 6);
        for (BlockPos p : BlockPos.betweenClosed(beside, beside.offset(4, 0, 4))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        var e = Destruction.open(l, o, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 8))) if (!l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.ZERO, true);
        e.close();
        int[] n = new int[1];
        // the look at what stood on the foot never ends, so the server goes down before it
        test.startSequence().thenExecuteAfter(1, () -> ua.zentix.destruction.DestructionMod.falls().stick(l, o)).thenWaitUntil(() -> {
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 8))) test.assertTrue(l.getBlockState(p).isAir(), "the foot stands");
        }).thenExecute(() -> {
            ua.zentix.destruction.DestructionMod.falls().crash(l, o);
            n[0] = hanging(l, o, 9, 26, 9);
            test.assertTrue(n[0] > 500, "nothing hangs after the crash: " + n[0]);
        }).thenWaitUntil(() -> test.assertTrue(Destruction.falls(l, o, 60), "it does not go on")).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int now = hanging(l, o, 9, 26, 9);
            System.out.println("FALL cut by a crash: " + n[0] + " hang, " + now + " when it has gone on");
            int floor = 0;
            for (BlockPos p : BlockPos.betweenClosed(beside, beside.offset(4, 0, 4))) if (l.getBlockState(p).is(Blocks.BRICKS)) floor++;
            test.assertTrue(now == 0, now + " blocks hang");
            test.assertTrue(floor == 25, floor + " are left of 25 that hung there before");
        }).thenSucceed();
    }

    /** A floor somebody hung in the air loses its corner to the blast that takes a house beside it, and the server is killed while the house falls: the floor hangs on. */
    @GameTest(template = "pad", batch = "falls_cut", timeoutTicks = 20000)
    public static void whatHungBeforeACrashHangsOn(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 88), beside = o.offset(32, 9, 0);
        House.flats(l, o, 9, 9, 4);
        for (BlockPos p : BlockPos.betweenClosed(beside, beside.offset(6, 0, 6))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        var e = Destruction.open(l, o, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 8))) if (!l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.ZERO, true);
        for (BlockPos p : BlockPos.betweenClosed(beside, beside.offset(1, 0, 1))) e.remove(p.immutable(), Vec3.ZERO, true);
        e.close();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(ua.zentix.destruction.DestructionMod.falls().aloft(l, o) > 200, "nothing falls")).thenExecute(() -> ua.zentix.destruction.DestructionMod.falls().crash(l, o))
                .thenWaitUntil(() -> test.assertTrue(Destruction.falls(l, o, 60), "it does not go on")).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
                    int left = 0;
                    for (BlockPos p : BlockPos.betweenClosed(beside, beside.offset(6, 0, 6))) if (l.getBlockState(p).is(Blocks.BRICKS)) left++;
                    test.assertTrue(left == 45, left + " blocks of the floor are left of 45");
                    int now = hanging(l, o, 9, 20, 9);
                    test.assertTrue(now == 0, now + " blocks hang");
                }).thenSucceed();
    }

    /** Two falls of different causes 60 blocks apart, the server is killed: the second had taken the foot of a house that the first does not see from its middle. Each goes on by itself, and nothing hangs. */
    @GameTest(template = "pad", batch = "falls_cut", timeoutTicks = 20000)
    public static void twoFallsCutByACrashGoOnApart(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 92), second = o.offset(60, 0, 0), far = o.offset(114, 0, 0);
        var falls = ua.zentix.destruction.DestructionMod.falls();
        House.flats(l, o, 25, 13, 12);
        House.flats(l, far, 9, 9, 5);
        l.setBlock(second, Blocks.BRICKS.defaultBlockState(), 2);
        knock(l, o, o.offset(24, 2, 12), o);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(falls.aloft(l, o) > 200, "nothing falls")).thenExecute(() -> falls.crash(l, o)).thenWaitUntil(() -> test.assertTrue(Destruction.falls(l, o, 20), "the first does not go on")).thenExecute(() -> {
            // while the first is under way again: it would take the second
            var e = Destruction.open(l, second, Cause.of(Base.id("lab_crash"), null, null, WorldRules.ALL));
            e.remove(second, Vec3.ZERO, true);
            for (BlockPos p : BlockPos.betweenClosed(far, far.offset(8, 2, 8))) if (!l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.ZERO, true);
            e.close();
            // the look at what stood on this foot never ends, so the server goes down before it
        }).thenExecuteAfter(1, () -> falls.stick(l, second)).thenWaitUntil(() -> {
            for (BlockPos p : BlockPos.betweenClosed(far, far.offset(8, 2, 8))) test.assertTrue(l.getBlockState(p).isAir(), "the foot stands");
        }).thenExecute(() -> {
            falls.crash(l, second);
            int n = hanging(l, far, 9, 24, 9);
            test.assertTrue(n > 400, "nothing hangs after the crash: " + n);
        }).thenIdle(60).thenExecute(() -> test.assertTrue(Destruction.falls(l, o, 20), "the first has ended before the second went on")).thenIdle(60).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 200), "still falling")).thenExecute(() -> {
            int now = hanging(l, far, 9, 24, 9);
            System.out.println("FALL of two cut by a crash: " + now + " of the second house hang");
            test.assertTrue(now == 0, now + " blocks hang");
        }).thenSucceed();
    }

    /** A stop at any moment of the fall of a house with a mass of stone on its roof: neither rubble nor the stone hangs. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aStopAtAnyMomentLeavesNothingInTheAir(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 86);
        int[] after = {3, 8, 14, 40};
        var s = test.startSequence();
        for (int i = 0; i < after.length; i++) {
            BlockPos at = o.offset(i % 2 * 60, 0, i / 2 * 60);
            int k = i;
            s = s.thenExecute(() -> {
                House.flats(l, at, 17, 9, 4);
                for (BlockPos p : BlockPos.betweenClosed(at.offset(2, 16, 2), at.offset(6, 21, 6))) l.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
                knock(l, at, at.offset(16, 2, 8), at);
            }).thenIdle(after[i]).thenExecute(() -> {
                Destruction.finish(l, at, 60);
                int n = hanging(l, at, 17, 24, 9);
                System.out.println("FALL stopped after " + after[k] + " ticks: hanging " + n);
                test.assertTrue(n == 0, n + " blocks hang in the air, stopped after " + after[k]);
            });
        }
        s.thenSucceed();
    }

    /** Two charges too far apart to be one fall cut a bridge at both its ends in one tick: each fall sees the other end stand, and the middle comes down all the same. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aBridgeCutByTwoFallsFallsBetweenThem(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 40);
        for (int x = -6; x <= 116; x++) for (int z = 0; z < 5; z++) for (int y = x < 0 || x > 110 ? 0 : 14; y < 15; y++) l.setBlock(o.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        for (int x : new int[]{4, 104}) knock(l, o.offset(x - 2, 14, 0), o.offset(x + 2, 14, 4), o.offset(x, 14, 2));
        test.startSequence().thenExecuteAfter(5, () -> {}).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 200), "still falling")).thenExecute(() -> {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(7, 14, 0), o.offset(101, 14, 4))) if (!l.getBlockState(p).isAir()) n++;
            test.assertTrue(n == 0, n + " blocks of the middle hang in the air");
        }).thenSucceed();
    }

    /**
     * A roof of powder with nothing under it, as map makers leave it: what breaks beside it does not bring it down, what broke under a part of it takes that part, and nothing
     * goes on from there. A player who digs at it brings it down as ever.
     */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 400)
    public static void powderThatHungHangsOn(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 41);
        var powder = Blocks.BLACK_CONCRETE_POWDER.defaultBlockState();
        for (int x = 0; x < 20; x++) for (int z = 0; z < 6; z++) l.setBlock(o.offset(x, 6, z), powder, 2);
        for (int z = 0; z < 6; z++) l.setBlock(o.offset(-1, 6, z), Blocks.GLASS.defaultBlockState(), 2);
        for (int y = 0; y < 6; y++) l.setBlock(o.offset(10, y, 3), Blocks.GLASS.defaultBlockState(), 2);
        // the game lets it fall as it is laid
        l.getBlockTicks().clearArea(new BoundingBox(o).inflatedBy(30));
        BlockWriter writer = BlockWriter.of(l, House.cause());
        java.util.function.Consumer<List<BlockPos>> breaks = at -> {
            var portion = new BlockWriter.Portion();
            for (BlockPos p : at) portion.add(p, l.getBlockState(p), Blocks.AIR.defaultBlockState());
            writer.wake(writer.set(portion));
        };
        java.util.function.IntSupplier hangs = () -> {
            int n = 0;
            for (int x = 0; x < 20; x++) for (int z = 0; z < 6; z++) if (l.getBlockState(o.offset(x, 6, z)).is(powder.getBlock())) n++;
            return n;
        };
        test.startSequence().thenExecute(() -> {
            List<BlockPos> at = new ArrayList<>();
            for (int z = 0; z < 6; z++) at.add(o.offset(-1, 6, z));
            breaks.accept(at);
        }).thenExecuteAfter(40, () -> {
            test.assertTrue(hangs.getAsInt() == 120, "panes beside it broke, and of 120 blocks hang " + hangs.getAsInt());
            List<BlockPos> at = new ArrayList<>();
            for (int y = 0; y < 6; y++) at.add(o.offset(10, y, 3));
            breaks.accept(at);
        }).thenExecuteAfter(60, () -> {
            test.assertTrue(l.getBlockState(o.offset(10, 6, 3)).isAir() && l.getBlockState(o.offset(10, 0, 3)).is(powder.getBlock()), "the one that stood on what broke has come down");
            test.assertTrue(hangs.getAsInt() == 119, "one lost its support, and of 119 blocks hang " + hangs.getAsInt());
            // rubble of powder comes to lie beside the roof, and what bears it goes before the game has given it its first turn
            BlockPos lies = o.offset(20, 6, 3), bears = lies.below();
            l.setBlock(bears, Blocks.STONE.defaultBlockState(), 2);
            writer.set(new BlockWriter.Portion().add(lies, Blocks.AIR.defaultBlockState(), powder));
            writer.set(new BlockWriter.Portion().add(bears, Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState()));
        }).thenExecuteAfter(60, () -> {
            test.assertTrue(l.getBlockState(o.offset(20, 6, 3)).isAir() && hangs.getAsInt() == 119, "rubble fell on, and of 119 blocks hang " + hangs.getAsInt());
            l.setBlockAndUpdate(o.offset(0, 6, 0), Blocks.AIR.defaultBlockState());
        }).thenExecuteAfter(120, () -> test.assertTrue(hangs.getAsInt() == 0, "dug at by hand all of it falls, but " + hangs.getAsInt() + " hang")).thenSucceed();
    }

    /** A shelf that chars in a house begins no fall; one that burns through is seen to go, and that is all. A post beside it is asked about, and its slab comes down. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void aBurntShelfStartsNothing(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 33), shelf = o.offset(3, 5, 1), post = o.offset(20, 0, 2);
        Cause burnt = Cause.of(Base.id("lab_shelf"), null, null, WorldRules.ALL);
        for (int s = 0; s < 3; s++) Heavy.house(l, o, 13, 13, s);
        l.setBlock(shelf.below(), Blocks.BOOKSHELF.defaultBlockState(), 2);
        l.setBlock(shelf, Blocks.BOOKSHELF.defaultBlockState(), 2);
        for (int y = 0; y < 5; y++) l.setBlock(post.above(y), Blocks.OAK_LOG.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(post.offset(-2, 5, -2), post.offset(2, 5, 2))) l.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        int stood = count(l, o, 13, 14, 13);
        for (float left : new float[]{.9f, .7f, .2f}) Destruction.weakened(l, shelf, left, burnt);
        test.assertTrue(!Destruction.falls(l, shelf, 30), "a fall for a shelf that chars");
        Destruction.weakened(l, shelf, 0, burnt);
        l.setBlock(shelf, Blocks.AIR.defaultBlockState(), 2);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            test.assertTrue(count(l, o, 13, 14, 13) == stood - 1, "more went than the shelf");
            Destruction.weakened(l, post.above(2), 0, burnt);
            l.setBlock(post.above(2), Blocks.AIR.defaultBlockState(), 2);
        }).thenWaitUntil(() -> test.assertTrue(l.getBlockState(post.above(5)).isAir(), "the slab stands on a burnt post")).thenSucceed();
    }

    /** What falls because fire or water took its support leaves items as after a strike. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void aWeakenedHouseLeavesItems(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 31);
        List<BlockPos> posts = new ArrayList<>();
        for (int x = 0; x <= 8; x += 8) for (int z = 0; z <= 8; z += 8) for (int y = 0; y < 14; y++) posts.add(o.offset(x, y, z));
        for (BlockPos p : posts) l.setBlock(p, Blocks.OAK_LOG.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 14, 0), o.offset(8, 16, 8))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        for (BlockPos p : posts) if (p.getY() == o.getY() + 1) Destruction.weakened(l, p, 0, Cause.of(Base.id("lab_burnt"), null, null, WorldRules.ALL));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(count(l, o.offset(0, 14, 0), 8, 2, 8) < 100, "it stands")).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int n = 0;
            for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(30))) if (e.getItem().is(net.minecraft.world.item.Items.BRICKS)) n += e.getItem().getCount();
            System.out.println("LAB weakened: " + n + " bricks to pick up of 243");
            test.assertTrue(n > 3 && n < 120, n + " items");
        }).thenSucceed();
    }

    /**
     * A large fall leaves a few heaps and not thousands of single items, whatever share its explosion gives; what was in its chests is there to the last; and a small
     * house still gives a thing for every block ground to bits.
     */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aLargeFallLeavesHeapsAndLosesNoChest(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 32), small = o.offset(0, 0, 70);
        int storeys = 6, wide = 25;
        for (int s = 0; s < storeys; s++) Heavy.house(l, o, wide, wide, s);
        for (BlockPos p : BlockPos.betweenClosed(small, small.offset(6, 5, 6))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        BlockPos many = o.offset(0, 0, -80);
        for (BlockPos p : BlockPos.betweenClosed(many, many.offset(19, 9, 19))) l.setBlock(p, Blocks.QUARTZ_BRICKS.defaultBlockState(), 2);
        int chests = things(l, o, wide, storeys * 4, Items.DIAMOND);
        test.assertTrue(chests >= 25, "no chests in the house");
        int[] moved = new int[1];
        Destruction.Event e = Destruction.open(l, o, House.cause(), 1);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(wide - 1, 2, wide - 1))) if (!l.getBlockState(p).isAir()) {
            e.remove(p.immutable(), Vec3.ZERO, true);
            moved[0]++;
        }
        e.close();
        Destruction.Event of = Destruction.open(l, small, Cause.of(Base.id("lab_small"), null, null, WorldRules.ALL), 1);
        for (BlockPos p : BlockPos.betweenClosed(small, small.offset(6, 5, 6))) of.remove(p.immutable(), Vec3.ZERO, true);
        of.close();
        Destruction.Event large = Destruction.open(l, many, Cause.of(Base.id("lab_many"), null, null, WorldRules.ALL), 1);
        for (BlockPos p : BlockPos.betweenClosed(many, many.offset(19, 9, 19))) large.remove(p.immutable(), Vec3.ZERO, true);
        large.close();
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60) && !Destruction.falls(l, small, 60) && !Destruction.falls(l, many, 60), "still falling")).thenExecute(() -> {
            int heaps = 0, all = 0, bricks = 0;
            for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(100))) if (i.getZ() < small.getZ() - 12) {
                heaps++;
                all += i.getItem().getCount();
            } else if (i.getItem().is(Items.BRICKS)) bricks += i.getItem().getCount();
            int left = things(l, o, wide, storeys * 4, Items.DIAMOND), quartz = 0;
            for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, new AABB(many).inflate(60))) if (i.getItem().is(Items.QUARTZ_BRICKS)) quartz += i.getItem().getCount();
            System.out.println("LAB items: " + heaps + " heaps with " + all + " things, " + left + " diamonds of " + chests + "; of a cube of 294 bricks " + bricks + ", of one of 4000 " + quartz);
            test.assertTrue(all > 1000 && heaps < 300, heaps + " heaps with " + all + " things");
            test.assertTrue(left == chests, left + " diamonds of " + chests);
            test.assertTrue(quartz > 1200 && quartz < 2000, "of 4000 blocks of a kind " + quartz);
            test.assertTrue(bricks == 294, "a small demolition gives " + bricks + " of 294 bricks");
        }).thenSucceed();
    }

    /**
     * What a fall leaves lies still without the game's full turn, and is an item all the same: it grows older by a tick in every tick, falls when what bears it goes, is carried by water that
     * comes, and lies in a block put over it no longer than any other.
     */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 900)
    public static void aHeapAtRestIsStillAnItem(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 47);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, -2, -2), o.offset(26, -1, 6))) l.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        // three heaps, each on a plinth of its own
        Block[] of = {Blocks.BRICKS, Blocks.OAK_PLANKS, Blocks.WHITE_WOOL};
        for (int i = 0; i < of.length; i++) {
            BlockPos at = o.offset(i * 10, 0, 0);
            l.setBlock(at, Blocks.STONE.defaultBlockState(), 2);
            l.setBlock(at.above(), of[i].defaultBlockState(), 2);
        }
        Destruction.Event e = Destruction.open(l, o, House.cause(), 1);
        for (int i = 0; i < of.length; i++) e.remove(o.offset(i * 10, 1, 0), Vec3.ZERO, true);
        e.close();
        ItemEntity[] heap = new ItemEntity[of.length];
        Vec3[] lay = new Vec3[of.length];
        int[] age = new int[1];
        long[] since = new long[1];
        test.startSequence().thenIdle(5).thenWaitUntil(() -> {
            test.assertTrue(!Destruction.falls(l, o, 60), "still falling");
            List<ItemEntity> all = l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40));
            test.assertTrue(all.size() == of.length && all.stream().allMatch(ItemEntity::onGround), all.size() + " heaps, some in the air");
            for (int i = 0; i < of.length; i++) for (ItemEntity h : all) if (h.getItem().is(of[i].asItem())) heap[i] = h;
        }).thenIdle(45).thenExecute(() -> {
            for (int i = 0; i < of.length; i++) lay[i] = heap[i].position();
            age[0] = heap[0].getAge();
            since[0] = l.getGameTime();
        }).thenIdle(50).thenExecute(() -> {
            test.assertTrue(heap[0].position().equals(lay[0]), "it lay at " + lay[0] + " and is at " + heap[0].position());
            test.assertTrue(heap[0].getAge() - age[0] == l.getGameTime() - since[0], heap[0].getAge() - age[0] + " ticks older after " + (l.getGameTime() - since[0]));
            test.assertTrue(!heap[0].hasPickUpDelay(), "nobody could take it");
            // the game's sign of one that never goes
            heap[0].setUnlimitedLifetime();
            // what bears the first goes, water comes to the second, a block to the third
            BlockPos under = BlockPos.containing(lay[0]).below();
            for (BlockPos p : BlockPos.betweenClosed(under.offset(-1, 0, -1), under.offset(1, 0, 1))) l.removeBlock(p, false);
            l.setBlock(BlockPos.containing(lay[1]), Blocks.WATER.defaultBlockState(), 3);
            l.setBlock(BlockPos.containing(lay[2]), Blocks.STONE.defaultBlockState(), 3);
            // the game moves an item at rest in every fourth tick
        }).thenIdle(60).thenExecute(() -> test.assertTrue(heap[0].getAge() == -32768, "one that never goes grew older")).thenExecute(() -> {
            test.assertTrue(heap[0].getY() < lay[0].y - .1, "it hangs in the air");
            test.assertTrue(!heap[1].position().equals(lay[1]), "the water does not move it");
            test.assertTrue(!heap[2].position().equals(lay[2]), "it lies in the stone");
        }).thenSucceed();
    }

    /** Of an item, in chests of the place and on the ground round it. */
    private static int things(ServerLevel l, BlockPos o, int wide, int high, net.minecraft.world.item.Item of) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(wide, high, wide))) if (l.getBlockEntity(p) instanceof ChestBlockEntity c) n += c.countItem(of);
        for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60))) if (i.getItem().is(of)) n += i.getItem().getCount();
        return n;
    }

    /** Blocks of the box that nothing holds: no way to the ground over blocks that touch by a face or an edge, as in the law: roofs are stairs. */
    static int hanging(ServerLevel l, BlockPos o, int w, int h, int d) {
        return hanging(l, o, w, h, d, null, false);
    }

    private static int hanging(ServerLevel l, BlockPos o, int w, int h, int d, StringBuilder told, boolean hard) {
        int nx = w + 40, nz = d + 40;
        boolean[] full = new boolean[nx * nz * h], held = new boolean[full.length];
        var todo = new java.util.ArrayDeque<Integer>();
        for (int y = 0; y < h; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            int i = x + nx * (z + nz * y);
            full[i] = !l.getBlockState(o.offset(x - 20, y, z - 20)).isAir();
            if (full[i] && y == 0) {
                held[i] = true;
                todo.add(i);
            }
        }
        while (!todo.isEmpty()) {
            int i = todo.poll(), x = i % nx, z = i / nx % nz, y = i / nx / nz;
            for (int k = 0; k < 27; k++) {
                int[] b = {x + k % 3 - 1, y + k / 9 - 1, z + k / 3 % 3 - 1};
                // over a corner alone nothing holds
                if (Math.abs(b[0] - x) + Math.abs(b[1] - y) + Math.abs(b[2] - z) > 2) continue;
                if (b[0] < 0 || b[1] < 0 || b[2] < 0 || b[0] >= nx || b[1] >= h || b[2] >= nz) continue;
                int j = b[0] + nx * (b[2] + nz * b[1]);
                if (full[j] && !held[j]) {
                    held[j] = true;
                    todo.add(j);
                }
            }
        }
        int n = 0;
        for (int i = 0; i < full.length; i++) if (full[i] && !held[i]) {
            // leaves, moss and vines on each other are not hard
            if (hard && l.getBlockState(o.offset(i % nx - 20, i / nx / nz, i / nx % nz - 20)).getDestroySpeed(l, o) <= .2f) continue;
            n++;
            if (told != null && n < 6) {
                BlockPos p = o.offset(i % nx - 20, i / nx / nz, i / nx % nz - 20);
                told.append(l.getBlockState(p)).append(" at ").append(p.subtract(o).toShortString()).append("; ");
            }
        }
        return n;
    }

    private static void knock(ServerLevel l, BlockPos from, BlockPos to, BlockPos at) {
        Destruction.Event e = Destruction.open(l, at, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(from, to)) e.remove(p.immutable(), new Vec3(0, 2, 5), false);
        e.close();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aBlockOfFlatsLosesItsCorner(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 1);
        House.flats(l, o, 33, 13, 9);
        int before = count(l, o, 33, 36, 13);
        knock(l, o, o.offset(10, 6, 12), o);
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int after = count(l, o, 33, 36, 13), air = hanging(l, o, 33, 36, 13);
            System.out.println("FALL flats: " + before + " blocks, " + after + " after, hanging " + air);
            test.assertTrue(after < before && after > before / 3, "blocks " + before + " -> " + after);
            test.assertTrue(l.getBlockState(o.offset(2, 30, 6)).isAir() || air == 0, "the corner still stands");
            test.assertTrue(air == 0, air + " blocks hang in the air");
        }).thenSucceed();
    }

    /** Cracks are kept with the block they are in, count for the next blast and go with the block. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 200)
    public static void cracksStayWithTheirBlock(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos p = test.absolutePos(new BlockPos(1, 2, 1));
        l.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
        Destruction.Event e = Destruction.open(l, p, House.cause());
        e.crack(p, .5);
        e.crack(p, .3);
        e.crack(p.above(), .5);
        e.close();
        Cells none = (x, y, z) -> Stuff.AIR;
        BoundingBox box = new BoundingBox(p).inflatedBy(2);
        Cells c = Destruction.cracked(l, box, none);
        test.assertTrue(c.strain(p.getX(), p.getY(), p.getZ()) == .5, "the crack is not kept");
        test.assertTrue(c.strain(p.getX(), p.getY() + 1, p.getZ()) == 0, "air is cracked");
        l.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        test.assertTrue(Destruction.cracked(l, box, none) == none, "another block has the crack");
        test.succeed();
    }

    /** A player hears once of what has cracked, whole again when its block goes, and nothing in between; who comes later is told with the chunk. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 200)
    public static void cracksAreToldOnce(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos p = test.absolutePos(new BlockPos(1, 2, 1)), q = p.above();
        List<Map<Long, Integer>> heard = new ArrayList<>(), later = new ArrayList<>();
        List<ServerPlayer> two = new ArrayList<>(List.of(Own.listener(test, "cracks", packet -> cracks(packet, heard))));
        // nobody answers for them that their land has come, and the next waits for that
        test.onEachTick(() -> two.forEach(s -> s.connection.chunkSender.onChunkBatchReceivedByClient(64)));
        for (BlockPos b : List.of(p, q)) l.setBlockAndUpdate(b, Blocks.BRICKS.defaultBlockState());
        test.startSequence().thenWaitUntil(() -> test.assertTrue(!l.getChunkSource().chunkMap.getPlayers(new ChunkPos(p), false).isEmpty(), "he has no land yet")).thenIdle(5).thenExecute(() -> {
            Destruction.bends(l, House.cause(), Map.of(p, .5f, q, .95f));
            Destruction.bends(l, House.cause(), Map.of(p, .3f));
        }).thenIdle(40).thenExecute(() -> {
            test.assertTrue(heard.equals(List.of(Map.of(p.asLong(), 6, q.asLong(), 10))), "told " + heard);
            l.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
            two.add(Own.listener(test, "cracks_later", packet -> cracks(packet, later)));
        }).thenIdle(40).thenExecute(() -> {
            test.assertTrue(heard.size() == 2 && heard.get(1).equals(Map.of(q.asLong(), 0)), "told " + heard);
            test.assertTrue(later.stream().anyMatch(m -> m.equals(Map.of(p.asLong(), 6))), "who came later was told " + later);
        }).thenSucceed();
    }

    private static void cracks(Object packet, List<Map<Long, Integer>> to) {
        for (EventsCheck.News n : EventsCheck.news(packet, Cracks.NEWS)) to.add(new HashMap<>(Cracks.read(n.of(), n.what())));
    }

    /** The ground over a charge under a house sinks, and the end of the house with it. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void theGroundSinksOverADeepCharge(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 21).above(26);
        // the test world is four blocks deep
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-14, -26, -14), o.offset(20, -1, 26))) l.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        House.flats(l, o, 17, 13, 5);
        int before = count(l, o, 17, 20, 13);
        test.startSequence().thenIdle(2).thenExecute(() -> DeepCharge.go(l, o.offset(2, 0, 9), 5000, 14))
                // the laws are worked out beside the ticks, which do not wait here
                .thenWaitUntil(() -> test.assertTrue(Destruction.falls(l, o, 60), "not begun")).thenIdle(20).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int after = count(l, o, 17, 20, 13), sunk = 0;
            // the pit is full of the house by now
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, -1, 6), o.offset(5, -1, 12))) if (!l.getBlockState(p).is(Blocks.STONE)) sunk++;
            System.out.println("FALL deep charge: " + before + " blocks, " + after + " after, " + sunk + " of 49 sunk");
            test.assertTrue(after < before - 100, "the house stands: " + before + ", now " + after);
            test.assertTrue(sunk > 10, "the ground stands");
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aCottageFallsOnAZombieAndSpillsItsChest(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 2);
        House.cottage(l, o);
        ((ChestBlockEntity) l.getBlockEntity(o.offset(2, 0, 5))).setItem(3, new ItemStack(Items.DIAMOND, 7));
        Zombie z = EntityType.ZOMBIE.create(l);
        z.setNoAi(true);
        z.moveTo(o.getX() + 4.5, o.getY(), o.getZ() + 3.5);
        l.addFreshEntity(z);
        float health = z.getHealth();
        Destruction.Event e = Destruction.open(l, o, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 6))) if (!l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.ZERO, true);
        e.close();
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int diamonds = 0;
            for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(20))) if (i.getItem().is(Items.DIAMOND)) diamonds += i.getItem().getCount();
            test.assertTrue(diamonds == 7, "diamonds " + diamonds);
            test.assertTrue(!Physics.ready() || !z.isAlive() || z.getHealth() < health, "nothing struck the zombie");
            // rubble may lie in its place
            test.assertTrue(!l.getBlockState(o.offset(7, 2, 3)).is(Blocks.WALL_TORCH), "the torch hangs in the air");
            test.assertTrue(hanging(l, o, 9, 10, 7) == 0, "blocks hang in the air");
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void whatAPlayerBuiltInTheMeantimeStays(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 3);
        House.flats(l, o, 17, 9, 2);
        Destruction.Event e = Destruction.open(l, o, House.cause());
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(6, 2, 8))) e.remove(p.immutable(), Vec3.ZERO, false);
        e.close();
        l.setBlockAndUpdate(o.offset(0, 0, 0), Blocks.DIAMOND_BLOCK.defaultBlockState());
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> test.assertTrue(l.getBlockState(o).is(Blocks.DIAMOND_BLOCK), "gone")).thenSucceed();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aStoppedServerLeavesNothingInTheAir(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 4);
        House.flats(l, o, 17, 9, 4);
        knock(l, o, o.offset(16, 2, 8), o);
        test.startSequence().thenIdle(25).thenExecute(() -> {
            test.assertTrue(Destruction.falls(l, o, 60), "nothing falls yet");
            Destruction.finish(l, o, 60);
            int n = hanging(l, o, 17, 20, 9), left = count(l, o, 17, 20, 9);
            System.out.println("FALL stopped: " + left + " left, hanging " + n);
            test.assertTrue(n == 0, n + " blocks hang in the air");
            test.assertTrue(left > 100, "no rubble: " + left);
        }).thenSucceed();
    }

    /** A law that never ends does not hold up a server that stops: its fall is let go, what was in the air leaves bits, and the fall beside it comes down as ever. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aFallWithoutEndLetsTheServerStop(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 77), p = o.offset(100, 0, 0);
        for (BlockPos at : List.of(o, p)) {
            House.flats(l, at, 9, 9, 4);
            // glass leaves none when it breaks: whether its 24 panes still flew at the count was chance
            for (BlockPos b : BlockPos.betweenClosed(at, at.offset(8, 15, 8))) if (l.getBlockState(b).is(Blocks.GLASS)) l.setBlock(b, Blocks.BRICKS.defaultBlockState(), 2);
            // every bit leaves its item, to be counted: a house small enough for that (Wreck.PLENTY)
            var e = Destruction.open(l, at, House.cause(), 1);
            for (BlockPos b : BlockPos.betweenClosed(at, at.offset(8, 2, 8))) if (!l.getBlockState(b).isAir()) e.remove(b.immutable(), Vec3.ZERO, false);
            e.close();
        }
        var falls = ua.zentix.destruction.DestructionMod.falls();
        long patience = falls.patience;
        Own.after(test, () -> falls.patience = patience);
        int[] n = new int[3];
        test.startSequence().thenIdle(25).thenExecute(() -> {
            test.assertTrue(Destruction.falls(l, o, 1) && Destruction.falls(l, p, 1), "nothing falls yet");
            falls.patience = 2_000_000_000L;
            falls.stick(l, o);
        }).thenWaitUntil(() -> test.assertTrue(falls.slow(l, o), "nobody was told")).thenExecute(() -> {
            n[0] = count(l, o, 9, 20, 9) + things(l, o);
            n[1] = falls.aloft(l, o);
            long t = System.nanoTime();
            try {
                Destruction.finish(l, o, 300);
            } finally {
                falls.patience = patience;
            }
            double s = (System.nanoTime() - t) / 1e9;
            n[2] = count(l, o, 9, 20, 9) + things(l, o);
            int hang = hanging(l, p, 9, 20, 9);
            boolean ended = Thread.getAllStackTraces().values().stream().noneMatch(f -> Arrays.stream(f).anyMatch(e -> e.getMethodName().contains("stick")));
            System.out.printf("FALL without end: stopped in %.1f s, thread ended %b; %d blocks and things, %d in the air, %d after; beside it %d hang%n", s, ended, n[0], n[1], n[2], hang);
            test.assertTrue(s < 9 && ended && !Destruction.falls(l, o, 300), "it took " + s + " s, thread ended " + ended);
            test.assertTrue(n[1] > 30 && n[2] == n[0] + n[1], "of " + n[1] + " in the air " + (n[2] - n[0]) + " are left");
            test.assertTrue(hang == 0, hang + " blocks hang beside it");
        }).thenSucceed();
    }

    private static int things(ServerLevel l, BlockPos o) {
        return l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(45)).stream().mapToInt(i -> i.getItem().getCount()).sum();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void protectedLandStands(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 5);
        House.flats(l, o, 33, 13, 5);
        // the claim: every chunk from the house's middle on
        int from = o.getX() + 16 >> 4;
        Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (e.getLevel() == l) e.getAffectedBlocks().removeIf(p -> p.closerThan(o, 150) && p.getX() >> 4 >= from);
        };
        Own.listen(test, ExplosionEvent.Detonate.class, claim);
        int before = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(from << 4, o.getY(), o.getZ()), o.offset(32, 19, 12))) if (!l.getBlockState(p).isAir()) before++;
        int stood = before;
        knock(l, o, o.offset(32, 2, 12), o);
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int after = 0;
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(from << 4, o.getY(), o.getZ()), o.offset(32, 19, 12))) if (!l.getBlockState(p).isAir()) after++;
            test.assertTrue(after >= stood, "protected blocks " + stood + " -> " + after);
            test.assertTrue(l.getBlockState(o).isAir() || l.getBlockState(o.offset(0, 15, 0)).isAir(), "nothing fell beside the claim");
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aWorldWithoutFallsKeepsTheRest(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 6);
        House.flats(l, o, 17, 9, 3);
        int before = count(l, o, 17, 14, 9);
        var event = Destruction.open(l, o, Cause.of(Base.id("lab"), null, null, new WorldRules(true, true, true, false, false)));
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(16, 2, 8))) if (!l.getBlockState(p).isAir()) {
            event.remove(p.immutable(), Vec3.ZERO, false);
            n++;
        }
        event.close();
        int gone = n;
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling"))
                .thenExecute(() -> test.assertTrue(count(l, o, 17, 14, 9) == before - gone, "left " + count(l, o, 17, 14, 9) + " of " + before + ", knocked out " + gone)).thenSucceed();
    }

    /** A fall lives on for a while, and the next event beside it joins it: what was built meanwhile is there for it too. */
    @GameTest(template = "pad", batch = "meanwhile", timeoutTicks = 20000)
    public static void whatIsBuiltWhileAFallRunsBreaks(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 22), wall = o.offset(16, 0, 0);
        House.cottage(l, o);
        knock(l, o, o.offset(8, 2, 6), o);
        test.startSequence().thenIdle(20).thenExecute(() -> {
            for (BlockPos p : BlockPos.betweenClosed(wall, wall.offset(0, 5, 9))) l.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
            knock(l, wall, wall.offset(0, 5, 9), wall);
        }).thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int left = 0;
            for (BlockPos p : BlockPos.betweenClosed(wall.above(3), wall.offset(0, 5, 9))) if (l.getBlockState(p).is(Blocks.BRICKS)) left++;
            test.assertTrue(left == 0, left + " bricks of the new wall stand");
        }).thenSucceed();
    }

    /** A house set and hit in one tick, after somebody has looked at the place in it: it breaks all the same. */
    @GameTest(template = "pad", batch = "same_tick", timeoutTicks = 20000)
    public static void whatIsBuiltAndHitInOneTickBreaks(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 24);
        test.startSequence().thenIdle(3).thenExecute(() -> {
            Destruction.open(l, o, House.cause()).close();
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(0, 5, 9))) l.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
            knock(l, o, o.offset(0, 5, 9), o);
        }).thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int left = 0;
            for (BlockPos p : BlockPos.betweenClosed(o.above(3), o.offset(0, 5, 9))) if (l.getBlockState(p).is(Blocks.BRICKS)) left++;
            test.assertTrue(left == 0, left + " bricks stand");
        }).thenSucceed();
    }

    /** Rubble comes to rest on whoever is in the house, never in them. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void nobodyIsLeftInsideTheRubble(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 26);
        House.flats(l, o, 17, 13, 5);
        List<Mob> in = new ArrayList<>();
        for (int x = 1; x < 16; x++) for (int z = 1; z < 12; z++) {
            if (!l.getBlockState(o.offset(x, 0, z)).isAir()) continue;
            Mob sheep = EntityType.SHEEP.create(l);
            sheep.moveTo(o.getX() + x + .5, o.getY(), o.getZ() + z + .5);
            sheep.setNoAi(true);
            sheep.setInvulnerable(true);
            l.addFreshEntity(sheep);
            in.add(sheep);
        }
        knock(l, o, o.offset(16, 2, 0), o);
        knock(l, o.offset(0, 0, 1), o.offset(16, 2, 12), o);
        int[] worst = {0};
        test.startSequence().thenIdle(10).thenWaitUntil(() -> {
            worst[0] = Math.max(worst[0], (int) in.stream().filter(e -> !l.noCollision(e, e.getBoundingBox().deflate(.01))).count());
            test.assertTrue(!Destruction.falls(l, o, 60), "still falling");
        }).thenExecute(() -> {
            int stuck = (int) in.stream().filter(e -> !l.noCollision(e, e.getBoundingBox().deflate(.01))).count(), up = (int) in.stream().filter(e -> e.getY() > o.getY() + .5).count();
            System.out.println("FALL bodies: of " + in.size() + " stuck " + stuck + " (at worst " + worst[0] + "), on the rubble " + up);
            in.forEach(Mob::discard);
            test.assertTrue(stuck == 0, stuck + " stuck in the rubble");
        }).thenSucceed();
    }

    /** Blocks knocked out in one tick of a big house leave the world at once, not after the long look at what stood on them. */
    @GameTest(template = "pad", batch = "at_once", timeoutTicks = 20000)
    public static void blocksKnockedOutGoAtOnce(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 23);
        House.flats(l, o, 33, 13, 9);
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(12, 5, 6))) if (!l.getBlockState(p).isAir() && out.size() < 180) out.add(p.immutable());
        List<BlockPos> rest = new ArrayList<>(), stand = new ArrayList<>(out);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(32, 35, 12))) if (!l.getBlockState(p).isAir() && !out.contains(p)) rest.add(p.immutable());
        // by the order of things, not by a clock: how long the laws take is the machine's matter
        int[] early = new int[1];
        test.startSequence().thenIdle(40).thenExecute(() -> {
            var event = Destruction.open(l, o, Cause.of(Base.id("lab_left"), null, null, WorldRules.ALL));
            out.forEach(p -> event.remove(p, Vec3.ZERO, false));
            event.close();
        }).thenWaitUntil(() -> {
            early[0] = Math.max(early[0], ua.zentix.destruction.DestructionMod.falls().early(l, o));
            // once gone is gone: rubble may lie down there later
            stand.removeIf(p -> l.getBlockState(p).isAir());
            // without the physics library what lies down may be written in the same tick, and no tick shows the empty cell
            if (!Physics.ready()) stand.removeIf(LEFT::contains);
            test.assertTrue(stand.isEmpty(), stand.size() + " stand");
            test.assertTrue(rest.stream().anyMatch(p -> l.getBlockState(p).isAir()), "nothing else falls");
        }).thenExecute(() -> {
            // without the physics library a fall is one look, so all goes when it is over
            test.assertTrue(!Physics.ready() || early[0] == out.size(), "they waited for the look at what stood on them: before it went " + early[0]);
        }).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenSucceed();
    }

    /** What the lab's mod hears of the blocks that move. */
    private static final Map<BlockPos, BlockPos> CARRIED = new ConcurrentHashMap<>();

    /** Blocks an event of ours let go. */
    private static final Set<BlockPos> LEFT = ConcurrentHashMap.newKeySet();

    static {
        Consequences.register(Base.id("lab_left"), new Consequences() {
            @Override
            public void moved(ServerLevel level, BlockPos from, BlockPos to, int piece, Cause cause) {
                LEFT.add(from);
            }
        });
        Consequences.register(Base.id("lab_fire"), new Consequences() {
            @Override
            public void moved(ServerLevel level, BlockPos from, BlockPos to, int piece, Cause cause) {
                CARRIED.put(from, to == null ? BlockPos.ZERO : to);
            }
        });
    }

    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void whoFollowsTheEventHearsWhereBlocksWent(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 7);
        House.flats(l, o, 9, 9, 2);
        var event = Destruction.open(l, o, Cause.of(Base.id("lab_fire"), null, null, WorldRules.ALL));
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 2, 8))) event.remove(p.immutable(), Vec3.ZERO, false);
        event.close();
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int lies = 0, wrong = 0;
            for (BlockPos to : CARRIED.values()) {
                if (to.equals(BlockPos.ZERO)) continue;
                lies++;
                if (l.getBlockState(to).isAir()) wrong++;
            }
            test.assertTrue(CARRIED.size() > 100 && lies > 30 && wrong == 0, CARRIED.size() + " heard of, " + lies + " lie, " + wrong + " of them nowhere");
        }).thenSucceed();
    }

    /** What people build is not made for our laws: the game's own buildings, with their stairs, beds, vines, chains and gaps. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void theGamesOwnBuildingsFallAndNothingHangs(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        List<BlockPos> at = new ArrayList<>();
        List<Vec3i> size = new ArrayList<>();
        List<Integer> hung = new ArrayList<>(), stood = new ArrayList<>();
        for (int i = 0; i < BUILDINGS.length; i++) {
            BlockPos o = place(test, 9 + i);
            var t = l.getStructureManager().get(ResourceLocation.withDefaultNamespace(BUILDINGS[i])).orElseThrow();
            t.placeInWorld(l, o, o, new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE), l.random, 2);
            Vec3i n = t.getSize();
            at.add(o);
            size.add(n);
            hung.add(hanging(l, o, n.getX(), n.getY(), n.getZ()));
            stood.add(count(l, o, n.getX(), n.getY(), n.getZ()));
            // a ball of four metres in a wall, a third along
            BlockPos hit = o.offset(n.getX() / 3, 2, 0);
            Destruction.Event e = Destruction.open(l, hit, House.cause());
            for (BlockPos p : BlockPos.betweenClosed(hit.offset(-4, -2, -4), hit.offset(4, 4, 4))) if (p.closerThan(hit, 4.5) && !l.getBlockState(p).isAir()) e.remove(p.immutable(), Vec3.atLowerCornerOf(p.subtract(hit)), p.getX() % 2 == 0);
            e.close();
        }
        test.startSequence().thenIdle(10).thenWaitUntil(() -> {
            for (BlockPos o : at) test.assertTrue(!Destruction.falls(l, o, 60), "still falling");
        }).thenExecute(() -> {
            StringBuilder wrong = new StringBuilder();
            for (int i = 0; i < at.size(); i++) {
                Vec3i n = size.get(i);
                StringBuilder which = new StringBuilder();
                int now = hanging(l, at.get(i), n.getX(), n.getY() + 4, n.getZ(), which, false), left = count(l, at.get(i), n.getX(), n.getY() + 4, n.getZ());
                System.out.printf("FALL %s: %d -> %d blocks, hanging %d -> %d%n", BUILDINGS[i], stood.get(i), left, hung.get(i), now);
                if (now > hung.get(i)) wrong.append(BUILDINGS[i]).append(' ').append(now - hung.get(i)).append(": ").append(which);
            }
            test.assertTrue(wrong.isEmpty(), "hangs: " + wrong);
        }).thenSucceed();
    }

    /** Buildings of people, from structure files of a folder ({@link Builds}; none in CI): one charge of 50 kg, then nine more. How much goes is printed, to be judged. */
    @GameTest(template = "pad", batch = "builds", timeoutTicks = 200000)
    public static void whatPeopleBuiltFallsAndNothingHangs(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        StringBuilder wrong = new StringBuilder();
        var s = test.startSequence();
        int number = 30;
        for (var file : Builds.all()) {
            BlockPos o = place(test, number++);
            String name = file.getFileName().toString().replace(".nbt", "");
            Vec3i[] n = new Vec3i[1];
            // blocks there, blocks that hung as they were built, when struck, s, hard blocks that hung
            long[] was = new long[4];
            int[] off = new int[1];
            s = s.thenExecute(() -> n[0] = Builds.build(l, file, o)).thenIdle(20).thenExecute(() -> {
                was[0] = count(l, o, n[0].getX(), n[0].getY(), n[0].getZ());
                was[1] = hanging(l, o, n[0].getX(), n[0].getY(), n[0].getZ());
                was[3] = hanging(l, o, n[0].getX(), n[0].getY(), n[0].getZ(), null, true);
            });
            for (int round = 0; round < 2; round++) {
                int first = round == 0 ? 0 : 1, last = round == 0 ? 1 : 10;
                s = s.thenExecute(() -> {
                    was[2] = System.nanoTime();
                    for (int i = first; i < last; i++) Builds.strike(l, o, n[0], i, () -> off[0]++);
                }).thenWaitUntil(() -> test.assertTrue(off[0] == last, "the charges")).thenIdle(20).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 90), name + " still falls")).thenExecute(() -> {
                    StringBuilder which = new StringBuilder();
                    int left = 0;
                    for (BlockPos p : BlockPos.betweenClosed(o, o.offset(n[0].getX() - 1, n[0].getY() - 1, n[0].getZ() - 1))) if (!l.getBlockState(p).isAir()) left++;
                    int now = hanging(l, o, n[0].getX(), n[0].getY() + 4, n[0].getZ()), hard = hanging(l, o, n[0].getX(), n[0].getY() + 4, n[0].getZ(), which, true);
                    System.out.printf("BUILDS %s %s: %d charges, %d -> %d blocks in its place (%.0f %% gone), hanging %d -> %d, hard ones %d -> %d, %.1f s%n", name, n[0].toShortString(), last, was[0], left,
                            100. * (was[0] - left) / was[0], was[1], now, was[3], hard, (System.nanoTime() - was[2]) / 1e9);
                    // a leaf with moss on it, a vine: a few stay where a wall was grown over
                    if (hard > was[3] || now > was[1] + 20) wrong.append(name).append(' ').append(now - was[1]).append(": ").append(which).append('\n');
                });
            }
        }
        s.thenExecute(() -> test.assertTrue(wrong.isEmpty(), "hangs: " + wrong)).thenSucceed();
    }

    private static int items(ServerLevel l, BlockPos o, net.minecraft.world.item.Item what) {
        int n = 0;
        for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60))) if (i.getItem().is(what)) n += i.getItem().getCount();
        return n;
    }

    /** What is one thing before is one thing after: a chest that falls with its floor, blocks a player takes out of a house on its way down. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void nothingIsDoubled(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        BlockPos o = place(test, 20);
        House.flats(l, o, 17, 9, 4);
        List<BlockPos> chests = new ArrayList<>(), mined = new ArrayList<>();
        for (int x = 2; x < 15; x += 3) for (int floor = 1; floor < 4; floor++) for (int z : new int[]{2, 6}) {
            BlockPos p = o.offset(x, 0, z);
            while (p.getY() < o.getY() + 60 && !(l.getBlockState(p).isAir() && p.getY() >= o.getY() + 4 * floor)) p = p.above();
            (z == 2 ? chests : mined).add(p);
            l.setBlockAndUpdate(p, (z == 2 ? Blocks.CHEST : Blocks.EMERALD_BLOCK).defaultBlockState());
            if (z == 2) ((ChestBlockEntity) l.getBlockEntity(p)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        }
        int gold = 0;
        for (int x = 1; x < 16; x++) {
            BlockPos p = o.offset(x, 0, 0);
            l.setBlockAndUpdate(p.above(5), Blocks.EMERALD_ORE.defaultBlockState());
            gold++;
        }
        int ore = gold;
        knock(l, o, o.offset(16, 2, 8), o);
        for (BlockPos p : mined) l.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        test.startSequence().thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int chest = items(l, o, Items.CHEST), emerald = items(l, o, Items.EMERALD_BLOCK), ores = items(l, o, Items.EMERALD) + items(l, o, Items.EMERALD_ORE);
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(37, 24, 29))) {
                var s = l.getBlockState(p);
                if (s.is(Blocks.CHEST)) chest++;
                if (s.is(Blocks.EMERALD_BLOCK)) emerald++;
                if (s.is(Blocks.EMERALD_ORE)) ores++;
            }
            test.assertTrue(chest == chests.size(), chests.size() + " chests are " + chest);
            test.assertTrue(items(l, o, Items.DIAMOND) + chestsIn(l, o) * 7 == 7 * chests.size(), "diamonds " + items(l, o, Items.DIAMOND));
            test.assertTrue(emerald == 0, emerald + " blocks a player took lie there again");
            test.assertTrue(ores == ore || !l.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS), "ore " + ore + " -> " + ores);
        }).thenSucceed();
    }

    /** A roof that comes down on a craft breaks it and lies on the ground round it, not in it; a craft further off is not touched. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 20000)
    public static void aRoofFallsOnACraft(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (Own.noCraft(test)) return;
        if (!Physics.ready()) {
            test.succeed();
            return;
        }
        BlockPos o = place(test, 25), under = o.offset(2, 0, 2), far = o.offset(40, 0, 2);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 14, 0), o.offset(8, 16, 8))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, 0, 4), o.offset(-1, 16, 4))) l.setBlock(p, Blocks.BRICKS.defaultBlockState(), 2);
        List<SubLevelAccess> crafts = new ArrayList<>();
        // the game's test server runs ahead of Sable, which has no ground there yet: they hover, as craft in flight do
        // every part of the one under the roof too, or what the roof splits off falls out of the world before it is counted
        Map<UUID, Vec3> held = new HashMap<>();
        // looked at in the tick the rubble is written, after the writers (LOW) and before Sable moves anything: a tick later a craft may have come over it by itself
        Set<BlockPos> lies = new HashSet<>();
        int[] in = new int[1];
        // the test's last tick: it looks no longer than the test goes on, however that ends
        long[] goes = {l.getGameTime()};
        Consumer<ServerTickEvent.Post> looks = new Consumer<>() {
            @Override
            public void accept(ServerTickEvent.Post e) {
                if (l.getGameTime() > goes[0] + 2) NeoForge.EVENT_BUS.unregister(this);
                else if (!crafts.isEmpty()) for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 0, -6), o.offset(14, 13, 14))) {
                    if (l.getBlockState(p).isAir()) lies.remove(p);
                    else if (lies.add(p.immutable())) for (BlockPos b : Craft.plotBlocksAt(l, Vec3.atCenterOf(p))) if (!l.getBlockState(b).isAir()) in[0]++;
                }
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ServerTickEvent.Post.class, looks);
        test.onEachTick(() -> {
            goes[0] = l.getGameTime();
            if (crafts.isEmpty()) return;
            for (SubLevelAccess c : Craft.near(l, Vec3.atCenterOf(o), 60)) {
                Vec3 at = middle(c), to = held.computeIfAbsent(Craft.uniqueId(c), k -> at), plot = Craft.toPlot(c, at);
                Craft.push(c, plot, Craft.toPlot(c, at.add(to.subtract(at).scale(4).subtract(Craft.velocity(l, c, plot)))).subtract(plot));
            }
        });
        for (BlockPos c : List.of(under, far)) {
            // an iron floor that mostly outlasts the rest, so there is a craft for rubble to be kept out of
            for (BlockPos p : BlockPos.betweenClosed(c, c.offset(4, 4, 4))) l.setBlock(p, (p.getY() == c.getY() ? Blocks.IRON_BLOCK : Blocks.OAK_PLANKS).defaultBlockState(), 2);
            for (BlockPos p : BlockPos.betweenClosed(c.offset(1, 1, 1), c.offset(3, 3, 3))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withLevel(l),
                    "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 4, c.getY() + 4, c.getZ() + 4));
        }
        test.startSequence().thenWaitUntil(() -> {
            crafts.clear();
            for (BlockPos c : List.of(under, far)) crafts.addAll(Craft.near(l, Vec3.atCenterOf(c.offset(2, 2, 2)), 1));
            test.assertTrue(crafts.size() == 2, "crafts: " + crafts.size());
            for (int i = 0; i < 2; i++) {
                SubLevelAccess c = crafts.get(i);
                held.put(Craft.uniqueId(c), middle(c).add(Vec3.atLowerCornerOf(i == 0 ? under : far).add(2.5, 3, 2.5)).subtract(Craft.center(c)));
            }
        }).thenIdle(20).thenExecute(() -> {
            for (int i = 0; i < 2; i++) test.assertTrue(Craft.center(crafts.get(i)).distanceTo(Vec3.atLowerCornerOf(i == 0 ? under : far).add(2.5, 3, 2.5)) < 1.5, "it does not hover: " + Craft.center(crafts.get(i)).subtract(Vec3.atLowerCornerOf(o)));
            test.assertTrue(BlastGameTests.planks(l, crafts.get(0)) == 73, "it is not whole before");
            knock(l, o.offset(-1, 0, 4), o.offset(-1, 13, 4), o);
        }).thenIdle(10).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(l, o, 60), "still falling")).thenExecute(() -> {
            int left = 0, iron = 0;
            for (SubLevelAccess c : Craft.near(l, Vec3.atCenterOf(o), 30)) {
                left += BlastGameTests.planks(l, c);
                for (BlockPos p : Craft.plotCells(c)) if (l.getBlockState(p).is(Blocks.IRON_BLOCK)) iron++;
            }
            int bricks = count(l, o, 9, 17, 9), dropped = items(l, o, Items.OAK_PLANKS), metal = items(l, o, Items.IRON_BLOCK);
            System.out.println("FALL craft: " + left + " of 73 planks and " + iron + " of 25 iron left, " + dropped + " and " + metal + " as items, " + bricks + " blocks lie round it, " + in[0] + " in it");
            // how much holds is chance, 3 to 23 of the iron; but nothing of a craft vanishes
            test.assertTrue(left + dropped == 73 && iron + metal == 25, "of 73 planks " + (left + dropped) + ", of 25 iron " + (iron + metal) + " left or dropped");
            test.assertTrue(left < 65, "the roof went through it: " + left + " planks");
            test.assertTrue(in[0] == 0, in[0] + " blocks of rubble were laid into it");
            test.assertTrue(dropped > 0, "nothing of it dropped");
            test.assertTrue(BlastGameTests.planks(l, crafts.get(1)) == 73, "the far one was touched");
        }).thenSucceed();
    }

    /** A blow makes no craft faster than 30 m/s, but one against its flight slows it at any speed. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void aBlowSlowsAFastCraft(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (Own.noCraft(test)) return;
        BlockPos at = place(test, 27).offset(2, 8, 2);
        l.setBlock(at, Blocks.IRON_BLOCK.defaultBlockState(), 2);
        l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withLevel(l),
                "sable assemble area %d %d %d %d %d %d".formatted(at.getX(), at.getY(), at.getZ(), at.getX(), at.getY(), at.getZ()));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(Craft.near(l, Vec3.atCenterOf(at), 1).size() == 1, "no craft yet")).thenExecute(() -> {
            SubLevelAccess c = Craft.near(l, Vec3.atCenterOf(at), 1).getFirst();
            Vec3 mid = Craft.toPlot(c, Craft.center(c));
            Craft.push(c, mid, new Vec3(60, 0, 0));
            double on = Craft.velocity(l, c, mid).x;
            Craft.push(c, mid, new Vec3(-20, 0, 0));
            double back = Craft.velocity(l, c, mid).x;
            test.assertTrue(Math.abs(on - 30) < 1, "a blow of 60 m/s gave it " + on);
            test.assertTrue(Math.abs(back - 10) < 1, "a blow of 20 m/s against 30 leaves " + back);
        }).thenSucceed();
    }

    /** A craft that flies faster than a block a tick still has all its blocks in {@link Craft#plotBox}. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 1200)
    public static void theBlocksOfAFastCraftAreFound(GameTestHelper test) {
        ServerLevel l = test.getLevel();
        if (Own.noCraft(test)) return;
        BlockPos at = place(test, 28).offset(2, 12, -20);
        l.setBlock(at, Blocks.IRON_BLOCK.defaultBlockState(), 2);
        l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withLevel(l),
                "sable assemble area %d %d %d %d %d %d".formatted(at.getX(), at.getY(), at.getZ(), at.getX(), at.getY(), at.getZ()));
        SubLevelAccess[] craft = new SubLevelAccess[1];
        int[] seen = new int[2];
        test.onEachTick(() -> {
            if (craft[0] == null || seen[0] == 20) return;
            seen[0]++;
            for (BlockPos p : Craft.plotCells(craft[0])) if (l.getBlockState(p).is(Blocks.IRON_BLOCK)) seen[1]++;
        });
        test.startSequence().thenWaitUntil(() -> test.assertTrue(Craft.near(l, Vec3.atCenterOf(at), 1).size() == 1, "no craft yet")).thenExecute(() -> {
            craft[0] = Craft.near(l, Vec3.atCenterOf(at), 1).getFirst();
            Craft.push(craft[0], Craft.toPlot(craft[0], Craft.center(craft[0])), new Vec3(0, 0, 30));
        }).thenWaitUntil(() -> test.assertTrue(seen[0] == 20, "it flies")).thenExecute(() -> {
            double flown = Craft.center(craft[0]).z - at.getZ();
            test.assertTrue(flown > 20, "it did not fly: " + flown);
            test.assertTrue(seen[1] == 20, "its block was found in " + seen[1] + " ticks of 20");
        }).thenSucceed();
    }

    private static int chestsIn(ServerLevel l, BlockPos o) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(37, 24, 29))) if (l.getBlockEntity(p) instanceof ChestBlockEntity c && !c.isEmpty()) n++;
        return n;
    }

    private static final String[] BUILDINGS = {"village/plains/houses/plains_big_house_1", "village/plains/houses/plains_temple_3", "village/taiga/houses/taiga_temple_1", "village/desert/houses/desert_temple_1",
            "village/savanna/houses/savanna_medium_house_1", "village/snowy/houses/snowy_temple_1", "pillager_outpost/watchtower", "shipwreck/with_mast", "woodland_mansion/entrance", "ancient_city/city_center/city_center_2"};
}
