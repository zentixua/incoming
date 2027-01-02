package ua.zentix.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import ua.zentix.destruction.api.Flown;

/** Blocks that somebody else takes out of the world and lays down himself fly as any others ({@link Flown}). */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class FlownGameTests {
    private record Hit(BlockPos at, Direction face, double push, double speed) {}

    /** A roof of brick that has lost its hold over a floor of stone, and a few blocks pushed off: each comes back once, nothing but the owner writes the world, and the floor is told of the blow from above. */
    @GameTest(template = "pad", batch = "flown", timeoutTicks = 1200)
    public static void eachBlockComesBackOnce(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos o = RuinGameTests.land(test, 160);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, 0), o.offset(8, 0, 8))) level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        Map<Object, Integer> ends = new HashMap<>();
        List<Flown.Body> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(1, 9, 1), o.offset(7, 9, 7))) all.add(new Flown.Body("roof " + p.toShortString(), p.immutable(), Blocks.BRICKS.defaultBlockState(), Vec3.ZERO));
        for (int i = 0; i < 6; i++) all.add(new Flown.Body("pushed " + i, o.offset(12 + 2 * i, 4, 4), Blocks.OAK_PLANKS.defaultBlockState(), new Vec3(6, 3, 0)));
        // they stand until they are shown to fly
        for (Flown.Body b : all) level.setBlock(b.from(), b.is(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Map<Object, Flown.Body> stands = new HashMap<>();
        for (Flown.Body b : all) stands.put(b.key(), b);
        long[] asked = {0}, last = {0};
        List<Hit> hits = new ArrayList<>();
        int[] laid = {0}, others = {0};
        boolean[] mine = {false};
        Own.watch(test, (l, places) -> {
            for (BlockPos p : places) if (!mine[0] && p.distManhattan(o) < 60) others[0]++;
        });
        Flown owner = new Flown() {
            @Override
            public void begins(Object key) {
                Flown.Body b = stands.remove(key);
                test.assertTrue(b != null && !ends.containsKey(key), key + " begins twice, or after its end");
                last[0] = test.getTick();
                mine[0] = true;
                level.setBlock(b.from(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                mine[0] = false;
            }

            @Override
            public void lies(Object key, BlockPos at, BlockState as) {
                ends.merge(key, 1, Integer::sum);
                if (!level.getBlockState(at).canBeReplaced()) return;
                mine[0] = true;
                level.setBlock(at, as, Block.UPDATE_CLIENTS);
                mine[0] = false;
                laid[0]++;
            }

            @Override
            public void bits(Object key, BlockPos at) {
                ends.merge(key, 1, Integer::sum);
            }

            @Override
            public void knocks(Object key, BlockPos at, Direction face, double peak, double push, double speed) {
                hits.add(new Hit(at, face, push, speed));
            }
        };
        test.runAfterDelay(5, () -> {
            asked[0] = test.getTick();
            Destruction.fly(level, Cause.of(Base.id("lab_flown"), null, null, WorldRules.ALL), all, owner);
        });
        test.succeedWhen(() -> {
            test.assertTrue(ends.size() == all.size() && !Destruction.falls(level, o.offset(4, 9, 4), 40), "still in the air: " + (all.size() - ends.size()));
            double most = hits.stream().mapToDouble(Hit::speed).max().orElse(0), push = hits.stream().filter(h -> h.at.getY() == o.getY()).mapToDouble(Hit::push).sum();
            Base.LOG.info("FLOWN {} blocks: {} laid, {} blows, {} on the floor's top, the quickest {} m/s, {} N s in all", all.size(), laid[0], hits.size(), hits.stream().filter(h -> h.at.getY() == o.getY() && h.face == Direction.UP).count(), most, push);
            test.assertTrue(ends.values().stream().allMatch(n -> n == 1), "not each once: " + ends);
            test.assertTrue(stands.isEmpty(), stands.size() + " never began");
            Base.LOG.info("FLOWN all had begun {} ticks after they were handed over", last[0] - asked[0]);
            test.assertTrue(others[0] == 0, others[0] + " places written by another");
            // 8 m of fall are 13 m/s; the edge of a piece that turns is quicker
            test.assertTrue(most > 9 && most < 25 && hits.stream().anyMatch(h -> h.at.getY() == o.getY() && h.face == Direction.UP), "the floor was not struck: " + hits);
            test.assertTrue(laid[0] > 10, "too little lies there: " + laid[0]);
        });
    }
}
