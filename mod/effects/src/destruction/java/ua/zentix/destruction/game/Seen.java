package ua.zentix.destruction.game;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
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
    /** Answers in cubes of eight blocks a side, made when first asked for, as numbers in {@link #kinds}, 0: not asked yet; one thread reads. A fall keeps thousands of them for as long as it lasts. */
    private final char[][] stuff;
    private Stuff[] kinds = new Stuff[64];
    private final Reference2IntOpenHashMap<Stuff> numbers = new Reference2IntOpenHashMap<>();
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
        stuff = new char[8 * wide * wide * tall][];
        y = at.getY();
        for (BlockPos p : allowed(writer)) open[(p.getX() >> 4) - cx + wide * ((p.getZ() >> 4) - cz)] = true;
    }

    /** One question for all of them, each chunk by a place in its middle: where a claim ends inside one, what is refused there stands when it is written. */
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
        int n = ((i + j * wide) * tall + k) * 8 + (x >> 3 & 1 | z >> 2 & 2 | y >> 1 & 4), c = (y & 7) << 6 | (z & 7) << 3 | x & 7;
        char[] known = stuff[n];
        if (known == null) known = stuff[n] = new char[512];
        if (known[c] == 0) known[c] = number(Materials.of(shot, x, y, z));
        return kinds[known[c]];
    }

    private char number(Stuff s) {
        int i = numbers.getInt(s);
        if (i == 0) {
            // as many as there are block states here at most
            numbers.put(s, i = numbers.size() + 1);
            if (i == kinds.length) kinds = Arrays.copyOf(kinds, 2 * i);
            kinds[i] = s;
        }
        return (char) i;
    }

    /** A newer window is asked from now on; this one answers anew what is still asked of it. */
    void old() {
        Arrays.fill(stuff, null);
    }
}
