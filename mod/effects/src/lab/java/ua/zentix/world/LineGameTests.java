package ua.zentix.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/** The thinnest line through all of it: a charge is given, a whole house answers, the world is written, and it is over. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class LineGameTests {
    static final BlockPos CHEST = new BlockPos(3, 2, 3), CHARGE = new BlockPos(5, 2, 5);

    /** The stand-in for the burst has a front and no gas: it takes so much to break a wall of boards. */
    static final double KG = 200;

    /** Five by five inside, a roof over it, a chest with seven diamonds. */
    static int house(GameTestHelper t) {
        int n = 0;
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) for (int y = 2; y <= 5; y++)
            if (x == 2 || x == 8 || z == 2 || z == 8 || y == 5) {
                t.setBlock(new BlockPos(x, y, z), Blocks.OAK_PLANKS);
                n++;
            }
        t.setBlock(CHEST, Blocks.CHEST);
        ((Container) t.getBlockEntity(CHEST)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        return n;
    }

    static Cause cause(WorldRules may) {
        return Cause.of(Base.id("test"), null, null, may);
    }

    private static AABB around(GameTestHelper t) {
        return new AABB(t.absolutePos(new BlockPos(5, 3, 5))).inflate(60, 30, 60);
    }

    /** In every chest and lying about. */
    static int diamonds(GameTestHelper t) {
        int n = 0;
        for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, around(t))) if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
        for (BlockPos p : BlockPos.betweenClosed(t.absolutePos(new BlockPos(-20, -2, -20)), t.absolutePos(new BlockPos(30, 14, 30))))
            if (t.getLevel().getBlockEntity(p) instanceof Container c) n += c.countItem(Items.DIAMOND);
        return n;
    }

    static int boards(GameTestHelper t) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(8, 5, 8))) if (t.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
        return n;
    }

    @GameTest(template = "pad", batch = "line_one", timeoutTicks = 1200)
    public static void oneChargeOneHouse(GameTestHelper t) {
        int stood = house(t), had = diamonds(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        t.assertFalse(laws.goes(), "something is under way before anything was given");
        WorldLaws.burst(t.getLevel(), t.absolutePos(CHARGE), "tnt", KG, cause(WorldRules.ALL), 0);
        long began = System.nanoTime();
        boolean[] said = {false};
        t.succeedWhen(() -> {
            t.assertFalse(laws.goes(), "still under way: " + laws.engine.doing());
            int left = boards(t), have = diamonds(t);
            if (!said[0]) Base.LOG.info("LINE one house: {} of {} boards left, {} diamonds, {} steps, {} in vain, {} ticks, {} ms, off {}", left, stood, have, laws.engine.steps, laws.engine.vain, t.getTick(),
                    (System.nanoTime() - began) / 1_000_000, List.of(java.util.Arrays.stream(laws.engine.audit()).boxed().toArray()));
            said[0] = true;
            t.assertTrue(left < stood, "nothing broke");
            t.assertTrue(have == had, have + " diamonds of " + had);
            for (long off : laws.engine.audit()) t.assertTrue(off == 0, "the sum does not close");
        });
    }

    /** Who may not break blocks breaks none, and nobody is asked twice. */
    @GameTest(template = "pad", batch = "line_kept", timeoutTicks = 1200)
    public static void whatTheWorldKeepsStands(GameTestHelper t) {
        int stood = house(t), had = diamonds(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        WorldLaws.burst(t.getLevel(), t.absolutePos(CHARGE), "tnt", KG, cause(new WorldRules(false, true, true, true, true)), 0);
        t.succeedWhen(() -> {
            t.assertFalse(laws.goes(), "still under way: " + laws.engine.doing());
            t.assertTrue(boards(t) == stood && diamonds(t) == had, boards(t) + " of " + stood + " boards left");
        });
    }
}
