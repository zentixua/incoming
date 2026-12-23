package ua.zentix.base.api;

import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** The block of a column that dust lies on and blasts stand over: leaves let it through, so under a canopy it is the forest floor. */
public final class DustTop {
    private DustTop() {}

    /**
     * In a chunk already in hand: the {@code MOTION_BLOCKING} top, but under a canopy the first solid below the leaves. The client's clouds
     * and the server's record of them read the same column.
     */
    public static int top(LevelChunk chunk, int x, int z) {
        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
        return belowCanopy(top, chunk.getMinBuildHeight(), canopy(chunk.getBlockState(p)), y -> {
            var s = chunk.getBlockState(p.setY(y));
            return !Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(s);
        });
    }

    /** Leaves ({@code minecraft:leaves}, or a leaves block a mod left untagged). One rule for the client chunks and every LOD source's columns. */
    public static boolean canopy(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock;
    }

    /** Pure column operation: a full solid is a surface regardless of what it was built for. */
    public static int belowCanopy(int top, int bottom, boolean leaves, IntPredicate permeable) {
        if (!leaves) return top;
        int y = top;
        while (y > bottom && permeable.test(y)) y--;
        return y;
    }
}
