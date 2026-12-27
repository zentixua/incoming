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
 * Rubble of the walls a blast broke: an 8×8 house (walls of one material, a flat roof,
 * smooth stone floor, so only the walls' own material is counted), a Shahed diving into its roof. Pieces of the walls
 * the room's gases blew out land around the house, every piece on something; a heavy roof the wave broke lies inside;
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
        house(h, x0, z0, wall, Blocks.OAK_PLANKS);
    }

    /** House with its south-west corner at {@code x0, z0}: walls of {@code wall}, a flat roof of {@code roof}, smooth stone floor. */
    private static void house(GameTestHelper h, int x0, int z0, Block wall, Block roof) {
        ServerLevel level = h.getLevel();
        for (BlockPos r : BlockPos.betweenClosed(x0, FLOOR, z0, x0 + 7, FLOOR + 4, z0 + 7)) {
            boolean side = r.getX() == x0 || r.getX() == x0 + 7 || r.getZ() == z0 || r.getZ() == z0 + 7;
            BlockState s = r.getY() == FLOOR + 4 ? roof.defaultBlockState()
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
        Warheads.detonateHeading(level, WeaponType.DRONE, b.at(), b.holed(), dir);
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

    /** Pieces of {@code block} inside the room (y 13..15), where there was air. */
    private static int inside(GameTestHelper h, int x0, int z0, Block block) {
        int in = 0;
        for (BlockPos r : BlockPos.betweenClosed(x0 + 1, FLOOR + 1, z0 + 1, x0 + 6, FLOOR + 3, z0 + 6)) if (h.getBlockState(r).is(block)) in++;
        return in;
    }

    /**
     * A Shahed through the plank roof of a brick house: the room's gases throw the walls out, brick pieces land around
     * the house, 3 blocks from its walls and more, none floating.
     */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void shahedThrowsRubbleAroundTheHouse(GameTestHelper h) {
        house(h, 28, 28, Blocks.BRICKS);
        strike(h, 28, 28);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished");
            int[] out = outside(h, 28, 28, Blocks.BRICKS);
            String got = String.format(Locale.ROOT, "brick rubble outside %d (floating %d, farthest %d from the walls)", out[0], out[1], out[2]);
            Incoming.LOG.info("RUBBLEHIT {}", got);
            h.assertTrue(out[0] >= 5 && out[1] == 0 && out[2] >= 3, got);
        });
    }

    /**
     * A Shahed onto a brick roof goes off in it: the wave drives the roof's broken blocks down into the room, where its
     * pieces lie, and the gases through the breach throw the walls out. Whether a broken block lands as a piece is its
     * position's hash at the brick share, and the test
     * runs at a random origin, so one house ends with 0 to 6 pieces inside (mean 2) and none in 7 of 40 runs: four houses,
     * too far apart for one blast to reach another, all end empty in about one run of 1000 (est.; 20 of 20 runs passed).
     */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void brickRoofFallsIntoTheRoom(GameTestHelper h) {
        int[][] at = {{6, 6}, {50, 6}, {6, 50}, {50, 50}};
        for (int[] a : at) {
            house(h, a[0], a[1], Blocks.BRICKS, Blocks.BRICKS);
            strike(h, a[0], a[1]);
        }
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished");
            int[] in = new int[at.length];
            int sum = 0;
            for (int i = 0; i < at.length; i++) sum += in[i] = inside(h, at[i][0], at[i][1], Blocks.BRICKS);
            String got = String.format(Locale.ROOT, "brick roofs: rubble inside %d (houses %s)", sum, java.util.Arrays.toString(in));
            Incoming.LOG.info("RUBBLEROOF {}", got);
            h.assertTrue(sum > 0, got);
        });
    }

    /** The same strike on a concrete house and on a brick house: concrete leaves less rubble around it than brick. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void concreteLeavesLessRubbleThanBrick(GameTestHelper h) {
        int[][] at = {{6, 6}, {50, 50}, {6, 50}, {50, 6}};
        int[] around = new int[2];
        var run = h.startSequence();
        // two of each, three times: what one house throws out is a dozen pieces, give or take
        for (int round = 0; round < 3; round++) {
            run = run.thenExecute(() -> {
                for (int i = 0; i < 4; i++) {
                    house(h, at[i][0], at[i][1], i < 2 ? Blocks.BRICKS : Blocks.GRAY_CONCRETE);
                    strike(h, at[i][0], at[i][1]);
                }
            }).thenIdle(20).thenWaitUntil(() -> h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "strike unfinished")).thenExecute(() -> {
                for (BlockPos r : BlockPos.betweenClosed(1, FLOOR - 1, 1, 62, FLOOR + 6, 62)) {
                    int of = h.getBlockState(r).is(Blocks.BRICKS) ? 0 : h.getBlockState(r).is(Blocks.GRAY_CONCRETE) ? 1 : -1;
                    if (of < 0 || java.util.Arrays.stream(at).anyMatch(a -> r.getX() >= a[0] && r.getX() <= a[0] + 7 && r.getZ() >= a[1] && r.getZ() <= a[1] + 7)) continue;
                    around[of]++;
                    h.getLevel().setBlock(h.absolutePos(r), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                Incoming.LOG.info("RUBBLEMAT brick {}, concrete {} so far", around[0], around[1]);
            });
        }
        run.thenExecute(() -> h.assertTrue(around[0] > around[1], "rubble around brick " + around[0] + ", concrete " + around[1])).thenSucceed();
    }

    /** With {@code world.debris_stay} off, no thrown piece is placed. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit_debris_off", skyAccess = true, manualOnly = true)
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
