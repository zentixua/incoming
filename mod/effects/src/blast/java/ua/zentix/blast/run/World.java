package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/** The live world as the laws see it, on the server thread. Never loads a chunk: what is not there stands and stops the wave. */
final class World implements Cells {
    private final ServerLevel level;
    private final Function<BlockState, Stuff> facts;
    /** Taken by a blast before, though the world still shows them. */
    private final Long2LongOpenHashMap gone;
    private final int low, high;
    /** Sections round the first place asked for, 11 a side: the wave goes to and fro between them at every step. */
    private static final int SIDE = 11;
    private static final Object EMPTY = new Object(), ABSENT = new Object();
    private final Object[] near = new Object[SIDE * SIDE * SIDE];
    private final int ox, oy, oz;

    World(ServerLevel level, Function<BlockState, Stuff> facts, Long2LongOpenHashMap gone, int x, int y, int z) {
        this.level = level;
        this.facts = facts;
        this.gone = gone;
        low = level.getMinBuildHeight();
        high = level.getMaxBuildHeight();
        ox = (x >> 4) - SIDE / 2;
        oy = (y >> 4) - SIDE / 2;
        oz = (z >> 4) - SIDE / 2;
    }

    @Override
    public Stuff at(int x, int y, int z) {
        if (y >= high) return Stuff.AIR;
        if (y < low) return Stuff.UNKNOWN;
        int a = (x >> 4) - ox, b = (y >> 4) - oy, c = (z >> 4) - oz;
        Object s;
        if ((a | b | c) >= 0 && a < SIDE && b < SIDE && c < SIDE) {
            int i = (a * SIDE + b) * SIDE + c;
            s = near[i];
            if (s == null) s = near[i] = section(x, y, z);
        } else s = section(x, y, z);
        if (s == EMPTY) return Stuff.AIR;
        if (!gone.isEmpty() && gone.containsKey(BlockPos.asLong(x, y, z))) return Stuff.AIR;
        return s == ABSENT ? Stuff.UNKNOWN : facts.apply(((LevelChunkSection) s).getBlockState(x & 15, y & 15, z & 15));
    }

    private Object section(int x, int y, int z) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return ABSENT;
        LevelChunkSection s = chunk.getSection(chunk.getSectionIndex(y));
        return s.hasOnlyAir() ? EMPTY : s;
    }
}
