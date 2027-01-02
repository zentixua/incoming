package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Became;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.Burning;
import ua.zentix.incoming.grid.ChunkLights;
import ua.zentix.incoming.work.BlockLighting;

/**
 * Ruins, craters and what a flash scorches are written straight into sections, where no event tells of it: the fire has to hear of it from {@link RuinWrite}. And what takes a block
 * in the ordinary way: a piston, a contraption, a fall, a change that wakes no neighbour.
 */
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

    private static void light(GameTestHelper h, BlockPos at) {
        h.setBlock(at, Blocks.OAK_LOG);
        Fires.light(h.getLevel(), h.absolutePos(at), Cause.of(Base.id("test_written"), null, null, WorldRules.ALL));
    }

    /** A piston carries a burning log away: no flame stays where it stood. */
    @GameTest(template = "pad", batch = "fire_piston", timeoutTicks = 100, manualOnly = true)
    public static void noFlameStaysWhereAPistonTookTheBlock(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        BlockPos from = new BlockPos(3, 3, 3), piston = new BlockPos(2, 3, 3);
        h.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        light(h, from);
        Field.of(level).hurry(4);
        h.assertTrue(Fires.burns(level, h.absolutePos(from)), "the log does not burn");
        h.setBlock(piston.below(), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(10, () -> {
            h.assertTrue(h.getBlockState(from.east()).is(Blocks.OAK_LOG), "the piston did not push: " + h.getBlockState(from) + ", " + h.getBlockState(from.east()));
            Field.of(level).hurry(1);
            h.assertTrue(!Fires.burns(level, h.absolutePos(from)), "a flame burns on where the log was: " + h.getBlockState(from));
            h.succeed();
        });
    }

    /** The same for a contraption of Create, by its own hands. */
    @GameTest(template = "pad", batch = "fire_contraption", timeoutTicks = 100, manualOnly = true)
    public static void noFlameStaysWhereAContraptionTookTheBlock(GameTestHelper h) throws Exception {
        if (!ModList.get().isLoaded("create")) throw new IllegalStateException("no Create: the test checks nothing");
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        BlockPos bearing = new BlockPos(3, 2, 3), log = new BlockPos(3, 3, 3);
        h.setBlock(bearing, Blocks.STONE);
        light(h, log);
        Field.of(level).hurry(4);
        h.assertTrue(Fires.burns(level, h.absolutePos(log)), "the log does not burn");
        var type = Class.forName("com.simibubi.create.content.contraptions.bearing.BearingContraption");
        Object c = type.getConstructor(boolean.class, Direction.class).newInstance(false, Direction.UP);
        boolean took = (boolean) type.getMethod("assemble", Level.class, BlockPos.class).invoke(c, level, h.absolutePos(bearing));
        h.assertTrue(took, "nothing was taken");
        type.getMethod("removeBlocksFromWorld", Level.class, BlockPos.class).invoke(c, level, BlockPos.ZERO);
        h.assertTrue(level.getBlockState(h.absolutePos(log)).isAir(), "the log still stands");
        Field.of(level).hurry(1);
        h.assertTrue(!Fires.burns(level, h.absolutePos(log)), "a flame burns on in the air");
        h.succeed();
    }

    /** A block that goes without waking a neighbour: only {@code Became} tells of that, and without it a flame burns on in the air. One that falls wakes them. */
    @GameTest(template = "pad", batch = "fire_silent", timeoutTicks = 100, manualOnly = true)
    public static void noFlameStaysWhereABlockWentWithoutAWord(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        BlockPos log = new BlockPos(3, 3, 3), other = new BlockPos(5, 3, 3);
        light(h, log);
        light(h, other);
        Field.of(level).hurry(4);
        h.assertTrue(Fires.burns(level, h.absolutePos(log)) && Fires.burns(level, h.absolutePos(other)), "the logs do not burn");
        level.setBlock(h.absolutePos(log), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        FallingBlockEntity.fall(level, h.absolutePos(other), Blocks.OAK_LOG.defaultBlockState());
        Field.of(level).hurry(1);
        h.assertTrue(!Fires.burns(level, h.absolutePos(log)), "a flame burns on after a silent change");
        h.assertTrue(!Fires.burns(level, h.absolutePos(other)), "a flame burns on under a falling block");
        h.succeed();
    }

    private static final List<ChunkPos> WROTE = new ArrayList<>();
    private static boolean listens;

    /** Ruins and a blackout's lamps are written past the world: each says so, and whoever keeps something of the chunk's blocks hears of both. */
    @GameTest(template = "pad", batch = "sections_written", manualOnly = true)
    public static void everyWriterPastTheWorldSaysSo(GameTestHelper h) {
        if (!listens) Became.listenWritten((l, c) -> WROTE.add(c.getPos()));
        listens = true;
        ServerLevel level = h.getLevel();
        var chunk = level.getChunkAt(h.absolutePos(new BlockPos(3, 2, 3)));
        BlockPos lamp = new BlockPos(chunk.getPos().getBlockX(8), h.absolutePos(new BlockPos(0, 3, 0)).getY(), chunk.getPos().getBlockZ(8)), log = lamp.above();
        level.setBlockAndUpdate(lamp, Blocks.GLOWSTONE.defaultBlockState());
        level.setBlockAndUpdate(log, Blocks.OAK_LOG.defaultBlockState());
        WROTE.clear();
        ChunkLights.applyInPlace(level, chunk, true, Integer.MAX_VALUE, 0, true, new LongArrayList(), null);
        h.assertTrue(!level.getBlockState(lamp).is(Blocks.GLOWSTONE) && WROTE.equals(List.of(chunk.getPos())), "of the lamp put out is told: " + WROTE);
        WROTE.clear();
        RuinPlan.of(chunk, LongArrayList.of(log.asLong()), List.of(Blocks.OAK_LOG.defaultBlockState()), List.of(Blocks.AIR.defaultBlockState())).put(level, chunk);
        h.assertTrue(level.getBlockState(log).isAir() && WROTE.equals(List.of(chunk.getPos())), "of the ruins is told: " + WROTE);
        h.assertTrue(BlockLighting.get(level).heldChunks() > 0, "the light keeps nothing of it");
        ChunkLights.applyInPlace(level, chunk, false, Integer.MAX_VALUE, 0, true, new LongArrayList(), null);
        h.succeed();
    }
}
