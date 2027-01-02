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
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;

/** Craft under bursts: in the hull, beside it, askew, in flight. Each test has a place of its own in the air. {@code -PwithSable}; the new law: {@code -Plaw=new}. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class CraftGameTests {
    private static final boolean LAW = "new".equals(System.getProperty("zentix.law"));

    private CraftGameTests() {}

    private static void fill(ServerLevel level, BlockPos a, BlockPos b, Block of) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, of.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** 13 x 8 x 8 of planks with a deck and two doors, 498 blocks. */
    private static void ship(ServerLevel level, BlockPos c) {
        fill(level, c, c.offset(12, 7, 7), Blocks.OAK_PLANKS);
        fill(level, c.offset(1, 1, 1), c.offset(11, 6, 6), Blocks.AIR);
        fill(level, c.offset(1, 4, 1), c.offset(11, 4, 6), Blocks.OAK_PLANKS);
        fill(level, c.offset(0, 1, 3), c.offset(0, 2, 3), Blocks.AIR);
        fill(level, c.offset(12, 5, 3), c.offset(12, 6, 3), Blocks.AIR);
    }

    /** Sable itself: loaded only when it is there. */
    private static final class Body {
        /** Turned about its middle, at that speed. */
        static void set(SubLevelAccess sub, Vec3 at, double degrees, Vec3 speed) {
            var h = dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of((dev.ryanhcode.sable.sublevel.ServerSubLevel) sub);
            h.teleport(new Vector3d(at.x, at.y, at.z), new Quaterniond().rotateAxis(Math.toRadians(degrees), new Vector3d(.3, .5, 1).normalize()));
            Vector3d v = h.getLinearVelocity(new Vector3d()).negate().add(speed.x, speed.y, speed.z);
            h.addLinearAndAngularVelocity(v, h.getAngularVelocity(new Vector3d()).negate());
        }
    }

    private static int[] planks(ServerLevel level, Vec3 round) {
        int n = 0, parts = 0;
        for (SubLevelAccess s : Craft.near(level, round, 60)) {
            int m = BlastGameTests.planks(level, s);
            n += m;
            if (m > 0) parts++;
        }
        return new int[]{n, parts};
    }

    /** @param in the charge in the craft's frame, from its least corner */
    private static void burst(GameTestHelper test, int place, String name, double turned, Vec3 speed, Vec3 in, double kg, int least, int most) {
        if (Own.noCraft(test)) return;
        ServerLevel level = test.getLevel();
        BlockPos c = new BlockPos(1000 + place * 400, 200, 3000);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        int[] t = {0};
        long[] at0 = {0};
        List<String> told = new ArrayList<>();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(c), "the place is loading")).thenIdle(5).thenExecute(() -> {
            ship(level, c);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 12, c.getY() + 7, c.getZ() + 7));
        }).thenWaitUntil(() -> test.assertTrue(!Craft.near(level, Vec3.atCenterOf(c), 20).isEmpty(), "no craft yet")).thenIdle(2).thenExecute(() -> {
            SubLevelAccess s = Craft.near(level, Vec3.atCenterOf(c), 20).getFirst();
            Body.set(s, Vec3.atCenterOf(c), turned, speed);
        }).thenIdle(2).thenExecute(() -> {
            SubLevelAccess s = Craft.near(level, Vec3.atCenterOf(c), 20).getFirst();
            var box = Craft.plotBox(s);
            Vec3 at = Craft.toWorld(level, new Vec3(box.minX() + in.x, box.minY() + in.y, box.minZ() + in.z));
            told.add("was " + planks(level, at)[0]);
            Detonation.of(at, kg, Cause.of(Base.id("lab_craft"), null, null, WorldRules.ALL)).go(level);
            t[0] = 1;
            at0[0] = System.nanoTime();
        }).thenExecuteFor(60, () -> {
            int[] n = planks(level, Vec3.atCenterOf(c));
            String now = n[0] + " in " + n[1];
            if (told.size() < 2 || !told.getLast().endsWith(now)) told.add("tick " + t[0] + ", " + (System.nanoTime() - at0[0]) / 1_000_000 + " ms: " + now);
            t[0]++;
        }).thenExecute(() -> {
            System.out.println("LAB craft " + name + ": " + String.join("; ", told));
            int left = planks(level, Vec3.atCenterOf(c))[0];
            test.assertTrue(!LAW || 498 - left >= least && 498 - left <= most, name + " lost " + (498 - left));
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
}
