package ua.zentix.destruction.game;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A copy of the world round a place, for the laws on another thread. Takes whole sections by their palettes: a tenth of a millisecond a
 * chunk, not a block at a time. Chunks not in memory cannot be seen: the laws take them for firm ground.
 */
final class Shot implements Cells {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    final int cx, cz, wide, bottom;
    private final int tall;
    private final PalettedContainer<BlockState>[] sections;
    private final boolean[] known;
    /** Answers of the laws, by section, made when first asked for; one thread reads. */
    private final Stuff[][] stuff;

    /** The square of chunks {@code reach} blocks round a place; server thread. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    Shot(ServerLevel level, int x, int z, int reach) {
        cx = x - reach >> 4;
        cz = z - reach >> 4;
        wide = Math.max((x + reach >> 4) - cx, (z + reach >> 4) - cz) + 1;
        bottom = level.getMinSection();
        tall = level.getSectionsCount();
        sections = new PalettedContainer[wide * wide * tall];
        known = new boolean[wide * wide];
        stuff = new Stuff[sections.length][];
        for (int i = 0; i < wide * wide; i++) {
            LevelChunk c = level.getChunkSource().getChunkNow(cx + i % wide, cz + i / wide);
            if (c == null) continue;
            known[i] = true;
            LevelChunkSection[] all = c.getSections();
            for (int k = 0; k < tall; k++) if (!all[k].hasOnlyAir()) sections[i * tall + k] = all[k].getStates().copy();
        }
    }

    /** Is the place inside, with this much round it. */
    boolean holds(int x, int z, int round) {
        return x - round >= cx << 4 && z - round >= cz << 4 && x + round < cx + wide << 4 && z + round < cz + wide << 4;
    }

    private int index(int x, int y, int z) {
        int i = (x >> 4) - cx, j = (z >> 4) - cz, k = (y >> 4) - bottom;
        if (i < 0 || j < 0 || i >= wide || j >= wide || !known[i + j * wide]) return -2;
        return k < 0 ? -2 : k >= tall ? -1 : (i + j * wide) * tall + k;
    }

    BlockState state(int x, int y, int z) {
        int i = index(x, y, z);
        return i < 0 || sections[i] == null ? AIR : sections[i].get(x & 15, y & 15, z & 15);
    }

    @Override
    public Stuff at(int x, int y, int z) {
        int i = index(x, y, z);
        if (i < 0) return i == -2 ? Stuff.UNKNOWN : Stuff.AIR;
        PalettedContainer<BlockState> s = sections[i];
        if (s == null) return Stuff.AIR;
        Stuff[] known = stuff[i];
        if (known == null) known = stuff[i] = new Stuff[4096];
        int k = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        Stuff a = known[k];
        return a != null ? a : (known[k] = Materials.of(s.get(x & 15, y & 15, z & 15)));
    }
}
