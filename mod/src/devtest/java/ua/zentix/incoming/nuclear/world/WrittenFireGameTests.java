package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.Burning;

/** Ruins, craters and what a flash scorches are written straight into sections, where no event tells of it: the fire has to hear of it from {@link RuinWrite}. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WrittenFireGameTests {
    private WrittenFireGameTests() {}

    @GameTest(template = "pad", batch = "fire_written")
    public static void noFlameStaysWhereABlockWasWrittenAway(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        var chunk = level.getChunkAt(h.absolutePos(new BlockPos(3, 2, 3)));
        LongArrayList at = new LongArrayList();
        List<BlockState> was = new ArrayList<>(), with = new ArrayList<>();
        for (int y = 2; y < 5; y++) {
            BlockPos p = new BlockPos(chunk.getPos().getBlockX(8), h.absolutePos(new BlockPos(0, y, 0)).getY(), chunk.getPos().getBlockZ(8));
            level.setBlockAndUpdate(p, Blocks.OAK_LOG.defaultBlockState());
            Fires.light(level, p, Cause.of(Base.id("test_written"), null, null, WorldRules.ALL));
            at.add(p.asLong());
            was.add(Blocks.OAK_LOG.defaultBlockState());
            with.add(Blocks.AIR.defaultBlockState());
        }
        // it has read the blocks by now
        Field.of(level).hurry(4);
        for (long p : at) h.assertTrue(Fires.burns(level, BlockPos.of(p)), "the logs do not burn");
        RuinPlan.of(chunk, at, was, with).put(level, chunk);
        Field.of(level).hurry(1);
        for (long p : at) h.assertTrue(!Fires.burns(level, BlockPos.of(p)), "a flame burns on in the air");
        h.succeed();
    }
}
