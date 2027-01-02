package ua.zentix.world;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.law.Crater;

/** Soil, sand and trees under a burst, by the engine in a world of the game. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class GroundGameTests {
    private static final int WIDE = 14, DEEP = 7;

    /** So deep a layer of it with its top under y = {@link #DEEP} + 2, over the pad. */
    private static void land(GameTestHelper t, Block of, Block top) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(5 - WIDE, 2, 5 - WIDE), new BlockPos(5 + WIDE, 1 + DEEP, 5 + WIDE))) t.setBlock(p, p.getY() == 1 + DEEP ? top : p.getY() == 2 ? Blocks.STONE : of);
    }

    private static int top(GameTestHelper t, int x, int z) {
        int y = DEEP + 12;
        while (y > 1 && t.getBlockState(new BlockPos(x, y, z)).getCollisionShape(t.getLevel(), t.absolutePos(new BlockPos(x, y, z))).isEmpty()) y--;
        return y;
    }

    private static String map(GameTestHelper t) {
        StringBuilder b = new StringBuilder();
        for (int z = 5 - WIDE; z <= 5 + WIDE; z++) {
            b.append('\n');
            for (int x = 5 - WIDE; x <= 5 + WIDE; x++) b.append((char) ('a' + top(t, x, z)));
        }
        return b.toString();
    }

    /** What the engine does to it, once it is over; the charge lies on the ground in the middle. */
    private static void burst(GameTestHelper t, double kg, Runnable then) {
        LevelLaws laws = WorldLaws.of(t.getLevel());
        long began = System.nanoTime();
        WorldLaws.burst(t.getLevel(), t.absolutePos(new BlockPos(5, DEEP + 2, 5)), "tnt", kg, LineGameTests.cause(WorldRules.ALL), 0);
        boolean[] told = {false};
        t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            t.assertTrue(laws.engine.fault == null, "a law has failed: " + laws.engine.fault);
            if (!told[0]) Base.LOG.info("GROUND {} kg: over after {} ms, {} steps{}", kg, (System.nanoTime() - began) / 1_000_000, laws.engine.steps, map(t));
            if (!told[0]) for (BlockPos p : BlockPos.betweenClosed(new BlockPos(5 - WIDE, DEEP + 2, 5 - WIDE), new BlockPos(5 + WIDE, DEEP + 8, 5 + WIDE)))
                if (!t.getBlockState(p).isAir()) Base.LOG.info("GROUND lies {} {}", p.toShortString(), t.getBlockState(p));
            told[0] = true;
            then.run();
        });
    }

    private static int lost(GameTestHelper t) {
        int n = 0;
        for (int x = 5 - WIDE; x <= 5 + WIDE; x++) for (int z = 5 - WIDE; z <= 5 + WIDE; z++) n += Math.max(0, DEEP + 1 - top(t, x, z));
        return n;
    }

    /** A crater in a field is the one the law says, twice life's in length, some of it fallen back; what was thrown out whole lies round it. */
    private static void field(GameTestHelper t, double kg) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        burst(t, kg, () -> {
            double law = Crater.of(kg, 0, Crater.GAME).volume();
            int lost = lost(t);
            t.assertTrue(lost > .4 * law - 1 && lost < 1.3 * law + 3, lost + " blocks for " + law);
        });
    }

    @GameTest(template = "pad", batch = "ground_tnt", timeoutTicks = 1200)
    public static void tntDigsInAField(GameTestHelper t) {
        field(t, 19);
    }

    @GameTest(template = "pad", batch = "ground_shahed", timeoutTicks = 1200)
    public static void fiftyKilogramsDigInAField(GameTestHelper t) {
        field(t, 50);
    }

    /** In sand the sides come down: no step higher than a block, two over three columns. */
    @GameTest(template = "pad", batch = "ground_sand", timeoutTicks = 2400)
    public static void sandLiesAtItsSlope(GameTestHelper t) {
        land(t, Blocks.SAND, Blocks.SAND);
        burst(t, 150, () -> {
            t.assertTrue(lost(t) > 8, "nothing was dug");
            for (int x = -2; x <= 12; x++) for (int z = -2; z <= 12; z++) {
                int here = top(t, x, z);
                t.assertTrue(Math.abs(here - top(t, x - 1, z)) <= 1 && Math.abs(here - top(t, x, z - 1)) <= 1, "a step at " + x + " " + z);
            }
        });
    }

    /** A tree two blocks from fifty kilograms goes over; one ten blocks off stands, and no crown hangs in the air without its trunk. */
    @GameTest(template = "pad", batch = "ground_trees", timeoutTicks = 2400)
    public static void aNearTreeGoesOver(GameTestHelper t) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        int ground = DEEP + 2;
        Set<BlockPos> leaves = new HashSet<>();
        for (int[] at : new int[][]{{8, 5}, {5, 15}, {-5, 5}}) {
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(at[0] - 2, ground + 3, at[1] - 2), new BlockPos(at[0] + 2, ground + 5, at[1] + 2))) {
                t.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                leaves.add(p.immutable());
            }
            for (int y = 0; y < 5; y++) t.setBlock(new BlockPos(at[0], ground + y, at[1]), Blocks.OAK_LOG);
        }
        burst(t, 50, () -> {
            t.assertBlockNotPresent(Blocks.OAK_LOG, new BlockPos(8, ground + 3, 5));
            for (int y = 0; y < 5; y++) {
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(5, ground + y, 15));
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(-5, ground + y, 5));
            }
            for (BlockPos p : leaves) if (p.getX() > 5) t.assertBlockNotPresent(Blocks.OAK_LEAVES, p);
        });
    }
}
