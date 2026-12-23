package ua.zentix.together.api;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Blocks as the laws see them: a shot of the world, or what is left of one. Never a level. */
public interface Blocks {
    BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

    BlockState at(int x, int y, int z);
    /** False outside the shot and where no chunk was in memory. */
    boolean known(int x, int y, int z);
    default BlockFacts facts(int x, int y, int z) { return BlockFacts.of(at(x, y, z)); }

    /** What stands in {@code box} now; readable off the thread that took it. */
    static Shot shot(Level level, BoundingBox box) { return new Shot(level, box); }

    /** The same place after a removal. */
    static Blocks without(Blocks from, LongSet gone) {
        return new Blocks() {
            @Override public BlockState at(int x, int y, int z) { return gone.contains(BlockPos.asLong(x, y, z)) ? AIR : from.at(x, y, z); }
            @Override public boolean known(int x, int y, int z) { return from.known(x, y, z); }
        };
    }

    final class Shot implements Blocks {
        public final BoundingBox box; private final BlockState[] states; private final int w, d;

        private Shot(Level level, BoundingBox box) {
            this.box = box; w = box.getXSpan(); d = box.getZSpan(); states = new BlockState[w * d * box.getYSpan()];
            var p = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
                var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4); if (chunk == null) continue;
                for (int y = box.minY(); y <= box.maxY(); y++) states[index(x, y, z)] = chunk.getBlockState(p.set(x, y, z));
            }
        }
        private int index(int x, int y, int z) { return x - box.minX() + w * (z - box.minZ() + d * (y - box.minY())); }
        @Override public boolean known(int x, int y, int z) { return box.isInside(x, y, z) && states[index(x, y, z)] != null; }
        @Override public BlockState at(int x, int y, int z) { return known(x, y, z) ? states[index(x, y, z)] : AIR; }
        /** Whether the place still is as in the shot. */
        public boolean current(Level level, int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)) == at(x, y, z); }
    }
}
