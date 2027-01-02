package ua.zentix.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Handle;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Rule;

/** A mod that knows only the language ({@link ua.zentix.laws.v1}) and {@link LawsOf}, in a real world. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class LanguageGameTests {
    private static Cause cause() {
        return Cause.of("stranger", UUID.randomUUID(), null);
    }

    private static Gift charge(GameTestHelper t, Cause by, double kg) {
        return Gift.at(LawsOf.spot(t.getLevel(), t.absolutePos(LineGameTests.CHARGE)), 0, by).put("tnt", kg);
    }

    private static void clear(GameTestHelper t) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(-40, 2, -40), new BlockPos(50, 12, 50)))
            if (t.getLevel().hasChunk(t.absolutePos(p).getX() >> 4, t.absolutePos(p).getZ() >> 4) && !t.getBlockState(p).isAir()) t.setBlock(p, Blocks.AIR);
    }

    /** Ticks after the burst in which no piece has come far enough to strike anything: where bodies fly to is no law of the engine's and differs each time. */
    private static final int BEFORE_ANY_LANDS = 1;

    /** The same house six times in one place: the charge takes the same blocks, each in the same tick. */
    @GameTest(template = "pad", batch = "said_same", timeoutTicks = 60000)
    public static void theSameBlocksEachTime(GameTestHelper t) {
        LevelLaws laws = WorldLaws.of(t.getLevel());
        List<Map<BlockPos, Long>> taken = new ArrayList<>();
        long[] burst = {Long.MAX_VALUE}, again = {3};
        boolean[] under = {false};
        Handle ear = laws.voice.told("broken", n -> {
            long after = n.tick() - burst[0];
            // rubble of the round before may lie further off than is cleared
            BlockPos at = BlockPos.containing(n.at().x(), n.at().y(), n.at().z()).subtract(t.absolutePos(BlockPos.ZERO));
            if (after >= 0 && after <= BEFORE_ANY_LANDS && at.getX() >= 2 && at.getX() <= 8 && at.getY() >= 2 && at.getY() <= 5 && at.getZ() >= 2 && at.getZ() <= 8) taken.getLast().put(at, after);
        });
        clear(t);
        t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            if (!under[0]) {
                // a board laid as rubble and one built in its place within one tick are the same board to the engine: so they are some ticks apart
                t.assertTrue(t.getTick() >= again[0], "waits");
                LineGameTests.house(t);
                taken.add(new HashMap<>());
                burst[0] = laws.engine.world() + 21;
                LawsOf.level(t.getLevel()).give(charge(t, cause(), 8), 1);
                under[0] = true;
                t.fail("the next is under way");
            }
            if (taken.size() < 6) {
                if (taken.size() == 1) Base.LOG.info("SAID first: {} blocks of the house", taken.getFirst().size());
                clear(t);
                under[0] = false;
                again[0] = t.getTick() + 3;
                t.fail("the next will come");
            }
            ear.close();
            Base.LOG.info("SAID {} blocks by the charge itself, each time the same: {}", taken.get(0).size(), taken.stream().map(taken.get(0)::equals).toList());
            t.assertTrue(taken.get(0).size() > 20, "nothing broke");
            for (Map<BlockPos, Long> m : taken) t.assertTrue(taken.get(0).equals(m), taken.get(0).size() + " taken at first, " + m.size() + " in a later turn");
        });
    }

    /** Called off, moved, told once for each block, kept by a mod's guard, and remembered. */
    @GameTest(template = "pad", batch = "said_told", timeoutTicks = 60000)
    public static void whatIsDoneIsToldKeptAndRemembered(GameTestHelper t) {
        int stood = LineGameTests.house(t);
        Laws laws = LawsOf.level(t.getLevel());
        BlockPos kept = new BlockPos(2, 3, 5);
        String there = LawsOf.spot(t.getLevel(), t.absolutePos(kept)).toString();
        List<News> broken = new ArrayList<>(), done = new ArrayList<>();
        Cause by = cause();
        List<Handle> all = List.of(laws.told("broken", n -> { if (n.cause().id().equals(by.id())) broken.add(n); }), laws.told("done", n -> { if (n.cause().id().equals(by.id())) done.add(n); }),
                laws.guard(n -> n.at().toString().equals(there), "broken"));
        List<BlockPos> went = new ArrayList<>();
        WorldLaws.onBurst((level, at, substance, kg, cause, spoken, given) -> { if (cause.event().equals(by.id())) went.add(at); });
        Deed off = laws.give(charge(t, by, 100), 2);
        laws.give(charge(t, by, 8), 1);
        t.assertTrue(laws.deeds("stranger").size() == 2, "deeds: " + laws.deeds("stranger"));
        t.runAfterDelay(5, off::end);
        LevelLaws of = WorldLaws.of(t.getLevel());
        t.runAfterDelay(50, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            int gone = 0;
            List<String> untold = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(8, 5, 8))) {
                boolean told = broken.stream().anyMatch(n -> n.at().equals(LawsOf.spot(t.getLevel(), t.absolutePos(p))));
                if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) continue;
                if (told) gone++;
                else if (!t.getBlockState(p).isAir() || p.getX() == 2 || p.getX() == 8 || p.getZ() == 2 || p.getZ() == 8 || p.getY() == 5) untold.add(p.toShortString() + " " + t.getBlockState(p));
            }
            t.assertTrue(gone > 0 && gone >= stood - LineGameTests.boards(t), gone + " told of, " + (stood - LineGameTests.boards(t)) + " boards gone: " + untold);
            t.assertBlockPresent(Blocks.OAK_PLANKS, kept);
            t.assertTrue(done.size() == 1 && off.moved("tnt") == 0, done.size() + " done");
            t.assertTrue(went.equals(List.of(t.absolutePos(LineGameTests.CHARGE))), "went off: " + went);
            News one = broken.stream().filter(n -> n.text("why").equals("pushed")).findFirst().orElseThrow();
            List<News> why = laws.why(one.at());
            t.assertTrue(why.stream().anyMatch(n -> n.text("why").equals("pushed") && n.get("kg") == 8), "why: " + why);
            Base.LOG.info("WHY {}", Why.line(t.getLevel(), BlockPos.containing(one.at().x(), one.at().y(), one.at().z()), why.getLast()).getString());
            all.forEach(Handle::close);
        }));
    }

    /** What a mod brings as data beside its jar can be put, and is named so in what is told. */
    @GameTest(template = "pad", batch = "said_data", timeoutTicks = 60000)
    public static void aModsOwnSubstanceIsData(GameTestHelper t) {
        LineGameTests.house(t);
        Laws laws = LawsOf.level(t.getLevel());
        Gift at = Gift.at(LawsOf.spot(t.getLevel(), t.absolutePos(LineGameTests.CHARGE)), 0, cause());
        try {
            laws.give(at.put("stranger:nothing", 1), 0);
            t.fail("a substance nobody knows was taken");
        } catch (IllegalArgumentException e) {
            t.assertTrue(e.getMessage().contains("stranger:nothing"), e.getMessage());
        }
        laws.give(at.put("stranger:strong", 4), 0);
        LevelLaws of = WorldLaws.of(t.getLevel());
        t.runAfterDelay(5, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            boolean told = false;
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(8, 5, 8))) told |= laws.why(LawsOf.spot(t.getLevel(), t.absolutePos(p))).stream().anyMatch(n -> n.text("substance").equals("stranger:strong") && n.get("kg") == 4);
            t.assertTrue(told, "nobody knows what broke the house");
        }));
    }

    /** A mod takes the walls of a house away itself, with nothing else under way, and says so: the roof comes down in its name. And so again with a house built where that one lies. */
    @GameTest(template = "pad", batch = "said_touched", timeoutTicks = 60000)
    public static void whatHungOnWhatAModTookFalls(GameTestHelper t) {
        t.assertFalse(WorldLaws.of(t.getLevel()).goes(), "something is under way");
        undercut(t, () -> undercut(t, t::succeed));
    }

    private static void undercut(GameTestHelper t, Runnable then) {
        // clear of the barriers the tests are fenced with: a roof that touches one hangs on it
        BlockPos from = new BlockPos(2, 2, 2), to = new BlockPos(6, 4, 6);
        // a board that lies where one is to be built stays a lying one, for the game changes nothing there
        for (BlockPos p : BlockPos.betweenClosed(from, to)) t.setBlock(p, Blocks.AIR);
        for (BlockPos p : BlockPos.betweenClosed(from, to)) if (p.getX() == 2 || p.getX() == 6 || p.getZ() == 2 || p.getZ() == 6 || p.getY() == 4) t.setBlock(p, Blocks.OAK_PLANKS);
        LevelLaws of = WorldLaws.of(t.getLevel());
        Laws laws = LawsOf.level(t.getLevel());
        Cause by = cause();
        int[] fell = {0};
        Handle ear = laws.told("broken", n -> {
            if (n.cause().id().equals(by.id()) && n.text("why").equals("fell")) fell[0]++;
        });
        t.runAfterDelay(3, () -> {
            for (BlockPos p : BlockPos.betweenClosed(from, to)) if (p.getY() < 4) t.setBlock(p, Blocks.AIR);
            laws.touched(LawsOf.spot(t.getLevel(), t.absolutePos(from)), LawsOf.spot(t.getLevel(), t.absolutePos(to)), by);
        });
        t.runAfterDelay(6, () -> wait(t, 1000, () -> !of.goes(), () -> {
            t.assertTrue(fell[0] == 25, fell[0] + " of the 25 boards of the roof fell");
            ear.close();
            then.run();
        }));
    }

    private static void wait(GameTestHelper t, int ticks, java.util.function.BooleanSupplier until, Runnable then) {
        if (until.getAsBoolean()) { then.run(); return; }
        t.assertTrue(ticks > 0, "still under way");
        LineGameTests.nap();
        t.runAfterDelay(1, () -> wait(t, ticks - 1, until, then));
    }

    /** A mod says that a roof bears next to nothing: it comes down in its name, and /why says so. */
    @GameTest(template = "pad", batch = "said_hold", timeoutTicks = 60000)
    public static void whatIsSaidToBearNothingFalls(GameTestHelper t) {
        BlockPos from = new BlockPos(1, 2, 1), to = new BlockPos(6, 5, 6), middle = new BlockPos(3, 5, 3);
        for (BlockPos p : BlockPos.betweenClosed(from, to)) if (p.getX() == 1 || p.getX() == 6 || p.getZ() == 1 || p.getZ() == 6 || p.getY() == 5) t.setBlock(p, Blocks.OAK_PLANKS);
        LevelLaws of = WorldLaws.of(t.getLevel());
        Laws laws = LawsOf.level(t.getLevel());
        Cause by = cause();
        Rule rule = Rule.at(LawsOf.spot(t.getLevel(), t.absolutePos(middle)), 9, by);
        Deed[] held = {laws.hold(rule.times("bears", .9))};
        t.runAfterDelay(20, () -> held[0].change(rule.times("bears/wood", .01)));
        t.runAfterDelay(30, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            List<News> why = laws.why(LawsOf.spot(t.getLevel(), t.absolutePos(middle)));
            t.assertTrue(why.stream().anyMatch(n -> n.text("why").equals("weakened") && n.cause().id().equals(by.id())), "the roof: " + why);
            Base.LOG.info("WHY {}", Why.line(t.getLevel(), t.absolutePos(middle), why.getLast()).getString());
            held[0].end();
        }));
    }

    /** With nothing else under way the clock of what was said for a time goes on: a push comes when it is said to, a force ends, and so does a rule. */
    @GameTest(template = "pad", batch = "said_timed", timeoutTicks = 400)
    public static void whatIsSaidForATimeEnds(GameTestHelper t) {
        LevelLaws of = WorldLaws.of(t.getLevel());
        Laws laws = LawsOf.level(t.getLevel());
        t.assertFalse(of.goes(), "something is under way");
        var pig = t.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 2, 3));
        Cause by = cause();
        List<String> done = new ArrayList<>();
        Handle ear = laws.told("done", n -> { if (n.cause().id().equals(by.id())) done.add(t.getTick() + ""); });
        laws.give(Gift.at(LawsOf.spot(pig), 0, by).push(0, 1000, 0), 1);
        laws.give(Gift.at(LawsOf.spot(t.getLevel(), t.absolutePos(new BlockPos(3, 4, 3))), 0, by).push(5, 0, 0).over(2), 0);
        laws.hold(Rule.at(LawsOf.spot(t.getLevel(), t.absolutePos(new BlockPos(3, 4, 3))), 3, by).times("bears", .5).over(3));
        double[] up = {0};
        t.onEachTick(() -> up[0] = Math.max(up[0], pig.getDeltaMovement().y));
        t.runAfterDelay(15, () -> t.assertTrue(up[0] < .1, "pushed before its time"));
        t.runAfterDelay(80, () -> {
            t.assertTrue(up[0] > .2, "never pushed: " + up[0]);
            t.assertTrue(done.size() == 3 && laws.deeds("stranger").stream().noneMatch(d -> d.cause().id().equals(by.id())), "done at " + done);
            ear.close();
            t.succeedWhen(() -> LineGameTests.over(t, of));
        });
    }

    /** A charge that a body carries goes off where it is by then; said from another thread, and with a wall it has gone through. */
    @GameTest(template = "pad", batch = "said_carried", timeoutTicks = 60000)
    public static void aBodyCarriesIt(GameTestHelper t) {
        LineGameTests.house(t);
        Laws laws = LawsOf.level(t.getLevel());
        var pig = t.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(12, 2, 12));
        List<BlockPos> went = new ArrayList<>();
        Cause by = cause();
        WorldLaws.onBurst((level, at, substance, kg, cause, spoken, given) -> { if (cause.event().equals(by.id())) went.add(at); });
        Deed[] deed = new Deed[1];
        Thread other = Thread.ofPlatform().start(() -> deed[0] = laws.give(Gift.at(LawsOf.spot(pig), 0, by).put("tnt", 8), 1));
        try {
            other.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        BlockPos wall = new BlockPos(5, 2, 2);
        LawsOf.pierced(t.getLevel(), deed[0], List.of(t.absolutePos(wall)));
        Vec3 inside = t.absoluteVec(new Vec3(5.5, 2, 5.5));
        t.runAfterDelay(8, () -> pig.teleportTo(inside.x, inside.y, inside.z));
        LevelLaws of = WorldLaws.of(t.getLevel());
        t.runAfterDelay(40, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, of);
            t.assertTrue(went.size() == 1 && went.getFirst().closerThan(t.absolutePos(LineGameTests.CHARGE), 2), "went off at " + went);
            t.assertTrue(laws.why(LawsOf.spot(t.getLevel(), t.absolutePos(wall))).stream().anyMatch(n -> n.text("why").equals("crushed")), "the wall it came through is not gone");
            t.assertTrue(LineGameTests.boards(t) < 110, LineGameTests.boards(t) + " boards left: nothing broke");
        }));
    }
}
