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
            // half a step from the wall the echo is late and weak
            ((Mob) who.get("at the wall, 7 off")).setNoAi(true);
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

    /** A wall of brick goes and lets the burst of the next room in; one of obsidian does not. */
    @GameTest(template = "pad", batch = "harm_next", timeoutTicks = 2400)
    public static void nextRoom(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlastGameTests.on = true;
        BlockPos o = land(level, 4, 30, 3, -1, Blocks.STONE);
        LivingEntity[] who = new LivingEntity[4];
        for (int k = 0; k < 2; k++) {
            BlockPos c = o.offset(0, 0, k == 0 ? -14 : 14);
            fill(level, c.offset(-5, 0, -4), c.offset(5, 4, 4), Blocks.OBSIDIAN);
            fill(level, c.offset(-4, 0, -3), c.offset(4, 3, 3), Blocks.AIR);
            fill(level, c.offset(0, 0, -3), c.offset(0, 3, 3), k == 0 ? Blocks.BRICKS : Blocks.OBSIDIAN);
        }
        boolean[] gone = new boolean[1];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            for (int k = 0; k < 2; k++) {
                BlockPos c = o.offset(0, 0, k == 0 ? -14 : 14);
                who[k] = villager(level, c, 3.5, 0, .5, 20);
                who[2 + k] = villager(level, c, -8.5, 0, .5, 20);
                tnt(level, c, -2.5, 0, .5, 10);
            }
        }).thenWaitUntil(() -> test.assertTrue(level.getBlockState(o.offset(0, 1, -14)).isAir(), "the brick wall stands")).thenIdle(60).thenWaitUntil(() -> test.assertTrue(who[0].getHealth() < 17, "nothing came through the wall that went: " + who[0].getHealth())).thenExecute(() -> {
            System.out.printf("LAB next room: behind brick lost %.1f, behind obsidian %.1f, outside %.1f and %.1f%n", 20 - who[0].getHealth(), 20 - who[1].getHealth(), 20 - who[2].getHealth(), 20 - who[3].getHealth());
            test.assertTrue(who[1].getHealth() == 20 && who[3].getHealth() == 20, "hurt through obsidian");
            for (Entity e : who) e.discard();
        }).thenSucceed();
    }

    /** A great heap is felt past the sixty-four blocks its blocks are looked for in. */
    @GameTest(template = "pad", batch = "harm_great", timeoutTicks = 1200)
    public static void greatChargeReachesFar(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = land(level, 6, 20, 1, -1, Blocks.OBSIDIAN);
        for (int x = 0; x <= 100; x += 16) for (int z = -16; z <= 16; z += 16) level.setChunkForced(o.getX() + x >> 4, o.getZ() + z >> 4, true);
        fill(level, o.offset(68, -1, -3), o.offset(92, -1, 3), Blocks.OBSIDIAN);
        fill(level, o.offset(84, 0, -3), o.offset(86, 6, 3), Blocks.OBSIDIAN);
        LivingEntity[] who = new LivingEntity[2];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o) && level.isPositionEntityTicking(o.offset(88, 0, 0)), "the place is loading")).thenIdle(5).thenExecute(() -> {
            who[0] = villager(level, o, 72.5, 0, .5, 20);
            who[1] = villager(level, o, 88.5, 0, .5, 20);
            ua.zentix.blast.api.Detonation.of(Vec3.atBottomCenterOf(o).add(0, .1, 0), 20_000, ua.zentix.base.api.Cause.of(Base.id("lab_harm"), null, null, new ua.zentix.base.api.WorldRules(false, false, false, false, false))).go(level);
        }).thenIdle(20).thenWaitUntil(() -> test.assertTrue(who[0].getHealth() < 20, "nobody feels 20 t at 72 blocks")).thenIdle(20).thenExecute(() -> {
            System.out.printf("LAB great: 72 off lost %.1f, 88 off behind a wall %.1f%n", 20 - who[0].getHealth(), 20 - who[1].getHealth());
            for (Entity e : who) e.discard();
        }).thenSucceed();
    }

    /** In a craft the burst is as in a room of the ground: who is in it is struck off its walls and by its gas, who stands behind its hull is not. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "harm_hull", timeoutTicks = 1200)
    public static void inAHull(GameTestHelper test) {
        if (Own.noCraft(test)) return;
        ServerLevel level = test.getLevel();
        BlastGameTests.on = true;
        BlockPos o = land(level, 8, 20, 3, -1, Blocks.OBSIDIAN), c = o.offset(-5, 0, -3);
        LivingEntity[] who = new LivingEntity[2];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            fill(level, c, c.offset(10, 5, 6), Blocks.OBSIDIAN);
            fill(level, c.offset(1, 1, 1), c.offset(9, 4, 5), Blocks.AIR);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 10, c.getY() + 5, c.getZ() + 6));
        }).thenWaitUntil(() -> test.assertTrue(!ua.zentix.base.api.Craft.near(level, Vec3.atCenterOf(o), 10).isEmpty(), "no craft yet")).thenIdle(20).thenExecute(() -> {
            who[0] = villager(level, c, 8.5, 1.1, 3.5, 20);
            who[1] = villager(level, c, 14.5, 0, 3.5, 20);
            tnt(level, c, 2.5, 1.1, 3.5, 2);
        }).thenIdle(10).thenWaitUntil(() -> test.assertTrue(who[0].getHealth() < 10, "a burst in a shut hull hardly hurts: " + who[0].getHealth())).thenIdle(40).thenExecute(() -> {
            System.out.printf("LAB hull: in it lost %.1f, outside %.1f%n", 20 - who[0].getHealth(), 20 - who[1].getHealth());
            test.assertTrue(who[1].getHealth() == 20, "hurt through the hull: " + who[1].getHealth());
            for (Entity e : who) e.discard();
        }).thenSucceed();
    }

    /** Two houses as far off; before one of them lies a hill. Its panes stand, those of the other go. */
    @GameTest(template = "pad", batch = "harm_hill", timeoutTicks = 1200)
    public static void aHillKeepsTheGlassBehindIt(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = new BlockPos(1000 + 10 * 400, 150, 3000);
        for (int x = o.getX() - 40 >> 4; x <= o.getX() + 40 >> 4; x++) for (int z = o.getZ() - 160 >> 4; z <= o.getZ() + 160 >> 4; z++) level.setChunkForced(x, z, true);
        fill(level, o.offset(-3, -1, -3), o.offset(3, -1, 3), Blocks.STONE);
        // the ground the front runs over, or it goes round under the hill
        fill(level, o.offset(-36, -2, -130), o.offset(36, -2, 130), Blocks.STONE);
        for (int s = -1; s <= 1; s += 2) {
            BlockPos h = o.offset(0, -1, 112 * s);
            fill(level, h.offset(-3, 0, -3), h.offset(3, 4, 3), Blocks.STONE_BRICKS);
            fill(level, h.offset(-2, 0, -2), h.offset(2, 3, 2), Blocks.AIR);
            fill(level, h.offset(-2, 1, -3 * s), h.offset(2, 2, -3 * s), Blocks.GLASS);
        }
        fill(level, o.offset(-34, -1, 84), o.offset(34, 20, 98), Blocks.STONE);
        long[] began = new long[1];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o) && level.isPositionEntityTicking(o.offset(0, 0, -112)) && level.isPositionEntityTicking(o.offset(0, 0, 112)), "the place is loading")).thenIdle(5).thenExecute(() -> {
            began[0] = System.nanoTime();
            ua.zentix.blast.api.Detonation.of(Vec3.atBottomCenterOf(o).add(0, .1, 0), 150, ua.zentix.base.api.Cause.of(Base.id("lab_harm"), null, null, ua.zentix.base.api.WorldRules.ALL)).go(level);
        }).thenWaitUntil(() -> test.assertTrue(panes(level, o.offset(0, -1, -112), -1) == 0, "the glass in the open stands: " + panes(level, o.offset(0, -1, -112), -1))).thenIdle(40).thenExecute(() -> {
            int left = panes(level, o.offset(0, -1, 112), 1);
            System.out.printf("LAB hill: in the open no pane is left, behind the hill %d of 10, after %.1f s%n", left, (System.nanoTime() - began[0]) / 1e9);
            test.assertTrue(left > 5, "the hill keeps nothing off: " + left + " of 10 panes");
        }).thenSucceed();
    }

    private static int panes(ServerLevel level, BlockPos h, int s) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(h.offset(-2, 1, -3 * s), h.offset(2, 2, -3 * s))) if (level.getBlockState(p).is(Blocks.GLASS)) n++;
        return n;
    }

    /** Where blocks are spared a wall keeps whole whoever is behind it. */
    @GameTest(template = "pad", batch = "harm_spared", timeoutTicks = 1200)
    public static void aWallThatMayNotBreakShields(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlastGameTests.on = true;
        BlockPos o = land(level, 12, 12, 3, -1, Blocks.OBSIDIAN);
        fill(level, o.offset(-8, 0, 2), o.offset(8, 5, 2), Blocks.GLASS);
        LivingEntity[] who = new LivingEntity[2];
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            who[0] = villager(level, o, .5, 0, 3.5, 20);
            who[1] = villager(level, o, .5, 0, -3.5, 20);
            level.explode(null, o.getX() + .5, o.getY() + .1, o.getZ() + .5, 3, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
        }).thenIdle(20).thenWaitUntil(() -> test.assertTrue(who[1].getHealth() < 20, "nothing came")).thenIdle(40).thenExecute(() -> {
            System.out.printf("LAB spared: behind the pane lost %.1f, in the open %.1f%n", 20 - who[0].getHealth(), 20 - who[1].getHealth());
            test.assertTrue(level.getBlockState(o.offset(0, 1, 2)).is(Blocks.GLASS), "the glass went");
            test.assertTrue(who[0].getHealth() > 17, "the pane that stands kept nothing off: " + who[0].getHealth());
            for (Entity e : who) e.discard();
        }).thenSucceed();
    }
}
