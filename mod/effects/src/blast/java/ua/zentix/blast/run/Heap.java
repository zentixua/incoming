package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Fireball;

/**
 * TNT that touches a charge goes off with it, as in life: a heap is one blast, not a chain. It is one as far as the fire of all that has joined
 * reaches: a long fuse of TNT burns along, blast after blast, and each does its harm where it stands. What stands apart is lit by the wave with the
 * game's own delay; lit TNT never joins, so cannons work as they did.
 */
final class Heap {
    /** The most that goes off as one; the rest is lit by it. */
    private static final int MOST = 4096;
    static final double POWER = 4;

    final LongArrayList blocks = new LongArrayList();
    private final LongArrayList found = new LongArrayList();
    /** Middle of the heap on its lowest layer. */
    double x, y, z;

    /** All TNT joined by its faces to TNT beside the place; empty: none is there. */
    static Heap round(World world, BlockPos at) {
        Heap h = new Heap();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) h.look(world, p, seen);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        LongArrayList edge = new LongArrayList(h.found);
        h.found.clear();
        for (boolean more = true; more && h.blocks.size() < MOST; ) {
            more = false;
            LongArrayList later = new LongArrayList();
            for (int i = 0; i < edge.size() && h.blocks.size() < MOST; i++) {
                p.set(edge.getLong(i));
                double reach = Fireball.BALL * Math.cbrt((h.blocks.size() + 1) * Charge.ofPower(POWER));
                if (p.distSqr(at) > reach * reach) {
                    later.add(p.asLong());
                    continue;
                }
                more = true;
                h.blocks.add(p.asLong());
                for (Direction d : Direction.values()) h.look(world, q.setWithOffset(p, d), seen);
                edge.addAll(h.found);
                h.found.clear();
            }
            edge = later;
        }
        return h;
    }

    private void look(World world, BlockPos p, LongOpenHashSet seen) {
        if (world.at(p.getX(), p.getY(), p.getZ()).is(Blocks.TNT) && seen.add(p.asLong())) found.add(p.asLong());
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
