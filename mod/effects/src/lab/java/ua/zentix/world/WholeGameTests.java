package ua.zentix.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Plain;
import ua.zentix.base.api.WorldRules;

/** Much of a chunk put at once leaves the world as it would be if each block had gone by itself. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class WholeGameTests {
    private static final int LOW = 3, HIGH = 13;

    /** A house right up to the chunk's edges, with all that reacts to what goes beside it: torches, panes, stairs, sand on the roof, a wire, water in a slab and a spring, lamps inside, a painting. */
    private static void house(ServerLevel level, BlockPos o) {
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, 0, -1), o.offset(16, 22, 16))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            level.setBlock(o.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 3);
            boolean wall = x == 0 || z == 0 || x == 15 || z == 15;
            for (int y = 1; y <= 10; y++) {
                if (wall) level.setBlock(o.offset(x, y, z), (x + z) % 4 == 1 && y % 5 > 1 ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.BRICKS.defaultBlockState(), 3);
                else if (y % 5 == 0) level.setBlock(o.offset(x, y, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            }
        }
        for (int x = 1; x < 15; x += 3) {
            level.setBlock(o.offset(x, 2, 1), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH), 3);
            level.setBlock(o.offset(x, 4, 7), Blocks.GLOWSTONE.defaultBlockState(), 3);
            level.setBlock(o.offset(x, 6, 9), Blocks.TORCH.defaultBlockState(), 3);
            level.setBlock(o.offset(x, 11, 4), Blocks.SAND.defaultBlockState(), 3);
            level.setBlock(o.offset(x, 11, 8), Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
            level.setBlock(o.offset(x, 11, 12), Blocks.OAK_STAIRS.defaultBlockState(), 3);
        }
        level.setBlock(o.offset(7, 6, 3), Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), 3);
        BlockPos hangs = o.offset(5, 3, 14);
        var kebab = level.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT).getOrThrow(PaintingVariants.KEBAB);
        Painting p = new Painting(level, hangs, Direction.NORTH, kebab);
        level.addFreshEntity(p);
    }

    /** The places and what comes there: seven of ten go, and rubble comes into some that were free. */
    private static void drawn(ServerLevel level, BlockPos o, List<BlockPos> at, List<BlockState> to) {
        Random r = new Random(7);
        for (int y = 0; y <= 14; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            BlockPos p = o.offset(x, y, z);
            BlockState was = level.getBlockState(p);
            double d = r.nextDouble();
            if (!Plain.is(was) || (was.isAir() ? d > .05 : d > .7)) continue;
            at.add(p);
            to.add((was.isAir() ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState());
        }
    }

    private static Map<String, Integer> lies(ServerLevel level, BlockPos o) {
        Map<String, Integer> all = new TreeMap<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(26, 60, 26).move(8, 0, 8))) all.merge(BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath(), e.getItem().getCount(), Integer::sum);
        return all;
    }

    private static void same(GameTestHelper t, ServerLevel level, BlockPos a, BlockPos b) {
        LevelChunk one = level.getChunkAt(a), other = level.getChunkAt(b);
        for (Heightmap.Types h : Heightmap.Types.values()) if (h.keepAfterWorldgen()) for (int c = 0; c < 256; c++)
            t.assertTrue(one.getHeight(h, c & 15, c >> 4) == other.getHeight(h, c & 15, c >> 4), h + " at " + (c & 15) + " " + (c >> 4) + ": " + one.getHeight(h, c & 15, c >> 4) + " at once, " + other.getHeight(h, c & 15, c >> 4) + " one by one");
        for (int c = 0; c < 256; c++) t.assertTrue(one.getSkyLightSources().get(c) == other.getSkyLightSources().get(c), "the sky's reach at " + c);
        for (int y = -2; y <= 20; y++) for (int z = -1; z <= 16; z++) for (int x = -1; x <= 16; x++) {
            BlockPos p = a.offset(x, y, z), q = b.offset(x, y, z);
            t.assertTrue(level.getBlockState(p) == level.getBlockState(q), x + " " + y + " " + z + ": " + level.getBlockState(p) + " at once, " + level.getBlockState(q) + " one by one");
            for (LightLayer l : LightLayer.values()) t.assertTrue(level.getBrightness(l, p) == level.getBrightness(l, q), l + " at " + x + " " + y + " " + z + ": " + level.getBrightness(l, p) + " at once, " + level.getBrightness(l, q) + " one by one");
        }
        Map<String, Integer> here = lies(level, a), there = lies(level, b);
        t.assertTrue(here.equals(there), "what lies about: " + here + " at once, " + there + " one by one");
    }

    @GameTest(template = "pad", batch = "whole_same", timeoutTicks = 800)
    public static void putAtOnceIsAsOneByOne(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        ChunkPos at = new ChunkPos(t.absolutePos(BlockPos.ZERO));
        int y = t.absolutePos(new BlockPos(0, 30, 0)).getY();
        for (int x = 2; x <= 12; x++) for (int z = -3; z <= 3; z++) level.setChunkForced(at.x + x, at.z + z, true);
        BlockPos a = new BlockPos((at.x + 4 << 4), y, at.z << 4), b = a.offset(96, 0, 0);
        boolean[] done = new boolean[2];
        long[] since = {0};
        t.succeedWhen(() -> {
            for (int x = 2; x <= 12; x++) for (int z = -3; z <= 3; z++) t.assertTrue(level.getChunkSource().getChunkNow(at.x + x, at.z + z) != null, "the land is not there yet");
            if (!done[0]) {
                house(level, a);
                house(level, b);
                done[0] = true;
                since[0] = t.getTick();
            }
            light(t, since[0] + 40);
            if (!done[1]) {
                same(t, level, a, b);
                List<BlockPos> to = new ArrayList<>(), too = new ArrayList<>();
                List<BlockState> now = new ArrayList<>(), then = new ArrayList<>();
                drawn(level, a, to, now);
                drawn(level, b, too, then);
                Cause cause = Cause.of(Base.id("test"), null, null, WorldRules.ALL);
                BlockWriter w = BlockWriter.of(level, cause);
                List<BlockPos> heard = BlockWriter.whole(level, level.getChunkAt(a), to, now, i -> cause);
                for (int i = 0; i < too.size(); i++) w.put(too.get(i), then.get(i), null);
                Base.LOG.info("WHOLE {} places at once, {} of them beside something that reacts", to.size(), heard.size());
                t.assertTrue(to.size() > 400 && heard.size() < to.size(), "too few, or all are told");
                w.wake(heard);
                w.wake(too);
                done[1] = true;
                since[0] = t.getTick();
            }
            light(t, since[0] + 120);
            same(t, level, a, b);
            t.assertTrue(level.getEntitiesOfClass(Painting.class, new AABB(a).inflate(20)).isEmpty() == level.getEntitiesOfClass(Painting.class, new AABB(b).inflate(20)).isEmpty(), "a painting hangs on one wall and not on the other");
            for (int x = 2; x <= 12; x++) for (int z = -3; z <= 3; z++) level.setChunkForced(at.x + x, at.z + z, false);
        });
    }

    /** Light is counted on a thread of its own, by the clock. */
    private static void light(GameTestHelper t, long tick) {
        if (t.getTick() >= tick && !t.getLevel().getLightEngine().hasLightWork()) return;
        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        t.fail("not settled yet");
    }

    /** What the game's blocks do as they come, go or are changed beside. */
    @GameTest(template = "pad")
    public static void whatIsPlainIsOnlyItself(GameTestHelper t) {
        for (Block b : List.of(Blocks.AIR, Blocks.STONE, Blocks.BRICKS, Blocks.OAK_PLANKS, Blocks.GLASS, Blocks.GLASS_PANE, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.TORCH, Blocks.OAK_LEAVES, Blocks.WHITE_CONCRETE))
            t.assertTrue(Plain.is(b.defaultBlockState()), b + " is not taken for plain");
        for (Block b : List.of(Blocks.CHEST, Blocks.WATER, Blocks.SAND, Blocks.REDSTONE_WIRE, Blocks.RED_BED, Blocks.LECTERN, Blocks.FIRE, Blocks.RAIL, Blocks.REDSTONE_TORCH, Blocks.STONE_BUTTON)) t.assertFalse(Plain.is(b.defaultBlockState()), b + " is taken for plain");
        t.assertFalse(Plain.is(Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)), "water goes with a slab");
        for (Block b : List.of(Blocks.STONE, Blocks.BRICKS, Blocks.GLASS, Blocks.AIR)) t.assertFalse(Plain.reacts(b.defaultBlockState()), b + " is taken to react");
        for (Block b : List.of(Blocks.TORCH, Blocks.GLASS_PANE, Blocks.SAND, Blocks.WATER, Blocks.REDSTONE_WIRE, Blocks.OAK_STAIRS, Blocks.COMPARATOR, Blocks.OAK_DOOR)) t.assertTrue(Plain.reacts(b.defaultBlockState()), b + " is taken not to react");
        t.succeed();
    }
}
