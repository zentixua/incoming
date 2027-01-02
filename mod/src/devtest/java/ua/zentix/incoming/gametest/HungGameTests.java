package ua.zentix.incoming.gametest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Hung;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.nuclear.world.CraterJob;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

/**
 * {@link Hung}: whichever way a wall goes, what hangs on it is gone by the end of that tick. Every tick, after all that the mods do in it, each picture, frame and knot of a house is asked
 * whether it still has its hold.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HungGameTests {
    private static final BlockPos HOUSE = new BlockPos(32, 12, 32);
    /** Half the house's width, its height, and how high its paintings of 4×4 hang, blocks: over the border of two sections. */
    private static final int HALF = 4, HIGH = 20, PAINTING = 15;

    private static final List<BlockAttachedEntity> HANGS = new ArrayList<>();
    private static final List<String> WRONG = new ArrayList<>();

    static {
        // registered after Hung, and so called after it
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> HANGS.forEach(p -> {
            if (!p.isRemoved() && !p.survives()) WRONG.add(p.getType().toShortString() + " at " + p.blockPosition().toShortString() + ", tick " + e.getServer().getTickCount());
        }));
    }

    private HungGameTests() {}

    /** A missile beside the house. Its wave knocks down what hangs there itself, so nothing here can be hurt: it goes only with its wall. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "hung_blast", skyAccess = true, manualOnly = true)
    public static void withAWallBlownIn(GameTestHelper h) {
        house(h, Blocks.BRICKS);
        HANGS.forEach(e -> e.setInvulnerable(true));
        Warheads.detonate(h.getLevel(), WeaponType.MISSILE, Vec3.atBottomCenterOf(h.absolutePos(HOUSE.west(HALF + 4))), null, null);
        over(h, () -> h.assertTrue(StrikeWorld.get(h.getLevel()).idle(), "the strike is not over"));
    }

    /** The lowest row of the walls is taken away: the rest of them goes by the fall alone. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "hung_fall", skyAccess = true, manualOnly = true)
    public static void withAFallingHouse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h, Blocks.BRICKS);
        var event = ua.zentix.destruction.api.Destruction.open(level, h.absolutePos(HOUSE), cause());
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(HOUSE.offset(-HALF, 0, -HALF)), h.absolutePos(HOUSE.offset(HALF, 0, HALF)))) if (!level.getBlockState(p).isAir()) event.remove(p, Vec3.ZERO, false);
        event.close();
        over(h, () -> h.assertFalse(ua.zentix.destruction.api.Destruction.falls(level, h.absolutePos(HOUSE), 40), "it still falls"));
    }

    /** Walls of wood burn away. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "hung_fire", skyAccess = true, manualOnly = true)
    public static void withABurningWall(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GameRules.BooleanValue tick = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean ticked = tick.get();
        tick.set(true, level.getServer());
        level.setWeatherParameters(24000, 0, false, false);
        StrikeGameTests.afterTest(h, () -> tick.set(ticked, level.getServer()));
        house(h, Blocks.OAK_PLANKS);
        BlockPos at = h.absolutePos(HOUSE);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-HALF, 0, -HALF), at.offset(HALF, 1, HALF))) if (!level.getBlockState(p).isAir()) Fires.light(level, p.immutable(), cause());
        h.onEachTick(() -> ua.zentix.fire.inside.Field.of(level).hurry(2));
        over(h, () -> h.assertTrue(ua.zentix.fire.inside.Field.of(level).burning(at, 40) == 0, "it still burns"));
    }

    /** The ruins of a nuclear wave. */
    @GameTest(template = "range", timeoutTicks = 20000, batch = "hung_wave", skyAccess = true, manualOnly = true)
    public static void withTheWave(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        house(h, Blocks.BRICKS);
        Detonation d = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(HOUSE.west(14))), 1, false, null, .1f);
        ChunkPos home = new ChunkPos(h.absolutePos(HOUSE));
        h.onEachTick(() -> BackgroundSettle.settle(level));
        // a heap may hold what hangs low: it is the ruins that are waited for
        over(h, () -> h.assertTrue(level.getChunk(home.x, home.z).getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= d.id()
                && !NuclearWorld.get(level).scars().ruinsPendingAround(d.id(), home, 2), "ruins are still to come"));
    }

    /** The crater of a ground burst takes the house from below. */
    @GameTest(template = "range", timeoutTicks = 2000, batch = "hung_crater", skyAccess = true, manualOnly = true)
    public static void withTheCrater(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Detonation d = NuclearGameTests.detonation(h, HOUSE, 0, 1000, .065f);
        house(h, Blocks.BRICKS);
        CraterJob job = new CraterJob(d, 0);
        RandomSource random = RandomSource.create(3);
        over(h, () -> h.assertTrue(job.step(level, random) == CraterJob.Step.DONE, "the crater is still dug"));
    }

    private static Cause cause() {
        return Cause.of(Incoming.id("test"), null, null, WorldRules.ALL);
    }

    private static void over(GameTestHelper h, Runnable over) {
        h.startSequence().thenIdle(2).thenWaitUntil(over).thenIdle(2).thenExecute(() -> {
            long gone = HANGS.stream().filter(BlockAttachedEntity::isRemoved).count();
            Incoming.LOG.info("HUNG {} of {} gone, {} hung without a hold", gone, HANGS.size(), WRONG.size());
            h.assertTrue(WRONG.isEmpty(), WRONG.size() + " in the air: " + String.join("; ", WRONG.subList(0, Math.min(5, WRONG.size()))));
            h.assertTrue(gone > 0, "no wall went");
        }).thenSucceed();
    }

    /** Four walls and a roof; on each wall, inside and out, frames and a painting of 4×4; a fence with a lead's knot on the roof. */
    private static void house(GameTestHelper h, Block of) {
        ServerLevel level = h.getLevel();
        HANGS.clear();
        WRONG.clear();
        StrikeGameTests.afterTest(h, () -> {
            HANGS.forEach(net.minecraft.world.entity.Entity::discard);
            HANGS.clear();
        });
        for (BlockPos p : BlockPos.betweenClosed(-HALF, 0, -HALF, HALF, HIGH, HALF)) {
            if (Math.abs(p.getX()) == HALF || Math.abs(p.getZ()) == HALF || p.getY() == HIGH) h.setBlock(HOUSE.offset(p), of);
        }
        h.setBlock(HOUSE.above(HIGH + 1), Blocks.OAK_FENCE);
        hang(h, new LeashFenceKnotEntity(level, h.absolutePos(HOUSE.above(HIGH + 1))));
        var great = level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT).getHolderOrThrow(PaintingVariants.BURNING_SKULL);
        for (Direction d : Direction.Plane.HORIZONTAL) for (boolean out : new boolean[]{true, false}) {
            Direction faces = out ? d : d.getOpposite();
            BlockPos wall = h.absolutePos(HOUSE).relative(d, out ? HALF + 1 : HALF - 1);
            Painting picture = new Painting(level, wall.above(PAINTING), faces, great);
            hang(h, picture);
            h.assertTrue(Mth.floor(picture.getBoundingBox().minY) >> 4 < Mth.floor(picture.getBoundingBox().maxY) >> 4, "the painting lies in one section");
            for (int along : new int[]{-2, 2}) hang(h, new ItemFrame(level, wall.above(1).relative(d.getClockWise(), along), faces));
        }
    }

    private static void hang(GameTestHelper h, BlockAttachedEntity e) {
        h.getLevel().addFreshEntity(e);
        h.assertTrue(e.survives(), e + " does not hang");
        HANGS.add(e);
    }
}
