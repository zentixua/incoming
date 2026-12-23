package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.run.Takeover;

/** Ordinary explosions under our laws in a real world. Each test has a place of its own high above the ground. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BlastGameTests {
    private static boolean on;
    /** Someone's land, guarded as claim mods do it. */
    private static AABB claim;
    private static final Takeover TAKEOVER = new Takeover(Base.id("lab_blast"), x -> on);

    static {
        TAKEOVER.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (claim == null) return;
            e.getAffectedBlocks().removeIf(b -> claim.contains(Vec3.atCenterOf(b)));
            e.getAffectedEntities().removeIf(b -> claim.intersects(b.getBoundingBox()));
        });
        // the server has started before the tests are loaded
        Blast.warm();
        Consequences.register(Base.id("lab_blast"), new Consequences() {
            @Override
            public void heat(ServerLevel level, Heat heat, Cause cause) {
                if (heat instanceof Heat.Pulse p) pulses.add(new Lit(p, cause, level.getBlockState(BlockPos.containing(p.at()).below())));
            }
        });
    }

    /** Heat given, and the block under the charge at that moment. */
    private record Lit(Heat.Pulse pulse, Cause cause, BlockState under) {}

    private static final List<Lit> pulses = new ArrayList<>();

    /** A floor of {@code half} blocks round a corner in the air, its chunks kept loaded. */
    private static BlockPos floor(GameTestHelper test, int place, int half, Block of) {
        ServerLevel level = test.getLevel();
        BlockPos o = place(place);
        for (int x = o.getX() - half - 32 >> 4; x <= o.getX() + half + 32 >> 4; x++) for (int z = o.getZ() - half - 32 >> 4; z <= o.getZ() + half + 32 >> 4; z++) level.setChunkForced(x, z, true);
        fill(level, o.offset(-half, -6, -half), o.offset(half, -1, half), of);
        return o;
    }

    private static BlockPos place(int n) {
        return new BlockPos(1000 + n * 400, 150, 1000);
    }

    private static void fill(ServerLevel level, BlockPos a, BlockPos b, Block of) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, of.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static PrimedTnt tnt(ServerLevel level, double x, double y, double z, int fuse) {
        PrimedTnt t = new PrimedTnt(level, x, y, z, null);
        t.setDeltaMovement(Vec3.ZERO);
        t.setFuse(fuse);
        level.addFreshEntity(t);
        return t;
    }

    private static int count(ServerLevel level, BlockPos a, BlockPos b, Block of) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(a, b)) if (level.getBlockState(p).is(of)) n++;
        return n;
    }

    /**
     * A cannon: a trough of cobblestone with water at its closed end, eight charges in the water, the shot in front of them. It shoots
     * as far as in the plain game, and stays whole.
     */
    @GameTest(template = "pad", batch = "cannon", timeoutTicks = 200)
    public static void cannonShootsAsBefore(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        double[] speed = new double[2];
        int[] walls = new int[2];
        PrimedTnt[] shot = new PrimedTnt[2];
        for (int k = 0; k < 2; k++) {
            boolean ours = k == 1;
            int at = k, t = 1 + 60 * k;
            BlockPos o = place(at);
            // all times from the start: the game's test sequencer runs a delay asked for inside a delay more than once
            test.runAfterDelay(t, () -> {
                on = ours;
                floor(test, at, 8, Blocks.COBBLESTONE);
                fill(level, o.offset(-1, 0, -5), o.offset(1, 1, 4), Blocks.COBBLESTONE);
                fill(level, o.offset(0, 0, -4), o.offset(0, 1, 4), Blocks.AIR);
                level.setBlockAndUpdate(o.offset(0, 0, 0), Blocks.COBBLESTONE_SLAB.defaultBlockState());
                level.setBlockAndUpdate(o.offset(0, 0, -4), Blocks.WATER.defaultBlockState());
                walls[at] = count(level, o.offset(-8, -6, -8), o.offset(8, 2, 8), Blocks.COBBLESTONE);
            });
            test.runAfterDelay(t + 40, () -> {
                shot[at] = tnt(level, o.getX() + .5, o.getY() + .5, o.getZ() + .5, 80);
                for (int i = 0; i < 8; i++) tnt(level, o.getX() + .5, o.getY(), o.getZ() - 3.5, 5);
            });
            test.runAfterDelay(t + 48, () -> {
                speed[at] = shot[at].getDeltaMovement().z;
                walls[at] -= count(level, o.offset(-8, -6, -8), o.offset(8, 2, 8), Blocks.COBBLESTONE);
                shot[at].discard();
            });
        }
        test.runAfterDelay(150, () -> {
            System.out.printf("LAB cannon: shot %.3f blocks a tick before, %.3f now; walls lost %d and %d%n", speed[0], speed[1], walls[0], walls[1]);
            test.assertTrue(speed[0] > .5 && Math.abs(speed[1] - speed[0]) < .05 * speed[0], "the shot flies otherwise: " + speed[0] + " " + speed[1]);
            test.assertTrue(walls[0] == 0 && walls[1] == 0, "the cannon broke");
            test.succeed();
        });
    }

    /** 500 TNT in one heap, lit at one corner: a chain in the plain game, one blast in ours. */
    @GameTest(template = "pad", batch = "heap", timeoutTicks = 1200)
    public static void fiveHundredTnt(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(false, level.getServer());
        List<String> told = new ArrayList<>();
        int[] dug = new int[2];
        for (int k = 0; k < 2; k++) {
            boolean ours = k == 1;
            int at = 2 + k, begin = 5 + 500 * k;
            BlockPos o = place(at);
            long[] t = new long[4];
            test.runAfterDelay(begin - 4, () -> {
                on = ours;
                floor(test, at, 20, Blocks.DIRT);
                fill(level, o.offset(0, 0, 0), o.offset(9, 4, 9), Blocks.TNT);
            });
            test.runAfterDelay(begin, () -> {
                TAKEOVER.runs = 0;
                TAKEOVER.spent = TAKEOVER.longest = TAKEOVER.law = 0;
                tnt(level, o.getX() - .5, o.getY(), o.getZ() - .5, 2);
            });
            test.runAfterDelay(begin + 9, () -> TAKEOVER.await(level));
            for (int i = 1; i < 460; i++) if (i != 10) test.runAfterDelay(begin + i, () -> {
                long took = level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100];
                t[1] = Math.max(t[1], took);
                t[2] += took;
                if (took > 50_000_000) t[3]++;
            });
            test.runAfterDelay(begin + 470, () -> dug[at - 2] = 41 * 41 * 6 - count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT));
            test.runAfterDelay(begin + 470, () -> told.add(String.format(java.util.Locale.ROOT, "%s: worst tick %.0f ms, ticks over 50 ms %d, all ticks %.0f ms; dirt left %d, tnt left %d; blasts %d, longest %.1f ms, together %.0f ms (law %.0f), waiting %d",
                        ours ? "ours" : "game", t[1] / 1e6, t[3], t[2] / 1e6, count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT), count(level, o, o.offset(9, 4, 9), Blocks.TNT),
                        TAKEOVER.runs, TAKEOVER.longest / 1e6, TAKEOVER.spent / 1e6, TAKEOVER.law / 1e6, TAKEOVER.waiting(level))));
        }
        test.runAfterDelay(1100, () -> {
            level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true, level.getServer());
            told.forEach(s -> System.out.println("LAB 500 tnt, " + s));
            test.assertTrue(told.size() == 2 && TAKEOVER.waiting(level) == 0 && dug[1] > dug[0] / 5, "the heap dug " + dug[1] + ", the game's " + dug[0]);
            test.succeed();
        });
    }

    /** TNT in a brick house takes it apart; a creeper with mobGriefing off hurts and breaks nothing; a wind charge is left alone. */
    @GameTest(template = "pad", batch = "house", timeoutTicks = 100)
    public static void houseCreeperAndRules(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 4, 20, Blocks.DIRT);
        fill(level, o.offset(-5, 0, -4), o.offset(5, 4, 4), Blocks.BRICKS);
        fill(level, o.offset(-4, 0, -3), o.offset(4, 3, 3), Blocks.AIR);
        int before = count(level, o.offset(-5, 0, -4), o.offset(5, 4, 4), Blocks.BRICKS);
        var sheep = EntityType.SHEEP.create(level);
        sheep.setNoAi(true);
        sheep.moveTo(o.getX() + 12.5, o.getY(), o.getZ() + 13);
        level.addFreshEntity(sheep);
        test.runAfterDelay(5, () -> {
            level.explode(null, o.getX() + 12.5, o.getY() + .1, o.getZ() + 9.5, 3, Level.ExplosionInteraction.NONE);
            tnt(level, o.getX() + .5, o.getY(), o.getZ() + .5, 5);
        });
        test.runAfterDelay(40, () -> {
            int left = count(level, o.offset(-5, 0, -4), o.offset(5, 4, 4), Blocks.BRICKS);
            float health = sheep.getHealth();
            System.out.println("LAB house: " + left + " of " + before + " bricks left; sheep at 3.5 m of a harmless-to-blocks creeper has " + health);
            test.assertTrue(left < before * .6, "the house stands: " + left + " of " + before);
            test.assertTrue(health < sheep.getMaxHealth(), "the sheep is unhurt");
            test.assertTrue(level.getBlockState(o.offset(12, -1, 9)).is(Blocks.DIRT), "a blast that breaks nothing dug");
            sheep.discard();
            test.succeed();
        });
    }

    /** What the game promises players stays: obsidian holds, TNT that stands apart lights, a lighting explosion lights, a chest spills. */
    @GameTest(template = "pad", batch = "promises", timeoutTicks = 100)
    public static void obsidianTntFireAndChest(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 5, 20, Blocks.STONE);
        level.setBlockAndUpdate(o.offset(1, 0, 0), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(o.offset(-3, 0, 0), Blocks.TNT.defaultBlockState());
        level.setBlockAndUpdate(o.offset(0, 0, 1), Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(o.offset(0, 0, 1))).setItem(3, new ItemStack(Items.DIAMOND, 7));
        AABB round = new AABB(o).inflate(24);
        int[] lit = new int[1], most = new int[1];
        test.runAfterDelay(5, () -> level.explode(null, o.getX() + .5, o.getY() + .1, o.getZ() + .5, 5, true, Level.ExplosionInteraction.TNT));
        // seen as they fall out: the fire and the TNT that lit take them later, as in the plain game
        for (int t = 5; t < 20; t++) test.runAfterDelay(t, () -> {
            int n = 0;
            for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, round)) if (i.getItem().is(Items.DIAMOND)) n += i.getItem().getCount();
            most[0] = Math.max(most[0], n);
        });
        test.runAfterDelay(9, () -> lit[0] = level.getEntitiesOfClass(PrimedTnt.class, round).size());
        test.runAfterDelay(60, () -> {
            int fires = count(level, o.offset(-6, -4, -6), o.offset(6, 4, 6), Blocks.FIRE), diamonds = most[0];
            System.out.println("LAB promises: tnt lit " + lit[0] + ", fires " + fires + ", diamonds " + diamonds);
            test.assertTrue(level.getBlockState(o.offset(1, 0, 0)).is(Blocks.OBSIDIAN), "obsidian broke");
            test.assertTrue(lit[0] == 1, "TNT lit: " + lit[0]);
            test.assertTrue(fires > 0, "no fire");
            test.assertTrue(!level.getBlockState(o.offset(0, 0, 1)).is(Blocks.CHEST) && diamonds == 7, "the chest: diamonds " + diamonds);
            test.succeed();
        });
    }

    /** A block of TNT that stands apart lights from as far as players are used to: a creeper's blast at 4 blocks, TNT's at 6. */
    @GameTest(template = "pad", batch = "reach", timeoutTicks = 100)
    public static void tntLightsFromAfar(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 7, 20, Blocks.STONE);
        int[] power = {3, 4}, far = {4, 6}, lit = new int[2];
        for (int k = 0; k < 2; k++) {
            int at = k;
            BlockPos from = o.offset(-8 + 16 * k, 0, -8);
            AABB there = new AABB(from.offset(0, 0, far[k])).inflate(3);
            test.runAfterDelay(5 + 30 * k, () -> {
                level.setBlockAndUpdate(from.offset(0, 0, far[at]), Blocks.TNT.defaultBlockState());
                level.explode(null, from.getX() + .5, from.getY() + .1, from.getZ() + .5, power[at], Level.ExplosionInteraction.TNT);
            });
            test.runAfterDelay(12 + 30 * k, () -> {
                var primed = level.getEntitiesOfClass(PrimedTnt.class, there);
                lit[at] = primed.size();
                primed.forEach(Entity::discard);
            });
        }
        test.runAfterDelay(50, () -> {
            System.out.println("LAB reach: TNT lit " + lit[0] + " and " + lit[1]);
            test.assertTrue(lit[0] == 1 && lit[1] == 1, "TNT apart lit: " + lit[0] + ", " + lit[1]);
            test.succeed();
        });
    }

    /** TNT in a pond kills the fish of the pond and not those of the next one, and digs nothing. */
    @GameTest(template = "pad", batch = "pond", timeoutTicks = 100)
    public static void fishOfOnePond(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 6, 20, Blocks.STONE);
        fill(level, o.offset(-10, -4, -3), o.offset(4, -1, 3), Blocks.WATER);
        fill(level, o.offset(6, -4, -3), o.offset(12, -1, 3), Blocks.WATER);
        int before = count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.STONE);
        LivingEntity[] fish = new LivingEntity[2];
        for (int k = 0; k < 2; k++) {
            var cod = EntityType.COD.create(level);
            cod.setNoAi(true);
            cod.moveTo(o.getX() + (k == 0 ? -4.5 : 8.5), o.getY() - 2, o.getZ() + .5);
            level.addFreshEntity(cod);
            fish[k] = cod;
        }
        test.runAfterDelay(5, () -> tnt(level, o.getX() + 1.5, o.getY() - 3, o.getZ() + .5, 5));
        test.runAfterDelay(30, () -> {
            System.out.println("LAB pond: near fish " + fish[0].getHealth() + ", next pond's " + fish[1].getHealth());
            test.assertTrue(!fish[0].isAlive(), "the fish at 6 m lives");
            test.assertTrue(fish[1].getHealth() == fish[1].getMaxHealth(), "the wall let the shock through");
            test.assertTrue(count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.STONE) == before, "a charge in water dug");
            fish[1].discard();
            test.succeed();
        });
    }

    /** The mod that asked for the laws gets the heat of a charge in air while the blocks still stand; water leaves none. */
    @GameTest(template = "pad", batch = "heat", timeoutTicks = 1200)
    public static void heatComesBeforeTheBlocksGo(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = floor(test, 20, 6, Blocks.HAY_BLOCK), w = floor(test, 21, 6, Blocks.STONE);
        fill(level, w.offset(-3, -3, -3), w.offset(3, -1, 3), Blocks.WATER);
        on = true;
        pulses.clear();
        test.runAfterDelay(2, () -> {
            tnt(level, o.getX() + .5, o.getY(), o.getZ() + .5, 1);
            tnt(level, w.getX() + .5, w.getY() - 2, w.getZ() + .5, 1);
        });
        // destruction counts beside the ticks, which here do not wait for the clock
        test.succeedWhen(() -> {
            test.assertTrue(pulses.size() == 1, "pulses: " + pulses.size());
            Lit l = pulses.getFirst();
            test.assertTrue(l.under.is(Blocks.HAY_BLOCK) && !level.getBlockState(o.below()).is(Blocks.HAY_BLOCK), "the hay was gone before its heat, or never went");
            test.assertTrue(l.cause.may().burns() == level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK), "the world's rule for fire is not passed on");
            test.assertTrue(l.pulse.on(3) > 5e4 && l.pulse.on(3) < 1.2e5, "J/m2 at 3 m: " + l.pulse.on(3));
        });
    }

    private static LivingEntity still(ServerLevel level, EntityType<? extends Mob> type, double x, double y, double z) {
        Mob b = type.create(level);
        b.setNoAi(true);
        b.moveTo(x, y, z);
        level.addFreshEntity(b);
        return b;
    }

    /** On claimed land nothing breaks, burns or bleeds, in air, in water and beside a heap; next to it everything does. */
    @GameTest(template = "pad", batch = "claim", timeoutTicks = 1200)
    public static void claimedLandIsLeftAlone(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos[] at = new BlockPos[3];
        // land is claimed by chunks: the border is one
        for (int k = 0; k < 3; k++) at[k] = floor(test, 7 + k, 28, Blocks.STONE).offset(0, 0, 7);
        claim = new AABB(at[0].getX() - 1e4, 0, at[0].getZ() + 1, at[0].getX() + 1e4, 320, at[0].getZ() + 64);
        fill(level, at[1].offset(-6, -4, -6), at[1].offset(6, -1, 6), Blocks.WATER);
        fill(level, at[2].offset(0, 0, -2), at[2].offset(1, 1, -1), Blocks.TNT);
        LivingEntity[] out = new LivingEntity[3], in = new LivingEntity[3];
        for (int k = 0; k < 3; k++) {
            var type = k == 1 ? EntityType.COD : EntityType.SHEEP;
            double y = at[k].getY() - (k == 1 ? 2 : 0);
            out[k] = still(level, type, at[k].getX() + .5, y, at[k].getZ() - 4.5);
            in[k] = still(level, type, at[k].getX() + .5, y, at[k].getZ() + 3.5);
        }
        test.runAfterDelay(5, () -> {
            level.explode(null, at[0].getX() + .5, at[0].getY() + .1, at[0].getZ() - .5, 4, true, Level.ExplosionInteraction.TNT);
            tnt(level, at[1].getX() + .5, at[1].getY() - 2, at[1].getZ() - .5, 1);
            tnt(level, at[2].getX() + .5, at[2].getY(), at[2].getZ() - 2.6, 1);
        });
        for (int t = 6; t < 60; t++) test.runAfterDelay(t, () -> TAKEOVER.await(level));
        test.runAfterDelay(60, () -> {
            claim = null;
            BlockPos o = at[0];
            int fires = count(level, o.offset(-8, -3, 1), o.offset(8, 3, 8), Blocks.FIRE), near = count(level, o.offset(-8, -3, -8), o.offset(8, 3, 0), Blocks.FIRE);
            System.out.println("LAB claim: fires in it " + fires + ", outside " + near + "; health " + in[0].getHealth() + " " + in[1].getHealth() + " " + in[2].getHealth() + ", outside " + out[0].getHealth() + " " + out[1].getHealth() + " " + out[2].getHealth());
            test.assertTrue(fires == 0 && near > 0, "fires: " + fires + " in it, " + near + " outside");
            for (int k = 0; k < 3; k++) {
                test.assertTrue(in[k].getHealth() == in[k].getMaxHealth(), "hurt on claimed land: " + k);
                test.assertTrue(out[k].getHealth() < out[k].getMaxHealth(), "unhurt outside: " + k);
                in[k].discard();
                out[k].discard();
            }
            for (int k = 0; k < 3; k += 2)
                test.assertTrue(count(level, at[k].offset(-8, -6, 1), at[k].offset(8, -1, 8), Blocks.STONE) == 17 * 6 * 8, "claimed land broke: " + k);
            test.succeed();
        });
    }

    /** A long line of TNT burns along blast after blast, not all at its middle. */
    @GameTest(template = "pad", batch = "line", timeoutTicks = 2400)
    public static void lineOfTntBurnsAlong(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 10, 34, Blocks.STONE);
        fill(level, o.offset(-30, 0, 0), o.offset(30, 0, 0), Blocks.TNT);
        pulses.clear();
        test.runAfterDelay(5, () -> tnt(level, o.getX() - 30.5, o.getY(), o.getZ() + .5, 1));
        test.succeedWhen(() -> {
            test.assertTrue(count(level, o.offset(-30, 0, 0), o.offset(30, 0, 0), Blocks.TNT) == 0, "TNT is left");
            test.assertTrue(level.getEntitiesOfClass(PrimedTnt.class, new AABB(o).inflate(64)).isEmpty(), "still burning");
            double a = 1e9, b = -1e9;
            for (Lit l : pulses) {
                a = Math.min(a, l.pulse.at().x);
                b = Math.max(b, l.pulse.at().x);
            }
            test.assertTrue(pulses.size() > 3 && b - a > 40, "blasts: " + pulses.size() + " over " + (b - a) + " blocks");
            System.out.println("LAB line: " + pulses.size() + " blasts over " + (b - a) + " blocks");
        });
    }

    /** What an explosion's author has ruled holds: one that spares bodies spares them, one to which obsidian is weak goes through it. */
    @GameTest(template = "pad", batch = "author", timeoutTicks = 200)
    public static void authorsRulesHold(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 11, 20, Blocks.DIRT);
        level.setBlockAndUpdate(o.offset(1, 0, 0), Blocks.OBSIDIAN.defaultBlockState());
        LivingEntity sheep = still(level, EntityType.SHEEP, o.getX() + .5, o.getY(), o.getZ() + 2.5);
        var rules = new ExplosionDamageCalculator() {
            @Override
            public Optional<Float> getBlockExplosionResistance(Explosion x, BlockGetter world, BlockPos p, BlockState s, FluidState f) {
                return super.getBlockExplosionResistance(x, world, p, s, f).map(r -> Math.min(.8f, r));
            }

            @Override
            public boolean shouldDamageEntity(Explosion x, Entity b) {
                return false;
            }
        };
        test.runAfterDelay(5, () -> level.explode(null, null, rules, o.getX() + .5, o.getY() + .5, o.getZ() + .5, 3, false, Level.ExplosionInteraction.TNT));
        test.succeedWhen(() -> {
            test.assertTrue(level.getBlockState(o.offset(1, 0, 0)).isAir(), "obsidian weak to it stands");
            test.assertTrue(level.getBlockState(o.below()).isAir(), "it dug nothing");
            test.assertTrue(sheep.getHealth() == sheep.getMaxHealth(), "it hurt whom its author spares");
        });
    }

    /** A very strong single explosion is counted beside the tick, and still digs. */
    @GameTest(template = "pad", batch = "strong", timeoutTicks = 1200)
    public static void strongOneRunsBesideTheTick(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 12, 20, Blocks.DIRT);
        LivingEntity sheep = still(level, EntityType.SHEEP, o.getX() + .5, o.getY(), o.getZ() + 5.5);
        test.runAfterDelay(5, () -> {
            TAKEOVER.law = TAKEOVER.longest = 0;
            level.explode(null, o.getX() + .5, o.getY() + .1, o.getZ() + .5, 10, Level.ExplosionInteraction.TNT);
        });
        test.succeedWhen(() -> {
            int dug = 41 * 41 * 6 - count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT);
            test.assertTrue(dug > 30 && !sheep.isAlive(), "dug " + dug + ", the sheep has " + sheep.getHealth());
            test.assertTrue(TAKEOVER.law == 0, "its laws ran in the tick");
            System.out.printf("LAB strong: dug %d, longest turn %.1f ms%n", dug, TAKEOVER.longest / 1e6);
        });
    }
}
