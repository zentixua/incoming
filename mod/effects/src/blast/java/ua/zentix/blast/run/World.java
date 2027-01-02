package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.destruction.law.Stuff;

/** The live world, on the server thread: nothing is copied for a blast that is over at once. Never loads a chunk: what is not there stands and stops the wave. */
final class World implements BlockWindow {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Sections round the first place asked for, 11 a side: the wave goes to and fro between them at every step. */
    private static final int SIDE = 11;
    private static final Object EMPTY = new Object(), ABSENT = new Object();

    private final ServerLevel level;
    /** Taken by a blast before, though the world still shows them. */
    private final Long2LongOpenHashMap gone;
    private final int low, high;
    private final Object[] near = new Object[SIDE * SIDE * SIDE];
    private final int ox, oy, oz;

    World(ServerLevel level, Long2LongOpenHashMap gone, int x, int y, int z) {
        this.level = level;
        this.gone = gone;
        low = level.getMinBuildHeight();
        high = level.getMaxBuildHeight();
        ox = (x >> 4) - SIDE / 2;
        oy = (y >> 4) - SIDE / 2;
        oz = (z >> 4) - SIDE / 2;
    }

    /** As the laws read it. */
    Stuff stuff(int x, int y, int z) {
        BlockState s = state(x, y, z);
        return s == null ? Stuff.UNKNOWN : s == AIR ? Stuff.AIR : Matter.of(s);
    }

    @Override
    public BlockState at(int x, int y, int z) {
        BlockState s = state(x, y, z);
        return s == null ? AIR : s;
    }

    @Override
    public boolean known(int x, int y, int z) {
        return state(x, y, z) != null;
    }

    private LevelChunk last;

    /** No lower than the highest block of a column that stands in anybody's way; without the chunk there is none. */
    int top(int x, int z) {
        if (last == null || last.getPos().x != x >> 4 || last.getPos().z != z >> 4) last = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        return last == null ? low - 1 : last.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
    }

    /** Null: cannot be seen. */
    private BlockState state(int x, int y, int z) {
        if (y >= high) return AIR;
        if (y < low) return null;
        int a = (x >> 4) - ox, b = (y >> 4) - oy, c = (z >> 4) - oz;
        Object s;
        if ((a | b | c) >= 0 && a < SIDE && b < SIDE && c < SIDE) {
            int i = (a * SIDE + b) * SIDE + c;
            s = near[i];
            if (s == null) s = near[i] = section(x, y, z);
        } else s = section(x, y, z);
        if (s == ABSENT) return null;
        if (s == EMPTY || !gone.isEmpty() && gone.containsKey(BlockPos.asLong(x, y, z))) return AIR;
        return ((LevelChunkSection) s).getBlockState(x & 15, y & 15, z & 15);
    }

    private Object section(int x, int y, int z) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return ABSENT;
        LevelChunkSection s = chunk.getSection(chunk.getSectionIndex(y));
        return s.hasOnlyAir() ? EMPTY : s;
    }
}
