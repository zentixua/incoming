package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.MobPanic;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.nuclear.fright.Fright;
import ua.zentix.incoming.nuclear.fright.FrightGoal;
import ua.zentix.incoming.nuclear.fright.Frights;
import ua.zentix.incoming.nuclear.fright.Headway;
import ua.zentix.incoming.nuclear.fright.Shelters;
import ua.zentix.incoming.registry.ModActivities;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Villagers under a nuclear flash: they cover their eyes, hide in the nearest house, stay for the wave and come out again. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FrightGameTests {
    private FrightGameTests() {}

    /** The house: inside x 41…45, z 30…34, its door in the west wall; stone, no window. */
    private static final BlockPos IN = new BlockPos(41, 12, 30), DOOR = new BlockPos(40, 12, 32), BED = new BlockPos(45, 12, 33);

    /**
     * Five villagers outside and one in the house, a flash to the west. Outside they stand first (nobody moves before his
     * arms sink), then hide in the house behind the door; the one inside does not cover its eyes. All stay until the wave has passed and
     * {@link FrightGoal#AFTER} more, then come out; not all in one second. No golem comes though each of them would call one,
     * and home, trade and offers are what they were.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_fright_house", skyAccess = true, manualOnly = true)
    public static void villagersHideAndComeOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        List<Villager> out = new ArrayList<>();
        for (int i = 0; i < 5; i++) out.add(villager(h, new BlockPos(24 + i % 2 * 4, 12, 26 + 3 * i)));
        Villager in = villager(h, IN.offset(3, 0, 0));
        List<Villager> all = new ArrayList<>(out);
        all.add(in);
        GlobalPos home = GlobalPos.of(level.dimension(), h.absolutePos(BED));
        // one bed is one villager's home: vanilla takes it from the rest
        out.getFirst().getBrain().setMemory(MemoryModuleType.HOME, home);
        List<net.minecraft.nbt.Tag> offers = all.stream().map(FrightGameTests::offers).toList();
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        NuclearWarhead.expose(level, d, in, null);
        for (Villager v : out) {
            NuclearWarhead.expose(level, d, v, null);
            h.assertTrue(goal(v).covering(), "a villager who sees the ball does not cover its eyes");
        }
        h.assertFalse(goal(in).covering(), "a villager in the house covers its eyes");
        NuclearEvents.get(level).add(d, level);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        List<Vec3> stood = out.stream().map(Mob::position).toList();
        long t0 = level.getGameTime();
        double wave = d.arrivalTicks(out.getFirst().position().distanceTo(d.burst()));
        // game time at which the wave came to the one indoors, by the server's own mark on the body
        long[] met = {0};
        long[] left = new long[out.size()], ran = new long[out.size()], came = new long[out.size()];
        h.onEachTick(() -> {
            long t = level.getGameTime() - t0;
            for (int i = 0; i < out.size(); i++) {
                Villager v = out.get(i);
                Fright f = Fright.of(v.getUUID(), d.id());
                if (t > f.start() * 20 + 4 && t < (f.start() + f.hold()) * 20) h.assertTrue(v.position().distanceTo(stood.get(i)) < 1.5, "moved with its arms up");
                if (ran[i] == 0 && !goal(v).covering()) ran[i] = t;
                if (came[i] == 0 && goal(v).hiding()) came[i] = t;
                if (left[i] != 0 || t <= wave + 40 || goal(v).hiding()) continue;
                left[i] = t;
                // seen as it comes out: later another one may sleep in its bed
                if (i == 0) h.assertTrue(home.equals(v.getBrain().getMemory(MemoryModuleType.HOME).orElse(null)), "lost its home");
            }
            // the one who saw nothing goes on with its day until the wave shakes the house, then hides where it is
            if (met[0] == 0 && in.getData(ModAttachments.NUKE_SEEN).blasted(d.id())) {
                met[0] = t;
                h.assertTrue(goal(in).hiding() && !goal(in).cowering(), "the one indoors strolls on through the wave: " + goal(in) + " at " + h.relativePos(in.blockPosition()) + (in.isSleeping() ? ", sleeps" : ""));
            }
            if (met[0] == 0) h.assertFalse(goal(in).covering() || goal(in).hiding(), "the one indoors is frightened before the wave");
            // its day may have led it out by the door, its night into the bed (a sleeper sleeps on): it is at home and awake when the wave comes
            if (met[0] == 0 && t > wave - 5) {
                if (in.isSleeping()) in.stopSleeping();
                if (!inside(h, in)) in.moveTo(h.absoluteVec(Vec3.atBottomCenterOf(IN.offset(3, 0, 0))));
                in.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
                in.getNavigation().stop();
            }
            // later they may call one as they do every day
            if (out.stream().anyMatch(v -> goal(v).hiding())) h.assertTrue(level.getEntitiesOfClass(IronGolem.class, new AABB(h.absolutePos(new BlockPos(32, 12, 32))).inflate(40)).isEmpty(), "a golem was called");
        });
        h.startSequence()
                .thenWaitUntil(() -> {
                    for (Villager v : out) h.assertTrue(goal(v).hiding(), "not hidden, at " + h.relativePos(v.blockPosition()) + " " + goal(v));
                })
                .thenExecuteAfter(30, () -> {
                    Incoming.LOG.info("GameTest fright: ran at {}, hidden at {} ticks", java.util.Arrays.toString(ran), java.util.Arrays.toString(came));
                    h.assertTrue(level.getGameTime() - t0 < wave, "hidden only " + (level.getGameTime() - t0) + " ticks after the flash");
                    for (Villager v : out) {
                        h.assertTrue(goal(v).hiding(), "does not stay hidden, at " + h.relativePos(v.blockPosition()));
                        h.assertTrue(inside(h, v), "hides outside the house, at " + h.relativePos(v.blockPosition()));
                        h.assertTrue(v.getPose() == Pose.CROUCHING, "does not sit low");
                    }
                    h.assertTrue(out.stream().map(Mob::blockPosition).distinct().count() >= out.size() - 1, "they stand in a heap");
                })
                // the one who lives on inside may stand in it for a moment
                .thenWaitUntil(() -> h.assertFalse(h.getBlockState(DOOR).getValue(DoorBlock.OPEN), "the door stays open behind them"))
                .thenWaitUntil(() -> {
                    for (Villager v : all) h.assertFalse(goal(v).hiding(), "still hidden after " + (level.getGameTime() - t0) + " ticks");
                })
                .thenWaitUntil(() -> h.assertTrue(all.stream().noneMatch(v -> goal(v).active()), "still comes out"))
                .thenExecuteAfter(60, () -> {
                    Incoming.LOG.info("GameTest fright: wave at {}, out after {} ticks", Math.round(wave), java.util.Arrays.toString(left));
                    h.assertTrue(met[0] != 0, "the wave did not come to the one indoors");
                    for (long l : left) h.assertTrue(l >= wave + FrightGoal.AFTER - 5, "came out " + l + " ticks after the flash, the wave came at " + wave);
                    h.assertTrue(java.util.Arrays.stream(left).max().orElse(0) - java.util.Arrays.stream(left).min().orElse(0) > 40, "they come out all at once");
                    for (int i = 0; i < all.size(); i++) {
                        Villager v = all.get(i);
                        h.assertTrue(v.isAlive(), "died");
                        h.assertTrue(v.getPose() != Pose.CROUCHING, "still sits low");
                        h.assertFalse(v.getBrain().isActive(ModActivities.TAKE_COVER.get()), "its brain still hides");
                        h.assertTrue(v.getVillagerData().getProfession() == VillagerProfession.LIBRARIAN && v.getVillagerData().getLevel() == 2, "lost its trade");
                        h.assertTrue(offers(v).equals(offers.get(i)), "its offers changed");
                    }
                })
                // it lives on: someone leaves the house
                .thenWaitUntil(() -> h.assertTrue(out.stream().anyMatch(v -> !inside(h, v)), "nobody leaves the house"))
                .thenExecute(() -> clean(h, all))
                .thenSucceed();
    }

    /**
     * Four villagers, a house and a bell. One of them, no more, runs to the bell and gives it slow single strokes until the wave comes; the others hide
     * meanwhile. One in the house and one behind a wall, who did not see the ball, hide at the bell too, the first where it stands. No golem is called and no raid begins, and
     * after the wave the ringer hides with the others.
     */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "nuke_fright_bell", skyAccess = true, manualOnly = true)
    public static void oneRingsTheBellUntilTheWave(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        BlockPos bell = new BlockPos(20, 12, 32);
        h.setBlock(bell, Blocks.BELL);
        List<Villager> all = new ArrayList<>();
        // with the two below six: as many as the house takes
        for (int i = 0; i < 4; i++) all.add(villager(h, new BlockPos(24 + i % 2 * 4, 12, 26 + 3 * i)));
        Villager in = villager(h, IN.offset(3, 0, 0)), shade = villager(h, new BlockPos(30, 12, 20));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        for (Villager v : all) NuclearWarhead.expose(level, d, v, null);
        NuclearEvents.get(level).add(d, level);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        long t0 = level.getGameTime();
        double wave = d.arrivalTicks(h.absoluteVec(Vec3.atCenterOf(bell)).distanceTo(d.burst()));
        List<Long> strokes = new ArrayList<>();
        int[] was = new int[4];
        boolean[] answered = new boolean[2];
        h.onEachTick(() -> {
            h.assertTrue(all.stream().filter(v -> goal(v).tolling()).count() <= 1, "two run to one bell");
            for (int i = 0; i < 4; i++) {
                int n = goal(all.get(i)).strokes();
                if (n > was[i]) strokes.add(level.getGameTime() - t0);
                was[i] = n;
                h.assertFalse(all.get(i).getBrain().isActive(net.minecraft.world.entity.schedule.Activity.HIDE) && goal(all.get(i)).hiding(), "the bell calls one who hides out of its place");
            }
            answered[0] |= goal(in).hiding();
            answered[1] |= goal(shade).hiding();
            if (level.getGameTime() - t0 < wave + 100) {
                h.assertTrue(level.getEntitiesOfClass(IronGolem.class, new AABB(h.absolutePos(new BlockPos(32, 12, 32))).inflate(40)).isEmpty(), "a golem was called");
                h.assertTrue(level.getRaidAt(h.absolutePos(bell)) == null, "a raid began");
            }
        });
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(level.getGameTime() - t0 > wave + 5, "before the wave"))
                .thenExecute(() -> {
                    Incoming.LOG.info("GameTest fright: wave at {}, strokes at {}", Math.round(wave), strokes);
                    h.assertTrue(strokes.size() >= 3, "only " + strokes.size() + " strokes");
                    for (int i = 1; i < strokes.size(); i++) h.assertTrue(strokes.get(i) - strokes.get(i - 1) >= 30, "strokes too fast: " + strokes);
                    h.assertTrue(strokes.getLast() < wave, "rings after the wave");
                    h.assertTrue(answered[0] && answered[1], "one who did not see the flash does not answer the bell: " + goal(in) + ", " + goal(shade));
                    h.assertTrue(all.stream().filter(v -> goal(v).hiding()).count() == 3, "the others do not hide: " + all.stream().map(FrightGameTests::goal).toList());
                })
                .thenWaitUntil(() -> h.assertTrue(all.stream().allMatch(v -> goal(v).hiding()), "the ringer does not hide"))
                .thenWaitUntil(() -> h.assertTrue(all.stream().noneMatch(v -> goal(v).hiding() || v.getBrain().isActive(ModActivities.TAKE_COVER.get())), "still hides"))
                .thenExecute(() -> {
                    all.add(in);
                    all.add(shade);
                    clean(h, all);
                })
                .thenSucceed();
    }

    /** The same with {@code villagers_take_cover} off: nobody hides, all flee from the ball as other mobs do. */
    @GameTest(template = "range", timeoutTicks = 600, batch = "nuke_fright_off", skyAccess = true, manualOnly = true)
    public static void withTheSwitchOffTheyFlee(GameTestHelper h) {
        boolean was = IncomingConfig.SERVER.villagersTakeCover.get();
        IncomingConfig.SERVER.villagersTakeCover.set(false);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.villagersTakeCover.set(was));
        house(h);
        List<Villager> all = new ArrayList<>();
        for (int i = 0; i < 4; i++) all.add(villager(h, new BlockPos(24, 12, 20 + 6 * i)));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        double[] start = all.stream().mapToDouble(v -> v.position().distanceTo(d.burst())).toArray();
        for (Villager v : all) NuclearWarhead.expose(h.getLevel(), d, v, null);
        h.onEachTick(() -> {
            for (Villager v : all) h.assertFalse(goal(v).hiding(), "hides though the switch is off");
        });
        h.startSequence()
                .thenExecuteAfter(260, () -> {
                    IncomingConfig.SERVER.villagersTakeCover.set(was);
                    // a busy server's pulse comes to a villager when its fright is long over: it does not begin again
                    Frights.saw(d, all.getFirst(), h.getLevel().getGameTime());
                    h.assertFalse(goal(all.getFirst()).covering(), "covers its eyes twice for one flash");
                    for (int i = 0; i < all.size(); i++) {
                        Incoming.LOG.info("GameTest fright off: villager {} is {} farther from the ball", i, String.format(Locale.ROOT, "%.1f", all.get(i).position().distanceTo(d.burst()) - start[i]));
                        h.assertTrue(all.get(i).position().distanceTo(d.burst()) > start[i] + 2, "did not flee");
                    }
                    clean(h, all);
                })
                .thenSucceed();
    }

    /**
     * Vanilla's search for a work place leaves its own target in the villager's navigation, and a door that opens then sends the villager there: it notices
     * and goes on to its shelter.
     */
    @GameTest(template = "range", timeoutTicks = 700, batch = "nuke_fright_astray", skyAccess = true, manualOnly = true)
    public static void anotherTargetInItsNavigationDoesNotLeadItAway(GameTestHelper h) {
        house(h);
        Villager v = villager(h, new BlockPos(20, 12, 32));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        NuclearWarhead.expose(h.getLevel(), d, v, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(!goal(v).covering() && !v.getNavigation().isDone(), "does not run"))
                .thenExecuteAfter(5, () -> {
                    // as AcquirePoi does, then as a door near its way does; its set too: the navigation asks it for null if the villager has not strolled yet
                    v.getNavigation().createPath(new java.util.HashSet<>(List.of(h.absolutePos(new BlockPos(8, 12, 60)))), 1);
                    v.getNavigation().recomputePath();
                })
                .thenExecuteAfter(90, () -> h.assertTrue(goal(v).hiding() && inside(h, v), "led away to " + h.relativePos(v.blockPosition()) + " " + goal(v)))
                // the same when it has long arrived
                .thenExecute(() -> {
                    h.assertTrue(v.getNavigation().moveTo(v.getNavigation().createPath(h.absolutePos(new BlockPos(30, 12, 32)), 0), 0.6), "no way that leads out");
                })
                .thenExecuteAfter(60, () -> h.assertTrue(goal(v).hiding() && inside(h, v), "led out to " + h.relativePos(v.blockPosition()) + " " + goal(v)))
                .thenExecute(() -> clean(h, List.of(v)))
                .thenSucceed();
    }

    /**
     * A flash at night through the window: who sleeps in the house wakes, covers nothing and hides where it is, and does not run out before the wave. One whose
     * AI is off, as shops on built maps have them, is not left sitting low.
     */
    @GameTest(template = "range", timeoutTicks = 700, batch = "nuke_fright_sleeper", skyAccess = true, manualOnly = true)
    public static void aSleeperHidesInItsRoom(GameTestHelper h) {
        house(h);
        Villager v = villager(h, IN.offset(2, 0, 2)), still = villager(h, IN.offset(0, 0, 4));
        still.setNoAi(true);
        v.startSleeping(h.absolutePos(BED));
        h.assertTrue(v.isSleeping(), "does not sleep");
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        for (Villager w : List.of(v, still)) Frights.saw(d, w, h.getLevel().getGameTime());
        // whatever frightens it besides
        MobPanic.wave(d, v, h.getLevel().getGameTime());
        Frights.shaken(h.getLevel(), d, still);
        h.onEachTick(() -> h.assertTrue(inside(h, v), "ran out of its house"));
        h.startSequence()
                .thenExecuteAfter(200, () -> {
                    h.assertTrue(goal(v).hiding() && v.getPose() == Pose.CROUCHING, "does not hide: " + goal(v));
                    h.assertTrue(still.getPose() == Pose.STANDING, "one without AI is left sitting");
                    clean(h, List.of(v, still));
                })
                .thenSucceed();
    }

    /** Six fill the house and are gone (killed, unloaded) while they hide: their places are free for the next six. */
    @GameTest(template = "range", timeoutTicks = 1600, batch = "nuke_fright_again", skyAccess = true, manualOnly = true)
    public static void theLostGiveTheirPlacesBack(GameTestHelper h) {
        house(h);
        List<Villager> all = new ArrayList<>();
        Runnable flash = () -> {
            all.clear();
            for (int i = 0; i < 6; i++) all.add(villager(h, new BlockPos(24 + i % 2 * 4, 12, 26 + 3 * i)));
            Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
            for (Villager v : all) NuclearWarhead.expose(h.getLevel(), d, v, null);
        };
        Runnable hidden = () -> {
            for (Villager v : all) h.assertTrue(goal(v).hiding(), "not hidden: " + goal(v));
        };
        h.startSequence()
                .thenExecute(flash).thenWaitUntil(hidden)
                .thenExecute(() -> all.forEach(Mob::discard))
                .thenExecute(flash).thenWaitUntil(hidden)
                .thenExecute(() -> clean(h, all))
                .thenSucceed();
    }

    /** Those who are gone while a flash is on its way to them, or while they hide, are not held until the next flash. */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "nuke_fright_gone", skyAccess = true, manualOnly = true)
    public static void theGoneAreNotHeld(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        h.setBlock(new BlockPos(20, 12, 32), Blocks.BELL);
        List<Villager> all = new ArrayList<>();
        for (int i = 0; i < 4; i++) all.add(villager(h, new BlockPos(24 + i % 2 * 4, 12, 26 + 3 * i)));
        StrikeGameTests.afterTest(h, () -> all.forEach(Mob::discard));
        // somebody near: the first look asks of those whether they see the ball
        HiddenLaunchGameTests.Watcher.at(h, "fright_gone", h.absoluteVec(new Vec3(30, 13, 32)));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        Frights.first(level, d, new ArrayList<>(all));
        int[] held = {0};
        h.onEachTick(() -> held[0] = Math.max(held[0], Frights.heldForTest(level)));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(all.stream().filter(v -> goal(v).hiding()).count() >= 2, "nobody hides"))
                .thenExecute(() -> all.forEach(Mob::discard))
                .thenExecuteAfter(201, () -> {
                    Incoming.LOG.info("GameTest fright: {} held at the most, {} after they were gone", held[0], Frights.heldForTest(level));
                    h.assertTrue(held[0] >= 6, "nobody was held, the check means nothing: " + held[0]);
                    h.assertValueEqual(Frights.heldForTest(level), 0, "mobs held that are gone");
                })
                .thenSucceed();
    }

    /** Burnt again and again on the way (vanilla's panic of the hurt sends a villager elsewhere): it still finds its house, a chat it was in is over. */
    @GameTest(template = "range", timeoutTicks = 700, batch = "nuke_fright_hurt", skyAccess = true, manualOnly = true)
    public static void theHurtKeepTheirWay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        List<Villager> all = new ArrayList<>();
        for (int i = 0; i < 4; i++) all.add(villager(h, new BlockPos(14 + i % 2 * 2, 12, 28 + i / 2 * 6)));
        for (int i = 0; i < 4; i++) all.get(i).getBrain().setMemory(MemoryModuleType.INTERACTION_TARGET, all.get(i ^ 1));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        for (Villager v : all) NuclearWarhead.expose(level, d, v, null);
        h.onEachTick(() -> {
            for (Villager v : all) if (level.getGameTime() % 25 == 0 && v.isAlive()) v.hurt(level.damageSources().onFire(), 0.2f);
        });
        h.startSequence()
                .thenExecuteAfter(330, () -> {
                    for (Villager v : all) h.assertTrue(goal(v).hiding() && inside(h, v), "not hidden: " + goal(v) + ", at " + h.relativePos(v.blockPosition()));
                    clean(h, all);
                })
                .thenSucceed();
    }

    /** One outdoors behind a wall does not see the ball: it does not cover its eyes at the clients, but runs to hide with the others. */
    @GameTest(template = "range", timeoutTicks = 700, batch = "nuke_fright_shade", skyAccess = true, manualOnly = true)
    public static void whoStandsInTheShadeHidesToo(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(18, 12, 28), new BlockPos(18, 25, 36))) h.setBlock(p, Blocks.OBSIDIAN);
        Villager v = villager(h, new BlockPos(20, 12, 32));
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        h.assertFalse(NuclearWarhead.sees(level, d, v), "sees the ball through the wall");
        NuclearWarhead.expose(level, d, v, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(goal(v).hiding(), "not hidden: " + goal(v)))
                .thenExecute(() -> {
                    for (BlockPos p : BlockPos.betweenClosed(new BlockPos(18, 12, 28), new BlockPos(18, 25, 36))) h.setBlock(p, Blocks.AIR);
                    clean(h, List.of(v));
                })
                .thenSucceed();
    }

    /** Two detonations: who flees from the first covers its eyes at the second and flees on; who hides stays for the wave of the second. */
    @GameTest(template = "range", timeoutTicks = 2400, batch = "nuke_fright_two", skyAccess = true, manualOnly = true)
    public static void aSecondBurstStartsNothingAnewAndEndsNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        Mob witch = h.spawn(EntityType.WITCH, new BlockPos(24, 12, 20));
        Villager v = villager(h, new BlockPos(28, 12, 32));
        witch.setPersistenceRequired();
        Vec3 at = h.absoluteVec(new Vec3(30, 12, 32));
        Detonation one = burst(h, at);
        for (Mob m : List.of(witch, v)) NuclearWarhead.expose(level, one, m, null);
        Detonation[] two = new Detonation[1];
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(goal(v).hiding() && MobPanic.fleeing(witch), "not hidden or not fleeing"))
                .thenExecute(() -> {
                    two[0] = burst(h, at);
                    NuclearWarhead.expose(level, two[0], witch, null);
                    h.assertTrue(goal(witch).covering(), "the witch does not see the second ball");
                    // the wave of the second one, long after the first
                    Frights.shaken(level, two[0], v);
                })
                .thenExecuteAfter(180, () -> // at the platform's wall there is nowhere to run
                        h.assertTrue(MobPanic.fleeing(witch) || goal(witch).cowering(), "the witch stands after the second flash"))
                .thenWaitUntil(() -> h.assertFalse(goal(v).hiding(), "still hidden"))
                .thenExecute(() -> {
                    double wave = two[0].arrivalTicks(v.position().distanceTo(two[0].burst()));
                    long t = level.getGameTime() - two[0].gameTime();
                    h.assertTrue(t >= wave + FrightGoal.AFTER - 25, "came out " + t + " ticks after the second flash, its wave came at " + wave);
                    clean(h, List.of(witch, v));
                })
                .thenSucceed();
    }

    /** A wandering trader opens the door, hides and finds its way out again; a named villager covers its eyes and stays where its owner wants it. */
    @GameTest(template = "range", timeoutTicks = 2000, batch = "nuke_fright_kinds", skyAccess = true, manualOnly = true)
    public static void theTraderHidesTheNamedStays(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        house(h);
        Mob trader = h.spawn(EntityType.WANDERING_TRADER, new BlockPos(20, 12, 32));
        Villager named = villager(h, new BlockPos(28, 12, 40));
        named.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
        Mob golem = h.spawn(EntityType.IRON_GOLEM, new BlockPos(30, 12, 22));
        Mob husk = h.spawn(EntityType.HUSK, new BlockPos(34, 12, 20));
        List<Mob> all = List.of(trader, named, golem, husk);
        all.forEach(Mob::setPersistenceRequired);
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        for (Mob m : all) NuclearWarhead.expose(level, d, m, null);
        h.assertTrue(goal(trader).covering() && goal(named).covering(), "does not cover its eyes");
        h.assertTrue(Frights.goal(golem) == null && Frights.goal(husk) == null, "a golem or an undead covers its eyes");
        h.startSequence()
                .thenExecuteAfter(320, () -> {
                    h.assertTrue(inside(h, trader) && goal(trader).hiding(), "the trader is not hidden, at " + h.relativePos(trader.blockPosition()));
                    h.assertFalse(MobPanic.fleeing(named) || goal(named).hiding(), "the named villager ran");
                })
                .thenWaitUntil(() -> h.assertTrue(!inside(h, trader) && !goal(trader).hiding(), "the trader is still in the house"))
                .thenExecute(() -> clean(h, all))
                .thenSucceed();
    }

    /**
     * Who cannot get out of where it stands does not hop there: it crouches with its arms over its head and stays so for the wave. One stands behind the
     * counter of a stall, on a dirt path under a roof two blocks over the counter, which vanilla's search takes for a way; one in a pen with a
     * closed gate; one before a doorway that a shulker fills, which no search knows of; one in a pit. The one beside them, with a carpet and an open door on its
     * way, runs to the house; so do one who has the same counter before it and stands on a whole block, and one with a pool to swim.
     */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "nuke_fright_corner", skyAccess = true, manualOnly = true)
    public static void whoCannotLeaveCowersWhereItIs(GameTestHelper h) {
        corner(h, 0);
    }

    /** The same on a machine so slow that every look at a room and every search for a way takes the whole share of its tick. */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "nuke_fright_corner_slow", skyAccess = true, manualOnly = true)
    public static void whoCannotLeaveCowersOnASlowServerToo(GameTestHelper h) {
        corner(h, 2_000_000);
    }

    /** @param nanos what one search costs by the clock of the searches: the machine's own speed has no say here */
    private static void corner(GameTestHelper h, long nanos) {
        ServerLevel level = h.getLevel();
        long[] clock = {0};
        Shelters.of(level).clockForTest(() -> clock[0] += nanos);
        StrikeGameTests.afterTest(h, () -> Shelters.of(level).clockForTest(null));
        house(h);
        // four cells of 2x2 between walls three high, each with an opening to the east
        BlockPos[] cells = {new BlockPos(24, 12, 10), new BlockPos(24, 12, 20), new BlockPos(24, 12, 40), new BlockPos(24, 12, 50)};
        for (BlockPos c : cells) {
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(2, 2, 2))) {
                if (p.getX() < c.getX() || p.getX() > c.getX() + 1 || p.getZ() < c.getZ() || p.getZ() > c.getZ() + 1) h.setBlock(p, Blocks.OBSIDIAN);
            }
        }
        BlockPos stall = cells[0].offset(2, 0, 0), gate = cells[1].offset(2, 0, 0), filled = cells[2].offset(2, 0, 0);
        h.setBlock(stall.above(), Blocks.AIR);
        h.setBlock(stall.above(2), Blocks.AIR);
        h.setBlock(stall.above(3), Blocks.OAK_SLAB);
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) h.setBlock(cells[0].offset(x, -1, z), Blocks.DIRT_PATH);
        h.setBlock(gate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.EAST));
        h.setBlock(gate.above(), Blocks.AIR);
        h.setBlock(filled, Blocks.AIR);
        h.setBlock(filled.above(), Blocks.AIR);
        Mob shulker = h.spawn(EntityType.SHULKER, filled);
        shulker.setNoAi(true);
        shulker.setPersistenceRequired();
        List<Villager> held = new ArrayList<>();
        for (BlockPos c : cells) held.add(villager(h, c));
        Villager free = villager(h, new BlockPos(24, 12, 32));
        BlockPos sunk = new BlockPos(26, 12, 28);
        for (BlockPos p : BlockPos.betweenClosed(sunk.offset(-1, 0, -1), sunk.offset(1, 2, 1))) if (!p.equals(sunk) && !p.equals(sunk.above()) && !p.equals(sunk.above(2))) h.setBlock(p, Blocks.OBSIDIAN);
        h.setBlock(sunk.offset(1, 1, 0), Blocks.AIR);
        h.setBlock(sunk.offset(1, 2, 0), Blocks.AIR);
        h.setBlock(sunk.offset(1, 3, 0), Blocks.OAK_SLAB);
        Villager climber = villager(h, sunk);
        // two deep and five wide, walls round it but to the east
        List<BlockPos> pool = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(31, 10, 40), new BlockPos(35, 11, 42))) pool.add(p.immutable());
        List<net.minecraft.world.level.block.state.BlockState> dry = pool.stream().map(h::getBlockState).toList();
        for (BlockPos p : pool) h.setBlock(p, Blocks.WATER);
        for (int x = 28; x <= 36; x++) for (int z = 39; z <= 43; z++) for (int y = 12; y <= 14; y++) if (x == 28 || z == 39 || z == 43) h.setBlock(new BlockPos(x, y, z), Blocks.OBSIDIAN);
        Villager swimmer = villager(h, new BlockPos(29, 12, 41));
        for (int z = 26; z <= 38; z++) h.setBlock(new BlockPos(30, 12, z), Blocks.GREEN_CARPET);
        Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
        List<Mob> all = new ArrayList<>(held);
        List<Villager> hidden = List.of(free, climber, swimmer);
        all.addAll(hidden);
        all.add(shulker);
        int[] hops = new int[held.size()];
        boolean[] dropped = {false};
        long[] low = new long[held.size()], came = new long[hidden.size()];
        double wave = d.arrivalTicks(held.getFirst().position().distanceTo(d.burst()));
        long t0 = level.getGameTime();
        // nobody strolls off before the flash
        List<Villager> people = new ArrayList<>(held);
        people.addAll(hidden);
        people.forEach(v -> v.setNoAi(true));
        h.startSequence().thenExecuteAfter(20, () -> {
            people.forEach(v -> v.setNoAi(false));
            for (Villager v : held) NuclearWarhead.expose(level, d, v, null);
            for (Villager v : hidden) NuclearWarhead.expose(level, d, v, null);
        });
        h.onEachTick(() -> {
            long t = level.getGameTime() - t0;
            // vanilla drops a way now and then, in water too: the swimmer finds the next one from there
            if (!dropped[0] && swimmer.isInLiquid() && !swimmer.getNavigation().isDone()) {
                dropped[0] = true;
                swimmer.getNavigation().stop();
            }
            for (int i = 0; i < came.length; i++) if (came[i] == 0 && goal(hidden.get(i)).hiding()) came[i] = t;
            for (int i = 0; i < held.size() && t < wave - 30; i++) {
                Villager v = held.get(i);
                if (t > 25 && !v.onGround()) hops[i]++;
                if (low[i] == 0 && goal(v).cowering()) low[i] = t;
                if (low[i] != 0) h.assertTrue(goal(v).cowering(), "gets up before the wave: " + i + " " + goal(v));
                if (low[i] != 0 && t > low[i] + 2) h.assertTrue(v.getPose() == Pose.SITTING && v.onGround(), "does not crouch: " + i);
            }
        });
        h.startSequence()
                .thenExecuteAfter((int) wave - 40, () -> {
                    Incoming.LOG.info("GameTest fright corner: low at {}, ticks off the ground {}, wave at {}, the free {}", java.util.Arrays.toString(low), java.util.Arrays.toString(hops), Math.round(wave), hidden.stream().map(FrightGameTests::goal).toList());
                    for (int i = 0; i < held.size(); i++) {
                        h.assertTrue(low[i] != 0, "does not cower: " + i + " " + goal(held.get(i)) + " at " + h.relativePos(held.get(i).blockPosition()) + ", ticks off the ground " + hops[i]);
                        // each by its own lot covers its eyes, some stare: the time counts from when it runs
                        double late = low[i] - runs(held.get(i), d);
                        Incoming.LOG.info("GameTest fright corner late {} {}: {}", nanos, i, Math.round(late));
                        // three seconds of pushing before one who fills the doorway, and its second thoughts; twice that is a second try at the same doorway
                        h.assertTrue(late < 90, "cowers only " + Math.round(late) + " ticks after it could run: " + i);
                        // a second of trying at the most: a hop is some twelve ticks
                        h.assertTrue(hops[i] <= 24, "hops on the spot: " + i + ", ticks off the ground " + hops[i]);
                    }
                })
                // the burst's wave does not come in this test: who began late or swims still arrives
                .thenWaitUntil(() -> {
                    for (Villager v : hidden) h.assertTrue(goal(v).hiding(), "a free one does not hide: " + hidden.indexOf(v) + " " + goal(v) + " at " + h.relativePos(v.blockPosition()));
                })
                .thenExecute(() -> {
                    for (int i = 0; i < came.length; i++) {
                        Villager v = hidden.get(i);
                        double way = came[i] - runs(v, d);
                        h.assertTrue(dropped[0], "the swimmer did not swim");
                        Incoming.LOG.info("GameTest fright corner way {} {}: {}", nanos, i, Math.round(way));
                        // on land they need 60-80 ticks, the swimmer 145-170; twice held up in a jam at the door (Headway: 60 ticks each) is the most
                        h.assertTrue(way < (v == swimmer ? 300 : 200), "hides only " + Math.round(way) + " ticks after it could run: " + i);
                        h.assertTrue(!goal(v).cowering() && inside(h, v), "a free one hides outside the house: " + i + " " + goal(v) + " at " + h.relativePos(v.blockPosition()));
                    }
                    for (int i = 0; i < pool.size(); i++) h.setBlock(pool.get(i), dry.get(i));
                    clean(h, all);
                    for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) h.setBlock(cells[0].offset(x, -1, z), h.getBlockState(new BlockPos(24, 11, 32)));
                })
                .thenSucceed();
    }

    /** Ticks after the flash at which one exposed 20 ticks later runs, by its own lot. */
    private static double runs(Villager v, Detonation d) {
        return Fright.of(v.getUUID(), d.id()).from(21 / 20.0).run() * 20;
    }

    /**
     * Two wedge each other in the doorway of the only house. The one who comes free has not stood there of its own: it gets its second to go on, and
     * the door, where another who runs still stands, is not given up for good. One who stands alone gives its way up after that second.
     */
    @GameTest(template = "range", timeoutTicks = 200, batch = "nuke_fright_wedged", skyAccess = true, manualOnly = true)
    public static void whoWasWedgedInADoorwayGoesOn(GameTestHelper h) {
        Villager v = villager(h, new BlockPos(28, 12, 32)), other = villager(h, new BlockPos(28, 12, 33));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(v.onGround() && other.onGround(), "in the air"))
                .thenExecute(() -> {
                    v.setNoAi(true);
                    other.setNoAi(true);
                    v.setDeltaMovement(Vec3.ZERO);
                    other.setDeltaMovement(Vec3.ZERO);
                    v.moveTo(h.absoluteVec(new Vec3(28.5, 12, 32.5)));
                    other.moveTo(h.absoluteVec(new Vec3(28.5, 12, 33.3)));
                    for (Villager w : List.of(v, other)) h.assertTrue(w.getNavigation().moveTo(w.getNavigation().createPath(h.absolutePos(new BlockPos(40, 12, 32)), 0), 0.6), "no way");
                    Headway headway = new Headway();
                    headway.begin(v, 0);
                    int now = 0;
                    for (; now <= 25; now++) h.assertFalse(headway.none(v, now), "gives up while another wedges it, after " + now);
                    java.util.Set<BlockPos> shut = new java.util.HashSet<>();
                    headway.stopped(v, shut);
                    h.assertTrue(shut.isEmpty(), "the cell another runner stands in is given up for good: " + shut);
                    headway.stopped(v, shut);
                    h.assertTrue(shut.size() == 1, "two push for ever at an opening neither gets into");
                    shut.clear();
                    headway.forget();
                    other.discard();
                    for (; now < 45; now++) h.assertFalse(headway.none(v, now), "gives up as soon as it is free, after " + now);
                    h.assertTrue(headway.none(v, now), "one alone stands on without headway");
                    headway.stopped(v, shut);
                    h.assertTrue(shut.size() == 1, "one alone does not give up the cell it cannot get into");
                    // its way is as new as one found again beside an opening door: it begins with the cell it stands in
                    BlockPos own = h.absolutePos(new BlockPos(28, 12, 32));
                    h.assertFalse(shut.contains(own), "gives up the cell it stands in, not the one before it");
                    // a step aside, over the edge of its cell but still before the same doorway
                    shut.clear();
                    v.moveTo(h.absoluteVec(new Vec3(28.7, 12, 33.03)));
                    headway.stopped(v, shut);
                    h.assertTrue(shut.size() == 1 && !shut.contains(own), "one that has stepped aside tries the same doorway again");
                    // a whole cell off its way it was pushed: it only has to find the way again
                    shut.clear();
                    v.moveTo(h.absoluteVec(new Vec3(28.5, 12, 33.5)));
                    headway.stopped(v, shut);
                    h.assertTrue(shut.isEmpty(), "one pushed off its way gives up a cell of it: " + shut);
                    v.discard();
                })
                .thenSucceed();
    }

    /** A swimmer's head bobs out of the water: the swim until then does not count as standing on one spot. */
    @GameTest(template = "range", timeoutTicks = 200, batch = "nuke_fright_bobbing", skyAccess = true, manualOnly = true)
    public static void whoSwimsIsNotStuckWhenItsHeadComesUp(GameTestHelper h) {
        BlockPos water = new BlockPos(28, 11, 32);
        var dry = h.getBlockState(water);
        h.setBlock(water, Blocks.WATER);
        Villager v = villager(h, water);
        v.setNoAi(true);
        v.setNoGravity(true);
        StrikeGameTests.afterTest(h, () -> {
            v.discard();
            h.setBlock(water, dry);
        });
        Headway headway = new Headway();
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(v.isInLiquid(), "not in the water"))
                .thenExecute(() -> {
                    headway.begin(v, 0);
                    for (int now = 0; now <= 40; now++) h.assertFalse(headway.none(v, now), "a swimmer gives up after " + now);
                    v.setDeltaMovement(Vec3.ZERO);
                    v.moveTo(v.position().add(0, 1.5, 0));
                })
                .thenWaitUntil(() -> h.assertFalse(v.isInLiquid(), "still in the water"))
                .thenExecute(() -> h.assertFalse(headway.none(v, 41), "gives up as its head comes up"))
                .thenSucceed();
    }

    /**
     * 200 villagers in the open, ten houses, one flash: what a server tick costs from the flash on, with the switch on; the same with
     * it off is {@link #theSameVillageOnlyFleeing}. Sixty find a place, the others flee; the searches of a tick stay near their share.
     */
    @GameTest(template = "range", timeoutTicks = 1200, batch = "nuke_fright_cost", skyAccess = true, manualOnly = true)
    public static void aBigVillageDecidesOverManyTicks(GameTestHelper h) {
        cost(h, true);
    }

    @GameTest(template = "range", timeoutTicks = 1200, batch = "nuke_fright_cost_off", skyAccess = true, manualOnly = true)
    public static void theSameVillageOnlyFleeing(GameTestHelper h) {
        cost(h, false);
    }

    private static void cost(GameTestHelper h, boolean on) {
        ServerLevel level = h.getLevel();
        boolean was = IncomingConfig.SERVER.villagersTakeCover.get();
        IncomingConfig.SERVER.villagersTakeCover.set(on);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.villagersTakeCover.set(was));
        for (int i = 0; i < 5; i++) for (int k = 0; k < 2; k++) house(h, new BlockPos(4 + 12 * i, 0, 8 + 34 * k));
        List<Villager> all = new ArrayList<>();
        for (int i = 0; i < 200; i++) all.add(villager(h, new BlockPos(8 + i % 40, 12, 22 + i / 40 * 3)));
        List<Double> before = new ArrayList<>(), after = new ArrayList<>();
        boolean[] flash = {false};
        h.onEachTick(() -> {
            var server = level.getServer();
            long[] times = server.getTickTimesNanos();
            (flash[0] ? after : before).add(times[Math.floorMod(server.getTickCount() - 1, times.length)] / 1e6);
        });
        h.startSequence()
                .thenExecuteAfter(100, () -> {
                    flash[0] = true;
                    Detonation d = burst(h, h.absoluteVec(new Vec3(30, 12, 32)));
                    long t0 = System.nanoTime();
                    for (Villager v : all) NuclearWarhead.expose(level, d, v, null);
                    Incoming.LOG.info("GameTest fright cost: {} ms to expose 200", String.format(Locale.ROOT, "%.1f", (System.nanoTime() - t0) / 1e6));
                })
                .thenExecuteAfter(300, () -> {
                    long hidden = all.stream().filter(v -> goal(v).hiding() && !goal(v).cowering()).count();
                    double worst = Shelters.of(level).worst() / 1e6;
                    Incoming.LOG.info("GameTest fright cost, take cover {}: {} of 200 hidden, worst tick of searches {} ms; server tick before {}, for 15 s after the flash {}",
                            on, hidden, String.format(Locale.ROOT, "%.2f", worst), spread(before.subList(40, before.size())), spread(after.subList(1, after.size())));
                    clean(h, all);
                    h.assertTrue(on == hidden >= 40, hidden + " hidden of the sixty places");
                })
                .thenSucceed();
    }

    private static String spread(List<Double> ms) {
        double[] s = ms.stream().mapToDouble(x -> x).sorted().toArray();
        return String.format(Locale.ROOT, "mean %.2f, 99 %% %.2f, worst %.2f ms", java.util.Arrays.stream(s).average().orElse(0), s[(int) (s.length * 0.99)], s[s.length - 1]);
    }

    private static FrightGoal goal(Mob m) {
        FrightGoal g = Frights.goal(m);
        if (g == null) throw new net.minecraft.gametest.framework.GameTestAssertException(m.getType().toShortString() + " has no fright");
        return g;
    }

    private static net.minecraft.nbt.Tag offers(Villager v) {
        return net.minecraft.world.item.trading.MerchantOffers.CODEC.encodeStart(v.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), v.getOffers()).getOrThrow();
    }

    /** A librarian with offers who slept lately (vanilla lets such call a golem). */
    private static Villager villager(GameTestHelper h, BlockPos at) {
        Villager v = h.spawn(EntityType.VILLAGER, at);
        v.setPersistenceRequired();
        v.setVillagerXp(10);
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.LIBRARIAN).setLevel(2));
        v.getOffers();
        v.getBrain().setMemory(MemoryModuleType.LAST_SLEPT, h.getLevel().getGameTime());
        return v;
    }

    private static void house(GameTestHelper h) {
        house(h, IN);
    }

    private static void house(GameTestHelper h, BlockPos at) {
        BlockPos in = new BlockPos(at.getX(), 12, at.getZ());
        for (BlockPos p : BlockPos.betweenClosed(in.offset(-1, 0, -1), in.offset(5, 3, 5))) {
            boolean wall = p.getX() < in.getX() || p.getX() > in.getX() + 4 || p.getZ() < in.getZ() || p.getZ() > in.getZ() + 4 || p.getY() == in.getY() + 3;
            h.setBlock(p, wall ? Blocks.OBSIDIAN : Blocks.AIR);
        }
        BlockPos door = in.offset(-1, 0, 2);
        h.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST));
        h.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        h.setBlock(in.offset(4, 0, 2), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(in.offset(4, 0, 3), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static boolean inside(GameTestHelper h, Mob m) {
        // not relativePos: it turns the platform the other way round than absolutePos
        return new AABB(h.absolutePos(IN)).minmax(new AABB(h.absolutePos(IN.offset(4, 1, 4)))).contains(m.position());
    }

    private static void clean(GameTestHelper h, List<? extends Mob> mobs) {
        mobs.forEach(Mob::discard);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 12, 0), new BlockPos(63, 15, 63))) if (!h.getBlockState(p).isAir()) h.setBlock(p, Blocks.AIR);
    }

    /** 0.1 kt high in the west, seen over the platform's wall, scaled to a wave of 0.45 psi at {@code at}: it comes after 25 s, throws a little and hurts nobody. */
    private static Detonation burst(GameTestHelper h, Vec3 at) {
        ServerLevel level = h.getLevel();
        BlockPos g = h.absolutePos(NuclearGameTests.CENTER.west(700));
        Vec3 burst = new Vec3(g.getX() + 0.5, g.getY() + 1400, g.getZ() + 0.5);
        float lo = 0.001f, hi = 30;
        for (int i = 0; i < 40; i++) {
            float mid = (float) Math.sqrt(lo * hi);
            if (make(level, burst, g.getY(), mid, 0).psi(at) > 0.45) hi = mid;
            else lo = mid;
        }
        return make(level, burst, g.getY(), (float) Math.sqrt(lo * hi), NuclearGameTests.nextId(level));
    }

    private static Detonation make(ServerLevel level, Vec3 burst, double groundY, float scale, int id) {
        return new Detonation(id, burst, groundY, 0.1, false, level.getGameTime(), 0, 0, 20_000, 7, scale, false, Detonation.OLD_WAVE);
    }
}
