package ua.zentix.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.WorldRules;

/** Who keeps something about blocks beside the game, a block log or a picture of far land, is told all that the engine changes. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class ToldGameTests {
    private record Line(BlockState was, BlockState now, @Nullable CompoundTag held) {}

    /** The writer takes them for good, at setup: these stand there for all tests and take down only while one wants it. */
    private static @Nullable Map<BlockPos, List<Line>> log;
    private static @Nullable Set<BlockPos> seen;
    private static boolean stands;

    private static void begin() {
        log = new HashMap<>();
        seen = new HashSet<>();
        if (stands) return;
        stands = true;
        BlockWriter.log((level, at, was, now, held, cause) -> {
            if (log != null) log.computeIfAbsent(at, p -> new ArrayList<>()).add(new Line(was, now, held));
        });
        BlockWriter.watch((level, places) -> {
            if (seen != null) places.forEach(p -> seen.add(p.immutable()));
        });
    }

    private static Map<BlockPos, BlockState> land(GameTestHelper t) {
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(t.absolutePos(new BlockPos(-60, 0, -60)), t.absolutePos(new BlockPos(70, 14, 70)))) if (t.getLevel().hasChunk(p.getX() >> 4, p.getZ() >> 4)) all.put(p.immutable(), t.getLevel().getBlockState(p));
        return all;
    }

    /** Read backwards the log gives the house as it stood, with what was in the chest; and every place that changed was seen to. */
    @GameTest(template = "pad", batch = "line_told", timeoutTicks = 1200)
    public static void whoKeepsALogIsToldAll(GameTestHelper t) {
        LineGameTests.house(t);
        // half of it goes with the other half
        t.setBlock(new BlockPos(4, 2, 7), Blocks.OAK_DOOR.defaultBlockState());
        t.setBlock(new BlockPos(4, 3, 7), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        Map<BlockPos, BlockState> before = land(t);
        LevelLaws laws = WorldLaws.of(t.getLevel());
        begin();
        // a fire that spreads by the game's own rule is no change of ours
        GameRules.BooleanValue fire = t.getLevel().getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        boolean burns = fire.get();
        fire.set(false, t.getLevel().getServer());
        WorldLaws.burst(t.getLevel(), t.absolutePos(LineGameTests.CHARGE), "tnt", LineGameTests.KG, LineGameTests.cause(WorldRules.ALL), 0);
        t.succeedWhen(() -> {
            LineGameTests.over(t, laws);
            Map<BlockPos, List<Line>> told = log;
            Set<BlockPos> watched = seen;
            int changed = 0, untold = 0, unseen = 0, broken = 0;
            List<String> bad = new ArrayList<>(), gaps = new ArrayList<>();
            for (var e : before.entrySet()) {
                BlockState now = t.getLevel().getBlockState(e.getKey());
                List<Line> l = told.getOrDefault(e.getKey(), List.of());
                // one after another they have to join, or something between them was not told
                BlockState at = e.getValue();
                for (Line x : l) {
                    // water runs in by itself between two of ours
                    if (x.was != at && x.was.getFluidState().isEmpty()) {
                        broken++;
                        gaps.add(l.stream().map(y -> y.was + " to " + y.now).toList() + " over " + e.getValue());
                    }
                    at = x.now;
                }
                if (now == e.getValue()) continue;
                changed++;
                if (at != now) {
                    untold++;
                    bad.add(e.getValue() + " became " + now + ", told as " + at);
                }
                if (!watched.contains(e.getKey())) unseen++;
            }
            boolean chest = told.getOrDefault(t.absolutePos(LineGameTests.CHEST), List.of()).stream().anyMatch(x -> x.was.is(Blocks.CHEST) && x.held != null && x.held.toString().contains("diamond"));
            Base.LOG.info("TOLD {} places changed, {} not told {}, {} not seen to, {} gaps {}, the chest {}", changed, untold, bad.subList(0, Math.min(5, bad.size())), unseen, broken, gaps, chest);
            t.assertTrue(changed > 20, "nothing broke");
            t.assertTrue(unseen == 0 && broken == 0, unseen + " places nobody was told to look at, " + broken + " gaps");
            t.assertTrue(bad.isEmpty(), "not told: " + bad);
            t.assertTrue(chest, "the chest went without what was in it");
            log = null;
            seen = null;
            fire.set(burns, t.getLevel().getServer());
        });
    }
}
