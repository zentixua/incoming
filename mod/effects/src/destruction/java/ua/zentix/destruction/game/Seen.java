package ua.zentix.destruction.game;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A square of the world round a place as the laws see it. Chunks not in memory, and those the writer may not change, are firm: what stands on
 * protected land neither falls nor lets its neighbour fall into it.
 */
final class Seen implements Cells {
    private final BlockWindow.Shot shot;
    private final int cx, cz, y, wide, bottom, tall;
    private final boolean[] open;
    /** Answers by section, made when first asked for; one thread reads. */
    private final Stuff[][] stuff;
    /** The fall was let go: whoever still reads for it stops. Every law reads here in its loops, so here a law that does not end is ended. */
    private final AtomicBoolean halted;

    Seen(ServerLevel level, BlockPos at, int reach, BlockWriter writer, AtomicBoolean halted) {
        this.halted = halted;
        cx = at.getX() - reach >> 4;
        cz = at.getZ() - reach >> 4;
        wide = Math.max((at.getX() + reach >> 4) - cx, (at.getZ() + reach >> 4) - cz) + 1;
        bottom = level.getMinSection();
        tall = level.getSectionsCount();
        shot = BlockWindow.shot(level, new BoundingBox(cx << 4, level.getMinBuildHeight(), cz << 4, (cx + wide << 4) - 1, level.getMaxBuildHeight() - 1, (cz + wide << 4) - 1));
        open = new boolean[wide * wide];
        stuff = new Stuff[wide * wide * tall][];
        y = at.getY();
        for (BlockPos p : allowed(writer)) open[(p.getX() >> 4) - cx + wide * ((p.getZ() >> 4) - cz)] = true;
    }

    /** Claims go by chunk: one question for all of them. */
    private List<BlockPos> allowed(BlockWriter writer) {
        List<BlockPos> ask = new ArrayList<>(open.length);
        for (int i = 0; i < open.length; i++) ask.add(new BlockPos((cx + i % wide << 4) + 8, y, (cz + i / wide << 4) + 8));
        writer.filter(ask);
        return ask;
    }

    /** Whether this writer may change the same places. */
    boolean same(BlockWriter other) {
        int n = 0;
        for (boolean o : open) if (o) n++;
        List<BlockPos> may = allowed(other);
        for (BlockPos p : may) if (!open[(p.getX() >> 4) - cx + wide * ((p.getZ() >> 4) - cz)]) return false;
        return may.size() == n;
    }

    /** Is the place inside, with this much round it. */
    boolean holds(BlockPos p, int round) {
        return p.getX() - round >= cx << 4 && p.getZ() - round >= cz << 4 && p.getX() + round < cx + wide << 4 && p.getZ() + round < cz + wide << 4;
    }

    /** Whether the world still shows this block; server thread. */
    boolean current(ServerLevel level, int x, int y, int z) {
        return shot.current(level, x, y, z);
    }

    BlockState state(int x, int y, int z) {
        return shot.at(x, y, z);
    }

    @Override
    public Stuff at(int x, int y, int z) {
        if (halted.get()) throw new IllegalStateException("the fall was let go");
        int i = (x >> 4) - cx, j = (z >> 4) - cz, k = (y >> 4) - bottom;
        if (i < 0 || j < 0 || i >= wide || j >= wide || k < 0 || !open[i + j * wide]) return Stuff.UNKNOWN;
        if (k >= tall) return Stuff.AIR;
        int n = (i + j * wide) * tall + k;
        Stuff[] known = stuff[n];
        if (known == null) known = stuff[n] = new Stuff[4096];
        int c = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        Stuff a = known[c];
        return a != null ? a : (known[c] = Materials.of(shot, x, y, z));
    }
}
