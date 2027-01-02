package ua.zentix.lab;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.Arrays;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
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
import ua.zentix.blast.run.Bursts;
import ua.zentix.blast.run.Charges;
import ua.zentix.blast.run.Rays;
import ua.zentix.blast.run.Sight;
import ua.zentix.blast.run.Takeover;

/** Ordinary explosions under our laws in a real world. Each test has a place of its own high above the ground. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BlastGameTests {
    static boolean on;
    private static boolean cancels;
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

    /** What bodies got of an explosion, in order: harm as counted, push, harm as given; null: nobody asks. */
    private static List<Object> said;
    /** Bodies seen in part; how the world changes under an explosion, by turns; what it was. */
    private static int partly, turn, turns, inside;
    private static boolean nested;
    private static final Map<BlockPos, BlockState> was = new LinkedHashMap<>();

    static {
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (!listening) return;
            rays.addAll(e.getAffectedBlocks());
            rays.addAll(e.getAffectedEntities());
            on = false;
        });
        NeoForge.EVENT_BUS.addListener((ExplosionKnockbackEvent e) -> {
            if (said == null) return;
            Explosion x = e.getExplosion();
            float share = Explosion.getSeenPercent(x.center(), e.getAffectedEntity());
            if (share > 0 && share < 1) partly++;
            said.add(List.of(e.getAffectedEntity().getId(), e.getKnockbackVelocity(), x.damageCalculator.getEntityDamageAmount(x, e.getAffectedEntity())));
            meddle(e.getAffectedEntity(), x.center(), 5);
        });
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (said == null) return;
            said.add(List.of(e.getEntity().getId(), e.getAmount()));
            // between the look for its harm and the one for its push
            meddle(e.getEntity(), e.getSource().getSourcePosition() == null ? e.getEntity().position() : e.getSource().getSourcePosition(), 2);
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
        Own.after(test, () -> level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true, level.getServer()));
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
            told.forEach(s -> System.out.println("LAB 500 tnt, " + s));
            test.assertTrue(told.size() == 2 && BLASTS.waiting(level) == 0 && dug[1] > dug[0] / 5, "the heap dug " + dug[1] + ", the game's " + dug[0]);
            test.succeed();
        });
    }

    /**
     * A street of powder that hangs in the air stays where a blast has not reached it: beside TNT that went off with the charge, under a fire the blast laid and the game put
     * out, under one that a command puts out. Each once let one block fall by the game's rule, and that one all the others.
     */
    @GameTest(template = "pad", batch = "hung", timeoutTicks = 1200)
    public static void aStreetOfPowderOutlastsWhatWentBesideIt(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        var fires = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean burned = fires.get();
        fires.set(true, level.getServer());
        Own.after(test, () -> fires.set(burned, level.getServer()));
        String[] what = {"beside TNT of the heap", "under fire of the blast", "under fire put out", "beside fire of the blast on stone"};
        BlockPos[] at = new BlockPos[4];
        for (int k = 0; k < 4; k++) {
            at[k] = floor(test, 70 + k, 44, Blocks.STONE).offset(0, 10, 0);
            for (int x = 0; x < 40; x++) for (int z = 0; z < 3; z++) level.setBlock(at[k].offset(x, 0, z), Blocks.BLACK_CONCRETE_POWDER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            // the game lets it fall as it is laid
            level.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(at[k]).inflatedBy(60));
        }
        // its first blocks lie on stone: fire comes there once the powder on it is gone
        fill(level, at[3].offset(0, -1, 0), at[3].offset(9, -1, 2), Blocks.OBSIDIAN);
        test.runAfterDelay(5, () -> {
            on = true;
            level.explode(null, at[3].getX() + 7.5, at[3].getY() + 1.5, at[3].getZ() + 1.5, 3, true, Level.ExplosionInteraction.TNT);
            for (int x = 1; x < 4; x++) level.setBlock(at[0].offset(-x, 0, 1), Blocks.TNT.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            tnt(level, at[0].getX() - 3.5, at[0].getY(), at[0].getZ() + .5, 1);
            level.explode(null, at[1].getX() + 1.5, at[1].getY() + 2.5, at[1].getZ() + 1.5, 3, true, Level.ExplosionInteraction.TNT);
            for (int x = 0; x < 40; x += 4) level.setBlock(at[2].offset(x, 1, 1), Blocks.FIRE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            ua.zentix.fire.Fires.out(level.getServer());
        });
        test.runAfterDelay(700, () -> {
            StringBuilder lost = new StringBuilder();
            for (int k = 0; k < 4; k++) {
                int n = 0;
                for (int x = 20; x < 40; x++) for (int z = 0; z < 3; z++) if (level.getBlockState(at[k].offset(x, 0, z)).is(Blocks.BLACK_CONCRETE_POWDER)) n++;
                System.out.println("LAB hung powder, " + what[k] + ": " + n + " of 60 far blocks hang");
                if (n != 60) lost.append(what[k]).append(": ").append(n).append(" of 60; ");
            }
            test.assertTrue(lost.isEmpty(), "powder far from the blast came down " + lost);
            test.assertTrue(level.getBlockState(at[0].offset(-1, 0, 1)).isAir() && !level.getBlockState(at[1].offset(1, 0, 1)).is(Blocks.BLACK_CONCRETE_POWDER) && level.getBlockState(at[2].above()).isAir(), "a charge did not go off, or a fire burns on");
            test.succeed();
        });
    }

    /**
     * One blast lights very many TNT: those side by side are one entity that counts for them all, none is lost, and it goes off within the game's own fuse. A few
     * hundred are lit each by itself, as ever.
     */
    @GameTest(template = "pad", batch = "mass", timeoutTicks = 600)
    public static void thousandsLitAtOnceAreCounted(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        int[][] sizes = {{14, 6}, {10, 3}};
        List<Detonation.Answer> told = new ArrayList<>();
        test.runAfterDelay(5, () -> {
            on = true;
            for (int k = 0; k < 2; k++) {
                BlockPos o = floor(test, 80 + k, 20, Blocks.OBSIDIAN);
                fill(level, o, o.offset(sizes[k][0] - 1, sizes[k][1] - 1, sizes[k][0] - 1), Blocks.TNT);
            }
        });
        test.startSequence().thenIdle(10).thenExecute(() -> {
            for (int k = 0; k < 2; k++) Detonation.of(Vec3.atBottomCenterOf(place(80 + k).offset(sizes[k][0] / 2, sizes[k][1] + 1, sizes[k][0] / 2)), 3000, cause()).go(level, told::add);
        }).thenWaitUntil(() -> test.assertTrue(told.size() == 2, "the charges have not gone off")).thenExecute(() -> {
            for (int k = 0; k < 2; k++) {
                int all = sizes[k][0] * sizes[k][0] * sizes[k][1];
                BlockPos o = place(80 + k), end = o.offset(sizes[k][0], sizes[k][1], sizes[k][0]);
                int stand = count(level, o, end, Blocks.TNT), sum = 0;
                List<PrimedTnt> lit = level.getEntitiesOfClass(PrimedTnt.class, new AABB(Vec3.atLowerCornerOf(o), Vec3.atLowerCornerOf(end)).inflate(20));
                for (PrimedTnt t : lit) {
                    sum += Charges.of(t);
                    test.assertTrue(t.getFuse() >= 5 && t.getFuse() < 30, "a fuse of " + t.getFuse());
                }
                System.out.println("LAB mass: of " + all + " TNT " + stand + " stand, " + lit.size() + " lit that count for " + sum);
                test.assertTrue(sum + stand == all && sum > all / 2, "of " + all + " TNT " + stand + " stand and " + sum + " are lit");
                test.assertTrue(k == 0 ? lit.size() < sum / 4 : lit.size() == sum, lit.size() + " entities for " + sum);
                lit.forEach(Entity::discard);
            }
        }).thenSucceed();
    }

    /** Very many due in one tick go off by several, a few hundred each by itself; the kilograms are those of all. */
    @GameTest(template = "pad", batch = "mass_due", timeoutTicks = 6000)
    public static void thousandsDueInOneTickGoOffTogether(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        int[] wide = {14, 7};
        int[] cast = new int[2];
        BlockPos[] at = {floor(test, 84, 20, Blocks.OBSIDIAN), floor(test, 85, 20, Blocks.OBSIDIAN)};
        var after = test.startSequence();
        for (int k = 0; k < 2; k++) {
            int which = k, all = wide[k] * wide[k] * 6;
            after = after.thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(at[which]), "the place is loading")).thenIdle(5).thenExecute(() -> {
                on = true;
                pulses.clear();
                cast[which] = Rays.cast;
                for (int i = 0; i < all; i++) tnt(level, at[which].getX() + i % wide[which] + .5, at[which].getY() + i / wide[which] / wide[which], at[which].getZ() + i / wide[which] % wide[which] + .5, 2);
            }).thenWaitUntil(() -> {
                // strong charges are counted beside the tick, and ticks here do not wait
                BLASTS.await(level);
                double kg = 0;
                for (Lit l : List.copyOf(pulses)) if (l.pulse.at().distanceTo(Vec3.atCenterOf(at[which])) < 200) kg += l.pulse.joules() / 4.6e5;
                test.assertTrue(Math.abs(kg - all * 19.2) < .02 * all * 19.2, "of " + all * 19.2 + " kg " + kg + " have gone off");
            }).thenExecute(() -> {
                int n = Rays.cast - cast[which];
                System.out.println("LAB mass: " + all + " TNT due in one tick, " + n + " explosions");
                test.assertTrue(which == 0 ? n < all / 3 : n == all, all + " TNT went off by " + n);
            });
        }
        after.thenSucceed();
    }

    /** Two volleys of a few hundred in ticks one after another are not one of many: each TNT goes off by itself, in its own tick. */
    @GameTest(template = "pad", batch = "mass_volleys", timeoutTicks = 600)
    public static void volleysOfNeighbouringTicksStayApart(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = floor(test, 86, 20, Blocks.OBSIDIAN);
        int[] cast = new int[1];
        when(test, o, () -> {
            on = true;
            cast[0] = Rays.cast;
            // the later ones have their turn first
            for (int k = 1; k >= 0; k--) for (int i = 0; i < 300; i++) tnt(level, o.getX() + i % 10 + .5, o.getY() + i / 100, o.getZ() + i / 10 % 10 + .5, 2 + k);
        });
        test.runAfterDelay(100, () -> test.startSequence().thenWaitUntil(() -> test.assertTrue(cast[0] > 0 && Rays.cast - cast[0] >= 600, "explosions: " + (Rays.cast - cast[0]))).thenSucceed());
    }

    /** TNT that counts for five is to others what five in one place are: the same push to the last digits, the same heat, and so kilograms. */
    @GameTest(template = "pad", batch = "mass_counted", timeoutTicks = 200)
    public static void aCountedChargeIsAsManyInOnePlace(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Vec3[] pushed = new Vec3[2];
        double[] heat = new double[2];
        PrimedTnt[] body = new PrimedTnt[2];
        BlockPos[] at = {floor(test, 82, 12, Blocks.OBSIDIAN), floor(test, 83, 12, Blocks.OBSIDIAN)};
        when(test, at[1], () -> {
            on = true;
            pulses.clear();
            for (int k = 0; k < 2; k++) {
                // it ticks before those that push it
                body[k] = tnt(level, at[k].getX() + 4.5, at[k].getY(), at[k].getZ() + .5, 100);
                for (int i = 0; i < (k == 0 ? 5 : 1); i++) {
                    PrimedTnt t = tnt(level, at[k].getX() + .5, at[k].getY(), at[k].getZ() + .5, 1);
                    if (k == 1) t.getPersistentData().putInt("zentix_charges", 5);
                }
            }
        });
        test.startSequence().thenWaitUntil(() -> {
            // both in the tick they are pushed in: the next one slows them
            for (int k = 0; k < 2; k++) if (pushed[k] == null && body[k] != null && body[k].getDeltaMovement().x > .1) pushed[k] = body[k].getDeltaMovement();
            for (int k = 0; k < 2; k++) {
                heat[k] = 0;
                for (Lit l : List.copyOf(pulses)) if (l.pulse.at().distanceTo(Vec3.atBottomCenterOf(at[k])) < 5) heat[k] += l.pulse.joules();
                test.assertTrue(pushed[k] != null && heat[k] > 0, "not yet");
            }
            test.assertTrue(Math.abs(heat[0] - heat[1]) < .01 * heat[1], "heat " + heat[0] + " and " + heat[1]);
        }).thenExecute(() -> {
            System.out.println("LAB counted: five push " + pushed[0] + ", one for five " + pushed[1]);
            test.assertTrue(pushed[0].distanceTo(pushed[1]) < 1e-4, "five push " + pushed[0] + ", one for five " + pushed[1]);
            for (PrimedTnt b : body) b.discard();
        }).thenSucceed();
    }

    /** 506 TNT in one tick, side by side and three blocks apart: what the tick costs; it is only printed, a time holds for one machine. */
    @GameTest(template = "pad", batch = "many", timeoutTicks = 1200)
    public static void manyTntInOneTick(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        int rounds = 2, every = 100;
        String[] names = {"game's, side by side", "ours, side by side", "ours, three apart"};
        for (int k = 0; k < names.length * rounds; k++) {
            int kind = k % names.length, step = kind == 2 ? 3 : 1, at = 50 + kind, begin = 1 + k * every, round = k / names.length;
            BlockPos o = place(at);
            test.runAfterDelay(begin, () -> {
                on = kind > 0;
                floor(test, at, 40, Blocks.DIRT);
            });
            test.runAfterDelay(begin + 30, () -> {
                for (int x = 0; x < 22; x++) for (int z = 0; z < 23; z++) tnt(level, o.getX() + (x - 11) * step + .5, o.getY(), o.getZ() + (z - 11) * step + .5, 5);
            });
            test.runAfterDelay(begin + 45, () -> {
                long most = 0;
                for (int i = 1; i < 14; i++) most = Math.max(most, level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - i) % 100]);
                System.out.printf(java.util.Locale.ROOT, "LAB many tnt, %s, round %d: %.0f ms the worst tick%n", names[kind], round, most / 1e6);
            });
            test.runAfterDelay(begin + 60, () -> BLASTS.await(level));
        }
        test.runAfterDelay(names.length * rounds * every + 5, test::succeed);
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

    /** Every so many times something that a hurt body might do: a block comes or goes on the way to the charge, the body itself is moved, or it goes off too. */
    private static void meddle(Entity body, Vec3 at, int every) {
        if (turns == 0 || ++turn % every != 0) return;
        if (turn / every % 7 == 6) {
            if (nested) return;
            nested = true;
            // ours if the outer one is
            on = listening;
            new Explosion(body.level(), null, body.getX() + .7, body.getY() + .4, body.getZ(), 2, false, Explosion.BlockInteraction.KEEP).explode();
            nested = false;
            inside++;
            return;
        }
        if (turn / every % 4 == 3) {
            body.setPos(body.position().add(.3, .2, -.4));
            return;
        }
        BlockPos p = BlockPos.containing(body.getBoundingBox().getCenter().lerp(at, .2 + .15 * (turn % 4)));
        was.putIfAbsent(p, body.level().getBlockState(p));
        body.level().setBlock(p, (body.level().getBlockState(p).isAir() ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** The same explosion as the game has it and as ours: all that its bodies get, to the last bit, and the dice after it. */
    private static void bodiesGetTheSame(GameTestHelper test, String name, List<Entity> bodies, Explosion.BlockInteraction blocks, @Nullable Entity by, Vec3 at, float power, int seed) {
        ServerLevel level = test.getLevel();
        List<Vec3> stood = bodies.stream().map(Entity::position).toList();
        List<List<Object>> both = new ArrayList<>();
        for (boolean ours : new boolean[]{false, true}) {
            // in the order they are met: that of coming into a section
            for (Entity b : bodies) b.setPos(at.x, at.y + 100, at.z);
            for (int i = 0; i < bodies.size(); i++) {
                Entity b = bodies.get(i);
                b.setPos(stood.get(i));
                b.setDeltaMovement(Vec3.ZERO);
                b.invulnerableTime = 0;
                if (b instanceof LivingEntity l) l.setHealth(l.getMaxHealth());
            }
            level.random.setSeed(seed);
            on = listening = ours;
            turn = seed;
            long drawn = Sight.drawn;
            said = new ArrayList<>();
            new Explosion(level, by, at.x, at.y, at.z, power, false, blocks).explode();
            said.add(level.random.nextLong());
            both.add(said);
            said = null;
            on = listening = false;
            test.assertTrue(ours || Sight.drawn == drawn, name + ": an explosion of the game's own was looked after by us");
            was.forEach((p, s) -> level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            was.clear();
        }
        for (int i = 0; i < bodies.size(); i++) bodies.get(i).setPos(stood.get(i));
        List<Object> a = both.get(0), b = both.get(1);
        for (int i = 0; i < Math.max(a.size(), b.size()); i++)
            test.assertTrue(i < a.size() && i < b.size() && a.get(i).equals(b.get(i)), name + ", line " + i + ": the game " + (i < a.size() ? a.get(i) : "ends") + ", ours " + (i < b.size() ? b.get(i) : "ends"));
    }

    /** A look that breaks off, even as it begins, does not leave its lines to those that come after it. */
    @GameTest(template = "pad", batch = "bodies")
    public static void aLookThatFailsIsForgotten(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Entity body = new PrimedTnt(EntityType.TNT, level);
        Vec3 at = Vec3.atCenterOf(test.absolutePos(BlockPos.ZERO).above(3));
        body.setPos(at.add(3, 0, 0));
        Operation<Float> count = args -> Explosion.getSeenPercent((Vec3) args[0], (Entity) args[1]);
        try {
            Sight.of(level, at, 4).share(null, body, count);
            test.fail("a look from nowhere did not fail");
        } catch (NullPointerException expected) {
            // what is asked is what it leaves behind
        }
        long drawn = Sight.drawn;
        Sight.of(level, at, 4).share(at, body, count);
        test.assertTrue(Sight.drawn > drawn, "after a look that failed no line is ours");
        test.succeed();
    }

    /**
     * Harm, push, their order and the dice are the game's to the last bit for every kind of body, though a look of ours asks the world once for a block: among whole
     * and thin blocks, those that stand only for some, in the open, at both ends of the world, and when a hurt body changes blocks moves or goes off itself in the middle of it.
     */
    @GameTest(template = "pad", batch = "bodies", timeoutTicks = 400)
    public static void bodiesGetWhatTheGameGives(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = floor(test, 42, 24, Blocks.STONE);
        BlockState[] thin = {Blocks.STONE_SLAB.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState(), Blocks.IRON_BARS.defaultBlockState(), Blocks.SCAFFOLDING.defaultBlockState(),
                Blocks.POWDER_SNOW.defaultBlockState(), Blocks.LAVA.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.SHULKER_BOX.defaultBlockState(), Blocks.BAMBOO.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(),
                Blocks.COBBLESTONE_WALL.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState(), Blocks.TORCH.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState()};
        RandomSource dice = RandomSource.create(11);
        // the open floor, then heaps: thin, thick, at both ends of the world
        int[] middles = {o.getY() + 3, o.getY() + 60, o.getY() + 100, level.getMinBuildHeight() + 2, level.getMaxBuildHeight() - 3};
        for (int m = 1; m < middles.length; m++) for (BlockPos p : BlockPos.betweenClosed(o.getX() - 9, middles[m] - 7, o.getZ() - 9, o.getX() + 9, middles[m] + 7, o.getZ() + 9))
            if (level.isInWorldBounds(p) && dice.nextInt(m == 2 ? 2 : 5) == 0) level.setBlock(p, thin[dice.nextInt(thin.length)], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        // what is higher than its place, let into the floor bodies stand on
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-12, -1, -12), o.offset(12, -1, 12))) if (dice.nextInt(4) == 0)
            level.setBlock(p, (dice.nextBoolean() ? Blocks.OAK_FENCE : Blocks.COBBLESTONE_WALL).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        List<Entity> bodies = new ArrayList<>();
        for (int i = 0; i < 30; i++) bodies.add(new PrimedTnt(EntityType.TNT, level));
        for (EntityType<?> t : List.of(EntityType.SHEEP, EntityType.STRIDER, EntityType.GHAST, EntityType.ZOMBIE, EntityType.SLIME, EntityType.ARMOR_STAND, EntityType.ARROW, EntityType.BOAT, EntityType.FALLING_BLOCK)) bodies.add(t.create(level));
        ItemEntity item = new ItemEntity(level, 0, 0, 0, new ItemStack(Items.STICK));
        bodies.add(item);
        for (Entity b : bodies) {
            b.setNoGravity(true);
            if (b instanceof Mob m) m.setNoAi(true);
            if (b instanceof LivingEntity l) l.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
            // they live on for the second of the two
            if (!(b instanceof Mob)) b.setInvulnerable(true);
            // it walks on powder snow
            if (b.getType() == EntityType.ZOMBIE) ((LivingEntity) b).setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            // it falls through none
            if (b.getType() == EntityType.ARROW) b.fallDistance = 3;
            b.setPos(Vec3.atCenterOf(o));
            level.addFreshEntity(b);
        }
        when(test, o, () -> {
            float[] powers = {1, 3, 4, 4, 6, 10};
            Entity source = new Creeper(EntityType.CREEPER, level);
            partly = inside = 0;
            long drawn = Sight.drawn;
            // what fell out of the heaps
            level.getEntities((Entity) null, AABB.ofSize(Vec3.atCenterOf(o), 60, 1000, 60), e -> !bodies.contains(e)).forEach(Entity::discard);
            for (int k = 0; k < 500; k++) {
                float power = powers[k % powers.length];
                int m = middles[k % middles.length];
                Vec3 at = new Vec3(o.getX() + dice.nextGaussian() * 3, k % middles.length == 0 ? o.getY() + .06125 : m + dice.nextGaussian() * 2, o.getZ() + dice.nextGaussian() * 3);
                for (Entity b : bodies) b.setPos(at.x + dice.nextGaussian() * power, k % middles.length == 0 && dice.nextBoolean() ? o.getY() : at.y + dice.nextGaussian() * power * .7, at.z + dice.nextGaussian() * power);
                // one inside the charge, one with a corner of its box right on it
                if (k % 7 == 0) bodies.get(0).setPos(at.x, at.y - .01, at.z);
                if (k % 7 == 1) bodies.get(1).setPos(at.x + bodies.get(1).getBbWidth() / 2, at.y, at.z + bodies.get(1).getBbWidth() / 2);
                turns = k % 3;
                bodiesGetTheSame(test, "case " + k + ", power " + power, bodies, k % 2 == 0 ? Explosion.BlockInteraction.DESTROY : Explosion.BlockInteraction.KEEP, k % 4 == 0 ? source : null, at, power, k);
            }
            turns = 0;
            bodies.forEach(Entity::discard);
            System.out.println("LAB bodies: " + partly + " seen in part, " + inside + " explosions inside another, " + (Sight.drawn - drawn) + " lines");
            test.assertTrue(inside > 100 && partly > 1000 && Sight.drawn - drawn > 50_000, "too little was seen: " + partly + " in part, " + inside + " inside another, " + (Sight.drawn - drawn) + " lines");
            test.succeed();
        });
    }

    /** A craft hides whoever is behind it, on it or in it as it does in the game with Sable. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "bodies_craft", timeoutTicks = 600)
    public static void craftHidesAsInTheGame(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        if (Own.noCraft(test)) return;
        BlockPos o = floor(test, 43, 16, Blocks.OBSIDIAN), c = o.offset(2, 1, -2);
        List<Entity> bodies = new ArrayList<>();
        when(test, o, () -> {
            for (int i = 0; i < 8; i++) {
                bodies.add(new PrimedTnt(EntityType.TNT, level));
                bodies.get(i).setNoGravity(true);
                ((PrimedTnt) bodies.get(i)).setFuse(10_000);
                bodies.get(i).setPos(Vec3.atCenterOf(o.above(12)));
                level.addFreshEntity(bodies.get(i));
            }
            fill(level, c, c.offset(4, 4, 4), Blocks.OAK_PLANKS);
            fill(level, c.offset(1, 1, 1), c.offset(3, 3, 3), Blocks.AIR);
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level),
                    "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 4, c.getY() + 4, c.getZ() + 4));
        });
        test.startSequence().thenWaitUntil(() -> test.assertTrue(!bodies.isEmpty() && !Craft.near(level, Vec3.atCenterOf(c.offset(2, 2, 2)), 1).isEmpty(), "no craft yet")).thenExecute(() -> {
            RandomSource dice = RandomSource.create(5);
            int hidden = 0;
            long drawn = Sight.drawn;
            for (int k = 0; k < 200; k++) {
                // on both sides of it, inside, and now and then far enough from it for lines of ours
                Vec3 at = new Vec3(o.getX() + (k % 5 == 0 ? -6 : 0) + dice.nextGaussian(), o.getY() + 1 + 3 * dice.nextDouble(), o.getZ() + dice.nextGaussian());
                for (Entity b : bodies) b.setPos(at.x + (k % 5 == 0 ? -4 : 9) * dice.nextDouble(), o.getY() + 5 * dice.nextDouble(), at.z + 2 * dice.nextGaussian());
                for (Entity b : bodies) if (at.distanceTo(b.position()) < 8 && Explosion.getSeenPercent(at, b) < 1) hidden++;
                bodiesGetTheSame(test, "case " + k, bodies, Explosion.BlockInteraction.KEEP, null, at, 4, k);
            }
            System.out.println("LAB craft hides: " + hidden + " hidden, " + (Sight.drawn - drawn) + " lines of ours");
            test.assertTrue(hidden > 200, "the craft hides few: " + hidden);
            test.assertTrue(Sight.drawn > drawn, "with Sable no line is ours");
            bodies.forEach(Entity::discard);
        }).thenSucceed();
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
            WorkBudget.background("blast", () -> 0).join();     // the queue before it is through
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
    @GameTest(template = "pad", batch = "drops", timeoutTicks = 60000)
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
        run.thenIdle(40).thenWaitUntil(() -> test.assertTrue(!BLASTS.bursts(level).busy() && !Destruction.falls(level, at[0], 40) && !Destruction.falls(level, at[1], 40), "it still falls")).thenExecute(() -> {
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
    @GameTest(template = "pad", batch = "strong", timeoutTicks = 60000)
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
            test.assertTrue(dug > 30 && !sheep.isAlive() && !BLASTS.bursts(level).busy(), "dug " + dug + ", the sheep has " + sheep.getHealth());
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
    @GameTest(template = "pad", batch = "hundred", timeoutTicks = 60000)
    public static void hundredChargesInOneTick(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 19, 44, Blocks.STONE);
        for (int x = -40; x <= 32; x += 12) for (int z = -40; z <= 32; z += 12) {
            fill(level, o.offset(x, 0, z), o.offset(x + 8, 5, z + 8), Blocks.BRICKS);
            fill(level, o.offset(x + 1, 0, z + 1), o.offset(x + 7, 4, z + 7), Blocks.AIR);
        }
        // by the engine a hundred of 50 kg in a town of brick are minutes of work (January 2027): what so many cost there is asked by hundredBurstsInAVillage, here the tick alone
        int many = Bursts.on ? 10 : 100;
        int[] went = new int[1];
        long[] worst = new long[1];
        for (int t = 6; t < 400; t++) test.runAfterDelay(t, () -> worst[0] = Math.max(worst[0], level.getServer().getTickTimesNanos()[(level.getServer().getTickCount() - 1) % 100]));
        test.runAfterDelay(5, () -> {
            BLASTS.longest = 0;
            for (int k = 0; k < many; k++) Detonation.of(Vec3.atBottomCenterOf(o.offset(k % 10 * 8 - 36, 0, k / 10 * 8 - 36)), 50, cause()).go(level, a -> went[0]++);
        });
        test.succeedWhen(() -> {
            // whoever comes next is not to wait for these
            test.assertTrue(went[0] == many && BLASTS.waiting(level) == 0 && !BLASTS.bursts(level).busy(), "went off: " + went[0]);
            System.out.printf("LAB hundred: longest turn %.1f ms, worst tick %.0f ms%n", BLASTS.longest / 1e6, worst[0] / 1e6);
        });
    }

    /** Far glass goes, and with it the bars that only it held. The house whose wall it was is not judged by it: its wide roof stands on its corners as it did. */
    @GameTest(template = "pad", batch = "glass_bars", timeoutTicks = 60000)
    public static void barsFallWithFarGlassAndTheHouseStands(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = floor(test, 61, 60, Blocks.STONE);
        BlockPos h = o.offset(0, 0, 52);
        fill(level, h.offset(-8, 0, -8), h.offset(8, 4, 8), Blocks.GLASS);
        fill(level, h.offset(-7, 0, -7), h.offset(7, 4, 7), Blocks.AIR);
        for (int x : new int[]{-8, 8}) for (int z : new int[]{-8, 8}) fill(level, h.offset(x, 0, z), h.offset(x, 4, z), Blocks.STONE_BRICKS);
        fill(level, h.offset(-8, 5, -8), h.offset(8, 5, 8), Blocks.STONE_BRICKS);
        fill(level, h.offset(-3, 2, -9), h.offset(3, 2, -9), Blocks.IRON_BARS);
        long[] when = new long[1];
        test.runAfterDelay(5, () -> Detonation.of(Vec3.atBottomCenterOf(o), 100, cause()).go(level, a -> when[0] = level.getGameTime()));
        int[] waited = new int[1];
        test.succeedWhen(() -> {
            test.assertTrue(when[0] > 0 && !BLASTS.bursts(level).busy() && waited[0]++ > 400 && !Destruction.falls(level, h, 60), "still going");
            int glass = count(level, h.offset(-8, 0, -8), h.offset(8, 4, 8), Blocks.GLASS), bars = count(level, h.offset(-3, 2, -9), h.offset(3, 2, -9), Blocks.IRON_BARS), roof = count(level, h.offset(-8, 5, -8), h.offset(8, 5, 8), Blocks.STONE_BRICKS);
            System.out.println("LAB bars: " + glass + " glass, " + bars + " bars, " + roof + " of 289 of the roof left");
            // by the new law it does not bear itself over sixteen blocks once the glass has gone
            test.assertTrue(glass < 280 && bars == 0 && (Bursts.on || roof == 289), glass + " glass, " + bars + " bars, " + roof + " of 289 of the roof left");
        });
    }

    /** Windows far beyond the broken walls: those on the street go, nearest first, not all of them, and not the tank inside a house or the glass of a claim. */
    @GameTest(template = "pad", batch = "glass", timeoutTicks = 40000)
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
        // a wide roof on two rows of glass, each in a chunk of its own, too far apart for one to see the other
        int border = o.getX() + 24 >> 4 << 4;
        BlockPos hall = new BlockPos(border - 4, o.getY(), o.getZ() + 44);
        for (int x : new int[]{0, 14}) fill(level, hall.offset(x, 0, 0), hall.offset(x + 2, 3, 0), Blocks.GLASS);
        fill(level, hall.offset(0, 4, 0), hall.offset(16, 4, 2), Blocks.BRICKS);
        // lamps on posts with chains between them, and a pair on an arm with a chain under it: no link touches a post or the arm, not even over an edge
        BlockPos lamps = green.offset(0, 6, 8);
        int[][] lamp = {{-8, -6}, {-1, 1}, {6, 7}}, chain = {{-5, 0, -2, 0}, {2, 0, 5, 0}, {6, -4, 6, -1}};
        for (int[] at : lamp) fill(level, lamps.offset(at[0], 0, 0), lamps.offset(at[1], 0, 0), Blocks.SEA_LANTERN);
        for (int k = -7; k <= 0; k += 7) fill(level, lamps.offset(k, -6, 0), lamps.offset(k, -1, 0), Blocks.STONE_BRICKS);
        fill(level, lamps.offset(10, -6, 0), lamps.offset(10, 0, 0), Blocks.STONE_BRICKS);
        fill(level, lamps.offset(8, 0, 0), lamps.offset(9, 0, 0), Blocks.STONE_BRICKS);
        for (int[] at : chain) fill(level, lamps.offset(at[0], at[1], 0), lamps.offset(at[2], at[3], 0), Blocks.CHAIN);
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
            test.assertTrue(when[0] > 0 && !BLASTS.bursts(level).busy() && waited[0]++ > 200, "still going");
            StringBuilder told = new StringBuilder();
            int[] left = new int[far.length];
            for (int i = 0; i < far.length; i++) {
                BlockPos h = o.offset(far[i], 0, 0);
                left[i] = count(level, h.offset(-3, 1, -2), h.offset(3, 3, 2), Blocks.GLASS);
                told.append(far[i]).append(": ").append(left[i]).append(" of 30; ");
                // by the new law the wave comes in through the broken window and has its say there
                test.assertTrue(Bursts.on || Math.abs(far[i]) < 40 || level.getBlockState(h).is(Blocks.GLASS), "glass inside a house went at " + far[i]);
            }
            int roof = count(level, green.offset(-4, 4, -4), green.offset(4, 4, 4), Blocks.STONE_BRICKS), glass = count(level, green.offset(-4, 0, -4), green.offset(4, 3, 4), Blocks.GLASS);
            told.append("greenhouse: ").append(glass).append(" glass, ").append(roof).append(" of 81 of the roof up; ");
            int floors = count(level, tower.offset(-3, 3, -3), tower.offset(3, 3, 3), Blocks.STONE_BRICKS) + count(level, tower.offset(-3, 7, -3), tower.offset(3, 7, 3), Blocks.STONE_BRICKS);
            told.append("tower: ").append(floors).append(" of 98 of its floors up; ");
            int[] lit = new int[3];
            for (int k = 0; k < 3; k++) lit[k] = count(level, lamps.offset(lamp[k][0], 0, 0), lamps.offset(lamp[k][1], 0, 0), Blocks.SEA_LANTERN);
            int links = 0;
            for (int k = 0; k < 3; k++) if (lit[k] == 0 && (k == 2 || lit[k + 1] == 0)) links += count(level, lamps.offset(chain[k][0], chain[k][1], 0), lamps.offset(chain[k][2], chain[k][3], 0), Blocks.CHAIN);
            int over = count(level, hall.offset(0, 4, 0), hall.offset(16, 4, 2), Blocks.BRICKS), under = count(level, hall, hall.offset(16, 3, 2), Blocks.GLASS);
            told.append("hall: ").append(under).append(" glass, ").append(over).append(" of 51 of its roof up; ");
            told.append("lamps left: ").append(java.util.Arrays.toString(lit)).append(", ").append(links).append(" links hang; ");
            claim = null;
            System.out.println("LAB glass, 100 kg: " + told);
            test.assertTrue(under == 0 && over == 0, "the hall's roof hangs without its glass: " + told);
            test.assertTrue(links == 0 && lit[2] == 0 && lit[0] + lit[1] == 0, "chains hang without their lamps, or no lamp went: " + told);
            // a block or two of the rubble may have come to lie where a floor was
            test.assertTrue(glass < 60 && roof <= 2 && floors <= 2, "a roof hangs without its glass: " + told);
            test.assertTrue(left[2] == 30, "claimed glass went: " + told);
            test.assertTrue(left[3] < 10 && left[4] < 30, "windows stand: " + told);
        });
    }

    /** A charge of 96 t breaks the windows of a town 700 m away, when its wave gets there, with land not in memory between: no distance of ours ends it before the law does. */
    @GameTest(template = "pad", batch = "glass_town", timeoutTicks = 4000)
    public static void windowsGoAsFarAsTheLawOfGlassSays(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        on = false;
        BlockPos o = place(90), h = o.offset(0, 0, 700);
        for (int x = h.getX() - 24 >> 4; x <= h.getX() + 24 >> 4; x++) for (int z = h.getZ() - 24 >> 4; z <= h.getZ() + 24 >> 4; z++) level.setChunkForced(x, z, true);
        for (int x = o.getX() - 80 >> 4; x <= o.getX() + 80 >> 4; x++) for (int z = o.getZ() - 80 >> 4; z <= o.getZ() + 80 >> 4; z++) level.setChunkForced(x, z, true);
        fill(level, h.offset(-3, -1, -4), h.offset(3, 5, 4), Blocks.STONE_BRICKS);
        fill(level, h.offset(-2, 0, -3), h.offset(2, 4, 3), Blocks.AIR);
        fill(level, h.offset(-2, 1, -4), h.offset(2, 3, -4), Blocks.GLASS);
        level.setBlock(h, Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
        BlockPos between = o.offset(0, 0, 350);
        long[] when = {-1}, went = {-1};
        test.runAfterDelay(5, () -> Detonation.of(Vec3.atCenterOf(o), 96_000, cause()).go(level, a -> when[0] = level.getGameTime()));
        test.onEachTick(() -> {
            if (when[0] >= 0 && went[0] < 0 && count(level, h.offset(-2, 1, -4), h.offset(2, 3, -4), Blocks.GLASS) < 15) went[0] = level.getGameTime() - when[0];
        });
        test.succeedWhen(() -> {
            test.assertTrue(when[0] >= 0 && level.getGameTime() > when[0] + 200, "still going");
            int left = count(level, h.offset(-2, 1, -4), h.offset(2, 3, -4), Blocks.GLASS);
            System.out.println("LAB glass, 96 t at 700 m: " + left + " of 15 panes left, the first went after " + went[0] + " ticks");
            test.assertTrue(level.getChunkSource().getChunkNow(between.getX() >> 4, between.getZ() >> 4) == null, "the land between is in memory");
            test.assertTrue(left == 0, left + " of 15 panes stand");
            test.assertTrue(went[0] >= 38 && went[0] <= 50, "the glass went " + went[0] + " ticks after the charge, the wave comes after 41");
            test.assertTrue(level.getBlockState(h).is(Blocks.GLASS), "glass inside a house went");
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
    @GameTest(template = "pad", batch = "panes", timeoutTicks = 60000)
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
            test.assertTrue(!BLASTS.bursts(level).busy() && waited[0]++ > 600, "still going");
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
        go[0] = () -> Detonation.of(Vec3.atBottomCenterOf(o), Bursts.on ? 14 : 9, cause()).go(level, x -> {}, () -> {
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
        if (Own.noCraft(test)) return;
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
