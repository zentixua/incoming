package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Room;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/** Caves of stone under, at and far over what one room was once counted to, 6000 blocks of air: gas and smoke know no such size. What they cost is printed. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class GreatCaveGameTests {
    private static final int HIGH = 10;
    private static final int[] WIDE = {24, 25, 30, 36, 48, 110};

    /** Of stone, shut on every side, on chunks that stay. Its first block of air. */
    private static BlockPos cave(ServerLevel level, int k, int wide) {
        BlockPos o = new BlockPos(1000 + 400 * k, 150, 9000);
        for (int x = o.getX() - 40 >> 4; x <= o.getX() + wide + 40 >> 4; x++) for (int z = o.getZ() - 40 >> 4; z <= o.getZ() + wide + 40 >> 4; z++) level.setChunkForced(x, z, true);
        for (int x = -1; x <= wide; x++) for (int z = -1; z <= wide; z++) for (int y = -1; y <= HIGH; y++)
            if (x < 0 || z < 0 || y < 0 || x == wide || z == wide || y == HIGH) level.setBlock(o.offset(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        return o;
    }

    private static void away(ServerLevel level, BlockPos o, int wide) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, -1, -1), o.offset(wide, HIGH, wide))) if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
        for (int x = o.getX() - 40 >> 4; x <= o.getX() + wide + 40 >> 4; x++) for (int z = o.getZ() - 40 >> 4; z <= o.getZ() + wide + 40 >> 4; z++) level.setChunkForced(x, z, false);
    }

    /** 200 kg and one TNT, in the world as it is read for them: the gas is the heat over the volume, and in a cave larger than is counted none. */
    @GameTest(template = "pad", batch = "great_cave_gas", timeoutTicks = 1200)
    public static void gasFillsAGreatCave(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        List<String> wrong = new ArrayList<>();
        for (int k = 0; k < WIDE.length; k++) {
            int wide = WIDE[k], size = wide * wide * HIGH;
            BlockPos o = cave(level, k, wide);
            Vec3 at = Vec3.atLowerCornerOf(o).add(wide / 2 + .5, 5.5, wide / 2 + .5);
            Blast b = new Blast();
            b.run(Destruction.cells(BlockWindow.shot(level, new BoundingBox(BlockPos.containing(at)).inflatedBy(66))), at.x, at.y, at.z, 200, 0, 0, 0, 0);
            double law = Room.pressure(200, size);
            if (wide > 100 ? b.room.pressure != 0 : Math.abs(b.room.pressure / law - 1) > .05) wrong.add(size + " m3 hold " + b.room.pressure + " Pa, by the heat " + law);
            System.out.printf(Locale.ROOT, "LAB cave of %d, 200 kg: %.1f kPa, %.2f s; TNT, the laws in the tick %.1f ms, a charge of %.0f kg %.1f ms%n", size, b.room.pressure / 1000, b.room.seconds, inTheTick(level, at, 4), Charge.ofPower(5), inTheTick(level, at, 5));
            away(level, o, wide);
        }
        t.assertTrue(wrong.isEmpty(), wrong.toString());
        t.succeed();
    }

    /** What the laws of an explosion of the game that breaks nothing take of the tick, ms: the least of some. */
    private static double inTheTick(ServerLevel level, Vec3 at, float power) {
        boolean was = BlastGameTests.on;
        BlastGameTests.on = true;
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 40; i++) {
            Blasts.ALL.law = 0;
            level.explode(null, at.x, at.y, at.z, power, Level.ExplosionInteraction.NONE);
            Blasts.ALL.finish();
            best = Math.min(best, Blasts.ALL.law);
        }
        BlastGameTests.on = was;
        return best / 1e6;
    }

    /** Fifty logs burn in the middle: smoke hangs under the roof far from them, the thinner the larger the cave, and in one larger than is counted there is none. */
    @GameTest(template = "pad", batch = "fires_hurried")
    public static void smokeFillsAGreatCave(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        List<String> wrong = new ArrayList<>();
        double last = 2;
        for (int k = 0; k < WIDE.length; k++) {
            int wide = WIDE[k], size = wide * wide * HIGH;
            BlockPos o = cave(level, WIDE.length + k, wide), a = o.offset(wide / 2 - 2, 0, wide / 2 - 2);
            Vec3 head = Vec3.atLowerCornerOf(o).add(1.5, HIGH - .1, 1.5);
            for (BlockPos p : BlockPos.betweenClosed(a, a.offset(4, 1, 4))) level.setBlock(p, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (BlockPos p : BlockPos.betweenClosed(a, a.offset(4, 1, 4))) Fires.light(level, p.immutable(), Cause.of(Base.id("lab_cave"), null, null, WorldRules.ALL));
            long worst = 0;
            double smoke = 0;
            for (int i = 0; i < 24; i++) {
                long t0 = System.nanoTime();
                Field.of(level).hurry(.5, false);
                worst = Math.max(worst, System.nanoTime() - t0);
                smoke = Math.max(smoke, Fires.smoke(level, head));
            }
            System.out.printf(Locale.ROOT, "LAB cave of %d: smoke %.3f, the longest step %.1f ms%n", size, smoke, worst / 1e6);
            Fires.douse(level, a.offset(2, 1, 2), 9, 1);
            away(level, o, wide);
            Field.of(level).hurry(4);
            if (Fires.smoke(level, head) != 0) wrong.add(size + " m3: the smoke outlives its cave");
            // each heap burns by the chance of its place
            if (wide > 100 ? smoke != 0 : smoke <= 0 || smoke > 1.1 * last) wrong.add(size + " m3: smoke " + smoke + " after " + last);
            last = smoke;
        }
        t.assertTrue(wrong.isEmpty(), wrong.toString());
        t.succeed();
    }
}
