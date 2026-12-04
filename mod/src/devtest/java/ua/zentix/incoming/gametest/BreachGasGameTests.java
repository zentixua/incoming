package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

import java.util.Locale;

/**
 * A contact charge that breaches a wall sends the gases its breaching rays carried into the space behind: an enclosed
 * room behind takes them (its far walls go), open air behind takes nothing.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BreachGasGameTests {
    private BreachGasGameTests() {}

    /** Brick room, 5×4×5 air inside, its west wall at x = 30; {@code roof} false leaves it open to the sky. */
    private static void room(GameTestHelper h, boolean roof) {
        ServerLevel level = h.getLevel();
        for (BlockPos p : BlockPos.betweenClosed(30, 12, 28, 36, 17, 34)) {
            boolean shell = p.getX() == 30 || p.getX() == 36 || p.getZ() == 28 || p.getZ() == 34 || p.getY() == 17;
            boolean block = shell && (roof || p.getY() < 17);
            level.setBlock(h.absolutePos(p), (block ? Blocks.BRICKS : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void strike(GameTestHelper h, boolean roof) {
        room(h, roof);
        double tnt = WeaponType.DRONE.spec().charge();
        Warheads.Probe blast = Warheads.testSurfaceCharge(h.getLevel(), h.absoluteVec(new Vec3(30 - 1e-5, 14.5, 31.5)), tnt, 24, new Vec3(1, 0, 0));
        h.succeedWhen(() -> {
            h.assertTrue(blast.done(), "blast unfinished");
            boolean farWall = !h.getBlockState(new BlockPos(36, 14, 31)).is(Blocks.BRICKS);
            String got = String.format(Locale.ROOT, "roof %s: gas share %.3f, far wall %s", roof, blast.roomGasShare(), farWall ? "broken" : "standing");
            Incoming.LOG.info("BREACHGAS {}", got);
            if (roof) {
                h.assertTrue(blast.roomGasShare() > 0.05 && blast.roomGasShare() < 0.6, got);
                h.assertTrue(farWall, got);
            } else {
                h.assertTrue(blast.roomGasShare() == 0, got);
            }
        });
    }

    /** Shahed charge on the outside of a closed brick room: its gases follow the breach and blow out the far wall. */
    @GameTest(template = "range", timeoutTicks = 200, batch = "breach_gas_room", skyAccess = true)
    public static void gasesFollowTheBreachIntoAClosedRoom(GameTestHelper h) {
        strike(h, true);
    }

    /**
     * A Shahed charge inside a room whose window is an empty hole (glass already blown out by an earlier hit): the room
     * still holds the gases long enough to blow its walls out; the hole only vents them.
     */
    @GameTest(template = "range", timeoutTicks = 200, batch = "breach_gas_window", skyAccess = true)
    public static void roomWithAnEmptyWindowStillHoldsGas(GameTestHelper h) {
        room(h, true);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(36, 14, 31)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        Warheads.Probe blast = Warheads.testCharge(h.getLevel(), h.absoluteVec(new Vec3(33.5, 13, 31.5)), WeaponType.DRONE.spec().charge());
        h.succeedWhen(() -> {
            h.assertTrue(blast.done(), "blast unfinished");
            int standing = 0;
            for (BlockPos p : BlockPos.betweenClosed(31, 12, 28, 35, 16, 28)) if (h.getBlockState(p).is(Blocks.BRICKS)) standing++;
            String got = String.format(Locale.ROOT, "gas share %.3f, north wall %d/25 standing", blast.roomGasShare(), standing);
            Incoming.LOG.info("BREACHGAS window: {}", got);
            h.assertTrue(blast.roomGasShare() == 1, got);
            h.assertTrue(standing <= 5, got);
        });
    }

    /** The same wall with open sky behind it: no enclosure, no gas pressure. */
    @GameTest(template = "range", timeoutTicks = 200, batch = "breach_gas_open", skyAccess = true)
    public static void openAirBehindTakesNoGas(GameTestHelper h) {
        strike(h, false);
    }
}
