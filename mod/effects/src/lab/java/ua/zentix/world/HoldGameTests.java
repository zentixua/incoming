package ua.zentix.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.api.Support;
import ua.zentix.laws.v1.Gift;

/** What falls without a burst when the engine says it ({@link Hold}): with {@code -Plaw=new}, else there is nothing to ask. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class HoldGameTests {
    /** A floor five blocks wide on four posts, clear of the barriers the tests are fenced with. */
    private static final BlockPos FROM = new BlockPos(2, 2, 2), TO = new BlockPos(6, 5, 6);

    private static List<BlockPos> table(GameTestHelper t, Block floor) {
        List<BlockPos> posts = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(FROM, TO)) {
            boolean corner = (p.getX() == 2 || p.getX() == 6) && (p.getZ() == 2 || p.getZ() == 6);
            if (p.getY() == 5) t.setBlock(p, floor);
            else if (corner) {
                t.setBlock(p, Blocks.OAK_LOG);
                if (p.getY() == 3) posts.add(t.absolutePos(p));
            }
        }
        return posts;
    }

    private static int floor(GameTestHelper t, Block of) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(FROM, TO)) if (p.getY() == 5 && t.getBlockState(p).is(of)) n++;
        return n;
    }

    private static Cause cause(WorldRules may) {
        return Cause.of(Base.id("hold"), null, null, may);
    }

    private static boolean off(GameTestHelper t) {
        if (Support.of(t.getLevel()) != null) return false;
        t.succeed();
        return true;
    }

    private static void down(GameTestHelper t, Block of, Cause by, String why) {
        LevelLaws laws = WorldLaws.of(t.getLevel());
        t.runAfterDelay(12, () -> t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            t.assertTrue(floor(t, of) == 0, floor(t, of) + " of 25 still hang there");
            var said = LawsOf.level(t.getLevel()).why(LawsOf.spot(t.getLevel(), t.absolutePos(new BlockPos(4, 5, 4))));
            t.assertTrue(said.stream().anyMatch(n -> n.text("why").equals(why) && n.cause().id().equals(by.event())), "why: " + said);
        }));
    }

    /** An event of destruction knocks the posts out: the engine says that the floor comes down, and today's pieces fly. */
    @GameTest(template = "pad", batch = "hold_event", timeoutTicks = 2400)
    public static void whatAnEventTookHeldAFloor(GameTestHelper t) {
        if (off(t)) return;
        List<BlockPos> posts = table(t, Blocks.BRICKS);
        Cause by = cause(WorldRules.ALL);
        t.runAfterDelay(3, () -> {
            Destruction.Event e = Destruction.open(t.getLevel(), posts.getFirst(), by);
            for (BlockPos p : posts) e.remove(p, Vec3.ZERO, true);
            e.close();
        });
        down(t, Blocks.BRICKS, by, "fell");
    }

    /** Posts burn: nine tenths bear, and so do five; what has burnt through bears nothing. What was left of the others is known as long as they stand. */
    @GameTest(template = "pad", batch = "hold_burnt", timeoutTicks = 2400)
    public static void whatHasBurntThroughHeldAFloor(GameTestHelper t) {
        if (off(t)) return;
        ServerLevel level = t.getLevel();
        List<BlockPos> posts = table(t, Blocks.OAK_PLANKS);
        Cause by = cause(WorldRules.ALL);
        Hold hold = WorldLaws.of(level).hold;
        t.runAfterDelay(3, () -> {
            for (BlockPos p : posts) Destruction.weakened(level, p, .9f, by);
            t.assertFalse(WorldLaws.of(level).goes(), "nobody is asked for a tenth");
        });
        t.runAfterDelay(6, () -> posts.forEach(p -> Destruction.weakened(level, p, .5f, by)));
        t.runAfterDelay(60, () -> {
            t.assertTrue(floor(t, Blocks.OAK_PLANKS) == 25, "half a post bears a floor of boards");
            t.assertTrue(hold.left(posts.getFirst()) == .5f, "what is left: " + hold.left(posts.getFirst()));
            for (BlockPos p : posts) {
                Destruction.weakened(level, p, 0, by);
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
            t.assertTrue(hold.left(posts.getFirst()) == 1, "nothing stands there");
            down(t, Blocks.OAK_PLANKS, by, "fell");
        });
    }

    /** Who wants nothing to come down, and who digs by himself with nothing under way, has nothing come down. */
    @GameTest(template = "pad", batch = "hold_spares", timeoutTicks = 400)
    public static void whoDigsHimselfHasNothingFall(GameTestHelper t) {
        if (off(t)) return;
        List<BlockPos> posts = table(t, Blocks.BRICKS);
        t.runAfterDelay(3, () -> {
            Destruction.Event e = Destruction.open(t.getLevel(), posts.getFirst(), cause(new WorldRules(true, true, true, true, false)));
            e.remove(posts.getFirst(), Vec3.ZERO, true);
            e.remove(posts.get(1), Vec3.ZERO, true);
            e.close();
        });
        t.runAfterDelay(20, () -> posts.subList(2, 4).forEach(p -> t.getLevel().destroyBlock(p, false)));
        t.runAfterDelay(80, () -> {
            t.assertTrue(floor(t, Blocks.BRICKS) == 25, floor(t, Blocks.BRICKS) + " of 25");
            t.succeed();
        });
    }

    /** Ticks somebody works on his house, {@code -Dlab.works=72000} for an hour. */
    private static final int WORKS = Integer.getInteger("lab.works", 1200);

    /**
     * Somebody digs and builds at two houses, three blocks a second, while bursts go off too far away to matter, so that every change is told and looked at: nothing goes that he did not take. What it costs the world's thread
     * stands in the log.
     */
    @GameTest(template = "pad", batch = "hold_works", timeoutTicks = 100000)
    public static void whoBuildsAndMinesIsLeftAlone(GameTestHelper t) {
        if (off(t)) return;
        ServerLevel level = t.getLevel();
        Map<BlockPos, BlockState> stands = new LinkedHashMap<>();
        for (int house = 0; house < 2; house++) for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(6, 9, 6))) {
            boolean side = p.getX() == 1 || p.getX() == 6 || p.getZ() == 1 || p.getZ() == 6, deck = (p.getY() - 1) % 4 == 0;
            if (side || deck) stands.put(t.absolutePos(p.offset(0, 20 * house, 0)), (house == 1 ? Blocks.STONE_BRICKS : deck ? Blocks.OAK_PLANKS : Blocks.BRICKS).defaultBlockState());
        }
        stands.forEach(level::setBlockAndUpdate);
        List<BlockPos> all = List.copyOf(stands.keySet());
        LevelLaws laws = WorldLaws.of(level);
        Random r = new Random(3);
        long[] spent = new long[3];
        for (int k = 5; k <= WORKS; k++) {
            int tick = k;
            t.runAtTickTime(k, () -> {
                if (tick % 20 == 5) LawsOf.level(level).give(Gift.at(LawsOf.spot(level, t.absolutePos(new BlockPos(4, 90, 4))), 0, LawsOf.cause(level, cause(WorldRules.ALL))).put("tnt", .1), 0);
                if (tick % 7 == 0) {
                    BlockPos p = all.get(r.nextInt(all.size()));
                    BlockState is = stands.get(p), to = is.isAir() ? Blocks.BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    if (to.isAir()) level.destroyBlock(p, false); else level.setBlockAndUpdate(p, to);
                    stands.put(p, to);
                    spent[1]++;
                }
                if (tick % 20 == 0) for (BlockPos p : all) if (level.getBlockState(p).getBlock() != stands.get(p).getBlock()) t.fail("gone by itself after " + tick + " ticks: " + stands.get(p), p.subtract(t.absolutePos(BlockPos.ZERO)));
                long now = Arrays.stream(laws.took).sum();
                if (spent[0] != 0) spent[2] = Math.max(spent[2], now - spent[0]);
                spent[0] = now;
                if (laws.goes()) pause();
            });
        }
        long began = Arrays.stream(laws.took).sum();
        t.runAtTickTime(WORKS + 5, () -> {
            Base.LOG.info("HOLD {} ticks of work, {} blocks by hand: {} ms a tick of the world's thread for the engine, {} in the longest", WORKS, spent[1], (spent[0] - began) / 1e6 / WORKS, spent[2] / 1e6);
            t.succeed();
        });
    }

    /** The laws work in a time of their own, and here ticks hurry. */
    private static void pause() {
        try {
            Thread.sleep(2);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
