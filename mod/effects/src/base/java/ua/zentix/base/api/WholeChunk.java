package ua.zentix.base.api;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.inside.Shots;

/**
 * Many blocks of a chunk straight into its sections, and then once for the chunk what {@code LevelChunk.setBlockState} does for each of them: heights, the sky's reach, light. Server thread.
 * The pieces are for whoever writes a chunk by a plan of his own; {@link BlockWriter#whole} is all of it.
 */
public final class WholeChunk {
    private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES};
    private static final Direction[] SIDES = Direction.values();

    private final ServerLevel level;
    private final LevelChunk chunk;
    private final List<BlockPos> at;
    private final List<BlockState> to;
    final BlockState[] was;
    private final LevelChunkSection[] sections;
    private final BitSet touched = new BitSet(), empty = new BitSet();
    private final int[] top = new int[256];
    private final LongArrayList relit = new LongArrayList();

    WholeChunk(ServerLevel level, LevelChunk chunk, List<BlockPos> at, List<BlockState> to) {
        this.level = level;
        this.chunk = chunk;
        this.at = at;
        this.to = to;
        was = new BlockState[at.size()];
        sections = chunk.getSections();
    }

    /** @return whether any light is another now */
    boolean write() {
        Arrays.fill(top, Integer.MIN_VALUE);
        blocks();
        touched.stream().forEach(i -> {
            if (empty.get(i) != sections[i].hasOnlyAir()) status(level, chunk, i);
            Shots.changed(level, new BlockPos(chunk.getPos().getMinBlockX(), SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i)), chunk.getPos().getMinBlockZ()));
        });
        heights(chunk, HEIGHTS, top);
        light(level, chunk.getPos(), relit.toLongArray());
        chunk.setUnsaved(true);
        return !relit.isEmpty();
    }

    private void blocks() {
        for (int k = 0; k < was.length; k++) {
            BlockPos p = at.get(k);
            BlockState now = to.get(k);
            int i = chunk.getSectionIndex(p.getY());
            LevelChunkSection s = sections[i];
            if (!touched.get(i)) {
                touched.set(i);
                empty.set(i, s.hasOnlyAir());
            }
            BlockState old = was[k] = s.setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, now, false);
            int column = p.getX() & 15 | (p.getZ() & 15) << 4;
            top[column] = Math.max(top[column], p.getY());
            if (LightEngine.hasDifferentLightProperties(chunk, p, old, now)) relit.add(p.asLong());
        }
    }

    /** Those of the places beside which something stands that may react to them: to all others a change means nothing. */
    List<BlockPos> heard() {
        List<BlockPos> l = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // most of what stands in a wall is what stands beside it
        BlockState last = null;
        for (BlockPos p : at) for (Direction d : SIDES) {
            BlockState s = there(m.setWithOffset(p, d));
            if (s == last || s.isAir()) continue;
            if (!Plain.reacts(s)) {
                last = s;
                continue;
            }
            l.add(p);
            break;
        }
        return l;
    }

    private BlockState there(BlockPos p) {
        // most lie in this chunk, and its sections are at hand
        if (p.getX() >> 4 != chunk.getPos().x || p.getZ() >> 4 != chunk.getPos().z || level.isOutsideBuildHeight(p)) return level.getBlockState(p);
        return sections[chunk.getSectionIndex(p.getY())].getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
    }

    // ---- the pieces ----

    /** The section has become empty or is so no more. */
    public static void status(ServerLevel level, LevelChunk chunk, int section) {
        level.getChunkSource().getLightEngine().updateSectionStatus(SectionPos.of(chunk.getPos(), chunk.getSectionYFromSectionIndex(section)), chunk.getSection(section).hasOnlyAir());
    }

    /**
     * Heights and the sky's reach of the columns something was written in, read from the chunk as it stands now: one way down for each column, like {@code Heightmap.primeHeightmaps} and {@code ChunkSkyLightSources.fillFrom}, and only from
     * the highest place that was written, for nothing has changed above it.
     *
     * @param top by {@code x + 16 z}, the highest place written; {@code Integer.MIN_VALUE}: none
     */
    public static void heights(LevelChunk chunk, Heightmap.Types[] types, int[] top) {
        Heightmap[] maps = new Heightmap[types.length];
        for (int i = 0; i < maps.length; i++) maps[i] = chunk.getOrCreateHeightmapUnprimed(types[i]);
        for (int column = 0; column < 256; column++) if (top[column] != Integer.MIN_VALUE) column(chunk, types, maps, column, top[column]);
    }

    private static void column(LevelChunk chunk, Heightmap.Types[] types, Heightmap[] maps, int column, int t) {
        ChunkSkyLightSources sky = chunk.getSkyLightSources();
        int lx = column & 15, lz = column >> 4, x = chunk.getPos().getMinBlockX() + lx, z = chunk.getPos().getMinBlockZ() + lz, minY = chunk.getMinBuildHeight();
        // a value over the highest place written belongs to a block nobody has touched
        int open = 0;
        for (int i = 0; i < maps.length; i++) if (maps[i].getFirstAvailable(lx, lz) <= t + 1) open |= 1 << i;
        boolean skyOpen = sky.get(column) <= t + 1;
        BlockPos.MutableBlockPos upper = new BlockPos.MutableBlockPos(x, t + 1, z), lower = new BlockPos.MutableBlockPos();
        BlockState above = chunk.getBlockState(upper);
        for (int y = t; y >= minY - 1 && (open != 0 || skyOpen); y--) {
            BlockState below = chunk.getBlockState(lower.set(x, y, z));
            for (int i = 0; open != 0 && i < maps.length; i++) if ((open & 1 << i) != 0 && y >= minY && types[i].isOpaque().test(below)) {
                maps[i].setHeight(lx, lz, y + 1);
                open &= ~(1 << i);
            }
            if (skyOpen && stops(chunk, upper.set(x, y + 1, z), above, lower, below)) {
                sky.set(column, y + 1);
                skyOpen = false;
            }
            above = below;
        }
        for (int i = 0; i < maps.length; i++) if ((open & 1 << i) != 0) maps[i].setHeight(lx, lz, minY);
        if (skyOpen) sky.set(column, minY - 1);
    }

    /** The sky's light comes no further down than between these two. */
    private static boolean stops(LevelChunk chunk, BlockPos upper, BlockState above, BlockPos lower, BlockState below) {
        return below.getLightBlock(chunk, lower) != 0 || Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(chunk, upper, above, Direction.DOWN), LightEngine.getOcclusionShape(chunk, lower, below, Direction.UP));
    }

    /**
     * Has these places of a chunk looked at by the light engine in one task, as {@code LevelLightEngine.checkBlock} would on its thread, and not in one for each: a city changes millions within seconds. Another mod's engine is asked
     * place by place.
     */
    public static void light(ServerLevel level, ChunkPos pos, long[] at) {
        if (at.length == 0) return;
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        // the block's engine is always there; where it is not, another mod counts the light (Starlight, ScalableLux)
        if (light instanceof ThreadedLevelLightEngine threaded && light.blockEngine != null && vanilla(light.blockEngine, BlockLightEngine.class) && vanilla(light.skyEngine, SkyLightEngine.class)) {
            var block = light.blockEngine;
            var sky = light.skyEngine;
            threaded.addTask(pos.x, pos.z, ThreadedLevelLightEngine.TaskType.PRE_UPDATE, () -> {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (long a : at) {
                    p.set(a);
                    block.checkBlock(p);
                    if (sky != null) sky.checkBlock(p);
                }
            });
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long a : at) light.checkBlock(p.set(a));
    }

    private static boolean vanilla(@Nullable Object engine, Class<?> type) {
        return engine == null || engine.getClass() == type;
    }
}
