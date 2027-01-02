package ua.zentix.world;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.destruction.law.GroundShock;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Rule;

/** Wind, shakes of the ground and the shake of a deep charge, at a house in a real world. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class StirredGameTests {
    private static final int SIDE = 5, HIGH = 4;

    /** Walls of {@code wall} three high round three by three, a door, a roof of boards; clear of the barriers round the pad, or it would hang on them. */
    private static int house(GameTestHelper t, Block wall) {
        int n = 0;
        for (int x = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++) for (int y = 0; y < HIGH; y++) {
            if ((x % (SIDE - 1) != 0 && z % (SIDE - 1) != 0 || z == 0 && x == SIDE / 2 && y < 2) && y < HIGH - 1) continue;
            t.setBlock(new BlockPos(x + 2, y + 2, z + 2), y == HIGH - 1 ? Blocks.OAK_PLANKS : wall);
            n++;
        }
        return n;
    }

    private static int stands(GameTestHelper t) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(SIDE + 1, HIGH + 1, SIDE + 1))) if (!t.getBlockState(p).isAir()) n++;
        return n;
    }

    private static Rule round(GameTestHelper t) {
        return Rule.at(LawsOf.spot(t.getLevel(), t.absolutePos(new BlockPos(4, 3, 4))), 12, Cause.of("stranger", UUID.randomUUID(), null));
    }

    private static void goes(GameTestHelper t, Deed what, int all) {
        LevelLaws of = WorldLaws.of(t.getLevel());
        t.runAfterDelay(60, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            t.assertTrue(stands(t) < all * 3 / 4, stands(t) + " of " + all + " stand");
            Base.LOG.info("STIRRED {}: {} of {} stand in their places", t.testInfo.getTestName(), stands(t), all);
            if (what != null) what.end();
        }));
    }

    /** A strong breeze blows for three seconds and takes nothing; the storm that comes after it takes the house. */
    @GameTest(template = "pad", batch = "stirred_wind", timeoutTicks = 2400)
    public static void aBreezeHarmsNobodyAndAStormTakesTheHouse(GameTestHelper t) {
        int all = house(t, Blocks.OAK_PLANKS);
        Deed wind = LawsOf.level(t.getLevel()).hold(round(t).plus("wind", 18, 0, 0));
        t.runAfterDelay(60, () -> {
            t.assertTrue(stands(t) == all, stands(t) + " of " + all + " stand in a breeze");
            wind.change(round(t).plus("wind", 85, 0, 0));
            goes(t, wind, all);
        });
    }

    @GameTest(template = "pad", batch = "stirred_shake", timeoutTicks = 2400)
    public static void aShakeOfTheGroundTakesAHouseOfStone(GameTestHelper t) {
        int all = house(t, Blocks.STONE_BRICKS);
        LawsOf.level(t.getLevel()).hold(round(t).plus("ground", 25, 0, 0).over(8));
        goes(t, null, all);
    }

    /** As the bunker-buster's: two and a half tonnes, twenty deep in rock. */
    @GameTest(template = "pad", batch = "stirred_deep", timeoutTicks = 2400)
    public static void aChargeDeepInTheRockTakesTheHouseOverIt(GameTestHelper t) {
        int all = house(t, Blocks.BRICKS);
        LawsOf.heaved(t.getLevel(), Vec3.atCenterOf(t.absolutePos(new BlockPos(4, -18, 4))), 2400, 20, GroundShock.Medium.ROCK, LineGameTests.cause(ua.zentix.base.api.WorldRules.ALL));
        goes(t, null, all);
    }
}
