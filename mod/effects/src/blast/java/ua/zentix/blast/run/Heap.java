package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/**
 * TNT that touches a charge goes off with it, as in life: a heap is one blast, not a chain. What stands apart is lit by the wave with the game's
 * own delay; lit TNT never joins, so cannons work as they did.
 */
final class Heap {
    /** The most that goes off as one; the rest is lit by it. */
    private static final int MOST = 4096;
    static final double POWER = 4;

    final LongArrayList blocks = new LongArrayList();
    /** Middle of the heap on its lowest layer. */
    double x, y, z;

    /** All TNT joined by its faces to TNT beside the place; empty: none is there. */
    static Heap round(World world, BlockPos at) {
        Heap h = new Heap();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) h.look(world, p, seen);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        for (int i = 0; i < h.blocks.size() && h.blocks.size() < MOST; i++) {
            p.set(h.blocks.getLong(i));
            for (Direction d : Direction.values()) h.look(world, q.setWithOffset(p, d), seen);
        }
        return h;
    }

    private void look(World world, BlockPos p, LongOpenHashSet seen) {
        if (world.at(p.getX(), p.getY(), p.getZ()).is(Blocks.TNT) && seen.add(p.asLong())) blocks.add(p.asLong());
    }

    void middle() {
        x = z = 0;
        int low = Integer.MAX_VALUE;
        for (long l : blocks) {
            x += BlockPos.getX(l) + .5;
            z += BlockPos.getZ(l) + .5;
            low = Math.min(low, BlockPos.getY(l));
        }
        x /= blocks.size();
        z /= blocks.size();
        y = low + .06;
    }
}
