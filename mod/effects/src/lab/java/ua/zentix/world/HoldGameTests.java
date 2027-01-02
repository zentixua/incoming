package ua.zentix.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.api.Support;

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
}
