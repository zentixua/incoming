package ua.zentix.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Crater;
import ua.zentix.laws.v1.Deed;

/** Soil, sand and trees under a burst, by the engine in a world of the game. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class GroundGameTests {
    private static final int WIDE = 14, DEEP = 7;

    /** So deep a layer of it with its top under y = {@link #DEEP} + 2, over the pad. */
    private static void land(GameTestHelper t, Block of, Block top) {
        clears(t, 5, WIDE + 4, DEEP + 12);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(5 - WIDE, 2, 5 - WIDE), new BlockPos(5 + WIDE, 1 + DEEP, 5 + WIDE))) t.setBlock(p, p.getY() == 1 + DEEP ? top : p.getY() == 2 ? Blocks.STONE : of);
    }

    /** All the land the burst may reach is in memory, and nothing of another test stands there; the pad is rock, for a floor that somebody laid is a building and asks for its gas. */
    private static void clears(GameTestHelper t, int out, int wide, int high) {
        BlockPos at = t.absolutePos(new BlockPos(out, 2, 5));
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) t.getLevel().setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(out - wide, 0, 5 - wide), new BlockPos(out + wide, high, 5 + wide))) t.getLevel().setBlock(t.absolutePos(p), (p.getY() < 2 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static int top(GameTestHelper t, int x, int z) {
        int y = DEEP + 12;
        while (y > 1 && t.getBlockState(new BlockPos(x, y, z)).getCollisionShape(t.getLevel(), t.absolutePos(new BlockPos(x, y, z))).isEmpty()) y--;
        return y;
    }

    private static String map(GameTestHelper t) {
        StringBuilder b = new StringBuilder();
        for (int z = 5 - WIDE; z <= 5 + WIDE; z++) {
            b.append('\n');
            for (int x = 5 - WIDE; x <= 5 + WIDE; x++) b.append((char) ('a' + top(t, x, z)));
        }
        return b.toString();
    }

    /** What the engine does to it, once it is over; the charge lies on the ground in the middle. */
    private static void burst(GameTestHelper t, double kg, Runnable then) {
        burst(t, kg, null, 0, then);
    }

    private static void burst(GameTestHelper t, double kg, @Nullable Direction into, double deep, Runnable then) {
        LevelLaws laws = WorldLaws.of(t.getLevel());
        long began = System.nanoTime();
        Deed deed = LineGameTests.give(t.getLevel(), t.absolutePos(new BlockPos(5, DEEP + 2, 5)), kg, LineGameTests.cause(WorldRules.ALL), 0);
        if (into != null) LawsOf.lies(t.getLevel(), deed, into, deep);
        boolean[] told = {false};
        t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            t.assertTrue(laws.engine.fault == null, "a law has failed: " + laws.engine.fault);
            if (!told[0]) Base.LOG.info("GROUND {} kg: over after {} ms, {} steps{}", kg, (System.nanoTime() - began) / 1_000_000, laws.engine.steps, map(t));
            if (!told[0]) for (BlockPos p : BlockPos.betweenClosed(new BlockPos(5 - WIDE, DEEP + 2, 5 - WIDE), new BlockPos(5 + WIDE, DEEP + 8, 5 + WIDE)))
                if (!t.getBlockState(p).isAir()) Base.LOG.info("GROUND lies {} {}", p.toShortString(), t.getBlockState(p));
            told[0] = true;
            then.run();
        });
    }

    private static int lost(GameTestHelper t) {
        int n = 0;
        for (int x = 5 - WIDE; x <= 5 + WIDE; x++) for (int z = 5 - WIDE; z <= 5 + WIDE; z++) n += Math.max(0, DEEP + 1 - top(t, x, z));
        return n;
    }

    /** A crater in a field is the one the law says, twice life's in length, some of it fallen back; what was thrown out whole lies round it. */
    private static void field(GameTestHelper t, double kg) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        burst(t, kg, () -> {
            double law = Crater.of(kg, 0, Crater.GAME).volume();
            int lost = lost(t);
            t.assertTrue(lost > .4 * law - 1 && lost < 1.3 * law + 3, lost + " blocks for " + law);
        });
    }

    @GameTest(template = "pad", batch = "ground_tnt", timeoutTicks = 1200)
    public static void tntDigsInAField(GameTestHelper t) {
        field(t, 19);
    }

    @GameTest(template = "pad", batch = "ground_shahed", timeoutTicks = 1200)
    public static void fiftyKilogramsDigInAField(GameTestHelper t) {
        field(t, 50);
    }

    /** Gone into the ground and through it, a charge bursts in the bunker it comes to; over it there is a pit and no more. */
    @GameTest(template = "pad", batch = "ground_bunker", timeoutTicks = 2400)
    public static void aDeepChargeBurstsInTheBunker(GameTestHelper t) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, 3, 1), new BlockPos(9, 5, 9))) t.setBlock(p, p.getX() == 8 ? Blocks.OAK_PLANKS : Blocks.AIR);
        int[] stood = {0};
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(8, 3, 1), new BlockPos(8, 5, 9))) if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) stood[0]++;
        burst(t, 50, Direction.DOWN, 1.5, () -> {
            int stands = 0;
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(8, 3, 1), new BlockPos(8, 5, 9))) if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) stands++;
            Base.LOG.info("GROUND bunker: {} of {} boards stand, {} blocks missing over it", stands, stood[0], lost(t));
            t.assertTrue(stands < stood[0] / 2, stands + " of " + stood[0] + " boards stand");
        });
    }

    /** Deep in a pond a charge breaks nothing on its bank and digs nothing; from the top of the same water it breaks the wall there. */
    private static void pond(GameTestHelper t, int y, boolean breaks) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 4, 2), new BlockPos(8, 8, 8))) t.setBlock(p, Blocks.WATER);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(9, 9, 3), new BlockPos(9, 11, 7))) t.setBlock(p, Blocks.OAK_PLANKS);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        LineGameTests.give(t.getLevel(), t.absolutePos(new BlockPos(5, y, 5)), 50, LineGameTests.cause(WorldRules.ALL), 0);
        t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            t.assertTrue(laws.engine.fault == null, "a law has failed: " + laws.engine.fault);
            int stand = 0, water = 0;
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(9, 9, 3), new BlockPos(9, 11, 7))) if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) stand++;
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 4, 2), new BlockPos(8, 8, 8))) if (t.getBlockState(p).is(Blocks.WATER)) water++;
            Base.LOG.info("GROUND pond: a charge at {} leaves {} of 15 boards and {} of 245 of water", y, stand, water);
            t.assertTrue(breaks ? stand < 8 : stand == 15 && water == 245, stand + " of 15 boards stand, " + water + " of water");
            for (int k = 4; k <= 8; k++) if (!breaks) t.assertBlockPresent(Blocks.DIRT, new BlockPos(1, k == 8 ? 7 : k, 5));
        });
    }

    @GameTest(template = "pad", batch = "ground_pond", timeoutTicks = 1200)
    public static void waterTakesADeepBurst(GameTestHelper t) {
        pond(t, 4, false);
    }

    @GameTest(template = "pad", batch = "ground_pond_top", timeoutTicks = 1200)
    public static void aBurstOverWaterBreaksTheBank(GameTestHelper t) {
        pond(t, 9, true);
    }

    /** In sand the sides come down: no step higher than a block, two over three columns. */
    @GameTest(template = "pad", batch = "ground_sand", timeoutTicks = 2400)
    public static void sandLiesAtItsSlope(GameTestHelper t) {
        land(t, Blocks.SAND, Blocks.SAND);
        burst(t, 150, () -> {
            t.assertTrue(lost(t) > 8, "nothing was dug");
            for (int x = -2; x <= 12; x++) for (int z = -2; z <= 12; z++) {
                int here = top(t, x, z);
                t.assertTrue(Math.abs(here - top(t, x - 1, z)) <= 1 && Math.abs(here - top(t, x, z - 1)) <= 1, "a step at " + x + " " + z);
            }
        });
    }

    /** A tree two blocks from fifty kilograms goes over; one ten blocks off stands, and no crown hangs in the air without its trunk. */
    @GameTest(template = "pad", batch = "ground_trees", timeoutTicks = 2400)
    public static void aNearTreeGoesOver(GameTestHelper t) {
        land(t, Blocks.DIRT, Blocks.GRASS_BLOCK);
        int ground = DEEP + 2;
        Set<BlockPos> leaves = new HashSet<>();
        for (int[] at : new int[][]{{8, 5}, {5, 15}, {-5, 5}}) {
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(at[0] - 2, ground + 3, at[1] - 2), new BlockPos(at[0] + 2, ground + 5, at[1] + 2))) {
                t.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                leaves.add(p.immutable());
            }
            for (int y = 0; y < 5; y++) t.setBlock(new BlockPos(at[0], ground + y, at[1]), Blocks.OAK_LOG);
        }
        burst(t, 50, () -> {
            t.assertBlockNotPresent(Blocks.OAK_LOG, new BlockPos(8, ground + 3, 5));
            for (int y = 0; y < 5; y++) {
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(5, ground + y, 15));
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(-5, ground + y, 5));
            }
            for (BlockPos p : leaves) if (p.getX() > 5 && p.getZ() < 10) t.assertBlockNotPresent(Blocks.OAK_LEAVES, p);
        });
    }

    /** What 500 blocks of TNT in one heap cost the ticks on deep soil, by today's way and by the engine, each on land of its own: printed, for it hangs on the machine. */
    private static void heap(GameTestHelper t, boolean engine) {
        // far from all other tests: a field has no building near
        int wide = 30, deep = 14, out = engine ? 1000 : 2000;
        clears(t, out, 50, deep + 24);
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(out - wide, 2, 5 - wide), new BlockPos(out + wide, 1 + deep, 5 + wide)))
            t.getLevel().setBlock(t.absolutePos(p), (p.getY() == 1 + deep ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        BlockPos at = t.absolutePos(new BlockPos(out, deep + 2, 5));
        LevelLaws laws = WorldLaws.of(t.getLevel());
        List<Double> ms = new ArrayList<>();
        long[] began = {0, 0, 0};
        // ticks last as long as in play, and the wait is none of them
        Consumer<ServerTickEvent.Pre> pre = e -> {
            try {
                Thread.sleep(30);
            } catch (InterruptedException x) {
                Thread.currentThread().interrupt();
            }
            began[0] = System.nanoTime();
        };
        Consumer<ServerTickEvent.Post> post = e -> {
            if (began[2] == 0 && began[0] != 0 && t.getLevel().getBlockState(at.below()).isAir()) began[2] = System.nanoTime();
            if (began[0] != 0) ms.add((System.nanoTime() - began[0]) / 1e6);
        };
        // the land's own first ticks are none of it
        t.runAfterDelay(40, () -> {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, pre);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, post);
            began[1] = System.nanoTime();
            if (engine) LineGameTests.give(t.getLevel(), at, 500 * 19, LineGameTests.cause(WorldRules.ALL), 0);
            else Detonation.of(at.getCenter().add(0, -.4, 0), 500 * 19, LineGameTests.cause(WorldRules.ALL)).on(Direction.DOWN, 0).go(t.getLevel());
        });
        t.succeedWhen(() -> {
            t.assertTrue(ms.size() > 400, "not yet");
            if (laws.goes() && t.getTick() == 2900) Base.LOG.info("GROUND still under way: {}", laws.engine.doing());
            t.assertFalse(laws.goes(), "still under way");
            t.assertFalse(Destruction.falls(t.getLevel(), at, 60), "it still falls");
            NeoForge.EVENT_BUS.unregister(pre);
            NeoForge.EVENT_BUS.unregister(post);
            int lost = 0, over = 0;
            for (int x = out - wide; x <= out + wide; x++) for (int z = 5 - wide; z <= 5 + wide; z++) {
                int y = deep + 12;
                while (y > 1 && t.getBlockState(new BlockPos(x, y, z)).isAir()) y--;
                lost += Math.max(0, deep + 1 - y);
                over += Math.max(0, y - deep - 1);
            }
            List<Double> l = ms.stream().sorted(Comparator.reverseOrder()).toList();
            Base.LOG.info("GROUND heap by {}: longest ticks {} {} {} ms, 95 of 100 under {}, {} ms of thread in {} ticks, the hole after {} s, over after {} s; {} blocks missing, {} lie on top; the law {}", engine ? "the engine" : "today's way", l.get(0), l.get(1), l.get(2), l.get(l.size() / 20),
                    Math.round(l.stream().mapToDouble(d -> d).sum()), l.size(), (began[2] - began[1]) / 1e9, (System.nanoTime() - began[1]) / 1e9, lost, over, Crater.of(500 * 19, 0, Crater.GAME).volume());
            t.assertTrue(laws.engine.fault == null, "a law has failed: " + laws.engine.fault);
        });
    }

    @GameTest(template = "pad", batch = "ground_heap_today", timeoutTicks = 3000)
    public static void fiveHundredTntByTodaysWay(GameTestHelper t) {
        heap(t, false);
    }

    @GameTest(template = "pad", batch = "ground_heap_engine", timeoutTicks = 3000)
    public static void fiveHundredTntByTheEngine(GameTestHelper t) {
        heap(t, true);
    }
}
