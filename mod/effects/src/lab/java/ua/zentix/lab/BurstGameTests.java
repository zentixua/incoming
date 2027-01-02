package ua.zentix.lab;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;

/** The trial's law in a real world takes what it takes by itself (probe/laws-lead/results/once.txt at b94c516; 8 kg in brick as its author names it, in wood as found), and nothing else goes. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BurstGameTests {
    private static final double[] KG = {1, 4, 8, 19};

    @GameTest(template = "pad", batch = "burst_wood", timeoutTicks = 4000)
    public static void burstInTheWoodenHouse(GameTestHelper test) {
        counts(test, false, 854, 173, 507, 760, 854);
    }

    @GameTest(template = "pad", batch = "burst_brick", timeoutTicks = 4000)
    public static void burstInTheBrickHouse(GameTestHelper test) {
        counts(test, true, 854, 12, 82, 323, 359);
    }

    /** One that is said ahead goes off as the fuse ends, and throws the same pieces as one that is waited for; a house that is changed meanwhile costs the whole wait again. */
    @GameTest(template = "pad", batch = "burst_ahead", timeoutTicks = 4000)
    public static void burstSaidAhead(GameTestHelper test) {
        Burst[] b = new Burst[3];
        for (int i = 0; i < 3; i++) b[i] = begin(test, 8 + i, new Burst.Take(Burst.Place.INSIDE, 4, i == 2 ? Burst.Way.LAW : Burst.Way.AHEAD, i == 1 ? Set.of("changed") : Set.of()));
        test.succeedWhen(() -> {
            test.assertTrue(b[0].over() && b[1].over() && b[2].over(), "still at work");
            test.assertTrue(b[0].burst == 4 && b[0].lost() == 507, "said ahead: at " + b[0].burst + " s, " + b[0].lost());
            test.assertTrue(b[2].fates().flew() == b[0].fates().flew(), "waited for: " + b[2].fates() + ", said ahead: " + b[0].fates());
            test.assertTrue(b[1].burst > 4.1 && b[1].lost() == b[1].answer().gone().size() + 1, "changed: at " + b[1].burst + " s, " + b[1].lost());
        });
    }

    /** A second charge where the first has gone off, when all lies still: the law takes the ruin and its rubble as it finds them, and nothing else goes. It may take nothing: an opened room keeps no gas. */
    @GameTest(template = "pad", batch = "burst_twice", timeoutTicks = 8000)
    public static void burstTwiceInOneHouse(GameTestHelper test) {
        Burst.Take[] takes = {new Burst.Take(Burst.Place.INSIDE, 1, Burst.Way.LAW, Set.of("twice")), new Burst.Take(Burst.Place.INSIDE, 4, Burst.Way.LAW, Set.of("twice")),
                new Burst.Take(Burst.Place.WALL, 4, Burst.Way.AHEAD, Set.of("twice")), new Burst.Take(Burst.Place.INSIDE, 4, Burst.Way.LAW, Set.of("twice", "brick"))};
        Burst[] b = new Burst[takes.length];
        for (int i = 0; i < b.length; i++) {
            BlockPos at = land(test, 80 + i);
            Burst.build(test.getLevel(), at, takes[i]);
            b[i] = Burst.light(test.getLevel(), at, takes[i]);
        }
        test.succeedWhen(() -> {
            for (Burst a : b) test.assertTrue(a.then != null && a.then.over(), "still at work");
            for (int i = 0; i < b.length; i++) for (Burst a : new Burst[]{b[i], b[i].then})
                test.assertTrue(a.asNamed() && a.allEnd() && a.hanging == 0, takes[i] + (a == b[i] ? "" : ", the second") + ": " + a.lost() + " gone, " + a.answer().gone().size() + " named, " + a.fates() + ", " + a.hanging + " hang");
        });
    }

    /** What all pairs cost and take, one after another: today's way, then the law, each on a house of its own. In the log. */
    @GameTest(template = "pad", batch = "burst_numbers", timeoutTicks = 40000)
    public static void burstNumbers(GameTestHelper test) {
        var s = test.startSequence();
        int i = 0;
        for (Burst.Place place : Burst.Place.values()) for (double kg : KG) for (Burst.Way way : new Burst.Way[]{Burst.Way.TODAY, Burst.Way.LAW}) {
            Burst.Take take = new Burst.Take(place, kg, way, Set.of());
            int at = 40 + i++;
            Burst[] b = new Burst[1];
            java.util.concurrent.CompletableFuture<?>[] ready = new java.util.concurrent.CompletableFuture<?>[1];
            s = s.thenExecute(() -> {
                BlockPos o = land(test, at);
                Burst.build(test.getLevel(), o, take);
                ready[0] = Burst.ready(test.getLevel(), o, take).thenRun(() -> {});
                b[0] = null;
            }).thenWaitUntil(() -> test.assertTrue(ready[0].isDone(), "the law is at work")).thenIdle(20).thenExecute(() -> b[0] = Burst.light(test.getLevel(), land(test, at), take))
                    .thenWaitUntil(() -> test.assertTrue(b[0].over(), "still at work")).thenExecute(() -> {
                        if (way == Burst.Way.LAW) test.assertTrue(b[0].asNamed() && b[0].allEnd(), take + ": not what the law has named, or not all of it has ended, " + b[0].lost() + ", " + b[0].fates());
                    });
        }
        s.thenSucceed();
    }

    private static Burst begin(GameTestHelper test, int i, Burst.Take take) {
        BlockPos at = land(test, i + 4 * take.way().ordinal() + 16 * (take.has("brick") ? 1 : 0));
        Burst.build(test.getLevel(), at, take);
        return Burst.light(test.getLevel(), at, take);
    }

    private static final Set<Integer> MADE = new java.util.HashSet<>();

    /** Flat land of its own, far from every other test's. */
    private static BlockPos land(GameTestHelper test, int number) {
        BlockPos at = new BlockPos(-60_000 + 320 * number, 0, 60_000);
        if (!MADE.add(number)) return at;
        Own.after(test, () -> MADE.remove(number));
        var level = test.getLevel();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        Own.hold(test, cx - 7, cz - 7, cx + 9, cz + 9);
        for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) level.getChunk(cx + x, cz + z);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, -3, -24), at.offset(40, -1, 34))) level.setBlock(p, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-24, 0, -24), at.offset(40, 31, 34))) if (!level.getBlockState(p).isAir()) level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        return at;
    }

    private static void counts(GameTestHelper test, boolean brick, int all, int... lost) {
        Burst[] b = new Burst[KG.length];
        for (int i = 0; i < KG.length; i++) b[i] = begin(test, i, new Burst.Take(Burst.Place.INSIDE, KG[i], Burst.Way.LAW, brick ? Set.of("brick") : Set.of()));
        test.succeedWhen(() -> {
            for (int i = 0; i < KG.length; i++) {
                test.assertTrue(b[i].over(), "still at work");
                int asked = b[i].answer().land().blocks.size(), said = b[i].answer().gone().size();
                test.assertTrue(asked == all && said == lost[i] && b[i].lost() == lost[i] && b[i].asNamed() && b[i].allEnd(), KG[i] + " kg: asked of " + asked + ", the law takes " + said + ", gone " + b[i].lost() + ", to be " + lost[i]);
            }
        });
    }
}
