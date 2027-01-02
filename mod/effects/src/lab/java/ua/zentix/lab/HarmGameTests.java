package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.blast.run.Blasts;

/** What bursts do to those who stand round them, in a real world. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class HarmGameTests {
    private HarmGameTests() {}

    private static BlockPos land(ServerLevel level, int place, int half, int under, int over, Block of) {
        BlockPos o = new BlockPos(1000 + place * 400, 150, 3000);
        for (int x = o.getX() - half - 32 >> 4; x <= o.getX() + half + 32 >> 4; x++) for (int z = o.getZ() - half - 32 >> 4; z <= o.getZ() + half + 32 >> 4; z++) level.setChunkForced(x, z, true);
        fill(level, o.offset(-half, -under, -half), o.offset(half, over, half), of);
        return o;
    }

    private static void fill(ServerLevel level, BlockPos a, BlockPos b, Block of) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, of.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static Mob villager(ServerLevel level, BlockPos o, double x, double y, double z, double health) {
        Mob m = EntityType.VILLAGER.create(level);
        m.setNoAi(false);
        m.goalSelector.removeAllGoals(g -> true);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        m.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        m.setHealth((float) health);
        m.moveTo(o.getX() + x, o.getY() + y, o.getZ() + z);
        level.addFreshEntity(m);
        return m;
    }

    private static void tnt(ServerLevel level, BlockPos o, double x, double y, double z, int fuse) {
        PrimedTnt t = new PrimedTnt(level, o.getX() + x, o.getY() + y, o.getZ() + z, null);
        t.setDeltaMovement(Vec3.ZERO);
        t.setFuse(fuse);
        level.addFreshEntity(t);
    }

    /** A hall under rock with a tunnel out on either side and a pocket: who stands at its wall is struck twice, who stands in the tunnel is thrown out of it, who stands behind the rock feels nothing. */
    @GameTest(template = "pad", batch = "harm_hall", timeoutTicks = 1200)
    public static void hallUnderRock(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlastGameTests.on = true;
        BlockPos o = land(level, 0, 26, 3, 12, Blocks.STONE);
        fill(level, o.offset(-7, 0, -7), o.offset(7, 7, 7), Blocks.AIR);
        fill(level, o.offset(-26, 0, -1), o.offset(-8, 2, 1), Blocks.AIR);
        fill(level, o.offset(8, 0, -1), o.offset(26, 2, 1), Blocks.AIR);
        fill(level, o.offset(0, 0, 8), o.offset(0, 1, 16), Blocks.AIR);
        fill(level, o.offset(27, -1, -6), o.offset(50, -1, 6), Blocks.STONE);
        Map<String, LivingEntity> who = new TreeMap<>();
        Entity[] item = new Entity[1];
        float[] worst = new float[1];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            who.put("at the wall, 7 off", villager(level, o, .5, 0, -6.69, 20));
            who.put("in the corner, 8 off", villager(level, o, -5.5, 0, 5.5, 20));
            who.put("in the pocket, 15 off", villager(level, o, .5, 0, 15.5, 20));
            who.put("in the mouth, 22 off", villager(level, o, 22.5, 0, .5, 1000));
            who.put("over the hall", villager(level, o, .5, 13, .5, 20));
            item[0] = new ItemEntity(level, o.getX() + 21.5, o.getY(), o.getZ() + .5, new ItemStack(Items.STICK));
            level.addFreshEntity(item[0]);
            tnt(level, o, .5, 0, .5, 10);
            // ticks here do not wait for the clock, the gas is worked beside them
        }).thenIdle(20).thenWaitUntil(() -> test.assertTrue(who.get("in the mouth, 22 off").getX() - o.getX() > 27, "nobody was thrown out of the cave")).thenIdle(40).thenExecute(() -> {
            who.forEach((n, b) -> System.out.printf("LAB hall: %s: lost %.1f, now at %.1f %.1f %.1f%n", n, b.getMaxHealth() - b.getHealth(), b.getX() - o.getX(), b.getY() - o.getY(), b.getZ() - o.getZ()));
            System.out.printf("LAB hall: a stick at 21.5 now at %.1f%n", item[0].getX() - o.getX());
            test.assertTrue(who.get("at the wall, 7 off").getHealth() < 17, "a wall behind him and he hardly felt it");
            test.assertTrue(who.get("over the hall").getHealth() == 20, "hurt through the rock");
            test.assertTrue(item[0].getX() - o.getX() > 27, "nor the stick");
            who.values().forEach(Entity::discard);
            item[0].discard();
        }).thenSucceed();
    }

    /** What a crowd costs: 200 among walls, 300 TNT over a hundred ticks. */
    @GameTest(template = "pad", batch = "harm_crowd", timeoutTicks = 1200)
    public static void crowdBesideHundredsOfBursts(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlastGameTests.on = true;
        BlockPos o = land(level, 2, 44, 3, -1, Blocks.OBSIDIAN);
        RandomSource dice = RandomSource.create(7);
        for (int i = 0; i < 24; i++) {
            int x = dice.nextInt(70) - 35, z = dice.nextInt(70) - 35;
            fill(level, o.offset(x, 0, z), o.offset(x + (i % 2 == 0 ? 5 : 0), 2, z + (i % 2 == 0 ? 0 : 5)), Blocks.OBSIDIAN);
        }
        List<LivingEntity> all = new ArrayList<>();
        long[] before = new long[3];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(20).thenExecute(() -> {
            for (int i = 0; i < 200; i++) all.add(villager(level, o, dice.nextInt(80) - 40 + .5, 0, dice.nextInt(80) - 40 + .5, 1024));
            // the first hundred teach the compiler
            for (int i = 0; i < 400; i++) tnt(level, o, dice.nextInt(76) - 38 + .5, 0, dice.nextInt(76) - 38 + .5, i < 100 ? 10 + i / 2 : 100 + (i - 100) / 3);
        }).thenIdle(95).thenExecute(() -> {
            before[0] = Blasts.ALL.spent;
            before[1] = Blasts.ALL.runs;
            before[2] = Blasts.ALL.law;
            Blasts.ALL.longest = 0;
        }).thenIdle(130).thenExecute(() -> {
            int runs = (int) (Blasts.ALL.runs - before[1]);
            double hurt = all.stream().mapToDouble(b -> b.getMaxHealth() - b.getHealth()).sum();
            System.out.printf("LAB crowd: %d bursts, %.2f ms each, of it the law of blocks %.2f, the longest %.1f ms; %.0f health lost%n", runs, (Blasts.ALL.spent - before[0]) / 1e6 / runs, (Blasts.ALL.law - before[2]) / 1e6 / runs, Blasts.ALL.longest / 1e6, hurt);
            test.assertTrue(runs >= 300 && hurt > 100, runs + " bursts, " + hurt + " lost");
            all.forEach(Entity::discard);
        }).thenSucceed();
    }
}
