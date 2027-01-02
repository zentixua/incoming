package stranger;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.laws.v1.Deed;
import ua.zentix.world.LawsOf;
import ua.zentix.world.WorldLaws;

/** The three examples of docs/dev/engine-language.md do what that page says of them. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class ExamplesGameTests {
    private static final BlockPos FROM = new BlockPos(1, 2, 1), TO = new BlockPos(6, 5, 6), ROOF = new BlockPos(3, 5, 3);

    /** Four walls and a roof of boards. */
    private static void hut(GameTestHelper t) {
        for (BlockPos p : BlockPos.betweenClosed(FROM, TO))
            t.setBlock(p, p.getX() == FROM.getX() || p.getX() == TO.getX() || p.getZ() == FROM.getZ() || p.getZ() == TO.getZ() || p.getY() == TO.getY() ? Blocks.OAK_PLANKS : Blocks.AIR);
    }

    /** Ticks hurry in a test, and the engine works beside them: each that waits for it lasts as one of the game's. */
    private static void over(GameTestHelper t) {
        if (!WorldLaws.goes(t.getLevel())) return;
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        t.fail("still under way");
    }

    @GameTest(template = "pad", batch = "examples_bomb", timeoutTicks = 2400)
    public static void examplesOfABombAndASafe(GameTestHelper t) {
        hut(t);
        BlockPos kept = new BlockPos(1, 3, 3);
        Safe safe = new Safe(t.getLevel(), t.absolutePos(kept));
        UUID player = UUID.randomUUID();
        Deed bomb = ClockBomb.arm(t.getLevel(), t.absolutePos(new BlockPos(3, 2, 3)), player, 8, 2), other = ClockBomb.arm(t.getLevel(), t.absolutePos(new BlockPos(4, 2, 4)), player, 100, 2);
        t.runAfterDelay(10, () -> ClockBomb.defuse(other));
        t.runAfterDelay(60, () -> t.succeedWhen(() -> {
            over(t);
            t.assertTrue(bomb.moved("tnt") == 8 && other.moved("tnt") == 0, "went off: " + bomb.moved("tnt") + " and " + other.moved("tnt"));
            t.assertBlockPresent(Blocks.OAK_PLANKS, kept);
            t.assertTrue(safe.damage.stream().anyMatch(s -> s.contains("oak_planks") && s.endsWith("pushed, clockbomb")), "told: " + safe.damage);
            Base.LOG.info("EXAMPLES told of {} blocks, the first: {}", safe.damage.size(), safe.damage.getFirst());
            safe.close();
        }));
    }

    @GameTest(template = "pad", batch = "examples_worm", timeoutTicks = 2400)
    public static void examplesOfAWoodworm(GameTestHelper t) {
        hut(t);
        Woodworm[] worm = {new Woodworm(t.getLevel(), t.absolutePos(ROOF), 9)};
        t.runAfterDelay(20, () -> {
            t.assertBlockPresent(Blocks.OAK_PLANKS, ROOF);
            worm[0].eats(.01);
        });
        t.runAfterDelay(30, () -> t.succeedWhen(() -> {
            over(t);
            t.assertTrue(LawsOf.level(t.getLevel()).why(LawsOf.spot(t.getLevel(), t.absolutePos(ROOF))).stream().anyMatch(n -> n.text("why").equals("weakened")), "the roof is still up");
            worm[0].poisoned();
        }));
    }
}
