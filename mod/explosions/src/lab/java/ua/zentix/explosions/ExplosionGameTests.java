package ua.zentix.explosions;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.blast.run.Blasts;
import ua.zentix.destruction.api.Destruction;

/** Which explosions the mod takes; what they do then is the library's, {@code BlastGameTests}. Ticks here do not wait for the clock, a fall does its sums beside them: hence the long limits. */
@GameTestHolder(WorldExplosions.ID)
@PrefixGameTestTemplate(false)
public final class ExplosionGameTests {
    @GameTest(template = "pad", batch = "tnt", timeoutTicks = 4000)
    public static void tntIsTaken(GameTestHelper t) {
        taken(t, true, (level, at) -> {
            PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, null);
            // lying on the floor: it is born with a hop, and a charge off the ground digs no crater
            tnt.setDeltaMovement(Vec3.ZERO);
            tnt.setFuse(10);
            level.addFreshEntity(tnt);
        });
    }

    /** A command, a bed, a machine of another mod: nobody carries it. */
    @GameTest(template = "pad", batch = "block", timeoutTicks = 4000)
    public static void anExplosionOfNobodyIsTaken(GameTestHelper t) {
        taken(t, true, (level, at) -> level.explode(null, at.x, at.y, at.z, 4, Level.ExplosionInteraction.BLOCK));
    }

    @GameTest(template = "pad", batch = "kept", timeoutTicks = 4000)
    public static void aTaggedEntityKeepsItsOwn(GameTestHelper t) {
        taken(t, false, (level, at) -> level.explode(new WitherSkull(EntityType.WITHER_SKULL, level), at.x, at.y, at.z, 4, Level.ExplosionInteraction.MOB));
    }

    @GameTest(template = "pad", batch = "kept_death", timeoutTicks = 4000)
    public static void aTaggedDeathKeepsItsOwn(GameTestHelper t) {
        taken(t, false, (level, at) -> {
            DamageSource by = level.damageSources().badRespawnPointExplosion(at);
            level.explode(null, by, null, at, 4, false, Level.ExplosionInteraction.BLOCK);
        });
    }

    /** Without the mod of fires nothing takes what the explosion lights: the game's own fire is as it was. */
    @GameTest(template = "pad", batch = "fire", timeoutTicks = 4000)
    public static void anExplosionThatLightsLeavesTheGamesFire(GameTestHelper t) {
        t.assertTrue(!ModList.get().isLoaded("zentix_fires"), "this run is of the explosions alone");
        ServerLevel level = t.getLevel();
        BlockPos at = floor(t, Blocks.STONE);
        Vec3 c = Vec3.atBottomCenterOf(at);
        level.explode(null, c.x, c.y, c.z, 3, true, Level.ExplosionInteraction.BLOCK);
        t.succeedWhen(() -> {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, -3, -3), at.offset(3, 3, 3))) if (level.getBlockState(p).is(Blocks.FIRE)) n++;
            t.assertTrue(n > 0, "no fire");
        });
    }

    private interface Goes {
        void off(ServerLevel level, Vec3 at);
    }

    private static BlockPos floor(GameTestHelper t, Block of) {
        BlockPos at = t.absolutePos(new BlockPos(2, 5, 2));
        // a fall of the test beside this one would take this blast for its own, and knows nothing of this floor
        Destruction.finish(t.getLevel(), at, 64);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -4, -4), at.offset(4, -1, 4))) t.getLevel().setBlockAndUpdate(p, of.defaultBlockState());
        return at;
    }

    /** Dirt under it goes either way; whose law took it is told by the queue of ours. */
    private static void taken(GameTestHelper t, boolean ours, Goes goes) {
        ServerLevel level = t.getLevel();
        BlockPos at = floor(t, Blocks.DIRT);
        int before = Blasts.ALL.runs;
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(at), "the place is loading")).thenExecute(() -> goes.off(level, Vec3.atBottomCenterOf(at).add(0, .1, 0))).thenIdle(20).thenWaitUntil(() -> t.assertTrue(level.getBlockState(at.below()).isAir(), "nothing went")).thenExecute(() -> {
            int runs = Blasts.ALL.runs - before;
            t.assertTrue(ours == runs > 0, runs + " blasts of ours");
        }).thenSucceed();
    }
}
