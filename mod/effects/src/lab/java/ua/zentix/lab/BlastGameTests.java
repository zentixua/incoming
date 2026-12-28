package ua.zentix.lab;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.entity.vehicle.MinecartTNT;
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
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorldRules;
import net.neoforged.fml.ModList;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Rays;
import ua.zentix.blast.run.Takeover;

/** Ordinary explosions under our laws in a real world. Each test has a place of its own high above the ground. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BlastGameTests {
    private static boolean on, cancels;
    /** What other mods read of a charge. */
    private record Heard(double kg, List<BlockPos> blocks) {}

    private static final List<Heard> heard = new ArrayList<>();
    private static final List<Heat.Fall> falls = new ArrayList<>();
    /** Someone's land, guarded as claim mods do it. */
    private static AABB claim;
    private static final Takeover TAKEOVER = new Takeover(Base.id("lab_blast"), x -> on);

    private static final Blasts BLASTS = Blasts.ALL;

    /** What listeners were given, while {@link #listening}: such an explosion is looked at, never taken. */
    private static final List<Object> rays = new ArrayList<>();
    private static boolean listening;

    static {
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (!listening) return;
            rays.addAll(e.getAffectedBlocks());
            rays.addAll(e.getAffectedEntities());
            on = false;
        });
        TAKEOVER.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Start e) -> {
            if (cancels) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (OwnExplosions.kg(e.getExplosion()) <= 0) return;
            heard.add(new Heard(OwnExplosions.kg(e.getExplosion()), List.copyOf(e.getAffectedBlocks())));
        });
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
                if (heat instanceof Heat.Fall f) falls.add(f);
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

    /** Once those who stand there live: until its chunks are ready nothing finds or moves them. */
    private static void when(GameTestHelper test, BlockPos there, Runnable then) {
        test.startSequence().thenWaitUntil(() -> test.assertTrue(test.getLevel().isPositionEntityTicking(there), "the place is loading")).thenIdle(5).thenExecute(then);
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
                BLASTS.runs = 0;
                BLASTS.spent = BLASTS.longest = BLASTS.law = 0;
                tnt(level, o.getX() - .5, o.getY(), o.getZ() - .5, 2);
            });
            test.runAfterDelay(begin + 9, () -> BLASTS.await(level));
            for (int i = 1; i < 460; i++) if (i != 10) test.runAfterDelay(begin + i, () -> {
                long took = level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100];
                t[1] = Math.max(t[1], took);
                t[2] += took;
                if (took > 50_000_000) t[3]++;
            });
            test.runAfterDelay(begin + 470, () -> dug[at - 2] = 41 * 41 * 6 - count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT));
            test.runAfterDelay(begin + 470, () -> told.add(String.format(java.util.Locale.ROOT, "%s: worst tick %.0f ms, ticks over 50 ms %d, all ticks %.0f ms; dirt left %d, tnt left %d; blasts %d, longest %.1f ms, together %.0f ms (law %.0f), waiting %d",
                        ours ? "ours" : "game", t[1] / 1e6, t[3], t[2] / 1e6, count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT), count(level, o, o.offset(9, 4, 9), Blocks.TNT),
                        BLASTS.runs, BLASTS.longest / 1e6, BLASTS.spent / 1e6, BLASTS.law / 1e6, BLASTS.waiting(level))));
        }
        test.runAfterDelay(1100, () -> {
            level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true, level.getServer());
            told.forEach(s -> System.out.println("LAB 500 tnt, " + s));
            test.assertTrue(told.size() == 2 && BLASTS.waiting(level) == 0 && dug[1] > dug[0] / 5, "the heap dug " + dug[1] + ", the game's " + dug[0]);
            test.succeed();
        });
    }

    /**
     * The list of blocks other mods read, its order, the bodies and the dice after it are the game's own to the last one, though an explosion of ours asks each
     * place once: strong and weak, in air, rock, water and a heap of everything, at both ends of the world, by whatever entity. One whose author has
     * rules of its own, and one that is not ours, is left to the game.
     */
    @GameTest(template = "pad", batch = "rays", timeoutTicks = 200)
    public static void raysSayWhatTheGameSays(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = floor(test, 41, 24, Blocks.STONE);
        Block[] all = {Blocks.AIR, Blocks.AIR, Blocks.STONE, Blocks.OBSIDIAN, Blocks.WATER, Blocks.LAVA, Blocks.OAK_LEAVES, Blocks.GLASS, Blocks.TNT, Blocks.CHEST, Blocks.STONE_SLAB, Blocks.DIRT};
        RandomSource dice = RandomSource.create(7);
        int[] middles = {150, level.getMinBuildHeight() + 2, level.getMaxBuildHeight() - 3};
        fill(level, o.offset(-8, 0, -8), o.offset(8, 8, 8), Blocks.WATER);
        for (int h : middles) for (BlockPos p : BlockPos.betweenClosed(o.getX() + 10, h - 7, o.getZ() - 7, o.getX() + 24, h + 7, o.getZ() + 7))
            if (level.isInWorldBounds(p)) level.setBlock(p, all[dice.nextInt(all.length)].defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        ItemEntity item = new ItemEntity(level, o.getX() + 17, 151, o.getZ(), new ItemStack(Items.STICK));
        // it stays for the second of the two
        item.setInvulnerable(true);
        level.addFreshEntity(item);
        WitherSkull skull = new WitherSkull(EntityType.WITHER_SKULL, level);
        skull.setDangerous(true);
        Entity[] by = {null, new PrimedTnt(EntityType.TNT, level), new MinecartTNT(EntityType.TNT_MINECART, level), skull, new Creeper(EntityType.CREEPER, level)};
        float[] powers = {.5f, 1, 3, 4, 6, 10, 14};
        listening = true;
        int longest = 0;
        for (int k = 0; k < 420; k++) {
            float power = powers[k % powers.length];
            int h = middles[k / 3 % 3];
            double x = o.getX() + (k % 4 == 0 ? 0 : 17) + dice.nextGaussian() * 3, y = (k % 4 == 0 ? o.getY() + 1 : h) + dice.nextGaussian() * 2, z = o.getZ() + dice.nextGaussian() * 3;
            Entity source = by[k / 7 % by.length];
            List<List<Object>> said = new ArrayList<>();
            for (boolean ours : new boolean[]{false, true}) {
                on = ours;
                int cast = Rays.cast;
                level.random.setSeed(k);
                rays.clear();
                new Explosion(level, source, x, y, z, power, false, Explosion.BlockInteraction.DESTROY).explode();
                test.assertTrue(Rays.cast - cast == (ours ? 1 : 0), "rays of ours: " + (Rays.cast - cast) + ", asked for: " + ours);
                said.add(List.of(List.copyOf(rays), level.random.nextLong()));
            }
            test.assertTrue(said.get(0).equals(said.get(1)), "case " + k + ", power " + power + ": the dice " + (said.get(0).get(1).equals(said.get(1).get(1)) ? "agree" : "differ") + ", lists of " + said.get(0).get(0) + " and " + said.get(1).get(0));
            longest = Math.max(longest, rays.size());
        }
        int cast = Rays.cast;
        on = true;
        new Explosion(level, null, null, new ExplosionDamageCalculator() {}, o.getX(), o.getY(), o.getZ(), 4, false, Explosion.BlockInteraction.DESTROY, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, SoundEvents.GENERIC_EXPLODE).explode();
        listening = on = false;
        test.assertTrue(Rays.cast == cast, "an author's own rules were asked only once");
        test.assertTrue(longest > 1000, "the longest list: " + longest);
        item.discard();
        test.succeed();
    }

    /** TNT in a brick house takes it apart; a creeper with mobGriefing off hurts and breaks nothing; a wind charge is left alone. */
    @GameTest(template = "pad", batch = "house", timeoutTicks = 2000)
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
        // charges and mobs live only once their chunks do
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(o), "its chunks are not ready")).thenIdle(5).thenExecute(() -> {
            level.explode(null, o.getX() + 12.5, o.getY() + .1, o.getZ() + 9.5, 3, Level.ExplosionInteraction.NONE);
            tnt(level, o.getX() + .5, o.getY(), o.getZ() + .5, 5);
            // ticks here do not wait for the clock, the laws beside them do
        }).thenIdle(20).thenWaitUntil(() -> {
            int left = count(level, o.offset(-5, 0, -4), o.offset(5, 4, 4), Blocks.BRICKS);
            float health = sheep.getHealth();
            if (left < before * .6) System.out.println("LAB house: " + left + " of " + before + " bricks left; sheep at 3.5 m of a harmless-to-blocks creeper has " + health);
            test.assertTrue(left < before * .6, "the house stands: " + left + " of " + before);
            test.assertTrue(health < sheep.getMaxHealth(), "the sheep is unhurt");
            test.assertTrue(level.getBlockState(o.offset(12, -1, 9)).is(Blocks.DIRT), "a blast that breaks nothing dug");
            sheep.discard();
        }).thenSucceed();
    }

    /** What the game promises players stays: obsidian holds, TNT that stands apart lights, a lighting explosion lights, a chest spills. */
    @GameTest(template = "pad", batch = "promises", timeoutTicks = 2000)
    public static void obsidianTntFireAndChest(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos o = floor(test, 5, 20, Blocks.STONE);
        level.setBlockAndUpdate(o.offset(1, 0, 0), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(o.offset(-3, 0, 0), Blocks.TNT.defaultBlockState());
        level.setBlockAndUpdate(o.offset(0, 0, 1), Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(o.offset(0, 0, 1))).setItem(3, new ItemStack(Items.DIAMOND, 7));
        AABB round = new AABB(o).inflate(24);
        int[] lit = new int[1], fires = new int[1], diamonds = new int[1];
        test.runAfterDelay(5, () -> level.explode(null, o.getX() + .5, o.getY() + .1, o.getZ() + .5, 5, true, Level.ExplosionInteraction.TNT));
        // seen as they fall out: the fire and the TNT that lit take them later, as in the plain game. The laws work beside the ticks, which here do not wait
        // for the clock: with another test's laws before them in the queue the chest stood for hundreds of ticks
        for (int t = 5; t < 1990; t++) test.runAfterDelay(t, () -> {
            WorkBudget.background(() -> 0).join();     // the queue before it is through
            int n = 0;
            for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, round)) if (i.getItem().is(Items.DIAMOND)) n += i.getItem().getCount();
            diamonds[0] = Math.max(diamonds[0], n);
            lit[0] = Math.max(lit[0], level.getEntitiesOfClass(PrimedTnt.class, round).size());
            fires[0] = Math.max(fires[0], count(level, o.offset(-6, -4, -6), o.offset(6, 4, 6), Blocks.FIRE));
        });
        test.succeedWhen(() -> {
            boolean stands = level.getBlockState(o.offset(0, 0, 1)).is(Blocks.CHEST);
            test.assertTrue(!stands && diamonds[0] == 7, "the chest " + (stands ? "stands" : "is gone") + ", diamonds " + diamonds[0] + ", tick " + test.getTick());
            test.assertTrue(level.getBlockState(o.offset(1, 0, 0)).is(Blocks.OBSIDIAN), "obsidian broke");
            test.assertTrue(lit[0] == 1, "TNT lit: " + lit[0]);
            test.assertTrue(fires[0] > 0, "no fire");
            System.out.println("LAB promises: tnt lit " + lit[0] + ", fires " + fires[0] + ", diamonds " + diamonds[0] + ", tick " + test.getTick());
        });
    }

    /** Blocks an ordinary explosion grinds to bits drop by the game's own rule: all of them, or with the decay one of its radius. */
    @GameTest(template = "pad", batch = "drops", timeoutTicks = 600)
    public static void dropsGoByTheGamesOwnRule(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = true;
        BlockPos[] at = {floor(test, 40, 60, Blocks.DIRT), floor(test, 41, 60, Blocks.DIRT)};
        int[][] got = new int[2][2];
        var run = test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(at[0]) && level.isPositionEntityTicking(at[1]), "its chunks are not ready")).thenExecute(() -> {
            for (int k = 0; k < 2; k++) {
                fill(level, at[k].offset(-5, 0, -4), at[k].offset(5, 4, 4), Blocks.BRICKS);
                fill(level, at[k].offset(-4, 0, -3), at[k].offset(4, 3, 3), Blocks.AIR);
                Vec3 c = Vec3.atCenterOf(at[k].offset(0, 1, 0));
                // TNT by the rules' defaults keeps everything, a creeper decays
                level.explode(null, c.x, c.y, c.z, 4, false, k == 0 ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.MOB);
            }
        });
        run.thenIdle(40).thenWaitUntil(() -> test.assertTrue(!Destruction.falls(level, at[0], 40) && !Destruction.falls(level, at[1], 40), "it still falls")).thenExecute(() -> {
            for (int k = 0; k < 2; k++) {
                BlockPos a = at[k].offset(-60, -4, -60), b = at[k].offset(60, 30, 60);
                got[k][0] = 11 * 9 * 5 - 9 * 7 * 4 - count(level, a, b, Blocks.BRICKS) - count(level, a, b, Blocks.BRICK_SLAB);
                for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(a, b)))
                    if (e.getItem().is(net.minecraft.world.item.Items.BRICKS) || e.getItem().is(net.minecraft.world.item.Items.BRICK_SLAB)) got[k][1] += e.getItem().getCount();
            }
            System.out.printf("LAB drops: TNT %d blocks gone, %d items; with decay %d, %d%n", got[0][0], got[0][1], got[1][0], got[1][1]);
            test.assertTrue(got[0][0] > 20 && got[0][1] >= .95 * got[0][0], "TNT kept " + got[0][1] + " of " + got[0][0]);
            test.assertTrue(got[1][0] > 20 && got[1][1] < .6 * got[1][0], "decay kept " + got[1][1] + " of " + got[1][0]);
        }).thenSucceed();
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
        for (int t = 6; t < 60; t++) test.runAfterDelay(t, () -> BLASTS.await(level));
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
        // from end to end: TNT lights and burns only in chunks that live
        when(test, o.offset(-31, 0, 0), () -> when(test, o.offset(31, 0, 0), () -> tnt(level, o.getX() - 30.5, o.getY(), o.getZ() + .5, 1)));
        test.succeedWhen(() -> {
            int left = count(level, o.offset(-30, 0, 0), o.offset(30, 0, 0), Blocks.TNT);
            test.assertTrue(left == 0, "TNT is left: " + left + " after " + pulses.size() + " blasts, lit " + level.getEntitiesOfClass(PrimedTnt.class, new AABB(o).inflate(64)).size() + ", its chunk ticks: " + level.isPositionEntityTicking(o.offset(-31, 0, 0)));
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
        when(test, sheep.blockPosition(), () -> {
            BLASTS.law = BLASTS.longest = 0;
            level.explode(null, o.getX() + .5, o.getY() + .1, o.getZ() + .5, 10, Level.ExplosionInteraction.TNT);
        });
        test.succeedWhen(() -> {
            int dug = 41 * 41 * 6 - count(level, o.offset(-20, -6, -20), o.offset(20, -1, 20), Blocks.DIRT);
            test.assertTrue(dug > 30 && !sheep.isAlive(), "dug " + dug + ", the sheep has " + sheep.getHealth());
            test.assertTrue(BLASTS.law == 0, "its laws ran in the tick");
            System.out.printf("LAB strong: dug %d, longest turn %.1f ms%n", dug, BLASTS.longest / 1e6);
        });
    }

    private static Cause cause() {
        return Cause.of(Base.id("lab_blast"), null, null, WorldRules.ALL);
    }

    /** Charges of one tick are counted over the same world: the second of two in one place does not dig the first one's hole deeper. */
    @GameTest(template = "pad", batch = "salvo", timeoutTicks = 1200)
    public static void chargesOfOneTickAreCountedTogether(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 13, 20, Blocks.DIRT);
        List<Detonation.Answer> told = new ArrayList<>();
        int[] left = new int[2];
        test.runAfterDelay(5, () -> {
            heard.clear();
            for (int k = 0; k < 2; k++) Detonation.of(Vec3.atBottomCenterOf(o), 60, cause()).go(level, told::add, () -> {
                for (BlockPos p : heard.getFirst().blocks) if (!level.getBlockState(p).isAir()) left[0]++;
                left[1]++;
            });
        });
        test.runAfterDelay(6, () -> BLASTS.await(level));
        test.succeedWhen(() -> {
            test.assertTrue(told.equals(List.of(Detonation.Answer.WENT_OFF, Detonation.Answer.WENT_OFF)), "answers: " + told);
            test.assertTrue(heard.size() == 2 && heard.getFirst().kg == 60, "heard: " + heard);
            test.assertTrue(!heard.getFirst().blocks.isEmpty() && heard.getLast().blocks.isEmpty(), "blocks: " + heard);
            // both wait for the one hole; clods of it have come to lie there again
            test.assertTrue(left[1] == 2 && left[0] <= heard.getFirst().blocks.size(), "told " + left[1] + " times that the blocks have gone, " + left[0] + " still stood");
        });
    }

    /** A charge that came through a wall leaves its hole; its fuel comes down; things are thrown; a cancelled one does nothing. */
    @GameTest(template = "pad", batch = "charge", timeoutTicks = 1200)
    public static void chargeThatFliesIn(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 15, 20, Blocks.STONE), quiet = floor(test, 16, 8, Blocks.DIRT);
        fill(level, o.offset(-8, 0, -8), o.offset(8, 5, -8), Blocks.STONE_BRICKS);
        List<BlockPos> hole = List.of(o.offset(0, 2, -8));
        ItemEntity thing = new ItemEntity(level, o.getX() + 4.5, o.getY() + .1, o.getZ() + .5, new ItemStack(Items.NETHER_STAR), 0, 0, 0);
        level.addFreshEntity(thing);
        List<Detonation.Answer> told = new ArrayList<>();
        falls.clear();
        when(test, thing.blockPosition(), () -> {
            Detonation.of(Vec3.atCenterOf(o.offset(0, 2, 0)), 10, cause()).flying(new Vec3(0, 0, 1), hole).fuel(8).go(level, told::add);
            cancels = true;
            Detonation.of(Vec3.atBottomCenterOf(quiet), 20, cause()).go(level, told::add);
            cancels = false;
            Detonation.of(new Vec3(5e6, 100, 5e6), 20, cause()).go(level, told::add);
            test.assertTrue(told.equals(List.of(Detonation.Answer.REFUSED, Detonation.Answer.NOT_READY)), "at once: " + told);
        });
        int[] waited = new int[1];
        double was = thing.getX();
        test.succeedWhen(() -> {
            test.assertTrue(told.size() == 3 && told.getLast() == Detonation.Answer.WENT_OFF, "answers: " + told);
            test.assertTrue(waited[0]++ > 30, "still flying");
            test.assertTrue(level.getBlockState(hole.getFirst()).isAir(), "the hole is closed");
            test.assertTrue(falls.size() == 1 && falls.getFirst().kg() == 8, "fuel: " + falls);
            test.assertTrue(thing.isRemoved() || thing.getX() > was + .2, "the thing lies where it lay: " + thing.position().subtract(Vec3.atLowerCornerOf(o)) + " age " + thing.getAge() + " " + thing.getDeltaMovement());
            test.assertTrue(count(level, quiet.offset(-8, -6, -8), quiet.offset(8, -1, 8), Blocks.DIRT) == 17 * 17 * 6, "a cancelled charge dug");
        });
    }

    /** A charge under the ground throws out more than one on it. */
    @GameTest(template = "pad", batch = "deep", timeoutTicks = 1200)
    public static void deepChargeDigsWider(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos[] at = {floor(test, 17, 20, Blocks.DIRT), floor(test, 18, 20, Blocks.DIRT)};
        int[] went = new int[1], waited = new int[1];
        test.runAfterDelay(5, () -> {
            for (int k = 0; k < 2; k++) Detonation.of(Vec3.atBottomCenterOf(at[k]), 200, cause()).on(Direction.DOWN, 2 * k).go(level, a -> went[0]++);
        });
        test.succeedWhen(() -> {
            test.assertTrue(went[0] == 2 && waited[0]++ > 60, "still flying");
            int[] dug = new int[2];
            for (int k = 0; k < 2; k++) dug[k] = 41 * 41 * 6 - count(level, at[k].offset(-20, -6, -20), at[k].offset(20, -1, 20), Blocks.DIRT);
            test.assertTrue(dug[0] > 0 && dug[1] > 1.5 * dug[0], "dug on the ground " + dug[0] + ", under it " + dug[1]);
            System.out.println("LAB deep: 200 kg on the ground digs " + dug[0] + ", 2 m under it " + dug[1]);
        });
    }

    /** A hundred charges of 50 kg over a town in one tick. Ticks here run near a thousand a second, the laws take as long as ever: hence the many. */
    @GameTest(template = "pad", batch = "hundred", timeoutTicks = 40000)
    public static void hundredChargesInOneTick(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 19, 44, Blocks.STONE);
        for (int x = -40; x <= 32; x += 12) for (int z = -40; z <= 32; z += 12) {
            fill(level, o.offset(x, 0, z), o.offset(x + 8, 5, z + 8), Blocks.BRICKS);
            fill(level, o.offset(x + 1, 0, z + 1), o.offset(x + 7, 4, z + 7), Blocks.AIR);
        }
        int[] went = new int[1];
        long[] worst = new long[1];
        for (int t = 6; t < 400; t++) test.runAfterDelay(t, () -> worst[0] = Math.max(worst[0], level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100]));
        test.runAfterDelay(5, () -> {
            BLASTS.longest = 0;
            for (int k = 0; k < 100; k++) Detonation.of(Vec3.atBottomCenterOf(o.offset(k % 10 * 8 - 36, 0, k / 10 * 8 - 36)), 50, cause()).go(level, a -> went[0]++);
        });
        test.succeedWhen(() -> {
            test.assertTrue(went[0] == 100 && BLASTS.waiting(level) == 0, "went off: " + went[0]);
            System.out.printf("LAB hundred: longest turn %.1f ms, worst tick %.0f ms%n", BLASTS.longest / 1e6, worst[0] / 1e6);
        });
    }

    /** Windows far beyond the broken walls: those on the street go, nearest first, not all of them, and not the tank inside a house or the glass of a claim. */
    @GameTest(template = "pad", batch = "glass", timeoutTicks = 2000)
    public static void windowsGoFarAway(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 23, 60, Blocks.STONE);
        int[] far = {-56, -40, -28, 28, 40, 56};
        for (int x : far) {
            BlockPos h = o.offset(x, 0, 0);
            fill(level, h.offset(-3, 0, -4), h.offset(3, 5, 4), Blocks.STONE_BRICKS);
            fill(level, h.offset(-2, 0, -3), h.offset(2, 4, 3), Blocks.AIR);
            for (int side : new int[]{-3, 3}) fill(level, h.offset(side, 1, -2), h.offset(side, 3, 2), Blocks.GLASS);
            level.setBlock(h.offset(0, 0, 0), Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // a roof that stands on glass alone, across a border of chunks
        BlockPos green = o.offset(0, 0, 34);
        fill(level, green.offset(-4, 0, -4), green.offset(4, 3, 4), Blocks.GLASS);
        fill(level, green.offset(-3, 0, -3), green.offset(3, 3, 3), Blocks.AIR);
        fill(level, green.offset(-4, 4, -4), green.offset(4, 4, 4), Blocks.STONE_BRICKS);
        // two storeys, each on glass alone
        BlockPos tower = o.offset(0, 0, -34);
        for (int k = 0; k < 2; k++) {
            fill(level, tower.offset(-3, 4 * k, -3), tower.offset(3, 4 * k + 2, 3), Blocks.GLASS);
            fill(level, tower.offset(-2, 4 * k, -2), tower.offset(2, 4 * k + 2, 2), Blocks.AIR);
            fill(level, tower.offset(-3, 4 * k + 3, -3), tower.offset(3, 4 * k + 3, 3), Blocks.STONE_BRICKS);
        }
        BlockPos kept = o.offset(-28, 0, 0);
        claim = new AABB(kept).inflate(6, 20, 6);
        long[] when = new long[2];
        test.runAfterDelay(5, () -> Detonation.of(Vec3.atBottomCenterOf(o), 100, cause()).go(level, a -> when[0] = level.getGameTime()));
        int[] waited = new int[1];
        test.succeedWhen(() -> {
            test.assertTrue(when[0] > 0 && waited[0]++ > 200, "still going");
            StringBuilder told = new StringBuilder();
            int[] left = new int[far.length];
            for (int i = 0; i < far.length; i++) {
                BlockPos h = o.offset(far[i], 0, 0);
                left[i] = count(level, h.offset(-3, 1, -2), h.offset(3, 3, 2), Blocks.GLASS);
                told.append(far[i]).append(": ").append(left[i]).append(" of 30; ");
                test.assertTrue(Math.abs(far[i]) < 40 || level.getBlockState(h).is(Blocks.GLASS), "glass inside a house went at " + far[i]);
            }
            int roof = count(level, green.offset(-4, 4, -4), green.offset(4, 4, 4), Blocks.STONE_BRICKS), glass = count(level, green.offset(-4, 0, -4), green.offset(4, 3, 4), Blocks.GLASS);
            told.append("greenhouse: ").append(glass).append(" glass, ").append(roof).append(" of 81 of the roof up; ");
            int floors = count(level, tower.offset(-3, 3, -3), tower.offset(3, 3, 3), Blocks.STONE_BRICKS) + count(level, tower.offset(-3, 7, -3), tower.offset(3, 7, 3), Blocks.STONE_BRICKS);
            told.append("tower: ").append(floors).append(" of 98 of its floors up; ");
            claim = null;
            System.out.println("LAB glass, 100 kg: " + told);
            test.assertTrue(glass < 60 && roof == 0 && floors == 0, "a roof hangs without its glass: " + told);
            test.assertTrue(left[2] == 30, "claimed glass went: " + told);
            test.assertTrue(left[3] < 10 && left[4] < 30, "windows stand: " + told);
        });
    }

    /** On whichever face of a wall a charge lies, the wall stands between it and those behind it. */
    @GameTest(template = "pad", batch = "faces", timeoutTicks = 1200)
    public static void wallShadesFromEverySide(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        List<LivingEntity> behind = new ArrayList<>(), before = new ArrayList<>();
        List<Runnable> go = new ArrayList<>();
        BlockPos last = BlockPos.ZERO;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos o = last = floor(test, 24 + d.get2DDataValue(), 12, Blocks.OBSIDIAN);
            Vec3 way = Vec3.atLowerCornerOf(d.getNormal()), face = Vec3.atBottomCenterOf(o).add(0, 1.5, 0).subtract(way.scale(.5));
            fill(level, o.relative(d.getClockWise(), -10), o.relative(d.getClockWise(), 10).above(8), Blocks.OBSIDIAN);
            Vec3 b = Vec3.atBottomCenterOf(o.relative(d, 2)), f = Vec3.atBottomCenterOf(o.relative(d, -4));
            behind.add(still(level, EntityType.SHEEP, b.x, b.y, b.z));
            before.add(still(level, EntityType.SHEEP, f.x, f.y, f.z));
            go.add(() -> Detonation.of(face, 15, cause()).on(d, 0).go(level));
        }
        when(test, last, () -> go.forEach(Runnable::run));
        test.succeedWhen(() -> {
            for (LivingEntity e : before) test.assertTrue(!e.isAlive(), "the sheep before the wall lives");
            for (LivingEntity e : behind) test.assertTrue(e.getHealth() > .5 * e.getMaxHealth(), "the wall let it through: " + e.getHealth());
        });
    }

    /** From deep under the ground nothing comes out: no harm above, no heat; but it goes into a cave it breaks through to. */
    @GameTest(template = "pad", batch = "buried", timeoutTicks = 1200)
    public static void buriedChargeIsQuietAbove(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 28, 12, Blocks.STONE);
        LivingEntity sheep = still(level, EntityType.SHEEP, o.getX() + 2.5, o.getY(), o.getZ() + .5);
        fill(level, o.offset(-6, -12, -6), o.offset(6, -1, 6), Blocks.STONE);
        fill(level, o.offset(-3, -9, -3), o.offset(3, -7, 3), Blocks.AIR);
        LivingEntity miner = still(level, EntityType.SHEEP, o.getX() + 2.5, o.getY() - 9, o.getZ() + 2.5);
        int[] went = new int[1];
        when(test, o, () -> {
            pulses.clear();
            Detonation.of(Vec3.atBottomCenterOf(o), 64, cause()).on(Direction.DOWN, 5).flying(new Vec3(0, -1, 0), List.of(o.below(), o.below(2), o.below(3), o.below(4), o.below(5))).go(level, a -> went[0]++);
        });
        test.succeedWhen(() -> {
            test.assertTrue(went[0] == 1, "still counted");
            test.assertTrue(sheep.getHealth() == sheep.getMaxHealth() && pulses.stream().noneMatch(p -> p.pulse.at().y > o.getY() - 6), "it came out: " + sheep.getHealth() + ", " + pulses);
            test.assertTrue(!miner.isAlive(), "the cave under it is untouched: " + miner.getHealth());
            test.assertTrue(pulses.size() == 1 && Math.abs(pulses.getFirst().pulse.at().y - o.getY() + 7.5) < 1.6, "no fire in the cave: " + pulses);
        });
    }

    /** Free glass goes up to one distance, near and far wave alike, and that grows with the charge. */
    @GameTest(template = "pad", batch = "panes", timeoutTicks = 20000)
    public static void glassGoesWithoutAGap(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        double[] kg = {3, 6.4, 50}, least = {12, 16, 44};
        BlockPos[] o = new BlockPos[3];
        for (int k = 0; k < 3; k++) {
            o[k] = floor(test, 33 + k, 64, Blocks.GRASS_BLOCK);
            for (int d = 4; d <= 80; d += 2) {
                // round about, so that none stands in the lee of another
                double turn = d * 2.4;
                BlockPos p = o[k].offset((int) Math.round(d * Math.cos(turn)), 0, (int) Math.round(d * Math.sin(turn)));
                level.setBlock(p.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(p, Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            int n = k;
            when(test, o[k], () -> Detonation.of(Vec3.atBottomCenterOf(o[n]), kg[n], cause()).go(level));
        }
        int[] waited = new int[1];
        test.succeedWhen(() -> {
            test.assertTrue(waited[0]++ > 600, "still going");
            StringBuilder told = new StringBuilder();
            for (int k = 0; k < 3; k++) {
                int first = 999, last = 0;
                for (int d = 4; d <= 80; d += 2) {
                    double turn = d * 2.4;
                    if (level.getBlockState(o[k].offset((int) Math.round(d * Math.cos(turn)), 0, (int) Math.round(d * Math.sin(turn)))).is(Blocks.GLASS)) first = Math.min(first, d);
                    else last = d;
                }
                told.append(kg[k]).append(" kg: all to ").append(first - 2).append(", some to ").append(last).append("; ");
                test.assertTrue(first - 2 >= least[k] && last < 2.2 * first, "glass goes unevenly: " + told);
            }
            System.out.println("LAB panes: " + told);
        });
    }

    /** A wall that held a charge is cracked, and the same charge again brings it down. */
    @GameTest(template = "pad", batch = "cracks", timeoutTicks = 20000)
    public static void crackedWallFallsTheNextTime(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 32, 24, Blocks.OBSIDIAN);
        BlockPos a = o.offset(-6, 0, 8), b = o.offset(6, 5, 8);
        fill(level, a, b, Blocks.STONE_BRICKS);
        int[] left = new int[8], gone = new int[1];
        Runnable[] go = new Runnable[1];
        double[] most = new double[1];
        go[0] = () -> Detonation.of(Vec3.atBottomCenterOf(o), 9, cause()).go(level, x -> {}, () -> {
            left[gone[0]++] = count(level, a, b, Blocks.STONE_BRICKS);
            if (gone[0] == 1) {
                Cells c = Destruction.cracked(level, BoundingBox.fromCorners(a, b), (x, y, z) -> Stuff.AIR);
                for (BlockPos p : BlockPos.betweenClosed(a, b)) most[0] = Math.max(most[0], c.strain(p.getX(), p.getY(), p.getZ()));
            }
            if (gone[0] < left.length) go[0].run();
        });
        when(test, o, () -> go[0].run());
        test.succeedWhen(() -> {
            test.assertTrue(gone[0] == left.length, "still going");
            System.out.println("LAB cracks: bent " + most[0] + ", of 78 left after each " + Arrays.toString(left));
            test.assertTrue(most[0] >= .2, "no cracks: " + most[0]);
            test.assertTrue(left[0] == 78 && left[7] < 78, "cracks do not add up: " + Arrays.toString(left));
        });
    }

    /** Over a hollow deep in the ground the ground sinks, and what stands on it with it; a claim's ground stays. */
    @GameTest(template = "pad", batch = "sinks", timeoutTicks = 20000)
    public static void groundSinksOverADeepCharge(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 31, 16, Blocks.DIRT);
        fill(level, o.offset(-16, -24, -16), o.offset(16, -1, 16), Blocks.DIRT);
        boolean[] gone = new boolean[1];
        when(test, o, () -> Detonation.of(Vec3.atBottomCenterOf(o), 1000, cause()).on(Direction.DOWN, 11).go(level, a -> {}, () -> gone[0] = true));
        test.succeedWhen(() -> {
            test.assertTrue(gone[0], "still going");
            int top = 289 - count(level, o.offset(-8, -1, -8), o.offset(8, -1, 8), Blocks.DIRT), rim = count(level, o.offset(-16, -1, -16), o.offset(-15, -1, 16), Blocks.DIRT);
            test.assertTrue(top > 8, "nothing sank: " + top);
            test.assertTrue(rim == 66, "the ground far from it went too: " + rim);
            System.out.println("LAB sinks: " + top + " of 289 columns lower");
        });
    }

    /** A server that stops ends its blasts, asked for a moment ago or half-way, before it saves. */
    @GameTest(template = "pad", batch = "stop", timeoutTicks = 1200)
    public static void blastsEndWhenTheServerStops(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 29, 16, Blocks.DIRT);
        when(test, o, () -> {
            boolean[] went = new boolean[1];
            Detonation.of(Vec3.atBottomCenterOf(o), 200, cause()).on(Direction.DOWN, 1).go(level, a -> went[0] = true);
            BLASTS.finish();
            Destruction.finish(level, o, 64);
            int dug = 33 * 33 * 6 - count(level, o.offset(-16, -6, -16), o.offset(16, -1, 16), Blocks.DIRT);
            test.assertTrue(went[0] && dug > 10, "left undone, dug " + dug);
            test.succeed();
        });
    }

    /** A craft beside a charge is broken by the same law and thrown aside; one behind a wall is not. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "craft", timeoutTicks = 1200)
    public static void craftIsHurtByTheSameLaw(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        if (!ModList.get().isLoaded("sable")) {
            test.succeed();
            return;
        }
        on = false;
        BlockPos o = floor(test, 30, 24, Blocks.OBSIDIAN), open = o.offset(4, 1, -2), shut = o.offset(-9, 1, -2), struck = o.offset(18, 1, -2);
        fill(level, o.offset(-3, 0, -8), o.offset(-3, 9, 8), Blocks.OBSIDIAN);
        List<SubLevelAccess> crafts = new ArrayList<>();
        Vec3[] stood = new Vec3[2];
        int[] had = new int[1];
        when(test, o, () -> {
            for (BlockPos c : List.of(open, shut, struck)) {
                fill(level, c, c.offset(4, 4, 4), Blocks.OAK_PLANKS);
                fill(level, c.offset(1, 1, 1), c.offset(3, 3, 3), Blocks.AIR);
                var server = level.getServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level),
                        "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 4, c.getY() + 4, c.getZ() + 4));
            }
        });
        int[] waited = new int[1];
        test.succeedWhen(() -> {
            if (crafts.isEmpty()) {
                for (BlockPos c : List.of(open, struck, shut)) crafts.addAll(Craft.near(level, Vec3.atCenterOf(c.offset(2, 2, 2)), 1));
                if (crafts.size() < 3) crafts.clear();
                test.assertTrue(!crafts.isEmpty(), "no craft yet");
                had[0] = planks(level, crafts.getFirst());
                for (int i = 0; i < 2; i++) stood[i] = Craft.center(crafts.get(i));
                Detonation.of(Vec3.atBottomCenterOf(o).add(0, 1, 0), 40, cause()).go(level);
                // a small one goes off in the middle of the third
                Detonation.of(new Vec3(struck.getX(), struck.getY() + 2.5, struck.getZ() + 2.5), 3, cause()).on(Direction.EAST, 2).go(level);
            }
            test.assertTrue(waited[0]++ > 40, "still going");
            int left = planks(level, crafts.getFirst()), safe = planks(level, crafts.getLast());
            double moved = Craft.center(crafts.getFirst()).x - stood[0].x;
            if (waited[0] % 100 == 41) System.out.println("LAB craft: " + left + " of " + had[0] + " planks left, moved " + moved + " m; behind the wall " + safe);
            test.assertTrue(had[0] == 98 && safe == 98, "had " + had[0] + ", behind the wall " + safe);
            int in = planks(level, crafts.get(1));
            test.assertTrue(in < 60, "it did not go off in the craft: " + in);
            test.assertTrue(left < 98, "the craft is whole");
            test.assertTrue(left == 0 || moved > .2, "it was not pushed: " + moved);
        });
    }

    static int planks(ServerLevel level, SubLevelAccess craft) {
        int n = 0;
        for (BlockPos p : Craft.plotCells(craft)) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
        return n;
    }
}
