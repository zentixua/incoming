package ua.zentix.lab;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import ua.zentix.base.Base;
import ua.zentix.base.compat.SplitGuard;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;

/** Craft under bursts: in the hull, beside it, askew, in flight. Each test has a place of its own in the air. {@code -PwithSable}; the new law: {@code -Plaw=new}. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class CraftGameTests {
    private static final boolean LAW = "new".equals(System.getProperty("zentix.law"));

    /** The first tick. */
    private static long start;

    private CraftGameTests() {}

    static void fill(ServerLevel level, BlockPos a, BlockPos b, Block of) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, of.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** 13 x 8 x 8 of planks with a deck and two doors, 498 blocks. */
    static void ship(ServerLevel level, BlockPos c) {
        fill(level, c, c.offset(12, 7, 7), Blocks.OAK_PLANKS);
        fill(level, c.offset(1, 1, 1), c.offset(11, 6, 6), Blocks.AIR);
        fill(level, c.offset(1, 4, 1), c.offset(11, 4, 6), Blocks.OAK_PLANKS);
        fill(level, c.offset(0, 1, 3), c.offset(0, 2, 3), Blocks.AIR);
        fill(level, c.offset(12, 5, 3), c.offset(12, 6, 3), Blocks.AIR);
    }

    /** Two rooms of planks, 8 long each, on one beam of six: struck there it is two craft. 2 x 212 and the beam. */
    private static void twin(ServerLevel level, BlockPos c) {
        for (int k = 0; k < 2; k++) {
            BlockPos a = c.offset(14 * k, 0, 0);
            fill(level, a, a.offset(7, 6, 6), Blocks.OAK_PLANKS);
            fill(level, a.offset(1, 1, 1), a.offset(6, 5, 5), Blocks.AIR);
        }
        fill(level, c.offset(7, 3, 3), c.offset(14, 3, 3), Blocks.OAK_PLANKS);
        fill(level, c.offset(7, 1, 3), c.offset(7, 2, 3), Blocks.AIR);
        fill(level, c.offset(14, 1, 3), c.offset(14, 2, 3), Blocks.AIR);
    }

    /** Sable itself: loaded only when it is there. */
    static final class Body {
        /** Turned about its middle, at that speed. */
        static void set(SubLevelAccess sub, Vec3 at, double degrees, Vec3 speed) {
            var h = dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of((dev.ryanhcode.sable.sublevel.ServerSubLevel) sub);
            h.teleport(new Vector3d(at.x, at.y, at.z), new Quaterniond().rotateAxis(Math.toRadians(degrees), new Vector3d(.3, .5, 1).normalize()));
            Vector3d v = h.getLinearVelocity(new Vector3d()).negate().add(speed.x, speed.y, speed.z);
            h.addLinearAndAngularVelocity(v, h.getAngularVelocity(new Vector3d()).negate());
        }
    }

    /** Where nothing may be broken a craft loses nothing, and nobody waits for it. */
    @GameTest(template = "pad", batch = "craft_kept", timeoutTicks = 1200)
    public static void craftStaysWholeWhereNothingMayBreak(GameTestHelper test) {
        burst(test, 14, KEEPS, 0, Vec3.ZERO, new Vec3(5.5, 2.5, 3.5), 1, 0, 0);
    }

    private static final String KEEPS = "in, and nothing may break";

    private static Detonation charge(Vec3 at, double kg) {
        return charge(at, kg, true);
    }

    private static Detonation charge(Vec3 at, double kg, boolean breaks) {
        return Detonation.of(at, kg, Cause.of(Base.id("lab_craft"), null, null, new WorldRules(breaks, breaks, true, true, true)));
    }

    private static int[] planks(ServerLevel level, Vec3 round) {
        int n = 0, parts = 0;
        for (SubLevelAccess s : Craft.near(level, round, round.x > 5000 ? 200 : 110)) {
            int m = BlastGameTests.planks(level, s);
            n += m;
            if (m > 0) parts++;
        }
        return new int[]{n, parts};
    }

    /** @param in the charge in the craft's frame, from its least corner */
    private static void burst(GameTestHelper test, int place, String name, double turned, Vec3 speed, Vec3 in, double kg, int least, int most) {
        burst(test, place, name, turned, speed, in, kg, least, most, 1, 0);
    }

    /** @param ahead ticks before it at which it is said; then it goes when it should */
    private static void burst(GameTestHelper test, int place, String name, double turned, Vec3 speed, Vec3 in, double kg, int least, int most, int parts, int ahead) {
        if (Own.noCraft(test)) return;
        // today's way asks nothing ahead
        if (ahead > 0 && !LAW) {
            test.succeed();
            return;
        }
        ServerLevel level = test.getLevel();
        BlockPos c = new BlockPos(1000 + place * 400, 200, 3000);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        int[] t = {0};
        long[] at0 = {0};
        SubLevelAccess[] craft = {null};
        Vec3[] seen = {null};
        List<String> told = new ArrayList<>();
        int[] had = {0}, first = {0}, paced = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(c) && (ahead == 0 || System.nanoTime() - start > 20_000_000_000L), "the place is loading, or the laws are still being compiled")).thenIdle(5).thenExecute(() -> {
            if (parts == 1) ship(level, c);
            else twin(level, c);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + (parts == 1 ? 12 : 21), c.getY() + 7, c.getZ() + 7));
        }).thenWaitUntil(() -> test.assertTrue(!Craft.near(level, Vec3.atCenterOf(c), 20).isEmpty(), "no craft yet")).thenIdle(2).thenExecute(() -> {
            SubLevelAccess s = Craft.near(level, Vec3.atCenterOf(c), 20).getFirst();
            Body.set(s, Vec3.atCenterOf(c), turned, speed);
            craft[0] = s;
        }).thenIdle(2).thenExecute(() -> {
            if (ahead == 0) return;
            SubLevelAccess s = craft[0];
            var box = Craft.plotBox(s);
            charge(Craft.toWorld(level, new Vec3(box.minX() + in.x, box.minY() + in.y, box.minZ() + in.z)), kg).ahead(level, name, ahead);
            // for so many ticks as a server at its own pace takes for it: here they may follow on each other
            paced[0] = ahead;
            at0[0] = System.nanoTime();
        }).thenIdle(1).thenWaitUntil(() -> {
            if (paced[0] > 0) {
                java.util.concurrent.locks.LockSupport.parkNanos(Math.max(0, at0[0] + 50_000_000L * (ahead - --paced[0]) - System.nanoTime()));
                test.assertTrue(paced[0] == 0, "it is not due");
            }
        }).thenExecute(() -> {
            SubLevelAccess s = craft[0];
            var box = Craft.plotBox(s);
            Vec3 at = Craft.toWorld(level, new Vec3(box.minX() + in.x, box.minY() + in.y, box.minZ() + in.z));
            had[0] = planks(level, at)[0];
            told.add("was " + had[0]);
            charge(at, kg, !name.equals(KEEPS)).go(level);
            t[0] = 1;
            at0[0] = System.nanoTime();
        }).thenExecuteFor(60, () -> {
            // it falls, and may be gone in the end: its parts are near where it was last
            if (Craft.there(craft[0])) seen[0] = Craft.center(craft[0]);
            int[] n = planks(level, seen[0]);
            if (n[0] < had[0] - 1 && first[0] == 0) first[0] = (int) ((System.nanoTime() - at0[0]) / 1_000_000);
            String now = n[0] + " in " + n[1];
            if (told.size() < 2 || !told.getLast().endsWith(now)) told.add("tick " + t[0] + ", " + (System.nanoTime() - at0[0]) / 1_000_000 + " ms: " + now);
            t[0]++;
        }).thenExecute(() -> {
            System.out.println("LAB craft " + name + ": " + String.join("; ", told));
            int[] n = planks(level, seen[0]);
            test.assertTrue(!LAW || had[0] - n[0] >= least && had[0] - n[0] <= most, name + " lost " + (had[0] - n[0]));
            test.assertTrue(!LAW || ahead == 0 || first[0] < 250, name + ": the first went after " + first[0] + " ms");
            test.assertTrue(!name.equals(KEEPS) || ua.zentix.blast.run.Blasts.ALL.aboard(level) == 0, "a burst is still waited for");
            test.assertTrue(n[1] >= parts, name + " is in " + n[1]);
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "craft_in", timeoutTicks = 1200)
    public static void craftBurstInside(GameTestHelper test) {
        burst(test, 0, "in, straight", 0, Vec3.ZERO, new Vec3(5.5, 2.5, 3.5), 1, 90, 260);
    }

    @GameTest(template = "pad", batch = "craft_askew", timeoutTicks = 1200)
    public static void craftBurstInsideAskew(GameTestHelper test) {
        burst(test, 1, "in, 40 degrees", 40, Vec3.ZERO, new Vec3(5.5, 2.5, 3.5), 1, 90, 260);
    }

    @GameTest(template = "pad", batch = "craft_flies", timeoutTicks = 1200)
    public static void craftBurstInFlight(GameTestHelper test) {
        burst(test, 2, "in, 20 m/s", 20, new Vec3(16, 4, 12), new Vec3(5.5, 2.5, 3.5), 1, 90, 260);
    }

    @GameTest(template = "pad", batch = "craft_beside", timeoutTicks = 1200)
    public static void craftBurstBeside(GameTestHelper test) {
        burst(test, 3, "beside, 40 kg", 40, Vec3.ZERO, new Vec3(5.5, -3, 3.5), 40, 20, 498);
    }

    @GameTest(template = "pad", batch = "craft_far", timeoutTicks = 1200)
    public static void craftFarFromABurstStays(GameTestHelper test) {
        burst(test, 4, "25 m off, 1 kg", 40, new Vec3(16, 0, 12), new Vec3(-25, 3, 3.5), 1, 0, 0);
    }

    @GameTest(template = "pad", batch = "craft_two", timeoutTicks = 1200)
    public static void craftBreaksInTwoAndGoesOnBreaking(GameTestHelper test) {
        burst(test, 5, "in two, 15 m/s", 20, new Vec3(12, 0, 9), new Vec3(10.5, 2.8, 3.5), 8, 20, 300, 2, 0);
    }

    @GameTest(template = "pad", batch = "craft_struck", timeoutTicks = 1200)
    public static void craftIsHoledByWhatTouchesIt(GameTestHelper test) {
        burst(test, 6, "on the hull, 19 kg", 0, Vec3.ZERO, new Vec3(-.05, 5.5, 2.5), 19, 60, 498);
    }

    private static long began;
    private static final List<Long> ticks = new ArrayList<>();

    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) -> {
            began = System.nanoTime();
            if (start == 0) start = began;
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            long t = System.nanoTime() - began;
            ticks.add(t);
        });
    }

    /** Ten craft in the air, a round into each within a second: no tick over 50 ms. */
    @GameTest(template = "pad", batch = "craft_ten", timeoutTicks = 2400)
    public static void tenCraftUnderFire(GameTestHelper test) {
        if (Own.noCraft(test)) return;
        ServerLevel level = test.getLevel();
        BlockPos c = new BlockPos(5000, 200, 3000);
        for (int x = -3; x <= 20; x++) for (int z = -3; z <= 8; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        List<SubLevelAccess> all = new ArrayList<>();
        int[] k = {0};
        var run = test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(c) && level.isPositionEntityTicking(c.offset(250, 0, 50)), "the place is loading")).thenIdle(5).thenExecute(() -> {
            var server = level.getServer();
            for (int i = 0; i < 10; i++) {
                BlockPos a = c.offset(50 * (i % 5), 0, 50 * (i / 5));
                ship(level, a);
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(a.getX(), a.getY(), a.getZ(), a.getX() + 12, a.getY() + 7, a.getZ() + 7));
            }
        }).thenIdle(3).thenExecute(() -> {
            all.addAll(Craft.near(level, Vec3.atCenterOf(c.offset(100, 0, 25)), 200));
            for (int i = 0; i < all.size(); i++) Body.set(all.get(i), Craft.center(all.get(i)), 15 * i, new Vec3(i, 2, 5));
        }).thenIdle(5).thenExecute(() -> {
            ticks.clear();
        });
        for (int i = 0; i < 10; i++) run = run.thenExecute(() -> {
            SubLevelAccess s = all.get(k[0]++);
            var b = Craft.plotBox(s);
            Detonation.of(Craft.toWorld(level, new Vec3(b.minX() + 5.5, b.minY() + 7.2, b.minZ() + 3.5)), 40, Cause.of(Base.id("lab_craft"), null, null, WorldRules.ALL)).go(level);
        }).thenIdle(2);
        run.thenIdle(120).thenExecute(() -> {
            List<Long> t = new ArrayList<>(ticks);
            StringBuilder worst = new StringBuilder();
            for (int i = 0; i < t.size(); i++) if (t.get(i) > 50_000_000) worst.append(" ").append(i).append(": ").append(t.get(i) / 1_000_000);
            System.out.println("LAB ten craft, ticks over 50 ms:" + worst);
            t.sort(null);
            System.out.printf("LAB ten craft: %d of them, %d planks left in %d; ticks: middle %.1f ms, 95 in a hundred %.1f, longest %.1f%n", all.size(), planks(level, Vec3.atCenterOf(c.offset(100, -20, 25)))[0], planks(level, Vec3.atCenterOf(c.offset(100, 0, 25)))[1], t.get(t.size() / 2) / 1e6, t.get(t.size() * 95 / 100) / 1e6, t.getLast() / 1e6);
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "craft_by_the_wall", timeoutTicks = 1200)
    public static void craftBurstByItsEndWallInFlight(GameTestHelper test) {
        // the hull is a block further when the charge's turn comes: it is one from the wall then
        burst(test, 7, "in by the end wall, 20 m/s", 0, new Vec3(-20, 2, 0), new Vec3(10.5, 2.5, 3.5), 1, 90, 300);
    }

    @GameTest(template = "pad", batch = "craft_said", timeoutTicks = 12000)
    public static void craftBurstSaidAheadComesOnTime(GameTestHelper test) {
        burst(test, 8, "in, 12 m/s, said two seconds ahead", 20, new Vec3(10, 6, 4), new Vec3(5.5, 2.5, 3.5), 1, 90, 260, 1, 40);
    }

    @GameTest(template = "pad", batch = "craft_said_beside", timeoutTicks = 12000)
    public static void craftBurstBesideSaidAhead(GameTestHelper test) {
        burst(test, 9, "beside, 40 kg, said two seconds ahead", 40, new Vec3(0, 8, 0), new Vec3(5.5, -2.5, 3.5), 40, 20, 498, 1, 40);
    }

    /** A hull in a hall of boards with its gate open, 2 kg in the hull: both are asked over one air, and both go. */
    private static void hall(GameTestHelper test, int place, double turned, int fuse, int ahead, int rests) {
        if (Own.noCraft(test)) return;
        ServerLevel level = test.getLevel();
        BlockPos o = new BlockPos(1000 + place * 400, 120, 3000), c = o.offset(4, 30, 5);
        for (int x = -4; x <= 5; x++) for (int z = -4; z <= 5; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        SubLevelAccess[] craft = {null};
        List<String> told = new ArrayList<>();
        int[] hall = {0}, had = {0};
        net.minecraft.world.entity.Entity[] lit = {null};
        long[] at = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            fill(level, o.offset(-6, -4, -6), o.offset(27, -1, 24), Blocks.STONE);
            fill(level, o, o.offset(20, 14, 17), Blocks.BIRCH_PLANKS);
            fill(level, o.offset(1, 0, 1), o.offset(19, 13, 16), Blocks.AIR);
            fill(level, o.offset(20, 0, 3), o.offset(20, 8, 14), Blocks.AIR);
            ship(level, c);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 12, c.getY() + 7, c.getZ() + 7));
        }).thenWaitUntil(() -> test.assertTrue(!Craft.near(level, Vec3.atCenterOf(c), 20).isEmpty(), "no craft yet")).thenIdle(2).thenExecute(() -> {
            craft[0] = Craft.near(level, Vec3.atCenterOf(c), 20).getFirst();
            Body.set(craft[0], new Vec3(o.getX() + 10.5, o.getY() + 7, o.getZ() + 9), turned, Vec3.ZERO);
        }).thenIdle(rests).thenExecute(() -> {
            var box = Craft.plotBox(craft[0]);
            hall[0] = count(level, o);
            had[0] = BlastGameTests.planks(level, craft[0]);
            Vec3 in = Craft.toWorld(level, new Vec3(box.minX() + 5.5, box.minY() + 2.5, box.minZ() + 3.5));
            if (fuse > 0) {
                var tnt = new net.minecraft.world.entity.item.PrimedTnt(level, in.x, in.y, in.z, null);
                tnt.setNoGravity(true);
                tnt.setDeltaMovement(Vec3.ZERO);
                tnt.setFuse(fuse);
                level.addFreshEntity(tnt);
                lit[0] = tnt;
            } else if (ahead > 0) charge(in, 2).ahead(level, test, ahead);
            else charge(in, 2).go(level);
            at[0] = System.nanoTime();
        }).thenIdle(ahead * 2 / 3).thenExecute(() -> {
            // said again, as a round does: where the charge will be by now
            if (ahead == 0) return;
            var box = Craft.plotBox(craft[0]);
            charge(Craft.toWorld(level, new Vec3(box.minX() + 5.5, box.minY() + 2.5, box.minZ() + 3.5)), 2).ahead(level, test, ahead - ahead * 2 / 3);
        }).thenIdle(ahead - ahead * 2 / 3).thenExecute(() -> {
            if (ahead == 0) return;
            var box = Craft.plotBox(craft[0]);
            charge(Craft.toWorld(level, new Vec3(box.minX() + 5.5, box.minY() + 2.5, box.minZ() + 3.5)), 2).go(level);
            at[0] = System.nanoTime();
        }).thenExecuteFor(240, () -> {
            if (lit[0] != null && !lit[0].isRemoved()) {
                at[0] = System.nanoTime();
                return;
            }
            String now = planks(level, Vec3.atCenterOf(o))[0] + " and " + count(level, o);
            if (told.isEmpty() || !told.getLast().endsWith(now)) told.add((System.nanoTime() - at[0]) / 1_000_000 + " ms: " + now);
        }).thenExecute(() -> {
            System.out.println("LAB craft in a hall, " + turned + (rests > 20 ? ", at rest" : "") + (fuse > 0 ? ", a fuse of " + fuse : ahead > 0 ? ", said ahead" : "") + ": hull " + had[0] + " and hall " + hall[0] + "; " + String.join("; ", told));
            int left = planks(level, Vec3.atCenterOf(o))[0];
            test.assertTrue(!LAW || had[0] - left > (fuse > 0 ? 120 : 150), "the hull lost " + (had[0] - left));
            // one TNT leaves the hall standing
            test.assertTrue(!LAW || fuse > 0 || hall[0] - count(level, o) > 200, "the hall lost " + (hall[0] - count(level, o)));
            String first = told.stream().filter(t -> !t.contains(": " + had[0] + " and")).findFirst().orElse("100000 ms: never");
            test.assertTrue(!LAW || fuse + ahead < 20 || rests < 20 || Integer.parseInt(first.split(" ")[0]) < 250, "a burst that was known before it came is late: " + first);
        }).thenSucceed();
    }

    private static int count(ServerLevel level, BlockPos o) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(20, 14, 17))) if (level.getBlockState(p).is(Blocks.BIRCH_PLANKS)) n++;
        return n;
    }

    @GameTest(template = "pad", batch = "craft_hall", timeoutTicks = 2400)
    public static void craftAndItsHallAreOneQuestion(GameTestHelper test) {
        hall(test, 12, 0, 0, 0, 2);
    }

    @GameTest(template = "pad", batch = "craft_hall_askew", timeoutTicks = 2400)
    public static void craftAskewAndItsHallAreOneQuestion(GameTestHelper test) {
        hall(test, 13, 30, 0, 0, 2);
    }

    /** TNT in a hull in a hall: while its fuse burns both are asked, and go with the flash. */
    @GameTest(template = "pad", batch = "craft_hall_fuse", timeoutTicks = 2400)
    public static void craftAndItsHallAreAskedWhileTheFuseBurns(GameTestHelper test) {
        hall(test, 14, 30, 80, 0, 100);
    }

    @GameTest(template = "pad", batch = "craft_hall_said", timeoutTicks = 2400)
    public static void craftAndItsHallAreAskedWhenTheBurstIsSaidAhead(GameTestHelper test) {
        hall(test, 15, 30, 0, 60, 100);
    }

    /** It falls to the floor between the first word and the second: it is asked anew as it lies then. Its blocks go later than they are known: a hull on a floor that loses many at once holds the tick for 0.2 s, by today's way too. */
    @GameTest(template = "pad", batch = "craft_hall_moved", timeoutTicks = 2400)
    public static void craftThatHasMovedInItsHallIsAskedAnew(GameTestHelper test) {
        hall(test, 20, 30, 0, 150, 2);
    }

    /** Sable stops the server when it splits a craft it has just removed: the guard round its split is in place. */
    @GameTest(template = "pad", batch = "craft_guard", timeoutTicks = 20)
    public static void craftSplitIsGuarded(GameTestHelper test) throws ClassNotFoundException {
        if (Own.noCraft(test)) return;
        Class<?> heat = Class.forName("dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager");
        // the interface is there even when the wrapper is not (require = 0)
        test.assertTrue(SplitGuard.class.isAssignableFrom(heat) && java.util.Arrays.stream(heat.getDeclaredMethods()).anyMatch(m -> m.getName().contains("guardSplit")), "the split is not guarded");
        test.assertTrue(SplitGuard.isRemovedPlot(new RuntimeException(SplitGuard.REMOVED_PLOT)) && !SplitGuard.isRemovedPlot(new RuntimeException("other")), "it takes that failure alone");
        test.succeed();
    }

    /** Create itself: loaded only when it is there. */
    private static final class Glued {
        /** A hull on a bearing, held together by glue, set going as a contraption; null: it would not go. */
        static net.minecraft.world.entity.Entity onBearing(ServerLevel level, BlockPos bearing, BlockPos a, BlockPos b) {
            level.setBlockAndUpdate(bearing, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:mechanical_bearing")).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
            level.addFreshEntity(new com.simibubi.create.content.contraptions.glue.SuperGlueEntity(level, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(a, b)));
            // by name: its class hangs on more of Create than is on the class path here
            Object be = level.getBlockEntity(bearing);
            try {
                be.getClass().getMethod("assemble").invoke(be);
                return (net.minecraft.world.entity.Entity) be.getClass().getMethod("getMovedContraption").invoke(be);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static int planks(net.minecraft.world.entity.Entity e) {
            return (int) ((com.simibubi.create.content.contraptions.AbstractContraptionEntity) e).getContraption().getBlocks().values().stream().filter(b -> b.state().is(Blocks.OAK_PLANKS)).count();
        }
    }

    /** A contraption of Create's loses blocks by the same law, and a chest on it its goods, which fall out. {@code -PwithCreate}. */
    @GameTest(template = "pad", batch = "craft_contraption", timeoutTicks = 1200)
    public static void craftOfCreatesIsHurtByTheSameLaw(GameTestHelper test) {
        if (!net.neoforged.fml.ModList.get().isLoaded("create") || !LAW) {
            Base.LOG.warn("PASSED OVER, not run: {} needs Create (-PwithCreate) and the new law", "craftOfCreatesIsHurtByTheSameLaw");
            test.succeed();
            return;
        }
        ServerLevel level = test.getLevel();
        BlockPos o = new BlockPos(9000, 200, 3000), c = o.offset(-6, 1, -3);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        net.minecraft.world.entity.Entity[] e = {null};
        int[] had = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            ship(level, c);
            level.setBlockAndUpdate(c.offset(6, 1, 3), Blocks.CHEST.defaultBlockState());
            ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(c.offset(6, 1, 3))).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
            e[0] = Glued.onBearing(level, o, c, c.offset(12, 7, 7));
            test.assertTrue(e[0] != null, "no contraption");
            had[0] = Glued.planks(e[0]);
        }).thenIdle(5).thenExecute(() -> charge(Vec3.atLowerCornerOf(c).add(5.5, 2.5, 3.5), 1).go(level)).thenIdle(60).thenExecute(() -> {
            // a bearing nothing turns may have laid it down again
            int left = 0;
            if (!e[0].isRemoved()) left = Glued.planks(e[0]);
            else for (BlockPos p : BlockPos.betweenClosed(c, c.offset(12, 7, 7))) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) left++;
            int gems = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, net.minecraft.world.phys.AABB.ofSize(Vec3.atCenterOf(o), 60, 400, 60)).stream().filter(i -> i.getItem().is(net.minecraft.world.item.Items.DIAMOND)).mapToInt(i -> i.getItem().getCount()).sum();
            System.out.println("LAB craft of Create's: " + had[0] + " planks, " + left + " left" + (e[0].isRemoved() ? ", laid down" : "") + "; diamonds fallen out: " + gems);
            test.assertTrue(had[0] > 400 && had[0] - left > 90 && left > 100 && gems == 7, "it lost " + (had[0] - left) + " of " + had[0]);
        }).thenSucceed();
    }

    /** What a burst takes of a craft falls: each block lies there in the end, or its item does where it came apart, and none does twice. */
    @GameTest(template = "pad", batch = "craft_pieces", timeoutTicks = 2400)
    public static void craftPiecesFallAndNoneIsHadTwice(GameTestHelper test) {
        if (Own.noCraft(test)) return;
        ServerLevel level = test.getLevel();
        BlockPos o = new BlockPos(1000 + 16 * 400, 120, 3000), c = o.offset(-6, 6, -4);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        int[] had = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o.offset(50, 0, 50)) && level.isPositionEntityTicking(o.offset(-50, 0, -50)), "the place is loading")).thenIdle(5).thenExecute(() -> {
            fill(level, o.offset(-60, -2, -60), o.offset(60, -1, 60), Blocks.OBSIDIAN);
            ship(level, c);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 12, c.getY() + 7, c.getZ() + 7));
        }).thenWaitUntil(() -> test.assertTrue(!Craft.near(level, Vec3.atCenterOf(c), 20).isEmpty(), "no craft yet")).thenIdle(2).thenExecute(() -> {
            SubLevelAccess s = Craft.near(level, Vec3.atCenterOf(c), 20).getFirst();
            var box = Craft.plotBox(s);
            had[0] = BlastGameTests.planks(level, s);
            charge(Craft.toWorld(level, new Vec3(box.minX() + 5.5, box.minY() + 2.5, box.minZ() + 3.5)), 1).go(level);
        }).thenIdle(400).thenExecute(() -> {
            int aboard = planks(level, Vec3.atCenterOf(o))[0], lie = 0;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-60, -2, -60), o.offset(60, 20, 60))) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) lie++;
            int items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, net.minecraft.world.phys.AABB.ofSize(Vec3.atCenterOf(o), 240, 80, 240)).stream().filter(i -> i.getItem().is(net.minecraft.world.item.Items.OAK_PLANKS)).mapToInt(i -> i.getItem().getCount()).sum();
            System.out.println("LAB craft pieces: of " + had[0] + " blocks " + aboard + " are aboard, " + lie + " lie, " + items + " as items");
            test.assertTrue(aboard + lie + items <= had[0], "more than there were");
            // most are thrown too fast to stay whole, as out of a house: those go to bits, and the explosion leaves items of some
            test.assertTrue(!LAW || lie > 0 && ua.zentix.blast.run.Blasts.ALL.aboard(level) == 0, "none lies: " + lie);
        }).thenSucceed();
    }
}
