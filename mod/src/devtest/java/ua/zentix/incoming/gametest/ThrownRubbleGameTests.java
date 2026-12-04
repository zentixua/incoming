package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;
import ua.zentix.incoming.warhead.Warheads;

import java.util.Locale;

/**
 * Rubble of the walls a blast broke ({@code warhead.ThrownRubble}): an 8×8 house (walls of one material, plank roof,
 * smooth stone floor, so only the walls' own material is counted), a Shahed diving through its roof. Pieces of the walls
 * the room's gases blew out land around the house within about ten blocks, the house's own blocks lie inside it, every
 * piece on something;
 * concrete leaves less than brick.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThrownRubbleGameTests {
    private ThrownRubbleGameTests() {}

    /** Floor y of the houses; walls y 13..15, plank roof y 16. */
    private static final int FLOOR = 12;

    /** House with its south-west corner at {@code x0, z0}: walls of {@code wall}, plank roof, smooth stone floor. */
    private static void house(GameTestHelper h, int x0, int z0, Block wall) {
        ServerLevel level = h.getLevel();
        for (BlockPos r : BlockPos.betweenClosed(x0, FLOOR, z0, x0 + 7, FLOOR + 4, z0 + 7)) {
            boolean side = r.getX() == x0 || r.getX() == x0 + 7 || r.getZ() == z0 || r.getZ() == z0 + 7;
            BlockState s = r.getY() == FLOOR + 4 ? Blocks.OAK_PLANKS.defaultBlockState()
                    : r.getY() == FLOOR ? Blocks.SMOOTH_STONE.defaultBlockState()
                    : side ? wall.defaultBlockState() : Blocks.AIR.defaultBlockState();
            level.setBlock(h.absolutePos(r), s, Block.UPDATE_ALL);
        }
    }

    /** Shahed diving through the middle of the roof of the house at {@code x0, z0}. */
    private static void strike(GameTestHelper h, int x0, int z0) {
        ServerLevel level = h.getLevel();
        Vec3 dir = new Vec3(0, -19.5, 15).normalize();
        Vec3 contact = h.absoluteVec(new Vec3(x0 + 4.5, FLOOR + 5, z0 + 3.5));
        ContactPath.Burst b = ContactPath.burst(level, WeaponType.DRONE, contact, dir);
        Warheads.detonate(level, WeaponType.DRONE, b.at(), null, null, null, b.holed());
    }

    /**
     * Rubble of {@code block} outside the house at {@code x0, z0} (from one below its floor level up), how many float, and
     * the farthest piece's distance from the house's walls in blocks.
     */
    private static int[] outside(GameTestHelper h, int x0, int z0, Block block) {
        int out = 0, floating = 0, farthest = 0;
        for (BlockPos r : BlockPos.betweenClosed(1, FLOOR - 1, 1, 62, FLOOR + 6, 62)) {
            boolean shell = r.getX() >= x0 && r.getX() <= x0 + 7 && r.getZ() >= z0 && r.getZ() <= z0 + 7;
            if (shell || !h.getBlockState(r).is(block)) continue;
            out++;
            if (FallingBlock.isFree(h.getBlockState(r.below()))) floating++;
            int dx = Math.max(0, Math.max(x0 - r.getX(), r.getX() - x0 - 7)), dz = Math.max(0, Math.max(z0 - r.getZ(), r.getZ() - z0 - 7));
            farthest = Math.max(farthest, Math.max(dx, dz));
        }
        return new int[] {out, floating, farthest};
    }

    /** The house's own blocks (its walls' {@code block}, the roof's planks) inside the room (y 13..15), where there was air. */
    private static int inside(GameTestHelper h, int x0, int z0, Block block) {
        int in = 0;
        for (BlockPos r : BlockPos.betweenClosed(x0 + 1, FLOOR + 1, z0 + 1, x0 + 6, FLOOR + 3, z0 + 6)) {
            BlockState s = h.getBlockState(r);
            if (s.is(block) || s.is(Blocks.OAK_PLANKS)) in++;
        }
        return in;
    }

    /**
     * A Shahed through the roof of a brick house: brick pieces land around the house, none farther than 16 blocks from its
     * walls (the guide's "about ten blocks"), and the house's own blocks lie inside it.
     */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "house_hit", skyAccess = true)
    public static void shahedLeavesRubbleInsideAndAround(GameTestHelper h) {
        house(h, 28, 28, Blocks.BRICKS);
        strike(h, 28, 28);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished");
            int[] out = outside(h, 28, 28, Blocks.BRICKS);
            int in = inside(h, 28, 28, Blocks.BRICKS);
            String got = String.format(Locale.ROOT, "brick rubble outside %d (floating %d, farthest %d from the walls), house blocks inside %d", out[0], out[1], out[2], in);
            Incoming.LOG.info("RUBBLEHIT {}", got);
            h.assertTrue(out[0] >= 5 && out[1] == 0 && out[2] <= 16 && in > 0, got);
        });
    }

    /** The same strike on a concrete house and on a brick house: concrete leaves less rubble around it than brick. */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "house_hit", skyAccess = true)
    public static void concreteLeavesLessRubbleThanBrick(GameTestHelper h) {
        house(h, 6, 28, Blocks.BRICKS);
        house(h, 50, 28, Blocks.GRAY_CONCRETE);
        strike(h, 6, 28);
        strike(h, 50, 28);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished");
            int brick = outside(h, 6, 28, Blocks.BRICKS)[0], concrete = outside(h, 50, 28, Blocks.GRAY_CONCRETE)[0];
            String got = String.format(Locale.ROOT, "rubble around brick %d, concrete %d", brick, concrete);
            Incoming.LOG.info("RUBBLEMAT {}", got);
            h.assertTrue(brick > concrete, got);
        });
    }

    /** With {@code world.debris_stay} off, no thrown piece is placed. */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "house_hit_debris_off", skyAccess = true)
    public static void noRubbleWithDebrisOff(GameTestHelper h) {
        var setting = IncomingConfig.SERVER.debrisStay;
        boolean original = setting.get();
        setting.set(false);
        StrikeGameTests.afterTest(h, () -> setting.set(original));
        house(h, 28, 28, Blocks.BRICKS);
        strike(h, 28, 28);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished");
            int out = outside(h, 28, 28, Blocks.BRICKS)[0];
            h.assertTrue(out == 0, out + " brick pieces landed with debris_stay off");
        });
    }
}
